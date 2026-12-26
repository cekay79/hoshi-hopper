package de.cekay.hoshihopper

import android.app.Application
import com.google.firebase.FirebaseApp
import de.cekay.hoshihopper.data.CloudProgressRepository
import de.cekay.hoshihopper.logging.RemoteDebugLogger

class HoshiHopperApp : Application() {
    override fun onCreate() {
        super.onCreate()
        FirebaseApp.initializeApp(this)
        RemoteDebugLogger.init(this)
        CloudProgressRepository.init(this)
    }
}
