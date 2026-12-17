package app.beepsheet.export

import java.io.OutputStream
import java.io.OutputStreamWriter
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * CSV in UTF-8 with BOM so that Excel shows Cyrillic correctly.
 * With ';' as delimiter numbers use a decimal comma (Russian/European Excel), with ',' a point.
 */
class CsvWriter(
    private val delimiter: Char = ';',
    /** Wrap code-like text as ="00123" so Excel keeps leading zeros and long digit strings. */
    private val protectCodes: Boolean = true,
    private val zone: ZoneId = ZoneId.systemDefault(),
) {
    private val dateFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.ROOT)
    private val decimalComma = delimiter == ';'

    fun write(out: OutputStream, header: List<String>, rows: Sequence<List<ExportValue>>) {
        val w = OutputStreamWriter(out, Charsets.UTF_8).buffered(64 * 1024)
        w.write(0xFEFF) // BOM
        w.write(header.joinToString(delimiter.toString()) { quote(it) })
        w.write("\r\n")
        for (row in rows) {
            row.forEachIndexed { i, v ->
                if (i > 0) w.write(delimiter.code)
                w.write(format(v))
            }
            w.write("\r\n")
        }
        w.flush()
    }

    internal fun format(v: ExportValue): String = when (v) {
        ExportValue.Empty -> ""
        is ExportValue.Number -> if (decimalComma) v.plain.replace('.', ',') else v.plain
        is ExportValue.DateTime -> dateFormat.format(Instant.ofEpochMilli(v.epochMillis).atZone(zone))
        is ExportValue.Date -> v.date.toString()
        is ExportValue.Text ->
            if (protectCodes && looksConvertible(v.value)) quote("=\"" + v.value + "\"") else quote(v.value)
    }

    private fun quote(s: String): String {
        val needs = s.any { it == delimiter || it == '"' || it == '\n' || it == '\r' } ||
            s.startsWith(' ') || s.endsWith(' ')
        return if (needs) "\"" + s.replace("\"", "\"\"") + "\"" else s
    }

    companion object {
        private val digits = Regex("^[0-9]+$")
        private val numberOrDateLike = Regex("^[+-]?[0-9]+([.,/:-][0-9]+)+$")
        private val exponent = Regex("^[0-9]+[eE][+-]?[0-9]+$")

        /** Text that Excel would silently turn into a number or date on opening. */
        fun looksConvertible(s: String): Boolean =
            (digits.matches(s) && ((s.length > 1 && s[0] == '0') || s.length > 11)) ||
                numberOrDateLike.matches(s) || exponent.matches(s)
    }
}
