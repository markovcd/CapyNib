package io.github.markovcd.capynib.reminder

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import io.github.markovcd.capynib.core.note.Reminder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager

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

    @Test
    fun The_alarm_is_exact_only_while_the_user_allows_it() {
        val windows = listOf(true, false).associateWith { allowed ->
            ShadowAlarmManager.setCanScheduleExactAlarms(allowed)
            ReminderAlarms(context).scheduleNext(listOf(Reminder("note", 8_000_000_000_000)))
            alarms.scheduledAlarms.single().windowLengthMs
        }

        assertEquals(mapOf(true to WINDOW_EXACT, false to WINDOW_HEURISTIC), windows)
    }

    @Test
    fun The_app_does_not_ask_for_the_exact_alarm_permission_google_play_restricts() {
        val asked = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions!!.toList()

        assertTrue(asked.toString(), Manifest.permission.SCHEDULE_EXACT_ALARM in asked)
        assertFalse(asked.toString(), Manifest.permission.USE_EXACT_ALARM in asked)
    }

    @Test
    fun Allowing_exact_alarms_sets_the_alarm_again() {
        val allowed = Intent(AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED).setPackage(context.packageName)

        val receivers = context.packageManager.queryBroadcastReceivers(allowed, 0).map { it.activityInfo.name }

        assertEquals(listOf(ReminderReceiver::class.java.name), receivers)
    }

    private companion object {
        // AlarmManager's own window lengths, which it hides.
        const val WINDOW_EXACT = 0L
        const val WINDOW_HEURISTIC = -1L
    }
}
