package com.bnbiswas.fieldsalesapp.data.mapper

import com.bnbiswas.fieldsalesapp.data.local.entity.OrderEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.OrderLineEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.ProductEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.ShopEntity
import com.bnbiswas.fieldsalesapp.data.remote.dto.OrderDto
import com.bnbiswas.fieldsalesapp.data.remote.dto.ProductDto
import com.bnbiswas.fieldsalesapp.data.remote.dto.ShopDto
import com.bnbiswas.fieldsalesapp.domain.model.OrderStatus
import com.bnbiswas.fieldsalesapp.domain.model.SyncStatus
import java.util.UUID

fun ShopDto.toEntity() = ShopEntity(
    id = id,
    name = name,
    address = address,
    lat = lat,
    lng = lng,
    assignedRepId = assignedRepId,
    active = active,
    updatedAt = updatedAt
)

fun ProductDto.toEntity() = ProductEntity(
    id = id,
    name = name,
    sku = sku,
    unit = unit,
    pricePaisa = pricePaisa,
    priceVersion = priceVersion,
    active = active,
    updatedAt = updatedAt
)

fun OrderDto.toEntity(syncStatus: SyncStatus = SyncStatus.SYNCED): Pair<OrderEntity, List<OrderLineEntity>> {
    val orderEntity = OrderEntity(
        id = id,
        repId = repId,
        shopId = shopId,
        customerName = shopName,
        address = "",
        lat = 0.0,
        lng = 0.0,
        checkInId = checkInId,
        visitDate = visitDate,
        status = runCatching { OrderStatus.valueOf(status) }.getOrDefault(OrderStatus.PLACED),
        syncStatus = syncStatus,
        serverVer = serverVer,
        totalPaisa = totalPaisa,
        note = note,
        flags = flags,
        reviewed = reviewed,
        cancelledReason = cancelledReason,
        clientTime = clientTime,
        updatedAt = updatedAt,
        createdAt = clientTime
    )
    val lineEntities = lines.map { line ->
        OrderLineEntity(
            id = "${id}_${line.productId}_${UUID.randomUUID().toString().take(8)}",
            orderId = id,
            productId = line.productId,
            productName = line.name,
            qty = line.qty,
            unitPricePaisa = line.unitPricePaisa,
            priceVersion = line.priceVersion,
            currentPricePaisaAtSync = line.currentPricePaisaAtSync,
            lineFlags = line.lineFlags
        )
    }
    return orderEntity to lineEntities
}
