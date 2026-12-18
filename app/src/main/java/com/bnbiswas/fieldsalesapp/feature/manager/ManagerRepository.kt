package com.bnbiswas.fieldsalesapp.feature.manager

import com.bnbiswas.fieldsalesapp.data.remote.RemoteDataSource
import com.bnbiswas.fieldsalesapp.data.remote.dto.CheckInDto
import com.bnbiswas.fieldsalesapp.data.remote.dto.OrderDto
import com.bnbiswas.fieldsalesapp.data.remote.dto.UserProfileDto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import javax.inject.Inject
import javax.inject.Singleton

data class RepDailySummary(
    val repId: String,
    val repName: String,
    val visitsCount: Int,
    val ordersCount: Int,
    val totalPaisa: Long,
    val flagCount: Int,
    val lastSyncMs: Long?,
    val lastLat: Double? = null,
    val lastLng: Double? = null,
    val lastLocationAt: Long? = null
)

@Singleton
class ManagerRepository @Inject constructor(
    private val remote: RemoteDataSource
) {
    fun observeRepSummaries(visitDate: String): Flow<List<RepDailySummary>> {
        return combine(
            remote.observeAllReps(),
            remote.observeCheckInsByDate(visitDate),
            remote.observeOrdersByDate(visitDate)
        ) { reps, checkIns, orders ->
            val repIds = (reps.map { it.uid } + checkIns.map { it.repId } + orders.map { it.repId }).distinct()
            val nameById = reps.associate { it.uid to it.name }
            val repById = reps.associateBy { it.uid }

            repIds.map { repId ->
                val repCheckIns = checkIns.filter { it.repId == repId }
                val repOrders = orders.filter { it.repId == repId }
                val profile = repById[repId]
                val name = nameById[repId]
                    ?: repCheckIns.firstOrNull()?.repName?.takeIf { it.isNotBlank() }
                    ?: repOrders.firstOrNull()?.repName?.takeIf { it.isNotBlank() }
                    ?: repId
                val lastSync = (repCheckIns.mapNotNull { it.syncedAt } + repOrders.mapNotNull { it.syncedAt }).maxOrNull()
                val flags = repCheckIns.sumOf { ci -> ci.flags.count { it != "VERIFIED" } } +
                    repOrders.sumOf { it.flags.size }

                RepDailySummary(
                    repId = repId,
                    repName = name,
                    visitsCount = repCheckIns.size,
                    ordersCount = repOrders.size,
                    totalPaisa = repOrders.filter { it.status == "PLACED" }.sumOf { it.totalPaisa },
                    flagCount = flags,
                    lastSyncMs = lastSync,
                    lastLat = profile?.lastLat,
                    lastLng = profile?.lastLng,
                    lastLocationAt = profile?.lastLocationAt
                )
            }.sortedBy { it.repName }
        }
    }

    fun observeCheckInsForRep(visitDate: String, repId: String): Flow<List<CheckInDto>> =
        remote.observeCheckInsByDate(visitDate).combine(
            kotlinx.coroutines.flow.flowOf(repId)
        ) { list, id -> list.filter { it.repId == id }.sortedByDescending { it.clientTime } }

    fun observeOrdersForRep(visitDate: String, repId: String): Flow<List<OrderDto>> =
        remote.observeOrdersByDate(visitDate).combine(
            kotlinx.coroutines.flow.flowOf(repId)
        ) { list, id -> list.filter { it.repId == id }.sortedByDescending { it.clientTime } }

    suspend fun getCheckInById(checkInId: String): CheckInDto? = remote.getCheckInById(checkInId)
    suspend fun getOrderById(orderId: String): OrderDto? = remote.getOrderById(orderId)
    suspend fun cancelOrder(orderId: String, reason: String) = remote.cancelOrder(orderId, reason)
    suspend fun markOrderReviewed(orderId: String) = remote.markOrderReviewed(orderId)
    suspend fun loadPhotoBytes(photoPath: String): ByteArray? = remote.loadPhotoBytes(photoPath)
}
