# Voice Tasker

Version 1.12.6 (server 1.12)

Say a command and your phone acts on it. Voice Tasker is a tiny Android app with no screen of its
own: tap it, speak, and it hands what you said to Tasker (https://tasker.joaoapps.com/). Press and hold the icon
for its settings.

It ships with a ready-made use: **voice control for Plexamp**. Say "play louise by bonnie raitt"
and a small server on your own PC finds the song in your Plex library and Plexamp plays it.

```
On the phone:   Voice Tasker (beeps, listens)  -->  Tasker
Over Tailscale: Tasker  --your words-->  voicetasker_server.py on your PC, which searches your Plex music
                Tasker  <--Plex link---  voicetasker_server.py
On the phone:   Tasker opens the link, and Plexamp plays it
```

Pause, next, previous and volume are done on the phone itself, so they work on any connection.

You can use the Android app alone with your own Tasker tasks (it just sends `%text`), or together
with the Plex server.

## What is in this repository

| Folder | What it is |
|---|---|
| `app/` | The Android app (Kotlin, no libraries). |
| `server/` | `voicetasker_server.py`, the server that runs on your PC, with an install script and a restart script. |
| `tasker/` | An importable Tasker profile and task, ready to use. |
| `gradle/`, `gradlew`, `gradlew.bat`, `*.gradle.kts`, `gradle.properties` | Build files for the Android app. Gradle is the build tool Android Studio uses, roughly what `make` is for C. You never need to open them. |
| `docs/` | Installation, removal, Tasker setup, commands, server reference, building, settings, lock screen and car use, testing, troubleshooting. |

## Requirements

- An Android phone (Android 7.0 or newer) with **Tasker** (paid app) and a speech recognizer
  (the Google app provides one). The app listens for your command itself, tries again if it hears
  nothing, and needs the microphone permission.
- For Plex control: **Plexamp** on the phone, a Plex Media Server with a music library on a PC,
  **Python 3** on that PC, and **Tailscale** (free) on both devices so the phone can reach the PC
  privately. Do not expose the server to the internet.

Tested on one setup: Pixel 10 phone with Android 17, Windows 11 PC. English only.

To open it hands-free, say "Hey Google, open Voice Tasker". The phone has to be unlocked for that, and Gemini's panel can stay on the
screen afterwards.

## Get started

Follow **docs/INSTALL.md**. In short:

1. Install the server on your PC (docs/INSTALL.md; the install script in server/ does most of it).
2. Install the Voice Tasker app (download the APK from Releases, or build it (docs/BUILDING.md)).
3. Enter your PC's address and voice key in the app's settings (the only place the phone keeps them), and import the Tasker profile
   (docs/TASKER.md).
4. Tap Voice Tasker and say a command. Press and hold the icon to change its settings (docs/SETTINGS.md). For opening it by voice, the lock screen and the car, see
   docs/LOCK-SCREEN.md.

## Voice commands (Plex)

Natural wording is fine ("please", "can you", "I want to hear" are ignored), and several phrasings mean the same thing:

```
play louise by bonnie raitt          a song by an artist
play nick of time by bonnie raitt    an album by an artist
play some bonnie raitt               an artist
play vocal jazz                      a playlist (or artist, album or song with that name)
play bonnie raitt louise             the artist first works too
shuffle bonnie raitt                 add "shuffle" anywhere to shuffle
pause the music / resume / stop      next song / go back (the song before) / start over
louder / quieter / turn it up        volume 40 / set the volume to 40
list commands                        speaks a short list
```

You hear a short confirmation ("Playing Louise by Bonnie Raitt", "Paused", "Volume 60 percent"), or "Couldn't find ..." when
nothing matches. The full list, and how each command behaves, is in docs/COMMANDS.md.

## Keys, tokens and addresses: what goes where

| Name | Where it lives | Purpose |
|---|---|---|
| `PLEX_TOKEN` | Windows environment variable on the PC | Lets the server talk to your Plex server. Treat as a password. |
| `VOICE_KEY` | Windows environment variable on the PC, and **Voice key** in the Voice Tasker settings on the phone | Password the phone sends with every request. Must be the same in both places. |
| `BIND_ADDRESS` (optional, recommended) | Windows environment variable on the PC | An address, not a password: the PC's own Tailscale address (`100.x.y.z`). The server then answers only your Tailscale devices. Without it, any device on the PC's networks can reach the server, protected only by `VOICE_KEY`. |
| Your PC's Tailscale address | **Voice Tasker settings** on the phone | Where the phone finds the PC: the same Tailscale address. |
| `voicetasker.token` (optional) | `local.properties` when you build the app, and a check in the Tasker task | Stops other apps on your phone from sending fake commands to Tasker. |

Never put the token, the key or your real addresses in a screenshot, forum post or commit.

## Security and privacy

- The phone talks to the server over Tailscale, which encrypts the traffic. The server speaks
  plain HTTP, so never port-forward it to the internet.
- Anyone who can reach the server and knows `VOICE_KEY` can start playback on your Plex.
- The app only sends the broadcast to Tasker's package, so other apps cannot read what you said.
  The optional token is stored inside the APK you build, so it only deters casual spoofing.
- The app asks for the **microphone** permission, only to hear your command. Speech is recognized
  by your phone's recognizer (normally Google), under that provider's privacy policy. The app
  has no internet permission; it only checks whether the phone is on Wi-Fi. It stores only its settings, including the voice key, in its private storage on
  the phone, and passes the key only to Tasker. What you say is not stored, unless you turn on the log, which
  stays on the phone.

## License

MIT, see LICENSE. Plex and Plexamp are trademarks of Plex, Inc. Tasker is by
joaoapps. This project is not affiliated with either.
