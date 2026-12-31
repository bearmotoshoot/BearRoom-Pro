package id.web.bearroom.pro.ui.components

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import id.web.bearroom.pro.ui.theme.BearColors
import kotlin.math.abs

@Composable
fun PrecisionSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: (() -> Unit)? = null,
    defaultValue: Float = 0f,
    unit: String = "",
    decimals: Int = 0
) {
    val haptic = LocalHapticFeedback.current
    val formatted = if (decimals > 0) String.format("%.${decimals}f%s", value, unit) else "${value.toInt()}$unit"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(defaultValue) {
                detectTapGestures(onDoubleTap = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onValueChange(defaultValue)
                    onValueChangeFinished?.invoke()
                })
            }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                color = BearColors.TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = if (value > 0 && defaultValue == 0f) "+$formatted" else formatted,
                color = if (abs(value - defaultValue) > 0.001f) BearColors.PrimaryCyan else BearColors.TextPrimary,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = { next ->
                // Soft haptic detent when passing zero
                if ((value < defaultValue && next >= defaultValue) || (value > defaultValue && next <= defaultValue)) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                onValueChange(next)
            },
            valueRange = range,
            onValueChangeFinished = onValueChangeFinished,
            colors = SliderDefaults.colors(
                thumbColor = BearColors.TextPrimary,
                activeTrackColor = BearColors.PrimaryCyan,
                inactiveTrackColor = BearColors.Border
            )
        )
    }
}
