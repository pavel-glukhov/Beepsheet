package app.beepsheet.ui.settings

import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.style.TextOverflow
import app.beepsheet.data.AppSettings
import app.beepsheet.data.AutoExportFormat
import app.beepsheet.data.SettingsState
import app.beepsheet.ui.common.FitText
import app.beepsheet.ui.common.UiFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.beepsheet.R
import app.beepsheet.app
import app.beepsheet.scan.CodeFormat
import app.beepsheet.ui.common.AppLanguage
import app.beepsheet.ui.common.CardRow
import app.beepsheet.ui.common.RowDivider
import app.beepsheet.ui.common.SectionCard
import app.beepsheet.ui.common.SectionTitle

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val settings = LocalContext.current.app.settings
    val s by settings.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = context as? android.app.Activity
    var language by remember { mutableStateOf(AppLanguage.current(context)) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            SectionTitle(stringResource(R.string.language_section))
            SectionCard {
                val options = listOf("" to stringResource(R.string.language_system)) + AppLanguage.options
                options.forEachIndexed { i, (tag, name) ->
                    if (i > 0) RowDivider()
                    CardRow(Modifier.selectable(selected = language == tag, role = Role.RadioButton) {
                        if (tag != language) {
                            language = tag
                            activity?.let { AppLanguage.set(it, tag) }
                        }
                    }) {
                        Text(name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        RadioButton(selected = language == tag, onClick = null)
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            SectionTitle(stringResource(R.string.csv_section))
            SectionCard {
                listOf(';' to R.string.delim_semicolon, ',' to R.string.delim_comma).forEachIndexed { i, (ch, label) ->
                    if (i > 0) RowDivider()
                    CardRow(Modifier.selectable(selected = s.csvDelimiter == ch, role = Role.RadioButton) {
                        settings.update { it.copy(csvDelimiter = ch) }
                    }) {
                        Text(stringResource(label), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        RadioButton(selected = s.csvDelimiter == ch, onClick = null)
                    }
                }
                RowDivider()
                SwitchRow(stringResource(R.string.csv_protect), stringResource(R.string.csv_protect_desc), s.csvProtectCodes) { v ->
                    settings.update { it.copy(csvProtectCodes = v) }
                }
            }

            Spacer(Modifier.height(18.dp))
            SectionTitle(stringResource(R.string.autoexport_section))
            AutoExportCard(s, settings)

            Spacer(Modifier.height(18.dp))
            SectionTitle(stringResource(R.string.feedback_section))
            SectionCard {
                SwitchRow(stringResource(R.string.sound), null, s.sound) { v -> settings.update { it.copy(sound = v) } }
                RowDivider()
                SwitchRow(stringResource(R.string.vibration), null, s.vibration) { v -> settings.update { it.copy(vibration = v) } }
                RowDivider()
                SwitchRow(stringResource(R.string.choose_many), stringResource(R.string.choose_many_desc), s.chooseAmongMany) { v ->
                    settings.update { it.copy(chooseAmongMany = v) }
                }
                RowDivider()
                SwitchRow(stringResource(R.string.high_resolution), stringResource(R.string.high_resolution_desc), s.highResolution) { v ->
                    settings.update { it.copy(highResolution = v) }
                }
            }

            Spacer(Modifier.height(18.dp))
            SectionTitle(stringResource(R.string.archive_section))
            SectionCard {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Text(stringResource(R.string.archive_keep), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        if (s.archiveDays > 0) pluralStringResource(R.plurals.archive_after_days, s.archiveDays, s.archiveDays)
                        else stringResource(R.string.archive_forever),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    val options = listOf(7, 30, 90, 0)
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        options.forEachIndexed { i, d ->
                            SegmentedButton(
                                selected = s.archiveDays == d,
                                onClick = { settings.update { it.copy(archiveDays = d) } },
                                shape = SegmentedButtonDefaults.itemShape(i, options.size),
                                icon = {},
                                label = {
                                    FitText(
                                        if (d > 0) pluralStringResource(R.plurals.days_short, d, d) else stringResource(R.string.archive_keep_forever),
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                },
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            SectionTitle(stringResource(R.string.formats_section))
            SectionCard {
                Column(Modifier.padding(14.dp)) {
                    Text(
                        stringResource(R.string.formats_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    listOf(true to R.string.formats_2d, false to R.string.formats_1d).forEach { (is2D, title) ->
                        Text(
                            stringResource(title),
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(top = 12.dp, bottom = 6.dp),
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
                            CodeFormat.entries.filter { it.is2D == is2D }.forEach { f ->
                                val enabled = f.name !in s.disabledFormats
                                FilterChip(
                                    selected = enabled,
                                    onClick = {
                                        settings.update {
                                            it.copy(disabledFormats = if (enabled) it.disabledFormats + f.name else it.disabledFormats - f.name)
                                        }
                                    },
                                    label = { app.beepsheet.ui.common.FitText(f.label, style = MaterialTheme.typography.labelMedium) },
                                    leadingIcon = if (enabled) { { Icon(Icons.Filled.Check, null, Modifier.size(FilterChipDefaults.IconSize)) } } else null,
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.CloudOff, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.outline)
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(R.string.about_offline),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SwitchRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    CardRow(Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onChange).padding(vertical = 6.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            subtitle?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun AutoExportCard(s: SettingsState, settings: AppSettings) {
    val context = LocalContext.current
    val autoExporter = context.app.autoExporter
    val status by autoExporter.status.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching { context.contentResolver.takePersistableUriPermission(uri, flags) }
            val old = s.autoExportFolder
            if (old != null && old != uri.toString()) {
                runCatching { context.contentResolver.releasePersistableUriPermission(Uri.parse(old), flags) }
            }
            settings.update { it.copy(autoExportFolder = uri.toString(), autoExport = true) }
            autoExporter.exportAll()
        }
    }
    SectionCard {
        SwitchRow(stringResource(R.string.autoexport_enable), stringResource(R.string.autoexport_desc), s.autoExport) { v ->
            if (v && s.autoExportFolder == null) {
                picker.launch(null)
            } else {
                settings.update { it.copy(autoExport = v) }
                if (v) autoExporter.exportAll()
            }
        }
        if (s.autoExport || s.autoExportFolder != null) {
            RowDivider()
            CardRow(Modifier.padding(vertical = 2.dp)) {
                Icon(Icons.Outlined.Folder, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.autoexport_folder), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        s.autoExportFolder?.let { folderLabel(context, it) } ?: stringResource(R.string.autoexport_not_chosen),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(8.dp))
                OutlinedButton(onClick = { picker.launch(s.autoExportFolder?.let(Uri::parse)) }, contentPadding = PaddingValues(horizontal = 14.dp)) {
                    FitText(stringResource(R.string.autoexport_choose), style = MaterialTheme.typography.labelLarge)
                }
            }
            RowDivider()
            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Text(stringResource(R.string.autoexport_format), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                val options = listOf(
                    AutoExportFormat.XLSX to "XLSX",
                    AutoExportFormat.CSV to "CSV",
                    AutoExportFormat.BOTH to stringResource(R.string.format_both),
                )
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    options.forEachIndexed { i, (f, label) ->
                        SegmentedButton(
                            selected = s.autoExportFormat == f,
                            onClick = {
                                settings.update { it.copy(autoExportFormat = f) }
                                autoExporter.exportAll()
                            },
                            shape = SegmentedButtonDefaults.itemShape(i, options.size),
                            icon = {},
                            label = { FitText(label, style = MaterialTheme.typography.labelLarge) },
                        )
                    }
                }
            }
            RowDivider()
            CardRow(Modifier.padding(vertical = 2.dp)) {
                val failed = status.failed
                Text(
                    when {
                        failed -> stringResource(R.string.autoexport_error)
                        status.lastAt > 0 -> stringResource(
                            R.string.autoexport_last,
                            UiFormat.dateTime(status.lastAt),
                        )
                        else -> stringResource(R.string.autoexport_never)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                TextButton(
                    onClick = { autoExporter.exportAll() },
                    enabled = s.autoExportReady && !status.running,
                    contentPadding = PaddingValues(horizontal = 10.dp),
                ) {
                    FitText(stringResource(R.string.autoexport_now), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

/** A readable name for a picked folder: the provider's display name, else the path tail. */
private fun folderLabel(context: android.content.Context, uriString: String): String {
    val tree = Uri.parse(uriString)
    return runCatching {
        val doc = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        context.contentResolver.query(doc, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }.getOrNull() ?: runCatching { DocumentsContract.getTreeDocumentId(tree).substringAfterLast(':').ifEmpty { "/" } }
        .getOrDefault(uriString)
}
