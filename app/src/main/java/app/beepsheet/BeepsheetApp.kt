package app.beepsheet

import android.app.Application
import android.content.Context
import app.beepsheet.data.AppDatabase
import app.beepsheet.data.AppSettings
import app.beepsheet.data.SheetRepository
import app.beepsheet.export.Exporter

class BeepsheetApp : Application() {
    val database by lazy { AppDatabase.create(this) }
    val repository by lazy { SheetRepository(database) }
    val settings by lazy { AppSettings(this) }
    val exporter by lazy { Exporter(this, repository, settings) }
}

val Context.app: BeepsheetApp get() = applicationContext as BeepsheetApp
