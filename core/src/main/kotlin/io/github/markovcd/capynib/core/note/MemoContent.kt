package io.github.markovcd.capynib.core.note

/** The parts of a note that live in a memo's Markdown content; [trashed] marks a note in the trash (ADR 0006). */
data class MemoContent(val title: String, val body: String, val color: NoteColor, val trashed: Boolean = false)
