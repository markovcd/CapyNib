package io.github.markovcd.capynib.core.note

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.random.Random

class MemoCodecTest {
    private fun roundTrip(content: MemoContent, archived: Boolean) = MemoCodec.decode(MemoCodec.encode(content, archived), archived)

    /** Every way [content] can be stored: a note in the trash is always archived. */
    private fun misread(content: MemoContent): List<String> = listOf(false, true).filter { it || !content.trashed }
        .mapNotNull { archived -> roundTrip(content, archived).takeIf { it != content }?.let { "$content, archived $archived -> $it" } }

    @Test
    fun A_titled_colored_note_is_written_as_a_heading_body_and_color_tag() {
        val written = MemoCodec.encode(MemoContent("Shopping", "- [ ] milk\n- [x] eggs", NoteColor.Sand), archived = false)

        assertEquals("# Shopping\n\n- [ ] milk\n- [x] eggs\n\n#color/sand", written)
    }

    @Test
    fun A_plain_note_is_written_as_its_body_alone() {
        assertEquals("call mum", MemoCodec.encode(MemoContent("", "call mum", NoteColor.Default), archived = false))
    }

    @Test
    fun A_memo_written_in_the_memos_web_ui_reads_as_an_untitled_default_note() {
        assertEquals(
            MemoContent("", "Some thought\n#tag in the middle", NoteColor.Default),
            MemoCodec.decode("Some thought\n#tag in the middle", archived = false),
        )
    }

    @Test
    fun A_color_tag_with_no_blank_line_before_it_still_reads_as_the_color() {
        assertEquals(MemoContent("", "text", NoteColor.Mint), MemoCodec.decode("text\n#color/mint", archived = false))
    }

    @Test
    fun An_unknown_color_tag_stays_in_the_body() {
        assertEquals(MemoContent("", "text\n\n#color/neon", NoteColor.Default), MemoCodec.decode("text\n\n#color/neon", archived = false))
    }

    @Test
    fun A_note_in_the_trash_ends_with_the_trash_tag() {
        assertEquals("# T\n\nbody\n\n#color/sand\n\n#capynib/trash", MemoCodec.encode(MemoContent("T", "body", NoteColor.Sand, trashed = true), archived = true))
    }

    @Test
    fun A_trash_tag_is_text_on_a_memo_that_is_not_archived() {
        val note = MemoContent("", "take out the\n#capynib/trash", NoteColor.Default)

        assertEquals(note, MemoCodec.decode("take out the\n#capynib/trash", archived = false))
        assertEquals("take out the\n#capynib/trash", MemoCodec.encode(note, archived = false))
        assertEquals("take out the\n\\#capynib/trash", MemoCodec.encode(note, archived = true))
    }

    @Test
    fun A_trash_tag_of_the_users_own_is_text_on_an_archived_memo() {
        val note = MemoContent("", "old receipts\n#trash", NoteColor.Default)

        assertEquals(note, MemoCodec.decode("old receipts\n#trash", archived = true))
        assertEquals("old receipts\n#trash", MemoCodec.encode(note, archived = true))
    }

    @Test
    fun Every_note_reads_back_as_the_same_note() {
        val cases = listOf(
            MemoContent("", "", NoteColor.Default),
            MemoContent("T", "", NoteColor.Default),
            MemoContent("", "", NoteColor.Coral),
            MemoContent("T", "", NoteColor.Coral),
            MemoContent("", "# not a title", NoteColor.Default),
            MemoContent("", "#color/sand", NoteColor.Default),
            MemoContent("", "#color/sand", NoteColor.Fog),
            MemoContent("", "\\escaped", NoteColor.Default),
            MemoContent("", "\\a\nmiddle\n\\b", NoteColor.Default),
            MemoContent("", "# first\n#color/mint", NoteColor.Default),
            MemoContent("Title", "# heading line in body", NoteColor.Default),
            MemoContent("", "\n", NoteColor.Default),
            MemoContent("", "\nlead and trail\n", NoteColor.Blossom),
            MemoContent("T", "\n\nx", NoteColor.Default),
            MemoContent("# hash title", "body", NoteColor.Default),
            MemoContent("", "#capynib/trash", NoteColor.Default),
            MemoContent("", "#capynib/trash", NoteColor.Sand),
            MemoContent("", "#capynib/trash", NoteColor.Default, trashed = true),
            MemoContent("", "#color/sand", NoteColor.Default, trashed = true),
            MemoContent("T", "", NoteColor.Default, trashed = true),
            MemoContent("", "", NoteColor.Default, trashed = true),
            MemoContent("T", "body", NoteColor.Coral, trashed = true),
        )
        val failures = cases.flatMap(::misread)
        assertEquals("first failures: ${failures.take(3)}", 0, failures.size)
    }

    @Test
    fun Random_notes_read_back_as_the_same_notes() {
        val random = Random(42)
        val pieces = listOf("", " ", "#", "# ", "\\", "#color/", "#color/sand", "#color/default", "#capynib/trash", "#trash", "- [ ] ", "- [x] ", "a", "\n")
        fun text(maxPieces: Int) = (0 until random.nextInt(maxPieces)).joinToString("") { pieces.random(random) }
        val failures = (1..5000).flatMap {
            misread(MemoContent(
                title = text(4).replace("\n", ""),
                body = text(12),
                color = NoteColor.entries.random(random),
                trashed = random.nextBoolean(),
            ))
        }
        assertEquals("first failures: ${failures.take(3)}", 0, failures.size)
    }
}
