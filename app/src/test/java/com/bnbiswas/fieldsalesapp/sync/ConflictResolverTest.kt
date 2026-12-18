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
import com.bnbiswas.fieldsalesapp.data.remote.dto.OrderDto
import com.bnbiswas.fieldsalesapp.data.remote.dto.OrderLineDto
import com.bnbiswas.fieldsalesapp.domain.model.AlertType
import com.bnbiswas.fieldsalesapp.domain.model.CheckInOutcome
import com.bnbiswas.fieldsalesapp.domain.model.LocationSource
import com.bnbiswas.fieldsalesapp.domain.model.OrderStatus
import com.bnbiswas.fieldsalesapp.domain.model.QueueOpType
import com.bnbiswas.fieldsalesapp.domain.model.QueueState
import com.bnbiswas.fieldsalesapp.domain.model.SyncStatus
import io.mockk.mockk
import kotlinx.coroutines.flow.first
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
class ConflictResolverTest {

    private lateinit var db: AppDatabase
    private lateinit var resolver: ConflictResolver
    private lateinit var pushSyncer: PushSyncer
    private lateinit var fakeRemote: FakeRemoteDataSource
    private val nowMs = 1_766_040_000_000L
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
        resolver = ConflictResolver(db, notifier, clock)
        pushSyncer = PushSyncer(db, fakeRemote, fakeRemote, resolver, notifier, clock)
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun cancelledOrderServerWins_dropsPendingEditAndCreatesAlert() = runTest {
        db.checkInDao().insert(sampleCheckIn("ci-1"))
        val localOrder = OrderEntity(
            id = "ord-1", repId = "rep-1", shopId = "shop-1", customerName = "Rahim Store",
            address = "Dhaka", lat = 23.81, lng = 90.41, checkInId = "ci-1",
            visitDate = "2025-12-18", status = OrderStatus.PLACED, syncStatus = SyncStatus.PENDING,
            serverVer = 1, totalPaisa = 16500L, note = null, flags = emptyList(),
            reviewed = false, cancelledReason = null, clientTime = nowMs, updatedAt = nowMs, createdAt = nowMs
        )
        val lines = listOf(OrderLineEntity("l-1", "ord-1", "p1", "Oil", 1, 16500L, 1, null, emptyList()))
        db.orderDao().insertOrder(localOrder)
        db.orderDao().updateOrderWithOutbox(
            localOrder,
            lines,
            SyncQueueEntity(opId = "op-edit", orderId = "ord-1", entityId = "ord-1", type = QueueOpType.UPDATE_ORDER, payload = "1", state = QueueState.PENDING, attempts = 0, nextRetryAt = 0L, err = null, createdAt = nowMs),
            SyncLogEntity(opId = "op-edit", orderId = "ord-1", event = "ENQUEUED", status = "PENDING", msg = null, createdAt = nowMs)
        )

        val remoteCancelled = OrderDto(
            id = "ord-1", repId = "rep-1", repName = "Demo Rep", shopId = "shop-1", shopName = "Rahim Store",
            checkInId = "ci-1", visitDate = "2025-12-18", status = OrderStatus.CANCELLED.name, serverVer = 2,
            lines = listOf(OrderLineDto("p1", "Oil", 1, 16500L, 1, null, emptyList())),
            totalPaisa = 16500L, note = null, flags = emptyList(), reviewed = false,
            cancelledReason = "Out of stock", clientTime = nowMs, syncedAt = nowMs, updatedAt = nowMs + 1000L
        )

        resolver.resolvePulledOrders(listOf(remoteCancelled))

        val saved = db.orderDao().getOrderWithLines("ord-1")!!
        assertEquals(OrderStatus.CANCELLED, saved.order.status)
        assertEquals("Out of stock", saved.order.cancelledReason)
        assertEquals(0, db.syncQueueDao().getReadyPending(nowMs + 5000L).size)

        val alerts = db.alertDao().observeAlerts().first()
        assertEquals(1, alerts.size)
        assertEquals(AlertType.ORDER_CANCELLED, alerts.first().type)
    }

    @Test
    fun priceChangedAddsFlagKeepsQuotedPrice() = runTest {
        db.shopDao().upsertAll(
            listOf(ShopEntity("shop-1", "Rahim Store", "Dhaka", 23.81, 90.41, "rep-1", true, nowMs))
        )
        // Server product price increased from 16500 -> 18000 (priceVersion 2)
        db.productDao().upsertAll(
            listOf(ProductEntity("p1", "Oil", "OIL", "bottle", 18000L, 2, true, nowMs))
        )
        db.checkInDao().insert(sampleCheckIn("ci-1"))

        val order = OrderEntity(
            id = "ord-1", repId = "rep-1", shopId = "shop-1", customerName = "Rahim Store",
            address = "Dhaka", lat = 23.81, lng = 90.41, checkInId = "ci-1",
            visitDate = "2025-12-18", status = OrderStatus.PLACED, syncStatus = SyncStatus.PENDING,
            serverVer = 0, totalPaisa = 33000L, note = null, flags = emptyList(),
            reviewed = false, cancelledReason = null, clientTime = nowMs, updatedAt = nowMs, createdAt = nowMs
        )
        // Quoted at priceVersion 1, 16500 paisa
        val lines = listOf(OrderLineEntity("l-1", "ord-1", "p1", "Oil", 2, 16500L, 1, null, emptyList()))
        db.orderDao().insertOrderWithOutbox(
            order,
            lines,
            SyncQueueEntity(opId = "op-1", orderId = "ord-1", entityId = "ord-1", type = QueueOpType.CREATE_ORDER, payload = "ord-1", state = QueueState.PENDING, attempts = 0, nextRetryAt = 0L, err = null, createdAt = nowMs),
            SyncLogEntity(opId = "op-1", orderId = "ord-1", event = "ENQUEUED", status = "PENDING", msg = null, createdAt = nowMs)
        )

        pushSyncer.pushPending()

        val synced = db.orderDao().getOrderWithLines("ord-1")!!
        assertEquals(33000L, synced.order.totalPaisa) // Quoted total kept!
        assertTrue(ConflictResolver.FLAG_PRICE_CHANGED in synced.order.flags)
        assertEquals(16500L, synced.lines.first().unitPricePaisa)
        assertEquals(18000L, synced.lines.first().currentPricePaisaAtSync)
        assertTrue(ConflictResolver.FLAG_PRICE_CHANGED in synced.lines.first().lineFlags)
    }

    private fun sampleCheckIn(id: String) = CheckInEntity(
        id = id, repId = "rep-1", shopId = "shop-1", shopName = "Rahim Store",
        visitDate = "2025-12-18", lat = 23.81, lng = 90.41, accuracyM = 10f,
        locationSource = LocationSource.GPS, locationAgeMs = 0L, distanceFromShopM = 10.0,
        isMock = false, flags = listOf("VERIFIED"), outOfRangeReason = null,
        outcome = CheckInOutcome.ORDER_TAKEN, noOrderReason = null, note = null,
        photoLocalPath = "/tmp/$id.jpg", photoRemotePath = null, photoSizeBytes = 1000L,
        clientTime = nowMs, elapsedRealtimeAtCapture = 100L, bootCountOrAnchor = 1L,
        syncStatus = SyncStatus.SYNCED, syncedAt = nowMs, createdAt = nowMs
    )
}
