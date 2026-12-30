package fi.jspit.stockcounter.csv

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/** One row of a CSV file with the line it starts on (1-based), for error messages. */
data class CsvRow(val line: Int, val cells: List<String>)

class CsvException(val reason: Reason, val line: Int = 0) : Exception(reason.name) {
    enum class Reason { TOO_LARGE, EMPTY, UNCLOSED_QUOTE, TOO_MANY_COLUMNS, CELL_TOO_LONG }
}

/** Reads CSV files as spreadsheets and other programs write them (RFC 4180 with common variations). */
object Csv {
    const val MAX_BYTES = 10 * 1024 * 1024
    const val MAX_COLUMNS = 200
    const val MAX_CELL_LENGTH = 10_000

    /**
     * Decodes the bytes of a file: UTF-8 or UTF-16 with a byte order mark, UTF-8 without one, and otherwise
     * Windows-1252, which older Excel versions use for "CSV" in Western Europe.
     */
    fun decode(bytes: ByteArray): String {
        if (bytes.size > MAX_BYTES) throw CsvException(CsvException.Reason.TOO_LARGE)
        return when {
            bytes.startsWith(0xEF, 0xBB, 0xBF) -> String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
            bytes.startsWith(0xFF, 0xFE) -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
            bytes.startsWith(0xFE, 0xFF) -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
            else -> try {
                Charsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString()
            } catch (_: CharacterCodingException) {
                String(bytes, Charset.forName("windows-1252"))
            }
        }
    }

    /** The delimiter of a file: the most common of semicolon, comma, tab and "|" in its first line, outside quotes. */
    fun detectDelimiter(text: String): Char {
        val counts = mutableMapOf(';' to 0, ',' to 0, '\t' to 0, '|' to 0)
        var quoted = false
        for (c in text) {
            if (c == '"') quoted = !quoted
            if (!quoted && (c == '\n' || c == '\r')) break
            if (!quoted && c in counts) counts[c] = counts.getValue(c) + 1
        }
        val best = counts.maxBy { it.value }
        return if (best.value == 0) ',' else best.key
    }

    /** Parses [text]. Empty lines are skipped. Line breaks inside quoted cells are kept as "\n". */
    fun parse(text: String, delimiter: Char = detectDelimiter(text)): List<CsvRow> {
        val rows = mutableListOf<CsvRow>()
        val cells = mutableListOf<String>()
        val cell = StringBuilder()
        var line = 1
        var rowStart = 1
        var quoted = false
        var cellWasQuoted = false
        var i = 0

        fun endCell() {
            if (cell.length > MAX_CELL_LENGTH) throw CsvException(CsvException.Reason.CELL_TOO_LONG, rowStart)
            cells += if (cellWasQuoted) cell.toString() else cell.toString().trim()
            cell.setLength(0)
            cellWasQuoted = false
            if (cells.size > MAX_COLUMNS) throw CsvException(CsvException.Reason.TOO_MANY_COLUMNS, rowStart)
        }

        fun endRow() {
            endCell()
            if (cells.any { it.isNotEmpty() }) rows += CsvRow(rowStart, cells.toList())
            cells.clear()
        }

        while (i < text.length) {
            val c = text[i]
            if (quoted) {
                when {
                    c == '"' && i + 1 < text.length && text[i + 1] == '"' -> {
                        cell.append('"')
                        i++
                    }
                    c == '"' -> quoted = false
                    c == '\r' -> {
                        cell.append('\n')
                        if (i + 1 < text.length && text[i + 1] == '\n') i++
                        line++
                    }
                    c == '\n' -> {
                        cell.append('\n')
                        line++
                    }
                    else -> cell.append(c)
                }
            } else {
                when (c) {
                    '"' -> if (cell.isBlank()) {
                        cell.setLength(0)
                        quoted = true
                        cellWasQuoted = true
                    } else {
                        cell.append(c)
                    }
                    delimiter -> endCell()
                    '\r', '\n' -> {
                        if (c == '\r' && i + 1 < text.length && text[i + 1] == '\n') i++
                        endRow()
                        line++
                        rowStart = line
                    }
                    else -> cell.append(c)
                }
            }
            i++
        }
        if (quoted) throw CsvException(CsvException.Reason.UNCLOSED_QUOTE, rowStart)
        if (cell.isNotEmpty() || cells.isNotEmpty()) endRow()
        return rows
    }

    private fun ByteArray.startsWith(vararg prefix: Int) =
        size >= prefix.size && prefix.indices.all { this[it] == prefix[it].toByte() }
}

/** Writes CSV with quotes where needed. */
class CsvWriter(private val delimiter: Char, private val out: Appendable) {
    fun row(cells: List<String>) {
        cells.forEachIndexed { index, cell ->
            if (index > 0) out.append(delimiter)
            out.append(quote(cell))
        }
        out.append("\r\n")
    }

    private fun quote(cell: String): String =
        if (cell.any { it == delimiter || it == '"' || it == '\n' || it == '\r' } || cell != cell.trim()) {
            "\"" + cell.replace("\"", "\"\"") + "\""
        } else {
            cell
        }

    companion object {
        /**
         * Protects a text cell against formula injection: spreadsheet programs run cells that start with
         * =, +, -, @, tab or carriage return as formulas, so such text gets an apostrophe in front.
         */
        fun safeText(text: String): String =
            if (text.isNotEmpty() && text[0] in "=+-@\t\r") "'$text" else text

        /**
         * The text as it was before [safeText], also when another program has written it. Only the apostrophe in front
         * of a character that starts a formula goes: names such as "'t Hof" keep theirs.
         */
        fun plainText(text: String): String =
            if (text.length > 1 && text[0] == '\'' && text[1] in "=+-@\t\r") text.substring(1) else text
    }
}
