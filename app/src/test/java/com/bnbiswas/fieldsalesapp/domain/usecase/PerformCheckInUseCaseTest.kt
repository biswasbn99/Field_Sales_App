package com.bnbiswas.fieldsalesapp.domain.usecase

import com.bnbiswas.fieldsalesapp.core.common.AppResult
import com.bnbiswas.fieldsalesapp.core.location.LocationSnapshot
import com.bnbiswas.fieldsalesapp.core.time.TrustedClock
import com.bnbiswas.fieldsalesapp.data.local.dao.CheckInDao
import com.bnbiswas.fieldsalesapp.data.local.entity.ShopEntity
import com.bnbiswas.fieldsalesapp.domain.model.CheckInOutcome
import com.bnbiswas.fieldsalesapp.domain.model.LocationSource
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PerformCheckInUseCaseTest {

    private val checkInDao: CheckInDao = mockk(relaxed = true)
    private val clock = object : TrustedClock {
        override fun nowMillis(): Long = 1_766_040_000_000L
        override fun elapsedRealtimeMillis(): Long = 50_000L
    }
    private val useCase = PerformCheckInUseCase(checkInDao, clock)

    private val shop = ShopEntity(
        id = "shop-1",
        name = "Rahim Store",
        address = "Dhaka",
        lat = 23.8103,
        lng = 90.4125,
        assignedRepId = "rep-1",
        active = true,
        updatedAt = 1000L
    )

    @Test
    fun inside100m_setsVerifiedFlagAndSaves() = runTest {
        val loc = LocationSnapshot(23.8103, 90.4125, 10f, LocationSource.GPS, 0L, isMock = false, capturedAtMs = 1000L)
        val res = useCase(
            PerformCheckInRequest(
                repId = "rep-1",
                shop = shop,
                location = loc,
                photoLocalPath = "/tmp/p.jpg",
                photoSizeBytes = 120_000L,
                outOfRangeReason = null,
                outcome = CheckInOutcome.ORDER_TAKEN,
                noOrderReason = null,
                note = null
            )
        )
        assertTrue(res is AppResult.Success)
        val saved = (res as AppResult.Success).data
        assertTrue(PerformCheckInUseCase.FLAG_VERIFIED in saved.flags)
        coVerify(exactly = 1) { checkInDao.insertCheckInWithOutbox(any(), any(), any()) }
    }

    @Test
    fun outside100m_requiresOutOfRangeReason_andFlagsWhenProvided() = runTest {
        // ~500m north (~0.0045 deg lat)
        val loc = LocationSnapshot(23.8148, 90.4125, 15f, LocationSource.GPS, 0L, isMock = false, capturedAtMs = 1000L)

        val missingReason = useCase(
            PerformCheckInRequest(
                repId = "rep-1",
                shop = shop,
                location = loc,
                photoLocalPath = "/tmp/p.jpg",
                photoSizeBytes = 120_000L,
                outOfRangeReason = null,
                outcome = CheckInOutcome.NO_ORDER,
                noOrderReason = "Shop closed",
                note = null
            )
        )
        assertTrue(missingReason is AppResult.Error)

        val withReason = useCase(
            PerformCheckInRequest(
                repId = "rep-1",
                shop = shop,
                location = loc,
                photoLocalPath = "/tmp/p.jpg",
                photoSizeBytes = 120_000L,
                outOfRangeReason = "Shop moved",
                outcome = CheckInOutcome.NO_ORDER,
                noOrderReason = "Shop closed",
                note = null
            )
        )
        assertTrue(withReason is AppResult.Success)
        val flags = (withReason as AppResult.Success).data.flags
        assertTrue(PerformCheckInUseCase.FLAG_OUT_OF_RANGE in flags)
        assertEquals("Shop moved", withReason.data.outOfRangeReason)
    }

    @Test
    fun staleAndMockAndLowAccuracy_areFlagged() = runTest {
        val loc = LocationSnapshot(
            lat = 23.8103,
            lng = 90.4125,
            accuracyM = 80f,
            source = LocationSource.LAST_KNOWN,
            ageMs = 600_000L,
            isMock = true,
            capturedAtMs = 1000L
        )
        val res = useCase(
            PerformCheckInRequest(
                repId = "rep-1",
                shop = shop,
                location = loc,
                photoLocalPath = "/tmp/p.jpg",
                photoSizeBytes = 120_000L,
                outOfRangeReason = null,
                outcome = CheckInOutcome.ORDER_TAKEN,
                noOrderReason = null,
                note = null
            )
        )
        assertTrue(res is AppResult.Success)
        val flags = (res as AppResult.Success).data.flags
        assertTrue(PerformCheckInUseCase.FLAG_STALE_LOCATION in flags)
        assertTrue(PerformCheckInUseCase.FLAG_MOCK_LOCATION in flags)
        assertTrue(PerformCheckInUseCase.FLAG_LOW_ACCURACY in flags)
    }

    @Test
    fun noLocation_blocksCheckIn() = runTest {
        val res = useCase(
            PerformCheckInRequest(
                repId = "rep-1",
                shop = shop,
                location = null,
                photoLocalPath = "/tmp/p.jpg",
                photoSizeBytes = 120_000L,
                outOfRangeReason = null,
                outcome = CheckInOutcome.ORDER_TAKEN,
                noOrderReason = null,
                note = null
            )
        )
        assertTrue(res is AppResult.Error)
        coVerify(exactly = 0) { checkInDao.insertCheckInWithOutbox(any(), any(), any()) }
    }
}
