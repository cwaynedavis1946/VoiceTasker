# Voice Tasker

Say a command and your phone acts on it. Voice Tasker is a tiny Android app with no screen of its
own: tap it, speak, and it hands what you said to [Tasker](https://tasker.joaoapps.com/).

It ships with a ready-made use: **voice control for Plexamp**. Say "play louise by bonnie raitt"
and a small server on your own PC finds the song in your Plex library and Plexamp plays it.

```
 phone                                              your PC
 ┌────────────────────────────────┐                ┌───────────────────────────┐
 │ Voice Tasker  --text-->  Tasker │ --HTTP over--> │ server/plex_voice.py      │
 │ (speech prompt)         (task)  │   Tailscale    │  searches your Plex music │
 │                                 │ <--Plex link-- │                           │
 │ Tasker opens the link -> Plexamp plays it        └───────────────────────────┘
 └────────────────────────────────┘
```

You can use the Android app alone with your own Tasker tasks (it just sends `%text`), or together
with the Plex server.

## What is in this repository

| Folder | What it is |
|---|---|
| `app/` | The Android app (Kotlin, no libraries). |
| `server/` | `plex_voice.py`, the Plex search server that runs on your PC. |
| `docs/` | Installation, Tasker setup, server reference, building, troubleshooting. |

## Requirements

- An Android phone (Android 7.0 or newer) with **Tasker** (paid app) and a speech recognizer
  (the Google app provides one).
- For Plex control: **Plexamp** on the phone, a Plex Media Server with a music library on a PC,
  **Python 3** on that PC, and **Tailscale** (free) on both devices so the phone can reach the PC
  privately. Do not expose the server to the internet.

Tested on one setup: Pixel 10 phone, Windows 11 PC.

## Get started

Follow **[docs/INSTALL.md](docs/INSTALL.md)**. In short:

1. Install the server on your PC ([docs/SERVER.md](docs/SERVER.md)).
2. Install the Voice Tasker app (download the APK from Releases, or [build it](docs/BUILDING.md)).
3. Create the Tasker profile and task ([docs/TASKER.md](docs/TASKER.md)).
4. Tap Voice Tasker and say a command.

## Voice commands (Plex)

```
play louise by bonnie raitt          a song by an artist
play nick of time by bonnie raitt    an album by an artist
play radiohead                       an artist
play vocal jazz                      a playlist, artist, album or song name (tried in that order)
play playlist vocal jazz             force one kind: playlist / artist / album / song
shuffle bonnie raitt                 add "shuffle" anywhere to shuffle
pause | resume | stop | next | previous | volume 40     (optional, see docs/TASKER.md)
```

If a name is misheard by speech recognition, add it to `aliases.json` (see
[docs/SERVER.md](docs/SERVER.md)). When nothing matches, you hear "Couldn't find '...'".

## Keys and tokens: what goes where

| Name | Where it lives | Purpose |
|---|---|---|
| `PLEX_TOKEN` | Windows environment variable on the PC | Lets the server talk to your Plex server. Treat as a password. |
| `VOICE_KEY` | Windows environment variable on the PC, and the Tasker variable `%PlexKey` on the phone | Password the phone sends with every request. |
| `voicetasker.token` (optional) | `local.properties` when you build the app, and a check in the Tasker task | Stops other apps on your phone from sending fake commands to Tasker. |

Never put any of these in a screenshot, forum post or commit.

## Security and privacy

- The phone talks to the server over Tailscale, which encrypts the traffic. The server speaks
  plain HTTP, so never port-forward it to the internet.
- Anyone who can reach the server and knows `VOICE_KEY` can start playback on your Plex.
- The app only sends the broadcast to Tasker's package, so other apps cannot read what you said.
  The optional token is stored inside the APK you build, so it only deters casual spoofing.
- Speech is recognized by your phone's recognizer (normally Google), under that provider's
  privacy policy. The app has no internet permission and stores nothing.

## License

MIT, see [LICENSE](LICENSE). Plex and Plexamp are trademarks of Plex, Inc. Tasker is by
joaoapps. This project is not affiliated with either.
