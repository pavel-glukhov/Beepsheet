package app.beepsheet.export

import android.content.Context
import android.net.Uri
import app.beepsheet.data.AppSettings
import app.beepsheet.data.SheetRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream
import java.time.Instant
import java.time.ZoneId

class Exporter(
    private val context: Context,
    private val repo: SheetRepository,
    private val settings: AppSettings,
) {
    fun fileName(sheetName: String, format: ExportFormat): String =
        ExportModel.fileName(sheetName, format, Instant.now(), ZoneId.systemDefault())

    suspend fun write(sheetId: Long, format: ExportFormat, out: OutputStream) = withContext(Dispatchers.IO) {
        val sheet = requireNotNull(repo.getSheet(sheetId)) { "Sheet not found" }
        val columns = repo.getColumns(sheetId)
        val rows = repo.loadRows(sheetId)
        val header = columns.map { it.name }
        val values = ExportModel.rows(columns, rows)
        val s = settings.state.value
        when (format) {
            ExportFormat.CSV -> CsvWriter(s.csvDelimiter, s.csvProtectCodes).write(out, header, values)
            ExportFormat.XLSX -> XlsxWriter().write(out, sheet.name, header, values)
        }
    }

    suspend fun writeToUri(sheetId: Long, format: ExportFormat, uri: Uri) = withContext(Dispatchers.IO) {
        // Some providers don't support "wt"; plain "w" truncates on most of them too.
        val out = requireNotNull(
            runCatching { context.contentResolver.openOutputStream(uri, "wt") }.getOrNull()
                ?: context.contentResolver.openOutputStream(uri, "w"),
        ) { "Cannot open file" }
        out.use {
            val buffered = it.buffered()
            write(sheetId, format, buffered)
            buffered.flush()
        }
    }

    /** Writes into cache/exports for sharing through FileProvider; old exports are cleared first. */
    suspend fun writeToCache(sheetId: Long, sheetName: String, format: ExportFormat): File =
        withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() }
            val file = File(dir, fileName(sheetName, format))
            file.outputStream().buffered().use { write(sheetId, format, it) }
            file
        }
}
