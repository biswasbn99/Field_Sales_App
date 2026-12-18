package com.bnbiswas.fieldsalesapp.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.bnbiswas.fieldsalesapp.data.local.entity.AlertEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.SyncLogEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.SyncMetaEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.SyncQueueEntity
import com.bnbiswas.fieldsalesapp.domain.model.QueueState
import kotlinx.coroutines.flow.Flow

@Dao
interface SyncQueueDao {
    @Query("SELECT * FROM sync_queue WHERE state = 'PENDING' AND nextRetryAt <= :nowMs ORDER BY seq ASC")
    suspend fun getReadyPending(nowMs: Long): List<SyncQueueEntity>

    @Query("SELECT state FROM sync_queue WHERE seq = :seq LIMIT 1")
    suspend fun getState(seq: Long): QueueState?

    @Query("SELECT * FROM sync_queue WHERE state IN ('PENDING', 'IN_PROGRESS', 'FAILED', 'REJECTED', 'BLOCKED') ORDER BY seq ASC")
    fun observeActiveQueue(): Flow<List<SyncQueueEntity>>

    @Query("SELECT COUNT(*) FROM sync_queue WHERE state IN ('PENDING', 'IN_PROGRESS', 'FAILED')")
    fun observeUnsyncedCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM sync_queue WHERE state IN ('PENDING', 'IN_PROGRESS', 'FAILED')")
    suspend fun getUnsyncedCount(): Int

    @Query("SELECT COUNT(*) FROM sync_queue WHERE state = 'FAILED'")
    fun observeFailedCount(): Flow<Int>

    @Query("UPDATE sync_queue SET state = 'PENDING', err = NULL WHERE state = 'IN_PROGRESS'")
    suspend fun resetInProgressToPending()

    @Query("UPDATE sync_queue SET state = :state, attempts = :attempts, nextRetryAt = :nextRetryAt, err = :err WHERE seq = :seq")
    suspend fun updateState(seq: Long, state: QueueState, attempts: Int, nextRetryAt: Long, err: String?)

    @Query("UPDATE sync_queue SET state = 'PENDING', nextRetryAt = 0, err = NULL WHERE seq = :seq AND state = 'FAILED'")
    suspend fun retryFailedItem(seq: Long)

    @Query("UPDATE sync_queue SET state = 'BLOCKED', err = :reason WHERE orderId IN (SELECT id FROM orders WHERE checkInId = :checkInId) AND state IN ('PENDING', 'FAILED')")
    suspend fun blockOrdersForRejectedCheckIn(checkInId: String, reason: String)

    @Query("UPDATE sync_queue SET state = 'DONE', err = :reason WHERE orderId = :orderId AND type = 'UPDATE_ORDER' AND state IN ('PENDING', 'IN_PROGRESS', 'FAILED')")
    suspend fun cancelPendingEditsForOrder(orderId: String, reason: String): Int

    @Query("SELECT * FROM sync_queue ORDER BY seq DESC LIMIT 100")
    suspend fun getRecentQueueItems(): List<SyncQueueEntity>

    @Query("DELETE FROM sync_queue")
    suspend fun clearAll()
}

@Dao
interface SyncLogDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(log: SyncLogEntity)

    @Query("SELECT * FROM sync_logs ORDER BY createdAt DESC LIMIT 200")
    suspend fun getRecentLogs(): List<SyncLogEntity>

    @Query("DELETE FROM sync_logs WHERE createdAt < :cutoffMs")
    suspend fun deleteOlderThan(cutoffMs: Long)

    @Query("DELETE FROM sync_logs")
    suspend fun clearAll()
}

@Dao
interface SyncMetaDao {
    @Query("SELECT value FROM sync_meta WHERE key = :key LIMIT 1")
    suspend fun getValue(key: String): String?

    @Query("SELECT value FROM sync_meta WHERE key = :key LIMIT 1")
    fun observeValue(key: String): Flow<String?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(meta: SyncMetaEntity)

    @Query("DELETE FROM sync_meta WHERE key = :key")
    suspend fun delete(key: String)

    @Query("DELETE FROM sync_meta")
    suspend fun clearAll()
}

@Dao
interface AlertDao {
    @Query("SELECT * FROM alerts ORDER BY createdAt DESC LIMIT 50")
    fun observeAlerts(): Flow<List<AlertEntity>>

    @Query("SELECT * FROM alerts WHERE seen = 0 ORDER BY createdAt DESC")
    fun observeUnseenAlerts(): Flow<List<AlertEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(alert: AlertEntity)

    @Query("UPDATE alerts SET seen = 1 WHERE id = :id")
    suspend fun markSeen(id: String)

    @Query("UPDATE alerts SET seen = 1")
    suspend fun markAllSeen()

    @Query("DELETE FROM alerts")
    suspend fun clearAll()
}
