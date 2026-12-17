package app.beepsheet.export

import java.io.FilterOutputStream
import java.io.OutputStream
import java.io.Writer
import java.time.Instant
import java.time.ZoneId
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Minimal, streaming XLSX writer (an XLSX file is a zip of XML parts), so the app needs no Apache POI.
 * Header row is bold and frozen; numbers are numbers, dates are real dates, text (codes) is inline text.
 */
class XlsxWriter(private val zone: ZoneId = ZoneId.systemDefault()) {

    fun write(out: OutputStream, sheetName: String, header: List<String>, rows: Sequence<List<ExportValue>>) {
        val zip = ZipOutputStream(out)
        zip.setLevel(6)
        fun part(name: String, body: (Writer) -> Unit) {
            zip.putNextEntry(ZipEntry(name))
            val w = NonClosing(zip).bufferedWriter(Charsets.UTF_8)
            body(w)
            w.flush()
            zip.closeEntry()
        }
        part("[Content_Types].xml") { it.write(CONTENT_TYPES) }
        part("_rels/.rels") { it.write(ROOT_RELS) }
        part("docProps/app.xml") { it.write(APP_PROPS) }
        part("docProps/core.xml") { it.write(CORE_PROPS) }
        part("xl/workbook.xml") { it.write(workbook(safeSheetName(sheetName))) }
        part("xl/_rels/workbook.xml.rels") { it.write(WORKBOOK_RELS) }
        part("xl/styles.xml") { it.write(STYLES) }
        part("xl/worksheets/sheet1.xml") { writeSheet(it, header, rows) }
        zip.finish()
        zip.flush()
    }

    private fun writeSheet(w: Writer, header: List<String>, rows: Sequence<List<ExportValue>>) {
        w.write("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        w.write("""<worksheet xmlns="$NS_MAIN" xmlns:r="$NS_REL">""")
        w.write("""<sheetViews><sheetView workbookViewId="0">""")
        w.write("""<pane ySplit="1" topLeftCell="A2" activePane="bottomLeft" state="frozen"/>""")
        w.write("""<selection pane="bottomLeft" activeCell="A2" sqref="A2"/>""")
        w.write("""</sheetView></sheetViews>""")
        w.write("""<sheetFormatPr defaultRowHeight="15"/>""")
        if (header.isNotEmpty()) {
            w.write("""<cols><col min="1" max="${header.size}" width="20" customWidth="1"/></cols>""")
        }
        w.write("<sheetData>")
        var r = 1
        w.write("""<row r="1">""")
        header.forEachIndexed { c, h -> inlineString(w, ref(c, r), h, STYLE_HEADER) }
        w.write("</row>")
        for (row in rows) {
            r++
            w.write("""<row r="$r">""")
            row.forEachIndexed { c, v ->
                when (v) {
                    ExportValue.Empty -> Unit
                    is ExportValue.Text -> inlineString(w, ref(c, r), v.value, STYLE_TEXT)
                    is ExportValue.Number -> w.write("""<c r="${ref(c, r)}"><v>${v.plain}</v></c>""")
                    is ExportValue.DateTime ->
                        w.write("""<c r="${ref(c, r)}" s="$STYLE_DATETIME"><v>${excelSerial(v.epochMillis)}</v></c>""")
                    is ExportValue.Date ->
                        w.write("""<c r="${ref(c, r)}" s="$STYLE_DATE"><v>${excelDate(v.date)}</v></c>""")
                }
            }
            w.write("</row>")
        }
        w.write("</sheetData></worksheet>")
    }

    private fun inlineString(w: Writer, ref: String, text: String, style: Int) {
        w.write("""<c r="$ref" s="$style" t="inlineStr"><is><t xml:space="preserve">""")
        w.write(escape(text))
        w.write("</t></is></c>")
    }

    /** Days since 1899-12-30 in local time, as Excel stores date-times. */
    /** Whole days since 1899-12-30. */
    internal fun excelDate(date: java.time.LocalDate): Long = date.toEpochDay() + 25569L

    internal fun excelSerial(epochMillis: Long): String {
        val offsetSec = zone.rules.getOffset(Instant.ofEpochMilli(epochMillis)).totalSeconds
        val local = epochMillis + offsetSec * 1000L
        val serial = local / 86_400_000.0 + 25569.0
        return "%.8f".format(java.util.Locale.ROOT, serial).trimEnd('0').trimEnd('.')
    }

    private class NonClosing(out: OutputStream) : FilterOutputStream(out) {
        override fun write(b: ByteArray, off: Int, len: Int) = out.write(b, off, len)
        override fun close() = flush()
    }

    companion object {
        private const val NS_MAIN = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
        private const val NS_REL = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
        const val STYLE_HEADER = 1
        const val STYLE_DATETIME = 2
        const val STYLE_TEXT = 3
        const val STYLE_DATE = 4

        fun ref(col: Int, row: Int): String {
            var n = col + 1
            val sb = StringBuilder()
            while (n > 0) {
                val rem = (n - 1) % 26
                sb.append('A' + rem)
                n = (n - 1) / 26
            }
            return sb.reverse().append(row).toString()
        }

        /** XML-escapes and drops characters that are illegal in XML 1.0. */
        fun escape(s: String): String {
            val sb = StringBuilder(s.length + 16)
            for (ch in s) {
                when {
                    ch == '&' -> sb.append("&amp;")
                    ch == '<' -> sb.append("&lt;")
                    ch == '>' -> sb.append("&gt;")
                    ch == '"' -> sb.append("&quot;")
                    ch == '\t' || ch == '\n' || ch == '\r' -> sb.append(ch)
                    ch < ' ' || ch == '￾' || ch == '￿' -> Unit
                    else -> sb.append(ch)
                }
            }
            return sb.toString()
        }

        /** Excel sheet names: max 31 chars, none of []:*?/\ and not blank. */
        fun safeSheetName(name: String): String =
            name.replace(Regex("[\\[\\]:*?/\\\\]"), "_").trim().trim('\'').take(31).ifBlank { "Sheet1" }

        private fun workbook(sheetName: String) =
            """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
                """<workbook xmlns="$NS_MAIN" xmlns:r="$NS_REL">""" +
                """<bookViews><workbookView/></bookViews>""" +
                """<sheets><sheet name="${escape(sheetName)}" sheetId="1" r:id="rId1"/></sheets></workbook>"""

        private const val CONTENT_TYPES =
            """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
                """<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""" +
                """<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""" +
                """<Default Extension="xml" ContentType="application/xml"/>""" +
                """<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""" +
                """<Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""" +
                """<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""" +
                """<Override PartName="/docProps/core.xml" ContentType="application/vnd.openxmlformats-package.core-properties+xml"/>""" +
                """<Override PartName="/docProps/app.xml" ContentType="application/vnd.openxmlformats-officedocument.extended-properties+xml"/>""" +
                """</Types>"""

        private const val ROOT_RELS =
            """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
                """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
                """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>""" +
                """<Relationship Id="rId2" Type="http://schemas.openxmlformats.org/package/2006/relationships/metadata/core-properties" Target="docProps/core.xml"/>""" +
                """<Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/extended-properties" Target="docProps/app.xml"/>""" +
                """</Relationships>"""

        private const val WORKBOOK_RELS =
            """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
                """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
                """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>""" +
                """<Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""" +
                """</Relationships>"""

        private const val APP_PROPS =
            """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
                """<Properties xmlns="http://schemas.openxmlformats.org/officeDocument/2006/extended-properties">""" +
                """<Application>Beepsheet</Application></Properties>"""

        private const val CORE_PROPS =
            """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
                """<cp:coreProperties xmlns:cp="http://schemas.openxmlformats.org/package/2006/metadata/core-properties" """ +
                """xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:dcterms="http://purl.org/dc/terms/" """ +
                """xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"><dc:creator>Beepsheet</dc:creator></cp:coreProperties>"""

        private const val STYLES =
            """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
                """<styleSheet xmlns="$NS_MAIN">""" +
                """<numFmts count="2"><numFmt numFmtId="164" formatCode="yyyy\-mm\-dd\ hh:mm:ss"/><numFmt numFmtId="165" formatCode="yyyy\-mm\-dd"/></numFmts>""" +
                """<fonts count="2"><font><sz val="11"/><name val="Calibri"/><family val="2"/></font>""" +
                """<font><b/><sz val="11"/><name val="Calibri"/><family val="2"/></font></fonts>""" +
                """<fills count="2"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill></fills>""" +
                """<borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>""" +
                """<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>""" +
                """<cellXfs count="5">""" +
                """<xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>""" +
                """<xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1"/>""" +
                """<xf numFmtId="164" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/>""" +
                """<xf numFmtId="49" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/>""" +
                """<xf numFmtId="165" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/>""" +
                """</cellXfs>""" +
                """<cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles>""" +
                """</styleSheet>"""
    }
}
