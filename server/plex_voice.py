"""
Plex voice control: a small HTTP server that turns spoken text into Plex playback.

Routes:
    /link?key=SECRET&q=play+radiohead   returns a Plexamp link (plain text) for the phone to open
    /cmd?key=SECRET&q=pause             pushes pause/resume/stop/next/previous/volume to Plexamp

If nothing matches, /link answers with HTTP 404 and a short plain-text message such as
Couldn't find 'louise by bonnie raitt'. The phone (Tasker) should speak or show that text.

Spoken commands (the text sent as q=):
    play louise by bonnie raitt          a song by an artist
    play nick of time by bonnie raitt    an album by an artist
    play radiohead                       an artist
    play vocal jazz                      a playlist, artist, album or song name (tried in that order)
    play playlist vocal jazz             force one kind: playlist / artist / album / song
    shuffle bonnie raitt                 add the word "shuffle" anywhere to shuffle
    pause | resume | stop | next | previous
    volume 40                            (or "volume to 40"; 0 to 100)
Song names that contain "by", like "stand by me by ben e king", work too.

Install:   py -m pip install plexapi flask
Run:       py plex_voice.py        (see docs/SERVER.md for running it at startup)
Log file:  plex_voice.log, next to this script
Aliases:   aliases.json, next to this script (optional). Maps what speech recognition
           hears to what you meant, e.g. {"young son no": "Youn Sun Nah"}. Works for
           song, album, playlist and artist names. Edits take effect on the next request,
           no restart needed.

Environment variables:
    PLEX_TOKEN    (required) your X-Plex-Token
    VOICE_KEY     (required) shared secret sent with every request (case-sensitive)
    PLEX_URL      optional, default http://127.0.0.1:32400
    PLEX_CLIENT   optional, exact name of one Plexamp player; default = any Plexamp player
    PLEX_MUSIC    optional, music library name, default "Music"
    PLAYER_URL    optional, direct Plexamp address, e.g. http://100.x.x.x:32500
    FUZZY_CUTOFF  optional, 0 to 1, how close a misheard name must be to a library name
                  (default 0.65; higher = stricter)
    PORT          optional, default 5055
"""
import difflib
import json
import logging
import os
import re
import sys
import threading
import time
from logging.handlers import RotatingFileHandler

from flask import Flask, abort, jsonify, request
from plexapi.client import PlexClient
from plexapi.exceptions import NotFound
from plexapi.playqueue import PlayQueue
from plexapi.server import PlexServer

BASE_DIR = os.path.dirname(os.path.abspath(__file__))

# ---- logging ---------------------------------------------------------------
log = logging.getLogger("plex_voice")
log.setLevel(logging.INFO)
_fmt = logging.Formatter("%(asctime)s %(levelname)s %(message)s")
_file = RotatingFileHandler(os.path.join(BASE_DIR, "plex_voice.log"),
                            maxBytes=500_000, backupCount=2, encoding="utf-8")
_file.setFormatter(_fmt)
_console = logging.StreamHandler()
_console.setFormatter(_fmt)
log.addHandler(_file)
log.addHandler(_console)

# ---- configuration ---------------------------------------------------------
PLEX_URL = os.getenv("PLEX_URL", "http://127.0.0.1:32400")
PLEX_TOKEN = os.getenv("PLEX_TOKEN")
VOICE_KEY = os.getenv("VOICE_KEY")
CLIENT_NAME = os.getenv("PLEX_CLIENT", "").strip()
MUSIC_LIBRARY = os.getenv("PLEX_MUSIC", "Music")
PLAYER_URL = os.getenv("PLAYER_URL", "").strip()
FUZZY_CUTOFF = float(os.getenv("FUZZY_CUTOFF", "0.65"))
PORT = int(os.getenv("PORT", "5055"))
ALIASES_FILE = os.path.join(BASE_DIR, "aliases.json")

if not PLEX_TOKEN or not VOICE_KEY:
    log.error("PLEX_TOKEN and VOICE_KEY must be set as environment variables.")
    sys.exit(1)


def connect_plex():
    """Keep trying until the Plex server answers (it may still be starting)."""
    delay = 5
    while True:
        try:
            server = PlexServer(PLEX_URL, PLEX_TOKEN)
            log.info("Connected to Plex server '%s'", server.friendlyName)
            return server
        except Exception as exc:
            log.warning("Plex not ready (%s). Retrying in %ss", exc, delay)
            time.sleep(delay)
            delay = min(delay * 2, 60)


plex = connect_plex()
app = Flask(__name__)


# ---- player lookup (used by /cmd) ------------------------------------------
def get_client():
    if PLAYER_URL:
        # Plexamp may still be starting: keep trying for up to 20 seconds.
        deadline = time.time() + 20
        while True:
            try:
                return PlexClient(server=plex, baseurl=PLAYER_URL,
                                  token=PLEX_TOKEN, timeout=5)
            except Exception as exc:
                if time.time() >= deadline:
                    raise NotFound(f"Plexamp at {PLAYER_URL} not reachable: {exc}")
                time.sleep(2)
    players = [c for c in plex.clients() if c.product == "Plexamp"]
    if CLIENT_NAME:
        players = [c for c in players if c.title == CLIENT_NAME]
    if not players:
        raise NotFound("No Plexamp player found. Is Plexamp open on the phone?")
    return players[0]


# ---- library name cache and aliases ----------------------------------------
_names = {"artist": {}, "album": {}, "playlist": {}}
_names_time = 0.0
_names_lock = threading.Lock()
NAMES_MAX_AGE = 600  # seconds between background refreshes of the library lists


def refresh_names(music, force=False):
    """Cache artist, album and playlist titles (lower-case) for exact and fuzzy matching.
    Requests use the cache as it is (never wait for a refresh); keep_cache_fresh() renews it
    in the background. Only the very first load, when the cache is empty, happens inline."""
    global _names_time
    if not force and _names["artist"]:
        return
    # Build the new lists first (slow, can take 20+ seconds on a big library), then swap them in.
    artists = {a.title.lower(): a for a in music.searchArtists()}
    albums = {a.title.lower(): a for a in music.searchAlbums()}
    playlists = {p.title.lower(): p for p in plex.playlists(playlistType="audio")}
    with _names_lock:
        _names["artist"], _names["album"], _names["playlist"] = artists, albums, playlists
        _names_time = time.time()
    log.info("Library cached: %d artists, %d albums, %d playlists",
             len(artists), len(albums), len(playlists))


def keep_cache_fresh():
    """Background thread: renew the library lists so no request has to wait for it."""
    while True:
        time.sleep(NAMES_MAX_AGE)
        try:
            refresh_names(plex.library.section(MUSIC_LIBRARY), force=True)
        except Exception as exc:
            log.warning("Background library refresh failed: %s", exc)


def load_aliases():
    try:
        with open(ALIASES_FILE, encoding="utf-8") as f:
            return {k.lower().strip(): v for k, v in json.load(f).items()}
    except FileNotFoundError:
        return {}
    except Exception as exc:
        log.warning("Could not read aliases.json: %s", exc)
        return {}


def fuzzy_find(kind, name):
    choices = _names.get(kind, {})
    match = difflib.get_close_matches(name.lower(), list(choices), n=1, cutoff=FUZZY_CUTOFF)
    return choices[match[0]] if match else None


# ---- searching -------------------------------------------------------------
def find_item(music, kind, name, artist=None):
    if kind == "playlist":
        results = plex.playlists(title=name)
        return results[0] if results else None
    if kind == "artist":
        results = music.searchArtists(title=name)
        return results[0] if results else None
    if kind == "album":
        results = music.searchAlbums(title=name)
        if artist:
            results = [a for a in results if artist.lower() in a.parentTitle.lower()] or results
        return results[0] if results else None
    if kind == "track":
        results = music.searchTracks(title=name)
        if artist:
            results = [t for t in results if artist.lower() in t.grandparentTitle.lower()] or results
        return results[0] if results else None
    return None


def name_candidates(text):
    """Possible (name, artist) readings of the spoken text, best first.
    'louise by bonnie raitt'    -> ('louise', 'bonnie raitt'), ('louise by bonnie raitt', None)
    'stand by me by ben e king' -> ('stand by me', 'ben e king'), ('stand', 'me by ben e king'),
                                   ('stand by me by ben e king', None)"""
    parts = re.split(r"\s+by\s+", text.strip(), flags=re.I)
    out = [(" by ".join(parts[:i]), " by ".join(parts[i:])) for i in range(len(parts) - 1, 0, -1)]
    out.append((text.strip(), None))
    return out


def find_artist(music, name):
    """Artist by exact name, then Plex search, then a close match for misheard names."""
    item = _names["artist"].get(name.lower().strip())
    if item:
        return item
    results = music.searchArtists(title=name)
    if results:
        return results[0]
    return fuzzy_find("artist", name)


def best_title(items, name):
    """Pick the item whose title best matches name: exact, then contains, then close.
    Returns (item, is_close_match); item is None when nothing is near enough."""
    wanted = name.lower().strip()
    titles = {}
    for item in items:
        titles.setdefault(item.title.lower(), item)
    if wanted in titles:
        return titles[wanted], False
    contains = [t for t in titles if wanted in t]
    if contains:
        return titles[min(contains, key=len)], False
    close = difflib.get_close_matches(wanted, list(titles), n=1, cutoff=FUZZY_CUTOFF)
    if close:
        return titles[close[0]], True
    return None, False


def find_by_artist(music, wanted, name, artist_name):
    """'<song or album> by <artist>': find the artist first, then look only inside their music."""
    artist = find_artist(music, artist_name)
    if not artist:
        return None, None, False
    pools = {"album": artist.albums, "track": artist.tracks}
    found = []
    for k in wanted:
        item, fuzzy = best_title(pools[k](), name)
        if item:
            found.append((item, k, fuzzy))
    for item, k, fuzzy in found:  # exact or partial matches win over close matches
        if not fuzzy:
            return item, k, False
    return found[0] if found else (None, None, False)


def lookup(music, kinds, name, artist=None, allow_close=True):
    """Find (item, kind, is_close_match) for one reading of the spoken text."""
    aliases = load_aliases()
    name = aliases.get(name.lower().strip(), name)

    if artist:
        artist = aliases.get(artist.lower().strip(), artist)
        wanted = [k for k in kinds if k in ("album", "track")]
        return find_by_artist(music, wanted, name, artist) if wanted else (None, None, False)

    # 1. exact title (ignoring case) from the cached library lists
    for k in kinds:
        item = _names.get(k, {}).get(name.lower())
        if item:
            return item, k, False

    # 2. Plex's own search
    for k in kinds:
        item = find_item(music, k, name)
        if item:
            return item, k, False

    # 3. close match, for names that speech recognition misheard
    if not allow_close:
        return None, None, False
    for k in [k for k in kinds if k in _names]:
        item = fuzzy_find(k, name)
        if item:
            return item, k, True

    return None, None, False


def resolve_item(text):
    """Turn spoken text into (item, shuffle, name, kind, fuzzy).
    item is None when nothing matches; name is then what to report as not found.
    kind is artist/album/playlist/track."""
    shuffle = bool(re.search(r"\bshuffle\b", text, re.I))
    text = re.sub(r"^(please\s+)?(shuffle|play)\s+", "", text.strip(), flags=re.I)
    text = re.sub(r"\bshuffle\b", "", text, flags=re.I).strip()

    kind = None
    m = re.match(r"(artist|album|song|track|playlist)\s+(.+)", text, re.I)
    if m:
        kind = m.group(1).lower()
        kind = "track" if kind == "song" else kind
        text = m.group(2)

    music = plex.library.section(MUSIC_LIBRARY)
    refresh_names(music)
    kinds = [kind] if kind else ["playlist", "artist", "album", "track"]

    candidates = name_candidates(text)
    for name, artist in candidates:
        # the whole sentence read as one name ("zzzz by bonnie raitt") must match exactly,
        # otherwise it could close-match an artist and play the wrong thing
        whole = artist is None and len(candidates) > 1
        item, found_kind, fuzzy = lookup(music, kinds, name, artist, allow_close=not whole)
        if item:
            return item, shuffle, name, found_kind, fuzzy

    name, artist = candidates[0]
    return None, shuffle, (f"{name} by {artist}" if artist else name), None, False


def play(client, text):
    item, shuffle, name, kind, fuzzy = resolve_item(text)
    if not item:
        return f"Couldn't find '{name}'"
    queue = PlayQueue.create(plex, item, shuffle=int(shuffle))
    client.playMedia(queue)
    return (f"Playing {kind} {item.title}" + (" (shuffled)" if shuffle else "")
            + (" (close match)" if fuzzy else ""))


def handle(text):
    t = text.lower().strip()
    client = get_client()

    if t in ("pause", "pause music"):
        client.pause()
        return "Paused"
    if t in ("resume", "continue", "unpause", "resume music"):
        client.play()
        return "Resumed"
    if t in ("stop", "stop music"):
        client.stop()
        return "Stopped"
    if t in ("next", "skip", "next song", "next track"):
        client.skipNext()
        return "Next"
    if t in ("previous", "back", "previous song", "previous track"):
        client.skipPrevious()
        return "Previous"

    m = re.search(r"volume\s+(?:to\s+)?(\d{1,3})", t)
    if m:
        level = min(int(m.group(1)), 100)
        client.setVolume(level, mtype="music")
        return f"Volume {level}"

    return play(client, text)


# ---- web endpoints ---------------------------------------------------------
@app.get("/cmd")
def cmd():
    if request.args.get("key") != VOICE_KEY:
        log.warning("Rejected request with wrong key from %s", request.remote_addr)
        abort(403)
    q = request.args.get("q", "").strip()
    if not q:
        return jsonify(ok=False, message="No command"), 400
    try:
        message = handle(q)
        log.info("'%s' -> %s", q, message)
        return jsonify(ok=True, message=message)
    except NotFound as exc:
        log.warning("'%s' -> %s", q, exc)
        return jsonify(ok=False, message=str(exc)), 502
    except Exception as exc:
        log.exception("'%s' failed", q)
        return jsonify(ok=False, message=str(exc)), 500


@app.route("/link", methods=["GET", "POST"])
def link():
    """Return a Plexamp link (plain text) for the spoken text; the phone opens it.
    The spoken text comes from ?q=... or, if that is missing, from the POST body."""
    if request.args.get("key") != VOICE_KEY:
        log.warning("Rejected request with wrong key from %s", request.remote_addr)
        abort(403)
    q = request.args.get("q", "").strip() or request.get_data(as_text=True).strip()
    if not q:
        return "No command", 400, {"Content-Type": "text/plain"}
    try:
        item, _shuffle, name, kind, fuzzy = resolve_item(q)
        if not item:
            log.info("'%s' -> not found", q)
            return f"Couldn't find '{name}'", 404, {"Content-Type": "text/plain"}
        url = ("https://listen.plex.tv/player/playback/playMedia?uri=server://"
               f"{plex.machineIdentifier}/com.plexapp.plugins.library{item.key}")
        log.info("'%s' -> link for %s '%s'%s", q, kind, item.title,
                 " (close match)" if fuzzy else "")
        return url, 200, {"Content-Type": "text/plain"}
    except Exception as exc:
        log.exception("'%s' link failed", q)
        return str(exc), 500, {"Content-Type": "text/plain"}


if __name__ == "__main__":
    try:
        refresh_names(plex.library.section(MUSIC_LIBRARY), force=True)
    except Exception as exc:
        log.warning("Could not cache the library at startup: %s", exc)
    threading.Thread(target=keep_cache_fresh, daemon=True).start()
    log.info("Listening on port %s", PORT)
    app.run(host="0.0.0.0", port=PORT, threaded=True)
