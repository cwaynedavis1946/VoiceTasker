# Server reference (server/voicetasker_server.py)

A small Flask program that understands what you said and either hands the phone a Plexamp link to open or
controls Plexamp directly. It runs on the PC that can reach your Plex server, and phones use it over Tailscale.

## Install and update

**First time:** follow INSTALL.md, Part 2. It uses install_server.ps1, which checks Python, installs the libraries, saves your settings,
creates the "Voice Tasker Server" scheduled task and the firewall rule, and starts the server. Run it again any time to change a setting; press
Enter at each question you do not want to change. It has not been tested on every Windows setup, so read it first if you prefer.

**Restart, or after replacing voicetasker_server.py:**

    cd C:\VoiceTaskerServer
    powershell -ExecutionPolicy Bypass -File .\restart_server.ps1

That stops any old copy still answering (the cause of "my change has no effect"), starts the server again, waits until it answers
(up to two minutes, because it reads your music library first) and says whether it is running.

**Install by hand,** without the script:

1. In PowerShell, in the folder that holds voicetasker_server.py: `py -m pip install -r requirements.txt`
2. Make up a voice key: `py -c "import secrets; print(secrets.token_urlsafe(24))"`
3. Save your settings (INSTALL.md says how to find the Plex token):

       setx PLEX_TOKEN "your-plex-token"
       setx VOICE_KEY "your-voice-key"

   Also `setx PLEX_MUSIC "Your Library Name"` if your library is not called Music, and BIND_ADDRESS if you want it (see below).
4. Start it: `py voicetasker_server.py`. Wait for "voicetasker_server 1.x listening on ...". Close it with Ctrl+C when you have tested it.
5. Make it start automatically (next section), and add the firewall rule in TROUBLESHOOTING.md if the phone cannot connect.

## Start automatically (Windows Task Scheduler)

install_server.ps1 already does this: it creates a task called "Voice Tasker Server" that starts the server, with no window, when you
sign in to Windows. If a task that starts voicetasker_server.py already exists, it keeps that one. Windows asks for
permission to create it.

**To start it with the PC, before anyone signs in** (useful if Windows restarts by itself while you are out), run start_at_boot.ps1 in the
server's folder: `powershell -ExecutionPolicy Bypass -File .\start_at_boot.ps1`. It asks for your Windows password, which Windows needs for this.
If you change that password later, run it again.

To make the task yourself:

1. Press the Windows key, type **Task Scheduler** and open it. Choose **Create Task** (not "Create Basic Task").
2. **General** tab: Name `Voice Tasker Server` (any name works; restart_server.ps1 finds the task by what it runs).
3. **Triggers** tab: **New**, Begin the task **At log on**, **Specific user** (you), **OK**.
4. **Actions** tab: **New**, **Start a program**, then
   - Program/script: the full path of pythonw.exe. To find it, run
     `py -c "import sys; print(sys.executable.replace('python.exe', 'pythonw.exe'))"`
   - Add arguments: `voicetasker_server.py`
   - Start in: the folder that holds it, such as `C:\VoiceTaskerServer` (no quotes)
5. **Settings** tab: untick **Stop the task if it runs longer than**. Click **OK**.
6. Right-click the task, choose **Run**, and look in voicetasker_server.log for "voicetasker_server 1.x listening on ...".

"At log on" means that after a restart nothing answers until you sign in to Windows. If the PC must work without anyone
signing in, choose the trigger **At startup** instead and, on the General tab, **Run whether user is logged on or not**
(Windows asks for your password). That variation has not been tested with this project.

Have only one task that starts voicetasker_server.py. If you made one earlier under another name, disable or delete it.

## Who can connect (BIND_ADDRESS, optional)

You can skip this; the server works without it. As installed, any device on a network your PC is connected to, such as your home Wi-Fi,
can try to reach the server, and the voice key is what keeps it out. The firewall rule made by install_server.ps1 admits only Tailscale
devices, unless Windows has another rule that lets Python through.

To make the server answer only on Tailscale, set BIND_ADDRESS to this PC's own Tailscale address. install_server.ps1 offers to do
this for you. To do it yourself, in PowerShell:

1. `tailscale ip -4` shows the address, such as 100.x.y.z.
2. `setx BIND_ADDRESS "100.x.y.z"`, with that address.
3. Run restart_server.ps1.

After that:
- Use that address, not 127.0.0.1, when testing in a browser, even on the PC.
- If Tailscale is not up yet when the PC starts, the server tries again every 15 seconds until it is.

To undo it: `[Environment]::SetEnvironmentVariable("BIND_ADDRESS", $null, "User")`, then restart_server.ps1.

Without BIND_ADDRESS the log has a note about this each time the server starts. It is a reminder, not an error.

## Routes

All routes need ?key=YOUR_VOICE_KEY. Replies are plain text; the HTTP status says what the text is.

| Route | What it does |
|---|---|
| /link?q=... | The phone's main entry point. Understands play requests, controls and "list commands". 200 = a Plexamp link to open. 202 = a sentence to speak (a control was done, or the command list). 400 = not understood, 404 = nothing found, 502 = Plexamp not reachable. Those are sentences to speak. 403 = wrong key. |
| /said | The sentence to speak for the last play request, such as "Playing Louise by Bonnie Raitt". |
| /cmd?q=... | Like /link, but starts playback directly on the Plexamp player (needs PLAYER_URL or a visible player) and answers in JSON. Not used by the Tasker profile. |

## Environment variables

| Variable | Required | Meaning |
|---|---|---|
| PLEX_TOKEN | yes | Your X-Plex-Token. |
| VOICE_KEY | yes | Shared password the phone sends (case-sensitive). |
| BIND_ADDRESS | no | Address to listen on. Default 0.0.0.0 (every network). See "Who can connect" above. |
| PLEX_URL | no | Default http://127.0.0.1:32400. |
| PLEX_MUSIC | no | Music library name, default Music. |
| PLEX_CLIENT | no | Exact name of one Plexamp player (for controls). |
| PLAYER_URL | no | Direct Plexamp address for controls, e.g. http://100.x.x.x:32500. |
| FUZZY_CUTOFF | no | 0 to 1. How close a misheard word must be to a word in your library. Default 0.8; higher is stricter. |
| PORT | no | Default 5055. |
| SHUFFLE_PLAYLIST | no | Default 0: the server asks Plexamp to shuffle. Set 1 if Plexamp ignores that: the server then puts up to 300 songs in random order in a Plex playlist called "Voice Shuffle", which it replaces at every shuffle request, and plays that. |
| REQUIRE_PLAY | no | Default 1: text that is not a command is refused. Set 0 to treat other text as a name to play (just "radiohead"). Since version 1.12 the app checks this first and does not send such text, so it only matters for other programs that use the server. |

Set a variable with `setx NAME "value"` in PowerShell, then run restart_server.ps1. On Windows the server reads the saved value
directly, so it does not matter which window you use.

## How it understands you

1. Polite filler is ignored: "hey google", "please", "can you", "I want to hear", "for me", "thanks".
2. If it is a control (pause, resume, stop, next, previous, start over, louder, quieter, volume), it is done and the sentence is spoken.
   The full list of wordings is in COMMANDS.md.
3. If it is "list commands" or "help", the command list is spoken. (Since version 1.12 the app answers this itself, and also words that are
   not a command, so that it can listen again.)
4. Otherwise it must be a play request ("play", "put on", "listen to", "hear", "start", "shuffle").
5. "X by Y": it finds artist Y first (exact, a Plex search, then a close match), then looks only inside that artist's albums
   and songs. An album beats a song with the same name. Titles that contain "by" work ("stand by me by ben e king").
   If the artist is not found, it looks for the title and takes it when its artist sounds nearly the same.
6. A plain name is tried as playlist, artist, album, then song, first with exactly that title and then with titles that contain it.
   Starting with playlist, artist, album or song searches only for that. If the name starts with an artist you own
   ("bonnie raitt louise"), the rest is looked up inside that artist's music.
7. Capitals, punctuation and small words ("the", "and", "in", "of") are ignored when comparing, so "beauty and the ruin"
   finds "The Beauty in the Ruin".
8. A close match accepts small misspellings word by word. All the important words must match (the name may also be
   one extra word longer, as in "bonnie raitt songs" for the artist Bonnie Raitt). It never guesses names under five
   letters or when most of the words differ.
9. If you named the artist and one word of the title was misheard ("concert pretty" for "Concert Privé"), it takes that artist's title
   that is clearly the closest. At least one other word must match, and it says what it plays. Accents are ignored everywhere.
10. If nothing matches, it says so instead of guessing.

## Aliases (fix mishearings)

Create aliases.json next to the script. Keys are what speech recognition heard (lower-case), values are what you meant. It
works for song, album, playlist and artist names. Use only the name, without "play" or "by ...". Changes apply on the next request, no restart. See aliases.example.json.

    {
      "young son no": "Youn Sun Nah",
      "luis": "Louise"
    }

## Library cache

The server keeps a list of your artists, albums and playlists in memory so matching is quick. It loads it at start-up (this
can take 20 seconds or more on a big library) and refreshes it in the background every 10 minutes. Requests never wait for
a refresh, so new music appears within about ten minutes. Looking up a song inside an artist still asks Plex, so after a
long idle spell the very first request can be slower if Plex's database has to be read from a sleeping disk. The Tasker
timeout of 20 seconds covers that.

## Logs

voicetasker_server.log is next to the script. Every request is logged with the words that were heard and what was done, which is the
quickest way to see why something did not play. The log shows the version at start-up. "Library cached" is logged at
start-up and when the number of artists, albums or playlists changes.

## Security

- Run it only on a private network such as Tailscale. Setting BIND_ADDRESS (above) is an extra safeguard. Do not port-forward it.
- Anyone who knows the voice key and can reach the port can start playback. Choose a long random key and change it (PC
  setting and the Voice Tasker settings on the phone) if it ever leaks.
- The key is in the request address, so do not share screenshots of Tasker's address field or logs that include requests.
