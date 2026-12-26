package de.cekay.hoshihopper.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.cekay.hoshihopper.game.MikaMood

val AnimeInk = Color(0xFF182542)
val AnimeCream = Color(0xFFFFF9E6)
val AnimeGold = Color(0xFFFFD43B)
val AnimeOrange = Color(0xFFFF6B4A)
val AnimeMint = Color(0xFF38D9A9)
val AnimeSky = Color(0xFF74C0FC)
val AnimeBlue = Color(0xFF4DABF7)
val AnimePink = Color(0xFFFF4D6D)

@Composable
fun CelCard(
    modifier: Modifier = Modifier,
    backgroundColor: Color = AnimeCream,
    cornerRadius: Dp = 22.dp,
    borderWidth: Dp = 3.dp,
    shadowOffset: Dp = 4.dp,
    contentPadding: Dp = 14.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(y = shadowOffset)
                .clip(shape)
                .background(AnimeInk)
        )
        Box(
            modifier = Modifier
                .clip(shape)
                .background(backgroundColor)
                .border(borderWidth, AnimeInk, shape)
                .padding(contentPadding),
            content = content
        )
    }
}

@Composable
fun CelButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    backgroundColor: Color = AnimeGold,
    cornerRadius: Dp = 16.dp,
    enabled: Boolean = true,
    contentPaddingHorizontal: Dp = 14.dp,
    contentPaddingVertical: Dp = 10.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = RoundedCornerShape(cornerRadius)
    val yOff = if (pressed && enabled) 2.dp else 0.dp
    val fill = if (enabled) backgroundColor else Color(0xFFDEE2E6)

    Box(
        modifier = modifier
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = onClick
            )
            .padding(bottom = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(y = 4.dp)
                .clip(shape)
                .background(AnimeInk)
        )
        Box(
            modifier = Modifier
                .offset(y = yOff)
                .clip(shape)
                .background(fill)
                .border(2.8.dp, AnimeInk, shape)
                .padding(horizontal = contentPaddingHorizontal, vertical = contentPaddingVertical),
            contentAlignment = Alignment.Center,
            content = content
        )
    }
}

/**
 * Vector-drawn reactive anime portrait of Space Cadet Mika (5 live facial expressions).
 */
@Composable
fun MikaPortraitCanvas(
    mood: MikaMood,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val s = size.minDimension / 56f
        val stroke = Stroke(width = 2.3f * s, cap = StrokeCap.Round)

        // Back Hair & Cute Side Hair Tufts
        drawCircle(color = AnimeOrange, radius = 20.5f * s, center = Offset(28f * s, 27.5f * s))
        drawCircle(color = AnimeInk, radius = 20.5f * s, center = Offset(28f * s, 27.5f * s), style = stroke)

        drawCircle(color = AnimeOrange, radius = 5.8f * s, center = Offset(9.5f * s, 29f * s))
        drawCircle(color = AnimeInk, radius = 5.8f * s, center = Offset(9.5f * s, 29f * s), style = stroke)
        drawCircle(color = AnimeOrange, radius = 5.8f * s, center = Offset(46.5f * s, 29f * s))
        drawCircle(color = AnimeInk, radius = 5.8f * s, center = Offset(46.5f * s, 29f * s), style = stroke)

        // Face
        drawRoundRect(
            color = Color(0xFFFFE8CC),
            topLeft = Offset(12f * s, 15f * s),
            size = Size(32f * s, 27f * s),
            cornerRadius = CornerRadius(13f * s, 13f * s)
        )
        drawRoundRect(
            color = AnimeInk,
            topLeft = Offset(12f * s, 15f * s),
            size = Size(32f * s, 27f * s),
            cornerRadius = CornerRadius(13f * s, 13f * s),
            style = stroke
        )

        // Blush Cheeks
        drawOval(
            color = Color(0xFFFFA8A8),
            topLeft = Offset(13.5f * s, 30.5f * s),
            size = Size(5.5f * s, 3.2f * s)
        )
        drawOval(
            color = Color(0xFFFFA8A8),
            topLeft = Offset(37f * s, 30.5f * s),
            size = Size(5.5f * s, 3.2f * s)
        )

        // Front Hair Bangs
        val bangs = Path().apply {
            moveTo(11f * s, 22f * s)
            quadraticTo(19f * s, 11f * s, 28f * s, 14f * s)
            quadraticTo(37f * s, 11f * s, 45f * s, 22f * s)
            lineTo(38f * s, 18.5f * s)
            lineTo(32f * s, 20.5f * s)
            lineTo(28f * s, 16.5f * s)
            lineTo(23f * s, 20.5f * s)
            lineTo(17f * s, 18.5f * s)
            close()
        }
        drawPath(bangs, AnimeOrange)
        drawPath(bangs, AnimeInk, style = Stroke(width = 2.0f * s))

        // Pilot Goggles on Forehead
        for (gx in listOf(13f, 30f)) {
            drawRoundRect(
                color = AnimeGold,
                topLeft = Offset(gx * s, 8f * s),
                size = Size(13f * s, 9f * s),
                cornerRadius = CornerRadius(4.2f * s, 4.2f * s)
            )
            drawRoundRect(
                color = AnimeSky,
                topLeft = Offset((gx + 2.3f) * s, 10f * s),
                size = Size(8.4f * s, 5f * s),
                cornerRadius = CornerRadius(2.4f * s, 2.4f * s)
            )
            drawRoundRect(
                color = AnimeInk,
                topLeft = Offset(gx * s, 8f * s),
                size = Size(13f * s, 9f * s),
                cornerRadius = CornerRadius(4.2f * s, 4.2f * s),
                style = Stroke(width = 2.0f * s)
            )
        }
        drawLine(AnimeInk, Offset(26f * s, 12.5f * s), Offset(30f * s, 12.5f * s), strokeWidth = 2.3f * s)

        // Dynamic Eyes & Mouth by Mood
        when (mood) {
            MikaMood.WIN -> {
                for (ex in listOf(15f, 33f)) {
                    val arc = Path().apply {
                        moveTo(ex * s, 27.5f * s)
                        quadraticTo((ex + 4f) * s, 22f * s, (ex + 8f) * s, 27.5f * s)
                    }
                    drawPath(arc, AnimeInk, style = stroke)
                }
                val grin = Path().apply {
                    moveTo(23f * s, 34f * s)
                    quadraticTo(28f * s, 41f * s, 33f * s, 34f * s)
                    close()
                }
                drawPath(grin, AnimePink)
                drawPath(grin, AnimeInk, style = Stroke(width = 1.9f * s))
            }

            MikaMood.OOPS -> {
                drawLine(AnimeInk, Offset(15.5f * s, 24.5f * s), Offset(22f * s, 29f * s), strokeWidth = 2.3f * s, cap = StrokeCap.Round)
                drawLine(AnimeInk, Offset(22f * s, 24.5f * s), Offset(15.5f * s, 29f * s), strokeWidth = 2.3f * s, cap = StrokeCap.Round)
                drawLine(AnimeInk, Offset(34f * s, 24.5f * s), Offset(40.5f * s, 29f * s), strokeWidth = 2.3f * s, cap = StrokeCap.Round)
                drawLine(AnimeInk, Offset(40.5f * s, 24.5f * s), Offset(34f * s, 29f * s), strokeWidth = 2.3f * s, cap = StrokeCap.Round)
                drawCircle(AnimePink, radius = 3.0f * s, center = Offset(28f * s, 36f * s))
                drawCircle(AnimeInk, radius = 3.0f * s, center = Offset(28f * s, 36f * s), style = Stroke(width = 1.8f * s))
            }

            MikaMood.FAST -> {
                for (ex in listOf(19f, 37f)) {
                    drawCircle(AnimeInk, radius = 4.3f * s, center = Offset(ex * s, 27f * s))
                    drawCircle(Color.White, radius = 1.6f * s, center = Offset((ex - 1.2f) * s, 25.5f * s))
                }
                drawOval(AnimePink, topLeft = Offset(24.5f * s, 33.8f * s), size = Size(7f * s, 5f * s))
                drawOval(AnimeInk, topLeft = Offset(24.5f * s, 33.8f * s), size = Size(7f * s, 5f * s), style = Stroke(width = 1.8f * s))
            }

            MikaMood.THRUST -> {
                for (ex in listOf(19f, 37f)) {
                    drawCircle(AnimeInk, radius = 4.1f * s, center = Offset(ex * s, 27f * s))
                    drawCircle(AnimeGold, radius = 1.8f * s, center = Offset((ex - 1.0f) * s, 25.4f * s))
                }
                val smile = Path().apply {
                    moveTo(24f * s, 34.5f * s)
                    quadraticTo(28f * s, 39f * s, 32f * s, 34.5f * s)
                }
                drawPath(smile, AnimeInk, style = stroke)
            }

            MikaMood.HAPPY -> {
                for (ex in listOf(19f, 37f)) {
                    drawCircle(AnimeInk, radius = 3.8f * s, center = Offset(ex * s, 27f * s))
                    drawCircle(Color.White, radius = 1.5f * s, center = Offset((ex - 1.1f) * s, 25.5f * s))
                }
                val smile = Path().apply {
                    moveTo(24.5f * s, 34.5f * s)
                    quadraticTo(28f * s, 38f * s, 31.5f * s, 34.5f * s)
                }
                drawPath(smile, AnimeInk, style = stroke)
            }
        }
    }
}
