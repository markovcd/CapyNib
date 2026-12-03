# 12. Reminders stay on the device

## Context

Keep lets a note remind its owner at a set time. memos has no reminders, and a note's memo is its
Markdown and a few flags (ADR 0002), so a reminder written there would show in the memos web app and
reach every device, each of which would then notify about it.

## Decision

- A reminder is a time on one note, kept in its own table on this device (`reminder`, `ReminderStore`)
  and never synced. Setting or removing one is not an edit: the note's version and memo are unchanged.
- A note holds one reminder at most. One on a note in the trash waits until the note is restored, and
  deleting the note drops it.
- The phone keeps one alarm, for the soonest reminder (`ReminderAlarms`). When it goes off, every
  reminder that is due shows a notification and is taken off, and the alarm moves to the next. The
  alarm is set again after a restart, an update, or a change of clock or time zone.
- The alarm is exact: `USE_EXACT_ALARM` from Android 13, `SCHEDULE_EXACT_ALARM` before it. Notifications
  are asked for the first time a reminder is set; without them a due reminder is taken off silently.
- The bell in the open note offers later today (until an hour before 18:00), tomorrow at 08:00 and next
  Monday at 08:00 (`ReminderTimes`), or a date and time picked by hand.

## Consequences

- A reminder is lost with the device or a reinstall, and other devices and the memos web app never see it.
- Google Play allows `USE_EXACT_ALARM` only for apps whose core function needs it; a Play listing may
  have to argue that, or fall back to `SCHEDULE_EXACT_ALARM` with the user's grant.
