package com.bnbiswas.fieldsalesapp.domain.usecase

import com.bnbiswas.fieldsalesapp.core.common.AppResult
import com.bnbiswas.fieldsalesapp.core.time.BusinessDate
import com.bnbiswas.fieldsalesapp.core.time.TrustedClock
import com.bnbiswas.fieldsalesapp.data.local.dao.CheckInDao
import com.bnbiswas.fieldsalesapp.data.local.dao.OrderDao
import com.bnbiswas.fieldsalesapp.data.local.entity.CheckInEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.ProductEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.ShopEntity
import com.bnbiswas.fieldsalesapp.domain.model.CheckInOutcome
import com.bnbiswas.fieldsalesapp.domain.model.LocationSource
import com.bnbiswas.fieldsalesapp.domain.model.SyncStatus
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaceOrderUseCaseTest {

    private val checkInDao: CheckInDao = mockk()
    private val orderDao: OrderDao = mockk(relaxed = true)
    private val now = 1_766_040_000_000L
    private val clock = object : TrustedClock {
        override fun nowMillis(): Long = now
        override fun elapsedRealtimeMillis(): Long = 10_000L
    }
    private val useCase = PlaceOrderUseCase(checkInDao, orderDao, clock)

    private val shop = ShopEntity("shop-1", "Rahim Store", "Dhaka", 23.81, 90.41, "rep-1", true, 1000L)
    private val prod1 = ProductEntity("p1", "Oil 1L", "OIL", "bottle", 16500L, 2, true, 1000L)
    private val prod2 = ProductEntity("p2", "Soap", "SOAP", "pcs", 4550L, 1, true, 1000L)

    @Test
    fun validOrder_calculatesExactPaisaTotal_andSavesAtomically() = runTest {
        coEvery { checkInDao.getById("ci-1") } returns CheckInEntity(
            id = "ci-1", repId = "rep-1", shopId = "shop-1", shopName = "Rahim Store",
            visitDate = BusinessDate.toVisitDate(now), lat = 23.81, lng = 90.41, accuracyM = 10f,
            locationSource = LocationSource.GPS, locationAgeMs = 0L, distanceFromShopM = 15.0,
            isMock = false, flags = listOf("VERIFIED"), outOfRangeReason = null,
            outcome = CheckInOutcome.ORDER_TAKEN, noOrderReason = null, note = null,
            photoLocalPath = "/tmp/p.jpg", photoRemotePath = null, photoSizeBytes = 1000L,
            clientTime = now, elapsedRealtimeAtCapture = 10L, bootCountOrAnchor = 1L,
            syncStatus = SyncStatus.PENDING, syncedAt = null, createdAt = now
        )

        val res = useCase(
            PlaceOrderRequest(
                repId = "rep-1",
                shop = shop,
                checkInId = "ci-1",
                items = listOf(OrderLineInput(prod1, 2), OrderLineInput(prod2, 3)),
                note = "Deliver tomorrow"
            )
        )

        assertTrue(res is AppResult.Success)
        val order = (res as AppResult.Success).data
        // 2 * 16500 + 3 * 4550 = 33000 + 13650 = 46650 paisa
        assertEquals(46650L, order.totalPaisa)
        coVerify(exactly = 1) { orderDao.insertOrderWithOutbox(any(), any(), any(), any()) }
    }

    @Test
    fun orderWithoutMatchingCheckIn_isRejected() = runTest {
        coEvery { checkInDao.getById("missing") } returns null

        val res = useCase(
            PlaceOrderRequest(
                repId = "rep-1",
                shop = shop,
                checkInId = "missing",
                items = listOf(OrderLineInput(prod1, 1)),
                note = null
            )
        )

        assertTrue(res is AppResult.Error)
        coVerify(exactly = 0) { orderDao.insertOrderWithOutbox(any(), any(), any(), any()) }
    }
}
