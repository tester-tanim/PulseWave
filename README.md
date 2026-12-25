# PulseWave

A music player for Android 8.0 and later. No ads and no tracking. It goes online only for
its own updates, from this repository, for lyrics, from [lrclib.net](https://lrclib.net), and
for the services you connect: your own Jellyfin server and Last.fm. None of it happens by
itself unless that is switched on.

## Build

Needs JDK 17 or later and the Android SDK (platform 36). Point `local.properties`
at the SDK with `sdk.dir=...`, or set `ANDROID_HOME`.

    ./gradlew :core:model:test testDebugUnitTest lintDebug :app:assembleDebug
    ./gradlew connectedDebugAndroidTest          # with a phone or emulator

The APK is written to `app/build/outputs/apk/debug/`.

The debug keystore in `keystore/` is shared on purpose, so debug builds from any
machine update each other. It must never sign a release.

## Release

The release build is shrunk, and signed with a key that is not in this repository. Create
the key once, keep it and its password backed up, and never commit either. An update must
be signed with the same key as the app it replaces, so a lost key means everyone has to
uninstall.

    keytool -genkeypair -v -keystore pulsewave-release.jks -alias pulsewave -keyalg RSA -keysize 4096 -validity 10000

Then describe it in `signing.properties` beside `settings.gradle.kts` (git ignores it):

    storeFile=C:/path/to/pulsewave-release.jks
    storePassword=...
    keyAlias=pulsewave
    keyPassword=...

Build it with `./gradlew :app:assembleRelease`. The APK is written to
`app/build/outputs/apk/release/`. Without `signing.properties` it builds unsigned, which
cannot be installed.

### Last.fm

Scrobbling needs an API account, made at https://www.last.fm/api/account/create with
`pulsewave://lastfm` as its callback URL. Put its key and shared secret in
`lastfm.properties` beside `settings.gradle.kts` (git ignores it):

    key=...
    secret=...

Without that file the app builds as usual and does not mention Last.fm.

To publish a version:

1. Raise `versionName` and `versionCode` in `app/build.gradle.kts`. Version 1.2.3 has the
   code 10203.
2. Build the release APK.
3. Make a GitHub release tagged `v` and the version, such as `v1.0.0`, and attach the APK.

The app's update check reads the latest release, compares its tag with its own version,
and installs the download only if its size and SHA-256 match what GitHub reports and it is
signed with the same key.

## Licences

    python tools/check_licences.py          # fails on a licence that is not accepted
    python tools/check_licences.py --write  # also refreshes the About screen list

Run `--write` after adding or upgrading a library. One under MIT, BSD or MPL also
needs its copyright notice in `app/src/main/assets/notices.txt`; the check says so.

## Layout

| Module | Holds |
| --- | --- |
| `app` | Start-up, navigation, theme, screens |
| `core:model` | Plain Kotlin types, `MusicSource`, search, queue rules, play counting and rescan matching |
| `core:database` | The Room library, the scanner, the play history, playlists and the saved queue |
| `playback` | `PlaybackService`, `PlayerController`, speed, the sleep timer, sound effects and crossfade |
| `lyrics` | Finding and reading lyrics, in files and on lrclib.net |
| `source:jellyfin` | Music on a Jellyfin server, through its web API |
| `source:local` | Music on the device, through MediaStore, and the tag editor |

CI runs the tests that need no device. Run `connectedDebugAndroidTest` yourself
before a release.

A change to a database table needs a new version number, a migration and a test
of it. The exported schemas are in `core/database/schemas/`.

A song goes into the play history once half of it, or four minutes, has been heard.

Lyrics come from a copy saved in the app, else from an `.lrc` file with the song's name
beside it, else from the song file's own tags, else, if that is switched on, from lrclib.net.
What is found or chosen there is saved, so it works offline afterwards. The search sends the
title, artist, album and length of the song. The service asks for one request at a time and
says how long to wait when it is busy; `LrcLib` keeps to both.

Shuffling rearranges the queue itself, so the queue screen always shows what plays
next; the earlier order is kept to go back to. The queue is saved as it changes, and
the position every five seconds, so both survive the app being force stopped.

The equaliser, bass boost and ReplayGain are one Media3 `AudioProcessor`. ReplayGain values
are read from each file's tags as it is opened, so they are not in the database. A limiter
keeps boosted sound from clipping.

Crossfade uses two players. The second opens the next song near the end of the current
one, takes over the queue and the media session when the fade begins, and the first plays
its song out. `Decks` holds both; everything that listens to the player goes through it.

The tag editor tries every change on a copy of the file first. The widget is drawn from
the app but fed by the playback service, so it works with the app closed.

A backup is a JSON file with the playlists, favourites, history and settings, but not the
saved lyrics. Restoring adds to what is there, and finds songs by place, then by name and size, then by title,
artist and length. A change that an older app could not read needs a higher `FORMAT` in
`BackupFile.kt`.

The skins of Now Playing are drawn in code. What turns is read only while drawing, so a
frame recomposes nothing, and it stops when paused, hidden, or when Android's animations are
off. Colours from a cover are changed until text can be read on them.

A Jellyfin song's address in the library is only `jellyfin://song/` and its ID. The service
asks for the real address and the sign-in token each time it opens one. Accounts are kept in
a file that Android does not back up. Files are played as they are on the server, without
conversion. Many home servers have no certificate, so plain `http` is allowed; the page for
Jellyfin warns about it.

Plays for Last.fm wait in the database until WorkManager finds a connection.

Android Auto sees the library through `LibraryTree`. Only cars, the system and PulseWave
itself may browse it. For an app that is not from the Play Store, Android Auto needs
"Unknown sources" switched on in its developer settings.

## End-to-end test

`.maestro/playlist.yaml` allows access, plays a song and makes a playlist, using
[Maestro](https://maestro.dev). It needs a device with at least one song, and it
**clears the app's data first**, so do not run it on a phone you use.

    maestro test .maestro/playlist.yaml

Manual checks are in [docs/phone-checklist.md](docs/phone-checklist.md).
