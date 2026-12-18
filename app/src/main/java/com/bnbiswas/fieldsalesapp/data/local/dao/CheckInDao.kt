package com.bnbiswas.fieldsalesapp.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.bnbiswas.fieldsalesapp.data.local.entity.CheckInEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.SyncLogEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.SyncQueueEntity
import com.bnbiswas.fieldsalesapp.domain.model.SyncStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface CheckInDao {
    @Query("SELECT * FROM checkins WHERE repId = :repId AND visitDate = :visitDate ORDER BY createdAt DESC")
    fun observeByDate(repId: String, visitDate: String): Flow<List<CheckInEntity>>

    @Query("SELECT * FROM checkins WHERE shopId = :shopId AND visitDate = :visitDate ORDER BY createdAt DESC")
    suspend fun getByShopAndDate(shopId: String, visitDate: String): List<CheckInEntity>

    @Query("SELECT * FROM checkins WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): CheckInEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(checkIn: CheckInEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(checkIn: CheckInEntity)

    @Update
    suspend fun update(checkIn: CheckInEntity)

    @Query("UPDATE checkins SET syncStatus = :status, syncedAt = :syncedAt, photoRemotePath = COALESCE(:photoRemotePath, photoRemotePath) WHERE id = :id")
    suspend fun updateSyncState(id: String, status: SyncStatus, syncedAt: Long?, photoRemotePath: String?)

    @Query("SELECT * FROM checkins WHERE syncStatus = 'SYNCED' AND syncedAt IS NOT NULL AND syncedAt < :cutoffMs")
    suspend fun getSyncedOlderThan(cutoffMs: Long): List<CheckInEntity>

    @Query("DELETE FROM checkins WHERE createdAt < :cutoffMs")
    suspend fun deleteOlderThan(cutoffMs: Long)

    @Query("DELETE FROM checkins")
    suspend fun clearAll()

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertQueueItem(item: SyncQueueEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSyncLog(log: SyncLogEntity)

    @Transaction
    suspend fun insertCheckInWithOutbox(
        checkIn: CheckInEntity,
        queueItem: SyncQueueEntity,
        log: SyncLogEntity
    ) {
        insert(checkIn)
        insertQueueItem(queueItem)
        insertSyncLog(log)
    }
}
