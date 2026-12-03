package io.github.markovcd.capynib.core.note

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** When each [ReminderChoice] falls, in the phone's time zone. */
object ReminderTimes {
    val MORNING: LocalTime = LocalTime.of(8, 0)
    val EVENING: LocalTime = LocalTime.of(18, 0)

    /** The choices open at [now] in [zone], in epoch milliseconds; later today is offered until an hour before evening. */
    fun choices(now: Long, zone: ZoneId): Map<ReminderChoice, Long> {
        val here = Instant.ofEpochMilli(now).atZone(zone)
        val today = here.toLocalDate()
        return buildMap {
            if (here.toLocalTime() < EVENING.minusHours(1)) put(ReminderChoice.LaterToday, today.atTime(EVENING).atZone(zone))
            put(ReminderChoice.TomorrowMorning, today.plusDays(1).atTime(MORNING).atZone(zone))
            put(ReminderChoice.NextWeek, today.with(TemporalAdjusters.next(DayOfWeek.MONDAY)).atTime(MORNING).atZone(zone))
        }.mapValues { it.value.toInstant().toEpochMilli() }
    }
}
