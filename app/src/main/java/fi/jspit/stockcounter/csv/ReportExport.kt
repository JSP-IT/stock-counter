package fi.jspit.stockcounter.csv

import fi.jspit.stockcounter.model.Counting
import fi.jspit.stockcounter.model.Item
import fi.jspit.stockcounter.model.ItemStatus
import fi.jspit.stockcounter.model.statusOf
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** The two CSV dialects: Finnish spreadsheets use semicolons and decimal commas, English ones commas and points. */
enum class CsvFormat(val delimiter: Char, val decimalSeparator: Char) {
    FINNISH(';', ','),
    ENGLISH(',', '.'),
}

data class ExportOptions(
    val format: CsvFormat,
    /** Only products whose count differs from the list (over, short, not in the list). */
    val onlyDiscrepancies: Boolean = false,
    /** Products that were not counted are reported as counted zero, that is as missing. */
    val uncountedAsZero: Boolean = false,
)

/**
 * Writes the inventory report: one row per product and location with the expected and counted quantity, the
 * difference and its status. The file is UTF-8 with a byte order mark so that Excel shows the letters correctly.
 * Nothing is sent anywhere; the file goes where the user chooses.
 */
object ReportExport {
    private val headers = mapOf(
        CsvFormat.ENGLISH to listOf("SKU", "Barcode", "Name", "Location", "Unit", "Expected", "Counted", "Difference", "Status", "Unit cost", "Difference value", "Note", "Counted at"),
        CsvFormat.FINNISH to listOf("Tuotekoodi", "Viivakoodi", "Nimi", "Sijainti", "Yksikkö", "Odotettu", "Laskettu", "Erotus", "Tila", "Yksikköhinta", "Erotuksen arvo", "Huomautus", "Laskettu klo"),
    )

    private val statusTexts = mapOf(
        CsvFormat.ENGLISH to mapOf(
            ItemStatus.NOT_COUNTED to "Not counted", ItemStatus.MATCH to "OK", ItemStatus.OVER to "Over",
            ItemStatus.SHORT to "Short", ItemStatus.UNEXPECTED to "Not in list",
        ),
        CsvFormat.FINNISH to mapOf(
            ItemStatus.NOT_COUNTED to "Ei laskettu", ItemStatus.MATCH to "OK", ItemStatus.OVER to "Ylijäämä",
            ItemStatus.SHORT to "Vajaus", ItemStatus.UNEXPECTED to "Ei listalla",
        ),
    )

    fun statusText(status: ItemStatus, format: CsvFormat): String = statusTexts.getValue(format).getValue(status)

    /** The rows of the report, in location and name order, after the options are applied. */
    fun rowsFor(items: List<Item>, options: ExportOptions): List<Item> = items
        .filter { !options.onlyDiscrepancies || statusOf(it.expected, Counting.effectiveCounted(it, options.uncountedAsZero)).isDiscrepancy }
        .sortedWith(compareBy({ it.location.lowercase() }, { it.title.lowercase() }, { it.id }))

    fun write(items: List<Item>, options: ExportOptions, out: OutputStream, zone: ZoneId = ZoneId.systemDefault()) {
        val writer = OutputStreamWriter(out, Charsets.UTF_8)
        writer.write("\uFEFF")
        val csv = CsvWriter(options.format.delimiter, writer)
        val withCost = items.any { it.unitCostCents != null }
        val columns = headers.getValue(options.format).let { if (withCost) it else it.filterIndexed { i, _ -> i != 9 && i != 10 } }
        csv.row(columns)
        val sep = options.format.decimalSeparator
        val time = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(zone)
        for (item in rowsFor(items, options)) {
            val counted = Counting.effectiveCounted(item, options.uncountedAsZero)
            val status = statusOf(item.expected, counted)
            val difference = counted?.let { it - (item.expected ?: fi.jspit.stockcounter.model.Quantity.ZERO) }
            val cells = mutableListOf(
                CsvWriter.safeText(item.sku),
                CsvWriter.safeText(item.barcodes.joinToString(" ")),
                CsvWriter.safeText(item.name),
                CsvWriter.safeText(item.location),
                CsvWriter.safeText(item.unit),
                item.expected?.format(sep).orEmpty(),
                counted?.format(sep).orEmpty(),
                difference?.format(sep).orEmpty(),
                statusText(status, options.format),
            )
            if (withCost) {
                cells += item.unitCostCents?.let { money(it, sep) }.orEmpty()
                cells += if (difference != null && item.unitCostCents != null) money(Counting.valueCents(difference, item.unitCostCents), sep) else ""
            }
            cells += CsvWriter.safeText(item.note)
            cells += item.countedAt?.let { time.format(Instant.ofEpochMilli(it)) }.orEmpty()
            csv.row(cells)
        }
        writer.flush()
    }

    private fun money(cents: Long, sep: Char) = BigDecimal.valueOf(cents, 2).toPlainString().replace('.', sep)

    /** A file name for an export: "Year-end count 2026 2026-12-06.csv" without characters file systems refuse. */
    fun fileName(sessionName: String, date: java.time.LocalDate, extension: String = "csv"): String {
        val safe = sessionName.map { if (it in "\\/:*?\"<>|" || it.isISOControl()) '_' else it }.joinToString("").trim().take(60)
        return "${safe.ifEmpty { "inventory" }} $date.$extension"
    }
}
