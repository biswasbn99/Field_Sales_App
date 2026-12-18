package com.bnbiswas.fieldsalesapp.feature.auth

import androidx.room.withTransaction
import com.bnbiswas.fieldsalesapp.core.common.AppError
import com.bnbiswas.fieldsalesapp.core.common.AppResult
import com.bnbiswas.fieldsalesapp.core.network.ConnectivityObserver
import com.bnbiswas.fieldsalesapp.data.local.AppDatabase
import com.bnbiswas.fieldsalesapp.data.local.entity.ProductEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.ShopEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.SyncMetaEntity
import com.bnbiswas.fieldsalesapp.data.remote.RemoteCallException
import com.bnbiswas.fieldsalesapp.data.remote.RemoteDataSource
import com.bnbiswas.fieldsalesapp.data.remote.RemoteExceptionCode
import com.bnbiswas.fieldsalesapp.domain.model.UserRole
import com.bnbiswas.fieldsalesapp.sync.ConflictResolver
import com.bnbiswas.fieldsalesapp.sync.PullSyncer
import dagger.Lazy
import javax.inject.Inject
import javax.inject.Singleton

data class CachedSession(
    val uid: String,
    val name: String,
    val email: String,
    val role: UserRole
)

@Singleton
class AuthRepository @Inject constructor(
    private val db: AppDatabase,
    private val remote: RemoteDataSource,
    private val connectivityObserver: ConnectivityObserver,
    private val pullSyncerLazy: Lazy<PullSyncer>,
    private val conflictResolverLazy: Lazy<ConflictResolver>
) {
    private val metaDao = db.syncMetaDao()
    private val syncQueueDao = db.syncQueueDao()

    suspend fun getCachedSession(): CachedSession? {
        val uid = metaDao.getValue(KEY_UID) ?: return null
        val role = UserRole.fromRaw(metaDao.getValue(KEY_ROLE)) ?: return null
        val name = metaDao.getValue(KEY_NAME) ?: ""
        val email = metaDao.getValue(KEY_EMAIL) ?: ""
        return CachedSession(uid = uid, name = name, email = email, role = role)
    }

    suspend fun login(email: String, password: String): AppResult<CachedSession> {
        if (email.isBlank() || password.isBlank()) {
            return AppResult.Error(AppError.Validation("Email and password are required"))
        }
        return try {
            val profile = remote.signIn(email, password)
            val previousUid = metaDao.getValue(KEY_UID)
            if (previousUid != null && previousUid != profile.uid) {
                val isDemoPreview = previousUid == DEMO_REP_UID || previousUid == DEMO_MANAGER_UID
                val unsynced = syncQueueDao.getUnsyncedCount()
                if (!isDemoPreview && unsynced > 0) {
                    remote.signOut()
                    return AppResult.Error(
                        AppError.Validation(
                            "Previous user has $unsynced unsynced item(s). Sync before switching accounts."
                        )
                    )
                }
                clearUserLocalData()
            }

            val session = CachedSession(
                uid = profile.uid,
                name = profile.name,
                email = profile.email,
                role = profile.role
            )
            saveSession(session)
            if (session.role == UserRole.REP) {
                // Immediately pull Firestore master data + rep's visits & orders into Room
                runCatching {
                    val pull = pullSyncerLazy.get().pullAll(session.uid)
                    conflictResolverLazy.get().resolvePulledOrders(pull.pulledOrders)
                }
            }
            AppResult.Success(session)
        } catch (e: RemoteCallException) {
            when (e.code) {
                RemoteExceptionCode.Auth -> AppResult.Error(AppError.Auth(e.message))
                RemoteExceptionCode.Transient -> AppResult.Error(AppError.Network("Internet required for first login: ${e.message}"))
                else -> AppResult.Error(AppError.Unknown(e.message))
            }
        } catch (e: Exception) {
            AppResult.Error(AppError.Unknown(e.message ?: "Login failed"))
        }
    }

    suspend fun loginAsDemoPreview(role: UserRole): CachedSession {
        val session = if (role == UserRole.REP) {
            CachedSession(DEMO_REP_UID, "Demo Rep", "rep1@demo.com", UserRole.REP)
        } else {
            CachedSession(DEMO_MANAGER_UID, "Demo Manager", "manager@demo.com", UserRole.MANAGER)
        }
        saveSession(session)
        if (role == UserRole.REP) {
            val now = System.currentTimeMillis()
            if (db.shopDao().getById("demo-shop-1") == null) {
                db.shopDao().upsertAll(
                    listOf(
                        ShopEntity("demo-shop-1", "Rahim General Store", "Mirpur 10, Dhaka", 23.8069, 90.3687, session.uid, true, now),
                        ShopEntity("demo-shop-2", "Bismillah Enterprise", "Dhanmondi 27, Dhaka", 23.7516, 90.3778, session.uid, true, now),
                        ShopEntity("demo-shop-3", "Mayer Doa Mart", "Banani Road 11, Dhaka", 23.7937, 90.4066, session.uid, true, now),
                        ShopEntity("demo-shop-4", "Dhaka Super Shop", "Uttara Sector 7, Dhaka", 23.8683, 90.3982, session.uid, true, now),
                        ShopEntity("demo-shop-5", "Khan Brothers", "Motijheel, Dhaka", 23.7330, 90.4172, session.uid, true, now)
                    )
                )
            }
            if (db.productDao().getByIds(listOf("demo-prod-1")).isEmpty()) {
                db.productDao().upsertAll(
                    listOf(
                        ProductEntity("demo-prod-1", "Fresh Soyabean Oil 1L", "OIL-1L", "bottle", 16500L, 1, true, now),
                        ProductEntity("demo-prod-2", "Miniket Rice 5kg", "RICE-5K", "bag", 38000L, 1, true, now),
                        ProductEntity("demo-prod-3", "Lux Soap Bar 100g", "SOAP-100", "pcs", 4500L, 1, true, now),
                        ProductEntity("demo-prod-4", "Ispahani Tea 200g", "TEA-200", "pack", 11000L, 1, true, now),
                        ProductEntity("demo-prod-5", "Pran Mango Juice 250ml", "JUI-250", "bottle", 3000L, 1, true, now)
                    )
                )
            }
        }
        return session
    }

    suspend fun logout(): AppResult<Unit> {
        if (!connectivityObserver.isCurrentlyConnected()) {
            return AppResult.Error(
                AppError.Network("Internet connection is required to log out.")
            )
        }
        val unsynced = syncQueueDao.getUnsyncedCount()
        if (unsynced > 0) {
            return AppResult.Error(
                AppError.Validation("You have $unsynced unsynced item(s). Please sync before logging out.")
            )
        }
        remote.signOut()
        clearUserLocalData()
        return AppResult.Success(Unit)
    }

    private suspend fun saveSession(session: CachedSession) {
        metaDao.upsert(SyncMetaEntity(KEY_UID, session.uid))
        metaDao.upsert(SyncMetaEntity(KEY_NAME, session.name))
        metaDao.upsert(SyncMetaEntity(KEY_EMAIL, session.email))
        metaDao.upsert(SyncMetaEntity(KEY_ROLE, session.role.raw))
    }

    private suspend fun clearUserLocalData() {
        db.withTransaction {
            db.orderDao().clearAllOrders()
            db.checkInDao().clearAll()
            db.shopDao().clearAll()
            db.productDao().clearAll()
            db.syncQueueDao().clearAll()
            db.syncLogDao().clearAll()
            db.alertDao().clearAll()
            db.syncMetaDao().clearAll()
        }
    }

    companion object {
        const val KEY_UID = "currentUserId"
        const val KEY_NAME = "currentUserName"
        const val KEY_EMAIL = "currentUserEmail"
        const val KEY_ROLE = "currentUserRole"
        const val DEMO_REP_UID = "demo-rep-1"
        const val DEMO_MANAGER_UID = "demo-manager-1"
    }
}
