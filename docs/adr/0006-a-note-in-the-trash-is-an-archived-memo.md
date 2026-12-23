# 6. A note in the trash is an archived memo until its days there are up

## Context

Deleting a note should not lose it at once: it goes to a trash and is deleted for good some days
later (a week unless the user sets otherwise), unless it is restored first. Memos (v0.31) has no
trash; a memo is normal or archived, and deleting one is final.

## Decision

- A note in the trash keeps its row and records when it went there (`trashed_at`). The board shows
  it only on the trash shelf, and the note is read-only until restored.
- Its memo is archived while the note is in the trash. The note's own archived flag is kept
  apart, so restoring puts it back on the board or in the archive, wherever it was.
- A note that has been in the trash for the days set in settings (`Trash.DAYS`, 7 by default)
  is deleted for good: each sync, the board on opening and a change of the setting empty the
  trash of it, and sync then deletes its memo. The setting is per device, in shared preferences.
- A trashed note's memo taken out of the archive elsewhere (the memos web app, another device)
  takes the note out of the trash.

## Consequences

- Until its days are up, the server still holds the note, so a lost phone does not lose it.
- Another device and the memos web app see a trashed note as archived, and lose it when the
  device that trashed it deletes it for good.
- Delete forever, from the trash, asks first and then deletes at once, as delete did before.

## Amendment (2026-12-03)

A trashed note's memo also ends with a `#capynib/trash` tag line, after the color (`MemoCodec`), so every
device and the memos web app can tell the trash from the archive. The tag is under `capynib/` because an archived
memo that ends with it is deleted when its days are up: a `#trash` of the user's own stays text.

- A memo that is archived and tagged arrives in the trash as of the moment this device first sees the tag,
  not of the memo's last change: a note long in the trash elsewhere would otherwise be deleted at once.
  Its own archived flag is not on the server, so restoring it there puts it on the board.
- A memo untagged elsewhere leaves the trash; one archived and never tagged, written before the tag,
  leaves a note already in the trash where it is.
- The memos web app restores a note by taking its memo out of the archive, which leaves the tag. A device
  that knew the memo in the trash takes the tag off it (`withoutLeftoverTrashTag`) with its next sync.
- `#capynib/trash` at the end of a memo that is not archived is otherwise the user's own text and stays. A device
  that never knew the memo in the trash shows a leftover tag as text until one that did takes it off.
- Each device empties the trash on its own days, and the first to delete the memo deletes it everywhere.
  With a server, only a sync empties it, after the pull, so a note restored elsewhere is not deleted by a
  device that had not heard. Without one, the board on opening and a change of the setting still do.
- A device on an earlier version shows the tag as the body's last line.
