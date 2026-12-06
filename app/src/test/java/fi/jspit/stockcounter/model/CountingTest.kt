package fi.jspit.stockcounter.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

fun item(
    id: Long,
    expected: Long? = null,
    counted: Long? = null,
    location: String = "",
    cost: Long? = null,
    barcodes: List<String> = emptyList(),
    sku: String = "SKU-$id",
    name: String = "Product $id",
) = Item(
    id = id, sessionId = 1, sku = sku, barcodes = barcodes, name = name, location = location, unit = "",
    expected = expected?.let(Quantity::of), counted = counted?.let(Quantity::of), unitCostCents = cost, note = "",
    addedDuringCount = expected == null, countedAt = null,
)

class CountingTest {
    @Test
    fun `status compares counted with expected`() {
        assertEquals(ItemStatus.NOT_COUNTED, statusOf(Quantity.of(5), null))
        assertEquals(ItemStatus.NOT_COUNTED, statusOf(null, null))
        assertEquals(ItemStatus.MATCH, statusOf(Quantity.of(5), Quantity.of(5)))
        assertEquals(ItemStatus.MATCH, statusOf(Quantity.ZERO, Quantity.ZERO))
        assertEquals(ItemStatus.OVER, statusOf(Quantity.of(5), Quantity.of(6)))
        assertEquals(ItemStatus.SHORT, statusOf(Quantity.of(5), Quantity(4_500)))
        assertEquals(ItemStatus.UNEXPECTED, statusOf(null, Quantity.of(2)))
        assertEquals(ItemStatus.OVER, statusOf(Quantity.of(-2), Quantity.ZERO))
    }

    @Test
    fun `only over, short and unexpected are discrepancies`() {
        assertTrue(ItemStatus.OVER.isDiscrepancy)
        assertTrue(ItemStatus.SHORT.isDiscrepancy)
        assertTrue(ItemStatus.UNEXPECTED.isDiscrepancy)
        assertFalse(ItemStatus.MATCH.isDiscrepancy)
        assertFalse(ItemStatus.NOT_COUNTED.isDiscrepancy)
    }

    @Test
    fun `difference is counted minus expected`() {
        assertEquals(Quantity.of(-3), item(1, expected = 10, counted = 7).difference)
        assertEquals(Quantity.of(2), item(2, expected = null, counted = 2).difference)
        assertNull(item(3, expected = 10).difference)
    }

    @Test
    fun `adding never goes below zero or above the maximum`() {
        assertEquals(Quantity.ONE, Counting.add(null, Quantity.ONE))
        assertEquals(Quantity.ZERO, Counting.add(null, Quantity.of(-1)))
        assertEquals(Quantity.ZERO, Counting.add(Quantity(500), Quantity.of(-1)))
        assertEquals(Quantity.of(15), Counting.add(Quantity.of(10), Quantity.of(5)))
        assertEquals(Quantity.MAX, Counting.add(Quantity.MAX, Quantity.ONE))
    }

    @Test
    fun `values are rounded half up to cents`() {
        assertEquals(1890, Counting.valueCents(Quantity.of(1), 1890))
        assertEquals(945, Counting.valueCents(Quantity(500), 1890))
        assertEquals(1, Counting.valueCents(Quantity(5), 199)) // 0.005 * 1.99 = 0.00995 -> 0.01
        assertEquals(-5670, Counting.valueCents(Quantity.of(-3), 1890))
    }

    @Test
    fun `uncounted as zero turns not counted into missing`() {
        val notCounted = item(1, expected = 4)
        assertNull(Counting.effectiveCounted(notCounted, uncountedAsZero = false))
        assertEquals(Quantity.ZERO, Counting.effectiveCounted(notCounted, uncountedAsZero = true))
        // A product added during the count without a count stays not counted.
        assertNull(Counting.effectiveCounted(item(2), uncountedAsZero = true))
    }

    @Test
    fun `summary counts statuses, locations and values`() {
        val items = listOf(
            item(1, expected = 10, counted = 10, location = "A", cost = 100),
            item(2, expected = 10, counted = 7, location = "A", cost = 250),
            item(3, expected = 5, counted = 6, location = "B", cost = 1000),
            item(4, expected = 3, location = "B", cost = 50),
            item(5, expected = null, counted = 2, location = "B"),
        )
        val summary = Summary.of(items)
        assertEquals(5, summary.items)
        assertEquals(4, summary.counted)
        assertEquals(1, summary.notCounted)
        assertEquals(1, summary.matches)
        assertEquals(1, summary.short)
        assertEquals(1, summary.over)
        assertEquals(1, summary.unexpected)
        assertEquals(3, summary.discrepancies)
        assertEquals(80, summary.progressPercent)
        assertEquals(listOf("A", "B"), summary.locations.map { it.location })
        assertEquals(LocationSummary("B", items = 3, counted = 2, discrepancies = 2), summary.locations[1])
        val value = summary.value!!
        assertEquals(1000 + 2500 + 5000 + 150, value.expectedCents)
        assertEquals(1000 + 1750 + 6000, value.countedCents)
        assertEquals(1000, value.overCents)
        assertEquals(-750, value.shortCents)
        assertEquals(250, value.netDifferenceCents)
    }

    @Test
    fun `summary with uncounted as zero reports missing products as short`() {
        val items = listOf(item(1, expected = 3, cost = 200), item(2, expected = 1, counted = 1, cost = 200))
        val summary = Summary.of(items, uncountedAsZero = true)
        assertEquals(1, summary.short)
        assertEquals(0, summary.notCounted)
        assertEquals(100, summary.progressPercent)
        assertEquals(-600, summary.value!!.shortCents)
    }

    @Test
    fun `summary without costs has no value and an empty list has no progress`() {
        assertNull(Summary.of(listOf(item(1, expected = 1, counted = 1))).value)
        assertEquals(0, Summary.of(emptyList()).progressPercent)
    }
}
