package com.bnbiswas.fieldsalesapp.sync

import com.bnbiswas.fieldsalesapp.core.notification.AppNotifier
import com.bnbiswas.fieldsalesapp.core.time.TrustedClock
import com.bnbiswas.fieldsalesapp.data.local.AppDatabase
import com.bnbiswas.fieldsalesapp.data.local.entity.AlertEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.OrderEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.OrderLineEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.ProductEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.ShopEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.SyncLogEntity
import com.bnbiswas.fieldsalesapp.data.mapper.toEntity
import com.bnbiswas.fieldsalesapp.data.remote.dto.OrderDto
import com.bnbiswas.fieldsalesapp.domain.model.AlertType
import com.bnbiswas.fieldsalesapp.domain.model.OrderStatus
import com.bnbiswas.fieldsalesapp.domain.model.SyncStatus
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class LineEvaluationResult(
    val orderFlags: List<String>,
    val updatedLines: List<OrderLineEntity>,
    val hasPriceChange: Boolean
)

@Singleton
class ConflictResolver @Inject constructor(
    private val db: AppDatabase,
    private val notifier: AppNotifier,
    private val clock: TrustedClock
) {
    private val orderDao = db.orderDao()
    private val queueDao = db.syncQueueDao()
    private val logDao = db.syncLogDao()
    private val alertDao = db.alertDao()

    suspend fun resolvePulledOrders(pulledOrders: List<OrderDto>) {
        val now = clock.nowMillis()
        for (remoteOrder in pulledOrders) {
            val local = orderDao.getOrderWithLines(remoteOrder.id)
            val remoteStatus = runCatching { OrderStatus.valueOf(remoteOrder.status) }
                .getOrDefault(OrderStatus.PLACED)

            if (remoteStatus == OrderStatus.CANCELLED) {
                val cancelledCount = queueDao.cancelPendingEditsForOrder(
                    orderId = remoteOrder.id,
                    reason = "Order cancelled by manager"
                )
                val (entity, lines) = remoteOrder.toEntity(SyncStatus.SYNCED)
                orderDao.replaceOrderFromServer(entity, lines)

                if (local != null && (local.order.status != OrderStatus.CANCELLED || cancelledCount > 0)) {
                    val msg = if (cancelledCount > 0) {
                        "Order for ${remoteOrder.shopName} was cancelled by the manager. Your pending changes were discarded."
                    } else {
                        "Order for ${remoteOrder.shopName} was cancelled by the manager."
                    }
                    logDao.insert(
                        SyncLogEntity(
                            opId = null,
                            orderId = remoteOrder.id,
                            event = "CONFLICT_CANCELLED",
                            status = "RESOLVED_SERVER_WINS",
                            msg = msg,
                            createdAt = now
                        )
                    )
                    alertDao.insert(
                        AlertEntity(
                            id = UUID.randomUUID().toString(),
                            type = AlertType.ORDER_CANCELLED,
                            orderId = remoteOrder.id,
                            message = msg,
                            seen = false,
                            createdAt = now
                        )
                    )
                    notifier.showSyncAlert("Order Cancelled", msg)
                }
                continue
            }

            if (local == null) {
                val (entity, lines) = remoteOrder.toEntity(SyncStatus.SYNCED)
                orderDao.replaceOrderFromServer(entity, lines)
            } else if (local.order.serverVer > 0 && remoteOrder.serverVer != local.order.serverVer) {
                val cancelledCount = queueDao.cancelPendingEditsForOrder(
                    orderId = remoteOrder.id,
                    reason = "Order modified on server (serverVer=${remoteOrder.serverVer})"
                )
                val (entity, lines) = remoteOrder.toEntity(SyncStatus.SYNCED)
                orderDao.replaceOrderFromServer(entity, lines)

                if (cancelledCount > 0) {
                    val msg = "Order for ${remoteOrder.shopName} was updated by the manager. Your pending edit was replaced."
                    logDao.insert(
                        SyncLogEntity(
                            opId = null,
                            orderId = remoteOrder.id,
                            event = "CONFLICT_VERSION",
                            status = "RESOLVED_SERVER_WINS",
                            msg = msg,
                            createdAt = now
                        )
                    )
                    alertDao.insert(
                        AlertEntity(
                            id = UUID.randomUUID().toString(),
                            type = AlertType.ORDER_CHANGED,
                            orderId = remoteOrder.id,
                            message = msg,
                            seen = false,
                            createdAt = now
                        )
                    )
                    notifier.showSyncAlert("Order Updated", msg)
                }
            }
        }
    }

    fun evaluateOrderForSync(
        order: OrderEntity,
        lines: List<OrderLineEntity>,
        productsById: Map<String, ProductEntity>,
        shop: ShopEntity?
    ): LineEvaluationResult {
        val orderFlags = order.flags.toMutableSet()
        var hasPriceChange = false

        if (shop == null || !shop.active || shop.assignedRepId != order.repId) {
            orderFlags += FLAG_SHOP_CHANGED
        }

        val updatedLines = lines.map { line ->
            val product = productsById[line.productId]
            val lineFlags = line.lineFlags.toMutableSet()
            var currentPriceAtSync = line.currentPricePaisaAtSync

            if (product == null || !product.active) {
                lineFlags += FLAG_PRODUCT_UNAVAILABLE
                orderFlags += FLAG_PRODUCT_UNAVAILABLE
            } else if (product.priceVersion != line.priceVersion || product.pricePaisa != line.unitPricePaisa) {
                lineFlags += FLAG_PRICE_CHANGED
                orderFlags += FLAG_PRICE_CHANGED
                currentPriceAtSync = product.pricePaisa
                hasPriceChange = true
            }

            line.copy(
                currentPricePaisaAtSync = currentPriceAtSync,
                lineFlags = lineFlags.toList()
            )
        }

        return LineEvaluationResult(
            orderFlags = orderFlags.toList(),
            updatedLines = updatedLines,
            hasPriceChange = hasPriceChange
        )
    }

    companion object {
        const val FLAG_PRICE_CHANGED = "PRICE_CHANGED"
        const val FLAG_PRODUCT_UNAVAILABLE = "PRODUCT_UNAVAILABLE"
        const val FLAG_SHOP_CHANGED = "SHOP_CHANGED"
        const val FLAG_CLOCK_SKEW = "CLOCK_SKEW"
    }
}
