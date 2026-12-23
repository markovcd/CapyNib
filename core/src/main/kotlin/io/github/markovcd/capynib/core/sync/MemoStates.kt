package io.github.markovcd.capynib.core.sync

import io.github.markovcd.capynib.core.memos.MemoState
import io.github.markovcd.capynib.core.note.MemoCodec
import io.github.markovcd.capynib.core.note.MemoContent
import io.github.markovcd.capynib.core.note.Note
import io.github.markovcd.capynib.core.store.StoredNote

/** The memo a note is written to the server as. Memos has no trash, so a note in the trash is archived and tagged `#capynib/trash` there (ADR 0006). */
fun Note.toMemoState(): MemoState =
    (archived || inTrash).let { MemoState(MemoCodec.encode(MemoContent(title, body, color, inTrash), it), pinned, it, position, created = createdAt / 1000) }

/** The note content of the memo. */
internal fun MemoState.toContent(): MemoContent = MemoCodec.decode(content, archived)

/**
 * The memo without the `#capynib/trash` left on it when [local] was in the trash and was restored in the memos web app,
 * which only takes the memo out of the archive. A `#capynib/trash` the user wrote on a note in use stays.
 */
internal fun MemoState.withoutLeftoverTrashTag(local: StoredNote?): MemoState {
    if (archived || local?.ownsTrashTag != true) return this
    val read = MemoCodec.decode(content, archived = true)
    return if (read.trashed) copy(content = MemoCodec.encode(read.copy(trashed = false), archived = false)) else this
}

/**
 * Whether the `#capynib/trash` the note's memo was last seen with marks the trash. On a memo since taken out of the archive
 * it does while the note's body does not hold it.
 */
internal val StoredNote.ownsTrashTag: Boolean
    get() {
        val memo = synced ?: return false
        val read = MemoCodec.decode(memo.content, archived = true)
        return read.trashed && (memo.archived || note.body == read.body)
    }
