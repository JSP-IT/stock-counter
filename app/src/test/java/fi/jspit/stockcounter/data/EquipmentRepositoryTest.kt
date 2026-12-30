package fi.jspit.stockcounter.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import fi.jspit.stockcounter.model.Quantity
import fi.jspit.stockcounter.model.Session
import fi.jspit.stockcounter.suite.RemoteItem
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class EquipmentRepositoryTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private var now = 1_797_156_000_000L // 2026-12-13T10:00:00Z
    private lateinit var db: InventoryDatabase
    private lateinit var repository: EquipmentRepository

    private val light = "6f1c5d2a-0b7e-4c1f-9a51-3d2e8b7c4a10"
    private val stand = "0d3a8f61-2c4b-4e7a-8f90-1b2c3d4e5f60"
    private val box = "9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d"
    private val camera = "1b2c3d4e-5f60-4718-8293-a4b5c6d7e8f9"
    private val base = "https://equipment.example.com"

    private fun item(id: String, tag: String, onLoan: Boolean = false) =
        RemoteItem(id, tag, "Item $tag", "Storage room", onLoan, missing = false, codes = listOf("$base/equipment/$id", tag))

    private val items = listOf(item(light, "DEMO-TL-01"), item(stand, "DEMO-ST-01"), item(box, "DEMO-BX-01"), item(camera, "DEMO-CA-01", onLoan = true))

    @Before
    fun setUp() {
        db = InventoryDatabase.open(context, null)
        repository = EquipmentRepository(db) { now }
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun `scanning finds items by their QR label or asset tag and keeps unknown codes`() = runBlocking {
        repository.start(base, "Storage room", items)
        assertEquals(EquipmentScan.Found("$base/equipment/$light", light, alreadyFound = false), repository.scan("$base/equipment/$light"))
        assertEquals(EquipmentScan.Found("demo-st-01", stand, alreadyFound = false), repository.scan("demo-st-01"))
        assertEquals(EquipmentScan.Found("DEMO-TL-01", light, alreadyFound = true), repository.scan("DEMO-TL-01"))
        assertEquals(EquipmentScan.Unknown("OLD-77"), repository.scan("OLD-77"))
        repository.scan("OLD-77")

        val count = repository.current.first()!!
        assertEquals(2, count.found)
        assertEquals(1, count.onLoan)
        assertEquals(1, count.missing)
        assertEquals(listOf("OLD-77"), count.unknown)
        assertEquals("Storage room", count.location)
        assertTrue(count.editable)
    }

    @Test
    fun `an item found on loan counts as found, and a mark can be changed by hand`() = runBlocking {
        repository.start(base, "", items)
        repository.scan("DEMO-CA-01")
        repository.setFound(box, true)
        repository.setFound(box, false)
        val count = repository.currentNow()!!
        assertEquals(EquipmentResult.FOUND, count.items.first { it.id == camera }.result)
        assertEquals(EquipmentResult.MISSING, count.items.first { it.id == box }.result)
    }

    @Test
    fun `sending fixes the count so that every retry sends the same request`() = runBlocking {
        repository.start(base, "Storage room", items)
        repository.scan("DEMO-TL-01")
        repository.scan("OLD-77")
        val (first, key) = repository.prepareSend()!!
        assertEquals(listOf(light), first.found)
        assertEquals(listOf(camera), first.onLoan)
        assertEquals(listOf(box, stand).sorted(), first.missing.sorted())
        assertEquals(listOf("OLD-77"), first.unknown)
        assertEquals("2026-12-13T10:00:00Z", first.countedAt)

        // Later scans do not change it.
        now += 60_000
        assertEquals(EquipmentScan.Fixed("DEMO-ST-01"), repository.scan("DEMO-ST-01"))
        repository.setFound(box, true)
        val (second, sameKey) = repository.prepareSend()!!
        assertEquals(first, second)
        assertEquals(key, sameKey)
        assertFalse(repository.currentNow()!!.editable)

        repository.markSent("c-1", "$base/inventory/c-1")
        val sent = repository.currentNow()!!
        assertTrue(sent.sent)
        assertEquals("$base/inventory/c-1", sent.sentUrl)
    }

    @Test
    fun `a new list replaces the previous count`() = runBlocking {
        repository.start(base, "", items)
        repository.scan("DEMO-TL-01")
        repository.start(base, "Studio", items.take(1))
        val count = repository.currentNow()!!
        assertEquals(1, count.items.size)
        assertEquals(0, count.found)
        repository.discard()
        assertNull(repository.currentNow())
    }
}

/** The database moves from version 1 (counts from CSV files only) to version 2 without losing counts. */
@RunWith(AndroidJUnit4::class)
class DatabaseMigrationTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val name = "migration-test.db"

    @Before
    fun setUp() {
        context.deleteDatabase(name)
    }

    @After
    fun tearDown() {
        context.deleteDatabase(name)
    }

    /** Creates the database exactly as version 1 of the app did (the statements of schemas/.../1.json). */
    private fun createVersion1() {
        val file = context.getDatabasePath(name)
        file.parentFile?.mkdirs()
        val db = SQLiteDatabase.openOrCreateDatabase(file, null)
        try {
            db.execSQL("CREATE TABLE IF NOT EXISTS `sessions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `note` TEXT NOT NULL, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, `completed_at` INTEGER)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `items` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `session_id` INTEGER NOT NULL, `sku` TEXT NOT NULL, `barcodes` TEXT NOT NULL, `name` TEXT NOT NULL, `location` TEXT NOT NULL, `unit` TEXT NOT NULL, `expected_milli` INTEGER, `counted_milli` INTEGER, `unit_cost_cents` INTEGER, `note` TEXT NOT NULL, `added_during_count` INTEGER NOT NULL, `counted_at` INTEGER, FOREIGN KEY(`session_id`) REFERENCES `sessions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_items_session_id` ON `items` (`session_id`)")
            db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            db.execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '1c961c481fed688e3676193f3d6945e7')")
            db.execSQL("INSERT INTO sessions (name, note, created_at, updated_at) VALUES ('Year-end', '', 1, 2)")
            db.execSQL(
                "INSERT INTO items (session_id, sku, barcodes, name, location, unit, expected_milli, counted_milli, note, added_during_count) " +
                    "VALUES (1, 'A', '111', 'Apple', 'Shelf 1', '', 10000, 9000, '', 0)",
            )
            db.version = 1
        } finally {
            db.close()
        }
    }

    @Test
    fun `counts of version 1 are kept and equipment counting works`() = runBlocking {
        createVersion1()
        val db = InventoryDatabase.open(context, name)
        try {
            val inventory = InventoryRepository(db)
            val session = inventory.sessions.first().single()
            assertEquals("Year-end", session.name)
            assertEquals(1, session.counted)
            val equipment = EquipmentRepository(db)
            equipment.start("https://equipment.example.com", "", emptyList())
            assertNotNull(equipment.currentNow())
        } finally {
            db.close()
        }
    }

    /** Creates the database as version 2 of the app did, from the schema that was released with it. */
    private fun createVersion2() {
        val schema = JSONObject(File("schemas/fi.jspit.stockcounter.data.InventoryDatabase/2.json").readText()).getJSONObject("database")
        val file = context.getDatabasePath(name)
        file.parentFile?.mkdirs()
        val db = SQLiteDatabase.openOrCreateDatabase(file, null)
        try {
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                val table = entity.getString("tableName")
                db.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
                val indices = entity.optJSONArray("indices") ?: continue
                for (j in 0 until indices.length()) db.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table))
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            db.execSQL("INSERT INTO sessions (name, note, created_at, updated_at, completed_at) VALUES ('Year-end', 'north', 1, 2, 3)")
            db.execSQL(
                "INSERT INTO items (session_id, sku, barcodes, name, location, unit, expected_milli, counted_milli, note, added_during_count) " +
                    "VALUES (1, 'A', '111', 'Apple', 'Shelf 1', 'kg', 10000, 9000, 'bruised', 0)",
            )
            // An equipment count that has been tried to send: its destination and key must stay as they are.
            db.execSQL(
                "INSERT INTO equipment_counts (equipment_url, location, downloaded_at, idempotency_key, counted_at) " +
                    "VALUES ('https://equipment.example.com', 'Storage', 4, 'stock-counter-key', 5)",
            )
            db.version = 2
        } finally {
            db.close()
        }
    }

    @Test
    fun `counts of version 2 are kept and get an export id when they need one`() = runBlocking {
        createVersion2()
        val db = InventoryDatabase.open(context, name)
        try {
            val inventory = InventoryRepository(db)
            val session = inventory.sessionNow(1)!!
            assertEquals(Session(1, "Year-end", "north", 1, 2, 3, exportId = null), session)
            val item = inventory.itemsNow(1).single()
            assertEquals("bruised", item.note)
            assertEquals(Quantity.of(9), item.counted)
            inventory.ensureExportId(1)
            assertEquals(32, inventory.sessionNow(1)!!.exportId!!.length)
        } finally {
            db.close()
        }
        val raw = SQLiteDatabase.openDatabase(context.getDatabasePath(name).path, null, SQLiteDatabase.OPEN_READONLY)
        raw.use {
            it.rawQuery("SELECT equipment_url, location, idempotency_key, counted_at, sent_id FROM equipment_counts", null).use { c ->
                assertEquals(1, c.count)
                c.moveToFirst()
                assertEquals(listOf("https://equipment.example.com", "Storage", "stock-counter-key", "5", null), (0..4).map(c::getString))
            }
        }
    }
}
