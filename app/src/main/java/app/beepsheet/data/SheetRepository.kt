package app.beepsheet.data

import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/** Column as edited in the sheet builder. id == null means a new column. */
data class ColumnDraft(
    val id: Long?,
    val name: String,
    val type: ColumnType,
    val scannable: Boolean,
    val unique: Boolean,
    val pinned: Boolean = false,
    val options: List<String> = emptyList(),
)

/** Counting mode settings as chosen in the builder; columns are given by their index in the draft list. */
data class CountSettings(val keyIndex: Int, val qtyIndex: Int)

class SheetRepository(private val db: AppDatabase, private val clock: () -> Long = System::currentTimeMillis) {
    private val dao = db.dao()

    fun observeSheets(): Flow<List<SheetSummary>> = dao.observeSheets()
    fun observeSheet(id: Long): Flow<SheetEntity?> = dao.observeSheet(id)
    fun observeColumns(sheetId: Long): Flow<List<ColumnEntity>> = dao.observeColumns(sheetId)

    suspend fun getSheet(id: Long) = dao.getSheet(id)
    suspend fun getColumns(sheetId: Long) = dao.getColumns(sheetId)
    suspend fun rowCount(sheetId: Long) = dao.rowCount(sheetId)

    /** Creates or updates a sheet's structure. Existing columns keep their ids, so their data stays. */
    suspend fun saveStructure(
        sheetId: Long?,
        name: String,
        columns: List<ColumnDraft>,
        count: CountSettings? = null,
    ): Long =
        db.withTransaction {
            val now = clock()
            val id = if (sheetId == null) {
                dao.insertSheet(SheetEntity(name = name.trim(), createdAt = now, updatedAt = now))
            } else {
                val sheet = requireNotNull(dao.getSheet(sheetId)) { "Sheet $sheetId not found" }
                dao.updateSheet(sheet.copy(name = name.trim(), updatedAt = now))
                sheetId
            }
            val keep = columns.mapNotNull { it.id }.toSet()
            val removed = dao.getColumns(id).map { it.id }.filter { it !in keep }
            if (removed.isNotEmpty()) dao.deleteColumns(removed)
            val ids = columns.mapIndexed { index, d ->
                val entity = ColumnEntity(
                    id = d.id ?: 0,
                    sheetId = id,
                    position = index,
                    name = d.name.trim(),
                    type = d.type,
                    scannable = d.scannable && d.type.canScan,
                    unique = d.unique && d.type.canBeUnique,
                    pinned = d.pinned,
                    options = if (d.type == ColumnType.LIST) ColumnEntity.joinOptions(d.options) else "",
                )
                if (d.id == null) dao.insertColumn(entity) else { dao.updateColumn(entity); d.id }
            }
            val sheet = requireNotNull(dao.getSheet(id))
            dao.updateSheet(
                sheet.copy(
                    countMode = count != null,
                    countKeyColumnId = count?.let { ids.getOrNull(it.keyIndex) },
                    countQtyColumnId = count?.let { ids.getOrNull(it.qtyIndex) },
                )
            )
            id
        }

    /** Deletes a sheet and all its rows for good. */
    suspend fun deleteSheet(id: Long) = dao.deleteSheet(id)

    fun observeArchive(): Flow<List<SheetSummary>> = dao.observeArchive()

    /** "Delete" in the sheet list: the sheet moves to the archive and can be restored. */
    suspend fun archiveSheet(id: Long) = dao.setArchived(id, clock())

    suspend fun restoreSheet(id: Long) = dao.setArchived(id, null)

    suspend fun emptyArchive() = dao.emptyArchive()

    /** Deletes sheets archived more than [days] days ago; 0 keeps them forever. */
    suspend fun purgeArchive(days: Int): Int =
        if (days <= 0) 0 else dao.purgeArchive(clock() - days * 24L * 60 * 60 * 1000)

    /** Pins or unpins a field right from the data form. */
    suspend fun setPinned(columnId: Long, pinned: Boolean) = dao.setPinned(columnId, pinned)

    /** All rows of a sheet in creation order. */
    suspend fun loadRows(sheetId: Long): List<RowData> = withContext(Dispatchers.IO) {
        val (rows, cells) = db.withTransaction { dao.getRows(sheetId) to dao.getCells(sheetId) }
        val byRow = HashMap<Long, HashMap<Long, String>>(rows.size * 2)
        for (c in cells) byRow.getOrPut(c.rowId) { HashMap(8) }[c.columnId] = c.value
        rows.map { RowData(it.id, it.createdAt, it.updatedAt, byRow[it.id] ?: emptyMap()) }
    }

    suspend fun findDuplicate(columnId: Long, value: String, excludeRowId: Long?): Long? =
        dao.findDuplicate(columnId, value, excludeRowId ?: -1L)

    suspend fun insertRow(sheetId: Long, values: Map<Long, String>): RowData = db.withTransaction {
        val now = clock()
        val rowId = dao.insertRow(RowEntity(sheetId = sheetId, createdAt = now, updatedAt = now))
        val clean = values.filterValues { it.isNotEmpty() }
        dao.insertCells(clean.map { CellEntity(rowId, it.key, it.value) })
        dao.touchSheet(sheetId, now)
        RowData(rowId, now, now, clean)
    }

    suspend fun updateRow(sheetId: Long, row: RowData, values: Map<Long, String>): RowData =
        db.withTransaction {
            val now = clock()
            val clean = values.filterValues { it.isNotEmpty() }
            dao.deleteCellsOfRow(row.id)
            dao.insertCells(clean.map { CellEntity(row.id, it.key, it.value) })
            dao.touchRow(row.id, now)
            dao.touchSheet(sheetId, now)
            row.copy(updatedAt = now, values = clean)
        }

    suspend fun deleteRow(sheetId: Long, rowId: Long) = deleteRows(sheetId, listOf(rowId))

    suspend fun deleteRows(sheetId: Long, rowIds: List<Long>) = db.withTransaction {
        rowIds.chunked(500).forEach { dao.deleteRows(it) }
        dao.touchSheet(sheetId, clock())
    }

    /** Undo of a delete: puts the rows back with their original ids and dates. */
    suspend fun restoreRows(sheetId: Long, rows: List<RowData>, validColumns: Set<Long>) = db.withTransaction {
        for (row in rows) {
            dao.insertRow(RowEntity(row.id, sheetId, row.createdAt, row.updatedAt))
            dao.insertCells(
                row.values.filterKeys { it in validColumns }.map { CellEntity(row.id, it.key, it.value) }
            )
        }
        dao.touchSheet(sheetId, clock())
    }
}
