package id.web.bearroom.pro.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.web.bearroom.pro.data.ColorWheel
import id.web.bearroom.pro.ui.theme.BearColors
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

@Composable
fun ColorWheelView(
    label: String,
    wheel: ColorWheel,
    onWheelChange: (ColorWheel) -> Unit,
    modifier: Modifier = Modifier,
    wheelSize: Dp = 86.dp,
    onWheelChangeStart: (() -> Unit)? = null,
    onWheelChangeFinished: (() -> Unit)? = null
) {
    val currentWheel by rememberUpdatedState(wheel)
    val currentOnChange by rememberUpdatedState(onWheelChange)
    val currentOnStart by rememberUpdatedState(onWheelChangeStart)
    val currentOnEnd by rememberUpdatedState(onWheelChangeFinished)
    var lastTapTimeMs by remember { mutableLongStateOf(0L) }
    var lastTapPos by remember { mutableStateOf(Offset.Unspecified) }

    fun updateFromPoint(px: Float, py: Float, width: Float) {
        val cx = width / 2f
        val cy = width / 2f
        val maxR = (width / 2f - 6f).coerceAtLeast(1f)
        val dx = px - cx
        val dy = py - cy
        val dist = (hypot(dx, dy) / maxR).coerceIn(0f, 1f)
        val deg = ((Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())) + 360.0) % 360.0).toFloat()
        currentOnChange(currentWheel.copy(hue = deg, saturation = dist * 100f))
    }

    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        if (label.isNotEmpty()) {
            Text(text = label, color = BearColors.TextSecondary, fontSize = 11.sp)
            Spacer(Modifier.height(6.dp))
        }
        Canvas(
            modifier = Modifier
                .size(wheelSize)
                .pointerInput(Unit) {
                    val doubleTapDistPx = 28.dp.toPx()
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        val now = System.currentTimeMillis()
                        val isDoubleTap = (now - lastTapTimeMs) < 320L &&
                            lastTapPos != Offset.Unspecified &&
                            hypot(down.position.x - lastTapPos.x, down.position.y - lastTapPos.y) < doubleTapDistPx

                        if (isDoubleTap) {
                            currentOnStart?.invoke()
                            currentOnChange(ColorWheel())
                            currentOnEnd?.invoke()
                            lastTapTimeMs = 0L
                            lastTapOffsetReset@ Unit
                            lastTapPos = Offset.Unspecified
                            do {
                                val ev = awaitPointerEvent()
                                ev.changes.forEach { it.consume() }
                            } while (ev.changes.any { it.pressed })
                            return@awaitEachGesture
                        }

                        lastTapTimeMs = now
                        lastTapPos = down.position
                        currentOnStart?.invoke()
                        updateFromPoint(down.position.x, down.position.y, size.width.toFloat())
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                change.consume()
                                break
                            }
                            change.consume()
                            updateFromPoint(change.position.x, change.position.y, size.width.toFloat())
                        }
                        currentOnEnd?.invoke()
                    }
                }
        ) {
            val r = size.minDimension / 2f
            drawCircle(
                brush = Brush.sweepGradient(
                    listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)
                ),
                radius = r,
                alpha = 0.78f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(BearColors.SurfaceElevated, Color.Transparent),
                    radius = r
                ),
                radius = r
            )
            drawCircle(color = BearColors.Border, radius = r, style = Stroke(width = 2f))

            val rad = Math.toRadians(wheel.hue.toDouble())
            val d = (wheel.saturation / 100f) * (r - 6f)
            val px = center.x + (cos(rad) * d).toFloat()
            val py = center.y + (sin(rad) * d).toFloat()
            drawCircle(Color.White, radius = if (wheelSize >= 120.dp) 8f else 6f, center = Offset(px, py))
            drawCircle(BearColors.Background, radius = if (wheelSize >= 120.dp) 8f else 6f, center = Offset(px, py), style = Stroke(width = 2f))
        }
    }
}
