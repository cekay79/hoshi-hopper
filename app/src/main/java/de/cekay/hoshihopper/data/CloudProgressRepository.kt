package de.cekay.hoshihopper.data

import android.content.Context
import android.content.SharedPreferences
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import de.cekay.hoshihopper.BuildConfig
import de.cekay.hoshihopper.logging.LogLevel
import de.cekay.hoshihopper.logging.RemoteDebugLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlin.math.max
import kotlin.math.min

data class CaveBestRecord(
    val caveIndex: Int,
    val bestStars: Int,
    val bestCrystals: Int,
    val bestTimeMs: Int
)

object CloudProgressRepository {

    private const val PREFS_NAME = "nadir_progress"
    private const val CAVE_COUNT = 4

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var prefs: SharedPreferences
    private var progressListener: ListenerRegistration? = null
    private var initialized = false

    private val _bestStars = MutableStateFlow(List(CAVE_COUNT) { 0 })
    val bestStars: StateFlow<List<Int>> = _bestStars.asStateFlow()

    private fun firestoreDb(): FirebaseFirestore {
        return FirebaseFirestore.getInstance(FirebaseApp.getInstance(), BuildConfig.FIRESTORE_DB_ID)
    }

    fun init(context: Context) {
        if (initialized) return
        initialized = true
        prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        reloadLocalStars()

        FirebaseAuth.getInstance().addAuthStateListener { auth ->
            progressListener?.remove()
            progressListener = null
            val user = auth.currentUser
            if (user != null) {
                attachProgressListener(user)
                scope.launch { pushLocalRecordsToCloud(user) }
            }
        }
    }

    private fun reloadLocalStars() {
        if (!::prefs.isInitialized) return
        _bestStars.value = (0 until CAVE_COUNT).map { idx ->
            prefs.getInt("stars_$idx", 0).coerceIn(0, 3)
        }
    }

    fun recordCaveVictory(caveIndex: Int, earnedStars: Int, crystalsGot: Int, flightTimeSec: Float) {
        if (caveIndex !in 0 until CAVE_COUNT) return
        val clampedStars = earnedStars.coerceIn(1, 3)
        val clampedCrystals = crystalsGot.coerceIn(0, 10)
        val timeMs = (flightTimeSec * 1000f).toInt().coerceIn(1000, 3_600_000)

        val prevStars = if (::prefs.isInitialized) prefs.getInt("stars_$caveIndex", 0) else 0
        val prevCrystals = if (::prefs.isInitialized) prefs.getInt("crystals_$caveIndex", 0) else 0
        val prevTimeMs = if (::prefs.isInitialized) prefs.getInt("time_ms_$caveIndex", 0) else 0

        val mergedStars = max(prevStars, clampedStars)
        val mergedCrystals = max(prevCrystals, clampedCrystals)
        val mergedTimeMs = if (prevTimeMs in 1000..3_600_000) min(prevTimeMs, timeMs) else timeMs

        if (::prefs.isInitialized) {
            prefs.edit()
                .putInt("stars_$caveIndex", mergedStars)
                .putInt("crystals_$caveIndex", mergedCrystals)
                .putInt("time_ms_$caveIndex", mergedTimeMs)
                .apply()
            reloadLocalStars()
        }

        val user = FirebaseAuth.getInstance().currentUser
        if (user != null) {
            scope.launch {
                upsertCloudRecord(
                    user = user,
                    record = CaveBestRecord(
                        caveIndex = caveIndex,
                        bestStars = mergedStars,
                        bestCrystals = mergedCrystals,
                        bestTimeMs = mergedTimeMs
                    )
                )
            }
        }
    }

    private fun attachProgressListener(user: FirebaseUser) {
        progressListener = firestoreDb()
            .collection("users")
            .document(user.uid)
            .collection("cave_progress")
            .limit(20)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null || !::prefs.isInitialized) return@addSnapshotListener
                val editor = prefs.edit()
                var changed = false
                for (doc in snapshot.documents) {
                    // Legacy Hoshi-Hopper records use cave_0 .. cave_2. Never reinterpret them as NADIR.
                    if (!doc.id.startsWith("nadir_")) continue
                    val idx = doc.getLong("caveIndex")?.toInt() ?: continue
                    if (idx !in 0 until CAVE_COUNT) continue
                    val remoteStars = (doc.getLong("bestStars")?.toInt() ?: 0).coerceIn(0, 3)
                    val remoteCrystals = (doc.getLong("bestCrystals")?.toInt() ?: 0).coerceIn(0, 10)
                    val remoteTime = (doc.getLong("bestTimeMs")?.toInt() ?: 0)
                    val localStars = prefs.getInt("stars_$idx", 0)
                    if (remoteStars > localStars) {
                        editor.putInt("stars_$idx", remoteStars)
                        changed = true
                    }
                    if (remoteCrystals > prefs.getInt("crystals_$idx", 0)) {
                        editor.putInt("crystals_$idx", remoteCrystals)
                        changed = true
                    }
                    val localTime = prefs.getInt("time_ms_$idx", 0)
                    if (remoteTime in 1000..3_600_000 && (localTime < 1000 || remoteTime < localTime)) {
                        editor.putInt("time_ms_$idx", remoteTime)
                        changed = true
                    }
                }
                if (changed) {
                    editor.apply()
                    reloadLocalStars()
                }
            }
    }

    private suspend fun pushLocalRecordsToCloud(user: FirebaseUser) {
        if (!::prefs.isInitialized) return
        for (idx in 0 until CAVE_COUNT) {
            val stars = prefs.getInt("stars_$idx", 0)
            if (stars in 1..3) {
                val crystals = prefs.getInt("crystals_$idx", 0).coerceIn(0, 10)
                val timeMs = prefs.getInt("time_ms_$idx", 30_000).coerceIn(1000, 3_600_000)
                upsertCloudRecord(user, CaveBestRecord(idx, stars, crystals, timeMs))
            }
        }
    }

    private suspend fun upsertCloudRecord(user: FirebaseUser, record: CaveBestRecord) {
        try {
            val docData = mapOf(
                "ownerId" to user.uid.take(128),
                "caveIndex" to record.caveIndex.coerceIn(0, 20),
                "bestStars" to record.bestStars.coerceIn(1, 3),
                "bestCrystals" to record.bestCrystals.coerceIn(0, 10),
                "bestTimeMs" to record.bestTimeMs.coerceIn(1000, 3_600_000),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            firestoreDb()
                .collection("users")
                .document(user.uid)
                .collection("cave_progress")
                .document("nadir_${record.caveIndex}")
                .set(docData)
                .await()
        } catch (t: Throwable) {
            RemoteDebugLogger.log(
                LogLevel.WARN,
                "ProgressSync",
                "Konnte Höhlen-Rekord nicht synchronisieren: ${t.message}"
            )
        }
    }
}
