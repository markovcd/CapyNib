package io.github.markovcd.capynib.core.sync

import io.github.markovcd.capynib.core.board.BoardContent
import io.github.markovcd.capynib.core.memos.FakeMemosServer
import io.github.markovcd.capynib.core.memos.MemoState
import io.github.markovcd.capynib.core.memos.MemosApi
import io.github.markovcd.capynib.core.memos.ServerAddress
import io.github.markovcd.capynib.core.memos.SyncFailure
import io.github.markovcd.capynib.core.note.NoteColor
import io.github.markovcd.capynib.core.store.TempStores
import io.github.markovcd.capynib.core.store.Trash
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.time.Duration.Companion.days

class SyncEngineTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val stores by lazy { TempStores(folder) }
    private val server = FakeMemosServer()
    private var now = 100L
    private val store by lazy { stores.open() }
    private val engine by lazy { SyncEngine(store, server, FakeMemosServer.ADDRESS) { now } }

    private fun note(title: String = "", body: String = "", color: NoteColor = NoteColor.Default) =
        store.create(++now, title, body, color)

    @Test
    fun A_note_written_offline_reaches_the_server_on_the_first_sync() = runTest {
        val note = note("Shopping", "- [ ] milk", NoteColor.Sand)

        val report = engine.sync()

        assertEquals(1, report.sent)
        assertEquals(MemoState("# Shopping\n\n- [ ] milk\n\n#color/sand", false, false, note.position, note.createdAt / 1000), server.memos.getValue(note.id).state)
        assertEquals(emptyList<String>(), store.pending().map { it.note.id })
    }

    @Test
    fun A_memo_made_on_the_server_appears_as_a_note() = runTest {
        server.put("web1", "# From the web\n\nhello\n\n#color/mint", pinned = true)

        val report = engine.sync()

        assertEquals(1, report.received)
        val note = store.get("web1")!!
        assertEquals(listOf("From the web", "hello", NoteColor.Mint, true), listOf(note.title, note.body, note.color, note.pinned))
        assertEquals(emptyList<String>(), store.pending().map { it.note.id })
    }

    @Test
    fun Typing_more_into_a_synced_note_updates_its_memo() = runTest {
        val note = note(body = "draft")
        engine.sync()

        store.save(store.get(note.id)!!.copy(body = "draft, finished"), ++now)
        engine.sync()

        assertEquals("draft, finished", server.memos.getValue(note.id).state.content)
    }

    @Test
    fun An_edit_made_on_the_server_replaces_an_unedited_note() = runTest {
        val note = note(body = "v1")
        engine.sync()

        server.put(note.id, "v2 from web")
        engine.sync()

        assertEquals("v2 from web", store.get(note.id)!!.body)
    }

    @Test
    fun When_both_sides_changed_the_local_edit_wins_and_the_server_version_is_kept_as_a_new_note() = runTest {
        val note = note(body = "v1")
        engine.sync()
        server.put(note.id, "server edit")
        store.save(store.get(note.id)!!.copy(body = "local edit"), ++now)

        val report = engine.sync()

        assertEquals(1, report.conflicts)
        assertEquals("local edit", server.memos.getValue(note.id).state.content)
        assertEquals(setOf("local edit", "server edit"), store.visible().map { it.body }.toSet())
        assertEquals(setOf("local edit", "server edit"), server.memos.values.map { it.state.content }.toSet())
    }

    @Test
    fun A_note_moved_here_is_moved_on_the_server_and_on_another_device() = runTest {
        val bottom = note(body = "bottom")
        note(body = "middle")
        note(body = "top")
        val tabletStore = stores.open("t")
        engine.sync()
        SyncEngine(tabletStore, server, FakeMemosServer.ADDRESS) { now }.sync()

        store.move(BoardContent.of(store.visible()).move(bottom.id, 0))
        engine.sync()
        SyncEngine(tabletStore, server, FakeMemosServer.ADDRESS) { now }.sync()

        assertEquals(listOf("bottom", "top", "middle"), tabletStore.visible().map { it.body })
        assertEquals(store.get(bottom.id)!!.position, server.memos.getValue(bottom.id).state.position)
    }

    @Test
    fun A_note_keeps_the_time_it_was_made_when_it_is_moved_here_and_on_another_device() = runTest {
        now = 1_700_000_000_000
        val bottom = note(body = "bottom")
        now += 1.days.inWholeMilliseconds
        note(body = "top")
        val made = bottom.createdAt / 1000
        val tabletStore = stores.open("t")
        val tablet = SyncEngine(tabletStore, server, FakeMemosServer.ADDRESS) { now }
        engine.sync()
        tablet.sync()

        store.move(BoardContent.of(store.visible()).move(bottom.id, 0))
        engine.sync()
        tablet.sync()

        assertEquals(made, server.memos.getValue(bottom.id).state.created)
        assertEquals(listOf(made, made), listOf(store, tabletStore).map { it.get(bottom.id)!!.createdAt / 1000 })
        assertEquals(listOf("bottom", "top"), tabletStore.visible().map { it.body })
    }

    @Test
    fun A_create_time_changed_in_memos_is_the_notes_even_when_the_note_was_edited_here() = runTest {
        val plain = note(body = "plain")
        val edited = note(body = "edited")
        val conflicting = note(body = "conflicting")
        val notes = listOf(plain, edited, conflicting)
        engine.sync()
        notes.forEach { server.redate(it.id, 5_000) }
        listOf(edited, conflicting).forEach { store.save(store.get(it.id)!!.copy(body = "typed here"), ++now) }
        server.put(conflicting.id, "typed in memos")

        engine.sync()

        assertEquals(List(3) { 5_000_000L }, notes.map { store.get(it.id)!!.createdAt })
        assertEquals(List(3) { 5_000L }, notes.map { server.memos.getValue(it.id).state.created })
    }

    @Test
    fun A_note_moved_on_the_server_moves_here() = runTest {
        val note = note(body = "sinks")
        note(body = "stays")
        engine.sync()

        server.move(note.id, -5)
        engine.sync()

        assertEquals(listOf("stays", "sinks"), store.visible().map { it.body })
    }

    @Test
    fun A_note_moved_on_the_server_and_edited_here_keeps_both_without_a_conflict_copy() = runTest {
        val note = note(body = "v1")
        note(body = "other")
        engine.sync()
        server.move(note.id, 50)
        store.save(store.get(note.id)!!.copy(body = "local edit"), ++now)

        val report = engine.sync()

        assertEquals(0, report.conflicts)
        assertEquals(MemoState("local edit", false, false, 50, note.createdAt / 1000), server.memos.getValue(note.id).state)
        assertEquals(listOf("local edit", "other"), store.visible().map { it.body })
    }

    @Test
    fun A_note_moved_here_and_edited_on_the_server_keeps_both_without_a_conflict_copy() = runTest {
        val note = note(body = "v1")
        note(body = "other")
        engine.sync()
        store.move(mapOf(note.id to 50L))
        server.put(note.id, "server edit")

        val report = engine.sync()

        assertEquals(0, report.conflicts)
        assertEquals(MemoState("server edit", false, false, 50, note.createdAt / 1000), server.memos.getValue(note.id).state)
        assertEquals(listOf("server edit", "other"), store.visible().map { it.body })
    }

    @Test
    fun A_note_deleted_here_is_deleted_on_the_server() = runTest {
        val note = note(body = "bye")
        engine.sync()

        store.deleteForever(note.id, ++now)
        val report = engine.sync()

        assertEquals(1, report.deletedThere)
        assertTrue(note.id !in server.memos)
        assertNull(store.stored(note.id))
    }

    @Test
    fun A_note_deleted_before_it_was_ever_sent_never_reaches_the_server() = runTest {
        val note = note(body = "oops")
        store.deleteForever(note.id, ++now)

        engine.sync()

        assertEquals(0, server.memos.size)
        assertNull(store.stored(note.id))
    }

    @Test
    fun A_note_in_the_trash_is_archived_on_the_server_and_deleted_there_a_week_later() = runTest {
        val note = note(body = "bye")
        engine.sync()

        store.trash(note.id, ++now)
        engine.sync()
        assertEquals(MemoState("bye\n\n#capynib/trash", false, true, note.position, note.createdAt / 1000), server.memos.getValue(note.id).state)

        now += Trash.DEFAULT_DAYS.days.inWholeMilliseconds
        val report = engine.sync()

        assertEquals(1, report.deletedThere)
        assertTrue(note.id !in server.memos)
        assertNull(store.stored(note.id))
    }

    @Test
    fun A_sync_keeps_trashed_notes_for_the_days_it_is_given() = runTest {
        val note = note(body = "bye")
        val engine = SyncEngine(store, server, FakeMemosServer.ADDRESS, trashDays = 2) { now }
        store.trash(note.id, now)

        now += 1.days.inWholeMilliseconds
        engine.sync()
        assertTrue(store.get(note.id)!!.inTrash)

        now += 1.days.inWholeMilliseconds
        engine.sync()
        assertNull(store.stored(note.id))
    }

    @Test
    fun A_note_restored_from_the_trash_is_back_on_the_server_as_it_was() = runTest {
        val plain = note(body = "plain")
        val archived = note(body = "archived")
        store.save(archived.copy(archived = true), ++now)
        engine.sync()

        for (id in listOf(plain.id, archived.id)) store.trash(id, ++now)
        engine.sync()
        for (id in listOf(plain.id, archived.id)) store.restore(id, ++now)
        engine.sync()

        assertEquals(listOf(false, true), listOf(plain.id, archived.id).map { server.memos.getValue(it).state.archived })
        assertEquals(emptyList<String>(), store.pending().map { it.note.id })
    }

    @Test
    fun A_trashed_note_whose_memo_is_unarchived_elsewhere_leaves_the_trash() = runTest {
        val note = note(body = "wanted after all")
        store.trash(note.id, ++now)
        engine.sync()

        server.put(note.id, "wanted after all", archived = false)
        engine.sync()

        val back = store.get(note.id)!!
        assertEquals(listOf(null, false), listOf(back.trashedAt, back.archived))
    }

    @Test
    fun A_trashed_note_edited_on_the_server_stays_in_the_trash_and_keeps_its_own_archive_state() = runTest {
        val note = note(body = "v1")
        store.trash(note.id, ++now)
        engine.sync()

        server.put(note.id, "v2 from web\n\n#capynib/trash", archived = true)
        engine.sync()

        val stored = store.get(note.id)!!
        assertEquals(listOf("v2 from web", false), listOf(stored.body, stored.archived))
        assertTrue(stored.inTrash)
        assertEquals(emptyList<String>(), store.pending().map { it.note.id })
    }

    @Test
    fun A_note_restored_in_the_memos_web_app_loses_the_trash_tag_there_too() = runTest {
        val note = note(title = "Old", body = "wanted", color = NoteColor.Sand)
        store.trash(note.id, ++now)
        engine.sync()

        server.put(note.id, "# Old\n\nwanted, and edited\n\n#color/sand\n\n#capynib/trash")
        engine.sync()

        val back = store.get(note.id)!!
        assertEquals(listOf("wanted, and edited", NoteColor.Sand, false), listOf(back.body, back.color, back.inTrash))
        assertEquals("# Old\n\nwanted, and edited\n\n#color/sand", server.memos.getValue(note.id).state.content)
        assertEquals(0, engine.sync().sent)
    }

    @Test
    fun A_trash_tag_left_by_a_restore_goes_with_a_later_sync_when_the_server_refuses_the_first() = runTest {
        val note = note(body = "wanted")
        store.trash(note.id, ++now)
        engine.sync()
        server.put(note.id, "wanted\n\n#capynib/trash")
        server.contentLimit = 0
        engine.sync()

        server.contentLimit = Int.MAX_VALUE
        server.put(note.id, "edited meanwhile\n\n#capynib/trash")
        engine.sync()

        assertEquals("edited meanwhile", server.memos.getValue(note.id).state.content)
        assertEquals(listOf("edited meanwhile"), store.visible().map { it.body })
    }

    @Test
    fun A_note_restored_here_and_in_the_memos_web_app_at_once_is_not_doubled() = runTest {
        val note = note(body = "wanted")
        store.trash(note.id, ++now)
        engine.sync()

        store.restore(note.id, ++now)
        server.put(note.id, "wanted\n\n#capynib/trash")
        engine.sync()

        assertEquals(listOf("wanted"), store.visible().map { it.body })
        assertEquals("wanted", server.memos.getValue(note.id).state.content)
    }

    @Test
    fun A_trash_tag_the_user_wrote_on_a_note_in_use_is_text_and_survives_edits_on_both_sides() = runTest {
        server.put("mine", "take out the\n#capynib/trash")
        engine.sync()
        assertEquals("take out the\n#capynib/trash", store.get("mine")!!.body)
        assertEquals("take out the\n#capynib/trash", server.memos.getValue("mine").state.content)

        store.save(store.get("mine")!!.copy(body = "today: take out the\n#capynib/trash"), ++now)
        engine.sync()
        assertEquals("today: take out the\n#capynib/trash", server.memos.getValue("mine").state.content)

        server.put("mine", "tomorrow: take out the\n#capynib/trash")
        engine.sync()
        engine.sync()
        assertEquals("tomorrow: take out the\n#capynib/trash", store.get("mine")!!.body)
        assertEquals("tomorrow: take out the\n#capynib/trash", server.memos.getValue("mine").state.content)
    }

    @Test
    fun A_note_trashed_on_one_device_is_in_the_trash_on_another() = runTest {
        val tabletStore = stores.open("t")
        val tablet = SyncEngine(tabletStore, server, FakeMemosServer.ADDRESS) { now }
        val kept = note(body = "kept")
        val binned = note(body = "binned")
        engine.sync()
        tablet.sync()

        store.trash(binned.id, ++now)
        engine.sync()
        tablet.sync()
        val fresh = stores.open("f")
        SyncEngine(fresh, server, FakeMemosServer.ADDRESS) { now }.sync()

        for (device in listOf(tabletStore, fresh)) {
            assertEquals(listOf(kept.id), device.visible().filterNot { it.inTrash }.map { it.id })
            val trashed = device.get(binned.id)!!
            assertEquals(listOf("binned", true, false), listOf(trashed.body, trashed.inTrash, trashed.archived))
        }
    }

    @Test
    fun A_note_restored_from_the_trash_elsewhere_leaves_the_trash_here() = runTest {
        val tabletStore = stores.open("t")
        val tablet = SyncEngine(tabletStore, server, FakeMemosServer.ADDRESS) { now }
        val note = note(body = "wanted after all")
        store.trash(note.id, ++now)
        engine.sync()
        tablet.sync()

        tabletStore.restore(note.id, ++now)
        tablet.sync()
        engine.sync()

        val back = store.get(note.id)!!
        assertEquals(listOf(null, false), listOf(back.trashedAt, back.archived))
    }

    @Test
    fun An_archived_memo_ending_in_a_trash_tag_of_the_users_own_stays_in_the_archive() = runTest {
        server.put("mine", "old receipts\n#trash", archived = true)

        engine.sync()
        now += Trash.DEFAULT_DAYS.days.inWholeMilliseconds
        engine.sync()

        val note = store.get("mine")!!
        assertEquals(listOf("old receipts\n#trash", true, false), listOf(note.body, note.archived, note.inTrash))
        assertEquals("old receipts\n#trash", server.memos.getValue("mine").state.content)
    }

    @Test
    fun A_note_in_the_trash_whose_memo_ends_in_a_bare_trash_tag_stays_there_until_its_days_are_up() = runTest {
        val note = note(body = "bye")
        engine.sync()
        store.trash(note.id, ++now)
        server.put(note.id, "bye\n\n#trash", archived = true)
        store.markPushed(note.id, store.stored(note.id)!!.version, server.memos.getValue(note.id).state)

        engine.sync()
        assertEquals(listOf("bye", true), store.get(note.id)!!.let { listOf(it.body, it.inTrash) })
        assertEquals("bye\n\n#trash", server.memos.getValue(note.id).state.content)

        now += Trash.DEFAULT_DAYS.days.inWholeMilliseconds
        engine.sync()
        assertEquals(emptySet<String>(), server.memos.keys)
    }

    @Test
    fun A_memo_tagged_long_ago_has_its_days_in_the_trash_from_when_this_device_first_sees_the_tag() = runTest {
        server.put("arrives", "never seen here\n\n#capynib/trash", archived = true)
        server.put("changes", "archived here", archived = true)
        now += 30.days.inWholeMilliseconds
        SyncEngine(store, server, FakeMemosServer.ADDRESS) { now }.sync()
        server.put("changes", "archived here\n\n#capynib/trash", archived = true)

        engine.sync()
        now += Trash.DEFAULT_DAYS.days.inWholeMilliseconds - 1
        engine.sync()
        assertEquals(setOf("arrives", "changes"), server.memos.keys)
        assertTrue(listOf("arrives", "changes").all { store.get(it)!!.inTrash })

        now += 1
        engine.sync()
        assertEquals(emptySet<String>(), server.memos.keys)
    }

    @Test
    fun A_note_restored_elsewhere_is_kept_by_a_device_that_syncs_only_after_its_days_in_the_trash() = runTest {
        val tabletStore = stores.open("t")
        val tablet = SyncEngine(tabletStore, server, FakeMemosServer.ADDRESS) { now }
        val note = note(body = "wanted after all")
        store.trash(note.id, ++now)
        engine.sync()
        tablet.sync()
        tabletStore.restore(note.id, ++now)
        tablet.sync()

        now += Trash.DEFAULT_DAYS.days.inWholeMilliseconds
        engine.sync()

        assertEquals(setOf(note.id), server.memos.keys)
        assertEquals(false, store.get(note.id)?.inTrash)
    }

    @Test
    fun A_note_trashed_before_memos_were_tagged_stays_in_the_trash_when_its_memo_changes() = runTest {
        val note = note(body = "v1")
        engine.sync()
        store.trash(note.id, ++now)
        engine.sync()
        // The memo as a version that archived trashed notes without the tag wrote it.
        server.put(note.id, "v1", archived = true)
        store.acceptServer(note.id, server.memos.getValue(note.id).state)

        server.put(note.id, "v2 from web", archived = true)
        engine.sync()

        val stored = store.get(note.id)!!
        assertEquals("v2 from web", stored.body)
        assertTrue(stored.inTrash)
    }

    @Test
    fun A_memo_deleted_on_the_server_disappears_here() = runTest {
        val note = note(body = "x")
        engine.sync()

        server.memos.remove(note.id)
        val report = engine.sync()

        assertEquals(1, report.deletedHere)
        assertNull(store.stored(note.id))
    }

    @Test
    fun A_memo_deleted_on_the_server_while_edited_here_comes_back_with_the_edit() = runTest {
        val note = note(body = "x")
        engine.sync()
        server.memos.remove(note.id)
        store.save(store.get(note.id)!!.copy(body = "still wanted"), ++now)

        engine.sync()

        assertEquals("still wanted", server.memos.getValue(note.id).state.content)
    }

    @Test
    fun Edits_made_while_the_server_is_down_are_sent_when_it_is_back() = runTest {
        val note = note(body = "offline")
        server.offline = true

        val failed = engine.sync()

        assertTrue(failed.failure is SyncFailure.Unreachable)
        assertEquals(listOf(note.id), store.pending().map { it.note.id })

        server.offline = false
        engine.sync()

        assertEquals("offline", server.memos.getValue(note.id).state.content)
        assertEquals(emptyList<String>(), store.pending().map { it.note.id })
    }

    @Test
    fun A_note_the_server_refuses_stays_pending_and_the_others_are_still_sent() = runTest {
        server.contentLimit = 20
        val long = note(body = "x".repeat(21))
        val short = note(body = "fits")

        val report = engine.sync()

        assertEquals(listOf(1, 1), listOf(report.sent, report.refused))
        assertTrue((report.failure as SyncFailure.Server).refused)
        assertEquals(setOf(short.id), server.memos.keys)
        assertEquals(listOf(long.id), store.pending().map { it.note.id })
    }

    @Test
    fun A_create_whose_reply_was_lost_does_not_make_a_duplicate() = runTest {
        val note = note(body = "once")
        server.loseNextCreateReply = true
        engine.sync()
        store.save(store.get(note.id)!!.copy(body = "once more"), ++now)

        engine.sync()

        assertEquals(1, server.memos.size)
        assertEquals(1, store.visible().size)
        assertEquals("once more", server.memos.getValue(note.id).state.content)
    }

    @Test
    fun An_empty_note_is_never_sent() = runTest {
        note()

        engine.sync()

        assertEquals(0, server.memos.size)
    }

    @Test
    fun Pinning_and_archiving_reach_the_server_and_come_back() = runTest {
        val note = note(body = "keep")
        store.save(note.copy(pinned = true, archived = true), ++now)
        engine.sync()

        assertEquals(MemoState("keep", true, true, note.position, note.createdAt / 1000), server.memos.getValue(note.id).state)

        server.put(note.id, "keep", pinned = false, archived = false)
        engine.sync()

        val back = store.get(note.id)!!
        assertEquals(listOf(false, false), listOf(back.pinned, back.archived))
    }

    @Test
    fun A_sync_with_nothing_changed_sends_nothing() = runTest {
        note(body = "x")
        engine.sync()
        val callsAfterFirst = server.calls

        val report = engine.sync()

        assertEquals(SyncReport(), report)
        assertEquals("only the user and the listing", callsAfterFirst + 2, server.calls)
    }

    @Test
    fun Two_devices_see_each_others_notes() = runTest {
        val phone = engine
        val tabletStore = stores.open("t")
        val tablet = SyncEngine(tabletStore, server, FakeMemosServer.ADDRESS) { now }
        note(title = "from phone")
        tabletStore.create(++now, "from tablet", "")

        phone.sync()
        tablet.sync()
        phone.sync()

        assertEquals(setOf("from phone", "from tablet"), store.visible().map { it.title }.toSet())
        assertEquals(setOf("from phone", "from tablet"), tabletStore.visible().map { it.title }.toSet())
    }

    @Test
    fun Notes_synced_with_one_server_are_sent_to_the_next_server_rather_than_deleted() = runTest {
        val note = note("Keep me", "body")
        engine.sync()
        val other = FakeMemosServer()

        val report = SyncEngine(store, other, ServerAddress.parse("https://other.test")!!) { now }.sync()

        assertEquals(1, report.sent)
        assertEquals("Keep me", store.get(note.id)!!.title)
        assertEquals(server.memos.getValue(note.id).state, other.memos.getValue(note.id).state)
    }

    @Test
    fun Notes_synced_as_one_user_are_sent_to_another_user_on_the_same_server() = runTest {
        val note = note("Keep me", "body")
        engine.sync()
        server.memos.clear()
        server.user = "someone-else"

        val report = engine.sync()

        assertEquals(1, report.sent)
        assertEquals("Keep me", store.get(note.id)!!.title)
    }

    @Test
    fun Syncing_with_the_same_account_again_sends_nothing() = runTest {
        note("Keep me", "body")
        engine.sync()

        val report = SyncEngine(store, server, FakeMemosServer.ADDRESS) { now }.sync()

        assertEquals(0, report.sent)
    }

    @Test
    fun Sending_the_edits_alone_reads_only_the_edited_notes_memo() = runTest {
        val edited = note(body = "v1")
        val other = note(body = "other")
        engine.sync()
        server.put(other.id, "other, edited in memos")
        store.save(store.get(edited.id)!!.copy(body = "v2"), ++now)
        val new = note(body = "new")

        val report = engine.syncEdits()

        assertEquals(listOf(2, 0, null), listOf(report.sent, report.received, report.failure))
        assertEquals(listOf("v2", "new"), listOf(edited, new).map { server.memos.getValue(it.id).state.content })
        assertEquals("other", store.get(other.id)!!.body)
        assertEquals(1, server.listings)
    }

    @Test
    fun Sending_the_edits_alone_keeps_an_edit_made_on_the_server_since_as_a_conflict_copy() = runTest {
        val note = note(body = "v1")
        engine.sync()
        server.put(note.id, "typed in memos")
        store.save(store.get(note.id)!!.copy(body = "typed here"), ++now)

        val report = engine.syncEdits()

        assertEquals(1, report.conflicts)
        assertEquals("typed here", server.memos.getValue(note.id).state.content)
        assertEquals(setOf("typed here", "typed in memos"), store.visible().map { it.body }.toSet())
        assertEquals(setOf("typed here", "typed in memos"), server.memos.values.map { it.state.content }.toSet())
    }

    @Test
    fun Sending_the_edits_alone_creates_an_edited_note_again_that_is_gone_from_the_server() = runTest {
        val note = note(body = "v1")
        engine.sync()
        server.memos.remove(note.id)
        store.save(store.get(note.id)!!.copy(body = "v2"), ++now)

        engine.syncEdits()

        assertEquals("v2", server.memos.getValue(note.id).state.content)
        assertEquals(emptyList<String>(), store.pending().map { it.note.id })
    }

    @Test
    fun Sending_the_edits_alone_deletes_what_was_deleted_here_and_leaves_the_trash_to_a_full_sync() = runTest {
        val deleted = note(body = "gone")
        val expired = note(body = "restored elsewhere, perhaps")
        engine.sync()
        store.deleteForever(deleted.id, ++now)
        store.trash(expired.id, ++now)
        now += Trash.DEFAULT_DAYS.days.inWholeMilliseconds

        engine.syncEdits()

        assertEquals(setOf(expired.id), server.memos.keys)
        assertTrue(store.get(expired.id)!!.inTrash)
    }

    @Test
    fun A_note_first_edited_while_the_edits_are_sent_waits_until_its_memo_was_read() = runTest {
        val first = note(body = "first")
        val second = note(body = "second")
        engine.sync()
        store.save(store.get(first.id)!!.copy(body = "first, edited"), ++now)
        server.put(second.id, "second, edited in memos")
        val typing = object : MemosApi by server {
            override suspend fun find(id: String) = server.find(id).also {
                store.save(store.get(second.id)!!.copy(body = "second, edited here"), ++now)
            }
        }

        SyncEngine(store, typing, FakeMemosServer.ADDRESS) { now }.syncEdits()

        assertEquals(listOf("first, edited", "second, edited in memos"), listOf(first, second).map { server.memos.getValue(it.id).state.content })
        assertEquals(listOf(second.id), store.pending().map { it.note.id })
    }
}
