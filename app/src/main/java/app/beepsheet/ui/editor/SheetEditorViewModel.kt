package app.beepsheet.ui.editor

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.beepsheet.R
import app.beepsheet.data.ColumnDraft
import app.beepsheet.data.ColumnType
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
)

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
)

class SheetEditorViewModel(
    private val repo: SheetRepository,
    private val sheetId: Long?,
    copyFrom: Long?,
    private val texts: Texts,
) : ViewModel() {

    /** Localized defaults, resolved by the screen. */
    class Texts(val defaultColumn: String, val newColumn: (Int) -> String, val copyOf: (String) -> String)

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
                val cols = repo.getColumns(source).map {
                    EditableColumn(
                        key = nextKey++,
                        id = if (sheetId != null) it.id else null, // a duplicate gets fresh columns
                        name = it.name, type = it.type, scannable = it.scannable, unique = it.unique, pinned = it.pinned,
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

    fun removeColumn(key: Long) = _state.update { s -> s.copy(columns = s.columns.filterNot { it.key == key }) }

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
            }
        }
        val general = if (s.columns.isEmpty()) R.string.error_no_columns else null
        if (nameError != null || colErrors.isNotEmpty() || general != null) {
            _state.update { it.copy(nameError = nameError, columnErrors = colErrors, generalError = general) }
            return
        }
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            val id = repo.saveStructure(
                sheetId, s.name,
                s.columns.map { ColumnDraft(it.id, it.name, it.type, it.scannable, it.unique, it.pinned) },
            )
            _state.update { it.copy(saving = false) }
            onSaved(id)
        }
    }

    private fun EditableColumn.normalized() =
        if (!type.canScan) copy(scannable = false, unique = if (type == ColumnType.DATETIME_AUTO) false else unique) else this
}
