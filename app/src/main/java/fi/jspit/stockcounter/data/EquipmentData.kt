package fi.jspit.stockcounter.data

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.withTransaction
import fi.jspit.stockcounter.suite.CountPayload
import fi.jspit.stockcounter.suite.EquipmentApi
import fi.jspit.stockcounter.suite.EquipmentIndex
import fi.jspit.stockcounter.suite.RemoteItem
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import java.time.Instant
import java.util.UUID

/**
 * An equipment count: the item list downloaded from Equipment Checkout and what was found. There is one at a time.
 * When sending starts, [idempotencyKey] and [countedAt] are fixed and the count no longer changes, so that a retry
 * sends exactly the same request.
 */
@Entity(tableName = "equipment_counts")
data class EquipmentCountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "equipment_url") val equipmentUrl: String,
    /** The location the list was downloaded for; "" for all items. */
    val location: String,
    @ColumnInfo(name = "downloaded_at") val downloadedAt: Long,
    @ColumnInfo(name = "idempotency_key") val idempotencyKey: String? = null,
    @ColumnInfo(name = "counted_at") val countedAt: Long? = null,
    @ColumnInfo(name = "sent_id") val sentId: String? = null,
    @ColumnInfo(name = "sent_url") val sentUrl: String? = null,
    @ColumnInfo(name = "sent_at") val sentAt: Long? = null,
)

@Entity(
    tableName = "equipment_items",
    primaryKeys = ["count_id", "item_id"],
    foreignKeys = [ForeignKey(entity = EquipmentCountEntity::class, parentColumns = ["id"], childColumns = ["count_id"], onDelete = ForeignKey.CASCADE)],
)
data class EquipmentItemEntity(
    @ColumnInfo(name = "count_id") val countId: Long,
    @ColumnInfo(name = "item_id") val itemId: String,
    @ColumnInfo(name = "asset_tag") val assetTag: String,
    val name: String,
    val location: String,
    @ColumnInfo(name = "on_loan") val onLoan: Boolean,
    /** Marked missing in Equipment Checkout when the list was downloaded. */
    val missing: Boolean,
    /** The codes that identify the item, one per line. */
    val codes: String,
    @ColumnInfo(name = "found_at") val foundAt: Long? = null,
)

@Entity(
    tableName = "equipment_unknown_codes",
    primaryKeys = ["count_id", "code"],
    foreignKeys = [ForeignKey(entity = EquipmentCountEntity::class, parentColumns = ["id"], childColumns = ["count_id"], onDelete = ForeignKey.CASCADE)],
)
data class EquipmentUnknownCodeEntity(
    @ColumnInfo(name = "count_id") val countId: Long,
    val code: String,
    @ColumnInfo(name = "scanned_at") val scannedAt: Long,
)

@Dao
interface EquipmentDao {
    @Query("SELECT * FROM equipment_counts ORDER BY id DESC LIMIT 1")
    fun observeCount(): Flow<EquipmentCountEntity?>

    @Query("SELECT * FROM equipment_counts ORDER BY id DESC LIMIT 1")
    suspend fun count(): EquipmentCountEntity?

    @Query("SELECT * FROM equipment_items WHERE count_id = :countId ORDER BY location COLLATE NOCASE, name COLLATE NOCASE, asset_tag")
    fun observeItems(countId: Long): Flow<List<EquipmentItemEntity>>

    @Query("SELECT * FROM equipment_items WHERE count_id = :countId ORDER BY item_id")
    suspend fun items(countId: Long): List<EquipmentItemEntity>

    @Query("SELECT * FROM equipment_unknown_codes WHERE count_id = :countId ORDER BY scanned_at, code")
    fun observeUnknown(countId: Long): Flow<List<EquipmentUnknownCodeEntity>>

    @Query("SELECT * FROM equipment_unknown_codes WHERE count_id = :countId ORDER BY scanned_at, code")
    suspend fun unknown(countId: Long): List<EquipmentUnknownCodeEntity>

    @Query("DELETE FROM equipment_counts")
    suspend fun deleteCounts()

    @Insert
    suspend fun insertCount(count: EquipmentCountEntity): Long

    @Insert
    suspend fun insertItems(items: List<EquipmentItemEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertUnknown(code: EquipmentUnknownCodeEntity)

    @Query("DELETE FROM equipment_unknown_codes WHERE count_id = :countId AND code = :code")
    suspend fun deleteUnknown(countId: Long, code: String)

    @Query("UPDATE equipment_items SET found_at = :foundAt WHERE count_id = :countId AND item_id = :itemId")
    suspend fun setFound(countId: Long, itemId: String, foundAt: Long?)

    @Query("UPDATE equipment_counts SET idempotency_key = :key, counted_at = :countedAt WHERE id = :id")
    suspend fun fix(id: Long, key: String, countedAt: Long)

    @Query("UPDATE equipment_counts SET sent_id = :sentId, sent_url = :sentUrl, sent_at = :sentAt WHERE id = :id")
    suspend fun setSent(id: Long, sentId: String, sentUrl: String, sentAt: Long)

    @Query("SELECT COUNT(*) FROM equipment_unknown_codes WHERE count_id = :countId")
    suspend fun unknownCount(countId: Long): Int
}

/** The result of each item: found, or not found and either on loan or missing. */
enum class EquipmentResult { FOUND, ON_LOAN, MISSING }

data class EquipmentItem(
    val id: String,
    val assetTag: String,
    val name: String,
    val location: String,
    val onLoan: Boolean,
    val wasMissing: Boolean,
    val codes: List<String>,
    val foundAt: Long?,
) {
    val result: EquipmentResult
        get() = when {
            foundAt != null -> EquipmentResult.FOUND
            onLoan -> EquipmentResult.ON_LOAN
            else -> EquipmentResult.MISSING
        }
}

/** The current equipment count as the screens show it. */
data class EquipmentCount(
    val id: Long,
    val equipmentUrl: String,
    val location: String,
    val downloadedAt: Long,
    val items: List<EquipmentItem>,
    val unknown: List<String>,
    /** Sending has started: the count is fixed until it has been sent. */
    val fixed: Boolean,
    val sentUrl: String?,
    val sentAt: Long?,
) {
    val found get() = items.count { it.result == EquipmentResult.FOUND }
    val onLoan get() = items.count { it.result == EquipmentResult.ON_LOAN }
    val missing get() = items.count { it.result == EquipmentResult.MISSING }
    val sent get() = sentAt != null

    /** Counting is possible until sending starts. */
    val editable get() = !fixed
}

/** What a scan found in an equipment count. */
sealed interface EquipmentScan {
    val code: String

    data class Found(override val code: String, val itemId: String, val alreadyFound: Boolean) : EquipmentScan

    data class Unknown(override val code: String) : EquipmentScan

    /** The count is being sent or has been sent and can no longer change. */
    data class Fixed(override val code: String) : EquipmentScan
}

/** The equipment count on the phone. It needs no network: the list is downloaded first and sent afterwards. */
@OptIn(ExperimentalCoroutinesApi::class)
class EquipmentRepository(private val db: InventoryDatabase, private val clock: () -> Long = System::currentTimeMillis) {
    private val dao = db.equipmentDao()

    val current: Flow<EquipmentCount?> = dao.observeCount().flatMapLatest { count ->
        if (count == null) {
            flowOf(null)
        } else {
            combine(dao.observeItems(count.id), dao.observeUnknown(count.id)) { items, unknown -> view(count, items, unknown) }
        }
    }

    suspend fun currentNow(): EquipmentCount? {
        val count = dao.count() ?: return null
        return view(count, dao.items(count.id), dao.unknown(count.id))
    }

    /** Starts a new count with the downloaded list. The previous count is removed. */
    suspend fun start(equipmentUrl: String, location: String, items: List<RemoteItem>): Long = db.withTransaction {
        dao.deleteCounts()
        val id = dao.insertCount(EquipmentCountEntity(equipmentUrl = equipmentUrl, location = location.trim(), downloadedAt = clock()))
        dao.insertItems(
            items.distinctBy { it.id }.map {
                EquipmentItemEntity(id, it.id, it.assetTag, it.name, it.location, it.onLoan, it.missing, it.codes.joinToString("\n"))
            },
        )
        id
    }

    /** Marks the item with the scanned code found, or keeps the code as unknown. */
    suspend fun scan(code: String): EquipmentScan? = db.withTransaction {
        val count = dao.count() ?: return@withTransaction null
        val trimmed = code.trim().take(EquipmentApi.MAX_UNKNOWN_LENGTH)
        if (count.idempotencyKey != null) return@withTransaction EquipmentScan.Fixed(trimmed)
        val items = dao.items(count.id)
        val index = EquipmentIndex(items.map { it.itemId to codesOf(it) })
        val id = index.find(trimmed)
        if (id != null) {
            val item = items.first { it.itemId == id }
            if (item.foundAt == null) dao.setFound(count.id, id, clock())
            EquipmentScan.Found(trimmed, id, item.foundAt != null)
        } else {
            if (trimmed.isNotEmpty() && dao.unknownCount(count.id) < EquipmentApi.MAX_UNKNOWN) {
                dao.insertUnknown(EquipmentUnknownCodeEntity(count.id, trimmed, clock()))
            }
            EquipmentScan.Unknown(trimmed)
        }
    }

    /** Marks an item found or not found by hand, for example when its label cannot be read. */
    suspend fun setFound(itemId: String, found: Boolean) = db.withTransaction {
        val count = dao.count() ?: return@withTransaction
        if (count.idempotencyKey == null) dao.setFound(count.id, itemId, if (found) clock() else null)
    }

    suspend fun removeUnknown(code: String) = db.withTransaction {
        val count = dao.count() ?: return@withTransaction
        if (count.idempotencyKey == null) dao.deleteUnknown(count.id, code)
    }

    /**
     * The request to send, with its Idempotency-Key. The first call fixes the key and the count time, and the count
     * no longer changes, so every retry sends the same request and Equipment Checkout records it once.
     */
    suspend fun prepareSend(): Pair<CountPayload, String>? = db.withTransaction {
        var count = dao.count() ?: return@withTransaction null
        if (count.idempotencyKey == null) {
            dao.fix(count.id, UUID.randomUUID().toString(), clock())
            count = dao.count() ?: return@withTransaction null
        }
        val items = dao.items(count.id).map { item(it) }
        val payload = CountPayload(
            countedAt = Instant.ofEpochMilli(count.countedAt ?: clock()).toString(),
            location = count.location,
            found = items.filter { it.result == EquipmentResult.FOUND }.map { it.id },
            missing = items.filter { it.result == EquipmentResult.MISSING }.map { it.id },
            onLoan = items.filter { it.result == EquipmentResult.ON_LOAN }.map { it.id },
            unknown = dao.unknown(count.id).map { it.code },
        )
        payload to count.idempotencyKey!!
    }

    suspend fun markSent(sentId: String, sentUrl: String) {
        val count = dao.count() ?: return
        dao.setSent(count.id, sentId, sentUrl, clock())
    }

    /** Removes the count from the phone. */
    suspend fun discard() = dao.deleteCounts()

    private fun view(count: EquipmentCountEntity, items: List<EquipmentItemEntity>, unknown: List<EquipmentUnknownCodeEntity>) = EquipmentCount(
        id = count.id,
        equipmentUrl = count.equipmentUrl,
        location = count.location,
        downloadedAt = count.downloadedAt,
        items = items.map { item(it) },
        unknown = unknown.map { it.code },
        fixed = count.idempotencyKey != null,
        sentUrl = count.sentUrl,
        sentAt = count.sentAt,
    )

    private fun item(e: EquipmentItemEntity) = EquipmentItem(e.itemId, e.assetTag, e.name, e.location, e.onLoan, e.missing, codesOf(e), e.foundAt)

    private fun codesOf(e: EquipmentItemEntity) = e.codes.split('\n').filter { it.isNotBlank() }
}
