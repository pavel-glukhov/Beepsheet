package app.beepsheet.ui

import app.beepsheet.data.ColumnEntity
import app.beepsheet.data.ColumnType
import app.beepsheet.data.RowData
import app.beepsheet.ui.data.DataEntryViewModel.Companion.normalizeNumber
import app.beepsheet.ui.data.DataEntryViewModel.Companion.sortRows
import app.beepsheet.ui.data.SortSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DataLogicTest {
    @Test fun numbers() {
        assertEquals("12.5", normalizeNumber("12,5"))
        assertEquals("1000", normalizeNumber("1 000"))
        assertEquals("10", normalizeNumber("10.00"))
        assertEquals("12345", normalizeNumber("0012345"))
        assertEquals("0", normalizeNumber("-0.0"))
        assertNull(normalizeNumber("12a"))
        assertNull(normalizeNumber(""))
    }

    @Test fun sorting() {
        val num = ColumnEntity(1, 1, 0, "n", ColumnType.NUMBER, false, false)
        val txt = ColumnEntity(2, 1, 1, "t", ColumnType.TEXT, false, false)
        val rows = listOf(
            RowData(10, 0, 0, mapOf(1L to "10", 2L to "b")),
            RowData(11, 0, 0, mapOf(1L to "9", 2L to "A")),
            RowData(12, 0, 0, mapOf(2L to "c")),
        )
        val numbers = mapOf(10L to 1, 11L to 2, 12L to 3)
        assertEquals(listOf(3, 2, 1), sortRows(rows, numbers, listOf(num, txt), SortSpec(null, false)).map { it.number })
        assertEquals(listOf(2, 1, 3), sortRows(rows, numbers, listOf(num, txt), SortSpec(1, true)).map { it.number })
        assertEquals(listOf(2, 1, 3), sortRows(rows, numbers, listOf(num, txt), SortSpec(2, true)).map { it.number })
    }

    @Test fun sorting50kIsFast() {
        val col = ColumnEntity(1, 1, 0, "n", ColumnType.NUMBER, false, false)
        val rows = (1..50_000).map { RowData(it.toLong(), 0, 0, mapOf(1L to ((it * 7919) % 50_000).toString())) }
        val numbers = rows.associate { it.id to it.id.toInt() }
        val t0 = System.nanoTime()
        sortRows(rows, numbers, listOf(col), SortSpec(1, true))
        val ms = (System.nanoTime() - t0) / 1_000_000
        println("sort 50k = $ms ms")
        assertTrue(ms < 2000)
    }
}
