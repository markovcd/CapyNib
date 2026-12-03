package io.github.markovcd.capynib.core.note

/** A reminder on note [noteId]: the phone notifies about it at [at], in epoch milliseconds. */
data class Reminder(val noteId: String, val at: Long)
