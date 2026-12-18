package app.beepsheet.ui.sheets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import app.beepsheet.ui.common.FitText
import app.beepsheet.ui.common.IconBadge
import app.beepsheet.ui.common.UiFormat
import kotlinx.coroutines.launch

private const val DAY_MS = 24L * 60 * 60 * 1000

/** Deleted sheets: restore one, delete one for good, or empty the whole archive. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArchiveScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val app = context.app
    val repo = app.repository
    val settings by app.settings.state.collectAsStateWithLifecycle()
    val sheets by remember { repo.observeArchive() }.collectAsStateWithLifecycle(initialValue = null)
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var toDelete by remember { mutableStateOf<SheetSummary?>(null) }
    var clearAsk by remember { mutableStateOf(false) }

    LaunchedEffect(settings.archiveDays) { repo.purgeArchive(settings.archiveDays) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.archive_title), style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                },
                actions = {
                    if (!sheets.isNullOrEmpty()) {
                        TextButton(onClick = { clearAsk = true }) {
                            FitText(stringResource(R.string.archive_clear), color = MaterialTheme.colorScheme.error)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val list = sheets ?: return@Scaffold
        val rule = if (settings.archiveDays > 0) pluralStringResource(R.plurals.archive_after_days, settings.archiveDays, settings.archiveDays)
        else stringResource(R.string.archive_forever)
        if (list.isEmpty()) {
            Column(
                Modifier.fillMaxSize().padding(padding).padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                IconBadge(Icons.Outlined.Inventory2, size = 72.dp)
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.archive_empty), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text(
                    stringResource(R.string.archive_empty_hint) + " " + rule,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Text(
                    rule,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                )
            }
            items(list, key = { it.id }) { sheet ->
                ArchivedCard(
                    sheet = sheet,
                    days = settings.archiveDays,
                    onRestore = {
                        scope.launch {
                            repo.restoreSheet(sheet.id)
                            app.autoExporter.changed(sheet.id)
                            snackbar.showSnackbar(context.getString(R.string.archive_restored, sheet.name))
                        }
                    },
                    onDelete = { toDelete = sheet },
                )
            }
        }
    }

    toDelete?.let { sheet ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            icon = { Icon(Icons.Outlined.DeleteForever, null, tint = MaterialTheme.colorScheme.error) },
            title = { Text(stringResource(R.string.delete_sheet_title)) },
            text = { Text(stringResource(R.string.delete_sheet_text, sheet.name), textAlign = TextAlign.Center) },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { repo.deleteSheet(sheet.id) }
                    toDelete = null
                }) { FitText(stringResource(R.string.archive_delete_forever), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { FitText(stringResource(R.string.cancel)) } },
        )
    }
    if (clearAsk) {
        AlertDialog(
            onDismissRequest = { clearAsk = false },
            icon = { Icon(Icons.Outlined.DeleteForever, null, tint = MaterialTheme.colorScheme.error) },
            title = { Text(stringResource(R.string.archive_clear_title)) },
            text = { Text(stringResource(R.string.archive_clear_text), textAlign = TextAlign.Center) },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { repo.emptyArchive() }
                    clearAsk = false
                }) { FitText(stringResource(R.string.archive_clear), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { clearAsk = false }) { FitText(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun ArchivedCard(sheet: SheetSummary, days: Int, onRestore: () -> Unit, onDelete: () -> Unit) {
    val archivedAt = sheet.archivedAt ?: 0L
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(start = 12.dp, top = 10.dp, bottom = 6.dp, end = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(
                    Icons.Outlined.Inventory2, size = 40.dp,
                    container = MaterialTheme.colorScheme.surfaceContainerHigh, content = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(sheet.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        pluralStringResource(R.plurals.rows_count, sheet.rowCount, sheet.rowCount) + "  ·  " +
                            pluralStringResource(R.plurals.columns_count, sheet.columnCount, sheet.columnCount),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                    val deleted = stringResource(R.string.archive_deleted_on, UiFormat.day(archivedAt))
                    Text(
                        if (days > 0) deleted + "  ·  " + stringResource(R.string.archive_until, UiFormat.day(archivedAt + days * DAY_MS))
                        else deleted,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline,
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onDelete) {
                    Icon(Icons.Outlined.DeleteForever, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(6.dp))
                    FitText(stringResource(R.string.archive_delete_forever), color = MaterialTheme.colorScheme.error)
                }
                Spacer(Modifier.width(4.dp))
                FilledTonalButton(onClick = onRestore) {
                    Icon(Icons.Outlined.Restore, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    FitText(stringResource(R.string.archive_restore))
                }
            }
        }
    }
}
