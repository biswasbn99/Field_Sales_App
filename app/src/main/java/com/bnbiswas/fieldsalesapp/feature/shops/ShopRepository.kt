package com.bnbiswas.fieldsalesapp.feature.shops

import com.bnbiswas.fieldsalesapp.core.location.DistanceCalculator
import com.bnbiswas.fieldsalesapp.core.time.BusinessDate
import com.bnbiswas.fieldsalesapp.core.time.TrustedClock
import com.bnbiswas.fieldsalesapp.data.local.AppDatabase
import com.bnbiswas.fieldsalesapp.data.local.entity.CheckInEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.ShopEntity
import com.bnbiswas.fieldsalesapp.domain.model.CheckInOutcome
import com.bnbiswas.fieldsalesapp.domain.model.OrderStatus
import com.bnbiswas.fieldsalesapp.sync.PullSyncer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import javax.inject.Inject
import javax.inject.Singleton

enum class ShopVisitStatus {
    NOT_VISITED,
    VISITED,
    ORDER_TAKEN
}

data class ShopListItem(
    val shop: ShopEntity,
    val status: ShopVisitStatus,
    val isVisited: Boolean,
    val lastVisitedAt: Long?,
    val distanceMeters: Double?
)

@Singleton
class ShopRepository @Inject constructor(
    private val db: AppDatabase,
    private val pullSyncer: PullSyncer,
    private val clock: TrustedClock
) {
    fun observeShopsWithStatus(
        repId: String,
        currentLatLng: Flow<Pair<Double, Double>?>
    ): Flow<List<ShopListItem>> {
        val visitDate = BusinessDate.toVisitDate(clock.nowMillis())
        return combine(
            db.shopDao().observeAssignedShops(),
            db.checkInDao().observeByDate(repId, visitDate),
            db.orderDao().observeOrdersWithLinesByDate(repId, visitDate),
            currentLatLng
        ) { shops, checkIns, orders, latLng ->
            val orderShopIds = orders
                .filter { it.order.status == OrderStatus.PLACED }
                .map { it.order.shopId }
                .toSet()
            val checkInByShop = checkIns.groupBy { it.shopId }

            shops.map { shop ->
                val shopCheckIns: List<CheckInEntity> = checkInByShop[shop.id].orEmpty()
                val status = when {
                    shop.id in orderShopIds || shopCheckIns.any { it.outcome == CheckInOutcome.ORDER_TAKEN } ->
                        ShopVisitStatus.ORDER_TAKEN
                    shopCheckIns.isNotEmpty() -> ShopVisitStatus.VISITED
                    else -> ShopVisitStatus.NOT_VISITED
                }
                val lastVisitedAt = shopCheckIns.maxOfOrNull { it.clientTime }
                val isVisited = shopCheckIns.isNotEmpty() || shop.id in orderShopIds
                val dist = latLng?.let { (lat, lng) ->
                    DistanceCalculator.distanceMeters(lat, lng, shop.lat, shop.lng)
                }
                ShopListItem(
                    shop = shop,
                    status = status,
                    isVisited = isVisited,
                    lastVisitedAt = lastVisitedAt,
                    distanceMeters = dist
                )
            }.sortedWith(
                compareBy<ShopListItem> { it.distanceMeters ?: Double.MAX_VALUE }
                    .thenBy { it.shop.name }
            )
        }
    }

    suspend fun getShopById(shopId: String): ShopEntity? = db.shopDao().getById(shopId)

    suspend fun pullMasterData(repId: String) {
        pullSyncer.pullAll(repId)
    }
}
