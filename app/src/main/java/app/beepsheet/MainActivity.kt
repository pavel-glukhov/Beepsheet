package app.beepsheet

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.beepsheet.ui.AppNavHost
import app.beepsheet.ui.theme.BeepsheetTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BeepsheetTheme {
                AppNavHost()
            }
        }
    }
}
