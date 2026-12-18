package app.beepsheet.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ArchiveTest {
    private var now = 1_000_000_000_000L
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
        .allowMainThreadQueries().build()
    private val repo = SheetRepository(db) { now }
    private val day = 24L * 60 * 60 * 1000

    @After fun close() = db.close()

    private fun sheet(name: String) = runBlocking {
        val id = repo.saveStructure(null, name, listOf(ColumnDraft(null, "Code", ColumnType.TEXT, scannable = true, unique = false)))
        val col = repo.getColumns(id).single()
        repo.insertRow(id, mapOf(col.id to "$name-1"))
        id
    }

    @Test fun deletedSheetKeepsItsRowsUntilPurged() = runBlocking {
        val a = sheet("A")
        val b = sheet("B")
        repo.archiveSheet(a)
        assertEquals(listOf(b), repo.observeSheets().first().map { it.id })
        assertEquals(listOf(a), repo.observeArchive().first().map { it.id })
        assertEquals(1, repo.loadRows(a).size)

        repo.restoreSheet(a)
        assertEquals(setOf(a, b), repo.observeSheets().first().map { it.id }.toSet())
        assertNull(repo.getSheet(a)!!.archivedAt)

        // 30 days: kept on day 29, gone on day 31.
        repo.archiveSheet(a)
        now += 29 * day
        assertEquals(0, repo.purgeArchive(30))
        now += 2 * day
        assertEquals(0, repo.purgeArchive(0)) // "always" never purges
        assertEquals(1, repo.purgeArchive(30))
        assertEquals(emptyList<Long>(), repo.observeArchive().first().map { it.id })
        assertEquals(0, repo.loadRows(a).size)

        repo.archiveSheet(b)
        repo.emptyArchive()
        assertEquals(0, repo.observeSheets().first().size + repo.observeArchive().first().size)
    }
}
