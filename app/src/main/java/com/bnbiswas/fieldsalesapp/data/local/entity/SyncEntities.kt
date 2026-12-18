package com.bnbiswas.fieldsalesapp.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.bnbiswas.fieldsalesapp.domain.model.AlertType
import com.bnbiswas.fieldsalesapp.domain.model.QueueOpType
import com.bnbiswas.fieldsalesapp.domain.model.QueueState

@Entity(
    tableName = "sync_queue",
    indices = [
        Index(value = ["state", "nextRetryAt", "seq"]),
        Index(value = ["opId"], unique = true)
    ]
)
data class SyncQueueEntity(
    @PrimaryKey(autoGenerate = true) val seq: Long = 0L,
    val opId: String,
    val orderId: String?,
    val entityId: String,
    val type: QueueOpType,
    val payload: String,
    val state: QueueState,
    val attempts: Int,
    val nextRetryAt: Long,
    val err: String?,
    val createdAt: Long
)

@Entity(tableName = "sync_logs")
data class SyncLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val opId: String?,
    val orderId: String?,
    val event: String,
    val status: String,
    val msg: String?,
    val createdAt: Long
)

@Entity(tableName = "sync_meta")
data class SyncMetaEntity(
    @PrimaryKey val key: String,
    val value: String
)

@Entity(tableName = "alerts")
data class AlertEntity(
    @PrimaryKey val id: String,
    val type: AlertType,
    val orderId: String?,
    val message: String,
    val seen: Boolean,
    val createdAt: Long
)
