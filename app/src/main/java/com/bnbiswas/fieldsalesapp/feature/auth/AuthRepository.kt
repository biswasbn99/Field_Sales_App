package com.bnbiswas.fieldsalesapp.feature.auth

import androidx.room.withTransaction
import com.bnbiswas.fieldsalesapp.core.common.AppError
import com.bnbiswas.fieldsalesapp.core.common.AppResult
import com.bnbiswas.fieldsalesapp.data.local.AppDatabase
import com.bnbiswas.fieldsalesapp.data.local.entity.SyncMetaEntity
import com.bnbiswas.fieldsalesapp.data.remote.RemoteCallException
import com.bnbiswas.fieldsalesapp.data.remote.RemoteDataSource
import com.bnbiswas.fieldsalesapp.data.remote.RemoteExceptionCode
import com.bnbiswas.fieldsalesapp.domain.model.UserRole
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
    private val remote: RemoteDataSource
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
                val unsynced = syncQueueDao.getUnsyncedCount()
                if (unsynced > 0) {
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

    suspend fun logout(): AppResult<Unit> {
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
    }
}
