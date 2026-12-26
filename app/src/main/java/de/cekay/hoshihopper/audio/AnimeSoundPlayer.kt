package de.cekay.hoshihopper.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

object AnimeSoundPlayer {

    private const val SAMPLE_RATE = 22_050
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    var muted: Boolean = false

    fun playStar() {
        if (muted) return
        scope.launch {
            playChirp(587.0, 880.0, 0.10, 0.20)
            delay(75)
            playChirp(880.0, 1318.0, 0.16, 0.22)
        }
    }

    fun playBoing() {
        if (muted) return
        scope.launch {
            playChirp(190.0, 390.0, 0.14, 0.22)
        }
    }

    fun playOuch() {
        if (muted) return
        scope.launch {
            playChirp(250.0, 95.0, 0.20, 0.20)
        }
    }

    fun playWin() {
        if (muted) return
        scope.launch {
            val notes = listOf(523.25, 659.25, 783.99, 1046.50)
            for (freq in notes) {
                playChirp(freq, freq * 1.03, 0.15, 0.22)
                delay(90)
            }
        }
    }

    private fun playChirp(freqStart: Double, freqEnd: Double, durationSec: Double, volume: Double) {
        if (muted) return
        val numSamples = (SAMPLE_RATE * durationSec).toInt().coerceAtLeast(256)
        val pcm = ShortArray(numSamples)
        var phase = 0.0
        for (i in 0 until numSamples) {
            val t = i.toDouble() / numSamples.toDouble()
            val freq = freqStart * (freqEnd / freqStart).pow(t)
            val env = (1.0 - t).pow(1.4)
            phase += (2.0 * PI * freq) / SAMPLE_RATE
            val sample = sin(phase) * volume * env
            pcm[i] = (sample * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }

        try {
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(pcm.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()

            track.write(pcm, 0, pcm.size)
            track.play()
            scope.launch {
                delay((durationSec * 1000).toLong() + 140L)
                runCatching {
                    track.stop()
                    track.release()
                }
            }
        } catch (_: Throwable) {
            // Audio hardware unavailable - ignore safely
        }
    }
}
