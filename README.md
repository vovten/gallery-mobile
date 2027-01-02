# Gallery Mobile — Android client for a home photo gallery

A phone client for a self-hosted photo gallery (Python backend, ~23 000 photos).
Grid of previews, a full-screen viewer with swipe and pinch-to-zoom, search (voice
included), filters by year, month and folder, albums, sharing links and an admin section.

Kotlin + Jetpack Compose (Material 3). `minSdk 21`, `targetSdk 34`, no Google services.
Application id: `ru.vovten.gallery`, package `ru.vovten.gallery.*`.

> **Heads-up on the application id.** Up to 1.51.3 the app was published as
> `ru.volk.gallerymobile`. The new id means Android treats it as a **different app**:
> it installs alongside the old one, with an empty history — the server address and the
> login have to be entered again, and the old build is uninstalled by hand.

## What it does

- **Search in the header** — debounced input, a clear button, a 🎤 button (the system
  recogniser, `ru-RU`), Enter searches immediately. One query for everything: the server
  decides whether it is a person or the meaning of a frame (`/api/search`).
- **“Understood as” line** — the query is split into a person, a date, a place and a
  description: `Person: mum · «barbecue» · 54`. The cross resets the search entirely.
- **Years and months** — a horizontal strip with counters (`/api/timeline`). Pick a year
  and the month strip slides in; empty months are dimmed. A second tap on the year clears
  the filter. Search works **inside** the chosen date instead of resetting it.
- **Folders** — a `📁 name · N` strip with its own panel (two columns, tree navigation,
  search by name at any depth, `dir=` filter). Hidden by default, shown by the toolbar
  button, like `body.folders-collapsed` in the web client.
- **Grid** — `LazyVerticalGrid` with `GridCells.Adaptive`, infinite scroll in pages of
  120, face-count and relevance badges, a status line, pull-to-refresh.
- **Viewer** — full screen, swipe left/right (`HorizontalPager`), pinch zoom 1–5x with
  panning, double tap to zoom, tap hides the panels. Metadata on top: title, album, folder,
  shooting place (a tap searches that city), date (a tap jumps the feed to that month),
  similarity score in a semantic search. Admin-only extras: edit the date, hide the file
  from everyone, delete it (with confirmation, the file goes to the server trash first).
- **Notes on a file** — a shared family comment thread, one card per photo, with a counter
  on the button.
- **Video** — the server returns clips next to photos (`kind = video`, `duration` in
  seconds). In the grid they get a triangle in the centre and the duration in a corner; in
  the viewer ExoPlayer (media3) plays them: tap — play/pause, double tap on a half —
  ±10 s, swipe — the neighbouring file, long tap — the caption, a progress bar with a
  slider at the bottom. The player is created only for the active page, neighbours fetch
  the poster only. Codecs are the system ones: HEVC/4K plays if the phone supports it,
  otherwise “this phone cannot play this file” and a button to ask the server to transcode.
- **Albums** — a shelf in its own 🖼 panel with a counter per album, creating an album from
  the selection, adding to and removing from an album, album settings (name, “visible to
  everyone”, guest links), deletion. Similar titles are folded into folders:
  “New Year · 2009” + “New Year · 2012” → folder “New Year”; a folder with a single album
  is not drawn.
- **Selection mode** — a long press on a tile, then circles on every tile, a counter and
  “All” on top, an action panel at the bottom: to album, hide/show, delete. Available to
  everyone for albums; hiding and deletion follow the rights.
- **Upload from the phone** — a WorkManager job (`PhoneUploadWorker`) with a notification
  progress, quota and “only on Wi-Fi” settings, resumable chunked uploads.
- **Duplicates** — the admin sees groups of identical files with the total size and can
  remove the extra copies.
- **Admin section** — accounts (create, password, login, flags, deletion, “close all
  sessions”), folder rights as a tree with ticks and exclusions, people and family roles,
  junk labels, duplicates, global settings (scan, trash, quotas).
- **Password gate** — after signing in with a temporary password the server allows nothing
  but changing it, so the whole app is covered by a “Set a new password” screen.
- **Crash log** — an uncaught exception is written locally and can be sent to the server
  with one tap; the app version goes into the server journal with every request.
- **Settings** — server address, login, password, language (ru/en), upload options,
  appearance, “Saving…” indicator behaviour.

## Data model, briefly

Retrofit + OkHttp. Sign-in is `POST api/login` → token, then `Authorization: Bearer
<token>`; images (`/img/...`) are authorised with `?token=`. The client re-resolves the
server name if the home DNS is silent (three attempts, remembering the last good address)
and raises a shared “Saving…” indicator for every write request.

## Build

Requires JDK 17 and the Android SDK (build-tools 34).

```bash
./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest      # unit + integration tests
```

The integration tests start a real HTTP server on `127.0.0.1` over bare
`java.net.ServerSocket` and drive the real Retrofit/OkHttp stack, so field names, query
parameters and headers are checked as they actually go over the wire. No Robolectric:
all unit tests are plain JUnit.

Coverage gate: `logic` package only (`jacoco`), currently 100 %.

## CI

GitHub Actions (`.github/workflows/ci.yml`) runs `testDebugUnitTest` and `assembleDebug`
on every push to `main` and `dev`, using the Android SDK preinstalled on the runner, and
uploads the test report and the APK as artifacts.

## Versioning

`versionName` / `versionCode` in `app/build.gradle.kts` are bumped for **every** published
APK. The current build is `1.51.4` (`versionCode` 213).

## Comments and language

All code comments are in English. User-visible strings are Russian by default and
English when the language is switched to `en`; both live next to each other in `t("ru",
"en")` calls and in `ui/Lang.kt`.
