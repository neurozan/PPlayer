package io.github.pdjm.pplayer.ui.theme

import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RippleConfiguration
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import io.github.pdjm.pplayer.R

/** The app palette: the Material scheme below is built from it; the player panels use it directly. */
object AppColors {
    val Background = Color(0xFF10151C)
    val SurfaceRaised = Color(0xFF171E28)
    val Selection = Color(0xFF1C3044)
    val SurfaceSubtle = Color.White.copy(alpha = 0.03f)

    val Accent = Color(0xFF65B4F5)
    val ButtonBackground = Color(0xFF245E96)

    val TextPrimary = Color.White
    val TextSecondary = Color(0xFFC9D1D9)
    val TextMuted = Color(0xFFA0ACBA)

    val BorderSubtle = Color.White.copy(alpha = 0.06f)
    val BorderDefault = Color.White.copy(alpha = 0.10f)
    val BorderOverlay = Color.White.copy(alpha = 0.15f)

    // Translucent player panels keep the picture visible; the control bars use Scrim.
    val PlayerPanel = Background.copy(alpha = 0.85f)
    val Scrim = Color.Black.copy(alpha = 0.6f)
    val PlayerScrim = Color.Black.copy(alpha = 0.72f)
}

private fun inter(weight: Int) = Font(R.font.inter, FontWeight(weight))
private val appFontFamily = FontFamily(inter(400), inter(500), inter(600), inter(700))

/** Material 3 dark scheme built on the app's blue: Material components take every colour from here. */
private val scheme = darkColorScheme(
    primary = AppColors.Accent,
    onPrimary = Color(0xFF00325A),
    primaryContainer = AppColors.ButtonBackground,
    onPrimaryContainer = Color(0xFFD3E4FF),
    secondary = Color(0xFFB9C8DA),
    onSecondary = Color(0xFF233240),
    secondaryContainer = AppColors.Selection,
    onSecondaryContainer = Color(0xFFD5E4F6),
    background = AppColors.Background,
    onBackground = Color(0xFFE1E2E8),
    surface = AppColors.Background,
    onSurface = Color(0xFFE1E2E8),
    surfaceVariant = Color(0xFF2A3340),
    onSurfaceVariant = AppColors.TextMuted,
    surfaceDim = AppColors.Background,
    surfaceBright = Color(0xFF2C3542),
    surfaceContainerLowest = Color(0xFF0B0F14),
    surfaceContainerLow = Color(0xFF141A22),
    surfaceContainer = AppColors.SurfaceRaised,
    surfaceContainerHigh = Color(0xFF1D2530),
    surfaceContainerHighest = Color(0xFF252E3A),
    outline = Color(0xFF5A6573),
    outlineVariant = Color(0xFF2A3340),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
)

/** The Material type scale, set in Inter. */
private val typography = Typography().run {
    fun TextStyle.inter() = copy(fontFamily = appFontFamily)
    Typography(
        displayLarge = displayLarge.inter(), displayMedium = displayMedium.inter(), displaySmall = displaySmall.inter(),
        headlineLarge = headlineLarge.inter(), headlineMedium = headlineMedium.inter(), headlineSmall = headlineSmall.inter(),
        titleLarge = titleLarge.inter(), titleMedium = titleMedium.inter(), titleSmall = titleSmall.inter(),
        bodyLarge = bodyLarge.inter(), bodyMedium = bodyMedium.inter(), bodySmall = bodySmall.inter(),
        labelLarge = labelLarge.inter(), labelMedium = labelMedium.inter(), labelSmall = labelSmall.inter(),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PPlayerTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = typography) {
        // What the remote is on stands out from across the room (Material's focus shade is faint).
        // A touched screen focuses nothing, so phones look the same.
        CompositionLocalProvider(LocalRippleConfiguration provides FocusRipple, content = content)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
private val FocusRipple = RippleConfiguration(
    rippleAlpha = RippleAlpha(draggedAlpha = 0.16f, focusedAlpha = 0.28f, hoveredAlpha = 0.08f, pressedAlpha = 0.10f),
)
