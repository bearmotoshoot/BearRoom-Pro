package id.web.bearroom.pro.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorSpace
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import id.web.bearroom.pro.data.DetectedObjectType
import id.web.bearroom.pro.data.ColorWheel
import id.web.bearroom.pro.data.CurveMode
import id.web.bearroom.pro.data.EditState
import id.web.bearroom.pro.data.LensBlurMode
import id.web.bearroom.pro.data.MaskOperation
import id.web.bearroom.pro.data.MaskType
import id.web.bearroom.pro.data.ToneCurveState
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.atomic.AtomicReference
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.min

/**
 * OpenGL ES 3.0 Renderer dioptimalkan untuk 120 FPS:
 * - Cache semua uniform location 1× di onSurfaceCreated.
 * - Aspect-safe 90°/180°/270° + fine rotation, flip, & perspective.
 * - Up to 4 simultaneous local masks (Linear, Radial, Luma Range, Color Range, Object/Brush Atlas).
 * - 28-tap Fibonacci Disc Bokeh + Subject Depth Mask di Pass 2.
 */
class GlPhotoRenderer : GLSurfaceView.Renderer {

    @Volatile var editState: EditState = EditState()
    @Volatile var showOriginal: Boolean = false
    @Volatile var splitCompare: Boolean = false
    @Volatile var splitPos: Float = 0.5f
    @Volatile var lutStrength: Float = 0.85f
    @Volatile var showShadowClip: Boolean = false
    @Volatile var showHighlightClip: Boolean = false
    @Volatile var applyCropPreview: Boolean = true
    @Volatile var activeMaskOverlayIndex: Int = -1
    @Volatile var zoom: Float = 1f
    @Volatile var panX: Float = 0f
    @Volatile var panY: Float = 0f

    private class PendingSource(val bitmap: Bitmap, val owned: Boolean)
    private val pendingSource = AtomicReference<PendingSource?>(null)
    @Volatile private var pendingCubeLut: CubeLut? = null
    @Volatile private var clearCubeLutPending: Boolean = false
    @Volatile private var pendingMaskAtlas: Bitmap? = null
    @Volatile private var clearMaskAtlasPending: Boolean = false
    @Volatile private var pendingSubjectMask: Bitmap? = null
    @Volatile private var clearSubjectMaskPending: Boolean = false

    private var hasCubeLut: Boolean = false
    private var hasMaskAtlas: Boolean = false
    private var hasDepthMask: Boolean = false
    private var lastToneCurve: ToneCurveState? = null

    private var imageWidth: Int = 1
    private var imageHeight: Int = 1
    private var viewportWidth: Int = 1
    private var viewportHeight: Int = 1

    private var sourceTexId: Int = 0
    private var curveLutTexId: Int = 0
    private var cubeLutTexId: Int = 0
    private var maskAtlasTexId: Int = 0
    private var depthMaskTextureId: Int = 0
    private var fboId: Int = 0
    private var fboColorTextureId: Int = 0
    private var fboWidth: Int = 0
    private var fboHeight: Int = 0
    private var exportFboId: Int = 0
    private var bokehProgramId: Int = 0
    private var bokehFboId: Int = 0
    private var bokehTexId: Int = 0
    private var bokehWidth: Int = 0
    private var bokehHeight: Int = 0
    private val bokehLoc = HashMap<String, Int>()
    private var maskBounds = floatArrayOf(0f, 0f, 1f, 1f) // kiri, atas, kanan, bawah
    private var exportTexId: Int = 0
    private var exportWidth: Int = 0
    private var exportHeight: Int = 0

    private var progGrade: Int = 0
    private var progFinish: Int = 0
    private var quadVao: Int = 0
    private var quadScreenVao: Int = 0

    // Cached uniform locations (Grade pass)
    private var gZoomPanScale = -1
    private var gPanOffset = -1
    private var gRotationRad = -1
    private var gFlip = -1
    private var gPerspective = -1
    private var gTileUvRect = -1
    private var gSrcAspect = -1
    private var gEffSize = -1
    private var gTexelSize = -1
    private var gShowOriginal = -1
    private var gSplitCompare = -1
    private var gSplitPos = -1
    private var gTexture = -1
    private var gCurveLut = -1
    private var gCubeLut = -1
    private var gMaskTex = -1
    private var gHasMaskTex = -1
    private var gHasCubeLut = -1
    private var gLutStrength = -1
    private var gLensDistortion = -1
    private var gLensVignette = -1
    private var gChromaticAb = -1
    private var gStraightenScale = -1
    private var gExposure = -1
    private var gContrast = -1
    private var gHighlights = -1
    private var gShadows = -1
    private var gWhites = -1
    private var gBlacks = -1
    private var gTemp = -1
    private var gTint = -1
    private var gVibrance = -1
    private var gSaturation = -1
    private var gHsl = -1
    private var gIsBW = -1
    private var gGradeShadows = -1
    private var gGradeMidtones = -1
    private var gGradeHighlights = -1
    private var gGradeGlobal = -1
    private var gGradeBlending = -1
    private var gGradeBalance = -1
    private var gUseQuad = -1
    private var gQuadRow0 = -1
    private var gQuadRow1 = -1
    private var gQuadRow2 = -1
    private var gCalShadowTint = -1
    private var gCalRed = -1
    private var gCalGreen = -1
    private var gCalBlue = -1
    private var gMaskCount = -1
    private var gMaskOverlayIndex = -1
    private var gShowShadowClip = -1
    private var gShowHighlightClip = -1
    private val gMaskGeom = IntArray(4) { -1 }
    private val gMaskParams = IntArray(4) { -1 }
    private val gMaskTone = IntArray(4) { -1 }
    private val gMaskTone2 = IntArray(4) { -1 }
    private val gMaskOp = IntArray(4) { -1 }

    // Cached uniform locations (Finish pass)
    private var fZoomPanScale = -1
    private var fPanOffset = -1
    private var fRotationRad = -1
    private var fFlip = -1
    private var fPerspective = -1
    private var fTileUvRect = -1
    private var fSrcAspect = -1
    private var fEffSize = -1
    private var fStraightenScale = -1
    private var fTexelSize = -1
    private var fFboRect = -1
    private var fShowOriginal = -1
    private var fTexture = -1
    private var fSubjectMaskTex = -1
    private var fHasSubjectMask = -1
    private var fTextureAmt = -1
    private var fClarity = -1
    private var fDehaze = -1
    private var fVignetteAmount = -1
    private var fVignetteMid = -1
    private var fVignetteRound = -1
    private var fVignetteFeather = -1
    private var fVignetteHigh = -1
    private var fGrainAmount = -1
    private var fGrainSize = -1
    private var fGrainRough = -1
    private var fSharpenAmt = -1
    private var fSharpenRadius = -1
    private var fSharpenDetail = -1
    private var fSharpenMask = -1
    private var fNoiseLuma = -1
    private var fNoiseColor = -1
    private var fBlurMode = -1
    private var fBlurAmount = -1
    private var fBokehBoost = -1
    private var fBlurFeather = -1
    private var fFocusCenter = -1
    private var fFocusRadius = -1
    private var fTiltAngleRad = -1
    private var fBokehShape = -1
    private var fVisualizeDepth = -1
    private var fCropViewBounds = -1
    private var fSubjRotRad = -1
    private var fSubjFlip = -1
    private var fSubjPerspective = -1
    private var fSubjSrcAspect = -1
    private var fSubjEffSize = -1
    private var fSubjStraightenScale = -1
    private val quadMatrixCache = android.graphics.Matrix()
    private val quadValuesCache = FloatArray(9)

    // Quad untuk membaca Android Bitmap (v=0 di atas) ke FBO OpenGL (v=0 di bawah) & untuk export glReadPixels
    private val quadCoords = floatArrayOf(
        -1f, -1f, 0f, 1f,
         1f, -1f, 1f, 1f,
        -1f,  1f, 0f, 0f,
         1f,  1f, 1f, 0f
    )

    // Quad tegak lurus untuk menampilkan FBO OpenGL (v=0 di bawah, v=1 di atas) ke layar Android
    private val quadCoordsScreen = floatArrayOf(
        -1f, -1f, 0f, 0f,
         1f, -1f, 1f, 0f,
        -1f,  1f, 0f, 1f,
         1f,  1f, 1f, 1f
    )

    private val lutBytes = ByteArray(256 * 4)
    private val hslBuffer = FloatArray(24)

    fun setBitmap(bitmap: Bitmap, maxSide: Int = 1440) {
        val longSide = maxOf(bitmap.width, bitmap.height)
        val next = if (maxSide > 0 && longSide > maxSide) {
            val scale = maxSide.toFloat() / longSide
            val scaled = Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(1),
                (bitmap.height * scale).toInt().coerceAtLeast(1),
                true
            )
            PendingSource(scaled, owned = scaled !== bitmap)
        } else {
            PendingSource(bitmap, owned = false)
        }
        // Salinan lama yang belum sempat diunggah langsung dibebaskan
        pendingSource.getAndSet(next)?.let { if (it.owned) it.bitmap.recycle() }
    }

    fun setCubeLut(lut: CubeLut?) {
        if (lut == null) {
            pendingCubeLut = null
            clearCubeLutPending = true
        } else {
            pendingCubeLut = lut
            clearCubeLutPending = false
        }
    }

    fun setMaskAtlasBitmap(bitmap: Bitmap?) {
        if (bitmap == null) {
            pendingMaskAtlas = null
            clearMaskAtlasPending = true
        } else {
            pendingMaskAtlas = bitmap
            clearMaskAtlasPending = false
        }
    }

    fun setSubjectMaskBitmap(bitmap: Bitmap?) = updateDepthMask(bitmap)

    /** Mask grayscale dari ObjectSegmenter; diunggah di GL thread oleh flushUploads(). */
    fun updateDepthMask(maskBitmap: Bitmap?) {
        val bitmap = maskBitmap
        if (bitmap == null) {
            pendingSubjectMask = null
            clearSubjectMaskPending = true
        } else {
            pendingSubjectMask = bitmap
            clearSubjectMaskPending = false
        }
    }

    /** Hapus semua objek GPU. Wajib dipanggil di GL thread selagi context masih aktif. */
    fun release() {
        val textures = intArrayOf(
            sourceTexId, curveLutTexId, cubeLutTexId, maskAtlasTexId, depthMaskTextureId,
            fboColorTextureId, exportTexId
        )
        GLES30.glDeleteTextures(textures.size, textures, 0)
        GLES30.glDeleteFramebuffers(2, intArrayOf(fboId, exportFboId), 0)
        GLES30.glDeleteProgram(progGrade)
        GLES30.glDeleteProgram(progFinish)
        releaseBokehFbo()
        GLES30.glDeleteProgram(bokehProgramId)
        bokehProgramId = 0
        sourceTexId = 0; curveLutTexId = 0; cubeLutTexId = 0; maskAtlasTexId = 0; depthMaskTextureId = 0
        fboId = 0; fboColorTextureId = 0; fboWidth = 0; fboHeight = 0
        exportFboId = 0; exportTexId = 0; exportWidth = 0; exportHeight = 0
        progGrade = 0; progFinish = 0
        imageWidth = 1; imageHeight = 1
        hasMaskAtlas = false; hasDepthMask = false; hasCubeLut = false
        pendingSource.getAndSet(null)?.let { if (it.owned) it.bitmap.recycle() }
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glClearColor(0.055f, 0.055f, 0.055f, 1f) // #0E0E0E Neutral Lightroom Charcoal
        progGrade = linkProgram(Shaders.VERTEX_QUAD, Shaders.FRAGMENT_CORE_GRADE)
        progFinish = linkProgram(Shaders.VERTEX_QUAD, Shaders.FRAGMENT_FINISH)
        cacheUniformLocations()
        bokehProgramId = linkProgram(Shaders.LENS_BLUR_VERTEX_SHADER, Shaders.LENS_BLUR_FRAGMENT_SHADER)
        bokehLoc.clear()
        listOf(
            "uTexture", "uDepthMap", "uTexelSize", "uBlurRadius", "uFocalDepth", "uFocusRange",
            "uBokehBoost", "uHasDepthMap", "uGroundY", "uFboRect", "uCropViewBounds", "uFocusCenter",
            "uSubjRotRad", "uSubjFlip", "uSubjPerspective", "uSubjSrcAspect", "uSubjEffSize",
            "uSubjStraightenScale"
        ).forEach { bokehLoc[it] = GLES30.glGetUniformLocation(bokehProgramId, it) }
        bokehFboId = 0; bokehTexId = 0; bokehWidth = 0; bokehHeight = 0
        initQuad()
        sourceTexId = createTexture2D()
        curveLutTexId = createTexture2D()
        cubeLutTexId = createDummyTexture3D()
        maskAtlasTexId = createDummyTexture2D()
        depthMaskTextureId = createDummyTexture2D()
        lastToneCurve = null
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewportWidth = width.coerceAtLeast(1)
        viewportHeight = height.coerceAtLeast(1)
        GLES30.glViewport(0, 0, viewportWidth, viewportHeight)
    }

    /** Mengunggah bitmap yang tertunda tanpa menggambar ke layar (dipakai juga saat ekspor). */
    fun flushUploads() {
        pendingSource.getAndSet(null)?.let { pending ->
            if (!pending.bitmap.isRecycled) {
                uploadSourceBitmap(pending.bitmap)
                if (pending.owned) pending.bitmap.recycle()
            }
        }

        if (clearCubeLutPending) {
            hasCubeLut = false
            clearCubeLutPending = false
        }
        pendingCubeLut?.let { lut ->
            uploadCubeLut3D(lut)
            hasCubeLut = true
            pendingCubeLut = null
        }

        if (clearMaskAtlasPending) {
            hasMaskAtlas = false
            clearMaskAtlasPending = false
        }
        pendingMaskAtlas?.let { mBmp ->
            if (!mBmp.isRecycled) {
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, maskAtlasTexId)
                GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, mBmp, 0)
                hasMaskAtlas = true
            }
            pendingMaskAtlas = null
        }

        if (clearSubjectMaskPending) {
            hasDepthMask = false
            clearSubjectMaskPending = false
        }
        pendingSubjectMask?.let { sBmp ->
            if (!sBmp.isRecycled) {
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, depthMaskTextureId)
                GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, sBmp, 0)
                maskBounds = findBounds(sBmp)
                hasDepthMask = true
            }
            pendingSubjectMask = null
        }
    }

    override fun onDrawFrame(gl: GL10?) {
        flushUploads()

        if (sourceTexId == 0 || imageWidth <= 1 && imageHeight <= 1) {
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
            return
        }

        val state = editState
        val oddTurns = ((state.crop.quarterTurns % 2) + 2) % 2 == 1
        val effW = (if (oddTurns) imageHeight else imageWidth).coerceAtLeast(1)
        val effH = (if (oddTurns) imageWidth else imageHeight).coerceAtLeast(1)
        setupFbo(effW, effH)

        if (state.toneCurve != lastToneCurve) {
            uploadToneCurveLut(state)
            lastToneCurve = state.toneCurve
        }

        // PASS 1: Grading + 3D LUT + Masks + Rotation into FBO (effective rotated dimensions)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboId)
        GLES30.glViewport(0, 0, fboWidth, fboHeight)
        GLES30.glUseProgram(progGrade)
        bindGradeUniforms(state, floatArrayOf(0f, 0f, 1f, 1f), 1f, 1f, 0f, 0f)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, sourceTexId)
        GLES30.glUniform1i(gTexture, 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, curveLutTexId)
        GLES30.glUniform1i(gCurveLut, 1)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE2)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, cubeLutTexId)
        GLES30.glUniform1i(gCubeLut, 2)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE3)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, maskAtlasTexId)
        GLES30.glUniform1i(gMaskTex, 3)
        drawQuad()

        // PASS Bokeh (hanya bila aktif), lalu finishing
        val finishInput = if (state.lensBlurRadius > 0.1f && !showOriginal) {
            val cr0 = state.crop
            val cropOn = applyCropPreview && (cr0.left > 0.001f || cr0.top > 0.001f || cr0.right < 0.999f || cr0.bottom < 0.999f)
            val view = if (cropOn) floatArrayOf(cr0.left, cr0.top, (cr0.right - cr0.left).coerceAtLeast(0.01f), (cr0.bottom - cr0.top).coerceAtLeast(0.01f))
            else floatArrayOf(0f, 0f, 1f, 1f)
            renderBokeh(state, floatArrayOf(0f, 0f, 1f, 1f), view, effW)
        } else {
            releaseBokehFbo()
            fboColorTextureId
        }

        // PASS 2: Detail, Clarity, Dehaze, Lens Blur, Vignette, Grain & Dithering to Screen
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glViewport(0, 0, viewportWidth, viewportHeight)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)

        val c = state.crop
        val hasCropRect = applyCropPreview && (c.left > 0.001f || c.top > 0.001f || c.right < 0.999f || c.bottom < 0.999f)
        val cl = if (hasCropRect) c.left.coerceIn(0f, 0.95f) else 0f
        val ct = if (hasCropRect) c.top.coerceIn(0f, 0.95f) else 0f
        val cr = if (hasCropRect) c.right.coerceIn(cl + 0.05f, 1f) else 1f
        val cb = if (hasCropRect) c.bottom.coerceIn(ct + 0.05f, 1f) else 1f
        val cropEffW = (effW * (cr - cl)).coerceAtLeast(1f)
        val cropEffH = (effH * (cb - ct)).coerceAtLeast(1f)

        val imgAspect = cropEffW / cropEffH
        val viewAspect = viewportWidth.toFloat() / viewportHeight.toFloat()
        val fitX = min(1f, imgAspect / viewAspect)
        val fitY = min(1f, viewAspect / imgAspect)

        // fboColorTextureId disimpan bottom-up (v=0 bawah, v=1 atas), sedangkan crop top/bottom top-down
        val finishTileRect = if (hasCropRect) floatArrayOf(cl, 1f - cb, cr, 1f - ct) else floatArrayOf(0f, 0f, 1f, 1f)
        val cropViewBounds = floatArrayOf(cl, ct, (cr - cl).coerceAtLeast(0.01f), (cb - ct).coerceAtLeast(0.01f))

        GLES30.glUseProgram(progFinish)
        bindFinishUniforms(state, fitX * zoom, fitY * zoom, panX, panY, finishTileRect, cropViewBounds)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, finishInput)
        GLES30.glUniform1i(fTexture, 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, depthMaskTextureId)
        GLES30.glUniform1i(fSubjectMaskTex, 1)
        drawScreenQuad()
    }

    fun renderTileToPixels(
        state: EditState,
        tileU0: Float, tileV0: Float, tileU1: Float, tileV1: Float,
        tileWidth: Int, tileHeight: Int,
        cropViewBounds: FloatArray = floatArrayOf(0f, 0f, 1f, 1f)
    ): IntArray {
        val outBuf = ByteBuffer.allocateDirect(tileWidth * tileHeight * 4).order(ByteOrder.nativeOrder())
        setupFbo(tileWidth, tileHeight)
        if (state.toneCurve != lastToneCurve) {
            uploadToneCurveLut(state)
            lastToneCurve = state.toneCurve
        }

        val prevSplit = splitCompare
        splitCompare = false

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboId)
        GLES30.glViewport(0, 0, tileWidth, tileHeight)
        GLES30.glUseProgram(progGrade)
        bindGradeUniforms(state, floatArrayOf(tileU0, tileV0, tileU1, tileV1), 1f, 1f, 0f, 0f)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, sourceTexId)
        GLES30.glUniform1i(gTexture, 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, curveLutTexId)
        GLES30.glUniform1i(gCurveLut, 1)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE2)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, cubeLutTexId)
        GLES30.glUniform1i(gCubeLut, 2)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE3)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, maskAtlasTexId)
        GLES30.glUniform1i(gMaskTex, 3)
        drawQuad()

        // imageWidth di sini sudah berorientasi benar (rotasi diterapkan sebelum ekspor)
        val finishInput = if (state.lensBlurRadius > 0.1f) {
            renderBokeh(state, floatArrayOf(tileU0, tileV0, tileU1, tileV1), cropViewBounds, imageWidth)
        } else fboColorTextureId

        ensureExportFbo(tileWidth, tileHeight)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, exportFboId)
        GLES30.glViewport(0, 0, tileWidth, tileHeight)
        GLES30.glUseProgram(progFinish)
        val rect = floatArrayOf(tileU0, tileV0, tileU1, tileV1)
        bindFinishUniforms(state, 1f, 1f, 0f, 0f, tileRect = rect, cropViewBounds = cropViewBounds, fboRect = rect)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, finishInput)
        GLES30.glUniform1i(fTexture, 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, depthMaskTextureId)
        GLES30.glUniform1i(fSubjectMaskTex, 1)
        drawQuad()

        GLES30.glReadPixels(0, 0, tileWidth, tileHeight, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, outBuf)
        splitCompare = prevSplit

        val ints = IntArray(tileWidth * tileHeight)
        outBuf.asIntBuffer().get(ints)
        for (i in ints.indices) {
            val px = ints[i]
            val r = px and 0xFF
            val g = (px ushr 8) and 0xFF
            val b = (px ushr 16) and 0xFF
            val a = (px ushr 24) and 0xFF
            ints[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
        }
        return ints
    }

    private fun cacheUniformLocations() {
        val g = progGrade
        gZoomPanScale = GLES30.glGetUniformLocation(g, "uZoomPanScale")
        gPanOffset = GLES30.glGetUniformLocation(g, "uPanOffset")
        gRotationRad = GLES30.glGetUniformLocation(g, "uRotationRad")
        gFlip = GLES30.glGetUniformLocation(g, "uFlip")
        gPerspective = GLES30.glGetUniformLocation(g, "uPerspective")
        gTileUvRect = GLES30.glGetUniformLocation(g, "uTileUvRect")
        gSrcAspect = GLES30.glGetUniformLocation(g, "uSrcAspect")
        gEffSize = GLES30.glGetUniformLocation(g, "uEffSize")
        gStraightenScale = GLES30.glGetUniformLocation(g, "uStraightenScale")
        gTexelSize = GLES30.glGetUniformLocation(g, "uTexelSize")
        gShowOriginal = GLES30.glGetUniformLocation(g, "uShowOriginal")
        gSplitCompare = GLES30.glGetUniformLocation(g, "uSplitCompare")
        gSplitPos = GLES30.glGetUniformLocation(g, "uSplitPos")
        gTexture = GLES30.glGetUniformLocation(g, "uTexture")
        gCurveLut = GLES30.glGetUniformLocation(g, "uCurveLut")
        gCubeLut = GLES30.glGetUniformLocation(g, "uCubeLut")
        gMaskTex = GLES30.glGetUniformLocation(g, "uMaskTex")
        gHasMaskTex = GLES30.glGetUniformLocation(g, "uHasMaskTex")
        gHasCubeLut = GLES30.glGetUniformLocation(g, "uHasCubeLut")
        gLutStrength = GLES30.glGetUniformLocation(g, "uLutStrength")
        gLensDistortion = GLES30.glGetUniformLocation(g, "uLensDistortion")
        gLensVignette = GLES30.glGetUniformLocation(g, "uLensVignette")
        gChromaticAb = GLES30.glGetUniformLocation(g, "uChromaticAb")
        gExposure = GLES30.glGetUniformLocation(g, "uExposure")
        gContrast = GLES30.glGetUniformLocation(g, "uContrast")
        gHighlights = GLES30.glGetUniformLocation(g, "uHighlights")
        gShadows = GLES30.glGetUniformLocation(g, "uShadows")
        gWhites = GLES30.glGetUniformLocation(g, "uWhites")
        gBlacks = GLES30.glGetUniformLocation(g, "uBlacks")
        gTemp = GLES30.glGetUniformLocation(g, "uTemp")
        gTint = GLES30.glGetUniformLocation(g, "uTint")
        gVibrance = GLES30.glGetUniformLocation(g, "uVibrance")
        gSaturation = GLES30.glGetUniformLocation(g, "uSaturation")
        gHsl = GLES30.glGetUniformLocation(g, "uHsl")
        gIsBW = GLES30.glGetUniformLocation(g, "uIsBW")
        gGradeShadows = GLES30.glGetUniformLocation(g, "uGradeShadows")
        gGradeMidtones = GLES30.glGetUniformLocation(g, "uGradeMidtones")
        gGradeHighlights = GLES30.glGetUniformLocation(g, "uGradeHighlights")
        gGradeGlobal = GLES30.glGetUniformLocation(g, "uGradeGlobal")
        gGradeBlending = GLES30.glGetUniformLocation(g, "uGradeBlending")
        gGradeBalance = GLES30.glGetUniformLocation(g, "uGradeBalance")
        gUseQuad = GLES30.glGetUniformLocation(g, "uUseQuad")
        gQuadRow0 = GLES30.glGetUniformLocation(g, "uQuadRow0")
        gQuadRow1 = GLES30.glGetUniformLocation(g, "uQuadRow1")
        gQuadRow2 = GLES30.glGetUniformLocation(g, "uQuadRow2")
        gCalShadowTint = GLES30.glGetUniformLocation(g, "uCalShadowTint")
        gCalRed = GLES30.glGetUniformLocation(g, "uCalRed")
        gCalGreen = GLES30.glGetUniformLocation(g, "uCalGreen")
        gCalBlue = GLES30.glGetUniformLocation(g, "uCalBlue")
        gMaskCount = GLES30.glGetUniformLocation(g, "uMaskCount")
        gMaskOverlayIndex = GLES30.glGetUniformLocation(g, "uMaskOverlayIndex")
        gShowShadowClip = GLES30.glGetUniformLocation(g, "uShowShadowClip")
        gShowHighlightClip = GLES30.glGetUniformLocation(g, "uShowHighlightClip")
        for (i in 0 until 4) {
            gMaskGeom[i] = GLES30.glGetUniformLocation(g, "uMaskGeom[$i]")
            gMaskParams[i] = GLES30.glGetUniformLocation(g, "uMaskParams[$i]")
            gMaskTone[i] = GLES30.glGetUniformLocation(g, "uMaskTone[$i]")
            gMaskTone2[i] = GLES30.glGetUniformLocation(g, "uMaskTone2[$i]")
            gMaskOp[i] = GLES30.glGetUniformLocation(g, "uMaskOp[$i]")
        }

        val f = progFinish
        fZoomPanScale = GLES30.glGetUniformLocation(f, "uZoomPanScale")
        fPanOffset = GLES30.glGetUniformLocation(f, "uPanOffset")
        fRotationRad = GLES30.glGetUniformLocation(f, "uRotationRad")
        fFlip = GLES30.glGetUniformLocation(f, "uFlip")
        fPerspective = GLES30.glGetUniformLocation(f, "uPerspective")
        fTileUvRect = GLES30.glGetUniformLocation(f, "uTileUvRect")
        fSrcAspect = GLES30.glGetUniformLocation(f, "uSrcAspect")
        fEffSize = GLES30.glGetUniformLocation(f, "uEffSize")
        fStraightenScale = GLES30.glGetUniformLocation(f, "uStraightenScale")
        fTexelSize = GLES30.glGetUniformLocation(f, "uTexelSize")
        fFboRect = GLES30.glGetUniformLocation(f, "uFboRect")
        fShowOriginal = GLES30.glGetUniformLocation(f, "uShowOriginal")
        fTexture = GLES30.glGetUniformLocation(f, "uTexture")
        fSubjectMaskTex = GLES30.glGetUniformLocation(f, "uSubjectMaskTex")
        fHasSubjectMask = GLES30.glGetUniformLocation(f, "uHasSubjectMask")
        fTextureAmt = GLES30.glGetUniformLocation(f, "uTextureAmt")
        fClarity = GLES30.glGetUniformLocation(f, "uClarity")
        fDehaze = GLES30.glGetUniformLocation(f, "uDehaze")
        fVignetteAmount = GLES30.glGetUniformLocation(f, "uVignetteAmount")
        fVignetteMid = GLES30.glGetUniformLocation(f, "uVignetteMid")
        fVignetteRound = GLES30.glGetUniformLocation(f, "uVignetteRound")
        fVignetteFeather = GLES30.glGetUniformLocation(f, "uVignetteFeather")
        fVignetteHigh = GLES30.glGetUniformLocation(f, "uVignetteHigh")
        fGrainAmount = GLES30.glGetUniformLocation(f, "uGrainAmount")
        fGrainSize = GLES30.glGetUniformLocation(f, "uGrainSize")
        fGrainRough = GLES30.glGetUniformLocation(f, "uGrainRough")
        fSharpenAmt = GLES30.glGetUniformLocation(f, "uSharpenAmt")
        fSharpenRadius = GLES30.glGetUniformLocation(f, "uSharpenRadius")
        fSharpenDetail = GLES30.glGetUniformLocation(f, "uSharpenDetail")
        fSharpenMask = GLES30.glGetUniformLocation(f, "uSharpenMask")
        fNoiseLuma = GLES30.glGetUniformLocation(f, "uNoiseLuma")
        fNoiseColor = GLES30.glGetUniformLocation(f, "uNoiseColor")
        fBlurMode = GLES30.glGetUniformLocation(f, "uBlurMode")
        fBlurAmount = GLES30.glGetUniformLocation(f, "uBlurAmount")
        fBokehBoost = GLES30.glGetUniformLocation(f, "uBokehBoost")
        fBlurFeather = GLES30.glGetUniformLocation(f, "uBlurFeather")
        fFocusCenter = GLES30.glGetUniformLocation(f, "uFocusCenter")
        fFocusRadius = GLES30.glGetUniformLocation(f, "uFocusRadius")
        fTiltAngleRad = GLES30.glGetUniformLocation(f, "uTiltAngleRad")
        fBokehShape = GLES30.glGetUniformLocation(f, "uBokehShape")
        fVisualizeDepth = GLES30.glGetUniformLocation(f, "uVisualizeDepth")
        fCropViewBounds = GLES30.glGetUniformLocation(f, "uCropViewBounds")
        fSubjRotRad = GLES30.glGetUniformLocation(f, "uSubjRotRad")
        fSubjFlip = GLES30.glGetUniformLocation(f, "uSubjFlip")
        fSubjPerspective = GLES30.glGetUniformLocation(f, "uSubjPerspective")
        fSubjSrcAspect = GLES30.glGetUniformLocation(f, "uSubjSrcAspect")
        fSubjEffSize = GLES30.glGetUniformLocation(f, "uSubjEffSize")
        fSubjStraightenScale = GLES30.glGetUniformLocation(f, "uSubjStraightenScale")
    }

    private fun computeAutoStraightenScale(rotationDeg: Float, effAspect: Float): Float {
        val absDeg = kotlin.math.abs(rotationDeg)
        if (absDeg < 0.05f) return 1f
        val rad = Math.toRadians(absDeg.toDouble())
        val c = kotlin.math.cos(rad).toFloat()
        val s = kotlin.math.sin(rad).toFloat()
        val r = effAspect.coerceIn(0.2f, 5f)
        val factor = maxOf(c + s / r, c + s * r).coerceAtLeast(1f)
        return (1f / factor).coerceIn(0.25f, 1f)
    }

    private fun bindGradeUniforms(
        state: EditState,
        tileRect: FloatArray,
        scaleX: Float, scaleY: Float,
        offX: Float, offY: Float
    ) {
        val srcAspect = imageWidth.toFloat() / imageHeight.toFloat().coerceAtLeast(1f)
        val oddTurns = ((state.crop.quarterTurns % 2) + 2) % 2 == 1
        val effAspect = if (oddTurns) (1f / srcAspect).coerceIn(0.2f, 5f) else srcAspect
        val totalDeg = state.crop.quarterTurns * 90.0 + state.crop.rotationDeg.toDouble()
        val straightenScale = if (state.crop.useQuadTransform) 1f else computeAutoStraightenScale(state.crop.rotationDeg, effAspect)

        GLES30.glUniform2f(gZoomPanScale, scaleX, scaleY)
        GLES30.glUniform2f(gPanOffset, offX, offY)
        GLES30.glUniform1f(gRotationRad, Math.toRadians(totalDeg).toFloat())
        GLES30.glUniform2f(gFlip, if (state.crop.flipHorizontal) -1f else 1f, if (state.crop.flipVertical) -1f else 1f)
        GLES30.glUniform2f(gPerspective, state.crop.perspectiveVertical / 100f, state.crop.perspectiveHorizontal / 100f)
        GLES30.glUniform4f(gTileUvRect, tileRect[0], tileRect[1], tileRect[2], tileRect[3])
        GLES30.glUniform1f(gSrcAspect, srcAspect)
        if (oddTurns) {
            GLES30.glUniform2f(gEffSize, 1f, srcAspect)
        } else {
            GLES30.glUniform2f(gEffSize, srcAspect, 1f)
        }
        GLES30.glUniform1f(gStraightenScale, straightenScale)
        GLES30.glUniform2f(gTexelSize, 1f / imageWidth.coerceAtLeast(1), 1f / imageHeight.coerceAtLeast(1))
        GLES30.glUniform1i(gShowOriginal, if (showOriginal) 1 else 0)
        GLES30.glUniform1i(gSplitCompare, if (splitCompare) 1 else 0)
        GLES30.glUniform1f(gSplitPos, splitPos.coerceIn(0f, 1f))
        GLES30.glUniform1i(gHasCubeLut, if (hasCubeLut) 1 else 0)
        GLES30.glUniform1i(gHasMaskTex, if (hasMaskAtlas) 1 else 0)
        GLES30.glUniform1f(gLutStrength, lutStrength.coerceIn(0f, 1f))

        GLES30.glUniform1f(gLensDistortion, state.lensDistortion / 100f)
        GLES30.glUniform1f(gLensVignette, state.lensVignette / 100f)
        GLES30.glUniform1i(gChromaticAb, if (state.chromaticAberration) 1 else 0)

        GLES30.glUniform1f(gExposure, state.exposure)
        GLES30.glUniform1f(gContrast, state.contrast / 100f)
        GLES30.glUniform1f(gHighlights, state.highlights / 100f)
        GLES30.glUniform1f(gShadows, state.shadows / 100f)
        GLES30.glUniform1f(gWhites, state.whites / 100f)
        GLES30.glUniform1f(gBlacks, state.blacks / 100f)

        GLES30.glUniform1f(gTemp, state.temp / 100f)
        GLES30.glUniform1f(gTint, state.tint / 100f)
        GLES30.glUniform1f(gVibrance, state.vibrance / 100f)
        GLES30.glUniform1f(gSaturation, state.saturation / 100f)

        state.colorMixer.asArray().forEachIndexed { idx, ch ->
            hslBuffer[idx * 3] = ch.hue / 100f
            hslBuffer[idx * 3 + 1] = ch.saturation / 100f
            hslBuffer[idx * 3 + 2] = ch.luminance / 100f
        }
        GLES30.glUniform3fv(gHsl, 8, hslBuffer, 0)
        GLES30.glUniform1i(gIsBW, if (state.colorMixer.isBlackAndWhite) 1 else 0)

        val sh = wheelToRgb(state.colorGrading.shadows)
        val md = wheelToRgb(state.colorGrading.midtones)
        val hi = wheelToRgb(state.colorGrading.highlights)
        val gl = wheelToRgb(state.colorGrading.global)
        GLES30.glUniform4f(gGradeShadows, sh[0], sh[1], sh[2], state.colorGrading.shadows.luminance / 100f)
        GLES30.glUniform4f(gGradeMidtones, md[0], md[1], md[2], state.colorGrading.midtones.luminance / 100f)
        GLES30.glUniform4f(gGradeHighlights, hi[0], hi[1], hi[2], state.colorGrading.highlights.luminance / 100f)
        GLES30.glUniform4f(gGradeGlobal, gl[0], gl[1], gl[2], state.colorGrading.global.luminance / 100f)
        GLES30.glUniform1f(gGradeBlending, state.colorGrading.blending / 100f)
        GLES30.glUniform1f(gGradeBalance, state.colorGrading.balance / 100f)

        val useQuad = state.crop.useQuadTransform
        GLES30.glUniform1i(gUseQuad, if (useQuad) 1 else 0)
        if (useQuad) {
            val q = state.crop.quad
            val dstPts = floatArrayOf(q.tlX, q.tlY, q.trX, q.trY, q.brX, q.brY, q.blX, q.blY)
            val srcPts = floatArrayOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f)
            if (quadMatrixCache.setPolyToPoly(dstPts, 0, srcPts, 0, 4)) {
                quadMatrixCache.getValues(quadValuesCache)
                GLES30.glUniform3f(gQuadRow0, quadValuesCache[0], quadValuesCache[1], quadValuesCache[2])
                GLES30.glUniform3f(gQuadRow1, quadValuesCache[3], quadValuesCache[4], quadValuesCache[5])
                GLES30.glUniform3f(gQuadRow2, quadValuesCache[6], quadValuesCache[7], quadValuesCache[8])
            } else {
                GLES30.glUniform3f(gQuadRow0, 1f, 0f, 0f)
                GLES30.glUniform3f(gQuadRow1, 0f, 1f, 0f)
                GLES30.glUniform3f(gQuadRow2, 0f, 0f, 1f)
            }
        }
        val cal = state.colorCalibration
        GLES30.glUniform1f(gCalShadowTint, cal.shadowTint / 100f)
        GLES30.glUniform2f(gCalRed, cal.redHue / 100f, cal.redSat / 100f)
        GLES30.glUniform2f(gCalGreen, cal.greenHue / 100f, cal.greenSat / 100f)
        GLES30.glUniform2f(gCalBlue, cal.blueHue / 100f, cal.blueSat / 100f)

        val visibleMasks = state.masks.filter { it.visible }.take(4)
        GLES30.glUniform1i(gMaskCount, visibleMasks.size)
        val activeVisibleIdx = if (activeMaskOverlayIndex >= 0) {
            val activeId = state.masks.getOrNull(activeMaskOverlayIndex)?.id
            visibleMasks.indexOfFirst { it.id == activeId }
        } else -1
        GLES30.glUniform1i(gMaskOverlayIndex, activeVisibleIdx)
        GLES30.glUniform1i(gShowShadowClip, if (showShadowClip) 1 else 0)
        GLES30.glUniform1i(gShowHighlightClip, if (showHighlightClip) 1 else 0)
        var nextTexSlot = 0
        visibleMasks.forEachIndexed { i, m ->
            val invFlag = if (m.inverted) 1f else 0f
            val featherNorm = (m.feather / 100f).coerceIn(0f, 1f)
            when (m.type) {
                MaskType.LINEAR -> {
                    GLES30.glUniform4f(gMaskGeom[i], m.startX, m.startY, m.endX, m.endY)
                    GLES30.glUniform4f(gMaskParams[i], 1f, featherNorm, invFlag, 0f)
                }
                MaskType.RADIAL -> {
                    GLES30.glUniform4f(gMaskGeom[i], m.centerX, m.centerY, m.radiusX, m.radiusY)
                    GLES30.glUniform4f(gMaskParams[i], 2f, featherNorm, invFlag, Math.toRadians(m.rotationDeg.toDouble()).toFloat())
                }
                MaskType.LUMA_RANGE -> {
                    GLES30.glUniform4f(gMaskGeom[i], m.lumaMin.coerceIn(0f, 1f), m.lumaMax.coerceIn(0f, 1f), 0f, 0f)
                    GLES30.glUniform4f(gMaskParams[i], 3f, featherNorm, invFlag, 0f)
                }
                MaskType.COLOR_RANGE -> {
                    GLES30.glUniform4f(gMaskGeom[i], (m.colorHue / 360f).coerceIn(0f, 1f), (m.colorRange / 360f).coerceIn(0.02f, 0.45f), 0.14f, 0f)
                    GLES30.glUniform4f(gMaskParams[i], 4f, featherNorm, invFlag, 0f)
                }
                MaskType.OBJECT, MaskType.BRUSH -> {
                    GLES30.glUniform4f(gMaskGeom[i], m.centerX, m.centerY, m.radiusX, m.radiusY)
                    val slot = nextTexSlot++
                    val modeCode = if (hasMaskAtlas && slot < 3) (5f + slot) else 0f // OBJECT/BRUSH hanya dari uMaskAtlas, tanpa bentuk oval
                    GLES30.glUniform4f(gMaskParams[i], modeCode, featherNorm, invFlag, 0f)
                }
            }
            val opCode = when (m.operation) {
                MaskOperation.ADD -> 1f
                MaskOperation.SUBTRACT -> -1f
                MaskOperation.INTERSECT -> 2f
            }
            GLES30.glUniform1f(gMaskOp[i], opCode)
            GLES30.glUniform4f(
                gMaskTone[i],
                m.adjustments.exposure / 2f,
                m.adjustments.contrast / 100f,
                m.adjustments.saturation / 100f,
                m.adjustments.temp / 100f
            )
            GLES30.glUniform4f(
                gMaskTone2[i],
                m.adjustments.highlights / 100f,
                m.adjustments.shadows / 100f,
                m.adjustments.tint / 100f,
                m.adjustments.hue / 100f
            )
        }
    }

    private fun bindFinishUniforms(
        state: EditState,
        scaleX: Float, scaleY: Float,
        offX: Float, offY: Float,
        tileRect: FloatArray = floatArrayOf(0f, 0f, 1f, 1f),
        cropViewBounds: FloatArray = floatArrayOf(0f, 0f, 1f, 1f),
        fboRect: FloatArray = floatArrayOf(0f, 0f, 1f, 1f)
    ) {
        GLES30.glUniform2f(fZoomPanScale, scaleX, scaleY)
        GLES30.glUniform2f(fPanOffset, offX, offY)
        GLES30.glUniform1f(fRotationRad, 0f)
        GLES30.glUniform2f(fFlip, 1f, 1f)
        GLES30.glUniform2f(fPerspective, 0f, 0f)
        GLES30.glUniform4f(fTileUvRect, tileRect[0], tileRect[1], tileRect[2], tileRect[3])
        GLES30.glUniform1f(fSrcAspect, 1f)
        GLES30.glUniform2f(fEffSize, 1f, 1f)
        GLES30.glUniform1f(fStraightenScale, 1f)
        val rectW = fboRect[2] - fboRect[0]
        val rectH = fboRect[3] - fboRect[1]
        GLES30.glUniform2f(fTexelSize, rectW / fboWidth.coerceAtLeast(1), rectH / fboHeight.coerceAtLeast(1))
        GLES30.glUniform4f(fFboRect, fboRect[0], fboRect[1], rectW, rectH)
        GLES30.glUniform1i(fShowOriginal, if (showOriginal) 1 else 0)
        GLES30.glUniform1i(fHasSubjectMask, if (hasDepthMask) 1 else 0)

        val srcAspect = imageWidth.toFloat() / imageHeight.toFloat().coerceAtLeast(1f)
        val oddTurns = ((state.crop.quarterTurns % 2) + 2) % 2 == 1
        val effAspect = if (oddTurns) (1f / srcAspect).coerceIn(0.2f, 5f) else srcAspect
        val totalDeg = state.crop.quarterTurns * 90.0 + state.crop.rotationDeg.toDouble()
        val straightenScale = if (state.crop.useQuadTransform) 1f else computeAutoStraightenScale(state.crop.rotationDeg, effAspect)
        GLES30.glUniform4f(fCropViewBounds, cropViewBounds[0], cropViewBounds[1], cropViewBounds[2], cropViewBounds[3])
        GLES30.glUniform1f(fSubjRotRad, Math.toRadians(totalDeg).toFloat())
        GLES30.glUniform2f(fSubjFlip, if (state.crop.flipHorizontal) -1f else 1f, if (state.crop.flipVertical) -1f else 1f)
        GLES30.glUniform2f(fSubjPerspective, state.crop.perspectiveVertical / 100f, state.crop.perspectiveHorizontal / 100f)
        GLES30.glUniform1f(fSubjSrcAspect, srcAspect)
        if (oddTurns) GLES30.glUniform2f(fSubjEffSize, 1f, srcAspect) else GLES30.glUniform2f(fSubjEffSize, srcAspect, 1f)
        GLES30.glUniform1f(fSubjStraightenScale, straightenScale)

        GLES30.glUniform1f(fTextureAmt, state.texture / 100f)
        GLES30.glUniform1f(fClarity, state.clarity / 100f)
        GLES30.glUniform1f(fDehaze, state.dehaze / 100f)
        GLES30.glUniform1f(fVignetteAmount, state.vignetteAmount / 100f)
        GLES30.glUniform1f(fVignetteMid, state.vignetteMidpoint / 100f)
        GLES30.glUniform1f(fVignetteRound, state.vignetteRoundness / 100f)
        GLES30.glUniform1f(fVignetteFeather, state.vignetteFeather / 100f)
        GLES30.glUniform1f(fVignetteHigh, state.vignetteHighlights / 100f)
        GLES30.glUniform1f(fGrainAmount, state.grainAmount / 100f)
        GLES30.glUniform1f(fGrainSize, state.grainSize / 100f)
        GLES30.glUniform1f(fGrainRough, state.grainRoughness / 100f)

        GLES30.glUniform1f(fSharpenAmt, state.sharpenAmount / 100f)
        GLES30.glUniform1f(fSharpenRadius, state.sharpenRadius)
        GLES30.glUniform1f(fSharpenDetail, state.sharpenDetail / 100f)
        GLES30.glUniform1f(fSharpenMask, state.sharpenMasking / 100f)
        GLES30.glUniform1f(fNoiseLuma, state.noiseLuminance / 100f)
        GLES30.glUniform1f(fNoiseColor, state.noiseColor / 100f)

        // Blur lama dinonaktifkan; efek blur hanya dari Radius Bokeh
        val blurMode = 0
        GLES30.glUniform1i(fBlurMode, blurMode)
        GLES30.glUniform1f(fBlurAmount, state.lensBlur.amount / 100f)
        GLES30.glUniform1f(fBokehBoost, state.lensBlur.bokehBoost / 100f)
        GLES30.glUniform1f(fBlurFeather, state.lensBlur.feather / 100f)
        GLES30.glUniform2f(fFocusCenter, state.lensBlur.focusX, state.lensBlur.focusY)
        GLES30.glUniform2f(fFocusRadius, state.lensBlur.focusRadiusX, state.lensBlur.focusRadiusY)
        GLES30.glUniform1f(fTiltAngleRad, Math.toRadians(state.lensBlur.tiltAngleDeg.toDouble()).toFloat())
        GLES30.glUniform1i(fBokehShape, state.lensBlur.bokehShape)
        GLES30.glUniform1i(fVisualizeDepth, if (state.lensBlur.visualizeDepth) 1 else 0)
    }

    private fun wheelToRgb(w: ColorWheel): FloatArray {
        val sat = (w.saturation / 100f).coerceIn(0f, 1f)
        val rad = Math.toRadians(w.hue.toDouble())
        val r = (cos(rad) * sat).toFloat()
        val g = (cos(rad - 2.0 * Math.PI / 3.0) * sat).toFloat()
        val b = (cos(rad + 2.0 * Math.PI / 3.0) * sat).toFloat()
        return floatArrayOf(r, g, b)
    }

    private fun uploadToneCurveLut(state: EditState) {
        val parametric = if (state.toneCurve.mode == CurveMode.PARAMETRIC) {
            state.toneCurve.parametric
        } else null
        val m = ToneCurveMath.sampleChannelLut(state.toneCurve.master, parametric)
        val r = ToneCurveMath.sampleChannelLut(state.toneCurve.red)
        val g = ToneCurveMath.sampleChannelLut(state.toneCurve.green)
        val b = ToneCurveMath.sampleChannelLut(state.toneCurve.blue)
        for (i in 0 until 256) {
            val base = i * 4
            lutBytes[base] = (r[i] * 255f).toInt().coerceIn(0, 255).toByte()
            lutBytes[base + 1] = (g[i] * 255f).toInt().coerceIn(0, 255).toByte()
            lutBytes[base + 2] = (b[i] * 255f).toInt().coerceIn(0, 255).toByte()
            lutBytes[base + 3] = (m[i] * 255f).toInt().coerceIn(0, 255).toByte()
        }
        val buf = ByteBuffer.wrap(lutBytes)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, curveLutTexId)
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, 256, 1, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, buf)
    }

    private fun uploadCubeLut3D(lut: CubeLut) {
        val s = lut.size
        val bytes = ByteArray(s * s * s * 4)
        var outIdx = 0
        var inIdx = 0
        while (inIdx + 2 < lut.data.size) {
            bytes[outIdx++] = (lut.data[inIdx].coerceIn(0f, 1f) * 255f).toInt().toByte()
            bytes[outIdx++] = (lut.data[inIdx + 1].coerceIn(0f, 1f) * 255f).toInt().toByte()
            bytes[outIdx++] = (lut.data[inIdx + 2].coerceIn(0f, 1f) * 255f).toInt().toByte()
            bytes[outIdx++] = 255.toByte()
            inIdx += 3
        }
        val buf = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder())
        buf.put(bytes).position(0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, cubeLutTexId)
        GLES30.glTexImage3D(
            GLES30.GL_TEXTURE_3D, 0, GLES30.GL_RGBA8,
            s, s, s, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, buf
        )
    }

    private fun uploadSourceBitmap(bmp: Bitmap) {
        imageWidth = bmp.width.coerceAtLeast(1)
        imageHeight = bmp.height.coerceAtLeast(1)
        val upload = toSrgbArgb(bmp)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, sourceTexId)
        // Tekstur yang sama dialokasikan ulang, jadi memori foto lama otomatis dilepas driver
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, upload, 0)
        if (upload !== bmp) upload.recycle()
    }

    /** Foto Display P3 / format lain dikonversi ke ARGB_8888 sRGB sebelum diunggah. */
    private fun toSrgbArgb(bmp: Bitmap): Bitmap {
        val srgb = ColorSpace.get(ColorSpace.Named.SRGB)
        if (bmp.config == Bitmap.Config.ARGB_8888 && bmp.colorSpace == srgb) return bmp
        val readable = if (bmp.config == Bitmap.Config.HARDWARE) bmp.copy(Bitmap.Config.ARGB_8888, false) else bmp
        val out = Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(readable, 0f, 0f, null)
        if (readable !== bmp) readable.recycle()
        return out
    }

    private fun setupFbo(width: Int, height: Int) {
        if (fboId != 0 && fboWidth == width && fboHeight == height) return
        if (fboId != 0) {
            GLES30.glDeleteFramebuffers(1, intArrayOf(fboId), 0)
            GLES30.glDeleteTextures(1, intArrayOf(fboColorTextureId), 0)
        }
        fboWidth = width
        fboHeight = height

        val fbos = IntArray(1)
        val texs = IntArray(1)
        GLES30.glGenFramebuffers(1, fbos, 0)
        GLES30.glGenTextures(1, texs, 0)
        fboId = fbos[0]
        fboColorTextureId = texs[0]

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, fboColorTextureId)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)

        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA16F,
            width, height, 0, GLES30.GL_RGBA, GLES30.GL_HALF_FLOAT, null
        )
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboId)
        GLES30.glFramebufferTexture2D(
            GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0,
            GLES30.GL_TEXTURE_2D, fboColorTextureId, 0
        )

        if (GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) != GLES30.GL_FRAMEBUFFER_COMPLETE) {
            GLES30.glTexImage2D(
                GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8,
                width, height, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null
            )
            GLES30.glFramebufferTexture2D(
                GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0,
                GLES30.GL_TEXTURE_2D, fboColorTextureId, 0
            )
        }
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
    }

    private fun findBounds(mask: Bitmap): FloatArray {
        val w = mask.width
        val h = mask.height
        val row = IntArray(w)
        var l = w; var t = h; var r = -1; var b = -1
        for (y in 0 until h) {
            mask.getPixels(row, 0, w, 0, y, w, 1)
            var count = 0; var first = w; var last = -1
            for (x in 0 until w) {
                if (((row[x] shr 16) and 0xFF) > 127) {
                    count++
                    if (x < first) first = x
                    last = x
                }
            }
            if (count > w / 200) { // abaikan bintik kecil
                l = minOf(l, first); r = maxOf(r, last); t = minOf(t, y); b = y
            }
        }
        if (b < 0) return floatArrayOf(0f, 0f, 1f, 1f)
        return floatArrayOf(l.toFloat() / w, t.toFloat() / h, (r + 1f) / w, (b + 1f) / h)
    }

    /** Tepi bawah subjek pada orientasi tampilan; -1 bila bidang pijakan tidak berlaku. */
    private fun groundY(state: EditState): Float {
        val type = state.lensBlur.subjectType
        if (!hasDepthMask || state.lensFocalDepth < 0.5f ||
            type == DetectedObjectType.BACKGROUND || type == DetectedObjectType.SKY
        ) return -1f
        val (l, t, r, b) = maskBounds.toList()
        var top = t
        var bottom = b
        when (((state.crop.quarterTurns % 4) + 4) % 4) {
            1 -> { top = l; bottom = r }
            2 -> { top = 1f - b; bottom = 1f - t }
            3 -> { top = 1f - r; bottom = 1f - l }
        }
        return if (state.crop.flipVertical) 1f - top else bottom
    }

    private fun releaseBokehFbo() {
        if (bokehFboId == 0) return
        GLES30.glDeleteFramebuffers(1, intArrayOf(bokehFboId), 0)
        GLES30.glDeleteTextures(1, intArrayOf(bokehTexId), 0)
        bokehFboId = 0; bokehTexId = 0; bokehWidth = 0; bokehHeight = 0
    }

    private fun setupBokehFbo(width: Int, height: Int) {
        if (bokehFboId != 0 && bokehWidth == width && bokehHeight == height) return
        releaseBokehFbo()
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        bokehTexId = ids[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, bokehTexId)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, width, height, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null)
        GLES30.glGenFramebuffers(1, ids, 0)
        bokehFboId = ids[0]
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, bokehFboId)
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, bokehTexId, 0)
        bokehWidth = width
        bokehHeight = height
    }

    /** Membaca FBO warna, menulis hasil bokeh, dan mengembalikan teksturnya. */
    private fun renderBokeh(state: EditState, rect: FloatArray, view: FloatArray, fullWidth: Int): Int {
        fun u(name: String) = bokehLoc[name] ?: -1
        setupBokehFbo(fboWidth, fboHeight)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, bokehFboId)
        GLES30.glViewport(0, 0, fboWidth, fboHeight)
        GLES30.glUseProgram(bokehProgramId)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, depthMaskTextureId)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, fboColorTextureId)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        GLES30.glUniform1i(u("uTexture"), 0)
        GLES30.glUniform1i(u("uDepthMap"), 1)

        val srcAspect = imageWidth.toFloat() / imageHeight.coerceAtLeast(1)
        val odd = ((state.crop.quarterTurns % 2) + 2) % 2 == 1
        val effAspect = if (odd) (1f / srcAspect).coerceIn(0.2f, 5f) else srcAspect
        val straighten = if (state.crop.useQuadTransform) 1f else computeAutoStraightenScale(state.crop.rotationDeg, effAspect)
        val degrees = state.crop.quarterTurns * 90.0 + state.crop.rotationDeg

        GLES30.glUniform2f(u("uTexelSize"), 1f / fboWidth, 1f / fboHeight)
        GLES30.glUniform1f(u("uBlurRadius"), state.lensBlurRadius * fullWidth / 1080f)
        GLES30.glUniform1f(u("uFocalDepth"), state.lensFocalDepth)
        GLES30.glUniform1f(u("uFocusRange"), state.lensFocusRange)
        GLES30.glUniform1f(u("uBokehBoost"), state.lensBokehBoost)
        GLES30.glUniform1i(u("uHasDepthMap"), if (hasDepthMask) 1 else 0)
        GLES30.glUniform4f(u("uFboRect"), rect[0], rect[1], rect[2] - rect[0], rect[3] - rect[1])
        GLES30.glUniform4f(u("uCropViewBounds"), view[0], view[1], view[2], view[3])
        GLES30.glUniform2f(u("uFocusCenter"), state.lensBlur.focusX, state.lensBlur.focusY)
        GLES30.glUniform1f(u("uSubjRotRad"), Math.toRadians(degrees).toFloat())
        GLES30.glUniform2f(u("uSubjFlip"), if (state.crop.flipHorizontal) -1f else 1f, if (state.crop.flipVertical) -1f else 1f)
        GLES30.glUniform2f(u("uSubjPerspective"), state.crop.perspectiveVertical / 100f, state.crop.perspectiveHorizontal / 100f)
        GLES30.glUniform1f(u("uSubjSrcAspect"), srcAspect)
        GLES30.glUniform2f(u("uSubjEffSize"), if (odd) 1f else srcAspect, if (odd) srcAspect else 1f)
        GLES30.glUniform1f(u("uSubjStraightenScale"), straighten)
        GLES30.glUniform1f(u("uGroundY"), groundY(state))
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, fboColorTextureId)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        return bokehTexId
    }

    private fun ensureExportFbo(width: Int, height: Int) {
        if (exportFboId != 0 && exportWidth == width && exportHeight == height) return
        if (exportFboId != 0) {
            GLES30.glDeleteFramebuffers(1, intArrayOf(exportFboId), 0)
            GLES30.glDeleteTextures(1, intArrayOf(exportTexId), 0)
        }
        exportWidth = width
        exportHeight = height

        val fbos = IntArray(1)
        val texs = IntArray(1)
        GLES30.glGenFramebuffers(1, fbos, 0)
        GLES30.glGenTextures(1, texs, 0)
        exportFboId = fbos[0]
        exportTexId = texs[0]

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, exportTexId)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8,
            width, height, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null
        )
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, exportFboId)
        GLES30.glFramebufferTexture2D(
            GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0,
            GLES30.GL_TEXTURE_2D, exportTexId, 0
        )
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
    }

    private fun initQuad() {
        quadVao = createQuadVao(quadCoords)
        quadScreenVao = createQuadVao(quadCoordsScreen)
    }

    private fun createQuadVao(coords: FloatArray): Int {
        val vaoArr = IntArray(1)
        val vboArr = IntArray(1)
        GLES30.glGenVertexArrays(1, vaoArr, 0)
        GLES30.glGenBuffers(1, vboArr, 0)
        val vao = vaoArr[0]
        val fb: FloatBuffer = ByteBuffer.allocateDirect(coords.size * 4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
                put(coords); position(0)
            }
        GLES30.glBindVertexArray(vao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboArr[0])
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, coords.size * 4, fb, GLES30.GL_STATIC_DRAW)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 16, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, 16, 8)
        GLES30.glBindVertexArray(0)
        return vao
    }

    private fun drawQuad() {
        GLES30.glBindVertexArray(quadVao)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glBindVertexArray(0)
    }

    private fun drawScreenQuad() {
        GLES30.glBindVertexArray(quadScreenVao)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glBindVertexArray(0)
    }

    private fun createTexture2D(): Int {
        val tex = IntArray(1)
        GLES30.glGenTextures(1, tex, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex[0])
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        return tex[0]
    }

    private fun createDummyTexture2D(): Int {
        val tex = createTexture2D()
        val px = ByteBuffer.allocateDirect(4).order(ByteOrder.nativeOrder()).apply {
            put(0); put(0); put(0); put(0); position(0)
        }
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, 1, 1, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, px)
        return tex
    }

    private fun createDummyTexture3D(): Int {
        val tex = IntArray(1)
        GLES30.glGenTextures(1, tex, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, tex[0])
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_WRAP_R, GLES30.GL_CLAMP_TO_EDGE)
        val identity = ByteBuffer.allocateDirect(8 * 4).order(ByteOrder.nativeOrder()).apply {
            for (b in 0..1) for (g in 0..1) for (r in 0..1) {
                put((r * 255).toByte()); put((g * 255).toByte()); put((b * 255).toByte()); put(255.toByte())
            }
            position(0)
        }
        GLES30.glTexImage3D(GLES30.GL_TEXTURE_3D, 0, GLES30.GL_RGBA8, 2, 2, 2, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, identity)
        return tex[0]
    }

    private fun linkProgram(vertSrc: String, fragSrc: String): Int {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, vertSrc)
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fragSrc)
        val prog = GLES30.glCreateProgram()
        GLES30.glAttachShader(prog, vs)
        GLES30.glAttachShader(prog, fs)
        GLES30.glLinkProgram(prog)
        return prog
    }

    private fun compileShader(type: Int, src: String): Int {
        val id = GLES30.glCreateShader(type)
        GLES30.glShaderSource(id, src)
        GLES30.glCompileShader(id)
        return id
    }
}
