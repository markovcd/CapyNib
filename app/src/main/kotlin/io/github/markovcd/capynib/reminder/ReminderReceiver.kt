package io.github.markovcd.capynib.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.markovcd.capynib.CapynibApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Notifies about the reminders that are due when the reminder alarm goes off, and after the phone starts, the app is
 * updated or the clock or time zone changes, which clear or shift alarms, and once the user allows exact alarms; each
 * time it sets the alarm for the next.
 */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val graph = (context.applicationContext as CapynibApp).graph
        val done = goAsync()
        graph.scope.launch(Dispatchers.IO) {
            try {
                graph.notifyDueReminders()
            } finally {
                done.finish()
            }
        }
    }
}
