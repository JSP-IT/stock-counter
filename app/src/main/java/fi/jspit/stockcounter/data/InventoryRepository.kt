package fi.jspit.stockcounter.data

import androidx.room.withTransaction
import fi.jspit.stockcounter.csv.Column
import fi.jspit.stockcounter.csv.ImportProblem
import fi.jspit.stockcounter.csv.ParsedProducts
import fi.jspit.stockcounter.model.Counting
import fi.jspit.stockcounter.model.Item
import fi.jspit.stockcounter.model.Quantity
import fi.jspit.stockcounter.model.Session
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

data class SessionProgress(
    val id: Long,
    val name: String,
    val updatedAt: Long,
    val completedAt: Long?,
    val items: Int,
    val counted: Int,
    val discrepancies: Int,
)

data class ImportResult(val added: Int, val updated: Int, val problems: List<ImportProblem>)

/** A product added by hand during the count. */
data class NewItem(
    val sku: String,
    val barcodes: List<String>,
    val name: String,
    val location: String,
    val unit: String,
    val expected: Quantity?,
    val counted: Quantity?,
)

/**
 * All reading and writing of sessions and items. Every change is written to the database at once, so the count is
 * never lost when the app is closed or the phone runs out of battery.
 */
class InventoryRepository(private val db: InventoryDatabase, private val clock: () -> Long = System::currentTimeMillis) {
    private val dao = db.dao()

    val sessions: Flow<List<SessionProgress>> = dao.observeSessions().map { rows ->
        rows.map { SessionProgress(it.id, it.name, it.updatedAt, it.completedAt, it.itemCount, it.countedCount, it.discrepancyCount) }
    }

    fun session(id: Long): Flow<Session?> = dao.observeSession(id).map { it?.toModel() }

    fun items(sessionId: Long): Flow<List<Item>> = dao.observeItems(sessionId).map { list -> list.map { it.toModel() } }

    suspend fun itemsNow(sessionId: Long): List<Item> = dao.items(sessionId).map { it.toModel() }

    suspend fun sessionNow(id: Long): Session? = dao.session(id)?.toModel()

    suspend fun createSession(name: String): Long {
        val now = clock()
        return dao.insertSession(SessionEntity(name = name.trim().take(MAX_NAME), createdAt = now, updatedAt = now))
    }

    suspend fun renameSession(id: Long, name: String, note: String) {
        val session = dao.session(id) ?: return
        dao.updateSession(session.copy(name = name.trim().take(MAX_NAME), note = note.trim().take(MAX_NOTE), updatedAt = clock()))
    }

    suspend fun setComplete(id: Long, complete: Boolean) {
        val session = dao.session(id) ?: return
        val now = clock()
        dao.updateSession(session.copy(completedAt = if (complete) now else null, updatedAt = now))
    }

    /**
     * Gives the count its export id, once: 32 random hex digits. The counts of every phone are numbered from one, so
     * only this tells them apart where exported files meet.
     */
    suspend fun ensureExportId(id: Long) = dao.setExportId(id, UUID.randomUUID().toString().replace("-", ""))

    suspend fun deleteSession(id: Long) = dao.deleteSession(id)

    /**
     * Adds the products of a list to a session. A product that is already in the session (same SKU, or name when
     * there is no SKU, in the same location) is updated with the new name, barcodes and quantities, but its count
     * and note are kept, so a corrected list can be imported in the middle of counting.
     */
    suspend fun importProducts(sessionId: Long, parsed: ParsedProducts): ImportResult = db.withTransaction {
        val existing = dao.items(sessionId).associateBy { keyOf(it.sku, it.name, it.location) }
        val inserts = mutableListOf<ItemEntity>()
        val updates = mutableListOf<ItemEntity>()
        for (p in parsed.products) {
            val old = existing[keyOf(p.sku, p.name, p.location)]
            if (old == null) {
                inserts += ItemEntity(
                    sessionId = sessionId, sku = p.sku, barcodes = p.barcodes.joinToString("|"), name = p.name,
                    location = p.location, unit = p.unit, expectedMilli = p.expected?.milli, countedMilli = null,
                    unitCostCents = p.unitCostCents,
                )
            } else {
                updates += old.copy(
                    sku = p.sku.ifEmpty { old.sku },
                    name = p.name.ifEmpty { old.name },
                    barcodes = if (Column.BARCODE in parsed.columns) p.barcodes.joinToString("|") else old.barcodes,
                    unit = if (Column.UNIT in parsed.columns) p.unit else old.unit,
                    expectedMilli = if (Column.EXPECTED in parsed.columns) p.expected?.milli else old.expectedMilli,
                    unitCostCents = if (Column.COST in parsed.columns) p.unitCostCents else old.unitCostCents,
                    addedDuringCount = old.addedDuringCount && Column.EXPECTED !in parsed.columns,
                )
            }
        }
        if (inserts.isNotEmpty()) dao.insertItems(inserts)
        if (updates.isNotEmpty()) dao.updateItems(updates)
        dao.touchSession(sessionId, clock())
        ImportResult(inserts.size, updates.size, parsed.problems)
    }

    suspend fun addItem(sessionId: Long, item: NewItem): Long = db.withTransaction {
        val now = clock()
        val id = dao.insertItems(
            listOf(
                ItemEntity(
                    sessionId = sessionId, sku = item.sku.trim(), barcodes = item.barcodes.joinToString("|"), name = item.name.trim(),
                    location = item.location.trim(), unit = item.unit.trim(), expectedMilli = item.expected?.milli,
                    countedMilli = item.counted?.milli, unitCostCents = null, addedDuringCount = true,
                    countedAt = if (item.counted != null) now else null,
                ),
            ),
        ).single()
        dao.touchSession(sessionId, now)
        id
    }

    /** Sets the counted quantity of an item; null marks it not counted. Null when the item no longer exists. */
    suspend fun setCounted(itemId: Long, counted: Quantity?): CountChange? = changeCount(itemId) { counted }

    /**
     * Adds [delta] to the counted quantity of an item, reading and writing in one transaction so that quick taps
     * and scans are never lost. Null when the item no longer exists.
     */
    suspend fun addToCount(itemId: Long, delta: Quantity): CountChange? = changeCount(itemId) { Counting.add(it, delta) }

    private suspend fun changeCount(itemId: Long, change: (Quantity?) -> Quantity?): CountChange? = db.withTransaction {
        val item = dao.item(itemId) ?: return@withTransaction null
        val before = item.countedMilli?.let(::Quantity)
        val after = change(before)
        if (after != before) {
            val now = clock()
            dao.setCounted(itemId, after?.milli, if (after != null) now else null)
            dao.touchSession(item.sessionId, now)
        }
        CountChange(before, after)
    }

    suspend fun setNote(itemId: Long, note: String) = db.withTransaction {
        val item = dao.item(itemId) ?: return@withTransaction
        dao.setItemNote(itemId, note.trim().take(MAX_NOTE))
        dao.touchSession(item.sessionId, clock())
    }

    suspend fun deleteItem(itemId: Long) = db.withTransaction {
        val item = dao.item(itemId) ?: return@withTransaction
        dao.deleteItem(itemId)
        dao.touchSession(item.sessionId, clock())
    }

    private fun keyOf(sku: String, name: String, location: String) = sku.ifEmpty { name }.trim().lowercase() to location.trim().lowercase()

    companion object {
        const val MAX_NAME = 100
        const val MAX_NOTE = 1000
    }
}

private fun SessionEntity.toModel() = Session(id, name, note, createdAt, updatedAt, completedAt, exportId)

private fun ItemEntity.toModel() = Item(
    id = id,
    sessionId = sessionId,
    sku = sku,
    barcodes = barcodes.split('|').filter { it.isNotEmpty() },
    name = name,
    location = location,
    unit = unit,
    expected = expectedMilli?.let(::Quantity),
    counted = countedMilli?.let(::Quantity),
    unitCostCents = unitCostCents,
    note = note,
    addedDuringCount = addedDuringCount,
    countedAt = countedAt,
)

/** A count before and after a change. */
data class CountChange(val before: Quantity?, val after: Quantity?)
