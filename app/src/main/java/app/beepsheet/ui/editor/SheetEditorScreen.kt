package app.beepsheet.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.filled.Exposure
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ToggleOn
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material3.Switch
import androidx.compose.ui.semantics.Role
import app.beepsheet.ui.common.RowDivider
import app.beepsheet.ui.common.SectionCard
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Numbers
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Surface
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.graphics.vector.ImageVector
import app.beepsheet.ui.common.CompactField
import app.beepsheet.ui.common.FitText
import app.beepsheet.ui.common.SectionTitle
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.beepsheet.R
import app.beepsheet.app
import app.beepsheet.data.ColumnType

@Composable
fun typeLabel(type: ColumnType): String = stringResource(
    when (type) {
        ColumnType.TEXT -> R.string.type_text
        ColumnType.NUMBER -> R.string.type_number
        ColumnType.DATE -> R.string.type_date
        ColumnType.DATETIME_AUTO -> R.string.type_datetime_auto
        ColumnType.BOOLEAN -> R.string.type_boolean
        ColumnType.LIST -> R.string.type_list
    }
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SheetEditorScreen(sheetId: Long?, copyFrom: Long?, onBack: () -> Unit, onSaved: (Long) -> Unit) {
    val context = LocalContext.current
    val vm: SheetEditorViewModel = viewModel(key = "editor-$sheetId-$copyFrom") {
        SheetEditorViewModel(
            context.app.repository, sheetId, copyFrom,
            SheetEditorViewModel.Texts(
                defaultColumn = context.getString(R.string.default_column_name),
                newColumn = { context.getString(R.string.new_column_name, it) },
                copyOf = { context.getString(R.string.copy_suffix, it) },
                qtyColumn = context.getString(R.string.default_qty_column),
            ),
            context.app.autoExporter,
        )
    }
    val state by vm.state.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf<EditableColumn?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (state.isNew) R.string.editor_new_title else R.string.editor_edit_title), style = MaterialTheme.typography.titleLarge) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                },
                actions = {
                    Button(
                        onClick = { vm.save(onSaved) },
                        enabled = !state.loading && !state.saving,
                        modifier = Modifier.padding(end = 8.dp).height(36.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp),
                    ) {
                        Icon(Icons.Filled.Check, null, Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        FitText(stringResource(R.string.save), style = MaterialTheme.typography.labelLarge)
                    }
                },
            )
        },
    ) { padding ->
        if (state.loading) return@Scaffold
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            CompactField(
                value = state.name,
                onValueChange = vm::setName,
                label = stringResource(R.string.sheet_name),
                error = state.nameError?.let { stringResource(it) },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(18.dp))
            SectionTitle(stringResource(R.string.columns))

            ReorderableColumns(
                columns = state.columns,
                errors = state.columnErrors,
                onMove = vm::moveColumn,
                onUpdate = vm::updateColumn,
                onDelete = { col -> if (vm.deletingLosesData(col)) confirmDelete = col else vm.removeColumn(col.key) },
            )

            state.generalError?.let {
                Text(stringResource(it), color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(vertical = 8.dp))
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = vm::addColumn,
                modifier = Modifier.fillMaxWidth().height(44.dp),
                shape = MaterialTheme.shapes.medium,
            ) {
                Icon(Icons.Filled.Add, null, Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                FitText(stringResource(R.string.add_column), style = MaterialTheme.typography.labelLarge)
            }
            Spacer(Modifier.height(18.dp))
            CountModeCard(state, vm)
            Spacer(Modifier.height(32.dp))
        }
    }

    confirmDelete?.let { col ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text(stringResource(R.string.delete_column_title)) },
            text = { Text(stringResource(R.string.delete_column_text, col.name)) },
            confirmButton = {
                TextButton(onClick = { vm.removeColumn(col.key); confirmDelete = null }) {
                    FitText(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { FitText(stringResource(R.string.cancel)) } },
        )
    }
}

/** Column cards that can be reordered by dragging their handle. */
@Composable
private fun ReorderableColumns(
    columns: List<EditableColumn>,
    errors: Map<Long, Int>,
    onMove: (Int, Int) -> Unit,
    onUpdate: (Long, (EditableColumn) -> EditableColumn) -> Unit,
    onDelete: (EditableColumn) -> Unit,
) {
    val current by rememberUpdatedState(columns)
    val heights = remember { mutableStateMapOf<Long, Int>() }
    var dragging by remember { mutableStateOf<Long?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    val gapPx = with(LocalDensity.current) { 8.dp.toPx() }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        columns.forEach { col ->
            key(col.key) {
                val isDragging = dragging == col.key
                ColumnCard(
                    column = col,
                    error = errors[col.key],
                    onUpdate = { t -> onUpdate(col.key, t) },
                    onDelete = { onDelete(col) },
                    modifier = Modifier
                        .onSizeChanged { heights[col.key] = it.height }
                        .zIndex(if (isDragging) 1f else 0f)
                        .graphicsLayer { translationY = if (isDragging) offset else 0f }
                        .then(if (isDragging) Modifier.shadow(10.dp, MaterialTheme.shapes.large) else Modifier),
                    handle = Modifier.pointerInput(col.key) {
                        detectDragGestures(
                            onDragStart = { dragging = col.key; offset = 0f },
                            onDragEnd = { dragging = null; offset = 0f },
                            onDragCancel = { dragging = null; offset = 0f },
                        ) { change, amount ->
                            change.consume()
                            offset += amount.y
                            val list = current
                            val index = list.indexOfFirst { it.key == col.key }
                            if (index < 0) return@detectDragGestures
                            if (offset > 0 && index < list.lastIndex) {
                                val next = (heights[list[index + 1].key] ?: 0) + gapPx
                                if (offset > next / 2) { onMove(index, index + 1); offset -= next }
                            } else if (offset < 0 && index > 0) {
                                val prev = (heights[list[index - 1].key] ?: 0) + gapPx
                                if (-offset > prev / 2) { onMove(index, index - 1); offset += prev }
                            }
                        }
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnCard(
    column: EditableColumn,
    error: Int?,
    onUpdate: ((EditableColumn) -> EditableColumn) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier,
    handle: Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(top = 8.dp, bottom = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 2.dp)) {
                Box(handle.size(width = 36.dp, height = 40.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Filled.DragIndicator, stringResource(R.string.drag_to_reorder),
                        tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(20.dp),
                    )
                }
                CompactField(
                    value = column.name,
                    onValueChange = { v -> onUpdate { it.copy(name = v) } },
                    placeholder = stringResource(R.string.column_name),
                    error = error?.takeIf { it != R.string.error_list_options }?.let { stringResource(it) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Outlined.Delete, stringResource(R.string.delete_column),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp),
                    )
                }
            }
            FlowRow(
                Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                TypeSelector(column.type) { t -> onUpdate { it.copy(type = t) } }
                FlagChip(
                    text = stringResource(R.string.flag_scannable),
                    icon = Icons.Filled.QrCodeScanner,
                    selected = column.scannable,
                    enabled = column.type.canScan,
                ) { onUpdate { it.copy(scannable = !it.scannable) } }
                FlagChip(
                    text = stringResource(R.string.flag_unique),
                    icon = Icons.Filled.Fingerprint,
                    selected = column.unique,
                    enabled = column.type.canBeUnique,
                ) { onUpdate { it.copy(unique = !it.unique) } }
                FlagChip(
                    text = stringResource(R.string.flag_pinned),
                    icon = Icons.Outlined.PushPin,
                    selected = column.pinned,
                    enabled = column.type != ColumnType.DATETIME_AUTO,
                ) { onUpdate { it.copy(pinned = !it.pinned) } }
            }
            if (column.type == ColumnType.LIST) {
                ListOptionsEditor(
                    options = column.options,
                    error = error == R.string.error_list_options,
                    onAdd = { text -> onUpdate { it.withOptionsAdded(text) } },
                    onRemove = { o -> onUpdate { it.copy(options = it.options - o) } },
                )
            }
        }
    }
}

/** 32 dp toggle chip, tinted when on. */
@Composable
private fun FlagChip(text: String, icon: ImageVector, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val container = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLowest
    val content = when {
        !enabled -> MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
        selected -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(50),
        color = container,
        border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.height(32.dp),
    ) {
        Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (selected) Icons.Filled.Check else icon, null, tint = content, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            FitText(text, style = MaterialTheme.typography.labelMedium, color = content)
        }
    }
}

@Composable
private fun TypeSelector(type: ColumnType, onSelect: (ColumnType) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Surface(
            onClick = { expanded = true },
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.height(32.dp),
        ) {
            Row(Modifier.padding(start = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(typeIcon(type), null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
                Spacer(Modifier.width(4.dp))
                FitText(typeLabel(type), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
                Icon(Icons.Filled.ArrowDropDown, stringResource(R.string.column_type), Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, shape = MaterialTheme.shapes.medium) {
            ColumnType.ALL.forEach { t ->
                DropdownMenuItem(
                    text = { Text(typeLabel(t)) },
                    leadingIcon = { Icon(typeIcon(t), null, Modifier.size(18.dp)) },
                    trailingIcon = if (t == type) { { Icon(Icons.Filled.Check, null, Modifier.size(18.dp)) } } else null,
                    onClick = { onSelect(t); expanded = false },
                )
            }
        }
    }
}

fun typeIcon(type: ColumnType): ImageVector = when (type) {
    ColumnType.TEXT -> Icons.Filled.TextFields
    ColumnType.NUMBER -> Icons.Filled.Numbers
    ColumnType.DATE -> Icons.Filled.CalendarMonth
    ColumnType.DATETIME_AUTO -> Icons.Filled.Schedule
    ColumnType.BOOLEAN -> Icons.Filled.ToggleOn
    ColumnType.LIST -> Icons.AutoMirrored.Filled.List
}

@Composable
private fun CountModeCard(state: EditorState, vm: SheetEditorViewModel) {
    SectionCard {
        Row(
            Modifier
                .fillMaxWidth()
                .toggleable(value = state.countMode, role = Role.Switch, onValueChange = vm::setCountMode)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Exposure, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.count_mode), style = MaterialTheme.typography.bodyMedium)
                Text(
                    stringResource(R.string.count_mode_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(12.dp))
            Switch(checked = state.countMode, onCheckedChange = null)
        }
        if (state.countMode) {
            RowDivider()
            ColumnPickerRow(
                label = stringResource(R.string.count_key_column),
                options = state.keyCandidates,
                selected = state.countKeyKey,
                onSelect = vm::setCountKey,
            )
            RowDivider()
            ColumnPickerRow(
                label = stringResource(R.string.count_qty_column),
                options = state.qtyCandidates,
                selected = state.countQtyKey,
                onSelect = vm::setCountQty,
            )
            state.countError?.let {
                Text(
                    stringResource(it),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 10.dp),
                )
            }
        }
    }
}

@Composable
private fun ColumnPickerRow(label: String, options: List<EditableColumn>, selected: Long?, onSelect: (Long) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 14.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Box {
            Surface(
                onClick = { expanded = true },
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.height(32.dp).widthIn(max = 180.dp),
            ) {
                Row(Modifier.padding(start = 10.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    FitText(
                        options.firstOrNull { it.key == selected }?.name?.ifBlank { "—" } ?: "—",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Icon(Icons.Filled.ArrowDropDown, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
                }
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, shape = MaterialTheme.shapes.medium) {
                options.forEach { c ->
                    DropdownMenuItem(
                        text = { Text(c.name.ifBlank { "—" }) },
                        leadingIcon = { Icon(typeIcon(c.type), null, Modifier.size(18.dp)) },
                        trailingIcon = if (c.key == selected) { { Icon(Icons.Filled.Check, null, Modifier.size(18.dp)) } } else null,
                        onClick = { onSelect(c.key); expanded = false },
                    )
                }
            }
        }
    }
}

/** Options of a LIST column: removable chips plus a field to add more. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ListOptionsEditor(options: List<String>, error: Boolean, onAdd: (String) -> Unit, onRemove: (String) -> Unit) {
    var draft by remember { mutableStateOf("") }
    fun commit() {
        if (draft.isNotBlank()) onAdd(draft)
        draft = ""
    }
    Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp)) {
        Text(
            stringResource(R.string.list_options),
            style = MaterialTheme.typography.labelMedium,
            color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (options.isNotEmpty()) {
            FlowRow(
                Modifier.padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                options.forEach { o ->
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.height(32.dp),
                    ) {
                        Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(o, style = MaterialTheme.typography.labelLarge, maxLines = 1, modifier = Modifier.widthIn(max = 200.dp))
                            IconButton(onClick = { onRemove(o) }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Filled.Close, stringResource(R.string.remove_option, o), Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            CompactField(
                value = draft,
                onValueChange = { v ->
                    // A pasted list or Enter adds the options right away.
                    if (v.contains('\n')) { onAdd(v); draft = "" } else draft = v
                },
                placeholder = stringResource(R.string.list_option_add),
                error = if (error && options.isEmpty()) stringResource(R.string.error_list_options) else null,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { commit() }),
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { commit() }, enabled = draft.isNotBlank()) {
                Icon(Icons.Filled.Add, stringResource(R.string.list_option_add))
            }
        }
    }
}
