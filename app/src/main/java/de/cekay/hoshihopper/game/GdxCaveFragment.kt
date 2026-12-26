package de.cekay.hoshihopper.game

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration
import com.badlogic.gdx.backends.android.AndroidFragmentApplication

class GdxCaveFragment : AndroidFragmentApplication() {

    var sharedGame: HoshiHopperGdxGame? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val game = sharedGame ?: HoshiHopperGdxGame().also { sharedGame = it }
        val config = AndroidApplicationConfiguration().apply {
            useAccelerometer = false
            useCompass = false
            useGyroscope = false
            useImmersiveMode = true
            numSamples = 2
        }
        return initializeForView(game, config)
    }
}
