package io.github.markovcd.capynib.ui.editor

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import io.github.markovcd.capynib.AppGraph
import io.github.markovcd.capynib.TestGraphs
import io.github.markovcd.capynib.core.note.ReminderChoice
import io.github.markovcd.capynib.core.note.ReminderTimes
import io.github.markovcd.capynib.ui.CapynibRoot
import io.github.markovcd.capynib.ui.Tags
import io.github.markovcd.capynib.ui.awaitNoTag
import io.github.markovcd.capynib.ui.awaitTag
import io.github.markovcd.capynib.ui.openNote
import io.github.markovcd.capynib.ui.waitForStore
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Setting and removing a note's reminder from the bell in the open note, and seeing it on the card. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class RemindersTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var graph: AppGraph

    @Before
    fun start() {
        graph = TestGraphs.create()
        compose.setContent { CapynibRoot(graph) }
    }

    @Test
    fun A_reminder_set_from_the_bell_shows_in_the_note_and_on_its_card() {
        val id = graph.store.create(graph.clock(), title = "Call the bank").id
        compose.openNote(id)
        val tomorrow = ReminderTimes.choices(graph.clock(), graph.zone()).getValue(ReminderChoice.TomorrowMorning)

        compose.onNodeWithTag(Tags.REMIND).performClick()
        compose.onNodeWithTag(Tags.reminderChoice(ReminderChoice.TomorrowMorning.name)).performClick()

        compose.waitForStore { graph.store.reminders.of(id) == tomorrow }
        compose.awaitTag(Tags.REMINDER)
        compose.onNodeWithTag(Tags.BACK).performClick()
        // A card merges what it holds into one node; the reminder is found inside it.
        compose.waitUntil(timeoutMillis = 5_000) { compose.onAllNodesWithTag(Tags.cardReminder(id), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun Removing_the_reminder_takes_it_off_the_note() {
        val id = graph.store.create(graph.clock(), title = "Call the bank").id
        graph.store.reminders.set(id, graph.clock() + 3_600_000)
        compose.openNote(id)
        compose.awaitTag(Tags.REMINDER)

        compose.onNodeWithTag(Tags.REMIND).performClick()
        compose.onNodeWithTag(Tags.REMINDER_REMOVE).performClick()

        compose.waitForStore { graph.store.reminders.of(id) == null }
        compose.awaitNoTag(Tags.REMINDER)
    }
}
