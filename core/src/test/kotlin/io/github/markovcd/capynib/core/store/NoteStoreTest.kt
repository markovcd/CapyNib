package io.github.markovcd.capynib.core.store

import io.github.markovcd.capynib.core.note.MemoContent
import io.github.markovcd.capynib.core.note.Note
import io.github.markovcd.capynib.core.note.NoteColor
import io.github.markovcd.capynib.core.note.Photo
import io.github.markovcd.capynib.core.note.Reminder
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.sql.DriverManager
import kotlin.time.Duration.Companion.days

class NoteStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val stores by lazy { TempStores(folder) }

    @Test
    fun A_saved_note_reads_back_after_reopening_the_file() {
        val path = folder.newFile("reopen.db").absolutePath
        val first = TempStores.open(path, { "a" })
        val note = first.create(now = 10)
        first.save(note.copy(title = "Title", body = "- [ ] item", color = NoteColor.Mint, pinned = true), now = 20)

        val reopened = TempStores.open(path, { "b" })

        assertEquals(
            note.copy(title = "Title", body = "- [ ] item", color = NoteColor.Mint, pinned = true, updatedAt = 20),
            reopened.get("a"),
        )
    }

    @Test
    fun Pinned_notes_come_first_then_newest_first() {
        val store = stores.open()
        val old = store.create(now = 1)
        val pinnedOld = store.create(now = 2)
        val new = store.create(now = 3)
        store.save(pinnedOld.copy(pinned = true), now = 4)

        assertEquals(listOf(pinnedOld.id, new.id, old.id), store.visible().map { it.id })
    }

    @Test
    fun A_title_written_with_line_breaks_is_kept_on_one_line() {
        val store = stores.open()
        val note = store.create(now = 1, title = "Milk\nand eggs")
        store.save(note.copy(title = "Bread\r\nand jam"), now = 2)

        assertEquals("Milk and eggs", note.title)
        assertEquals("Bread  and jam", store.get(note.id)!!.title)
    }

    @Test
    fun Saving_an_unchanged_note_is_not_an_edit() {
        val store = stores.open()
        val note = store.create(now = 1)

        assertFalse(store.save(note, now = 2))
        assertEquals(1L, store.stored(note.id)!!.version)
    }

    @Test
    fun Every_edit_leaves_the_note_waiting_to_be_sent() {
        val store = stores.open()
        val note = store.create(now = 1)
        store.markPushed(note.id, 1, io.github.markovcd.capynib.core.memos.MemoState("", false, false, note.position))
        assertEquals(emptyList<StoredNote>(), store.pending())

        store.save(note.copy(body = "x"), now = 2)

        assertEquals(listOf(note.id), store.pending().map { it.note.id })
    }

    @Test
    fun A_deleted_note_disappears_but_stays_for_sync_to_delete() {
        val store = stores.open()
        val note = store.create(now = 1)

        store.deleteForever(note.id, now = 2)

        assertNull(store.get(note.id))
        assertEquals(emptyList<String>(), store.visible().map { it.id })
        assertTrue(store.stored(note.id)!!.deleted)
    }

    @Test
    fun A_trashed_note_is_kept_until_it_has_been_in_the_trash_the_days_asked_for() {
        val store = stores.open()
        val note = store.create(now = 1)
        store.trash(note.id, now = 10)
        val threeDays = 3.days.inWholeMilliseconds

        assertEquals(0, store.emptyTrash(now = 10 + threeDays - 1, days = 3))
        assertEquals(10L, store.get(note.id)!!.trashedAt)

        assertEquals(1, store.emptyTrash(now = 10 + threeDays, days = 3))
        assertNull(store.get(note.id))
        assertTrue(store.stored(note.id)!!.deleted)
    }

    @Test
    fun A_restored_note_comes_back_where_it_was() {
        val store = stores.open()
        val note = store.create(now = 1, body = "x")
        store.save(note.copy(archived = true), now = 2)

        store.trash(note.id, now = 3)
        store.restore(note.id, now = 4)

        val back = store.get(note.id)!!
        assertEquals(listOf(null, true), listOf(back.trashedAt, back.archived))
        assertEquals(0, store.emptyTrash(now = 4 + 1.days.inWholeMilliseconds, days = 1))
    }

    @Test
    fun Trashing_a_note_again_keeps_when_it_first_went_to_the_trash() {
        val store = stores.open()
        val note = store.create(now = 1)

        store.trash(note.id, now = 2)
        store.trash(note.id, now = 3)

        assertEquals(2L, store.get(note.id)!!.trashedAt)
    }

    @Test
    fun A_database_from_before_the_trash_opens_with_its_notes() {
        val path = folder.newFile("v1.db").absolutePath
        DriverManager.getConnection("jdbc:sqlite:$path").use { db ->
            db.createStatement().use { sql ->
                sql.executeUpdate(V1_SCHEMA)
                sql.executeUpdate("INSERT INTO note(id, title, body, color, pinned, archived, created_at, updated_at) VALUES ('old', 'Kept', 'body', 'sand', 0, 0, 5, 6)")
                sql.executeUpdate("PRAGMA user_version = 1")
            }
        }

        val store = TempStores.open(path, { "new" })

        assertEquals(Note("old", "Kept", "body", NoteColor.Sand, pinned = false, archived = false, createdAt = 5, updatedAt = 6, position = 0), store.get("old"))
        store.trash("old", now = 7)
        assertEquals(7L, store.get("old")!!.trashedAt)
    }

    @Test
    fun A_database_from_before_notes_could_be_moved_keeps_them_newest_first() {
        val path = folder.newFile("v2.db").absolutePath
        DriverManager.getConnection("jdbc:sqlite:$path").use { db ->
            db.createStatement().use { sql ->
                sql.executeUpdate(V1_SCHEMA)
                sql.executeUpdate("ALTER TABLE note ADD COLUMN trashed_at INTEGER")
                sql.executeUpdate("INSERT INTO note(id, title, body, color, pinned, archived, created_at, updated_at) VALUES ('older', 'a', '', 'sand', 0, 0, 5000, 5000)")
                sql.executeUpdate(
                    "INSERT INTO note(id, title, body, color, pinned, archived, created_at, updated_at, version, synced_version, on_server, synced_content, synced_pinned, synced_archived) " +
                        "VALUES ('newer', 'b', '', 'sand', 0, 0, 9000, 9000, 1, 1, 1, '# b', 0, 0)",
                )
                sql.executeUpdate("PRAGMA user_version = 2")
            }
        }

        val store = TempStores.open(path, { "new" })

        assertEquals(listOf("newer" to 9L, "older" to 5L), store.visible().map { it.id to it.position })
        assertEquals(9L, store.stored("newer")!!.synced!!.position)
        assertEquals(listOf("older"), store.pending().map { it.note.id })
    }

    @Test
    fun A_database_from_before_accounts_were_recorded_keeps_its_notes_synced_with_the_first_account() {
        val path = folder.newFile("v3.db").absolutePath
        DriverManager.getConnection("jdbc:sqlite:$path").use { db ->
            db.createStatement().use { sql ->
                sql.executeUpdate(V1_SCHEMA)
                sql.executeUpdate("ALTER TABLE note ADD COLUMN trashed_at INTEGER")
                sql.executeUpdate("ALTER TABLE note ADD COLUMN position INTEGER NOT NULL DEFAULT 0")
                sql.executeUpdate("ALTER TABLE note ADD COLUMN synced_position INTEGER")
                sql.executeUpdate(
                    "INSERT INTO note(id, title, body, color, pinned, archived, created_at, updated_at, version, synced_version, on_server, synced_content, synced_pinned, synced_archived, position, synced_position) " +
                        "VALUES ('synced', 'b', '', 'sand', 0, 0, 9000, 9000, 1, 1, 1, '# b', 0, 0, 9, 9)",
                )
                sql.executeUpdate("PRAGMA user_version = 3")
            }
        }
        val store = TempStores.open(path, { "new" })

        store.syncWith("arek@https://memos.test")
        assertEquals(emptyList<String>(), store.pending().map { it.note.id })

        store.syncWith("arek@https://other.test")
        assertEquals(listOf("synced"), store.pending().map { it.note.id })
        assertEquals(false, store.stored("synced")!!.onServer)
    }

    @Test
    fun A_database_from_before_recordings_opens_with_its_notes_and_takes_a_recording() {
        val path = folder.newFile("v4.db").absolutePath
        DriverManager.getConnection("jdbc:sqlite:$path").use { db ->
            db.createStatement().use { sql ->
                sql.executeUpdate(V1_SCHEMA)
                sql.executeUpdate("ALTER TABLE note ADD COLUMN trashed_at INTEGER")
                sql.executeUpdate("ALTER TABLE note ADD COLUMN position INTEGER NOT NULL DEFAULT 0")
                sql.executeUpdate("ALTER TABLE note ADD COLUMN synced_position INTEGER")
                sql.executeUpdate("CREATE TABLE account (id INTEGER NOT NULL PRIMARY KEY CHECK (id = 1), name TEXT NOT NULL)")
                sql.executeUpdate("INSERT INTO note(id, title, body, color, pinned, archived, created_at, updated_at, position) VALUES ('old', 'Kept', '', 'sand', 0, 0, 5, 6, 7)")
                sql.executeUpdate("PRAGMA user_version = 4")
            }
        }
        val store = TempStores.open(path, { "clip" })

        val recording = store.attachments.newRecording("old", durationMillis = 1_500, now = 8)
        store.attachments.addRecording(recording, folder.newFile().apply { writeText("hum") })

        assertEquals("Kept", store.get("old")!!.title)
        assertEquals(listOf("clip" to 1_500L), store.get("old")!!.recordings.map { it.id to it.durationMillis })
        assertEquals("hum", store.attachments.read("clip")!!.decodeToString())
    }

    @Test
    fun A_database_from_before_photos_keeps_its_recordings_and_takes_a_photo() {
        val path = folder.newFile("v5.db").absolutePath
        DriverManager.getConnection("jdbc:sqlite:$path").use { db ->
            db.createStatement().use { sql ->
                sql.executeUpdate(V1_SCHEMA)
                sql.executeUpdate("ALTER TABLE note ADD COLUMN trashed_at INTEGER")
                sql.executeUpdate("ALTER TABLE note ADD COLUMN position INTEGER NOT NULL DEFAULT 0")
                sql.executeUpdate("ALTER TABLE note ADD COLUMN synced_position INTEGER")
                sql.executeUpdate("CREATE TABLE account (id INTEGER NOT NULL PRIMARY KEY CHECK (id = 1), name TEXT NOT NULL)")
                sql.executeUpdate(V5_RECORDING_SCHEMA)
                sql.executeUpdate("CREATE INDEX recording_note ON recording(note_id)")
                sql.executeUpdate("INSERT INTO note(id, title, body, color, pinned, archived, created_at, updated_at, position) VALUES ('old', 'Kept', '', 'sand', 0, 0, 5, 6, 7)")
                sql.executeUpdate("INSERT INTO recording(id, note_id, file_name, type, duration_ms, created_at, downloaded) VALUES ('clip', 'old', 'recording-clip.m4a', 'audio/mp4', 1500, 8, 1)")
                sql.executeUpdate("PRAGMA user_version = 5")
            }
        }
        val store = TempStores.open(path, { "pic" })

        store.attachments.addPhoto(store.attachments.newPhoto("old", Photo.JPEG, now = 9), folder.newFile().apply { writeText("jpeg") })

        val note = store.get("old")!!
        assertEquals(listOf("clip" to 1_500L), note.recordings.map { it.id to it.durationMillis })
        assertEquals(listOf("pic"), note.photos.map { it.id })
    }

    @Test
    fun A_database_from_before_reminders_keeps_its_notes_and_takes_a_reminder() {
        val path = folder.newFile("v6.db").absolutePath
        DriverManager.getConnection("jdbc:sqlite:$path").use { db ->
            db.createStatement().use { sql ->
                sql.executeUpdate(V1_SCHEMA)
                sql.executeUpdate("ALTER TABLE note ADD COLUMN trashed_at INTEGER")
                sql.executeUpdate("ALTER TABLE note ADD COLUMN position INTEGER NOT NULL DEFAULT 0")
                sql.executeUpdate("ALTER TABLE note ADD COLUMN synced_position INTEGER")
                sql.executeUpdate("CREATE TABLE account (id INTEGER NOT NULL PRIMARY KEY CHECK (id = 1), name TEXT NOT NULL)")
                sql.executeUpdate(V5_RECORDING_SCHEMA)
                sql.executeUpdate("ALTER TABLE recording RENAME TO attachment")
                sql.executeUpdate("CREATE INDEX attachment_note ON attachment(note_id)")
                sql.executeUpdate("INSERT INTO note(id, title, body, color, pinned, archived, created_at, updated_at, position) VALUES ('old', 'Kept', '', 'sand', 0, 0, 5, 6, 7)")
                sql.executeUpdate("PRAGMA user_version = 6")
            }
        }
        val store = TempStores.open(path, { "id" })

        store.reminders.set("old", at = 9)

        assertEquals("Kept", store.get("old")!!.title)
        assertEquals(listOf(Reminder("old", 9)), store.reminders.active())
    }

    @Test
    fun A_note_moved_while_its_position_was_its_memos_create_time_still_knows_when_it_was_made() {
        val path = folder.newFile("v7.db").absolutePath
        DriverManager.getConnection("jdbc:sqlite:$path").use { db ->
            db.createStatement().use { sql ->
                sql.executeUpdate(V1_SCHEMA)
                sql.executeUpdate("ALTER TABLE note ADD COLUMN trashed_at INTEGER")
                sql.executeUpdate("ALTER TABLE note ADD COLUMN position INTEGER NOT NULL DEFAULT 0")
                sql.executeUpdate("ALTER TABLE note ADD COLUMN synced_position INTEGER")
                sql.executeUpdate("CREATE TABLE account (id INTEGER NOT NULL PRIMARY KEY CHECK (id = 1), name TEXT NOT NULL)")
                sql.executeUpdate(V5_RECORDING_SCHEMA)
                sql.executeUpdate("ALTER TABLE recording RENAME TO attachment")
                sql.executeUpdate("CREATE INDEX attachment_note ON attachment(note_id)")
                sql.executeUpdate("CREATE TABLE reminder (note_id TEXT NOT NULL PRIMARY KEY, at INTEGER NOT NULL)")
                sql.executeUpdate(
                    "INSERT INTO note(id, title, body, color, pinned, archived, created_at, updated_at, version, synced_version, on_server, synced_content, synced_pinned, synced_archived, position, synced_position) " +
                        "VALUES ('moved', 'Kept', '', 'sand', 0, 0, 5000, 6000, 1, 1, 1, '# Kept\n\n#color/sand', 0, 0, 90, 90)",
                )
                sql.executeUpdate("PRAGMA user_version = 7")
            }
        }
        val store = TempStores.open(path, { "id" })
        val memo = store.stored("moved")!!.synced!!
        assertEquals(listOf(90L, 90L), listOf(memo.position, memo.created))
        assertEquals(emptyList<String>(), store.pending().map { it.note.id })

        store.applyServer("moved", expectedVersion = 1, MemoContent("Kept", "edited in memos", NoteColor.Sand), memo, updatedAt = 7_000, now = 8_000)

        assertEquals(5_000L to 90L, store.get("moved")!!.let { it.createdAt to it.position })
    }

    @Test
    fun Recordings_in_the_folder_that_held_them_alone_move_in_with_the_photos() {
        val legacy = folder.newFolder("recordings").apply { File(this, "clip").writeText("hum") }
        val files = AttachmentFiles(File(folder.root, "attachments"), legacy)

        assertEquals("hum", files.read("clip")!!.decodeToString())
        assertFalse(legacy.exists())
    }

    @Test
    fun A_photo_is_kept_apart_from_the_recordings_of_its_note() {
        val store = stores.open()
        val note = store.create(now = 1, title = "Trip")
        store.attachments.addRecording(store.attachments.newRecording(note.id, durationMillis = 1_000, now = 2), folder.newFile().apply { writeText("hum") })

        val photo = store.attachments.newPhoto(note.id, "image/png", now = 3)
        store.attachments.addPhoto(photo, folder.newFile().apply { writeText("png") })

        val stored = store.get(note.id)!!
        assertEquals(listOf(photo.id), stored.photos.map { it.id })
        assertEquals("photo-${photo.id}.png", stored.photos.single().fileName)
        assertEquals(1, stored.recordings.size)
        assertEquals("png", store.attachments.read(photo.id)!!.decodeToString())
    }

    @Test
    fun Photos_added_in_the_same_millisecond_keep_the_order_they_were_added_in() {
        val ids = ArrayDeque(listOf("note", "z", "a"))
        val store = TempStores.open(folder.newFile("same-time.db").absolutePath, ids::removeFirst)
        val note = store.create(now = 1)

        store.attachments.addPhoto(store.attachments.newPhoto(note.id, Photo.JPEG, now = 2), folder.newFile().apply { writeText("first") })
        store.attachments.addPhoto(store.attachments.newPhoto(note.id, Photo.JPEG, now = 2), folder.newFile().apply { writeText("second") })

        assertEquals(listOf("z", "a"), store.get(note.id)!!.photos.map { it.id })
        assertEquals(listOf("z", "a"), store.visible().single().photos.map { it.id })
    }

    @Test
    fun A_deleted_recording_leaves_the_note_and_its_clip_leaves_the_device() {
        val store = stores.open()
        val note = store.create(now = 1, title = "Idea")
        val recording = store.attachments.newRecording(note.id, durationMillis = 1_000, now = 2)
        store.attachments.addRecording(recording, folder.newFile().apply { writeText("hum") })

        store.attachments.delete(recording.id)

        assertEquals(emptyList<String>(), store.get(note.id)!!.recordings.map { it.id })
        assertEquals(false, store.attachments.file(recording.id).exists())
        assertEquals(listOf(recording.id), store.attachments.toDelete())
    }

    @Test
    fun A_new_note_goes_on_top_even_of_a_note_moved_above_the_present() {
        val store = stores.open()
        val moved = store.create(now = 1_000)
        store.move(mapOf(moved.id to 5_000L))

        val new = store.create(now = 2_000)

        assertEquals(listOf(new.id, moved.id), store.visible().map { it.id })
    }

    @Test
    fun A_moved_note_waits_to_be_sent_and_a_note_left_in_place_does_not() {
        val store = stores.open()
        val moved = store.create(now = 1_000)
        val still = store.create(now = 2_000)
        listOf(moved, still).forEach { store.markPushed(it.id, 1, io.github.markovcd.capynib.core.memos.MemoState("", false, false, it.position)) }

        store.move(mapOf(moved.id to 9L, still.id to still.position))

        assertEquals(listOf(moved.id), store.pending().map { it.note.id })
        assertEquals(1_000L, store.get(moved.id)!!.updatedAt)
    }

    @Test
    fun Saving_several_notes_at_once_changes_only_those_that_differ() {
        val store = stores.open()
        val pinned = store.create(now = 1)
        val plain = store.create(now = 2)
        store.save(pinned.copy(pinned = true), now = 3)

        val changed = store.saveAll(listOf(pinned.id, plain.id, "gone"), now = 4) { it.copy(pinned = true) }

        assertEquals(1, changed)
        assertEquals(listOf(true, true), listOf(pinned.id, plain.id).map { store.get(it)!!.pinned })
    }

    @Test
    fun Watching_the_notes_sees_each_change() = runTest {
        val store = stores.open()
        val note = store.create(now = 1)
        store.save(note.copy(title = "seen"), now = 2)

        assertEquals("seen", store.observeVisible().first().single().title)
        assertEquals("seen", store.observe(note.id).first()?.title)
    }

    @Test
    fun An_unknown_color_from_a_newer_version_reads_as_default() {
        assertEquals(NoteColor.Default, NoteColor.fromKey("ultraviolet"))
    }

    private companion object {
        /** The note table as the first released schema (`databases/1.db`) made it. */
        const val V1_SCHEMA = """
            CREATE TABLE note (
                id TEXT NOT NULL PRIMARY KEY,
                title TEXT NOT NULL,
                body TEXT NOT NULL,
                color TEXT NOT NULL,
                pinned INTEGER NOT NULL,
                archived INTEGER NOT NULL,
                deleted INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL,
                version INTEGER NOT NULL DEFAULT 1,
                synced_version INTEGER NOT NULL DEFAULT 0,
                on_server INTEGER NOT NULL DEFAULT 0,
                synced_content TEXT,
                synced_pinned INTEGER,
                synced_archived INTEGER
            )
        """

        /** The recording table as schema 5 (`databases/5.db`) made it. */
        const val V5_RECORDING_SCHEMA = """
            CREATE TABLE recording (
                id TEXT NOT NULL PRIMARY KEY,
                note_id TEXT NOT NULL,
                file_name TEXT NOT NULL,
                type TEXT NOT NULL,
                duration_ms INTEGER,
                created_at INTEGER NOT NULL,
                downloaded INTEGER NOT NULL,
                on_server INTEGER NOT NULL DEFAULT 0,
                deleted INTEGER NOT NULL DEFAULT 0
            )
        """
    }
}
