package io.github.markovcd.capynib.ui

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** A reminder's time as the note and its card show it, such as "Fri 4 Dec, 08:00", in the phone's zone and language. */
fun reminderText(at: Long, zone: ZoneId = ZoneId.systemDefault(), locale: Locale = Locale.getDefault()): String {
    val time = Instant.ofEpochMilli(at).atZone(zone)
    val day = time.format(DateTimeFormatter.ofPattern("EEE d MMM", locale))
    return "$day, " + time.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale))
}
