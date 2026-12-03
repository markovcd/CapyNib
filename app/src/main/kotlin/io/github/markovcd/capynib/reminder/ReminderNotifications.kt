package io.github.markovcd.capynib.reminder

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import io.github.markovcd.capynib.R
import io.github.markovcd.capynib.core.note.Checklist
import io.github.markovcd.capynib.core.note.Note
import io.github.markovcd.capynib.ui.MainActivity

/** The notification a reminder shows: the note's title and first lines; tapping it opens the note. */
class ReminderNotifications(private val context: Context) {
    private val manager = NotificationManagerCompat.from(context)

    /** Shows the reminder on [note]; without permission to notify there is nothing to show it in. */
    fun show(note: Note) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.reminder_channel), NotificationManager.IMPORTANCE_HIGH),
        )
        val lines = Checklist.parse(note.body).map { it.text }.filter { it.isNotBlank() }
        val title = note.title.ifBlank { lines.firstOrNull() ?: context.getString(R.string.reminder_untitled) }
        val text = (if (note.title.isBlank()) lines.drop(1) else lines).joinToString("\n")
        val open = PendingIntent.getActivity(
            context,
            note.id.hashCode(),
            openNote(context, note.id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_reminder)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        manager.notify(note.id, ID, notification)
    }

    companion object {
        const val CHANNEL = "reminders"
        private const val ID = 1
        private const val ACTION_OPEN_NOTE = "io.github.markovcd.capynib.action.OPEN_NOTE"
        private const val EXTRA_NOTE = "note"

        fun openNote(context: Context, noteId: String): Intent =
            Intent(ACTION_OPEN_NOTE)
                .setClass(context, MainActivity::class.java)
                .putExtra(EXTRA_NOTE, noteId)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

        /** The note a reminder's notification asks to open; null for any other intent, and one replayed from recents. */
        fun noteToOpen(intent: Intent): String? =
            intent.takeIf { it.action == ACTION_OPEN_NOTE && it.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0 }
                ?.getStringExtra(EXTRA_NOTE)
    }
}
