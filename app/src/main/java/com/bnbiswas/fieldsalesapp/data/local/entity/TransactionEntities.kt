package com.bnbiswas.fieldsalesapp.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.bnbiswas.fieldsalesapp.domain.model.CheckInOutcome
import com.bnbiswas.fieldsalesapp.domain.model.LocationSource
import com.bnbiswas.fieldsalesapp.domain.model.OrderStatus
import com.bnbiswas.fieldsalesapp.domain.model.SyncStatus

@Entity(
    tableName = "checkins",
    indices = [
        Index(value = ["visitDate", "shopId"]),
        Index(value = ["repId", "visitDate"])
    ]
)
data class CheckInEntity(
    @PrimaryKey val id: String,
    val repId: String,
    val shopId: String,
    val shopName: String,
    val visitDate: String,
    val lat: Double,
    val lng: Double,
    val accuracyM: Float,
    val locationSource: LocationSource,
    val locationAgeMs: Long,
    val distanceFromShopM: Double,
    val isMock: Boolean,
    val flags: List<String>,
    val outOfRangeReason: String?,
    val outcome: CheckInOutcome,
    val noOrderReason: String?,
    val note: String?,
    val photoLocalPath: String,
    val photoRemotePath: String?,
    val photoSizeBytes: Long,
    val clientTime: Long,
    val elapsedRealtimeAtCapture: Long,
    val bootCountOrAnchor: Long,
    val syncStatus: SyncStatus,
    val syncedAt: Long?,
    val createdAt: Long
)

@Entity(
    tableName = "orders",
    foreignKeys = [
        ForeignKey(
            entity = CheckInEntity::class,
            parentColumns = ["id"],
            childColumns = ["checkInId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["visitDate"]),
        Index(value = ["shopId"]),
        Index(value = ["checkInId"])
    ]
)
data class OrderEntity(
    @PrimaryKey val id: String,
    val repId: String,
    val shopId: String,
    val customerName: String,
    val address: String,
    val lat: Double,
    val lng: Double,
    val checkInId: String,
    val visitDate: String,
    val status: OrderStatus,
    val syncStatus: SyncStatus,
    val serverVer: Int,
    val totalPaisa: Long,
    val note: String?,
    val flags: List<String>,
    val reviewed: Boolean,
    val cancelledReason: String?,
    val clientTime: Long,
    val updatedAt: Long,
    val createdAt: Long
)

@Entity(
    tableName = "order_lines",
    foreignKeys = [
        ForeignKey(
            entity = OrderEntity::class,
            parentColumns = ["id"],
            childColumns = ["orderId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["orderId"])]
)
data class OrderLineEntity(
    @PrimaryKey val id: String,
    val orderId: String,
    val productId: String,
    val productName: String,
    val qty: Int,
    val unitPricePaisa: Long,
    val priceVersion: Int,
    val currentPricePaisaAtSync: Long?,
    val lineFlags: List<String>
)
