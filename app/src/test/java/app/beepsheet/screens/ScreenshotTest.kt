package app.beepsheet.screens

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.activity.ComponentActivity
import androidx.test.core.app.ApplicationProvider
import app.beepsheet.BeepsheetApp
import app.beepsheet.data.ColumnDraft
import app.beepsheet.data.ColumnType
import app.beepsheet.ui.data.DataEntryScreen
import app.beepsheet.ui.editor.SheetEditorScreen
import app.beepsheet.ui.settings.SettingsScreen
import app.beepsheet.ui.sheets.SheetListScreen
import app.beepsheet.ui.theme.BeepsheetTheme
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/** Renders the main screens to PNG (build/screens) so the UI can be reviewed without a phone. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ru-w393dp-h852dp-xxhdpi", application = BeepsheetApp::class)
class ScreenshotTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val app get() = ApplicationProvider.getApplicationContext<BeepsheetApp>()
    private val out = System.getProperty("screensDir") ?: "build/screens"

    private fun seed(): Long = runBlocking {
        val repo = app.repository
        val id = repo.saveStructure(
            null, "Инвентаризация офиса",
            listOf(
                ColumnDraft(null, "Инв. номер", ColumnType.TEXT, scannable = true, unique = true),
                ColumnDraft(null, "Наименование", ColumnType.TEXT, scannable = false, unique = false),
                ColumnDraft(null, "Кабинет", ColumnType.TEXT, scannable = false, unique = false),
                ColumnDraft(null, "Кол-во", ColumnType.NUMBER, scannable = true, unique = false),
                ColumnDraft(null, "Время", ColumnType.DATETIME_AUTO, scannable = false, unique = false),
            ),
        )
        val cols = repo.getColumns(id)
        val names = listOf("Стол письменный", "Кресло офисное", "Монитор Dell 27\"", "Ноутбук Lenovo", "Шкаф для документов", "Принтер HP", "Телефон IP", "Стул")
        for (i in 1..24) {
            repo.insertRow(id, mapOf(
                cols[0].id to "%07d".format(1000 + i * 37),
                cols[1].id to names[i % names.size],
                cols[2].id to "Каб. ${200 + i % 5}",
                cols[3].id to (i % 3 + 1).toString(),
                cols[4].id to (1_765_530_000_000L + i * 95_000L).toString(),
            ))
        }
        repo.saveStructure(null, "Склад — приёмка", listOf(
            ColumnDraft(null, "Штрихкод", ColumnType.TEXT, true, true),
            ColumnDraft(null, "Кол-во", ColumnType.NUMBER, false, false),
        ))
        repo.saveStructure(null, "Библиотека", listOf(ColumnDraft(null, "ISBN", ColumnType.TEXT, true, true)))
        id
    }

    private fun settle() {
        repeat(5) {
            Thread.sleep(150)
            ShadowLooper.idleMainLooper()
            compose.waitForIdle()
        }
    }

    @Test fun screens() {
        val id = seed()
        var screen by androidx.compose.runtime.mutableStateOf("list")
        compose.setContent {
            BeepsheetTheme {
                when (screen) {
                    "list" -> SheetListScreen({}, {}, {}, {}, {})
                    "data" -> DataEntryScreen(id, {}, {})
                    "editor" -> SheetEditorScreen(id, null, {}, {})
                    "settings" -> SettingsScreen {}
                }
            }
        }
        for (s in listOf("list", "data", "editor", "settings")) {
            screen = s
            settle()
            compose.onRoot().captureRoboImage("$out/$s.png")
        }
    }

    @Config(qualifiers = "ru-w393dp-h852dp-night-xxhdpi")
    @Test fun darkData() {
        val id = seed()
        compose.setContent { BeepsheetTheme(dark = true) { DataEntryScreen(id, {}, {}) } }
        settle()
        compose.onRoot().captureRoboImage("$out/data_dark.png")
    }
}
