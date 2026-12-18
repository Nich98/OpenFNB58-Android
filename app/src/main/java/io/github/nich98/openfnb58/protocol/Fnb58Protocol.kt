package io.github.nich98.openfnb58.protocol

import io.github.nich98.openfnb58.model.ProtocolInfo

/**
 * FNIRSI FNB58 USB HID & Bluetooth LE protocol constants, decoders,
 * and fast-charge trigger command builders.
 */
object Fnb58Protocol {

    const val FNB58_VID = 0x2E3C
    const val FNB58_PID = 0x5558

    // BLE Service & Characteristic UUIDs
    const val UUID_SVC_NOTIFY = "0000ffe0-0000-1000-8000-00805f9b34fb"
    const val UUID_SVC_WRITE  = "0000ffe5-0000-1000-8000-00805f9b34fb"
    const val UUID_NOTIFY     = "0000ffe4-0000-1000-8000-00805f9b34fb"
    const val UUID_WRITE      = "0000ffe9-0000-1000-8000-00805f9b34fb"
    const val UUID_CCCD       = "00002902-0000-1000-8000-00805f9b34fb"

    private const val USB_SAMPLES_PER_PACKET = 4
    private const val USB_SAMPLE_STRIDE = 15
    private const val MAX_BLE_PENDING_BYTES = 256

    // Initialize USB HID stream and poll readings
    val CMD_INIT1: ByteArray = buildUsbCmd(0x81)
    val CMD_INIT2: ByteArray = buildUsbCmd(0x82)
    val CMD_POLL: ByteArray = buildUsbCmd(0x83)

    // Wake up device and start BLE stream
    val BLE_INIT1: ByteArray = byteArrayOf(0xAA.toByte(), 0x81.toByte(), 0x00, 0xF4.toByte())
    val BLE_INIT2: ByteArray = byteArrayOf(0xAA.toByte(), 0x82.toByte(), 0x00, 0xA7.toByte())

    private val PKT_LENS = intArrayOf(0, 0, 0, 14, 12, 7, 6, 4, 17)

    data class DecodedReading(
        val vbus: Double,
        val ibus: Double,
        val power: Double,
        val dp: Double,
        val dn: Double,
        val temp: Double
    )

    class BleStreamState {
        var lastDp: Double = 0.0
        var lastDn: Double = 0.0
        var hasDp: Boolean = false
        var lastTemp: Double = 0.0
        var hasTemp: Boolean = false
        internal var pending: ByteArray = ByteArray(0)

        fun reset() {
            lastDp = 0.0
            lastDn = 0.0
            hasDp = false
            lastTemp = 0.0
            hasTemp = false
            pending = ByteArray(0)
        }
    }

    /**
     * FNB58 USB HID CRC-8 (poly=0x39, init=0x42, refin=false, refout=false, xorout=0x00).
     * For a 64-byte USB HID frame, compute over bytes [1..62] and compare against byte [63].
     */
    fun crc8Fnb58(data: ByteArray, offset: Int = 0, length: Int = data.size - offset): Int {
        var crc = 0x42
        val end = offset + length
        for (i in offset until end) {
            crc = crc xor (data[i].toInt() and 0xFF)
            for (bit in 0 until 8) {
                crc = if ((crc and 0x80) != 0) {
                    ((crc shl 1) xor 0x39) and 0xFF
                } else {
                    (crc shl 1) and 0xFF
                }
            }
        }
        return crc and 0xFF
    }

    fun validateUsbPacketCrc(buf: ByteArray): Boolean {
        if (buf.size < 64) return false
        val expected = crc8Fnb58(buf, 1, 62)
        val actual = buf[63].toInt() and 0xFF
        return expected == actual
    }

    /**
     * Decodes a single sample (offset 2) from a USB HID 0xAA 0x04 packet.
     * For full 4-sample decoding with CRC validation, use [decodeUsbPacketSamples].
     */
    fun decodeUsbPacket(buf: ByteArray): DecodedReading? {
        if (buf.size < 17) return null
        if ((buf[0].toInt() and 0xFF) != 0xAA || (buf[1].toInt() and 0xFF) != 0x04) return null
        return decodeUsbSampleAt(buf, 2)
    }

    /**
     * Decodes all 4 samples (15 bytes each) from a 64-byte USB HID 0xAA 0x04 packet.
     */
    fun decodeUsbPacketSamples(buf: ByteArray, verifyCrc: Boolean = true): List<DecodedReading> {
        if (buf.size < 64) return emptyList()
        if ((buf[0].toInt() and 0xFF) != 0xAA || (buf[1].toInt() and 0xFF) != 0x04) {
            return emptyList()
        }
        if (verifyCrc && !validateUsbPacketCrc(buf)) return emptyList()

        val samples = ArrayList<DecodedReading>(USB_SAMPLES_PER_PACKET)
        for (idx in 0 until USB_SAMPLES_PER_PACKET) {
            val off = 2 + USB_SAMPLE_STRIDE * idx
            samples.add(decodeUsbSampleAt(buf, off))
        }
        return samples
    }

    private fun decodeUsbSampleAt(buf: ByteArray, off: Int): DecodedReading {
        val vbus = u32le(buf, off + 0) / 100000.0
        val ibus = u32le(buf, off + 4) / 100000.0
        val dp = u16le(buf, off + 8) / 1000.0
        val dn = u16le(buf, off + 10) / 1000.0
        val temp = u16le(buf, off + 13) / 10.0

        return DecodedReading(
            vbus = vbus,
            ibus = ibus,
            power = vbus * ibus,
            dp = dp,
            dn = dn,
            temp = temp
        )
    }

    fun parseBlePacket(chunk: ByteArray, state: BleStreamState): List<DecodedReading> {
        val combined = if (state.pending.isEmpty()) {
            chunk
        } else {
            ByteArray(state.pending.size + chunk.size).also { out ->
                System.arraycopy(state.pending, 0, out, 0, state.pending.size)
                System.arraycopy(chunk, 0, out, state.pending.size, chunk.size)
            }
        }
        state.pending = ByteArray(0)

        val readings = mutableListOf<DecodedReading>()
        var i = 0
        val len = combined.size

        while (i < len) {
            if ((combined[i].toInt() and 0xFF) != 0xAA) {
                i++
                continue
            }
            if (i + 2 >= len) {
                savePending(state, combined, i)
                break
            }

            val ptype = combined[i + 1].toInt() and 0xFF
            val dlen = combined[i + 2].toInt() and 0xFF
            if (ptype < 3 || ptype > 8 || dlen != PKT_LENS[ptype]) {
                i++
                continue
            }
            val frameLen = dlen + 4
            if (i + frameLen > len) {
                savePending(state, combined, i)
                break
            }

            val p = i + 3
            when (ptype) {
                0x07 -> {
                    val vbus = u16le(combined, p) / 1000.0
                    val ibus = u16le(combined, p + 2) / 1000.0
                    readings.add(
                        DecodedReading(
                            vbus = vbus,
                            ibus = ibus,
                            power = vbus * ibus,
                            dp = if (state.hasDp) state.lastDp else Double.NaN,
                            dn = if (state.hasDp) state.lastDn else Double.NaN,
                            temp = if (state.hasTemp) state.lastTemp else Double.NaN
                        )
                    )
                }
                0x05 -> {
                    state.lastTemp = u16le(combined, p + 5) / 10.0
                    state.hasTemp = true
                }
                0x06 -> {
                    state.lastDp = u16le(combined, p) / 1000.0
                    state.lastDn = u16le(combined, p + 2) / 1000.0
                    state.hasDp = true
                }
            }
            i += frameLen
        }
        return readings
    }

    private fun savePending(state: BleStreamState, data: ByteArray, startIdx: Int) {
        val rem = data.size - startIdx
        if (rem in 1..MAX_BLE_PENDING_BYTES) {
            state.pending = data.copyOfRange(startIdx, data.size)
        } else {
            state.pending = ByteArray(0)
        }
    }

    fun allProtocols(): List<ProtocolInfo> = listOf(
        ProtocolInfo(0, "QC 2.0", 5000, listOf(5000, 9000, 12000, 20000)),
        ProtocolInfo(
            id = 1,
            name = "QC 3.0",
            defaultVoltageMv = 5000,
            voltagesMv = (3000..20000 step 200).toList()
        ),
        ProtocolInfo(2, "FCP", 5000, listOf(5000, 9000, 12000)),
        ProtocolInfo(3, "AFC", 5000, listOf(5000, 9000, 12000))
    )

    fun crc16XmodemLow(data: ByteArray, offset: Int = 0, length: Int = data.size): Int {
        var crc = 0x0000
        for (i in offset until offset + length) {
            val b = data[i].toInt() and 0xFF
            for (bit in 0 until 8) {
                val bitVal = (b ushr (7 - bit)) and 1
                val c15 = (crc ushr 15) and 1
                crc = (crc shl 1) and 0xFFFF
                if ((c15 xor bitVal) != 0) {
                    crc = (crc xor 0x1021) and 0xFFFF
                }
            }
        }
        return crc and 0xFF
    }

    fun buildUsbCmd(cmdByte: Int, payload: ByteArray? = null): ByteArray {
        val out = ByteArray(64)
        out[0] = 0xAA.toByte()
        out[1] = cmdByte.toByte()
        if (payload != null && payload.isNotEmpty()) {
            val copyLen = minOf(payload.size, 61)
            System.arraycopy(payload, 0, out, 2, copyLen)
        }
        out[63] = crc8Fnb58(out, 1, 62).toByte()
        return out
    }

    /**
     * Builds a 64-byte USB HID trigger command with CRC-8 following upstream OpenFNB58
     * (cmd 0x85, 10 mV voltage units). Note: derived from reverse engineering upstream;
     * verify on a real QC/FCP/AFC charger before relying on USB trigger mode.
     */
    fun buildUsbTriggerCommand(protoId: Int, voltageMv: Int): ByteArray {
        val usbProtoId = when (protoId) {
            0 -> when (voltageMv) { // QC 2.0
                5000 -> 1
                9000 -> 2
                12000 -> 3
                20000 -> 4
                else -> 1
            }
            1 -> 5  // QC 3.0
            2 -> 8  // Huawei FCP
            3 -> 11 // Samsung AFC
            else -> protoId
        }
        val v10 = (voltageMv / 10).coerceIn(0, 0xFFFF)
        val payload = byteArrayOf(
            usbProtoId.toByte(),
            (v10 and 0xFF).toByte(),
            ((v10 ushr 8) and 0xFF).toByte()
        )
        return buildUsbCmd(0x85, payload)
    }

    /** Builds a 64-byte USB HID trigger release command (cmd 0x86, CRC-8). */
    fun buildUsbReleaseCommand(): ByteArray = buildUsbCmd(0x86, null)

    fun buildBleCmd(cmdByte: Int, payload: ByteArray? = null): ByteArray {
        val len = payload?.size ?: 0
        val out = ByteArray(len + 4)
        out[0] = 0xAA.toByte()
        out[1] = cmdByte.toByte()
        out[2] = len.toByte()
        if (payload != null && len > 0) {
            System.arraycopy(payload, 0, out, 3, len)
        }
        out[out.size - 1] = crc16XmodemLow(out, 0, out.size - 1).toByte()
        return out
    }

    // Start fast-charge trigger for selected protocol and voltage (BLE format)
    fun buildTriggerCommand(protoId: Int, voltageMv: Int): ByteArray {
        val payload = byteArrayOf(
            protoId.toByte(),
            (voltageMv and 0xFF).toByte(),
            ((voltageMv ushr 8) and 0xFF).toByte()
        )
        return buildBleCmd(0x86, payload)
    }

    // Stop active fast-charge trigger (BLE format)
    fun buildReleaseCommand(): ByteArray = buildBleCmd(0x87, null)

    private fun u32le(buf: ByteArray, i: Int): Long {
        return (buf[i].toLong() and 0xFF) or
            ((buf[i + 1].toLong() and 0xFF) shl 8) or
            ((buf[i + 2].toLong() and 0xFF) shl 16) or
            ((buf[i + 3].toLong() and 0xFF) shl 24)
    }

    private fun u16le(buf: ByteArray, i: Int): Int {
        return (buf[i].toInt() and 0xFF) or
            ((buf[i + 1].toInt() and 0xFF) shl 8)
    }
}
