package fi.jspit.stockcounter.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "sessions")
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val note: String = "",
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "completed_at") val completedAt: Long? = null,
    /** A random id for exported files, made when it is first needed (see [InventoryRepository.ensureExportId]). */
    @ColumnInfo(name = "export_id") val exportId: String? = null,
)

@Entity(
    tableName = "items",
    foreignKeys = [ForeignKey(entity = SessionEntity::class, parentColumns = ["id"], childColumns = ["session_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("session_id")],
)
data class ItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "session_id") val sessionId: Long,
    val sku: String,
    /** Barcodes separated by "|". */
    val barcodes: String,
    val name: String,
    val location: String,
    val unit: String,
    @ColumnInfo(name = "expected_milli") val expectedMilli: Long?,
    @ColumnInfo(name = "counted_milli") val countedMilli: Long?,
    @ColumnInfo(name = "unit_cost_cents") val unitCostCents: Long?,
    val note: String = "",
    @ColumnInfo(name = "added_during_count") val addedDuringCount: Boolean = false,
    @ColumnInfo(name = "counted_at") val countedAt: Long? = null,
)

/** A session with the progress shown in the session list. */
data class SessionProgressRow(
    val id: Long,
    val name: String,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "completed_at") val completedAt: Long?,
    @ColumnInfo(name = "item_count") val itemCount: Int,
    @ColumnInfo(name = "counted_count") val countedCount: Int,
    @ColumnInfo(name = "discrepancy_count") val discrepancyCount: Int,
)

@Dao
interface InventoryDao {
    @Query(
        """
        SELECT s.id, s.name, s.updated_at, s.completed_at,
               COUNT(i.id) AS item_count,
               COALESCE(SUM(i.counted_milli IS NOT NULL), 0) AS counted_count,
               COALESCE(SUM(i.counted_milli IS NOT NULL AND (i.expected_milli IS NULL OR i.counted_milli != i.expected_milli)), 0) AS discrepancy_count
        FROM sessions s LEFT JOIN items i ON i.session_id = s.id
        GROUP BY s.id
        ORDER BY s.completed_at IS NOT NULL, s.updated_at DESC, s.id DESC
        """,
    )
    fun observeSessions(): Flow<List<SessionProgressRow>>

    @Query("SELECT * FROM sessions WHERE id = :id")
    fun observeSession(id: Long): Flow<SessionEntity?>

    @Query("SELECT * FROM sessions WHERE id = :id")
    suspend fun session(id: Long): SessionEntity?

    @Query("SELECT * FROM items WHERE session_id = :sessionId ORDER BY id")
    fun observeItems(sessionId: Long): Flow<List<ItemEntity>>

    @Query("SELECT * FROM items WHERE session_id = :sessionId ORDER BY id")
    suspend fun items(sessionId: Long): List<ItemEntity>

    @Query("SELECT * FROM items WHERE id = :id")
    suspend fun item(id: Long): ItemEntity?

    @Insert
    suspend fun insertSession(session: SessionEntity): Long

    @Update
    suspend fun updateSession(session: SessionEntity)

    @Query("UPDATE sessions SET export_id = :exportId WHERE id = :id AND export_id IS NULL")
    suspend fun setExportId(id: Long, exportId: String)

    @Query("DELETE FROM sessions WHERE id = :id")
    suspend fun deleteSession(id: Long)

    @Insert
    suspend fun insertItems(items: List<ItemEntity>): List<Long>

    @Update
    suspend fun updateItems(items: List<ItemEntity>)

    @Query("DELETE FROM items WHERE id = :id")
    suspend fun deleteItem(id: Long)

    @Query("UPDATE items SET counted_milli = :countedMilli, counted_at = :countedAt WHERE id = :id")
    suspend fun setCounted(id: Long, countedMilli: Long?, countedAt: Long?)

    @Query("UPDATE items SET note = :note WHERE id = :id")
    suspend fun setItemNote(id: Long, note: String)

    @Query("UPDATE sessions SET updated_at = :now WHERE id = :id")
    suspend fun touchSession(id: Long, now: Long)
}

/**
 * Version 2 adds the equipment count of the suite integration and version 3 the export id of a count; the counts of
 * earlier versions are kept as they are.
 */
@Database(
    entities = [SessionEntity::class, ItemEntity::class, EquipmentCountEntity::class, EquipmentItemEntity::class, EquipmentUnknownCodeEntity::class],
    version = 3,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3)],
)
abstract class InventoryDatabase : RoomDatabase() {
    abstract fun dao(): InventoryDao

    abstract fun equipmentDao(): EquipmentDao

    companion object {
        const val FILE_NAME = "stock-counter.db"

        fun open(context: Context, name: String? = FILE_NAME): InventoryDatabase {
            val builder = if (name == null) {
                Room.inMemoryDatabaseBuilder(context, InventoryDatabase::class.java)
            } else {
                Room.databaseBuilder(context, InventoryDatabase::class.java, name)
            }
            return builder.build()
        }
    }
}
