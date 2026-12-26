package de.cekay.hoshihopper.game

import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Graphics
import com.badlogic.gdx.graphics.GL20
import de.cekay.hoshihopper.audio.FlightAudio
import de.cekay.hoshihopper.data.CloudProgressRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentLinkedQueue

class HoshiHopperGdxGame : ApplicationAdapter() {
    private val commands = ConcurrentLinkedQueue<() -> Unit>()
    private lateinit var scene: NadirRenderer
    private lateinit var audio: FlightAudio
    private val session = FlightSession { cue ->
        audio.play(cue)
        if (cue == Cue.TOUCHDOWN) saveVictory()
    }
    private val hud = MutableStateFlow(Hud())
    val hudState = hud.asStateFlow()
    @Volatile private var graphics: Graphics? = null
    private var sinceSample = 0f

    override fun create() {
        graphics = Gdx.graphics
        scene = NadirRenderer()
        audio = FlightAudio()
        audio.enabled = Gdx.app.getPreferences("nadir").getBoolean("sound", false)
        publish()
    }

    private fun saveVictory() {
        val win = session.snapshot()
        CloudProgressRepository.recordCaveVictory(win.index, win.stars, win.checkpoint, win.seconds.toFloat())
    }

    private fun publish() {
        hud.value = session.snapshot(audio.enabled)
        sinceSample = 0f
    }

    // Don't touch Gdx.app before the fragment has created its GL context.
    private fun submit(command: () -> Unit) {
        commands.add(command)
        graphics?.requestRendering()
    }

    fun start() { submit { session.begin() } }
    fun select(delta: Int) { submit { session.select(delta) } }
    fun showMenu() { submit { session.menu() } }
    fun hold() { submit { session.pause() } }
    fun proceed() { submit { session.proceed() } }
    fun touch(mask: Int) { submit { session.input(mask) } }
    fun keys(mask: Int) { submit { session.input(mask, fromKeys = true) } }
    fun toggleSound() {
        submit {
            audio.enabled = !audio.enabled
            Gdx.app.getPreferences("nadir").putBoolean("sound", audio.enabled).flush()
            audio.play(Cue.BEACON)
        }
    }

    override fun render() {
        val dt = Gdx.graphics.deltaTime
        var changed = false
        while (true) {
            val command = commands.poll() ?: break
            command()
            changed = true
        }
        session.advance(dt.toDouble())
        val phase = session.phase
        val animate = phase == Phase.READY || phase == Phase.FLYING || phase == Phase.CRASH
        if (Gdx.graphics.isContinuousRendering != animate) Gdx.graphics.isContinuousRendering = animate
        audio.thrust(session.left, session.right)
        if (phase == Phase.MENU) {
            if (hud.value.phase != Phase.MENU) scene.unloadSector()
            Gdx.gl.glClearColor(0.016f, 0.039f, 0.082f, 1f)
            Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT)
        } else {
            scene.draw(session.engine, session.left, session.right, session.clock.toFloat(),
                phase == Phase.READY, session.crashAge.toFloat())
        }
        sinceSample += dt
        if (changed || phase != hud.value.phase || (phase == Phase.FLYING && sinceSample >= 1f / 30)) {
            publish()
        }
    }

    override fun pause() {
        session.pause()
        audio.thrust(false, false)
        publish()
    }

    override fun dispose() {
        graphics = null
        audio.dispose()
        scene.dispose()
    }
}
