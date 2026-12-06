package app.fanoos.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.fanoos.ui.theme.Bricolage
import app.fanoos.ui.theme.Fanoos

/**
 * The Fanoos lantern (apps/web/src/components/logo.tsx): a lantern whose flame is a play button.
 * The frame takes the content colour; the flame is always amber. `lit` makes the glow breathe and
 * the flame flicker, like the magic lantern the name comes from.
 */
@Composable
fun LanternMark(modifier: Modifier = Modifier, height: Dp = 28.dp, lit: Boolean = false, frame: Color = LocalContentColor.current) {
    val flame = Fanoos.colors.brand
    val glow: Float
    val flicker: Float
    if (lit) {
        val transition = rememberInfiniteTransition(label = "lantern")
        val g by transition.animateFloat(0.45f, 0.95f, infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "glow")
        val f by transition.animateFloat(
            1f, 1f,
            infiniteRepeatable(keyframes { durationMillis = 1800; 1f at 0; 0.92f at 300; 1.04f at 650; 0.97f at 1100; 1.02f at 1450; 1f at 1800 }, RepeatMode.Restart),
            label = "flicker",
        )
        glow = g; flicker = f
    } else {
        glow = 0.6f; flicker = 1f
    }
    // SVG viewBox "8.5 3.5 15 24".
    Canvas(modifier.height(height).width(height * (15f / 24f))) {
        val s = size.height / 24f
        scale(s, s, pivot = Offset.Zero) {
            translate(-8.5f, -3.5f) {
                drawCircle(frame, radius = 1.6f, center = Offset(16f, 6.2f), style = Stroke(1.4f))
                drawPath(Path().apply { moveTo(10.8f, 10.6f); lineTo(13.2f, 8.2f); lineTo(18.8f, 8.2f); lineTo(21.2f, 10.6f); close() }, frame)
                drawRoundRect(
                    Brush.radialGradient(listOf(flame.copy(alpha = glow), flame.copy(alpha = 0f)), center = Offset(16f, 11.3f + 12.4f * 0.55f), radius = 12.4f * 0.6f * 1.2f),
                    topLeft = Offset(10.2f, 11.3f), size = Size(11.6f, 12.4f), cornerRadius = CornerRadius(2.8f),
                )
                drawRoundRect(frame, topLeft = Offset(10.2f, 11.3f), size = Size(11.6f, 12.4f), cornerRadius = CornerRadius(2.8f), style = Stroke(1.5f))
                scale(flicker, flicker, pivot = Offset(16.2f, 17.7f)) {
                    drawPath(Path().apply { moveTo(14.3f, 14.6f); lineTo(14.3f, 20.8f); lineTo(19.5f, 17.7f); close() }, flame)
                }
                drawRoundRect(frame, topLeft = Offset(11.2f, 24.6f), size = Size(9.6f, 2.3f), cornerRadius = CornerRadius(1.15f))
            }
        }
    }
}

/** Lantern and the lowercase wordmark, as in the web app's header. */
@Composable
fun FanoosLogo(modifier: Modifier = Modifier, height: Dp = 28.dp, lit: Boolean = false) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(height * 0.3f)) {
        LanternMark(height = height, lit = lit)
        Text(
            "fanoos",
            style = MaterialTheme.typography.titleLarge.copy(fontFamily = Bricolage, fontWeight = FontWeight.SemiBold, fontSize = (height.value * 0.72f).sp),
        )
    }
}

/** A slow, warm light behind hero content: the lantern's glow on the wall. */
@Composable
fun AmbientGlow(modifier: Modifier = Modifier, color: Color = Fanoos.colors.brand, strength: Float = 0.18f) {
    val transition = rememberInfiniteTransition(label = "ambient")
    val drift by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(14_000, easing = LinearEasing), RepeatMode.Reverse), label = "drift")
    Canvas(modifier) {
        val c = Offset(size.width * (0.25f + 0.5f * drift), size.height * 0.15f)
        drawRect(Brush.radialGradient(listOf(color.copy(alpha = strength), Color.Transparent), center = c, radius = size.maxDimension * 0.75f))
    }
}
