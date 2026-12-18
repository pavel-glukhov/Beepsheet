package app.beepsheet.ui.data

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.beepsheet.R
import app.beepsheet.data.ColumnEntity
import app.beepsheet.data.ColumnType
import app.beepsheet.data.RowData
import app.beepsheet.data.SheetRepository
import app.beepsheet.ui.common.CellText
import app.beepsheet.ui.common.UiFormat
import java.math.BigDecimal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** A row with its stable number (1-based position in creation order). */
data class DisplayRow(val number: Int, val row: RowData)

/** Sort by a column id, or by row number when columnId == null. */
data class SortSpec(val columnId: Long?, val ascending: Boolean)

/** Search over all columns, or over one column when [columnId] is set. Case is ignored. */
data class RowFilter(val query: String = "", val columnId: Long? = null) {
    val active get() = query.isNotBlank()

    fun matches(row: RowData, columns: List<ColumnEntity>, text: CellText): Boolean {
        val q = query.trim()
        if (q.isEmpty()) return true
        for (c in columns) {
            if (columnId != null && c.id != columnId) continue
            val raw = row.values[c.id] ?: continue
            if (raw.contains(q, ignoreCase = true) || text.display(c, raw).contains(q, ignoreCase = true)) return true
        }
        return false
    }
}

data class DuplicatePrompt(
    val columnId: Long,
    val columnName: String,
    val value: String,
    val existingRowId: Long,
    val existingNumber: Int,
    val fromScan: Boolean,
)

data class DataUiState(
    val loading: Boolean = true,
    val sheetName: String = "",
    val columns: List<ColumnEntity> = emptyList(),
    val totalRows: Int = 0,
    val displayed: List<DisplayRow> = emptyList(),
    val sort: SortSpec = SortSpec(null, ascending = false),
    val filter: RowFilter = RowFilter(),
    /** The search bar is shown (it may still be empty). */
    val searchOpen: Boolean = false,
    val form: Map<Long, String> = emptyMap(),
    val fieldErrors: Map<Long, Int> = emptyMap(),
    @StringRes val formError: Int? = null,
    val editingRowId: Long? = null,
    val editingNumber: Int? = null,
    val duplicate: DuplicatePrompt? = null,
    /** Columns still waiting for a scan; the scanner is open while this is non-empty. */
    val scanQueue: List<Long> = emptyList(),
    /** Number of fields in the current scan run, for the "2 of 3" hint. */
    val scanTotal: Int = 0,
    val saving: Boolean = false,
    val countMode: Boolean = false,
    val countKeyId: Long? = null,
    val countQtyId: Long? = null,
    /** Result of the last counting scan, shown on the scanner. */
    val countFeedback: CountFeedback? = null,
    /** Rows picked with a long press; non-empty means the table is in selection mode. */
    val selectedIds: Set<Long> = emptySet(),
) {
    val selecting get() = selectedIds.isNotEmpty()
    /** Counting is on and both of its columns still exist. */
    val countActive get() = countMode && columns.any { it.id == countKeyId } && columns.any { it.id == countQtyId }
    val scannerOpen get() = scanQueue.isNotEmpty()
    val scannableColumns get() = columns.filter { it.scannable && it.type.canScan }
    /** Rows left after the search, or null when nothing is filtered out. */
    val filteredIds: Set<Long>? get() = if (filter.active) displayed.mapTo(HashSet()) { it.row.id } else null
}

data class CountFeedback(val isNew: Boolean, val total: String, val tick: Int)

/** Lets the screen's data changes reach auto-export without the ViewModel knowing about files. */
interface ChangeListener {
    fun changed(sheetId: Long)
    fun flush(sheetId: Long)
}

sealed interface DataEvent {
    data object ScanAccepted : DataEvent
    data object Alert : DataEvent
    data object RowSaved : DataEvent
    /** [rows] are in creation order; [number] is the row number when a single row was deleted. */
    data class RowsDeleted(val rows: List<RowData>, val number: Int) : DataEvent
    data class Message(@StringRes val text: Int) : DataEvent
    /** A counting scan or save; [before] is null when a new row was created. */
    data class Counted(val before: RowData?, val after: RowData, val number: Int, val total: String) : DataEvent
}

class DataEntryViewModel(
    private val repo: SheetRepository,
    private val sheetId: Long,
    private val listener: ChangeListener? = null,
    private val cellText: CellText = CellText("Yes", "No"),
) : ViewModel() {

    private val _state = MutableStateFlow(DataUiState())
    val state: StateFlow<DataUiState> = _state.asStateFlow()
    private val _events = MutableSharedFlow<DataEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<DataEvent> = _events

    /** All rows in creation order; the source for numbering, sorting and export order. */
    private var rows: List<RowData> = emptyList()
    private var numbers: Map<Long, Int> = emptyMap()
    /** (columnId, value) pairs the user chose to add despite a duplicate. */
    private val allowedDuplicates = mutableSetOf<Pair<Long, String>>()
    private var sortJob: Job? = null
    /** Fast repeated scans must not create the same new row twice. */
    private val countLock = Mutex()

    init {
        viewModelScope.launch {
            repo.observeSheet(sheetId).filterNotNull().collect { s ->
                _state.update {
                    it.copy(sheetName = s.name, countMode = s.countMode, countKeyId = s.countKeyColumnId, countQtyId = s.countQtyColumnId)
                }
            }
        }
        viewModelScope.launch {
            // Reload when the structure changes (e.g. after editing it); values survive since cells use column ids.
            repo.observeColumns(sheetId).distinctUntilChanged().collect { cols ->
                val loaded = repo.loadRows(sheetId)
                val ids = cols.map { it.id }.toSet()
                _state.update { s ->
                    s.copy(
                        loading = false,
                        columns = cols,
                        form = s.form.filterKeys { it in ids },
                        sort = if (s.sort.columnId != null && s.sort.columnId !in ids) SortSpec(null, false) else s.sort,
                        filter = if (s.filter.columnId != null && s.filter.columnId !in ids) s.filter.copy(columnId = null) else s.filter,
                        scanQueue = emptyList(),
                    )
                }
                setRows(loaded)
            }
        }
    }

    // ----- form -----

    fun setValue(columnId: Long, value: String) = _state.update {
        it.copy(form = it.form + (columnId to value), fieldErrors = it.fieldErrors - columnId, formError = null)
    }

    /** Pinned fields keep their value after a row is saved. */
    fun togglePin(columnId: Long) {
        val col = _state.value.columns.firstOrNull { it.id == columnId } ?: return
        viewModelScope.launch { repo.setPinned(columnId, !col.pinned) }
    }

    fun startEdit(rowId: Long) {
        val row = rows.firstOrNull { it.id == rowId } ?: return
        allowedDuplicates.clear()
        _state.update {
            it.copy(
                form = row.values, editingRowId = row.id, editingNumber = numbers[row.id],
                fieldErrors = emptyMap(), formError = null, scanQueue = emptyList(), duplicate = null,
            )
        }
    }

    fun cancelEdit() {
        allowedDuplicates.clear()
        _state.update { it.copy(form = emptyMap(), editingRowId = null, editingNumber = null, fieldErrors = emptyMap(), formError = null) }
    }

    fun save() {
        val s = _state.value
        if (s.saving) return
        viewModelScope.launch { saveInternal() }
    }

    private suspend fun saveInternal() {
        val s = _state.value
        val values = mutableMapOf<Long, String>()
        val errors = mutableMapOf<Long, Int>()
        for (c in s.columns) {
            val raw = s.form[c.id]?.trim().orEmpty()
            when (c.type) {
                ColumnType.DATETIME_AUTO -> Unit
                ColumnType.NUMBER -> if (raw.isNotEmpty()) {
                    val n = normalizeNumber(raw)
                    if (n == null) errors[c.id] = R.string.error_not_number else values[c.id] = n
                }
                ColumnType.DATE -> if (raw.isNotEmpty()) {
                    if (UiFormat.parseDate(raw) == null) errors[c.id] = R.string.error_not_date else values[c.id] = raw
                }
                ColumnType.TEXT, ColumnType.BOOLEAN, ColumnType.LIST -> if (raw.isNotEmpty()) values[c.id] = raw
            }
        }
        if (errors.isNotEmpty()) {
            _state.update { it.copy(fieldErrors = errors) }
            _events.emit(DataEvent.Alert)
            return
        }
        if (values.isEmpty()) {
            _state.update { it.copy(formError = R.string.error_empty_row) }
            return
        }
        _state.update { it.copy(saving = true) }
        try {
            if (s.countActive && s.editingRowId == null && values[s.countKeyId] != null) {
                val key = s.countKeyId!!
                val qty = s.countQtyId!!
                val increment = values[qty]?.toBigDecimalOrNull() ?: BigDecimal.ONE
                countValue(values.getValue(key), increment, values - key - qty, pinnedOnNew = false)
                _state.update { it.copy(form = emptyMap(), fieldErrors = emptyMap(), formError = null) }
                return
            }
            // Duplicates are caught before the row is written.
            for (c in s.columns) {
                val v = values[c.id] ?: continue
                if (!c.unique || (c.id to v) in allowedDuplicates) continue
                val dup = repo.findDuplicate(c.id, v, s.editingRowId)
                if (dup != null) {
                    _state.update {
                        it.copy(duplicate = DuplicatePrompt(c.id, c.name, v, dup, numbers[dup] ?: 0, fromScan = false))
                    }
                    _events.emit(DataEvent.Alert)
                    return
                }
            }
            val editing = s.editingRowId?.let { id -> rows.firstOrNull { it.id == id } }
            for (c in s.columns) if (c.type == ColumnType.DATETIME_AUTO) {
                values[c.id] = editing?.values?.get(c.id) ?: System.currentTimeMillis().toString()
            }
            if (editing != null) {
                val updated = repo.updateRow(sheetId, editing, values)
                setRows(rows.map { if (it.id == updated.id) updated else it })
            } else {
                val inserted = repo.insertRow(sheetId, values)
                setRows(rows + inserted)
            }
            listener?.changed(sheetId)
            allowedDuplicates.clear()
            _state.update {
                it.copy(
                    form = it.form.filterKeys { id -> it.columns.firstOrNull { c -> c.id == id }?.pinned == true },
                    editingRowId = null, editingNumber = null, fieldErrors = emptyMap(), formError = null,
                )
            }
            _events.emit(DataEvent.RowSaved)
        } finally {
            _state.update { it.copy(saving = false) }
        }
    }

    // ----- duplicates -----

    fun duplicateSkip() {
        val d = _state.value.duplicate ?: return
        _state.update {
            // From the scanner: keep waiting for the same field. From the form: clear the offending field.
            if (d.fromScan) it.copy(duplicate = null)
            else it.copy(duplicate = null, form = it.form - d.columnId)
        }
    }

    fun duplicateAddAnyway() {
        val d = _state.value.duplicate ?: return
        allowedDuplicates += d.columnId to d.value
        _state.update { it.copy(duplicate = null) }
        if (d.fromScan) acceptScan(d.columnId, d.value) else save()
    }

    fun duplicateOpenExisting() {
        val d = _state.value.duplicate ?: return
        _state.update { it.copy(duplicate = null, scanQueue = emptyList()) }
        startEdit(d.existingRowId)
    }

    // ----- scanning -----

    /** "Scan" button: fills every empty scannable field in column order (all of them if none is empty). */
    fun startScanAll() {
        val s = _state.value
        if (s.countActive) {
            // Counting: the scanner stays on the code column until closed.
            _state.update { it.copy(scanQueue = listOf(s.countKeyId!!), scanTotal = 1) }
            return
        }
        val scannable = s.scannableColumns
        if (scannable.isEmpty()) return
        val empty = scannable.filter { s.form[it.id].isNullOrBlank() }
        // With everything filled, rescan all fields except pinned ones (unless only pinned ones are scannable).
        val refill = scannable.filterNot { it.pinned }.ifEmpty { scannable }
        val queue = (empty.ifEmpty { refill }).map { c -> c.id }
        _state.update { it.copy(scanQueue = queue, scanTotal = queue.size) }
    }

    fun startScanField(columnId: Long) = _state.update { it.copy(scanQueue = listOf(columnId), scanTotal = 1) }

    fun closeScanner() = _state.update { it.copy(scanQueue = emptyList()) }

    fun onScanned(raw: String) {
        val s = _state.value
        if (s.duplicate != null) return
        val colId = s.scanQueue.firstOrNull() ?: return
        val col = s.columns.firstOrNull { it.id == colId } ?: return
        if (s.countActive && colId == s.countKeyId) {
            val value = if (col.type == ColumnType.NUMBER) normalizeNumber(raw.trim()) else raw.trim()
            if (value.isNullOrEmpty()) {
                _events.tryEmit(DataEvent.Alert)
                _events.tryEmit(DataEvent.Message(R.string.error_not_number))
                return
            }
            viewModelScope.launch {
                countValue(value, BigDecimal.ONE, emptyMap(), pinnedOnNew = true)
                _events.emit(DataEvent.ScanAccepted)
            }
            return
        }
        val value = when (col.type) {
            ColumnType.NUMBER -> normalizeNumber(raw.trim()) ?: run {
                _events.tryEmit(DataEvent.Alert)
                _events.tryEmit(DataEvent.Message(R.string.error_not_number))
                return
            }
            else -> raw.trim()
        }
        if (value.isEmpty()) return
        if (col.unique && (colId to value) !in allowedDuplicates) {
            viewModelScope.launch {
                val dup = repo.findDuplicate(colId, value, s.editingRowId)
                if (dup != null) {
                    _state.update {
                        it.copy(duplicate = DuplicatePrompt(colId, col.name, value, dup, numbers[dup] ?: 0, fromScan = true))
                    }
                    _events.emit(DataEvent.Alert)
                } else {
                    acceptScan(colId, value)
                }
            }
        } else {
            acceptScan(colId, value)
        }
    }

    private fun acceptScan(columnId: Long, value: String) {
        val remaining = _state.value.scanQueue.drop(1)
        _state.update {
            it.copy(
                form = it.form + (columnId to value),
                fieldErrors = it.fieldErrors - columnId,
                formError = null,
                // Keep the last field's scanner up briefly so the confirmed value stays visible.
                scanQueue = if (remaining.isEmpty()) it.scanQueue else remaining,
            )
        }
        _events.tryEmit(DataEvent.ScanAccepted)
        if (remaining.isEmpty()) viewModelScope.launch {
            delay(SCAN_CONFIRM_MS)
            _state.update { if (it.scanQueue == listOf(columnId)) it.copy(scanQueue = emptyList()) else it }
        }
    }

    // ----- counting -----

    /**
     * Adds [increment] to the row whose code is [code], or creates that row. The scanner stays open.
     * With [pinnedOnNew], a new row also gets the pinned fields' current values (e.g. the warehouse).
     */
    private suspend fun countValue(code: String, increment: BigDecimal, extra: Map<Long, String>, pinnedOnNew: Boolean) = countLock.withLock {
        val s = _state.value
        val key = s.countKeyId ?: return@withLock
        val qty = s.countQtyId ?: return@withLock
        val existingId = repo.findDuplicate(key, code, null)
        val existing = existingId?.let { id -> rows.firstOrNull { it.id == id } }
        val event: DataEvent.Counted
        if (existing != null) {
            val current = existing.values[qty]?.toBigDecimalOrNull() ?: BigDecimal.ZERO
            val total = plain(current + increment)
            val updated = repo.updateRow(sheetId, existing, existing.values + extra.filterValues { it.isNotEmpty() } + (qty to total))
            setRows(rows.map { if (it.id == updated.id) updated else it })
            event = DataEvent.Counted(existing, updated, numbers[updated.id] ?: 0, total)
        } else {
            val values = mutableMapOf<Long, String>()
            if (pinnedOnNew) for (c in s.columns) {
                val v = s.form[c.id]?.trim()
                if (c.pinned && !v.isNullOrEmpty() && c.type != ColumnType.DATETIME_AUTO) values[c.id] = v
            }
            values += extra
            values[key] = code
            values[qty] = plain(increment)
            for (c in s.columns) if (c.type == ColumnType.DATETIME_AUTO) values[c.id] = System.currentTimeMillis().toString()
            val inserted = repo.insertRow(sheetId, values)
            setRows(rows + inserted)
            event = DataEvent.Counted(null, inserted, numbers[inserted.id] ?: 0, plain(increment))
        }
        listener?.changed(sheetId)
        _state.update {
            it.copy(countFeedback = CountFeedback(event.before == null, event.total, (it.countFeedback?.tick ?: 0) + 1))
        }
        _events.emit(event)
    }

    fun undoCount(e: DataEvent.Counted) {
        viewModelScope.launch {
            if (e.before == null) {
                repo.deleteRow(sheetId, e.after.id)
                setRows(rows.filterNot { it.id == e.after.id })
            } else {
                val current = rows.firstOrNull { it.id == e.after.id } ?: return@launch
                val restored = repo.updateRow(sheetId, current, e.before.values)
                setRows(rows.map { if (it.id == restored.id) restored else it })
            }
            listener?.changed(sheetId)
        }
    }

    private fun plain(v: BigDecimal): String = if (v.signum() == 0) "0" else v.stripTrailingZeros().toPlainString()

    override fun onCleared() {
        listener?.flush(sheetId)
    }

    // ----- table -----

    fun toggleSort(columnId: Long?) = _state.update { s ->
        val cur = s.sort
        val next = when {
            cur.columnId != columnId -> SortSpec(columnId, ascending = true)
            cur.ascending -> SortSpec(columnId, ascending = false)
            else -> SortSpec(null, ascending = false) // back to default: newest first
        }
        s.copy(sort = next)
    }.also { resort() }

    fun openSearch() = _state.update { it.copy(searchOpen = true) }

    fun closeSearch() {
        _state.update { it.copy(searchOpen = false, filter = RowFilter()) }
        resort()
    }

    fun setQuery(query: String) {
        _state.update { it.copy(filter = it.filter.copy(query = query)) }
        resort()
    }

    fun setFilterColumn(columnId: Long?) {
        _state.update { it.copy(filter = it.filter.copy(columnId = columnId)) }
        resort()
    }

    // ----- selection and delete -----

    /** Long press: starts selection mode, or adds/removes the row when it is already on. */
    fun toggleSelected(rowId: Long) = _state.update {
        val sel = it.selectedIds
        it.copy(selectedIds = if (rowId in sel) sel - rowId else sel + rowId)
    }

    /** Selects every row on screen (all found rows while searching), or clears when all are selected. */
    fun toggleSelectAll() = _state.update { s ->
        val visible = s.displayed.mapTo(HashSet()) { it.row.id }
        s.copy(selectedIds = if (s.selectedIds.containsAll(visible)) emptySet() else visible)
    }

    fun clearSelection() = _state.update { it.copy(selectedIds = emptySet()) }

    fun deleteSelected() {
        val ids = _state.value.selectedIds
        val picked = rows.filter { it.id in ids }
        _state.update { it.copy(selectedIds = emptySet()) }
        if (picked.isEmpty()) return
        val number = if (picked.size == 1) numbers[picked[0].id] ?: 0 else 0
        viewModelScope.launch {
            repo.deleteRows(sheetId, picked.map { it.id })
            listener?.changed(sheetId)
            if (_state.value.editingRowId in ids) cancelEdit()
            setRows(rows.filterNot { it.id in ids })
            _events.emit(DataEvent.RowsDeleted(picked, number))
        }
    }

    fun undoDelete(deleted: List<RowData>) {
        viewModelScope.launch {
            repo.restoreRows(sheetId, deleted, _state.value.columns.map { it.id }.toSet())
            listener?.changed(sheetId)
            setRows((rows + deleted).sortedBy { it.id })
        }
    }

    private fun setRows(newRows: List<RowData>) {
        rows = newRows
        numbers = HashMap<Long, Int>(newRows.size * 2).apply { newRows.forEachIndexed { i, r -> put(r.id, i + 1) } }
        if (_state.value.selectedIds.any { it !in numbers }) {
            _state.update { s -> s.copy(selectedIds = s.selectedIds.filterTo(HashSet()) { it in numbers }) }
        }
        resort()
    }

    private fun resort() {
        sortJob?.cancel()
        val snapshot = rows
        val nums = numbers
        val s = _state.value
        sortJob = viewModelScope.launch {
            val sorted = withContext(Dispatchers.Default) {
                val visible = if (s.filter.active) snapshot.filter { s.filter.matches(it, s.columns, cellText) } else snapshot
                sortRows(visible, nums, s.columns, s.sort)
            }
            _state.update { it.copy(displayed = sorted, totalRows = snapshot.size) }
        }
    }

    companion object {
        const val SCAN_CONFIRM_MS = 800L

        /** Accepts "12,5" and "1 000"; returns a plain decimal string or null. */
        fun normalizeNumber(raw: String): String? {
            val cleaned = raw.replace(' ', ' ').replace(" ", "").replace(',', '.')
            if (cleaned.isEmpty()) return null
            val bd = cleaned.toBigDecimalOrNull() ?: return null
            return if (bd.signum() == 0) "0" else bd.stripTrailingZeros().toPlainString()
        }

        fun sortRows(rows: List<RowData>, numbers: Map<Long, Int>, columns: List<ColumnEntity>, sort: SortSpec): List<DisplayRow> {
            val display = rows.map { DisplayRow(numbers[it.id] ?: 0, it) }
            val col = sort.columnId?.let { id -> columns.firstOrNull { it.id == id } }
            if (col == null) return if (sort.ascending) display else display.asReversed().toList()
            // Precompute sort keys once: parsing inside the comparator would be slow on 50 000 rows.
            val sorted: List<DisplayRow> = when (col.type) {
                ColumnType.NUMBER -> display.map { it to it.row.values[col.id]?.toBigDecimalOrNull() }
                    .sortedWith(compareBy(nullsLast<BigDecimal>()) { it.second }).map { it.first }
                ColumnType.DATETIME_AUTO -> display.map { it to it.row.values[col.id]?.toLongOrNull() }
                    .sortedWith(compareBy(nullsLast<Long>()) { it.second }).map { it.first }
                ColumnType.TEXT, ColumnType.DATE, ColumnType.BOOLEAN, ColumnType.LIST -> display.map { it to it.row.values[col.id] }
                    .sortedWith(compareBy(nullsLast(String.CASE_INSENSITIVE_ORDER)) { it.second }).map { it.first }
            }
            return if (sort.ascending) sorted else sorted.asReversed().toList()
        }
    }
}
