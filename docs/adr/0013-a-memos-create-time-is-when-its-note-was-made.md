# 13. A memo's create time is when its note was made, and a moved note's place is a hidden line

Supersedes [ADR 0008](0008-a-notes-place-on-the-board-is-its-memos-create-time.md).

## Context

A note's place on the board was its memo's create time, so dragging a note changed the date the memos web app and
the calendar give it, and an import lost the original date of every note dragged. Memos (0.28 to 26.11) has no order
field and no property a client may set freely. A tag line would show on the card and fill the tag list with one tag
per moved note.

## Decision

- A memo's create time is when its note was made. The calendar puts the note on that day.
- A note keeps its `position`, in epoch seconds, starting at the time it was made. Once the note is moved,
  the position goes in the memo's content as a last line, `<!-- capynib position 1760000000 -->`
  (`PositionLine`). A memo without the line is placed by its create time.
- The line is written and read in `HttpMemosApi`. Everything above it sees a memo's text without the line and a
  `MemoState` with a position and a create time, so a move still conflicts with no edit.
- A create time changed on the server is taken, whatever was edited here: nothing in Capynib changes one.

## Consequences

- The memos web app shows the note's real date and lists by it, not in the board's order.
- The web app hides the line on the card and keeps it when the memo is edited. The editor shows it as text up to
  0.31 and hides it in 26.11.
- A device on an earlier version shows the line at the end of the note, and a moved note without its color there or
  out of its trash. Moving a note there changes the memo's create time as before.
- A note moved before this has its place as its date on the server. A device that had it before the move still
  knows the real date, shows it in its calendar, and sends it with the note's next change. Elsewhere it is lost.
- `BoardContent.move` gives new positions to the notes below only when there is no room, so a move rarely adds the
  line to more than the note moved. Two notes made in the same second also get one, to keep their order.
