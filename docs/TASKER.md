# Tasker setup

You will create one **profile** (it listens for the app's message) and one **task** (it asks the
server and acts on the reply). Menu names can differ slightly between Tasker versions.

## 1. Store the voice key once

Tasker variables that other tasks share must contain a **capital letter**; a lowercase name
like `%plexkey` would be local and empty. Use `%PlexKey`.

1. Create a new task named `Set Key` with one action: **Variable > Variable Set**, Name
   `%PlexKey`, To *your VOICE_KEY*.
2. Tap the play button once, then delete the task. The value stays saved in Tasker.

## 2. Create the profile

1. **Profiles** tab, **+**, **Event > System > Intent Received**.
2. **Action:** `io.github.cwaynedavis.voicetasker.VOICE_COMMAND` (exactly, including case).
   Leave Cat, Scheme, Mime Type and Data empty.
3. Go back and choose **New Task**. Name it `Handle Voice`.

## 3. Build the task

Add these actions in order. In every URL, replace `YOUR-PC-TAILSCALE-IP` with the address from
INSTALL Part 1. The spoken text arrives as `%text`.

**Optional token check.** Only if you built the app with `voicetasker.token`, add this first:
**Task > Stop**, with the condition `%token` **Doesn't Equal** *your token*. Without a token in
the build, `%token` is empty and this check would block everything, so skip it.

**Prepare the text**

1. **Variable > Variable Convert:** Name `%text`, Function **Lower Case**.
2. **Variable > Variable Set:** Name `%voiceq`, To `%text`.
3. **Variable > Variable Search Replace:** Variable `%voiceq`, Search a single space,
   Replace Matches on, Replace With `+`.

**Ask the server**

4. **Variable > Variable Clear:** Name `%http_response_code`.
5. **Variable > Variable Clear:** Name `%http_data`.
6. **Net > HTTP Request:** Method **GET**,
   URL `http://YOUR-PC-TAILSCALE-IP:5055/link?key=%PlexKey&q=%voiceq`,
   Timeout `20`, and **Continue Task After Error** ticked. (A generous timeout matters: the first request after your PC has been idle can be slow.)

**Act on the answer.** Use **Task > If**, **Else If**, **Else** and **End If**. Nested Ifs are fine.

```
If   %http_response_code  Matches Regex  2\d\d
    If   %http_data  Matches Regex  https://listen\.plex\.tv/\S+
        Browse URL  %http_data                       (Net > Browse URL)
    Else
        Say  Plex did not return a link              (Alert > Say)
    End If
Else If  %http_response_code  Matches Regex  [45]\d\d
    Say  %http_data                                  (speaks the server's message, e.g. Couldn't find ...)
Else
    Say  Plex server not reachable. Is Tailscale on?
End If
```

Why it is built this way: a good reply opens the Plex link in Plexamp; a real server error (like
"Couldn't find") speaks the server's message; anything else, including no connection at all,
falls through to the Tailscale reminder. Only one branch can run. Check the whole task for
stray leftover actions outside the If block, since those run every time.

## 4. Test

Tap Voice Tasker and say "play" plus an artist you own. To see exactly what Tasker heard while
debugging, temporarily add **Alert > Flash** with `Heard: %text`, and delete it afterward.

## Optional: pause, next and volume

The server also has a `/cmd` route for player controls. It needs the server to see your Plexamp
player (set `PLAYER_URL`, see [SERVER.md](SERVER.md)). Add this **before** step 4 (the Variable
Clear actions):

```
If   %text  Matches Regex  (pause|resume|stop|next|previous|skip|back)|volume( to)? \d+
    HTTP Request  GET  http://YOUR-PC-TAILSCALE-IP:5055/cmd?key=%PlexKey&q=%voiceq   (Timeout 20, Continue Task After Error)
    If  %http_response_code  Doesn't Match Regex  2\d\d
        Say  Plex command failed
    End If
    Stop
End If
```

## Using Voice Tasker without Plex

The app just broadcasts `%text` (and `%token` if built with one). Make your own task for any
voice command: for example, `If %text Matches *flashlight*` then your action.
