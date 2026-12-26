package de.cekay.hoshihopper.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.cekay.hoshihopper.BuildConfig
import de.cekay.hoshihopper.R
import de.cekay.hoshihopper.data.CloudProgressRepository
import de.cekay.hoshihopper.game.CaveCatalog
import de.cekay.hoshihopper.game.HoshiHopperGdxGame
import de.cekay.hoshihopper.game.Hud
import de.cekay.hoshihopper.game.Phase
import java.util.Locale

internal val night = Color(0xFF040A15)
internal val ink = Color(0xFFFFF4DC)
internal val accent = Color(0xFFFF7839)
internal val mint = Color(0xFF75F6E5)
internal val dim = Color(0xFFBDD3DC)
internal val titleFace = FontFamily(Font(R.font.barlow))
internal val mono = FontFamily(Font(R.font.dmmono))
internal val bodyFace = FontFamily(Font(R.font.space))
internal val glass = Color(0xCB041020)
internal val edge = Color(0x8189A9BC)
internal fun two(n: Int) = n.toString().padStart(2, '0')
internal fun decimal(n: Double) = String.format(Locale.GERMANY, "%.1f", n)

@Composable
fun HoshiHopperOverlayScreen(activity: Activity, game: HoshiHopperGdxGame) {
    val hud by game.hudState.collectAsState()
    val updates = rememberUpdates(activity)
    BackHandler(enabled = hud.phase != Phase.MENU) {
        when (hud.phase) {
            Phase.PAUSE -> game.proceed()
            Phase.LANDED -> game.showMenu()
            else -> game.hold()
        }
    }
    when (hud.phase) {
        Phase.MENU -> Home(hud, game, updates)
        Phase.PAUSE, Phase.LANDED -> Debrief(hud, game, updates)
        else -> Cockpit(hud, game)
    }
}

@Composable
private fun Home(hud: Hud, game: HoshiHopperGdxGame, updates: UpdatePanelState) {
    val best by CloudProgressRepository.bestStars.collectAsState()
    BoxWithConstraints(Modifier.fillMaxSize().background(night)) {
        val compact = maxWidth < maxHeight * 1.48f
        val scale = minOf(maxWidth.value / 800f, maxHeight.value / 384f).coerceIn(.8f, 1.65f)
        val buttonWidth = if (compact) minOf(380.dp, maxWidth * .76f) else maxOf(220.dp, 258.dp * scale)
        val bannerWidth = if (compact) minOf(maxWidth * .69f, maxHeight * .59f) else minOf(maxWidth * .41f, 316.dp * scale)
        val picture = if (compact) Modifier.fillMaxWidth().height(minOf(maxWidth * .54f, maxHeight * .60f))
            else Modifier.fillMaxSize()
        Box(picture) {
            Image(painterResource(R.drawable.nadir_title), null, Modifier.fillMaxSize(),
                alignment = Alignment.CenterEnd, contentScale = ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(
                if (compact) Brush.verticalGradient(0f to Color.Transparent, .61f to Color.Transparent, 1f to night)
                else Brush.horizontalGradient(0f to Color(0x9200050F), .56f to Color.Transparent)
            ))
        }

        val left = if (compact) 0.dp else maxWidth * .061f
        val bottom = if (compact) maxHeight * .055f else 0.dp
        Column(
            Modifier.align(if (compact) Alignment.BottomCenter else Alignment.CenterStart)
                .displayCutoutPadding().padding(start = left, bottom = bottom)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = if (compact) Alignment.CenterHorizontally else Alignment.Start
        ) {
            if (!compact) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Canvas(Modifier.size(29.dp * scale, 10.dp * scale)) {
                        val unit = size.width / 3.4f
                        listOf(Color(0xFFFF542D), accent, Color(0xFFFFE8B7)).forEachIndexed { i, col ->
                            drawLine(col, Offset((i + .4f) * unit, size.height),
                                Offset((i + .8f) * unit, 0f), unit * .7f)
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                    Text("TIEFENFLUG   /   2186", fontFamily = mono, fontSize = (12 * scale).sp,
                        lineHeight = (15 * scale).sp, letterSpacing = 1.6.sp, color = Color(0xFFF9CB94))
                }
            }
            Image(painterResource(R.drawable.nadir_logo), "NADIR",
                Modifier.padding(vertical = 12.dp * scale).width(bannerWidth).aspectRatio(632f / 132f))
            Text("Unter dem Eis sendet noch jemand.", fontFamily = bodyFace,
                fontSize = (14 * scale).sp, lineHeight = (18 * scale).sp, color = ink)
            Spacer(Modifier.height((if (compact) 18.dp else 34.dp) * scale))
            Row(Modifier.width(buttonWidth).height(maxOf(54.dp, 57.dp * scale))
                .background(Color(0xA0000917)).border(1.dp, edge),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Arrow(R.drawable.nadir_back, "Voriger Sektor") { game.select(-1) }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val size = (21 * scale).sp
                        Text(two(hud.index + 1) + "  ", fontFamily = titleFace, color = accent,
                            fontSize = size, lineHeight = size)
                        Text(hud.sector.name.uppercase(), fontFamily = titleFace, color = ink,
                            fontSize = size, lineHeight = size, letterSpacing = .4.sp, maxLines = 1)
                    }
                    val stars = best.getOrElse(hud.index) { 0 }
                    val detail = if (stars == 0) hud.sector.checks.size.toString() + " BAKEN"
                        else "RANG " + stars + "/3"
                    Text(hud.sector.grade.uppercase() + " · " + detail,
                        fontFamily = mono, fontSize = (10 * scale).sp, lineHeight = (15 * scale).sp,
                        color = if (stars > 0) mint else dim, maxLines = 1)
                }
                Arrow(R.drawable.nadir_next, "Nächster Sektor") { game.select(1) }
            }
            Spacer(Modifier.height(12.dp * scale))
            Action("FLUG STARTEN", buttonWidth, scale, game::start)
        }
        Tools(hud.sound, game, updates)
    }
}

@Composable
private fun Arrow(icon: Int, label: String, onClick: () -> Unit) {
    Box(Modifier.width(48.dp).fillMaxHeight().clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center) {
        Image(painterResource(icon), label, Modifier.size(19.dp))
    }
}

@Composable
private fun Action(label: String, width: Dp, scale: Float, onClick: () -> Unit, primary: Boolean = true) {
    val style = if (primary) Modifier.clip(CutCornerShape(bottomEnd = 11.dp)).background(accent)
        else Modifier.background(Color(0xFF152432)).border(1.dp, edge)
    Row(Modifier.width(width).height(maxOf(46.dp, 48.dp * scale)).then(style)
        .clickable(role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
    ) {
        if (primary) {
            Image(painterResource(R.drawable.nadir_play), null, Modifier.size(17.dp * scale),
                colorFilter = ColorFilter.tint(night))
            Spacer(Modifier.width(11.dp * scale))
        }
        Text(label, color = if (primary) night else ink, fontFamily = titleFace,
            fontSize = (18 * scale).sp, letterSpacing = .9.sp, maxLines = 1)
    }
}

@Composable
private fun BoxScope.Tools(sound: Boolean, game: HoshiHopperGdxGame, updates: UpdatePanelState) {
    Row(Modifier.align(Alignment.TopEnd).displayCutoutPadding().padding(end = 14.dp, top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Box(Modifier.height(48.dp).background(glass)
            .border(1.dp, if (updates.available) mint else edge)
            .clickable(role = Role.Button, onClick = updates.open).padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center) {
            Text(if (updates.available) "UPDATE" else "BUILD #" + BuildConfig.VERSION_CODE,
                fontFamily = mono, color = if (updates.available) mint else ink, fontSize = 12.sp)
        }
        Box(Modifier.size(48.dp).background(glass).border(1.dp, edge)
            .clickable(onClickLabel = if (sound) "Ton ausschalten" else "Ton einschalten",
                role = Role.Button, onClick = game::toggleSound), contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.size(24.dp)) {
                val u = size.width / 24
                drawPath(Path().apply {
                    moveTo(2*u, 9*u); lineTo(6*u, 9*u); lineTo(12*u, 4*u)
                    lineTo(12*u, 20*u); lineTo(6*u, 15*u); lineTo(2*u, 15*u); close()
                }, ink)
                if (sound) {
                    for (r in listOf(6f, 10f)) drawArc(mint, -42f, 84f, false,
                        Offset((12-r)*u, (12-r)*u), Size(2*r*u, 2*r*u), style = Stroke(1.7f*u))
                } else {
                    drawLine(ink, Offset(15*u, 9*u), Offset(21*u, 15*u), 1.8f*u)
                    drawLine(ink, Offset(21*u, 9*u), Offset(15*u, 15*u), 1.8f*u)
                }
            }
        }
    }
}

@Composable
private fun Debrief(hud: Hud, game: HoshiHopperGdxGame, updates: UpdatePanelState) {
    val won = hud.phase == Phase.LANDED
    val last = won && hud.index == CaveCatalog.caves.lastIndex
    val title = when {
        last -> "SIGNAL GEFUNDEN"
        won -> "SANFT GELANDET"
        else -> "FLUG PAUSIERT"
    }
    val next = when {
        last -> "ZUR SEKTORWAHL"
        won -> "WEITER ZU " + CaveCatalog.caves[hud.index + 1].name.uppercase()
        else -> "WEITERFLIEGEN"
    }
    val note = if (won) {
        decimal(hud.seconds) + " s Flugzeit  ·  " + hud.impacts +
            (if (hud.impacts == 1) " Kollision" else " Kollisionen") +
            "  ·  Rang " + hud.stars + "/3" + if (last) "\nDie letzte Sonde sendet wieder." else ""
    } else {
        "Links lenkt nach rechts, rechts nach links. Beide Düsen heben dich an.\n" +
            "Landung bei X ±9 m/s, Y 0 bis 11 m/s und maximal 22° Neigung."
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xE8020B19))) {
        val scale = minOf(maxWidth.value / 760, maxHeight.value / 385).coerceIn(.76f, 1.5f)
        val smallScreen = maxWidth < 610.dp
        val w = minOf(maxWidth * .86f, maxOf(234.dp, 268.dp * scale))
        Column(Modifier.align(Alignment.Center).displayCutoutPadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (smallScreen) Spacer(Modifier.height(55.dp))
            Text("SEKTOR " + two(hud.index + 1) + "   /   " + hud.sector.name.uppercase(),
                color = mint, fontFamily = mono, letterSpacing = 1.4.sp, fontSize = (12 * scale).sp)
            Text(title, color = ink, fontFamily = titleFace, fontSize = (47 * scale).sp,
                lineHeight = (52 * scale).sp, letterSpacing = 1.sp)
            Text(note, color = dim, fontFamily = bodyFace, textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp, bottom = 16.dp),
                fontSize = (14 * scale).sp, lineHeight = (20 * scale).sp)
            Action(next, w, scale, game::proceed)
            Spacer(Modifier.height(9.dp))
            Action("SEKTOR NEU STARTEN", w, scale, game::start, primary = false)
            if (!last) {
                Box(Modifier.width(w).height(46.dp).clickable(role = Role.Button, onClick = game::showMenu),
                    contentAlignment = Alignment.Center) {
                    Text("ZUR SEKTORWAHL", fontFamily = mono, fontSize = (13 * scale).sp, color = dim)
                }
            }
        }
        Tools(hud.sound, game, updates)
    }
}
