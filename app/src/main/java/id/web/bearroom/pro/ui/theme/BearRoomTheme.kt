package id.web.bearroom.pro.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * Palet warna autentik Adobe Lightroom Mobile Dark (100% netral tanpa rona biru):
 * - Abu grafit gelap netral (#0E0E0E / #1B1B1B / #262626) agar warna foto akurat
 * - Aksen putih perak netral (#E8E8E8) untuk tombol aktif, slider, dan indikator tab
 */
object BearColors {
    val Background = Color(0xFF0E0E0E)
    val CyanGlow = Color(0xFF2B2B2B)
    val Surface = Color(0xFF1B1B1B)
    val SurfaceElevated = Color(0xFF262626)
    val Border = Color(0xFF383838)
    val PrimaryCyan = Color(0xFFE8E8E8)
    val PrimaryCyanPressed = Color(0xFFCFCFCF)
    val TextPrimary = Color(0xFFF2F2F2)
    val TextSecondary = Color(0xFF9A9A9A)
    val Danger = Color(0xFFE5484D)
}

private val LightroomDarkScheme = darkColorScheme(
    primary = BearColors.PrimaryCyan,
    onPrimary = Color(0xFF121212),
    background = BearColors.Background,
    onBackground = BearColors.TextPrimary,
    surface = BearColors.Surface,
    onSurface = BearColors.TextPrimary,
    surfaceVariant = BearColors.SurfaceElevated,
    onSurfaceVariant = BearColors.TextSecondary,
    outline = BearColors.Border,
    secondaryContainer = Color(0xFF303030),
    onSecondaryContainer = BearColors.TextPrimary
)

@Composable
fun BearRoomTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightroomDarkScheme,
        content = content
    )
}


