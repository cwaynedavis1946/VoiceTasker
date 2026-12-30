# What you can say

You do not need exact phrases. Polite extras are ignored ("please", "can you", "could you please", "I want to hear",
"hey google", "for me", "thanks"), and several wordings mean the same thing. Say "list commands" at any time to hear a short
summary.

## Playing music

    play louise by bonnie raitt          a song by an artist
    play nick of time by bonnie raitt    an album by an artist
    play bonnie raitt louise             the artist first works too: "lana del rey's greatest hits"
    play bonnie raitt                    an artist (also: play some bonnie raitt, play music by bonnie raitt)
    play vocal jazz                      a playlist, artist, album or song name (tried in that order)
    play playlist vocal jazz             say which it is: playlist / artist / album / song
    shuffle bonnie raitt                 add "shuffle" anywhere to shuffle
    put on ..., listen to ..., I want to hear ..., start ...     work like "play"

- "X by Y" is the most reliable way to name a song or album. It finds the artist, then looks only inside that artist's music.
- Capitals, punctuation and small words are ignored: "play beauty and the ruin" finds "The Beauty in the Ruin".
- Small misspellings are tolerated. A name that is misheard badly needs an alias (see SERVER.md).
- Saying only a name ("play louise") looks for a playlist, artist or album with exactly that name, then a song with exactly that
  name, and only then for names that contain it. Many songs share a title, so add "by" and the artist to get the right one.
- If the title is right but the artist was misheard ("taking my seat by alexis cold"), it finds the artist from the title.
- Saying whether it is a song, album, artist or playlist is fine, and helps when names clash: "play the album nick of time", "play the song louise".
- After a play request you hear what was found, such as "Playing Louise by Bonnie Raitt". If nothing matches you hear
  "Couldn't find ...".

## Controls

    pause, pause the music, pause it, hold on
    resume, continue, keep playing, play music, start the music
    stop, stop the music, turn it off, that's enough
    next, skip, next song, skip this song, go to the next track
    previous, back, go back                    the song before this one
    start over, restart, play it again         the same song from the beginning
    louder, quieter, turn it up, turn it down, a little louder, lower the volume, lower the music, volume up, volume down
    volume 40, set the volume to 40, volume to 40 percent, volume max, volume fifty
    list commands, help, what can I say

- You hear a short confirmation: "Paused", "Next song", "Volume 60 percent".
- The app does these on the phone itself. Through the PC they work slightly differently (see Playback controls in SETTINGS.md).
- pause and resume keep your place. On the phone, stop does the same as pause. Through the PC, stop ends playback and clears the queue, so resume does nothing after stop.
- volume is a percentage from 0 to 100 (of the phone's own volume, or of Plexamp's volume through the PC). On one test setup 10 was almost silent, 50 about right. louder and quieter move
  the volume by 10 percent. Numbers over 100 count as 100, and spoken numbers such as "fifty" or "twenty five" work.
- previous goes to the song before, however long the current one has played. On the first track, or with a single song playing, there
  is nothing earlier, so it restarts the song.
- A single song is a one-song queue. When it ends (or on next), Plexamp does whatever it is set to do after a queue,
  which can be playing something unrelated. Ask for the album, artist or a playlist to keep related music going.
- Through the PC, if Plexamp is not open on the phone you hear "Plexamp isn't answering".

## What is refused

Anything that is not a command, such as a single word or background speech, is refused with a short message and nothing
starts playing. Two commands in one sentence ("pause and then next") are refused too: say them one at a time.

## When it does not understand

The phone often has more than one guess at what you said. The app uses the first guess that is a command, so an odd first guess need not matter.

It says so and listens one more time after the beep. The same happens after "list commands", and after "play" or "volume" with nothing
behind it. If you say nothing the second time, it closes with a short tone.

## Closing Voice Tasker

Say "quit", "cancel", "never mind", "done", "that's all" or "stop listening" at any beep, tap the screen, or press Back. This
is for when you opened it by accident; otherwise it closes by itself after one command. Plain "stop" is different:
it stops the music.
