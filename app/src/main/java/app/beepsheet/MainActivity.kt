package app.beepsheet

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.beepsheet.ui.AppNavHost
import app.beepsheet.ui.common.AppLanguage
import app.beepsheet.ui.theme.BeepsheetTheme

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguage.wrap(newBase))
    }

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
