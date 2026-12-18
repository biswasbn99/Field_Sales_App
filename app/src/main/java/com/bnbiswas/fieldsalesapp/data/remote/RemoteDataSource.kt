package com.bnbiswas.fieldsalesapp.data.remote

import com.bnbiswas.fieldsalesapp.data.remote.dto.CheckInDto
import com.bnbiswas.fieldsalesapp.data.remote.dto.OrderDto
import com.bnbiswas.fieldsalesapp.data.remote.dto.ProductDto
import com.bnbiswas.fieldsalesapp.data.remote.dto.ShopDto
import com.bnbiswas.fieldsalesapp.data.remote.dto.UserProfileDto
import kotlinx.coroutines.flow.Flow

sealed interface RemoteExceptionCode {
    data object Transient : RemoteExceptionCode
    data object Auth : RemoteExceptionCode
    data object Permanent : RemoteExceptionCode
    data object Conflict : RemoteExceptionCode
}

class RemoteCallException(
    val code: RemoteExceptionCode,
    override val message: String,
    override val cause: Throwable? = null
) : Exception(message, cause)

interface PhotoUploader {
    /**
     * Uploads a compressed JPEG photo and returns Pair(remotePath, downloadUrlOrMarker).
     */
    suspend fun uploadCheckInPhoto(
        repId: String,
        checkInId: String,
        localFilePath: String
    ): Pair<String, String>
}

interface RemoteDataSource {
    suspend fun signIn(email: String, password: String): UserProfileDto
    suspend fun signOut()
    fun currentUid(): String?
    suspend fun verifySessionValid(): Boolean

    suspend fun pullAssignedShops(repId: String, updatedAfter: Long): List<ShopDto>
    suspend fun pullProducts(updatedAfter: Long): List<ProductDto>
    suspend fun pullRepCheckIns(repId: String): List<CheckInDto>
    suspend fun pullRepOrders(repId: String, updatedAfter: Long): List<OrderDto>

    suspend fun uploadCheckIn(checkIn: CheckInDto): Long
    suspend fun createOrder(order: OrderDto): Long
    suspend fun updateOrder(order: OrderDto, baseServerVer: Int): OrderDto
    suspend fun updateRepLocation(repId: String, lat: Double, lng: Double, atMs: Long)

    // Manager real-time & action methods
    fun observeCheckInsByDate(visitDate: String): Flow<List<CheckInDto>>
    fun observeOrdersByDate(visitDate: String): Flow<List<OrderDto>>
    fun observeAllReps(): Flow<List<UserProfileDto>>
    suspend fun getCheckInById(checkInId: String): CheckInDto?
    suspend fun getOrderById(orderId: String): OrderDto?
    suspend fun cancelOrder(orderId: String, reason: String)
    suspend fun markOrderReviewed(orderId: String)
    suspend fun loadPhotoBytes(photoPath: String): ByteArray?
}
