package id.web.bearroom.pro.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.web.bearroom.pro.ui.theme.BearColors
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Slider presisi ala Lightroom Mobile:
 * - Geser (drag) mulus mengikuti jari di seluruh track.
 * - Ketuk (tap) di kiri/kanan thumb mengubah nilai secara bertahap terukur (mis. ±0.30 EV / ±5),
 *   TIDAK langsung melompat ke koordinat jari.
 * - Tombol - / + halus di samping angka untuk koreksi cepat bertahap.
 * - Ketuk ganda (double-tap) untuk reset ke nilai default.
 */
@Composable
fun PrecisionSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: (() -> Unit)? = null,
    onValueChangeStart: (() -> Unit)? = null,
    defaultValue: Float = 0f,
    unit: String = "",
    decimals: Int = 0,
    tapStep: Float? = null
) {
    val haptic = LocalHapticFeedback.current
    val currentValue by rememberUpdatedState(value.coerceIn(range.start, range.endInclusive))
    val onChange by rememberUpdatedState(onValueChange)
    val onFinish by rememberUpdatedState(onValueChangeFinished)
    val onStart by rememberUpdatedState(onValueChangeStart)

    val span = (range.endInclusive - range.start).coerceAtLeast(0.01f)
    val step = remember(range, decimals, tapStep) {
        tapStep ?: when {
            span <= 12f && decimals >= 2 -> 0.10f // Pencahayaan (-5..+5 EV) -> +0.10 EV per klik
            span <= 6f && decimals >= 1 -> 0.2f   // Radius / Zoom kecil
            span <= 20f -> 1f
            span <= 160f -> 5f
            else -> 5f                            // -100..100 -> ±5 per tap
        }
    }

    val clamped = currentValue
    val formatted = if (decimals > 0) String.format("%.${decimals}f%s", clamped, unit) else "${clamped.roundToInt()}$unit"
    var dragFraction by remember { mutableFloatStateOf(0f) }

    fun applyStepped(delta: Float) {
        val raw = (currentValue + delta).coerceIn(range.start, range.endInclusive)
        val rounded = if (decimals == 0) raw.roundToInt().toFloat()
        else {
            val factor = Math.pow(10.0, decimals.toDouble()).toFloat()
            (raw * factor).roundToInt() / factor
        }
        if ((currentValue < defaultValue && rounded >= defaultValue) ||
            (currentValue > defaultValue && rounded <= defaultValue) ||
            abs(rounded - defaultValue) < 0.0001f
        ) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        onStart?.invoke()
        onChange(rounded)
        onFinish?.invoke()
    }

    val isModified = abs(clamped - defaultValue) > 0.001f

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                color = if (isModified) BearColors.TextPrimary else BearColors.TextSecondary,
                fontSize = 12.sp,
                fontWeight = if (isModified) FontWeight.Medium else FontWeight.Normal,
                modifier = Modifier.pointerInput(defaultValue) {
                    detectTapGestures(onDoubleTap = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onStart?.invoke()
                        onChange(defaultValue)
                        onFinish?.invoke()
                    })
                }
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .clickable { applyStepped(-step) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "−",
                        color = BearColors.TextSecondary.copy(alpha = 0.65f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Text(
                    text = if (clamped > 0.001f && defaultValue == 0f) "+$formatted" else formatted,
                    color = if (isModified) BearColors.PrimaryCyan else BearColors.TextPrimary.copy(alpha = 0.85f),
                    fontSize = 11.5.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = if (isModified) FontWeight.SemiBold else FontWeight.Normal,
                    modifier = Modifier
                        .padding(horizontal = 2.dp)
                        .pointerInput(defaultValue) {
                            detectTapGestures(onDoubleTap = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onStart?.invoke()
                                onChange(defaultValue)
                                onFinish?.invoke()
                            })
                        }
                )
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .clickable { applyStepped(step) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "+",
                        color = BearColors.TextSecondary.copy(alpha = 0.65f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .pointerInput(range, defaultValue, step) {
                    detectTapGestures(
                        onDoubleTap = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onStart?.invoke()
                            onChange(defaultValue)
                            onFinish?.invoke()
                        },
                        onTap = { tapOffset ->
                            val padPx = 10.dp.toPx()
                            val usableW = (size.width - padPx * 2f).coerceAtLeast(1f)
                            val thumbNorm = ((currentValue - range.start) / span).coerceIn(0f, 1f)
                            val thumbX = padPx + thumbNorm * usableW
                            val deadZone = 14.dp.toPx()
                            when {
                                tapOffset.x < thumbX - deadZone -> applyStepped(-step)
                                tapOffset.x > thumbX + deadZone -> applyStepped(step)
                            }
                        }
                    )
                }
                .pointerInput(range, defaultValue) {
                    detectHorizontalDragGestures(
                        onDragStart = { _ ->
                            dragFraction = ((currentValue - range.start) / span).coerceIn(0f, 1f)
                            onStart?.invoke()
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            val padPx = 10.dp.toPx()
                            val usableW = (size.width - padPx * 2f).coerceAtLeast(1f)
                            dragFraction = (dragFraction + dragAmount / usableW).coerceIn(0f, 1f)
                            var next = range.start + dragFraction * span
                            val snapThresh = span * 0.012f
                            if (abs(next - defaultValue) < snapThresh) {
                                next = defaultValue
                            }
                            if ((currentValue < defaultValue && next >= defaultValue) ||
                                (currentValue > defaultValue && next <= defaultValue)
                            ) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onChange(next.coerceIn(range.start, range.endInclusive))
                        },
                        onDragEnd = { onFinish?.invoke() },
                        onDragCancel = { onFinish?.invoke() }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp)
            ) {
                val pad = 10.dp.toPx()
                val trackW = (size.width - pad * 2f).coerceAtLeast(1f)
                val cy = size.height / 2f
                val trackH = 2.5.dp.toPx()

                // Track non-aktif abu netral khas Lightroom
                drawRoundRect(
                    color = BearColors.Border,
                    topLeft = Offset(pad, cy - trackH / 2f),
                    size = Size(trackW, trackH),
                    cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
                )

                val defNorm = ((defaultValue - range.start) / span).coerceIn(0f, 1f)
                val valNorm = ((clamped - range.start) / span).coerceIn(0f, 1f)
                val defX = pad + defNorm * trackW
                val thumbX = pad + valNorm * trackW

                // Highlight biru lembut dari titik default ke posisi thumb
                val startX = minOf(defX, thumbX)
                val endX = maxOf(defX, thumbX)
                if (endX - startX > 1f) {
                    drawRoundRect(
                        color = BearColors.PrimaryCyan,
                        topLeft = Offset(startX, cy - trackH / 2f),
                        size = Size((endX - startX).coerceAtLeast(2f), trackH),
                        cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
                    )
                }

                // Tanda garis tengah (titik 0 / default) tipis ala Lightroom
                drawLine(
                    color = BearColors.TextSecondary.copy(alpha = 0.7f),
                    start = Offset(defX, cy - 4.5.dp.toPx()),
                    end = Offset(defX, cy + 4.5.dp.toPx()),
                    strokeWidth = 1.2.dp.toPx()
                )

                // Thumb lingkaran putih bersih tanpa glow neon berlebihan
                drawCircle(
                    color = BearColors.Background.copy(alpha = 0.6f),
                    radius = 8.dp.toPx(),
                    center = Offset(thumbX, cy)
                )
                drawCircle(
                    color = BearColors.TextPrimary,
                    radius = 6.5.dp.toPx(),
                    center = Offset(thumbX, cy)
                )
            }
        }
    }
}
