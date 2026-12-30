# Voice Tasker settings

**Tap** the Voice Tasker icon to listen for a command. **Press and hold** the icon and choose **Settings**
to open this screen. (Android shows a small menu when you hold an icon; the menu entry opens the settings.)

Changes are saved when you leave the screen or tap Save, and apply the next time you open Voice Tasker. "Restore defaults"
puts everything back except the server address and voice key, which are kept. **Help** (also in the menu you get by holding the icon) shows a short summary of what you can say and what to check when something fails.

## Playback controls: on the phone or through the PC

This covers pause, resume, stop, next, previous, start over and volume. Play requests always go to the PC, which searches your music.

| Choice | What happens |
|---|---|
| **Always on the phone** (default) | The app does them itself, like the buttons on a Bluetooth headset. Quick, and works with any connection or none. |
| **Automatic** | Through the PC on Wi-Fi, on the phone the rest of the time, such as in the car. |
| **Always through the PC** | The way it worked before version 1.8. Needs Wi-Fi. |

**Why this exists.** To be controlled by the PC, Plexamp keeps a connection open (port 32500) on the phone. It closes it when the phone is on
mobile data, and there is no known setting to change that. Playing music on mobile data is not affected.

**What is different on the phone:**
- Volume is the phone's own media volume, not Plexamp's, so "volume 40" can sound different from the same command through the PC.
- The button presses go to whichever app played last, so if that was a podcast app, "next" goes there.
- "stop" pauses, so "resume" continues from the same place.
- "previous" is sent twice, because one press only restarts the song. In the first few seconds of a song that can go back two songs.
- The app speaks the reply itself. With "Speak messages and replies" off, it shows the reply instead.
- If no PC address is entered, the default is Automatic, which then sends everything to Tasker, so your own Tasker tasks get every command.

Version 1.8 started with Automatic. A choice already saved on your phone is kept when you update.

## The settings

| Setting | What it does | Default |
|---|---|---|
| Playback controls | Who does pause, next, volume and so on. See above. | Always on the phone |
| Sound when it starts listening | Ding, two soft notes, a low note or a short tap. Tap one to hear it. The closing sound is the same kind, but lower (two soft notes: falling). | Ding |
| How loud the sound is | Soft, medium or loud. It also follows the media volume, so choose it with the volume where you usually have it. | Medium |
| How long to wait after you stop talking (seconds) | Meant to let you pause in the middle of a sentence. Android treats it as a hint, and many phones ignore it. 1 to 5. | 2.0 |
| Pause the music while listening | Keeps the music paused until the app is finished, so that it can hear you. With this off, music can come back between two tries. | on |
| Speak messages and replies | "Try again.", "Paused" and other things the app says itself. When off, they are shown on the screen. Replies from the PC are spoken by Tasker and are not affected. | on |
| Change the voice (button) | Opens the phone's own text-to-speech settings: tap the gear next to the engine, then **Install voice data**, then your language, and tap a voice to hear and choose it. (On a Pixel 10; other phones may differ.) **Amplify speech volume** on the same screen makes the replies louder. The app and Tasker both use that voice. Gemini's voices are its own, and other apps cannot use them. | |
| Show what it heard | A short message with the words it recognized. Useful for testing, and for seeing why something went wrong. | on |
| Your PC's Tailscale address | Where the phone finds the PC, such as `100.x.y.z`. "http://" and the port are removed if you type them. Leave empty if you do not use the Plex server. | empty |
| Voice key | The same text as VOICE_KEY on the PC. Hidden unless you turn on "Show the voice key". | empty |
| Keep a log of what was heard and done | See below. | off |

A number that is empty or out of range goes back to its default when you tap Save, and the app tells you.

## The log

With the log on there are two:
- **In the app:** what it heard, error codes, how it closed, whether the phone was on Wi-Fi, and what it did. Tap **View or clear the log**. The
  newest entry is at the top, and Share sends it to an email or a file. It keeps itself to about 100 KB, so you never have to clear it.
- **On the phone, written by Tasker:** `Tasker/voicetasker.log`, the commands sent to the PC and its replies. You can delete this file, or
  lines in it, at any time; Tasker starts a new one. Its colors depend on the app you open it with.

## Limits

- It takes one command, then closes. Open it again for the next one. (Versions 1.4 to 1.9 could keep listening. That was removed in 1.10,
  because music apps pause whenever the phone listens.)
- If the screen locks or you switch to another app while it listens, the command is lost.
- If you start speaking before the beep, the first words can be lost.
