package com.bnbiswas.fieldsalesapp.sync

import com.bnbiswas.fieldsalesapp.BuildConfig
import com.bnbiswas.fieldsalesapp.core.common.Constants
import com.bnbiswas.fieldsalesapp.core.notification.AppNotifier
import com.bnbiswas.fieldsalesapp.core.time.TrustedClock
import com.bnbiswas.fieldsalesapp.data.local.AppDatabase
import com.bnbiswas.fieldsalesapp.data.local.entity.AlertEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.SyncLogEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.SyncQueueEntity
import com.bnbiswas.fieldsalesapp.data.remote.PhotoUploader
import com.bnbiswas.fieldsalesapp.data.remote.RemoteCallException
import com.bnbiswas.fieldsalesapp.data.remote.RemoteDataSource
import com.bnbiswas.fieldsalesapp.data.remote.dto.CheckInDto
import com.bnbiswas.fieldsalesapp.data.remote.dto.OrderDto
import com.bnbiswas.fieldsalesapp.data.remote.dto.OrderLineDto
import com.bnbiswas.fieldsalesapp.domain.model.AlertType
import com.bnbiswas.fieldsalesapp.domain.model.QueueOpType
import com.bnbiswas.fieldsalesapp.domain.model.QueueState
import com.bnbiswas.fieldsalesapp.domain.model.SyncStatus
import com.bnbiswas.fieldsalesapp.feature.auth.AuthRepository
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

enum class PushStopReason {
    COMPLETED,
    AUTH_REQUIRED
}

@Singleton
class PushSyncer @Inject constructor(
    private val db: AppDatabase,
    private val remote: RemoteDataSource,
    private val photoUploader: PhotoUploader,
    private val conflictResolver: ConflictResolver,
    private val notifier: AppNotifier,
    private val clock: TrustedClock
) {
    private val queueDao = db.syncQueueDao()
    private val checkInDao = db.checkInDao()
    private val orderDao = db.orderDao()
    private val productDao = db.productDao()
    private val shopDao = db.shopDao()
    private val logDao = db.syncLogDao()
    private val alertDao = db.alertDao()
    private val metaDao = db.syncMetaDao()

    suspend fun pushPending(): PushStopReason {
        val now = clock.nowMillis()
        val items = queueDao.getReadyPending(now)
        val repName = metaDao.getValue(AuthRepository.KEY_NAME) ?: ""

        for (item in items) {
            if (queueDao.getState(item.seq) != QueueState.PENDING) continue
            queueDao.updateState(item.seq, QueueState.IN_PROGRESS, item.attempts, item.nextRetryAt, null)
            logDao.insert(
                SyncLogEntity(
                    opId = item.opId,
                    orderId = item.orderId,
                    event = "PUSH_START",
                    status = item.type.name,
                    msg = null,
                    createdAt = clock.nowMillis()
                )
            )

            try {
                when (item.type) {
                    QueueOpType.CREATE_CHECKIN -> processCheckIn(item, repName)
                    QueueOpType.CREATE_ORDER -> processCreateOrder(item, repName)
                    QueueOpType.UPDATE_ORDER -> processUpdateOrder(item, repName)
                }
                queueDao.updateState(item.seq, QueueState.DONE, item.attempts, 0L, null)
                logDao.insert(
                    SyncLogEntity(
                        opId = item.opId,
                        orderId = item.orderId,
                        event = "PUSH_OK",
                        status = "DONE",
                        msg = null,
                        createdAt = clock.nowMillis()
                    )
                )
            } catch (e: RemoteCallException) {
                val stop = handleRemoteError(item, e)
                if (stop == PushStopReason.AUTH_REQUIRED) {
                    return PushStopReason.AUTH_REQUIRED
                }
            } catch (e: Exception) {
                val mapped = RemoteCallException(
                    com.bnbiswas.fieldsalesapp.data.remote.RemoteExceptionCode.Transient,
                    e.message ?: "Unexpected sync error",
                    e
                )
                handleRemoteError(item, mapped)
            }
        }
        return PushStopReason.COMPLETED
    }

    private suspend fun processCheckIn(item: SyncQueueEntity, repName: String) {
        val ci = checkInDao.getById(item.entityId) ?: return
        checkInDao.updateSyncState(ci.id, SyncStatus.SYNCING, null, null)

        val (remotePath, remoteUrl) = if (ci.photoRemotePath != null) {
            ci.photoRemotePath to ci.photoRemotePath
        } else {
            photoUploader.uploadCheckInPhoto(ci.repId, ci.id, ci.photoLocalPath)
        }

        val serverApprox = clock.nowMillis()
        val flags = ci.flags.toMutableList()
        if (abs(serverApprox - ci.clientTime) > Constants.CLOCK_SKEW_THRESHOLD_MS &&
            ConflictResolver.FLAG_CLOCK_SKEW !in flags
        ) {
            flags += ConflictResolver.FLAG_CLOCK_SKEW
        }

        val dto = CheckInDto(
            id = ci.id,
            repId = ci.repId,
            repName = repName,
            shopId = ci.shopId,
            shopName = ci.shopName,
            visitDate = ci.visitDate,
            lat = ci.lat,
            lng = ci.lng,
            accuracyM = ci.accuracyM,
            locationSource = ci.locationSource.name,
            distanceFromShopM = ci.distanceFromShopM,
            flags = flags,
            outOfRangeReason = ci.outOfRangeReason,
            outcome = ci.outcome.name,
            noOrderReason = ci.noOrderReason,
            note = ci.note,
            photoPath = remotePath,
            photoUrl = remoteUrl,
            clientTime = ci.clientTime,
            syncedAt = null,
            appVersion = BuildConfig.VERSION_NAME
        )

        val syncedAt = remote.uploadCheckIn(dto)
        checkInDao.update(
            ci.copy(
                flags = flags,
                photoRemotePath = remotePath,
                syncStatus = SyncStatus.SYNCED,
                syncedAt = syncedAt
            )
        )
    }

    private suspend fun processCreateOrder(item: SyncQueueEntity, repName: String) {
        val ow = orderDao.getOrderWithLines(item.entityId) ?: return
        val products = productDao.getByIds(ow.lines.map { it.productId }).associateBy { it.id }
        val shop = shopDao.getById(ow.order.shopId)

        val eval = conflictResolver.evaluateOrderForSync(ow.order, ow.lines, products, shop)
        val dto = OrderDto(
            id = ow.order.id,
            repId = ow.order.repId,
            repName = repName,
            shopId = ow.order.shopId,
            shopName = ow.order.customerName,
            checkInId = ow.order.checkInId,
            visitDate = ow.order.visitDate,
            lat = ow.order.lat,
            lng = ow.order.lng,
            status = ow.order.status.name,
            serverVer = 1,
            lines = eval.updatedLines.map {
                OrderLineDto(
                    productId = it.productId,
                    name = it.productName,
                    qty = it.qty,
                    unitPricePaisa = it.unitPricePaisa,
                    priceVersion = it.priceVersion,
                    currentPricePaisaAtSync = it.currentPricePaisaAtSync,
                    lineFlags = it.lineFlags
                )
            },
            totalPaisa = ow.order.totalPaisa,
            note = ow.order.note,
            flags = eval.orderFlags,
            reviewed = ow.order.reviewed,
            cancelledReason = ow.order.cancelledReason,
            clientTime = ow.order.clientTime,
            syncedAt = null,
            updatedAt = ow.order.updatedAt
        )

        val syncedAt = remote.createOrder(dto)
        val syncedOrder = ow.order.copy(
            syncStatus = SyncStatus.SYNCED,
            serverVer = 1,
            flags = eval.orderFlags,
            updatedAt = syncedAt
        )
        orderDao.replaceOrderFromServer(syncedOrder, eval.updatedLines)

        if (eval.hasPriceChange) {
            val now = clock.nowMillis()
            val msg = "Price changed for items in order for ${ow.order.customerName}. Quoted price was kept and flagged."
            logDao.insert(
                SyncLogEntity(
                    opId = item.opId,
                    orderId = ow.order.id,
                    event = "CONFLICT_PRICE",
                    status = "FLAGGED",
                    msg = msg,
                    createdAt = now
                )
            )
            alertDao.insert(
                AlertEntity(
                    id = UUID.randomUUID().toString(),
                    type = AlertType.PRICE_FLAG,
                    orderId = ow.order.id,
                    message = msg,
                    seen = false,
                    createdAt = now
                )
            )
        }
    }

    private suspend fun processUpdateOrder(item: SyncQueueEntity, repName: String) {
        val ow = orderDao.getOrderWithLines(item.entityId) ?: return
        val baseVer = item.payload.toIntOrNull() ?: ow.order.serverVer
        val products = productDao.getByIds(ow.lines.map { it.productId }).associateBy { it.id }
        val shop = shopDao.getById(ow.order.shopId)

        val eval = conflictResolver.evaluateOrderForSync(ow.order, ow.lines, products, shop)
        val dto = OrderDto(
            id = ow.order.id,
            repId = ow.order.repId,
            repName = repName,
            shopId = ow.order.shopId,
            shopName = ow.order.customerName,
            checkInId = ow.order.checkInId,
            visitDate = ow.order.visitDate,
            lat = ow.order.lat,
            lng = ow.order.lng,
            status = ow.order.status.name,
            serverVer = baseVer,
            lines = eval.updatedLines.map {
                OrderLineDto(
                    productId = it.productId,
                    name = it.productName,
                    qty = it.qty,
                    unitPricePaisa = it.unitPricePaisa,
                    priceVersion = it.priceVersion,
                    currentPricePaisaAtSync = it.currentPricePaisaAtSync,
                    lineFlags = it.lineFlags
                )
            },
            totalPaisa = ow.order.totalPaisa,
            note = ow.order.note,
            flags = eval.orderFlags,
            reviewed = ow.order.reviewed,
            cancelledReason = ow.order.cancelledReason,
            clientTime = ow.order.clientTime,
            syncedAt = null,
            updatedAt = ow.order.updatedAt
        )

        val updatedRemote = remote.updateOrder(dto, baseVer)
        val syncedOrder = ow.order.copy(
            syncStatus = SyncStatus.SYNCED,
            serverVer = updatedRemote.serverVer,
            flags = eval.orderFlags,
            updatedAt = updatedRemote.updatedAt
        )
        orderDao.replaceOrderFromServer(syncedOrder, eval.updatedLines)
    }

    private suspend fun handleRemoteError(item: SyncQueueEntity, e: RemoteCallException): PushStopReason {
        val now = clock.nowMillis()
        when (val decision = RetryPolicy.evaluate(e, item.attempts, now)) {
            RetryDecision.AuthRequired -> {
                queueDao.updateState(item.seq, QueueState.PENDING, item.attempts, 0L, e.message)
                logDao.insert(
                    SyncLogEntity(opId = item.opId, orderId = item.orderId, event = "AUTH_EXPIRED", status = "PAUSED", msg = e.message, createdAt = now)
                )
                return PushStopReason.AUTH_REQUIRED
            }
            is RetryDecision.RetryLater -> {
                queueDao.updateState(item.seq, QueueState.PENDING, decision.nextAttempt, decision.nextRetryAtMs, e.message)
                logDao.insert(
                    SyncLogEntity(opId = item.opId, orderId = item.orderId, event = "RETRY", status = "PENDING", msg = "Attempt ${decision.nextAttempt}: ${e.message}", createdAt = now)
                )
            }
            is RetryDecision.Exhausted -> {
                queueDao.updateState(item.seq, QueueState.FAILED, decision.attempts, 0L, e.message)
                updateEntitySyncStatus(item, SyncStatus.FAILED)
                val msg = "Sync failed after ${decision.attempts} attempts: ${e.message}"
                logDao.insert(
                    SyncLogEntity(opId = item.opId, orderId = item.orderId, event = "FAILED", status = "FAILED", msg = msg, createdAt = now)
                )
                notifier.showSyncAlert("Sync Failed", msg)
            }
            is RetryDecision.PermanentReject -> {
                queueDao.updateState(item.seq, QueueState.REJECTED, item.attempts + 1, 0L, decision.reason)
                updateEntitySyncStatus(item, SyncStatus.REJECTED)
                if (item.type == QueueOpType.CREATE_CHECKIN) {
                    queueDao.blockOrdersForRejectedCheckIn(
                        checkInId = item.entityId,
                        reason = "Blocked: parent check-in was rejected (${decision.reason})"
                    )
                }
                val msg = "Sync rejected: ${decision.reason}"
                logDao.insert(
                    SyncLogEntity(opId = item.opId, orderId = item.orderId, event = "REJECTED", status = "REJECTED", msg = msg, createdAt = now)
                )
                alertDao.insert(
                    AlertEntity(UUID.randomUUID().toString(), AlertType.SYNC_REJECTED, item.orderId, msg, false, now)
                )
                notifier.showSyncAlert("Sync Rejected", msg)
            }
            is RetryDecision.ServerConflict -> {
                val remoteOrder = item.orderId?.let { remote.getOrderById(it) }
                if (remoteOrder != null) {
                    conflictResolver.resolvePulledOrders(listOf(remoteOrder))
                } else {
                    queueDao.updateState(item.seq, QueueState.DONE, item.attempts, 0L, decision.reason)
                }
            }
        }
        return PushStopReason.COMPLETED
    }

    private suspend fun updateEntitySyncStatus(item: SyncQueueEntity, status: SyncStatus) {
        when (item.type) {
            QueueOpType.CREATE_CHECKIN -> checkInDao.updateSyncState(item.entityId, status, null, null)
            QueueOpType.CREATE_ORDER, QueueOpType.UPDATE_ORDER -> orderDao.updateSyncStatus(item.entityId, status, clock.nowMillis())
        }
    }
}
