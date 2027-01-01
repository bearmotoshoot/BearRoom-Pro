package id.web.bearroom.pro.engine

import ai.onnxruntime.OnnxJavaType
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import id.web.bearroom.pro.data.CloudflareCredentials
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Offline & Online AI Generative Eraser:
 * 1. Online: Cloudflare FLUX.2 Klein (Smart Crop 512/768).
 * 2. Utama Offline: MI-GAN v2 (`assets/models/migan_pipeline_v2.onnx`, ~28 MB) dengan Morphological Dilation & Box-Blur Feathering nyata.
 * 3. Opsional: LaMa (`assets/models/lama_fp32.onnx`) jika tersedia.
 * 4. Fallback: TeleaInpainter.
 */
class OnnxInpainter(private val context: Context) {

    private var ortEnv: OrtEnvironment? = null
    private var ortSession: OrtSession? = null
    private var modelKind: ModelKind = ModelKind.NONE

    var activeBackend: String = "Telea Fallback"
        private set

    var lastFallbackToastMessage: String? = null
        private set

    private enum class ModelKind { NONE, MIGAN, LAMA }

    companion object {
        private const val MIGAN_ASSET_PATH = "models/migan_pipeline_v2.onnx"
        private const val LAMA_ASSET_PATH = "models/lama_fp32.onnx"
        private const val MODEL_SIZE = 512
        private const val CLOUDFLARE_SMALL_PATCH = 512
        private const val CLOUDFLARE_LARGE_PATCH = 768
        private const val CLOUDFLARE_PAD_RATIO = 0.25f
        private const val PADDING_RATIO = 0.65f
        private const val DILATE_RADIUS_BASE_PX = 16
        private const val FEATHER_RADIUS_BASE_PX = 10
    }

    suspend fun initialize(): Boolean = withContext(Dispatchers.IO) {
        if (ortSession != null) return@withContext true

        val miganExists = runCatching { context.assets.open(MIGAN_ASSET_PATH).use { true } }.getOrDefault(false)
        val lamaExists = if (!miganExists) {
            runCatching { context.assets.open(LAMA_ASSET_PATH).use { true } }.getOrDefault(false)
        } else false

        val (assetPath, cacheName, kind) = when {
            miganExists -> Triple(MIGAN_ASSET_PATH, "migan_pipeline_v2.onnx", ModelKind.MIGAN)
            lamaExists -> Triple(LAMA_ASSET_PATH, "lama_fp32.onnx", ModelKind.LAMA)
            else -> {
                activeBackend = "Telea Fallback (model ONNX tidak ditemukan)"
                modelKind = ModelKind.NONE
                return@withContext false
            }
        }

        val cachedModel = File(context.filesDir, cacheName)
        if (!cachedModel.exists() || cachedModel.length() < 1024L * 1024L) {
            runCatching {
                context.assets.open(assetPath).use { input ->
                    cachedModel.outputStream().use { output -> input.copyTo(output) }
                }
            }.onFailure {
                activeBackend = "Telea Fallback"
                return@withContext false
            }
        }

        return@withContext runCatching {
            val env = OrtEnvironment.getEnvironment()
            val options = OrtSession.SessionOptions().apply {
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                setIntraOpNumThreads(4)
                runCatching { addXnnpack(mapOf("intra_op_num_threads" to "4")) }
            }
            val session = env.createSession(cachedModel.absolutePath, options)
            ortEnv = env
            ortSession = session
            modelKind = kind
            activeBackend = when (kind) {
                ModelKind.MIGAN -> "MI-GAN AI Offline (XNNPACK)"
                ModelKind.LAMA -> "LaMa AI Offline (XNNPACK)"
                ModelKind.NONE -> "Telea Fallback"
            }
            true
        }.getOrElse {
            modelKind = ModelKind.NONE
            activeBackend = "Telea Fallback"
            false
        }
    }

    suspend fun eraseObject(
        source: Bitmap,
        mask: Bitmap,
        variationSeed: Int = 0,
        useOnline: Boolean = false,
        cloudflareSlots: List<CloudflareCredentials> = emptyList(),
        isRegenerate: Boolean = false,
        inpaintPrompt: String = CloudAiClient.FLUX_ERASE_PROMPT
    ): Bitmap = withContext(Dispatchers.Default) {
        lastFallbackToastMessage = null

        // Skala radius dilasi proporsional dengan resolusi foto agar tepi & bayangan objek tertutup rapat
        val scaleFactor = (max(source.width, source.height) / 1200f).coerceIn(0.6f, 3.5f)
        val dilatePx = (DILATE_RADIUS_BASE_PX * scaleFactor).roundToInt().coerceIn(10, 48)
        val featherPx = (FEATHER_RADIUS_BASE_PX * scaleFactor).roundToInt().coerceIn(5, 20)

        val dilatedMask = dilateMaskMorphological(mask, radius = dilatePx)
        val bounds = findMaskBounds(dilatedMask) ?: run {
            if (!dilatedMask.isRecycled) dilatedMask.recycle()
            return@withContext source.copy(Bitmap.Config.ARGB_8888, true)
        }

        val bw = bounds.width().coerceAtLeast(32)
        val bh = bounds.height().coerceAtLeast(32)
        val tryOnline = useOnline && cloudflareSlots.any { it.isValid } && CloudAiClient.isNetworkConnected(context)

        val padRatio = if (tryOnline) CLOUDFLARE_PAD_RATIO else (PADDING_RATIO + (variationSeed % 4) * 0.12f)
        val padX = (bw * padRatio).toInt().coerceAtLeast(64)
        val padY = (bh * padRatio).toInt().coerceAtLeast(64)
        val desiredSide = max(bw + padX * 2, bh + padY * 2).coerceAtLeast(if (tryOnline) 256 else 224)

        val jitterX = if (!tryOnline && variationSeed > 0) ((variationSeed % 3) - 1) * (padX / 4) else 0
        val jitterY = if (!tryOnline && variationSeed > 0) (((variationSeed / 2) % 3) - 1) * (padY / 4) else 0
        val cx = bounds.centerX() + jitterX
        val cy = bounds.centerY() + jitterY

        // Jaga kotak crop tetap 1:1 (persegi) dengan dibatasi sisi terpendek foto agar MI-GAN tidak mendistorsi rasio
        val minImgSide = min(source.width, source.height)
        val actualSide = min(desiredSide, minImgSide).coerceAtLeast(1)
        val actualW = if (desiredSide > minImgSide) min(desiredSide, source.width) else actualSide
        val actualH = if (desiredSide > minImgSide) min(desiredSide, source.height) else actualSide

        val left = (cx - actualW / 2).coerceIn(0, (source.width - actualW).coerceAtLeast(0))
        val top = (cy - actualH / 2).coerceIn(0, (source.height - actualH).coerceAtLeast(0))

        var srcCrop: Bitmap? = null
        var maskCrop: Bitmap? = null
        var highlightedForCloud: Bitmap? = null
        var inpaintedCrop: Bitmap? = null
        var featheredMask: Bitmap? = null
        var blendedPatch: Bitmap? = null

        try {
            srcCrop = Bitmap.createBitmap(source, left, top, actualW, actualH)
            maskCrop = Bitmap.createBitmap(dilatedMask, left, top, actualW, actualH)

            var cloudPatch: Bitmap? = null
            if (tryOnline) {
                val targetCloudSize = if (max(bw, bh) > 384) CLOUDFLARE_LARGE_PATCH else CLOUDFLARE_SMALL_PATCH
                highlightedForCloud = buildHighlightedCloudPatch(srcCrop, maskCrop, targetCloudSize)
                val cloudRes = CloudAiClient.inpaintWithCloudflareFlux(
                    highlightedCrop = highlightedForCloud,
                    cloudflareSlots = cloudflareSlots,
                    isRegenerate = isRegenerate,
                    prompt = inpaintPrompt
                )
                if (cloudRes.value != null) {
                    cloudPatch = cloudRes.value
                    val shortModel = if (isRegenerate) "FLUX.2 9B" else "FLUX.2 4B"
                    activeBackend = "Cloudflare $shortModel (Akun #${cloudRes.usedSlot}/2)"
                } else {
                    val reason = cloudRes.errorNote?.take(72) ?: "kuota/koneksi gagal"
                    lastFallbackToastMessage = "Cloudflare gagal ($reason) — dialihkan ke MI-GAN v2 offline"
                }
            } else if (useOnline && cloudflareSlots.none { it.isValid }) {
                lastFallbackToastMessage = "Akun Cloudflare belum diisi — memakai MI-GAN v2 offline"
            } else if (useOnline) {
                lastFallbackToastMessage = "Tidak ada koneksi internet — memakai MI-GAN v2 offline"
            }

            inpaintedCrop = cloudPatch ?: run {
                val hasOnnx = initialize() && ortSession != null && ortEnv != null
                if (hasOnnx) {
                    activeBackend = when (modelKind) {
                        ModelKind.MIGAN -> "MI-GAN AI Offline (XNNPACK)"
                        ModelKind.LAMA -> "LaMa AI Offline (XNNPACK)"
                        ModelKind.NONE -> "Telea Fallback"
                    }
                    runCatching {
                        when (modelKind) {
                            ModelKind.MIGAN -> runMiganInference(srcCrop, maskCrop)
                            ModelKind.LAMA -> runLamaInference(srcCrop, maskCrop)
                            ModelKind.NONE -> TeleaInpainter.inpaint(srcCrop, maskCrop, seed = variationSeed)
                        }
                    }.getOrElse {
                        activeBackend = "Telea Fallback"
                        TeleaInpainter.inpaint(srcCrop, maskCrop, seed = variationSeed)
                    }
                } else {
                    activeBackend = "Telea Fallback"
                    TeleaInpainter.inpaint(srcCrop, maskCrop, seed = variationSeed)
                }
            }

            // Tempel hasil ke resolusi asli dengan box-blur feathering piksel nyata
            val result = source.copy(Bitmap.Config.ARGB_8888, true)
            // Feather hanya ke arah luar: area mask tetap 100% hasil AI agar tepi objek asli tidak tembus
            val outerMask = dilateMaskMorphological(maskCrop, radius = featherPx)
            featheredMask = featherMaskBoxBlur(outerMask, radius = (featherPx / 2).coerceAtLeast(1))
            outerMask.recycle()
            blendedPatch = Bitmap.createBitmap(actualW, actualH, Bitmap.Config.ARGB_8888)
            val patchCanvas = Canvas(blendedPatch)
            patchCanvas.drawBitmap(
                inpaintedCrop,
                null,
                Rect(0, 0, actualW, actualH),
                Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
            )
            val xferPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
            }
            patchCanvas.drawBitmap(featheredMask, 0f, 0f, xferPaint)

            val resultCanvas = Canvas(result)
            resultCanvas.drawBitmap(blendedPatch, left.toFloat(), top.toFloat(), null)
            return@withContext result
        } catch (_: OutOfMemoryError) {
            activeBackend = "Telea Fallback (OOM)"
            lastFallbackToastMessage = "Memori penuh saat memproses AI — memakai fallback cepat"
            return@withContext source.copy(Bitmap.Config.ARGB_8888, true)
        } finally {
            if (!dilatedMask.isRecycled && dilatedMask !== mask) dilatedMask.recycle()
            srcCrop?.takeIf { it !== source && !it.isRecycled }?.recycle()
            maskCrop?.takeIf { it !== dilatedMask && it !== mask && !it.isRecycled }?.recycle()
            highlightedForCloud?.takeIf { it !== srcCrop && it !== source && !it.isRecycled }?.recycle()
            inpaintedCrop?.takeIf { it !== srcCrop && it !== source && !it.isRecycled }?.recycle()
            featheredMask?.takeIf { it !== maskCrop && it !== dilatedMask && !it.isRecycled }?.recycle()
            blendedPatch?.takeIf { !it.isRecycled }?.recycle()
        }
    }

    private fun buildHighlightedCloudPatch(srcCrop: Bitmap, maskCrop: Bitmap, targetSize: Int): Bitmap {
        val scaledSrc = Bitmap.createScaledBitmap(srcCrop, targetSize, targetSize, true)
        val scaledMask = Bitmap.createScaledBitmap(maskCrop, targetSize, targetSize, true)
        val out = scaledSrc.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        val tintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(135, 255, 64, 129)
            colorFilter = android.graphics.PorterDuffColorFilter(
                Color.argb(135, 255, 64, 129),
                PorterDuff.Mode.SRC_IN
            )
        }
        canvas.drawBitmap(scaledMask, 0f, 0f, tintPaint)
        if (!scaledSrc.isRecycled && scaledSrc !== out && scaledSrc !== srcCrop) scaledSrc.recycle()
        if (!scaledMask.isRecycled && scaledMask !== maskCrop) scaledMask.recycle()
        return out
    }

    /**
     * MI-GAN v2 Pipeline (`migan_pipeline_v2.onnx`):
     * - `image`: uint8 [1, 3, 512, 512] CHW RGB [0..255] (piksel area mask diisi neutral gray 127 agar tidak bocor)
     * - `mask`:  uint8 [1, 1, 512, 512] (0 = area dihapus/inpaint, 255 = dipertahankan)
     */
    private fun runMiganInference(srcCrop: Bitmap, maskCrop: Bitmap): Bitmap {
        val env = ortEnv!!
        val session = ortSession!!

        val img512 = Bitmap.createScaledBitmap(srcCrop, MODEL_SIZE, MODEL_SIZE, true)
        val msk512 = Bitmap.createScaledBitmap(maskCrop, MODEL_SIZE, MODEL_SIZE, true)

        val pixels = IntArray(MODEL_SIZE * MODEL_SIZE)
        val mPixels = IntArray(MODEL_SIZE * MODEL_SIZE)
        img512.getPixels(pixels, 0, MODEL_SIZE, 0, 0, MODEL_SIZE, MODEL_SIZE)
        msk512.getPixels(mPixels, 0, MODEL_SIZE, 0, 0, MODEL_SIZE, MODEL_SIZE)

        val plane = MODEL_SIZE * MODEL_SIZE
        val imgBuf = ByteBuffer.allocateDirect(3 * plane).order(ByteOrder.nativeOrder())
        val maskBuf = ByteBuffer.allocateDirect(plane).order(ByteOrder.nativeOrder())

        for (i in 0 until plane) {
            val erase = Color.alpha(mPixels[i]) > 32
            if (erase) {
                imgBuf.put(i, 127.toByte())
                imgBuf.put(plane + i, 127.toByte())
                imgBuf.put(2 * plane + i, 127.toByte())
                maskBuf.put(i, 0.toByte())
            } else {
                val px = pixels[i]
                imgBuf.put(i, Color.red(px).toByte())
                imgBuf.put(plane + i, Color.green(px).toByte())
                imgBuf.put(2 * plane + i, Color.blue(px).toByte())
                maskBuf.put(i, 255.toByte())
            }
        }
        imgBuf.position(0)
        maskBuf.position(0)

        val inputNames = session.inputNames.toList()
        val imgName = inputNames.firstOrNull { it.contains("img", true) || it.contains("image", true) } ?: "image"
        val mskName = inputNames.firstOrNull { it.contains("mask", true) } ?: "mask"

        val imgTensor = OnnxTensor.createTensor(
            env, imgBuf, longArrayOf(1, 3, MODEL_SIZE.toLong(), MODEL_SIZE.toLong()), OnnxJavaType.UINT8
        )
        val maskTensor = OnnxTensor.createTensor(
            env, maskBuf, longArrayOf(1, 1, MODEL_SIZE.toLong(), MODEL_SIZE.toLong()), OnnxJavaType.UINT8
        )

        val outputBitmap = imgTensor.use { imgT ->
            maskTensor.use { mskT ->
                session.run(mapOf(imgName to imgT, mskName to mskT)).use { res ->
                    val outTensor = res[0] as OnnxTensor
                    val info = outTensor.info as TensorInfo
                    val outBuf = outTensor.byteBuffer
                    val outArr = IntArray(plane)
                    val isChw = info.shape.size >= 4 && info.shape[1] == 3L
                    if (isChw) {
                        for (i in 0 until plane) {
                            val r = outBuf.get(i).toInt() and 0xFF
                            val g = outBuf.get(plane + i).toInt() and 0xFF
                            val b = outBuf.get(2 * plane + i).toInt() and 0xFF
                            outArr[i] = Color.rgb(r, g, b)
                        }
                    } else {
                        for (i in 0 until plane) {
                            val base = i * 3
                            val r = outBuf.get(base).toInt() and 0xFF
                            val g = outBuf.get(base + 1).toInt() and 0xFF
                            val b = outBuf.get(base + 2).toInt() and 0xFF
                            outArr[i] = Color.rgb(r, g, b)
                        }
                    }
                    Bitmap.createBitmap(outArr, MODEL_SIZE, MODEL_SIZE, Bitmap.Config.ARGB_8888)
                }
            }
        }

        img512.recycle()
        msk512.recycle()
        return outputBitmap
    }

    private fun runLamaInference(srcCrop: Bitmap, maskCrop: Bitmap): Bitmap {
        val env = ortEnv!!
        val session = ortSession!!

        val img512 = Bitmap.createScaledBitmap(srcCrop, MODEL_SIZE, MODEL_SIZE, true)
        val msk512 = Bitmap.createScaledBitmap(maskCrop, MODEL_SIZE, MODEL_SIZE, true)

        val pixels = IntArray(MODEL_SIZE * MODEL_SIZE)
        val mPixels = IntArray(MODEL_SIZE * MODEL_SIZE)
        img512.getPixels(pixels, 0, MODEL_SIZE, 0, 0, MODEL_SIZE, MODEL_SIZE)
        msk512.getPixels(mPixels, 0, MODEL_SIZE, 0, 0, MODEL_SIZE, MODEL_SIZE)

        val plane = MODEL_SIZE * MODEL_SIZE
        val imgData = FloatArray(3 * plane)
        val maskData = FloatArray(plane)

        for (i in 0 until plane) {
            val px = pixels[i]
            val m = if (Color.alpha(mPixels[i]) > 32) 1f else 0f
            maskData[i] = m
            imgData[i] = if (m > 0.5f) 0f else Color.red(px) / 255f
            imgData[plane + i] = if (m > 0.5f) 0f else Color.green(px) / 255f
            imgData[2 * plane + i] = if (m > 0.5f) 0f else Color.blue(px) / 255f
        }

        val imgTensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(imgData), longArrayOf(1, 3, MODEL_SIZE.toLong(), MODEL_SIZE.toLong()))
        val maskTensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(maskData), longArrayOf(1, 1, MODEL_SIZE.toLong(), MODEL_SIZE.toLong()))

        val outputBitmap = imgTensor.use { imgT ->
            maskTensor.use { mskT ->
                session.run(mapOf("image" to imgT, "mask" to mskT)).use { res ->
                    @Suppress("UNCHECKED_CAST")
                    val tensorData = res[0].value as Array<Array<Array<FloatArray>>>
                    val outArr = IntArray(plane)
                    val maxVal = max(tensorData[0][0][0][0], 1f)
                    val scale = if (maxVal > 2f) 1f else 255f
                    for (y in 0 until MODEL_SIZE) {
                        for (x in 0 until MODEL_SIZE) {
                            val r = (tensorData[0][0][y][x] * scale).toInt().coerceIn(0, 255)
                            val g = (tensorData[0][1][y][x] * scale).toInt().coerceIn(0, 255)
                            val b = (tensorData[0][2][y][x] * scale).toInt().coerceIn(0, 255)
                            outArr[y * MODEL_SIZE + x] = Color.rgb(r, g, b)
                        }
                    }
                    Bitmap.createBitmap(outArr, MODEL_SIZE, MODEL_SIZE, Bitmap.Config.ARGB_8888)
                }
            }
        }

        img512.recycle()
        msk512.recycle()
        return outputBitmap
    }

    /**
     * Morphological Dilation piksel nyata menggunakan separable box filter + threshold
     * (menggantikan BlurMaskFilter yang tidak bekerja pada drawBitmap di Android).
     */
    private fun dilateMaskMorphological(mask: Bitmap, radius: Int): Bitmap {
        val w = mask.width
        val h = mask.height
        val px = IntArray(w * h)
        mask.getPixels(px, 0, w, 0, 0, w, h)

        val alpha = IntArray(w * h) { if (Color.alpha(px[it]) > 32) 255 else 0 }
        val tmp = IntArray(w * h)
        boxBlurAlpha(alpha, tmp, lineCount = h, len = w, lineStride = w, step = 1, r = radius)
        boxBlurAlpha(tmp, alpha, lineCount = w, len = h, lineStride = 1, step = w, r = radius)

        for (i in alpha.indices) {
            // Threshold rendah (> 8) melebarkan area putih secara nyata ke segala arah sejauh ~radius piksel
            val a = if (alpha[i] > 8) 255 else 0
            px[i] = Color.argb(a, 255, 255, 255)
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    /** Penghalusan tepi masker (Feathering) piksel nyata dengan 2-pass separable box blur. */
    private fun featherMaskBoxBlur(mask: Bitmap, radius: Int): Bitmap {
        val w = mask.width
        val h = mask.height
        val px = IntArray(w * h)
        mask.getPixels(px, 0, w, 0, 0, w, h)

        val alpha = IntArray(w * h) { Color.alpha(px[it]) }
        val tmp = IntArray(w * h)
        repeat(2) {
            boxBlurAlpha(alpha, tmp, lineCount = h, len = w, lineStride = w, step = 1, r = radius)
            boxBlurAlpha(tmp, alpha, lineCount = w, len = h, lineStride = 1, step = w, r = radius)
        }

        for (i in alpha.indices) {
            px[i] = Color.argb(alpha[i].coerceIn(0, 255), 255, 255, 255)
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun boxBlurAlpha(
        src: IntArray, dst: IntArray, lineCount: Int, len: Int, lineStride: Int, step: Int, r: Int
    ) {
        val window = 2 * r + 1
        for (line in 0 until lineCount) {
            val start = line * lineStride
            var sum = 0
            for (i in -r..r) sum += src[start + i.coerceIn(0, len - 1) * step]
            for (i in 0 until len) {
                dst[start + i * step] = sum / window
                sum += src[start + (i + r + 1).coerceAtMost(len - 1) * step] -
                    src[start + (i - r).coerceAtLeast(0) * step]
            }
        }
    }

    private fun findMaskBounds(mask: Bitmap): Rect? {
        val w = mask.width
        val h = mask.height
        val row = IntArray(w)
        var minX = w
        var minY = h
        var maxX = -1
        var maxY = -1
        for (y in 0 until h) {
            mask.getPixels(row, 0, w, 0, y, w, 1)
            for (x in 0 until w) {
                if (Color.alpha(row[x]) > 32) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        return if (maxX >= minX && maxY >= minY) Rect(minX, minY, maxX, maxY) else null
    }

    fun close() {
        ortSession?.close()
        ortSession = null
        ortEnv?.close()
        ortEnv = null
    }
}
