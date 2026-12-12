package app.beepsheet.ui.common

import java.text.DateFormat
import java.util.Date

object UiFormat {
    private val dateTime: DateFormat get() = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
    private val dateTimeSec: DateFormat get() = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM)

    fun dateTime(epochMillis: Long): String = dateTime.format(Date(epochMillis))
    fun dateTimeSeconds(epochMillis: Long): String = dateTimeSec.format(Date(epochMillis))
}
