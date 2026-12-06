package fi.jspit.stockcounter.csv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class CsvTest {
    @Test
    fun `quoted cells keep delimiters, quotes and line breaks`() {
        val rows = Csv.parse("a;\"b;c\";\"say \"\"hi\"\"\"\r\n\"two\nlines\";x;\r\n", ';')
        assertEquals(listOf(CsvRow(1, listOf("a", "b;c", "say \"hi\"")), CsvRow(2, listOf("two\nlines", "x", ""))), rows)
    }

    @Test
    fun `empty lines are skipped and line numbers stay right`() {
        val rows = Csv.parse("h1,h2\n\n1,2\r\n;\n\n3,4", ',')
        assertEquals(listOf(1, 3, 4, 6), rows.map { it.line })
        assertEquals(listOf(";"), rows[2].cells)
    }

    @Test
    fun `unquoted cells are trimmed and quoted cells are not`() {
        assertEquals(listOf(" x ", "y"), Csv.parse("\" x \", y ", ',').single().cells)
    }

    @Test
    fun `the delimiter is detected from the first line`() {
        assertEquals(';', Csv.detectDelimiter("SKU;Name;Qty\n1,5;x;y"))
        assertEquals(',', Csv.detectDelimiter("SKU,Name,Qty"))
        assertEquals('\t', Csv.detectDelimiter("SKU\tName\tQty"))
        assertEquals(',', Csv.detectDelimiter("\"a;b;c\",d"))
        assertEquals(',', Csv.detectDelimiter("single"))
    }

    @Test
    fun `an unclosed quote is an error with its line`() {
        val e = assertThrows(CsvException::class.java) { Csv.parse("a,b\n\"open,c\nd", ',') }
        assertEquals(CsvException.Reason.UNCLOSED_QUOTE, e.reason)
        assertEquals(2, e.line)
    }

    @Test
    fun `byte order marks, UTF-16 and Windows-1252 are decoded`() {
        val text = "Yksikkö;Määrä"
        assertEquals(text, Csv.decode(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + text.toByteArray(Charsets.UTF_8)))
        assertEquals(text, Csv.decode(text.toByteArray(Charsets.UTF_8)))
        assertEquals(text, Csv.decode(byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + text.toByteArray(Charsets.UTF_16LE)))
        assertEquals(text, Csv.decode(text.toByteArray(charset("windows-1252"))))
    }

    @Test
    fun `too large files and too many columns are refused`() {
        assertThrows(CsvException::class.java) { Csv.decode(ByteArray(Csv.MAX_BYTES + 1)) }
        val wide = (0..Csv.MAX_COLUMNS).joinToString(",") { "c$it" }
        assertEquals(CsvException.Reason.TOO_MANY_COLUMNS, assertThrows(CsvException::class.java) { Csv.parse(wide, ',') }.reason)
    }

    @Test
    fun `the writer quotes when needed and protects formulas`() {
        val out = StringBuilder()
        CsvWriter(';', out).row(listOf("plain", "a;b", "quote \"x\"", " padded", "line\nbreak"))
        assertEquals("plain;\"a;b\";\"quote \"\"x\"\"\";\" padded\";\"line\nbreak\"\r\n", out.toString())
        assertEquals("'=HYPERLINK(\"x\")", CsvWriter.safeText("=HYPERLINK(\"x\")"))
        assertEquals("'+1", CsvWriter.safeText("+1"))
        assertEquals("'-2", CsvWriter.safeText("-2"))
        assertEquals("'@SUM", CsvWriter.safeText("@SUM"))
        assertEquals("Coffee", CsvWriter.safeText("Coffee"))
    }
}
