package fi.jspit.stockcounter.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import fi.jspit.stockcounter.csv.ProductImport
import fi.jspit.stockcounter.model.ItemStatus
import fi.jspit.stockcounter.model.Quantity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RepositoryTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val name = "repository-test.db"
    private var now = 1_000L
    private lateinit var db: InventoryDatabase
    private lateinit var repository: InventoryRepository

    private fun open() {
        db = InventoryDatabase.open(context, name)
        repository = InventoryRepository(db) { now }
    }

    @Before
    fun setUp() {
        context.deleteDatabase(name)
        open()
    }

    @After
    fun tearDown() {
        db.close()
        context.deleteDatabase(name)
    }

    private val list = """
        SKU;Barcode;Name;Location;Expected;Cost
        A;111;Apple;Shelf 1;10;1,00
        B;222;Banana;Shelf 1;5;
        C;333;Cherry;Shelf 2;2,5;
    """.trimIndent().toByteArray()

    @Test
    fun `counts survive closing and reopening the database`() = runBlocking {
        val id = repository.createSession("Year-end")
        repository.importProducts(id, ProductImport.parse(list))
        val apple = repository.itemsNow(id).first { it.sku == "A" }
        now = 2_000
        repository.setCounted(apple.id, Quantity.of(9))
        repository.setNote(apple.id, "  one bruised  ")
        repository.addItem(id, NewItem("", listOf("999"), "Pear", "Shelf 2", "", null, Quantity.of(3)))

        db.close()
        open()

        val items = repository.itemsNow(id)
        assertEquals(4, items.size)
        val reopened = items.first { it.sku == "A" }
        assertEquals(Quantity.of(9), reopened.counted)
        assertEquals(ItemStatus.SHORT, reopened.status)
        assertEquals("one bruised", reopened.note)
        assertEquals(2_000L, reopened.countedAt)
        assertEquals(100L, reopened.unitCostCents)
        val pear = items.first { it.name == "Pear" }
        assertTrue(pear.addedDuringCount)
        assertEquals(ItemStatus.UNEXPECTED, pear.status)
        assertEquals(listOf("999"), pear.barcodes)
        assertEquals(Quantity(2_500), items.first { it.sku == "C" }.expected)
        assertEquals(2_000L, repository.sessionNow(id)!!.updatedAt)
    }

    @Test
    fun `quick additions from several places all count`() = runBlocking {
        val id = repository.createSession("Busy")
        repository.importProducts(id, ProductImport.parse(list))
        val banana = repository.itemsNow(id).first { it.sku == "B" }
        (1..40).map { async(Dispatchers.Default) { repository.addToCount(banana.id, Quantity.ONE) } }.awaitAll()
        assertEquals(Quantity.of(40), repository.itemsNow(id).first { it.sku == "B" }.counted)

        assertEquals(CountChange(Quantity.of(40), Quantity.of(39)), repository.addToCount(banana.id, Quantity.of(-1)))
        assertEquals(CountChange(Quantity.of(39), null), repository.setCounted(banana.id, null))
        assertNull(repository.addToCount(Long.MAX_VALUE, Quantity.ONE))
    }

    @Test
    fun `importing again updates the list but keeps counts and notes`() = runBlocking {
        val id = repository.createSession("Spring")
        repository.importProducts(id, ProductImport.parse(list))
        val banana = repository.itemsNow(id).first { it.sku == "B" }
        repository.setCounted(banana.id, Quantity.of(4))
        repository.setNote(banana.id, "checked twice")

        val corrected = "SKU;Name;Location;Expected\nB;Banana (organic);Shelf 1;4\nD;Date;Shelf 3;1\n".toByteArray()
        val result = repository.importProducts(id, ProductImport.parse(corrected))
        assertEquals(1, result.added)
        assertEquals(1, result.updated)

        val items = repository.itemsNow(id)
        assertEquals(4, items.size)
        val updated = items.first { it.sku == "B" }
        assertEquals("Banana (organic)", updated.name)
        assertEquals(Quantity.of(4), updated.expected)
        assertEquals(Quantity.of(4), updated.counted)
        assertEquals(ItemStatus.MATCH, updated.status)
        assertEquals("checked twice", updated.note)
        // The new list had no barcode column, so the barcode is kept.
        assertEquals(listOf("222"), updated.barcodes)
    }

    @Test
    fun `the session list shows progress, open counts first`() = runBlocking {
        val first = repository.createSession("First")
        repository.importProducts(first, ProductImport.parse(list))
        val items = repository.itemsNow(first)
        repository.setCounted(items[0].id, Quantity.of(10))
        repository.setCounted(items[1].id, Quantity.of(6))
        now = 5_000
        repository.setComplete(first, true)
        now = 6_000
        val second = repository.createSession("Second")

        val sessions = repository.sessions.first()
        assertEquals(listOf(second, first), sessions.map { it.id })
        val progress = sessions[1]
        assertEquals(3, progress.items)
        assertEquals(2, progress.counted)
        assertEquals(1, progress.discrepancies)
        assertEquals(5_000L, progress.completedAt)
        assertEquals(0, sessions[0].items)

        repository.setComplete(first, false)
        assertNull(repository.sessionNow(first)!!.completedAt)
    }

    @Test
    fun `a count gets its export id once, and every count its own`() = runBlocking {
        val first = repository.createSession("First")
        val second = repository.createSession("Second")
        assertNull(repository.sessionNow(first)!!.exportId)
        repository.ensureExportId(first)
        val id = repository.sessionNow(first)!!.exportId!!
        assertTrue(id, Regex("[0-9a-f]{32}").matches(id))
        now = 9_000
        repository.ensureExportId(first)
        repository.renameSession(first, "Renamed", "")
        repository.setComplete(first, true)
        assertEquals(id, repository.sessionNow(first)!!.exportId)
        assertNull(repository.sessionNow(second)!!.exportId)
        repository.ensureExportId(second)
        assertNotEquals(id, repository.sessionNow(second)!!.exportId)
    }

    @Test
    fun `clearing a count and deleting`() = runBlocking {
        val id = repository.createSession("Temp")
        repository.importProducts(id, ProductImport.parse(list))
        val apple = repository.itemsNow(id).first()
        repository.setCounted(apple.id, Quantity.of(1))
        repository.setCounted(apple.id, null)
        val cleared = repository.itemsNow(id).first()
        assertNull(cleared.counted)
        assertNull(cleared.countedAt)

        repository.deleteItem(apple.id)
        assertEquals(2, repository.itemsNow(id).size)
        repository.deleteSession(id)
        assertNull(repository.sessionNow(id))
        assertTrue(repository.itemsNow(id).isEmpty())
        assertNotNull(repository.sessions.first())
    }
}
