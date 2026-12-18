package app.beepsheet.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

class Converters {
    @TypeConverter
    fun fromType(type: ColumnType): String = type.name

    @TypeConverter
    fun toType(value: String): ColumnType =
        ColumnType.entries.firstOrNull { it.name == value } ?: ColumnType.TEXT
}

@Database(
    entities = [SheetEntity::class, ColumnEntity::class, RowEntity::class, CellEntity::class],
    version = 3,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): SheetDao

    companion object {
        /** v2 adds counting mode to sheets. Existing sheets keep their data and stay in normal mode. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sheets ADD COLUMN countMode INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE sheets ADD COLUMN countKeyColumnId INTEGER")
                db.execSQL("ALTER TABLE sheets ADD COLUMN countQtyColumnId INTEGER")
            }
        }

        /** v3 adds the archive: a deleted sheet keeps its data until the archive is cleaned. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sheets ADD COLUMN archivedAt INTEGER")
            }
        }

        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "beepsheet.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                // WAL is the default; each row is committed immediately.
                .build()
    }
}
