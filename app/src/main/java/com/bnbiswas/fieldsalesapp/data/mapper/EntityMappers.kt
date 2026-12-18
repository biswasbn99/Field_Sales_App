package com.bnbiswas.fieldsalesapp.data.mapper

import com.bnbiswas.fieldsalesapp.data.local.entity.CheckInEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.OrderEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.OrderLineEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.ProductEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.ShopEntity
import com.bnbiswas.fieldsalesapp.data.remote.dto.CheckInDto
import com.bnbiswas.fieldsalesapp.data.remote.dto.OrderDto
import com.bnbiswas.fieldsalesapp.data.remote.dto.ProductDto
import com.bnbiswas.fieldsalesapp.data.remote.dto.ShopDto
import com.bnbiswas.fieldsalesapp.domain.model.CheckInOutcome
import com.bnbiswas.fieldsalesapp.domain.model.LocationSource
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

fun CheckInDto.toEntity() = CheckInEntity(
    id = id,
    repId = repId,
    shopId = shopId,
    shopName = shopName,
    visitDate = visitDate,
    lat = lat,
    lng = lng,
    accuracyM = accuracyM,
    locationSource = runCatching { LocationSource.valueOf(locationSource) }.getOrDefault(LocationSource.GPS),
    locationAgeMs = 0L,
    distanceFromShopM = distanceFromShopM,
    isMock = "MOCK_LOCATION" in flags,
    flags = flags,
    outOfRangeReason = outOfRangeReason,
    outcome = runCatching { CheckInOutcome.valueOf(outcome) }.getOrDefault(CheckInOutcome.NO_ORDER),
    noOrderReason = noOrderReason,
    note = note,
    photoLocalPath = photoUrl ?: photoPath,
    photoRemotePath = photoPath,
    photoSizeBytes = 0L,
    clientTime = clientTime,
    elapsedRealtimeAtCapture = 0L,
    bootCountOrAnchor = 0L,
    syncStatus = SyncStatus.SYNCED,
    syncedAt = syncedAt,
    createdAt = clientTime
)

fun OrderDto.toEntity(syncStatus: SyncStatus = SyncStatus.SYNCED): Pair<OrderEntity, List<OrderLineEntity>> {
    val orderEntity = OrderEntity(
        id = id,
        repId = repId,
        shopId = shopId,
        customerName = shopName,
        address = "",
        lat = lat,
        lng = lng,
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
