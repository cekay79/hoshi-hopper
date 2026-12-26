package de.cekay.hoshihopper.ui

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import de.cekay.hoshihopper.BuildConfig
import de.cekay.hoshihopper.R
import de.cekay.hoshihopper.auth.GoogleAuthHelper
import de.cekay.hoshihopper.logging.RemoteDebugLogger
import de.cekay.hoshihopper.ota.InstallAttemptResult
import de.cekay.hoshihopper.ota.OtaReleaseInfo
import de.cekay.hoshihopper.ota.OtaUpdateManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.File

private val panelBase = Color(0xFF040A15)
private val panelInk = Color(0xFFFFF3DC)
private val panelMint = Color(0xFF7CF7E3)
private val panelAccent = Color(0xFFFF7136)
private val panelDim = Color(0xFFB3C9CE)
private val panelLabel = FontFamily(Font(R.font.barlow))
private val panelText = FontFamily(Font(R.font.space))
private val panelMono = FontFamily(Font(R.font.dmmono))

internal class UpdatePanelState(val available: Boolean, val open: () -> Unit)

// Keep the check, download and permission handoff alive across menu and flight transitions.
@Composable
internal fun rememberUpdates(activity: Activity): UpdatePanelState {
    val scope = rememberCoroutineScope()
    var visible by rememberSaveable { mutableStateOf(false) }
    var release by remember { mutableStateOf<OtaReleaseInfo?>(null) }
    var checking by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var percent by remember { mutableIntStateOf(-1) }
    var pendingPath by rememberSaveable { mutableStateOf<String?>(null) }

    fun check() {
        if (checking || percent >= 0) return
        checking = true
        message = "Suche nach Updates …"
        scope.launch {
            try {
                val info = OtaUpdateManager.fetchReleaseInfo(
                    BuildConfig.GITHUB_REPO, BuildConfig.OTA_RELEASE_TAG, BuildConfig.VERSION_CODE
                )
                release = info
                message = if (info.isUpdateAvailable) "${info.releaseTitle} ist verfügbar."
                    else "Du hast die aktuelle Version."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = e.message ?: "Update-Prüfung fehlgeschlagen."
            } finally {
                checking = false
            }
        }
    }

    fun install(file: File) {
        message = try {
            when (val result = OtaUpdateManager.triggerApkInstall(activity, file)) {
                InstallAttemptResult.InstallerLaunched -> "Android-Installation geöffnet."
                InstallAttemptResult.NeedsInstallPermission -> {
                    pendingPath = file.absolutePath
                    "Erlaube die Installation in Android. Danach öffnet sich die APK automatisch."
                }
                is InstallAttemptResult.Failed -> result.reason
            }
        } catch (e: Exception) {
            e.message ?: "Installation konnte nicht gestartet werden."
        }
    }

    fun download(info: OtaReleaseInfo) {
        if (checking || percent >= 0) return
        percent = 0
        message = "Lade ${info.apkFileName} …"
        scope.launch {
            try {
                val file = OtaUpdateManager.downloadApk(activity, info.apkDownloadUrl) { percent = it }
                install(file)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = e.message ?: "Download fehlgeschlagen."
            } finally {
                percent = -1
            }
        }
    }

    LaunchedEffect(Unit) { check() }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, activity) {
        val observer = LifecycleEventObserver { _, event ->
            val path = pendingPath
            if (event == Lifecycle.Event.ON_RESUME && path != null) {
                pendingPath = null
                if (OtaUpdateManager.canInstallPackages(activity)) install(File(path))
                else message = "Installation nicht erlaubt. Du kannst es erneut versuchen."
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    val available = release?.isUpdateAvailable == true
    if (visible) {
        var cloud by rememberSaveable { mutableStateOf(false) }
        Dialog(
            onDismissRequest = { visible = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Column(
                Modifier.padding(12.dp).widthIn(max = 680.dp).fillMaxWidth()
                    .background(panelBase).border(1.dp, Color(0xFF455968)).padding(12.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PanelButton("UPDATES", Modifier.weight(1f), !cloud) { cloud = false }
                    PanelButton("CLOUD & LOGS", Modifier.weight(1.2f), cloud) { cloud = true }
                    PanelButton("SCHLIESSEN", Modifier.weight(1f)) { visible = false }
                }
                Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (cloud) {
                        CloudTools(activity)
                    } else {
                        Text(
                            "BUILD #${BuildConfig.VERSION_CODE}  /  v${BuildConfig.VERSION_NAME}  /  ${BuildConfig.GITHUB_REPO}",
                            color = panelDim, fontFamily = panelMono, fontSize = 12.sp
                        )
                        Text(message, color = if (available) panelMint else panelInk, fontFamily = panelText)
                        if (percent >= 0) {
                            LinearProgressIndicator(
                                progress = { percent.coerceIn(0, 100) / 100f },
                                modifier = Modifier.fillMaxWidth(), color = panelMint,
                                trackColor = Color(0xFF263546)
                            )
                        }
                        val idle = !checking && percent < 0
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PanelButton("Erneut prüfen", Modifier.weight(1f), enabled = idle) { check() }
                            release?.let { info ->
                                PanelButton(
                                    if (available) "Jetzt installieren" else "Neu installieren",
                                    Modifier.weight(1f), available, idle
                                ) { download(info) }
                            }
                        }
                        release?.releaseNotes?.takeIf { it.isNotBlank() }?.let {
                            Text(it, color = panelDim, fontFamily = panelText, fontSize = 14.sp)
                        }
                    }
                }
            }
        }
    }

    return remember(available) { UpdatePanelState(available) { visible = true } }
}

@Composable
private fun CloudTools(activity: Activity) {
    val scope = rememberCoroutineScope()
    val user by RemoteDebugLogger.currentUser.collectAsState()
    val status by RemoteDebugLogger.cloudStatus.collectAsState()
    val logs by RemoteDebugLogger.logs.collectAsState()
    var signingIn by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    Text(status, color = panelMint, fontFamily = panelMono, fontSize = 13.sp)
    Text(
        if (user == null) "Mit Google werden Rekorde, Geräteinformationen und Diagnoseprotokolle synchronisiert."
        else "Angemeldet als ${user?.displayName ?: "Google-Nutzer"}",
        color = panelInk, fontFamily = panelText, fontSize = 14.sp
    )
    error?.let { Text(it, color = panelAccent, fontFamily = panelText) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PanelButton(
            if (user == null) "Mit Google anmelden" else "Abmelden",
            Modifier.weight(1f), enabled = !signingIn
        ) {
            error = null
            if (user != null) {
                GoogleAuthHelper.signOut()
            } else {
                signingIn = true
                scope.launch {
                    try {
                        GoogleAuthHelper.signInWithGoogle(activity).onFailure {
                            error = it.message ?: "Anmeldung fehlgeschlagen."
                        }
                    } finally {
                        signingIn = false
                    }
                }
            }
        }
        PanelButton("Logs kopieren (${logs.size})", Modifier.weight(1f)) {
            val clipboard = activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("NADIR", RemoteDebugLogger.formatLogsForClipboard()))
            Toast.makeText(activity, "Logs kopiert", Toast.LENGTH_SHORT).show()
        }
    }
    logs.take(4).forEach {
        Text(
            "[${it.timestampLabel}] ${it.tag}  ${it.message}",
            color = panelDim, fontFamily = panelMono, fontSize = 12.sp,
            maxLines = 2, overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PanelButton(
    label: String,
    modifier: Modifier,
    highlighted: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick, modifier = modifier.heightIn(min = 48.dp), enabled = enabled,
        shape = RectangleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (highlighted) panelAccent else Color(0xFF152432),
            contentColor = if (highlighted) panelBase else panelInk,
            disabledContainerColor = Color(0xFF141C26), disabledContentColor = panelDim
        ),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(4.dp)
    ) {
        Text(label, fontFamily = panelLabel, fontSize = 17.sp)
    }
}
