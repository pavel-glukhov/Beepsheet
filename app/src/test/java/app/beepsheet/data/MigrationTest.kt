package app.beepsheet.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Builds a real v1 database from the exported schema, then opens it with the current app code. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MigrationTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun v1SheetsSurviveAndStayInNormalMode() {
        val schema = JSONObject(File("schemas/app.beepsheet.data.AppDatabase/1.json").readText()).getJSONObject("database")
        val file = context.getDatabasePath("mig.db").apply { parentFile?.mkdirs(); delete() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val e = entities.getJSONObject(i)
                val table = e.getString("tableName")
                db.execSQL(e.getString("createSql").replace("\${TABLE_NAME}", table))
                val indices = e.optJSONArray("indices") ?: continue
                for (j in 0 until indices.length()) {
                    db.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table))
                }
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            db.execSQL("INSERT INTO sheets (id, name, createdAt, updatedAt) VALUES (1, 'Old', 1, 1)")
            db.execSQL("INSERT INTO columns (id, sheetId, position, name, type, scannable, isUnique, pinned, options) VALUES (1, 1, 0, 'Code', 'TEXT', 1, 1, 0, '')")
            db.version = 1
        }

        val room = Room.databaseBuilder(context, AppDatabase::class.java, "mig.db")
            .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3).allowMainThreadQueries().build()
        val repo = SheetRepository(room)
        val sheet = runBlocking { repo.getSheet(1) }!!
        assertEquals("Old", sheet.name)
        assertFalse(sheet.countMode)
        assertEquals(null, sheet.countKeyColumnId)
        assertEquals(1, runBlocking { repo.getColumns(1) }.size)
        // v3: old sheets are not in the archive.
        assertEquals(null, sheet.archivedAt)
        assertEquals(listOf(1L), runBlocking { repo.observeSheets().first() }.map { it.id })
        room.close()
    }
}
