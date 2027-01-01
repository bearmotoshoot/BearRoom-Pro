package id.web.bearroom.pro.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.web.bearroom.pro.data.CurveMode
import id.web.bearroom.pro.data.CurvePoint
import id.web.bearroom.pro.data.ParametricCurveState
import id.web.bearroom.pro.data.ToneCurveState
import id.web.bearroom.pro.engine.ToneCurveMath
import id.web.bearroom.pro.ui.theme.BearColors
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

@Composable
fun ToneCurveView(
    toneCurve: ToneCurveState,
    onChange: (ToneCurveState) -> Unit,
    modifier: Modifier = Modifier,
    rHistogram: FloatArray? = null,
    gHistogram: FloatArray? = null,
    bHistogram: FloatArray? = null,
    isCurvePickActive: Boolean = false,
    onToggleCurvePick: (() -> Unit)? = null,
    onGestureStart: (() -> Unit)? = null,
    onGestureEnd: ((String) -> Unit)? = null
) {
    var activeChannel by remember { mutableIntStateOf(0) } // 0=RGB, 1=Merah, 2=Hijau, 3=Biru
    var draggingIndex by remember { mutableIntStateOf(-1) }
    var selectedIndex by remember(activeChannel) { mutableIntStateOf(-1) }
    var lastTapTimeMs by remember(activeChannel) { mutableLongStateOf(0L) }
    var lastTapOffset by remember(activeChannel) { mutableStateOf(Offset.Unspecified) }

    val channelColors = listOf(
        BearColors.TextPrimary,
        Color(0xFFE05252),
        Color(0xFF4CC37A),
        Color(0xFF5A9DF5)
    )
    val channelLabels = listOf("RGB", "Merah", "Hijau", "Biru")

    val points = when (activeChannel) {
        1 -> toneCurve.red
        2 -> toneCurve.green
        3 -> toneCurve.blue
        else -> toneCurve.master
    }.sortedBy { it.x }

    LaunchedEffect(points.size) {
        if (selectedIndex >= points.size) selectedIndex = -1
    }

    val currentPoints by rememberUpdatedState(points)
    val currentOnChange by rememberUpdatedState(onChange)
    val currentOnStart by rememberUpdatedState(onGestureStart)
    val currentOnEnd by rememberUpdatedState(onGestureEnd)
    val currentToneCurve by rememberUpdatedState(toneCurve)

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

    fun deleteInteriorPoint(idx: Int) {
        val pts = currentPoints
        if (idx > 0 && idx < pts.lastIndex) {
            currentOnStart?.invoke()
            updatePoints(pts.filterIndexed { i, _ -> i != idx })
            selectedIndex = -1
            currentOnEnd?.invoke("Hapus titik kurva ${channelLabels[activeChannel]}")
        }
    }

    val activeHistBins = remember(activeChannel, rHistogram, gHistogram, bHistogram) {
        when (activeChannel) {
            1 -> rHistogram
            2 -> gHistogram
            3 -> bHistogram
            else -> {
                if (rHistogram != null && gHistogram != null && bHistogram != null &&
                    rHistogram.size == gHistogram.size && rHistogram.size == bHistogram.size
                ) {
                    FloatArray(rHistogram.size) { i ->
                        (rHistogram[i] * 0.2126f + gHistogram[i] * 0.7152f + bHistogram[i] * 0.0722f)
                    }
                } else rHistogram
            }
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        // Baris 1 ringkas ala Lightroom: Mode (Titik | Parametrik) + Tarik Foto + Reset
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(BearColors.SurfaceElevated)
                    .border(0.8.dp, BearColors.Border, RoundedCornerShape(7.dp))
                    .padding(2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                listOf(CurveMode.POINT to "Kurva Titik", CurveMode.PARAMETRIC to "Parametrik").forEach { (modeOpt, lbl) ->
                    val active = toneCurve.mode == modeOpt
                    Text(
                        text = lbl,
                        color = if (active) BearColors.Background else BearColors.TextSecondary,
                        fontSize = 10.5.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (active) BearColors.PrimaryCyan else Color.Transparent)
                            .clickable {
                                if (!active) {
                                    currentOnStart?.invoke()
                                    onChange(toneCurve.copy(mode = modeOpt))
                                    currentOnEnd?.invoke("Mode $lbl")
                                }
                            }
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (toneCurve.mode == CurveMode.POINT && onToggleCurvePick != null) {
                    Text(
                        text = if (isCurvePickActive) "Aktif: Tarik" else "Tarik Foto",
                        color = if (isCurvePickActive) BearColors.Background else BearColors.PrimaryCyan,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isCurvePickActive) BearColors.PrimaryCyan else BearColors.SurfaceElevated)
                            .border(0.8.dp, if (isCurvePickActive) BearColors.PrimaryCyan else BearColors.Border, RoundedCornerShape(6.dp))
                            .clickable { onToggleCurvePick() }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = if (toneCurve.mode == CurveMode.POINT) "Reset ${channelLabels[activeChannel]}" else "Reset",
                    color = BearColors.PrimaryCyan,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            currentOnStart?.invoke()
                            if (toneCurve.mode == CurveMode.POINT) {
                                updatePoints(listOf(CurvePoint(0f, 0f), CurvePoint(1f, 1f)))
                                selectedIndex = -1
                                currentOnEnd?.invoke("Reset Kurva ${channelLabels[activeChannel]}")
                            } else {
                                onChange(toneCurve.copy(parametric = ParametricCurveState()))
                                currentOnEnd?.invoke("Reset Kurva Parametrik")
                            }
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }
        }

        if (toneCurve.mode == CurveMode.POINT) {
            Spacer(Modifier.height(6.dp))
            // Baris 2: Pemilih Kanal (RGB | R | G | B) di kiri + Info Masuk/Keluar atau Hapus Titik di kanan
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    channelLabels.forEachIndexed { idx, label ->
                        val active = activeChannel == idx
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (active) BearColors.CyanGlow else BearColors.SurfaceElevated)
                                .border(
                                    0.9.dp,
                                    if (active) channelColors[idx].copy(alpha = 0.85f) else BearColors.Border,
                                    RoundedCornerShape(6.dp)
                                )
                                .clickable { activeChannel = idx }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(RoundedCornerShape(100.dp))
                                    .background(channelColors[idx].copy(alpha = if (active) 1f else 0.72f))
                            )
                            Text(
                                text = label,
                                fontSize = 10.5.sp,
                                color = if (active) channelColors[idx] else BearColors.TextSecondary,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }
                val selPt = points.getOrNull(selectedIndex)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (selPt != null) {
                        val inVal = (selPt.x * 255f).roundToInt().coerceIn(0, 255)
                        val outVal = (selPt.y * 255f).roundToInt().coerceIn(0, 255)
                        Text(
                            text = "$inVal→$outVal",
                            color = BearColors.TextPrimary,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    } else {
                        Text(
                            text = "2× ketuk: hapus",
                            color = BearColors.TextSecondary,
                            fontSize = 9.5.sp
                        )
                    }
                    if (selectedIndex in 1 until points.lastIndex) {
                        Text(
                            text = "Hapus",
                            color = BearColors.Danger,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(BearColors.Danger.copy(alpha = 0.12f))
                                .clickable { deleteInteriorPoint(selectedIndex) }
                                .padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            val strokeColor = channelColors[activeChannel]
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(212.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(BearColors.Background)
                    .border(1.dp, BearColors.Border, RoundedCornerShape(10.dp))
                    .pointerInput(activeChannel) {
                        val pad = 10.dp.toPx()
                        val hitRadiusPx = 28.dp.toPx()
                        val doubleTapDistPx = 32.dp.toPx()
                        val slopPx = viewConfiguration.touchSlop
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            val downPos = down.position
                            val nowMs = System.currentTimeMillis()
                            val plotW = (size.width.toFloat() - pad * 2f).coerceAtLeast(1f)
                            val plotH = (size.height.toFloat() - pad * 2f).coerceAtLeast(1f)
                            val downNx = ((downPos.x - pad) / plotW).coerceIn(0f, 1f)
                            val downNy = (1f - (downPos.y - pad) / plotH).coerceIn(0f, 1f)

                            val pts = currentPoints
                            // Cari titik terdekat dalam radius layar (dengan padding tepi sehingga ujung sudut mudah disentuh)
                            var nearestIdx = -1
                            var nearestDistPx = Float.MAX_VALUE
                            pts.forEachIndexed { idx, p ->
                                val px = pad + p.x * plotW
                                val py = pad + (1f - p.y) * plotH
                                val d = hypot(px - downPos.x, py - downPos.y)
                                if (d < nearestDistPx) {
                                    nearestDistPx = d
                                    nearestIdx = idx
                                }
                            }

                            // Deteksi double-tap untuk menghapus titik tengah
                            val isDoubleTap = (nowMs - lastTapTimeMs) < 320L &&
                                lastTapOffset != Offset.Unspecified &&
                                hypot(downPos.x - lastTapOffset.x, downPos.y - lastTapOffset.y) < doubleTapDistPx
                            if (isDoubleTap && nearestIdx in 1 until pts.lastIndex && nearestDistPx <= hitRadiusPx) {
                                deleteInteriorPoint(nearestIdx)
                                lastTapTimeMs = 0L
                                lastTapOffset = Offset.Unspecified
                                draggingIndex = -1
                                do {
                                    val ev = awaitPointerEvent()
                                    ev.changes.forEach { it.consume() }
                                } while (ev.changes.any { it.pressed })
                                return@awaitEachGesture
                            }

                            lastTapTimeMs = nowMs
                            lastTapOffset = downPos

                            var activeIdx: Int
                            var mutated = false
                            val localPts = pts.toMutableList()
                            val grabbedExisting = nearestIdx >= 0 && nearestDistPx <= hitRadiusPx
                            currentOnStart?.invoke()

                            if (grabbedExisting) {
                                activeIdx = nearestIdx
                                selectedIndex = nearestIdx
                                draggingIndex = nearestIdx
                            } else if (downNx <= 0.05f && localPts.isNotEmpty()) {
                                activeIdx = 0
                                selectedIndex = 0
                                draggingIndex = 0
                                localPts[0] = CurvePoint(0f, downNy)
                                updatePoints(localPts.toList())
                                mutated = true
                            } else if (downNx >= 0.95f && localPts.isNotEmpty()) {
                                activeIdx = localPts.lastIndex
                                selectedIndex = activeIdx
                                draggingIndex = activeIdx
                                localPts[localPts.lastIndex] = CurvePoint(1f, downNy)
                                updatePoints(localPts.toList())
                                mutated = true
                            } else if (localPts.size < 16) {
                                val safeX = downNx.coerceIn(0.04f, 0.96f)
                                val closeIdx = localPts.indexOfFirst { abs(it.x - safeX) < 0.03f }
                                if (closeIdx >= 0) {
                                    activeIdx = closeIdx
                                    selectedIndex = closeIdx
                                    draggingIndex = closeIdx
                                } else {
                                    val updated = (localPts + CurvePoint(safeX, downNy)).sortedBy { it.x }
                                    localPts.clear()
                                    localPts.addAll(updated)
                                    activeIdx = localPts.indexOfFirst { abs(it.x - safeX) < 0.0005f }
                                    selectedIndex = activeIdx
                                    draggingIndex = activeIdx
                                    updatePoints(localPts.toList())
                                    mutated = true
                                }
                            } else {
                                activeIdx = -1
                                draggingIndex = -1
                            }

                            var moved = false
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    change.consume()
                                    break
                                }
                                change.consume()
                                val distFromDown = hypot(change.position.x - downPos.x, change.position.y - downPos.y)
                                if (!moved && distFromDown > slopPx) moved = true
                                if (moved && activeIdx in localPts.indices) {
                                    val nx = ((change.position.x - pad) / plotW).coerceIn(0f, 1f)
                                    val ny = (1f - (change.position.y - pad) / plotH).coerceIn(0f, 1f)
                                    val clampedX = when (activeIdx) {
                                        0 -> 0f
                                        localPts.lastIndex -> 1f
                                        else -> {
                                            val minX = localPts[activeIdx - 1].x + 0.03f
                                            val maxX = localPts[activeIdx + 1].x - 0.03f
                                            nx.coerceIn(minX, maxX.coerceAtLeast(minX))
                                        }
                                    }
                                    localPts[activeIdx] = CurvePoint(clampedX, ny)
                                    updatePoints(localPts.toList())
                                    mutated = true
                                }
                            }

                            draggingIndex = -1
                            if (mutated) {
                                currentOnEnd?.invoke("Ubah Kurva ${channelLabels[activeChannel]}")
                            }
                        }
                    }
            ) {
                val pad = 10.dp.toPx()
                val w = (size.width - pad * 2f).coerceAtLeast(1f)
                val h = (size.height - pad * 2f).coerceAtLeast(1f)

                // Latar histogram halus ala Lightroom Mobile
                activeHistBins?.let { bins ->
                    if (bins.size >= 4) {
                        val maxBin = bins.maxOrNull()?.takeIf { it > 0.001f } ?: 1f
                        val hPath = Path()
                        hPath.moveTo(pad, pad + h)
                        for (i in bins.indices) {
                            val px = pad + (i.toFloat() / (bins.size - 1)) * w
                            val norm = (bins[i] / maxBin).coerceIn(0f, 1f)
                            val py = pad + h - norm * h * 0.88f
                            hPath.lineTo(px, py)
                        }
                        hPath.lineTo(pad + w, pad + h)
                        hPath.close()
                        drawPath(hPath, strokeColor.copy(alpha = 0.14f))
                    }
                }

                // Garis grid 4×4 presisi
                for (i in 0..4) {
                    val gridAlpha = when (i) {
                        0, 4 -> 0.25f
                        2 -> 0.55f
                        else -> 0.30f
                    }
                    drawLine(BearColors.Border.copy(alpha = gridAlpha), Offset(pad + w * (i / 4f), pad), Offset(pad + w * (i / 4f), pad + h), 1f)
                    drawLine(BearColors.Border.copy(alpha = gridAlpha), Offset(pad, pad + h * (i / 4f)), Offset(pad + w, pad + h * (i / 4f)), 1f)
                }
                // Garis diagonal netral referensi
                drawLine(
                    color = BearColors.TextSecondary.copy(alpha = 0.35f),
                    start = Offset(pad, pad + h),
                    end = Offset(pad + w, pad),
                    strokeWidth = 1.2f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                )

                // Kurva halus monotone cubic spline (Fritsch-Carlson)
                val lut = ToneCurveMath.sampleChannelLut(points)
                val path = Path()
                for (i in 0 until 256) {
                    val px = pad + (i / 255f) * w
                    val py = pad + (1f - lut[i]) * h
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                drawPath(path, strokeColor, style = Stroke(width = 2.8f))

                // Titik kontrol ala Lightroom (cincin luar saat aktif/diseret)
                points.forEachIndexed { idx, pt ->
                    val center = Offset(pad + pt.x * w, pad + (1f - pt.y) * h)
                    val isActive = idx == draggingIndex || idx == selectedIndex
                    if (isActive) {
                        drawCircle(strokeColor.copy(alpha = 0.28f), radius = 14f, center = center)
                        drawCircle(BearColors.Background, radius = 8.5f, center = center)
                        drawCircle(strokeColor, radius = 8.5f, center = center, style = Stroke(width = 2.4f))
                    } else {
                        drawCircle(BearColors.Background, radius = 6.5f, center = center)
                        drawCircle(strokeColor, radius = 4.5f, center = center)
                    }
                }
            }
        } else {
            val p = toneCurve.parametric
            // Pratinjau kurva parametrik dengan 4 pita zona nada khas Lightroom (Bayangan | Gelap | Terang | Sorotan)
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(112.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(BearColors.Background)
                    .border(1.dp, BearColors.Border, RoundedCornerShape(10.dp))
            ) {
                val w = size.width
                val h = size.height
                // 4 pita zona halus
                val zoneAlphas = listOf(0.05f, 0.025f, 0.05f, 0.08f)
                for (z in 0 until 4) {
                    drawRect(
                        color = BearColors.TextPrimary.copy(alpha = zoneAlphas[z]),
                        topLeft = Offset(w * (z / 4f), 0f),
                        size = androidx.compose.ui.geometry.Size(w / 4f, h)
                    )
                }
                for (i in 1..3) {
                    drawLine(BearColors.Border.copy(alpha = 0.45f), Offset(w * (i / 4f), 0f), Offset(w * (i / 4f), h), 1f)
                    drawLine(BearColors.Border.copy(alpha = 0.35f), Offset(0f, h * (i / 4f)), Offset(w, h * (i / 4f)), 1f)
                }
                drawLine(
                    color = BearColors.TextSecondary.copy(alpha = 0.35f),
                    start = Offset(0f, h),
                    end = Offset(w, 0f),
                    strokeWidth = 1.2f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                )
                val paramLut = ToneCurveMath.sampleChannelLut(
                    listOf(CurvePoint(0f, 0f), CurvePoint(1f, 1f)),
                    parametric = p
                )
                val path = Path()
                for (i in 0 until 256) {
                    val px = (i / 255f) * w
                    val py = (1f - paramLut[i]) * h
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                drawPath(path, BearColors.TextPrimary, style = Stroke(width = 2.6f))
            }
            Spacer(Modifier.height(4.dp))
            PrecisionSlider(
                "Sorotan",
                p.highlights,
                -100f..100f,
                onValueChange = { v -> onChange(toneCurve.copy(parametric = p.copy(highlights = v))) },
                onValueChangeStart = { currentOnStart?.invoke() },
                onValueChangeFinished = { currentOnEnd?.invoke("Ubah Sorotan Parametrik") }
            )
            PrecisionSlider(
                "Terang",
                p.lights,
                -100f..100f,
                onValueChange = { v -> onChange(toneCurve.copy(parametric = p.copy(lights = v))) },
                onValueChangeStart = { currentOnStart?.invoke() },
                onValueChangeFinished = { currentOnEnd?.invoke("Ubah Terang Parametrik") }
            )
            PrecisionSlider(
                "Gelap",
                p.darks,
                -100f..100f,
                onValueChange = { v -> onChange(toneCurve.copy(parametric = p.copy(darks = v))) },
                onValueChangeStart = { currentOnStart?.invoke() },
                onValueChangeFinished = { currentOnEnd?.invoke("Ubah Gelap Parametrik") }
            )
            PrecisionSlider(
                "Bayangan",
                p.shadows,
                -100f..100f,
                onValueChange = { v -> onChange(toneCurve.copy(parametric = p.copy(shadows = v))) },
                onValueChangeStart = { currentOnStart?.invoke() },
                onValueChangeFinished = { currentOnEnd?.invoke("Ubah Bayangan Parametrik") }
            )
        }
    }
}
