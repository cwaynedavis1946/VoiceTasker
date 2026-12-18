# Installation guide

Do the parts in order. Allow about 30 minutes.

## What you need first

- A PC (these steps are for Windows) running Plex Media Server with a music library.
- An Android phone with **Plexamp**, **Tasker** and **Tailscale** installed.
- Python 3 on the PC ([python.org/downloads](https://www.python.org/downloads/); on Windows
  keep the "py launcher" option ticked).

## Part 1: Connect the phone and PC with Tailscale

1. Install Tailscale on the PC and on the phone and sign in to the same account on both.
2. On the PC, run `tailscale ip -4` in a terminal (or look in the Tailscale app). You get an
   address like `100.x.y.z`. Write it down. It is your **PC Tailscale IP**.

## Part 2: Set up the server on the PC

1. Create a folder, for example `C:\plexvoice`, and copy the files from this repository's
   `server/` folder into it (`plex_voice.py`, `requirements.txt`).
2. Open PowerShell in that folder and install the two libraries:

   ```
   py -m pip install -r requirements.txt
   ```

3. **Get your Plex token.** Sign in to Plex Web, open any item in your library, choose
   **... > Get Info > View XML**, and look in the address bar for `X-Plex-Token=...`. Copy the
   value after the equals sign. This is a password for your Plex account: keep it private.
4. **Make up a voice key**, a long random password the phone will send. In PowerShell:

   ```
   py -c "import secrets; print(secrets.token_urlsafe(24))"
   ```

5. Save both as Windows environment variables (replace the placeholders):

   ```
   setx PLEX_TOKEN "your-plex-token"
   setx VOICE_KEY "your-voice-key"
   ```

   If your music library is not called "Music", also run `setx PLEX_MUSIC "Your Library Name"`.
   Then **close PowerShell and open a new one** (setx only affects new windows).
6. Start the server to test it:

   ```
   cd C:\plexvoice
   py plex_voice.py
   ```

   You should see "Connected to Plex server ..." and "Listening on port 5055". If Windows asks
   about firewall access, allow it.
7. Test it in a browser on the PC (use your real voice key):

   ```
   http://127.0.0.1:5055/link?key=YOUR_VOICE_KEY&q=play+radiohead
   ```

   You should see a link starting with `https://listen.plex.tv/`, or a message like
   `Couldn't find 'radiohead'`. Either means the server works.
8. Make it start automatically at log-on: see **Start automatically** in
   [SERVER.md](SERVER.md).

## Part 3: Install the app on the phone

Choose one:

- **Download (easiest):** open this repository's **Releases** page on your phone, download
  `VoiceTasker.apk`, open it, and allow "install unknown apps" for your browser or Files app when
  asked. Play Protect may warn about an unrecognized app; the full source is in this repository.
- **Build it yourself:** follow [BUILDING.md](BUILDING.md). Do this if you want the optional token.

The app appears as **Voice Tasker** with a microphone icon. Drag it to your home screen.

## Part 4: Set up Tasker

Follow [TASKER.md](TASKER.md). It creates one profile and one task, and includes the error
messages ("Couldn't find...", "Plex server not reachable. Is Tailscale on?").

On the phone, also set Tasker's battery usage to **Unrestricted** (Android Settings > Apps >
Tasker > Battery), or Android may stop it from receiving the app's message.

## Part 5: Test

1. Make sure Tailscale is connected on the phone.
2. Tap **Voice Tasker** and say "play radiohead" (or any artist you own). Plexamp should start.
3. Say "play zzzz". You should hear "Couldn't find 'zzzz'".
4. Turn Tailscale off and say anything. You should hear "Plex server not reachable. Is
   Tailscale on?"

If something fails, see [TROUBLESHOOTING.md](TROUBLESHOOTING.md).
