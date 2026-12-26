package de.cekay.hoshihopper.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.cekay.hoshihopper.R
import de.cekay.hoshihopper.game.FlightLimits
import de.cekay.hoshihopper.game.HoshiHopperGdxGame
import de.cekay.hoshihopper.game.Hud
import de.cekay.hoshihopper.game.Phase
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

// Bind each pointer to its original half until release. A thumb crossing the centre
// cannot accidentally flip the craft or release the other thumb's engine.
private fun Modifier.nozzles(game: HoshiHopperGdxGame) = pointerInput(game) {
    val active = mutableMapOf<PointerId, Int>()
    var sent = 0
    try {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent()
                for (p in event.changes) {
                    if (p.pressed && !p.previousPressed) {
                        active[p.id] = if (p.position.x < size.width * .5f) 1 else 2
                    }
                    if (!p.pressed) active.remove(p.id)
                    p.consume()
                }
                val mask = active.values.fold(0) { a, b -> a or b }
                if (mask != sent) {
                    game.touch(mask)
                    sent = mask
                }
            }
        }
    } finally {
        if (sent != 0) game.touch(0)
    }
}

@Composable
internal fun Cockpit(hud: Hud, game: HoshiHopperGdxGame) {
    val crash = hud.phase == Phase.CRASH
    Box(Modifier.fillMaxSize()) {
        // A sibling behind the pause button lets a second finger pause during thrust.
        if (!crash) Box(Modifier.fillMaxSize().nozzles(game))
        BoxWithConstraints(Modifier.fillMaxSize().displayCutoutPadding()) {
            val scale = (maxWidth.value / 800f).coerceIn(.75f, 1.5f)
            val padSize = minOf(maxWidth * .17f, maxHeight * .245f, 128.dp).coerceAtLeast(58.dp)
            val padOffset = maxOf(14.dp, maxWidth * .044f)
            val compact = maxWidth < 500.dp
            val distance = (hud.sector.goal.x - hud.x) / 10
            val metres = ceil(abs(distance)).toInt().toString() + " m"
            Row(
                Modifier.align(Alignment.TopCenter).fillMaxWidth()
                    .padding(start = maxWidth * .038f, end = maxWidth * .024f, top = 5.dp)
                    .height(maxOf(48.dp, 50.dp * scale)),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Spacer(Modifier.size(3.dp, 19.dp * scale).background(accent))
                Spacer(Modifier.width(6.dp))
                Text(two(hud.index + 1), color = accent, fontSize = (18 * scale).sp, fontFamily = titleFace)
                Text("  " + hud.sector.name.uppercase(), color = ink, fontSize = (18 * scale).sp,
                    fontFamily = titleFace, maxLines = 1)
                Spacer(Modifier.weight(.28f))
                Progress(hud, Modifier.weight(1f).height(24.dp))
                Spacer(Modifier.weight(.20f))
                Text(if (distance >= 0) "$metres ›" else "‹ $metres",
                    modifier = Modifier.width((if (compact) 78.dp else 99.dp) * scale),
                    color = ink, fontFamily = mono, fontSize = (15 * scale).sp,
                    textAlign = TextAlign.Center, maxLines = 1)
                if (!compact) Spacer(Modifier.weight(.075f))
                if (!crash) {
                    Box(Modifier.size(48.dp).background(glass).border(1.dp, edge)
                        .clickable(role = Role.Button, onClick = game::hold),
                        contentAlignment = Alignment.Center) {
                        Image(painterResource(R.drawable.nadir_pause), "Pause", Modifier.size(22.dp))
                    }
                } else Spacer(Modifier.width(48.dp))
            }
            Row(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .padding(horizontal = padOffset, vertical = maxOf(12.dp, maxHeight * .048f)),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Image(painterResource(if (hud.left) R.drawable.nadir_l_an else R.drawable.nadir_l_aus),
                    "Linke Düse", Modifier.size(padSize))
                Image(painterResource(if (hud.right) R.drawable.nadir_r_an else R.drawable.nadir_r_aus),
                    "Rechte Düse", Modifier.size(padSize))
            }
            Box(
                Modifier.align(Alignment.BottomCenter)
                    .padding(bottom = if (compact) padSize + 26.dp else maxOf(14.dp, maxHeight * .052f))
                    .width(if (compact) maxWidth * .93f else maxWidth - (padOffset + padSize) * 2.1f),
                contentAlignment = Alignment.Center
            ) {
                when {
                    hud.phase == Phase.READY -> Hint(hud, scale)
                    crash -> Unit
                    distance < 32 -> LandingGauge(hud, scale)
                    hud.showBeacon -> Text("BAKE " + two(hud.checkpoint) + "  /  GESICHERT",
                        fontFamily = mono, fontSize = (13 * scale).sp, color = mint)
                }
            }
        }
    }
}

@Composable
private fun Progress(hud: Hud, modifier: Modifier) {
    val map = hud.sector
    Canvas(modifier) {
        val w = size.width - 10.dp.toPx()
        val y = size.height / 2
        fun at(x: Double) = ((x - map.start.x) / (map.goal.x - map.start.x)).coerceIn(0.0, 1.0).toFloat() * w
        val current = at(hud.x)
        val track = 2.dp.toPx()
        drawLine(edge, Offset(0f, y), Offset(w, y), track)
        drawLine(mint, Offset(0f, y), Offset(current, y), track)
        val r = 3.5.dp.toPx()
        map.checks.forEachIndexed { index, p ->
            val x = at(p.x)
            val done = index < hud.checkpoint
            rotate(45f, Offset(x, y)) {
                drawRect(if (done) mint else ink, Offset(x-r, y-r), Size(r*2, r*2))
                if (!done) drawRect(night, Offset(x-r*.6f, y-r*.6f), Size(r*1.2f, r*1.2f))
            }
        }
        drawLine(mint, Offset(w, y + 2*r), Offset(w, y - 2*r), track)
        drawRect(mint, Offset(w, y - 2*r), Size(2*r, 1.2f*r))
        drawLine(ink, Offset(current, y - 1.8f*r), Offset(current, y + 1.8f*r), 3.dp.toPx())
    }
}

@Composable
private fun Hint(hud: Hud, scale: Float) {
    val heading = when {
        hud.impacts == 0 -> "ZUR GRÜNEN LANDEPLATTFORM FLIEGEN"
        hud.hardLanding -> "LANGSAMER UND WAAGERECHT LANDEN"
        else -> "KOLLISION"
    }
    val start = if (hud.checkpoint > 0) "Ab Bake " + two(hud.checkpoint) else "Ab Start"
    val line = if (hud.impacts == 0) "Links halten für Flug nach rechts  ·  Beide zum Steigen"
        else "$start  ·  Zum Abheben drücken"
    Column(Modifier.fillMaxWidth().background(Brush.horizontalGradient(
        listOf(Color.Transparent, glass, glass, glass, Color.Transparent)
    )).padding(vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(heading, fontFamily = titleFace, fontSize = (19 * scale).sp,
            lineHeight = (22 * scale).sp, color = ink, textAlign = TextAlign.Center)
        Text(line, fontFamily = bodyFace, fontSize = (13 * scale).sp,
            lineHeight = (19 * scale).sp, color = mint, textAlign = TextAlign.Center)
    }
}

@Composable
private fun LandingGauge(hud: Hud, scale: Float) {
    Row(Modifier.background(glass).padding(horizontal = 10.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp * scale)) {
        GaugeValue("X " + decimal(hud.vx / 10), abs(hud.vx) <= FlightLimits.VX, scale)
        GaugeValue("Y " + decimal(hud.vy / 10), hud.vy in 0.0..FlightLimits.VY, scale)
        GaugeValue(Math.toDegrees(hud.angle).roundToInt().toString() + "°",
            abs(hud.angle) <= FlightLimits.ANGLE, scale)
    }
}

@Composable
private fun GaugeValue(value: String, ok: Boolean, scale: Float) {
    Text(value, fontFamily = mono, fontSize = (15 * scale).sp, color = if (ok) mint else accent)
}
