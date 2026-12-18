package io.github.nich98.openfnb58.model

enum class TransportMode {
    BLE,
    USB
}

data class DataRecord(
    val timestamp: Double,          // seconds since session start
    val vbus: Double,               // V
    val ibus: Double,               // A
    val power: Double,              // W
    val dp: Double = Double.NaN,    // V
    val dn: Double = Double.NaN,    // V
    val temp: Double = Double.NaN,  // °C
    val energyCum: Double = 0.0,    // Wh, running cumulative sum
    val chargeCum: Double = 0.0     // Ah, running cumulative sum (trapezoidal I·dt)
)

data class RangeStats(
    val tStart: Double,
    val tEnd: Double,
    val sampleCount: Int,
    val duration: Double,
    val meanVbus: Double = 0.0,
    val meanIbus: Double = 0.0,
    val meanPower: Double = 0.0,
    val peakVbus: Double = 0.0,
    val peakIbus: Double = 0.0,
    val peakPower: Double = 0.0,
    val energyWh: Double = 0.0,
    val energyMWh: Double = 0.0,
    val energyMAh: Double = 0.0,
    val minTemp: Double? = null,
    val maxTemp: Double? = null
)

data class ProtocolInfo(
    val id: Int,
    val name: String,
    val defaultVoltageMv: Int,
    val voltagesMv: List<Int>
)

data class BleDeviceItem(
    val name: String,
    val address: String,
    val rssi: Int? = null
) {
    val displayName: String
        get() = if (name.isBlank()) address else "$name ($address)"
}
