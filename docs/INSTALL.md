# Installation guide

Do the parts in order, from top to bottom. Allow about 45 minutes. Already have it? See "Updating" at the end. To remove an
earlier installation first, see UNINSTALL.md.

Where a step gives a command, open **PowerShell** (press the Windows key, type `powershell`, press Enter), paste the command and
press Enter.

## What you need first

- A Windows PC running Plex Media Server with a music library.
- An Android phone with **Plexamp** (signed in), **Tasker** and **Tailscale** installed from the Play Store.
- Python 3 on the PC, from https://www.python.org/downloads/. To check, run `py --version`. It should print a version number.
- This project's files on the PC. The guide assumes `C:\code\VoiceTasker`.

## Part 1: Connect the phone and PC with Tailscale

1. Install Tailscale on the PC (https://tailscale.com/download). Sign in to the same account on the PC and the phone.
2. On the phone, open Tailscale and check that it says **Connected** and lists your PC. It has to be connected every time you
   use Voice Tasker. To keep it on, find Tailscale in the phone's VPN settings and turn on **Always-on VPN**.
3. On the PC, run `tailscale ip -4`. It prints an address like `100.x.y.z`. This is **your PC's Tailscale address**.

Another VPN can get in the way. Android runs only one VPN at a time, and one on the PC may block Tailscale.

## Part 2: Set up the server on the PC

1. Make a folder `C:\VoiceTaskerServer` and copy everything from `C:\code\VoiceTasker\server` into it.
2. Get your **Plex token**: sign in to Plex Web (https://app.plex.tv), open any album or song in your library, choose
   **... > Get Info > View XML**, and copy the value after `X-Plex-Token=` at the end of the page's **address** (it is not in the page itself). It can be different
   each time you sign in; an older one normally keeps working until you sign that session out. It is a password for your
   Plex account, so keep it private.
3. Run the install script. Use an ordinary PowerShell window, not "Run as administrator":

   ```
   cd C:\VoiceTaskerServer
   powershell -ExecutionPolicy Bypass -File .\install_server.ps1
   ```

4. Answer its questions:

   | Question | Answer |
   |---|---|
   | Plex token | Paste the token from step 2. |
   | Voice key | Press Enter and it makes one up. This is the password the phone will send. |
   | Who may connect | Press Enter for your Tailscale address (safer). Or type `all` to let any network the PC is on reach the server. |
   | Name of your Plex music library | Press Enter if it is called Music. Otherwise type its name. |

   If you ran it before, it offers your saved answers; press Enter to keep each one.
5. Windows asks for permission once. Choose **Yes**. This creates the scheduled task "Voice Tasker Server", which starts the server
   whenever you sign in to Windows, and a firewall rule that lets in only your Tailscale devices.
6. Wait for **"The server is RUNNING"**. It reads your whole music library first, which can take a minute or two.
7. Write down the two values it prints at the end: **your PC's Tailscale address** and the **voice key**.
8. **Test it from the phone.** With Tailscale connected, open this in the phone's browser, with your PC's address:

   ```
   http://100.x.y.z:5055/said
   ```

   The right answer is **"The voice key is wrong..."**. The address has no key in it, so the server always says that; it proves the
   phone reached it. If the browser warns that the site is not secure, continue: Tailscale already encrypts the connection.
   If the page does not load, stop here and see "The phone cannot reach the server" in TROUBLESHOOTING.md.

To do this part without the script, see "Install by hand" in SERVER.md.

## Part 3: Install the app on the phone

Choose A or B. B always works.

**A. Download the APK**
1. On your phone, open this repository's **Releases** page, download `VoiceTasker.apk`, and open it.
2. Android asks you to allow installs from the app you opened it with (your browser or Files app). Allow it.
3. If **Google Play Protect** shows a warning, tap **More details**, then **Install anyway**. Do not tap the big "OK" button,
   which cancels the install.
4. If it refuses and there is no "Install anyway", pause Play Protect, install the app, and turn Play Protect back on: see "The APK
   will not install" in TROUBLESHOOTING.md. Or use option B.

**B. Build it yourself**
1. Follow "Build and install" in BUILDING.md: open `C:\code\VoiceTasker` in Android Studio, connect the phone by USB, press **Run**.
2. Come back here.

**Then, either way:**
1. The app opens by itself after a build, or tap **Voice Tasker**. Allow the **microphone** when it asks. It then listens; say
   "quit". A short tone means it closed.
2. Drag the Voice Tasker icon to your home screen if it is not there.
3. Press and hold the icon and choose **Settings**. Scroll down to **Plex server** and enter the two values from Part 2:
   - **Your PC's Tailscale address**, such as `100.x.y.z`
   - **Voice key**, exactly as printed; capitals matter. Turn on **Show the voice key** to check it. To avoid typing it, send it to
     yourself and paste it.
4. Tap **Save**. Leave the other settings alone for now; SETTINGS.md explains them.

## Part 4: Set up Tasker

1. Copy `C:\code\VoiceTasker\tasker\Voice_Tasker_Profile.prf.xml` to the phone, for example into its Download folder by USB.
2. Import it: TASKER.md, Option A. There is nothing to type in Tasker.
3. In Android's Settings > Apps > Tasker > Battery (or App battery usage), choose **Unrestricted**. Otherwise Android may stop
   Tasker from hearing the app.

## Part 5: Test

1. Check that Tailscale is connected on the phone.
2. Tap **Voice Tasker**, wait for the beep, and say "play" and an artist you own. Plexamp opens, plays, and you
   hear what was found.
3. Try "next", "pause", "resume" and "list commands" the same way, tapping the icon each time.
   The app does these on the phone, so the next step is only for people who set **Playback controls** to go through the PC. If you
   then hear "Plexamp isn't answering" while the phone is on Wi-Fi, your PC needs the phone's address. Look up the **phone's** Tailscale
   address in its Tailscale app, then in PowerShell on the PC, with that address:

   ```
   setx PLAYER_URL "http://100.x.y.z:32500"
   cd C:\VoiceTaskerServer
   powershell -ExecutionPolicy Bypass -File .\restart_server.ps1
   ```

4. Say "play zzzz". You should hear "Couldn't find 'zzzz'".
5. Turn Tailscale off on the phone and say "play" and an artist. You should hear "Tailscale is off. Turn it on and try again." Turn it back on.
6. Restart the PC, sign in, wait two minutes, and try a command. This checks that the server starts by itself.

If something fails, see TROUBLESHOOTING.md. For using it from a locked phone or in the car, see LOCK-SCREEN.md. A longer list of
tests is in TESTING.md.

## Updating

Since 1.11 the app and the server share the first two parts of the version number: app 1.12.6 goes with server 1.12. If only the last part
is new, only the app changed, and you can skip steps 2 and 3.

**From 1.11 or later**
1. App: press **Run** in Android Studio, or install the new APK. Do not uninstall first; that erases the PC address and voice key.
2. Server: copy everything from `C:\code\VoiceTasker\server` into `C:\VoiceTaskerServer`, then run restart_server.ps1 there. Your
   aliases.json is not replaced.
3. Tasker: import the profile again only if the release notes say so.

**From 1.10 or earlier.** The server was then called plex_voice.py, usually in `C:\PlexVoice`.
1. Update the app, as above.
2. Do step 1 of Part 2, then run install_server.ps1 as in step 3, and press Enter at each question to keep your answers. It copies your
   aliases.json, creates a new scheduled task that starts when the old one did, and removes the old task and firewall rule.
   If the old task had a Windows password saved with it, the new one runs only while you are signed in; see "Start automatically" in SERVER.md
   to change that.
3. In Tasker, delete **Handle Voice Profile** and the **Handle Voice** task, then do Part 4. If you skip the deleting, every command happens twice.
4. When it has worked for a while, delete `C:\PlexVoice`.
