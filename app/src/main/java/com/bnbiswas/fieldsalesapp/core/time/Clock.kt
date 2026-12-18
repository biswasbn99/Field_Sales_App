package com.bnbiswas.fieldsalesapp.core.time

import android.os.SystemClock

interface TrustedClock {
    fun nowMillis(): Long
    fun elapsedRealtimeMillis(): Long
}

class SystemTrustedClock : TrustedClock {
    override fun nowMillis(): Long = System.currentTimeMillis()
    override fun elapsedRealtimeMillis(): Long = SystemClock.elapsedRealtime()
}
