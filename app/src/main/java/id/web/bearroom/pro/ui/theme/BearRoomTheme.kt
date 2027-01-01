package id.web.bearroom.pro.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * Palet warna autentik ala Adobe Lightroom Mobile Dark:
 * - Abu netral gelap (#111111 / #1E1E1E) agar persepsi warna foto tidak bias
 * - Aksen biru lembut khas Lightroom (#3898EC) tanpa nuansa neon
 */
object BearColors {
    val Background = Color(0xFF111111)
    val CyanGlow = Color(0xFF1C2F42)
    val Surface = Color(0xFF1E1E1E)
    val SurfaceElevated = Color(0xFF2A2A2A)
    val Border = Color(0xFF363636)
    val PrimaryCyan = Color(0xFF3898EC)
    val PrimaryCyanPressed = Color(0xFF257AD1)
    val TextPrimary = Color(0xFFF2F2F2)
    val TextSecondary = Color(0xFF9E9E9E)
    val Danger = Color(0xFFE5484D)
}

private val LightroomDarkScheme = darkColorScheme(
    primary = BearColors.PrimaryCyan,
    onPrimary = Color(0xFFFFFFFF),
    background = BearColors.Background,
    onBackground = BearColors.TextPrimary,
    surface = BearColors.Surface,
    onSurface = BearColors.TextPrimary,
    surfaceVariant = BearColors.SurfaceElevated,
    onSurfaceVariant = BearColors.TextSecondary,
    outline = BearColors.Border,
    secondaryContainer = BearColors.CyanGlow,
    onSecondaryContainer = BearColors.PrimaryCyan
)

@Composable
fun BearRoomTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightroomDarkScheme,
        content = content
    )
}

