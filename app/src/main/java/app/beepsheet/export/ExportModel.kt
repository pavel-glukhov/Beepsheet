package app.beepsheet.export

import app.beepsheet.data.ColumnEntity
import app.beepsheet.data.ColumnType
import app.beepsheet.data.RowData
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** A typed cell value, independent of the output format. */
sealed interface ExportValue {
    data object Empty : ExportValue
    data class Text(val value: String) : ExportValue
    /** Plain decimal string with '.' as separator, e.g. "-12.5". */
    data class Number(val plain: String) : ExportValue
    data class DateTime(val epochMillis: Long) : ExportValue
    data class Date(val date: LocalDate) : ExportValue
}

enum class ExportFormat(val extension: String, val mime: String) {
    CSV("csv", "text/csv"),
    XLSX("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
}

/** Localized words for Yes/No columns in exported files. */
data class ExportLabels(val yes: String = "Yes", val no: String = "No")

object ExportModel {
    fun toValue(column: ColumnEntity, raw: String?, labels: ExportLabels = ExportLabels()): ExportValue {
        if (raw.isNullOrEmpty()) return ExportValue.Empty
        return when (column.type) {
            ColumnType.TEXT, ColumnType.LIST -> ExportValue.Text(raw)
            ColumnType.DATE ->
                runCatching { LocalDate.parse(raw) }.getOrNull()?.let { ExportValue.Date(it) } ?: ExportValue.Text(raw)
            ColumnType.BOOLEAN -> ExportValue.Text(
                when (raw) {
                    ColumnType.YES -> labels.yes
                    ColumnType.NO -> labels.no
                    else -> raw
                }
            )
            ColumnType.NUMBER ->
                if (raw.toBigDecimalOrNull() != null) ExportValue.Number(raw) else ExportValue.Text(raw)
            ColumnType.DATETIME_AUTO ->
                raw.toLongOrNull()?.let { ExportValue.DateTime(it) } ?: ExportValue.Text(raw)
        }
    }

    fun rows(columns: List<ColumnEntity>, rows: List<RowData>, labels: ExportLabels = ExportLabels()): Sequence<List<ExportValue>> =
        rows.asSequence().map { row -> columns.map { toValue(it, row.values[it.id], labels) } }

    private val fileStamp = DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmm", Locale.ROOT)

    /** <sheet>_<YYYY-MM-DD_hhmm>.<ext>, with characters illegal in file names replaced. */
    fun fileName(sheetName: String, format: ExportFormat, now: Instant, zone: ZoneId): String =
        "${safeName(sheetName)}_${fileStamp.format(now.atZone(zone))}.${format.extension}"

    /** The sheet name with characters illegal in file names replaced. */
    fun safeName(sheetName: String): String =
        sheetName.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").trim().take(80).ifEmpty { "sheet" }

    /**
     * Auto-export file name without a date, so each export overwrites the last one.
     * Sheets whose names collide get their id appended, except the oldest one.
     */
    fun autoFileName(sheetId: Long, sheetName: String, others: Map<Long, String>, format: ExportFormat): String {
        val safe = safeName(sheetName)
        val clash = others.any { (id, name) -> id < sheetId && safeName(name).equals(safe, ignoreCase = true) }
        return (if (clash) "${safe}_$sheetId" else safe) + "." + format.extension
    }
}
