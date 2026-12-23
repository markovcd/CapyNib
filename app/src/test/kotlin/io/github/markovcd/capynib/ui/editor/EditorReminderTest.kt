package io.github.markovcd.capynib.ui.editor

import io.github.markovcd.capynib.TestGraphs
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class EditorReminderTest {
    private val graph = TestGraphs.create()

    @Test
    fun A_reminder_is_written_on_the_dispatcher_given_in_the_order_asked() = runTest {
        val id = graph.store.create(graph.clock(), title = "Call the bank").id
        val reminder = EditorReminder(graph.store.reminders, id, backgroundScope, backgroundScope, StandardTestDispatcher(testScheduler), graph.clock, graph.zone)

        reminder.set(5_000)
        reminder.remove()
        reminder.set(7_000)
        assertEquals(null, graph.store.reminders.of(id))

        testScheduler.advanceUntilIdle()
        assertEquals(7_000L, graph.store.reminders.of(id))
    }
}
