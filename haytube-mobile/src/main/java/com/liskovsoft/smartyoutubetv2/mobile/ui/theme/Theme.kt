package com.liskovsoft.smartyoutubetv2.mobile.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val HayTubeAccent = Color(0xFFFF2348)
private val HayTubeAccentDark = Color(0xFFFF526D)

private val DarkColors = darkColorScheme(
    primary = HayTubeAccentDark,
    onPrimary = Color(0xFF3D0010),
    primaryContainer = Color(0xFF65001F),
    onPrimaryContainer = Color(0xFFFFD9DF),
    secondary = Color(0xFFE3BFC5),
    onSecondary = Color(0xFF422930),
    background = Color(0xFF080808),
    onBackground = Color(0xFFF4F1F2),
    surface = Color(0xFF0B0B0C),
    onSurface = Color(0xFFF4F1F2),
    surfaceVariant = Color(0xFF242225),
    onSurfaceVariant = Color(0xFFC9C2C5),
    surfaceContainerLowest = Color(0xFF050505),
    surfaceContainerLow = Color(0xFF101012),
    surfaceContainer = Color(0xFF141315),
    surfaceContainerHigh = Color(0xFF201E20),
    surfaceContainerHighest = Color(0xFF2B282B),
    outline = Color(0xFF51494C),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFFC81035),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFD9E0),
    onPrimaryContainer = Color(0xFF40000D),
    secondary = Color(0xFF75565D),
    onSecondary = Color.White,
    background = Color(0xFFFAF8F9),
    onBackground = Color(0xFF1D1A1B),
    surface = Color(0xFFFFFBFC),
    onSurface = Color(0xFF1D1A1B),
    surfaceVariant = Color(0xFFF0E7E9),
    onSurfaceVariant = Color(0xFF514448),
    outline = Color(0xFF827579),
)

/** HayTube brand accent for live badges, watch progress and player controls. */
val HayTubeRed = HayTubeAccent
/** Source-compatible alias used by feed/player components. */
val YouTubeRed = HayTubeRed

@Composable
fun HayTubeTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}
