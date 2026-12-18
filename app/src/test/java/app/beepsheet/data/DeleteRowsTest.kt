package app.beepsheet.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.beepsheet.ui.data.DataEntryViewModel
import app.beepsheet.ui.data.DataEvent
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DeleteRowsTest {
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
        .allowMainThreadQueries().build()
    private val repo = SheetRepository(db)

    @After fun close() = db.close()

    private fun idle() = repeat(10) { Thread.sleep(30); ShadowLooper.idleMainLooper() }

    @Test fun longPressSelectsAndTrashDeletesWithUndo() {
        val id = runBlocking {
            repo.saveStructure(
                null, "Items",
                listOf(ColumnDraft(null, "Code", ColumnType.TEXT, scannable = true, unique = false)),
            )
        }
        val col = runBlocking { repo.getColumns(id).single() }
        runBlocking { for (c in listOf("A", "B", "C", "D")) repo.insertRow(id, mapOf(col.id to c)) }
        val vm = DataEntryViewModel(repo, id)
        idle()
        val ids = runBlocking { repo.loadRows(id) }.map { it.id }

        // Selecting deletes nothing.
        vm.toggleSelected(ids[1])
        vm.toggleSelected(ids[3])
        vm.toggleSelected(ids[0])
        vm.toggleSelected(ids[0])
        idle()
        assertEquals(setOf(ids[1], ids[3]), vm.state.value.selectedIds)
        assertEquals(4, runBlocking { repo.loadRows(id) }.size)

        val event = GlobalScope.async(Dispatchers.Unconfined, CoroutineStart.UNDISPATCHED) { vm.events.first() }
        vm.deleteSelected()
        idle()
        assertTrue(vm.state.value.selectedIds.isEmpty())
        assertEquals(listOf("A", "C"), runBlocking { repo.loadRows(id) }.map { it.values[col.id] })
        assertEquals(2, vm.state.value.totalRows)
        val deleted = runBlocking { event.await() } as DataEvent.RowsDeleted
        assertEquals(2, deleted.rows.size)

        vm.undoDelete(deleted.rows)
        idle()
        val back = runBlocking { repo.loadRows(id) }
        assertEquals(ids, back.map { it.id })
        assertEquals(listOf("A", "B", "C", "D"), back.map { it.values[col.id] })
        assertEquals(4, vm.state.value.totalRows)

        // Select all, then select all again clears.
        vm.toggleSelectAll(); idle()
        assertEquals(ids.toSet(), vm.state.value.selectedIds)
        vm.toggleSelectAll(); idle()
        assertTrue(vm.state.value.selectedIds.isEmpty())
    }
}
