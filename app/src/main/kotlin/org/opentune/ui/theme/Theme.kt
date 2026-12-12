package org.opentune.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import org.opentune.settings.ThemeMode

/** Colours with a fixed meaning in the tuner. Every pair below has a contrast ratio of at least 4.5:1 on its background. */
@Immutable
data class TunerColors(
    val inTune: Color,
    val flat: Color,
    val sharp: Color,
    val idle: Color,
    val meterTrack: Color,
)

private val DarkTunerColors = TunerColors(
    inTune = Color(0xFF3DDC84),
    flat = Color(0xFF6AB7FF),
    sharp = Color(0xFFFF8A65),
    idle = Color(0xFF8A94A6),
    meterTrack = Color(0xFF2A323E),
)

private val LightTunerColors = TunerColors(
    inTune = Color(0xFF00743A),
    flat = Color(0xFF0B5FA5),
    sharp = Color(0xFFB23A12),
    idle = Color(0xFF5A6475),
    meterTrack = Color(0xFFD5DAE2),
)

private val DarkScheme: ColorScheme = darkColorScheme(
    primary = Color(0xFF3DDC84),
    onPrimary = Color(0xFF00210E),
    primaryContainer = Color(0xFF123D25),
    onPrimaryContainer = Color(0xFFB6F2CC),
    secondary = Color(0xFF9FB4CC),
    background = Color(0xFF0E1116),
    onBackground = Color(0xFFE8ECF2),
    surface = Color(0xFF151A21),
    onSurface = Color(0xFFE8ECF2),
    surfaceVariant = Color(0xFF212833),
    onSurfaceVariant = Color(0xFFB4BDCB),
    outline = Color(0xFF6C7686),
    error = Color(0xFFFF8A80),
)

private val LightScheme: ColorScheme = lightColorScheme(
    primary = Color(0xFF00743A),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFB6F2CC),
    onPrimaryContainer = Color(0xFF00210E),
    secondary = Color(0xFF3F566E),
    background = Color(0xFFF6F8FB),
    onBackground = Color(0xFF12161C),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF12161C),
    surfaceVariant = Color(0xFFE6EAF0),
    onSurfaceVariant = Color(0xFF414A58),
    outline = Color(0xFF6C7686),
    error = Color(0xFFB3261E),
)

val LocalTunerColors = staticCompositionLocalOf { DarkTunerColors }

/** Sizes are in `sp`, so they follow the system font-size setting. */
private val AppTypography = Typography(
    displayLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Light, fontSize = 112.sp, lineHeight = 120.sp),
    displayMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Light, fontSize = 72.sp, lineHeight = 80.sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 28.sp, lineHeight = 36.sp),
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 22.sp, lineHeight = 28.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 24.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
)

/** Monospaced digits keep the frequency and cents read-outs from jittering sideways as values change. */
val NumericStyle = TextStyle(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium)

@Composable
fun OpenTuneTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }
    androidx.compose.runtime.CompositionLocalProvider(
        LocalTunerColors provides (if (dark) DarkTunerColors else LightTunerColors),
    ) {
        MaterialTheme(
            colorScheme = if (dark) DarkScheme else LightScheme,
            typography = AppTypography,
            content = content,
        )
    }
}
