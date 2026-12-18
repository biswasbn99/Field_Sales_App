package com.bnbiswas.fieldsalesapp.sync

import com.bnbiswas.fieldsalesapp.data.remote.RemoteCallException
import com.bnbiswas.fieldsalesapp.data.remote.RemoteExceptionCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RetryPolicyTest {

    @Test
    fun backoffSchedule_increasesAndCapsAt15Min() {
        assertEquals(30_000L, RetryPolicy.backoffDelayMs(1))
        assertEquals(60_000L, RetryPolicy.backoffDelayMs(2))
        assertEquals(120_000L, RetryPolicy.backoffDelayMs(3))
        assertEquals(300_000L, RetryPolicy.backoffDelayMs(4))
        assertEquals(600_000L, RetryPolicy.backoffDelayMs(5))
        assertEquals(900_000L, RetryPolicy.backoffDelayMs(6))
        assertEquals(900_000L, RetryPolicy.backoffDelayMs(9))
    }

    @Test
    fun transientAt10thAttempt_returnsExhausted() {
        val decision = RetryPolicy.evaluate(
            RemoteCallException(RemoteExceptionCode.Transient, "timeout"),
            currentAttempts = 9,
            nowMs = 1_000_000L
        )
        assertTrue(decision is RetryDecision.Exhausted)
        assertEquals(10, (decision as RetryDecision.Exhausted).attempts)
    }

    @Test
    fun authAndPermanent_returnExactDecisions() {
        assertTrue(
            RetryPolicy.evaluate(RemoteCallException(RemoteExceptionCode.Auth, "expired"), 0, 1000L)
                is RetryDecision.AuthRequired
        )
        assertTrue(
            RetryPolicy.evaluate(RemoteCallException(RemoteExceptionCode.Permanent, "denied"), 0, 1000L)
                is RetryDecision.PermanentReject
        )
    }
}
