package io.github.markovcd.capynib.core.memos

import org.junit.Assert.assertEquals
import org.junit.Test

class PositionLineTest {
    private fun read(content: String) = PositionLine.read(content, pinned = false, archived = false, created = 100)

    @Test
    fun A_note_that_was_never_moved_has_no_line() {
        assertEquals("milk", PositionLine.write(MemoState("milk", false, false, position = 100, created = 100)))
        assertEquals(MemoState("milk", false, false, position = 100, created = 100), read("milk"))
    }

    @Test
    fun A_moved_note_ends_with_its_position_in_an_HTML_comment() {
        assertEquals("milk\n\n<!-- capynib position 250 -->", PositionLine.write(MemoState("milk", false, false, position = 250, created = 100)))
    }

    @Test
    fun Every_state_reads_back_as_it_was_written() {
        val line = "<!-- capynib position 7 -->"
        val contents = listOf("", "milk", "\n\n", "milk\n\n#color/sand\n\n#capynib/trash", line, "milk\n\n$line", "$line\n\n$line", "$line tail", "<!-- mine -->")
        val states = contents.flatMap { content -> listOf(100L, 250L, -5L, 253_402_300_800L).map { MemoState(content, false, false, it, created = 100) } }

        assertEquals(states, states.map { read(PositionLine.write(it)) })
    }

    @Test
    fun Text_typed_after_the_line_in_memos_joins_the_note_and_the_position_holds() {
        val line = "<!-- capynib position 250 -->"

        val read = listOf("milk\n\n$line\neggs", "milk\n\n$line\n\neggs", "milk\n\n${line}eggs", "milk $line").map(::read)

        assertEquals(listOf("milk\neggs", "milk\n\neggs", "milk\n\neggs", "milk "), read.map { it.content })
        assertEquals(setOf(250L), read.map { it.position }.toSet())
    }

    @Test
    fun A_line_with_no_position_a_note_can_have_is_text() {
        val contents = listOf("<!-- capynib position -->", "<!-- capynib position 1e9 -->", "<!-- capynib position 99999999999999999999 -->")

        assertEquals(contents.map { MemoState(it, false, false, position = 100, created = 100) }, contents.map(::read))
    }
}
