package io.github.nich98.openfnb58.transport

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.SystemClock
import io.github.nich98.openfnb58.protocol.Fnb58Protocol
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean

class UsbTransport(private val context: Context) : BaseTransport {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _events = MutableSharedFlow<TransportEvent>(
        extraBufferCapacity = 512,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    override val events: Flow<TransportEvent> = _events.asSharedFlow()

    private val stopRequested = AtomicBoolean(false)
    private var workerJob: Job? = null

    private val devLock = Any()
    private val outWriteMutex = Mutex()
    private var connection: UsbDeviceConnection? = null
    private var claimedInterface: UsbInterface? = null
    private var outEndpoint: UsbEndpoint? = null

    override fun start() {
        stopRequested.set(false)
        workerJob = scope.launch {
            runUsbLoop()
        }
    }

    override fun stop() {
        stopRequested.set(true)
        workerJob?.cancel()
        workerJob = null
        closeDevice()
        scope.cancel()
    }

    override fun sendCommand(cmd: ByteArray): Boolean {
        val pair = synchronized(devLock) {
            val conn = connection
            val ep = outEndpoint
            if (conn != null && ep != null) conn to ep else null
        } ?: return false
        val copy = cmd.copyOf()
        scope.launch {
            sendHidCmd(pair.first, pair.second, copy)
        }
        return true
    }

    private suspend fun runUsbLoop() {
        val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager
        if (usbManager == null) {
            _events.tryEmit(TransportEvent.Error("USB Host service not available on this device."))
            return
        }

        _events.tryEmit(TransportEvent.Status("Waiting for FNB58 USB device…"))

        var device: UsbDevice? = null
        for (i in 0 until 150) {
            if (stopRequested.get() || !scope.isActive) return
            device = findFnb58Device(usbManager)
            if (device != null) break
            delay(100)
        }

        if (device == null) {
            _events.tryEmit(
                TransportEvent.Error(
                    "FNB58 USB device not found (VID=2e3c PID=5558). Is it connected via OTG?"
                )
            )
            return
        }

        if (!usbManager.hasPermission(device)) {
            _events.tryEmit(TransportEvent.Status("Requesting USB permission…"))
            val granted = requestUsbPermission(usbManager, device)
            if (!granted) {
                _events.tryEmit(TransportEvent.Error("USB permission denied by user."))
                return
            }
        }

        val endpoints = selectHidInterface(device)
        if (endpoints == null) {
            _events.tryEmit(TransportEvent.Error("FNB58 HID interface/endpoints not found."))
            return
        }

        val (intf, inEp, outEp) = endpoints
        val conn = usbManager.openDevice(device)
        if (conn == null) {
            _events.tryEmit(TransportEvent.Error("Failed to open FNB58 USB device."))
            return
        }

        if (!conn.claimInterface(intf, true)) {
            conn.close()
            _events.tryEmit(TransportEvent.Error("Failed to claim FNB58 HID interface."))
            return
        }

        try {
            // Drain stale packets
            val drainBuf = ByteArray(64)
            while (conn.bulkTransfer(inEp, drainBuf, drainBuf.size, 20) > 0) {
                if (stopRequested.get()) return
            }

            // Init sequence
            val ok1 = sendHidCmd(conn, outEp, Fnb58Protocol.CMD_INIT1)
            delay(50)
            val ok2 = sendHidCmd(conn, outEp, Fnb58Protocol.CMD_INIT2)
            delay(50)
            val ok3 = sendHidCmd(conn, outEp, Fnb58Protocol.CMD_INIT2)
            if (!ok1 || !ok2 || !ok3) {
                _events.tryEmit(TransportEvent.Error("Failed to initialize FNB58 USB stream."))
                return
            }

            synchronized(devLock) {
                connection = conn
                claimedInterface = intf
                outEndpoint = outEp
            }
            _events.tryEmit(TransportEvent.Status(""))

            var lastPollMs = SystemClock.elapsedRealtime()
            var lastSampleMs = -1L
            val rbuf = ByteArray(64)

            while (!stopRequested.get() && scope.isActive) {
                val n = conn.bulkTransfer(inEp, rbuf, rbuf.size, 200)
                if (n < 0) {
                    // Timeout on Android bulkTransfer returns -1; check if device still attached
                    if (findFnb58Device(usbManager) == null) {
                        _events.tryEmit(TransportEvent.Error("USB HID read error — device disconnected?"))
                        break
                    }
                }

                val now = SystemClock.elapsedRealtime()
                if (now - lastPollMs >= POLL_INTERVAL_MS) {
                    sendHidCmd(conn, outEp, Fnb58Protocol.CMD_POLL)
                    lastPollMs = now
                }

                if (n >= 64) {
                    val samples = Fnb58Protocol.decodeUsbPacketSamples(rbuf, verifyCrc = true)
                    if (samples.isNotEmpty()) {
                        val spanMs = (samples.size - 1) * SAMPLE_PERIOD_MS
                        val earliest = if (lastSampleMs >= 0L) {
                            maxOf(now - spanMs, lastSampleMs + SAMPLE_PERIOD_MS)
                        } else {
                            now - spanMs
                        }
                        val baseMs = minOf(earliest, now)
                        for (idx in samples.indices) {
                            val ts = if (lastSampleMs >= 0L) {
                                maxOf(lastSampleMs, minOf(baseMs + idx * SAMPLE_PERIOD_MS, now))
                            } else {
                                minOf(baseMs + idx * SAMPLE_PERIOD_MS, now)
                            }
                            lastSampleMs = ts
                            _events.tryEmit(TransportEvent.Reading(samples[idx], ts))
                        }
                    }
                }
            }
        } finally {
            synchronized(devLock) {
                if (connection === conn) {
                    connection = null
                    claimedInterface = null
                    outEndpoint = null
                }
            }
            try {
                conn.releaseInterface(intf)
            } catch (_: Exception) {
            }
            try {
                conn.close()
            } catch (_: Exception) {
            }
        }
    }

    private fun closeDevice() {
        synchronized(devLock) {
            try {
                claimedInterface?.let { connection?.releaseInterface(it) }
            } catch (_: Exception) {
            }
            try {
                connection?.close()
            } catch (_: Exception) {
            }
            connection = null
            claimedInterface = null
            outEndpoint = null
        }
    }

    private suspend fun sendHidCmd(
        conn: UsbDeviceConnection,
        ep: UsbEndpoint,
        cmd: ByteArray
    ): Boolean {
        val buf = if (cmd.size == 64) cmd else cmd.copyOf(64)
        for (retry in 0 until 5) {
            if (stopRequested.get() || !currentCoroutineContext().isActive) return false
            val written = outWriteMutex.withLock {
                if (stopRequested.get() || synchronized(devLock) { connection !== conn && connection != null }) {
                    -1
                } else {
                    conn.bulkTransfer(ep, buf, buf.size, 500)
                }
            }
            if (written > 0) return true
            delay(150L)
        }
        return false
    }

    private fun findFnb58Device(usbManager: UsbManager): UsbDevice? {
        return usbManager.deviceList.values.firstOrNull { dev ->
            dev.vendorId == Fnb58Protocol.FNB58_VID && dev.productId == Fnb58Protocol.FNB58_PID
        }
    }

    private data class HidSelection(
        val intf: UsbInterface,
        val inEp: UsbEndpoint,
        val outEp: UsbEndpoint
    )

    private fun selectHidInterface(device: UsbDevice): HidSelection? {
        val candidates = (0 until device.interfaceCount).map { device.getInterface(it) }
        // Prefer HID interface (specifically interface #3 if present, else any HID with IN+OUT)
        val sorted = candidates.sortedByDescending { intf ->
            var score = 0
            if (intf.interfaceClass == UsbConstants.USB_CLASS_HID) score += 10
            if (intf.id == 3) score += 5
            score
        }
        for (intf in sorted) {
            var inEp: UsbEndpoint? = null
            var outEp: UsbEndpoint? = null
            for (i in 0 until intf.endpointCount) {
                val ep = intf.getEndpoint(i)
                if (ep.direction == UsbConstants.USB_DIR_IN && inEp == null) {
                    inEp = ep
                } else if (ep.direction == UsbConstants.USB_DIR_OUT && outEp == null) {
                    outEp = ep
                }
            }
            if (inEp != null && outEp != null) {
                return HidSelection(intf, inEp, outEp)
            }
        }
        return null
    }

    private suspend fun requestUsbPermission(usbManager: UsbManager, device: UsbDevice): Boolean {
        val deferred = CompletableDeferred<Boolean>()
        val action = "${context.packageName}.USB_PERMISSION"

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                if (intent.action != action) return
                val extraDev: UsbDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
                }
                if (extraDev != null && extraDev.deviceId != device.deviceId) return
                val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                deferred.complete(granted)
            }
        }

        val filter = IntentFilter(action)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            context.registerReceiver(receiver, filter)
        }

        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val intent = Intent(action).apply { setPackage(context.packageName) }
        val pendingIntent = PendingIntent.getBroadcast(context, 0, intent, flags)
        usbManager.requestPermission(device, pendingIntent)

        return try {
            withTimeoutOrNull(30_000L) { deferred.await() } ?: false
        } finally {
            try {
                context.unregisterReceiver(receiver)
            } catch (_: Exception) {
            }
        }
    }

    companion object {
        private const val POLL_INTERVAL_MS = 900L
        private const val SAMPLE_PERIOD_MS = 10L // 100 Hz (4 samples per USB HID packet)
    }
}
