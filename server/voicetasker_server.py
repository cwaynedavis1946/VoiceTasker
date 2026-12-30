# voicetasker_server.py, version 1.12. Part of Voice Tasker.
"""
Voice Tasker Server: a small HTTP server that turns spoken text into Plex playback.

Routes (all need ?key=SECRET):
    /link?q=play+radiohead     the phone's main entry point. Understands play requests, playback
                               controls and "list commands". The reply is plain text and the HTTP
                               status says what it is: 200 = a Plexamp link to open, 202 = a sentence
                               to speak (a control was done, or the command list), 400 / 404 / 502 =
                               an error sentence to speak.
    /said?key=SECRET           the sentence to speak for the last play request ("Playing Louise by
                               Bonnie Raitt").
    /cmd?q=pause               like /link, but starts playback directly on the Plexamp player
                               (needs PLAYER_URL or a visible player) and answers in JSON.

What you can say (natural wording is fine; polite extras like "please", "can you", "hey google",
"I want to hear" are ignored):
    play louise by bonnie raitt          a song by an artist
    play nick of time by bonnie raitt    an album by an artist
    play some bonnie raitt               an artist (also: play music by bonnie raitt)
    play bonnie raitt louise             the artist first works too ("lana del rey's greatest hits")
    play vocal jazz                      a playlist, artist, album or song name (tried in that order)
    play playlist vocal jazz             force one kind: playlist / artist / album / song
    shuffle bonnie raitt                 add the word "shuffle" anywhere to shuffle
    pause, pause the music               resume, continue, keep playing, play music
    stop, stop the music, turn it off    next, skip, next song, skip this song
    previous, back, go back              the song before
    start over, restart, play it again   the same song from the beginning
    louder, quieter, turn it up, turn it down, lower the music   (10 percent steps)
    volume 40, set the volume to 40, volume to 40 percent, volume max
    list commands, help, what can I say
Song names that contain "by", like "stand by me by ben e king", work too.
Anything else is refused with a short message, so stray speech never starts music.

Install:   py -m pip install -r requirements.txt
Run:       py voicetasker_server.py        (see docs/SERVER.md for running it at startup)
Log file:  voicetasker_server.log, next to this script
Aliases:   aliases.json, next to this script (optional). Maps what speech recognition
           hears to what you meant, e.g. {"young son no": "Youn Sun Nah"}. Works for
           song, album, playlist and artist names. Edits take effect on the next request,
           no restart needed.

Environment variables:
    PLEX_TOKEN    (required) your X-Plex-Token
    VOICE_KEY     (required) shared secret sent with every request (case-sensitive)
    BIND_ADDRESS  optional, the address to listen on. Default 0.0.0.0 (every network interface).
                  Set it to this PC's Tailscale address (tailscale ip -4) so only your Tailscale
                  devices can connect. Use that address, not 127.0.0.1, in browser tests.
    PLEX_URL      optional, default http://127.0.0.1:32400
    PLEX_CLIENT   optional, exact name of one Plexamp player; default = any Plexamp player
    PLEX_MUSIC    optional, music library name, default "Music"
    PLAYER_URL    optional, direct Plexamp address, e.g. http://100.x.x.x:32500
    FUZZY_CUTOFF  optional, 0 to 1, how close a misheard word must be to a word in your library
                  (default 0.8; higher = stricter)
    PORT          optional, default 5055
    SHUFFLE_PLAYLIST  optional, default 0. Set 1 if Plexamp ignores "shuffle": the server then puts the
                  songs in random order in a Plex playlist called "Voice Shuffle" and plays that.
    REQUIRE_PLAY  optional, default 1: text that is not a command is refused. Set 0 to treat any
                  other text as a name to play (for example just "radiohead").
"""
import difflib
import json
import logging
import os
import random
import re
import sys
import threading
import time
import unicodedata
from logging.handlers import RotatingFileHandler

if sys.stdout is None:              # started without a window (pythonw.exe): nowhere to print
    sys.stdout = sys.stderr = open(os.devnull, "w")

from flask import Flask, jsonify, request
from plexapi.client import PlexClient
from plexapi.exceptions import NotFound
from plexapi.playqueue import PlayQueue
from plexapi.server import PlexServer

VERSION = "1.12"          # also change it in the first line of this file
BASE_DIR = os.path.dirname(os.path.abspath(__file__))

# ---- logging ---------------------------------------------------------------
log = logging.getLogger("voicetasker_server")
log.setLevel(logging.INFO)
_fmt = logging.Formatter("%(asctime)s %(levelname)s %(message)s")
_file = RotatingFileHandler(os.path.join(BASE_DIR, "voicetasker_server.log"),
                            maxBytes=500_000, backupCount=2, encoding="utf-8")
_file.setFormatter(_fmt)
_console = logging.StreamHandler()
_console.setFormatter(_fmt)
log.addHandler(_file)
log.addHandler(_console)

# ---- configuration ---------------------------------------------------------
def setting(name, default=None):
    """A setting saved with setx or install_server.ps1. On Windows it is read from where Windows keeps
    it, because a program started from an older window, or by Task Scheduler, can still have the old
    values in its environment. Otherwise it is an ordinary environment variable."""
    if sys.platform == "win32":
        import winreg
        try:
            with winreg.OpenKey(winreg.HKEY_CURRENT_USER, "Environment") as key:
                value = str(winreg.QueryValueEx(key, name)[0])
            if value.strip():
                return value
        except OSError:
            pass
    return os.getenv(name, default)


PLEX_URL = setting("PLEX_URL", "http://127.0.0.1:32400")
PLEX_TOKEN = setting("PLEX_TOKEN")
VOICE_KEY = setting("VOICE_KEY")
CLIENT_NAME = setting("PLEX_CLIENT", "").strip()
MUSIC_LIBRARY = setting("PLEX_MUSIC", "Music")
PLAYER_URL = setting("PLAYER_URL", "").strip()
FUZZY_CUTOFF = float(setting("FUZZY_CUTOFF", "0.8"))
PORT = int(setting("PORT", "5055"))
BIND_ADDRESS = setting("BIND_ADDRESS", "0.0.0.0").strip()
REQUIRE_PLAY = setting("REQUIRE_PLAY", "1").strip().lower() not in ("0", "false", "no")
SHUFFLE_PLAYLIST = setting("SHUFFLE_PLAYLIST", "0").strip().lower() in ("1", "true", "yes")
ALIASES_FILE = os.path.join(BASE_DIR, "aliases.json")

if not PLEX_TOKEN or not VOICE_KEY:
    log.error("PLEX_TOKEN and VOICE_KEY must be set as environment variables.")
    sys.exit(1)


HELP_TEXT = ("Say play or shuffle and a name. Or say pause, next, previous, louder, quieter, "
             "or volume and a number.")

WRONG_KEY_MESSAGE = "The voice key is wrong. Check it in the Voice Tasker settings and on the PC."


class NotACommand(Exception):
    """The spoken text was not a command we understand. The message is fine to speak."""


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


PLAYER_WAIT = 5             # seconds to keep trying to reach Plexamp on the phone
# The details go in the log; this is what is spoken.
NO_PLAYER_MESSAGE = "Plexamp isn't answering. Check that it is open and the phone is on Wi-Fi."


# ---- player lookup (used by /cmd) ------------------------------------------
def get_client():
    if PLAYER_URL:
        # Try again for a few seconds in case Plexamp is only just starting. It has to give up well
        # before the 20 seconds that Tasker waits, or Tasker never hears the answer.
        deadline = time.time() + PLAYER_WAIT
        while True:
            try:
                return PlexClient(server=plex, baseurl=PLAYER_URL,
                                  token=PLEX_TOKEN, timeout=3)
            except Exception as exc:
                if time.time() >= deadline:
                    log.warning("Plexamp at %s not reachable: %s", PLAYER_URL, exc)
                    raise NotFound(NO_PLAYER_MESSAGE)
                time.sleep(1)
    players = [c for c in plex.clients() if c.product == "Plexamp"]
    if CLIENT_NAME:
        players = [c for c in players if c.title == CLIENT_NAME]
    if not players:
        raise NotFound(NO_PLAYER_MESSAGE)
    return players[0]


# ---- name matching helper ---------------------------------------------------
def norm(text):
    """Lower-case and strip punctuation so that "Rod-Man", "rod man" and "Lightnin' Rod-Man"
    compare cleanly: apostrophes vanish, other punctuation becomes a space, "&" becomes "and"."""
    text = unicodedata.normalize("NFKD", text.lower())      # accents: "Privé" -> "prive"
    text = "".join(c for c in text if not unicodedata.combining(c)).replace("&", " and ")
    text = re.sub(r"(?<=\d),(?=\d)", "", text)      # 10,000 -> 10000
    text = re.sub(r"['\u2019`]", "", text)
    text = re.sub(r"[^\w\s]", " ", text)
    return re.sub(r"\s+", " ", text).strip()


# ---- library name cache and aliases ----------------------------------------
_names = {"artist": {}, "album": {}, "playlist": {}}
_index = {"artist": {}, "album": {}, "playlist": {}}   # word -> title keys, see build_index
_names_time = 0.0
_last_counts = None
_names_lock = threading.Lock()
NAMES_MAX_AGE = 600  # seconds between background refreshes of the library lists


def refresh_names(music, force=False):
    """Cache artist, album and playlist titles (normalised) for exact and fuzzy matching.
    Requests use the cache as it is (never wait for a refresh); keep_cache_fresh() renews it
    in the background. Only the very first load, when the cache is empty, happens inline."""
    global _names_time, _last_counts
    if not force and _names["artist"]:
        return
    # Build the new lists first (slow, can take 20+ seconds on a big library), then swap them in.
    artists = {norm(a.title): a for a in music.searchArtists()}
    albums = {norm(a.title): a for a in music.searchAlbums()}
    playlists = {norm(p.title): p for p in plex.playlists(playlistType="audio")}
    indexes = {"artist": build_index(artists), "album": build_index(albums),
               "playlist": build_index(playlists)}
    with _names_lock:
        _names["artist"], _names["album"], _names["playlist"] = artists, albums, playlists
        _index.update(indexes)
        _names_time = time.time()
    counts = (len(artists), len(albums), len(playlists))
    # Log at start-up and when the library size changes; routine refreshes stay out of the log.
    log.log(logging.INFO if counts != _last_counts else logging.DEBUG,
            "Library cached: %d artists, %d albums, %d playlists", *counts)
    _last_counts = counts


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


# Small words that are ignored when comparing a spoken name with a title, so "beauty and the ruin"
# still finds "The Beauty in the Ruin".
_STOP = {"a", "an", "the", "and", "in", "of", "to", "on", "at", "for", "with", "by", "my", "me",
         "some", "is", "it", "its", "s"}
ACCEPT = 0.75                       # similarity needed for a close match


def words(text):
    return [w for w in norm(text).split() if w not in _STOP]


def word_close(a, b):
    return a == b or difflib.SequenceMatcher(None, a, b).ratio() >= FUZZY_CUTOFF


def close_allowed(name):
    """Very short names are never close-matched: too many false hits."""
    return len(norm(name)) >= 5


def similarity(query, title):
    """How well the spoken words match a title, 0 to 1, ignoring small words.
    Every word that matters must be present on both sides (a little misspelling is fine), or the
    query may be a longer title with one extra word ("bonnie raitt louise" for "Bonnie Raitt")."""
    q, t = words(query), words(title)
    if not q or not t:
        return 0.0
    matched_q = sum(1 for w in q if any(word_close(w, x) for x in t))
    matched_t = sum(1 for x in t if any(word_close(w, x) for w in q))
    cov_q, cov_t = matched_q / len(q), matched_t / len(t)
    if cov_q >= ACCEPT and cov_t >= ACCEPT:
        return min(cov_q, cov_t)
    if len(t) >= 2 and cov_t == 1.0 and len(q) - matched_q <= 1:
        return ACCEPT
    return 0.0


def build_index(names):
    """word -> the titles that contain it, so a close match only has to look at a few titles."""
    index = {}
    for key in names:
        for w in set(words(key)):
            index.setdefault(w, []).append(key)
    return index


def fuzzy_best(kinds, name):
    """The closest artist, album or playlist to a misheard name, across all the kinds at once.
    Returns (item, kind) or None."""
    if not close_allowed(name):
        return None
    qwords = words(name)
    if not qwords:
        return None
    # "my break": once "my" is ignored a single word is left, too little to guess from
    if len(qwords) == 1 and set(norm(name).split()) - set(qwords) - {"the", "a", "an"}:
        return None
    best = None
    for rank, kind in enumerate(kinds):
        index = _index.get(kind)
        if not index:
            continue
        candidates = set()
        for w in qwords:
            for near in difflib.get_close_matches(w, list(index), n=5, cutoff=FUZZY_CUTOFF):
                candidates.update(index[near])
        for key in candidates:
            score = similarity(name, key)
            if score >= ACCEPT and (best is None or (score, -rank) > best[:2]):
                best = (score, -rank, _names[kind][key], kind)
    return (best[2], best[3]) if best else None


# ---- searching -------------------------------------------------------------
def pick_match(results, name):
    """Plex's search matches loosely (any title merely containing the letters). Keep only results
    where the spoken words appear as whole words; prefer an exact title, then the shortest."""
    wanted = norm(name)
    good = [r for r in results if f" {wanted} " in f" {norm(r.title)} "]
    if not good:
        return None
    exact = [r for r in good if norm(r.title) == wanted]
    return exact[0] if exact else min(good, key=lambda r: len(r.title))


def find_item(music, kind, name, artist=None):
    if kind == "playlist":
        return pick_match(plex.playlists(title=name), name)
    if kind == "artist":
        return pick_match(music.searchArtists(title=name), name)
    if kind == "album":
        return pick_match(music.searchAlbums(title=name), name)
    if kind == "track":
        return pick_match(music.searchTracks(title=name), name)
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
    item = _names["artist"].get(norm(name))
    if item:
        return item
    item = pick_match(music.searchArtists(title=name), name)
    if item:
        return item
    found = fuzzy_best(["artist"], name)
    return found[0] if found else None


def best_title(items, name):
    """Pick the item whose title best matches name: exact, then whole words inside the title,
    then a close match. Punctuation and small words are ignored ("rod man" finds
    "Rod-Man - The Factory"). Returns (item, is_close_match); item is None when nothing is near enough."""
    wanted = norm(name)
    titles = {}
    for item in items:
        titles.setdefault(norm(item.title), item)
    if wanted in titles:
        return titles[wanted], False
    contains = [t for t in titles if f" {wanted} " in f" {t} "]
    if contains:
        return titles[min(contains, key=len)], False
    if close_allowed(name):
        scored = [(similarity(name, t), t) for t in titles]
        score, key = max(scored, default=(0.0, None))
        if key is not None and score >= ACCEPT:
            return titles[key], True
    return None, False


def find_by_artist(music, wanted, name, artist_name):
    """'<song or album> by <artist>': find the artist first, then look only inside their music."""
    artist = find_artist(music, artist_name)
    if not artist:
        return find_by_title(music, wanted, name, artist_name)
    pools = {"album": artist.albums, "track": artist.tracks}
    found = []
    for k in wanted:
        item, fuzzy = best_title(pools[k](), name)
        if item:
            found.append((item, k, fuzzy))
    for item, k, fuzzy in found:  # exact or partial matches win over close matches
        if not fuzzy:
            return item, k, False
    if found:
        return found[0]
    return best_guess(pools, wanted, name)


ARTIST_ALIKE = 0.75     # how alike a misheard artist must be when the title is right, 0 to 1


def find_by_title(music, wanted, name, artist_name):
    """No artist has that name, so it was probably misheard ("taking my seat by alexis cold"). Look up the
    title instead, and take it when its artist sounds nearly the same. Returns (item, kind, True)."""
    title, said = norm(name), norm(artist_name)
    if not title or len(said) < 5:
        return None, None, False
    searches = {"album": (music.searchAlbums, "parentTitle"), "track": (music.searchTracks, "grandparentTitle")}
    best = None
    for kind in wanted:                              # albums come first, so an album wins a tie
        search, artist_field = searches[kind]
        for item in search(title=name):
            if f" {title} " not in f" {norm(item.title)} ":
                continue
            alike = difflib.SequenceMatcher(None, said, norm(getattr(item, artist_field, "") or "")).ratio()
            score = (alike, norm(item.title) == title)
            if alike >= ARTIST_ALIKE and (best is None or score > best[0]):
                best = (score, item, kind)
    return (best[1], best[2], True) if best else (None, None, False)


_KIND_INSIDE = re.compile(r"^(?:the\s+)?(album|song|track)\s+(?=\S)", re.I)


def find_artist_first(music, kinds, text):
    """'<artist> <song or album>' without "by": "lana del rey's greatest hits", "bonnie raitt louise",
    "lana del rey album greatest hits". Only when the text starts with the exact name of an artist and
    the rest is something by that artist."""
    wanted = [k for k in kinds if k in ("album", "track")] or ["album", "track"]
    tokens = text.split()
    for cut in range(len(tokens) - 1, 0, -1):        # the longest artist name first
        spoken = norm(" ".join(tokens[:cut]))
        names = [spoken]
        if re.search(r"s['\u2019]?$", tokens[cut - 1], re.I):
            names.append(re.sub(r"\s?s$", "", spoken))   # "lana del rey's" -> "lana del rey"
        artist = next((_names["artist"][n] for n in names if n in _names["artist"]), None)
        if not artist:
            continue
        rest = " ".join(tokens[cut:])
        only = wanted
        m = _KIND_INSIDE.match(rest)
        if m:
            rest = rest[m.end():]
            only = ["album"] if m.group(1).lower() == "album" else ["track"]
        if not words(rest):
            continue
        item, kind, fuzzy = find_by_artist(music, only, rest, artist.title)
        if item:
            return item, kind, fuzzy
    return None, None, False


GUESS_SCORE = 0.75      # how alike the words must be overall, 0 to 1
GUESS_LEAD = 0.1        # and how far ahead of the next title


def best_guess(pools, wanted, name):
    """Last try when the artist is certain but one word was misheard, often a foreign one: "concert
    pretty" for "Concert Privé". Needs at least one word that does match, the same number of words,
    and one title clearly ahead of all the others. Returns (item, kind, True) or (None, None, False)."""
    q = words(name)
    if len(q) < 2:
        return None, None, False
    scores = {}
    for kind in wanted:                              # albums come first, so an album wins a tie
        for item in pools[kind]():
            t = words(item.title)
            key = " ".join(t)
            if key in scores or len(t) != len(q) or not any(len(a) >= 4 and word_close(a, b) for a, b in zip(q, t)):
                continue
            like = sum(difflib.SequenceMatcher(None, a, b).ratio() * len(a) for a, b in zip(q, t))
            scores[key] = (like / sum(map(len, q)), item, kind)
    ranked = sorted(scores.values(), key=lambda s: s[0], reverse=True)
    if ranked and ranked[0][0] >= GUESS_SCORE and (
            len(ranked) == 1 or ranked[0][0] - ranked[1][0] >= GUESS_LEAD):
        return ranked[0][1], ranked[0][2], True
    return None, None, False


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
        item = _names.get(k, {}).get(norm(name))
        if item:
            return item, k, False

    # A song with exactly this title beats an artist or album that merely contains the words, so that
    # "play louise" is a song called Louise and not the artist Lara Louise.
    if "track" in kinds and len(kinds) > 1:
        exact = [t for t in music.searchTracks(title=name) if norm(t.title) == norm(name)]
        if exact:
            return exact[0], "track", False

    # 2. Plex's own search
    for k in kinds:
        item = find_item(music, k, name)
        if item:
            return item, k, False

    # 3. the artist first and then the title, without "by"
    item, k, fuzzy = find_artist_first(music, kinds, name)
    if item:
        return item, k, fuzzy

    # 4. close match, for names that speech recognition misheard (best across all kinds at once)
    if not allow_close:
        return None, None, False
    found = fuzzy_best([k for k in kinds if k in _index], name)
    if found:
        return found[0], found[1], True

    return None, None, False


# ---- understanding what was said -------------------------------------------
TEXT = {"Content-Type": "text/plain; charset=utf-8"}

_LEAD_FILLERS = re.compile(
    r"^(?:(?:hey|ok|okay)\s+google[,\s]+|(?:hey|ok|okay)[,\s]+|please[,\s]+|just\s+|"
    r"(?:can|could|would|will)\s+you\s+(?:please\s+)?|i(?:'d|\s+would)\s+like\s+(?:you\s+)?to\s+|"
    r"i\s+want\s+(?:you\s+)?to\s+|i\s+wanna\s+|let'?s\s+|go\s+ahead\s+and\s+)+", re.I)
_TRAIL_FILLERS = re.compile(r"(?:[,\s]+(?:please|thanks|thank\s+you|now|for\s+me))+[.?!]*$", re.I)

HELP_WORDS = re.compile(
    r"(?:list|help|show)(?: (?:my |the )?(?:commands?|cmds?))?|commands?|"
    r"(?:this|these|look|last|least|lists) (?:commands?|cmds?)|"      # "list commands", misheard
    r"what can i (?:say|do)|"
    r"what can you do|how do i use this", re.I)

_THE = r"(?:the |this |that )?"
_THING = r"(?:music|song|track|playback|playing|it|this)"
_CONTROLS = [
    ("pause", re.compile(r"(?:pause|hold on|wait)(?: (?:the )?" + _THING + r")?", re.I)),
    ("resume", re.compile(
        r"(?:resume|continue|unpause|keep playing|carry on)(?: (?:the )?" + _THING + r")?|"
        r"play (?:the )?(?:music|song|track|playback)|(?:start|turn on) (?:the )?music(?: again)?", re.I)),
    ("stop", re.compile(
        r"(?:stop|turn off)(?: (?:the )?" + _THING + r")?|turn (?:it|the music) off|that'?s enough|enough", re.I)),
    ("next", re.compile(
        r"(?:next|skip|forward)(?: " + _THE + r"(?:song|track|one|it))?|"
        r"play (?:the )?next(?: (?:song|track|one))?|go to (?:the )?next(?: (?:song|track))?", re.I)),
    ("previous", re.compile(
        r"(?:previous|back|go back|last)(?: (?:to )?" + _THE + r"(?:(?:previous|last) )?(?:song|track|one|it))?|"
        r"play (?:the )?(?:previous|last)(?: (?:song|track|one))?|"
        r"go to (?:the )?(?:previous|last)(?: (?:song|track))?", re.I)),
    ("restart", re.compile(
        r"(?:rewind|restart|start over|replay|again|repeat)(?: " + _THE + r"(?:song|track|one|it))?|"
        r"(?:play|do) (?:it|that|this|this song|the song|that song) again|"
        r"(?:start|play) (?:it|this|the song|this song|that song|the track|this track) (?:over|from the (?:beginning|start))", re.I)),
    ("louder", re.compile(
        r"(?:a (?:bit|little) |much )?(?:louder|higher)|(?:turn|make) (?:it|the music|the volume) (?:a (?:bit|little) )?(?:up|louder)|"
        r"(?:turn )?(?:the )?volume up|turn up the (?:music|volume)|(?:raise|increase) the (?:volume|music)", re.I)),
    ("quieter", re.compile(
        r"(?:a (?:bit|little) |much )?(?:quieter|softer|lower)|(?:turn|make) (?:it|the music|the volume) (?:a (?:bit|little) )?(?:down|quieter|softer)|"
        r"(?:turn )?(?:the )?volume down|turn down the (?:music|volume)|(?:lower|reduce|decrease) the (?:volume|music)|turn it down", re.I)),
]
_VOLUME_SET = re.compile(
    r"(?:set )?(?:the )?volume (?:to |at )?(?:(\d{1,3})(?: ?(?:percent|%))?|(max|maximum|full|half))", re.I)
_PLAY_VERB = re.compile(r"(?:play|put on|listen to|hear|turn on|throw on|start|shuffle)\b[,:]?\s*", re.I)
_PLAY_AFTER = re.compile(r"(?:me\s+)?(?:some\s+)?(?:(?:music|songs?|tunes)\s+(?:by|from)\s+)?", re.I)
_KIND_WORD = re.compile(r"(?:the\s+)?(artist|album|song|track|playlist)\s+(.+)", re.I)

VOLUME_STEP = 10
_volume_guess = 50          # remembered last volume, used when Plexamp does not report it
_last_said = ""             # the confirmation for the last play request (served by /said)
_said_lock = threading.Lock()


_NUMBER_WORDS = {w: i for i, w in enumerate(
    "zero one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen "
    "sixteen seventeen eighteen nineteen".split())}
_NUMBER_WORDS.update({"twenty": 20, "thirty": 30, "forty": 40, "fifty": 50, "sixty": 60,
                      "seventy": 70, "eighty": 80, "ninety": 90})


def numberize(text):
    """Turn spoken numbers into digits: "volume fifty", "volume twenty five", "volume one hundred"."""
    tokens = text.replace("-", " ").replace("a hundred", "hundred").split()
    out, value, have = [], 0, False
    for tok in tokens:
        if tok in _NUMBER_WORDS:
            value += _NUMBER_WORDS[tok]
            have = True
        elif tok == "hundred":
            value = (value or 1) * 100
            have = True
        else:
            if have:
                out.append(str(value))
                value, have = 0, False
            out.append(tok)
    if have:
        out.append(str(value))
    return " ".join(out)


def tidy(text):
    """Lower-case the request and drop polite filler ("hey google", "can you ... please")."""
    t = re.sub(r"\s+", " ", text.strip())
    t = _LEAD_FILLERS.sub("", t)
    t = re.sub(r"^(?:press|played|plays|playing)\s+(?=\S)", "play ", t, flags=re.I)   # "play", misheard
    t = _TRAIL_FILLERS.sub("", t)
    return t.strip(" .?!,").lower()


def interpret(text):
    """Work out what the spoken text means. Returns one of:
        ("help", None)
        ("control", (action, level_or_None))      pause, resume, stop, next, previous, restart, louder, quieter, volume
        ("play", (what_to_play, shuffle))
    Raises NotACommand (with a message that is fine to speak) when it is none of these."""
    raw = text.strip()
    low = tidy(raw)
    if "volume" in low:
        low = numberize(low)

    if HELP_WORDS.fullmatch(low):
        return "help", None
    for action, pattern in _CONTROLS:
        if pattern.fullmatch(low):
            return "control", (action, None)
    m = _VOLUME_SET.fullmatch(low)
    if m:
        if m.group(1):
            return "control", ("volume", min(int(m.group(1)), 100))
        return "control", ("volume", 50 if m.group(2).lower() == "half" else 100)
    if low in ("volume", "the volume"):
        raise NotACommand("Say volume followed by a number from 0 to 100, or say louder or quieter.")

    shuffle = bool(re.search(r"\bshuffle\b", low))
    verb = _PLAY_VERB.match(low)
    if verb or shuffle or not REQUIRE_PLAY:
        rest = low[verb.end():] if verb else low
        rest = re.sub(r"\bshuffle\b", "", rest).strip(" ,.")
        rest = rest[_PLAY_AFTER.match(rest).end():].strip(" ,.")
        if not rest:
            raise NotACommand("What would you like to play? For example, play louise by bonnie raitt.")
        return "play", (rest, shuffle)

    raise NotACommand(f"I didn't understand '{raw}'. Say play and a name, or list commands.")


def resolve_play(text, shuffle=False):
    """Find what to play. Returns (item, shuffle, name, kind, fuzzy).
    item is None when nothing matches; name is then what to report as not found.
    kind is artist/album/playlist/track."""
    kind = None
    m = _KIND_WORD.match(text)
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


def resolve_item(text):
    """Like resolve_play, but starting from the raw spoken text (used by the tests)."""
    kind, data = interpret(text)
    if kind != "play":
        raise NotACommand(HELP_TEXT if kind == "help" else "That is a control command, not something to play.")
    return resolve_play(*data)


def describe(item, kind, shuffle):
    """A short sentence to speak when playback starts."""
    title = item.title
    if kind == "track":
        by = getattr(item, "grandparentTitle", "")
        what = f"{title} by {by}" if by else title
    elif kind == "album":
        by = getattr(item, "parentTitle", "")
        what = f"the album {title} by {by}" if by else f"the album {title}"
    elif kind == "playlist":
        what = f"the playlist {title}"
    else:
        what = title
    return ("Shuffling " if shuffle else "Playing ") + what


def remember_said(message):
    global _last_said
    with _said_lock:
        _last_said = message


# ---- controlling Plexamp ----------------------------------------------------
def current_volume(client):
    """Plexamp's volume if it reports one, otherwise the last volume we set."""
    try:
        for timeline in client.timelines():
            volume = getattr(timeline, "volume", None)
            if volume not in (None, "") and getattr(timeline, "type", "music") == "music":
                return int(float(volume))
    except Exception:
        pass
    return _volume_guess


def set_volume(client, level):
    global _volume_guess
    level = max(0, min(100, int(level)))
    client.setVolume(level, mtype="music")
    _volume_guess = level
    return f"Volume {level} percent"


RESTART_AFTER_MS = 5000     # past this point, Plexamp's own "previous" restarts the song


def now_playing(client):
    """(song key, position in ms) from Plexamp, or (None, None) when it does not say."""
    try:
        for timeline in client.timelines():
            if getattr(timeline, "type", None) == "music":
                position = getattr(timeline, "time", None)
                return getattr(timeline, "key", None), None if position in (None, "") else int(position)
    except Exception:
        pass
    return None, None


def go_to_previous(client):
    """The song before this one. Plexamp's "previous" only restarts a song that has played for more
    than a few seconds, so when that happens it has to be sent a second time."""
    song, position = now_playing(client)
    client.skipPrevious()
    deadline = time.time() + 2
    while song and position is not None and time.time() < deadline:
        time.sleep(0.3)
        song_now, position_now = now_playing(client)
        if song_now and song_now != song:
            return                                       # it went to the song before
        if position_now is not None and position_now < position:
            client.skipPrevious()                        # it only restarted
            return
    if position is None or position >= RESTART_AFTER_MS:
        client.skipPrevious()


def do_control(action, level=None):
    """Run one playback control on Plexamp and return a short sentence to speak."""
    client = get_client()
    try:
        return _control(client, action, level)
    except (NotFound, NotACommand):
        raise
    except Exception as exc:
        log.warning("Plexamp control '%s' failed: %s", action, exc)
        raise NotFound(NO_PLAYER_MESSAGE)


def _control(client, action, level):
    if action == "pause":
        client.pause()
        return "Paused"
    if action == "resume":
        client.play()
        return "Resumed"
    if action == "stop":
        client.stop()
        return "Stopped"
    if action == "next":
        client.skipNext()
        return "Next song"
    if action == "previous":
        go_to_previous(client)
        return "Previous song"
    if action == "restart":
        position = now_playing(client)[1]
        if position is None or position >= RESTART_AFTER_MS:   # any sooner and it would go to the song before
            client.skipPrevious()
        return "Starting over"
    if action == "louder":
        return set_volume(client, current_volume(client) + VOLUME_STEP)
    if action == "quieter":
        return set_volume(client, current_volume(client) - VOLUME_STEP)
    if action == "volume":
        return set_volume(client, level)
    raise NotACommand(f"I don't know how to {action}.")


def play_on_client(client, rest, shuffle):
    """Used by /cmd: start playback directly on the Plexamp player (no link)."""
    item, shuffle, name, kind, fuzzy = resolve_play(rest, shuffle)
    if not item:
        return f"Couldn't find '{name}'"
    queue = PlayQueue.create(plex, item, shuffle=int(shuffle))
    client.playMedia(queue)
    return describe(item, kind, shuffle) + (" (close match)" if fuzzy else "")


def handle(text):
    """Everything /cmd does: help, controls, or playing directly on the Plexamp player."""
    kind, data = interpret(text)
    if kind == "help":
        return HELP_TEXT
    if kind == "control":
        return do_control(*data)
    return play_on_client(get_client(), *data)


SHUFFLE_TITLE = "Voice Shuffle"
SHUFFLE_MARK = "Made by voicetasker_server.py. It is replaced at every shuffle request."
SHUFFLE_MARKS = (SHUFFLE_MARK, SHUFFLE_MARK.replace("voicetasker_server", "plex_voice"))   # the second: before 1.11
SHUFFLE_MAX = 300           # songs put in the shuffled playlist


def shuffled_playlist(item, kind):
    """Only with SHUFFLE_PLAYLIST=1: the songs of an artist, album or playlist in random order, as a Plex
    playlist. Replaces the one from the last request, and never touches a playlist it did not make."""
    tracks = [t for t in (item.items() if kind == "playlist" else item.tracks()) if t.type == "track"]
    if len(tracks) < 2:
        return item
    for old in plex.playlists(title=SHUFFLE_TITLE):
        if old.title == SHUFFLE_TITLE:
            if (old.summary or "") not in SHUFFLE_MARKS:
                raise RuntimeError(f"a playlist called {SHUFFLE_TITLE} already exists and is not mine")
            old.delete()
    new = plex.createPlaylist(SHUFFLE_TITLE, items=random.sample(tracks, min(len(tracks), SHUFFLE_MAX)))
    new.editSummary(SHUFFLE_MARK)
    return new


def play_link(item, kind, shuffle):
    """The address that makes Plexamp on the phone start playing the item."""
    extra = ""
    if shuffle and kind != "track":
        if SHUFFLE_PLAYLIST:
            item = shuffled_playlist(item, kind)
        else:
            extra = "&shuffle=1"
    return ("https://listen.plex.tv/player/playback/playMedia?uri=server://"
            f"{plex.machineIdentifier}/com.plexapp.plugins.library{item.key}{extra}")


# ---- web endpoints ---------------------------------------------------------
def _wrong_key():
    log.warning("Rejected request with wrong key from %s", request.remote_addr)


@app.get("/cmd")
def cmd():
    if request.args.get("key") != VOICE_KEY:
        _wrong_key()
        return jsonify(ok=False, message=WRONG_KEY_MESSAGE), 403
    q = request.args.get("q", "").strip()
    if not q:
        return jsonify(ok=False, message="No command"), 400
    try:
        message = handle(q)
        log.info("'%s' -> %s", q, message)
        return jsonify(ok=True, message=message)
    except NotACommand as exc:
        log.info("'%s' -> not a command", q)
        return jsonify(ok=False, message=str(exc)), 400
    except NotFound as exc:
        log.warning("'%s' -> %s", q, exc)
        return jsonify(ok=False, message=str(exc)), 502
    except Exception as exc:
        log.exception("'%s' failed", q)
        return jsonify(ok=False, message=str(exc)), 500


@app.route("/link", methods=["GET", "POST"])
def link():
    """The phone's main entry point. The spoken text comes from ?q=... or the POST body.
    Replies are plain text, and the HTTP status says what the text is:
        200  a Plexamp link to open (the phone opens it; ask /said for the sentence to speak)
        202  a sentence to speak: a control was done (Paused, Volume 50 percent...) or the list of commands
        400  not understood, 404 nothing found, 403 wrong key, 502 Plexamp not reachable: sentence to speak"""
    if request.args.get("key") != VOICE_KEY:
        _wrong_key()
        return WRONG_KEY_MESSAGE, 403, TEXT
    q = request.args.get("q", "").strip() or request.get_data(as_text=True).strip()
    if not q:
        return "No command", 400, TEXT
    try:
        kind, data = interpret(q)
        if kind == "help":
            log.info("'%s' -> help", q)
            return HELP_TEXT, 202, TEXT
        if kind == "control":
            message = do_control(*data)
            log.info("'%s' -> %s", q, message)
            return message, 202, TEXT
        item, shuffle, name, found_kind, fuzzy = resolve_play(*data)
        if not item:
            log.info("'%s' -> not found", q)
            return f"Couldn't find '{name}'", 404, TEXT
        url = play_link(item, found_kind, shuffle)
        remember_said(describe(item, found_kind, shuffle))
        log.info("'%s' -> link for %s '%s'%s%s", q, found_kind, item.title,
                 " (shuffle)" if shuffle else "", " (close match)" if fuzzy else "")
        return url, 200, TEXT
    except NotACommand as exc:
        log.info("'%s' -> not a command", q)
        return str(exc), 400, TEXT
    except NotFound as exc:
        log.warning("'%s' -> %s", q, exc)
        return str(exc), 502, TEXT
    except Exception:
        log.exception("'%s' link failed", q)
        return "Something went wrong on the PC. Check the server log.", 500, TEXT


@app.get("/said")
def said():
    """The sentence to speak for the last play request, such as 'Playing Louise by Bonnie Raitt'."""
    if request.args.get("key") != VOICE_KEY:
        _wrong_key()
        return WRONG_KEY_MESSAGE, 403, TEXT
    with _said_lock:
        message = _last_said
    if not message:
        return "Nothing played yet", 404, TEXT
    return message, 200, {**TEXT, "Cache-Control": "no-store"}


if __name__ == "__main__":
    try:
        refresh_names(plex.library.section(MUSIC_LIBRARY), force=True)
    except Exception as exc:
        log.warning("Could not cache the library at startup: %s", exc)
    threading.Thread(target=keep_cache_fresh, daemon=True).start()
    if BIND_ADDRESS in ("0.0.0.0", "::", ""):
        log.info("Note, not an error: any device on this PC's networks can reach this server, and only "
                 "the voice key protects it. To allow only your Tailscale devices (optional, "
                 "recommended), set BIND_ADDRESS to this PC's Tailscale address. It is an address like "
                 "100.x.y.z, not a key or token. Steps: docs/SERVER.md, 'Who can connect'.")
    log.info("voicetasker_server %s listening on %s:%s", VERSION, BIND_ADDRESS or "0.0.0.0", PORT)
    while True:
        try:
            app.run(host=BIND_ADDRESS or "0.0.0.0", port=PORT, threaded=True)
            break
        except OSError as exc:       # for example Tailscale is not up yet, so its address is not available
            log.warning("Cannot listen on %s:%s (%s). Retrying in 15 seconds.", BIND_ADDRESS, PORT, exc)
            time.sleep(15)
