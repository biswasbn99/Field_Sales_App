package com.bnbiswas.fieldsalesapp.sync

import com.bnbiswas.fieldsalesapp.core.common.Constants
import com.bnbiswas.fieldsalesapp.data.remote.RemoteCallException
import com.bnbiswas.fieldsalesapp.data.remote.RemoteExceptionCode

sealed interface RetryDecision {
    data class RetryLater(val nextAttempt: Int, val nextRetryAtMs: Long) : RetryDecision
    data class Exhausted(val attempts: Int) : RetryDecision
    data object AuthRequired : RetryDecision
    data class PermanentReject(val reason: String) : RetryDecision
    data class ServerConflict(val reason: String) : RetryDecision
}

object RetryPolicy {
    private val BACKOFF_SECONDS = longArrayOf(30L, 60L, 120L, 300L, 600L, 900L)

    fun backoffDelayMs(attemptNumber: Int): Long {
        val index = (attemptNumber - 1).coerceIn(0, BACKOFF_SECONDS.lastIndex)
        return BACKOFF_SECONDS[index] * 1000L
    }

    fun evaluate(exception: RemoteCallException, currentAttempts: Int, nowMs: Long): RetryDecision {
        return when (exception.code) {
            RemoteExceptionCode.Auth -> RetryDecision.AuthRequired
            RemoteExceptionCode.Permanent -> RetryDecision.PermanentReject(exception.message)
            RemoteExceptionCode.Conflict -> RetryDecision.ServerConflict(exception.message)
            RemoteExceptionCode.Transient -> {
                val nextAttempt = currentAttempts + 1
                if (nextAttempt >= Constants.MAX_SYNC_ATTEMPTS) {
                    RetryDecision.Exhausted(nextAttempt)
                } else {
                    RetryDecision.RetryLater(
                        nextAttempt = nextAttempt,
                        nextRetryAtMs = nowMs + backoffDelayMs(nextAttempt)
                    )
                }
            }
        }
    }
}
