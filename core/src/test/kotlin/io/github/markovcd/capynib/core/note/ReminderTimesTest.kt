package io.github.markovcd.capynib.core.note

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class ReminderTimesTest {
    private val zone = ZoneId.of("Asia/Kolkata")

    private fun at(text: String): Long = LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()

    private fun choices(now: String): Map<ReminderChoice, String> =
        ReminderTimes.choices(at(now), zone).mapValues { java.time.Instant.ofEpochMilli(it.value).atZone(zone).toLocalDateTime().toString() }

    @Test
    fun Each_choice_falls_at_its_time_in_the_phones_time_zone() {
        assertEquals(
            mapOf(
                ReminderChoice.LaterToday to "2026-12-03T18:00",
                ReminderChoice.TomorrowMorning to "2026-12-04T08:00",
                ReminderChoice.NextWeek to "2026-12-07T08:00",
            ),
            choices("2026-12-03T09:30"),
        )
    }

    @Test
    fun Later_today_is_offered_until_an_hour_before_evening() {
        assertEquals(true, ReminderChoice.LaterToday in choices("2026-12-03T16:59"))
        assertEquals(false, ReminderChoice.LaterToday in choices("2026-12-03T17:00"))
    }

    @Test
    fun Next_week_on_a_monday_is_the_monday_after() {
        assertEquals("2026-12-14T08:00", choices("2026-12-07T10:00")[ReminderChoice.NextWeek])
    }
}
