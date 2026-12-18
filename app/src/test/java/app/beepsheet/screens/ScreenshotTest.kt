package app.beepsheet.screens

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick

import androidx.compose.ui.geometry.Offset
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Color as AndroidColor
import app.beepsheet.scan.CodeChoice
import app.beepsheet.scan.CodeChooser
import app.beepsheet.scan.FoundCode
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import app.beepsheet.BeepsheetApp
import app.beepsheet.R
import app.beepsheet.data.ColumnDraft
import app.beepsheet.data.ColumnType
import app.beepsheet.data.CountSettings
import app.beepsheet.ui.common.ExportDialog
import app.beepsheet.ui.data.DataEntryScreen
import app.beepsheet.ui.sheets.ArchiveScreen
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

    private class Sample(
        val sheet: String, val cols: List<String>, val items: List<String>, val room: String, val other: List<String>,
        /** Warehouse sheet: name, columns (code, place, state, checked, expires), places, states. */
        val wh: List<String>, val places: List<String>, val states: List<String>, val query: String,
    )

    private fun sample(lang: String) = when (lang) {
        "ru", "kk" -> Sample(
            "Инвентаризация офиса", listOf("Инв. номер", "Наименование", "Кабинет", "Кол-во", "Время"),
            listOf("Стол письменный", "Кресло офисное", "Монитор Dell 27\"", "Ноутбук Lenovo", "Шкаф", "Принтер HP"),
            "Каб.", listOf("Склад — приёмка", "Библиотека"),
            if (lang == "kk") listOf("Қойма — тексеру", "Код", "Орын", "Күйі", "Тексерілді", "Жарамдылық")
            else listOf("Склад — проверка", "Код", "Место", "Состояние", "Проверено", "Годен до"),
            listOf("Склад А", "Склад Б", "Витрина"),
            if (lang == "kk") listOf("Жаңа", "Ақаулы", "Есептен шығару") else listOf("Новый", "Брак", "Списать"),
            "Кресло",
        )
        "fr" -> Sample(
            "Inventaire du bureau", listOf("N° d’inventaire", "Désignation", "Salle", "Qté", "Heure"),
            listOf("Bureau", "Fauteuil", "Écran Dell 27\"", "Portable Lenovo", "Armoire", "Imprimante HP"),
            "Salle", listOf("Entrepôt — réception", "Bibliothèque"),
            listOf("Entrepôt — contrôle", "Code", "Emplacement", "État", "Vérifié", "Expire le"),
            listOf("Entrepôt A", "Entrepôt B", "Vitrine"), listOf("Neuf", "Défaut", "Rebut"), "Fauteuil",
        )
        "es" -> Sample(
            "Inventario de oficina", listOf("N.º inventario", "Descripción", "Sala", "Cant.", "Hora"),
            listOf("Escritorio", "Silla de oficina", "Monitor Dell 27\"", "Portátil Lenovo", "Armario", "Impresora HP"),
            "Sala", listOf("Almacén — recepción", "Biblioteca"),
            listOf("Almacén — control", "Código", "Ubicación", "Estado", "Revisado", "Caduca"),
            listOf("Almacén A", "Almacén B", "Vitrina"), listOf("Nuevo", "Defecto", "Baja"), "Silla",
        )
        else -> Sample(
            "Office inventory", listOf("Asset tag", "Item", "Room", "Qty", "Time"),
            listOf("Desk", "Office chair", "Dell 27\" monitor", "Lenovo laptop", "Cabinet", "HP printer"),
            "Room", listOf("Warehouse intake", "Library"),
            listOf("Warehouse check", "Code", "Place", "Condition", "Checked", "Expires"),
            listOf("Warehouse A", "Warehouse B", "Showroom"), listOf("New", "Damaged", "Write off"), "chair",
        )
    }

    private var countSheet = 0L
    private var whSheet = 0L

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
        whSheet = repo.saveStructure(null, s.wh[0], listOf(
            ColumnDraft(null, s.wh[1], ColumnType.TEXT, scannable = true, unique = true),
            ColumnDraft(null, s.wh[2], ColumnType.LIST, false, false, pinned = true, options = s.places),
            ColumnDraft(null, s.wh[3], ColumnType.LIST, false, false, options = s.states),
            ColumnDraft(null, s.wh[4], ColumnType.BOOLEAN, false, false),
            ColumnDraft(null, s.wh[5], ColumnType.DATE, false, false),
        ))
        val wc = repo.getColumns(whSheet)
        for (i in 1..9) {
            repo.insertRow(whSheet, mapOf(
                wc[0].id to "46012345%05d".format(i * 113),
                wc[1].id to s.places[i % 2],
                wc[2].id to s.states[i % 3],
                wc[3].id to if (i % 4 == 0) ColumnType.NO else ColumnType.YES,
                wc[4].id to "2027-%02d-%02d".format(i % 12 + 1, i * 3 % 28 + 1),
            ))
        }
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
                    "fields" -> DataEntryScreen(whSheet, {}, {})
                    "editor_fields" -> SheetEditorScreen(whSheet, null, {}, {})
                    "export_found" -> { SheetListScreen({}, {}, {}, {}, {}); ExportDialog(id, s.sheet, setOf(1L, 2L, 3L, 4L), 24) {} }
                    "chooser" -> CodeChooser(shelfPicture(), s.cols[0], {}, {})
                    "settings" -> SettingsScreen {}
                    "archive" -> ArchiveScreen {}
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
        // Warehouse sheet: pinned place, list and yes/no fields.
        screen = "fields"
        settle()
        compose.onAllNodesWithText(s.places[0])[0].performClick()
        compose.onAllNodesWithText(app.getString(R.string.yes))[0].performClick()
        settle()
        compose.onRoot().captureRoboImage("$dir/fields.png")
        screen = "editor_fields"
        settle()
        compose.onNodeWithText(s.states[2]).performScrollTo()
        settle()
        compose.onRoot().captureRoboImage("$dir/editor_fields.png")
        // Search over the main sheet.
        screen = "data"
        settle()
        compose.onNodeWithContentDescription(app.getString(R.string.search)).performClick()
        settle()
        compose.onAllNodes(hasSetTextAction())[0].performTextInput(s.query)
        settle()
        compose.onRoot().captureRoboImage("$dir/search.png")
        // Selection: hold one row, tap another; then delete with the trash button.
        compose.onNodeWithContentDescription(app.getString(R.string.search_close)).performClick()
        settle()
        compose.onAllNodesWithTag("row")[1].performTouchInput { longClick() }
        compose.onAllNodesWithTag("row")[3].performClick()
        settle()
        compose.onRoot().captureRoboImage("$dir/selection.png")
        compose.onNodeWithContentDescription(app.getString(R.string.delete)).performClick()
        settle()
        compose.onRoot().captureRoboImage("$dir/deleted_undo.png")
        compose.onNodeWithText(app.getString(R.string.undo)).performClick()
        settle()
        screen = "chooser"
        settle()
        compose.onRoot().captureRoboImage("$dir/chooser.png")
        for (name in listOf("export", "export_found", "duplicate")) {
            screen = name
            settle()
            captureScreenRoboImage("$dir/$name.png")
        }
        // Archive: the first delete explains it, later ones only show Undo.
        screen = "list"
        settle()
        compose.onAllNodesWithContentDescription(app.getString(R.string.action_more))[1].performClick()
        settle()
        compose.onNodeWithText(app.getString(R.string.action_delete)).performClick()
        settle()
        captureScreenRoboImage("$dir/archive_explain.png")
        compose.onNodeWithText(app.getString(R.string.archive_move)).performClick()
        settle()
        compose.onRoot().captureRoboImage("$dir/archive_undo.png")
        runBlocking { app.repository.archiveSheet(countSheet) }
        screen = "archive"
        settle()
        compose.onRoot().captureRoboImage("$dir/archive.png")
        screen = "settings"
        settle()
        compose.onNodeWithText(app.getString(R.string.archive_keep_forever)).performScrollTo()
        settle()
        compose.onRoot().captureRoboImage("$dir/settings_archive.png")
    }

    /** A shelf with three price labels, as the camera would freeze it when several codes are in view. */
    private fun shelfPicture(): CodeChoice {
        val w = 1080
        val h = 1100
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(AndroidColor.rgb(92, 86, 78))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = AndroidColor.rgb(196, 160, 112)
        c.drawRect(0f, 380f, w.toFloat(), 760f, paint)
        val codes = listOf("4601234567893", "4607001771517", "4600605013040")
        val names = listOf("Tea 100 g", "Coffee 250 g", "Sugar 1 kg")
        val found = codes.mapIndexed { i, code ->
            val left = 30f + i * 350f
            val top = 420f + (i % 2) * 40f
            paint.color = AndroidColor.WHITE
            c.drawRect(left, top, left + 320f, top + 290f, paint)
            paint.color = AndroidColor.BLACK
            paint.textSize = 34f
            c.drawText(names[i], left + 20f, top + 50f, paint)
            val bars = ean13(code)
            val module = 2.7f
            val bx = left + (320f - bars.length * module) / 2f
            bars.forEachIndexed { k, b -> if (b == '1') c.drawRect(bx + k * module, top + 80f, bx + (k + 1) * module, top + 220f, paint) }
            paint.textSize = 26f
            c.drawText(code, bx + 10f, top + 255f, paint)
            FoundCode(code, "EAN-13", listOf(
                Offset(bx, top + 80f), Offset(bx + bars.length * module, top + 80f),
                Offset(bx + bars.length * module, top + 220f), Offset(bx, top + 220f),
            ))
        }
        return CodeChoice(bmp, found)
    }

    /** EAN-13 bars as '1'/'0' modules. */
    private fun ean13(code: String): String {
        val l = listOf("0001101", "0011001", "0010011", "0111101", "0100011", "0110001", "0101111", "0111011", "0110111", "0001011")
        val g = l.map { p -> p.map { if (it == '0') '1' else '0' }.joinToString("").reversed() }
        val r = l.map { p -> p.map { if (it == '0') '1' else '0' }.joinToString("") }
        val parity = listOf("LLLLLL", "LLGLGG", "LLGGLG", "LLGGGL", "LGLLGG", "LGGLLG", "LGGGLL", "LGLGLG", "LGLGGL", "LGGLGL")[code[0] - '0']
        val sb = StringBuilder("101")
        for (i in 1..6) sb.append(if (parity[i - 1] == 'L') l[code[i] - '0'] else g[code[i] - '0'])
        sb.append("01010")
        for (i in 7..12) sb.append(r[code[i] - '0'])
        sb.append("101")
        return sb.toString()
    }

    @Config(qualifiers = "en-w360dp-h800dp-xxhdpi") @Test fun en() = renderAll("en")
    @Config(qualifiers = "ru-w360dp-h800dp-xxhdpi") @Test fun ru() = renderAll("ru")
    @Config(qualifiers = "fr-w360dp-h800dp-xxhdpi") @Test fun fr() = renderAll("fr")
    @Config(qualifiers = "es-w360dp-h800dp-xxhdpi") @Test fun es() = renderAll("es")
    @Config(qualifiers = "kk-w360dp-h800dp-xxhdpi") @Test fun kk() = renderAll("kk")
    @Config(qualifiers = "en-w360dp-h800dp-night-xxhdpi") @Test fun enDark() = renderAll("en", dark = true)
}
