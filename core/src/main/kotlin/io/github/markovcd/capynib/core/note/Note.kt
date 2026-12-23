package io.github.markovcd.capynib.core.note

/**
 * A note as the user sees it. [body] is plain text in which `- [ ] ` and `- [x] ` lines
 * are checklist items (see [Checklist]). Times are epoch milliseconds; [trashedAt] is set while
 * the note is in the trash. [position] orders the board, highest first; it is
 * the time the note was made, in epoch seconds, until the note is moved (ADR 0013). [recordings] are the voice clips in it and
 * [photos] its images, each oldest first.
 */
data class Note(
    val id: String,
    val title: String,
    val body: String,
    val color: NoteColor,
    val pinned: Boolean,
    val archived: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
    val position: Long,
    val trashedAt: Long? = null,
    val recordings: List<Recording> = emptyList(),
    val photos: List<Photo> = emptyList(),
) {
    /** Nothing in it: no title, no line (checklist items included) with any text, no recording and no photo. */
    val isBlank: Boolean get() = title.isBlank() && Checklist.parse(body).all { it.text.isBlank() } && recordings.isEmpty() && photos.isEmpty()

    val inTrash: Boolean get() = trashedAt != null

    /** What the note is called: its title, or else its first line with any text, without a checklist item's box; empty when it has neither. */
    val heading: String get() = title.ifBlank { Checklist.parse(body).firstOrNull { it.text.isNotBlank() }?.text.orEmpty() }

    /** Same user-visible content, ignoring id, times, recordings and photos. */
    fun sameContentAs(other: Note): Boolean =
        title == other.title && body == other.body && color == other.color && pinned == other.pinned && archived == other.archived

    companion object {
        /** [text] as a title. The title is the memo's first line, so each line break becomes a space, keeping the length. */
        fun title(text: String): String = text.replace('\n', ' ').replace('\r', ' ')
    }
}
