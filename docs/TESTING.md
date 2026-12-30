# Testing

Things to try after installing or changing something, and whenever something acts strangely. Nothing formal: go through
it with the phone in your hand, tick what works, and write down what doesn't. Copy the file if you want a clean sheet each time.

**Short on time?** Do sections 1 to 4, 10 and 11 for every new version. The rest is for bigger changes, or when something acts strangely.

"It says" means you hear it spoken. There are two logs, and they cover different things:
- **The app's log** (press and hold the icon > Settings > View or clear the log, then Share to send it) lists everything the phone heard and what it did with it. Turn it on
  before you start: **Keep a log of what was heard and done**.
- **The server log** (voicetasker_server.log on the PC) lists only what reached the PC, which is mostly play requests. The app answers
  "list commands" and words it does not understand by itself. Pause, next, volume and the other controls are done on the phone, so they are NOT in it, unless
  Playback controls is set to go through the PC.

A third file, Tasker/voicetasker.log on the phone, also has only what went to the PC. For problems, share the app's log.
"Reading the logs" in TROUBLESHOOTING.md shows how the entries match up.

So to test Tasker, Tailscale or the server, use a play request. "Pause" works even when all three are off.

## Music for testing

Fill these in with things from your own library, then use them wherever the tests say ARTIST, SONG and so on.
Words in capitals are only placeholders. For "play SONG by ARTIST" say "play louise by bonnie raitt", not "play song louise". Saying
"song" or "album" asks for that kind only, so an album is not found as a song.

    ARTIST:   ______________   (one you own)
    SONG:     ______________   (a song by that artist)
    ALBUM:    ______________   (an album by that artist)
    PLAYLIST: ______________
    A song with "by" in its title (Stand By Me, for example): ______________   (skip those tests if you have none)
    A name with "&" in it (Simon & Garfunkel, for example): ______________   (skip if none)
    A name that does not exist: zzzz

Setup details: date ________  phone ________  app version ____ (the "opened" line in the app's log, or the top of Help)
server version ____ (the "listening" line in the server log)  Playback controls set to ________

The first two parts of the version numbers should match: app 1.12.6 goes with server 1.12.

---------------------------------------------------------------------------------------------------

## 1. Quick checks that everything is connected

- [ ] The server log shows "Connected to Plex server" and "voicetasker_server 1.x listening on ..." with the time of the last
      restart. If it says only "Listening on port 5055", an old server file is running.
- [ ] In a browser on the PC:  http://TAILSCALE-ADDRESS:5055/link?key=YOURKEY&q=play+ARTIST
      (type http, not https; https gives a "secure connection" error)
      gives a link starting https://listen.plex.tv/ (a phone browser may refuse this address even when voice commands work)
- [ ] The same with a wrong key says "The voice key is wrong..." and the server log has a "Rejected" line.
- [ ] The Voice Tasker settings show the right PC address and voice key (use "Show the voice key").
- [ ] With the address box in the settings emptied, "play ARTIST" says "Enter your PC address and voice key in the Voice Tasker settings."
      The same with only the voice key emptied. Fill them in again.

## 2. The app by itself

- [ ] Tap the icon. You hear the listening sound you chose, with nothing spoken first. It listens.
- [ ] Say "play SONG by ARTIST". The song starts and a voice says "Playing SONG by ARTIST".
- [ ] Open it and say nothing. It says "Try again." and shows "Didn't catch that" up to two times, then says "I didn't hear anything" and closes by itself, with no tone
      (the message shows a number; note it).
- [ ] Only after a fresh install: the first run asks for the microphone. Allow it and listening starts.
- [ ] Only after a fresh install: deny the microphone once. It tells you the permission is needed and closes.
- [ ] Press and hold the icon. A "Settings" entry appears and opens the settings screen.
- [ ] In the settings, tap Help. It shows the commands, you can scroll to the end, and the back arrow closes it.
- [ ] Open the app, wait for the beep, and say "quit". Just the closing sound, no message, and nothing is sent to
      Tasker. Try "cancel" and "never mind" too. If it does not close, note what the "Heard: ..." message showed.
- [ ] Open the app and say nothing until it says "Try again.", then say "quit" after the beep. It closes.
      Said while the app is still talking, "quit" is missed. That is expected: it cannot listen while it talks.
- [ ] Open the app, wait two seconds and tap the screen. It closes.

## 3. Playing music

- [ ] play SONG by ARTIST
- [ ] play ALBUM by ARTIST
- [ ] play ARTIST (also "play some ARTIST" and "play music by ARTIST")
- [ ] play PLAYLIST
- [ ] shuffle ARTIST, then look at the queue in Plexamp: is it in random order? The same with shuffle PLAYLIST.
      If not, use the other way of shuffling. In PowerShell on the PC: `setx SHUFFLE_PLAYLIST 1`, then restart_server.ps1, and try again.
      The server then makes a shuffled Plex playlist called "Voice Shuffle" and plays that. See "Environment variables" in SERVER.md.
- [ ] "play ARTIST shuffle" (shuffle can go anywhere)
- [ ] Saying what it is first: "play the album ALBUM", "play the song SONG", "play playlist PLAYLIST", "play artist ARTIST"
- [ ] A name with a symbol you say as a word: "play simon and garfunkel" finds "Simon & Garfunkel", and "play earth wind and fire" finds
      "Earth, Wind & Fire". Use any name you own that has "&" in it.
- [ ] The song with "by" in the title, said with its artist ("play stand by me by ben e king")
- [ ] An artist with a number in the name ("play 10,000 maniacs"), if you have one
- [ ] A title with a small word left out or changed ("play beauty and the ruin" for "The Beauty in the Ruin")
- [ ] A foreign title, with its artist. Example: *Concert Privé* by Lana Del Rey. Try the French way, "kon-SEHR pree-VAY", and the English
      way, "KON-sert PRIV" (rhymes with "give"). Both should play it, even if one word is misheard.
- [ ] The whole "Playing SONG by ARTIST" is heard, not cut off when Plexamp starts.
- [ ] Every time it says what it found, and the server log says link for track/album/artist/playlist

## 4. Controls

### On the phone (the default)

Set Playback controls to "Always on the phone" and start an album. The app's log says "done on the phone" for each one.
- [ ] pause, then resume. It answers in about a second and keeps your place.
- [ ] "pause the music", "resume music", "keep playing", "play music" (that last one resumes)
- [ ] stop, then resume: carries on from the same place. On the phone, stop is the same as pause.
- [ ] next, skip, "skip this song", "next song"
- [ ] Halfway through the third song of an album: "previous" and "go back" go to the song before, not the start of this one.
- [ ] "previous" within the first few seconds of a song: may go back two songs. Known; note what it did.
- [ ] "start over", "restart", "play it again": the same song from the beginning.
- [ ] louder and quieter several times. Each step is about 10 percent of the phone's own volume, and it says the new volume.
- [ ] "turn it up", "turn it down", "a little louder", "lower the volume", "lower the music", "raise the music", "volume up", "volume down"
- [ ] volume 50, "set the volume to 70", "volume to 40 percent", "volume fifty", "volume twenty five"
- [ ] "volume max" and volume 150 (both become 100). Loud: take off headphones and hearing aids first.
- [ ] volume 0 or "volume zero": silent. The spoken answers are silent too, so use the volume buttons to turn it back up.
- [ ] Turn Tailscale off on the phone: pause, next and volume 40 still work. "play ARTIST" says "Tailscale is off. Turn it on and try
      again." within a second or two. Turn Tailscale back on.
- [ ] list commands, "list cmds", help and "what can I say" speak a short list, and then it listens one more time. Say "pause" after the beep.
- [ ] list commands, then say nothing: it closes with the closing tone.
- [ ] "volume" alone says "Say volume and a number." and listens again. "volume loud" says it did not understand, and listens again.

### Through the PC

Only if you use this setting. Set Playback controls to "Always through the PC", with the phone on Wi-Fi and music playing.
- [ ] pause, resume, next, previous, start over. The server log has a line for each.
- [ ] louder, quieter, volume 40: Plexamp's own volume changes, not the phone's.
- [ ] stop, then resume. Stop ends the queue here, so resume does nothing.
- [ ] "previous" within the first few seconds of a song: goes back one song, not two.
- [ ] With Plexamp closed on the phone: pause says "Plexamp isn't answering" within about 10 seconds. Nothing crashes.
- [ ] Set to Automatic, Wi-Fi on: the server log has a line for "next". Wi-Fi off: it has none, and the app's log says "done on the phone".
- [ ] Set Playback controls back to "Always on the phone".

## 5. Wording the way a person really talks

None of these should need exact phrases:
- [ ] "please play SONG by ARTIST"
- [ ] "can you play SONG by ARTIST", "could you please play ..."
- [ ] "I want to hear ARTIST", "I'd like to listen to ARTIST", "put on ARTIST"
- [ ] "play me some ARTIST"
- [ ] "pause please", "stop the music please", "next one", "turn the volume down"
- [ ] A bare "play" or "shuffle" says "Play what?" and listens again.

## 6. Mistakes people make

Write down what you heard and what played.
- [ ] A word with no command ("ARTIST" alone, or "boo"): says "I didn't understand. Say play and a name, or list commands." and
      listens one more time. Say another word it does not know: "I still didn't understand", and it closes.
- [ ] "play ARTIST SONG" and "play ARTIST's ALBUM" (artist first, no "by"): plays that song or album.
- [ ] The right title with a slightly wrong artist: plays the right one. Example: say "play taking my seat by alexis cold". The correct
      command is "play taking my seat by alexis cole".
- [ ] A song name only ("play SONG"): plays a song with exactly that title, not an artist who has the word in their name.
- [ ] A song and an album with the same name: "play NAME" gives the album, "play the song NAME" gives the song.
- [ ] The right song with the wrong artist: says "Couldn't find ...".
- [ ] An artist's name with one letter wrong. This cannot be tested by voice, because the wrong spelling sounds the same. Use the browser
      address from section 1, for example with q=play+natalie+marchant (for Natalie Merchant). It gives a link, not "Couldn't find".
- [ ] Something you don't own ("play zzzz", "play playlist zzzz"): says "Couldn't find ...".
- [ ] A number said in words ("ten thousand maniacs"): should work (speech recognition normally writes it as
      10,000). If one is not found, look in the server log for how it was written and add an alias (no restart needed).
- [ ] Pausing in the middle of a sentence ("play louise" ... three seconds ... "by bonnie raitt"): it may only hear "play louise".
- [ ] Starting to talk before the beep: the first words can be lost. Note how it sounds.
- [ ] Talking quietly or from across the room.
- [ ] Two commands in one sentence ("pause and then next"): refused. One at a time works.
- [ ] A TV or radio talking while it listens and you say nothing: nothing starts by accident.

## 7. Settings

- [ ] Tap each sound and each loudness, also the one already chosen: you hear it at once. Save, open the app: it uses the one you chose.
- [ ] Change the voice opens the phone's text-to-speech settings. After choosing another voice, "pause" (the app) and "play ARTIST" (Tasker) both
      use it.

- [ ] With music playing, open the app and say nothing. The music stays paused through every "Try again.", and comes back when the app closes.
- [ ] Turn off "Speak messages and replies": "Paused" and "Try again" are shown, not spoken. Turn it on again.
- [ ] Turn off "Show what it heard", then back on. The "Heard: ..." message appears or not.
- [ ] Clear the box for "How long to wait after you stop talking", or type 99, and tap Save. It goes back to 2.0 and a message says so.
- [ ] Type the PC address as http://100.x.y.z:5055/ and save: it is shortened to 100.x.y.z.
- [ ] Turn on the log and give two commands. "View or clear the log" shows them, newest first, in the phone's light or dark colors.
      Share it first if it has results you want to keep, then tap Clear and it is empty.
- [ ] Tasker/voicetasker.log on the phone also has a line for each command that went to the PC. Controls done on the phone are only in the
      app's log. Turn the log off: no new lines, and commands still work. Turn it on again for the rest.
- [ ] Turn off Tailscale with the log on, then "play ARTIST": the app's log says "not sent: Tailscale is off", and Tasker/voicetasker.log
      gets no line. Turn Tailscale on again.
- [ ] Log size limit: in Tasker, open Voice Tasker Task, temporarily change 200000 to 200, and give a few play requests. The file starts again
      and voicetasker-old.log appears. (Check that the Test File action says Type: Size.) Only one old file is kept: the next time, it is replaced.
      Put 200000 back.
- [ ] "Restore defaults" puts everything back, but keeps the PC address and voice key. Settings are still there after closing and reopening the app, and after a restart.

## 8. Using the app and phone in awkward ways

Where something is switched off or mistyped here, say "play ARTIST" to test it.
- [ ] Press Back while it is listening: closes quietly, nothing is sent, music volume returns to normal.
- [ ] Tap the icon twice quickly: it takes one command.
- [ ] "Hey Google, open Voice Tasker" again while it is still listening: it starts over and listens.
- [ ] Say it three times in a row, finishing a command each time: it opens every time.
- [ ] Press Home or switch apps while listening: nothing stuck on screen, it ends within about a minute.
- [ ] Rotate the phone while listening: no crash.
- [ ] A call, alarm or notification sound while listening: no crash.
- [ ] Switch the Tasker profile off and say "play ARTIST": the app listens, nothing happens. Switch it back on.
- [ ] Mistype one letter of the profile's Action text: same result. Fix it.
- [ ] Leave :5055 out of the first HTTP Request address: "Plex server not reachable. Is Tailscale on?" Put it back.
- [ ] Wrong capital letter in the voice key (app settings): "The voice key is wrong ..." Put it back.
- [ ] Wrong PC address in the app settings: "Plex server not reachable ..." Put it back.
- [ ] Phone muted: no voice, but the music still starts.
- [ ] Press play on Voice Tasker Task in Tasker directly: an error about %text. That is expected.

## 9. When things are down

Use "play ARTIST" for these. After each one, put it back and check that "play ARTIST" works again straight away.
- [ ] Tailscale off on the phone: "Tailscale is off. Turn it on and try again." right away. Pause and next still work.
- [ ] Server stopped on the PC, Tailscale on: "Plex server not reachable. Is Tailscale on?" Start it again.
- [ ] Plex Media Server stopped: a spoken error or "Couldn't find"; the server keeps running and works again when Plex is back.
- [ ] Nothing used for 15 minutes or more (the PC's disks may have stopped spinning): the first command still works,
      maybe a little slowly.
- [ ] PC restarted: right after the restart the phone says "not reachable" until the server log shows "listening". Note how long that took.
- [ ] Phone restarted: "play ARTIST" works without opening Tasker first.
- [ ] On home Wi-Fi, on mobile data, and right after switching between them.
- [ ] Only if your PC sleeps: a sleeping PC cannot be woken by this, so the first command fails with "not reachable". Wake the PC
      and it works again.

## 10. Hearing it and being heard

- [ ] Music from the phone speaker: the music gets quieter while listening and the command is understood.
- [ ] Music through hearing aids or other Bluetooth: understood? If not, note the number in "I didn't hear anything (n)".
- [ ] The same with Bluetooth off, if that failed.
- [ ] A noisy place (tap running, fan, traffic): understood or a clear retry, never a wrong song.

## 11. Gemini and the lock screen

- [ ] Unlocked: "Hey Google" or "OK Google" (either works), then "open Voice Tasker" opens it and it beeps. Gemini may still be talking when it beeps: if so,
      does it get your command right?
- [ ] With music playing, the same. Note anything that opens instead.
- [ ] Locked, not in a trusted place: Gemini asks you to unlock (normal).

### In the car

Set up while parked: Playback controls on "Always on the phone", the app's log on, the car added as a trusted device
(LOCK-SCREEN.md). Do the first run parked too. While driving, only speak; read the log and write notes after you stop.
- [ ] Get in, let the car's Bluetooth connect, unlock the phone once and leave it on the home screen.
- [ ] "Hey Google, open Voice Tasker" opens it with no unlock request. If Gemini refuses, look (parked) and write down: home screen
      or lock screen? Is the unlock icon on the lock screen? How long since you last unlocked it? (Extend Unlock ends after 4 hours.)
- [ ] Beep, command and reply are all audible on the car's Bluetooth. Is the listening sound loud enough, not too loud, and easy to tell from Google's?
- [ ] Open it twice in a row. No old message is on the screen when it beeps the second time. If a popup stays, take a screenshot (parked).
- [ ] play SONG by ARTIST, shuffle ARTIST, play PLAYLIST
- [ ] pause, resume, next, previous, louder, quieter, volume 40
- [ ] Open it by accident, then say "quit" after the beep.
- [ ] Say ten commands as soon as the listening sound ends. How often does it miss the first word, or say "Try again."?
- [ ] The same commands at road speed. The app's log shows afterwards what it heard for each one.
- [ ] After about 30 minutes, "Hey Google, open Voice Tasker" still opens it without an unlock request.

## 12. The PC side

- [ ] install_server.ps1 on a PC (or after deleting the "Voice Tasker Server" scheduled task): it finishes, prints the voice key and
      address, and the server answers.
- [ ] restart_server.ps1 after changing something: the server log shows a fresh start with the version.
- [ ] Only if you use the optional BIND_ADDRESS setting ("Who can connect" in SERVER.md); otherwise skip this and the next one. After setting
      it to the PC's Tailscale address: the phone still works over Tailscale; the PC's ordinary home-network
      address no longer answers; 127.0.0.1 no longer answers.
- [ ] Only with BIND_ADDRESS set: stop Tailscale on the PC, then start the server: the server log says it cannot listen and retries; start Tailscale and it comes up.
- [ ] The scheduled task starts the server by itself: after signing in to Windows if its trigger is "At log on", or after a
      restart, before anyone signs in, if it is "At startup".

## 13. Installing and updating

- [ ] With Android Studio: follow "Build and install" in BUILDING.md. The app opens on the phone.
- [ ] Without Android Studio: install the release APK on a phone from the GitHub release page (use "Install anyway" if Play Protect warns).
- [ ] Install a newer build over the old one: no uninstall needed, the PC address and voice key are still there, and Tasker still
      works. (Uninstalling first erases the address and key.)
- [ ] After a fresh install, enter the PC address and key and tap Save. Playback controls shows "Always on the phone".
- [ ] Follow "Updating" in INSTALL.md: the server log and the app's log show the new version, and your aliases still work.
- [ ] After updating from 1.10 or earlier: Task Scheduler has "Voice Tasker Server" and no "Plex Voice", and it starts by itself after a restart.
- [ ] Import tasker/Voice_Tasker_Profile.prf.xml on a phone that has not used the project; a command works
      without typing anything in Tasker.
- [ ] Import it on a phone that has the old profile, after deleting the old one: "play ARTIST" adds one line to the server log, not two.
- [ ] Follow INSTALL.md from the top as if you'd never seen it (better: have someone else try). Write down every unclear step.

---------------------------------------------------------------------------------------------------

## Problems found

(What failed, what you saw, the exact message or number, and the matching lines from the app's log and voicetasker_server.log.)
