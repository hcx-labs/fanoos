package app.fanoos.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.fanoos.R

/*
 * The Fanoos design language on Material 3: warm "screening room" neutrals with a projector-amber
 * signal colour (apps/web/src/styles.css, converted from OKLCH). Amber is the lantern's flame —
 * progress, focus, the play button — while the surfaces stay quiet so the artwork carries colour.
 */

object Amber {
    val Dark = Color(0xFFFAAB3F)
    val DarkStrong = Color(0xFFFCB452)
    val DarkSoft = Color(0xFF3F2810)
    val DarkOn = Color(0xFF201308)
    val Light = Color(0xFFEE921A)
    val LightStrong = Color(0xFFA34D00)
    val LightSoft = Color(0xFFFFECC9)
    val LightSoftStrong = Color(0xFFF8D9AA)
}

private val DarkScheme = darkColorScheme(
    primary = Amber.Dark,
    onPrimary = Amber.DarkOn,
    primaryContainer = Amber.DarkSoft,
    onPrimaryContainer = Amber.DarkStrong,
    inversePrimary = Amber.LightStrong,
    secondary = Color(0xFFF0EEEA),
    onSecondary = Color(0xFF1A1511),
    secondaryContainer = Color(0xFF332716),
    onSecondaryContainer = Color(0xFFFCD9A6),
    tertiary = Color(0xFF53C1C7),
    onTertiary = Color(0xFF0B2224),
    tertiaryContainer = Color(0xFF113436),
    onTertiaryContainer = Color(0xFFB3ECEE),
    background = Color(0xFF0B0A09),
    onBackground = Color(0xFFF0EEEA),
    surface = Color(0xFF0B0A09),
    onSurface = Color(0xFFF0EEEA),
    surfaceVariant = Color(0xFF201F1E),
    onSurfaceVariant = Color(0xFFA19E9A),
    surfaceTint = Amber.Dark,
    inverseSurface = Color(0xFFF0EEEA),
    inverseOnSurface = Color(0xFF1A1511),
    error = Color(0xFFF75D59),
    onError = Color(0xFF2A0605),
    errorContainer = Color(0xFF4A1210),
    onErrorContainer = Color(0xFFFFD6D3),
    outline = Color(0xFF575552),
    outlineVariant = Color(0xFF2D2B29),
    scrim = Color.Black,
    surfaceBright = Color(0xFF2A2826),
    surfaceDim = Color(0xFF0B0A09),
    surfaceContainerLowest = Color(0xFF060605),
    surfaceContainerLow = Color(0xFF100F0E),
    surfaceContainer = Color(0xFF151312),
    surfaceContainerHigh = Color(0xFF1B1A19),
    surfaceContainerHighest = Color(0xFF252423),
)

private val LightScheme = lightColorScheme(
    primary = Amber.LightStrong,
    onPrimary = Color.White,
    primaryContainer = Amber.LightSoft,
    onPrimaryContainer = Color(0xFF693000),
    inversePrimary = Amber.Dark,
    secondary = Color(0xFF1F1915),
    onSecondary = Color(0xFFFBFAF7),
    secondaryContainer = Amber.LightSoftStrong,
    onSecondaryContainer = Color(0xFF4A2400),
    tertiary = Color(0xFF00747A),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFCAF1F2),
    onTertiaryContainer = Color(0xFF002E31),
    background = Color(0xFFFBFAF7),
    onBackground = Color(0xFF1A1511),
    surface = Color(0xFFFBFAF7),
    onSurface = Color(0xFF1A1511),
    surfaceVariant = Color(0xFFF1EEEA),
    onSurfaceVariant = Color(0xFF69625B),
    surfaceTint = Amber.Light,
    inverseSurface = Color(0xFF2A2420),
    inverseOnSurface = Color(0xFFF0EEEA),
    error = Color(0xFFD02C2A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    outline = Color(0xFF8B857F),
    outlineVariant = Color(0xFFE1DDD8),
    scrim = Color.Black,
    surfaceBright = Color(0xFFFFFFFF),
    surfaceDim = Color(0xFFE6E2DD),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF7F5F1),
    surfaceContainer = Color(0xFFF2F0EC),
    surfaceContainerHigh = Color(0xFFECE9E4),
    surfaceContainerHighest = Color(0xFFE6E2DD),
)

/** Colours Material has no role for. */
@Immutable
data class FanoosColors(
    /** The flame: decorative amber for progress, glows and the play button. */
    val brand: Color,
    val onBrand: Color,
    val like: Color,
    val dislike: Color,
    val segments: Map<String, Color>,
    val dark: Boolean,
)

private val segmentColors = mapOf(
    "sponsor" to Color(0xFF43C251),
    "selfpromo" to Color(0xFFE5C226),
    "interaction" to Color(0xFFB464E8),
    "intro" to Color(0xFF00C6CE),
    "outro" to Color(0xFF3A81D7),
    "preview" to Color(0xFF45AADE),
    "filler" to Color(0xFF955BE3),
    "music_offtopic" to Color(0xFFFF893B),
)

private val DarkExtras = FanoosColors(Amber.Dark, Amber.DarkOn, Color(0xFF59C886), Color(0xFFF47B74), segmentColors, dark = true)
private val LightExtras = FanoosColors(Amber.Light, Color.White, Color(0xFF2C965D), Color(0xFFD24C49), segmentColors, dark = false)

val LocalFanoosColors = staticCompositionLocalOf { DarkExtras }

object Fanoos {
    val colors: FanoosColors
        @Composable @ReadOnlyComposable get() = LocalFanoosColors.current
}

// Type: Bricolage Grotesque for display and headings (the wordmark's face), Inter for reading.

val Bricolage = FontFamily(
    Font(R.font.bricolage_grotesque, FontWeight.Normal),
    Font(R.font.bricolage_grotesque, FontWeight.Medium),
    Font(R.font.bricolage_grotesque, FontWeight.SemiBold),
    Font(R.font.bricolage_grotesque, FontWeight.Bold),
    Font(R.font.bricolage_grotesque, FontWeight.ExtraBold),
)

val Inter = FontFamily(
    Font(R.font.inter, FontWeight.Normal),
    Font(R.font.inter, FontWeight.Medium),
    Font(R.font.inter, FontWeight.SemiBold),
    Font(R.font.inter, FontWeight.Bold),
)

private val tight = (-0.02).em

private fun display(size: Int, line: Int, weight: FontWeight = FontWeight.SemiBold) =
    TextStyle(fontFamily = Bricolage, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp, letterSpacing = tight)

private fun text(size: Int, line: Int, weight: FontWeight = FontWeight.Normal, spacing: Double = 0.0) =
    TextStyle(fontFamily = Inter, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp, letterSpacing = spacing.sp)

val FanoosTypography = Typography(
    displayLarge = display(56, 60, FontWeight.Bold),
    displayMedium = display(44, 48, FontWeight.Bold),
    displaySmall = display(36, 42),
    headlineLarge = display(32, 38),
    headlineMedium = display(28, 34),
    headlineSmall = display(24, 30),
    titleLarge = display(21, 27),
    titleMedium = text(16, 22, FontWeight.SemiBold),
    titleSmall = text(14, 20, FontWeight.SemiBold),
    bodyLarge = text(16, 24),
    bodyMedium = text(14, 20),
    bodySmall = text(12, 16),
    labelLarge = text(14, 20, FontWeight.Medium),
    labelMedium = text(12, 16, FontWeight.Medium),
    labelSmall = text(11, 16, FontWeight.Medium, 0.2),
)

/** Side margin for screen content: compact, so artwork and text get the width. */
val Gutter = 12.dp

/** The web's 0.75rem radius scale. */
val FanoosShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun FanoosTheme(dark: Boolean = isSystemInDarkTheme(), dynamicColor: Boolean = false, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val scheme: ColorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> DarkScheme
        else -> LightScheme
    }
    val extras = (if (dark) DarkExtras else LightExtras).let { if (dynamicColor) it.copy(brand = scheme.primary, onBrand = scheme.onPrimary) else it }
    CompositionLocalProvider(LocalFanoosColors provides extras) {
        MaterialExpressiveTheme(
            colorScheme = scheme,
            typography = FanoosTypography,
            shapes = FanoosShapes,
            motionScheme = MotionScheme.expressive(),
        ) {
            // Screens drawn straight on the background (sign-in, splash) get readable text too, not black.
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides scheme.onBackground, content = content)
        }
    }
}

/** Shorthand for the current scheme. */
val colors: ColorScheme
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme
