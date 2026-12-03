package io.github.markovcd.capynib.reminder

import android.app.AlarmManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.markovcd.capynib.core.note.Reminder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class ReminderAlarmsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val alarms = shadowOf(context.getSystemService(AlarmManager::class.java))

    @Test
    fun One_alarm_is_set_for_the_soonest_reminder_and_none_when_there_are_none() {
        val reminders = ReminderAlarms(context)

        reminders.scheduleNext(listOf(Reminder("later", 9_000_000_000_000), Reminder("sooner", 8_000_000_000_000)))
        assertEquals(listOf(8_000_000_000_000L), alarms.scheduledAlarms.map { it.triggerAtMs })

        reminders.scheduleNext(emptyList())
        assertNull(alarms.peekNextScheduledAlarm())
    }
}
