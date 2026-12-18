package app.beepsheet.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Column types and how their values are stored as text:
 * DATE as ISO "yyyy-MM-dd", BOOLEAN as "1"/"0", LIST as the chosen option, DATETIME_AUTO as epoch millis.
 */
enum class ColumnType(val canScan: Boolean) {
    TEXT(true),
    NUMBER(true),
    DATE(false),
    DATETIME_AUTO(false),
    BOOLEAN(false),
    LIST(false);

    /** Whether the unique flag makes sense for this type. */
    val canBeUnique get() = this != DATETIME_AUTO && this != BOOLEAN

    companion object {
        /** Order in the type picker. */
        val ALL = listOf(TEXT, NUMBER, DATE, DATETIME_AUTO, BOOLEAN, LIST)
        const val YES = "1"
        const val NO = "0"
    }
}

@Entity(tableName = "sheets")
data class SheetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long,
    /** Counting mode: scanning a code that already exists adds 1 to its quantity. */
    @ColumnInfo(defaultValue = "0") val countMode: Boolean = false,
    val countKeyColumnId: Long? = null,
    val countQtyColumnId: Long? = null,
    /** When the sheet was moved to the archive; null for a sheet in use. */
    val archivedAt: Long? = null,
)

@Entity(
    tableName = "columns",
    foreignKeys = [ForeignKey(
        entity = SheetEntity::class, parentColumns = ["id"], childColumns = ["sheetId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("sheetId")],
)
data class ColumnEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sheetId: Long,
    val position: Int,
    val name: String,
    val type: ColumnType,
    val scannable: Boolean,
    @ColumnInfo(name = "isUnique") val unique: Boolean,
    /** The form keeps a pinned field's value after saving a row. */
    val pinned: Boolean = false,
    /** Options of a LIST column, newline-separated. */
    val options: String = "",
) {
    val optionList: List<String> get() = splitOptions(options)

    companion object {
        fun splitOptions(raw: String): List<String> = raw.split('\n').map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        fun joinOptions(list: List<String>): String = list.map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString("\n")
    }
}

/** Table is named data_rows because ROWS is an SQL keyword. */
@Entity(
    tableName = "data_rows",
    foreignKeys = [ForeignKey(
        entity = SheetEntity::class, parentColumns = ["id"], childColumns = ["sheetId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("sheetId")],
)
data class RowEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sheetId: Long,
    val createdAt: Long,
    val updatedAt: Long,
)

/** Values are bound to the column id, not its name, so renaming never breaks data. */
@Entity(
    tableName = "cells",
    primaryKeys = ["rowId", "columnId"],
    foreignKeys = [
        ForeignKey(
            entity = RowEntity::class, parentColumns = ["id"], childColumns = ["rowId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = ColumnEntity::class, parentColumns = ["id"], childColumns = ["columnId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["columnId", "value"])],
)
data class CellEntity(
    val rowId: Long,
    val columnId: Long,
    val value: String,
)

data class SheetSummary(
    val id: Long,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long,
    val rowCount: Int,
    val columnCount: Int,
    val archivedAt: Long? = null,
)

/** One row as the UI and exporters see it: values keyed by column id. */
data class RowData(
    val id: Long,
    val createdAt: Long,
    val updatedAt: Long,
    val values: Map<Long, String>,
)
