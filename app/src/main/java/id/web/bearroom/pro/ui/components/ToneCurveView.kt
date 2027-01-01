package id.web.bearroom.pro.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.web.bearroom.pro.data.CurveMode
import id.web.bearroom.pro.data.CurvePoint
import id.web.bearroom.pro.data.ToneCurveState
import id.web.bearroom.pro.engine.ToneCurveMath
import id.web.bearroom.pro.ui.theme.BearColors
import kotlin.math.hypot

@Composable
fun ToneCurveView(
    toneCurve: ToneCurveState,
    onChange: (ToneCurveState) -> Unit,
    modifier: Modifier = Modifier
) {
    var activeChannel by remember { mutableIntStateOf(0) } // 0=RGB, 1=Merah, 2=Hijau, 3=Biru
    var draggingIndex by remember { mutableIntStateOf(-1) }
    val channelColors = listOf(BearColors.PrimaryCyan, Color(0xFFEF4444), Color(0xFF22C55E), Color(0xFF3B82F6))
    val channelLabels = listOf("RGB", "Merah", "Hijau", "Biru")

    val points = when (activeChannel) {
        1 -> toneCurve.red
        2 -> toneCurve.green
        3 -> toneCurve.blue
        else -> toneCurve.master
    }.sortedBy { it.x }

    val currentPoints by androidx.compose.runtime.rememberUpdatedState(points)
    val currentOnChange by androidx.compose.runtime.rememberUpdatedState(onChange)
    val currentToneCurve by androidx.compose.runtime.rememberUpdatedState(toneCurve)

    fun updatePoints(next: List<CurvePoint>) {
        val sorted = next.sortedBy { it.x }
        val tc = currentToneCurve
        currentOnChange(
            when (activeChannel) {
                1 -> tc.copy(red = sorted)
                2 -> tc.copy(green = sorted)
                3 -> tc.copy(blue = sorted)
                else -> tc.copy(master = sorted)
            }
        )
    }

    Column(modifier = modifier.fillMaxWidth()) {
        val neutralChipColors = FilterChipDefaults.filterChipColors(
            containerColor = BearColors.SurfaceElevated,
            labelColor = BearColors.TextSecondary,
            selectedContainerColor = BearColors.CyanGlow,
            selectedLabelColor = BearColors.TextPrimary
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = toneCurve.mode == CurveMode.POINT,
                    onClick = { onChange(toneCurve.copy(mode = CurveMode.POINT)) },
                    colors = neutralChipColors,
                    label = { Text("Kurva Titik", fontSize = 11.sp) }
                )
                FilterChip(
                    selected = toneCurve.mode == CurveMode.PARAMETRIC,
                    onClick = { onChange(toneCurve.copy(mode = CurveMode.PARAMETRIC)) },
                    colors = neutralChipColors,
                    label = { Text("Parametrik", fontSize = 11.sp) }
                )
            }
            TextButton(onClick = {
                updatePoints(listOf(CurvePoint(0f, 0f), CurvePoint(1f, 1f)))
            }) {
                Text("Reset Kurva", color = BearColors.PrimaryCyan, fontSize = 11.sp)
            }
        }

        if (toneCurve.mode == CurveMode.POINT) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                channelLabels.forEachIndexed { idx, label ->
                    FilterChip(
                        selected = activeChannel == idx,
                        onClick = { activeChannel = idx },
                        colors = neutralChipColors,
                        label = { Text(label, fontSize = 11.sp, color = if (activeChannel == idx) channelColors[idx] else BearColors.TextSecondary) }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))

            val strokeColor = channelColors[activeChannel]
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(156.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(BearColors.Surface)
                    .border(1.dp, BearColors.Border, RoundedCornerShape(10.dp))
                    .pointerInput(activeChannel) {
                        detectTapGestures(
                            onDoubleTap = { offset ->
                                val pts = currentPoints
                                val nx = (offset.x / size.width).coerceIn(0f, 1f)
                                val ny = (1f - offset.y / size.height).coerceIn(0f, 1f)
                                val hit = pts.indexOfFirst { hypot(it.x - nx, it.y - ny) < 0.08f }
                                if (hit > 0 && hit < pts.lastIndex) {
                                    updatePoints(pts.filterIndexed { i, _ -> i != hit })
                                }
                            }
                        )
                    }
                    .pointerInput(activeChannel) {
                        detectDragGestures(
                            onDragStart = { offset ->
                                val pts = currentPoints
                                val nx = (offset.x / size.width).coerceIn(0f, 1f)
                                val ny = (1f - offset.y / size.height).coerceIn(0f, 1f)
                                val nearestIdx = pts.indices.minByOrNull { i ->
                                    hypot(pts[i].x - nx, pts[i].y - ny)
                                } ?: -1
                                val nearestDist = if (nearestIdx >= 0) hypot(pts[nearestIdx].x - nx, pts[nearestIdx].y - ny) else 999f
                                when {
                                    nearestIdx >= 0 && nearestDist < 0.10f -> {
                                        draggingIndex = nearestIdx
                                    }
                                    nx <= 0.05f && pts.isNotEmpty() -> {
                                        // Langsung tangkap titik ujung shadow agar tidak muncul titik mepet 0.02f
                                        draggingIndex = 0
                                        val mutable = pts.toMutableList()
                                        mutable[0] = CurvePoint(0f, ny)
                                        updatePoints(mutable)
                                    }
                                    nx >= 0.95f && pts.isNotEmpty() -> {
                                        // Langsung tangkap titik ujung highlight agar tidak muncul titik mepet 0.98f
                                        draggingIndex = pts.lastIndex
                                        val mutable = pts.toMutableList()
                                        mutable[pts.lastIndex] = CurvePoint(1f, ny)
                                        updatePoints(mutable)
                                    }
                                    pts.size < 16 -> {
                                        val safeX = nx.coerceIn(0.05f, 0.95f)
                                        if (pts.any { kotlin.math.abs(it.x - safeX) < 0.03f }) {
                                            draggingIndex = pts.indices.minByOrNull { kotlin.math.abs(pts[it].x - safeX) } ?: -1
                                        } else {
                                            val updated = (pts + CurvePoint(safeX, ny)).sortedBy { it.x }
                                            draggingIndex = updated.indexOfFirst { kotlin.math.abs(it.x - safeX) < 0.0005f }
                                            updatePoints(updated)
                                        }
                                    }
                                }
                            },
                            onDragEnd = { draggingIndex = -1 },
                            onDragCancel = { draggingIndex = -1 },
                            onDrag = { change, _ ->
                                change.consume()
                                val pts = currentPoints
                                if (draggingIndex !in pts.indices) return@detectDragGestures
                                val nx = (change.position.x / size.width).coerceIn(0f, 1f)
                                val ny = (1f - change.position.y / size.height).coerceIn(0f, 1f)
                                val mutable = pts.toMutableList()
                                val clampedX = when (draggingIndex) {
                                    0 -> 0f
                                    mutable.lastIndex -> 1f
                                    else -> {
                                        val minX = mutable[draggingIndex - 1].x + 0.03f
                                        val maxX = mutable[draggingIndex + 1].x - 0.03f
                                        nx.coerceIn(minX, maxX.coerceAtLeast(minX))
                                    }
                                }
                                mutable[draggingIndex] = CurvePoint(clampedX, ny)
                                updatePoints(mutable)
                            }
                        )
                    }
            ) {
                val w = size.width
                val h = size.height
                // Kotak grafik 4x4
                for (i in 1..3) {
                    drawLine(BearColors.Border, Offset(w * (i / 4f), 0f), Offset(w * (i / 4f), h), 1f)
                    drawLine(BearColors.Border, Offset(0f, h * (i / 4f)), Offset(w, h * (i / 4f)), 1f)
                }
                drawLine(BearColors.Border.copy(alpha = 0.6f), Offset(0f, h), Offset(w, 0f), 1.5f)

                val lut = ToneCurveMath.sampleChannelLut(points)
                val path = Path()
                for (i in 0 until 256) {
                    val px = (i / 255f) * w
                    val py = (1f - lut[i]) * h
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                drawPath(path, strokeColor, style = Stroke(width = 3f))

                points.forEach { pt ->
                    drawCircle(BearColors.Background, radius = 7f, center = Offset(pt.x * w, (1f - pt.y) * h))
                    drawCircle(strokeColor, radius = 5f, center = Offset(pt.x * w, (1f - pt.y) * h))
                }
            }
        } else {
            val p = toneCurve.parametric
            PrecisionSlider("Sorotan", p.highlights, -100f..100f, { v -> onChange(toneCurve.copy(parametric = p.copy(highlights = v))) })
            PrecisionSlider("Terang", p.lights, -100f..100f, { v -> onChange(toneCurve.copy(parametric = p.copy(lights = v))) })
            PrecisionSlider("Gelap", p.darks, -100f..100f, { v -> onChange(toneCurve.copy(parametric = p.copy(darks = v))) })
            PrecisionSlider("Bayangan", p.shadows, -100f..100f, { v -> onChange(toneCurve.copy(parametric = p.copy(shadows = v))) })
        }
    }
}
