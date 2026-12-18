package app.beepsheet.ui.common

import app.beepsheet.data.ColumnEntity
import app.beepsheet.data.ColumnType
import java.text.DateFormat
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Date
import java.util.TimeZone

object UiFormat {
    private val dateTime: DateFormat get() = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
    private val dateTimeSec: DateFormat get() = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM)
    private val dateOnly: DateFormat get() = DateFormat.getDateInstance(DateFormat.MEDIUM).apply { timeZone = TimeZone.getTimeZone("UTC") }

    fun dateTime(epochMillis: Long): String = dateTime.format(Date(epochMillis))
    /** A day in the user's time zone, e.g. for archive dates. */
    fun day(epochMillis: Long): String = DateFormat.getDateInstance(DateFormat.SHORT).format(Date(epochMillis))
    fun dateTimeSeconds(epochMillis: Long): String = dateTimeSec.format(Date(epochMillis))

    /** A stored "yyyy-MM-dd" date in the user's locale; anything unparsable is shown as is. */
    fun date(iso: String): String = parseDate(iso)?.let { dateOnly.format(Date(it.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())) } ?: iso

    fun parseDate(iso: String): LocalDate? = runCatching { LocalDate.parse(iso) }.getOrNull()

    /** Date picker millis (UTC midnight) to the stored form. */
    fun isoFromPicker(utcMillis: Long): String = java.time.Instant.ofEpochMilli(utcMillis).atZone(ZoneOffset.UTC).toLocalDate().toString()

    fun pickerMillis(iso: String): Long? = parseDate(iso)?.atStartOfDay()?.toInstant(ZoneOffset.UTC)?.toEpochMilli()
}

/** How a stored value reads in the table and what search matches against. */
class CellText(private val yes: String, private val no: String) {
    fun display(column: ColumnEntity, raw: String?): String {
        if (raw.isNullOrEmpty()) return ""
        return when (column.type) {
            ColumnType.DATETIME_AUTO -> raw.toLongOrNull()?.let { UiFormat.dateTime(it) } ?: raw
            ColumnType.DATE -> UiFormat.date(raw)
            ColumnType.BOOLEAN -> when (raw) {
                ColumnType.YES -> yes
                ColumnType.NO -> no
                else -> raw
            }
            else -> raw
        }
    }
}
