package fi.jspit.stockcounter.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import fi.jspit.stockcounter.settings.ThemeMode

private val Light = lightColorScheme(
    primary = Color(0xFF1E6B52),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFB4EFD3),
    onPrimaryContainer = Color(0xFF002116),
    secondary = Color(0xFF4C6358),
    secondaryContainer = Color(0xFFCEE9DA),
    onSecondaryContainer = Color(0xFF092017),
    background = Color(0xFFF6F8F6),
    surface = Color(0xFFF6F8F6),
    surfaceContainer = Color(0xFFEBEFEC),
    surfaceContainerHigh = Color(0xFFE5E9E6),
    surfaceContainerLow = Color(0xFFF0F4F1),
    surfaceContainerLowest = Color.White,
    surfaceContainerHighest = Color(0xFFDFE4E0),
    surfaceVariant = Color(0xFFDBE5DE),
    onSurfaceVariant = Color(0xFF404944),
    outline = Color(0xFF707973),
    outlineVariant = Color(0xFFBFC9C2),
    tertiary = Color(0xFF3D6373),
    tertiaryContainer = Color(0xFFC1E8FB),
    onTertiaryContainer = Color(0xFF001F29),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF7FD9B4),
    onPrimary = Color(0xFF003827),
    primaryContainer = Color(0xFF00513A),
    onPrimaryContainer = Color(0xFFB4EFD3),
    secondary = Color(0xFFB3CCBF),
    secondaryContainer = Color(0xFF354B41),
    onSecondaryContainer = Color(0xFFCEE9DA),
    background = Color(0xFF111412),
    surface = Color(0xFF111412),
    surfaceContainer = Color(0xFF1D201E),
    surfaceContainerHigh = Color(0xFF272B28),
    surfaceContainerLow = Color(0xFF191C1A),
    surfaceContainerLowest = Color(0xFF0C0F0D),
    surfaceContainerHighest = Color(0xFF323633),
    surfaceVariant = Color(0xFF404944),
    onSurfaceVariant = Color(0xFFBFC9C2),
    outline = Color(0xFF89938D),
    outlineVariant = Color(0xFF404944),
    tertiary = Color(0xFFA5CCDF),
    tertiaryContainer = Color(0xFF244C5B),
    onTertiaryContainer = Color(0xFFC1E8FB),
)

/** Colours for the counting statuses. Every status also has an icon and a text, so colour is never the only cue. */
@Immutable
data class StatusColors(
    val match: Color,
    val matchContainer: Color,
    val over: Color,
    val overContainer: Color,
    val short: Color,
    val shortContainer: Color,
    val neutral: Color,
    val neutralContainer: Color,
)

private val LightStatus = StatusColors(
    match = Color(0xFF1B6B3A), matchContainer = Color(0xFFD3F2DC),
    over = Color(0xFF1F5AA6), overContainer = Color(0xFFDCE7FA),
    short = Color(0xFFB3261E), shortContainer = Color(0xFFFADCD9),
    neutral = Color(0xFF5B5F5C), neutralContainer = Color(0xFFE3E6E3),
)

private val DarkStatus = StatusColors(
    match = Color(0xFF8BD8A2), matchContainer = Color(0xFF173A24),
    over = Color(0xFFA9C7FF), overContainer = Color(0xFF1B3256),
    short = Color(0xFFFFB4AB), shortContainer = Color(0xFF5A1A15),
    neutral = Color(0xFFC3C8C4), neutralContainer = Color(0xFF2E322F),
)

val LocalStatusColors = staticCompositionLocalOf { LightStatus }

@Composable
fun StockCounterTheme(mode: ThemeMode = ThemeMode.SYSTEM, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalStatusColors provides if (dark) DarkStatus else LightStatus) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, content = content)
    }
}
