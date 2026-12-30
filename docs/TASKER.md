# Tasker setup

You need one **profile** (it waits for the Voice Tasker app's message) and one **task** (the actions that send what you said to
the server and then play, speak or open the result). There are two ways to get them. **Pick one:**

- **Option A: import** the ready-made profile (about 5 minutes, recommended).
- **Option B: build it by hand** (about 20 minutes, written for people new to Tasker).

Menu names differ slightly between Tasker versions.

**Before you start:** finish Parts 1 to 3 of INSTALL.md. Your PC's address and voice key must be in the Voice Tasker settings on the
phone (press and hold its icon, **Settings**, **Plex server**). That is the only place they are kept. The app sends them to Tasker with
each command, so you never type them into Tasker.

The app and the server do all the understanding (controls, "list commands", natural wording, play requests). Tasker only passes the
words along and acts on the answer, so you never need to edit Tasker when new phrases are added.

---

## Option A: Import the profile (then skip to "Test it")

`tasker/Voice_Tasker_Profile.prf.xml` in this repository contains the finished profile **and** its task, `Voice Tasker Task`.

**Replacing an older version? Delete the old one first**, or both will answer and every command runs twice: in the **Profiles** tab
press and hold `Voice Tasker Profile` and delete it, then do the same with `Voice Tasker Task` in the **Tasks** tab. Before version 1.11 they
were called `Handle Voice Profile` and `Handle Voice`.

1. Copy the file to your phone.
2. In Tasker, open the **Profiles** tab and look for **Import** in its menu (the three dots, or press and hold the Profiles tab
   name). Choose **Import Profile** and pick the file. You can also open the file with Tasker from your file manager.
3. Make sure the imported profile is switched **on** in the Profiles tab. Nothing else needs editing.
4. Open the **Tasks** tab, tap `Voice Tasker Task`, and check that the **Test File** action says Type: **Size**. If not, choose Size. (It only
   affects the size limit of the optional test log.)

**Optional token check (only if you built the app with `voicetasker.token`, see BUILDING.md).** The import does not include it.
To add it, open `Voice Tasker Task` and add these three actions, then press and hold each one and drag them to the **very
top** of the list:
- **Task > If**, condition `%token` **Doesn't Equal** *your token string*
- **Task > Stop**
- **Task > End If**

Skip this if the app was built without a token; the check would stop every command.

---

## Option B: Build the profile and task by hand

**Skip this whole section if you imported the profile in Option A.**

### Tasker basics you need

- **Tasker has no Save button.** When you finish editing something, tap the **back arrow** at the top left. That keeps what you
  typed. Tap back again to leave the screen.
- **Adding an action:** open a task, tap the **+** at the bottom right, pick a category, pick the action, fill in the fields, then
  tap the **back arrow** (top left). The action appears in the list.
- **Editing an action:** tap it. **Reordering:** press and hold, then drag. **Deleting:** press and hold and drag it to the bin,
  or swipe it away.
- **Variables** start with `%`. Names with at least one **capital letter** (like `%DATE`) are *global*; all-lowercase ones
  (like `%text`) exist only inside one run.
- **Conditions** (used by If and Else If) have three parts: a left value, a middle button that opens a list of operators (choose
  the one named in these steps), and a right value.
- The magnifier icon beside a field lists variables you can insert. You can also just type them.

### B1. Create the profile

1. Go to the **Profiles** tab, tap **+**.
2. Choose **Event**, then **System**, then **Intent Received**.
3. **Action:** `io.github.cwaynedavis.voicetasker.VOICE_COMMAND`
   Type it exactly, including capitals and dots. Leave **Cat**, **Scheme**, **Mime Type**, **Data** and the rest empty. Tap
   the **back arrow**.
4. Tasker asks which task to link: tap **New Task**, name it `Voice Tasker Task`, tap the **checkmark**. You are now inside the task
   with an empty action list.

### B2. Add the actions

Add these **in order**. Each one: tap **+**, choose the category and action named, fill the fields, tap the **back arrow**. The
addresses use what the app sends (`%server_address` and `%server_key`). Leave any field not mentioned at its default.

**A. Optional token check** (skip unless you built the app with a token)
- **Task > If**, condition: `%token` **Doesn't Equal** *your token string*.
- **Task > Stop**.
- **Task > End If**.

**B. Prepare the text**
1. **Variables > Variable Convert.** Name `%text`, Function **Lower Case**.
2. **Variables > Variable Set.** Name `%voiceq`, To `%text`.
3. **Variables > Variable Search Replace.** Variable `%voiceq`, Search: one **space** character, tick **Replace Matches**,
   Replace With `+`. (This turns spaces into plus signs for the address.)

**Address and key.** The app sends these. If one is missing, say so and stop:

```
Task > If          %server_address   Isn't Set
    Alert > Say    Enter your PC address and voice key in the Voice Tasker settings.
    Task > Stop
Task > End If
Task > If          %server_key   Isn't Set
    Alert > Say    Enter your PC address and voice key in the Voice Tasker settings.
    Task > Stop
Task > End If
```

**C. Send it to the server**
1. **Variables > Variable Clear.** Name `%http_response_code`.
2. **Variables > Variable Clear.** Name `%http_data`.
3. **Net > HTTP Request.** Method **GET**, URL `http://%server_address:5055/link?key=%server_key&q=%voiceq`, Timeout `20`, tick
   **Continue Task After Error**. **Do not leave out `:5055`.**

**Test log (optional).** It writes only when the switch in the app's settings is on. Tick **Continue Task After Error** on every
File action, so that a problem with the log never stops a command:

```
Task > If          %test_log  Matches Regex  1
    Variables > Variable Set     Name %log_size   To 0
    File > Test File             Type Size, Data Tasker/voicetasker.log, Store Result In %log_size
    Task > If      %log_size  >  200000
        File > Copy File         From Tasker/voicetasker.log   To Tasker/voicetasker-old.log
        File > Write File        File Tasker/voicetasker.log   Append OFF, Add Newline on
                                 Text %DATE %TIME | log restarted, older lines are in voicetasker-old.log
    Task > End If
    File > Write File            File Tasker/voicetasker.log   Append ON, Add Newline on
                                 Text %DATE %TIME | heard: %text | code: %http_response_code | reply: %http_data
Task > End If
```

**D. Act on the answer.** Add these in this exact order (the indentation is only for reading):

```
Task > If        %http_response_code  Matches Regex  2\d\d
    Task > If    %http_data  Matches Regex  https://listen\.plex\.tv/\S+
        Net > Browse URL     URL: %http_data
        Net > HTTP Request   GET  http://%server_address:5055/said?key=%server_key   (Timeout 5, tick Continue Task After Error)
        Task > If            %http_response_code  Matches Regex  200
            Alert > Say      %http_data      (untick Respect Audio Focus, or Plexamp cuts it off)
        Task > End If
    Task > Else
        Alert > Say          %http_data
    Task > End If
Task > Else If   %http_response_code  Matches Regex  [45]\d\d
    Alert > Say   %http_data
Task > Else
    Alert > Say   Plex server not reachable. Is Tailscale on?
Task > End If
```

What it does: when the server finds music it sends a link; Tasker opens it in Plexamp and then asks the server for the sentence
to speak ("Playing Louise by Bonnie Raitt"). When the server did a control (pause, volume, next) or has something to say (the
command list, "Couldn't find ...", "I didn't understand ..."), Tasker simply speaks what the server sent. Anything else,
including no connection at all, gets the Tailscale reminder. Only one branch runs. Make sure no stray actions sit outside
these blocks. Tap the **back arrow** to leave the task, and make sure the profile's toggle on the **Profiles** tab is **on**.

---

## Test it

Tap **Voice Tasker**, wait for the beep, and say "play" plus an artist you own.

Do not test by pressing the play triangle on `Voice Tasker Task` in Tasker. Nothing gives it the words that way, and it stops with an error
such as "Variable Convert: %text has no value".

## If it fails, look at the logs

**The server log first.** voicetasker_server.log on the PC shows every request with the complete words that were heard and what the server
did with them. Tasker's own Run Log shortens long text, so the server log is the best place to see exactly what was said.

**Tasker's Run Log.** It lists every action Tasker ran and whether it worked.
1. On Tasker's main screen tap the **three-dot menu** at the top right, then **More**, then **Run Log** (on some versions it is
   directly in the menu). Scroll to the bottom for the newest entries.
2. Find `Voice Tasker Task` and look at what ran, in order:
   - **The task is missing from the log:** the Intent Received profile did not fire. Check the Action text, that the profile is on,
     that Voice Tasker is installed, and Tasker's battery setting.
   - **It stops at HTTP Request:** the request failed. See the table below.
   - **It reaches the Say actions:** the request finished. Add a temporary **Flash** with
     `code=%http_response_code data=%http_data` right after the first HTTP Request to see what came back.

**A test log on the phone (optional, for testing).** In the Voice Tasker settings, turn on **Keep a log of what was heard and done**. Every
command sent to the PC then adds a line to `Tasker/voicetasker.log` on the phone, with the full text of what was heard, the server's code and its
reply. Open it with a file manager. Tasker may ask for file access the first time. A code shown as `%http_response_code` means
the PC did not answer at all. When the file passes about 200 KB it is copied to `voicetasker-old.log` (replacing the earlier
copy) and started again, so the two never grow much beyond 400 KB together. The voice key is never written to it.
Commands the app handles itself, such as "quit" and playback controls done on the phone, never reach Tasker and are not in this log. They
are in the app's own log (see SETTINGS.md). You can delete the file at any time; Tasker starts a new one.

| What you see or did | What it means |
|---|---|
| "Variable Convert ... %text has no value" | You ran `Voice Tasker Task` directly. Test with the app as described above. |
| Left off `:5055` in the URL | The request goes to port 80, where nothing listens. HTTP Request fails with a connection error, `%http_response_code` stays empty, and you hear "Plex server not reachable". Fix the URL. |
| PC address empty or wrong in the app's settings, Tailscale off, PC asleep or server not running | Same as above. Open the same address in the phone's browser to confirm. |
| Wrong voice key | The server answers 403 with a short message, and you hear "The voice key is wrong. Check it in the Voice Tasker settings and on the PC." Turn on **Show the voice key** there to compare. |
| Every command happens twice (skips two songs, speaks twice) | Two copies of the profile are on. Delete the older one. |
| A typo in a regex | The If branch is skipped and the Else branch runs. Retype the condition. |
| Timeout too short | A slow first request is cut off. Use 20. |

To test the address outside Tasker, put this in the phone's browser (real values here, not variables):
`http://YOUR-PC-TAILSCALE-IP:5055/link?key=YOUR_KEY&q=play+something`.
You should see a `https://listen.plex.tv/...` link, or a sentence such as "Couldn't find ...".

## Using Voice Tasker without Plex

The app just broadcasts `%text` (and `%token` if built with one). Make your own task for any voice command, for example **If**
`%text` **Matches** `*flashlight*` then your action.
