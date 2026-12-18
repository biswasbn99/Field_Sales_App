package com.bnbiswas.fieldsalesapp.domain.usecase

import com.bnbiswas.fieldsalesapp.core.common.AppError
import com.bnbiswas.fieldsalesapp.core.common.AppResult
import com.bnbiswas.fieldsalesapp.core.common.Constants
import com.bnbiswas.fieldsalesapp.core.time.TrustedClock
import com.bnbiswas.fieldsalesapp.data.local.dao.OrderDao
import com.bnbiswas.fieldsalesapp.data.local.entity.OrderEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.OrderLineEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.SyncLogEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.SyncQueueEntity
import com.bnbiswas.fieldsalesapp.domain.model.OrderStatus
import com.bnbiswas.fieldsalesapp.domain.model.QueueOpType
import com.bnbiswas.fieldsalesapp.domain.model.QueueState
import com.bnbiswas.fieldsalesapp.domain.model.SyncStatus
import java.util.UUID
import javax.inject.Inject

data class EditOrderRequest(
    val orderId: String,
    val items: List<OrderLineInput>,
    val note: String?
)

class EditOrderUseCase @Inject constructor(
    private val orderDao: OrderDao,
    private val clock: TrustedClock
) {
    suspend operator fun invoke(req: EditOrderRequest): AppResult<OrderEntity> {
        if (req.items.isEmpty()) {
            return AppResult.Error(AppError.Validation("Order must contain at least one product."))
        }
        val invalidQty = req.items.firstOrNull { it.qty < Constants.MIN_ORDER_QTY || it.qty > Constants.MAX_ORDER_QTY }
        if (invalidQty != null) {
            return AppResult.Error(
                AppError.Validation("Quantity for ${invalidQty.product.name} must be between 1 and 9,999.")
            )
        }

        val existing = orderDao.getOrderWithLines(req.orderId)
            ?: return AppResult.Error(AppError.Validation("Order not found."))

        if (existing.order.status != OrderStatus.PLACED) {
            return AppResult.Error(AppError.Conflict("Cancelled orders cannot be edited."))
        }

        val now = clock.nowMillis()
        val totalPaisa = req.items.sumOf { it.product.pricePaisa * it.qty.toLong() }
        val opId = UUID.randomUUID().toString()

        val updatedOrder = existing.order.copy(
            totalPaisa = totalPaisa,
            note = req.note?.takeIf { it.isNotBlank() },
            syncStatus = SyncStatus.PENDING,
            updatedAt = now
        )

        val updatedLines = req.items.map { item ->
            OrderLineEntity(
                id = UUID.randomUUID().toString(),
                orderId = existing.order.id,
                productId = item.product.id,
                productName = item.product.name,
                qty = item.qty,
                unitPricePaisa = item.product.pricePaisa,
                priceVersion = item.product.priceVersion,
                currentPricePaisaAtSync = null,
                lineFlags = emptyList()
            )
        }

        val queueItem = SyncQueueEntity(
            opId = opId,
            orderId = updatedOrder.id,
            entityId = updatedOrder.id,
            type = QueueOpType.UPDATE_ORDER,
            payload = existing.order.serverVer.toString(),
            state = QueueState.PENDING,
            attempts = 0,
            nextRetryAt = 0L,
            err = null,
            createdAt = now
        )

        val log = SyncLogEntity(
            opId = opId,
            orderId = updatedOrder.id,
            event = "ENQUEUED",
            status = "PENDING",
            msg = "Order edit queued (baseVer=${existing.order.serverVer})",
            createdAt = now
        )

        orderDao.updateOrderWithOutbox(updatedOrder, updatedLines, queueItem, log)
        return AppResult.Success(updatedOrder)
    }
}
