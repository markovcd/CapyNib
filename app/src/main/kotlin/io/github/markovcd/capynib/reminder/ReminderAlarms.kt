package io.github.markovcd.capynib.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import io.github.markovcd.capynib.core.note.Reminder

/**
 * Keeps one alarm set for the soonest reminder. When it goes off, [ReminderReceiver] notifies about every
 * reminder due and sets the alarm for the next. Exact where the phone allows it, otherwise as close as Android will.
 */
class ReminderAlarms(private val context: Context) {
    private val alarms = context.getSystemService(AlarmManager::class.java)

    fun scheduleNext(reminders: List<Reminder>) {
        val pending = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, ReminderReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val next = reminders.minOfOrNull { it.at }
        when {
            next == null -> alarms.cancel(pending)
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms() ->
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pending)
            else -> alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pending)
        }
    }
}
