package com.bnbiswas.fieldsalesapp.core.location

import com.bnbiswas.fieldsalesapp.domain.model.LocationSource

data class LocationSnapshot(
    val lat: Double,
    val lng: Double,
    val accuracyM: Float,
    val source: LocationSource,
    val ageMs: Long,
    val isMock: Boolean,
    val capturedAtMs: Long
)
