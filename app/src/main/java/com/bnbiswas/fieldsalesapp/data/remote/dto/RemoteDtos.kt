package com.bnbiswas.fieldsalesapp.data.remote.dto

import com.bnbiswas.fieldsalesapp.domain.model.UserRole

data class UserProfileDto(
    val uid: String,
    val name: String,
    val email: String,
    val role: UserRole,
    val active: Boolean,
    val lastLat: Double? = null,
    val lastLng: Double? = null,
    val lastLocationAt: Long? = null
)

data class ShopDto(
    val id: String,
    val name: String,
    val address: String,
    val lat: Double,
    val lng: Double,
    val assignedRepId: String,
    val active: Boolean,
    val updatedAt: Long
)

data class ProductDto(
    val id: String,
    val name: String,
    val sku: String,
    val unit: String,
    val pricePaisa: Long,
    val priceVersion: Int,
    val active: Boolean,
    val updatedAt: Long
)

data class CheckInDto(
    val id: String,
    val repId: String,
    val repName: String,
    val shopId: String,
    val shopName: String,
    val visitDate: String,
    val lat: Double,
    val lng: Double,
    val accuracyM: Float,
    val locationSource: String,
    val distanceFromShopM: Double,
    val flags: List<String>,
    val outOfRangeReason: String?,
    val outcome: String,
    val noOrderReason: String?,
    val note: String?,
    val photoPath: String,
    val photoUrl: String?,
    val clientTime: Long,
    val syncedAt: Long?,
    val appVersion: String
)

data class OrderLineDto(
    val productId: String,
    val name: String,
    val qty: Int,
    val unitPricePaisa: Long,
    val priceVersion: Int,
    val currentPricePaisaAtSync: Long?,
    val lineFlags: List<String>
)

data class OrderDto(
    val id: String,
    val repId: String,
    val repName: String,
    val shopId: String,
    val shopName: String,
    val checkInId: String,
    val visitDate: String,
    val lat: Double = 0.0,
    val lng: Double = 0.0,
    val status: String,
    val serverVer: Int,
    val lines: List<OrderLineDto>,
    val totalPaisa: Long,
    val note: String?,
    val flags: List<String>,
    val reviewed: Boolean,
    val cancelledReason: String?,
    val clientTime: Long,
    val syncedAt: Long?,
    val updatedAt: Long
)
