package app.beepsheet.ui.data

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import app.beepsheet.ui.common.CellText
import app.beepsheet.ui.common.CompactField
import androidx.compose.material.icons.outlined.TableRows
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.beepsheet.R
import app.beepsheet.app
import app.beepsheet.data.ColumnEntity
import app.beepsheet.data.ColumnType
import app.beepsheet.scan.CodeFormat
import app.beepsheet.scan.ScannerScreen
import app.beepsheet.scan.rememberFeedback
import app.beepsheet.ui.common.BareTextField
import app.beepsheet.ui.common.ExportDialog
import app.beepsheet.ui.common.FitText
import app.beepsheet.ui.common.RowDivider
import app.beepsheet.ui.common.SectionCard
import app.beepsheet.ui.common.UiFormat
import app.beepsheet.ui.theme.TabularStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val NumberColumnWidth = 56.dp
private val CellWidth = 136.dp
private val RowHeight = 36.dp
private val FormLabelWidth = 112.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DataEntryScreen(sheetId: Long, onBack: () -> Unit, onEditStructure: () -> Unit) {
    val context = LocalContext.current
    val app = context.app
    val cellText = remember(context) { CellText(context.getString(R.string.yes), context.getString(R.string.no)) }
    val vm: DataEntryViewModel = viewModel(key = "data-$sheetId") { DataEntryViewModel(app.repository, sheetId, app.autoExporter, cellText) }
    val state by vm.state.collectAsStateWithLifecycle()
    val settings by app.settings.state.collectAsStateWithLifecycle()
    val feedback = rememberFeedback()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var exportOpen by remember { mutableStateOf(false) }
    val currentSettings by rememberUpdatedState(settings)

    LaunchedEffect(vm) {
        vm.events.collect { e ->
            val s = currentSettings
            when (e) {
                DataEvent.ScanAccepted -> feedback.success(s.sound, s.vibration)
                DataEvent.Alert -> feedback.error(s.sound, s.vibration)
                DataEvent.RowSaved -> Unit
                is DataEvent.Message -> Toast.makeText(context, e.text, Toast.LENGTH_SHORT).show()
                is DataEvent.RowsDeleted -> scope.launch {
                    snackbar.currentSnackbarData?.dismiss()
                    // Undo is offered for 5 seconds.
                    val timer = launch { delay(5000); snackbar.currentSnackbarData?.dismiss() }
                    val result = snackbar.showSnackbar(
                        message = if (e.rows.size == 1) context.getString(R.string.row_deleted, e.number)
                        else context.resources.getQuantityString(R.plurals.rows_deleted, e.rows.size, e.rows.size),
                        actionLabel = context.getString(R.string.undo),
                        duration = SnackbarDuration.Indefinite,
                    )
                    timer.cancel()
                    if (result == SnackbarResult.ActionPerformed) vm.undoDelete(e.rows)
                }
                is DataEvent.Counted -> if (!vm.state.value.scannerOpen) scope.launch {
                    snackbar.currentSnackbarData?.dismiss()
                    val timer = launch { delay(5000); snackbar.currentSnackbarData?.dismiss() }
                    val msg = if (e.before == null) context.getString(R.string.counted_new_snackbar, e.number)
                    else context.getString(R.string.counted_snackbar, e.number, e.total)
                    val result = snackbar.showSnackbar(
                        message = msg,
                        actionLabel = context.getString(R.string.undo),
                        duration = SnackbarDuration.Indefinite,
                    )
                    timer.cancel()
                    if (result == SnackbarResult.ActionPerformed) vm.undoCount(e)
                }
            }
        }
    }

    BackHandler(enabled = state.selecting && !state.scannerOpen) { vm.clearSelection() }

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.surface,
            topBar = {
                if (state.selecting) SelectionBar(state, vm) else TopAppBar(
                    title = {
                        Column {
                            Text(state.sheetName, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                if (state.filter.active) stringResource(R.string.rows_found, state.displayed.size, state.totalRows)
                                else pluralStringResource(R.plurals.rows_count, state.totalRows, state.totalRows),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (state.filter.active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                    },
                    actions = {
                        IconButton(onClick = { if (state.searchOpen) vm.closeSearch() else vm.openSearch() }) {
                            Icon(
                                if (state.searchOpen) Icons.Filled.SearchOff else Icons.Filled.Search,
                                stringResource(if (state.searchOpen) R.string.search_close else R.string.search),
                                Modifier.size(22.dp),
                                tint = if (state.filter.active) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                            )
                        }
                        IconButton(onClick = onEditStructure) {
                            Icon(Icons.Filled.Edit, stringResource(R.string.action_edit_structure), Modifier.size(20.dp))
                        }
                        IconButton(onClick = { exportOpen = true }) {
                            Icon(Icons.Filled.FileUpload, stringResource(R.string.action_export), Modifier.size(22.dp))
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                )
            },
            snackbarHost = { SnackbarHost(snackbar) },
        ) { padding ->
            if (state.loading) return@Scaffold
            Column(Modifier.fillMaxSize().padding(padding).imePadding()) {
                if (state.searchOpen) SearchBar(state, vm)
                SplitLayout(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    top = { EntryForm(state, vm) },
                    bottom = { RowsTable(state, vm, cellText) },
                )
            }
        }

        if (state.scannerOpen) {
            val col = state.columns.firstOrNull { it.id == state.scanQueue.first() }
            ScannerScreen(
                prompt = col?.name.orEmpty(),
                step = (state.scanTotal - state.scanQueue.size + 1).coerceAtLeast(1),
                total = state.scanTotal,
                formats = CodeFormat.enabled(settings.disabledFormats),
                paused = state.duplicate != null,
                onDetected = vm::onScanned,
                onClose = vm::closeScanner,
                status = if (state.countActive) state.countFeedback?.let { f ->
                    if (f.isNew) stringResource(R.string.counted_new) else stringResource(R.string.counted_plus, f.total)
                } ?: stringResource(R.string.count_badge) else null,
                repeatBlockMs = if (state.countActive) 1000L else 2000L,
                chooseAmongMany = settings.chooseAmongMany,
                highResolution = settings.highResolution,
            )
        }

        state.duplicate?.let { d ->
            DuplicateDialog(d, vm::duplicateSkip, vm::duplicateAddAnyway, vm::duplicateOpenExisting)
        }
    }

    if (exportOpen) ExportDialog(sheetId, state.sheetName, state.filteredIds, state.totalRows) { exportOpen = false }
}

/** Top bar of selection mode: rows are only marked here; deleting takes the trash button. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectionBar(state: DataUiState, vm: DataEntryViewModel) {
    val count = state.selectedIds.size
    TopAppBar(
        title = {
            Text(
                pluralStringResource(R.plurals.rows_selected, count, count),
                style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        },
        navigationIcon = {
            IconButton(onClick = vm::clearSelection) { Icon(Icons.Filled.Close, stringResource(R.string.selection_clear)) }
        },
        actions = {
            IconButton(onClick = vm::toggleSelectAll) {
                Icon(Icons.Filled.SelectAll, stringResource(R.string.select_all), Modifier.size(22.dp))
            }
            IconButton(onClick = vm::deleteSelected) {
                Icon(Icons.Outlined.Delete, stringResource(R.string.delete), tint = MaterialTheme.colorScheme.error)
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    )
}

@Composable
internal fun DuplicateDialog(d: DuplicatePrompt, onSkip: () -> Unit, onAdd: () -> Unit, onOpen: () -> Unit) {
    AlertDialog(
        onDismissRequest = onSkip,
        icon = { Icon(Icons.Filled.Fingerprint, null, tint = MaterialTheme.colorScheme.error) },
        title = { Text(stringResource(R.string.dup_title)) },
        text = {
            Text(
                stringResource(R.string.dup_text, d.value, d.columnName, d.existingNumber),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onSkip, modifier = Modifier.fillMaxWidth()) { FitText(stringResource(R.string.dup_skip)) }
                FilledTonalButton(onClick = onAdd, modifier = Modifier.fillMaxWidth()) { FitText(stringResource(R.string.dup_add)) }
                OutlinedButton(onClick = onOpen, modifier = Modifier.fillMaxWidth()) { FitText(stringResource(R.string.dup_open)) }
            }
        },
    )
}

/** Form on top, table below, with a draggable divider between them. */
@Composable
private fun SplitLayout(modifier: Modifier, top: @Composable () -> Unit, bottom: @Composable () -> Unit) {
    // The form takes the height it needs, up to [fraction] of the screen; dragging the handle changes the limit.
    var fraction by rememberSaveable { mutableFloatStateOf(0.6f) }
    BoxWithConstraints(modifier) {
        val totalPx = with(LocalDensity.current) { maxHeight.toPx() }
        val maxTop = maxHeight * fraction
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().heightIn(max = maxTop)) { top() }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(18.dp)
                    .pointerInput(totalPx) {
                        detectVerticalDragGestures { change, dy ->
                            change.consume()
                            if (totalPx > 0) fraction = (fraction + dy / totalPx).coerceIn(0.15f, 0.85f)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(width = 36.dp, height = 4.dp)
                        .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(2.dp))
                )
            }
            Box(Modifier.fillMaxWidth().weight(1f)) { bottom() }
        }
    }
}

@Composable
private fun EntryForm(state: DataUiState, vm: DataEntryViewModel) {
    var dateFor by remember { mutableStateOf<ColumnEntity?>(null) }
    dateFor?.let { col ->
        DateFieldDialog(state.form[col.id].orEmpty(), { vm.setValue(col.id, it) }, { dateFor = null })
    }
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        state.editingNumber?.let { n ->
            Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = MaterialTheme.shapes.medium) {
                Row(Modifier.fillMaxWidth().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Edit, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onTertiaryContainer)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(R.string.editing_row, n),
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                    IconButton(onClick = vm::cancelEdit) {
                        Icon(Icons.Filled.Close, stringResource(R.string.cancel), Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onTertiaryContainer)
                    }
                }
            }
        }
        SectionCard {
            state.columns.forEachIndexed { i, col ->
                if (i > 0) RowDivider()
                FormRow(col, state, vm) { dateFor = it }
            }
        }
        state.formError?.let {
            Text(stringResource(it), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 4.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (state.scannableColumns.isNotEmpty()) {
                FilledTonalButton(
                    onClick = vm::startScanAll,
                    modifier = Modifier.weight(1f).height(44.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                ) {
                    Icon(Icons.Filled.QrCodeScanner, null, Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    FitText(stringResource(R.string.scan), style = MaterialTheme.typography.labelLarge)
                }
            }
            Button(
                onClick = vm::save,
                enabled = !state.saving,
                modifier = Modifier.weight(1f).height(44.dp),
                contentPadding = PaddingValues(horizontal = 12.dp),
                colors = ButtonDefaults.buttonColors(),
            ) {
                Icon(Icons.Filled.Check, null, Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                FitText(stringResource(R.string.save), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** One field: caption on the left, input on the right, pin and scan buttons at the end. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FormRow(col: ColumnEntity, state: DataUiState, vm: DataEntryViewModel, onPickDate: (ColumnEntity) -> Unit) {
    val error = state.fieldErrors[col.id]
    val value = state.form[col.id].orEmpty()
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 46.dp).padding(start = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(Modifier.width(FormLabelWidth), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    col.name,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (col.unique) {
                    Icon(
                        Icons.Filled.Fingerprint, stringResource(R.string.flag_unique),
                        Modifier.padding(start = 4.dp).size(13.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            when (col.type) {
                ColumnType.DATETIME_AUTO -> {
                    val existing = value.toLongOrNull()
                    FitText(
                        existing?.let { UiFormat.dateTimeSeconds(it) } ?: stringResource(R.string.auto_value),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.weight(1f).padding(end = 10.dp),
                    )
                    Icon(Icons.Filled.Schedule, null, Modifier.padding(end = 10.dp).size(18.dp), tint = MaterialTheme.colorScheme.outline)
                }
                ColumnType.DATE -> {
                    Row(
                        Modifier.weight(1f).heightIn(min = 46.dp).clickable { onPickDate(col) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            if (value.isEmpty()) stringResource(R.string.pick_date) else UiFormat.date(value),
                            style = MaterialTheme.typography.bodyLarge.merge(TabularStyle),
                            color = when {
                                error != null -> MaterialTheme.colorScheme.error
                                value.isEmpty() -> MaterialTheme.colorScheme.outline
                                else -> MaterialTheme.colorScheme.onSurface
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (value.isNotEmpty()) {
                            IconButton(onClick = { vm.setValue(col.id, "") }, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Filled.Close, stringResource(R.string.clear), Modifier.size(16.dp), tint = MaterialTheme.colorScheme.outline)
                            }
                        } else {
                            Icon(Icons.Filled.CalendarMonth, null, Modifier.padding(horizontal = 8.dp).size(18.dp), tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                ColumnType.BOOLEAN -> ChoiceChips(
                    options = listOf(ColumnType.YES to stringResource(R.string.yes), ColumnType.NO to stringResource(R.string.no)),
                    selected = value,
                    onSelect = { vm.setValue(col.id, it) },
                    modifier = Modifier.weight(1f).padding(vertical = 6.dp),
                )
                ColumnType.LIST -> {
                    val options = col.optionList
                    // A value no longer among the options (the list was edited) is still shown.
                    val all = if (value.isNotEmpty() && value !in options) options + value else options
                    ChoiceChips(
                        options = all.map { it to it },
                        selected = value,
                        onSelect = { vm.setValue(col.id, it) },
                        modifier = Modifier.weight(1f).padding(vertical = 6.dp),
                    )
                }
                ColumnType.TEXT, ColumnType.NUMBER -> BareTextField(
                    value = value,
                    onValueChange = { vm.setValue(col.id, it) },
                    isError = error != null,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (col.type == ColumnType.NUMBER) KeyboardType.Decimal else KeyboardType.Text,
                        imeAction = ImeAction.Next,
                    ),
                    textStyle = MaterialTheme.typography.bodyLarge.merge(TabularStyle),
                    modifier = Modifier.weight(1f).padding(vertical = 12.dp),
                )
            }
            if (col.type != ColumnType.DATETIME_AUTO) {
                IconButton(onClick = { vm.togglePin(col.id) }, modifier = Modifier.size(36.dp)) {
                    Icon(
                        if (col.pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                        stringResource(if (col.pinned) R.string.unpin_field else R.string.pin_field, col.name),
                        Modifier.size(18.dp),
                        tint = if (col.pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.7f),
                    )
                }
            }
            if (col.scannable && col.type.canScan) {
                IconButton(onClick = { vm.startScanField(col.id) }) {
                    Icon(
                        Icons.Filled.QrCodeScanner, stringResource(R.string.scan_field, col.name),
                        Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary,
                    )
                }
            } else if (col.type != ColumnType.DATETIME_AUTO) {
                Spacer(Modifier.width(6.dp))
            }
        }
        if (error != null) {
            Text(
                stringResource(error),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(start = 14.dp + FormLabelWidth, bottom = 6.dp),
            )
        }
    }
}

/** Options picked with one tap; tapping the selected one again clears the field. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChoiceChips(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { (value, label) ->
            val on = value == selected
            Surface(
                onClick = { onSelect(if (on) "" else value) },
                shape = RoundedCornerShape(50),
                color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerLowest,
                border = if (on) null else androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.height(32.dp).widthIn(min = 48.dp, max = 220.dp),
            ) {
                Box(Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                    FitText(
                        label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

/** Material date picker for a DATE field. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateFieldDialog(initial: String, onPicked: (String) -> Unit, onDismiss: () -> Unit) {
    val picker = rememberDatePickerState(initialSelectedDateMillis = UiFormat.pickerMillis(initial) ?: System.currentTimeMillis())
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { picker.selectedDateMillis?.let { onPicked(UiFormat.isoFromPicker(it)) }; onDismiss() }) {
                FitText(stringResource(R.string.ok))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { FitText(stringResource(R.string.cancel)) } },
    ) { DatePicker(picker) }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RowsTable(state: DataUiState, vm: DataEntryViewModel, cellText: CellText) {
    val hScroll = rememberScrollState()
    val listState = rememberLazyListState()
    val totalWidth: Dp = NumberColumnWidth + CellWidth * state.columns.size
    val stripe = MaterialTheme.colorScheme.surfaceContainerLow
    val plain = MaterialTheme.colorScheme.surfaceContainerLowest
    val selectedBg = MaterialTheme.colorScheme.primaryContainer
    val markedBg = MaterialTheme.colorScheme.secondaryContainer
    val haptic = LocalHapticFeedback.current
    val grid = MaterialTheme.colorScheme.outlineVariant

    Surface(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp).padding(bottom = 8.dp),
        shape = MaterialTheme.shapes.large,
        color = plain,
        border = androidx.compose.foundation.BorderStroke(1.dp, grid),
    ) {
        if (state.displayed.isEmpty()) {
            Column {
                Box(Modifier.horizontalScroll(hScroll)) { HeaderRow(state, vm, totalWidth) }
                Column(
                    Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    val nothingFound = state.filter.active && state.totalRows > 0
                    Icon(
                        if (nothingFound) Icons.Filled.SearchOff else Icons.Outlined.TableRows, null,
                        Modifier.size(32.dp), tint = MaterialTheme.colorScheme.outline,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(if (nothingFound) R.string.search_nothing else R.string.table_empty),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (!nothingFound) {
                        Text(stringResource(R.string.table_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                    }
                }
            }
            return@Surface
        }
        Box(Modifier.fillMaxSize().horizontalScroll(hScroll)) {
            LazyColumn(Modifier.width(totalWidth).fillMaxHeight(), state = listState) {
                stickyHeader { HeaderRow(state, vm, totalWidth) }
                itemsIndexed(state.displayed, key = { _, r -> r.row.id }) { index, r ->
                    val marked = r.row.id in state.selectedIds
                    val bg = when {
                        marked -> markedBg
                        r.row.id == state.editingRowId -> selectedBg
                        index % 2 == 1 -> stripe
                        else -> plain
                    }
                    Row(
                        Modifier
                            .width(totalWidth)
                            .height(RowHeight)
                            .background(bg)
                            .testTag("row")
                            .combinedClickable(
                                onClick = { if (state.selecting) vm.toggleSelected(r.row.id) else vm.startEdit(r.row.id) },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    vm.toggleSelected(r.row.id)
                                },
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (marked) {
                            Box(Modifier.width(NumberColumnWidth).padding(horizontal = 8.dp), contentAlignment = Alignment.CenterEnd) {
                                Icon(Icons.Filled.CheckCircle, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                            }
                        } else Text(
                            r.number.toString(),
                            Modifier.width(NumberColumnWidth).padding(horizontal = 8.dp),
                            color = MaterialTheme.colorScheme.outline,
                            style = MaterialTheme.typography.labelMedium.merge(TabularStyle),
                            textAlign = TextAlign.End,
                        )
                        state.columns.forEach { col ->
                            VerticalDivider(color = grid)
                            val raw = r.row.values[col.id]
                            val isNumber = col.type == ColumnType.NUMBER
                            Text(
                                text = cellText.display(col, raw),
                                modifier = Modifier.width(CellWidth).padding(horizontal = 8.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = if (isNumber) TextAlign.End else TextAlign.Start,
                                style = MaterialTheme.typography.bodyMedium.merge(TabularStyle),
                                color = if (col.type == ColumnType.DATETIME_AUTO) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeaderRow(state: DataUiState, vm: DataEntryViewModel, totalWidth: Dp) {
    Column(Modifier.width(totalWidth)) {
        Row(
            Modifier
                .width(totalWidth)
                .height(34.dp)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HeaderCell(stringResource(R.string.row_number), NumberColumnWidth, state.sort.columnId == null, state.sort.ascending, end = true) {
                vm.toggleSort(null)
            }
            state.columns.forEach { col ->
                VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                HeaderCell(col.name, CellWidth, state.sort.columnId == col.id, state.sort.ascending) { vm.toggleSort(col.id) }
            }
        }
        Box(Modifier.width(totalWidth).height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
    }
}

@Composable
private fun HeaderCell(title: String, width: Dp, active: Boolean, ascending: Boolean, end: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.width(width).fillMaxHeight().clickable(onClick = onClick).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (end) Arrangement.End else Arrangement.Start,
    ) {
        FitText(
            title,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (active) {
            Icon(
                if (ascending) Icons.Filled.ArrowUpward else Icons.Filled.ArrowDownward,
                null,
                Modifier.padding(start = 2.dp).size(12.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

/** Search field with a column picker: "all columns" or one of them. */
@Composable
private fun SearchBar(state: DataUiState, vm: DataEntryViewModel) {
    val focus = remember { FocusRequester() }
    var menu by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Row(
        Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        CompactField(
            value = state.filter.query,
            onValueChange = vm::setQuery,
            placeholder = stringResource(R.string.search_hint),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            trailing = if (state.filter.query.isNotEmpty()) {
                {
                    IconButton(onClick = { vm.setQuery("") }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Filled.Close, stringResource(R.string.clear), Modifier.size(16.dp))
                    }
                }
            } else null,
            modifier = Modifier.weight(1f).focusRequester(focus),
        )
        Box {
            val current = state.columns.firstOrNull { it.id == state.filter.columnId }
            Surface(
                onClick = { menu = true },
                shape = RoundedCornerShape(50),
                color = if (current != null) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.height(36.dp).widthIn(max = 140.dp),
            ) {
                Row(Modifier.padding(start = 12.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    FitText(
                        current?.name ?: stringResource(R.string.search_all_columns),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Icon(Icons.Filled.ArrowDropDown, stringResource(R.string.search_in_column), Modifier.size(18.dp))
                }
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.search_all_columns)) },
                    trailingIcon = if (current == null) { { Icon(Icons.Filled.Check, null, Modifier.size(18.dp)) } } else null,
                    onClick = { vm.setFilterColumn(null); menu = false },
                )
                state.columns.forEach { c ->
                    DropdownMenuItem(
                        text = { Text(c.name) },
                        trailingIcon = if (c.id == current?.id) { { Icon(Icons.Filled.Check, null, Modifier.size(18.dp)) } } else null,
                        onClick = { vm.setFilterColumn(c.id); menu = false },
                    )
                }
            }
        }
    }
}
