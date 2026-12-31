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

/**
 * Offline AI Generative Eraser:
 * 1. Utama: MI-GAN v2 (`assets/models/migan_pipeline_v2.onnx`, ~28 MB) — cepat & akurat untuk objek besar seperti motor.
 * 2. Opsional: LaMa (`assets/models/lama_fp32.onnx`) jika tersedia.
 * 3. Fallback: TeleaInpainter.
 */
class OnnxInpainter(private val context: Context) {

    private var ortEnv: OrtEnvironment? = null
    private var ortSession: OrtSession? = null
    private var modelKind: ModelKind = ModelKind.NONE

    var activeBackend: String = "Telea Fallback"
        private set

    private enum class ModelKind { NONE, MIGAN, LAMA }

    companion object {
        private const val MIGAN_ASSET_PATH = "models/migan_pipeline_v2.onnx"
        private const val LAMA_ASSET_PATH = "models/lama_fp32.onnx"
        private const val MODEL_SIZE = 512
        private const val PADDING_RATIO = 0.45f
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

    /**
     * Menghapus objek di area [mask] (alpha > 32) dari [source].
     * Jika mode Online aktif & kredensial Cloudflare tersedia, gunakan Cloudflare Workers AI
     * (`@cf/runwayml/stable-diffusion-v1-5-inpainting`), dan fallback otomatis ke MI-GAN v2 offline.
     */
    suspend fun eraseObject(
        source: Bitmap,
        mask: Bitmap,
        variationSeed: Int = 0,
        useOnline: Boolean = false,
        cloudflareSlots: List<CloudflareCredentials> = emptyList(),
        inpaintPrompt: String = ""
    ): Bitmap = withContext(Dispatchers.Default) {
        val dilatedMask = dilateMask(mask, radius = 4)
        val bounds = findMaskBounds(dilatedMask) ?: run {
            dilatedMask.recycle()
            return@withContext source.copy(Bitmap.Config.ARGB_8888, true)
        }

        val padRatio = PADDING_RATIO + (variationSeed % 4) * 0.10f
        val bw = bounds.width().coerceAtLeast(32)
        val bh = bounds.height().coerceAtLeast(32)
        val padX = (bw * padRatio).toInt().coerceAtLeast(32)
        val padY = (bh * padRatio).toInt().coerceAtLeast(32)
        val cropSide = max(bw + padX * 2, bh + padY * 2).coerceAtLeast(160)
        val jitterX = if (variationSeed > 0) ((variationSeed % 3) - 1) * (padX / 5) else 0
        val jitterY = if (variationSeed > 0) (((variationSeed / 2) % 3) - 1) * (padY / 5) else 0
        val cx = bounds.centerX() + jitterX
        val cy = bounds.centerY() + jitterY

        val left = (cx - cropSide / 2).coerceIn(0, (source.width - 1).coerceAtLeast(0))
        val top = (cy - cropSide / 2).coerceIn(0, (source.height - 1).coerceAtLeast(0))
        val right = min(source.width, left + cropSide)
        val bottom = min(source.height, top + cropSide)
        val actualW = (right - left).coerceAtLeast(1)
        val actualH = (bottom - top).coerceAtLeast(1)

        val srcCrop = Bitmap.createBitmap(source, left, top, actualW, actualH)
        val maskCrop = Bitmap.createBitmap(dilatedMask, left, top, actualW, actualH)

        var cloudPatch: Bitmap? = null
        if (useOnline && cloudflareSlots.any { it.isValid } && CloudAiClient.isNetworkConnected(context)) {
            val cloudRes = CloudAiClient.inpaintWithCloudflare(
                patchBitmap = srcCrop,
                maskBitmap = maskCrop,
                prompt = inpaintPrompt,
                variationSeed = variationSeed,
                cloudflareSlots = cloudflareSlots
            )
            if (cloudRes.value != null) {
                cloudPatch = cloudRes.value
                activeBackend = "Cloudflare AI Online (Slot #${cloudRes.usedSlot})"
            }
        }

        val inpaintedCrop: Bitmap = cloudPatch ?: run {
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

        val result = source.copy(Bitmap.Config.ARGB_8888, true)
        val featheredMask = featherMask(maskCrop, radius = 6)
        val blendedPatch = Bitmap.createBitmap(actualW, actualH, Bitmap.Config.ARGB_8888)
        val patchCanvas = Canvas(blendedPatch)
        patchCanvas.drawBitmap(inpaintedCrop, null, Rect(0, 0, actualW, actualH), Paint(Paint.FILTER_BITMAP_FLAG))
        val xferPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        }
        patchCanvas.drawBitmap(featheredMask, 0f, 0f, xferPaint)

        val resultCanvas = Canvas(result)
        resultCanvas.drawBitmap(blendedPatch, left.toFloat(), top.toFloat(), null)

        dilatedMask.recycle()
        srcCrop.recycle()
        maskCrop.recycle()
        inpaintedCrop.recycle()
        featheredMask.recycle()
        blendedPatch.recycle()
        result
    }

    /**
     * MI-GAN v2 Pipeline (`migan_pipeline_v2.onnx`):
     * - `image`: uint8 [1, 3, 512, 512] CHW RGB [0..255]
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
            val px = pixels[i]
            imgBuf.put(i, Color.red(px).toByte())
            imgBuf.put(plane + i, Color.green(px).toByte())
            imgBuf.put(2 * plane + i, Color.blue(px).toByte())

            val erase = Color.alpha(mPixels[i]) > 32
            maskBuf.put(i, if (erase) 0.toByte() else 255.toByte())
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

    private fun dilateMask(mask: Bitmap, radius: Int): Bitmap {
        val w = mask.width
        val h = mask.height
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            isFilterBitmap = true
            maskFilter = android.graphics.BlurMaskFilter(radius.toFloat(), android.graphics.BlurMaskFilter.Blur.SOLID)
        }
        c.drawBitmap(mask, 0f, 0f, p)
        return out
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

    private fun featherMask(mask: Bitmap, radius: Int): Bitmap {
        val w = mask.width
        val h = mask.height
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            isFilterBitmap = true
            maskFilter = android.graphics.BlurMaskFilter(radius.toFloat(), android.graphics.BlurMaskFilter.Blur.NORMAL)
        }
        c.drawBitmap(mask, 0f, 0f, p)
        return out
    }

    fun close() {
        ortSession?.close()
        ortSession = null
        ortEnv?.close()
        ortEnv = null
    }
}
