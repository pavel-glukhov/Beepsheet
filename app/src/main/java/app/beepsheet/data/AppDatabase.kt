package app.beepsheet.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters

class Converters {
    @TypeConverter
    fun fromType(type: ColumnType): String = type.name

    @TypeConverter
    fun toType(value: String): ColumnType =
        ColumnType.entries.firstOrNull { it.name == value } ?: ColumnType.TEXT
}

@Database(
    entities = [SheetEntity::class, ColumnEntity::class, RowEntity::class, CellEntity::class],
    version = 1,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): SheetDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "beepsheet.db")
                // WAL is the default; each row is committed immediately.
                .build()
    }
}
