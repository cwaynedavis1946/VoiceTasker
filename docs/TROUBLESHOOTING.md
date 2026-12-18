# Troubleshooting

First, look at `plex_voice.log` on the PC. It records every request and what was heard.

| Symptom | Likely cause and fix |
|---|---|
| Tapping the app shows "Tasker is not installed" | Install Tasker, or change `TASKER_PACKAGE` (see BUILDING.md) if your Tasker has a different package name. |
| Voice prompt appears but nothing happens | The Tasker profile is missing, off, or the Action text differs. It must be exactly `io.github.cwaynedavis.voicetasker.VOICE_COMMAND`. Add a temporary Flash `Heard: %text` to confirm. Set Tasker's battery usage to Unrestricted. |
| "Plex server not reachable. Is Tailscale on?" | Tailscale is off on the phone, the PC is asleep or the server is not running, the URL is wrong (check IP and `:5055`), or Windows Firewall blocks the port (see below). Test the same URL in the phone's browser. |
| The first command after a long idle gets "Plex server not reachable", the same command works a minute later | The server was busy or the PC's disks were waking up and the request timed out. Use the current `plex_voice.py` (it refreshes its library cache in the background) and a Tasker HTTP Request timeout of 20 seconds. To tell an old script from the current one, look at `plex_voice.log`: the current one logs "Library cached" every 10 minutes on its own, even when you make no requests; an old one logs it only when a request arrives after 10 idle minutes, and that request is the slow one. If the log shows no request at all around a failure, the phone never reached the PC: check Tailscale on the phone and that the PC was not asleep. |
| It says it could not find something that exists | Speech recognition heard something different. Check the log for what was heard, add an alias in `aliases.json`, or say the kind: "play song ...", "play album ...". |
| Wrong item plays | Name the kind ("play artist ...") or use "X by artist". If the log says "(close match)" and it is wrong, raise `FUZZY_CUTOFF` (for example `setx FUZZY_CUTOFF 0.8`) so only closer matches count. |
| Server change has no effect | An old copy is still running. End all `python.exe`, `pythonw.exe`, `py.exe` in Task Manager > Details, then run it again. A restart shows "Connected" and "Listening" lines in the log. |
| 403 from the server | The key in `%PlexKey` does not match `VOICE_KEY` (case-sensitive). |
| Tasker variable `%PlexKey` is empty | The variable name must contain a capital letter; run the Set Key task once. |
| Tasker speaks nothing at all | Check media volume and Settings > System > Languages & input > Text-to-speech output. |
| Link opens but Plexamp does not play | Open Plexamp once and sign in; make sure Plexamp is the app that handles `listen.plex.tv` links. |

## Windows Firewall

If the phone cannot connect but a browser on the PC can, allow Tailscale traffic to the port.
In an **administrator** PowerShell:

```
New-NetFirewallRule -DisplayName "Plex Voice" -Direction Inbound -Protocol TCP -LocalPort 5055 -RemoteAddress 100.64.0.0/10 -Action Allow
```

(`100.64.0.0/10` is Tailscale's address range, so only your tailnet can connect.)
