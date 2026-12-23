package io.github.markovcd.capynib.core.memos

import io.github.markovcd.capynib.core.board.BoardContent
import io.github.markovcd.capynib.core.note.MemoCodec
import io.github.markovcd.capynib.core.note.MemoContent
import io.github.markovcd.capynib.core.note.NoteColor
import io.github.markovcd.capynib.core.note.NoteTags
import io.github.markovcd.capynib.core.store.TempStores
import io.github.markovcd.capynib.core.sync.SyncEngine
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Sync against a real memos server. */
class MemosServerTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val stores by lazy { TempStores(folder) }
    private var now = 1_000L

    @Test
    fun Notes_written_on_one_device_arrive_on_another_through_memos() = runTest {
        val live = LiveMemos.connect()
        val phone = stores.open("phone-")
        val tablet = stores.open("tablet-")
        val note = phone.create(++now, "Groceries", "- [ ] milk\n- [x] eggs", NoteColor.Sage)
        phone.save(note.copy(pinned = true), ++now)

        assertEquals(null, SyncEngine(phone, live.api(), live.server) { now }.sync().failure)
        assertEquals(null, SyncEngine(tablet, live.api(), live.server) { now }.sync().failure)

        val arrived = tablet.get(note.id)!!
        assertEquals(listOf("Groceries", "- [ ] milk\n- [x] eggs", NoteColor.Sage, true), listOf(arrived.title, arrived.body, arrived.color, arrived.pinned))
    }

    @Test
    fun A_recording_made_on_one_device_plays_on_another_through_memos_and_its_delete_follows() = runTest {
        val live = LiveMemos.connect()
        val phone = stores.open("phone-")
        val tablet = stores.open("tablet-")
        val note = phone.create(++now, "Voice")
        val recording = phone.attachments.newRecording(note.id, durationMillis = 1_000, now = ++now)
        phone.attachments.addRecording(recording, folder.newFile().apply { writeBytes(byteArrayOf(0, 1, 2, -1)) })

        assertEquals(null, SyncEngine(phone, live.api(), live.server) { now }.sync().failure)
        assertEquals(null, SyncEngine(tablet, live.api(), live.server) { now }.sync().failure)

        assertEquals(listOf(recording.id), tablet.get(note.id)!!.recordings.map { it.id })
        assertEquals(listOf<Byte>(0, 1, 2, -1), tablet.attachments.read(recording.id)!!.toList())

        tablet.attachments.delete(recording.id)
        assertEquals(null, SyncEngine(tablet, live.api(), live.server) { now }.sync().failure)
        assertEquals(null, SyncEngine(phone, live.api(), live.server) { now }.sync().failure)
        assertEquals(emptyList<String>(), phone.get(note.id)!!.recordings.map { it.id })
    }

    @Test
    fun Edits_archives_trash_and_deletes_reach_the_server() = runTest {
        val live = LiveMemos.connect()
        val api = live.api()
        val store = stores.open("e-")
        val engine = SyncEngine(store, api, live.server) { now }
        val kept = store.create(++now, "", "first draft")
        val trashed = store.create(++now, "", "trash me")
        val gone = store.create(++now, "", "delete me")
        engine.sync()

        store.save(store.get(kept.id)!!.copy(body = "second draft", archived = true), ++now)
        store.trash(trashed.id, ++now)
        store.deleteForever(gone.id, ++now)
        assertEquals(null, engine.sync().failure)

        val memos = (api.listAll() as ApiResult.Ok).value
        assertEquals(
            setOf(MemoState("second draft", pinned = false, archived = true, kept.position, kept.createdAt / 1000), MemoState("trash me\n\n#capynib/trash", pinned = false, archived = true, trashed.position, trashed.createdAt / 1000)),
            memos.map { it.state }.toSet(),
        )
    }

    @Test
    fun A_note_trashed_on_one_device_is_in_the_trash_on_another_through_memos() = runTest {
        val live = LiveMemos.connect()
        val phone = stores.open("phone-")
        val tablet = stores.open("tablet-")
        val note = phone.create(++now, "Old", "list", NoteColor.Sand)
        phone.trash(note.id, ++now)

        assertEquals(null, SyncEngine(phone, live.api(), live.server) { now }.sync().failure)
        assertEquals(null, SyncEngine(tablet, live.api(), live.server) { now }.sync().failure)

        val arrived = tablet.get(note.id)!!
        assertEquals(listOf("Old", "list", NoteColor.Sand, true), listOf(arrived.title, arrived.body, arrived.color, arrived.inTrash))
    }

    @Test
    fun A_trashed_note_taken_out_of_the_archive_in_memos_is_back_in_use_and_untagged_there() = runTest {
        val live = LiveMemos.connect()
        val api = live.api()
        val phone = stores.open("phone-")
        val note = phone.create(++now, "", "wanted", NoteColor.Sand)
        phone.trash(note.id, ++now)
        SyncEngine(phone, api, live.server) { now }.sync()

        val trashed = (api.listAll() as ApiResult.Ok).value.single()
        api.update(note.id, trashed.state.copy(archived = false))
        assertEquals(null, SyncEngine(phone, api, live.server) { now }.sync().failure)

        val restored = (api.listAll() as ApiResult.Ok).value.single().state
        assertEquals(listOf("wanted\n\n#color/sand", false), listOf(restored.content, restored.archived))
        assertEquals(false, phone.get(note.id)!!.inTrash)
    }

    @Test
    fun A_moved_note_keeps_its_date_and_its_place_reaches_another_device() = runTest {
        val live = LiveMemos.connect()
        val phone = stores.open("phone-")
        val tablet = stores.open("tablet-")
        val made = 1_760_000_000_000
        val bottom = phone.create(made, "Bottom", "text", NoteColor.Sand)
        phone.create(made + 86_400_000, "Top", "", NoteColor.Default)
        phone.move(BoardContent.of(phone.visible()).move(bottom.id, 0))
        phone.trash(phone.create(made + 90_000_000, "Bin", "", NoteColor.Default).id, now)
        phone.move(mapOf(phone.visible().single { it.title == "Bin" }.id to 1_750_000_000))

        val reports = listOf(phone, tablet).map { SyncEngine(it, live.api(), live.server) { now }.sync() }

        assertEquals(listOf(null, null), reports.map { it.failure })
        assertEquals(phone.visible().map { Triple(it.title, it.position, it.inTrash) }, tablet.visible().map { Triple(it.title, it.position, it.inTrash) })
        assertEquals(phone.visible().map { it.createdAt }, tablet.visible().map { it.createdAt })
        assertEquals(phone.visible().map { it.color to it.body }, tablet.visible().map { it.color to it.body })
        val memo = live.admin("memos?pageSize=1000", Request.Builder().get())["memos"]!!.jsonArray.map { it.jsonObject }.single { "Bottom" in it["content"]!!.jsonPrimitive.content }
        assertEquals("2025-10-09T08:53:20Z", memo["createTime"]!!.jsonPrimitive.content)
        assertEquals(false, "capynib" in memo["snippet"]!!.jsonPrimitive.content)
    }

    @Test
    fun An_edit_sent_alone_keeps_the_notes_recording_on_every_device() = runTest {
        val live = LiveMemos.connect()
        val phone = stores.open("phone-")
        val tablet = stores.open("tablet-")
        val note = phone.create(++now, "Voice", "v1")
        val recording = phone.attachments.newRecording(note.id, durationMillis = 1_000, now = ++now)
        phone.attachments.addRecording(recording, folder.newFile().apply { writeBytes(byteArrayOf(0, 1, 2, -1)) })
        assertEquals(null, SyncEngine(phone, live.api(), live.server) { now }.sync().failure)
        assertEquals(null, SyncEngine(tablet, live.api(), live.server) { now }.sync().failure)

        for ((device, typed) in listOf(phone to "typed on the phone", tablet to "typed on the tablet")) {
            device.save(device.get(note.id)!!.copy(body = typed), ++now)

            assertEquals(null, SyncEngine(device, live.api(), live.server) { now }.syncEdits().failure)

            assertEquals(listOf(recording.id), device.get(note.id)!!.recordings.map { it.id })
            assertEquals(listOf<Byte>(0, 1, 2, -1), device.attachments.read(recording.id)!!.toList())
        }
    }

    @Test
    fun An_edit_sent_alone_keeps_what_was_typed_in_memos_since() = runTest {
        val live = LiveMemos.connect()
        val api = live.api()
        val phone = stores.open("phone-")
        val note = phone.create(++now, "", "v1", NoteColor.Default)
        val engine = SyncEngine(phone, api, live.server) { now }
        engine.sync()
        val memo = (api.find(note.id) as ApiResult.Ok).value
        api.update(note.id, memo.state.copy(content = "typed in memos"))
        phone.save(phone.get(note.id)!!.copy(body = "typed here"), ++now)

        val report = engine.syncEdits()

        assertEquals(listOf(null, 1), listOf(report.failure, report.conflicts))
        assertEquals(setOf("typed here", "typed in memos"), (api.listAll() as ApiResult.Ok).value.map { it.state.content }.toSet())
        assertEquals(ApiResult.NotFound, api.find("no-such-memo"))
    }

    @Test
    fun A_note_moved_on_one_device_is_in_the_same_place_on_another_through_memos() = runTest {
        val live = LiveMemos.connect()
        val phone = stores.open("phone-")
        val tablet = stores.open("tablet-")
        val bottom = phone.create(++now, "", "bottom")
        phone.create(++now, "", "middle")
        phone.create(++now, "", "top")
        SyncEngine(phone, live.api(), live.server) { now }.sync()

        phone.move(BoardContent.of(phone.visible()).move(bottom.id, 0))
        assertEquals(null, SyncEngine(phone, live.api(), live.server) { now }.sync().failure)
        assertEquals(null, SyncEngine(tablet, live.api(), live.server) { now }.sync().failure)

        assertEquals(listOf("bottom", "top", "middle"), tablet.visible().map { it.body })
    }

    @Test
    fun The_server_keeps_note_content_byte_for_byte() = runTest {
        val api = LiveMemos.connect().api()
        val content = "# Title\n\n  indented\n- [ ] \n\ttab\n\n#color/fog"

        api.create("bytes-1", MemoState(content, pinned = false, archived = false, position = 1_000_000))

        assertEquals(content, (api.listAll() as ApiResult.Ok).value.single().state.content)
    }

    @Test
    fun A_note_longer_than_memos_accepts_is_refused_and_the_others_still_arrive() = runTest {
        val live = LiveMemos.connect()
        val phone = stores.open("phone-")
        val tablet = stores.open("tablet-")
        val long = phone.create(++now, "", "x".repeat(MEMOS_CONTENT_LIMIT + 1), NoteColor.Default)
        val short = phone.create(++now, "", "fits", NoteColor.Default)

        val report = SyncEngine(phone, live.api(), live.server) { now }.sync()
        SyncEngine(tablet, live.api(), live.server) { now }.sync()

        assertTrue(report.failure.toString(), (report.failure as? SyncFailure.Server)?.refused == true)
        assertEquals(listOf(long.id), phone.pending().map { it.note.id })
        assertEquals(listOf(short.id), tablet.visible().map { it.id })
    }

    @Test
    fun A_notes_tags_are_the_ones_memos_lists_for_its_memo() = runTest {
        val live = LiveMemos.connect()
        val version = (live.api().serverVersion() as ApiResult.Ok).value.orEmpty()
        val (major, minor) = version.split('.').take(2).map { it.toIntOrNull() ?: 0 } + listOf(0, 0)
        assumeTrue(
            "skip on memos $version: TagLexer ports the lexer of 0.31, and older releases end a tag at an apostrophe (ADR 0007)",
            major > 0 || minor >= 31,
        )
        val store = stores.open("tags-")
        val notes = listOf(
            store.create(1_000L * ++now, "Lisbon #travel", "- [ ] socks #packing\n- [x] passport #packing/documents", NoteColor.Sand),
            store.create(1_000L * ++now, "", "see https://example.com/page#section and `#code` but #real-tag."),
            store.create(1_000L * ++now, "Shopping", "milk, #café, #C++ and #O'Brien's #测试", NoteColor.Mint),
            store.create(1_000L * ++now, "", "[link #text](https://example.com#frag) #after\n\n```\n#fenced\n```"),
        )
        assertEquals(null, SyncEngine(store, live.api(), live.server) { now }.sync().failure)

        val listed = live.admin("memos?pageSize=1000", Request.Builder().get())["memos"]!!.jsonArray.map { it.jsonObject }
        val serverTags = listed.associate { memo ->
            memo["content"]!!.jsonPrimitive.content to memo["tags"]?.jsonArray.orEmpty().map { it.jsonPrimitive.content }
        }
        for (note in notes) {
            val content = MemoCodec.encode(MemoContent(note.title, note.body, note.color), archived = false)
            val expected = serverTags.getValue(content).filterNot { it == "color" || it.startsWith("color/") }
            assertEquals(content, expected, NoteTags.of(note).flatMap(NoteTags::withParents).distinct())
        }
    }

    @Test
    fun Every_call_sync_makes_works_and_the_check_leaves_the_users_memos_as_they_were() = runTest {
        val api = LiveMemos.connect().api()
        val mine = MemoState("mine", pinned = false, archived = false, position = 1_760_000_000)
        api.create("kept-1", mine)

        val report = (ServerCheck(api).run() as ApiResult.Ok).value

        assertEquals(report.failed.toString(), true, report.works)
        assertEquals(null, report.leftover)
        assertEquals(listOf(mine), (api.listAll() as ApiResult.Ok).value.map { it.state })
    }

    @Test
    fun A_wrong_token_is_reported_as_unauthorized() = runTest {
        val live = LiveMemos.connect()

        val result = HttpMemosApi(live.server, "memos_pat_wrong").listAll()

        assertTrue(result.toString(), (result as ApiResult.Failed).failure is SyncFailure.Unauthorized)
    }

    private companion object {
        /** The most characters memos accepts in a memo's content by default. */
        const val MEMOS_CONTENT_LIMIT = 8192
    }
}
