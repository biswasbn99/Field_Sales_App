package com.bnbiswas.fieldsalesapp.data.local

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.bnbiswas.fieldsalesapp.data.local.entity.CheckInEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.OrderEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.OrderLineEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.SyncLogEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.SyncQueueEntity
import com.bnbiswas.fieldsalesapp.domain.model.CheckInOutcome
import com.bnbiswas.fieldsalesapp.domain.model.LocationSource
import com.bnbiswas.fieldsalesapp.domain.model.OrderStatus
import com.bnbiswas.fieldsalesapp.domain.model.QueueOpType
import com.bnbiswas.fieldsalesapp.domain.model.QueueState
import com.bnbiswas.fieldsalesapp.domain.model.SyncStatus
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppDatabaseTest {

    private lateinit var db: AppDatabase

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun insertCheckInWithOutbox_persistsAllThreeAtomically() = runTest {
        val checkIn = sampleCheckIn("ci-1")
        val queue = sampleQueueItem(opId = "op-1", entityId = "ci-1", type = QueueOpType.CREATE_CHECKIN)
        val log = SyncLogEntity(opId = "op-1", orderId = null, event = "ENQUEUED", status = "OK", msg = null, createdAt = 1000L)

        db.checkInDao().insertCheckInWithOutbox(checkIn, queue, log)

        assertNotNull(db.checkInDao().getById("ci-1"))
        assertEquals(1, db.syncQueueDao().getReadyPending(2000L).size)
        assertEquals(1, db.syncLogDao().getRecentLogs().size)
    }

    @Test
    fun insertCheckInWithOutbox_rollsBackWhenQueueFails() = runTest {
        // Seed an existing queue item with opId = "dup-op"
        db.checkInDao().insertCheckInWithOutbox(
            sampleCheckIn("ci-1"),
            sampleQueueItem(opId = "dup-op", entityId = "ci-1", type = QueueOpType.CREATE_CHECKIN),
            SyncLogEntity(opId = "dup-op", orderId = null, event = "ENQUEUED", status = "OK", msg = null, createdAt = 1000L)
        )

        var threw = false
        try {
            db.checkInDao().insertCheckInWithOutbox(
                sampleCheckIn("ci-2"),
                sampleQueueItem(opId = "dup-op", entityId = "ci-2", type = QueueOpType.CREATE_CHECKIN),
                SyncLogEntity(opId = "dup-op", orderId = null, event = "ENQUEUED", status = "OK", msg = null, createdAt = 1001L)
            )
        } catch (_: SQLiteConstraintException) {
            threw = true
        }

        assertTrue(threw)
        assertNull("Check-in ci-2 must be rolled back when queue insert fails", db.checkInDao().getById("ci-2"))
    }

    @Test
    fun insertOrderWithOutbox_rollsBackWhenQueueFails() = runTest {
        db.checkInDao().insertCheckInWithOutbox(
            sampleCheckIn("ci-1"),
            sampleQueueItem(opId = "dup-order-op", entityId = "ci-1", type = QueueOpType.CREATE_CHECKIN),
            SyncLogEntity(opId = "dup-order-op", orderId = null, event = "ENQUEUED", status = "OK", msg = null, createdAt = 1000L)
        )

        val order = OrderEntity(
            id = "ord-1",
            repId = "rep-1",
            shopId = "shop-1",
            customerName = "Rahim Store",
            address = "Dhaka",
            lat = 23.8103,
            lng = 90.4125,
            checkInId = "ci-1",
            visitDate = "2026-12-18",
            status = OrderStatus.PLACED,
            syncStatus = SyncStatus.PENDING,
            serverVer = 0,
            totalPaisa = 50000L,
            note = null,
            flags = emptyList(),
            reviewed = false,
            cancelledReason = null,
            clientTime = 1000L,
            updatedAt = 1000L,
            createdAt = 1000L
        )
        val lines = listOf(
            OrderLineEntity(
                id = "line-1",
                orderId = "ord-1",
                productId = "prod-1",
                productName = "Soap",
                qty = 5,
                unitPricePaisa = 10000L,
                priceVersion = 1,
                currentPricePaisaAtSync = null,
                lineFlags = emptyList()
            )
        )

        var threw = false
        try {
            db.orderDao().insertOrderWithOutbox(
                order,
                lines,
                sampleQueueItem(opId = "dup-order-op", orderId = "ord-1", entityId = "ord-1", type = QueueOpType.CREATE_ORDER),
                SyncLogEntity(opId = "dup-order-op", orderId = "ord-1", event = "ENQUEUED", status = "OK", msg = null, createdAt = 1001L)
            )
        } catch (_: SQLiteConstraintException) {
            threw = true
        }

        assertTrue(threw)
        assertNull("Order ord-1 must be rolled back when queue insert fails", db.orderDao().getOrderWithLines("ord-1"))
    }

    private fun sampleCheckIn(id: String) = CheckInEntity(
        id = id,
        repId = "rep-1",
        shopId = "shop-1",
        shopName = "Rahim Store",
        visitDate = "2026-12-18",
        lat = 23.8103,
        lng = 90.4125,
        accuracyM = 12f,
        locationSource = LocationSource.GPS,
        locationAgeMs = 0L,
        distanceFromShopM = 20.0,
        isMock = false,
        flags = listOf("VERIFIED"),
        outOfRangeReason = null,
        outcome = CheckInOutcome.ORDER_TAKEN,
        noOrderReason = null,
        note = null,
        photoLocalPath = "/tmp/p.jpg",
        photoRemotePath = null,
        photoSizeBytes = 102400L,
        clientTime = 1000L,
        elapsedRealtimeAtCapture = 5000L,
        bootCountOrAnchor = 1L,
        syncStatus = SyncStatus.PENDING,
        syncedAt = null,
        createdAt = 1000L
    )

    private fun sampleQueueItem(
        opId: String,
        orderId: String? = null,
        entityId: String,
        type: QueueOpType
    ) = SyncQueueEntity(
        opId = opId,
        orderId = orderId,
        entityId = entityId,
        type = type,
        payload = "{}",
        state = QueueState.PENDING,
        attempts = 0,
        nextRetryAt = 0L,
        err = null,
        createdAt = 1000L
    )
}
