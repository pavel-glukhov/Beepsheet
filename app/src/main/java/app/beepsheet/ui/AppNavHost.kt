package app.beepsheet.ui

import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.beepsheet.ui.data.DataEntryScreen
import app.beepsheet.ui.editor.SheetEditorScreen
import app.beepsheet.ui.settings.SettingsScreen
import app.beepsheet.ui.sheets.ArchiveScreen
import app.beepsheet.ui.sheets.SheetListScreen

@Composable
fun AppNavHost() {
    val nav = rememberNavController()
    NavHost(navController = nav, startDestination = "sheets") {
        composable("sheets") {
            SheetListScreen(
                onOpen = { nav.navigate("data/$it") },
                onCreate = { nav.navigate("editor") },
                onEditStructure = { nav.navigate("editor?sheetId=$it") },
                onDuplicate = { nav.navigate("editor?copyFrom=$it") },
                onSettings = { nav.navigate("settings") },
                onArchive = { nav.navigate("archive") },
            )
        }
        composable("archive") {
            ArchiveScreen(onBack = { nav.popBackStack() })
        }
        composable(
            "editor?sheetId={sheetId}&copyFrom={copyFrom}",
            arguments = listOf(
                navArgument("sheetId") { type = NavType.LongType; defaultValue = -1L },
                navArgument("copyFrom") { type = NavType.LongType; defaultValue = -1L },
            ),
        ) { entry ->
            val sheetId = entry.arguments?.getLong("sheetId")?.takeIf { it > 0 }
            val copyFrom = entry.arguments?.getLong("copyFrom")?.takeIf { it > 0 }
            SheetEditorScreen(
                sheetId = sheetId,
                copyFrom = copyFrom,
                onBack = { nav.popBackStack() },
                onSaved = { savedId ->
                    nav.popBackStack()
                    // A new sheet opens straight into data entry: "create and start scanning".
                    if (sheetId == null) nav.navigate("data/$savedId")
                },
            )
        }
        composable(
            "data/{sheetId}",
            arguments = listOf(navArgument("sheetId") { type = NavType.LongType }),
        ) { entry ->
            val sheetId = entry.arguments!!.getLong("sheetId")
            DataEntryScreen(
                sheetId = sheetId,
                onBack = { nav.popBackStack() },
                onEditStructure = { nav.navigate("editor?sheetId=$sheetId") },
            )
        }
        composable("settings") {
            SettingsScreen(onBack = { nav.popBackStack() })
        }
    }
}
