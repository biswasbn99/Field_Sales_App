package com.bnbiswas.fieldsalesapp.core.di

import android.content.Context
import androidx.room.Room
import com.bnbiswas.fieldsalesapp.data.local.AppDatabase
import com.bnbiswas.fieldsalesapp.data.local.dao.AlertDao
import com.bnbiswas.fieldsalesapp.data.local.dao.CheckInDao
import com.bnbiswas.fieldsalesapp.data.local.dao.OrderDao
import com.bnbiswas.fieldsalesapp.data.local.dao.ProductDao
import com.bnbiswas.fieldsalesapp.data.local.dao.ShopDao
import com.bnbiswas.fieldsalesapp.data.local.dao.SyncLogDao
import com.bnbiswas.fieldsalesapp.data.local.dao.SyncMetaDao
import com.bnbiswas.fieldsalesapp.data.local.dao.SyncQueueDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase {
        return Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            "field_sales.db"
        ).build()
    }

    @Provides fun provideShopDao(db: AppDatabase): ShopDao = db.shopDao()
    @Provides fun provideProductDao(db: AppDatabase): ProductDao = db.productDao()
    @Provides fun provideCheckInDao(db: AppDatabase): CheckInDao = db.checkInDao()
    @Provides fun provideOrderDao(db: AppDatabase): OrderDao = db.orderDao()
    @Provides fun provideSyncQueueDao(db: AppDatabase): SyncQueueDao = db.syncQueueDao()
    @Provides fun provideSyncLogDao(db: AppDatabase): SyncLogDao = db.syncLogDao()
    @Provides fun provideSyncMetaDao(db: AppDatabase): SyncMetaDao = db.syncMetaDao()
    @Provides fun provideAlertDao(db: AppDatabase): AlertDao = db.alertDao()
}
