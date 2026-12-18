package app.beepsheet.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SettingsState(
    val csvDelimiter: Char = ';',
    val csvProtectCodes: Boolean = true,
    val sound: Boolean = true,
    val vibration: Boolean = true,
    /** Names of [app.beepsheet.scan.CodeFormat] entries the user turned off. */
    val disabledFormats: Set<String> = emptySet(),
    val autoExport: Boolean = false,
    /** Tree URI of the folder chosen through the system picker. */
    val autoExportFolder: String? = null,
    val autoExportFormat: AutoExportFormat = AutoExportFormat.XLSX,
    /** Several codes in view: let the user tap one (true) or take the one nearest the centre. */
    val chooseAmongMany: Boolean = true,
    /** Live camera stream at 1920x1440 instead of 1280x960: small dense codes, slower on weak phones. */
    val highResolution: Boolean = false,
    /** Days a deleted sheet stays in the archive; 0 = until deleted by hand. */
    val archiveDays: Int = 30,
    /** The one-time explanation of the archive was shown. */
    val archiveExplained: Boolean = false,
) {
    val autoExportReady get() = autoExport && autoExportFolder != null
}

enum class AutoExportFormat { CSV, XLSX, BOTH }

class AppSettings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(read())
    val state: StateFlow<SettingsState> = _state.asStateFlow()

    fun update(transform: (SettingsState) -> SettingsState) {
        val next = transform(_state.value)
        prefs.edit()
            .putString("csvDelimiter", next.csvDelimiter.toString())
            .putBoolean("csvProtectCodes", next.csvProtectCodes)
            .putBoolean("sound", next.sound)
            .putBoolean("vibration", next.vibration)
            .putStringSet("disabledFormats", next.disabledFormats)
            .putBoolean("autoExport", next.autoExport)
            .putString("autoExportFolder", next.autoExportFolder)
            .putString("autoExportFormat", next.autoExportFormat.name)
            .putBoolean("chooseAmongMany", next.chooseAmongMany)
            .putBoolean("highResolution", next.highResolution)
            .putInt("archiveDays", next.archiveDays)
            .putBoolean("archiveExplained", next.archiveExplained)
            .apply()
        _state.value = next
    }

    private fun read() = SettingsState(
        csvDelimiter = prefs.getString("csvDelimiter", ";")?.firstOrNull() ?: ';',
        csvProtectCodes = prefs.getBoolean("csvProtectCodes", true),
        sound = prefs.getBoolean("sound", true),
        vibration = prefs.getBoolean("vibration", true),
        disabledFormats = prefs.getStringSet("disabledFormats", emptySet())?.toSet() ?: emptySet(),
        autoExport = prefs.getBoolean("autoExport", false),
        autoExportFolder = prefs.getString("autoExportFolder", null),
        autoExportFormat = runCatching { AutoExportFormat.valueOf(prefs.getString("autoExportFormat", null)!!) }
            .getOrDefault(AutoExportFormat.XLSX),
        chooseAmongMany = prefs.getBoolean("chooseAmongMany", true),
        highResolution = prefs.getBoolean("highResolution", false),
        archiveDays = prefs.getInt("archiveDays", 30),
        archiveExplained = prefs.getBoolean("archiveExplained", false),
    )
}
