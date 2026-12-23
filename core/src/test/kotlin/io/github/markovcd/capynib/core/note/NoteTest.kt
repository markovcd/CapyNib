package io.github.markovcd.capynib.core.note

import org.junit.Assert.assertEquals
import org.junit.Test

class NoteTest {
    private fun heading(title: String, body: String) =
        Note("n", title, body, NoteColor.Default, pinned = false, archived = false, createdAt = 0, updatedAt = 0, position = 0).heading

    @Test
    fun A_note_is_called_by_its_title_or_else_its_first_written_line_without_a_checkbox() {
        assertEquals(
            listOf("Shopping", "eggs", "intro", ""),
            listOf(
                heading("Shopping", "milk"),
                heading(" ", "\n- [ ] eggs\nmilk"),
                heading("", "  \nintro"),
                heading("", "- [ ] "),
            ),
        )
    }
}
