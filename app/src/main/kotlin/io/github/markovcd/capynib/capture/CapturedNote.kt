package io.github.markovcd.capynib.capture

import io.github.markovcd.capynib.core.note.Opening

/** A note for the screen to open the way [opening] says: one a quick capture made, or one a reminder names. */
data class CapturedNote(val id: String, val opening: Opening = Opening.Type)
