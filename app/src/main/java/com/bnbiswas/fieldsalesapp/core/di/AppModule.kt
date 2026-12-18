package com.bnbiswas.fieldsalesapp.core.di

import com.bnbiswas.fieldsalesapp.core.common.DefaultDispatcherProvider
import com.bnbiswas.fieldsalesapp.core.common.DispatcherProvider
import com.bnbiswas.fieldsalesapp.core.location.FusedLocationProvider
import com.bnbiswas.fieldsalesapp.core.location.LocationProvider
import com.bnbiswas.fieldsalesapp.core.network.AndroidConnectivityObserver
import com.bnbiswas.fieldsalesapp.core.network.ConnectivityObserver
import com.bnbiswas.fieldsalesapp.core.time.SystemTrustedClock
import com.bnbiswas.fieldsalesapp.core.time.TrustedClock
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class CoreBindsModule {
    @Binds
    @Singleton
    abstract fun bindConnectivityObserver(
        impl: AndroidConnectivityObserver
    ): ConnectivityObserver

    @Binds
    @Singleton
    abstract fun bindLocationProvider(
        impl: FusedLocationProvider
    ): LocationProvider
}

@Module
@InstallIn(SingletonComponent::class)
object CoreProvidesModule {
    @Provides
    @Singleton
    fun provideDispatcherProvider(): DispatcherProvider = DefaultDispatcherProvider()

    @Provides
    @Singleton
    fun provideTrustedClock(): TrustedClock = SystemTrustedClock()
}
