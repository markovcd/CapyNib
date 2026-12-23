package io.github.markovcd.capynib.ui.editor

import io.github.markovcd.capynib.core.store.ReminderStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.ZoneId

/**
 * The open note's reminder: when it is set for, if at all, and setting or removing it. Writes run on [io] in the
 * order asked, in [writeScope], which outlives the screen, so leaving the note never drops one.
 */
class EditorReminder(
    private val reminders: ReminderStore,
    private val noteId: String,
    scope: CoroutineScope,
    private val writeScope: CoroutineScope,
    io: CoroutineDispatcher,
    val clock: () -> Long,
    val zone: () -> ZoneId,
) {
    private val oneAtATime = io.limitedParallelism(1)

    val at: StateFlow<Long?> = reminders.observe(noteId).stateIn(scope, SharingStarted.Eagerly, null)

    fun set(at: Long) {
        writeScope.launch(oneAtATime) { reminders.set(noteId, at) }
    }

    fun remove() {
        writeScope.launch(oneAtATime) { reminders.clear(noteId) }
    }
}
