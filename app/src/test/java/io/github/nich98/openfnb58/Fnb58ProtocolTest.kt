package io.github.nich98.openfnb58

import io.github.nich98.openfnb58.backend.Fnb58ViewModel
import io.github.nich98.openfnb58.export.SessionExporter
import io.github.nich98.openfnb58.model.DataRecord
import io.github.nich98.openfnb58.protocol.Fnb58Protocol
import io.github.nich98.openfnb58.ui.formatMenuWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

class Fnb58ProtocolTest {

    private fun writeSample(buf: ByteArray, off: Int, vbusMv100: Int, ibusMa100: Int, dpMv: Int, dnMv: Int, tempD10: Int) {
        buf[off + 0] = (vbusMv100 and 0xFF).toByte()
        buf[off + 1] = ((vbusMv100 ushr 8) and 0xFF).toByte()
        buf[off + 2] = ((vbusMv100 ushr 16) and 0xFF).toByte()
        buf[off + 3] = ((vbusMv100 ushr 24) and 0xFF).toByte()
        buf[off + 4] = (ibusMa100 and 0xFF).toByte()
        buf[off + 5] = ((ibusMa100 ushr 8) and 0xFF).toByte()
        buf[off + 6] = ((ibusMa100 ushr 16) and 0xFF).toByte()
        buf[off + 7] = ((ibusMa100 ushr 24) and 0xFF).toByte()
        buf[off + 8] = (dpMv and 0xFF).toByte()
        buf[off + 9] = ((dpMv ushr 8) and 0xFF).toByte()
        buf[off + 10] = (dnMv and 0xFF).toByte()
        buf[off + 11] = ((dnMv ushr 8) and 0xFF).toByte()
        buf[off + 13] = (tempD10 and 0xFF).toByte()
        buf[off + 14] = ((tempD10 ushr 8) and 0xFF).toByte()
    }

    @Test
    fun usbInitCommands_matchKnownCrc8() {
        assertEquals(0x8E.toByte(), Fnb58Protocol.CMD_INIT1[63])
        assertEquals(0x96.toByte(), Fnb58Protocol.CMD_INIT2[63])
        assertEquals(0x9E.toByte(), Fnb58Protocol.CMD_POLL[63])
        assertTrue(Fnb58Protocol.validateUsbPacketCrc(Fnb58Protocol.CMD_INIT1))
        assertTrue(Fnb58Protocol.validateUsbPacketCrc(Fnb58Protocol.CMD_INIT2))
        assertTrue(Fnb58Protocol.validateUsbPacketCrc(Fnb58Protocol.CMD_POLL))
    }

    @Test
    fun decodeUsbPacket_validReading() {
        val buf = ByteArray(64)
        buf[0] = 0xAA.toByte()
        buf[1] = 0x04.toByte()
        writeSample(buf, 2, 512345, 150000, 600, 0, 285)

        val decoded = Fnb58Protocol.decodeUsbPacket(buf)
        assertNotNull(decoded)
        assertEquals(5.12345, decoded!!.vbus, 1e-5)
        assertEquals(1.5, decoded.ibus, 1e-5)
        assertEquals(5.12345 * 1.5, decoded.power, 1e-5)
        assertEquals(0.6, decoded.dp, 1e-3)
        assertEquals(0.0, decoded.dn, 1e-3)
        assertEquals(28.5, decoded.temp, 1e-1)
    }

    @Test
    fun decodeUsbPacketSamples_decodesAllFourAndValidatesCrc() {
        val buf = ByteArray(64)
        buf[0] = 0xAA.toByte()
        buf[1] = 0x04.toByte()
        for (i in 0 until 4) {
            writeSample(buf, 2 + i * 15, (5 + i) * 100000, (1 + i) * 50000, 600, 0, 250 + i * 10)
        }
        buf[63] = Fnb58Protocol.crc8Fnb58(buf, 1, 62).toByte()

        val samples = Fnb58Protocol.decodeUsbPacketSamples(buf, verifyCrc = true)
        assertEquals(4, samples.size)
        assertEquals(5.0, samples[0].vbus, 1e-5)
        assertEquals(0.5, samples[0].ibus, 1e-5)
        assertEquals(8.0, samples[3].vbus, 1e-5)
        assertEquals(2.0, samples[3].ibus, 1e-5)
        assertEquals(28.0, samples[3].temp, 1e-1)

        // Corrupt CRC must be rejected
        buf[63] = (buf[63].toInt() xor 0xFF).toByte()
        assertFalse(Fnb58Protocol.validateUsbPacketCrc(buf))
        assertTrue(Fnb58Protocol.decodeUsbPacketSamples(buf, verifyCrc = true).isEmpty())
    }

    @Test
    fun decodeUsbPacket_invalidHeaderReturnsNull() {
        val buf = ByteArray(64)
        assertNull(Fnb58Protocol.decodeUsbPacket(buf))
    }

    @Test
    fun parseBlePacket_multiFrame() {
        val state = Fnb58Protocol.BleStreamState()
        val chunk = byteArrayOf(
            0xAA.toByte(), 0x06, 0x06,
            (3300 and 0xFF).toByte(), (3300 ushr 8).toByte(),
            (600 and 0xFF).toByte(), (600 ushr 8).toByte(),
            0x00, 0x00, 0x00,

            0xAA.toByte(), 0x05, 0x07,
            0x00, 0x00, 0x00, 0x00, 0x00,
            (312 and 0xFF).toByte(), (312 ushr 8).toByte(), 0x00,

            0xAA.toByte(), 0x07, 0x04,
            (9000 and 0xFF).toByte(), (9000 ushr 8).toByte(),
            (2000 and 0xFF).toByte(), (2000 ushr 8).toByte(),
            0x00
        )

        val readings = Fnb58Protocol.parseBlePacket(chunk, state)
        assertEquals(1, readings.size)
        val r = readings[0]
        assertEquals(9.0, r.vbus, 1e-3)
        assertEquals(2.0, r.ibus, 1e-3)
        assertEquals(18.0, r.power, 1e-3)
        assertEquals(3.3, r.dp, 1e-3)
        assertEquals(0.6, r.dn, 1e-3)
        assertEquals(31.2, r.temp, 1e-1)
    }

    @Test
    fun parseBlePacket_handlesFragmentationAcrossChunks() {
        val state = Fnb58Protocol.BleStreamState()
        val full = byteArrayOf(
            0xAA.toByte(), 0x07, 0x04,
            (12000 and 0xFF).toByte(), (12000 ushr 8).toByte(),
            (1500 and 0xFF).toByte(), (1500 ushr 8).toByte(),
            0x00
        )
        // Split mid-frame after byte 3
        val part1 = full.copyOfRange(0, 3)
        val part2 = full.copyOfRange(3, full.size)

        assertTrue(Fnb58Protocol.parseBlePacket(part1, state).isEmpty())
        val readings = Fnb58Protocol.parseBlePacket(part2, state)
        assertEquals(1, readings.size)
        assertEquals(12.0, readings[0].vbus, 1e-3)
        assertEquals(1.5, readings[0].ibus, 1e-3)
    }

    @Test
    fun triggerAndReleaseCommands_haveExpectedBleAndUsbBytes() {
        assertEquals(0xF4.toByte(), Fnb58Protocol.buildBleCmd(0x81, null)[3])
        assertEquals(0xA7.toByte(), Fnb58Protocol.buildBleCmd(0x82, null)[3])

        val trig = Fnb58Protocol.buildTriggerCommand(protoId = 0, voltageMv = 9000)
        assertEquals(7, trig.size)
        assertEquals(0xAA.toByte(), trig[0])
        assertEquals(0x86.toByte(), trig[1])
        assertEquals(0x03.toByte(), trig[2])
        assertEquals(0x00.toByte(), trig[3])
        assertEquals(0x28.toByte(), trig[4])
        assertEquals(0x23.toByte(), trig[5])
        assertEquals(Fnb58Protocol.crc16XmodemLow(trig, 0, 6).toByte(), trig[6])

        val rel = Fnb58Protocol.buildReleaseCommand()
        assertEquals(4, rel.size)
        assertEquals(0xAA.toByte(), rel[0])
        assertEquals(0x87.toByte(), rel[1])
        assertEquals(0x00.toByte(), rel[2])
        assertEquals(Fnb58Protocol.crc16XmodemLow(rel, 0, 3).toByte(), rel[3])

        // USB 64-byte trigger command uses CRC-8, 0x85/0x86, mapped protocol ID, and 10 mV units
        val usbTrig = Fnb58Protocol.buildUsbTriggerCommand(protoId = 0, voltageMv = 9000)
        assertEquals(64, usbTrig.size)
        assertEquals(0xAA.toByte(), usbTrig[0])
        assertEquals(0x85.toByte(), usbTrig[1])
        assertEquals(2.toByte(), usbTrig[2]) // QC 2.0 9V
        assertEquals(0x84.toByte(), usbTrig[3]) // 900 = 0x0384
        assertEquals(0x03.toByte(), usbTrig[4])
        assertTrue(Fnb58Protocol.validateUsbPacketCrc(usbTrig))

        val usbRel = Fnb58Protocol.buildUsbReleaseCommand()
        assertEquals(64, usbRel.size)
        assertEquals(0xAA.toByte(), usbRel[0])
        assertEquals(0x86.toByte(), usbRel[1])
        assertTrue(Fnb58Protocol.validateUsbPacketCrc(usbRel))
    }

    @Test
    fun formatMenuWindow_matchesActualSeconds() {
        assertEquals("1s", formatMenuWindow(1.0))
        assertEquals("10s", formatMenuWindow(10.0))
        assertEquals("60s", formatMenuWindow(60.0))
        assertEquals("600s", formatMenuWindow(600.0))
        assertEquals("2.5s", formatMenuWindow(2.5))
    }

    @Test
    fun computeRangeStats_usesDirectChargeIntegrationAndBinarySearch() {
        // Constant 1 A over 3600 s while voltage steps from 5 V to 20 V -> exact charge is 1000 mAh
        val records = listOf(
            DataRecord(timestamp = 0.0, vbus = 5.0, ibus = 1.0, power = 5.0, temp = 25.0, energyCum = 0.0, chargeCum = 0.0),
            DataRecord(timestamp = 1800.0, vbus = 5.0, ibus = 1.0, power = 5.0, temp = 26.0, energyCum = 2.5, chargeCum = 0.5),
            DataRecord(timestamp = 3600.0, vbus = 20.0, ibus = 1.0, power = 20.0, temp = 27.0, energyCum = 12.5, chargeCum = 1.0)
        )
        val stats = Fnb58ViewModel.computeRangeStats(records, 0.0, 3600.0)
        assertEquals(3, stats.sampleCount)
        assertEquals(10.0, stats.meanVbus, 1e-6)
        assertEquals(1.0, stats.meanIbus, 1e-6)
        assertEquals(12.5, stats.energyWh, 1e-6)
        assertEquals(1000.0, stats.energyMAh, 1e-3)
        assertEquals(25.0, stats.minTemp!!, 1e-6)
        assertEquals(27.0, stats.maxTemp!!, 1e-6)
    }

    @Test
    fun sessionExporter_writesValidCsvAndStreamingXlsx() {
        val records = listOf(
            DataRecord(0.0, 5.0, 1.0, 5.0, 0.0, 0.0, 25.0, 0.0, 0.0),
            DataRecord(1.0, 9.0, 2.0, 18.0, 3.3, 0.6, 26.5, 0.003, 0.0005)
        )

        val csvOut = ByteArrayOutputStream()
        SessionExporter.writeCsv(records, csvOut)
        val csvText = csvOut.toString(Charsets.UTF_8.name())
        assertTrue(csvText.startsWith("time_s,vbus_V,ibus_A,power_W,dp_V,dn_V,temp_C,energy_Wh,charge_Ah"))
        assertTrue(csvText.contains("9.00000,2.00000,18.00000"))

        val xlsxOut = ByteArrayOutputStream()
        SessionExporter.writeXlsx(records, 0.003, xlsxOut)
        val entries = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(xlsxOut.toByteArray())).use { zis ->
            var e = zis.nextEntry
            while (e != null) {
                entries[e.name] = zis.readBytes().toString(Charsets.UTF_8)
                e = zis.nextEntry
            }
        }
        assertTrue(entries.containsKey("xl/workbook.xml"))
        assertTrue(entries.containsKey("xl/worksheets/sheet1.xml"))
        assertTrue(entries.containsKey("xl/worksheets/sheet2.xml"))
        val summaryXml = entries["xl/worksheets/sheet2.xml"]!!
        assertTrue(summaryXml.contains("Total Charge (mAh)"))
        assertTrue(summaryXml.contains("Mean VBUS (V)"))
        assertTrue(summaryXml.contains("Min Temp"))
    }
}
