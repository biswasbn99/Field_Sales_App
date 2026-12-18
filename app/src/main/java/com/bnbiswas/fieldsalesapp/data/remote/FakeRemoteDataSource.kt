package com.bnbiswas.fieldsalesapp.data.remote

import com.bnbiswas.fieldsalesapp.data.remote.dto.CheckInDto
import com.bnbiswas.fieldsalesapp.data.remote.dto.OrderDto
import com.bnbiswas.fieldsalesapp.data.remote.dto.ProductDto
import com.bnbiswas.fieldsalesapp.data.remote.dto.ShopDto
import com.bnbiswas.fieldsalesapp.data.remote.dto.UserProfileDto
import com.bnbiswas.fieldsalesapp.domain.model.OrderStatus
import com.bnbiswas.fieldsalesapp.domain.model.UserRole
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/**
 * In-memory fake implementation of RemoteDataSource & PhotoUploader for JVM unit tests.
 * Supports simulated delays, transient/permanent errors, server-side price changes,
 * and manager cancellations.
 */
class FakeRemoteDataSource : RemoteDataSource, PhotoUploader {
    var simulatedDelayMs: Long = 0L
    var sessionValid: Boolean = true
    var currentUser: UserProfileDto? = UserProfileDto("rep-1", "Demo Rep", "rep1@demo.com", UserRole.REP, true)

    val shops = linkedMapOf<String, ShopDto>()
    val products = linkedMapOf<String, ProductDto>()
    val checkIns = linkedMapOf<String, CheckInDto>()
    val orders = linkedMapOf<String, OrderDto>()

    val uploadOrderLog = mutableListOf<String>()
    private val nextFailuresByEntityId = mutableMapOf<String, MutableList<RemoteCallException>>()

    private val checkInFlow = MutableStateFlow<List<CheckInDto>>(emptyList())
    private val orderFlow = MutableStateFlow<List<OrderDto>>(emptyList())

    fun enqueueFailures(entityId: String, vararg exceptions: RemoteCallException) {
        nextFailuresByEntityId.getOrPut(entityId) { mutableListOf() }.addAll(exceptions)
    }

    private suspend fun maybeDelayAndFail(entityId: String? = null) {
        if (simulatedDelayMs > 0) delay(simulatedDelayMs)
        if (entityId != null) {
            val queue = nextFailuresByEntityId[entityId]
            if (!queue.isNullOrEmpty()) {
                throw queue.removeAt(0)
            }
        }
    }

    override suspend fun uploadCheckInPhoto(
        repId: String,
        checkInId: String,
        localFilePath: String
    ): Pair<String, String> {
        maybeDelayAndFail("photo:$checkInId")
        val path = "checkin-photos/$repId/$checkInId.jpg"
        return path to "https://fake.storage/$path"
    }

    override suspend fun signIn(email: String, password: String): UserProfileDto {
        maybeDelayAndFail()
        return currentUser ?: throw RemoteCallException(RemoteExceptionCode.Auth, "Invalid credentials")
    }

    override suspend fun signOut() {
        currentUser = null
    }

    override fun currentUid(): String? = currentUser?.uid

    override suspend fun verifySessionValid(): Boolean = sessionValid && currentUser != null

    override suspend fun pullAssignedShops(repId: String, updatedAfter: Long): List<ShopDto> {
        maybeDelayAndFail()
        return shops.values.filter { it.assignedRepId == repId && it.updatedAt > updatedAfter }
    }

    override suspend fun pullProducts(updatedAfter: Long): List<ProductDto> {
        maybeDelayAndFail()
        return products.values.filter { it.updatedAt > updatedAfter }
    }

    override suspend fun pullRepCheckIns(repId: String): List<CheckInDto> {
        maybeDelayAndFail()
        return checkIns.values.filter { it.repId == repId }
    }

    override suspend fun pullRepOrders(repId: String, updatedAfter: Long): List<OrderDto> {
        maybeDelayAndFail()
        return orders.values.filter { it.repId == repId && it.updatedAt > updatedAfter }
    }

    override suspend fun uploadCheckIn(checkIn: CheckInDto): Long {
        maybeDelayAndFail(checkIn.id)
        uploadOrderLog.add(checkIn.id)
        val now = System.currentTimeMillis()
        checkIns[checkIn.id] = checkIn.copy(syncedAt = now)
        checkInFlow.value = checkIns.values.toList()
        return now
    }

    override suspend fun createOrder(order: OrderDto): Long {
        maybeDelayAndFail(order.id)
        uploadOrderLog.add(order.id)
        val now = System.currentTimeMillis()
        orders[order.id] = order.copy(serverVer = 1, syncedAt = now, updatedAt = now)
        orderFlow.value = orders.values.toList()
        return now
    }

    override suspend fun updateOrder(order: OrderDto, baseServerVer: Int): OrderDto {
        maybeDelayAndFail(order.id)
        val existing = orders[order.id]
            ?: throw RemoteCallException(RemoteExceptionCode.Permanent, "Order not found")
        if (existing.status == OrderStatus.CANCELLED.name) {
            throw RemoteCallException(RemoteExceptionCode.Conflict, "Order cancelled by manager")
        }
        if (existing.serverVer != baseServerVer) {
            throw RemoteCallException(RemoteExceptionCode.Conflict, "Version conflict")
        }
        uploadOrderLog.add("update:${order.id}")
        val now = System.currentTimeMillis()
        val updated = order.copy(serverVer = existing.serverVer + 1, syncedAt = now, updatedAt = now)
        orders[order.id] = updated
        orderFlow.value = orders.values.toList()
        return updated
    }

    override suspend fun updateRepLocation(repId: String, lat: Double, lng: Double, atMs: Long) {
        currentUser = currentUser?.takeIf { it.uid == repId }?.copy(
            lastLat = lat,
            lastLng = lng,
            lastLocationAt = atMs
        )
    }

    override fun observeCheckInsByDate(visitDate: String): Flow<List<CheckInDto>> =
        checkInFlow.map { list -> list.filter { it.visitDate == visitDate } }

    override fun observeOrdersByDate(visitDate: String): Flow<List<OrderDto>> =
        orderFlow.map { list -> list.filter { it.visitDate == visitDate } }

    override fun observeAllReps(): Flow<List<UserProfileDto>> =
        MutableStateFlow(listOfNotNull(currentUser))

    override suspend fun getCheckInById(checkInId: String): CheckInDto? = checkIns[checkInId]

    override suspend fun getOrderById(orderId: String): OrderDto? = orders[orderId]

    override suspend fun cancelOrder(orderId: String, reason: String) {
        val existing = orders[orderId] ?: return
        val now = System.currentTimeMillis()
        orders[orderId] = existing.copy(
            status = OrderStatus.CANCELLED.name,
            cancelledReason = reason,
            serverVer = existing.serverVer + 1,
            updatedAt = now
        )
        orderFlow.value = orders.values.toList()
    }

    override suspend fun markOrderReviewed(orderId: String) {
        val existing = orders[orderId] ?: return
        orders[orderId] = existing.copy(reviewed = true, updatedAt = System.currentTimeMillis())
        orderFlow.value = orders.values.toList()
    }

    override suspend fun loadPhotoBytes(photoPath: String): ByteArray? = null
}
