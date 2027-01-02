package id.web.bearroom.pro.ui

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint as AndroidPaint
import android.opengl.GLSurfaceView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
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
import androidx.compose.material.icons.outlined.Brightness6
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Colorize
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Details
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.Gradient
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Landscape
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Redo
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RotateLeft
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Undo
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.VerticalSplit
import androidx.compose.material.icons.outlined.ViewCarousel
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import id.web.bearroom.pro.data.AiEngineMode
import id.web.bearroom.pro.data.AspectRatioOption
import id.web.bearroom.pro.data.ColorCalibrationState
import id.web.bearroom.pro.data.CornerQuad
import id.web.bearroom.pro.data.DetectedObjectType
import id.web.bearroom.pro.data.LensBlurMode
import id.web.bearroom.pro.data.MaskOperation
import id.web.bearroom.pro.data.MaskPoint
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
    onImportXmpPreset: (() -> Unit)? = null,
    onPickWatermarkLogo: (() -> Unit)? = null
) {
    val state by viewModel.uiState.collectAsState()
    val renderer = remember { GlPhotoRenderer() }
    var glViewRef by remember { mutableStateOf<GLSurfaceView?>(null) }
    androidx.compose.runtime.DisposableEffect(renderer) {
        onDispose {
            glViewRef?.queueEvent { renderer.release() }
        }
    }

    var zoom by remember { mutableFloatStateOf(1f) }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }
    var showOriginal by remember { mutableStateOf(false) }
    var splitPos by remember { mutableFloatStateOf(0.5f) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var confirmResetAll by remember { mutableStateOf(false) }
    var cropBeforeSnapshot by remember { mutableStateOf(state.activeEdit.crop) }
    var cropBeforeEditState by remember { mutableStateOf<id.web.bearroom.pro.data.EditState?>(null) }
    var curveBeforeSnapshot by remember { mutableStateOf<id.web.bearroom.pro.data.EditState?>(null) }
    var sliderHistorySnapshot by remember { mutableStateOf<id.web.bearroom.pro.data.EditState?>(null) }
    var curvePickLuma by remember { mutableFloatStateOf(-1f) }
    var curvePickStartY by remember { mutableFloatStateOf(0f) }
    var curvePickBaseOut by remember { mutableFloatStateOf(0f) }
    var curvePickBefore by remember { mutableStateOf<id.web.bearroom.pro.data.EditState?>(null) }
    val startHistory: () -> Unit = {
        if (sliderHistorySnapshot == null) sliderHistorySnapshot = state.activeEdit
    }
    val commitHistory: (String) -> Unit = { lbl ->
        sliderHistorySnapshot?.let { viewModel.commitHistorySnapshot(it, lbl) }
        sliderHistorySnapshot = null
    }
    var cropLastTapMs by remember { mutableStateOf(0L) }
    var cropLastTapPos by remember { mutableStateOf(Offset.Unspecified) }
    var lastBlurMode by remember { mutableStateOf(LensBlurMode.AUTO_SUBJECT) }
    var toolsHidden by remember { mutableStateOf(false) }
    var canvasSize by remember { mutableStateOf(IntSize(1, 1)) }
    val activeBrushPoints = remember { mutableStateListOf<Offset>() }
    val activeMaskBrushPoints = remember { mutableStateListOf<Offset>() }
    var maskDragTarget by remember { mutableIntStateOf(-1) }
    var cloneOffsetDx by remember { mutableFloatStateOf(0f) }
    var cloneOffsetDy by remember { mutableFloatStateOf(0f) }
    var targetDragChannel by remember { mutableIntStateOf(-1) }
    var targetDragStartSat by remember { mutableFloatStateOf(0f) }
    var targetDragStartY by remember { mutableFloatStateOf(0f) }
    var activeQuadCorner by remember { mutableIntStateOf(-1) }
    var cropDragMode by remember { mutableIntStateOf(-1) }

    val shimmerAnim = rememberInfiniteTransition(label = "ai_shimmer")
    val shimmerProgress by shimmerAnim.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(950, easing = LinearEasing), RepeatMode.Restart),
        label = "ai_shimmer_progress"
    )

    val histSamples = remember(state.currentBitmap) {
        state.currentBitmap?.let { ToneCurveMath.extractHistogramSamples(it) } ?: IntArray(0)
    }
    val hist = remember(histSamples, state.activeEdit) {
        ToneCurveMath.computeLiveHistogram(histSamples, state.activeEdit)
    }

    val photoRect = remember(state.currentBitmap, state.activeEdit.crop, state.activeTab, canvasSize, zoom, panX, panY) {
        val bmp = state.currentBitmap
        val vw = canvasSize.width.toFloat().coerceAtLeast(1f)
        val vh = canvasSize.height.toFloat().coerceAtLeast(1f)
        if (bmp == null) {
            PhotoDisplayRect(0f, 0f, vw, vh)
        } else {
            val c = state.activeEdit.crop
            val oddTurns = ((c.quarterTurns % 2) + 2) % 2 == 1
            val baseW = (if (oddTurns) bmp.height else bmp.width).toFloat().coerceAtLeast(1f)
            val baseH = (if (oddTurns) bmp.width else bmp.height).toFloat().coerceAtLeast(1f)
            val applyCrop = state.activeTab != EditorTab.CROP && (c.left > 0.001f || c.top > 0.001f || c.right < 0.999f || c.bottom < 0.999f)
            val effW = if (applyCrop) (baseW * (c.right - c.left).coerceAtLeast(0.05f)) else baseW
            val effH = if (applyCrop) (baseH * (c.bottom - c.top).coerceAtLeast(0.05f)) else baseH
            val imgAspect = effW / effH
            val viewAspect = vw / vh
            val fitX = kotlin.math.min(1f, imgAspect / viewAspect)
            val fitY = kotlin.math.min(1f, viewAspect / imgAspect)
            val dispW = (vw * fitX * zoom).coerceAtLeast(1f)
            val dispH = (vh * fitY * zoom).coerceAtLeast(1f)
            val left = vw * 0.5f * (1f + panX) - dispW * 0.5f
            val top = vh * 0.5f * (1f - panY) - dispH * 0.5f
            PhotoDisplayRect(left, top, dispW, dispH)
        }
    }
    val curPhotoRect by rememberUpdatedState(photoRect)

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

    LaunchedEffect(state.maskAtlasBitmap) {
        renderer.setMaskAtlasBitmap(state.maskAtlasBitmap)
        glViewRef?.requestRender()
    }

    LaunchedEffect(state.subjectMaskBitmap) {
        renderer.setSubjectMaskBitmap(state.subjectMaskBitmap)
        glViewRef?.requestRender()
    }

    LaunchedEffect(
        state.activeEdit, state.activeTab, zoom, panX, panY, showOriginal,
        state.splitCompare, splitPos, state.lutStrength,
        state.activeMaskIndex, state.showMaskOverlay,
        state.showShadowClip, state.showHighlightClip
    ) {
        renderer.editState = state.activeEdit
        renderer.applyCropPreview = state.activeTab != EditorTab.CROP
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

    val isExpandedDrawer = (state.activeTab == EditorTab.LIGHT && state.lightSubTab == 1) ||
        (state.activeTab == EditorTab.COLOR && state.colorSubTab == 2)

    BackHandler(
        enabled = !state.showExportSheet &&
            !state.showSyncDialog &&
            !state.showObjectPicker &&
            !state.showHistoryDialog &&
            !state.settingsOpen &&
            !confirmResetAll
    ) {
        when {
            showOverflowMenu -> showOverflowMenu = false
            state.wbPickMode || state.targetColorPickMode || state.curvePickMode || state.tapSelectActive -> {
                viewModel.cancelPickModes()
            }
            state.activeTab == EditorTab.CROP -> {
                viewModel.updateEdit { it.copy(crop = cropBeforeSnapshot) }
                zoom = 1f; panX = 0f; panY = 0f
                viewModel.backToWorkspace()
            }
            else -> viewModel.backToWorkspace()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BearColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Bilah Atas ala Lightroom Mobile (Kiri: Kembali + Info EXIF, Kanan: Undo, Redo, Ekspor, Menu; nama file tampil di kiri atas foto)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { viewModel.backToWorkspace() }) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Ruang Kerja", tint = BearColors.TextPrimary)
                }
                if (state.activePhoto != null) {
                    IconButton(onClick = { viewModel.toggleInfoOverlay() }, modifier = Modifier.size(36.dp)) {
                        Icon(
                            Icons.Outlined.Info,
                            "Info EXIF",
                            tint = if (state.showInfoOverlay) BearColors.PrimaryCyan else BearColors.TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                if (state.photos.size > 1) {
                    IconButton(onClick = { viewModel.toggleFilmstrip() }, modifier = Modifier.size(36.dp)) {
                        Icon(
                            Icons.Outlined.ViewCarousel,
                            "Filmstrip",
                            tint = if (state.filmstripExpanded) BearColors.PrimaryCyan else BearColors.TextSecondary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
                IconButton(onClick = { toolsHidden = !toolsHidden }, modifier = Modifier.size(36.dp)) {
                    Icon(
                        if (toolsHidden) Icons.Outlined.FullscreenExit else Icons.Outlined.Fullscreen,
                        if (toolsHidden) "Tampilkan Alat" else "Sembunyikan Alat",
                        tint = if (toolsHidden) BearColors.PrimaryCyan else BearColors.TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = { confirmResetAll = true }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Outlined.RestartAlt, "Reset ke Awal", tint = BearColors.TextSecondary, modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = { viewModel.undo() }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Outlined.Undo, "Urungkan", tint = BearColors.TextSecondary, modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = { viewModel.redo() }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Outlined.Redo, "Ulangi", tint = BearColors.TextSecondary, modifier = Modifier.size(20.dp))
                }
                Button(
                    onClick = { viewModel.openSingleExportSheet() },
                    colors = ButtonDefaults.buttonColors(containerColor = BearColors.PrimaryCyan),
                    modifier = Modifier.height(30.dp),
                    shape = RoundedCornerShape(6.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                ) {
                    Text("Ekspor", color = BearColors.Background, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                }
                Box {
                    IconButton(onClick = { showOverflowMenu = true }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Outlined.MoreVert, "Menu Lainnya", tint = BearColors.TextPrimary, modifier = Modifier.size(20.dp))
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
            }
        }

        // Kanvas Tengah (~60% tinggi layar, menyesuaikan saat Kurva/Grading dibuka, atau 100% penuh saat alat disembunyikan)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(if (toolsHidden) 1f else if (isExpandedDrawer) 0.45f else 0.60f)
                .background(BearColors.Background)
                .onSizeChanged { canvasSize = it }
                .pointerInput(state.activeTab, state.healMode, state.wbPickMode, state.targetColorPickMode, state.curvePickMode, state.tapSelectActive) {
                    if (state.activeTab == EditorTab.CROP || state.activeTab == EditorTab.HEAL || state.wbPickMode || state.targetColorPickMode || state.curvePickMode || state.tapSelectActive) return@pointerInput
                    detectTransformGestures { _, pan, gestureZoom, _ ->
                        zoom = (zoom * gestureZoom).coerceIn(1f, 10f)
                        panX += (pan.x / size.width) * 2f
                        panY -= (pan.y / size.height) * 2f
                    }
                }
                .pointerInput(state.activeTab, state.healMode, state.wbPickMode, state.targetColorPickMode, state.curvePickMode) {
                    if (state.activeTab == EditorTab.CROP || state.activeTab == EditorTab.HEAL || state.wbPickMode || state.targetColorPickMode || state.curvePickMode) return@pointerInput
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
            if (state.activeEdit.textLayers.isNotEmpty() && !showOriginal) Isolate {
                Box(modifier = Modifier.fillMaxSize()) {
                    state.activeEdit.textLayers.forEach { layer ->
                        val ff = when (layer.fontFamily) {
                            "serif" -> FontFamily.Serif
                            "mono" -> FontFamily.Monospace
                            else -> FontFamily.SansSerif
                        }
                        val isActive = state.activeTab == EditorTab.TEXT && state.activeTextLayerId == layer.id
                        var textBoxSize by remember(layer.id) { mutableStateOf(IntSize.Zero) }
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
                                .onSizeChanged { textBoxSize = it }
                                .graphicsLayer {
                                    translationX = photoRect.toScreenX(layer.x) - textBoxSize.width * 0.5f
                                    translationY = photoRect.toScreenY(layer.y) - textBoxSize.height * 0.5f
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
            if (state.wbPickMode && state.activeTab == EditorTab.COLOR) Isolate {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(state.currentBitmap) {
                            detectTapGestures { offset ->
                                val r = curPhotoRect
                                viewModel.pickWhiteBalanceAt(r.toNormX(offset.x), r.toNormY(offset.y))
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
                            .padding(top = 14.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(BearColors.PrimaryCyan)
                            .padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }

            // Overlay Targeted Color Picker (ketuk & geser vertikal untuk saturasi kanal warna HSL)
            if (state.targetColorPickMode && state.activeTab == EditorTab.COLOR) Isolate {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(state.currentBitmap) {
                            detectDragGestures(
                                onDragStart = { start ->
                                    val r = curPhotoRect
                                    val chIdx = viewModel.sampleTargetHslChannel(r.toNormX(start.x), r.toNormY(start.y))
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
                            .padding(top = 14.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(BearColors.PrimaryCyan)
                            .padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }

            // Overlay Targeted Curve Picker (sentuh area foto & geser atas/bawah untuk tarik kurva nada)
            if (state.curvePickMode && state.activeTab == EditorTab.LIGHT && state.lightSubTab == 1) Isolate {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(state.currentBitmap) {
                            detectDragGestures(
                                onDragStart = { start ->
                                    val r = curPhotoRect
                                    val nx = r.toNormX(start.x)
                                    val ny = r.toNormY(start.y)
                                    val luma = viewModel.sampleToneCurveLumaAt(nx, ny)
                                    val lut = ToneCurveMath.sampleChannelLut(state.activeEdit.toneCurve.master)
                                    val baseOut = lut[(luma * 255f).roundToInt().coerceIn(0, 255)]
                                    curvePickLuma = luma
                                    curvePickStartY = start.y
                                    curvePickBaseOut = baseOut
                                    curvePickBefore = state.activeEdit
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    if (curvePickLuma >= 0f) {
                                        val deltaY = (curvePickStartY - change.position.y) / size.height.coerceAtLeast(1).toFloat() * 0.9f
                                        viewModel.adjustToneCurveAtLuma(curvePickLuma, curvePickBaseOut, deltaY)
                                    }
                                },
                                onDragEnd = {
                                    curvePickBefore?.let { viewModel.commitHistorySnapshot(it, "Tarik Kurva dari Foto") }
                                    curvePickBefore = null
                                    curvePickLuma = -1f
                                },
                                onDragCancel = {
                                    curvePickBefore = null
                                    curvePickLuma = -1f
                                }
                            )
                        }
                ) {
                    Text(
                        text = "Sentuh foto & geser atas/bawah untuk ubah kurva · Ketuk Tarik Foto lagi untuk selesai",
                        color = BearColors.Background,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 14.dp, start = 16.dp, end = 16.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(BearColors.PrimaryCyan)
                            .padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }

            // Overlay Garis Geser Split Before/After (terkunci akurat ke area foto)
            if (state.splitCompare && state.activeTab != EditorTab.HEAL && state.activeTab != EditorTab.CROP && !state.wbPickMode && !state.targetColorPickMode && !state.curvePickMode) Isolate {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                splitPos = curPhotoRect.toNormX(change.position.x).coerceIn(0.05f, 0.95f)
                            }
                        }
                ) {
                    val x = photoRect.toScreenX(splitPos)
                    drawLine(BearColors.PrimaryCyan, Offset(x, photoRect.top.coerceAtLeast(0f)), Offset(x, (photoRect.top + photoRect.height).coerceAtMost(size.height)), strokeWidth = 3f)
                    drawCircle(BearColors.Background, radius = 18f, center = Offset(x, size.height * 0.5f))
                    drawCircle(BearColors.PrimaryCyan, radius = 18f, center = Offset(x, size.height * 0.5f), style = Stroke(3f))
                }
            }

            // Overlay Interaktif Hapus AI Auto-Generatif (Pinch 2-jari Zoom + Kuas ACTION_UP, Ketuk Objek & Clone Stamp)
            if (state.activeTab == EditorTab.HEAL) Isolate {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(state.healMode, state.currentBitmap, state.eraseBrushSize, state.isInpainting, state.clonePickingSource, state.cloneSourceNx, state.cloneSourceNy) {
                            if (state.isInpainting) return@pointerInput
                            val slopPx = viewConfiguration.touchSlop
                            awaitEachGesture {
                                val firstDown = awaitFirstDown(requireUnconsumed = false)
                                firstDown.consume()
                                val downPos = firstDown.position
                                val r0 = curPhotoRect
                                val isCloneSrcPick = state.healMode == HealMode.CLONE_STAMP && (state.clonePickingSource || state.cloneSourceNx < 0f)
                                val isCloneDraw = state.healMode == HealMode.CLONE_STAMP && !isCloneSrcPick
                                val isBrushDraw = state.healMode == HealMode.BRUSH
                                val isTapObj = state.healMode == HealMode.TAP_OBJECT

                                var pinchActive = false
                                var dragStarted = false

                                while (true) {
                                    val event = awaitPointerEvent()
                                    val pressedChanges = event.changes.filter { it.pressed }
                                    if (pressedChanges.isEmpty()) {
                                        event.changes.forEach { it.consume() }
                                        break
                                    }

                                    if (pressedChanges.size >= 2) {
                                        // 2 jari: zoom & pan foto di mode Hapus AI tanpa memicu coretan kuas
                                        pinchActive = true
                                        activeBrushPoints.clear()
                                        val gestureZoom = event.calculateZoom()
                                        val gesturePan = event.calculatePan()
                                        zoom = (zoom * gestureZoom).coerceIn(1f, 8f)
                                        if (zoom <= 1.02f) {
                                            panX = 0f; panY = 0f
                                        } else {
                                            val vw = size.width.toFloat().coerceAtLeast(1f)
                                            val vh = size.height.toFloat().coerceAtLeast(1f)
                                            panX = (panX + (gesturePan.x / vw) * 2f).coerceIn(-2.5f, 2.5f)
                                            panY = (panY - (gesturePan.y / vh) * 2f).coerceIn(-2.5f, 2.5f)
                                        }
                                        event.changes.forEach { it.consume() }
                                        continue
                                    }

                                    if (pinchActive) {
                                        pressedChanges.forEach { it.consume() }
                                        continue
                                    }

                                    val ch = pressedChanges.first()
                                    ch.consume()
                                    val dist = kotlin.math.hypot((ch.position.x - downPos.x).toDouble(), (ch.position.y - downPos.y).toDouble()).toFloat()
                                    if (!dragStarted && dist > slopPx) {
                                        dragStarted = true
                                        if (isBrushDraw) {
                                            activeBrushPoints.clear()
                                            activeBrushPoints.add(downPos)
                                            activeBrushPoints.add(ch.position)
                                        } else if (isCloneDraw) {
                                            val dstNx = r0.toNormX(downPos.x)
                                            val dstNy = r0.toNormY(downPos.y)
                                            cloneOffsetDx = state.cloneSourceNx - dstNx
                                            cloneOffsetDy = state.cloneSourceNy - dstNy
                                            viewModel.pushCloneUndoSnapshot()
                                            viewModel.applyCloneStampStroke(state.cloneSourceNx, state.cloneSourceNy, dstNx, dstNy)
                                        }
                                    } else if (dragStarted) {
                                        if (isBrushDraw) {
                                            activeBrushPoints.add(ch.position)
                                        } else if (isCloneDraw) {
                                            val r = curPhotoRect
                                            val dstNx = r.toNormX(ch.position.x)
                                            val dstNy = r.toNormY(ch.position.y)
                                            val srcNx = (dstNx + cloneOffsetDx).coerceIn(0f, 1f)
                                            val srcNy = (dstNy + cloneOffsetDy).coerceIn(0f, 1f)
                                            viewModel.applyCloneStampStroke(srcNx, srcNy, dstNx, dstNy)
                                        }
                                    }
                                }

                                if (!pinchActive) {
                                    if (isTapObj && !dragStarted) {
                                        viewModel.tapToRemoveObject(r0.toNormX(downPos.x), r0.toNormY(downPos.y))
                                    } else if (isCloneSrcPick && !dragStarted) {
                                        viewModel.setCloneSource(r0.toNormX(downPos.x), r0.toNormY(downPos.y))
                                    } else if (isBrushDraw && (dragStarted || activeBrushPoints.isEmpty())) {
                                        if (activeBrushPoints.isEmpty()) activeBrushPoints.add(downPos)
                                        val bmp = state.currentBitmap
                                        val r = curPhotoRect
                                        if (bmp != null && activeBrushPoints.isNotEmpty() && r.width > 1f && r.height > 1f) {
                                            val mask = Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888)
                                            val mc = AndroidCanvas(mask)
                                            val scaleBmp = bmp.width.toFloat() / r.width
                                            val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                                                color = AndroidColor.WHITE
                                                style = AndroidPaint.Style.STROKE
                                                strokeWidth = state.eraseBrushSize * scaleBmp * 1.4f
                                                strokeCap = AndroidPaint.Cap.ROUND
                                                strokeJoin = AndroidPaint.Join.ROUND
                                            }
                                            if (activeBrushPoints.size == 1) {
                                                val p = activeBrushPoints.first()
                                                mc.drawCircle(r.toNormX(p.x) * bmp.width, r.toNormY(p.y) * bmp.height, paint.strokeWidth / 2f, AndroidPaint(paint).apply { style = AndroidPaint.Style.FILL })
                                            } else {
                                                val path = android.graphics.Path()
                                                activeBrushPoints.forEachIndexed { idx, pt ->
                                                    val bx = r.toNormX(pt.x) * bmp.width
                                                    val by = r.toNormY(pt.y) * bmp.height
                                                    if (idx == 0) path.moveTo(bx, by)
                                                    else path.lineTo(bx, by)
                                                }
                                                mc.drawPath(path, paint)
                                            }
                                            activeBrushPoints.clear()
                                            viewModel.autoEraseWithMask(mask)
                                        } else {
                                            activeBrushPoints.clear()
                                        }
                                    }
                                }
                            }
                        }
                ) {
                    if (state.healMode == HealMode.CLONE_STAMP && state.cloneSourceNx >= 0f && state.cloneSourceNy >= 0f) {
                        val sx = photoRect.toScreenX(state.cloneSourceNx)
                        val sy = photoRect.toScreenY(state.cloneSourceNy)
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
                    val bounds = state.activeEraseBounds
                    if (state.isInpainting && bounds != null) {
                        val bx = photoRect.toScreenX(bounds.left)
                        val by = photoRect.toScreenY(bounds.top)
                        val bw = ((bounds.right - bounds.left) * photoRect.width).coerceAtLeast(36f)
                        val bh = ((bounds.bottom - bounds.top) * photoRect.height).coerceAtLeast(36f)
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

            // Overlay Interaktif Bingkai Potong / Transform Perspektif 4 Sudut + Pinch-to-Zoom & Pan Halus
            if (state.activeTab == EditorTab.CROP) Isolate {
                val crop = state.activeEdit.crop
                val curCrop by rememberUpdatedState(crop)
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(crop.useQuadTransform, crop.aspectRatio) {
                            val hitPx = 28.dp.toPx()
                            val slopPx = viewConfiguration.touchSlop
                            val doubleTapDistPx = 40.dp.toPx()

                            fun clampCropPan(nextZoom: Float, nextPanX: Float, nextPanY: Float): Pair<Float, Float> {
                                if (nextZoom <= 1.01f) return 0f to 0f
                                val rect = curPhotoRect
                                val vw = size.width.toFloat().coerceAtLeast(1f)
                                val vh = size.height.toFloat().coerceAtLeast(1f)
                                val baseFitX = (rect.width / zoom.coerceAtLeast(0.01f)) / vw
                                val baseFitY = (rect.height / zoom.coerceAtLeast(0.01f)) / vh
                                val maxPx = (baseFitX * nextZoom - 0.35f).coerceAtLeast(0f)
                                val maxPy = (baseFitY * nextZoom - 0.35f).coerceAtLeast(0f)
                                return nextPanX.coerceIn(-maxPx, maxPx) to nextPanY.coerceIn(-maxPy, maxPy)
                            }

                            awaitEachGesture {
                                val firstDown = awaitFirstDown(requireUnconsumed = false)
                                val downPos = firstDown.position
                                val downTime = System.currentTimeMillis()
                                val rect0 = curPhotoRect
                                val c0 = curCrop

                                // Hit-test sudut/tepi dalam piksel layar agar presisi di level zoom berapa pun
                                var initialQuadCorner = -1
                                var initialCropMask = 0
                                if (c0.useQuadTransform) {
                                    val q = c0.quad
                                    val pts = listOf(
                                        Offset(rect0.toScreenX(q.tlX), rect0.toScreenY(q.tlY)),
                                        Offset(rect0.toScreenX(q.trX), rect0.toScreenY(q.trY)),
                                        Offset(rect0.toScreenX(q.brX), rect0.toScreenY(q.brY)),
                                        Offset(rect0.toScreenX(q.blX), rect0.toScreenY(q.blY))
                                    )
                                    var bestDist = hitPx * 1.15f
                                    pts.forEachIndexed { idx, p ->
                                        val d = kotlin.math.hypot((p.x - downPos.x).toDouble(), (p.y - downPos.y).toDouble()).toFloat()
                                        if (d < bestDist) { bestDist = d; initialQuadCorner = idx }
                                    }
                                    activeQuadCorner = initialQuadCorner
                                } else {
                                    val l = rect0.toScreenX(c0.left)
                                    val t = rect0.toScreenY(c0.top)
                                    val r = rect0.toScreenX(c0.right)
                                    val b = rect0.toScreenY(c0.bottom)
                                    val inVertSpan = downPos.y in (t - hitPx)..(b + hitPx)
                                    val inHorizSpan = downPos.x in (l - hitPx)..(r + hitPx)
                                    var mask = 0
                                    if (inVertSpan && kotlin.math.abs(downPos.x - l) <= hitPx) mask = mask or 1
                                    if (inHorizSpan && kotlin.math.abs(downPos.y - t) <= hitPx) mask = mask or 2
                                    if (inVertSpan && kotlin.math.abs(downPos.x - r) <= hitPx) mask = mask or 4
                                    if (inHorizSpan && kotlin.math.abs(downPos.y - b) <= hitPx) mask = mask or 8
                                    // Hindari konflik kiri+kanan atau atas+bawah saat kotak sangat kecil
                                    if ((mask and 5) == 5) {
                                        mask = if (kotlin.math.abs(downPos.x - l) <= kotlin.math.abs(downPos.x - r)) mask and 4.inv() else mask and 1.inv()
                                    }
                                    if ((mask and 10) == 10) {
                                        mask = if (kotlin.math.abs(downPos.y - t) <= kotlin.math.abs(downPos.y - b)) mask and 8.inv() else mask and 2.inv()
                                    }
                                    if (mask == 0) mask = 16 // Bagian dalam: pan jika zoomed, atau geser kotak saat 1×
                                    initialCropMask = mask
                                    cropDragMode = mask
                                }

                                var pinchActive = false
                                var moved = false
                                var lastPos = downPos

                                while (true) {
                                    val event = awaitPointerEvent()
                                    val pressedChanges = event.changes.filter { it.pressed }
                                    if (pressedChanges.isEmpty()) break

                                    if (pressedChanges.size >= 2) {
                                        // 2 jari: pinch-to-zoom & pan foto secara mulus, batalkan drag tepi
                                        pinchActive = true
                                        moved = true
                                        cropDragMode = -1
                                        activeQuadCorner = -1
                                        val gestureZoom = event.calculateZoom()
                                        val gesturePan = event.calculatePan()
                                        val nextZoom = (zoom * gestureZoom).coerceIn(1f, 6f)
                                        val vw = size.width.toFloat().coerceAtLeast(1f)
                                        val vh = size.height.toFloat().coerceAtLeast(1f)
                                        val (clampedX, clampedY) = clampCropPan(
                                            nextZoom,
                                            panX + (gesturePan.x / vw) * 2f,
                                            panY - (gesturePan.y / vh) * 2f
                                        )
                                        zoom = nextZoom
                                        panX = clampedX
                                        panY = clampedY
                                        event.changes.forEach { it.consume() }
                                        continue
                                    }

                                    if (pinchActive) {
                                        // Tunggu jari tersisa dilepas agar tidak langsung meloncat menggeser tepi
                                        pressedChanges.forEach { it.consume() }
                                        continue
                                    }

                                    val ch = pressedChanges.first()
                                    val dragDelta = ch.position - lastPos
                                    lastPos = ch.position
                                    if (!moved) {
                                        val dist = kotlin.math.hypot((ch.position.x - downPos.x).toDouble(), (ch.position.y - downPos.y).toDouble()).toFloat()
                                        if (dist > slopPx) moved = true else continue
                                    }
                                    ch.consume()
                                    val rect = curPhotoRect
                                    val cLatest = curCrop
                                    if (cLatest.useQuadTransform) {
                                        if (initialQuadCorner >= 0) {
                                            val nx = rect.toNormX(ch.position.x)
                                            val ny = rect.toNormY(ch.position.y)
                                            viewModel.updateEdit { e ->
                                                val q = e.crop.quad
                                                val nextQ = when (initialQuadCorner) {
                                                    0 -> q.copy(tlX = nx, tlY = ny)
                                                    1 -> q.copy(trX = nx, trY = ny)
                                                    2 -> q.copy(brX = nx, brY = ny)
                                                    else -> q.copy(blX = nx, blY = ny)
                                                }
                                                e.copy(crop = e.crop.copy(quad = nextQ))
                                            }
                                        } else if (zoom > 1.03f) {
                                            val vw = size.width.toFloat().coerceAtLeast(1f)
                                            val vh = size.height.toFloat().coerceAtLeast(1f)
                                            val (clampedX, clampedY) = clampCropPan(
                                                zoom,
                                                panX + (dragDelta.x / vw) * 2f,
                                                panY - (dragDelta.y / vh) * 2f
                                            )
                                            panX = clampedX
                                            panY = clampedY
                                        }
                                    } else {
                                        if (initialCropMask == 16 && zoom > 1.04f) {
                                            // Saat diperbesar, seret bagian dalam kotak untuk menggeser (pan) foto
                                            val vw = size.width.toFloat().coerceAtLeast(1f)
                                            val vh = size.height.toFloat().coerceAtLeast(1f)
                                            val (clampedX, clampedY) = clampCropPan(
                                                zoom,
                                                panX + (dragDelta.x / vw) * 2f,
                                                panY - (dragDelta.y / vh) * 2f
                                            )
                                            panX = clampedX
                                            panY = clampedY
                                        } else {
                                            val dx = dragDelta.x / rect.width.coerceAtLeast(1f)
                                            val dy = dragDelta.y / rect.height.coerceAtLeast(1f)
                                            val mode = initialCropMask
                                            viewModel.updateEdit {
                                                val c = it.crop
                                                var l = c.left; var t = c.top; var r = c.right; var b = c.bottom
                                                if (mode == 16) {
                                                    val w = r - l; val h = b - t
                                                    l = (l + dx).coerceIn(0f, 1f - w)
                                                    t = (t + dy).coerceIn(0f, 1f - h)
                                                    r = l + w; b = t + h
                                                } else {
                                                    if ((mode and 1) != 0) l = (l + dx).coerceIn(0f, r - 0.15f)
                                                    if ((mode and 4) != 0) r = (r + dx).coerceIn(l + 0.15f, 1f)
                                                    if ((mode and 2) != 0) t = (t + dy).coerceIn(0f, b - 0.15f)
                                                    if ((mode and 8) != 0) b = (b + dy).coerceIn(t + 0.15f, 1f)
                                                    val lockedRatio = c.aspectRatio.ratio
                                                    if (lockedRatio != null) {
                                                        val imgAspect = (rect.width / rect.height.coerceAtLeast(1f)).coerceAtLeast(0.1f)
                                                        val normRatio = lockedRatio / imgAspect
                                                        if ((mode and 5) != 0) {
                                                            val w = (r - l).coerceAtLeast(0.15f)
                                                            val targetH = (w / normRatio).coerceIn(0.15f, 1f)
                                                            if ((mode and 2) != 0) t = (b - targetH).coerceIn(0f, b - 0.15f)
                                                            else b = (t + targetH).coerceIn(t + 0.15f, 1f)
                                                            val finalH = b - t
                                                            val finalW = (finalH * normRatio).coerceIn(0.15f, 1f)
                                                            if ((mode and 1) != 0) l = (r - finalW).coerceIn(0f, r - 0.15f)
                                                            else r = (l + finalW).coerceIn(l + 0.15f, 1f)
                                                        } else {
                                                            val h = (b - t).coerceAtLeast(0.15f)
                                                            val targetW = (h * normRatio).coerceIn(0.15f, 1f)
                                                            val cx = (l + r) * 0.5f
                                                            l = (cx - targetW * 0.5f).coerceIn(0f, 1f - targetW)
                                                            r = l + targetW
                                                        }
                                                    }
                                                }
                                                it.copy(crop = c.copy(left = l, top = t, right = r, bottom = b))
                                            }
                                        }
                                    }
                                }

                                // Double-tap di dalam tab Potong untuk zoom cepat 100% ↔ 220%
                                if (!moved && !pinchActive && (initialCropMask == 16 || initialQuadCorner < 0)) {
                                    val isDoubleTap = (downTime - cropLastTapMs) < 320L &&
                                        cropLastTapPos != Offset.Unspecified &&
                                        kotlin.math.hypot((downPos.x - cropLastTapPos.x).toDouble(), (downPos.y - cropLastTapPos.y).toDouble()) < doubleTapDistPx
                                    if (isDoubleTap) {
                                        if (zoom > 1.15f) {
                                            zoom = 1f; panX = 0f; panY = 0f
                                        } else {
                                            val targetZoom = 2.2f
                                            val vw = size.width.toFloat().coerceAtLeast(1f)
                                            val vh = size.height.toFloat().coerceAtLeast(1f)
                                            val relX = (downPos.x / vw - 0.5f) * 2f
                                            val relY = (0.5f - downPos.y / vh) * 2f
                                            val (cx, cy) = clampCropPan(targetZoom, -relX * 0.65f, -relY * 0.65f)
                                            zoom = targetZoom
                                            panX = cx
                                            panY = cy
                                        }
                                        cropLastTapMs = 0L
                                        cropLastTapPos = Offset.Unspecified
                                    } else {
                                        cropLastTapMs = downTime
                                        cropLastTapPos = downPos
                                    }
                                }

                                activeQuadCorner = -1
                                cropDragMode = -1
                            }
                        }
                ) {
                    if (crop.useQuadTransform) {
                        val q = crop.quad
                        val p0 = Offset(photoRect.toScreenX(q.tlX), photoRect.toScreenY(q.tlY))
                        val p1 = Offset(photoRect.toScreenX(q.trX), photoRect.toScreenY(q.trY))
                        val p2 = Offset(photoRect.toScreenX(q.brX), photoRect.toScreenY(q.brY))
                        val p3 = Offset(photoRect.toScreenX(q.blX), photoRect.toScreenY(q.blY))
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
                        val l = photoRect.toScreenX(crop.left)
                        val t = photoRect.toScreenY(crop.top)
                        val r = photoRect.toScreenX(crop.right)
                        val b = photoRect.toScreenY(crop.bottom)
                        val cw = r - l
                        val ch = b - t
                        val scrim = Color.Black.copy(alpha = 0.58f)
                        drawRect(scrim, Offset.Zero, Size(size.width, t.coerceAtLeast(0f)))
                        drawRect(scrim, Offset(0f, b), Size(size.width, (size.height - b).coerceAtLeast(0f)))
                        drawRect(scrim, Offset(0f, t), Size(l.coerceAtLeast(0f), ch))
                        drawRect(scrim, Offset(r, t), Size((size.width - r).coerceAtLeast(0f), ch))
                        drawRect(BearColors.PrimaryCyan.copy(alpha = 0.9f), Offset(l, t), Size(cw, ch), style = Stroke(1.8f))
                        for (i in 1..2) {
                            val gx = l + cw * (i / 3f)
                            val gy = t + ch * (i / 3f)
                            drawLine(Color.White.copy(alpha = 0.32f), Offset(gx, t), Offset(gx, b), 1f)
                            drawLine(Color.White.copy(alpha = 0.32f), Offset(l, gy), Offset(r, gy), 1f)
                        }
                        // Siku sudut putih tebal khas Lightroom agar jelas di atas area foto terang/gelap
                        val arm = kotlin.math.min(24.dp.toPx(), kotlin.math.min(cw, ch) * 0.25f)
                        val sw = 3.2.dp.toPx()
                        // Kiri atas
                        drawLine(BearColors.TextPrimary, Offset(l, t), Offset(l + arm, t), strokeWidth = sw)
                        drawLine(BearColors.TextPrimary, Offset(l, t), Offset(l, t + arm), strokeWidth = sw)
                        // Kanan atas
                        drawLine(BearColors.TextPrimary, Offset(r, t), Offset(r - arm, t), strokeWidth = sw)
                        drawLine(BearColors.TextPrimary, Offset(r, t), Offset(r, t + arm), strokeWidth = sw)
                        // Kiri bawah
                        drawLine(BearColors.TextPrimary, Offset(l, b), Offset(l + arm, b), strokeWidth = sw)
                        drawLine(BearColors.TextPrimary, Offset(l, b), Offset(l, b - arm), strokeWidth = sw)
                        // Kanan bawah
                        drawLine(BearColors.TextPrimary, Offset(r, b), Offset(r - arm, b), strokeWidth = sw)
                        drawLine(BearColors.TextPrimary, Offset(r, b), Offset(r, b - arm), strokeWidth = sw)
                    }
                }
            }

            // Overlay Interaktif Masking (Tap-Select Objek, Kuas Mask, Radial, & Linear Handles akurat pada area foto)
            if (state.activeTab == EditorTab.MASKING && !showOriginal) Isolate {
                val activeMaskIdx = state.activeMaskIndex
                val activeMask = state.activeEdit.masks.getOrNull(activeMaskIdx)
                if (state.tapSelectActive) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(state.currentBitmap) {
                                detectTapGestures { offset ->
                                    val r = curPhotoRect
                                    viewModel.applyDetectedObject(DetectedObjectType.TAP_SELECT, r.toNormX(offset.x), r.toNormY(offset.y))
                                }
                            }
                    ) {
                        Text(
                            text = "Ketuk objek yang ingin di-masking",
                            color = BearColors.Background,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 14.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(BearColors.PrimaryCyan)
                                .padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                } else if (activeMask != null && (activeMask.type == MaskType.BRUSH ||
                        (activeMask.type == MaskType.OBJECT && state.maskBrushMode != 0))) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(activeMaskIdx, activeMask.id, state.maskBrushSize) {
                                val slopPx = viewConfiguration.touchSlop
                                awaitEachGesture {
                                    val firstDown = awaitFirstDown(requireUnconsumed = false)
                                    firstDown.consume()
                                    val downPos = firstDown.position
                                    var pinchActive = false
                                    var dragStarted = false
                                    activeMaskBrushPoints.clear()

                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val pressed = event.changes.filter { it.pressed }
                                        if (pressed.isEmpty()) {
                                            event.changes.forEach { it.consume() }
                                            break
                                        }
                                        if (pressed.size >= 2) {
                                            // 2 jari: zoom & pan, coretan kuas dibatalkan
                                            pinchActive = true
                                            activeMaskBrushPoints.clear()
                                            zoom = (zoom * event.calculateZoom()).coerceIn(1f, 8f)
                                            if (zoom <= 1.02f) {
                                                panX = 0f; panY = 0f
                                            } else {
                                                val pan = event.calculatePan()
                                                val vw = size.width.toFloat().coerceAtLeast(1f)
                                                val vh = size.height.toFloat().coerceAtLeast(1f)
                                                panX = (panX + (pan.x / vw) * 2f).coerceIn(-2.5f, 2.5f)
                                                panY = (panY - (pan.y / vh) * 2f).coerceIn(-2.5f, 2.5f)
                                            }
                                            event.changes.forEach { it.consume() }
                                            continue
                                        }
                                        if (pinchActive) {
                                            pressed.forEach { it.consume() }
                                            continue
                                        }
                                        val ch = pressed.first()
                                        ch.consume()
                                        if (!dragStarted && (ch.position - downPos).getDistance() > slopPx) {
                                            dragStarted = true
                                            activeMaskBrushPoints.add(downPos)
                                        }
                                        if (dragStarted) activeMaskBrushPoints.add(ch.position)
                                    }

                                    if (!pinchActive) {
                                        // Ketukan tanpa geser menghasilkan satu titik kuas
                                        if (activeMaskBrushPoints.isEmpty()) activeMaskBrushPoints.add(downPos)
                                        val rect = curPhotoRect
                                        if (rect.width > 1f && rect.height > 1f) {
                                            val rNorm = (state.maskBrushSize * 0.5f / rect.width).coerceIn(0.003f, 0.25f)
                                            val pts = activeMaskBrushPoints.map { pt ->
                                                MaskPoint(x = rect.toNormX(pt.x), y = rect.toNormY(pt.y), radius = rNorm)
                                            }
                                            viewModel.paintMaskBrushStroke(activeMaskIdx, pts)
                                        }
                                    }
                                    activeMaskBrushPoints.clear()
                                }
                            }
                    ) {
                        if (activeMaskBrushPoints.isNotEmpty()) {
                            val path = Path()
                            activeMaskBrushPoints.forEachIndexed { idx, pt ->
                                if (idx == 0) path.moveTo(pt.x, pt.y)
                                else path.lineTo(pt.x, pt.y)
                            }
                            drawPath(
                                path = path,
                                color = (if (state.maskBrushMode == 2) androidx.compose.ui.graphics.Color.White else BearColors.PrimaryCyan).copy(alpha = 0.55f),
                                style = Stroke(width = state.maskBrushSize, cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                        }
                    }
                } else if (activeMask != null && (activeMask.type == MaskType.RADIAL || activeMask.type == MaskType.LINEAR)) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(activeMaskIdx, activeMask.id, activeMask.type) {
                                detectDragGestures(
                                    onDragStart = { start ->
                                        val rect = curPhotoRect
                                        val hitPx = 28.dp.toPx()
                                        val cur = state.activeEdit.masks.getOrNull(activeMaskIdx)
                                        maskDragTarget = when (cur?.type) {
                                            MaskType.RADIAL -> {
                                                val cx = rect.toScreenX(cur.centerX)
                                                val cy = rect.toScreenY(cur.centerY)
                                                val dCenter = kotlin.math.hypot((start.x - cx).toDouble(), (start.y - cy).toDouble()).toFloat()
                                                val radPx = kotlin.math.min(cur.radiusX * rect.width, cur.radiusY * rect.height) * 0.45f
                                                if (dCenter < kotlin.math.max(hitPx, radPx)) 0 else 1
                                            }
                                            MaskType.LINEAR -> {
                                                val sx = rect.toScreenX(cur.startX)
                                                val sy = rect.toScreenY(cur.startY)
                                                val ex = rect.toScreenX(cur.endX)
                                                val ey = rect.toScreenY(cur.endY)
                                                val dStart = kotlin.math.hypot((start.x - sx).toDouble(), (start.y - sy).toDouble()).toFloat()
                                                val dEnd = kotlin.math.hypot((start.x - ex).toDouble(), (start.y - ey).toDouble()).toFloat()
                                                if (dStart <= hitPx) 0 else if (dEnd <= hitPx) 1 else 2
                                            }
                                            else -> -1
                                        }
                                    },
                                    onDrag = { change, drag ->
                                        change.consume()
                                        val cur = state.activeEdit.masks.getOrNull(activeMaskIdx) ?: return@detectDragGestures
                                        val rect = curPhotoRect
                                        val nx = rect.toNormX(change.position.x)
                                        val ny = rect.toNormY(change.position.y)
                                        val dx = drag.x / rect.width.coerceAtLeast(1f)
                                        val dy = drag.y / rect.height.coerceAtLeast(1f)
                                        when (cur.type) {
                                            MaskType.RADIAL -> {
                                                viewModel.updateMaskLayer(activeMaskIdx) { m ->
                                                    if (maskDragTarget == 0) {
                                                        m.copy(centerX = nx, centerY = ny)
                                                    } else {
                                                        val rx = kotlin.math.abs(nx - m.centerX).coerceIn(0.05f, 0.85f)
                                                        val ry = kotlin.math.abs(ny - m.centerY).coerceIn(0.05f, 0.85f)
                                                        m.copy(radiusX = rx, radiusY = ry)
                                                    }
                                                }
                                            }
                                            MaskType.LINEAR -> {
                                                viewModel.updateMaskLayer(activeMaskIdx) { m ->
                                                    when (maskDragTarget) {
                                                        0 -> m.copy(startX = nx, startY = ny)
                                                        1 -> m.copy(endX = nx, endY = ny)
                                                        else -> m.copy(
                                                            startX = (m.startX + dx).coerceIn(0f, 1f),
                                                            startY = (m.startY + dy).coerceIn(0f, 1f),
                                                            endX = (m.endX + dx).coerceIn(0f, 1f),
                                                            endY = (m.endY + dy).coerceIn(0f, 1f)
                                                        )
                                                    }
                                                }
                                            }
                                            else -> Unit
                                        }
                                    },
                                    onDragEnd = { maskDragTarget = -1 },
                                    onDragCancel = { maskDragTarget = -1 }
                                )
                            }
                    ) {
                        if (activeMask.type == MaskType.RADIAL) {
                            val cx = photoRect.toScreenX(activeMask.centerX)
                            val cy = photoRect.toScreenY(activeMask.centerY)
                            val rx = activeMask.radiusX * photoRect.width
                            val ry = activeMask.radiusY * photoRect.height
                            drawOval(
                                color = BearColors.PrimaryCyan,
                                topLeft = Offset(cx - rx, cy - ry),
                                size = Size(rx * 2f, ry * 2f),
                                style = Stroke(2.2f)
                            )
                            val fScale = (1f - (activeMask.feather / 100f)).coerceIn(0.15f, 0.9f)
                            drawOval(
                                color = BearColors.PrimaryCyan.copy(alpha = 0.45f),
                                topLeft = Offset(cx - rx * fScale, cy - ry * fScale),
                                size = Size(rx * 2f * fScale, ry * 2f * fScale),
                                style = Stroke(1.4f)
                            )
                            drawCircle(BearColors.Background, radius = 10f, center = Offset(cx, cy))
                            drawCircle(BearColors.PrimaryCyan, radius = 10f, center = Offset(cx, cy), style = Stroke(2.5f))
                            drawCircle(BearColors.PrimaryCyan, radius = 8f, center = Offset((cx + rx).coerceAtMost(size.width - 8f), cy))
                        } else if (activeMask.type == MaskType.LINEAR) {
                            val sx = photoRect.toScreenX(activeMask.startX)
                            val sy = photoRect.toScreenY(activeMask.startY)
                            val ex = photoRect.toScreenX(activeMask.endX)
                            val ey = photoRect.toScreenY(activeMask.endY)
                            val mx = (sx + ex) * 0.5f
                            val my = (sy + ey) * 0.5f
                            val dx = ex - sx
                            val dy = ey - sy
                            val len = kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat().coerceAtLeast(1f)
                            // Vektor tegak lurus untuk 3 garis sejajar autentik Lightroom (100% | 50% | 0%)
                            val nx = -dy / len
                            val ny = dx / len
                            val halfSpan = maxOf(photoRect.width, photoRect.height)
                            val dashed = PathEffect.dashPathEffect(floatArrayOf(12f, 9f), 0f)

                            // Garis batas efek penuh 100% (start)
                            drawLine(
                                color = BearColors.TextPrimary.copy(alpha = 0.72f),
                                start = Offset(sx - nx * halfSpan, sy - ny * halfSpan),
                                end = Offset(sx + nx * halfSpan, sy + ny * halfSpan),
                                strokeWidth = 1.6f,
                                pathEffect = dashed
                            )
                            // Garis batas tengah 50% (solid)
                            drawLine(
                                color = BearColors.PrimaryCyan.copy(alpha = 0.92f),
                                start = Offset(mx - nx * halfSpan, my - ny * halfSpan),
                                end = Offset(mx + nx * halfSpan, my + ny * halfSpan),
                                strokeWidth = 2.0f
                            )
                            // Garis batas efek memudar 0% (end)
                            drawLine(
                                color = BearColors.TextSecondary.copy(alpha = 0.72f),
                                start = Offset(ex - nx * halfSpan, ey - ny * halfSpan),
                                end = Offset(ex + nx * halfSpan, ey + ny * halfSpan),
                                strokeWidth = 1.6f,
                                pathEffect = dashed
                            )
                            // Garis penghubung arah gradien
                            drawLine(BearColors.TextPrimary.copy(alpha = 0.45f), Offset(sx, sy), Offset(ex, ey), strokeWidth = 1.4f)
                            // Handle start (isi terang = area efek 100%)
                            drawCircle(BearColors.Background, radius = 9.5f, center = Offset(sx, sy))
                            drawCircle(BearColors.PrimaryCyan, radius = 6.5f, center = Offset(sx, sy))
                            // Handle tengah (geser seluruh gradien)
                            drawCircle(BearColors.Background, radius = 8f, center = Offset(mx, my))
                            drawCircle(BearColors.PrimaryCyan, radius = 8f, center = Offset(mx, my), style = Stroke(2.2f))
                            // Handle end (cincin kosong = batas 0%)
                            drawCircle(BearColors.Background, radius = 9f, center = Offset(ex, ey))
                            drawCircle(BearColors.TextSecondary, radius = 9f, center = Offset(ex, ey), style = Stroke(2.0f))
                        }
                    }
                }
            }

            // Overlay Interaktif Fokus Blur Lensa (ketuk/geser titik fokus di kanvas akurat pada area foto)
            if (state.activeTab == EditorTab.LENS_BLUR && state.activeEdit.lensBlur.mode != LensBlurMode.OFF && !showOriginal) Isolate {
                val lb = state.activeEdit.lensBlur
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(lb.mode) {
                            detectTapGestures { offset ->
                                val rect = curPhotoRect
                                val nx = rect.toNormX(offset.x).coerceIn(0.05f, 0.95f)
                                val ny = rect.toNormY(offset.y).coerceIn(0.05f, 0.95f)
                                viewModel.updateEdit { it.copy(lensBlur = it.lensBlur.copy(focusX = nx, focusY = ny)) }
                            }
                        }
                        .pointerInput(lb.mode) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                val rect = curPhotoRect
                                val nx = rect.toNormX(change.position.x).coerceIn(0.05f, 0.95f)
                                val ny = rect.toNormY(change.position.y).coerceIn(0.05f, 0.95f)
                                viewModel.updateEdit { it.copy(lensBlur = it.lensBlur.copy(focusX = nx, focusY = ny)) }
                            }
                        }
                ) {
                    val fx = photoRect.toScreenX(lb.focusX)
                    val fy = photoRect.toScreenY(lb.focusY)
                    when (lb.mode) {
                        LensBlurMode.RADIAL -> {
                            val rx = lb.focusRadiusX * photoRect.width
                            val ry = lb.focusRadiusY * photoRect.height
                            drawOval(BearColors.PrimaryCyan.copy(alpha = 0.85f), Offset(fx - rx, fy - ry), Size(rx * 2f, ry * 2f), style = Stroke(2f))
                            drawCircle(BearColors.PrimaryCyan, radius = 8f, center = Offset(fx, fy))
                        }
                        LensBlurMode.TILT_SHIFT -> {
                            val rad = Math.toRadians(lb.tiltAngleDeg.toDouble())
                            val cosA = kotlin.math.cos(rad).toFloat()
                            val sinA = kotlin.math.sin(rad).toFloat()
                            val halfBand = lb.focusRadiusY * photoRect.height
                            val span = maxOf(photoRect.width, photoRect.height)
                            val dx = cosA * span
                            val dy = sinA * span
                            val nx = -sinA * halfBand
                            val ny = cosA * halfBand
                            drawLine(BearColors.PrimaryCyan.copy(alpha = 0.85f), Offset(fx + nx - dx, fy + ny - dy), Offset(fx + nx + dx, fy + ny + dy), strokeWidth = 2f)
                            drawLine(BearColors.PrimaryCyan.copy(alpha = 0.85f), Offset(fx - nx - dx, fy - ny - dy), Offset(fx - nx + dx, fy - ny + dy), strokeWidth = 2f)
                            drawCircle(BearColors.PrimaryCyan, radius = 8f, center = Offset(fx, fy))
                        }
                        LensBlurMode.AUTO_SUBJECT -> {
                            drawCircle(BearColors.PrimaryCyan.copy(alpha = 0.7f), radius = 14f, center = Offset(fx, fy), style = Stroke(2f))
                            drawCircle(BearColors.PrimaryCyan, radius = 4f, center = Offset(fx, fy))
                        }
                        LensBlurMode.OFF -> Unit
                    }
                }
            }

            // Nama File Ringkas di Pojok Kiri Atas Foto (supaya header atas lega ala Lightroom)
            state.activePhoto?.let { active ->
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(BearColors.Background.copy(alpha = 0.66f))
                        .border(0.6.dp, BearColors.Border.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
                        .clickable { viewModel.toggleInfoOverlay() }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = active.displayName,
                        color = BearColors.TextPrimary.copy(alpha = 0.90f),
                        fontSize = 10.5.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1
                    )
                }
            }

            // Kartu Info EXIF Ringkas (muncul tepat di bawah nama file saat tombol (i) atau nama file diketuk)
            if (state.showInfoOverlay) Isolate {
                val info = state.activePhotoExifInfo
                Column(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 10.dp, top = 38.dp, end = 10.dp)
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

            // Histogram RGB Lengkap di Pojok Kanan Atas + Segitiga Clipping
            if (state.showHistogram) Isolate {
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

            // Tombol Bandingkan & Split mengambang ringan di pojok kiri bawah kanvas
            if (state.activeTab != EditorTab.HEAL && state.activeTab != EditorTab.CROP) Isolate {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(BearColors.Background.copy(alpha = 0.80f))
                        .border(1.dp, BearColors.Border, RoundedCornerShape(8.dp))
                        .padding(horizontal = 4.dp, vertical = 2.dp),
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

            // Indikator Zoom Interaktif di Pojok Kanan Bawah (aktif juga di tab Potong untuk reset 100%)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(BearColors.Background.copy(alpha = 0.80f))
                    .border(0.6.dp, BearColors.Border, RoundedCornerShape(6.dp))
                    .clickable {
                        if (state.activeTab == EditorTab.CROP) {
                            zoom = 1f; panX = 0f; panY = 0f
                        } else {
                            val nextZoom = when {
                                zoom < 1.5f -> 2f
                                zoom < 2.5f -> 3f
                                else -> 1f
                            }
                            zoom = nextZoom
                            if (nextZoom == 1f) { panX = 0f; panY = 0f }
                        }
                    }
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = if (showOriginal) "Sebelum" else if (state.activeTab == EditorTab.CROP && zoom > 1.05f) "${(zoom * 100).toInt()}% · Fit" else "${(zoom * 100).toInt()}%",
                    color = BearColors.PrimaryCyan,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }

            if (state.isSegmenting) Isolate {
                LinearProgressIndicator(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(3.dp),
                    color = BearColors.PrimaryCyan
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

        // Panel Bawah (~38% tinggi layar ala Lightroom Mobile: Kontrol di atas, Tab Bar di paling bawah)
        val lrTabOrder = remember {
            listOf(
                EditorTab.PRESETS,
                EditorTab.CROP,
                EditorTab.LIGHT,
                EditorTab.COLOR,
                EditorTab.EFFECTS,
                EditorTab.DETAIL,
                EditorTab.MASKING,
                EditorTab.LENS_BLUR,
                EditorTab.HEAL,
                EditorTab.TEXT
            )
        }
        if (!toolsHidden) Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(if (isExpandedDrawer) 0.55f else 0.38f)
                .background(BearColors.Surface)
        ) {
            LrDivider()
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

            // Header ringkas ala Lightroom Mobile (disembunyikan pada Kurva agar area kanvas kurva lega)
            if (state.activeTab != EditorTab.CROP && state.activeTab != EditorTab.HEAL && state.activeTab != EditorTab.MASKING && !(state.activeTab == EditorTab.LIGHT && state.lightSubTab == 1)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = state.activeTab.label,
                        color = BearColors.TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (viewModel.isTabModified(state.activeTab, state.activeEdit)) {
                            Text(
                                text = "Reset",
                                color = BearColors.PrimaryCyan,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier
                                    .clickable { viewModel.resetActiveTab() }
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                            )
                        }
                        Icon(
                            Icons.Outlined.KeyboardArrowDown,
                            "Sembunyikan Alat",
                            tint = BearColors.TextSecondary,
                            modifier = Modifier
                                .size(20.dp)
                                .clickable { toolsHidden = true }
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val edit = state.activeEdit
                when (state.activeTab) {
                    EditorTab.LIGHT -> Isolate {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(BearColors.SurfaceElevated)
                                    .clickable { viewModel.autoEnhance() }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(Icons.Outlined.AutoFixHigh, null, tint = BearColors.PrimaryCyan, modifier = Modifier.size(14.dp))
                                Text("Otomatis", color = BearColors.PrimaryCyan, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                            LrSubTabRow(
                                tabs = listOf("Dasar", "Kurva"),
                                selectedIndex = state.lightSubTab,
                                onSelect = { viewModel.setLightSubTab(it) }
                            )
                        }
                        LrDivider()
                        if (state.lightSubTab == 0) {
                            PrecisionSlider("Pencahayaan", edit.exposure, -5f..5f, { v -> viewModel.updateEdit { it.copy(exposure = v) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Ubah Pencahayaan") }, unit = " EV", decimals = 2, tapStep = 0.1f)
                            PrecisionSlider("Kontras", edit.contrast, -100f..100f, { v -> viewModel.updateEdit { it.copy(contrast = v) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Ubah Kontras") })
                            LrDivider()
                            PrecisionSlider("Sorotan", edit.highlights, -100f..100f, { v -> viewModel.updateEdit { it.copy(highlights = v) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Ubah Sorotan") })
                            PrecisionSlider("Bayangan", edit.shadows, -100f..100f, { v -> viewModel.updateEdit { it.copy(shadows = v) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Ubah Bayangan") })
                            LrDivider()
                            PrecisionSlider("Putih", edit.whites, -100f..100f, { v -> viewModel.updateEdit { it.copy(whites = v) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Ubah Putih") })
                            PrecisionSlider("Hitam", edit.blacks, -100f..100f, { v -> viewModel.updateEdit { it.copy(blacks = v) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Ubah Hitam") })
                        } else {
                            ToneCurveView(
                                toneCurve = edit.toneCurve,
                                rHistogram = hist.first,
                                gHistogram = hist.second,
                                bHistogram = hist.third,
                                isCurvePickActive = state.curvePickMode,
                                onToggleCurvePick = { viewModel.toggleCurvePickMode() },
                                onChange = { tc -> viewModel.updateEdit(false) { it.copy(toneCurve = tc) } },
                                onGestureStart = { curveBeforeSnapshot = state.activeEdit },
                                onGestureEnd = { lbl ->
                                    curveBeforeSnapshot?.let { viewModel.commitHistorySnapshot(it, lbl) }
                                    curveBeforeSnapshot = null
                                }
                            )
                        }
                    }
                    EditorTab.COLOR -> Isolate {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LrSubTabRow(
                                tabs = listOf("Dasar", "Campuran", "Grading", "Kalibrasi"),
                                selectedIndex = state.colorSubTab,
                                onSelect = { viewModel.setColorSubTab(it) },
                                modifier = Modifier.weight(1f)
                            )
                            if (state.colorSubTab == 0) {
                                IconButton(
                                    onClick = { viewModel.toggleWbPickMode() },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        Icons.Outlined.Colorize,
                                        "Pipet White Balance",
                                        tint = if (state.wbPickMode) BearColors.PrimaryCyan else BearColors.TextSecondary,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            } else if (state.colorSubTab == 1) {
                                IconButton(
                                    onClick = { viewModel.toggleTargetColorPickMode() },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        Icons.Outlined.Colorize,
                                        "Pilih Warna di Foto",
                                        tint = if (state.targetColorPickMode) BearColors.PrimaryCyan else BearColors.TextSecondary,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                        }
                        LrDivider()
                        when (state.colorSubTab) {
                            0 -> {
                                PrecisionSlider("Suhu (Temp)", edit.temp, -100f..100f, { v -> viewModel.updateEdit { it.copy(temp = v) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Ubah Suhu Warna") })
                                PrecisionSlider("Corak (Tint)", edit.tint, -100f..100f, { v -> viewModel.updateEdit { it.copy(tint = v) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Ubah Tint Warna") })
                                LrDivider()
                                PrecisionSlider("Getaran (Vibrance)", edit.vibrance, -100f..100f, { v -> viewModel.updateEdit { it.copy(vibrance = v) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Ubah Vibrance") })
                                PrecisionSlider("Saturasi", edit.saturation, -100f..100f, { v -> viewModel.updateEdit { it.copy(saturation = v) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Ubah Saturasi") })
                            }
                            1 -> {
                                val hslLabels = listOf("Merah", "Oranye", "Kuning", "Hijau", "Aqua", "Biru", "Ungu", "Magenta")
                                val hslColors = listOf(Color(0xFFEF4444), Color(0xFFF97316), Color(0xFFEAB308), Color(0xFF22C55E), Color(0xFF06B6D4), Color(0xFF3B82F6), Color(0xFFA855F7), Color(0xFFEC4899))
                                val selIdx = state.selectedHslIndex.coerceIn(0, 7)
                                val selCh = edit.colorMixer.asArray()[selIdx]
                                val isBw = edit.colorMixer.isBlackAndWhite
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (isBw) "Mode B&W Mix (Hitam & Putih)" else "Campuran Warna (HSL)",
                                        color = BearColors.TextSecondary,
                                        fontSize = 11.sp
                                    )
                                    Text(
                                        text = if (isBw) "B&W: Aktif" else "Hitam & Putih",
                                        color = if (isBw) BearColors.Background else BearColors.TextPrimary,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (isBw) BearColors.PrimaryCyan else BearColors.SurfaceElevated)
                                            .border(0.8.dp, if (isBw) BearColors.PrimaryCyan else BearColors.Border, RoundedCornerShape(6.dp))
                                            .clickable { viewModel.toggleBlackAndWhite() }
                                            .padding(horizontal = 9.dp, vertical = 4.dp)
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    hslLabels.forEachIndexed { idx, _ ->
                                        val active = selIdx == idx
                                        Box(
                                            modifier = Modifier
                                                .size(if (active) 28.dp else 22.dp)
                                                .clip(RoundedCornerShape(100.dp))
                                                .background(hslColors[idx].copy(alpha = if (active) 1f else 0.72f))
                                                .border(
                                                    width = if (active) 2.dp else 0.dp,
                                                    color = BearColors.TextPrimary,
                                                    shape = RoundedCornerShape(100.dp)
                                                )
                                                .clickable { viewModel.setSelectedHslIndex(idx) }
                                        )
                                    }
                                }
                                LrSectionLabel(if (isBw) "Luminans B&W · ${hslLabels[selIdx]}" else hslLabels[selIdx])
                                if (!isBw) {
                                    PrecisionSlider("Hue", selCh.hue, -100f..100f, { v -> viewModel.updateEdit { it.copy(colorMixer = it.colorMixer.updated(selIdx, selCh.copy(hue = v))) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Ubah Hue ${hslLabels[selIdx]}") })
                                    PrecisionSlider("Saturasi", selCh.saturation, -100f..100f, { v -> viewModel.updateEdit { it.copy(colorMixer = it.colorMixer.updated(selIdx, selCh.copy(saturation = v))) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Ubah Saturasi ${hslLabels[selIdx]}") })
                                }
                                PrecisionSlider("Luminans", selCh.luminance, -100f..100f, { v -> viewModel.updateEdit { it.copy(colorMixer = it.colorMixer.updated(selIdx, selCh.copy(luminance = v))) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Ubah Luminans ${hslLabels[selIdx]}") })
                            }
                            2 -> {
                                LrSubTabRow(
                                    tabs = listOf("Semua", "Bayangan", "Midtone", "Sorotan", "Global"),
                                    selectedIndex = state.gradingSubTab,
                                    onSelect = { viewModel.setGradingSubTab(it) }
                                )
                                LrDivider()
                                when (state.gradingSubTab) {
                                    0 -> {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState())
                                                .padding(vertical = 2.dp),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            ColorWheelView("Bayangan", edit.colorGrading.shadows, { w -> viewModel.updateEdit { it.copy(colorGrading = it.colorGrading.copy(shadows = w)) } }, onWheelChangeStart = startHistory, onWheelChangeFinished = { commitHistory("Grading Bayangan") }, wheelSize = 78.dp)
                                            ColorWheelView("Midtone", edit.colorGrading.midtones, { w -> viewModel.updateEdit { it.copy(colorGrading = it.colorGrading.copy(midtones = w)) } }, onWheelChangeStart = startHistory, onWheelChangeFinished = { commitHistory("Grading Midtone") }, wheelSize = 78.dp)
                                            ColorWheelView("Sorotan", edit.colorGrading.highlights, { w -> viewModel.updateEdit { it.copy(colorGrading = it.colorGrading.copy(highlights = w)) } }, onWheelChangeStart = startHistory, onWheelChangeFinished = { commitHistory("Grading Sorotan") }, wheelSize = 78.dp)
                                            ColorWheelView("Global", edit.colorGrading.global, { w -> viewModel.updateEdit { it.copy(colorGrading = it.colorGrading.copy(global = w)) } }, onWheelChangeStart = startHistory, onWheelChangeFinished = { commitHistory("Grading Global") }, wheelSize = 78.dp)
                                        }
                                        LrDivider()
                                        PrecisionSlider("Blending", edit.colorGrading.blending, 0f..100f, { v -> viewModel.updateEdit { it.copy(colorGrading = it.colorGrading.copy(blending = v)) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Ubah Blending Grading") }, defaultValue = 50f)
                                        PrecisionSlider("Balance", edit.colorGrading.balance, -100f..100f, { v -> viewModel.updateEdit { it.copy(colorGrading = it.colorGrading.copy(balance = v)) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Ubah Balance Grading") })
                                    }
                                    1 -> {
                                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                            ColorWheelView("Bayangan", edit.colorGrading.shadows, { w -> viewModel.updateEdit { it.copy(colorGrading = it.colorGrading.copy(shadows = w)) } }, onWheelChangeStart = startHistory, onWheelChangeFinished = { commitHistory("Grading Bayangan") }, wheelSize = 148.dp)
                                        }
                                        PrecisionSlider("Luminans Bayangan", edit.colorGrading.shadows.luminance, -100f..100f, { v -> viewModel.updateEdit { it.copy(colorGrading = it.colorGrading.copy(shadows = it.colorGrading.shadows.copy(luminance = v))) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Luminans Bayangan") })
                                        PrecisionSlider("Blending", edit.colorGrading.blending, 0f..100f, { v -> viewModel.updateEdit { it.copy(colorGrading = it.colorGrading.copy(blending = v)) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Blending Grading") }, defaultValue = 50f)
                                        PrecisionSlider("Balance", edit.colorGrading.balance, -100f..100f, { v -> viewModel.updateEdit { it.copy(colorGrading = it.colorGrading.copy(balance = v)) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Balance Grading") })
                                    }
                                    2 -> {
                                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                            ColorWheelView("Midtone", edit.colorGrading.midtones, { w -> viewModel.updateEdit { it.copy(colorGrading = it.colorGrading.copy(midtones = w)) } }, onWheelChangeStart = startHistory, onWheelChangeFinished = { commitHistory("Grading Midtone") }, wheelSize = 148.dp)
                                        }
                                        PrecisionSlider("Luminans Midtone", edit.colorGrading.midtones.luminance, -100f..100f, { v -> viewModel.updateEdit { it.copy(colorGrading = it.colorGrading.copy(midtones = it.colorGrading.midtones.copy(luminance = v))) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Luminans Midtone") })
                                        PrecisionSlider("Blending", edit.colorGrading.blending, 0f..100f, { v -> viewModel.updateEdit { it.copy(colorGrading = it.colorGrading.copy(blending = v)) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Blending Grading") }, defaultValue = 50f)
                                        PrecisionSlider("Balance", edit.colorGrading.balance, -100f..100f, { v -> viewModel.updateEdit { it.copy(colorGrading = it.colorGrading.copy(balance = v)) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Balance Grading") })
                                    }
                                    3 -> {
                                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                            ColorWheelView("Sorotan", edit.colorGrading.highlights, { w -> viewModel.updateEdit { it.copy(colorGrading = it.colorGrading.copy(highlights = w)) } }, onWheelChangeStart = startHistory, onWheelChangeFinished = { commitHistory("Grading Sorotan") }, wheelSize = 148.dp)
                                        }
                                        PrecisionSlider("Luminans Sorotan", edit.colorGrading.highlights.luminance, -100f..100f, { v -> viewModel.updateEdit { it.copy(colorGrading = it.colorGrading.copy(highlights = it.colorGrading.highlights.copy(luminance = v))) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Luminans Sorotan") })
                                        PrecisionSlider("Blending", edit.colorGrading.blending, 0f..100f, { v -> viewModel.updateEdit { it.copy(colorGrading = it.colorGrading.copy(blending = v)) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Blending Grading") }, defaultValue = 50f)
                                        PrecisionSlider("Balance", edit.colorGrading.balance, -100f..100f, { v -> viewModel.updateEdit { it.copy(colorGrading = it.colorGrading.copy(balance = v)) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Balance Grading") })
                                    }
                                    else -> {
                                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                            ColorWheelView("Global", edit.colorGrading.global, { w -> viewModel.updateEdit { it.copy(colorGrading = it.colorGrading.copy(global = w)) } }, onWheelChangeStart = startHistory, onWheelChangeFinished = { commitHistory("Grading Global") }, wheelSize = 148.dp)
                                        }
                                        PrecisionSlider("Luminans Global", edit.colorGrading.global.luminance, -100f..100f, { v -> viewModel.updateEdit { it.copy(colorGrading = it.colorGrading.copy(global = it.colorGrading.global.copy(luminance = v))) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Luminans Global") })
                                    }
                                }
                            }
                            else -> {
                                val cal = edit.colorCalibration
                                PrecisionSlider("Bayangan Tint", cal.shadowTint, -100f..100f, { v -> viewModel.updateEdit { it.copy(colorCalibration = it.colorCalibration.copy(shadowTint = v)) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Kalibrasi Tint Bayangan") })
                                LrDivider()
                                LrSectionLabel("Primer Merah")
                                PrecisionSlider("Hue", cal.redHue, -100f..100f, { v -> viewModel.updateEdit { it.copy(colorCalibration = it.colorCalibration.copy(redHue = v)) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Kalibrasi Primer Merah") })
                                PrecisionSlider("Saturasi", cal.redSat, -100f..100f, { v -> viewModel.updateEdit { it.copy(colorCalibration = it.colorCalibration.copy(redSat = v)) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Kalibrasi Saturasi Merah") })
                                LrDivider()
                                LrSectionLabel("Primer Hijau")
                                PrecisionSlider("Hue", cal.greenHue, -100f..100f, { v -> viewModel.updateEdit { it.copy(colorCalibration = it.colorCalibration.copy(greenHue = v)) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Kalibrasi Primer Hijau") })
                                PrecisionSlider("Saturasi", cal.greenSat, -100f..100f, { v -> viewModel.updateEdit { it.copy(colorCalibration = it.colorCalibration.copy(greenSat = v)) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Kalibrasi Saturasi Hijau") })
                                LrDivider()
                                LrSectionLabel("Primer Biru")
                                PrecisionSlider("Hue", cal.blueHue, -100f..100f, { v -> viewModel.updateEdit { it.copy(colorCalibration = it.colorCalibration.copy(blueHue = v)) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Kalibrasi Primer Biru") })
                                PrecisionSlider("Saturasi", cal.blueSat, -100f..100f, { v -> viewModel.updateEdit { it.copy(colorCalibration = it.colorCalibration.copy(blueSat = v)) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Kalibrasi Saturasi Biru") })
                            }
                        }
                    }
                    EditorTab.EFFECTS -> Isolate {
                        PrecisionSlider("Tekstur", edit.texture, -100f..100f, { v -> viewModel.updateEdit { it.copy(texture = v) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Ubah Tekstur") })
                        PrecisionSlider("Kejernihan", edit.clarity, -100f..100f, { v -> viewModel.updateEdit { it.copy(clarity = v) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Ubah Kejernihan") })
                        PrecisionSlider("Hilangkan Kabut", edit.dehaze, -100f..100f, { v -> viewModel.updateEdit { it.copy(dehaze = v) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Ubah Hilangkan Kabut") })
                        LrDivider()
                        PrecisionSlider("Vinyet", edit.vignetteAmount, -100f..100f, { v -> viewModel.updateEdit { it.copy(vignetteAmount = v) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Ubah Vinyet") })
                        PrecisionSlider("Butiran Film", edit.grainAmount, 0f..100f, { v -> viewModel.updateEdit { it.copy(grainAmount = v) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Ubah Butiran Film") })
                        LrDivider()
                        LrSectionLabel("Optik")
                        PrecisionSlider("Distorsi Lensa", edit.lensDistortion, -100f..100f, { v -> viewModel.updateEdit { it.copy(lensDistortion = v) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Ubah Distorsi Lensa") })
                        PrecisionSlider("Vinyet Optik", edit.lensVignette, -100f..100f, { v -> viewModel.updateEdit { it.copy(lensVignette = v) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Ubah Vinyet Optik") })
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Hapus Aberasi Kromatik", color = BearColors.TextPrimary, fontSize = 12.sp)
                            Switch(
                                checked = edit.chromaticAberration,
                                onCheckedChange = { checked ->
                                    viewModel.updateEdit(true, "Aberasi Kromatik") { it.copy(chromaticAberration = checked) }
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = BearColors.Background,
                                    checkedTrackColor = BearColors.PrimaryCyan,
                                    uncheckedThumbColor = BearColors.TextSecondary,
                                    uncheckedTrackColor = BearColors.SurfaceElevated,
                                    uncheckedBorderColor = BearColors.Border
                                )
                            )
                        }
                    }
                    EditorTab.DETAIL -> Isolate {
                        LrSectionLabel("Penajaman")
                        PrecisionSlider("Penajaman", edit.sharpenAmount, 0f..150f, { v -> viewModel.updateEdit { it.copy(sharpenAmount = v) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Ubah Penajaman") })
                        PrecisionSlider("Radius", edit.sharpenRadius, 0.5f..3f, { v -> viewModel.updateEdit { it.copy(sharpenRadius = v) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Ubah Radius Tajam") }, defaultValue = 1f, decimals = 1)
                        PrecisionSlider("Detail", edit.sharpenDetail, 0f..100f, { v -> viewModel.updateEdit { it.copy(sharpenDetail = v) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Ubah Detail Tajam") }, defaultValue = 25f)
                        PrecisionSlider("Masking Tepi", edit.sharpenMasking, 0f..100f, { v -> viewModel.updateEdit { it.copy(sharpenMasking = v) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Ubah Masking Tajam") })
                        LrDivider()
                        LrSectionLabel("Reduksi Noise")
                        PrecisionSlider("Reduksi Noise", edit.noiseLuminance, 0f..100f, { v -> viewModel.updateEdit { it.copy(noiseLuminance = v) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Ubah Reduksi Noise") })
                        PrecisionSlider("Noise Warna", edit.noiseColor, 0f..100f, { v -> viewModel.updateEdit { it.copy(noiseColor = v) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Ubah Noise Warna") })
                    }
                    EditorTab.MASKING -> Isolate {
                        val isOnlineAi = state.aiConfig.mode == AiEngineMode.ONLINE
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = { viewModel.openObjectDetection(MaskOperation.ADD) },
                                    colors = ButtonDefaults.buttonColors(containerColor = BearColors.PrimaryCyan),
                                    shape = RoundedCornerShape(6.dp),
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                    modifier = Modifier.height(30.dp)
                                ) {
                                    Text("+ Baru", color = BearColors.Background, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                }
                                if (edit.masks.isNotEmpty()) {
                                    Text(
                                        text = "− Kecualikan",
                                        color = BearColors.TextPrimary,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(BearColors.SurfaceElevated)
                                            .border(0.8.dp, BearColors.Border, RoundedCornerShape(6.dp))
                                            .clickable { viewModel.openObjectDetection(MaskOperation.SUBTRACT) }
                                            .padding(horizontal = 8.dp, vertical = 6.dp)
                                    )
                                    Text(
                                        text = "∩ Irisan",
                                        color = BearColors.TextPrimary,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(BearColors.SurfaceElevated)
                                            .border(0.8.dp, BearColors.Border, RoundedCornerShape(6.dp))
                                            .clickable { viewModel.openObjectDetection(MaskOperation.INTERSECT) }
                                            .padding(horizontal = 8.dp, vertical = 6.dp)
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = if (isOnlineAi) "Online AI" else "Offline",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isOnlineAi) BearColors.PrimaryCyan else BearColors.TextSecondary,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (isOnlineAi) BearColors.CyanGlow else BearColors.SurfaceElevated)
                                        .border(0.8.dp, if (isOnlineAi) BearColors.PrimaryCyan else BearColors.Border, RoundedCornerShape(6.dp))
                                        .clickable {
                                            viewModel.setAiMode(if (isOnlineAi) AiEngineMode.OFFLINE else AiEngineMode.ONLINE)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                                if (edit.masks.isNotEmpty()) {
                                    Text(
                                        text = "Reset",
                                        color = BearColors.PrimaryCyan,
                                        fontSize = 11.sp,
                                        modifier = Modifier
                                            .clickable { viewModel.resetActiveTab() }
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.toggleMaskOverlay() },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        if (state.showMaskOverlay) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                                        "Tampilkan Overlay Mask",
                                        tint = if (state.showMaskOverlay) BearColors.PrimaryCyan else BearColors.TextSecondary,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                        }
                        LrDivider()

                        if (edit.masks.isEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                LrSectionLabel("Pilih Otomatis AI (${state.segmentBackend})")
                                Text(
                                    text = if (isOnlineAi) "Online Gemini" else "Offline YOLO",
                                    fontSize = 10.sp,
                                    color = if (isOnlineAi) BearColors.PrimaryCyan else BearColors.TextSecondary
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                LrMaskToolCard(Icons.Outlined.PersonOutline, "Subjek") { viewModel.applyDetectedObject(DetectedObjectType.FULL_SUBJECT) }
                                LrMaskToolCard(Icons.Outlined.Cloud, "Langit") { viewModel.applyDetectedObject(DetectedObjectType.SKY) }
                                LrMaskToolCard(Icons.Outlined.Landscape, "Latar") { viewModel.applyDetectedObject(DetectedObjectType.BACKGROUND) }
                                LrMaskToolCard(Icons.Outlined.TouchApp, "Ketuk Objek") { viewModel.startMaskTapSelect() }
                            }
                            LrSectionLabel("Manual & Rentang")
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                LrMaskToolCard(Icons.Outlined.Brush, "Kuas") { viewModel.addMask(MaskType.BRUSH) }
                                LrMaskToolCard(Icons.Outlined.RadioButtonUnchecked, "Radial") { viewModel.addMask(MaskType.RADIAL) }
                                LrMaskToolCard(Icons.Outlined.Gradient, "Linear") { viewModel.addMask(MaskType.LINEAR) }
                                LrMaskToolCard(Icons.Outlined.Brightness6, "Luma") { viewModel.addMask(MaskType.LUMA_RANGE) }
                                LrMaskToolCard(Icons.Outlined.Palette, "Warna") { viewModel.addMask(MaskType.COLOR_RANGE) }
                            }
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                edit.masks.forEachIndexed { idx, layer ->
                                    val isSel = state.activeMaskIndex == idx
                                    val opColor = when (layer.operation) {
                                        MaskOperation.SUBTRACT -> BearColors.Danger
                                        MaskOperation.INTERSECT -> Color(0xFFF59E0B)
                                        MaskOperation.ADD -> BearColors.PrimaryCyan
                                    }
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(7.dp))
                                            .background(if (isSel) BearColors.CyanGlow else BearColors.SurfaceElevated)
                                            .border(1.dp, if (isSel) BearColors.PrimaryCyan else BearColors.Border, RoundedCornerShape(7.dp))
                                            .clickable { viewModel.selectMask(idx) }
                                            .padding(horizontal = 8.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(opColor.copy(alpha = 0.18f))
                                                .border(0.8.dp, opColor.copy(alpha = 0.65f), RoundedCornerShape(4.dp)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = layer.operation.symbol,
                                                color = opColor,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Text(
                                            text = if (layer.inverted) "${layer.name} (Inv)" else layer.name,
                                            color = if (isSel) BearColors.TextPrimary else BearColors.TextSecondary,
                                            fontSize = 10.5.sp,
                                            fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal,
                                            maxLines = 1
                                        )
                                        Icon(
                                            if (layer.visible) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                                            "Visibilitas",
                                            tint = if (layer.visible) BearColors.TextPrimary else BearColors.TextSecondary.copy(alpha = 0.5f),
                                            modifier = Modifier.size(14.dp).clickable { viewModel.toggleMaskVisibility(idx) }
                                        )
                                        Icon(
                                            Icons.Outlined.SwapHoriz,
                                            "Balik Mask",
                                            tint = if (layer.inverted) BearColors.PrimaryCyan else BearColors.TextSecondary,
                                            modifier = Modifier.size(14.dp).clickable { viewModel.toggleMaskInvert(idx) }
                                        )
                                        Icon(
                                            Icons.Outlined.Delete,
                                            "Hapus Mask",
                                            tint = BearColors.Danger,
                                            modifier = Modifier.size(14.dp).clickable { viewModel.removeMask(idx) }
                                        )
                                    }
                                }
                                Text(
                                    text = "+ Kuas",
                                    color = BearColors.TextSecondary,
                                    fontSize = 10.5.sp,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(BearColors.Surface)
                                        .border(0.8.dp, BearColors.Border, RoundedCornerShape(6.dp))
                                        .clickable { viewModel.addMask(MaskType.BRUSH) }
                                        .padding(horizontal = 8.dp, vertical = 5.dp)
                                )
                                Text(
                                    text = "+ Radial",
                                    color = BearColors.TextSecondary,
                                    fontSize = 10.5.sp,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(BearColors.Surface)
                                        .border(0.8.dp, BearColors.Border, RoundedCornerShape(6.dp))
                                        .clickable { viewModel.addMask(MaskType.RADIAL) }
                                        .padding(horizontal = 8.dp, vertical = 5.dp)
                                )
                                Text(
                                    text = "+ Linear",
                                    color = BearColors.TextSecondary,
                                    fontSize = 10.5.sp,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(BearColors.Surface)
                                        .border(0.8.dp, BearColors.Border, RoundedCornerShape(6.dp))
                                        .clickable { viewModel.addMask(MaskType.LINEAR) }
                                        .padding(horizontal = 8.dp, vertical = 5.dp)
                                )
                            }

                            val activeMaskIdx = state.activeMaskIndex
                            val activeMask = edit.masks.getOrNull(activeMaskIdx)
                            if (activeMask != null) {
                                LrSubTabRow(
                                    tabs = listOf("Cahaya", "Warna", "Bentuk & Rentang"),
                                    selectedIndex = state.maskSubTab,
                                    onSelect = { viewModel.setMaskSubTab(it) }
                                )
                                LrDivider()
                                when (state.maskSubTab) {
                                    0 -> {
                                        PrecisionSlider("Pencahayaan", activeMask.adjustments.exposure, -4f..4f, { v -> viewModel.updateMaskLayer(activeMaskIdx) { it.copy(adjustments = it.adjustments.copy(exposure = v)) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Ubah Cahaya Mask") }, unit = " EV", decimals = 2, tapStep = 0.1f)
                                        PrecisionSlider("Kontras", activeMask.adjustments.contrast, -100f..100f, { v -> viewModel.updateMaskLayer(activeMaskIdx) { it.copy(adjustments = it.adjustments.copy(contrast = v)) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Ubah Kontras Mask") })
                                        PrecisionSlider("Sorotan", activeMask.adjustments.highlights, -100f..100f, { v -> viewModel.updateMaskLayer(activeMaskIdx) { it.copy(adjustments = it.adjustments.copy(highlights = v)) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Ubah Sorotan Mask") })
                                        PrecisionSlider("Bayangan", activeMask.adjustments.shadows, -100f..100f, { v -> viewModel.updateMaskLayer(activeMaskIdx) { it.copy(adjustments = it.adjustments.copy(shadows = v)) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Ubah Bayangan Mask") })
                                    }
                                    1 -> {
                                        PrecisionSlider("Suhu (Temp)", activeMask.adjustments.temp, -100f..100f, { v -> viewModel.updateMaskLayer(activeMaskIdx) { it.copy(adjustments = it.adjustments.copy(temp = v)) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Ubah Suhu Mask") })
                                        PrecisionSlider("Corak (Tint)", activeMask.adjustments.tint, -100f..100f, { v -> viewModel.updateMaskLayer(activeMaskIdx) { it.copy(adjustments = it.adjustments.copy(tint = v)) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Ubah Tint Mask") })
                                        PrecisionSlider("Saturasi", activeMask.adjustments.saturation, -100f..100f, { v -> viewModel.updateMaskLayer(activeMaskIdx) { it.copy(adjustments = it.adjustments.copy(saturation = v)) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Ubah Saturasi Mask") })
                                        PrecisionSlider("Pergeseran Hue", activeMask.adjustments.hue, -100f..100f, { v -> viewModel.updateMaskLayer(activeMaskIdx) { it.copy(adjustments = it.adjustments.copy(hue = v)) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Ubah Hue Mask") })
                                    }
                                    else -> {
                                        PrecisionSlider("Feather (Kelembutan)", activeMask.feather, 0f..100f, { v -> viewModel.updateMaskLayer(activeMaskIdx) { it.copy(feather = v) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Ubah Feather Mask") }, defaultValue = 50f)
                                        when (activeMask.type) {
                                            MaskType.LUMA_RANGE -> {
                                                PrecisionSlider("Luma Minimum", activeMask.lumaMin * 100f, 0f..95f, { v -> viewModel.updateMaskLayer(activeMaskIdx) { it.copy(lumaMin = v / 100f) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Ubah Luma Min Mask") }, defaultValue = 25f, unit = "%")
                                                PrecisionSlider("Luma Maksimum", activeMask.lumaMax * 100f, 5f..100f, { v -> viewModel.updateMaskLayer(activeMaskIdx) { it.copy(lumaMax = v / 100f) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Ubah Luma Max Mask") }, defaultValue = 85f, unit = "%")
                                            }
                                            MaskType.COLOR_RANGE -> {
                                                PrecisionSlider("Target Hue", activeMask.colorHue, 0f..360f, { v -> viewModel.updateMaskLayer(activeMaskIdx) { it.copy(colorHue = v) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Ubah Target Hue Mask") }, defaultValue = 200f, unit = "°")
                                                PrecisionSlider("Rentang Warna", activeMask.colorRange, 5f..120f, { v -> viewModel.updateMaskLayer(activeMaskIdx) { it.copy(colorRange = v) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Ubah Rentang Warna Mask") }, defaultValue = 36f, unit = "°")
                                            }
                                            MaskType.OBJECT -> {
                                                androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                                                    androidx.compose.material3.FilterChip(
                                                        selected = state.maskBrushMode == 0,
                                                        onClick = { viewModel.setMaskBrushMode(0) },
                                                        label = { Text("Geser") }
                                                    )
                                                    androidx.compose.material3.FilterChip(
                                                        selected = state.maskBrushMode == 1,
                                                        onClick = { viewModel.setMaskBrushMode(1) },
                                                        label = { Text("Tambah") }
                                                    )
                                                    androidx.compose.material3.FilterChip(
                                                        selected = state.maskBrushMode == 2,
                                                        onClick = { viewModel.setMaskBrushMode(2) },
                                                        label = { Text("Hapus") }
                                                    )
                                                }
                                                if (state.maskBrushMode != 0) {
                                                    PrecisionSlider("Ukuran Kuas", state.maskBrushSize, 14f..110f, { viewModel.setMaskBrushSize(it) }, defaultValue = 42f, unit = " px")
                                                }
                                            }
                                            MaskType.BRUSH -> {
                                                androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                                                    androidx.compose.material3.FilterChip(
                                                        selected = state.maskBrushMode != 2,
                                                        onClick = { viewModel.setMaskBrushMode(1) },
                                                        label = { Text("Tambah") }
                                                    )
                                                    androidx.compose.material3.FilterChip(
                                                        selected = state.maskBrushMode == 2,
                                                        onClick = { viewModel.setMaskBrushMode(2) },
                                                        label = { Text("Hapus") }
                                                    )
                                                }
                                                PrecisionSlider("Ukuran Kuas", state.maskBrushSize, 14f..110f, { viewModel.setMaskBrushSize(it) }, defaultValue = 42f, unit = " px")
                                                PrecisionSlider("Aliran (Flow)", activeMask.flow, 10f..100f, { v -> viewModel.updateMaskLayer(activeMaskIdx) { it.copy(flow = v) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Ubah Flow Mask") }, defaultValue = 80f, unit = "%")
                                            }
                                            MaskType.RADIAL -> {
                                                PrecisionSlider("Rotasi Radial", activeMask.rotationDeg, -180f..180f, { v -> viewModel.updateMaskLayer(activeMaskIdx) { it.copy(rotationDeg = v) } }, onValueChangeStart = startHistory, onValueChangeFinished = { commitHistory("Ubah Rotasi Mask") }, unit = "°")
                                            }
                                            else -> Unit
                                        }
                                    }
                                }
                            }
                        }
                    }
                    EditorTab.LENS_BLUR -> Isolate {
                        val isEnabled = edit.lensBlur.mode != LensBlurMode.OFF
                        val isOnlineAi = state.aiConfig.mode == AiEngineMode.ONLINE
                        val lrSwitchColors = SwitchDefaults.colors(
                            checkedThumbColor = BearColors.Background,
                            checkedTrackColor = BearColors.PrimaryCyan,
                            uncheckedThumbColor = BearColors.TextSecondary,
                            uncheckedTrackColor = BearColors.SurfaceElevated,
                            uncheckedBorderColor = BearColors.Border
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Terapkan Blur Lensa", color = BearColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                Text(
                                    text = if (isEnabled) "Ketuk atau geser titik fokus di foto" else "Aktifkan untuk efek bokeh & kedalaman",
                                    color = BearColors.TextSecondary,
                                    fontSize = 10.sp
                                )
                            }
                            Switch(
                                checked = isEnabled,
                                onCheckedChange = { enabled ->
                                    if (enabled) {
                                        viewModel.setLensBlurMode(lastBlurMode)
                                    } else {
                                        if (edit.lensBlur.mode != LensBlurMode.OFF) lastBlurMode = edit.lensBlur.mode
                                        viewModel.setLensBlurMode(LensBlurMode.OFF)
                                    }
                                },
                                colors = lrSwitchColors
                            )
                        }
                        if (isEnabled) {
                            val activeModes = listOf(
                                LensBlurMode.AUTO_SUBJECT to "Subjek",
                                LensBlurMode.RADIAL to "Radial",
                                LensBlurMode.TILT_SHIFT to "Tilt-Shift"
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                LrSubTabRow(
                                    tabs = activeModes.map { it.second },
                                    selectedIndex = activeModes.indexOfFirst { it.first == edit.lensBlur.mode }.coerceAtLeast(0),
                                    onSelect = { idx ->
                                        lastBlurMode = activeModes[idx].first
                                        viewModel.setLensBlurMode(activeModes[idx].first)
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = if (isOnlineAi) "Online Gemini" else "Offline YOLO",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isOnlineAi) BearColors.PrimaryCyan else BearColors.TextSecondary,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (isOnlineAi) BearColors.CyanGlow else BearColors.SurfaceElevated)
                                        .border(0.8.dp, if (isOnlineAi) BearColors.PrimaryCyan else BearColors.Border, RoundedCornerShape(6.dp))
                                        .clickable {
                                            viewModel.setAiMode(if (isOnlineAi) AiEngineMode.OFFLINE else AiEngineMode.ONLINE)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 5.dp)
                                )
                            }
                            if (edit.lensBlur.mode == LensBlurMode.AUTO_SUBJECT) {
                                // Pemilihan Objek AI diletakkan di ATAS agar cepat dijangkau ala Lightroom
                                LrDivider()
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    LrSectionLabel("Pemilihan Objek AI (${state.segmentBackend})")
                                    Text(
                                        text = "Perbarui AI",
                                        color = BearColors.Background,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(BearColors.PrimaryCyan)
                                            .clickable { viewModel.computeLensBlurSubjectMask() }
                                            .padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf(
                                        DetectedObjectType.FULL_SUBJECT to "Subjek",
                                        DetectedObjectType.PERSON to "Orang",
                                        DetectedObjectType.SKY to "Langit",
                                        DetectedObjectType.BACKGROUND to "Latar"
                                    ).forEach { (subjType, lbl) ->
                                        val sel = edit.lensBlur.subjectType == subjType
                                        Text(
                                            text = lbl,
                                            color = if (sel) BearColors.PrimaryCyan else BearColors.TextSecondary,
                                            fontSize = 10.5.sp,
                                            fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(if (sel) BearColors.CyanGlow else BearColors.SurfaceElevated)
                                                .border(0.8.dp, if (sel) BearColors.PrimaryCyan else BearColors.Border, RoundedCornerShape(6.dp))
                                                .clickable { viewModel.setLensBlurSubjectType(subjType) }
                                                .padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                            LrDivider()
                            PrecisionSlider(
                                "Kekuatan Blur",
                                edit.lensBlur.amount,
                                0f..100f,
                                { v -> viewModel.updateEdit { it.copy(lensBlur = it.lensBlur.copy(amount = v)) } },
                                onValueChangeStart = startHistory,
                                onValueChangeFinished = { commitHistory("Ubah Kekuatan Blur") }
                            )
                            LrDivider()
                            LrSectionLabel("Bokeh")
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(0 to "Bulat", 1 to "Poligon", 2 to "Swirl").forEach { (shapeIdx, shapeLbl) ->
                                    LrBokehShapeCard(
                                        shapeIdx = shapeIdx,
                                        label = shapeLbl,
                                        selected = edit.lensBlur.bokehShape == shapeIdx,
                                        onClick = { viewModel.updateEdit(true, "Bentuk Bokeh") { it.copy(lensBlur = it.lensBlur.copy(bokehShape = shapeIdx)) } },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            PrecisionSlider(
                                "Sorotan Bokeh",
                                edit.lensBlur.bokehBoost,
                                0f..100f,
                                { v -> viewModel.updateEdit { it.copy(lensBlur = it.lensBlur.copy(bokehBoost = v)) } },
                                onValueChangeStart = startHistory,
                                onValueChangeFinished = { commitHistory("Ubah Sorotan Bokeh") },
                                defaultValue = 35f
                            )
                            LrDivider()
                            LrSectionLabel("Rentang Fokus")
                            PrecisionSlider(
                                "Transisi (Feather)",
                                edit.lensBlur.feather,
                                0f..100f,
                                { v -> viewModel.updateEdit { it.copy(lensBlur = it.lensBlur.copy(feather = v)) } },
                                onValueChangeStart = startHistory,
                                onValueChangeFinished = { commitHistory("Ubah Feather Blur") },
                                defaultValue = 45f
                            )
                            if (edit.lensBlur.mode == LensBlurMode.RADIAL) {
                                PrecisionSlider(
                                    "Area Fokus",
                                    edit.lensBlur.focusRadiusX * 100f,
                                    8f..65f,
                                    { v -> viewModel.updateEdit { it.copy(lensBlur = it.lensBlur.copy(focusRadiusX = v / 100f, focusRadiusY = v / 100f)) } },
                                    onValueChangeStart = startHistory,
                                    onValueChangeFinished = { commitHistory("Ubah Area Fokus Blur") },
                                    defaultValue = 26f,
                                    unit = "%"
                                )
                            } else if (edit.lensBlur.mode == LensBlurMode.TILT_SHIFT) {
                                PrecisionSlider(
                                    "Lebar Fokus",
                                    edit.lensBlur.focusRadiusY * 100f,
                                    8f..60f,
                                    { v -> viewModel.updateEdit { it.copy(lensBlur = it.lensBlur.copy(focusRadiusY = v / 100f)) } },
                                    onValueChangeStart = startHistory,
                                    onValueChangeFinished = { commitHistory("Ubah Lebar Tilt-Shift") },
                                    defaultValue = 26f,
                                    unit = "%"
                                )
                                PrecisionSlider(
                                    "Sudut Tilt",
                                    edit.lensBlur.tiltAngleDeg,
                                    -90f..90f,
                                    { v -> viewModel.updateEdit { it.copy(lensBlur = it.lensBlur.copy(tiltAngleDeg = v)) } },
                                    onValueChangeStart = startHistory,
                                    onValueChangeFinished = { commitHistory("Ubah Sudut Tilt-Shift") },
                                    unit = "°"
                                )
                            }
                            LrDivider()
                            LrSectionLabel("Bokeh Pro (radius > 0 menggantikan blur di atas)")
                            Text(
                                "Deteksi Subjek untuk Bokeh",
                                color = BearColors.PrimaryCyan,
                                fontSize = 11.sp,
                                modifier = Modifier.clickable { viewModel.computeLensBlurSubjectMask() }.padding(vertical = 6.dp)
                            )
                            PrecisionSlider(
                                "Radius Bokeh",
                                edit.lensBlurRadius,
                                0f..30f,
                                { v -> viewModel.updateEdit { it.copy(lensBlurRadius = v) } },
                                onValueChangeStart = startHistory,
                                onValueChangeFinished = { commitHistory("Ubah Radius Bokeh") },
                                defaultValue = 0f
                            )
                            PrecisionSlider(
                                "Kedalaman Fokus",
                                edit.lensFocalDepth * 100f,
                                0f..100f,
                                { v -> viewModel.updateEdit { it.copy(lensFocalDepth = v / 100f) } },
                                onValueChangeStart = startHistory,
                                onValueChangeFinished = { commitHistory("Ubah Kedalaman Fokus") },
                                defaultValue = 100f
                            )
                            PrecisionSlider(
                                "Rentang Tajam",
                                edit.lensFocusRange * 100f,
                                5f..50f,
                                { v -> viewModel.updateEdit { it.copy(lensFocusRange = v / 100f) } },
                                onValueChangeStart = startHistory,
                                onValueChangeFinished = { commitHistory("Ubah Rentang Tajam") },
                                defaultValue = 20f
                            )
                            PrecisionSlider(
                                "Kilau Bokeh",
                                edit.lensBokehBoost * 100f,
                                0f..200f,
                                { v -> viewModel.updateEdit { it.copy(lensBokehBoost = v / 100f) } },
                                onValueChangeStart = startHistory,
                                onValueChangeFinished = { commitHistory("Ubah Kilau Bokeh") },
                                defaultValue = 80f
                            )
                            LrDivider()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("Visualisasi Fokus", color = BearColors.TextPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                                    Text("Oranye = tajam · Ungu = blur", color = BearColors.TextSecondary, fontSize = 10.sp)
                                }
                                Switch(
                                    checked = edit.lensBlur.visualizeDepth,
                                    onCheckedChange = { checked ->
                                        viewModel.updateEdit { it.copy(lensBlur = it.lensBlur.copy(visualizeDepth = checked)) }
                                    },
                                    colors = lrSwitchColors
                                )
                            }
                        }
                    }
                    EditorTab.HEAL -> Isolate {
                        val healModes = HealMode.entries
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LrSubTabRow(
                                tabs = listOf("Kuas", "Ketuk", "Clone"),
                                selectedIndex = healModes.indexOf(state.healMode).coerceAtLeast(0),
                                onSelect = { idx -> viewModel.setHealMode(healModes[idx]) },
                                modifier = Modifier.weight(1f)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (state.canUndoErase && !state.isInpainting) {
                                    Text(
                                        text = "Urungkan",
                                        color = BearColors.TextPrimary,
                                        fontSize = 11.sp,
                                        modifier = Modifier.clickable { viewModel.undoLastErase() }.padding(horizontal = 4.dp, vertical = 2.dp)
                                    )
                                }
                                if (state.canRegenerateErase && !state.isInpainting) {
                                    Text(
                                        text = "Regenerasi",
                                        color = BearColors.PrimaryCyan,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.clickable { viewModel.regenerateLastErase() }.padding(horizontal = 4.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        LrDivider()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (state.aiConfig.mode == AiEngineMode.ONLINE) BearColors.CyanGlow else BearColors.SurfaceElevated)
                                    .border(1.dp, if (state.aiConfig.mode == AiEngineMode.ONLINE) BearColors.PrimaryCyan else BearColors.Border, RoundedCornerShape(6.dp))
                                    .clickable {
                                        val next = if (state.aiConfig.mode == AiEngineMode.ONLINE) AiEngineMode.OFFLINE else AiEngineMode.ONLINE
                                        viewModel.setAiMode(next)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (state.aiConfig.mode == AiEngineMode.ONLINE) "Online FLUX.2" else if (id.web.bearroom.pro.engine.LamaModel.useLama) "Offline LaMa" else "Offline MI-GAN",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (state.aiConfig.mode == AiEngineMode.ONLINE) BearColors.PrimaryCyan else BearColors.TextSecondary
                                )
                            }
                            if (state.healMode != HealMode.CLONE_STAMP) {
                                Text(
                                    text = "Deteksi Pengganggu",
                                    color = BearColors.PrimaryCyan,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(BearColors.SurfaceElevated)
                                        .clickable { viewModel.detectDistractionsForAiErase() }
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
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
                                    "Coret objek lalu angkat jari — ${state.inpaintBackend} menghapus otomatis.",
                                    color = BearColors.TextSecondary,
                                    fontSize = 11.sp
                                )
                            }
                            HealMode.TAP_OBJECT -> {
                                Text(
                                    "Ketuk langsung objek pengganggu di foto (${state.segmentBackend}) untuk menghapus otomatis.",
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
                                        "Sumber siap. Sapu area tujuan untuk menempel piksel.",
                                    color = BearColors.TextSecondary,
                                    fontSize = 11.sp
                                )
                                Text(
                                    text = "Ganti Titik Sumber Clone",
                                    color = BearColors.PrimaryCyan,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(BearColors.SurfaceElevated)
                                        .clickable { viewModel.enableCloneSourcePick() }
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                    EditorTab.TEXT -> Isolate {
                        val layers = edit.textLayers
                        val activeLayer = layers.firstOrNull { it.id == state.activeTextLayerId } ?: layers.firstOrNull()
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Lapisan Teks Bebas", color = BearColors.TextSecondary, fontSize = 11.sp)
                            Button(
                                onClick = { viewModel.addTextLayer() },
                                colors = ButtonDefaults.buttonColors(containerColor = BearColors.PrimaryCyan),
                                shape = RoundedCornerShape(6.dp),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier.height(30.dp)
                            ) {
                                Text("+ Tambah Teks", color = BearColors.Background, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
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
                            LrDivider()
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
                            PrecisionSlider("Opasitas", activeLayer.opacity, 10f..100f, { v -> viewModel.updateTextLayer(activeLayer.id) { it.copy(opacity = v) } }, defaultValue = 95f, unit = "%")
                            PrecisionSlider("Rotasi", activeLayer.rotationDeg, -90f..90f, { v -> viewModel.updateTextLayer(activeLayer.id) { it.copy(rotationDeg = v) } }, unit = "°")
                            LrDivider()
                            PrecisionSlider("Posisi X", activeLayer.x * 100f, 5f..95f, { v -> viewModel.updateTextLayer(activeLayer.id) { it.copy(x = v / 100f) } }, defaultValue = 50f, unit = "%")
                            PrecisionSlider("Posisi Y", activeLayer.y * 100f, 5f..95f, { v -> viewModel.updateTextLayer(activeLayer.id) { it.copy(y = v / 100f) } }, defaultValue = 82f, unit = "%")
                            TextButton(onClick = { viewModel.removeTextLayer(activeLayer.id) }) {
                                Icon(Icons.Outlined.Delete, null, tint = BearColors.Danger, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Hapus Lapisan Teks Ini", color = BearColors.Danger, fontSize = 11.sp)
                            }
                        }
                    }
                    EditorTab.CROP -> Isolate {
                        // Baris 1 (Paling Atas): Pemilihan dimensi / rasio aspek ala Lightroom Mobile
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(top = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AspectRatioOption.entries.forEach { opt ->
                                val sel = edit.crop.aspectRatio == opt
                                Text(
                                    text = opt.label,
                                    color = if (sel) BearColors.Background else BearColors.TextSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (sel) BearColors.PrimaryCyan else BearColors.SurfaceElevated)
                                        .border(
                                            width = 0.8.dp,
                                            color = if (sel) BearColors.PrimaryCyan else BearColors.Border,
                                            shape = RoundedCornerShape(6.dp)
                                        )
                                        .clickable { viewModel.setCropAspectRatio(opt) }
                                        .padding(horizontal = 11.dp, vertical = 5.dp)
                                )
                            }
                        }
                        LrDivider()
                        // Baris 2: Aksi ringkas Potong: Batal | Auto Lurus | Reset | Terapkan
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Batal",
                                color = BearColors.TextSecondary,
                                fontSize = 11.5.sp,
                                modifier = Modifier
                                    .clickable {
                                        viewModel.updateEdit { it.copy(crop = cropBeforeSnapshot) }
                                        zoom = 1f; panX = 0f; panY = 0f
                                        viewModel.setTab(EditorTab.LIGHT)
                                    }
                                    .padding(horizontal = 6.dp, vertical = 6.dp)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "Auto Lurus",
                                    color = BearColors.PrimaryCyan,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(BearColors.SurfaceElevated)
                                        .border(0.8.dp, BearColors.Border, RoundedCornerShape(6.dp))
                                        .clickable { viewModel.autoStraighten() }
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                                Text(
                                    text = "Reset",
                                    color = BearColors.TextSecondary,
                                    fontSize = 11.sp,
                                    modifier = Modifier
                                        .clickable {
                                            viewModel.resetCrop()
                                            zoom = 1f; panX = 0f; panY = 0f
                                        }
                                        .padding(horizontal = 6.dp, vertical = 5.dp)
                                )
                            }
                            Button(
                                onClick = {
                                    cropBeforeEditState?.let { viewModel.commitHistorySnapshot(it, "Potong & Luruskan") }
                                    cropBeforeSnapshot = edit.crop
                                    cropBeforeEditState = null
                                    zoom = 1f; panX = 0f; panY = 0f
                                    viewModel.setTab(EditorTab.LIGHT)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = BearColors.PrimaryCyan),
                                shape = RoundedCornerShape(6.dp),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier.height(30.dp)
                            ) {
                                Text("Terapkan", color = BearColors.Background, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        val cropPctW = ((edit.crop.right - edit.crop.left) * 100f).roundToInt().coerceIn(5, 100)
                        val cropPctH = ((edit.crop.bottom - edit.crop.top) * 100f).roundToInt().coerceIn(5, 100)
                        Text(
                            text = "Cubit untuk zoom · Seret tepi/sudut untuk potong · Area: $cropPctW% × $cropPctH%",
                            color = BearColors.TextSecondary,
                            fontSize = 10.sp
                        )
                        PrecisionSlider("Putar (Luruskan)", edit.crop.rotationDeg, -45f..45f, { v -> viewModel.updateEdit { it.copy(crop = it.crop.copy(rotationDeg = v)) } }, unit = "°", decimals = 1)
                        val cropChipColors = FilterChipDefaults.filterChipColors(
                            containerColor = BearColors.SurfaceElevated,
                            labelColor = BearColors.TextSecondary,
                            selectedContainerColor = BearColors.CyanGlow,
                            selectedLabelColor = BearColors.TextPrimary
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = false,
                                onClick = { viewModel.rotateCrop90(-1) },
                                colors = cropChipColors,
                                leadingIcon = { Icon(Icons.Outlined.RotateLeft, null, tint = BearColors.TextPrimary, modifier = Modifier.size(14.dp)) },
                                label = { Text("-90°", fontSize = 11.sp) }
                            )
                            FilterChip(
                                selected = false,
                                onClick = { viewModel.rotateCrop90(1) },
                                colors = cropChipColors,
                                leadingIcon = { Icon(Icons.Outlined.RotateRight, null, tint = BearColors.TextPrimary, modifier = Modifier.size(14.dp)) },
                                label = { Text("+90°", fontSize = 11.sp) }
                            )
                            FilterChip(
                                selected = edit.crop.flipHorizontal,
                                onClick = { viewModel.toggleFlipHorizontal() },
                                colors = cropChipColors,
                                leadingIcon = { Icon(Icons.Outlined.SwapHoriz, null, tint = if (edit.crop.flipHorizontal) BearColors.PrimaryCyan else BearColors.TextSecondary, modifier = Modifier.size(14.dp)) },
                                label = { Text("Balik H", fontSize = 11.sp) }
                            )
                            FilterChip(
                                selected = edit.crop.flipVertical,
                                onClick = { viewModel.toggleFlipVertical() },
                                colors = cropChipColors,
                                leadingIcon = { Icon(Icons.Outlined.SwapVert, null, tint = if (edit.crop.flipVertical) BearColors.PrimaryCyan else BearColors.TextSecondary, modifier = Modifier.size(14.dp)) },
                                label = { Text("Balik V", fontSize = 11.sp) }
                            )
                        }
                        LrDivider()
                        LrSectionLabel("Perspektif & Geometri")
                        PrecisionSlider("Perspektif Vertikal", edit.crop.perspectiveVertical, -100f..100f, { v -> viewModel.updateEdit { it.copy(crop = it.crop.copy(perspectiveVertical = v)) } })
                        PrecisionSlider("Perspektif Horizontal", edit.crop.perspectiveHorizontal, -100f..100f, { v -> viewModel.updateEdit { it.copy(crop = it.crop.copy(perspectiveHorizontal = v)) } })
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Transform Perspektif 4 Sudut", color = BearColors.TextPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                                Text("Seret 4 titik sudut untuk meluruskan bidang miring", color = BearColors.TextSecondary, fontSize = 10.sp)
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
                    }
                    EditorTab.PRESETS -> Isolate {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Preset Tersedia (${state.presets.size})", color = BearColors.TextSecondary, fontSize = 11.sp)
                            if (onImportXmpPreset != null) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(BearColors.SurfaceElevated)
                                        .clickable { onImportXmpPreset() }
                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Outlined.UploadFile, null, tint = BearColors.PrimaryCyan, modifier = Modifier.size(14.dp))
                                    Text("Impor .xmp", color = BearColors.PrimaryCyan, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                }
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
                        LrDivider()
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            state.presets.forEach { preset ->
                                val isFav = preset.id in state.favoritePresetIds
                                val isSel = preset.id == state.selectedPresetId
                                val thumbBmp by produceState<Bitmap?>(initialValue = null, key1 = state.presetThumbSource, key2 = preset.id) {
                                    val src = state.presetThumbSource
                                    value = if (src != null && !src.isRecycled) {
                                        withContext(Dispatchers.Default) {
                                            ToneCurveMath.renderPresetThumbnail(src, preset.state)
                                        }
                                    } else null
                                }
                                Column(
                                    modifier = Modifier
                                        .width(96.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isSel) BearColors.CyanGlow else BearColors.SurfaceElevated)
                                        .border(1.dp, if (isSel) BearColors.PrimaryCyan else BearColors.Border, RoundedCornerShape(8.dp))
                                        .clickable { viewModel.applyPresetWithIntensity(preset) }
                                        .padding(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(54.dp)
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(BearColors.Background)
                                    ) {
                                        thumbBmp?.takeIf { !it.isRecycled }?.let { bmp ->
                                            Image(
                                                bitmap = bmp.asImageBitmap(),
                                                contentDescription = preset.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                        Icon(
                                            Icons.Outlined.Star,
                                            contentDescription = "Favorit",
                                            tint = if (isFav) BearColors.PrimaryCyan else Color.White.copy(alpha = 0.72f),
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(4.dp)
                                                .size(14.dp)
                                                .clickable { viewModel.toggleFavoritePreset(preset.id) }
                                        )
                                    }
                                    Text(
                                        text = preset.name,
                                        color = if (isSel) BearColors.PrimaryCyan else BearColors.TextPrimary,
                                        fontSize = 10.5.sp,
                                        fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bilah Tab Utama selalu terlihat di bawah; ketuk tab yang sedang aktif untuk minimize/buka drawer di atasnya
        LrDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(BearColors.Background)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            lrTabOrder.forEach { tab ->
                val selected = state.activeTab == tab
                val modified = viewModel.isTabModified(tab, state.activeEdit)
                val icon = when (tab) {
                    EditorTab.PRESETS -> Icons.Outlined.Style
                    EditorTab.CROP -> Icons.Outlined.Crop
                    EditorTab.LIGHT -> Icons.Outlined.WbSunny
                    EditorTab.COLOR -> Icons.Outlined.Palette
                    EditorTab.EFFECTS -> Icons.Outlined.Tune
                    EditorTab.DETAIL -> Icons.Outlined.Details
                    EditorTab.MASKING -> Icons.Outlined.Gradient
                    EditorTab.LENS_BLUR -> Icons.Outlined.BlurOn
                    EditorTab.HEAL -> Icons.Outlined.AutoFixHigh
                    EditorTab.TEXT -> Icons.Outlined.TextFields
                }
                Column(
                    modifier = Modifier
                        .clickable {
                            if (state.activeTab == tab) {
                                // Ketuk tab aktif lagi -> minimize / tampilkan kembali panel alat di atasnya
                                toolsHidden = !toolsHidden
                            } else {
                                if (tab == EditorTab.CROP) {
                                    cropBeforeSnapshot = state.activeEdit.crop
                                    cropBeforeEditState = state.activeEdit
                                    zoom = 1f; panX = 0f; panY = 0f
                                }
                                toolsHidden = false
                                viewModel.setTab(tab)
                            }
                        }
                        .padding(horizontal = 11.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .width(26.dp)
                            .height(2.dp)
                            .background(
                                when {
                                    selected && !toolsHidden -> BearColors.PrimaryCyan
                                    selected && toolsHidden -> BearColors.TextSecondary.copy(alpha = 0.65f)
                                    else -> Color.Transparent
                                }
                            )
                    )
                    Spacer(Modifier.height(6.dp))
                    Box(contentAlignment = Alignment.TopEnd) {
                        Icon(
                            icon,
                            tab.label,
                            modifier = Modifier.size(19.dp),
                            tint = if (selected) BearColors.PrimaryCyan else BearColors.TextSecondary
                        )
                        if (modified && !selected) {
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(RoundedCornerShape(100.dp))
                                    .background(BearColors.PrimaryCyan)
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = tab.label,
                        color = if (selected) BearColors.PrimaryCyan else BearColors.TextSecondary,
                        fontSize = 10.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1
                    )
                    Spacer(Modifier.height(6.dp))
                }
            }
        }
    }

    if (state.showObjectPicker) {
        val opTitle = when (state.pendingMaskOp) {
            MaskOperation.SUBTRACT -> "Kecualikan Area (−)"
            MaskOperation.INTERSECT -> "Irisan Area (∩)"
            MaskOperation.ADD -> "Tambah Mask & Smart Finder (+)"
        }
        AlertDialog(
            onDismissRequest = { viewModel.dismissObjectPicker() },
            containerColor = BearColors.SurfaceElevated,
            title = {
                Text(
                    opTitle,
                    color = BearColors.TextPrimary,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "Mask Manual & Rentang (${state.pendingMaskOp.symbol})",
                        color = BearColors.TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            MaskType.BRUSH to "Kuas",
                            MaskType.RADIAL to "Radial",
                            MaskType.LINEAR to "Linear",
                            MaskType.LUMA_RANGE to "Luma",
                            MaskType.COLOR_RANGE to "Warna"
                        ).forEach { (mType, lbl) ->
                            Text(
                                text = "${state.pendingMaskOp.symbol} $lbl",
                                color = BearColors.TextPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(BearColors.Surface)
                                    .border(0.8.dp, BearColors.Border, RoundedCornerShape(6.dp))
                                    .clickable {
                                        viewModel.addMask(mType, state.pendingMaskOp)
                                        viewModel.dismissObjectPicker()
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                    val isPickerOnline = state.aiConfig.mode == AiEngineMode.ONLINE
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Smart Object Finder",
                            color = BearColors.PrimaryCyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (isPickerOnline) "Online Gemini" else "Offline YOLO",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isPickerOnline) BearColors.PrimaryCyan else BearColors.TextSecondary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isPickerOnline) BearColors.CyanGlow else BearColors.Surface)
                                .border(0.8.dp, if (isPickerOnline) BearColors.PrimaryCyan else BearColors.Border, RoundedCornerShape(6.dp))
                                .clickable {
                                    viewModel.setAiMode(if (isPickerOnline) AiEngineMode.OFFLINE else AiEngineMode.ONLINE)
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = state.smartMaskQuery,
                            onValueChange = { viewModel.setSmartMaskQuery(it) },
                            placeholder = { Text("cth: motor, helm, kabel, tiang", fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = { viewModel.applySmartMaskQuery(state.smartMaskQuery) },
                            enabled = state.smartMaskQuery.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = BearColors.PrimaryCyan),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("Cari", color = BearColors.Background, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Text(
                        "Atau pilih kategori cepat (${state.segmentBackend}):",
                        color = BearColors.TextSecondary,
                        fontSize = 11.sp
                    )
                    DetectedObjectType.entries.forEach { type ->
                        Button(
                            onClick = {
                                if (type == DetectedObjectType.TAP_SELECT) {
                                    viewModel.startMaskTapSelect()
                                } else {
                                    viewModel.applyDetectedObject(type)
                                }
                            },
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
            onPickWatermarkLogo = onPickWatermarkLogo,
            previewBitmap = if (!state.exportBatchMode) (state.currentBitmap ?: state.presetThumbSource) else null,
            sourceWidthPx = if (!state.exportBatchMode) state.activeSourceWidthPx else 0,
            sourceHeightPx = if (!state.exportBatchMode) state.activeSourceHeightPx else 0,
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
            aiConfig = state.aiConfig,
            aiDiagnostics = state.aiDiagnostics,
            onAiConfigChange = viewModel::updateAiConfig,
            onResetAiCooldowns = viewModel::resetAiCooldowns,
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

/**
 * Memisahkan blok UI ke method bytecode tersendiri agar EditorScreen tidak melewati
 * batas 64 KB per method JVM ("Method too large"). Tidak menambah layout apa pun.
 */
@Composable
private fun Isolate(content: @Composable () -> Unit) {
    content()
}

private data class PhotoDisplayRect(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float
) {
    fun toNormX(sx: Float): Float = ((sx - left) / width.coerceAtLeast(1f)).coerceIn(0f, 1f)
    fun toNormY(sy: Float): Float = ((sy - top) / height.coerceAtLeast(1f)).coerceIn(0f, 1f)
    fun toScreenX(nx: Float): Float = left + nx * width
    fun toScreenY(ny: Float): Float = top + ny * height
}

@Composable
private fun LrDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .height(0.8.dp)
            .background(BearColors.Border)
    )
}

@Composable
private fun LrSectionLabel(text: String) {
    Text(
        text = text,
        color = BearColors.TextSecondary,
        fontSize = 10.5.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 2.dp, bottom = 1.dp)
    )
}

@Composable
private fun LrSubTabRow(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        tabs.forEachIndexed { idx, label ->
            val selected = idx == selectedIndex
            Column(
                modifier = Modifier
                    .clickable { onSelect(idx) }
                    .padding(top = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = label,
                    color = if (selected) BearColors.TextPrimary else BearColors.TextSecondary,
                    fontSize = 11.5.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1
                )
                Spacer(Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .width(if (selected) 24.dp else 0.dp)
                        .height(2.dp)
                        .background(if (selected) BearColors.PrimaryCyan else Color.Transparent)
                )
            }
        }
    }
}

@Composable
private fun LrMaskToolCard(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(74.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(BearColors.SurfaceElevated)
            .border(0.8.dp, BearColors.Border, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = BearColors.PrimaryCyan,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = label,
            color = BearColors.TextPrimary,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun LrBokehShapeCard(
    shapeIdx: Int,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strokeColor = if (selected) BearColors.PrimaryCyan else BearColors.TextSecondary
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) BearColors.CyanGlow else BearColors.SurfaceElevated)
            .border(
                width = if (selected) 1.2.dp else 0.8.dp,
                color = if (selected) BearColors.PrimaryCyan else BearColors.Border,
                shape = RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Canvas(modifier = Modifier.size(22.dp)) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val r = size.minDimension * 0.36f
            val sw = 1.6.dp.toPx()
            when (shapeIdx) {
                0 -> drawCircle(color = strokeColor, radius = r, center = Offset(cx, cy), style = Stroke(sw))
                1 -> {
                    val path = Path()
                    for (i in 0 until 6) {
                        val angle = Math.toRadians((i * 60 - 30).toDouble())
                        val px = cx + (kotlin.math.cos(angle) * r).toFloat()
                        val py = cy + (kotlin.math.sin(angle) * r).toFloat()
                        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                    }
                    path.close()
                    drawPath(path = path, color = strokeColor, style = Stroke(sw))
                }
                else -> {
                    drawOval(
                        color = strokeColor,
                        topLeft = Offset(cx - r * 1.15f, cy - r * 0.65f),
                        size = Size(r * 2.3f, r * 1.3f),
                        style = Stroke(sw)
                    )
                    drawCircle(color = strokeColor, radius = r * 0.25f, center = Offset(cx, cy))
                }
            }
        }
        Text(
            text = label,
            color = if (selected) BearColors.TextPrimary else BearColors.TextSecondary,
            fontSize = 10.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1
        )
    }
}
