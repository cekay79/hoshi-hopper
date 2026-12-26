package de.cekay.hoshihopper.ui

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import de.cekay.hoshihopper.BuildConfig
import de.cekay.hoshihopper.audio.AnimeSoundPlayer
import de.cekay.hoshihopper.auth.GoogleAuthHelper
import de.cekay.hoshihopper.data.CloudProgressRepository
import de.cekay.hoshihopper.game.CaveCatalog
import de.cekay.hoshihopper.game.GameHudSnapshot
import de.cekay.hoshihopper.game.HoshiHopperGdxGame
import de.cekay.hoshihopper.game.MikaMood
import de.cekay.hoshihopper.game.SafeLandingHint
import de.cekay.hoshihopper.game.ScreenMode
import de.cekay.hoshihopper.game.ThrusterLogic
import de.cekay.hoshihopper.logging.LogLevel
import de.cekay.hoshihopper.logging.RemoteDebugLogger
import de.cekay.hoshihopper.ota.InstallAttemptResult
import de.cekay.hoshihopper.ota.OtaReleaseInfo
import de.cekay.hoshihopper.ota.OtaUpdateManager
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

@Composable
fun HoshiHopperOverlayScreen(
    activity: Activity,
    game: HoshiHopperGdxGame
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val hud by game.hudState.collectAsState()
    val bestStars by CloudProgressRepository.bestStars.collectAsState()
    val currentUser by RemoteDebugLogger.currentUser.collectAsState()
    val cloudStatus by RemoteDebugLogger.cloudStatus.collectAsState()
    val logs by RemoteDebugLogger.logs.collectAsState()

    var muted by remember { mutableStateOf(AnimeSoundPlayer.muted) }
    var showCaveSelector by remember { mutableStateOf(false) }
    var showPhysicsFromTitle by remember { mutableStateOf(false) }
    var showOtaCloudModal by remember { mutableStateOf(false) }

    // 1-Tap OTA Updater state
    var otaInfo by remember { mutableStateOf<OtaReleaseInfo?>(null) }
    var otaChecking by remember { mutableStateOf(false) }
    var otaStatusMsg by remember { mutableStateOf("Prüfe auf neue GitHub-Commits...") }
    var otaDownloadPct by remember { mutableIntStateOf(-1) }
    var pendingInstallFile by remember { mutableStateOf<File?>(null) }

    fun checkOtaNow(silent: Boolean = false) {
        if (otaChecking) return
        otaChecking = true
        if (!silent) otaStatusMsg = "Prüfe Branch '${BuildConfig.OTA_RELEASE_TAG}'..."
        scope.launch {
            try {
                val info = OtaUpdateManager.fetchReleaseInfo(
                    githubRepo = BuildConfig.GITHUB_REPO,
                    releaseTag = BuildConfig.OTA_RELEASE_TAG,
                    currentVersionCode = BuildConfig.VERSION_CODE
                )
                otaInfo = info
                otaStatusMsg = if (info.isUpdateAvailable) {
                    "Neues Build verfügbar: ${info.releaseTitle}"
                } else {
                    "Aktuellstes Build (#${BuildConfig.VERSION_CODE}) installiert."
                }
            } catch (t: Throwable) {
                otaStatusMsg = t.message ?: "OTA-Check fehlgeschlagen."
            } finally {
                otaChecking = false
            }
        }
    }

    // Automatically check for new commit builds on app start
    LaunchedEffect(Unit) {
        checkOtaNow(silent = true)
    }

    // Auto-resume APK installation after returning from Unknown Sources permission toggle
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, pendingInstallFile) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val file = pendingInstallFile
                if (file != null && OtaUpdateManager.canInstallPackages(context)) {
                    pendingInstallFile = null
                    OtaUpdateManager.triggerApkInstall(context, file)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val selectedCave = CaveCatalog.caves.getOrElse(hud.caveIndex) { CaveCatalog.caves.first() }
    val isDirect = hud.tuning.thrusterLogic == ThrusterLogic.DIRECT

    Box(modifier = Modifier.fillMaxSize()) {

        // ==================== 1. IN-GAME HUD OVERLAY ====================
        if (hud.screen != ScreenMode.TITLE) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                // Row 1: Pilot Mika Live Comms + Star Counter + Mute + Pause
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    CelCard(
                        modifier = Modifier.weight(1f, fill = false),
                        cornerRadius = 16.dp,
                        borderWidth = 2.5.dp,
                        shadowOffset = 3.dp,
                        contentPadding = 6.dp
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(AnimeSky)
                                    .border(2.dp, AnimeInk, RoundedCornerShape(11.dp))
                            ) {
                                MikaPortraitCanvas(
                                    mood = hud.mikaMood,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Column(modifier = Modifier.padding(end = 4.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(
                                        text = "MIKA",
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Black,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(AnimeOrange)
                                            .padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                    Text(
                                        text = selectedCave.gravityLabel.substringBefore("•").trim(),
                                        color = AnimeInk.copy(alpha = 0.75f),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                                Text(
                                    text = hud.mikaSpeech,
                                    color = AnimeInk,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CelCard(
                            cornerRadius = 13.dp,
                            borderWidth = 2.5.dp,
                            shadowOffset = 3.dp,
                            contentPadding = 7.dp
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text("★", color = Color(0xFFF59F00), fontSize = 15.sp, fontWeight = FontWeight.Black)
                                Text(
                                    text = "${hud.starsCollected}/${hud.totalStars}",
                                    color = AnimeInk,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }

                        CelButton(
                            onClick = {
                                muted = !muted
                                AnimeSoundPlayer.muted = muted
                            },
                            backgroundColor = AnimeCream,
                            cornerRadius = 12.dp,
                            contentPaddingHorizontal = 9.dp,
                            contentPaddingVertical = 7.dp
                        ) {
                            Text(if (muted) "🔇" else "🔊", fontSize = 13.sp)
                        }

                        CelButton(
                            onClick = { game.setPaused(true) },
                            backgroundColor = AnimeGold,
                            cornerRadius = 12.dp,
                            contentPaddingHorizontal = 10.dp,
                            contentPaddingVertical = 7.dp
                        ) {
                            Text("⏸", color = AnimeInk, fontSize = 13.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }

                // Row 2: Shield Hearts + 1-Tap 2-Finger Logic Switch + Fuel Energy Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CelCard(
                        cornerRadius = 12.dp,
                        borderWidth = 2.3.dp,
                        shadowOffset = 2.dp,
                        contentPadding = 6.dp
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            for (i in 1..3) {
                                Text(
                                    text = "♥",
                                    color = if (i <= hud.hearts) AnimePink else Color(0xFFCED4DA),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }
                    }

                    CelButton(
                        onClick = { game.toggleThrusterLogic() },
                        backgroundColor = AnimeCream,
                        cornerRadius = 11.dp,
                        contentPaddingHorizontal = 8.dp,
                        contentPaddingVertical = 5.dp
                    ) {
                        Text(
                            text = if (isDirect) "⇄ L=Links" else "⇄ Echt-Düse",
                            color = AnimeInk,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black
                        )
                    }

                    // Energy Capsule Bar
                    Box(
                        modifier = Modifier
                            .width(138.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(AnimeInk)
                            .padding(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text("⚡", color = AnimeGold, fontSize = 11.sp, fontWeight = FontWeight.Black)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(11.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0xFF2B3A5E))
                            ) {
                                val barColor = when {
                                    hud.fuelPct > 45 -> AnimeMint
                                    hud.fuelPct > 20 -> AnimeGold
                                    else -> AnimeOrange
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth((hud.fuelPct / 100f).coerceIn(0f, 1f))
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(barColor)
                                )
                            }
                            Text(
                                text = "${hud.fuelPct}%",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }
                }

                // Live Safe-Landing Approach Pill
                if (hud.safeLandingHint != SafeLandingHint.NONE) {
                    val isSafe = hud.safeLandingHint == SafeLandingHint.SAFE
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        CelCard(
                            backgroundColor = if (isSafe) AnimeMint else Color(0xFFFFA8A8),
                            cornerRadius = 14.dp,
                            borderWidth = 2.5.dp,
                            shadowOffset = 2.dp,
                            contentPadding = 6.dp
                        ) {
                            Text(
                                text = if (isSafe) "✓ SANFT LANDEN" else "⚠ BREMSEN! BEIDE DAUMEN HALTEN",
                                color = AnimeInk,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }
                }
            }
        }

        // ==================== 2. NON-BLOCKING BOTTOM 2-FINGER LABELS ====================
        if (hud.screen == ScreenMode.PLAYING) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 15.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AnimatedVisibility(
                    visible = !hud.hasFlownOnce,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    CelCard(
                        backgroundColor = AnimeCream.copy(alpha = 0.95f),
                        cornerRadius = 16.dp,
                        borderWidth = 2.5.dp,
                        shadowOffset = 3.dp,
                        contentPadding = 9.dp
                    ) {
                        Text(
                            text = "👐 2-Daumen: Links / Rechts = Lenken • Beide zusammen = Voller Schub ▲",
                            color = AnimeInk,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                // Non-clickable labels aligned over LibGDX's bottom touch indicator capsules
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isDirect) "◀ LINKS" else "🔥 DÜSE L",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.width(104.dp),
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "▲ BEIDE",
                        color = AnimeGold,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = if (isDirect) "RECHTS ▶" else "DÜSE R 🔥",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.width(104.dp),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        // ==================== 3. ANIME TITLE MENU OVERLAY ====================
        if (hud.screen == ScreenMode.TITLE) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color(0x6613294B),
                                Color.Transparent,
                                Color(0xCC0E1D38)
                            )
                        )
                    )
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 20.dp, vertical = 14.dp)
            ) {
                // Top Row: OTA/Cloud Status Pill + Sound Toggle
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val hasUpdate = otaInfo?.isUpdateAvailable == true
                    CelButton(
                        onClick = { showOtaCloudModal = true },
                        backgroundColor = if (hasUpdate) AnimeMint else AnimeCream,
                        cornerRadius = 20.dp,
                        contentPaddingHorizontal = 12.dp,
                        contentPaddingVertical = 7.dp
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (hasUpdate) AnimeOrange else Color(0xFF20C997))
                            )
                            Text(
                                text = if (hasUpdate) {
                                    "🚀 Update #${otaInfo?.remoteVersionCode} bereit!"
                                } else {
                                    "cekay79 • Build #${BuildConfig.VERSION_CODE}"
                                },
                                color = AnimeInk,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }

                    CelButton(
                        onClick = {
                            muted = !muted
                            AnimeSoundPlayer.muted = muted
                        },
                        backgroundColor = AnimeCream,
                        cornerRadius = 14.dp,
                        contentPaddingHorizontal = 11.dp,
                        contentPaddingVertical = 7.dp
                    ) {
                        Text(
                            text = if (muted) "🔇 Stumm" else "🔊 Ton",
                            color = AnimeInk,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }

                // Center Hero Title & Mika Mascot Card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CelCard(
                        backgroundColor = AnimeOrange,
                        cornerRadius = 20.dp,
                        borderWidth = 2.5.dp,
                        shadowOffset = 3.dp,
                        contentPadding = 6.dp
                    ) {
                        Text(
                            text = "★ STERNEN-KADETTIN MIKA & PIKO ★",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier.padding(horizontal = 6.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    CelCard(
                        backgroundColor = AnimeGold,
                        cornerRadius = 26.dp,
                        borderWidth = 3.5.dp,
                        shadowOffset = 6.dp,
                        contentPadding = 14.dp
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "HOSHI\nHOPPER!",
                                color = AnimeInk,
                                fontSize = 38.sp,
                                lineHeight = 38.sp,
                                fontWeight = FontWeight.Black,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "2-Daumen Zwillingsdüsen-Abenteuer",
                                color = Color(0xFFB4430E),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Black,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    CelCard(
                        modifier = Modifier.fillMaxWidth(),
                        backgroundColor = AnimeCream,
                        cornerRadius = 24.dp
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(AnimeSky)
                                    .border(2.5.dp, AnimeInk, RoundedCornerShape(16.dp))
                            ) {
                                MikaPortraitCanvas(
                                    mood = MikaMood.HAPPY,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Column {
                                Text(
                                    text = "ZWILLINGSDÜSEN BEREIT!",
                                    color = Color(0xFFE8590C),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black
                                )
                                Text(
                                    text = "Tippe Links / Rechts zum Lenken und halte beide Daumen gleichzeitig für vollen Aufwärtsschub!",
                                    color = AnimeInk,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // Bottom Action Buttons
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CelButton(
                        onClick = { game.startCaveFlight(hud.caveIndex) },
                        modifier = Modifier.fillMaxWidth(),
                        backgroundColor = AnimeGold,
                        cornerRadius = 20.dp,
                        contentPaddingVertical = 14.dp
                    ) {
                        Text(
                            text = "🚀 ABFLUG STARTEN!",
                            color = AnimeInk,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Black
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CelButton(
                            onClick = { showCaveSelector = true },
                            modifier = Modifier.weight(1f),
                            backgroundColor = AnimeBlue,
                            cornerRadius = 16.dp,
                            contentPaddingVertical = 11.dp
                        ) {
                            Text(
                                text = "🗺️ ${selectedCave.shortName}",
                                color = AnimeInk,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Black,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        CelButton(
                            onClick = { showPhysicsFromTitle = true },
                            modifier = Modifier.weight(1f),
                            backgroundColor = AnimeCream,
                            cornerRadius = 16.dp,
                            contentPaddingVertical = 11.dp
                        ) {
                            Text(
                                text = "⚙️ Flug-Physik",
                                color = AnimeInk,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }
                }
            }
        }

        // ==================== 4. CAVE SELECTOR MODAL ====================
        if (showCaveSelector) {
            ModalScrim {
                CelCard(
                    modifier = Modifier.fillMaxWidth(),
                    backgroundColor = AnimeCream,
                    cornerRadius = 26.dp
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "PLANETEN-KARTE",
                                    color = Color(0xFFE8590C),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black
                                )
                                Text(
                                    text = "Wähle deine Höhle",
                                    color = AnimeInk,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                            CelButton(
                                onClick = { showCaveSelector = false },
                                backgroundColor = Color(0xFFFFE3E3),
                                cornerRadius = 12.dp,
                                contentPaddingHorizontal = 12.dp,
                                contentPaddingVertical = 7.dp
                            ) {
                                Text("✕", color = AnimeInk, fontWeight = FontWeight.Black)
                            }
                        }

                        CaveCatalog.caves.forEachIndexed { idx, cave ->
                            val stars = bestStars.getOrElse(idx) { 0 }
                            val isSelected = idx == hud.caveIndex
                            CelButton(
                                onClick = {
                                    showCaveSelector = false
                                    game.selectCavePreview(idx)
                                    game.startCaveFlight(idx)
                                },
                                modifier = Modifier.fillMaxWidth(),
                                backgroundColor = if (isSelected) AnimeGold else Color.White,
                                cornerRadius = 18.dp,
                                contentPaddingHorizontal = 12.dp,
                                contentPaddingVertical = 10.dp
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = cave.planet,
                                                color = Color.White,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Black,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(Color(cave.palette.rockFillHex))
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                            Text(
                                                text = cave.gravityLabel,
                                                color = AnimeInk.copy(alpha = 0.8f),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                        }
                                        Text(
                                            text = "${idx + 1}. ${cave.name}",
                                            color = AnimeInk,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Black,
                                            modifier = Modifier.padding(top = 3.dp)
                                        )
                                        Text(
                                            text = cave.description,
                                            color = AnimeInk.copy(alpha = 0.78f),
                                            fontSize = 11.sp,
                                            lineHeight = 14.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(horizontalAlignment = Alignment.End) {
                                        Row {
                                            for (s in 1..3) {
                                                Text(
                                                    text = "★",
                                                    color = if (s <= stars) Color(0xFFF59F00) else Color(0xFFCED4DA),
                                                    fontSize = 16.sp,
                                                    fontWeight = FontWeight.Black
                                                )
                                            }
                                        }
                                        Text(
                                            text = "Fliegen ▶",
                                            color = Color.White,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Black,
                                            modifier = Modifier
                                                .padding(top = 6.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(AnimeInk)
                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // ==================== 5. PAUSE & PHYSICS TUNER MODAL ====================
        if (hud.screen == ScreenMode.PAUSED || showPhysicsFromTitle) {
            PhysicsAndPauseModal(
                hud = hud,
                isFromTitle = showPhysicsFromTitle && hud.screen == ScreenMode.TITLE,
                onResume = {
                    showPhysicsFromTitle = false
                    if (hud.screen == ScreenMode.PAUSED) game.setPaused(false)
                },
                onRestart = {
                    showPhysicsFromTitle = false
                    game.startCaveFlight(hud.caveIndex)
                },
                onHome = {
                    showPhysicsFromTitle = false
                    game.returnToTitle()
                },
                onOpenOta = {
                    showPhysicsFromTitle = false
                    showOtaCloudModal = true
                },
                game = game
            )
        }

        // ==================== 6. VICTORY / RESCUE RESULT MODAL ====================
        if (hud.screen == ScreenMode.RESULT) {
            ResultModal(
                hud = hud,
                onNextCave = {
                    val next = (hud.caveIndex + 1) % CaveCatalog.caves.size
                    game.startCaveFlight(next)
                },
                onRetry = { game.startCaveFlight(hud.caveIndex) },
                onHome = { game.returnToTitle() }
            )
        }

        // ==================== 7. CEKAY79 OTA & CLOUD LOGS MODAL ====================
        if (showOtaCloudModal) {
            ModalScrim {
                CelCard(
                    modifier = Modifier.fillMaxWidth(),
                    backgroundColor = AnimeCream,
                    cornerRadius = 26.dp
                ) {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "CEKAY79 SMARTPHONE-WORKFLOW",
                                    color = Color(0xFF087F5B),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Black
                                )
                                Text(
                                    text = "1-Tap OTA & Cloud-Sync",
                                    color = AnimeInk,
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                            CelButton(
                                onClick = { showOtaCloudModal = false },
                                backgroundColor = Color(0xFFFFE3E3),
                                cornerRadius = 12.dp,
                                contentPaddingHorizontal = 12.dp,
                                contentPaddingVertical = 6.dp
                            ) {
                                Text("✕", color = AnimeInk, fontWeight = FontWeight.Black)
                            }
                        }

                        // Section A: Automatic Commit -> APK 1-Tap OTA Updater
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.White)
                                .border(2.dp, AnimeInk, RoundedCornerShape(16.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "🔄 In-App OTA Updater (${BuildConfig.GITHUB_REPO})",
                                color = AnimeInk,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Black
                            )
                            Text(
                                text = "Installiert: Build #${BuildConfig.VERSION_CODE} (v${BuildConfig.VERSION_NAME})",
                                color = AnimeInk.copy(alpha = 0.8f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = otaStatusMsg,
                                color = if (otaInfo?.isUpdateAvailable == true) Color(0xFF087F5B) else AnimeInk,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            val notes = otaInfo?.releaseNotes.orEmpty()
                            if (notes.isNotBlank()) {
                                Text(
                                    text = "Commit-Notiz: $notes",
                                    color = AnimeInk.copy(alpha = 0.75f),
                                    fontSize = 11.sp
                                )
                            }

                            if (otaDownloadPct in 0..100) {
                                LinearProgressIndicator(
                                    progress = { otaDownloadPct / 100f },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                    color = AnimeMint,
                                    trackColor = Color(0xFFE9ECEF)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CelButton(
                                    onClick = { checkOtaNow(silent = false) },
                                    modifier = Modifier.weight(1f),
                                    backgroundColor = AnimeGold,
                                    enabled = !otaChecking && otaDownloadPct !in 0..99,
                                    cornerRadius = 12.dp
                                ) {
                                    Text(
                                        text = if (otaChecking) "Prüfe..." else "🔄 Auf neues Build prüfen",
                                        color = AnimeInk,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                }

                                val targetInfo = otaInfo
                                if (targetInfo != null) {
                                    CelButton(
                                        onClick = {
                                            scope.launch {
                                                try {
                                                    otaDownloadPct = 1
                                                    otaStatusMsg = "Lade ${targetInfo.apkFileName}..."
                                                    val apkFile = OtaUpdateManager.downloadApk(
                                                        context = context,
                                                        downloadUrl = targetInfo.apkDownloadUrl,
                                                        onProgressPercent = { pct -> otaDownloadPct = pct }
                                                    )
                                                    otaDownloadPct = -1
                                                    when (val res = OtaUpdateManager.triggerApkInstall(context, apkFile)) {
                                                        is InstallAttemptResult.InstallerLaunched -> {
                                                            otaStatusMsg = "Android-Installer geöffnet!"
                                                        }
                                                        is InstallAttemptResult.NeedsInstallPermission -> {
                                                            pendingInstallFile = apkFile
                                                            otaStatusMsg = "Bitte Installation erlauben – startet danach automatisch."
                                                        }
                                                        is InstallAttemptResult.Failed -> {
                                                            otaStatusMsg = res.reason
                                                        }
                                                    }
                                                } catch (t: Throwable) {
                                                    otaDownloadPct = -1
                                                    otaStatusMsg = "Download-Fehler: ${t.message}"
                                                }
                                            }
                                        },
                                        modifier = Modifier.weight(1f),
                                        backgroundColor = if (targetInfo.isUpdateAvailable) AnimeMint else Color(0xFFE9ECEF),
                                        cornerRadius = 12.dp
                                    ) {
                                        Text(
                                            text = if (targetInfo.isUpdateAvailable) "🚀 Jetzt installieren" else "↻ Neu installieren",
                                            color = AnimeInk,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Black
                                        )
                                    }
                                }
                            }
                        }

                        // Section B: Optional 1-Tap Google Cloud Login (Firestore Progress & Debug Logs)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.White)
                                .border(2.dp, AnimeInk, RoundedCornerShape(16.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "☁️ Cloud-Save & Smartphone-Logs (${BuildConfig.FIRESTORE_DB_ID})",
                                color = AnimeInk,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Black
                            )
                            Text(
                                text = cloudStatus,
                                color = AnimeInk.copy(alpha = 0.8f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (currentUser == null) {
                                    CelButton(
                                        onClick = {
                                            scope.launch {
                                                GoogleAuthHelper.signInWithGoogle(activity)
                                            }
                                        },
                                        modifier = Modifier.weight(1f),
                                        backgroundColor = AnimeSky,
                                        cornerRadius = 12.dp
                                    ) {
                                        Text(
                                            text = "🔑 Google Cloud-Sync verbinden",
                                            color = AnimeInk,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Black
                                        )
                                    }
                                } else {
                                    CelButton(
                                        onClick = { GoogleAuthHelper.signOut() },
                                        modifier = Modifier.weight(1f),
                                        backgroundColor = Color(0xFFFFE3E3),
                                        cornerRadius = 12.dp
                                    ) {
                                        Text(
                                            text = "Abmelden (${currentUser?.displayName ?: "Aktiv"})",
                                            color = AnimeInk,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Black,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                CelButton(
                                    onClick = {
                                        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cb.setPrimaryClip(ClipData.newPlainText("HoshiHopperLogs", RemoteDebugLogger.formatLogsForClipboard()))
                                        Toast.makeText(context, "Debug-Logs kopiert!", Toast.LENGTH_SHORT).show()
                                    },
                                    backgroundColor = AnimeCream,
                                    cornerRadius = 12.dp
                                ) {
                                    Text(
                                        text = "📋 Logs (${logs.size})",
                                        color = AnimeInk,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                }
                            }

                            if (logs.isNotEmpty()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFF182542))
                                        .padding(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    logs.take(4).forEach { entry ->
                                        Text(
                                            text = "[${entry.timestampLabel}] ${entry.tag}: ${entry.message}",
                                            color = Color(0xFFE9ECEF),
                                            fontSize = 10.sp,
                                            fontFamily = FontFamily.Monospace,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PhysicsAndPauseModal(
    hud: GameHudSnapshot,
    isFromTitle: Boolean,
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onHome: () -> Unit,
    onOpenOta: () -> Unit,
    game: HoshiHopperGdxGame
) {
    val tuning = hud.tuning
    val isDirect = tuning.thrusterLogic == ThrusterLogic.DIRECT

    ModalScrim {
        CelCard(
            modifier = Modifier.fillMaxWidth(),
            backgroundColor = AnimeCream,
            cornerRadius = 26.dp
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "2-FINGER STEUERUNG & PHYSIK",
                            color = Color(0xFF1C7ED6),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black
                        )
                        Text(
                            text = if (isFromTitle) "Fluggefühl anpassen" else "Pause & Fluggefühl",
                            color = AnimeInk,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                    CelButton(
                        onClick = onResume,
                        backgroundColor = AnimeMint,
                        cornerRadius = 12.dp,
                        contentPaddingHorizontal = 12.dp,
                        contentPaddingVertical = 7.dp
                    ) {
                        Text(
                            text = if (isFromTitle) "✓ Fertig" else "▶ Weiter",
                            color = AnimeInk,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFFF1F3F5))
                        .border(2.dp, AnimeInk, RoundedCornerShape(16.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("🎛️ 2-Finger-Logik", color = AnimeInk, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                        CelButton(
                            onClick = { game.toggleThrusterLogic() },
                            backgroundColor = AnimeGold,
                            cornerRadius = 10.dp,
                            contentPaddingHorizontal = 10.dp,
                            contentPaddingVertical = 5.dp
                        ) {
                            Text(
                                text = if (isDirect) "Direkt (Links = Links)" else "Echt-Düse (L-Düse → Rechts)",
                                color = AnimeInk,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }

                    // Gravity Slider
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("🌍 Planeten-Schwerkraft", color = AnimeInk, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                        Text("${"%.2f".format(tuning.gravityMult)}x", color = Color(0xFFE8590C), fontSize = 12.sp, fontWeight = FontWeight.Black)
                    }
                    Slider(
                        value = tuning.gravityMult,
                        onValueChange = { v -> game.updateTuning { it.copy(gravityMult = v) } },
                        valueRange = 0.5f..1.6f,
                        colors = SliderDefaults.colors(thumbColor = AnimeOrange, activeTrackColor = AnimeOrange)
                    )

                    // Thrust Slider
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("🔥 Düsen-Schubkraft", color = AnimeInk, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                        Text("${"%.2f".format(tuning.thrustMult)}x", color = Color(0xFF1C7ED6), fontSize = 12.sp, fontWeight = FontWeight.Black)
                    }
                    Slider(
                        value = tuning.thrustMult,
                        onValueChange = { v -> game.updateTuning { it.copy(thrustMult = v) } },
                        valueRange = 0.7f..1.5f,
                        colors = SliderDefaults.colors(thumbColor = AnimeBlue, activeTrackColor = AnimeBlue)
                    )

                    // Single-Nozzle Tilt Angle Slider
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("📐 Einzeldüsen-Neigung", color = AnimeInk, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                        Text("${tuning.maxTiltDeg.roundToInt()}°", color = Color(0xFF0CA678), fontSize = 12.sp, fontWeight = FontWeight.Black)
                    }
                    Slider(
                        value = tuning.maxTiltDeg,
                        onValueChange = { v -> game.updateTuning { it.copy(maxTiltDeg = v) } },
                        valueRange = 24f..58f,
                        colors = SliderDefaults.colors(thumbColor = AnimeMint, activeTrackColor = AnimeMint)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("🛡️ Kids-Modus (Unendlich Energie)", color = AnimeInk, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                        Checkbox(
                            checked = tuning.kidsMode,
                            onCheckedChange = { checked -> game.updateTuning { it.copy(kidsMode = checked) } },
                            colors = CheckboxDefaults.colors(checkedColor = Color(0xFF0CA678))
                        )
                    }
                }

                if (!isFromTitle) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CelButton(
                            onClick = onRestart,
                            modifier = Modifier.weight(1f),
                            backgroundColor = AnimeGold,
                            cornerRadius = 14.dp
                        ) {
                            Text("↻ Neu starten", color = AnimeInk, fontSize = 12.sp, fontWeight = FontWeight.Black)
                        }
                        CelButton(
                            onClick = onHome,
                            modifier = Modifier.weight(1f),
                            backgroundColor = Color.White,
                            cornerRadius = 14.dp
                        ) {
                            Text("🏠 Titelmenü", color = AnimeInk, fontSize = 12.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }

                CelButton(
                    onClick = onOpenOta,
                    modifier = Modifier.fillMaxWidth(),
                    backgroundColor = Color.White,
                    cornerRadius = 14.dp
                ) {
                    Text(
                        text = "🔄 OTA-Updates & Cloud-Logs öffnen",
                        color = AnimeInk,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black
                    )
                }
            }
        }
    }
}

@Composable
private fun ResultModal(
    hud: GameHudSnapshot,
    onNextCave: () -> Unit,
    onRetry: () -> Unit,
    onHome: () -> Unit
) {
    val won = hud.lastRunWon
    ModalScrim {
        CelCard(
            modifier = Modifier.fillMaxWidth(),
            backgroundColor = AnimeCream,
            cornerRadius = 28.dp
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CelCard(
                    backgroundColor = if (won) AnimeGold else Color(0xFFFFA8A8),
                    cornerRadius = 20.dp,
                    borderWidth = 2.4.dp,
                    shadowOffset = 2.dp,
                    contentPadding = 6.dp
                ) {
                    Text(
                        text = if (won) "★ HÖHLE GEMEISTERT! ★" else "NOTFALL-SCHUTZSCHILD AKTIV",
                        color = AnimeInk,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                }

                Text(
                    text = if (won) {
                        if (hud.earnedStars == 3) "Sensationelle Landung!" else "Sicher gelandet!"
                    } else {
                        "Hoppla, Kapsel geborgen!"
                    },
                    color = AnimeInk,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Black,
                    textAlign = TextAlign.Center
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (i in 1..3) {
                        Text(
                            text = "★",
                            color = if (won && i <= hud.earnedStars) Color(0xFFF59F00) else Color(0xFFDEE2E6),
                            fontSize = 36.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFFE7F5FF))
                        .border(2.dp, AnimeInk, RoundedCornerShape(16.dp))
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(AnimeSky)
                            .border(2.dp, AnimeInk, RoundedCornerShape(12.dp))
                    ) {
                        MikaPortraitCanvas(
                            mood = if (won) MikaMood.WIN else MikaMood.OOPS,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Text(
                        text = if (won) {
                            if (hud.earnedStars == 3) {
                                "„Juhuuu! Alle 3 Sternenkerne gesammelt und butterweich gelandet!“"
                            } else {
                                "„Super geflogen! Holen wir uns beim nächsten Mal noch alle Sternenkerne?“"
                            }
                        } else {
                            hud.resultReason.ifBlank { "„Piko hat uns zur Startbasis gebeamt – gleich nochmal probieren!“" }
                        },
                        color = AnimeInk,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatBox("Kerne", "${hud.starsCollected} / ${hud.totalStars}", Modifier.weight(1f))
                    StatBox("Flugzeit", "${"%.1f".format(hud.flightTimeSec)}s", Modifier.weight(1f))
                    StatBox("Landung", if (won) "Sanft ★" else "Abgebrochen", Modifier.weight(1f))
                }

                if (won) {
                    CelButton(
                        onClick = onNextCave,
                        modifier = Modifier.fillMaxWidth(),
                        backgroundColor = AnimeMint,
                        cornerRadius = 18.dp,
                        contentPaddingVertical = 13.dp
                    ) {
                        Text(
                            text = "Nächste Höhle fliegen ▶",
                            color = AnimeInk,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CelButton(
                        onClick = onRetry,
                        modifier = Modifier.weight(1f),
                        backgroundColor = AnimeGold,
                        cornerRadius = 14.dp
                    ) {
                        Text("↻ Nochmal", color = AnimeInk, fontSize = 12.sp, fontWeight = FontWeight.Black)
                    }
                    CelButton(
                        onClick = onHome,
                        modifier = Modifier.weight(1f),
                        backgroundColor = Color.White,
                        cornerRadius = 14.dp
                    ) {
                        Text("🏠 Titelmenü", color = AnimeInk, fontSize = 12.sp, fontWeight = FontWeight.Black)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatBox(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFFF8F9FA))
            .border(2.dp, AnimeInk, RoundedCornerShape(12.dp))
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(label, color = AnimeInk.copy(alpha = 0.7f), fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Text(value, color = AnimeInk, fontSize = 13.sp, fontWeight = FontWeight.Black)
    }
}

@Composable
private fun ModalScrim(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xD90F1E3A))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}
