package app.beepsheet.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SheetDao {
    @Query(
        """SELECT s.id, s.name, s.createdAt, s.updatedAt,
           (SELECT COUNT(*) FROM data_rows r WHERE r.sheetId = s.id) AS rowCount,
           (SELECT COUNT(*) FROM columns c WHERE c.sheetId = s.id) AS columnCount, s.archivedAt
           FROM sheets s WHERE s.archivedAt IS NULL ORDER BY s.updatedAt DESC"""
    )
    fun observeSheets(): Flow<List<SheetSummary>>

    @Query(
        """SELECT s.id, s.name, s.createdAt, s.updatedAt,
           (SELECT COUNT(*) FROM data_rows r WHERE r.sheetId = s.id) AS rowCount,
           (SELECT COUNT(*) FROM columns c WHERE c.sheetId = s.id) AS columnCount, s.archivedAt
           FROM sheets s WHERE s.archivedAt IS NOT NULL ORDER BY s.archivedAt DESC"""
    )
    fun observeArchive(): Flow<List<SheetSummary>>

    @Query("UPDATE sheets SET archivedAt = :time WHERE id = :id")
    suspend fun setArchived(id: Long, time: Long?)

    @Query("DELETE FROM sheets WHERE archivedAt IS NOT NULL AND archivedAt < :before")
    suspend fun purgeArchive(before: Long): Int

    @Query("DELETE FROM sheets WHERE archivedAt IS NOT NULL")
    suspend fun emptyArchive()

    @Query("SELECT * FROM sheets WHERE id = :id")
    suspend fun getSheet(id: Long): SheetEntity?

    @Query("SELECT * FROM sheets WHERE id = :id")
    fun observeSheet(id: Long): Flow<SheetEntity?>

    @Insert
    suspend fun insertSheet(sheet: SheetEntity): Long

    @Update
    suspend fun updateSheet(sheet: SheetEntity)

    @Query("UPDATE sheets SET updatedAt = :time WHERE id = :id")
    suspend fun touchSheet(id: Long, time: Long)

    @Query("DELETE FROM sheets WHERE id = :id")
    suspend fun deleteSheet(id: Long)

    // Columns

    @Query("SELECT * FROM columns WHERE sheetId = :sheetId ORDER BY position")
    suspend fun getColumns(sheetId: Long): List<ColumnEntity>

    @Query("SELECT * FROM columns WHERE sheetId = :sheetId ORDER BY position")
    fun observeColumns(sheetId: Long): Flow<List<ColumnEntity>>

    @Insert
    suspend fun insertColumn(column: ColumnEntity): Long

    @Update
    suspend fun updateColumn(column: ColumnEntity)

    @Query("UPDATE columns SET pinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: Long, pinned: Boolean)

    @Query("DELETE FROM columns WHERE id IN (:ids)")
    suspend fun deleteColumns(ids: List<Long>)

    // Rows and cells

    @Insert
    suspend fun insertRow(row: RowEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCells(cells: List<CellEntity>)

    @Query("UPDATE data_rows SET updatedAt = :time WHERE id = :id")
    suspend fun touchRow(id: Long, time: Long)

    @Query("DELETE FROM cells WHERE rowId = :rowId")
    suspend fun deleteCellsOfRow(rowId: Long)

    @Query("DELETE FROM data_rows WHERE id = :id")
    suspend fun deleteRow(id: Long)

    @Query("DELETE FROM data_rows WHERE id IN (:ids)")
    suspend fun deleteRows(ids: List<Long>)

    @Query("SELECT * FROM data_rows WHERE sheetId = :sheetId ORDER BY id")
    suspend fun getRows(sheetId: Long): List<RowEntity>

    @Query(
        """SELECT c.* FROM cells c INNER JOIN data_rows r ON r.id = c.rowId
           WHERE r.sheetId = :sheetId"""
    )
    suspend fun getCells(sheetId: Long): List<CellEntity>

    @Query("SELECT COUNT(*) FROM data_rows WHERE sheetId = :sheetId")
    suspend fun rowCount(sheetId: Long): Int

    /** Uses the (columnId, value) index: instant even on large sheets. */
    @Query(
        """SELECT rowId FROM cells WHERE columnId = :columnId AND value = :value
           AND rowId != :excludeRowId LIMIT 1"""
    )
    suspend fun findDuplicate(columnId: Long, value: String, excludeRowId: Long): Long?
}
