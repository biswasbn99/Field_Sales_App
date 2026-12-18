package com.bnbiswas.fieldsalesapp.sync

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.bnbiswas.fieldsalesapp.core.notification.AppNotifier
import com.bnbiswas.fieldsalesapp.core.time.TrustedClock
import com.bnbiswas.fieldsalesapp.data.local.AppDatabase
import com.bnbiswas.fieldsalesapp.data.local.entity.CheckInEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.OrderEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.OrderLineEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.ProductEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.ShopEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.SyncLogEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.SyncQueueEntity
import com.bnbiswas.fieldsalesapp.data.remote.FakeRemoteDataSource
import com.bnbiswas.fieldsalesapp.data.remote.RemoteCallException
import com.bnbiswas.fieldsalesapp.data.remote.RemoteExceptionCode
import com.bnbiswas.fieldsalesapp.domain.model.CheckInOutcome
import com.bnbiswas.fieldsalesapp.domain.model.LocationSource
import com.bnbiswas.fieldsalesapp.domain.model.OrderStatus
import com.bnbiswas.fieldsalesapp.domain.model.QueueOpType
import com.bnbiswas.fieldsalesapp.domain.model.QueueState
import com.bnbiswas.fieldsalesapp.domain.model.SyncStatus
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PushSyncerTest {

    private lateinit var db: AppDatabase
    private lateinit var fakeRemote: FakeRemoteDataSource
    private lateinit var pushSyncer: PushSyncer
    private var nowMs = 1_766_040_000_000L
    private val clock = object : TrustedClock {
        override fun nowMillis(): Long = nowMs
        override fun elapsedRealtimeMillis(): Long = 10_000L
    }

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        fakeRemote = FakeRemoteDataSource()
        val notifier: AppNotifier = mockk(relaxed = true)
        val resolver = ConflictResolver(db, notifier, clock)
        pushSyncer = PushSyncer(db, fakeRemote, fakeRemote, resolver, notifier, clock)
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun uploadsOldestFirst() = runTest {
        seedShopAndProduct()
        enqueueCheckIn("ci-1", "op-1")
        enqueueCheckIn("ci-2", "op-2")
        enqueueCheckIn("ci-3", "op-3")

        pushSyncer.pushPending()

        assertEquals(listOf("ci-1", "ci-2", "ci-3"), fakeRemote.uploadOrderLog)
    }

    @Test
    fun retriesTransientFailureWithBackoff() = runTest {
        seedShopAndProduct()
        enqueueCheckIn("ci-1", "op-1")
        fakeRemote.enqueueFailures(
            "ci-1",
            RemoteCallException(RemoteExceptionCode.Transient, "network 1"),
            RemoteCallException(RemoteExceptionCode.Transient, "network 2")
        )

        // Attempt 1 fails -> backoff 30s
        pushSyncer.pushPending()
        var q = db.syncQueueDao().getRecentQueueItems().first()
        assertEquals(QueueState.PENDING, q.state)
        assertEquals(1, q.attempts)
        assertEquals(nowMs + 30_000L, q.nextRetryAt)

        // Attempt 2 after 31s fails -> backoff 60s
        nowMs += 31_000L
        pushSyncer.pushPending()
        q = db.syncQueueDao().getRecentQueueItems().first()
        assertEquals(QueueState.PENDING, q.state)
        assertEquals(2, q.attempts)
        assertEquals(nowMs + 60_000L, q.nextRetryAt)

        // Attempt 3 after 61s succeeds
        nowMs += 61_000L
        pushSyncer.pushPending()
        q = db.syncQueueDao().getRecentQueueItems().first()
        assertEquals(QueueState.DONE, q.state)
        assertEquals(1, fakeRemote.checkIns.size)
    }

    @Test
    fun rejectedOrderDoesNotBlockOthers_andRejectedCheckInBlocksDependentOrder() = runTest {
        seedShopAndProduct()
        enqueueCheckIn("ci-1", "op-ci-1")
        enqueueOrder("ord-1", "ci-1", "op-ord-1")
        enqueueCheckIn("ci-2", "op-ci-2")
        enqueueOrder("ord-2", "ci-2", "op-ord-2")
        enqueueCheckIn("ci-3", "op-ci-3")

        // Reject ci-2 permanently -> ord-2 must become BLOCKED, while ci-1, ord-1, ci-3 succeed!
        fakeRemote.enqueueFailures("ci-2", RemoteCallException(RemoteExceptionCode.Permanent, "PERMISSION_DENIED"))

        pushSyncer.pushPending()

        assertTrue(fakeRemote.checkIns.containsKey("ci-1"))
        assertTrue(fakeRemote.orders.containsKey("ord-1"))
        assertTrue(fakeRemote.checkIns.containsKey("ci-3"))
        assertTrue(!fakeRemote.checkIns.containsKey("ci-2"))
        assertTrue(!fakeRemote.orders.containsKey("ord-2"))

        val items = db.syncQueueDao().getRecentQueueItems().associateBy { it.entityId }
        assertEquals(QueueState.REJECTED, items["ci-2"]?.state)
        assertEquals(QueueState.BLOCKED, items["ord-2"]?.state)
        assertEquals(QueueState.DONE, items["ci-3"]?.state)
    }

    @Test
    fun idempotentOnRepeat() = runTest {
        seedShopAndProduct()
        enqueueCheckIn("ci-1", "op-1")

        pushSyncer.pushPending()
        pushSyncer.pushPending()

        assertEquals(1, fakeRemote.checkIns.size)
    }

    private suspend fun seedShopAndProduct() {
        db.shopDao().upsertAll(
            listOf(ShopEntity("shop-1", "Rahim Store", "Dhaka", 23.81, 90.41, "rep-1", true, 1000L))
        )
        db.productDao().upsertAll(
            listOf(ProductEntity("p1", "Oil", "OIL", "bottle", 16500L, 1, true, 1000L))
        )
    }

    private suspend fun enqueueCheckIn(id: String, opId: String) {
        val ci = CheckInEntity(
            id = id, repId = "rep-1", shopId = "shop-1", shopName = "Rahim Store",
            visitDate = "2025-12-18", lat = 23.81, lng = 90.41, accuracyM = 10f,
            locationSource = LocationSource.GPS, locationAgeMs = 0L, distanceFromShopM = 10.0,
            isMock = false, flags = listOf("VERIFIED"), outOfRangeReason = null,
            outcome = CheckInOutcome.ORDER_TAKEN, noOrderReason = null, note = null,
            photoLocalPath = "/tmp/$id.jpg", photoRemotePath = null, photoSizeBytes = 1000L,
            clientTime = nowMs, elapsedRealtimeAtCapture = 100L, bootCountOrAnchor = 1L,
            syncStatus = SyncStatus.PENDING, syncedAt = null, createdAt = nowMs
        )
        db.checkInDao().insertCheckInWithOutbox(
            ci,
            SyncQueueEntity(opId = opId, orderId = null, entityId = id, type = QueueOpType.CREATE_CHECKIN, payload = id, state = QueueState.PENDING, attempts = 0, nextRetryAt = 0L, err = null, createdAt = nowMs),
            SyncLogEntity(opId = opId, orderId = null, event = "ENQUEUED", status = "PENDING", msg = null, createdAt = nowMs)
        )
    }

    private suspend fun enqueueOrder(id: String, checkInId: String, opId: String) {
        val order = OrderEntity(
            id = id, repId = "rep-1", shopId = "shop-1", customerName = "Rahim Store",
            address = "Dhaka", lat = 23.81, lng = 90.41, checkInId = checkInId,
            visitDate = "2025-12-18", status = OrderStatus.PLACED, syncStatus = SyncStatus.PENDING,
            serverVer = 0, totalPaisa = 16500L, note = null, flags = emptyList(),
            reviewed = false, cancelledReason = null, clientTime = nowMs, updatedAt = nowMs, createdAt = nowMs
        )
        val lines = listOf(OrderLineEntity("l-$id", id, "p1", "Oil", 1, 16500L, 1, null, emptyList()))
        db.orderDao().insertOrderWithOutbox(
            order,
            lines,
            SyncQueueEntity(opId = opId, orderId = id, entityId = id, type = QueueOpType.CREATE_ORDER, payload = id, state = QueueState.PENDING, attempts = 0, nextRetryAt = 0L, err = null, createdAt = nowMs),
            SyncLogEntity(opId = opId, orderId = id, event = "ENQUEUED", status = "PENDING", msg = null, createdAt = nowMs)
        )
    }
}
