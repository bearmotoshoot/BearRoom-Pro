package id.web.bearroom.pro.ui

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint as AndroidPaint
import android.opengl.GLSurfaceView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Colorize
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Details
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Gradient
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Redo
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Undo
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.VerticalSplit
import androidx.compose.material.icons.outlined.ViewCarousel
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import id.web.bearroom.pro.data.AspectRatioOption
import id.web.bearroom.pro.data.ColorCalibrationState
import id.web.bearroom.pro.data.CornerQuad
import id.web.bearroom.pro.data.DetectedObjectType
import id.web.bearroom.pro.data.LensBlurMode
import id.web.bearroom.pro.data.MaskOperation
import id.web.bearroom.pro.data.MaskType
import id.web.bearroom.pro.data.PhotoFlag
import id.web.bearroom.pro.data.TextLayer
import id.web.bearroom.pro.engine.GlPhotoRenderer
import id.web.bearroom.pro.engine.ToneCurveMath
import id.web.bearroom.pro.ui.components.ColorWheelView
import id.web.bearroom.pro.ui.components.ExportSheet
import id.web.bearroom.pro.ui.components.HistogramView
import id.web.bearroom.pro.ui.components.PrecisionSlider
import id.web.bearroom.pro.ui.components.SettingsDialog
import id.web.bearroom.pro.ui.components.SyncDialog
import id.web.bearroom.pro.ui.components.ToneCurveView
import id.web.bearroom.pro.ui.theme.BearColors
import kotlin.math.roundToInt

@Composable
fun EditorScreen(
    viewModel: EditorViewModel,
    onPickOutputFolder: (() -> Unit)? = null,
    onImportXmpPreset: (() -> Unit)? = null
) {
    val state by viewModel.uiState.collectAsState()
    val renderer = remember { GlPhotoRenderer() }
    var glViewRef by remember { mutableStateOf<GLSurfaceView?>(null) }

    var zoom by remember { mutableFloatStateOf(1f) }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }
    var showOriginal by remember { mutableStateOf(false) }
    var splitPos by remember { mutableFloatStateOf(0.5f) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var confirmResetAll by remember { mutableStateOf(false) }
    var cropBeforeSnapshot by remember { mutableStateOf(state.activeEdit.crop) }
    var canvasSize by remember { mutableStateOf(IntSize(1, 1)) }
    val activeBrushPoints = remember { mutableStateListOf<Offset>() }
    var cloneOffsetDx by remember { mutableFloatStateOf(0f) }
    var cloneOffsetDy by remember { mutableFloatStateOf(0f) }
    var targetDragChannel by remember { mutableIntStateOf(-1) }
    var targetDragStartSat by remember { mutableFloatStateOf(0f) }
    var targetDragStartY by remember { mutableFloatStateOf(0f) }
    var activeQuadCorner by remember { mutableIntStateOf(-1) }

    val shimmerAnim = rememberInfiniteTransition(label = "ai_shimmer")
    val shimmerProgress by shimmerAnim.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(950, easing = LinearEasing), RepeatMode.Restart),
        label = "ai_shimmer_progress"
    )

    val hist = remember(state.currentBitmap) {
        state.currentBitmap?.let { ToneCurveMath.computeHistogram(it) }
            ?: Triple(FloatArray(64), FloatArray(64), FloatArray(64))
    }

    LaunchedEffect(state.currentBitmap) {
        state.currentBitmap?.let { bmp ->
            renderer.setBitmap(bmp)
            glViewRef?.requestRender()
        }
    }

    LaunchedEffect(state.activeCubeLut) {
        renderer.setCubeLut(state.activeCubeLut)
        glViewRef?.requestRender()
    }

    LaunchedEffect(
        state.activeEdit, zoom, panX, panY, showOriginal,
        state.splitCompare, splitPos, state.lutStrength,
        state.activeMaskIndex, state.showMaskOverlay,
        state.showShadowClip, state.showHighlightClip
    ) {
        renderer.editState = state.activeEdit
        renderer.zoom = zoom
        renderer.panX = panX
        renderer.panY = panY
        renderer.showOriginal = showOriginal
        renderer.splitCompare = state.splitCompare && state.activeTab != EditorTab.HEAL && state.activeTab != EditorTab.CROP
        renderer.splitPos = splitPos
        renderer.lutStrength = state.lutStrength / 100f
        renderer.showShadowClip = state.showShadowClip
        renderer.showHighlightClip = state.showHighlightClip
        renderer.activeMaskOverlayIndex = if (state.showMaskOverlay) state.activeMaskIndex else -1
        glViewRef?.requestRender()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(BearColors.CyanGlow.copy(alpha = 0.55f), BearColors.Background, BearColors.Background)
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Bilah Atas Bersih & Minimalis (5 item inti ala Lightroom Mobile)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { viewModel.backToWorkspace() }) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Ruang Kerja", tint = BearColors.TextPrimary)
                }
                IconButton(onClick = { viewModel.undo() }) {
                    Icon(Icons.Outlined.Undo, "Urungkan", tint = BearColors.TextSecondary)
                }
                IconButton(onClick = { viewModel.redo() }) {
                    Icon(Icons.Outlined.Redo, "Ulangi", tint = BearColors.TextSecondary)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box {
                    IconButton(onClick = { showOverflowMenu = true }) {
                        Icon(Icons.Outlined.MoreVert, "Menu Lainnya", tint = BearColors.TextPrimary)
                    }
                    DropdownMenu(
                        expanded = showOverflowMenu,
                        onDismissRequest = { showOverflowMenu = false },
                        containerColor = BearColors.SurfaceElevated
                    ) {
                        DropdownMenuItem(
                            text = { Text("Salin Setelan", color = BearColors.TextPrimary) },
                            leadingIcon = { Icon(Icons.Outlined.ContentCopy, null, tint = BearColors.TextSecondary) },
                            onClick = { showOverflowMenu = false; viewModel.openCopyDialog() }
                        )
                        DropdownMenuItem(
                            text = { Text("Tempel Setelan", color = BearColors.TextPrimary) },
                            onClick = { showOverflowMenu = false; viewModel.pasteSettingsToActive() }
                        )
                        DropdownMenuItem(
                            text = { Text("Sinkronkan Semua", color = BearColors.TextPrimary) },
                            onClick = { showOverflowMenu = false; viewModel.openSyncDialog() }
                        )
                        DropdownMenuItem(
                            text = { Text(if (state.filmstripExpanded) "Sembunyikan Filmstrip" else "Tampilkan Filmstrip", color = BearColors.TextPrimary) },
                            leadingIcon = { Icon(Icons.Outlined.ViewCarousel, null, tint = if (state.filmstripExpanded) BearColors.PrimaryCyan else BearColors.TextSecondary) },
                            onClick = { showOverflowMenu = false; viewModel.toggleFilmstrip() }
                        )
                        DropdownMenuItem(
                            text = { Text("Riwayat Perubahan", color = BearColors.TextPrimary) },
                            leadingIcon = { Icon(Icons.Outlined.History, null, tint = BearColors.TextSecondary) },
                            onClick = { showOverflowMenu = false; viewModel.setShowHistoryDialog(true) }
                        )
                        DropdownMenuItem(
                            text = { Text(if (state.showHistogram) "Sembunyikan Histogram" else "Tampilkan Histogram", color = BearColors.TextPrimary) },
                            leadingIcon = { Icon(Icons.Outlined.BarChart, null, tint = if (state.showHistogram) BearColors.PrimaryCyan else BearColors.TextSecondary) },
                            onClick = { showOverflowMenu = false; viewModel.toggleHistogram() }
                        )
                        DropdownMenuItem(
                            text = { Text("Pick / Tandai Pilihan", color = Color(0xFF4ADE80)) },
                            leadingIcon = { Icon(Icons.Outlined.Flag, null, tint = Color(0xFF4ADE80)) },
                            onClick = { showOverflowMenu = false; viewModel.setPhotoFlag(state.activeIndex, PhotoFlag.PICK) }
                        )
                        DropdownMenuItem(
                            text = { Text("Beri Rating 5★", color = Color(0xFFFACC15)) },
                            leadingIcon = { Icon(Icons.Outlined.Star, null, tint = Color(0xFFFACC15)) },
                            onClick = { showOverflowMenu = false; viewModel.setPhotoRating(state.activeIndex, 5) }
                        )
                        DropdownMenuItem(
                            text = { Text("Pengaturan", color = BearColors.TextPrimary) },
                            leadingIcon = { Icon(Icons.Outlined.Settings, null, tint = BearColors.TextSecondary) },
                            onClick = { showOverflowMenu = false; viewModel.setSettingsOpen(true) }
                        )
                        DropdownMenuItem(
                            text = { Text("Reset Semua Setelan", color = BearColors.Danger) },
                            onClick = { showOverflowMenu = false; confirmResetAll = true }
                        )
                    }
                }
                Button(
                    onClick = { viewModel.openSingleExportSheet() },
                    colors = ButtonDefaults.buttonColors(containerColor = BearColors.PrimaryCyan),
                    modifier = Modifier.height(34.dp),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("Ekspor", color = BearColors.Background, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Kanvas Tengah (~62% tinggi layar)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.62f)
                .background(BearColors.Background)
                .onSizeChanged { canvasSize = it }
                .pointerInput(state.activeTab, state.healMode, state.wbPickMode, state.targetColorPickMode) {
                    if (state.activeTab == EditorTab.HEAL || state.wbPickMode || state.targetColorPickMode) return@pointerInput
                    detectTransformGestures { _, pan, gestureZoom, _ ->
                        if (state.activeTab == EditorTab.CROP) {
                            val cur = state.activeEdit.crop
                            val nextZoom = (cur.zoom * gestureZoom).coerceIn(1f, 5f)
                            val nextPanX = (cur.panX + (pan.x / size.width) * 2f).coerceIn(-1f, 1f)
                            val nextPanY = (cur.panY + (pan.y / size.height) * 2f).coerceIn(-1f, 1f)
                            zoom = nextZoom
                            panX = nextPanX
                            panY = -nextPanY
                            viewModel.updateEdit {
                                it.copy(crop = it.crop.copy(zoom = nextZoom, panX = nextPanX, panY = nextPanY))
                            }
                        } else {
                            zoom = (zoom * gestureZoom).coerceIn(1f, 10f)
                            panX += (pan.x / size.width) * 2f
                            panY -= (pan.y / size.height) * 2f
                        }
                    }
                }
                .pointerInput(state.activeTab, state.healMode, state.wbPickMode, state.targetColorPickMode) {
                    if (state.activeTab == EditorTab.HEAL || state.wbPickMode || state.targetColorPickMode) return@pointerInput
                    detectTapGestures(
                        onDoubleTap = {
                            if (zoom > 1.2f) {
                                zoom = 1f; panX = 0f; panY = 0f
                            } else {
                                zoom = 2.4f
                            }
                        },
                        onLongPress = { showOriginal = true },
                        onPress = {
                            tryAwaitRelease()
                            showOriginal = false
                        }
                    )
                }
        ) {
            AndroidView(
                factory = { ctx ->
                    GLSurfaceView(ctx).apply {
                        setEGLContextClientVersion(3)
                        preserveEGLContextOnPause = true
                        setRenderer(renderer)
                        renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
                        glViewRef = this
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            // Pratinjau Lapisan Teks Bebas di Atas Kanvas (terpisah dari Watermark Ekspor)
            if (state.activeEdit.textLayers.isNotEmpty() && !showOriginal) {
                Box(modifier = Modifier.fillMaxSize()) {
                    state.activeEdit.textLayers.forEach { layer ->
                        val ff = when (layer.fontFamily) {
                            "serif" -> FontFamily.Serif
                            "mono" -> FontFamily.Monospace
                            else -> FontFamily.SansSerif
                        }
                        val isActive = state.activeTab == EditorTab.TEXT && state.activeTextLayerId == layer.id
                        Text(
                            text = layer.text,
                            style = TextStyle(
                                color = Color(layer.colorHex).copy(alpha = (layer.opacity / 100f).coerceIn(0.05f, 1f)),
                                fontSize = (layer.fontSize * 0.48f).sp,
                                fontFamily = ff,
                                fontWeight = if (layer.bold) FontWeight.Bold else FontWeight.Normal,
                                shadow = if (layer.shadow) Shadow(color = Color.Black.copy(alpha = 0.72f), offset = Offset(1f, 2f), blurRadius = 6f) else null
                            ),
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .graphicsLayer {
                                    translationX = (layer.x * canvasSize.width) - 60f
                                    translationY = (layer.y * canvasSize.height) - 18f
                                    rotationZ = layer.rotationDeg
                                }
                                .then(
                                    if (isActive) {
                                        Modifier
                                            .border(1.dp, BearColors.PrimaryCyan.copy(alpha = 0.75f), RoundedCornerShape(4.dp))
                                            .padding(horizontal = 4.dp, vertical = 2.dp)
                                    } else Modifier
                                )
                        )
                    }
                }
            }

            // Overlay Pipet WB
            if (state.wbPickMode && state.activeTab == EditorTab.COLOR) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(state.currentBitmap) {
                            detectTapGestures { offset ->
                                val nx = (offset.x / size.width).coerceIn(0f, 1f)
                                val ny = (offset.y / size.height).coerceIn(0f, 1f)
                                viewModel.pickWhiteBalanceAt(nx, ny)
                            }
                        }
                ) {
                    Text(
                        text = "Ketuk area netral (putih/abu) untuk White Balance",
                        color = BearColors.Background,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 48.dp)
                            .clip(RoundedCornerShape(100.dp))
                            .background(BearColors.PrimaryCyan)
                            .padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }

            // Overlay Targeted Color Picker (ketuk & geser vertikal untuk saturasi kanal warna HSL)
            if (state.targetColorPickMode && state.activeTab == EditorTab.COLOR) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(state.currentBitmap) {
                            detectDragGestures(
                                onDragStart = { start ->
                                    val nx = (start.x / size.width).coerceIn(0f, 1f)
                                    val ny = (start.y / size.height).coerceIn(0f, 1f)
                                    val chIdx = viewModel.sampleTargetHslChannel(nx, ny)
                                    targetDragChannel = chIdx
                                    targetDragStartY = start.y
                                    targetDragStartSat = state.activeEdit.colorMixer.asArray()[chIdx].saturation
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    if (targetDragChannel >= 0) {
                                        val delta = (targetDragStartY - change.position.y) * 0.55f
                                        viewModel.adjustHslSaturation(targetDragChannel, targetDragStartSat + delta)
                                    }
                                },
                                onDragEnd = { targetDragChannel = -1 },
                                onDragCancel = { targetDragChannel = -1 }
                            )
                        }
                ) {
                    Text(
                        text = "Sentuh warna lalu geser atas/bawah untuk atur saturasi",
                        color = BearColors.Background,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 48.dp)
                            .clip(RoundedCornerShape(100.dp))
                            .background(BearColors.PrimaryCyan)
                            .padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }

            // Overlay Garis Geser Split Before/After
            if (state.splitCompare && state.activeTab != EditorTab.HEAL && state.activeTab != EditorTab.CROP && !state.wbPickMode && !state.targetColorPickMode) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                splitPos = (change.position.x / size.width).coerceIn(0.08f, 0.92f)
                            }
                        }
                ) {
                    val x = splitPos * size.width
                    drawLine(BearColors.PrimaryCyan, Offset(x, 0f), Offset(x, size.height), strokeWidth = 3f)
                    drawCircle(BearColors.Background, radius = 20f, center = Offset(x, size.height * 0.5f))
                    drawCircle(BearColors.PrimaryCyan, radius = 20f, center = Offset(x, size.height * 0.5f), style = Stroke(3f))
                }
            }

            // Overlay Interaktif Hapus AI Auto-Generatif (Kuas ACTION_UP, Ketuk Objek & Clone Stamp)
            if (state.activeTab == EditorTab.HEAL) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(state.healMode, state.currentBitmap, state.eraseBrushSize, state.isInpainting, state.clonePickingSource, state.cloneSourceNx, state.cloneSourceNy) {
                            if (state.isInpainting) return@pointerInput
                            if (state.healMode == HealMode.TAP_OBJECT) {
                                detectTapGestures { offset ->
                                    val nx = (offset.x / size.width).coerceIn(0f, 1f)
                                    val ny = (offset.y / size.height).coerceIn(0f, 1f)
                                    viewModel.tapToRemoveObject(nx, ny)
                                }
                            } else if (state.healMode == HealMode.CLONE_STAMP && (state.clonePickingSource || state.cloneSourceNx < 0f)) {
                                detectTapGestures { offset ->
                                    val nx = (offset.x / size.width).coerceIn(0f, 1f)
                                    val ny = (offset.y / size.height).coerceIn(0f, 1f)
                                    viewModel.setCloneSource(nx, ny)
                                }
                            } else if (state.healMode == HealMode.CLONE_STAMP) {
                                detectDragGestures(
                                    onDragStart = { start ->
                                        val dstNx = (start.x / size.width).coerceIn(0f, 1f)
                                        val dstNy = (start.y / size.height).coerceIn(0f, 1f)
                                        cloneOffsetDx = state.cloneSourceNx - dstNx
                                        cloneOffsetDy = state.cloneSourceNy - dstNy
                                        viewModel.pushCloneUndoSnapshot()
                                        viewModel.applyCloneStampStroke(state.cloneSourceNx, state.cloneSourceNy, dstNx, dstNy)
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        val dstNx = (change.position.x / size.width).coerceIn(0f, 1f)
                                        val dstNy = (change.position.y / size.height).coerceIn(0f, 1f)
                                        val srcNx = (dstNx + cloneOffsetDx).coerceIn(0f, 1f)
                                        val srcNy = (dstNy + cloneOffsetDy).coerceIn(0f, 1f)
                                        viewModel.applyCloneStampStroke(srcNx, srcNy, dstNx, dstNy)
                                    }
                                )
                            } else {
                                detectDragGestures(
                                    onDragStart = { start ->
                                        activeBrushPoints.clear()
                                        activeBrushPoints.add(start)
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        activeBrushPoints.add(change.position)
                                    },
                                    onDragEnd = {
                                        val bmp = state.currentBitmap
                                        if (bmp != null && activeBrushPoints.isNotEmpty() && canvasSize.width > 0 && canvasSize.height > 0) {
                                            val mask = Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888)
                                            val mc = AndroidCanvas(mask)
                                            val sx = bmp.width.toFloat() / canvasSize.width
                                            val sy = bmp.height.toFloat() / canvasSize.height
                                            val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                                                color = AndroidColor.WHITE
                                                style = AndroidPaint.Style.STROKE
                                                strokeWidth = state.eraseBrushSize * sx * 1.4f
                                                strokeCap = AndroidPaint.Cap.ROUND
                                                strokeJoin = AndroidPaint.Join.ROUND
                                            }
                                            if (activeBrushPoints.size == 1) {
                                                val p = activeBrushPoints.first()
                                                mc.drawCircle(p.x * sx, p.y * sy, paint.strokeWidth / 2f, AndroidPaint(paint).apply { style = AndroidPaint.Style.FILL })
                                            } else {
                                                val path = android.graphics.Path()
                                                activeBrushPoints.forEachIndexed { idx, pt ->
                                                    if (idx == 0) path.moveTo(pt.x * sx, pt.y * sy)
                                                    else path.lineTo(pt.x * sx, pt.y * sy)
                                                }
                                                mc.drawPath(path, paint)
                                            }
                                            activeBrushPoints.clear()
                                            // Langsung otomatis jalankan inferensi AI (lama_fp32.onnx) saat jari diangkat
                                            viewModel.autoEraseWithMask(mask)
                                        } else {
                                            activeBrushPoints.clear()
                                        }
                                    },
                                    onDragCancel = { activeBrushPoints.clear() }
                                )
                            }
                        }
                ) {
                    if (state.healMode == HealMode.CLONE_STAMP && state.cloneSourceNx >= 0f && state.cloneSourceNy >= 0f) {
                        val sx = state.cloneSourceNx * size.width
                        val sy = state.cloneSourceNy * size.height
                        drawCircle(BearColors.PrimaryCyan, radius = 14f, center = Offset(sx, sy), style = Stroke(2.2f))
                        drawLine(BearColors.PrimaryCyan, Offset(sx - 20f, sy), Offset(sx + 20f, sy), strokeWidth = 1.6f)
                        drawLine(BearColors.PrimaryCyan, Offset(sx, sy - 20f), Offset(sx, sy + 20f), strokeWidth = 1.6f)
                    }
                    if (activeBrushPoints.isNotEmpty()) {
                        val path = Path()
                        activeBrushPoints.forEachIndexed { idx, pt ->
                            if (idx == 0) path.moveTo(pt.x, pt.y)
                            else path.lineTo(pt.x, pt.y)
                        }
                        drawPath(
                            path = path,
                            color = BearColors.PrimaryCyan.copy(alpha = 0.55f),
                            style = Stroke(width = state.eraseBrushSize, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }
                    // Animasi kilau/loading singkat di atas area coretan atau objek terpilih
                    val bounds = state.activeEraseBounds
                    if (state.isInpainting && bounds != null) {
                        val bx = bounds.left * size.width
                        val by = bounds.top * size.height
                        val bw = ((bounds.right - bounds.left) * size.width).coerceAtLeast(36f)
                        val bh = ((bounds.bottom - bounds.top) * size.height).coerceAtLeast(36f)
                        val sweepX = bx + (bw + 60f) * shimmerProgress - 30f
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    BearColors.PrimaryCyan.copy(alpha = 0.14f),
                                    Color.White.copy(alpha = 0.52f),
                                    BearColors.PrimaryCyan.copy(alpha = 0.22f)
                                ),
                                start = Offset(sweepX - 40f, by),
                                end = Offset(sweepX + 40f, by + bh)
                            ),
                            topLeft = Offset(bx, by),
                            size = Size(bw, bh)
                        )
                        drawRect(
                            color = BearColors.PrimaryCyan.copy(alpha = 0.85f),
                            topLeft = Offset(bx, by),
                            size = Size(bw, bh),
                            style = Stroke(width = 2f)
                        )
                    }
                }
            }

            // Overlay Interaktif Bingkai Potong / Transform Perspektif 4 Sudut
            if (state.activeTab == EditorTab.CROP) {
                val crop = state.activeEdit.crop
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(crop.useQuadTransform, crop.left, crop.top, crop.right, crop.bottom) {
                            if (crop.useQuadTransform) {
                                detectDragGestures(
                                    onDragStart = { start ->
                                        val px = start.x / size.width
                                        val py = start.y / size.height
                                        val q = state.activeEdit.crop.quad
                                        val pts = listOf(
                                            Offset(q.tlX, q.tlY),
                                            Offset(q.trX, q.trY),
                                            Offset(q.brX, q.brY),
                                            Offset(q.blX, q.blY)
                                        )
                                        var best = -1
                                        var bestDist = 0.12f
                                        pts.forEachIndexed { idx, p ->
                                            val d = kotlin.math.hypot((p.x - px).toDouble(), (p.y - py).toDouble()).toFloat()
                                            if (d < bestDist) { bestDist = d; best = idx }
                                        }
                                        activeQuadCorner = best
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        if (activeQuadCorner < 0) return@detectDragGestures
                                        val nx = (change.position.x / size.width).coerceIn(0f, 1f)
                                        val ny = (change.position.y / size.height).coerceIn(0f, 1f)
                                        viewModel.updateEdit { e ->
                                            val q = e.crop.quad
                                            val nextQ = when (activeQuadCorner) {
                                                0 -> q.copy(tlX = nx, tlY = ny)
                                                1 -> q.copy(trX = nx, trY = ny)
                                                2 -> q.copy(brX = nx, brY = ny)
                                                else -> q.copy(blX = nx, blY = ny)
                                            }
                                            e.copy(crop = e.crop.copy(quad = nextQ))
                                        }
                                    },
                                    onDragEnd = { activeQuadCorner = -1 },
                                    onDragCancel = { activeQuadCorner = -1 }
                                )
                            } else {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    val dx = dragAmount.x / size.width
                                    val dy = dragAmount.y / size.height
                                    val cur = state.activeEdit.crop
                                    val px = change.position.x / size.width
                                    val py = change.position.y / size.height
                                    val edge = 0.08f
                                    val nearLeft = kotlin.math.abs(px - cur.left) < edge
                                    val nearRight = kotlin.math.abs(px - cur.right) < edge
                                    val nearTop = kotlin.math.abs(py - cur.top) < edge
                                    val nearBot = kotlin.math.abs(py - cur.bottom) < edge
                                    viewModel.updateEdit {
                                        val c = it.crop
                                        var l = c.left; var t = c.top; var r = c.right; var b = c.bottom
                                        if (nearLeft) l = (l + dx).coerceIn(0f, r - 0.18f)
                                        if (nearRight) r = (r + dx).coerceIn(l + 0.18f, 1f)
                                        if (nearTop) t = (t + dy).coerceIn(0f, b - 0.18f)
                                        if (nearBot) b = (b + dy).coerceIn(t + 0.18f, 1f)
                                        if (!nearLeft && !nearRight && !nearTop && !nearBot) {
                                            val w = r - l; val h = b - t
                                            l = (l + dx).coerceIn(0f, 1f - w)
                                            t = (t + dy).coerceIn(0f, 1f - h)
                                            r = l + w; b = t + h
                                        }
                                        it.copy(crop = c.copy(left = l, top = t, right = r, bottom = b))
                                    }
                                }
                            }
                        }
                ) {
                    if (crop.useQuadTransform) {
                        val q = crop.quad
                        val p0 = Offset(q.tlX * size.width, q.tlY * size.height)
                        val p1 = Offset(q.trX * size.width, q.trY * size.height)
                        val p2 = Offset(q.brX * size.width, q.brY * size.height)
                        val p3 = Offset(q.blX * size.width, q.blY * size.height)
                        val quadPath = Path().apply {
                            moveTo(p0.x, p0.y)
                            lineTo(p1.x, p1.y)
                            lineTo(p2.x, p2.y)
                            lineTo(p3.x, p3.y)
                            close()
                        }
                        drawPath(quadPath, BearColors.PrimaryCyan, style = Stroke(2.4f))
                        listOf(p0, p1, p2, p3).forEach { pt ->
                            drawCircle(BearColors.Background, radius = 14f, center = pt)
                            drawCircle(BearColors.PrimaryCyan, radius = 14f, center = pt, style = Stroke(3f))
                        }
                    } else {
                        val l = crop.left * size.width
                        val t = crop.top * size.height
                        val r = crop.right * size.width
                        val b = crop.bottom * size.height
                        val cw = r - l
                        val ch = b - t
                        val scrim = Color.Black.copy(alpha = 0.56f)
                        drawRect(scrim, Offset.Zero, Size(size.width, t))
                        drawRect(scrim, Offset(0f, b), Size(size.width, size.height - b))
                        drawRect(scrim, Offset(0f, t), Size(l, ch))
                        drawRect(scrim, Offset(r, t), Size(size.width - r, ch))
                        drawRect(BearColors.PrimaryCyan, Offset(l, t), Size(cw, ch), style = Stroke(2f))
                        for (i in 1..2) {
                            val gx = l + cw * (i / 3f)
                            val gy = t + ch * (i / 3f)
                            drawLine(Color.White.copy(alpha = 0.35f), Offset(gx, t), Offset(gx, b), 1f)
                            drawLine(Color.White.copy(alpha = 0.35f), Offset(l, gy), Offset(r, gy), 1f)
                        }
                    }
                }
            }

            // Nama File + Tombol Info Foto Ringkas (i) di Pojok Kiri Atas
            state.activePhoto?.let { active ->
                Column(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(100.dp))
                                .background(BearColors.Background.copy(alpha = 0.80f))
                                .border(1.dp, BearColors.Border.copy(alpha = 0.7f), RoundedCornerShape(100.dp))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = active.displayName,
                                color = BearColors.TextPrimary,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(RoundedCornerShape(100.dp))
                                .background(if (state.showInfoOverlay) BearColors.CyanGlow else BearColors.Background.copy(alpha = 0.80f))
                                .border(1.dp, if (state.showInfoOverlay) BearColors.PrimaryCyan else BearColors.Border.copy(alpha = 0.7f), RoundedCornerShape(100.dp))
                                .clickable { viewModel.toggleInfoOverlay() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Outlined.Info,
                                "Info Foto",
                                tint = if (state.showInfoOverlay) BearColors.PrimaryCyan else BearColors.TextSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    if (state.showInfoOverlay) {
                        val info = state.activePhotoExifInfo
                        Column(
                            modifier = Modifier
                                .width(210.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(BearColors.Background.copy(alpha = 0.92f))
                                .border(1.dp, BearColors.Border, RoundedCornerShape(10.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(info?.camera ?: "Membaca EXIF...", color = BearColors.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            if (info != null) {
                                Text("Shutter: ${info.shutter} · ${info.aperture}", color = BearColors.TextSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                Text("${info.iso} · ${info.focal}", color = BearColors.TextSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                Text("Lensa: ${info.lens}", color = BearColors.TextSecondary, fontSize = 10.sp, maxLines = 1)
                                Text("Dimensi: ${info.resolution}", color = BearColors.PrimaryCyan, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                Text("Ukuran: ${info.fileSize} · ${info.date}", color = BearColors.TextSecondary, fontSize = 9.5.sp, maxLines = 1)
                            }
                        }
                    }
                }
            }

            // Histogram RGB Lengkap di Pojok Kanan Atas + Segitiga Clipping
            if (state.showHistogram) {
                HistogramView(
                    rBins = hist.first,
                    gBins = hist.second,
                    bBins = hist.third,
                    showShadowClip = state.showShadowClip,
                    showHighlightClip = state.showHighlightClip,
                    onToggleShadowClip = { viewModel.toggleShadowClip() },
                    onToggleHighlightClip = { viewModel.toggleHighlightClip() },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                )
            }

            // Tombol mengambang cepat Urungkan & Regenerasi setelah penghapusan otomatis selesai
            if (state.activeTab == EditorTab.HEAL && (state.canUndoErase || state.canRegenerateErase) && !state.isInpainting) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(100.dp))
                        .background(BearColors.Background.copy(alpha = 0.88f))
                        .border(1.dp, BearColors.Border, RoundedCornerShape(100.dp))
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (state.canUndoErase) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(100.dp))
                                .clickable { viewModel.undoLastErase() }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Outlined.Undo, "Urungkan", tint = BearColors.TextPrimary, modifier = Modifier.size(14.dp))
                            Text("Urungkan", color = BearColors.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                    if (state.canRegenerateErase) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(100.dp))
                                .background(BearColors.CyanGlow)
                                .clickable { viewModel.regenerateLastErase() }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Outlined.Refresh, "Regenerasi", tint = BearColors.PrimaryCyan, modifier = Modifier.size(14.dp))
                            Text("Regenerasi", color = BearColors.PrimaryCyan, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // Tombol Bandingkan & Split mengambang ringan di pojok kiri bawah kanvas
            if (state.activeTab != EditorTab.HEAL && state.activeTab != EditorTab.CROP) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(100.dp))
                        .background(BearColors.Background.copy(alpha = 0.80f))
                        .border(1.dp, BearColors.Border, RoundedCornerShape(100.dp))
                        .padding(horizontal = 4.dp, vertical = 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { showOriginal = !showOriginal },
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Visibility,
                            "Bandingkan",
                            tint = if (showOriginal) BearColors.PrimaryCyan else BearColors.TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    IconButton(
                        onClick = { viewModel.toggleSplitCompare() },
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            Icons.Outlined.VerticalSplit,
                            "Split Before/After",
                            tint = if (state.splitCompare) BearColors.PrimaryCyan else BearColors.TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // Navigasi Prev / Next mengambang agar mudah berpindah foto meski Filmstrip tersembunyi
            if (state.photos.size > 1 && state.activeTab != EditorTab.HEAL && state.activeTab != EditorTab.CROP) {
                IconButton(
                    onClick = { viewModel.prevPhoto() },
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 6.dp)
                        .size(34.dp)
                        .clip(RoundedCornerShape(100.dp))
                        .background(BearColors.Background.copy(alpha = 0.65f))
                ) {
                    Icon(Icons.Outlined.ChevronLeft, "Foto Sebelumnya", tint = BearColors.TextPrimary, modifier = Modifier.size(20.dp))
                }
                IconButton(
                    onClick = { viewModel.nextPhoto() },
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 6.dp)
                        .size(34.dp)
                        .clip(RoundedCornerShape(100.dp))
                        .background(BearColors.Background.copy(alpha = 0.65f))
                ) {
                    Icon(Icons.Outlined.ChevronRight, "Foto Berikutnya", tint = BearColors.TextPrimary, modifier = Modifier.size(20.dp))
                }
            }

            // Indikator Zoom Interaktif di Pojok Kanan Bawah (ketuk untuk siklus Fit 100% -> 200% -> 300%)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(BearColors.Background.copy(alpha = 0.80f))
                    .clickable {
                        val nextZoom = when {
                            zoom < 1.5f -> 2f
                            zoom < 2.5f -> 3f
                            else -> 1f
                        }
                        zoom = nextZoom
                        if (nextZoom == 1f) { panX = 0f; panY = 0f }
                    }
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = if (showOriginal) "Sebelum" else "${(zoom * 100).toInt()}%",
                    color = BearColors.PrimaryCyan,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }

            state.exportProgress?.let { prog ->
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(BearColors.SurfaceElevated.copy(alpha = 0.96f))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (state.isExportPaused) "Dijeda ${prog.currentIndex}/${prog.total} · ${prog.fileName}" else "Mengekspor ${prog.currentIndex}/${prog.total} · ${prog.fileName}",
                            color = BearColors.TextPrimary,
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f),
                            maxLines = 1
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            TextButton(onClick = { viewModel.togglePauseExport() }) {
                                Text(if (state.isExportPaused) "Lanjut" else "Jeda", color = BearColors.PrimaryCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            TextButton(onClick = { viewModel.cancelExport() }) {
                                Text("Batal", color = BearColors.Danger, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    LinearProgressIndicator(
                        progress = { prog.percent / 100f },
                        modifier = Modifier.fillMaxWidth(),
                        color = BearColors.PrimaryCyan
                    )
                }
            }
        }

        // Panel Bawah (~32% tinggi layar)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.32f)
                .background(BearColors.Surface)
                .border(1.dp, BearColors.Border)
        ) {
            AnimatedVisibility(visible = state.filmstripExpanded && state.photos.size > 1) {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(state.photos) { idx, item ->
                        AsyncImage(
                            model = item.uri,
                            contentDescription = item.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .border(
                                    width = if (idx == state.activeIndex) 2.dp else 1.dp,
                                    color = if (idx == state.activeIndex) BearColors.PrimaryCyan else BearColors.Border,
                                    shape = RoundedCornerShape(6.dp)
                                )
                                .clickable { viewModel.selectPhotoInFilmstrip(idx) }
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                EditorTab.entries.forEach { tab ->
                    val selected = state.activeTab == tab
                    val icon = when (tab) {
                        EditorTab.LIGHT -> Icons.Outlined.WbSunny
                        EditorTab.COLOR -> Icons.Outlined.Palette
                        EditorTab.EFFECTS -> Icons.Outlined.Tune
                        EditorTab.DETAIL -> Icons.Outlined.Details
                        EditorTab.MASKING -> Icons.Outlined.Gradient
                        EditorTab.LENS_BLUR -> Icons.Outlined.BlurOn
                        EditorTab.HEAL -> Icons.Outlined.AutoFixHigh
                        EditorTab.TEXT -> Icons.Outlined.TextFields
                        EditorTab.CROP -> Icons.Outlined.Crop
                        EditorTab.PRESETS -> Icons.Outlined.Style
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) BearColors.CyanGlow else Color.Transparent)
                            .clickable {
                                if (tab == EditorTab.CROP && state.activeTab != EditorTab.CROP) {
                                    cropBeforeSnapshot = state.activeEdit.crop
                                }
                                viewModel.setTab(tab)
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(icon, tab.label, modifier = Modifier.size(16.dp), tint = if (selected) BearColors.PrimaryCyan else BearColors.TextSecondary)
                        Spacer(Modifier.width(4.dp))
                        Text(tab.label, color = if (selected) BearColors.PrimaryCyan else BearColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        if (viewModel.isTabModified(tab, state.activeEdit)) {
                            Spacer(Modifier.width(4.dp))
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(RoundedCornerShape(100.dp))
                                    .background(BearColors.PrimaryCyan)
                            )
                        }
                    }
                }
            }

            // Bar Judul Tab + Reset Tab Aktif
            if (state.activeTab != EditorTab.CROP && state.activeTab != EditorTab.HEAL) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = state.activeTab.label,
                        color = BearColors.TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                    if (viewModel.isTabModified(state.activeTab, state.activeEdit)) {
                        Text(
                            text = "Reset Tab",
                            color = BearColors.PrimaryCyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable { viewModel.resetActiveTab() }
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val edit = state.activeEdit
                when (state.activeTab) {
                    EditorTab.LIGHT -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = state.lightSubTab == 0,
                                    onClick = { viewModel.setLightSubTab(0) },
                                    label = { Text("Dasar", fontSize = 11.sp) }
                                )
                                FilterChip(
                                    selected = state.lightSubTab == 1,
                                    onClick = { viewModel.setLightSubTab(1) },
                                    label = { Text("Kurva", fontSize = 11.sp) }
                                )
                            }
                            FilterChip(
                                selected = false,
                                onClick = { viewModel.autoEnhance() },
                                leadingIcon = { Icon(Icons.Outlined.AutoFixHigh, null, tint = BearColors.PrimaryCyan, modifier = Modifier.size(14.dp)) },
                                label = { Text("Otomatis", color = BearColors.PrimaryCyan, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
                            )
                        }
                        if (state.lightSubTab == 0) {
                            PrecisionSlider("Pencahayaan", edit.exposure, -5f..5f, { v -> viewModel.updateEdit { it.copy(exposure = v) } }, unit = " EV", decimals = 2)
                            PrecisionSlider("Kontras", edit.contrast, -100f..100f, { v -> viewModel.updateEdit { it.copy(contrast = v) } })
                            PrecisionSlider("Sorotan", edit.highlights, -100f..100f, { v -> viewModel.updateEdit { it.copy(highlights = v) } })
                            PrecisionSlider("Bayangan", edit.shadows, -100f..100f, { v -> viewModel.updateEdit { it.copy(shadows = v) } })
                            PrecisionSlider("Putih", edit.whites, -100f..100f, { v -> viewModel.updateEdit { it.copy(whites = v) } })
                            PrecisionSlider("Hitam", edit.blacks, -100f..100f, { v -> viewModel.updateEdit { it.copy(blacks = v) } })
                        } else {
                            ToneCurveView(
                                toneCurve = edit.toneCurve,
                                onChange = { tc -> viewModel.updateEdit(true) { it.copy(toneCurve = tc) } }
                            )
                        }
                    }
                    EditorTab.COLOR -> {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = state.targetColorPickMode,
                                onClick = { viewModel.toggleTargetColorPickMode() },
                                leadingIcon = { Icon(Icons.Outlined.Colorize, null, tint = if (state.targetColorPickMode) BearColors.PrimaryCyan else BearColors.TextSecondary, modifier = Modifier.size(14.dp)) },
                                label = { Text("Pilih Warna", fontSize = 11.sp) }
                            )
                            FilterChip(
                                selected = state.wbPickMode,
                                onClick = { viewModel.toggleWbPickMode() },
                                leadingIcon = { Icon(Icons.Outlined.Colorize, null, tint = if (state.wbPickMode) BearColors.PrimaryCyan else BearColors.TextSecondary, modifier = Modifier.size(14.dp)) },
                                label = { Text("Pipet WB", fontSize = 11.sp) }
                            )
                        }
                        PrecisionSlider("Suhu (Temp)", edit.temp, -100f..100f, { v -> viewModel.updateEdit { it.copy(temp = v) } })
                        PrecisionSlider("Corak (Tint)", edit.tint, -100f..100f, { v -> viewModel.updateEdit { it.copy(tint = v) } })
                        PrecisionSlider("Getaran", edit.vibrance, -100f..100f, { v -> viewModel.updateEdit { it.copy(vibrance = v) } })
                        PrecisionSlider("Saturasi", edit.saturation, -100f..100f, { v -> viewModel.updateEdit { it.copy(saturation = v) } })
                        // 8-channel HSL Mixer cepat (terintegrasi dengan Pilih Warna)
                        val hslLabels = listOf("Mer", "Org", "Kun", "Hij", "Aqu", "Bir", "Ung", "Mag")
                        val hslColors = listOf(Color(0xFFEF4444), Color(0xFFF97316), Color(0xFFEAB308), Color(0xFF22C55E), Color(0xFF06B6D4), Color(0xFF3B82F6), Color(0xFFA855F7), Color(0xFFEC4899))
                        val selIdx = state.selectedHslIndex.coerceIn(0, 7)
                        val selCh = edit.colorMixer.asArray()[selIdx]
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            hslLabels.forEachIndexed { idx, lbl ->
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(RoundedCornerShape(100.dp))
                                        .background(hslColors[idx].copy(alpha = if (selIdx == idx) 0.95f else 0.45f))
                                        .border(if (selIdx == idx) 2.dp else 0.dp, BearColors.TextPrimary, RoundedCornerShape(100.dp))
                                        .clickable { viewModel.setSelectedHslIndex(idx) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(lbl.first().toString(), color = Color.Black, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        PrecisionSlider("HSL ${hslLabels[selIdx]} Hue", selCh.hue, -100f..100f, { v -> viewModel.updateEdit { it.copy(colorMixer = it.colorMixer.updated(selIdx, selCh.copy(hue = v))) } })
                        PrecisionSlider("HSL ${hslLabels[selIdx]} Sat", selCh.saturation, -100f..100f, { v -> viewModel.updateEdit { it.copy(colorMixer = it.colorMixer.updated(selIdx, selCh.copy(saturation = v))) } })
                        PrecisionSlider("HSL ${hslLabels[selIdx]} Lum", selCh.luminance, -100f..100f, { v -> viewModel.updateEdit { it.copy(colorMixer = it.colorMixer.updated(selIdx, selCh.copy(luminance = v))) } })
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            ColorWheelView("Bayangan", edit.colorGrading.shadows, { w -> viewModel.updateEdit { it.copy(colorGrading = it.colorGrading.copy(shadows = w)) } })
                            ColorWheelView("Midtone", edit.colorGrading.midtones, { w -> viewModel.updateEdit { it.copy(colorGrading = it.colorGrading.copy(midtones = w)) } })
                            ColorWheelView("Sorotan", edit.colorGrading.highlights, { w -> viewModel.updateEdit { it.copy(colorGrading = it.colorGrading.copy(highlights = w)) } })
                        }
                        Text("Kalibrasi Warna (RGB Primaries)", color = BearColors.PrimaryCyan, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
                        val cal = edit.colorCalibration
                        PrecisionSlider("Bayangan Tint", cal.shadowTint, -100f..100f, { v -> viewModel.updateEdit { it.copy(colorCalibration = it.colorCalibration.copy(shadowTint = v)) } })
                        PrecisionSlider("Merah Hue", cal.redHue, -100f..100f, { v -> viewModel.updateEdit { it.copy(colorCalibration = it.colorCalibration.copy(redHue = v)) } })
                        PrecisionSlider("Merah Sat", cal.redSat, -100f..100f, { v -> viewModel.updateEdit { it.copy(colorCalibration = it.colorCalibration.copy(redSat = v)) } })
                        PrecisionSlider("Hijau Hue", cal.greenHue, -100f..100f, { v -> viewModel.updateEdit { it.copy(colorCalibration = it.colorCalibration.copy(greenHue = v)) } })
                        PrecisionSlider("Hijau Sat", cal.greenSat, -100f..100f, { v -> viewModel.updateEdit { it.copy(colorCalibration = it.colorCalibration.copy(greenSat = v)) } })
                        PrecisionSlider("Biru Hue", cal.blueHue, -100f..100f, { v -> viewModel.updateEdit { it.copy(colorCalibration = it.colorCalibration.copy(blueHue = v)) } })
                        PrecisionSlider("Biru Sat", cal.blueSat, -100f..100f, { v -> viewModel.updateEdit { it.copy(colorCalibration = it.colorCalibration.copy(blueSat = v)) } })
                    }
                    EditorTab.EFFECTS -> {
                        PrecisionSlider("Tekstur", edit.texture, -100f..100f, { v -> viewModel.updateEdit { it.copy(texture = v) } })
                        PrecisionSlider("Kejernihan", edit.clarity, -100f..100f, { v -> viewModel.updateEdit { it.copy(clarity = v) } })
                        PrecisionSlider("Hilangkan Kabut", edit.dehaze, -100f..100f, { v -> viewModel.updateEdit { it.copy(dehaze = v) } })
                        PrecisionSlider("Vinyet", edit.vignetteAmount, -100f..100f, { v -> viewModel.updateEdit { it.copy(vignetteAmount = v) } })
                        PrecisionSlider("Butiran Film", edit.grainAmount, 0f..100f, { v -> viewModel.updateEdit { it.copy(grainAmount = v) } })
                        PrecisionSlider("Distorsi Lensa", edit.lensDistortion, -100f..100f, { v -> viewModel.updateEdit { it.copy(lensDistortion = v) } })
                    }
                    EditorTab.DETAIL -> {
                        PrecisionSlider("Penajaman", edit.sharpenAmount, 0f..150f, { v -> viewModel.updateEdit { it.copy(sharpenAmount = v) } })
                        PrecisionSlider("Radius", edit.sharpenRadius, 0.5f..3f, { v -> viewModel.updateEdit { it.copy(sharpenRadius = v) } }, defaultValue = 1f, decimals = 1)
                        PrecisionSlider("Masking Tepi", edit.sharpenMasking, 0f..100f, { v -> viewModel.updateEdit { it.copy(sharpenMasking = v) } })
                        PrecisionSlider("Reduksi Noise", edit.noiseLuminance, 0f..100f, { v -> viewModel.updateEdit { it.copy(noiseLuminance = v) } })
                        PrecisionSlider("Noise Warna", edit.noiseColor, 0f..100f, { v -> viewModel.updateEdit { it.copy(noiseColor = v) } })
                    }
                    EditorTab.MASKING -> {
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(
                                onClick = { viewModel.openObjectDetection(MaskOperation.ADD) },
                                colors = ButtonDefaults.buttonColors(containerColor = BearColors.PrimaryCyan),
                                modifier = Modifier.height(34.dp)
                            ) { Text("Deteksi Detail Objek", color = BearColors.Background, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                            FilterChip(selected = false, onClick = { viewModel.addMask(MaskType.RADIAL) }, label = { Text("+ Radial", fontSize = 11.sp) })
                            FilterChip(selected = false, onClick = { viewModel.addMask(MaskType.LINEAR) }, label = { Text("+ Linear", fontSize = 11.sp) })
                            FilterChip(selected = false, onClick = { viewModel.addMask(MaskType.LUMA_RANGE) }, label = { Text("Luma Range", fontSize = 11.sp) })
                            FilterChip(selected = false, onClick = { viewModel.addMask(MaskType.COLOR_RANGE) }, label = { Text("Color Range", fontSize = 11.sp) })
                            FilterChip(selected = false, onClick = { viewModel.openObjectDetection(MaskOperation.SUBTRACT) }, label = { Text("Kecualikan (-)", fontSize = 11.sp) })
                        }
                        Text("${edit.masks.size} layer mask aktif · ${state.segmentBackend}", color = BearColors.TextSecondary, fontSize = 11.sp)
                    }
                    EditorTab.LENS_BLUR -> {
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            LensBlurMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = edit.lensBlur.mode == mode,
                                    onClick = { viewModel.updateEdit(true) { it.copy(lensBlur = it.lensBlur.copy(mode = mode)) } },
                                    label = {
                                        Text(
                                            when (mode) {
                                                LensBlurMode.OFF -> "Mati"
                                                LensBlurMode.RADIAL -> "Radial"
                                                LensBlurMode.TILT_SHIFT -> "Tilt-Shift"
                                                LensBlurMode.AUTO_SUBJECT -> "Deteksi Subjek"
                                            },
                                            fontSize = 11.sp
                                        )
                                    }
                                )
                            }
                        }
                        PrecisionSlider("Kekuatan Blur", edit.lensBlur.amount, 0f..100f, { v -> viewModel.updateEdit { it.copy(lensBlur = it.lensBlur.copy(amount = v)) } })
                        PrecisionSlider("Sorotan Bokeh", edit.lensBlur.bokehBoost, 0f..100f, { v -> viewModel.updateEdit { it.copy(lensBlur = it.lensBlur.copy(bokehBoost = v)) } }, defaultValue = 35f)
                    }
                    EditorTab.HEAL -> {
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            HealMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = state.healMode == mode,
                                    onClick = { viewModel.setHealMode(mode) },
                                    label = { Text(mode.label, fontSize = 11.sp) }
                                )
                            }
                        }
                        when (state.healMode) {
                            HealMode.BRUSH -> {
                                PrecisionSlider(
                                    "Ukuran Kuas",
                                    state.eraseBrushSize,
                                    12f..96f,
                                    { viewModel.setEraseBrushSize(it) },
                                    defaultValue = 36f,
                                    unit = " px"
                                )
                                Text(
                                    "Coret objek lalu angkat jari — penghapusan AI (${state.inpaintBackend}) berjalan otomatis.",
                                    color = BearColors.TextSecondary,
                                    fontSize = 11.sp
                                )
                            }
                            HealMode.TAP_OBJECT -> {
                                Text(
                                    "Ketuk langsung objek pengganggu di layar (${state.segmentBackend}) untuk langsung menghapus otomatis.",
                                    color = BearColors.TextSecondary,
                                    fontSize = 11.sp
                                )
                            }
                            HealMode.CLONE_STAMP -> {
                                PrecisionSlider(
                                    "Ukuran Kuas Clone",
                                    state.eraseBrushSize,
                                    12f..96f,
                                    { viewModel.setEraseBrushSize(it) },
                                    defaultValue = 36f,
                                    unit = " px"
                                )
                                Text(
                                    if (state.clonePickingSource || state.cloneSourceNx < 0f)
                                        "Ketuk titik sumber di foto untuk disalin."
                                    else
                                        "Sumber siap (crosshair cyan). Sapu area tujuan untuk menempel piksel.",
                                    color = BearColors.TextSecondary,
                                    fontSize = 11.sp
                                )
                                FilterChip(
                                    selected = state.clonePickingSource,
                                    onClick = { viewModel.enableCloneSourcePick() },
                                    label = { Text("Ganti Titik Sumber Clone", fontSize = 11.sp) }
                                )
                            }
                        }
                        if (state.healMode != HealMode.CLONE_STAMP) {
                            Button(
                                onClick = { viewModel.detectDistractionsForAiErase() },
                                colors = ButtonDefaults.buttonColors(containerColor = BearColors.CyanGlow)
                            ) {
                                Text("Deteksi & Hapus Pengganggu", color = BearColors.PrimaryCyan, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                            }
                        }
                    }
                    EditorTab.TEXT -> {
                        val layers = edit.textLayers
                        val activeLayer = layers.firstOrNull { it.id == state.activeTextLayerId } ?: layers.firstOrNull()
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Lapisan Teks Bebas (terpisah dari Watermark)", color = BearColors.TextSecondary, fontSize = 11.sp)
                            Button(
                                onClick = { viewModel.addTextLayer() },
                                colors = ButtonDefaults.buttonColors(containerColor = BearColors.PrimaryCyan),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Text("+ Tambah Teks", color = BearColors.Background, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (layers.isNotEmpty()) {
                            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                layers.forEachIndexed { idx, lyr ->
                                    FilterChip(
                                        selected = activeLayer?.id == lyr.id,
                                        onClick = { viewModel.selectTextLayer(lyr.id) },
                                        label = { Text(lyr.text.take(16).ifBlank { "Teks #${idx + 1}" }, fontSize = 11.sp) }
                                    )
                                }
                            }
                        }
                        if (activeLayer != null) {
                            OutlinedTextField(
                                value = activeLayer.text,
                                onValueChange = { txt -> viewModel.updateTextLayer(activeLayer.id) { it.copy(text = txt) } },
                                label = { Text("Isi Teks", fontSize = 11.sp) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                listOf("sans" to "Sans", "serif" to "Serif", "mono" to "Mono").forEach { (key, lbl) ->
                                    FilterChip(
                                        selected = activeLayer.fontFamily == key,
                                        onClick = { viewModel.updateTextLayer(activeLayer.id) { it.copy(fontFamily = key) } },
                                        label = { Text(lbl, fontSize = 10.sp) }
                                    )
                                }
                                FilterChip(
                                    selected = activeLayer.bold,
                                    onClick = { viewModel.updateTextLayer(activeLayer.id) { it.copy(bold = !it.bold) } },
                                    label = { Text("Tebal", fontSize = 10.sp) }
                                )
                                FilterChip(
                                    selected = activeLayer.shadow,
                                    onClick = { viewModel.updateTextLayer(activeLayer.id) { it.copy(shadow = !it.shadow) } },
                                    label = { Text("Bayangan", fontSize = 10.sp) }
                                )
                            }
                            PrecisionSlider("Ukuran", activeLayer.fontSize, 14f..140f, { v -> viewModel.updateTextLayer(activeLayer.id) { it.copy(fontSize = v) } }, defaultValue = 42f, unit = " px")
                            PrecisionSlider("Posisi X", activeLayer.x * 100f, 5f..95f, { v -> viewModel.updateTextLayer(activeLayer.id) { it.copy(x = v / 100f) } }, defaultValue = 50f, unit = "%")
                            PrecisionSlider("Posisi Y", activeLayer.y * 100f, 5f..95f, { v -> viewModel.updateTextLayer(activeLayer.id) { it.copy(y = v / 100f) } }, defaultValue = 82f, unit = "%")
                            PrecisionSlider("Opasitas", activeLayer.opacity, 10f..100f, { v -> viewModel.updateTextLayer(activeLayer.id) { it.copy(opacity = v) } }, defaultValue = 95f, unit = "%")
                            PrecisionSlider("Rotasi", activeLayer.rotationDeg, -90f..90f, { v -> viewModel.updateTextLayer(activeLayer.id) { it.copy(rotationDeg = v) } }, unit = "°")
                            TextButton(onClick = { viewModel.removeTextLayer(activeLayer.id) }) {
                                Icon(Icons.Outlined.Delete, null, tint = BearColors.Danger, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Hapus Lapisan Teks Ini", color = BearColors.Danger, fontSize = 11.sp)
                            }
                        }
                    }
                    EditorTab.CROP -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Geser bingkai potong atau cubit foto untuk zoom", color = BearColors.TextSecondary, fontSize = 11.sp)
                            TextButton(onClick = {
                                viewModel.resetCrop()
                                zoom = 1f; panX = 0f; panY = 0f
                            }) {
                                Text("Reset", color = BearColors.PrimaryCyan, fontSize = 11.sp)
                            }
                        }
                        PrecisionSlider(
                            "Zoom Potong",
                            edit.crop.zoom,
                            1f..5f,
                            { v ->
                                zoom = v
                                viewModel.updateEdit { it.copy(crop = it.crop.copy(zoom = v)) }
                            },
                            defaultValue = 1f,
                            unit = "×",
                            decimals = 2
                        )
                        PrecisionSlider(
                            "Geser Horizontal",
                            edit.crop.panX * 100f,
                            -100f..100f,
                            { v ->
                                panX = v / 100f
                                viewModel.updateEdit { it.copy(crop = it.crop.copy(panX = v / 100f)) }
                            },
                            unit = "%"
                        )
                        PrecisionSlider(
                            "Geser Vertikal",
                            edit.crop.panY * 100f,
                            -100f..100f,
                            { v ->
                                panY = -(v / 100f)
                                viewModel.updateEdit { it.copy(crop = it.crop.copy(panY = v / 100f)) }
                            },
                            unit = "%"
                        )
                        PrecisionSlider("Putar", edit.crop.rotationDeg, -45f..45f, { v -> viewModel.updateEdit { it.copy(crop = it.crop.copy(rotationDeg = v)) } }, unit = "°", decimals = 1)
                        PrecisionSlider("Perspektif Vertikal", edit.crop.perspectiveVertical, -100f..100f, { v -> viewModel.updateEdit { it.copy(crop = it.crop.copy(perspectiveVertical = v)) } })
                        PrecisionSlider("Perspektif Horizontal", edit.crop.perspectiveHorizontal, -100f..100f, { v -> viewModel.updateEdit { it.copy(crop = it.crop.copy(perspectiveHorizontal = v)) } })
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Transform Perspektif 4 Sudut", color = BearColors.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                Text("Seret 4 titik sudut cyan untuk meluruskan bidang miring", color = BearColors.TextSecondary, fontSize = 9.5.sp)
                            }
                            Switch(
                                checked = edit.crop.useQuadTransform,
                                onCheckedChange = { enabled ->
                                    viewModel.updateEdit(true) {
                                        it.copy(crop = it.crop.copy(useQuadTransform = enabled, quad = if (enabled) it.crop.quad else CornerQuad()))
                                    }
                                }
                            )
                        }
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            AspectRatioOption.entries.forEach { opt ->
                                FilterChip(
                                    selected = edit.crop.aspectRatio == opt,
                                    onClick = { viewModel.updateEdit(true) { it.copy(crop = it.crop.copy(aspectRatio = opt)) } },
                                    label = { Text(opt.label, fontSize = 11.sp) }
                                )
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { viewModel.autoStraighten() },
                                colors = ButtonDefaults.buttonColors(containerColor = BearColors.CyanGlow),
                                modifier = Modifier.weight(1f).height(36.dp)
                            ) {
                                Text("Luruskan Otomatis", color = BearColors.PrimaryCyan, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                            TextButton(
                                onClick = {
                                    viewModel.updateEdit { it.copy(crop = cropBeforeSnapshot) }
                                    viewModel.setTab(EditorTab.LIGHT)
                                },
                                modifier = Modifier.height(36.dp)
                            ) {
                                Text("Batal", color = BearColors.TextSecondary, fontSize = 11.sp)
                            }
                            Button(
                                onClick = {
                                    cropBeforeSnapshot = edit.crop
                                    viewModel.setTab(EditorTab.LIGHT)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = BearColors.PrimaryCyan),
                                modifier = Modifier.height(36.dp)
                            ) {
                                Text("Terapkan", color = BearColors.Background, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    EditorTab.PRESETS -> {
                        if (onImportXmpPreset != null) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                FilterChip(
                                    selected = false,
                                    onClick = onImportXmpPreset,
                                    leadingIcon = { Icon(Icons.Outlined.UploadFile, null, tint = BearColors.PrimaryCyan, modifier = Modifier.size(14.dp)) },
                                    label = { Text("Impor .xmp", color = BearColors.PrimaryCyan, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
                                )
                            }
                        }
                        if (state.selectedPresetId != null) {
                            PrecisionSlider(
                                "Intensitas Preset",
                                state.presetIntensity,
                                0f..100f,
                                { viewModel.setPresetIntensity(it) },
                                defaultValue = 100f,
                                unit = "%"
                            )
                        }
                        if (state.activeLutName != null) {
                            PrecisionSlider(
                                "Kekuatan LUT (${state.activeLutName})",
                                state.lutStrength,
                                0f..100f,
                                { viewModel.setLutStrength(it) },
                                defaultValue = 85f,
                                unit = "%"
                            )
                        }
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            state.presets.forEach { preset ->
                                val isFav = preset.id in state.favoritePresetIds
                                val isSel = preset.id == state.selectedPresetId
                                FilterChip(
                                    selected = isSel,
                                    onClick = { viewModel.applyPresetWithIntensity(preset) },
                                    label = { Text(preset.name, fontSize = 11.sp) },
                                    trailingIcon = {
                                        Icon(
                                            Icons.Outlined.Star,
                                            contentDescription = "Favorit",
                                            tint = if (isFav) BearColors.PrimaryCyan else BearColors.TextSecondary,
                                            modifier = Modifier
                                                .size(14.dp)
                                                .clickable { viewModel.toggleFavoritePreset(preset.id) }
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (state.showObjectPicker) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissObjectPicker() },
            containerColor = BearColors.SurfaceElevated,
            title = {
                Text(
                    if (state.pendingMaskOp == MaskOperation.SUBTRACT) "Kecualikan Objek (-)" else "Deteksi Detail Objek (+)",
                    color = BearColors.TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DetectedObjectType.entries.forEach { type ->
                        Button(
                            onClick = { viewModel.applyDetectedObject(type) },
                            colors = ButtonDefaults.buttonColors(containerColor = BearColors.Surface),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(type.label, color = BearColors.TextPrimary)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { viewModel.dismissObjectPicker() }) {
                    Text("Batal", color = BearColors.TextSecondary)
                }
            }
        )
    }

    if (state.showSyncDialog) {
        SyncDialog(
            isCopyMode = state.isCopyMode,
            selection = state.syncSelection,
            onSelectionChange = viewModel::updateSyncSelection,
            onConfirm = viewModel::confirmCopyOrSync,
            onDismiss = viewModel::dismissSyncDialog
        )
    }

    if (state.showExportSheet) {
        val isPick = state.exportTargetMode == id.web.bearroom.pro.data.ExportTargetMode.PICKED
        ExportSheet(
            isBatchMode = state.exportBatchMode,
            batchLabel = if (isPick) "Ekspor Pick" else "Ekspor Terpilih",
            photoCount = if (state.exportBatchMode) (if (isPick) state.pickedCount else state.selectedCount) else 1,
            settings = state.exportSettings,
            onSettingsChange = viewModel::updateExportSettings,
            onPickOutputFolder = onPickOutputFolder,
            onExport = viewModel::startExport,
            onDismiss = viewModel::dismissExportSheet
        )
    }

    if (confirmResetAll) {
        AlertDialog(
            onDismissRequest = { confirmResetAll = false },
            containerColor = BearColors.SurfaceElevated,
            title = { Text("Reset Semua Setelan?", color = BearColors.TextPrimary, fontWeight = FontWeight.SemiBold) },
            text = { Text("Seluruh koreksi cahaya, warna, efek, masking, dan potong pada foto ini akan dikembalikan ke awal.", color = BearColors.TextSecondary, fontSize = 13.sp) },
            confirmButton = {
                TextButton(onClick = { confirmResetAll = false; viewModel.resetAllEdits() }) {
                    Text("Reset", color = BearColors.Danger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmResetAll = false }) {
                    Text("Batal", color = BearColors.TextSecondary)
                }
            }
        )
    }

    if (state.showHistoryDialog) {
        val entries = state.activePhoto?.historyEntries.orEmpty()
        AlertDialog(
            onDismissRequest = { viewModel.setShowHistoryDialog(false) },
            containerColor = BearColors.SurfaceElevated,
            title = { Text("Riwayat Perubahan", color = BearColors.TextPrimary, fontWeight = FontWeight.SemiBold) },
            text = {
                if (entries.isEmpty()) {
                    Text("Belum ada riwayat perubahan pada foto ini.", color = BearColors.TextSecondary, fontSize = 13.sp)
                } else {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        entries.asReversed().forEachIndexed { revIdx, entry ->
                            val origIdx = entries.lastIndex - revIdx
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(BearColors.Surface)
                                    .border(1.dp, BearColors.Border, RoundedCornerShape(8.dp))
                                    .clickable { viewModel.jumpToHistory(origIdx) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(entry.label, color = BearColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                Text("#${origIdx + 1}", color = BearColors.PrimaryCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.setShowHistoryDialog(false) }) {
                    Text("Tutup", color = BearColors.PrimaryCyan)
                }
            }
        )
    }

    if (state.settingsOpen) {
        SettingsDialog(
            colorSpace = state.exportSettings.colorSpace,
            hapticSnap = state.hapticSnap,
            keepScreenOn = state.keepScreenOn,
            inpaintBackend = state.inpaintBackend,
            segmentBackend = state.segmentBackend,
            activeLutName = state.activeLutName,
            onColorSpaceChange = { cs -> viewModel.updateExportSettings(state.exportSettings.copy(colorSpace = cs)) },
            onHapticSnapChange = viewModel::setHapticSnap,
            onKeepScreenOnChange = viewModel::setKeepScreenOn,
            onBackupDraft = viewModel::backupToDocuments,
            onRestoreDraft = viewModel::restoreFromDocuments,
            onClearCache = viewModel::clearCache,
            onDismiss = { viewModel.setSettingsOpen(false) }
        )
    }
}


