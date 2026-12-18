package com.bnbiswas.fieldsalesapp.sync

import com.bnbiswas.fieldsalesapp.core.time.TrustedClock
import com.bnbiswas.fieldsalesapp.data.local.AppDatabase
import com.bnbiswas.fieldsalesapp.data.local.entity.SyncLogEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.SyncMetaEntity
import com.bnbiswas.fieldsalesapp.data.mapper.toEntity
import com.bnbiswas.fieldsalesapp.data.remote.RemoteDataSource
import com.bnbiswas.fieldsalesapp.data.remote.dto.OrderDto
import javax.inject.Inject
import javax.inject.Singleton

data class PullResult(
    val shopsUpdated: Int,
    val productsUpdated: Int,
    val pulledOrders: List<OrderDto>
)

@Singleton
class PullSyncer @Inject constructor(
    private val db: AppDatabase,
    private val remote: RemoteDataSource,
    private val clock: TrustedClock
) {
    private val shopDao = db.shopDao()
    private val productDao = db.productDao()
    private val checkInDao = db.checkInDao()
    private val metaDao = db.syncMetaDao()
    private val logDao = db.syncLogDao()

    suspend fun pullAll(repId: String): PullResult {
        val now = clock.nowMillis()
        logDao.insert(
            SyncLogEntity(
                opId = null,
                orderId = null,
                event = "PULL_START",
                status = "STARTED",
                msg = null,
                createdAt = now
            )
        )

        val lastShops = metaDao.getValue(KEY_LAST_PULL_SHOPS)?.toLongOrNull() ?: 0L
        val lastProducts = metaDao.getValue(KEY_LAST_PULL_PRODUCTS)?.toLongOrNull() ?: 0L
        val lastOrders = metaDao.getValue(KEY_LAST_PULL_ORDERS)?.toLongOrNull() ?: 0L

        val shops = remote.pullAssignedShops(repId, lastShops)
        if (shops.isNotEmpty()) {
            shopDao.upsertAll(shops.map { it.toEntity() })
            val maxUpdated = maxOf(lastShops, shops.maxOf { it.updatedAt })
            metaDao.upsert(SyncMetaEntity(KEY_LAST_PULL_SHOPS, maxUpdated.toString()))
        }

        val products = remote.pullProducts(lastProducts)
        if (products.isNotEmpty()) {
            productDao.upsertAll(products.map { it.toEntity() })
            val maxUpdated = maxOf(lastProducts, products.maxOf { it.updatedAt })
            metaDao.upsert(SyncMetaEntity(KEY_LAST_PULL_PRODUCTS, maxUpdated.toString()))
        }

        // Pull check-ins before orders so OrderEntity.checkInId foreign key is satisfied on re-login
        val checkIns = remote.pullRepCheckIns(repId)
        for (ci in checkIns) {
            val existing = checkInDao.getById(ci.id)
            if (existing == null) {
                checkInDao.upsert(ci.toEntity())
            }
        }

        val orders = remote.pullRepOrders(repId, lastOrders)
        if (orders.isNotEmpty()) {
            val maxUpdated = maxOf(lastOrders, orders.maxOf { it.updatedAt })
            metaDao.upsert(SyncMetaEntity(KEY_LAST_PULL_ORDERS, maxUpdated.toString()))
        }

        metaDao.upsert(SyncMetaEntity(KEY_LAST_DATA_UPDATED, now.toString()))
        logDao.insert(
            SyncLogEntity(
                opId = null,
                orderId = null,
                event = "PULL_OK",
                status = "OK",
                msg = "shops=${shops.size}, products=${products.size}, orders=${orders.size}",
                createdAt = clock.nowMillis()
            )
        )

        return PullResult(
            shopsUpdated = shops.size,
            productsUpdated = products.size,
            pulledOrders = orders
        )
    }

    companion object {
        const val KEY_LAST_PULL_SHOPS = "lastPullShops"
        const val KEY_LAST_PULL_PRODUCTS = "lastPullProducts"
        const val KEY_LAST_PULL_ORDERS = "lastPullOrders"
        const val KEY_LAST_DATA_UPDATED = "lastDataUpdatedAt"
        const val KEY_LAST_SUCCESSFUL_SYNC = "lastSuccessfulSync"
    }
}
