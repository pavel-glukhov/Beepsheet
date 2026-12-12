package app.beepsheet.screens

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import app.beepsheet.BeepsheetApp
import app.beepsheet.R
import app.beepsheet.data.ColumnDraft
import app.beepsheet.data.ColumnType
import app.beepsheet.data.CountSettings
import app.beepsheet.ui.common.ExportDialog
import app.beepsheet.ui.data.DataEntryScreen
import app.beepsheet.ui.data.DuplicateDialog
import app.beepsheet.ui.data.DuplicatePrompt
import app.beepsheet.ui.editor.SheetEditorScreen
import app.beepsheet.ui.settings.SettingsScreen
import app.beepsheet.ui.sheets.SheetListScreen
import app.beepsheet.ui.theme.BeepsheetTheme
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/**
 * Renders every screen in every supported language on a narrow (360 dp) phone into
 * build/screens/<lang>/, so translations and button labels can be checked without a device.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = BeepsheetApp::class)
class ScreenshotTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val app get() = ApplicationProvider.getApplicationContext<BeepsheetApp>()
    private val out = System.getProperty("screensDir") ?: "build/screens"

    private class Sample(val sheet: String, val cols: List<String>, val items: List<String>, val room: String, val other: List<String>)

    private fun sample(lang: String) = when (lang) {
        "ru", "kk" -> Sample(
            "Инвентаризация офиса", listOf("Инв. номер", "Наименование", "Кабинет", "Кол-во", "Время"),
            listOf("Стол письменный", "Кресло офисное", "Монитор Dell 27\"", "Ноутбук Lenovo", "Шкаф", "Принтер HP"),
            "Каб.", listOf("Склад — приёмка", "Библиотека"),
        )
        "fr" -> Sample(
            "Inventaire du bureau", listOf("N° d’inventaire", "Désignation", "Salle", "Qté", "Heure"),
            listOf("Bureau", "Fauteuil", "Écran Dell 27\"", "Portable Lenovo", "Armoire", "Imprimante HP"),
            "Salle", listOf("Entrepôt — réception", "Bibliothèque"),
        )
        "es" -> Sample(
            "Inventario de oficina", listOf("N.º inventario", "Descripción", "Sala", "Cant.", "Hora"),
            listOf("Escritorio", "Silla de oficina", "Monitor Dell 27\"", "Portátil Lenovo", "Armario", "Impresora HP"),
            "Sala", listOf("Almacén — recepción", "Biblioteca"),
        )
        else -> Sample(
            "Office inventory", listOf("Asset tag", "Item", "Room", "Qty", "Time"),
            listOf("Desk", "Office chair", "Dell 27\" monitor", "Lenovo laptop", "Cabinet", "HP printer"),
            "Room", listOf("Warehouse intake", "Library"),
        )
    }

    private var countSheet = 0L

    private fun seed(lang: String): Long = runBlocking {
        val s = sample(lang)
        val repo = app.repository
        val id = repo.saveStructure(
            null, s.sheet,
            listOf(
                ColumnDraft(null, s.cols[0], ColumnType.TEXT, scannable = true, unique = true),
                ColumnDraft(null, s.cols[1], ColumnType.TEXT, scannable = false, unique = false),
                ColumnDraft(null, s.cols[2], ColumnType.TEXT, scannable = false, unique = false),
                ColumnDraft(null, s.cols[3], ColumnType.NUMBER, scannable = true, unique = false),
                ColumnDraft(null, s.cols[4], ColumnType.DATETIME_AUTO, scannable = false, unique = false),
            ),
        )
        val cols = repo.getColumns(id)
        for (i in 1..24) {
            repo.insertRow(id, mapOf(
                cols[0].id to "%07d".format(1000 + i * 37),
                cols[1].id to s.items[i % s.items.size],
                cols[2].id to "${s.room} ${200 + i % 5}",
                cols[3].id to (i % 3 + 1).toString(),
                cols[4].id to (1_765_530_000_000L + i * 95_000L).toString(),
            ))
        }
        countSheet = repo.saveStructure(null, s.other[0], listOf(
            ColumnDraft(null, "EAN-13", ColumnType.TEXT, true, false),
            ColumnDraft(null, s.cols[3], ColumnType.NUMBER, false, false),
        ), CountSettings(0, 1))
        repo.saveStructure(null, s.other[1], listOf(ColumnDraft(null, "ISBN", ColumnType.TEXT, true, true)))
        id
    }

    private fun settle() {
        repeat(5) {
            Thread.sleep(120)
            ShadowLooper.idleMainLooper()
            compose.waitForIdle()
        }
    }

    private fun renderAll(lang: String, dark: Boolean = false) {
        val id = seed(lang)
        val s = sample(lang)
        var screen by mutableStateOf("list")
        compose.setContent {
            BeepsheetTheme(dark = dark) {
                when (screen) {
                    "list" -> SheetListScreen({}, {}, {}, {}, {})
                    "data" -> DataEntryScreen(id, {}, {})
                    "editor" -> SheetEditorScreen(id, null, {}, {})
                    "editor_count" -> SheetEditorScreen(countSheet, null, {}, {})
                    "settings" -> SettingsScreen {}
                    "export" -> { SheetListScreen({}, {}, {}, {}, {}); ExportDialog(id, s.sheet) {} }
                    "duplicate" -> {
                        DataEntryScreen(id, {}, {})
                        DuplicateDialog(DuplicatePrompt(1, s.cols[0], "0001037", 1, 1, fromScan = false), {}, {}, {})
                    }
                }
            }
        }
        val dir = "$out/$lang" + if (dark) "-dark" else ""
        for (name in listOf("list", "data", "editor", "editor_count", "settings")) {
            screen = name
            settle()
            compose.onRoot().captureRoboImage("$dir/$name.png")
        }
        // Settings scrolled to the auto-export card, with a folder chosen.
        app.settings.update {
            it.copy(
                autoExport = true,
                autoExportFolder = "content://com.android.externalstorage.documents/tree/primary%3ADocuments%2FBeepsheet",
            )
        }
        settle()
        compose.onNodeWithText(app.getString(R.string.autoexport_now)).performScrollTo()
        settle()
        compose.onRoot().captureRoboImage("$dir/settings_autoexport.png")
        app.settings.update { it.copy(autoExport = false, autoExportFolder = null) }
        for (name in listOf("export", "duplicate")) {
            screen = name
            settle()
            captureScreenRoboImage("$dir/$name.png")
        }
    }

    @Config(qualifiers = "en-w360dp-h800dp-xxhdpi") @Test fun en() = renderAll("en")
    @Config(qualifiers = "ru-w360dp-h800dp-xxhdpi") @Test fun ru() = renderAll("ru")
    @Config(qualifiers = "fr-w360dp-h800dp-xxhdpi") @Test fun fr() = renderAll("fr")
    @Config(qualifiers = "es-w360dp-h800dp-xxhdpi") @Test fun es() = renderAll("es")
    @Config(qualifiers = "kk-w360dp-h800dp-xxhdpi") @Test fun kk() = renderAll("kk")
    @Config(qualifiers = "en-w360dp-h800dp-night-xxhdpi") @Test fun enDark() = renderAll("en", dark = true)
}
