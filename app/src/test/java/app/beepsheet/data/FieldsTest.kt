package app.beepsheet.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.beepsheet.export.ExportLabels
import app.beepsheet.export.ExportModel
import app.beepsheet.export.ExportValue
import app.beepsheet.ui.common.CellText
import app.beepsheet.ui.data.DataEntryViewModel
import app.beepsheet.ui.data.RowFilter
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.time.LocalDate

/** Pinned fields, the Date, Yes/No and List types, and the search. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FieldsTest {
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
        .allowMainThreadQueries().build()
    private val repo = SheetRepository(db)

    @After fun close() = db.close()

    private fun idle() = repeat(10) { Thread.sleep(30); ShadowLooper.idleMainLooper() }

    private fun sheet(count: CountSettings? = null) = runBlocking {
        repo.saveStructure(
            null, "Stock",
            listOf(
                ColumnDraft(null, "Code", ColumnType.TEXT, scannable = true, unique = false),
                ColumnDraft(null, "Qty", ColumnType.NUMBER, scannable = false, unique = false),
                ColumnDraft(null, "Place", ColumnType.LIST, scannable = false, unique = false, pinned = true, options = listOf("A", " B ", "A", "")),
                ColumnDraft(null, "Checked", ColumnType.BOOLEAN, scannable = false, unique = true),
                ColumnDraft(null, "Expires", ColumnType.DATE, scannable = false, unique = false),
            ),
            count,
        )
    }

    @Test fun structureKeepsOptionsAndPins() {
        val id = sheet()
        val cols = runBlocking { repo.getColumns(id) }
        assertEquals(listOf("A", "B"), cols[2].optionList)
        assertTrue(cols[2].pinned)
        // Yes/No cannot be unique.
        assertFalse(cols[3].unique)
        runBlocking { repo.setPinned(cols[0].id, true) }
        assertTrue(runBlocking { repo.getColumns(id) }[0].pinned)
    }

    @Test fun pinnedValueStaysAfterSave() {
        val id = sheet()
        val (code, qty, place, checked, expires) = runBlocking { repo.getColumns(id) }
        val vm = DataEntryViewModel(repo, id)
        idle()
        vm.setValue(code.id, "001")
        vm.setValue(place.id, "B")
        vm.setValue(checked.id, ColumnType.YES)
        vm.setValue(expires.id, "2027-03-01")
        vm.save()
        idle()
        val s = vm.state.value
        assertEquals(mapOf(place.id to "B"), s.form)
        val row = runBlocking { repo.loadRows(id) }.single()
        assertEquals("1", row.values[checked.id])
        assertEquals("2027-03-01", row.values[expires.id])
        assertNull(row.values[qty.id])

        // A wrong date is caught.
        vm.setValue(code.id, "002")
        vm.setValue(expires.id, "31.02.2027")
        vm.save()
        idle()
        assertTrue(expires.id in vm.state.value.fieldErrors)
    }

    @Test fun countingCopiesPinnedValuesIntoNewRows() {
        val id = sheet(CountSettings(0, 1))
        val (code, qty, place) = runBlocking { repo.getColumns(id) }
        val vm = DataEntryViewModel(repo, id)
        idle()
        vm.setValue(place.id, "A")
        vm.startScanAll()
        vm.onScanned("4600000000017")
        idle()
        val row = runBlocking { repo.loadRows(id) }.single()
        assertEquals("A", row.values[place.id])
        assertEquals("1", row.values[qty.id])
        assertEquals("4600000000017", row.values[code.id])
    }

    @Test fun searchFiltersRowsAndCountsThem() {
        val id = sheet()
        val (code, _, place, checked) = runBlocking { repo.getColumns(id) }
        runBlocking {
            repo.insertRow(id, mapOf(code.id to "AB-1", place.id to "A", checked.id to "1"))
            repo.insertRow(id, mapOf(code.id to "XY-2", place.id to "B", checked.id to "0"))
            repo.insertRow(id, mapOf(code.id to "ab-3", place.id to "B"))
        }
        val vm = DataEntryViewModel(repo, id, cellText = CellText("Yes", "No"))
        idle()
        vm.setQuery("ab")
        idle()
        assertEquals(setOf("AB-1", "ab-3"), vm.state.value.displayed.map { it.row.values[code.id] }.toSet())
        assertEquals(3, vm.state.value.totalRows)
        assertEquals(2, vm.state.value.filteredIds!!.size)
        // Yes/No is matched by its word, and the search can be limited to one column.
        vm.setQuery("no")
        idle()
        assertEquals(listOf("XY-2"), vm.state.value.displayed.map { it.row.values[code.id] })
        vm.setQuery("b")
        vm.setFilterColumn(place.id)
        idle()
        assertEquals(2, vm.state.value.displayed.size)
        vm.closeSearch()
        idle()
        assertNull(vm.state.value.filteredIds)
        assertEquals(3, vm.state.value.displayed.size)
    }

    @Test fun rowFilterIgnoresCase() {
        val c = ColumnEntity(1, 1, 0, "n", ColumnType.TEXT, false, false)
        val row = RowData(1, 0, 0, mapOf(1L to "Склад А"))
        assertTrue(RowFilter("склад").matches(row, listOf(c), CellText("Да", "Нет")))
        assertFalse(RowFilter("склад", columnId = 2).matches(row, listOf(c), CellText("Да", "Нет")))
    }

    @Test fun exportTypes() {
        val labels = ExportLabels("Да", "Нет")
        fun col(t: ColumnType) = ColumnEntity(1, 1, 0, "c", t, false, false)
        assertEquals(ExportValue.Date(LocalDate.of(2027, 3, 1)), ExportModel.toValue(col(ColumnType.DATE), "2027-03-01", labels))
        assertEquals(ExportValue.Text("junk"), ExportModel.toValue(col(ColumnType.DATE), "junk", labels))
        assertEquals(ExportValue.Text("Да"), ExportModel.toValue(col(ColumnType.BOOLEAN), "1", labels))
        assertEquals(ExportValue.Text("Нет"), ExportModel.toValue(col(ColumnType.BOOLEAN), "0", labels))
        assertEquals(ExportValue.Text("B"), ExportModel.toValue(col(ColumnType.LIST), "B", labels))
    }
}
