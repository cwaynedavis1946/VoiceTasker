# Removing Voice Tasker, or starting over

**Names before version 1.11:** the folder was `C:\PlexVoice`, the server plex_voice.py, the scheduled task and firewall rule "Plex Voice", and in
Tasker the profile "Handle Voice Profile" and the task "Handle Voice". To update instead of removing, see "Updating" in INSTALL.md.

Do all of it for a completely clean start, then follow INSTALL.md. Your Plex library and Plexamp are not touched.

**Save first, if you have it:** `C:\VoiceTaskerServer\aliases.json` (names you taught the server). Copy it somewhere else, and back into
`C:\VoiceTaskerServer` after installing.

**Look up your optional settings** and note any that are shown, because installing does not ask for them. In PowerShell:

```
"PLAYER_URL","PLEX_CLIENT","PLEX_URL","FUZZY_CUTOFF","PORT","REQUIRE_PLAY" | ForEach-Object { "$_ = " + [Environment]::GetEnvironmentVariable($_, "User") }
```

To put one back after installing: `setx NAME "value"`, then run restart_server.ps1.

## On the PC

1. Stop the server and remove its scheduled task. Open **Task Scheduler**, click **Task Scheduler Library**, find **Voice Tasker Server** (or any
   other task that starts voicetasker_server.py), choose **End**, then **Delete**.
2. If it was started another way: in Task Manager > **Details**, right-click a column heading, choose **Select columns**, tick
   **Command line**, and end the python.exe or pythonw.exe line that shows voicetasker_server.py.
3. Remove the saved settings. In PowerShell:

   ```
   "PLEX_TOKEN","VOICE_KEY","BIND_ADDRESS","PLEX_MUSIC" | ForEach-Object { [Environment]::SetEnvironmentVariable($_, $null, "User") }
   ```

   Leave the optional ones above in place unless you want those gone too. To keep your Plex token and voice key, skip this step;
   the install script will offer them again.
4. Remove the firewall rule. In a PowerShell opened with **Run as administrator**:

   ```
   Remove-NetFirewallRule -DisplayName "Voice Tasker Server"
   ```

   An error saying no rule was found is fine.
5. Delete the folder `C:\VoiceTaskerServer`.

## On the phone

1. In Tasker, **Profiles** tab: press and hold **Voice Tasker Profile** and delete it.
2. **Tasks** tab: delete **Voice Tasker Task**, and **Set Voice Settings** and **Test Voice** if you have them.
3. **Vars** tab: delete `%VOICE_KEY` and `%VOICE_HOST` if they are there. Versions 1.7 and later do not use them.
4. Uninstall the **Voice Tasker** app. This also erases its settings.
5. Delete old copies of `Voice_Tasker_Profile.prf.xml` from the phone, so you cannot import an old one by mistake.
