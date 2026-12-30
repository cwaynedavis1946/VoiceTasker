package io.github.cwaynedavis.voicetasker

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

/**
 * The app's sounds: one when it starts listening and one when it closes. They are made here instead of using
 * Android's own beeps, so there can be a choice (see the settings) and they do not sound like Google's.
 */
object Sounds {

    /** A note: pitch in Hz, length in ms, and how fast it fades (higher is shorter and drier; 0 holds it). */
    private class Note(val pitch: Double, val ms: Int, val fade: Double)

    private const val RATE = 44_100
    private const val EDGE_MS = 6        // without it every note starts and ends with a click

    private val LISTENING = mapOf(
        Settings.SOUND_DING to listOf(Note(988.0, 300, 4.0)),
        Settings.SOUND_TWO to listOf(Note(659.0, 110, 2.0), Note(880.0, 190, 3.5)),
        Settings.SOUND_LOW to listOf(Note(494.0, 180, 1.0)),
        Settings.SOUND_KNOCK to listOf(Note(1175.0, 90, 7.0))
    )
    private val CLOSING = mapOf(
        Settings.SOUND_DING to listOf(Note(659.0, 300, 4.0)),
        Settings.SOUND_TWO to listOf(Note(880.0, 110, 2.0), Note(659.0, 190, 3.5)),
        Settings.SOUND_LOW to listOf(Note(330.0, 180, 1.0)),
        Settings.SOUND_KNOCK to listOf(Note(740.0, 90, 7.0))
    )
    private val LEVEL = mapOf(
        Settings.LOUDNESS_SOFT to 0.25, Settings.LOUDNESS_MEDIUM to 0.5, Settings.LOUDNESS_LOUD to 0.95
    )

    /** Plays it and returns at once, with how long it lasts in ms. */
    fun listening(sound: Int, loudness: Int): Long {
        play(LISTENING[sound], loudness)
        return LISTENING[sound].orEmpty().sumOf { it.ms }.toLong()
    }

    fun closing(sound: Int, loudness: Int) = play(CLOSING[sound], loudness)

    private fun samples(notes: List<Note>, level: Double): ShortArray {
        val out = ArrayList<Short>()
        val edge = RATE * EDGE_MS / 1000
        for (note in notes) {
            val count = RATE * note.ms / 1000
            for (i in 0 until count) {
                val angle = 2 * PI * note.pitch * i / RATE
                val wave = (sin(angle) + 0.25 * sin(2 * angle) + 0.1 * sin(3 * angle)) / 1.2
                val shape = exp(-note.fade * i / count) * min(1.0, min(i, count - 1 - i) / edge.toDouble())
                out.add((wave * shape * level * Short.MAX_VALUE).toInt().toShort())
            }
        }
        return out.toShortArray()
    }

    private fun play(notes: List<Note>?, loudness: Int) {
        if (notes == null) return
        try {
            val data = samples(notes, LEVEL[loudness] ?: 0.5)
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(data.size * 2)
                .build()
            track.write(data, 0, data.size)
            track.play()
            // its own handler, so the clean-up also happens when the app is closing
            Handler(Looper.getMainLooper()).postDelayed({ track.release() }, 1_500)
        } catch (e: RuntimeException) {
            // no sound is fine
        }
    }
}
