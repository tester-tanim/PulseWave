# Phone checks

Run these on a real phone. An emulator cannot prove them.

## Notification
- [ ] Songs with and without a cover: the title and buttons can be read in the notification
      shade and on the lock screen.

## Phase 11

Jellyfin (needs a server)
- [ ] Settings, Jellyfin: a wrong address, a wrong password and no connection each say so.
- [ ] After signing in, the songs join the library with their covers, and play and seek.
- [ ] With the server switched off, songs on the phone play as before.
- [ ] Signing out takes the songs away; signing in again brings them back to their playlists.

Last.fm (needs a build with the keys)
- [ ] Connecting opens the browser and comes back to the app, which shows the name.
- [ ] A song heard halfway appears on the profile. One heard in flight mode appears later.
- [ ] After disconnecting, nothing more is sent.

Android Auto (needs a car, or Google's Desktop Head Unit)
- [ ] The four lists open, and a song plays with the rest of its list after it.
- [ ] "Play ... on PulseWave" finds a song.
- [ ] Switched off in the settings, the lists do not open.

## Phase 10

Skins
- [ ] Vinyl and cassette turn while music plays, stop when paused, and stay smooth.
- [ ] The arm and the tape are where the song is, also after seeking.
- [ ] With Android's animations off, nothing turns.
- [ ] Colours from the cover: all text can be read, in light and dark theme.
- [ ] The skins fit with the phone on its side.

## Phase 8

Lyrics online
- [ ] A song without lyrics offers "Find lyrics online". The title and artist are filled in,
      and choosing a result shows it at once.
- [ ] In flight mode, the saved lyrics still show after closing and reopening the app, and a
      new search says there is no connection. Music plays on.
- [ ] A Bangla song can be found and reads well.
- [ ] Options, "Adjust the timing": the words move sooner and later, and the choice is kept.
- [ ] Each style (list, large, one line at a time) follows the song, also with large fonts.
- [ ] "Remove the saved copy" brings back the lyrics in the file, if it has any.
- [ ] Settings, "Find lyrics by itself": off at first; when on, a known song gets its lyrics
      without a search.
- [ ] TalkBack reads the lyrics options and the search results sensibly.

## Phase 7

Sound
- [ ] Settings, Sound: each equaliser slider can be heard at once while music plays, and
      switching the equaliser off brings back the normal sound.
- [ ] Bass boost at full does not crackle on headphones or the speaker.
- [ ] "Even volume" makes a quiet and a loud song (with ReplayGain tags) about equally loud.
- [ ] The choices survive a restart.

Crossfade
- [ ] At 6 seconds, one song blends into the next, also with the screen off.
- [ ] Pause, skip, and go back during the blend: only the right song is heard afterwards.
- [ ] A phone call or unplugged headphones during the blend stop both songs.
- [ ] Repeat one, and the sleep timer "At the end of this song", still work.

Song details (try it on a copy of a song first)
- [ ] Change the title and album of an MP3, a FLAC and an M4A. The library shows the change,
      and the song still plays and keeps its cover.
- [ ] Say no when Android asks: nothing changes, and the app says so.
- [ ] A song on the SD card can be edited too.

Widget
- [ ] Add the PulseWave widget. Play, pause and skip work with the app closed.
- [ ] After restarting the phone it shows the last song, and Play starts it.
- [ ] It is readable in light and dark theme.

Backup
- [ ] Save a backup, delete a playlist, restore: the playlist is back, nothing is doubled.
- [ ] Restore on another phone with the same songs.
- [ ] Choosing some other file says it is not a backup.

## Phase 6

Lyrics
- [ ] A song with an `.lrc` file beside it shows its lyrics, the current line lights up, and
      tapping a line jumps there.
- [ ] A song with lyrics inside the file shows them. A song with none says so.
- [ ] Bangla lyrics show correctly.
- [ ] Scroll the lyrics by hand: they stay put for a few seconds, then follow again.

Speed and sleep timer
- [ ] At 1.5× and 0.75× speech and singing keep their pitch. The speed survives a restart.
- [ ] Set the sleep timer to 15 minutes, lock the phone and leave it: the music pauses on time.
- [ ] "At the end of this song" pauses there, also with the app closed.

Settings and help
- [ ] Light, dark and "Follow the phone" all apply at once, and the status bar stays readable.
- [ ] "Wallpaper colours" off gives PulseWave's own colours.
- [ ] The battery-saver steps match your phone's menus, and both buttons open something.
- [ ] After following them, music plays for an hour with the screen off.

Updates (needs a published release with a higher version)
- [ ] With the switch off, the app does not go online by itself.
- [ ] "Check for updates" finds the release, downloads it and Android offers to install it.
- [ ] After installing, your playlists, favourites and history are still there.
- [ ] In aeroplane mode the check says it could not reach GitHub.

Release build
- [ ] Install the signed release and go through the Phase 1 to 5 checks again: shrinking the
      app can break things that work in a debug build.

## Phase 5

- [ ] "Play next" and "Add to queue" put songs where you expect, and music does not stutter.
- [ ] Drag songs up and down the queue and a playlist, also past the edge of the screen.
- [ ] Shuffle: the queue shows the new order. Switch it off: the old order returns.
- [ ] Repeat all and repeat one behave as their names say, also from the notification.
- [ ] Force stop the app while a song plays (Settings, Apps, PulseWave), then open it: the
      queue and position are back, paused.
- [ ] Do the same after restarting the phone.
- [ ] Make, rename and delete a playlist. Add an album to one from the album's menu.
- [ ] Favourites survive a restart. Removing the SD card greys their songs out, and putting
      it back restores them.
- [ ] With a very large queue, switching shuffle on and off stays quick.
- [ ] TalkBack can open a song's menu, and move rows with "Move up" and "Move down".

## Phase 4

- [ ] Listen to more than half of a few songs: they appear under "Recently played", and the
      ones you play most under "Most played". A song you skip early does not appear.
- [ ] Play from the notification or a headset with the app closed: that counts too.
- [ ] Every album, artist and genre opens the right songs, in the right order.
- [ ] Each sort order looks right, also with Bangla names, and is remembered after a restart.
- [ ] Search finds songs, albums and artists in English and Bangla as you type.
- [ ] Back returns to where you were, with the list in the same place.
- [ ] With the largest font size, the bottom bar, tabs and cards stay readable.

## Phase 3

- [ ] Your whole library appears, and the app stays responsive during the first scan.
- [ ] Artists, titles and covers match the files.
- [ ] Add, rename and delete a song in a file manager, then reopen: the list follows.
- [ ] Switch a folder off: its songs disappear. Switch it on: they return.
- [ ] Remove the SD card, reopen, then put it back: its songs leave and return.
- [ ] With a very large library, scrolling and starting a song stay quick.
- [ ] In a car or on a Bluetooth display, the current song shows and the buttons work. A list of
      upcoming songs is not expected there.

## Phases 1 and 2

Playback
- [ ] Play a long queue with the screen off for one hour. It never stops.
- [ ] Same again with battery saver on. Note the phone brand if it stops.
- [ ] Swipe the app out of recents while playing: music continues. While paused: the notification can go.
- [ ] The notification and lock screen show the song, and their buttons work.

Calls and other sound
- [ ] An incoming call pauses the music, and it resumes after hanging up.
- [ ] A navigation prompt or message sound does not leave playback stuck.
- [ ] Starting another music app pauses PulseWave.

Headphones and Bluetooth
- [ ] Unplugging wired headphones pauses at once.
- [ ] Turning Bluetooth headphones off pauses at once.
- [ ] Play, pause, next and previous work from the headset or car.

Files and permission
- [ ] Refuse access, then refuse again: the app offers "Open settings", and allowing it there works.
- [ ] Remove the SD card while a song from it plays: the app says so and does not crash.
- [ ] A damaged file is skipped with a message.
- [ ] Songs with Bangla names show correctly.
- [ ] Your real covers appear in the list, on Now Playing and in the notification.

Display
- [ ] Dark theme, the largest font size, landscape and split screen all stay usable.
- [ ] With "Remove animations" on, the pulse line holds still.
- [ ] TalkBack reads every button on the list and on Now Playing.

Updates
- [ ] Install a newer debug APK over the old one: it updates without uninstalling.
