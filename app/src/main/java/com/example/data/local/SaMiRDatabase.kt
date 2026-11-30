package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "drafts")
data class DraftEntity(
    @PrimaryKey val convId: String,
    val text: String,
    val updatedAtMillis: Long
)

@Entity(tableName = "pending_outbox")
data class PendingOutboxEntity(
    @PrimaryKey val localId: String,
    val convId: String,
    val messageType: String,
    val text: String,
    val silent: Boolean,
    val scheduledForMillis: Long,
    val viewOnce: Boolean,
    val expiresAtMillis: Long,
    val replyToId: String?,
    val replyToPreview: String?,
    val createdAtMillis: Long
)

@Entity(tableName = "cached_messages")
data class CachedMessageEntity(
    @PrimaryKey val msgId: String,
    val convId: String,
    val senderUid: String,
    val senderName: String,
    val type: String,
    val displayText: String,
    val timestampMillis: Long
)

@Dao
interface DraftDao {
    @Query("SELECT * FROM drafts WHERE convId = :convId LIMIT 1")
    suspend fun getDraft(convId: String): DraftEntity?

    @Query("SELECT * FROM drafts")
    fun observeAllDrafts(): Flow<List<DraftEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDraft(draft: DraftEntity)

    @Query("DELETE FROM drafts WHERE convId = :convId")
    suspend fun clearDraft(convId: String)
}

@Dao
interface OutboxDao {
    @Query("SELECT * FROM pending_outbox ORDER BY createdAtMillis ASC")
    fun observePending(): Flow<List<PendingOutboxEntity>>

    @Query("SELECT * FROM pending_outbox ORDER BY createdAtMillis ASC")
    suspend fun getAllPending(): List<PendingOutboxEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueue(item: PendingOutboxEntity)

    @Query("DELETE FROM pending_outbox WHERE localId = :localId")
    suspend fun remove(localId: String)
}

@Dao
interface CachedMessageDao {
    @Query("SELECT * FROM cached_messages WHERE convId = :convId ORDER BY timestampMillis ASC")
    fun observeForConv(convId: String): Flow<List<CachedMessageEntity>>

    @Query("SELECT * FROM cached_messages WHERE displayText LIKE '%' || :query || '%' ORDER BY timestampMillis DESC LIMIT 50")
    suspend fun searchLocal(query: String): List<CachedMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<CachedMessageEntity>)

    @Query("DELETE FROM cached_messages WHERE convId = :convId")
    suspend fun clearForConv(convId: String)
}

@Database(
    entities = [DraftEntity::class, PendingOutboxEntity::class, CachedMessageEntity::class],
    version = 1,
    exportSchema = false
)
abstract class SaMiRDatabase : RoomDatabase() {
    abstract fun draftDao(): DraftDao
    abstract fun outboxDao(): OutboxDao
    abstract fun cachedMessageDao(): CachedMessageDao

    companion object {
        @Volatile
        private var INSTANCE: SaMiRDatabase? = null

        fun getInstance(context: Context): SaMiRDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SaMiRDatabase::class.java,
                    "samir_local_cache.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
