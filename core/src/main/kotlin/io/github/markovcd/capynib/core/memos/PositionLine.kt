package io.github.markovcd.capynib.core.memos

/**
 * Keeps a moved note's position in its memo, which has no field for one, as a last line that memos stores and does
 * not show (ADR 0013):
 *
 * ```
 * <!-- capynib position 1760000000 -->
 * ```
 *
 * A memo without the line is placed by its create time. Text that already holds such a line gets another after it,
 * so `read(write(x)) == x` for every state.
 */
internal object PositionLine {
    /** Twelve digits hold any date memos can, and leave room above it for notes put on top. */
    private val pattern = Regex("""(\n\n)?<!-- capynib position (-?\d{1,12}) -->""")

    /** The content of the memo [state] is written as. */
    fun write(state: MemoState): String =
        if (state.position == state.created && !pattern.containsMatchIn(state.content)) {
            state.content
        } else {
            "${state.content}\n\n<!-- capynib position ${state.position} -->"
        }

    /** The state of a memo holding [content]. The line may have text after it, typed at the end in the memos web app. */
    fun read(content: String, pinned: Boolean, archived: Boolean, created: Long): MemoState {
        val line = pattern.findAll(content).lastOrNull() ?: return MemoState(content, pinned, archived, created, created)
        val (gap, position) = line.destructured
        val before = content.substring(0, line.range.first)
        val after = content.substring(line.range.last + 1)
        val text = if (after.isEmpty() || after.startsWith('\n')) before + after else before + gap + after
        return MemoState(text, pinned, archived, position.toLong(), created)
    }
}
