package app.beepsheet.ui.common

import android.content.ClipData
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Surface
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import app.beepsheet.R
import app.beepsheet.app
import app.beepsheet.export.ExportFormat
import kotlinx.coroutines.launch

@Composable
fun ExportDialog(
    sheetId: Long,
    sheetName: String,
    /** Rows left after a search, or null when the table is not filtered. */
    filteredIds: Set<Long>? = null,
    totalRows: Int = 0,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val exporter = context.app.exporter
    val scope = rememberCoroutineScope()
    var format by rememberSaveable { mutableStateOf(ExportFormat.XLSX) }
    var busy by remember { mutableStateOf(false) }
    // While a search is active the found rows are what the user most likely wants to send.
    var onlyFound by rememberSaveable { mutableStateOf(true) }
    val rows: Set<Long>? = if (onlyFound) filteredIds else null

    fun fail(e: Throwable) {
        Toast.makeText(context, context.getString(R.string.export_failed, e.message ?: e.javaClass.simpleName), Toast.LENGTH_LONG).show()
    }

    val onCreated: (android.net.Uri?) -> Unit = { uri ->
        if (uri != null) scope.launch {
            busy = true
            runCatching { exporter.writeToUri(sheetId, format, uri, rows) }
                .onSuccess {
                    Toast.makeText(context, R.string.export_saved, Toast.LENGTH_SHORT).show()
                    onDismiss()
                }
                .onFailure(::fail)
            busy = false
        }
    }
    val saveCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ExportFormat.CSV.mime), onCreated)
    val saveXlsx = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ExportFormat.XLSX.mime), onCreated)

    fun share() = scope.launch {
        busy = true
        runCatching {
            val file = exporter.writeToCache(sheetId, sheetName, format, rows)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = format.mime
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, file.name)
                clipData = ClipData.newRawUri(file.name, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(send, context.getString(R.string.share)))
        }.onSuccess { onDismiss() }.onFailure(::fail)
        busy = false
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(R.string.export_title, sheetName), style = MaterialTheme.typography.titleLarge) },
        text = {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExportFormat.entries.forEach { f ->
                        val selected = format == f
                        Surface(
                            onClick = { format = f },
                            shape = MaterialTheme.shapes.medium,
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLowest,
                            border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.weight(1f).selectable(selected = selected, onClick = { format = f }),
                        ) {
                            Column(Modifier.padding(12.dp)) {
                                Icon(
                                    if (f == ExportFormat.CSV) Icons.Outlined.Description else Icons.Outlined.TableChart,
                                    null,
                                    tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp),
                                )
                                Spacer(Modifier.size(6.dp))
                                Text(
                                    stringResource(if (f == ExportFormat.CSV) R.string.format_csv else R.string.format_xlsx),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    ".${f.extension}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                if (filteredIds != null) {
                    Spacer(Modifier.size(10.dp))
                    listOf(true to stringResource(R.string.export_only_found, filteredIds.size), false to stringResource(R.string.export_all_rows, totalRows))
                        .forEach { (found, label) ->
                            Row(
                                Modifier.fillMaxWidth().selectable(selected = onlyFound == found, onClick = { onlyFound = found }).height(40.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(selected = onlyFound == found, onClick = null)
                                Spacer(Modifier.width(10.dp))
                                Text(label, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                }
                Spacer(Modifier.size(12.dp))
                if (busy) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(24.dp))
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(R.string.exporting), style = MaterialTheme.typography.bodyMedium)
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = { share() },
                            modifier = Modifier.weight(1f).height(44.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                        ) {
                            Icon(Icons.Filled.Share, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            FitText(stringResource(R.string.share), style = MaterialTheme.typography.labelLarge)
                        }
                        Button(
                            onClick = {
                                val name = exporter.fileName(sheetName, format)
                                if (format == ExportFormat.CSV) saveCsv.launch(name) else saveXlsx.launch(name)
                            },
                            modifier = Modifier.weight(1f).height(44.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                        ) {
                            Icon(Icons.Filled.SaveAlt, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            FitText(stringResource(R.string.save_to_file_short), style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { FitText(stringResource(R.string.cancel)) }
        },
    )
}
