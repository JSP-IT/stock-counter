package fi.jspit.stockcounter.csv

import fi.jspit.stockcounter.model.Quantity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.File

class ProductImportTest {
    private fun parse(text: String) = ProductImport.parse(text.toByteArray(Charsets.UTF_8))

    @Test
    fun `Finnish headers, semicolons and decimal commas`() {
        val result = parse("Tuotekoodi;Viivakoodi;Nimi;Sijainti;Yksikkö;Saldo;Yksikköhinta\nK-1;6414893400017;Kahvi;Hylly A;kg;1 250,5;18,90 €\n")
        val p = result.products.single()
        assertEquals(ProductRow(2, "K-1", listOf("6414893400017"), "Kahvi", "Hylly A", "kg", Quantity(1_250_500), 1890), p)
        assertEquals(Column.entries.toSet(), result.columns)
    }

    @Test
    fun `English headers in another order, with commas and decimal points`() {
        val result = parse("Name,Qty,Item number,EAN,Bin,Price\n\"Cups, paper\",\"1,250\",C-1,123|456,B-2,$4.5\n")
        val p = result.products.single()
        assertEquals("Cups, paper", p.name)
        assertEquals(Quantity.of(1250), p.expected)
        assertEquals("C-1", p.sku)
        assertEquals(listOf("123", "456"), p.barcodes)
        assertEquals("B-2", p.location)
        assertEquals(450L, p.unitCostCents)
    }

    @Test
    fun `headers are matched without case, accents or punctuation`() {
        assertEquals("sku", ProductImport.normalizeHeader(" SKU "))
        assertEquals("yksikko", ProductImport.normalizeHeader("Yksikkö"))
        assertEquals("unit cost", ProductImport.normalizeHeader("Unit_Cost (€)").removeSuffix(" "))
        assertEquals("item no", ProductImport.normalizeHeader("Item No."))
        val result = parse("Item No.;Description;Book quantity\n1;A;2\n")
        assertEquals(Quantity.of(2), result.products.single().expected)
    }

    @Test
    fun `the apostrophe that protects from formulas is not a part of the text`() {
        val result = parse("SKU;Name;Location;Quantity\n'-K1;'+Adapter;'@A;'-2\nK2;'t Hof;';3\nK3;''=x;B;1\n")
        val (first, second, third) = result.products
        assertEquals(listOf("-K1", "+Adapter", "@A"), listOf(first.sku, first.name, first.location))
        assertEquals(Quantity.of(-2), first.expected)
        assertEquals(listOf("'t Hof", "'"), listOf(second.name, second.location))
        assertEquals("''=x", third.name)
    }

    @Test
    fun `optional columns may be missing and empty quantities are allowed`() {
        val result = parse("Name\nA\nB\n")
        assertEquals(listOf("A", "B"), result.products.map { it.name })
        assertNull(result.products.first().expected)
        assertNull(result.products.first().unitCostCents)
        assertEquals(setOf(Column.NAME), result.columns)
    }

    @Test
    fun `bad lines are skipped with their line numbers`() {
        val result = parse(
            """
            SKU,Name,Expected,Cost,Location
            A,Apple,5,1.00,X
            ,,5,,
            B,Banana,five,,
            C,Cherry,0.0001,,
            D,Date,1,-2,
            A,Apple again,3,,X
            A,Apple elsewhere,3,,Y
            E,${"x".repeat(301)},1,,
            """.trimIndent(),
        )
        assertEquals(listOf("A", "A"), result.products.map { it.sku })
        assertEquals(listOf("X", "Y"), result.products.map { it.location })
        assertEquals(
            listOf(
                ImportProblem(3, ImportProblem.Kind.NO_NAME_OR_SKU),
                ImportProblem(4, ImportProblem.Kind.BAD_NUMBER, Column.EXPECTED),
                ImportProblem(5, ImportProblem.Kind.TOO_MANY_DECIMALS, Column.EXPECTED),
                ImportProblem(6, ImportProblem.Kind.NEGATIVE_COST, Column.COST),
                ImportProblem(7, ImportProblem.Kind.DUPLICATE),
                ImportProblem(9, ImportProblem.Kind.TOO_LONG, Column.NAME),
            ),
            result.problems,
        )
    }

    @Test
    fun `files the import cannot use are refused with a reason`() {
        fun reason(text: String) = assertThrows(ImportException::class.java) { parse(text) }.reason
        assertEquals(ImportException.Reason.EMPTY, reason("\n\n"))
        assertEquals(ImportException.Reason.NO_KNOWN_COLUMNS, reason("foo,bar\n1,2"))
        assertEquals(ImportException.Reason.NO_NAME_OR_SKU_COLUMN, reason("Barcode,Qty\n1,2"))
        assertEquals(ImportException.Reason.UNCLOSED_QUOTE, reason("Name\n\"open"))
        val many = "Name\n" + (1..ProductImport.MAX_ROWS + 1).joinToString("\n") { "P$it" }
        assertEquals(ImportException.Reason.TOO_MANY_ROWS, reason(many))
    }

    @Test
    fun `the sample files import without problems`() {
        val samples = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, "samples") }.first { it.isDirectory }
        val fi = ProductImport.parse(File(samples, "products-fi.csv").readBytes())
        assertEquals(22, fi.products.size)
        assertEquals(emptyList<ImportProblem>(), fi.problems)
        assertEquals(Quantity(2_500), fi.products.single { it.sku == "LEI-003" }.expected)
        assertEquals(2, fi.products.single { it.sku == "MAI-001" }.barcodes.size)
        val en = ProductImport.parse(File(samples, "products-en.csv").readBytes())
        assertEquals(22, en.products.size)
        assertEquals(emptyList<ImportProblem>(), en.problems)
        assertEquals(1890L, en.products.first().unitCostCents)
        // The English list is the Finnish one translated: same rows, codes, quantities and prices.
        assertEquals(fi.products.map { it.sku to it.barcodes }, en.products.map { it.sku to it.barcodes })
        assertEquals(fi.products.map { it.expected to it.unitCostCents }, en.products.map { it.expected to it.unitCostCents })
        val warehouse = ProductImport.parse(File(samples, "warehouse-fi-format.csv").readBytes())
        assertEquals(6, warehouse.products.size)
        assertEquals(setOf(Column.SKU, Column.BARCODE, Column.NAME, Column.LOCATION, Column.EXPECTED), warehouse.columns)
    }
}
