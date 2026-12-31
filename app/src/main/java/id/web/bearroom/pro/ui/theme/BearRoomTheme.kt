package id.web.bearroom.pro.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object BearColors {
    val Background = Color(0xFF09090B)
    val CyanGlow = Color(0xFF082F38)
    val Surface = Color(0xFF121215)
    val SurfaceElevated = Color(0xFF18181B)
    val Border = Color(0xFF27272A)
    val PrimaryCyan = Color(0xFF22D3EE)
    val PrimaryCyanPressed = Color(0xFF06B6D4)
    val TextPrimary = Color(0xFFF4F4F5)
    val TextSecondary = Color(0xFFA1A1AA)
    val Danger = Color(0xFFEF4444)
}

private val CarbonDarkScheme = darkColorScheme(
    primary = BearColors.PrimaryCyan,
    onPrimary = Color(0xFF042F2E),
    background = BearColors.Background,
    onBackground = BearColors.TextPrimary,
    surface = BearColors.Surface,
    onSurface = BearColors.TextPrimary,
    surfaceVariant = BearColors.SurfaceElevated,
    onSurfaceVariant = BearColors.TextSecondary,
    outline = BearColors.Border
)

@Composable
fun BearRoomTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = CarbonDarkScheme,
        content = content
    )
}
