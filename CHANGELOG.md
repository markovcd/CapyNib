# Changelog

## Unreleased

## 0.3.0 - 2026-12-24

### Features

- A pure black dark theme for OLED screens, in Settings.
- Reminders: the bell in a note sets a time for the phone to remind you, shown on the note's card.
- Pull the board down to sync now.

### Fixes

- A note in the trash is in the trash on every device and tagged `#capynib/trash` in the memos web app.
- A memos server on your local network can be reached over plain `http://`; anywhere else still needs `https://`.
- The other notes still sync when one is longer than the memos server accepts, and the other recordings and photos when one is larger.
- Fast typing in a note no longer scrambles letters.
- Typing uses less data: it sends the edited note instead of also downloading every note at each pause.
- Dragging a note no longer changes its date in the calendar and the memos web app. Update every device: an older version shows a moved note's place as text at its end.

## 0.2.0 - 2026-11-09

### Features

- The home screen widgets are one tile each: a pen for a new note and a checkbox for a new checklist, on a see-through circle.
- The note editor keeps its colors folded behind a palette button, as Keep does.
- Drag a checklist item by its handle to reorder the list.
- Voice recordings: record a clip into a note and play it from the note or its card, or start an audio note from a home screen widget or the app icon.
- Photos in notes, taken with the camera or chosen from the phone, and a camera widget for a new photo note.
- The new note button is a pencil with no label, a size up from the new checklist button.
- A calendar on the board: each day marks the notes made on it, and tapping a day lists them.
- Share photos to Capynib from another app to make a photo note.
- The sync status is shown in Settings, not as a second Settings button on the board.
- Sync and sign-in work with memos 26.10 and later.

### Fixes

- Ticking a checklist item is about twice as quick and leaves the cursor in the item being typed.

## 0.1.1 - 2026-10-13

### Features

- A smaller, faster app: the release build is optimized with R8.

## 0.1.0 - 2026-10-13

### Features

- Keep-style notes: colored cards, titles, pinning, archive and search.
- A trash that keeps deleted notes for a week, or as many days as you set.
- Checklists with items you can tick.
- Tags: write `#tag` in a note to see it on the card and narrow the board to it.
- Long press to pick several notes and pin, color, archive or delete them together.
- Drag a note to move it; its place syncs, and the memos web app lists notes in the same order.
- Swipe a note left to archive it, right to pin it, with Undo for archive and delete.
- In the archive, swipe right to unarchive and left to delete; in the trash, swipe right to restore and left to delete forever, which asks first.
- In the trash, long press to restore or delete forever several notes at once.
- Quick capture: a home screen widget, launcher shortcuts, a Quick Settings tile and Share to Capynib each open a new note ready to type.
- Sync with a memos server as you type, working offline until the server is back.
- `capynib` command line for the same notes and sync.
- Sign in with the browser, such as with Google, on memos servers that offer it.
- Check server tries every call sync makes against your memos server and names any that fail.
- Its own icon, a calm teal-grey look, a readable note palette and the Figtree typeface.
