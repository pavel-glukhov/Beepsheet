package app.beepsheet.ui.editor

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.beepsheet.R
import app.beepsheet.data.ColumnDraft
import app.beepsheet.data.ColumnType
import app.beepsheet.data.CountSettings
import app.beepsheet.data.SheetRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class EditableColumn(
    /** Stable UI key (survives reordering). */
    val key: Long,
    /** Database id, null for a column added in this session. */
    val id: Long?,
    val name: String,
    val type: ColumnType,
    val scannable: Boolean,
    val unique: Boolean,
    val pinned: Boolean = false,
    /** Options of a LIST column. Kept while the type is switched around, saved only for LIST. */
    val options: List<String> = emptyList(),
)

/** Adds list options; several can be pasted at once, one per line or separated by ";". */
fun EditableColumn.withOptionsAdded(text: String): EditableColumn {
    val added = text.split('\n', ';').map { it.trim() }.filter { it.isNotEmpty() }
    return copy(options = (options + added).distinctBy { it.lowercase() })
}

data class EditorState(
    val loading: Boolean = true,
    val isNew: Boolean = true,
    val name: String = "",
    val columns: List<EditableColumn> = emptyList(),
    val rowCount: Int = 0,
    @StringRes val nameError: Int? = null,
    val columnErrors: Map<Long, Int> = emptyMap(),
    @StringRes val generalError: Int? = null,
    val saving: Boolean = false,
    /** Counting mode; columns are referenced by their UI key. */
    val countMode: Boolean = false,
    val countKeyKey: Long? = null,
    val countQtyKey: Long? = null,
    @StringRes val countError: Int? = null,
) {
    val keyCandidates get() = columns.filter { it.type == ColumnType.TEXT || it.type == ColumnType.NUMBER }
    val qtyCandidates get() = columns.filter { it.type == ColumnType.NUMBER && it.key != countKeyKey }
}

class SheetEditorViewModel(
    private val repo: SheetRepository,
    private val sheetId: Long?,
    copyFrom: Long?,
    private val texts: Texts,
    private val listener: app.beepsheet.ui.data.ChangeListener? = null,
) : ViewModel() {

    /** Localized defaults, resolved by the screen. */
    class Texts(
        val defaultColumn: String,
        val newColumn: (Int) -> String,
        val copyOf: (String) -> String,
        val qtyColumn: String,
    )

    private var nextKey = 1L
    private val _state = MutableStateFlow(EditorState(isNew = sheetId == null))
    val state: StateFlow<EditorState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val source = sheetId ?: copyFrom
            if (source == null) {
                _state.update {
                    it.copy(
                        loading = false,
                        columns = listOf(EditableColumn(nextKey++, null, texts.defaultColumn, ColumnType.TEXT, scannable = true, unique = false)),
                    )
                }
            } else {
                val sheet = repo.getSheet(source)
                val dbCols = repo.getColumns(source)
                val keyById = mutableMapOf<Long, Long>()
                val cols = dbCols.map {
                    keyById[it.id] = nextKey
                    EditableColumn(
                        key = nextKey++,
                        id = if (sheetId != null) it.id else null, // a duplicate gets fresh columns
                        name = it.name, type = it.type, scannable = it.scannable, unique = it.unique, pinned = it.pinned,
                        options = it.optionList,
                    )
                }
                _state.update {
                    it.copy(
                        loading = false,
                        name = when {
                            sheet == null -> ""
                            sheetId != null -> sheet.name
                            else -> texts.copyOf(sheet.name)
                        },
                        columns = cols,
                        rowCount = if (sheetId != null) repo.rowCount(sheetId) else 0,
                        countMode = sheet?.countMode == true,
                        countKeyKey = sheet?.countKeyColumnId?.let { keyById[it] },
                        countQtyKey = sheet?.countQtyColumnId?.let { keyById[it] },
                    )
                }
            }
        }
    }

    fun setName(name: String) = _state.update { it.copy(name = name, nameError = null) }

    fun addColumn() = _state.update {
        val n = it.columns.size + 1
        it.copy(
            columns = it.columns + EditableColumn(nextKey++, null, texts.newColumn(n), ColumnType.TEXT, scannable = false, unique = false),
            generalError = null,
        )
    }

    fun updateColumn(key: Long, transform: (EditableColumn) -> EditableColumn) = _state.update { s ->
        s.copy(
            columns = s.columns.map { if (it.key == key) transform(it).normalized() else it },
            columnErrors = s.columnErrors - key,
        )
    }

    fun removeColumn(key: Long) = _state.update { s ->
        s.copy(
            columns = s.columns.filterNot { it.key == key },
            countKeyKey = s.countKeyKey.takeIf { it != key },
            countQtyKey = s.countQtyKey.takeIf { it != key },
        )
    }

    /** Turning counting on picks sensible columns and adds a quantity column if there is none. */
    fun setCountMode(on: Boolean) = _state.update { s ->
        if (!on) return@update s.copy(countMode = false, countError = null)
        val key = s.countKeyKey?.takeIf { k -> s.keyCandidates.any { it.key == k } }
            ?: (s.keyCandidates.firstOrNull { it.scannable } ?: s.keyCandidates.firstOrNull())?.key
        var columns = s.columns
        var qty = s.countQtyKey?.takeIf { k -> k != key && columns.any { it.key == k && it.type == ColumnType.NUMBER } }
            ?: columns.firstOrNull { it.type == ColumnType.NUMBER && it.key != key }?.key
        if (qty == null) {
            val col = EditableColumn(nextKey++, null, texts.qtyColumn, ColumnType.NUMBER, scannable = false, unique = false)
            columns = columns + col
            qty = col.key
        }
        // The code column is what gets scanned and matched.
        columns = columns.map { if (it.key == key) it.copy(scannable = true, unique = false) else it }
        s.copy(countMode = true, countKeyKey = key, countQtyKey = qty, columns = columns, countError = null)
    }

    fun setCountKey(key: Long) = _state.update { s ->
        s.copy(
            countKeyKey = key,
            countQtyKey = s.countQtyKey.takeIf { it != key },
            columns = s.columns.map { if (it.key == key) it.copy(scannable = true, unique = false) else it },
            countError = null,
        )
    }

    fun setCountQty(key: Long) = _state.update { it.copy(countQtyKey = key, countError = null) }

    fun moveColumn(from: Int, to: Int) = _state.update { s ->
        if (from !in s.columns.indices || to !in s.columns.indices) return@update s
        val list = s.columns.toMutableList()
        list.add(to, list.removeAt(from))
        s.copy(columns = list)
    }

    /** True when deleting this column would drop stored values. */
    fun deletingLosesData(column: EditableColumn) = column.id != null && _state.value.rowCount > 0

    fun save(onSaved: (Long) -> Unit) {
        val s = _state.value
        if (s.saving) return
        val nameError = if (s.name.isBlank()) R.string.error_name_required else null
        val colErrors = mutableMapOf<Long, Int>()
        val seen = mutableSetOf<String>()
        for (c in s.columns) {
            val key = c.name.trim().lowercase()
            when {
                key.isEmpty() -> colErrors[c.key] = R.string.error_column_name_required
                !seen.add(key) -> colErrors[c.key] = R.string.error_column_name_duplicate
                c.type == ColumnType.LIST && c.options.isEmpty() -> colErrors[c.key] = R.string.error_list_options
            }
        }
        val general = if (s.columns.isEmpty()) R.string.error_no_columns else null
        val keyIndex = s.columns.indexOfFirst { it.key == s.countKeyKey }
        val qtyIndex = s.columns.indexOfFirst { it.key == s.countQtyKey }
        val countError = if (s.countMode && (
                keyIndex < 0 || qtyIndex < 0 || keyIndex == qtyIndex ||
                    s.columns[qtyIndex].type != ColumnType.NUMBER ||
                    s.columns[keyIndex].type !in listOf(ColumnType.TEXT, ColumnType.NUMBER)
                )
        ) R.string.error_count_columns else null
        if (nameError != null || colErrors.isNotEmpty() || general != null || countError != null) {
            _state.update { it.copy(nameError = nameError, columnErrors = colErrors, generalError = general, countError = countError) }
            return
        }
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            val id = repo.saveStructure(
                sheetId, s.name,
                s.columns.map { ColumnDraft(it.id, it.name, it.type, it.scannable, it.unique, it.pinned, it.options) },
                if (s.countMode) CountSettings(keyIndex, qtyIndex) else null,
            )
            if (sheetId != null) listener?.changed(id)
            _state.update { it.copy(saving = false) }
            onSaved(id)
        }
    }

    private fun EditableColumn.normalized() = copy(
        scannable = scannable && type.canScan,
        unique = unique && type.canBeUnique,
        // An automatic date-time has nothing to pin.
        pinned = pinned && type != ColumnType.DATETIME_AUTO,
    )
}
