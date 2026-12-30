package fi.jspit.stockcounter.tasks

import androidx.test.ext.junit.runners.AndroidJUnit4
import fi.jspit.stockcounter.model.Item
import fi.jspit.stockcounter.model.Quantity
import fi.jspit.stockcounter.model.differencesOf
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.Instant

/** Runs with Robolectric because the file is written with Android's own JSON classes. */
@RunWith(AndroidJUnit4::class)
class DiscrepancyTaskFileTest {
    private val exportId = "3f2a9c0d5b7e4816a1c4d8e2f6079b35"
    private val completedAt = Instant.parse("2026-12-30T14:05:00.987Z").toEpochMilli()

    private fun item(
        id: Long,
        sku: String = "",
        barcodes: List<String> = emptyList(),
        name: String = "",
        location: String = "",
        unit: String = "",
        expected: Quantity? = null,
        counted: Quantity? = null,
    ) = Item(
        id = id, sessionId = 1, sku = sku, barcodes = barcodes, name = name, location = location, unit = unit, expected = expected,
        counted = counted, unitCostCents = 1234, note = "private note", addedDuringCount = expected == null, countedAt = completedAt,
    )

    private val espresso = item(
        12, sku = "KAH-003", barcodes = listOf("2000123000039"), name = "Espressopavut 500 g", location = "Hylly A", unit = "kpl",
        expected = Quantity.of(20), counted = Quantity.of(18),
    )
    private val spice = item(41, barcodes = listOf("2000123000992", "2000123000993"), name = "Mausteseos irtomyynti", location = "Kylmiö", unit = "kg", counted = Quantity(2_250))

    private fun content(vararg items: Item, name: String = "Varasto, joulukuu 2026") = DiscrepancyTaskFile.content(name, completedAt, exportId, items.toList())

    private fun tasks(content: String) = JSONObject(content).getJSONArray("tasks").let { a -> (0 until a.length()).map(a::getJSONObject) }

    /** Business Checklists has the same example file, and its tests import it. */
    @Test
    fun `two chosen differences make exactly the example file`() {
        assertEquals(File("../samples/stock-counter-discrepancy-tasks.json").readText(), content(espresso, spice))
    }

    @Test
    fun `costs, notes and count times are left out, and a new export has the same ids`() {
        val first = content(espresso)
        assertFalse(first, listOf("1234", "12.34", "private", "note", "cost", "2000123000039").any { it in first })
        assertEquals(setOf("sourceId", "product", "expected", "counted", "difference"), tasks(first).single().keys().asSequence().toSet())
        val recounted = content(espresso.copy(counted = Quantity.of(17)), name = "Renamed")
        assertEquals(tasks(first).single().getString("sourceId"), tasks(recounted).single().getString("sourceId"))
        assertEquals("-3", tasks(recounted).single().getString("difference"))
    }

    @Test
    fun `a product that was not counted is written as such and is missing`() {
        val task = tasks(content(item(3, sku = "A", expected = Quantity(2_500)))).single()
        assertTrue(task.isNull("counted"))
        assertEquals("2.5", task.getString("expected"))
        assertEquals("-2.5", task.getString("difference"))
    }

    @Test
    fun `texts are one line and within the limits of the format`() {
        val text = content(item(1, sku = "S".repeat(150), name = "Shelf 1/2\n\t\"A\"\u0007" + "x".repeat(400), counted = Quantity.ONE), name = " Line 1\nLine 2 ")
        assertTrue(text, "Shelf 1/2" in text)
        assertEquals("Line 1 Line 2", JSONObject(text).getJSONObject("count").getString("name"))
        val product = tasks(text).single().getJSONObject("product")
        assertEquals(100, product.getString("sku").length)
        assertEquals(300, product.getString("name").length)
        assertTrue(product.getString("name").startsWith("Shelf 1/2 \"A\" x"))
    }

    @Test
    fun `a file has 1 to 200 tasks`() {
        assertThrows(IllegalArgumentException::class.java) { content() }
        val many = (1L..201L).map { espresso.copy(id = it) }
        assertEquals(200, tasks(content(*many.take(200).toTypedArray())).size)
        assertThrows(IllegalArgumentException::class.java) { content(*many.toTypedArray()) }
    }

    @Test
    fun `differences are those of the count, with products not counted only when asked`() {
        val same = item(5, sku = "same", expected = Quantity.ONE, counted = Quantity.ONE)
        val uncounted = item(6, sku = "uncounted", expected = Quantity.ONE)
        val all = listOf(spice, same, uncounted, espresso)
        assertEquals(listOf(espresso, spice), differencesOf(all))
        assertEquals(listOf(uncounted, espresso, spice), differencesOf(all, uncountedAsZero = true))
    }
}
