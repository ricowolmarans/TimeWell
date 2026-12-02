package com.timewell.core

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Allowances reset at 06:00 local time, not midnight. Usage from 00:00 to 05:59 belongs to the previous day. */
const val DAY_START_HOUR = 6

/** One allowance day: 06:00 to 06:00 local. Length is 23/24/25h around DST, so never assume 24h. */
data class DayWindow(val date: LocalDate, val startMs: Long, val endMs: Long) {
    companion object {
        fun of(date: LocalDate, zone: ZoneId, startHour: Int = DAY_START_HOUR) = DayWindow(
            date,
            date.atTime(LocalTime.of(startHour, 0)).atZone(zone).toInstant().toEpochMilli(),
            date.plusDays(1).atTime(LocalTime.of(startHour, 0)).atZone(zone).toInstant().toEpochMilli(),
        )

        fun containing(epochMs: Long, zone: ZoneId, startHour: Int = DAY_START_HOUR): DayWindow {
            val local = Instant.ofEpochMilli(epochMs).atZone(zone).toLocalDate()
            val today = of(local, zone, startHour)
            return if (epochMs >= today.startMs) today else of(local.minusDays(1), zone, startHour)
        }
    }
}
