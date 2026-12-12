package app.beepsheet.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** Column types. MVP ships TEXT, NUMBER and DATETIME_AUTO; DATE, BOOLEAN and LIST come in 1.1. */
enum class ColumnType(val canScan: Boolean) {
    TEXT(true),
    NUMBER(true),
    DATETIME_AUTO(false);

    companion object {
        val MVP = listOf(TEXT, NUMBER, DATETIME_AUTO)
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
    val pinned: Boolean = false,
    /** List options for the LIST type (1.1), newline-separated. */
    val options: String = "",
)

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
)

/** One row as the UI and exporters see it: values keyed by column id. */
data class RowData(
    val id: Long,
    val createdAt: Long,
    val updatedAt: Long,
    val values: Map<Long, String>,
)
