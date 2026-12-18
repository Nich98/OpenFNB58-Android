package io.github.nich98.openfnb58.export

import io.github.nich98.openfnb58.model.DataRecord
import java.io.BufferedWriter
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.io.Writer
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.max
import kotlin.math.min

/**
 * Exports recorded FNB58 sessions to CSV and streaming OOXML Excel (.xlsx) formats.
 */
object SessionExporter {

    fun writeCsv(records: List<DataRecord>, outputStream: OutputStream) {
        BufferedWriter(OutputStreamWriter(outputStream, StandardCharsets.UTF_8)).use { out ->
            out.write("time_s,vbus_V,ibus_A,power_W,dp_V,dn_V,temp_C,energy_Wh,charge_Ah\n")
            for (r in records) {
                val dpStr = if (r.dp.isFinite()) String.format(Locale.US, "%.5f", r.dp) else ""
                val dnStr = if (r.dn.isFinite()) String.format(Locale.US, "%.5f", r.dn) else ""
                val tempStr = if (r.temp.isFinite()) String.format(Locale.US, "%.5f", r.temp) else ""
                out.write(
                    String.format(
                        Locale.US,
                        "%.3f,%.5f,%.5f,%.5f,%s,%s,%s,%.8f,%.8f\n",
                        r.timestamp, r.vbus, r.ibus, r.power, dpStr, dnStr, tempStr,
                        r.energyCum, r.chargeCum
                    )
                )
            }
            out.flush()
        }
    }

    fun writeXlsx(records: List<DataRecord>, totalEnergyWh: Double, outputStream: OutputStream) {
        ZipOutputStream(outputStream).use { zip ->
            val writer = BufferedWriter(OutputStreamWriter(zip, StandardCharsets.UTF_8))

            fun addStaticEntry(path: String, content: String) {
                zip.putNextEntry(ZipEntry(path))
                writer.write(content)
                writer.flush()
                zip.closeEntry()
            }

            addStaticEntry("[Content_Types].xml", CONTENT_TYPES_XML)
            addStaticEntry("_rels/.rels", RELS_XML)
            addStaticEntry("xl/_rels/workbook.xml.rels", WORKBOOK_RELS_XML)
            addStaticEntry("xl/workbook.xml", WORKBOOK_XML)
            addStaticEntry("xl/styles.xml", STYLES_XML)

            zip.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
            writeDataSheetXml(records, writer)
            writer.flush()
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("xl/worksheets/sheet2.xml"))
            writeSummarySheetXml(records, totalEnergyWh, writer)
            writer.flush()
            zip.closeEntry()
        }
    }

    private fun writeDataSheetXml(records: List<DataRecord>, out: Writer) {
        out.write(
            """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
<sheetData>
"""
        )
        val headers = listOf(
            "Time (s)", "VBUS (V)", "IBUS (A)", "Power (W)",
            "D+ (V)", "D- (V)", "Temp (°C)", "Energy (Wh)", "Charge (Ah)"
        )
        out.write("<row r=\"1\">")
        headers.forEachIndexed { colIdx, h ->
            val ref = colRef(colIdx, 1)
            out.write("<c r=\"$ref\" s=\"1\" t=\"inlineStr\"><is><t>${escapeXml(h)}</t></is></c>")
        }
        out.write("</row>\n")

        records.forEachIndexed { idx, r ->
            val rowNum = idx + 2
            out.write("<row r=\"$rowNum\">")
            appendNumCell(out, 0, rowNum, r.timestamp)
            appendNumCell(out, 1, rowNum, r.vbus)
            appendNumCell(out, 2, rowNum, r.ibus)
            appendNumCell(out, 3, rowNum, r.power)
            appendNumCell(out, 4, rowNum, r.dp)
            appendNumCell(out, 5, rowNum, r.dn)
            appendNumCell(out, 6, rowNum, r.temp)
            appendNumCell(out, 7, rowNum, r.energyCum)
            appendNumCell(out, 8, rowNum, r.chargeCum)
            out.write("</row>\n")
        }

        out.write("</sheetData></worksheet>")
    }

    private fun writeSummarySheetXml(records: List<DataRecord>, totalEnergyWh: Double, out: Writer) {
        val duration = records.lastOrNull()?.timestamp ?: 0.0
        var sumVbus = 0.0
        var sumIbus = 0.0
        var sumPower = 0.0
        var peakVbus = 0.0
        var peakIbus = 0.0
        var peakPower = 0.0
        var minTemp = Double.POSITIVE_INFINITY
        var maxTemp = Double.NEGATIVE_INFINITY
        for (r in records) {
            sumVbus += r.vbus
            sumIbus += r.ibus
            sumPower += r.power
            peakVbus = max(peakVbus, r.vbus)
            peakIbus = max(peakIbus, r.ibus)
            peakPower = max(peakPower, r.power)
            if (r.temp.isFinite()) {
                minTemp = min(minTemp, r.temp)
                maxTemp = max(maxTemp, r.temp)
            }
        }
        val count = records.size
        val meanVbus = if (count > 0) sumVbus / count else 0.0
        val meanIbus = if (count > 0) sumIbus / count else 0.0
        val meanPower = if (count > 0) sumPower / count else 0.0
        val totalChargeAh = records.lastOrNull()?.chargeCum ?: 0.0

        val rows = buildList {
            add("Samples" to count.toDouble())
            add("Duration (s)" to duration)
            add("Total Energy (Wh)" to totalEnergyWh)
            add("Total Energy (mWh)" to totalEnergyWh * 1000.0)
            add("Total Charge (mAh)" to totalChargeAh * 1000.0)
            add("Mean VBUS (V)" to meanVbus)
            add("Peak VBUS (V)" to peakVbus)
            add("Mean IBUS (A)" to meanIbus)
            add("Peak IBUS (A)" to peakIbus)
            add("Mean Power (W)" to meanPower)
            add("Peak Power (W)" to peakPower)
            if (minTemp.isFinite() && maxTemp.isFinite()) {
                add("Min Temp (°C)" to minTemp)
                add("Max Temp (°C)" to maxTemp)
            }
        }

        out.write(
            """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
<sheetData>
"""
        )
        rows.forEachIndexed { idx, (label, value) ->
            val rowNum = idx + 1
            out.write("<row r=\"$rowNum\">")
            out.write("<c r=\"A$rowNum\" s=\"1\" t=\"inlineStr\"><is><t>${escapeXml(label)}</t></is></c>")
            appendNumCell(out, 1, rowNum, value)
            out.write("</row>\n")
        }
        out.write("</sheetData></worksheet>")
    }

    private fun appendNumCell(out: Writer, colIdx: Int, rowNum: Int, value: Double) {
        if (!value.isFinite()) return
        val ref = colRef(colIdx, rowNum)
        out.write("<c r=\"$ref\"><v>${String.format(Locale.US, "%.8g", value)}</v></c>")
    }

    private fun colRef(colIdx: Int, rowNum: Int): String {
        var n = colIdx
        val letters = StringBuilder(2)
        do {
            letters.append(('A'.code + (n % 26)).toChar())
            n = (n / 26) - 1
        } while (n >= 0)
        return "${letters.reverse()}$rowNum"
    }

    private fun escapeXml(s: String): String =
        s.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")

    private const val CONTENT_TYPES_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/worksheets/sheet2.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
</Types>"""

    private const val RELS_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

    private const val WORKBOOK_RELS_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet2.xml"/>
  <Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""

    private const val WORKBOOK_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
          xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="Data" sheetId="1" r:id="rId1"/>
    <sheet name="Summary" sheetId="2" r:id="rId2"/>
  </sheets>
</workbook>"""

    private const val STYLES_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="2">
    <font><sz val="11"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><name val="Calibri"/></font>
  </fonts>
  <fills count="2">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
  </fills>
  <borders count="1">
    <border><left/><right/><top/><bottom/><diagonal/></border>
  </borders>
  <cellStyleXfs count="1">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0"/>
  </cellStyleXfs>
  <cellXfs count="2">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
    <xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0"/>
  </cellXfs>
</styleSheet>"""
}
