package io.github.markovcd.capynib.core.store

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOneOrNull
import io.github.markovcd.capynib.core.db.ReminderQueries
import io.github.markovcd.capynib.core.note.Reminder
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow

/**
 * The notes' reminders, one at most per note, kept on this device only (ADR 0012). [NoteStore] owns it
 * and drops a note's reminder with the note. A reminder on a note in the trash waits until it is restored.
 */
class ReminderStore internal constructor(
    private val queries: ReminderQueries,
    private val dispatcher: CoroutineDispatcher,
) {
    fun set(noteId: String, at: Long) = queries.set(noteId, at)

    fun clear(noteId: String) = queries.clear(noteId)

    fun of(noteId: String): Long? = queries.ofNote(noteId).executeAsOneOrNull()

    fun observe(noteId: String): Flow<Long?> = queries.ofNote(noteId).asFlow().mapToOneOrNull(dispatcher)

    /** Reminders on notes in use, soonest first. */
    fun active(): List<Reminder> = queries.active(::Reminder).executeAsList()

    fun observeActive(): Flow<List<Reminder>> = queries.active(::Reminder).asFlow().mapToList(dispatcher)

    /** Reminders due by [now], which [clear] takes off once the phone has notified about them. */
    fun due(now: Long): List<Reminder> = active().filter { it.at <= now }
}
