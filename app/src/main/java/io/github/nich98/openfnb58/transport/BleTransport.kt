package io.github.nich98.openfnb58.transport

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.util.Log
import io.github.nich98.openfnb58.model.BleDeviceItem
import io.github.nich98.openfnb58.protocol.Fnb58Protocol
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

@SuppressLint("MissingPermission")
class BleTransport(
    private val context: Context,
    private val macAddress: String
) : BaseTransport {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _events = MutableSharedFlow<TransportEvent>(
        extraBufferCapacity = 512,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    override val events: Flow<TransportEvent> = _events.asSharedFlow()

    private val stopRequested = AtomicBoolean(false)
    private val bleState = Fnb58Protocol.BleStreamState()
    private val discoveryRetries = AtomicInteger(0)
    private val reconnectAttempts = AtomicInteger(0)
    private val gattGeneration = AtomicLong(0L)

    @Volatile
    private var readyForCommands = false

    private val gattLock = Any()
    private val writeMutex = Mutex()
    private var gatt: BluetoothGatt? = null
    private var writeChar: BluetoothGattCharacteristic? = null
    private var targetAdapter: BluetoothAdapter? = null
    private var targetDevice: BluetoothDevice? = null
    private var cleanMac: String = ""
    private var init2Job: Job? = null
    private var connectTimeoutJob: Job? = null
    private var reconnectJob: Job? = null

    override fun start() {
        stopRequested.set(false)
        discoveryRetries.set(0)
        reconnectAttempts.set(0)
        readyForCommands = false
        bleState.reset()

        val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = btManager?.adapter
        if (adapter == null || !adapter.isEnabled) {
            _events.tryEmit(TransportEvent.Error("Bluetooth is disabled or unavailable."))
            return
        }

        val normalizedMac = macAddress.trim().uppercase()
        if (!BluetoothAdapter.checkBluetoothAddress(normalizedMac)) {
            _events.tryEmit(TransportEvent.Error("Invalid BLE MAC address: \"$macAddress\""))
            return
        }

        val device: BluetoothDevice = try {
            adapter.getRemoteDevice(normalizedMac)
        } catch (e: IllegalArgumentException) {
            _events.tryEmit(TransportEvent.Error("Invalid BLE device address: ${e.message}"))
            return
        }

        targetAdapter = adapter
        targetDevice = device
        cleanMac = normalizedMac

        connectAttempt(isReconnect = false)
    }

    private fun startHandshakeTimeout(gen: Long, timeoutMs: Long, reason: String) {
        connectTimeoutJob?.cancel()
        connectTimeoutJob = scope.launch {
            delay(timeoutMs)
            if (!stopRequested.get() && !isStaleGen(gen)) {
                scheduleReconnect(reason)
            }
        }
    }

    private fun connectAttempt(isReconnect: Boolean) {
        if (stopRequested.get()) return
        val adapter = targetAdapter
        val device = targetDevice
        if (adapter == null || device == null || !adapter.isEnabled) {
            _events.tryEmit(TransportEvent.Error("Bluetooth is disabled or unavailable."))
            return
        }

        init2Job?.cancel()
        init2Job = null
        connectTimeoutJob?.cancel()
        connectTimeoutJob = null
        discoveryRetries.set(0)
        bleState.reset()
        closeCurrentGatt()

        val attempt = reconnectAttempts.get()
        val statusMsg = if (isReconnect) {
            "Reconnecting to $cleanMac (attempt #$attempt)…"
        } else {
            "Connecting to BLE $cleanMac…"
        }
        _events.tryEmit(TransportEvent.Status(statusMsg))

        val gen = synchronized(gattLock) { gattGeneration.incrementAndGet() }
        val newGatt = device.connectGatt(
            context,
            false,
            createGattCallback(gen),
            BluetoothDevice.TRANSPORT_LE
        )
        if (newGatt == null) {
            scheduleReconnect("Failed to initiate BLE GATT")
            return
        }
        synchronized(gattLock) {
            if (stopRequested.get() || gen != gattGeneration.get()) {
                try {
                    newGatt.disconnect()
                } catch (_: Exception) {
                }
                try {
                    newGatt.close()
                } catch (_: Exception) {
                }
                return
            }
            gatt = newGatt
        }

        startHandshakeTimeout(gen, CONNECT_TIMEOUT_MS, "Connection timed out")
    }

    private fun scheduleReconnect(reason: String) {
        if (stopRequested.get()) return
        val adapter = targetAdapter
        if (adapter == null || !adapter.isEnabled) {
            _events.tryEmit(TransportEvent.Error("Bluetooth is disabled or unavailable."))
            return
        }

        connectTimeoutJob?.cancel()
        connectTimeoutJob = null
        init2Job?.cancel()
        init2Job = null
        closeCurrentGatt()

        if (reconnectJob?.isActive == true) return
        val attempt = reconnectAttempts.incrementAndGet()
        val delayMs = when {
            attempt == 1 -> 1000L
            attempt == 2 -> 2000L
            attempt == 3 -> 3000L
            else -> 5000L
        }
        Log.i(TAG, "$reason; scheduling reconnect #$attempt to $cleanMac in ${delayMs}ms")
        _events.tryEmit(
            TransportEvent.Status("$reason — reconnecting in ${delayMs / 1000}s (#$attempt)…")
        )
        reconnectJob = scope.launch {
            delay(delayMs)
            reconnectJob = null
            if (!stopRequested.get()) {
                connectAttempt(isReconnect = true)
            }
        }
    }

    private fun closeCurrentGatt() {
        readyForCommands = false
        synchronized(gattLock) {
            gattGeneration.incrementAndGet()
            val old = gatt
            gatt = null
            writeChar = null
            if (old != null) {
                try {
                    old.disconnect()
                } catch (_: Exception) {
                }
                try {
                    old.close()
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun isStaleGen(gen: Long): Boolean = gen != gattGeneration.get()

    override fun stop() {
        stopRequested.set(true)
        reconnectJob?.cancel()
        reconnectJob = null
        connectTimeoutJob?.cancel()
        connectTimeoutJob = null
        init2Job?.cancel()
        init2Job = null
        closeCurrentGatt()
        scope.cancel()
    }

    override fun sendCommand(cmd: ByteArray): Boolean {
        if (stopRequested.get() || !readyForCommands) return false
        val canWrite = synchronized(gattLock) { gatt != null && writeChar != null }
        if (!canWrite) return false
        val copy = cmd.copyOf()
        scope.launch {
            writeCommandSerialized(copy)
        }
        return true
    }

    private suspend fun writeCommandSerialized(data: ByteArray) {
        writeMutex.withLock {
            for (attempt in 0 until 3) {
                if (stopRequested.get()) return
                val result = synchronized(gattLock) {
                    val g = gatt ?: return
                    val wc = writeChar ?: return
                    writeCharacteristicNoResponse(g, wc, data)
                }
                if (result == WRITE_OK) return
                if (result == WRITE_BUSY && attempt < 2) {
                    delay(30L)
                } else {
                    Log.w(TAG, "BLE write failed (code=$result, attempt=$attempt)")
                    return
                }
            }
        }
    }

    private fun writeCharacteristicNoResponse(
        g: BluetoothGatt,
        ch: BluetoothGattCharacteristic,
        data: ByteArray
    ): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            when (val status = g.writeCharacteristic(ch, data, BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE)) {
                BluetoothStatusCodes.SUCCESS -> WRITE_OK
                BluetoothStatusCodes.ERROR_GATT_WRITE_REQUEST_BUSY -> WRITE_BUSY
                else -> status
            }
        } else {
            @Suppress("DEPRECATION")
            ch.writeType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
            @Suppress("DEPRECATION")
            ch.value = data
            @Suppress("DEPRECATION")
            if (g.writeCharacteristic(ch)) WRITE_OK else WRITE_BUSY
        }
    }

    private fun refreshGattCache(g: BluetoothGatt) {
        try {
            val method = g.javaClass.getMethod("refresh")
            val ok = method.invoke(g) as? Boolean
            Log.i(TAG, "BluetoothGatt.refresh() -> $ok")
        } catch (e: Exception) {
            Log.w(TAG, "BluetoothGatt.refresh() unavailable: ${e.message}")
        }
    }

    private fun createGattCallback(gen: Long): BluetoothGattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (stopRequested.get() || isStaleGen(gen)) return
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                discoveryRetries.set(0)
                // Keep a handshake timeout running until startStreaming() completes
                startHandshakeTimeout(gen, DISCOVERY_TIMEOUT_MS, "Service discovery timed out")
                _events.tryEmit(
                    TransportEvent.Status("BLE connected to $cleanMac, discovering services…")
                )
                scope.launch {
                    delay(300L)
                    if (!stopRequested.get() && !isStaleGen(gen)) {
                        g.discoverServices()
                    }
                }
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                scheduleReconnect("BLE disconnected (status=$status)")
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            if (stopRequested.get() || isStaleGen(gen)) return
            if (status != BluetoothGatt.GATT_SUCCESS) {
                scheduleReconnect("Service discovery failed (status=$status)")
                return
            }

            val services = g.services.orEmpty()
            val retryNum = discoveryRetries.get()
            Log.i(TAG, "Discovered ${services.size} GATT services on $cleanMac (try=$retryNum)")
            if (services.isEmpty() && discoveryRetries.incrementAndGet() <= 2) {
                refreshGattCache(g)
                scope.launch {
                    delay(600L)
                    if (!stopRequested.get() && !isStaleGen(gen)) {
                        g.discoverServices()
                    }
                }
                return
            }

            val summary = StringBuilder()
            var notifyChar: BluetoothGattCharacteristic? = null
            var wc: BluetoothGattCharacteristic? = null

            for (svc in services) {
                val svcShort = svc.uuid.toString().substring(4, 8).uppercase()
                val charsStr = svc.characteristics.joinToString(",") { ch ->
                    ch.uuid.toString().substring(4, 8).uppercase()
                }
                Log.i(TAG, "  Service ${svc.uuid} -> [$charsStr]")
                if (summary.isNotEmpty()) summary.append(", ")
                summary.append("$svcShort[$charsStr]")

                for (ch in svc.characteristics) {
                    if (ch.uuid == NOTIFY_UUID) notifyChar = ch
                    if (ch.uuid == WRITE_UUID) wc = ch
                }
            }

            if (notifyChar == null || wc == null) {
                if (discoveryRetries.incrementAndGet() <= 2) {
                    // Stale GATT cache on some devices hides FFE4/FFE9 until refresh
                    refreshGattCache(g)
                    scope.launch {
                        delay(600L)
                        if (!stopRequested.get() && !isStaleGen(gen)) {
                            g.discoverServices()
                        }
                    }
                    return
                }
                scheduleReconnect("FFE4/FFE9 not found (${if (summary.isEmpty()) "none" else summary})")
                return
            }

            synchronized(gattLock) {
                if (isStaleGen(gen)) return
                writeChar = wc
            }

            val notifEnabled = g.setCharacteristicNotification(notifyChar, true)
            if (!notifEnabled) {
                scheduleReconnect("Failed to enable FFE4 notifications")
                return
            }

            val cccd = notifyChar.getDescriptor(CCCD_UUID)
            if (cccd != null) {
                val ok = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    g.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) ==
                        BluetoothStatusCodes.SUCCESS
                } else {
                    @Suppress("DEPRECATION")
                    cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                    @Suppress("DEPRECATION")
                    g.writeDescriptor(cccd)
                }
                if (!ok) {
                    scheduleReconnect("Failed to write FFE4 CCCD")
                }
            } else {
                startStreaming()
            }
        }

        override fun onDescriptorWrite(
            g: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int
        ) {
            if (stopRequested.get() || isStaleGen(gen)) return
            if (status != BluetoothGatt.GATT_SUCCESS) {
                scheduleReconnect("BLE CCCD write failed (status=$status)")
                return
            }
            if (synchronized(gattLock) { writeChar } == null) return
            startStreaming()
        }

        private fun startStreaming() {
            if (stopRequested.get() || isStaleGen(gen)) return
            reconnectAttempts.set(0)
            connectTimeoutJob?.cancel()
            connectTimeoutJob = null
            readyForCommands = true
            init2Job?.cancel()
            init2Job = scope.launch {
                writeCommandSerialized(Fnb58Protocol.BLE_INIT1)
                delay(2000L)
                if (!stopRequested.get() && !isStaleGen(gen)) {
                    writeCommandSerialized(Fnb58Protocol.BLE_INIT2)
                }
            }
            _events.tryEmit(TransportEvent.Status(""))
        }

        override fun onCharacteristicChanged(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            handleNotify(characteristic, value)
        }

        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicChanged(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic
        ) {
            @Suppress("DEPRECATION")
            val value = characteristic.value ?: return
            handleNotify(characteristic, value)
        }

        private fun handleNotify(ch: BluetoothGattCharacteristic, value: ByteArray) {
            if (stopRequested.get() || isStaleGen(gen)) return
            if (ch.uuid == NOTIFY_UUID) {
                val nowMs = SystemClock.elapsedRealtime()
                val readings = Fnb58Protocol.parseBlePacket(value, bleState)
                for (r in readings) {
                    _events.tryEmit(TransportEvent.Reading(r, nowMs))
                }
            }
        }
    }

    companion object {
        private const val TAG = "BleTransport"
        private const val CONNECT_TIMEOUT_MS = 12_000L
        private const val DISCOVERY_TIMEOUT_MS = 10_000L
        private const val WRITE_OK = 0
        private const val WRITE_BUSY = -1

        private val NOTIFY_UUID: UUID = UUID.fromString(Fnb58Protocol.UUID_NOTIFY)
        private val WRITE_UUID: UUID = UUID.fromString(Fnb58Protocol.UUID_WRITE)
        private val CCCD_UUID: UUID = UUID.fromString(Fnb58Protocol.UUID_CCCD)

        private fun isFnb58Name(name: String): Boolean =
            name.contains("FNB58", ignoreCase = true)

        @SuppressLint("MissingPermission")
        suspend fun scanDevices(context: Context, durationMs: Long = 5000L): List<BleDeviceItem> {
            val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            val adapter = btManager?.adapter ?: return emptyList()
            if (!adapter.isEnabled) return emptyList()

            val found = ConcurrentHashMap<String, BleDeviceItem>()

            // Seed from bonded FNB58 devices
            try {
                for (dev in adapter.bondedDevices.orEmpty()) {
                    val addr = dev.address ?: continue
                    val name = dev.name.orEmpty()
                    if (isFnb58Name(name)) {
                        found[addr] = BleDeviceItem(name = name, address = addr)
                    }
                }
            } catch (_: SecurityException) {
            }

            val scanner = adapter.bluetoothLeScanner ?: return found.values.sortedBy { it.displayName }
            val callback = object : ScanCallback() {
                override fun onScanResult(callbackType: Int, result: ScanResult) {
                    val dev = result.device ?: return
                    val addr = dev.address ?: return
                    val name = result.scanRecord?.deviceName?.takeIf { it.isNotBlank() }
                        ?: dev.name.orEmpty()
                    if (isFnb58Name(name)) {
                        found[addr] = BleDeviceItem(name = name, address = addr, rssi = result.rssi)
                    }
                }
            }

            val settings = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .build()

            try {
                scanner.startScan(null, settings, callback)
                delay(durationMs)
            } catch (_: SecurityException) {
            } finally {
                try {
                    scanner.stopScan(callback)
                } catch (_: Exception) {
                }
            }

            // Sort by strongest signal first, then by name/address
            return found.values.sortedWith(
                compareByDescending<BleDeviceItem> { it.rssi ?: Int.MIN_VALUE }
                    .thenBy { it.displayName }
            )
        }
    }
}
