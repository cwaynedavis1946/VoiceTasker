# Server reference (`server/plex_voice.py`)

A small Flask program that turns spoken text into a Plexamp link. It runs on the PC that can
reach your Plex server and is used by phones over Tailscale.

## Routes

| Route | Purpose |
|---|---|
| `/link?key=KEY&q=play+radiohead` | Returns a `https://listen.plex.tv/...` link (plain text). If nothing matches: HTTP 404 and a message such as `Couldn't find 'louise by bonnie raitt'`. |
| `/cmd?key=KEY&q=pause` | Sends pause, resume, stop, next, previous or `volume N` to Plexamp (needs a reachable Plexamp player). |

A wrong key gets HTTP 403.

## Environment variables

| Variable | Required | Meaning |
|---|---|---|
| `PLEX_TOKEN` | yes | Your X-Plex-Token. |
| `VOICE_KEY` | yes | Shared password the phone sends (case-sensitive). |
| `PLEX_URL` | no | Default `http://127.0.0.1:32400`. |
| `PLEX_MUSIC` | no | Music library name, default `Music`. |
| `PLEX_CLIENT` | no | Exact name of one Plexamp player (for `/cmd`). |
| `PLAYER_URL` | no | Direct Plexamp address for `/cmd`, e.g. `http://100.x.x.x:32500`. |
| `FUZZY_CUTOFF` | no | 0 to 1. How close a misheard name must be to match. Default `0.65`; higher is stricter. |
| `PORT` | no | Default `5055`. |

Set with `setx NAME "value"` in PowerShell, then open a new window. Scheduled tasks pick up new
values at the next log-on.

## How matching works

1. "X by Y": the server finds artist Y first (exact, then Plex search, then a close match for
   mishearing), then looks only inside that artist's albums and songs. An album beats a song
   with the same name. Song titles that contain "by" work ("stand by me by ben e king").
2. A plain name ("play vocal jazz") is tried as playlist, artist, album, then song.
3. Starting with `playlist`, `artist`, `album` or `song` forces that kind.
4. The word `shuffle` anywhere shuffles.
5. If nothing matches, it says so instead of guessing.

## Library cache

The server keeps a list of your artists, albums and playlists in memory so it can match names
quickly. It loads the list at start-up (this can take 20 seconds or more on a big library) and
then refreshes it in the background every 10 minutes (`NAMES_MAX_AGE` in the script). Requests
never wait for a refresh, so new music appears within about ten minutes and commands stay fast.
Restart the server to pick up new music immediately.

## Aliases (fix mishearings)

Create `aliases.json` next to the script. Keys are what speech recognition heard (lower-case),
values are what you meant. It works for song, album, playlist and artist names. Changes apply on
the next request, no restart. See `aliases.example.json`.

```json
{
  "young son no": "Youn Sun Nah",
  "luis": "Louise"
}
```

## Start automatically

1. Find your Python: `py -c "import sys; print(sys.executable)"`. Use that path with
   `python.exe` replaced by `pythonw.exe` (runs without a window).
2. Open **Task Scheduler > Create Task** (not "Basic Task"). Name it `Plex Voice`.
3. **Triggers > New:** At log on.
4. **Actions > New:** Start a program. Program: the `pythonw.exe` path. Arguments:
   `plex_voice.py`. Start in: `C:\plexvoice` (your folder).
5. **Settings:** untick "Stop the task if it runs longer than...", and tick "If the task fails,
   restart every 1 minute".
6. Right-click the task and choose **Run**. Check `plex_voice.log` in your folder for
   "Connected to Plex server" and "Listening on port".

## Updating the script

1. In **Task Manager > Details**, end every `python.exe`, `pythonw.exe` and `py.exe`. Ending the
   task in Task Scheduler alone can leave the old copy running and answering requests.
2. Replace `plex_voice.py` (keep `aliases.json`).
3. Run the task again and confirm fresh "Connected" and "Listening" lines in the log.

## Logs

`plex_voice.log` is next to the script. Every request is logged with what was heard and the
result, which is the quickest way to see why something did not play.

## Security

- Run it only on a private network such as Tailscale. Do not port-forward it.
- Anyone who knows the voice key and can reach the port can start playback. Choose a long random key
  and change it (PC variable and Tasker `%PlexKey`) if it ever leaks.
- The key is in the request URL, so do not share screenshots of Tasker's URL field, or logs
  that include requests.
