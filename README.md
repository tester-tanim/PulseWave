# PulseWave

A music player for Android 8.0 and later. No ads and no tracking.

## Build

Needs JDK 17 or later and the Android SDK (platform 36). Point `local.properties`
at the SDK with `sdk.dir=...`, or set `ANDROID_HOME`.

    ./gradlew :core:model:test testDebugUnitTest lintDebug :app:assembleDebug
    ./gradlew :app:connectedDebugAndroidTest     # with a phone or emulator

The APK is written to `app/build/outputs/apk/debug/`.

The debug keystore in `keystore/` is shared on purpose, so debug builds from any
machine update each other. It must never sign a release.

## Licences

    python tools/check_licences.py          # fails on a licence that is not accepted
    python tools/check_licences.py --write  # also refreshes the About screen list

Run `--write` after adding or upgrading a library.

## Layout

| Module | Holds |
| --- | --- |
| `app` | Start-up, navigation, theme, screens |
| `core:model` | Plain Kotlin types and the `MusicSource` interface |
| `playback` | `PlaybackService` and `PlayerController` |
| `source:local` | Music on the device, through MediaStore |

Manual checks are in [docs/phone-checklist.md](docs/phone-checklist.md).
