package de.cekay.hoshihopper.audio

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.audio.Sound
import com.badlogic.gdx.utils.Disposable
import de.cekay.hoshihopper.game.Cue

/** Short locally synthesized samples. Start the engine loop only while a nozzle is firing. */
internal class FlightAudio : Disposable {
    private val motor = load("motor")
    private val cues = Cue.entries.associateWith { load(it.name.lowercase()) }
    private var playing = 0
    private var stream = -1L
    var enabled = false
        set(value) {
            field = value
            if (!value) {
                thrust(false, false)
                cues.values.forEach { it?.stop() }
            }
        }

    private fun load(id: String): Sound? = runCatching {
        Gdx.audio.newSound(Gdx.files.internal("nadir/$id.wav"))
    }.getOrNull()

    fun play(cue: Cue) {
        if (enabled) cues[cue]?.play()
    }

    fun thrust(left: Boolean, right: Boolean) {
        val count = when {
            !enabled -> 0
            left && right -> 2
            left || right -> 1
            else -> 0
        }
        if (count == playing || motor == null) return
        val volume = count * 0.35f
        when {
            count == 0 -> motor.stop()
            playing == 0 -> {
                stream = motor.loop(volume)
                if (stream < 0) return
            }
            else -> motor.setVolume(stream, volume)
        }
        playing = count
    }

    override fun dispose() {
        motor?.dispose()
        cues.values.forEach { it?.dispose() }
    }
}
