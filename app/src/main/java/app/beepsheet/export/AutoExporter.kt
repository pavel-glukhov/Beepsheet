package app.beepsheet.export

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import app.beepsheet.data.AppSettings
import app.beepsheet.data.AutoExportFormat
import app.beepsheet.data.SheetRepository
import app.beepsheet.ui.data.ChangeListener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class AutoExportStatus(val lastAt: Long = 0L, val failed: Boolean = false, val running: Boolean = false)

/**
 * Keeps one file per sheet in the folder the user picked, overwritten a few seconds after each change.
 * Sheets still waiting when the app dies are remembered and written on the next start.
 */
class AutoExporter(
    private val context: Context,
    private val repo: SheetRepository,
    private val settings: AppSettings,
    private val exporter: Exporter,
) : ChangeListener {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefs = context.getSharedPreferences("autoexport", Context.MODE_PRIVATE)
    private val jobs = mutableMapOf<Long, Job>()
    private val mutex = Mutex()
    private val _status = MutableStateFlow(
        AutoExportStatus(prefs.getLong("lastAt", 0L), prefs.getBoolean("failed", false)),
    )
    val status: StateFlow<AutoExportStatus> = _status.asStateFlow()

    private val enabled get() = settings.state.value.autoExportReady

    override fun changed(sheetId: Long) {
        if (!enabled) return
        addPending(sheetId)
        synchronized(jobs) {
            jobs.remove(sheetId)?.cancel()
            jobs[sheetId] = scope.launch {
                delay(DEBOUNCE_MS)
                export(sheetId)
            }
        }
    }

    override fun flush(sheetId: Long) {
        if (!enabled) return
        val waiting = synchronized(jobs) { jobs.remove(sheetId)?.also { it.cancel() } } != null
        if (waiting || sheetId in pending()) scope.launch { export(sheetId) }
    }

    /** Writes sheets left over from the previous run. */
    fun flushPending() {
        if (!enabled) return
        val ids = pending()
        if (ids.isNotEmpty()) scope.launch { ids.forEach { export(it) } }
    }

    fun exportAll() {
        if (!enabled) return
        scope.launch {
            repo.observeSheets().first().forEach { export(it.id) }
        }
    }

    private suspend fun export(sheetId: Long) = mutex.withLock {
        val s = settings.state.value
        val folder = s.autoExportFolder ?: return@withLock
        if (!s.autoExport) return@withLock
        _status.value = _status.value.copy(running = true)
        val ok = runCatching {
            val sheets = repo.observeSheets().first().associate { it.id to it.name }
            val name = sheets[sheetId]
            if (name != null) {
                val formats = when (s.autoExportFormat) {
                    AutoExportFormat.CSV -> listOf(ExportFormat.CSV)
                    AutoExportFormat.XLSX -> listOf(ExportFormat.XLSX)
                    AutoExportFormat.BOTH -> listOf(ExportFormat.CSV, ExportFormat.XLSX)
                }
                val tree = Uri.parse(folder)
                for (f in formats) {
                    val file = ExportModel.autoFileName(sheetId, name, sheets - sheetId, f)
                    val uri = findOrCreate(tree, file, f.mime)
                    exporter.writeToUri(sheetId, f, uri)
                }
            }
        }.onFailure { Log.w(TAG, "Auto-export of sheet $sheetId failed", it) }.isSuccess
        if (ok) removePending(sheetId)
        val now = System.currentTimeMillis()
        val next = AutoExportStatus(if (ok) now else _status.value.lastAt, failed = !ok, running = false)
        prefs.edit().putLong("lastAt", next.lastAt).putBoolean("failed", next.failed).apply()
        _status.value = next
    }

    private fun findOrCreate(tree: Uri, displayName: String, mime: String): Uri {
        val resolver = context.contentResolver
        val treeId = DocumentsContract.getTreeDocumentId(tree)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, treeId)
        resolver.query(
            children,
            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null, null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                if (c.getString(1) == displayName) return DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0))
            }
        }
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, treeId)
        return requireNotNull(DocumentsContract.createDocument(resolver, parent, mime, displayName)) { "Cannot create $displayName" }
    }

    private fun pending(): Set<Long> =
        prefs.getStringSet("pending", emptySet())!!.mapNotNull { it.toLongOrNull() }.toSet()

    @Synchronized
    private fun addPending(id: Long) {
        prefs.edit().putStringSet("pending", (pending() + id).map { it.toString() }.toSet()).apply()
    }

    @Synchronized
    private fun removePending(id: Long) {
        prefs.edit().putStringSet("pending", (pending() - id).map { it.toString() }.toSet()).apply()
    }

    private companion object {
        const val TAG = "AutoExporter"
        const val DEBOUNCE_MS = 3000L
    }
}
