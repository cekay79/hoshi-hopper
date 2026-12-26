package de.cekay.hoshihopper

import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import com.badlogic.gdx.backends.android.AndroidFragmentApplication
import de.cekay.hoshihopper.game.HoshiHopperGdxGame
import de.cekay.hoshihopper.game.Phase
import de.cekay.hoshihopper.ui.HoshiHopperOverlayScreen

class MainActivity : FragmentActivity(), AndroidFragmentApplication.Callbacks {
    internal val gdxGame = HoshiHopperGdxGame()
    private val held = mutableMapOf<Int, Int>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // Flight controls use raw keys. Keep the software keyboard off the GL surface.
        window.addFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        hideSystemBars()
        // The fixed container ID allows FragmentManager to restore the same view hierarchy.
        setContentView(R.layout.cockpit)
        lifecycleScope.launch {
            gdxGame.hudState.collect { hud ->
                if (hud.phase != Phase.FLYING && hud.phase != Phase.READY) held.clear()
            }
        }
        findViewById<ComposeView>(R.id.overlay).setContent {
            MaterialTheme { HoshiHopperOverlayScreen(this@MainActivity, gdxGame) }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val key = event.keyCode
        if (event.action == KeyEvent.ACTION_UP && held.remove(key) != null) {
            sendKeys()
            return true
        }
        if (event.action != KeyEvent.ACTION_DOWN) return super.dispatchKeyEvent(event)
        val phase = gdxGame.hudState.value.phase
        if (phase == Phase.MENU) {
            when (key) {
                KeyEvent.KEYCODE_DPAD_LEFT -> if (event.repeatCount == 0) gdxGame.select(-1)
                KeyEvent.KEYCODE_DPAD_RIGHT -> if (event.repeatCount == 0) gdxGame.select(1)
                KeyEvent.KEYCODE_ENTER -> if (event.repeatCount == 0) gdxGame.start()
                else -> return super.dispatchKeyEvent(event)
            }
            return true
        }
        if (key == KeyEvent.KEYCODE_P || key == KeyEvent.KEYCODE_ESCAPE) {
            held.clear()
            if (event.repeatCount == 0) {
                if (phase == Phase.PAUSE) gdxGame.proceed() else gdxGame.hold()
            }
            return true
        }
        if (phase != Phase.READY && phase != Phase.FLYING) return super.dispatchKeyEvent(event)
        val mask = when (key) {
            KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_DPAD_LEFT -> 1
            KeyEvent.KEYCODE_D, KeyEvent.KEYCODE_DPAD_RIGHT -> 2
            KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_DPAD_UP -> 3
            else -> return super.dispatchKeyEvent(event)
        }
        if (event.repeatCount == 0) {
            held[key] = mask
            sendKeys()
        }
        return true
    }

    private fun sendKeys() = gdxGame.keys(held.values.fold(0) { a, b -> a or b })

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars() else {
            held.clear()
            gdxGame.hold()
        }
    }

    private fun hideSystemBars() {
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    override fun exit() = finish()
}
