package fi.jspit.stockcounter.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BarcodesTest {
    @Test
    fun `a cell may hold several codes`() {
        assertEquals(listOf("6414893400017", "06414893400024"), Barcodes.split(" 6414893400017 | 06414893400024 "))
        assertEquals(listOf("A1", "B2"), Barcodes.split("A1, B2 A1"))
        assertEquals(emptyList<String>(), Barcodes.split(" "))
    }

    @Test
    fun `UPC-A, EAN-13 and GTIN-14 forms of the same number match`() {
        val variants = Barcodes.variants("036000291452")
        assertTrue("0036000291452" in variants)
        assertTrue("00036000291452" in variants)
        assertTrue("036000291452" in Barcodes.variants("0036000291452"))
    }

    @Test
    fun `the GTIN is taken from GS1 element strings`() {
        assertTrue("6414893400017" in Barcodes.variants("(01)06414893400017(17)271231(10)ABC"))
        assertTrue("6414893400017" in Barcodes.variants("010641489340001717271231"))
        assertTrue("6414893400017" in Barcodes.variants("]C1010641489340001710ABC"))
    }

    @Test
    fun `other codes match only themselves`() {
        assertEquals(setOf("ABC-123"), Barcodes.variants("ABC-123"))
        assertEquals(setOf("12345"), Barcodes.variants("12345"))
        assertEquals(emptySet<String>(), Barcodes.variants("  "))
    }

    @Test
    fun `the index finds products by barcode variant or SKU`() {
        val items = listOf(
            item(1, expected = 1, barcodes = listOf("0036000291452"), sku = "CAN-1", location = "A"),
            item(2, expected = 1, barcodes = listOf("036000291452"), sku = "CAN-1", location = "B"),
            item(3, expected = 1, barcodes = listOf("6414893400017", "16414893400014"), sku = "MILK"),
        )
        val index = BarcodeIndex(items)
        assertEquals(listOf(1L, 2L), index.find("036000291452").map { it.id })
        assertEquals(listOf(3L), index.find("(01)06414893400017").map { it.id })
        assertEquals(listOf(3L), index.find("16414893400014").map { it.id })
        assertEquals(listOf(3L), index.find("milk").map { it.id })
        assertTrue(index.find("999").isEmpty())
    }

    @Test
    fun `a code held in view counts once`() {
        val debouncer = ScanDebouncer(gapMillis = 1000)
        assertTrue(debouncer.accept("A", 0))
        assertFalse(debouncer.accept("A", 100))
        assertFalse(debouncer.accept("A", 1000)) // still seen 900 ms after the previous frame
        assertTrue(debouncer.accept("B", 1100))
        assertTrue(debouncer.accept("A", 1200)) // another code was scanned in between
        assertTrue(debouncer.accept("A", 2300)) // out of sight for more than the gap
        debouncer.reset()
        assertTrue(debouncer.accept("A", 2301))
    }
}
