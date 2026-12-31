package id.web.bearroom.pro.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.web.bearroom.pro.ui.theme.BearColors

@Composable
fun HistogramView(
    rBins: FloatArray,
    gBins: FloatArray,
    bBins: FloatArray,
    showShadowClip: Boolean,
    showHighlightClip: Boolean,
    onToggleShadowClip: () -> Unit,
    onToggleHighlightClip: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .width(142.dp)
            .height(58.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(BearColors.Background.copy(alpha = 0.80f))
            .border(1.dp, BearColors.Border.copy(alpha = 0.8f), RoundedCornerShape(8.dp))
            .padding(5.dp)
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            fun drawArea(bins: FloatArray, color: Color) {
                if (bins.isEmpty()) return
                val path = Path().apply { moveTo(0f, size.height) }
                val step = size.width / (bins.size - 1).coerceAtLeast(1)
                bins.forEachIndexed { idx, v ->
                    path.lineTo(idx * step, size.height * (1f - v.coerceIn(0f, 1f)))
                }
                path.lineTo(size.width, size.height)
                path.close()
                drawPath(path, color)
            }
            val lumBins = FloatArray(rBins.size) { i ->
                (0.2126f * rBins[i] + 0.7152f * gBins.getOrElse(i) { 0f } + 0.0722f * bBins.getOrElse(i) { 0f })
            }
            drawArea(rBins, Color(0xFFEF4444).copy(alpha = 0.35f))
            drawArea(gBins, Color(0xFF22C55E).copy(alpha = 0.32f))
            drawArea(bBins, Color(0xFF38BDF8).copy(alpha = 0.38f))
            drawArea(lumBins, Color.White.copy(alpha = 0.25f))
        }

        // Segitiga peringatan Clipping Bayangan (kiri)
        Text(
            text = "▲",
            fontSize = 10.sp,
            color = if (showShadowClip) BearColors.PrimaryCyan else BearColors.TextSecondary,
            modifier = Modifier
                .align(Alignment.TopStart)
                .clickable { onToggleShadowClip() }
        )

        // Segitiga peringatan Clipping Sorotan (kanan)
        Text(
            text = "▲",
            fontSize = 10.sp,
            color = if (showHighlightClip) BearColors.Danger else BearColors.TextSecondary,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .clickable { onToggleHighlightClip() }
        )
    }
}
