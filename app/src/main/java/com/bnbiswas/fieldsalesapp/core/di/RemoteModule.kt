package com.bnbiswas.fieldsalesapp.core.di

import com.bnbiswas.fieldsalesapp.data.remote.FirebasePhotoUploader
import com.bnbiswas.fieldsalesapp.data.remote.FirebaseRemoteDataSource
import com.bnbiswas.fieldsalesapp.data.remote.PhotoUploader
import com.bnbiswas.fieldsalesapp.data.remote.RemoteDataSource
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.storage.FirebaseStorage
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object FirebaseModule {

    @Provides
    @Singleton
    fun provideFirebaseAuth(): FirebaseAuth = FirebaseAuth.getInstance()

    @Provides
    @Singleton
    fun provideFirebaseFirestore(): FirebaseFirestore {
        return FirebaseFirestore.getInstance().apply {
            firestoreSettings = FirebaseFirestoreSettings.Builder()
                .setLocalCacheSettings(PersistentCacheSettings.newBuilder().build())
                .build()
        }
    }

    @Provides
    @Singleton
    fun provideFirebaseStorage(): FirebaseStorage = FirebaseStorage.getInstance()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RemoteBindsModule {
    @Binds
    @Singleton
    abstract fun bindRemoteDataSource(impl: FirebaseRemoteDataSource): RemoteDataSource

    @Binds
    @Singleton
    abstract fun bindPhotoUploader(impl: FirebasePhotoUploader): PhotoUploader
}
