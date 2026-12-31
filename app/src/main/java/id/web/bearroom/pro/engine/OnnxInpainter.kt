package id.web.bearroom.pro.engine

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.FloatBuffer
import kotlin.math.max
import kotlin.math.min

/**
 * Offline AI Generative Eraser using LaMa ONNX (`assets/models/lama_fp32.onnx`).
 * Input tensors:
 *  - `image`: float32 [1, 3, 512, 512] normalized [0..1]
 *  - `mask`:  float32 [1, 1, 512, 512] binary {0, 1}
 *
 * Uses Smart-Crop + 35% Padding + Feather Blending so areas outside the stroke remain 100% sharp.
 * Falls back transparently to TeleaInpainter if `lama_fp32.onnx` is absent from assets.
 */
class OnnxInpainter(private val context: Context) {

    private var ortEnv: OrtEnvironment? = null
    private var ortSession: OrtSession? = null
    var activeBackend: String = "Telea Fallback"
        private set

    companion object {
        private const val MODEL_ASSET_PATH = "models/lama_fp32.onnx"
        private const val MODEL_SIZE = 512
        private const val PADDING_RATIO = 0.35f
    }

    suspend fun initialize(): Boolean = withContext(Dispatchers.IO) {
        if (ortSession != null) return@withContext true
        val modelExists = runCatching {
            context.assets.open(MODEL_ASSET_PATH).use { true }
        }.getOrDefault(false)

        if (!modelExists) {
            activeBackend = "Telea Fallback (lama_fp32.onnx belum ditambahkan)"
            return@withContext false
        }

        val cachedModel = File(context.filesDir, "lama_fp32.onnx")
        if (!cachedModel.exists()) {
            context.assets.open(MODEL_ASSET_PATH).use { input ->
                cachedModel.outputStream().use { output -> input.copyTo(output) }
            }
        }

        return@withContext runCatching {
            val env = OrtEnvironment.getEnvironment()
            val options = OrtSession.SessionOptions().apply {
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                setIntraOpNumThreads(4)
                // Akselerasi NPU/DSP Hardware Qualcomm Snapdragon 778G (NNAPI -> fallback XNNPACK)
                val nnapiOk = runCatching { addNnapi() }.isSuccess
                if (nnapiOk) {
                    activeBackend = "LaMa ONNX (NNAPI NPU)"
                } else {
                    runCatching { addXnnpack(mapOf("intra_op_num_threads" to "4")) }
                    activeBackend = "LaMa ONNX (XNNPACK CPU)"
                }
            }
            ortEnv = env
            ortSession = env.createSession(cachedModel.absolutePath, options)
            true
        }.getOrElse {
            activeBackend = "Telea Fallback"
            false
        }
    }

    /**
     * Erases the masked region from [source] where [mask] alpha > 32.
     * Supports [variationSeed] so "Regenerasi" produces fresh context-aware patches.
     */
    suspend fun eraseObject(source: Bitmap, mask: Bitmap, variationSeed: Int = 0): Bitmap = withContext(Dispatchers.Default) {
        val bounds = findMaskBounds(mask) ?: return@withContext source.copy(Bitmap.Config.ARGB_8888, true)

        // Smart-Crop + Padding dinamis berbasis seed di sekitar batas coretan
        val padRatio = PADDING_RATIO + (variationSeed % 4) * 0.08f
        val bw = bounds.width().coerceAtLeast(32)
        val bh = bounds.height().coerceAtLeast(32)
        val padX = (bw * padRatio).toInt().coerceAtLeast(24)
        val padY = (bh * padRatio).toInt().coerceAtLeast(24)
        val cropSide = max(bw + padX * 2, bh + padY * 2).coerceAtLeast(128)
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
        val maskCrop = Bitmap.createBitmap(mask, left, top, actualW, actualH)

        val hasOnnx = initialize() && ortSession != null && ortEnv != null
        val inpaintedCrop: Bitmap = if (hasOnnx) {
            runCatching { runLamaInference(srcCrop, maskCrop) }
                .getOrElse { TeleaInpainter.inpaint(srcCrop, maskCrop, seed = variationSeed) }
        } else {
            TeleaInpainter.inpaint(srcCrop, maskCrop, seed = variationSeed)
        }

        // Feather-blend only the erased area back onto full-res original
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

        srcCrop.recycle()
        maskCrop.recycle()
        inpaintedCrop.recycle()
        featheredMask.recycle()
        blendedPatch.recycle()
        result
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
                val outputs = session.run(mapOf("image" to imgT, "mask" to mskT))
                outputs.use { res ->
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
