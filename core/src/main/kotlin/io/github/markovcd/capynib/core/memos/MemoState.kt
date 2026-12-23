package io.github.markovcd.capynib.core.memos

/**
 * What Capynib reads from and writes to a memo. [created] is its create time in epoch seconds. [position] is the
 * note's place on the board, the same as [created] until the note is moved ([PositionLine]).
 */
data class MemoState(val content: String, val pinned: Boolean, val archived: Boolean, val position: Long, val created: Long = position) {
    /** Everything but the [position] and the date: what a reorder leaves alone. */
    fun sameContentAs(other: MemoState): Boolean = copy(position = other.position, created = other.created) == other
}
