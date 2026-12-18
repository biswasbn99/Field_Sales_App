package com.bnbiswas.fieldsalesapp.core.time

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object BusinessDate {
    val DHAKA_ZONE: ZoneId = ZoneId.of("Asia/Dhaka")
    private val DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")
    private val DISPLAY_TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("hh:mm a")
    private val DISPLAY_DATE_TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("dd MMM, hh:mm a")

    fun toVisitDate(epochMillis: Long): String {
        return Instant.ofEpochMilli(epochMillis)
            .atZone(DHAKA_ZONE)
            .toLocalDate()
            .format(DATE_FORMATTER)
    }

    fun formatTime(epochMillis: Long): String {
        return Instant.ofEpochMilli(epochMillis)
            .atZone(DHAKA_ZONE)
            .toLocalTime()
            .format(DISPLAY_TIME_FORMATTER)
    }

    fun formatDateTime(epochMillis: Long): String {
        return Instant.ofEpochMilli(epochMillis)
            .atZone(DHAKA_ZONE)
            .format(DISPLAY_DATE_TIME_FORMATTER)
    }

    fun formatBdtFromPaisa(paisa: Long): String {
        val sign = if (paisa < 0) "-" else ""
        val absPaisa = kotlin.math.abs(paisa)
        val taka = absPaisa / 100
        val rem = absPaisa % 100
        return if (rem == 0L) {
            "${sign}৳$taka"
        } else {
            "${sign}৳$taka.${rem.toString().padStart(2, '0')}"
        }
    }
}
