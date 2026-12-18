package com.bnbiswas.fieldsalesapp.core.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.os.Build
import com.bnbiswas.fieldsalesapp.core.common.Constants
import com.bnbiswas.fieldsalesapp.core.time.TrustedClock
import com.bnbiswas.fieldsalesapp.domain.model.LocationSource
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

interface LocationProvider {
    suspend fun getCheckInLocation(): LocationSnapshot?
}

@Singleton
class FusedLocationProvider @Inject constructor(
    @ApplicationContext private val context: Context,
    private val clock: TrustedClock
) : LocationProvider {

    private val client by lazy { LocationServices.getFusedLocationProviderClient(context) }

    @SuppressLint("MissingPermission")
    override suspend fun getCheckInLocation(): LocationSnapshot? {
        val now = clock.nowMillis()
        val cts = CancellationTokenSource()
        val fresh: Location? = withTimeoutOrNull(Constants.LOCATION_FIX_TIMEOUT_MS) {
            runCatching {
                client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token).await()
            }.getOrNull()
        }
        if (fresh == null) {
            cts.cancel()
        } else {
            return fresh.toSnapshot(LocationSource.GPS, ageMs = 0L, now = now)
        }

        val last: Location? = runCatching { client.lastLocation.await() }.getOrNull()
        if (last != null) {
            val ageMs = (now - last.time).coerceAtLeast(0L)
            if (ageMs <= Constants.STALE_LOCATION_MAX_AGE_MS) {
                return last.toSnapshot(LocationSource.LAST_KNOWN, ageMs = ageMs, now = now)
            }
        }
        return null
    }

    @Suppress("DEPRECATION")
    private fun Location.toSnapshot(source: LocationSource, ageMs: Long, now: Long): LocationSnapshot {
        val mock = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            isMock
        } else {
            isFromMockProvider
        }
        return LocationSnapshot(
            lat = latitude,
            lng = longitude,
            accuracyM = accuracy,
            source = source,
            ageMs = ageMs,
            isMock = mock,
            capturedAtMs = now
        )
    }
}
