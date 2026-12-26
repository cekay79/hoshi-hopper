package de.cekay.hoshihopper

import android.os.Bundle
import android.view.View
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.FragmentContainerView
import androidx.fragment.app.commit
import com.badlogic.gdx.backends.android.AndroidFragmentApplication
import de.cekay.hoshihopper.game.GdxCaveFragment
import de.cekay.hoshihopper.game.HoshiHopperGdxGame
import de.cekay.hoshihopper.ui.HoshiHopperOverlayScreen

class MainActivity : FragmentActivity(), AndroidFragmentApplication.Callbacks {

    private val gdxGame = HoshiHopperGdxGame()
    private val fragmentContainerId = View.generateViewId()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Fullscreen Portrait Immersive Mode + Keep Screen Awake while flying
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        hideSystemBars()

        setContent {
            MaterialTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    // Layer 1: 60/120 FPS LibGDX OpenGL ES 2.0 Fullscreen Game View
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            FragmentContainerView(ctx).apply {
                                id = fragmentContainerId
                                post {
                                    if (!isDestroyed && !supportFragmentManager.isStateSaved) {
                                        val existing = supportFragmentManager
                                            .findFragmentByTag(GDX_FRAGMENT_TAG) as? GdxCaveFragment
                                        if (existing == null) {
                                            val frag = GdxCaveFragment().apply {
                                                sharedGame = gdxGame
                                            }
                                            supportFragmentManager.commit {
                                                setReorderingAllowed(true)
                                                replace(fragmentContainerId, frag, GDX_FRAGMENT_TAG)
                                            }
                                        } else {
                                            existing.sharedGame = gdxGame
                                        }
                                    }
                                }
                            }
                        }
                    )

                    // Layer 2: Kids-Anime Jetpack Compose Overlays & 1-Tap OTA Sheet
                    HoshiHopperOverlayScreen(
                        activity = this@MainActivity,
                        game = gdxGame
                    )
                }
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            hideSystemBars()
        }
    }

    private fun hideSystemBars() {
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    override fun exit() {
        // Required by LibGDX AndroidFragmentApplication.Callbacks
    }

    companion object {
        private const val GDX_FRAGMENT_TAG = "hoshi_gdx_cave_fragment"
    }
}
