package io.github.markovcd.capynib.reminder

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import io.github.markovcd.capynib.TestGraphs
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
class ReminderNotificationsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val notifications = shadowOf(context.getSystemService(NotificationManager::class.java))
    private val graph = TestGraphs.create()

    @Test
    fun A_due_reminder_notifies_with_the_note_and_goes_while_a_later_one_waits() {
        shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val now = graph.clock()
        val due = graph.store.create(now, title = "Call the bank", body = "about the loan")
        val later = graph.store.create(now, title = "Later")
        graph.store.reminders.set(due.id, now - 1)
        graph.store.reminders.set(later.id, now + 3_600_000)

        graph.notifyDueReminders()

        val shown = notifications.allNotifications.single()
        assertEquals("Call the bank", shown.extras.getString("android.title"))
        assertEquals("about the loan", shown.extras.getCharSequence("android.text").toString())
        assertNull(graph.store.reminders.of(due.id))
        assertEquals(listOf(Reminder(later.id, now + 3_600_000)), graph.store.reminders.active())
    }

    @Test
    fun Without_permission_to_notify_a_due_reminder_is_still_taken_off() {
        val now = graph.clock()
        val note = graph.store.create(now, title = "Quiet")
        graph.store.reminders.set(note.id, now - 1)

        graph.notifyDueReminders()

        assertEquals(0, notifications.allNotifications.size)
        assertNull(graph.store.reminders.of(note.id))
    }

    @Test
    fun Tapping_the_notification_opens_its_note_but_a_replay_from_recents_does_not() {
        val intent = ReminderNotifications.openNote(context, "n1")

        assertEquals("n1", ReminderNotifications.noteToOpen(intent))
        assertNull(ReminderNotifications.noteToOpen(Intent(intent).addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)))
        assertNull(ReminderNotifications.noteToOpen(Intent(Intent.ACTION_MAIN)))
    }
}
