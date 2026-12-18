package com.bnbiswas.fieldsalesapp.data.local.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import androidx.room.Update
import com.bnbiswas.fieldsalesapp.data.local.entity.OrderEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.OrderLineEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.SyncLogEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.SyncQueueEntity
import com.bnbiswas.fieldsalesapp.domain.model.SyncStatus
import kotlinx.coroutines.flow.Flow

data class OrderWithLines(
    @Embedded val order: OrderEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "orderId"
    )
    val lines: List<OrderLineEntity>
)

@Dao
interface OrderDao {
    @Transaction
    @Query("SELECT * FROM orders WHERE repId = :repId AND visitDate = :visitDate ORDER BY createdAt DESC")
    fun observeOrdersWithLinesByDate(repId: String, visitDate: String): Flow<List<OrderWithLines>>

    @Transaction
    @Query("SELECT * FROM orders WHERE id = :orderId LIMIT 1")
    suspend fun getOrderWithLines(orderId: String): OrderWithLines?

    @Transaction
    @Query("SELECT * FROM orders WHERE id = :orderId LIMIT 1")
    fun observeOrderWithLines(orderId: String): Flow<OrderWithLines?>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertOrder(order: OrderEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOrder(order: OrderEntity)

    @Update
    suspend fun updateOrder(order: OrderEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLines(lines: List<OrderLineEntity>)

    @Query("DELETE FROM order_lines WHERE orderId = :orderId")
    suspend fun deleteLinesForOrder(orderId: String)

    @Query("UPDATE orders SET syncStatus = :status, updatedAt = :updatedAt WHERE id = :orderId")
    suspend fun updateSyncStatus(orderId: String, status: SyncStatus, updatedAt: Long)

    @Query("DELETE FROM orders")
    suspend fun clearAllOrders()

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertQueueItem(item: SyncQueueEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSyncLog(log: SyncLogEntity)

    @Transaction
    suspend fun insertOrderWithOutbox(
        order: OrderEntity,
        lines: List<OrderLineEntity>,
        queueItem: SyncQueueEntity,
        log: SyncLogEntity
    ) {
        insertOrder(order)
        upsertLines(lines)
        insertQueueItem(queueItem)
        insertSyncLog(log)
    }

    @Transaction
    suspend fun updateOrderWithOutbox(
        order: OrderEntity,
        lines: List<OrderLineEntity>,
        queueItem: SyncQueueEntity,
        log: SyncLogEntity
    ) {
        updateOrder(order)
        deleteLinesForOrder(order.id)
        upsertLines(lines)
        insertQueueItem(queueItem)
        insertSyncLog(log)
    }

    @Query("SELECT EXISTS(SELECT 1 FROM orders WHERE id = :orderId)")
    suspend fun exists(orderId: String): Boolean

    @Transaction
    suspend fun replaceOrderFromServer(order: OrderEntity, lines: List<OrderLineEntity>) {
        if (exists(order.id)) {
            updateOrder(order)
        } else {
            insertOrder(order)
        }
        deleteLinesForOrder(order.id)
        upsertLines(lines)
    }
}
