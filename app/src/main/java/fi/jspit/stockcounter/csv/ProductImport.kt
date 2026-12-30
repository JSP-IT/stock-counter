package fi.jspit.stockcounter.csv

import fi.jspit.stockcounter.model.Barcodes
import fi.jspit.stockcounter.model.Quantity
import java.text.Normalizer

/** A product read from a product list. */
data class ProductRow(
    val line: Int,
    val sku: String,
    val barcodes: List<String>,
    val name: String,
    val location: String,
    val unit: String,
    val expected: Quantity?,
    val unitCostCents: Long?,
)

/** A problem with one line of a product list. The line is skipped; the rest is imported. */
data class ImportProblem(val line: Int, val kind: Kind, val column: Column? = null) {
    enum class Kind { NO_NAME_OR_SKU, BAD_NUMBER, TOO_MANY_DECIMALS, NEGATIVE_COST, TOO_LONG, DUPLICATE }
}

enum class Column { SKU, BARCODE, NAME, LOCATION, UNIT, EXPECTED, COST }

data class ParsedProducts(val products: List<ProductRow>, val problems: List<ImportProblem>, val columns: Set<Column>)

class ImportException(val reason: Reason, val line: Int = 0) : Exception(reason.name) {
    enum class Reason { TOO_LARGE, EMPTY, UNCLOSED_QUOTE, NO_KNOWN_COLUMNS, NO_NAME_OR_SKU_COLUMN, TOO_MANY_ROWS, BAD_FILE }
}

/**
 * Reads a product list exported from a cash register, web shop, ERP or spreadsheet. The first row must have column
 * names; they are recognised in English and Finnish, in any order, and unknown columns are ignored.
 */
object ProductImport {
    const val MAX_ROWS = 50_000
    const val MAX_TEXT = 300

    private val aliases: Map<Column, List<String>> = mapOf(
        Column.SKU to listOf(
            "sku", "code", "product code", "item code", "item number", "item no", "article", "article number", "product id",
            "tuotekoodi", "koodi", "tuotenumero", "nimikekoodi", "artikkeli", "tuote id",
        ),
        Column.BARCODE to listOf("barcode", "barcodes", "ean", "ean13", "ean code", "gtin", "upc", "viivakoodi", "viivakoodit", "ean koodi"),
        Column.NAME to listOf(
            "name", "product", "product name", "item", "item name", "description", "title",
            "nimi", "tuote", "tuotenimi", "tuotteen nimi", "kuvaus", "nimike",
        ),
        Column.LOCATION to listOf("location", "bin", "shelf", "warehouse", "place", "storage", "sijainti", "hylly", "varasto", "paikka", "hyllypaikka", "varastopaikka"),
        Column.UNIT to listOf("unit", "uom", "unit of measure", "yksikko", "mittayksikko"),
        Column.EXPECTED to listOf(
            "expected", "quantity", "qty", "stock", "on hand", "in stock", "balance", "book quantity", "expected quantity",
            "saldo", "maara", "odotettu", "varastosaldo", "kirjanpitosaldo", "odotettu maara", "kirjasaldo",
        ),
        Column.COST to listOf("cost", "unit cost", "price", "unit price", "purchase price", "hinta", "yksikkohinta", "ostohinta", "hankintahinta"),
    )

    fun parse(bytes: ByteArray): ParsedProducts {
        val text = try {
            Csv.decode(bytes)
        } catch (e: CsvException) {
            throw ImportException(ImportException.Reason.TOO_LARGE)
        }
        val delimiter = Csv.detectDelimiter(text)
        val rows = try {
            Csv.parse(text, delimiter)
        } catch (e: CsvException) {
            throw when (e.reason) {
                CsvException.Reason.UNCLOSED_QUOTE -> ImportException(ImportException.Reason.UNCLOSED_QUOTE, e.line)
                else -> ImportException(ImportException.Reason.BAD_FILE, e.line)
            }
        }
        if (rows.isEmpty()) throw ImportException(ImportException.Reason.EMPTY)
        if (rows.size - 1 > MAX_ROWS) throw ImportException(ImportException.Reason.TOO_MANY_ROWS)

        val header = rows.first().cells.map(::normalizeHeader)
        val index = mutableMapOf<Column, Int>()
        for ((column, names) in aliases) {
            val position = header.indexOfFirst { it in names }
            if (position >= 0) index[column] = position
        }
        if (index.isEmpty()) throw ImportException(ImportException.Reason.NO_KNOWN_COLUMNS, rows.first().line)
        if (Column.NAME !in index && Column.SKU !in index) throw ImportException(ImportException.Reason.NO_NAME_OR_SKU_COLUMN, rows.first().line)

        // A semicolon-separated file comes from a program that uses decimal commas.
        val decimalComma = delimiter != ','
        val products = mutableListOf<ProductRow>()
        val problems = mutableListOf<ImportProblem>()
        val seen = mutableSetOf<Pair<String, String>>()
        rowLoop@ for (row in rows.drop(1)) {
            fun cell(column: Column): String = index[column]?.let { row.cells.getOrNull(it) }?.let { cleanText(CsvWriter.plainText(it)) }.orEmpty()
            for (column in listOf(Column.SKU, Column.NAME, Column.LOCATION, Column.UNIT)) {
                val limit = if (column == Column.UNIT) 20 else if (column == Column.NAME) MAX_TEXT else 100
                if (cell(column).length > limit) {
                    problems += ImportProblem(row.line, ImportProblem.Kind.TOO_LONG, column)
                    continue@rowLoop
                }
            }
            val barcodes = Barcodes.split(cell(Column.BARCODE))
            if (barcodes.any { it.length > Barcodes.MAX_LENGTH } || barcodes.size > 20) {
                problems += ImportProblem(row.line, ImportProblem.Kind.TOO_LONG, Column.BARCODE)
                continue
            }
            val sku = cell(Column.SKU)
            val name = cell(Column.NAME)
            if (sku.isEmpty() && name.isEmpty()) {
                problems += ImportProblem(row.line, ImportProblem.Kind.NO_NAME_OR_SKU)
                continue
            }
            val expected = when (val q = Quantity.parse(cell(Column.EXPECTED), decimalComma)) {
                is Quantity.ParseResult.Ok -> q.quantity
                Quantity.ParseResult.Empty -> null
                Quantity.ParseResult.TooManyDecimals -> {
                    problems += ImportProblem(row.line, ImportProblem.Kind.TOO_MANY_DECIMALS, Column.EXPECTED)
                    continue@rowLoop
                }
                else -> {
                    problems += ImportProblem(row.line, ImportProblem.Kind.BAD_NUMBER, Column.EXPECTED)
                    continue@rowLoop
                }
            }
            val cost = when (val c = parseMoney(cell(Column.COST), decimalComma)) {
                is MoneyResult.Ok -> c.cents
                MoneyResult.Empty -> null
                MoneyResult.Negative -> {
                    problems += ImportProblem(row.line, ImportProblem.Kind.NEGATIVE_COST, Column.COST)
                    continue@rowLoop
                }
                MoneyResult.Invalid -> {
                    problems += ImportProblem(row.line, ImportProblem.Kind.BAD_NUMBER, Column.COST)
                    continue@rowLoop
                }
            }
            val location = cell(Column.LOCATION)
            val key = (sku.ifEmpty { name }).lowercase() to location.lowercase()
            if (!seen.add(key)) {
                problems += ImportProblem(row.line, ImportProblem.Kind.DUPLICATE)
                continue
            }
            products += ProductRow(row.line, sku, barcodes, name, location, cell(Column.UNIT), expected, cost)
        }
        return ParsedProducts(products, problems, index.keys)
    }

    /** Lower case, accents removed, and punctuation such as "_", "-", "." and "#" turned into spaces. */
    fun normalizeHeader(text: String): String {
        val noAccents = Normalizer.normalize(text.trim().lowercase(), Normalizer.Form.NFD).filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }
        return noAccents.map { if (it.isLetterOrDigit()) it else ' ' }.joinToString("").split(' ').filter { it.isNotEmpty() }.joinToString(" ")
    }

    private fun cleanText(text: String) = text.filterNot { it.isISOControl() && it != '\n' }.replace('\n', ' ').trim()

    private sealed interface MoneyResult {
        data class Ok(val cents: Long) : MoneyResult
        data object Empty : MoneyResult
        data object Invalid : MoneyResult
        data object Negative : MoneyResult
    }

    /** A price such as "12,50", "12.5 €" or "€1,250.00", in cents (rounded half up to whole cents). */
    private fun parseMoney(text: String, decimalComma: Boolean): MoneyResult {
        val stripped = text.replace("€", "").replace("EUR", "", ignoreCase = true).replace("$", "").replace("£", "").trim()
        return when (val q = Quantity.parse(stripped, decimalComma)) {
            Quantity.ParseResult.Empty -> MoneyResult.Empty
            is Quantity.ParseResult.Ok -> when {
                q.quantity.isNegative -> MoneyResult.Negative
                else -> MoneyResult.Ok((q.quantity.milli + 5) / 10)
            }
            Quantity.ParseResult.TooManyDecimals -> {
                // Prices with more than three decimals are rare but valid; round them to cents.
                stripped.replace(',', '.').toBigDecimalOrNull()?.takeIf { it.signum() >= 0 && it < java.math.BigDecimal(1_000_000_000) }
                    ?.let { MoneyResult.Ok(it.movePointRight(2).setScale(0, java.math.RoundingMode.HALF_UP).toLong()) }
                    ?: MoneyResult.Invalid
            }
            else -> MoneyResult.Invalid
        }
    }
}
