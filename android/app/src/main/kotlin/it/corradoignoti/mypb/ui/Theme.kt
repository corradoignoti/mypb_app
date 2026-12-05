package it.corradoignoti.mypb.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Same accent as the iOS app (AccentColor: #2563EB, #4F83F7 in dark mode). */
private val Light = lightColorScheme(
    primary = Color(0xFF2563EB),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE6FD),
    onPrimaryContainer = Color(0xFF0B2A6B),
    secondaryContainer = Color(0xFFE3E9F6),
    onSecondaryContainer = Color(0xFF1A2333),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF4F83F7),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF1E3A7A),
    onPrimaryContainer = Color(0xFFDCE6FD),
    secondaryContainer = Color(0xFF2A3345),
    onSecondaryContainer = Color(0xFFE3E9F6),
)

/** Colours of the "Il più economico" highlight (iOS `Color.cheapest`). */
object Cheapest {
    /** Marks the cheapest station: its label, card border and map pin. */
    val color = Color(0xFF1E9E4A)

    /** Background of its card: [color] at 12% over the background. */
    @Composable
    fun container(): Color = color.copy(alpha = if (isSystemInDarkTheme()) 0.22f else 0.12f)
}

@Composable
fun MyPBTheme(content: @Composable () -> Unit) {
    // fixed brand colours, not dynamic (wallpaper) colours: same look as iOS
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}
