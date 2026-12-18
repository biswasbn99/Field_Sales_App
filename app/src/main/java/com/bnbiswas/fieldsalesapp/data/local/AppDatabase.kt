package com.bnbiswas.fieldsalesapp.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.bnbiswas.fieldsalesapp.data.local.dao.AlertDao
import com.bnbiswas.fieldsalesapp.data.local.dao.CheckInDao
import com.bnbiswas.fieldsalesapp.data.local.dao.OrderDao
import com.bnbiswas.fieldsalesapp.data.local.dao.ProductDao
import com.bnbiswas.fieldsalesapp.data.local.dao.ShopDao
import com.bnbiswas.fieldsalesapp.data.local.dao.SyncLogDao
import com.bnbiswas.fieldsalesapp.data.local.dao.SyncMetaDao
import com.bnbiswas.fieldsalesapp.data.local.dao.SyncQueueDao
import com.bnbiswas.fieldsalesapp.data.local.entity.AlertEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.CheckInEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.OrderEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.OrderLineEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.ProductEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.ShopEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.SyncLogEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.SyncMetaEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.SyncQueueEntity

@Database(
    entities = [
        ShopEntity::class,
        ProductEntity::class,
        CheckInEntity::class,
        OrderEntity::class,
        OrderLineEntity::class,
        SyncQueueEntity::class,
        SyncLogEntity::class,
        SyncMetaEntity::class,
        AlertEntity::class
    ],
    version = 1,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun shopDao(): ShopDao
    abstract fun productDao(): ProductDao
    abstract fun checkInDao(): CheckInDao
    abstract fun orderDao(): OrderDao
    abstract fun syncQueueDao(): SyncQueueDao
    abstract fun syncLogDao(): SyncLogDao
    abstract fun syncMetaDao(): SyncMetaDao
    abstract fun alertDao(): AlertDao
}
