package com.bnbiswas.fieldsalesapp.core.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DistanceCalculatorTest {

    @Test
    fun sameCoordinates_returnsZero() {
        val dist = DistanceCalculator.distanceMeters(23.8103, 90.4125, 23.8103, 90.4125)
        assertEquals(0.0, dist, 0.01)
    }

    @Test
    fun knownDhakaDistance_isAccurateWithinTolerance() {
        // ~1.11 km north for 0.01 degree latitude
        val dist = DistanceCalculator.distanceMeters(23.8103, 90.4125, 23.8203, 90.4125)
        assertTrue("Expected ~1112m, got $dist", dist in 1100.0..1125.0)
    }

    @Test
    fun formatDistance_formatsMetersAndKilometers() {
        assertEquals("85 m", DistanceCalculator.formatDistance(85.4))
        assertEquals("1.5 km", DistanceCalculator.formatDistance(1500.0))
    }
}
