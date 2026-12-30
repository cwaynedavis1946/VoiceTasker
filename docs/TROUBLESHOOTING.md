# Troubleshooting

First, see what was heard and how far it got: "Reading the logs" at the end of this page.

| Symptom | Likely cause and fix |
|---|---|
| The APK will not install (Play Protect or "blocked") | See "The APK will not install" below. |
| It says "Didn't catch that" and stops listening | The current app listens again automatically (up to three tries). If you still see Google's own "try speaking again" box, you are running the old 1.0 app; update to 1.1 or later. Allow the microphone permission. |
| It listens but the phone is locked, or Gemini asks you to unlock | Android does not let an assistant open a normal app over a secure lock screen. Use Extend Unlock with your car's Bluetooth or a trusted place: see LOCK-SCREEN.md. Do not add hearing aids as a trusted device. |
| You said "quit" and it kept listening | Speak after the beep; words said before it, or while the app is talking, are lost. Since version 1.9 it says only "Try again.", so the wait is short. Version 1.5 also accepts close mishearings of "quit" and closes when you tap the screen (you hear a short tone). "Stop" does not close it, because that stops the music. If "quit" still fails, note what "Heard: ..." shows. |
| The log says "any device on this PC's networks can reach this server" (older versions: "Listening on every network interface") | Not an error; the server is working. It suggests setting BIND_ADDRESS so that only your Tailscale devices can connect. See "Who can connect" in SERVER.md. |
| A popup stays on the screen after Voice Tasker has closed | If it says "Ask Gemini" and has a Voice Tasker card, it is Gemini's own panel, and Android does not let another app close it. Press Back or swipe it away. It does no harm if it stays, and it goes away when Plexamp opens. |
| Gemini says "I'm opening Voice Tasker" but nothing happens | A likely cause: an earlier run was still open (it can stay open for up to about 45 seconds while it listens and retries), and launching the app again only brought that old run to the front. Version 1.3 is built to start over when it is launched again. If it still happens, note whether the phone was locked and whether anything was playing, and check Tasker's Run Log. |
| It beeps but does not speak "Try again." or a reply | The phone's speech engine can take a few seconds to wake. The message is shown on the screen instead. It should speak normally on the next run. |
| "Tailscale is off. Turn it on and try again." | The app found no VPN on the phone, so it did not send the command. Open Tailscale and connect. Pause, next and volume still work without it. |
| "I didn't hear anything (6)" or "(7)" with music playing | The number in the toast is Android's code: 6 means no speech was detected, 7 means speech was heard but not understood, 8 means the recognizer was busy. Version 1.3 asks other apps to lower their volume while listening. If it still fails, note whether the music plays from the phone speaker or from hearing aids or another Bluetooth device, and try once with Bluetooth off or with the music paused. Bluetooth devices can change which microphone the phone uses. |
| It hears you badly in the car, but Gemini does not | Voice Tasker uses the phone's microphone; Gemini can use the car's. Put the phone nearer to you and away from the heater's air. |
| "Hey Google, open Voice Tasker" searches the web or opens a browser | Gemini misheard the name. Give it a standing instruction: see "If Gemini searches the web" in LOCK-SCREEN.md. |
| "Hey Google" or "OK Google" opens a different app instead of Voice Tasker | Gemini chooses apps by name, and "Voice Tasker" sounds like other apps (Tasker, voice apps), especially with music playing. Note which app opens. Try saying it clearly right after the wake word, or change `app_name` in `app/src/main/res/values/strings.xml` to something more distinctive, rebuild, and reinstall. Pausing and resuming with Gemini is unaffected. |
| Stop, then resume does nothing | Stop clears the queue. Use pause to resume later. |
| Next plays an unrelated song after a single track | A single song is a one-song queue; Plexamp then does its end-of-queue behavior. Ask for the album or artist. |
| Volume 10 or 20 is almost silent | Volume is a percentage. Try 40 to 70. |
| Tapping the app shows "Tasker is not installed" | Install Tasker, or change `TASKER_PACKAGE` (see BUILDING.md) if your Tasker has a different package name. |
| "Listening..." appears and you speak, but nothing else happens | The Tasker profile is missing, off, or the Action text differs. It must be exactly `io.github.cwaynedavis.voicetasker.VOICE_COMMAND`. Add a temporary Flash `Heard: %text` to confirm. Set Tasker's battery usage to Unrestricted. |
| "Plex server not reachable. Is Tailscale on?" | Another VPN is on instead of Tailscale, the PC is asleep or the server is not running, the PC address in the Voice Tasker settings is wrong, or Windows Firewall blocks the port (see below). Test the same URL in the phone's browser. |
| The first command after a long idle gets "Plex server not reachable", the same command works a minute later | The server was busy or the PC's disks were waking up and the request timed out. Use the current `voicetasker_server.py` (it refreshes its library cache in the background) and a Tasker HTTP Request timeout of 20 seconds. To tell an old script from the current one, look at `voicetasker_server.log`: the current one starts with a line such as `voicetasker_server 1.11 listening on 0.0.0.0:5055`. A "Library cached" line right at the moment of a failed request means an old script is still answering. If the log shows no request at all around a failure, the phone never reached the PC: check Tailscale on the phone and that the PC was not asleep. |
| Run Log: "Variable Convert ... %text has no value" | You pressed play on `Voice Tasker Task` directly. Test with the app instead. |
| It says it could not find a song you named with the right artist | Check `voicetasker_server.log`, or Tasker's Run Log, for the exact words that were heard. Speech recognition sometimes hears a different word from the one you said, or the song may be filed under a different title. If the same word is misheard every time, add an alias in `aliases.json`. |
| The first words of a command are cut off ("bonnie raitt louise" arrives without "play") | You started talking before the app was listening. Wait for the beep. Since version 1.10 it comes right after the app opens, with nothing spoken first. |
| It stops listening when you pause in the middle of a sentence | Android usually ends a sentence after about a second and ignores the time in the settings. Say it in one go. |
| Plays the wrong song for a bare name | Many songs share a title. Add the artist: "play louise by bonnie raitt". |
| Nothing found for a name with a word dropped or changed ("the", "and") | Small words are ignored, so that is not it. Check voicetasker_server.log for the exact words that were heard, and add an alias if the same mishearing keeps happening. |
| The server says it cannot listen / the log repeats "Cannot listen on ..." | BIND_ADDRESS is set to an address this PC does not have yet, usually because Tailscale is not running. It keeps retrying every 15 seconds. Start Tailscale, or correct BIND_ADDRESS. |
| A browser test on the PC with 127.0.0.1 fails after setting BIND_ADDRESS | The server now listens only on the Tailscale address. Use that address in the test, even on the PC. |
| "Plexamp isn't answering" | Pause, next and volume through the PC need Plexamp open and the phone on Wi-Fi: Plexamp refuses them on mobile data. In the Voice Tasker settings set **Playback controls** to **Always on the phone** (the default since version 1.9). On Wi-Fi, check PLAYER_URL in SERVER.md. |
| Shuffle plays in the normal order | In PowerShell on the PC: `setx SHUFFLE_PLAYLIST 1`, then restart_server.ps1. See "Environment variables" in SERVER.md. |
| It says it could not find something that exists | Speech recognition heard something different. Check the log for what was heard, add an alias in `aliases.json`, or say what it is: "play song ...", "play album ...". |
| Wrong item plays | Say what it is ("play artist ...", "play album ...") or use "X by artist". If the log says "(close match)" and it is wrong, raise `FUZZY_CUTOFF` (for example `setx FUZZY_CUTOFF 0.9`) so only closer matches count. |
| Server change has no effect | An old copy is still running. Run restart_server.ps1 (it stops every old copy, then starts the task), or end the python processes in Task Manager > Details. A restart shows "Connected" and "listening" lines in the log. |
| You cannot find the server in Task Manager | It is listed as **Python** (python.exe or pythonw.exe), not as Voice Tasker Server. To check that it is running, open `http://127.0.0.1:5055/said` in a browser on the PC (or the BIND_ADDRESS address, if you set one). "The voice key is wrong" means it is running. |
| Task Scheduler shows "return code 2147942401" | The program ended with code 1. That is normal if you ended it in Task Manager. Otherwise run `py voicetasker_server.py` in PowerShell to see the error. |
| "Playing ..." is cut off when the song starts | In Tasker's `Voice Tasker Task`, open the Say below the second HTTP Request and untick **Respect Audio Focus**. The current profile already has this. |
| 403 from the server | The voice key in the Voice Tasker settings on the phone does not match `VOICE_KEY` on the PC (case-sensitive). |
| Every command happens twice | Two Tasker profiles are on. Delete the older one; before version 1.11 it was called "Handle Voice Profile". |
| It says "Enter your PC address and voice key in the Voice Tasker settings", but they are filled in | The app is older than 1.6 and does not send them. Update it. |
| The log is not written | Turn it on in the Voice Tasker settings. For Tasker's own file, use the current Tasker profile and give Tasker file access when it asks. |
| Tasker speaks nothing at all (and the run log shows the Say actions ran) | The phone is muted or media volume is 0. Tasker's Say uses the media stream. Also check Settings > System > Languages & input > Text-to-speech output. |
| Tasker speaks nothing at all | Check media volume and Settings > System > Languages & input > Text-to-speech output. |
| Link opens but Plexamp does not play | Open Plexamp once and sign in; make sure Plexamp is the app that handles `listen.plex.tv` links. |

## The phone cannot reach the server

Open `http://YOUR-PC-TAILSCALE-ADDRESS:5055/said` in the phone's browser. "The voice key is wrong" means the connection works. If the
page does not load, check these in order:

1. **Tailscale on the phone** is connected and lists the PC as online. This is the usual cause.
2. **Tailscale on the PC** is running: `tailscale status` in PowerShell. Turn off any other VPN on either device and try again.
3. **The server** is running: run restart_server.ps1 and wait for "The server is RUNNING". Then open the same address in a browser on
   the PC.
4. **The address** is the one `tailscale ip -4` prints on the PC.
5. **Windows Firewall:** see below.

## The APK will not install

- Google is rolling out *developer verification*: apps from developers who have not registered with Google can be blocked on certified
  phones. Google's "advanced flow" lets you install them anyway: go to **Settings > System > Developer options** (turn it on first by
  tapping **Build number** seven times in Settings > About phone), turn on **Allow apps from unverified developers**, restart, and
  complete the one-time confirmation (it includes a waiting period of about a day). Google's description is at
  <https://developer.android.com/developer-verification>.
- Accounts in Google's **Advanced Protection Program** restrict installs from outside Google Play.
- Building it yourself and installing over USB (BUILDING.md) avoids both.
- If Google Play Protect refuses and offers no "Install anyway": in the Play Store, tap your profile picture, **Play Protect**, then the
  **Settings** gear, and turn off **Scan apps with Play Protect** (choose **Pause** if it offers that). Open the APK again and install
  it. Then **turn the scan back on** in the same place. (This was needed on a Pixel 10 with Android 17.)
- Do not leave Play Protect off, or disable the Play Store, just to install one app.

## Windows Firewall

install_server.ps1 adds the rule below. If you did not let it, or the phone cannot connect but a browser on the PC can, add it in a
PowerShell opened with **Run as administrator**:

```
New-NetFirewallRule -DisplayName "Voice Tasker Server" -Direction Inbound -Protocol TCP -LocalPort 5055 -RemoteAddress 100.64.0.0/10 -Action Allow
```

(`100.64.0.0/10` is Tailscale's address range, so only your tailnet can connect.)

A rule that blocks Python overrides it. To look for one, and send its name to whoever is helping you:

```
Get-NetFirewallRule -Direction Inbound -Action Block -Enabled True | Where-Object DisplayName -like "*python*" | Select-Object DisplayName, Profile
```

## Reading the logs

A play request goes from the app to Tasker to the server, and each keeps a log. Find the last one that has your command: the problem
is in the step right after it.

| Log | Where | What is in it |
|---|---|---|
| **App log** | Press and hold the icon > **Settings** > **View or clear the log**. Share sends it. | Everything the phone heard, and what the app did with it. Newest first. |
| **Tasker's file** | `Tasker/voicetasker.log` on the phone, opened with a file manager | Only commands sent to the PC, and the PC's reply |
| **Server log** | `voicetasker_server.log` in the server's folder on the PC | Only what reached the PC, and what it found |

The first two are written only while **Keep a log of what was heard and done** is on in the settings.

**One play request that worked, in all three.** The times can differ by a few seconds, because the phone and PC clocks do.

```
App log:        2026-12-27 16:03:03  heard: play Louise by Bonnie Raitt (sent to Tasker)
Tasker's file:  12-27-26 16.03 | heard: play louise by bonnie raitt | code: 200 | reply: https://listen.plex.tv/player/...
Server log:     2026-12-27 16:03:01,976 INFO 'play louise by bonnie raitt' -> link for track 'Louise'
```

**What a missing or different entry means**

| What you see | What it means |
|---|---|
| App log: nothing after "opened" | The app closed before it heard anything. Since version 1.10 it says why, such as "closed by a touch on the screen". |
| App log: "nothing usable heard: code 7, after 5 s" or more | Nobody spoke, or too quietly. |
| App log: "nothing usable heard: code 7" after less than 3 s | It heard a noise and took it for speech. Since version 1.12.4 it goes on listening by itself, up to twice, without saying "Try again." |
| App log: "first guess: ..." | What the phone thought most likely, when another guess was a command and was used instead. |
| App log: "other guesses: ..." | None of the guesses was a command. |
| App log: "answered: ..." | The words were not a command, or were "list commands". The app answered itself, so the other two logs have nothing. |
| App log: "done on the phone" | A control such as pause. It never goes to Tasker or the PC, so the other two logs have nothing. |
| App log: "not sent: Tailscale is off" | Turn Tailscale on. The other two logs have nothing. |
| App log: "sent to Tasker", but no line in Tasker's file | The Tasker profile is off or missing, or Tasker has no file access. See TASKER.md. |
| Tasker's file: `code: %http_response_code` | The PC did not answer. See "The phone cannot reach the server" above. |
| Tasker's file: code 404 | The server answered, but found nothing. (Code 400, not understood, is rare since version 1.12, because the app checks first.) |
| Tasker's file: code 403 | The voice key is wrong. |
| Server log: "link for ..." with the right name, but the wrong music or none | The server did its part. Look at Plexamp. |
| Server log: the words are not what you said | Speech recognition misheard you. Say it again, or add an alias (SERVER.md). |

Before you send a log to anyone, check it for your voice key and addresses.
