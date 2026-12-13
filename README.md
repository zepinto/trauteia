# Trauteia

A party game for one phone, a pair of headphones and two or more teams. One player hears a song on the headphones
and hums it; their team has to name the song and who sings it before the time runs out. Kotlin and Jetpack Compose,
made from [Mímica](../mimica).

## How it plays

- Make 2 to 6 teams and choose the styles (Pop, Rock, Portuguese, Latin, Films & TV) and the decades (up to the 60s,
  70s, 80s, 90s, 00s, 10s, 20s) the songs come from.
- Teams play in turns of 60, 90 or 120 seconds. The hummer puts the headphones on and taps Start: the card shows the
  song and the artist, and 30 seconds of the song play in the headphones (it can be played again).
- Song and artist guessed: 2 points. Only the song: 1 point. Three skips per turn.
- Hum, whistle or la-la-la: no words of the song.
- After each turn the songs are listed; a tap changes the points of one (0, 1, 2). Most points after the last round wins.

## Where the music comes from

The app carries no music. `app/src/main/assets/songs.txt` lists the songs as `pack|year|Deezer track id|title|artist`,
and when a song comes up the phone asks [Deezer's public API](https://developers.deezer.com/api) for that track's
30 second preview and streams it (`Player.kt`). So the game needs an internet connection; without one the card still
shows the song, to hum from memory. Without headphones the song does not start by itself, so that the team does not
hear it.

This is meant for an APK shared among friends. The previews belong to their rights holders and Deezer's terms apply
to them; publishing the game in a store would need a licence or another source of music.

### Changing the song list

Edit `tools/songs.txt` (`pack|year|title|artist`, the year of the original release) and run

    python3 tools/songs.py --only-new

It looks every new song up on Deezer and rewrites the asset; `tools/songs-report.txt` says what was matched to what
(`MISS` and `OTHER` lines were left out). Without `--only-new` every song is looked up again.

## Features

- English, Portuguese and Spanish, with an in-app rules page.
- A 3D mascot with headphones (Android 13 and later; older phones get a 2D one), chunky buttons, confetti.
- Sound effects and lobby music made with ElevenLabs (see `tools/audio.json`); no music plays during a turn.
- The only permission is internet access. Nothing is collected.

The text is set in [Fredoka](https://fonts.google.com/specimen/Fredoka) (SIL Open Font License, see `licenses/`).

## Build

    ./gradlew testDebugUnitTest assembleRelease

The release APK is signed with the Android debug key, which is fine for sideloading.
