package com.bnbiswas.fieldsalesapp.domain.usecase

import com.bnbiswas.fieldsalesapp.core.common.AppError
import com.bnbiswas.fieldsalesapp.core.common.AppResult
import com.bnbiswas.fieldsalesapp.core.common.Constants
import com.bnbiswas.fieldsalesapp.core.time.BusinessDate
import com.bnbiswas.fieldsalesapp.core.time.TrustedClock
import com.bnbiswas.fieldsalesapp.data.local.dao.CheckInDao
import com.bnbiswas.fieldsalesapp.data.local.dao.OrderDao
import com.bnbiswas.fieldsalesapp.data.local.entity.OrderEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.OrderLineEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.ProductEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.ShopEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.SyncLogEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.SyncQueueEntity
import com.bnbiswas.fieldsalesapp.domain.model.OrderStatus
import com.bnbiswas.fieldsalesapp.domain.model.QueueOpType
import com.bnbiswas.fieldsalesapp.domain.model.QueueState
import com.bnbiswas.fieldsalesapp.domain.model.SyncStatus
import java.util.UUID
import javax.inject.Inject

data class OrderLineInput(
    val product: ProductEntity,
    val qty: Int
)

data class PlaceOrderRequest(
    val orderId: String = UUID.randomUUID().toString(),
    val repId: String,
    val shop: ShopEntity,
    val checkInId: String,
    val items: List<OrderLineInput>,
    val note: String?
)

class PlaceOrderUseCase @Inject constructor(
    private val checkInDao: CheckInDao,
    private val orderDao: OrderDao,
    private val clock: TrustedClock
) {
    suspend operator fun invoke(req: PlaceOrderRequest): AppResult<OrderEntity> {
        if (req.items.isEmpty()) {
            return AppResult.Error(AppError.Validation("Add at least one product to the order."))
        }
        val invalidQty = req.items.firstOrNull { it.qty < Constants.MIN_ORDER_QTY || it.qty > Constants.MAX_ORDER_QTY }
        if (invalidQty != null) {
            return AppResult.Error(
                AppError.Validation("Quantity for ${invalidQty.product.name} must be between 1 and 9,999.")
            )
        }

        val now = clock.nowMillis()
        val visitDate = BusinessDate.toVisitDate(now)
        val checkIn = checkInDao.getById(req.checkInId)
        if (checkIn == null || checkIn.shopId != req.shop.id || checkIn.visitDate != visitDate) {
            return AppResult.Error(
                AppError.Validation("Order must be linked to a same-day check-in at this shop.")
            )
        }

        val totalPaisa = req.items.sumOf { it.product.pricePaisa * it.qty.toLong() }
        val opId = UUID.randomUUID().toString()

        val order = OrderEntity(
            id = req.orderId,
            repId = req.repId,
            shopId = req.shop.id,
            customerName = req.shop.name,
            address = req.shop.address,
            lat = checkIn.lat,
            lng = checkIn.lng,
            checkInId = checkIn.id,
            visitDate = visitDate,
            status = OrderStatus.PLACED,
            syncStatus = SyncStatus.PENDING,
            serverVer = 0,
            totalPaisa = totalPaisa,
            note = req.note?.takeIf { it.isNotBlank() },
            flags = emptyList(),
            reviewed = false,
            cancelledReason = null,
            clientTime = now,
            updatedAt = now,
            createdAt = now
        )

        val lines = req.items.map { item ->
            OrderLineEntity(
                id = UUID.randomUUID().toString(),
                orderId = order.id,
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
            orderId = order.id,
            entityId = order.id,
            type = QueueOpType.CREATE_ORDER,
            payload = order.id,
            state = QueueState.PENDING,
            attempts = 0,
            nextRetryAt = 0L,
            err = null,
            createdAt = now
        )

        val log = SyncLogEntity(
            opId = opId,
            orderId = order.id,
            event = "ENQUEUED",
            status = "PENDING",
            msg = "Order queued for ${req.shop.name}",
            createdAt = now
        )

        orderDao.insertOrderWithOutbox(order, lines, queueItem, log)
        return AppResult.Success(order)
    }
}
