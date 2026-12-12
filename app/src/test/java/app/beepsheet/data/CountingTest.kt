package app.beepsheet.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.beepsheet.export.ExportFormat
import app.beepsheet.export.ExportModel
import app.beepsheet.ui.data.ChangeListener
import app.beepsheet.ui.data.DataEntryViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CountingTest {
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
        .allowMainThreadQueries().build()
    private val repo = SheetRepository(db)

    @After fun close() = db.close()

    private fun idle() = repeat(10) { Thread.sleep(30); ShadowLooper.idleMainLooper() }

    private class Recorder : ChangeListener {
        val changed = mutableListOf<Long>()
        override fun changed(sheetId: Long) { changed += sheetId }
        override fun flush(sheetId: Long) = Unit
    }

    @Test fun scansAddUpAndNewCodesGetARow() {
        val id = runBlocking {
            repo.saveStructure(
                null, "Stock",
                listOf(
                    ColumnDraft(null, "EAN", ColumnType.TEXT, scannable = true, unique = false),
                    ColumnDraft(null, "Qty", ColumnType.NUMBER, scannable = false, unique = false),
                    ColumnDraft(null, "Time", ColumnType.DATETIME_AUTO, scannable = false, unique = false),
                ),
                CountSettings(keyIndex = 0, qtyIndex = 1),
            )
        }
        val sheet = runBlocking { repo.getSheet(id)!! }
        val (ean, qty, time) = runBlocking { repo.getColumns(id) }
        assertEquals(true, sheet.countMode)
        assertEquals(ean.id, sheet.countKeyColumnId)
        assertEquals(qty.id, sheet.countQtyColumnId)

        val rec = Recorder()
        val vm = DataEntryViewModel(repo, id, rec)
        idle()
        vm.startScanAll()
        idle()
        assertEquals(listOf(ean.id), vm.state.value.scanQueue)
        for (code in listOf("4600000000017", "4600000000017", "4600000000024", "4600000000017")) {
            vm.onScanned(code)
            idle()
        }
        // The scanner stays open while counting.
        assertEquals(listOf(ean.id), vm.state.value.scanQueue)
        val rows = runBlocking { repo.loadRows(id) }
        assertEquals(2, rows.size)
        assertEquals("3", rows.first { it.values[ean.id] == "4600000000017" }.values[qty.id])
        assertEquals("1", rows.first { it.values[ean.id] == "4600000000024" }.values[qty.id])
        assertFalse(rows.any { it.values[time.id].isNullOrEmpty() })
        assertEquals(4, rec.changed.size)

        // Manual entry with a quantity adds it up too.
        vm.closeScanner()
        vm.setValue(ean.id, "4600000000024")
        vm.setValue(qty.id, "2,5")
        vm.save()
        idle()
        val after = runBlocking { repo.loadRows(id) }
        assertEquals(2, after.size)
        assertEquals("3.5", after.first { it.values[ean.id] == "4600000000024" }.values[qty.id])
    }

    @Test fun autoExportNamesAreStableAndDistinct() {
        val others = mapOf(1L to "Stock", 2L to "Other")
        assertEquals("Stock.xlsx", ExportModel.autoFileName(1, "Stock", mapOf(2L to "Other"), ExportFormat.XLSX))
        assertEquals("stock_3.csv", ExportModel.autoFileName(3, "stock", others, ExportFormat.CSV))
        assertEquals("a_b.csv", ExportModel.autoFileName(4, "a/b", others, ExportFormat.CSV))
    }
}
