package app.beepsheet.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.zip.ZipInputStream

class ExportWritersTest {
    private val moscow = ZoneId.of("Europe/Moscow")
    private val header = listOf("Код", "Кол-во", "Время", "Название")
    private val t = LocalDateTime.of(2026, 11, 29, 14, 30, 5).atZone(moscow).toInstant().toEpochMilli()
    private val rows = listOf(
        listOf(ExportValue.Text("0012345"), ExportValue.Number("12.5"), ExportValue.DateTime(t), ExportValue.Text("Стул; \"офисный\"")),
        listOf(ExportValue.Text("4601234567893"), ExportValue.Number("-3"), ExportValue.Empty, ExportValue.Text("Line1\nLine2")),
    )

    @Test fun csvHasBomSemicolonAndDecimalComma() {
        val out = ByteArrayOutputStream()
        CsvWriter(';', protectCodes = true, zone = moscow).write(out, header, rows.asSequence())
        val bytes = out.toByteArray()
        assertEquals(0xEF.toByte(), bytes[0]); assertEquals(0xBB.toByte(), bytes[1]); assertEquals(0xBF.toByte(), bytes[2])
        val text = String(bytes, Charsets.UTF_8).removePrefix("﻿")
        val lines = text.split("\r\n")
        assertEquals("Код;Кол-во;Время;Название", lines[0])
        assertEquals("\"=\"\"0012345\"\"\";12,5;2026-11-29 14:30:05;\"Стул; \"\"офисный\"\"\"", lines[1])
        assertTrue(lines[2].startsWith("\"=\"\"4601234567893\"\"\";-3;;\"Line1\nLine2\""))
    }

    @Test fun csvCommaModeUsesPointAndNoProtection() {
        val w = CsvWriter(',', protectCodes = false, zone = moscow)
        assertEquals("12.5", w.format(ExportValue.Number("12.5")))
        assertEquals("0012345", w.format(ExportValue.Text("0012345")))
    }

    @Test fun codeDetection() {
        assertTrue(CsvWriter.looksConvertible("0012"))
        assertTrue(CsvWriter.looksConvertible("4601234567893"))
        assertTrue(CsvWriter.looksConvertible("1-2"))
        assertTrue(CsvWriter.looksConvertible("1E5"))
        assertFalse(CsvWriter.looksConvertible("12345"))
        assertFalse(CsvWriter.looksConvertible("0"))
        assertFalse(CsvWriter.looksConvertible("ABC-123"))
    }

    @Test fun xlsxPartsAndCells() {
        val out = ByteArrayOutputStream()
        XlsxWriter(moscow).write(out, "Инвентаризация: склад/1", header, rows.asSequence())
        val parts = mutableMapOf<String, String>()
        ZipInputStream(out.toByteArray().inputStream()).use { z ->
            while (true) { val e = z.nextEntry ?: break; parts[e.name] = z.readBytes().toString(Charsets.UTF_8) }
        }
        assertTrue(parts.keys.containsAll(listOf("[Content_Types].xml", "_rels/.rels", "xl/workbook.xml", "xl/styles.xml", "xl/worksheets/sheet1.xml")))
        assertTrue(parts["xl/workbook.xml"]!!.contains("name=\"Инвентаризация_ склад_1\""))
        val sheet = parts["xl/worksheets/sheet1.xml"]!!
        assertTrue(sheet.contains("""<c r="A2" s="3" t="inlineStr"><is><t xml:space="preserve">0012345</t></is></c>"""))
        assertTrue(sheet.contains("""<c r="B2"><v>12.5</v></c>"""))
        assertTrue(sheet.contains("""<c r="C2" s="2"><v>46355.60422454</v></c>"""))
        assertTrue(sheet.contains("Стул; &quot;офисный&quot;"))
    }

    @Test fun excelSerialAndRefs() {
        val utc = XlsxWriter(ZoneOffset.UTC)
        assertEquals("25569", utc.excelSerial(0))
        assertEquals("A1", XlsxWriter.ref(0, 1))
        assertEquals("Z9", XlsxWriter.ref(25, 9))
        assertEquals("AA10", XlsxWriter.ref(26, 10))
        assertEquals("XFD1", XlsxWriter.ref(16383, 1))
        assertEquals("ab", XlsxWriter.escape("a\u0001b"))
    }

    @Test fun fileName() {
        val now = LocalDateTime.of(2026, 12, 12, 9, 5).atZone(moscow).toInstant()
        assertEquals("Склад_2026-12-12_0905.xlsx", ExportModel.fileName("Склад", ExportFormat.XLSX, now, moscow))
        assertEquals("a_b_2026-12-12_0905.csv", ExportModel.fileName("a/b", ExportFormat.CSV, now, moscow))
    }

    /** Writes 10 000 / 50 000-row samples for checking in LibreOffice and timing (acceptance: < 5 s). */
    @Test fun largeExportSamples() {
        val dir = File(System.getProperty("sampleDir") ?: "build/export-samples").apply { mkdirs() }
        for (n in listOf(10_000, 50_000)) {
            fun data() = (1..n).asSequence().map { i ->
                listOf(
                    ExportValue.Text("%013d".format(i)),
                    ExportValue.Number((i % 100).toString() + ".25"),
                    ExportValue.DateTime(t + i * 60_000L),
                    ExportValue.Text("Предмет №$i"),
                )
            }
            val t0 = System.nanoTime()
            File(dir, "sample_$n.xlsx").outputStream().buffered().use { XlsxWriter(moscow).write(it, "Лист", header, data()) }
            val t1 = System.nanoTime()
            File(dir, "sample_$n.csv").outputStream().buffered().use { CsvWriter(';', true, moscow).write(it, header, data()) }
            val t2 = System.nanoTime()
            println("rows=$n xlsx=${(t1 - t0) / 1_000_000} ms csv=${(t2 - t1) / 1_000_000} ms")
            assertTrue((t1 - t0) < 5_000_000_000L)
        }
        File(dir, "sample_small.xlsx").outputStream().use { XlsxWriter(moscow).write(it, "Инвентаризация", header, rows.asSequence()) }
        File(dir, "sample_small.csv").outputStream().use { CsvWriter(';', true, moscow).write(it, header, rows.asSequence()) }
        println("now=" + Instant.now())
    }

    @Test fun datesWithoutTime() {
        val d = java.time.LocalDate.of(2027, 3, 1)
        assertEquals("2027-03-01", CsvWriter(';', true, moscow).format(ExportValue.Date(d)))
        assertEquals(46447L, XlsxWriter(moscow).excelDate(d))
        val out = ByteArrayOutputStream()
        XlsxWriter(moscow).write(out, "S", listOf("D"), sequenceOf(listOf(ExportValue.Date(d))))
        var sheet = ""
        ZipInputStream(out.toByteArray().inputStream()).use { z ->
            while (true) { val e = z.nextEntry ?: break; if (e.name.endsWith("sheet1.xml")) sheet = z.readBytes().toString(Charsets.UTF_8) }
        }
        assertTrue(sheet.contains("""<c r="A2" s="4"><v>46447</v></c>"""))
    }
}
