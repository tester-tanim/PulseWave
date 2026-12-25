# PulseWave

A music player for Android 8.0 and later. No ads and no tracking.

## Build

Needs JDK 17 or later and the Android SDK (platform 36). Point `local.properties`
at the SDK with `sdk.dir=...`, or set `ANDROID_HOME`.

    ./gradlew :core:model:test testDebugUnitTest lintDebug :app:assembleDebug
    ./gradlew connectedDebugAndroidTest          # with a phone or emulator

The APK is written to `app/build/outputs/apk/debug/`.

The debug keystore in `keystore/` is shared on purpose, so debug builds from any
machine update each other. It must never sign a release.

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
| `playback` | `PlaybackService` and `PlayerController` |
| `source:local` | Music on the device, through MediaStore |

CI runs the tests that need no device. Run `connectedDebugAndroidTest` yourself
before a release.

A change to a database table needs a new version number, a migration and a test
of it. The exported schemas are in `core/database/schemas/`.

A song goes into the play history once half of it, or four minutes, has been heard.

Shuffling rearranges the queue itself, so the queue screen always shows what plays
next; the earlier order is kept to go back to. The queue is saved as it changes, and
the position every five seconds, so both survive the app being force stopped.

## End-to-end test

`.maestro/playlist.yaml` allows access, plays a song and makes a playlist, using
[Maestro](https://maestro.dev). It needs a device with at least one song, and it
**clears the app's data first**, so do not run it on a phone you use.

    maestro test .maestro/playlist.yaml

Manual checks are in [docs/phone-checklist.md](docs/phone-checklist.md).
