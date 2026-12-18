package io.github.nich98.openfnb58.backend

import android.app.Application
import android.content.Context
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.nich98.openfnb58.export.SessionExporter
import io.github.nich98.openfnb58.model.BleDeviceItem
import io.github.nich98.openfnb58.model.DataRecord
import io.github.nich98.openfnb58.model.RangeStats
import io.github.nich98.openfnb58.model.TransportMode
import io.github.nich98.openfnb58.protocol.Fnb58Protocol
import io.github.nich98.openfnb58.transport.BaseTransport
import io.github.nich98.openfnb58.transport.BleTransport
import io.github.nich98.openfnb58.transport.TransportEvent
import io.github.nich98.openfnb58.transport.UsbTransport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

data class Fnb58UiState(
    val running: Boolean = false,
    val transportMode: TransportMode = TransportMode.BLE,
    val bleAddress: String = "",
    val sampleCount: Int = 0,
    val energyWh: Double = 0.0,
    val durationText: String = "00:00:00",
    val statusMessage: String = "Ready",
    val isError: Boolean = false,
    val liveVbus: Double = 0.0,
    val liveIbus: Double = 0.0,
    val livePower: Double = 0.0,
    val liveDp: Double = 0.0,
    val liveDn: Double = 0.0,
    val liveTemp: Double = Double.NaN,
    val windowSecs: Double = 10.0,
    val followMode: Boolean = true,
    val viewLeft: Double = 0.0,
    val selectionStart: Double = -1.0,
    val selectionEnd: Double = -1.0,
    val rangeStats: RangeStats? = null,
    val bleDevices: List<BleDeviceItem> = emptyList(),
    val isScanningBle: Boolean = false,
    val recordsVersion: Long = 0L
)

class Fnb58ViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _uiState = MutableStateFlow(
        Fnb58UiState(bleAddress = prefs.getString(KEY_LAST_BLE_MAC, "").orEmpty())
    )
    val uiState: StateFlow<Fnb58UiState> = _uiState.asStateFlow()

    private val recordsLock = Any()
    private val _readings = ArrayList<DataRecord>(1024)

    private var transport: BaseTransport? = null
    private var eventJob: Job? = null
    private var durationJob: Job? = null

    private var startTimeMs = -1L
    private var lastT = -1.0
    private var lastIbus = 0.0
    private var lastPower = 0.0
    private var energyWh = 0.0
    private var chargeAh = 0.0
    private var energyBase = 0.0
    private var lastUiEmitMs = 0L
    private var lastEmittedReading: Fnb58Protocol.DecodedReading? = null

    fun snapshotReadings(): List<DataRecord> = synchronized(recordsLock) {
        _readings.toList()
    }

    /**
     * Returns only records intersecting [tStart, tEnd] plus one neighbor on each side
     * so chart lines clip cleanly without copying the entire session.
     */
    fun getVisibleSlice(tStart: Double, tEnd: Double): List<DataRecord> = synchronized(recordsLock) {
        val size = _readings.size
        if (size == 0) return emptyList()
        val lo = lowerBound(_readings, tStart)
        val hi = upperBound(_readings, tEnd)
        val from = max(0, lo - 1)
        val to = min(size, hi + 1)
        if (from >= to) return emptyList()
        ArrayList(_readings.subList(from, to))
    }

    fun reportError(message: String) {
        _uiState.update { it.copy(statusMessage = message, isError = true) }
    }

    fun setTransportMode(mode: TransportMode) {
        if (_uiState.value.running) return
        _uiState.update { it.copy(transportMode = mode) }
    }

    fun setBleAddress(address: String) {
        val trimmed = address.trim()
        _uiState.update { it.copy(bleAddress = address) }
        if (trimmed.isNotEmpty()) {
            prefs.edit().putString(KEY_LAST_BLE_MAC, trimmed).apply()
        }
    }

    fun setWindowSecs(secs: Double) {
        _uiState.update { state ->
            val clamped = secs.coerceIn(1.0, MAX_WINDOW_SECS)
            val newViewLeft = if (state.followMode) {
                val maxT = synchronized(recordsLock) { _readings.lastOrNull()?.timestamp ?: 0.0 }
                max(0.0, maxT - clamped)
            } else {
                state.viewLeft
            }
            state.copy(windowSecs = clamped, viewLeft = newViewLeft)
        }
    }

    fun setFollowMode(follow: Boolean) {
        _uiState.update { state ->
            val newViewLeft = if (follow) {
                val maxT = synchronized(recordsLock) { _readings.lastOrNull()?.timestamp ?: 0.0 }
                max(0.0, maxT - state.windowSecs)
            } else {
                state.viewLeft
            }
            state.copy(followMode = follow, viewLeft = newViewLeft)
        }
    }

    fun updateView(viewLeft: Double, windowSecs: Double) {
        _uiState.update {
            it.copy(
                viewLeft = max(0.0, viewLeft),
                windowSecs = windowSecs.coerceIn(1.0, MAX_WINDOW_SECS),
                followMode = false
            )
        }
    }

    fun start() {
        val state = _uiState.value
        if (state.running) return

        cleanupTransport()

        synchronized(recordsLock) {
            _readings.clear()
        }
        energyWh = 0.0
        chargeAh = 0.0
        energyBase = 0.0
        startTimeMs = -1L
        lastT = -1.0
        lastIbus = 0.0
        lastPower = 0.0
        lastUiEmitMs = 0L
        lastEmittedReading = null

        val ctx = getApplication<Application>()
        val newTransport: BaseTransport = when (state.transportMode) {
            TransportMode.USB -> UsbTransport(ctx)
            TransportMode.BLE -> {
                val mac = state.bleAddress.trim()
                if (mac.isNotEmpty()) {
                    prefs.edit().putString(KEY_LAST_BLE_MAC, mac).apply()
                }
                BleTransport(ctx, mac)
            }
        }
        transport = newTransport

        eventJob = viewModelScope.launch {
            newTransport.events.collect { ev ->
                when (ev) {
                    is TransportEvent.Reading -> onReading(ev.data, ev.receivedAtMs)
                    is TransportEvent.Status -> _uiState.update {
                        it.copy(statusMessage = ev.message, isError = false)
                    }
                    is TransportEvent.Error -> {
                        _uiState.update {
                            it.copy(statusMessage = ev.message, isError = true)
                        }
                        stop(preserveError = true)
                    }
                }
            }
        }

        _uiState.update {
            it.copy(
                running = true,
                sampleCount = 0,
                energyWh = 0.0,
                durationText = "00:00:00",
                statusMessage = "Connecting…",
                isError = false,
                selectionStart = -1.0,
                selectionEnd = -1.0,
                rangeStats = null,
                viewLeft = 0.0,
                recordsVersion = it.recordsVersion + 1
            )
        }

        newTransport.start()
    }

    fun stop(preserveError: Boolean = false) {
        if (!_uiState.value.running) return

        durationJob?.cancel()
        durationJob = null
        cleanupTransport()

        val count: Int
        val lastRec: DataRecord?
        synchronized(recordsLock) {
            count = _readings.size
            lastRec = _readings.lastOrNull()
        }
        val finalReading = lastEmittedReading
        _uiState.update { state ->
            val newViewLeft = if (state.followMode && lastRec != null) {
                max(0.0, lastRec.timestamp - state.windowSecs)
            } else {
                state.viewLeft
            }
            state.copy(
                running = false,
                sampleCount = count,
                energyWh = energyWh - energyBase,
                durationText = if (lastRec != null) formatDuration(lastRec.timestamp.toLong()) else "00:00:00",
                liveVbus = finalReading?.vbus ?: state.liveVbus,
                liveIbus = finalReading?.ibus ?: state.liveIbus,
                livePower = finalReading?.power ?: state.livePower,
                liveDp = finalReading?.dp ?: state.liveDp,
                liveDn = finalReading?.dn ?: state.liveDn,
                liveTemp = finalReading?.temp ?: state.liveTemp,
                viewLeft = newViewLeft,
                recordsVersion = state.recordsVersion + 1,
                statusMessage = if (preserveError) {
                    state.statusMessage
                } else {
                    String.format(
                        Locale.US,
                        "Stopped — %d samples, %.2f mWh",
                        count,
                        energyWh * 1000.0
                    )
                },
                isError = if (preserveError) state.isError else false
            )
        }
    }

    private fun cleanupTransport() {
        durationJob?.cancel()
        durationJob = null
        eventJob?.cancel()
        eventJob = null
        transport?.stop()
        transport = null
    }

    private fun onReading(r: Fnb58Protocol.DecodedReading, receivedAtMs: Long) {
        val nowMs = if (receivedAtMs >= 0L) receivedAtMs else SystemClock.elapsedRealtime()
        if (startTimeMs < 0L) {
            startTimeMs = nowMs
            durationJob?.cancel()
            durationJob = viewModelScope.launch {
                while (isActive) {
                    val secs = max(0L, (SystemClock.elapsedRealtime() - startTimeMs) / 1000L)
                    _uiState.update { it.copy(durationText = formatDuration(secs)) }
                    delay(1000L)
                }
            }
        }
        val rawT = max(0.0, (nowMs - startTimeMs) / 1000.0)
        val t = if (lastT >= 0.0) max(lastT, rawT) else rawT

        if (lastT >= 0.0) {
            val dt = t - lastT
            if (dt > 0.0 && dt < 10.0) {
                energyWh += 0.5 * (r.power + lastPower) * dt / 3600.0
                chargeAh += 0.5 * (r.ibus + lastIbus) * dt / 3600.0
            }
        }
        lastT = t
        lastIbus = r.ibus
        lastPower = r.power
        lastEmittedReading = r

        val rec = DataRecord(
            timestamp = t,
            vbus = r.vbus,
            ibus = r.ibus,
            power = r.power,
            dp = r.dp,
            dn = r.dn,
            temp = r.temp,
            energyCum = energyWh,
            chargeCum = chargeAh
        )

        val count: Int
        synchronized(recordsLock) {
            _readings.add(rec)
            count = _readings.size
        }

        val uiNow = SystemClock.elapsedRealtime()
        if (count == 1 || uiNow - lastUiEmitMs >= UI_UPDATE_INTERVAL_MS) {
            lastUiEmitMs = uiNow
            _uiState.update { state ->
                val newViewLeft = if (state.followMode) {
                    max(0.0, t - state.windowSecs)
                } else {
                    state.viewLeft
                }
                state.copy(
                    sampleCount = count,
                    energyWh = energyWh - energyBase,
                    liveVbus = r.vbus,
                    liveIbus = r.ibus,
                    livePower = r.power,
                    liveDp = r.dp,
                    liveDn = r.dn,
                    liveTemp = r.temp,
                    viewLeft = newViewLeft,
                    recordsVersion = state.recordsVersion + 1
                )
            }
        }
    }

    fun resetEnergy() {
        energyBase = energyWh
        _uiState.update {
            it.copy(
                energyWh = 0.0,
                statusMessage = "Energy marker set",
                isError = false
            )
        }
    }

    fun sendTrigger(protoId: Int, voltageMv: Int) {
        val active = transport ?: run {
            reportError("Not connected — trigger not sent")
            return
        }
        val cmd = if (_uiState.value.transportMode == TransportMode.USB) {
            Fnb58Protocol.buildUsbTriggerCommand(protoId, voltageMv)
        } else {
            Fnb58Protocol.buildTriggerCommand(protoId, voltageMv)
        }
        if (!active.sendCommand(cmd)) {
            reportError("Not connected — trigger not sent")
            return
        }
        val protoName = Fnb58Protocol.allProtocols().firstOrNull { it.id == protoId }?.name
            ?: "proto $protoId"
        _uiState.update {
            it.copy(
                statusMessage = String.format(
                    Locale.US,
                    "Trigger sent: %s @ %.1f V",
                    protoName,
                    voltageMv / 1000.0
                ),
                isError = false
            )
        }
    }

    fun releaseTrigger() {
        val active = transport ?: run {
            reportError("Not connected — trigger release not sent")
            return
        }
        val cmd = if (_uiState.value.transportMode == TransportMode.USB) {
            Fnb58Protocol.buildUsbReleaseCommand()
        } else {
            Fnb58Protocol.buildReleaseCommand()
        }
        if (!active.sendCommand(cmd)) {
            reportError("Not connected — trigger release not sent")
            return
        }
        _uiState.update {
            it.copy(statusMessage = "Trigger released", isError = false)
        }
    }

    fun scanBleDevices() {
        if (_uiState.value.isScanningBle) return
        _uiState.update {
            it.copy(
                isScanningBle = true,
                statusMessage = "Scanning for BLE devices (5 s)…",
                isError = false
            )
        }
        viewModelScope.launch {
            val devices = withContext(Dispatchers.IO) {
                BleTransport.scanDevices(getApplication(), 5000L)
            }
            _uiState.update { state ->
                state.copy(
                    isScanningBle = false,
                    bleDevices = devices,
                    statusMessage = if (devices.isEmpty()) {
                        "No FNB58 devices found. Make sure FNB58 is powered on."
                    } else {
                        "Found ${devices.size} FNB58 device(s)"
                    },
                    isError = false
                )
            }
        }
    }

    fun measureRange(tStartRaw: Double, tEndRaw: Double) {
        val tStart = min(tStartRaw, tEndRaw)
        val tEnd = max(tStartRaw, tEndRaw)
        if (tEnd - tStart < 0.05) return

        val stats = synchronized(recordsLock) {
            computeRangeStats(_readings, tStart, tEnd)
        }
        _uiState.update {
            it.copy(
                selectionStart = tStart,
                selectionEnd = tEnd,
                rangeStats = stats
            )
        }
    }

    fun clearMeasurement() {
        _uiState.update {
            it.copy(
                selectionStart = -1.0,
                selectionEnd = -1.0,
                rangeStats = null
            )
        }
    }

    fun exportCsv(outputStream: OutputStream, fileName: String) {
        val snapshot = snapshotReadings()
        if (snapshot.isEmpty()) {
            try {
                outputStream.close()
            } catch (_: Exception) {
            }
            _uiState.update { it.copy(statusMessage = "No data to export.", isError = false) }
            return
        }
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    SessionExporter.writeCsv(snapshot, outputStream)
                }
                _uiState.update {
                    it.copy(statusMessage = "CSV saved → $fileName", isError = false)
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(statusMessage = "CSV export failed: ${e.message}", isError = true)
                }
            }
        }
    }

    fun exportExcel(outputStream: OutputStream, fileName: String) {
        val snapshot = snapshotReadings()
        if (snapshot.isEmpty()) {
            try {
                outputStream.close()
            } catch (_: Exception) {
            }
            _uiState.update { it.copy(statusMessage = "No data to export.", isError = false) }
            return
        }
        val totalE = energyWh
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    SessionExporter.writeXlsx(snapshot, totalE, outputStream)
                }
                _uiState.update {
                    it.copy(statusMessage = "Excel saved → $fileName", isError = false)
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(statusMessage = "Excel export failed: ${e.message}", isError = true)
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        cleanupTransport()
    }

    companion object {
        private const val PREFS_NAME = "openfnb58_prefs"
        private const val KEY_LAST_BLE_MAC = "last_ble_mac"
        private const val MAX_WINDOW_SECS = 3600.0
        private const val UI_UPDATE_INTERVAL_MS = 50L // ~20 Hz UI updates

        /** First index whose timestamp >= target. */
        internal fun lowerBound(records: List<DataRecord>, target: Double): Int {
            var lo = 0
            var hi = records.size
            while (lo < hi) {
                val mid = (lo + hi) ushr 1
                if (records[mid].timestamp < target) {
                    lo = mid + 1
                } else {
                    hi = mid
                }
            }
            return lo
        }

        /** First index whose timestamp > target. */
        internal fun upperBound(records: List<DataRecord>, target: Double): Int {
            var lo = 0
            var hi = records.size
            while (lo < hi) {
                val mid = (lo + hi) ushr 1
                if (records[mid].timestamp <= target) {
                    lo = mid + 1
                } else {
                    hi = mid
                }
            }
            return lo
        }

        fun computeRangeStats(
            records: List<DataRecord>,
            tStartRaw: Double,
            tEndRaw: Double
        ): RangeStats {
            val tStart = min(tStartRaw, tEndRaw)
            val tEnd = max(tStartRaw, tEndRaw)
            val fromIdx = lowerBound(records, tStart)
            val toIdx = upperBound(records, tEnd)

            var sumVbus = 0.0
            var sumIbus = 0.0
            var sumPower = 0.0
            var peakVbus = 0.0
            var peakIbus = 0.0
            var peakPower = 0.0
            var minTemp = Double.POSITIVE_INFINITY
            var maxTemp = Double.NEGATIVE_INFINITY
            var energyStart = -1.0
            var energyEnd = -1.0
            var chargeStart = -1.0
            var chargeEnd = -1.0
            var hasChargeData = false
            var count = 0

            for (idx in fromIdx until toIdx) {
                val rec = records[idx]
                sumVbus += rec.vbus
                sumIbus += rec.ibus
                sumPower += rec.power
                peakVbus = max(peakVbus, rec.vbus)
                peakIbus = max(peakIbus, rec.ibus)
                peakPower = max(peakPower, rec.power)
                if (rec.temp.isFinite()) {
                    minTemp = min(minTemp, rec.temp)
                    maxTemp = max(maxTemp, rec.temp)
                }
                if (energyStart < 0) {
                    energyStart = rec.energyCum
                    chargeStart = rec.chargeCum
                }
                energyEnd = rec.energyCum
                chargeEnd = rec.chargeCum
                if (rec.chargeCum > 0.0) hasChargeData = true
                count++
            }

            if (count == 0) {
                return RangeStats(
                    tStart = tStart,
                    tEnd = tEnd,
                    sampleCount = 0,
                    duration = tEnd - tStart
                )
            }

            val meanV = sumVbus / count
            val dE = max(0.0, energyEnd - energyStart)
            val mAh = if (hasChargeData) {
                max(0.0, chargeEnd - chargeStart) * 1000.0
            } else if (meanV > 0.01) {
                dE * 1000.0 / meanV
            } else {
                0.0
            }

            return RangeStats(
                tStart = tStart,
                tEnd = tEnd,
                sampleCount = count,
                duration = tEnd - tStart,
                meanVbus = meanV,
                meanIbus = sumIbus / count,
                meanPower = sumPower / count,
                peakVbus = peakVbus,
                peakIbus = peakIbus,
                peakPower = peakPower,
                energyWh = dE,
                energyMWh = dE * 1000.0,
                energyMAh = mAh,
                minTemp = if (minTemp.isFinite()) minTemp else null,
                maxTemp = if (maxTemp.isFinite()) maxTemp else null
            )
        }

        fun formatDuration(secs: Long): String {
            val s = max(0L, secs)
            return String.format(
                Locale.US,
                "%02d:%02d:%02d",
                s / 3600L,
                (s % 3600L) / 60L,
                s % 60L
            )
        }
    }
}
