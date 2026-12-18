package app.beepsheet.ui.sheets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.beepsheet.R
import app.beepsheet.app
import app.beepsheet.data.SheetSummary
import app.beepsheet.ui.common.ExportDialog
import app.beepsheet.ui.common.FitText
import app.beepsheet.ui.common.IconBadge
import app.beepsheet.ui.common.UiFormat
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SheetListScreen(
    onOpen: (Long) -> Unit,
    onCreate: () -> Unit,
    onEditStructure: (Long) -> Unit,
    onDuplicate: (Long) -> Unit,
    onSettings: () -> Unit,
    onArchive: () -> Unit = {},
) {
    val context = LocalContext.current
    val repo = context.app.repository
    val settings = context.app.settings
    val settingsState by settings.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val sheets by remember { repo.observeSheets() }.collectAsStateWithLifecycle(initialValue = null)
    val scope = rememberCoroutineScope()
    var toDelete by remember { mutableStateOf<SheetSummary?>(null) }
    var toExport by remember { mutableStateOf<SheetSummary?>(null) }

    /** Moves the sheet to the archive and offers Undo for 5 seconds. */
    fun archive(sheet: SheetSummary) {
        scope.launch {
            repo.archiveSheet(sheet.id)
            snackbar.currentSnackbarData?.dismiss()
            val timer = launch { delay(5000); snackbar.currentSnackbarData?.dismiss() }
            val result = snackbar.showSnackbar(
                message = context.getString(R.string.sheet_archived, sheet.name),
                actionLabel = context.getString(R.string.undo),
                duration = SnackbarDuration.Indefinite,
            )
            timer.cancel()
            if (result == SnackbarResult.ActionPerformed) repo.restoreSheet(sheet.id)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.sheets_title), style = MaterialTheme.typography.headlineSmall) },
                actions = {
                    IconButton(onClick = onArchive) {
                        Icon(Icons.Outlined.Inventory2, stringResource(R.string.archive_title))
                    }
                    IconButton(onClick = onSettings) {
                        Icon(Icons.Outlined.Settings, stringResource(R.string.action_settings))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onCreate,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = MaterialTheme.shapes.large,
            ) {
                Icon(Icons.Filled.Add, stringResource(R.string.action_create))
            }
        },
    ) { padding ->
        val list = sheets
        if (list != null && list.isEmpty()) {
            EmptyState(Modifier.fillMaxSize().padding(padding), onCreate)
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(list.orEmpty(), key = { it.id }) { sheet ->
                    SheetCard(
                        sheet = sheet,
                        onOpen = { onOpen(sheet.id) },
                        onEditStructure = { onEditStructure(sheet.id) },
                        onDuplicate = { onDuplicate(sheet.id) },
                        onExport = { toExport = sheet },
                        onDelete = { if (settingsState.archiveExplained) archive(sheet) else toDelete = sheet },
                    )
                }
            }
        }
    }

    toDelete?.let { sheet ->
        // The first time only: explain where deleted sheets go and for how long.
        val days = settingsState.archiveDays
        AlertDialog(
            onDismissRequest = { toDelete = null },
            icon = { Icon(Icons.Outlined.Inventory2, null) },
            title = { Text(stringResource(R.string.archive_explain_title)) },
            text = {
                Text(
                    stringResource(R.string.archive_explain_text, sheet.name) + " " +
                        (if (days > 0) pluralStringResource(R.plurals.archive_after_days, days, days) else stringResource(R.string.archive_forever)) +
                        " " + stringResource(R.string.archive_change_hint),
                    textAlign = TextAlign.Center,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    settings.update { it.copy(archiveExplained = true) }
                    archive(sheet)
                    toDelete = null
                }) { FitText(stringResource(R.string.archive_move)) }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { FitText(stringResource(R.string.cancel)) } },
        )
    }
    toExport?.let { sheet -> ExportDialog(sheet.id, sheet.name) { toExport = null } }
}

@Composable
private fun EmptyState(modifier: Modifier, onCreate: () -> Unit) {
    Column(modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        IconBadge(Icons.Outlined.QrCode2, size = 72.dp)
        Spacer(Modifier.height(16.dp))
        Text(
            stringResource(R.string.sheets_empty),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        TextButton(onClick = onCreate) {
            Icon(Icons.Filled.Add, null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            FitText(stringResource(R.string.action_create))
        }
    }
}

/** Soft tints so cards are easy to tell apart at a glance. */
private val badgeTints = listOf(
    Color(0xFF0E7A61) to Color(0xFFCDEFE3),
    Color(0xFF3B6380) to Color(0xFFD6E9F8),
    Color(0xFF8A5A00) to Color(0xFFFFE3B8),
    Color(0xFF7B4B9A) to Color(0xFFF0DBFF),
    Color(0xFFA0413A) to Color(0xFFFFDAD5),
)

@Composable
private fun SheetCard(
    sheet: SheetSummary,
    onOpen: () -> Unit,
    onEditStructure: () -> Unit,
    onDuplicate: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val (fg, bg) = badgeTints[(sheet.id % badgeTints.size).toInt()]
    Surface(
        onClick = onOpen,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Outlined.TableChart, container = bg, content = fg, size = 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    sheet.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    pluralStringResource(R.plurals.rows_count, sheet.rowCount, sheet.rowCount) + "  ·  " +
                        pluralStringResource(R.plurals.columns_count, sheet.columnCount, sheet.columnCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                Text(
                    UiFormat.dateTime(sheet.updatedAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Filled.MoreVert, stringResource(R.string.action_more), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, shape = MaterialTheme.shapes.medium) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_edit_structure)) },
                        leadingIcon = { Icon(Icons.Outlined.Edit, null, Modifier.size(20.dp)) },
                        onClick = { menu = false; onEditStructure() },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_duplicate)) },
                        leadingIcon = { Icon(Icons.Outlined.ContentCopy, null, Modifier.size(20.dp)) },
                        onClick = { menu = false; onDuplicate() },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_export)) },
                        leadingIcon = { Icon(Icons.Outlined.FileUpload, null, Modifier.size(20.dp)) },
                        onClick = { menu = false; onExport() },
                    )
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) },
                        leadingIcon = { Icon(Icons.Outlined.Delete, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.error) },
                        onClick = { menu = false; onDelete() },
                    )
                }
            }
        }
    }
}
