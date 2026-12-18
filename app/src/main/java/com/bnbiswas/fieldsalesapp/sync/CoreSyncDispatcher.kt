package com.bnbiswas.fieldsalesapp.sync

import com.bnbiswas.fieldsalesapp.core.time.TrustedClock
import com.bnbiswas.fieldsalesapp.data.local.AppDatabase
import com.bnbiswas.fieldsalesapp.data.local.entity.SyncMetaEntity
import com.bnbiswas.fieldsalesapp.data.remote.RemoteDataSource
import com.bnbiswas.fieldsalesapp.feature.auth.AuthRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import timber.log.Timber
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

sealed interface SyncRunState {
    data object Idle : SyncRunState
    data object Running : SyncRunState
    data object LoginRequired : SyncRunState
    data class Error(val message: String) : SyncRunState
}

@Singleton
class CoreSyncDispatcher @Inject constructor(
    private val db: AppDatabase,
    private val remote: RemoteDataSource,
    private val authRepository: AuthRepository,
    private val pullSyncer: PullSyncer,
    private val conflictResolver: ConflictResolver,
    private val pushSyncer: PushSyncer,
    private val clock: TrustedClock
) {
    private val mutex = Mutex()
    private val _runState = MutableStateFlow<SyncRunState>(SyncRunState.Idle)
    val runState: StateFlow<SyncRunState> = _runState.asStateFlow()

    suspend fun run(): SyncRunState = mutex.withLock {
        _runState.value = SyncRunState.Running
        return try {
            db.syncQueueDao().resetInProgressToPending()

            val session = authRepository.getCachedSession()
            if (session == null || !remote.verifySessionValid()) {
                _runState.value = SyncRunState.LoginRequired
                return SyncRunState.LoginRequired
            }

            // 1. PULL before PUSH
            val pullResult = pullSyncer.pullAll(session.uid)

            // 2. RESOLVE conflicts against pulled orders
            conflictResolver.resolvePulledOrders(pullResult.pulledOrders)

            // 3. PUSH oldest-first
            val stopReason = pushSyncer.pushPending()
            if (stopReason == PushStopReason.AUTH_REQUIRED) {
                _runState.value = SyncRunState.LoginRequired
                return SyncRunState.LoginRequired
            }

            val now = clock.nowMillis()
            db.syncMetaDao().upsert(SyncMetaEntity(PullSyncer.KEY_LAST_SUCCESSFUL_SYNC, now.toString()))
            cleanupOldLocalData(now)

            _runState.value = SyncRunState.Idle
            SyncRunState.Idle
        } catch (e: Exception) {
            Timber.e(e, "Sync run failed")
            val err = SyncRunState.Error(e.message ?: "Sync error")
            _runState.value = err
            err
        }
    }

    private suspend fun cleanupOldLocalData(nowMs: Long) {
        val sevenDaysAgo = nowMs - 7L * 24L * 60L * 60L * 1000L
        val thirtyDaysAgo = nowMs - 30L * 24L * 60L * 60L * 1000L
        runCatching {
            db.checkInDao().getSyncedOlderThan(sevenDaysAgo).forEach { ci ->
                File(ci.photoLocalPath).takeIf { it.exists() }?.delete()
            }
            db.checkInDao().deleteOlderThan(thirtyDaysAgo)
            db.syncLogDao().deleteOlderThan(thirtyDaysAgo)
        }
    }
}
