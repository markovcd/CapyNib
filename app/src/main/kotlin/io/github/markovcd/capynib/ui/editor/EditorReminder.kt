package io.github.markovcd.capynib.ui.editor

import io.github.markovcd.capynib.core.store.ReminderStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import java.time.ZoneId

/** The open note's reminder: when it is set for, if at all, and setting or removing it. */
class EditorReminder(
    private val reminders: ReminderStore,
    private val noteId: String,
    scope: CoroutineScope,
    val clock: () -> Long,
    val zone: () -> ZoneId,
) {
    val at: StateFlow<Long?> = reminders.observe(noteId).stateIn(scope, SharingStarted.Eagerly, reminders.of(noteId))

    fun set(at: Long) = reminders.set(noteId, at)

    fun remove() = reminders.clear(noteId)
}
