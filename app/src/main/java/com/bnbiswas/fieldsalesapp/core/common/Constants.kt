package com.bnbiswas.fieldsalesapp.core.common

object Constants {
    const val GEOFENCE_VERIFIED_RADIUS_M = 100.0
    const val FAR_AWAY_THRESHOLD_M = 2000.0
    const val LOW_ACCURACY_THRESHOLD_M = 50f
    const val STALE_LOCATION_MAX_AGE_MS = 30L * 60L * 1000L // 30 minutes
    const val LOCATION_FIX_TIMEOUT_MS = 20_000L
    const val DUPLICATE_CHECKIN_WINDOW_MS = 30L * 60L * 1000L
    const val CLOCK_SKEW_THRESHOLD_MS = 10L * 60L * 1000L // 10 minutes
    const val MASTER_DATA_STALE_MS = 24L * 60L * 60L * 1000L // 24 hours

    const val MAX_PHOTO_SIZE_BYTES = 300 * 1024 // 300 KB
    const val MAX_PHOTO_DIMENSION_PX = 1280

    const val MAX_SYNC_ATTEMPTS = 10
    const val SYNC_WORK_NAME = "field_sales_sync_unique"
    const val SYNC_PERIODIC_WORK_NAME = "field_sales_sync_periodic"
    const val SYNC_ALERT_CHANNEL_ID = "sync_alerts"

    const val MIN_ORDER_QTY = 1
    const val MAX_ORDER_QTY = 9999
}
