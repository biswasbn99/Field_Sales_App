package com.bnbiswas.fieldsalesapp.core.time

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class BusinessDateTest {

    @Test
    fun toVisitDate_usesAsiaDhakaMidnightBoundary() {
        // 2026-12-18 17:59:59 UTC = 2026-12-18 23:59:59 Asia/Dhaka (+06:00)
        val beforeDhakaMidnight = Instant.parse("2026-12-18T17:59:59Z").toEpochMilli()
        assertEquals("2026-12-18", BusinessDate.toVisitDate(beforeDhakaMidnight))

        // 2026-12-18 18:00:00 UTC = 2026-12-19 00:00:00 Asia/Dhaka (+06:00)
        val atDhakaMidnight = Instant.parse("2026-12-18T18:00:00Z").toEpochMilli()
        assertEquals("2026-12-19", BusinessDate.toVisitDate(atDhakaMidnight))
    }

    @Test
    fun formatBdtFromPaisa_formatsExactAndFractionalTaka() {
        assertEquals("৳150", BusinessDate.formatBdtFromPaisa(15000L))
        assertEquals("৳150.50", BusinessDate.formatBdtFromPaisa(15050L))
        assertEquals("৳0.05", BusinessDate.formatBdtFromPaisa(5L))
    }
}
