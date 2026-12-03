package io.github.markovcd.capynib.ui.editor

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import io.github.markovcd.capynib.R
import io.github.markovcd.capynib.core.note.ReminderChoice
import io.github.markovcd.capynib.core.note.ReminderTimes
import io.github.markovcd.capynib.ui.Tags
import io.github.markovcd.capynib.ui.reminderText
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneOffset

/**
 * The bell in the open note's top bar: a menu of quick times, a date and time picker, and removing the reminder.
 * Setting the first reminder asks for permission to notify.
 */
@Composable
internal fun ReminderButton(at: Long?, reminder: EditorReminder) {
    var open by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val askToNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val set = { time: Long ->
        reminder.set(time)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            askToNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.testTag(Tags.REMIND)) {
            if (at == null) {
                Icon(Icons.Outlined.NotificationsNone, contentDescription = stringResource(R.string.editor_remind))
            } else {
                Icon(Icons.Filled.Notifications, contentDescription = stringResource(R.string.editor_reminder_set))
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            val choices = remember(open) { ReminderTimes.choices(reminder.clock(), reminder.zone()) }
            choices.forEach { (choice, time) ->
                DropdownMenuItem(
                    text = { Text(stringResource(choice.label) + " · " + reminderText(time, reminder.zone())) },
                    modifier = Modifier.testTag(Tags.reminderChoice(choice.name)),
                    onClick = {
                        open = false
                        set(time)
                    },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.reminder_pick)) },
                modifier = Modifier.testTag(Tags.REMINDER_PICK),
                onClick = {
                    open = false
                    picking = true
                },
            )
            if (at != null) {
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.reminder_remove)) },
                    modifier = Modifier.testTag(Tags.REMINDER_REMOVE),
                    onClick = {
                        open = false
                        reminder.remove()
                    },
                )
            }
        }
    }
    if (picking) {
        ReminderPicker(at ?: ReminderTimes.choices(reminder.clock(), reminder.zone()).getValue(ReminderChoice.TomorrowMorning), reminder, onPicked = {
            picking = false
            set(it)
        }, onDismiss = { picking = false })
    }
}

/** The note's reminder under its title; tapping it removes nothing, the bell does that. */
@Composable
internal fun ReminderChip(at: Long, reminder: EditorReminder, modifier: Modifier = Modifier) {
    AssistChip(
        onClick = {},
        label = { Text(reminderText(at, reminder.zone())) },
        leadingIcon = { Icon(Icons.Outlined.Alarm, contentDescription = null, modifier = Modifier.size(AssistChipDefaults.IconSize)) },
        modifier = modifier.testTag(Tags.REMINDER),
    )
}

/** A date, then a time, starting from [initial]; the date picker works in UTC days, so the day is read back as one. */
@Composable
private fun ReminderPicker(initial: Long, reminder: EditorReminder, onPicked: (Long) -> Unit, onDismiss: () -> Unit) {
    val start = Instant.ofEpochMilli(initial).atZone(reminder.zone())
    val date = rememberDatePickerState(initialSelectedDateMillis = start.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    val time = rememberTimePickerState(initialHour = start.hour, initialMinute = start.minute)
    var choosingTime by remember { mutableStateOf(false) }
    if (!choosingTime) {
        DatePickerDialog(
            onDismissRequest = onDismiss,
            confirmButton = { TextButton(onClick = { choosingTime = true }, enabled = date.selectedDateMillis != null) { Text(stringResource(R.string.reminder_next)) } },
            dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.reminder_cancel)) } },
        ) { DatePicker(date) }
    } else {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.reminder_pick_time)) },
            text = { TimePicker(time) },
            confirmButton = {
                TextButton(onClick = {
                    val day = Instant.ofEpochMilli(date.selectedDateMillis ?: return@TextButton).atZone(ZoneOffset.UTC).toLocalDate()
                    onPicked(day.atTime(LocalTime.of(time.hour, time.minute)).atZone(reminder.zone()).toInstant().toEpochMilli())
                }) { Text(stringResource(R.string.reminder_ok)) }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.reminder_cancel)) } },
            modifier = Modifier.size(width = 340.dp, height = 520.dp),
        )
    }
}

private val ReminderChoice.label: Int
    get() = when (this) {
        ReminderChoice.LaterToday -> R.string.reminder_later_today
        ReminderChoice.TomorrowMorning -> R.string.reminder_tomorrow
        ReminderChoice.NextWeek -> R.string.reminder_next_week
    }
