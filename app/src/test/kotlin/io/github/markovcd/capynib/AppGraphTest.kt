package io.github.markovcd.capynib

import io.github.markovcd.capynib.core.memos.FakeMemosServer
import io.github.markovcd.capynib.settings.SyncSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class AppGraphTest {
    private val server = FakeMemosServer().apply { offline = true }
    private val graph = TestGraphs.create(server = server)

    private fun longTrashed(): String = graph.store.create(now = 1, title = "old").id.also { graph.store.trash(it, now = 2) }

    @Test
    fun Without_a_server_the_trash_is_emptied_of_notes_whose_days_are_up() {
        val id = longTrashed()

        graph.emptyTrash()

        assertNull(graph.store.get(id))
    }

    @Test
    fun With_a_server_a_note_whose_days_are_up_waits_for_a_sync_to_say_it_was_not_restored_elsewhere() {
        graph.settings.save(SyncSettings(FakeMemosServer.ADDRESS, "token"))
        val id = longTrashed()

        graph.emptyTrash()

        assertEquals(true, graph.store.get(id)?.inTrash)
    }
}
