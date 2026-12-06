package fi.jspit.stockcounter.csv

import fi.jspit.stockcounter.model.Quantity
import fi.jspit.stockcounter.model.item
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.time.ZoneOffset

class ReportExportTest {
    private val items = listOf(
        item(1, expected = 10, counted = 10, location = "B", name = "Beans", cost = 1890, barcodes = listOf("6414893400017")),
        item(2, expected = 10, counted = 7, location = "A", name = "Cups", cost = 420),
        item(3, expected = 2, location = "A", name = "Lids", cost = 310),
        item(4, expected = null, counted = 1, location = "A", name = "=cmd|' /C calc'!A0", sku = "-X"),
    ).map { it.copy(countedAt = if (it.counted != null) 1_765_000_000_000 else null) }

    private fun export(options: ExportOptions, list: List<fi.jspit.stockcounter.model.Item> = items): String {
        val out = ByteArrayOutputStream()
        ReportExport.write(list, options, out, ZoneOffset.UTC)
        val bytes = out.toByteArray()
        assertEquals(listOf(0xEF, 0xBB, 0xBF), bytes.take(3).map { it.toInt() and 0xFF })
        return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
    }

    @Test
    fun `Finnish report with semicolons, decimal commas and values`() {
        val lines = export(ExportOptions(CsvFormat.FINNISH)).split("\r\n")
        assertEquals("Tuotekoodi;Viivakoodi;Nimi;Sijainti;Yksikkö;Odotettu;Laskettu;Erotus;Tila;Yksikköhinta;Erotuksen arvo;Huomautus;Laskettu klo", lines[0])
        // Sorted by location and name; "=" sorts before letters.
        assertEquals("'-X;;'=cmd|' /C calc'!A0;A;;;1;1;Ei listalla;;;;2025-12-06 05:46", lines[1])
        assertEquals("SKU-2;;Cups;A;;10;7;-3;Vajaus;4,20;-12,60;;2025-12-06 05:46", lines[2])
        assertEquals("SKU-3;;Lids;A;;2;;;Ei laskettu;3,10;;;", lines[3])
        assertEquals("SKU-1;6414893400017;Beans;B;;10;10;0;OK;18,90;0,00;;2025-12-06 05:46", lines[4])
        assertEquals("", lines[5])
    }

    @Test
    fun `English report without cost columns when no product has a cost`() {
        val text = export(ExportOptions(CsvFormat.ENGLISH), listOf(item(1, expected = 1, counted = 2, name = "A, B")))
        val lines = text.split("\r\n")
        assertEquals("SKU,Barcode,Name,Location,Unit,Expected,Counted,Difference,Status,Note,Counted at", lines[0])
        assertEquals("SKU-1,,\"A, B\",,,1,2,1,Over,,", lines[1])
    }

    @Test
    fun `only differences, with products not counted as missing`() {
        val text = export(ExportOptions(CsvFormat.ENGLISH, onlyDiscrepancies = true, uncountedAsZero = true))
        val names = text.split("\r\n").drop(1).filter { it.isNotEmpty() }.map { it.split(",")[2] }
        assertEquals(listOf("'=cmd|' /C calc'!A0", "Cups", "Lids"), names)
        assertTrue(text.contains("SKU-3,,Lids,A,,2,0,-2,Short,3.10,-6.20,,"))
    }

    @Test
    fun `decimals are kept exactly`() {
        val text = export(ExportOptions(CsvFormat.FINNISH), listOf(item(1, expected = 2).copy(counted = Quantity(1_250), unit = "kg")))
        assertTrue(text.contains(";kg;2;1,25;-0,75;Vajaus;"))
    }

    @Test
    fun `the report can be read back by the import`() {
        val out = ByteArrayOutputStream()
        ReportExport.write(items, ExportOptions(CsvFormat.FINNISH), out)
        val parsed = ProductImport.parse(out.toByteArray())
        assertEquals(4, parsed.products.size)
        assertEquals(Quantity.of(10), parsed.products.first { it.name == "Cups" }.expected)
    }

    @Test
    fun `file names are safe`() {
        assertEquals("Year end _ main store 2026-12-06.csv", ReportExport.fileName("Year end / main store", LocalDate.of(2026, 12, 6)))
        assertEquals("inventory 2026-12-06.csv", ReportExport.fileName("  ", LocalDate.of(2026, 12, 6)))
    }
}
