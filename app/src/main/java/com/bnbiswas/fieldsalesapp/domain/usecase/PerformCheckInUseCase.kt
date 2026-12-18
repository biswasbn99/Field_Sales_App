package com.bnbiswas.fieldsalesapp.domain.usecase

import com.bnbiswas.fieldsalesapp.core.common.AppError
import com.bnbiswas.fieldsalesapp.core.common.AppResult
import com.bnbiswas.fieldsalesapp.core.common.Constants
import com.bnbiswas.fieldsalesapp.core.location.DistanceCalculator
import com.bnbiswas.fieldsalesapp.core.location.LocationSnapshot
import com.bnbiswas.fieldsalesapp.core.time.BusinessDate
import com.bnbiswas.fieldsalesapp.core.time.TrustedClock
import com.bnbiswas.fieldsalesapp.data.local.dao.CheckInDao
import com.bnbiswas.fieldsalesapp.data.local.entity.CheckInEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.ShopEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.SyncLogEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.SyncQueueEntity
import com.bnbiswas.fieldsalesapp.domain.model.CheckInOutcome
import com.bnbiswas.fieldsalesapp.domain.model.LocationSource
import com.bnbiswas.fieldsalesapp.domain.model.QueueOpType
import com.bnbiswas.fieldsalesapp.domain.model.QueueState
import com.bnbiswas.fieldsalesapp.domain.model.SyncStatus
import java.util.UUID
import javax.inject.Inject

data class PerformCheckInRequest(
    val checkInId: String = UUID.randomUUID().toString(),
    val repId: String,
    val shop: ShopEntity,
    val location: LocationSnapshot?,
    val photoLocalPath: String,
    val photoSizeBytes: Long,
    val outOfRangeReason: String?,
    val outcome: CheckInOutcome,
    val noOrderReason: String?,
    val note: String?
)

class PerformCheckInUseCase @Inject constructor(
    private val checkInDao: CheckInDao,
    private val clock: TrustedClock
) {
    suspend fun hasRecentCheckIn(shopId: String): Boolean {
        val now = clock.nowMillis()
        val visitDate = BusinessDate.toVisitDate(now)
        val existing = checkInDao.getByShopAndDate(shopId, visitDate)
        return existing.any { (now - it.createdAt) < Constants.DUPLICATE_CHECKIN_WINDOW_MS }
    }

    suspend operator fun invoke(req: PerformCheckInRequest): AppResult<CheckInEntity> {
        val loc = req.location
            ?: return AppResult.Error(
                AppError.Validation("Usable GPS location is required to prove your visit. Please enable location and try again.")
            )

        if (req.photoLocalPath.isBlank()) {
            return AppResult.Error(AppError.Validation("Live photo is required as proof of visit."))
        }

        val distanceM = DistanceCalculator.distanceMeters(loc.lat, loc.lng, req.shop.lat, req.shop.lng)
        val flags = mutableListOf<String>()

        if (distanceM <= Constants.GEOFENCE_VERIFIED_RADIUS_M) {
            flags += FLAG_VERIFIED
        } else {
            flags += FLAG_OUT_OF_RANGE
            if (req.outOfRangeReason.isNullOrBlank()) {
                return AppResult.Error(
                    AppError.Validation("You are ${DistanceCalculator.formatDistance(distanceM)} away. Please select a reason.")
                )
            }
        }

        if (distanceM > Constants.FAR_AWAY_THRESHOLD_M) {
            flags += FLAG_FAR_AWAY
            if (req.note.isNullOrBlank()) {
                return AppResult.Error(
                    AppError.Validation("You are over 2 km away. A note explaining the check-in is required.")
                )
            }
        }

        if (loc.accuracyM > Constants.LOW_ACCURACY_THRESHOLD_M) {
            flags += FLAG_LOW_ACCURACY
        }
        if (loc.source == LocationSource.LAST_KNOWN) {
            flags += FLAG_STALE_LOCATION
        }
        if (loc.isMock) {
            flags += FLAG_MOCK_LOCATION
        }

        if (req.outcome == CheckInOutcome.NO_ORDER && req.noOrderReason.isNullOrBlank()) {
            return AppResult.Error(AppError.Validation("Please select a reason for no order."))
        }

        val now = clock.nowMillis()
        val visitDate = BusinessDate.toVisitDate(now)
        val opId = UUID.randomUUID().toString()

        val entity = CheckInEntity(
            id = req.checkInId,
            repId = req.repId,
            shopId = req.shop.id,
            shopName = req.shop.name,
            visitDate = visitDate,
            lat = loc.lat,
            lng = loc.lng,
            accuracyM = loc.accuracyM,
            locationSource = loc.source,
            locationAgeMs = loc.ageMs,
            distanceFromShopM = distanceM,
            isMock = loc.isMock,
            flags = flags,
            outOfRangeReason = req.outOfRangeReason?.takeIf { it.isNotBlank() },
            outcome = req.outcome,
            noOrderReason = req.noOrderReason?.takeIf { it.isNotBlank() },
            note = req.note?.takeIf { it.isNotBlank() },
            photoLocalPath = req.photoLocalPath,
            photoRemotePath = null,
            photoSizeBytes = req.photoSizeBytes,
            clientTime = now,
            elapsedRealtimeAtCapture = clock.elapsedRealtimeMillis(),
            bootCountOrAnchor = now - clock.elapsedRealtimeMillis(),
            syncStatus = SyncStatus.PENDING,
            syncedAt = null,
            createdAt = now
        )

        val queueItem = SyncQueueEntity(
            opId = opId,
            orderId = null,
            entityId = entity.id,
            type = QueueOpType.CREATE_CHECKIN,
            payload = entity.id,
            state = QueueState.PENDING,
            attempts = 0,
            nextRetryAt = 0L,
            err = null,
            createdAt = now
        )

        val log = SyncLogEntity(
            opId = opId,
            orderId = null,
            event = "ENQUEUED",
            status = "PENDING",
            msg = "Check-in queued for ${req.shop.name}",
            createdAt = now
        )

        checkInDao.insertCheckInWithOutbox(entity, queueItem, log)
        return AppResult.Success(entity)
    }

    companion object {
        const val FLAG_VERIFIED = "VERIFIED"
        const val FLAG_OUT_OF_RANGE = "OUT_OF_RANGE"
        const val FLAG_FAR_AWAY = "FAR_AWAY"
        const val FLAG_LOW_ACCURACY = "LOW_ACCURACY"
        const val FLAG_STALE_LOCATION = "STALE_LOCATION"
        const val FLAG_MOCK_LOCATION = "MOCK_LOCATION"
    }
}
