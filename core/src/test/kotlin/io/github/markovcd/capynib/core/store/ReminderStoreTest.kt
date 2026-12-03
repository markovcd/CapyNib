package io.github.markovcd.capynib.core.store

import io.github.markovcd.capynib.core.note.Reminder
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ReminderStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val store by lazy { TempStores(folder).open() }

    @Test
    fun A_reminder_reads_back_until_it_is_cleared_and_a_second_replaces_the_first() {
        val note = store.create(now = 1, title = "Call")

        store.reminders.set(note.id, at = 100)
        store.reminders.set(note.id, at = 200)
        assertEquals(200L, store.reminders.of(note.id))

        store.reminders.clear(note.id)
        assertNull(store.reminders.of(note.id))
    }

    @Test
    fun Reminders_are_active_soonest_first_and_due_once_their_time_has_come() = runTest {
        val later = store.create(now = 1, title = "later")
        val sooner = store.create(now = 2, title = "sooner")
        store.reminders.set(later.id, at = 300)
        store.reminders.set(sooner.id, at = 100)

        assertEquals(listOf(Reminder(sooner.id, 100), Reminder(later.id, 300)), store.reminders.observeActive().first())
        assertEquals(listOf(sooner.id), store.reminders.due(now = 200).map { it.noteId })
    }

    @Test
    fun A_reminder_waits_while_its_note_is_in_the_trash_and_goes_when_the_note_is_deleted() {
        val note = store.create(now = 1, title = "Call")
        store.reminders.set(note.id, at = 100)

        store.trash(note.id, now = 2)
        assertEquals(emptyList<Reminder>(), store.reminders.active())

        store.restore(note.id, now = 3)
        assertEquals(listOf(Reminder(note.id, 100)), store.reminders.active())

        store.deleteForever(note.id, now = 4)
        assertEquals(emptyList<Reminder>(), store.reminders.active())
        store.purge(note.id)
        assertNull(store.reminders.of(note.id))
    }
}
