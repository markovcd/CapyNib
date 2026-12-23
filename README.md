# Capynib

Quick notes for Android in the style of Google Keep: colored cards, checklists you can tick, photos, voice
recordings, pinned notes, tags and an archive. Notes live on the phone and work offline; when a [memos](https://usememos.com)
server is set up, every change syncs to it about a second after you type, and edits made on the
server (or another device) come back.

## Use it

1. Install the debug APK from the latest [gate run](../../actions/workflows/gate.yml) (artifact `capynib-debug-apk`).
2. Write notes. Without a server they stay on the phone. To start one without opening the board,
   add the Capynib pen, checkbox, microphone or camera widget to the home screen, long-press the app icon for **New note**,
   **New checklist** or **New audio note**, add the **New note** tile to Quick Settings, or share text, a link or photos to Capynib
   from another app (a link's page title becomes the note's title; shared photos become a photo note). The microphone at the bottom
   of a note records a voice clip into it, which plays from the note and from its card; the microphone
   widget and **New audio note** open a new note already recording. The image button beside it takes a
   photo or adds an image from the phone; photos sit at the top of the note and its card, and tapping
   one in the note shows it full screen. The camera widget opens the camera, and the photo becomes a new note.
   The bell at the top of a note sets a reminder (later today, tomorrow, next week, or a date and time you pick);
   the phone notifies you then, and the note's card shows when. Reminders stay on the phone.
   They can come a few minutes late unless you allow Capynib **Alarms & reminders** in the phone's app settings.
3. To sync, open **Settings** (gear on the board), enter your memos address (`http://` works only for a
   server on your local network; anything else needs `https://`), and either tap
   **Sign in with browser** or paste a personal access token (memos web UI: Settings, then Access
   Tokens) and tap **Connect**.

Signing in with the browser works when the memos server signs people in through another site, such
as Google. That site sends the browser back to `http://127.0.0.1:47815/capynib` on the phone, so
the address has to be listed as an authorized redirect URI on the server's OAuth client (for Google:
Cloud Console, APIs & Services, Credentials). Settings shows the address under the sign-in button,
and `capynib login` prints it. Capynib then asks memos for an access token of its
own, which expires after 30 days; sign in again when Settings says the token was refused. See [docs/adr/0005-browser-sign-in-comes-back-to-the-phone-over-loopback.md](docs/adr/0005-browser-sign-in-comes-back-to-the-phone-over-loopback.md).

**Check server** in Settings (or `capynib server`) tries every call sync makes against your server
and names any that fail, whatever memos version it runs. Reading touches nothing; the writes go to
one private test memo of its own and a recording attached to it, deleted at the end. The gate runs the same check and the live sync
tests against each memos release in [memos-versions.txt](memos-versions.txt) (0.28 to 26.11), and a
weekly run tries `memos:stable`, the newest release.

Each note is one private memo. The title is the memo's first-line heading and the color is a
`#color/<name>` tag at the end, followed by `#capynib/trash` while the note is in the trash, so notes read naturally in the memos web UI too. See
[docs/adr/0002-a-note-is-one-memo.md](docs/adr/0002-a-note-is-one-memo.md). A note's recordings and
photos are its memo's audio and image attachments ([docs/adr/0009-recordings-and-photos-are-attachments-of-their-notes-memo.md](docs/adr/0009-recordings-and-photos-are-attachments-of-their-notes-memo.md)).

## Build and test

| What | Command |
|---|---|
| Everything, as CI runs it, against every memos release in `memos-versions.txt` (needs Docker) | `./gate.sh` |
| Unit and UI tests, no server | `./gradlew check` |
| Include the live memos tests | `docker run -d -p 5230:5230 --add-host=host.docker.internal:host-gateway neosmemo/memos:stable` then `MEMOS_TEST_URL=http://localhost:5230 MEMOS_TEST_REACH_BACK=host.docker.internal ./gradlew check` |
| Debug APK | `./gradlew :app:assembleDebug` |
| Release APK, unsigned, as F-Droid builds it | `./gradlew :app:assembleRelease` |
| Signed release APK and app bundle into `dist/`, with a throwaway key unless `CAPYNIB_KEYSTORE` names the release key (needs Docker) | `./release.sh` |
| Store screenshots, rendered into `fastlane/` | `./gradlew :app:testDebugUnitTest --tests '*StoreScreenshotsTest' -Pcapynib.screenshots=true` |
| The command line | `./gradlew :cli:installDist` then `cli/build/install/capynib/bin/capynib --help` |

The command line works on the same notes and sync as the app (`list`, `tags`, `add`, `edit`, `check`,
`move`, `delete`, `restore`, `empty-trash`, `sync`, `server`, with `--json`), against a local database file. `capynib login --server URL` signs in with
the browser the same way and prints the new access token, for `CAPYNIB_TOKEN`.

## Design

The icon, colors and type come from the [Capynib identity canvas](https://claude.ai/artifact/RQR8sA3JUE7e8qHsUtp94r); [docs/design-handoff.md](docs/design-handoff.md) says where each token lives. The app uses [Figtree](https://github.com/erikdkennedy/figtree) under the [SIL Open Font License](licenses/Figtree-OFL.txt).

## License

[MIT](LICENSE)
