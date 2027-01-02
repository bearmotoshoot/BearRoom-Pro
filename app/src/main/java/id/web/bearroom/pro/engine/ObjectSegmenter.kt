package id.web.bearroom.pro.engine

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import id.web.bearroom.pro.data.AiKeyConfig
import id.web.bearroom.pro.data.DetectedObjectType
import id.web.bearroom.pro.data.IndexedApiKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.FloatBuffer
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Segmentasi objek offline hybrid:
 * 1. BRIA RMBG-1.4 Quantized (`assets/models/rmbg-1.4.onnx`, ~44 MB, 1024x1024) untuk Subjek Utama & Latar Belakang presisi studio.
 * 2. YOLOv8n-Seg ONNX (`assets/models/yolov8n-seg.onnx`, ~13 MB, 640x640) + Guided Filter untuk deteksi per kelas (Orang/Motor), Tap-to-Select, dan Deteksi Pengganggu.
 */
class ObjectSegmenter(private val context: Context) {

    private var ortEnv: OrtEnvironment? = null
    private var ortSession: OrtSession? = null
    private var rmbgSession: OrtSession? = null
    private val inferenceLock = Mutex()

    var activeBackend: String = "Segmentasi Heuristik Cerdas"
        private set

    /** Pesan kegagalan segmentasi terakhir; null jika berhasil. */
    var lastError: String? = null
        private set

    private class Letterbox(val scale: Float, val newW: Int, val newH: Int, val padX: Int, val padY: Int)
    private class Inference(val detections: List<Detection>, val protos: Array<Array<FloatArray>>, val box: Letterbox)

    private data class Detection(
        val classId: Int,
        val conf: Float,
        val x1: Float,
        val y1: Float,
        val x2: Float,
        val y2: Float,
        val coeffs: FloatArray
    )

    companion object {
        private const val MODEL_ASSET_PATH = "models/yolov8n-seg.onnx"
        private const val RMBG_ASSET_PATH = "models/rmbg-1.4.onnx"
        private const val INPUT_SIZE = 640
        private const val RMBG_INPUT_SIZE = 1024
        private const val PROTO_SIZE = 160
        private val FOREGROUND_CLASSES = setOf(0, 1, 2, 3, 5, 7, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 26, 28)
    }

    suspend fun initialize(): Boolean = withContext(Dispatchers.IO) {
        if (ortSession != null) return@withContext true
        val exists = runCatching {
            context.assets.open(MODEL_ASSET_PATH).use { true }
        }.getOrDefault(false)

        if (!exists) {
            fail("Model yolov8n-seg.onnx tidak ditemukan")
            return@withContext false
        }

        val cachedModel = File(context.filesDir, "yolov8n-seg.onnx")
        if (!cachedModel.exists() || cachedModel.length() < 1024L * 1024L) {
            runCatching {
                context.assets.open(MODEL_ASSET_PATH).use { inp ->
                    cachedModel.outputStream().use { out -> inp.copyTo(out) }
                }
            }.onFailure {
                fail("Gagal menyalin model YOLO", it)
                return@withContext false
            }
        }

        return@withContext runCatching {
            val env = ortEnv ?: OrtEnvironment.getEnvironment().also { ortEnv = it }
            val opts = OrtSession.SessionOptions().apply {
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                setIntraOpNumThreads(4)
            }
            CrashLog.step("YOLO: membuat sesi")
            ortSession = env.createSession(cachedModel.absolutePath, opts)
            activeBackend = "YOLOv8n-Seg AI Offline"
            true
        }.getOrElse {
            fail("Model YOLO gagal dimuat", it)
            false
        }
    }

    /** Memuat model RMBG-1.4 (44 MB) secara lazy saat Subjek/Latar dipilih agar startup ringan. */
    private suspend fun initializeRmbg(): Boolean = withContext(Dispatchers.IO) {
        if (rmbgSession != null) return@withContext true
        val exists = runCatching {
            context.assets.open(RMBG_ASSET_PATH).use { true }
        }.getOrDefault(false)
        if (!exists) return@withContext false

        val cachedRmbg = File(context.filesDir, "rmbg-1.4.onnx")
        if (!cachedRmbg.exists() || cachedRmbg.length() < 10L * 1024L * 1024L) {
            runCatching {
                context.assets.open(RMBG_ASSET_PATH).use { inp ->
                    cachedRmbg.outputStream().use { out -> inp.copyTo(out) }
                }
            }.onFailure {
                android.util.Log.e("ObjectSegmenter", "Gagal menyalin model RMBG-1.4", it)
                return@withContext false
            }
        }

        return@withContext runCatching {
            val env = ortEnv ?: OrtEnvironment.getEnvironment().also { ortEnv = it }
            val opts = OrtSession.SessionOptions().apply {
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                setIntraOpNumThreads(4)
                runCatching { addXnnpack(mapOf("intra_op_num_threads" to "4")) }
            }
            rmbgSession = env.createSession(cachedRmbg.absolutePath, opts)
            true
        }.getOrElse {
            android.util.Log.e("ObjectSegmenter", "Model RMBG-1.4 gagal dimuat", it)
            false
        }
    }

    private fun fail(stage: String, error: Throwable? = null) {
        val detail = error?.let { ": ${it.javaClass.simpleName} ${it.message.orEmpty().take(160)}" }.orEmpty()
        lastError = stage + detail
        activeBackend = "Segmentasi gagal"
        android.util.Log.e("ObjectSegmenter", stage, error)
    }

    private fun emptyMask(source: Bitmap): Bitmap =
        Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)

    /**
     * Menghasilkan bitmap mask ARGB (alpha 0..255) berukuran sama dengan [source].
     */
    suspend fun segmentObject(
        source: Bitmap,
        type: DetectedObjectType,
        tapX: Float = 0.5f,
        tapY: Float = 0.5f,
        useOnline: Boolean = false,
        geminiKeys: List<IndexedApiKey> = emptyList()
    ): Bitmap = inferenceLock.withLock {
        try {
            segmentLocked(source, type, tapX, tapY, useOnline, geminiKeys)
        } finally {
            // RMBG 1024px boros RAM: lepas setelah dipakai
            rmbgSession?.close()
            rmbgSession = null
        }
    }

    private suspend fun segmentLocked(
        source: Bitmap,
        type: DetectedObjectType,
        tapX: Float,
        tapY: Float,
        useOnline: Boolean,
        geminiKeys: List<IndexedApiKey>
    ): Bitmap = withContext(Dispatchers.Default) {
        lastError = null
        CrashLog.step("Segmentasi ${type.name}, online=$useOnline")

        // Gunakan BRIA RMBG-1.4 (1024x1024) secara prioritas untuk Subjek Utama & Latar Belakang (termasuk Blur Lensa)
        if (!useOnline && (type == DetectedObjectType.FULL_SUBJECT || type == DetectedObjectType.BACKGROUND)) {
            CrashLog.step("RMBG: memuat model")
            if (initializeRmbg()) {
                CrashLog.step("RMBG: inferensi ${source.width}x${source.height}")
                val rmbgMask = runCatching {
                    runRmbgInference(source, invert = (type == DetectedObjectType.BACKGROUND))
                }.getOrNull()
                CrashLog.step("RMBG: selesai, berhasil=${rmbgMask != null}")
                if (rmbgMask != null) {
                    activeBackend = "RMBG-1.4 Studio AI Offline"
                    return@withContext rmbgMask
                }
            }
        }

        if (useOnline && geminiKeys.isNotEmpty() && CloudAiClient.isNetworkConnected(context)) {
            val query = when (type) {
                DetectedObjectType.FULL_SUBJECT -> "main foreground subject (person, vehicle, animal, or primary focal object)"
                DetectedObjectType.MOTORCYCLE -> "motorcycle, motorbike, or scooter"
                DetectedObjectType.PERSON -> "person or rider"
                DetectedObjectType.BACKGROUND -> "main foreground subject (person, vehicle, animal, or primary focal object)"
                DetectedObjectType.SKY -> "sky"
                DetectedObjectType.TAP_SELECT -> "the single object at the tapped coordinate"
            }
            val res = CloudAiClient.detectObjectsWithGemini(
                source = source,
                targetDescription = query,
                geminiKeys = geminiKeys,
                tapX = if (type == DetectedObjectType.TAP_SELECT) tapX else null,
                tapY = if (type == DetectedObjectType.TAP_SELECT) tapY else null
            )
            val boxes = res.value
            if (!boxes.isNullOrEmpty()) {
                val refined = try {
                    refineBoxesToMask(source, boxes, invert = (type == DetectedObjectType.BACKGROUND))
                } catch (_: OutOfMemoryError) {
                    null
                }
                if (refined != null) {
                    activeBackend = "Gemini 3.5 Flash Lite (Key #${res.usedSlot}/${AiKeyConfig.GEMINI_SLOT_COUNT})"
                    return@withContext refined
                }
            }
        }

        lastError = null
        if (type == DetectedObjectType.SKY) {
            activeBackend = "Deteksi Langit Offline"
            return@withContext generateSkyMask(source)
        }
        if (!initialize()) return@withContext emptyMask(source)
        activeBackend = "YOLOv8n-Seg AI Offline"
        runCatching { runYoloSegInference(source, type, tapX, tapY) }.getOrElse {
            fail("Inferensi YOLO gagal", it)
            emptyMask(source)
        }
    }

    /** Inference BRIA RMBG-1.4 Quantized (1024x1024) untuk potongan tepi objek tingkat studio. */
    private fun runRmbgInference(source: Bitmap, invert: Boolean): Bitmap {
        val env = ortEnv!!
        val session = rmbgSession!!

        val scaled = Bitmap.createScaledBitmap(source, RMBG_INPUT_SIZE, RMBG_INPUT_SIZE, true)
        val plane = RMBG_INPUT_SIZE * RMBG_INPUT_SIZE
        val pixels = IntArray(plane)
        scaled.getPixels(pixels, 0, RMBG_INPUT_SIZE, 0, 0, RMBG_INPUT_SIZE, RMBG_INPUT_SIZE)
        if (scaled !== source) scaled.recycle()

        // Normalisasi RMBG-1.4: (pixel / 255.0 - 0.5) / 1.0 -> rentang [-0.5 .. 0.5]
        val data = FloatArray(3 * plane)
        for (i in 0 until plane) {
            val c = pixels[i]
            data[i] = (Color.red(c) / 255.0f) - 0.5f
            data[plane + i] = (Color.green(c) / 255.0f) - 0.5f
            data[2 * plane + i] = (Color.blue(c) / 255.0f) - 0.5f
        }

        val shape = longArrayOf(1, 3, RMBG_INPUT_SIZE.toLong(), RMBG_INPUT_SIZE.toLong())
        var rawMask: FloatArray? = null

        OnnxTensor.createTensor(env, FloatBuffer.wrap(data), shape).use { tensor ->
            session.run(mapOf(session.inputNames.first() to tensor)).use { result ->
                val outVal = result[0].value
                @Suppress("UNCHECKED_CAST")
                when (outVal) {
                    is Array<*> -> {
                        val batch0 = outVal.firstOrNull() as? Array<*>
                        val ch0 = batch0?.firstOrNull() as? Array<FloatArray>
                        if (ch0 != null && ch0.size >= RMBG_INPUT_SIZE) {
                            val flat = FloatArray(plane)
                            for (y in 0 until RMBG_INPUT_SIZE) {
                                System.arraycopy(ch0[y], 0, flat, y * RMBG_INPUT_SIZE, RMBG_INPUT_SIZE)
                            }
                            rawMask = flat
                        }
                    }
                    is FloatArray -> {
                        if (outVal.size >= plane) rawMask = outVal
                    }
                }
            }
        }

        val maskFloats = checkNotNull(rawMask) { "Output RMBG-1.4 tidak dikenali" }
        var minVal = Float.MAX_VALUE
        var maxVal = -Float.MAX_VALUE
        for (i in 0 until plane) {
            val v = maskFloats[i]
            if (v < minVal) minVal = v
            if (v > maxVal) maxVal = v
        }
        val denom = (maxVal - minVal).coerceAtLeast(1e-5f)

        val alphaPixels = IntArray(plane)
        for (i in 0 until plane) {
            val norm = ((maskFloats[i] - minVal) / denom).coerceIn(0f, 1f)
            val a = ((if (invert) 1f - norm else norm) * 255f).roundToInt().coerceIn(0, 255)
            alphaPixels[i] = Color.argb(a, 255, 255, 255)
        }

        val mask1024 = Bitmap.createBitmap(alphaPixels, RMBG_INPUT_SIZE, RMBG_INPUT_SIZE, Bitmap.Config.ARGB_8888)
        if (source.width == RMBG_INPUT_SIZE && source.height == RMBG_INPUT_SIZE) return mask1024
        val finalMask = Bitmap.createScaledBitmap(mask1024, source.width, source.height, true)
        mask1024.recycle()
        return finalMask
    }

    /**
     * Smart Object Finder berbasis teks bebas memakai `gemini-3.5-flash-lite` (rotasi 11 key).
     */
    suspend fun segmentSmartQuery(
        source: Bitmap,
        query: String,
        geminiKeys: List<IndexedApiKey>
    ): Bitmap? = withContext(Dispatchers.Default) {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty() || geminiKeys.isEmpty() || !CloudAiClient.isNetworkConnected(context)) {
            return@withContext null
        }
        val res = CloudAiClient.detectObjectsWithGemini(
            source = source,
            targetDescription = cleanQuery,
            geminiKeys = geminiKeys
        )
        val boxes = res.value ?: return@withContext null
        if (boxes.isEmpty()) return@withContext null
        activeBackend = "Gemini 3.5 Flash Lite (Key #${res.usedSlot}/${AiKeyConfig.GEMINI_SLOT_COUNT})"
        try {
            refineBoxesToMask(source, boxes, invert = false)
        } catch (_: OutOfMemoryError) {
            null
        }
    }

    /**
     * Deteksi otomatis kandidat objek pengganggu (orang/motor/benda kecil/kabel) untuk Hapus AI.
     */
    suspend fun detectDistractions(
        source: Bitmap,
        useOnline: Boolean = false,
        geminiKeys: List<IndexedApiKey> = emptyList()
    ): Bitmap = withContext(Dispatchers.Default) {
        if (useOnline && geminiKeys.isNotEmpty() && CloudAiClient.isNetworkConnected(context)) {
            val res = CloudAiClient.detectObjectsWithGemini(
                source = source,
                targetDescription = "unwanted background distractions, passersby, parked vehicles at edges, trash bins, poles, or power lines outside the main focal subject",
                geminiKeys = geminiKeys
            )
            val boxes = res.value
            if (!boxes.isNullOrEmpty()) {
                val refined = try {
                    refineBoxesToMask(source, boxes, invert = false)
                } catch (_: OutOfMemoryError) {
                    null
                }
                if (refined != null) {
                    activeBackend = "Gemini 3.5 Flash Lite (Key #${res.usedSlot}/${AiKeyConfig.GEMINI_SLOT_COUNT})"
                    return@withContext refined
                }
            }
        }

        if (initialize() && ortSession != null && ortEnv != null) {
            val yoloDist = runCatching { detectYoloDistractions(source) }.getOrNull()
            if (yoloDist != null) return@withContext yoloDist
        }
        val w = source.width
        val h = source.height
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        val px = IntArray(w * h)
        source.getPixels(px, 0, w, 0, 0, w, h)
        val step = (minOf(w, h) / 64).coerceAtLeast(2)
        for (y in step until h - step step step) {
            for (x in step until w - step step step) {
                val distCenter = hypot((x.toFloat() / w) - 0.5f, (y.toFloat() / h) - 0.5f)
                if (distCenter < 0.28f) continue
                val cur = px[y * w + x]
                val left = px[y * w + (x - step)]
                val right = px[y * w + (x + step)]
                val gradX = abs(luma(right) - luma(left))
                if (gradX > 52 && luma(cur) < 95) {
                    c.drawCircle(x.toFloat(), y.toFloat(), step * 1.4f, paint)
                }
            }
        }
        out
    }

    /**
     * Gemini hanya memberi kotak. Bentuk objek diambil dari instance mask YOLO
     * yang sebagian besar areanya berada di dalam kotak tersebut.
     */
    private suspend fun refineBoxesToMask(
        source: Bitmap,
        boxes: List<NormalizedBox>,
        invert: Boolean
    ): Bitmap? {
        if (!initialize()) return null
        val inf = runCatching { runYoloInferenceRaw(source) }
            .getOrElse { fail("Inferensi YOLO gagal", it); return null }
        val lb = inf.box
        val chosen = inf.detections.filter { d ->
            boxes.any { b ->
                val bx1 = b.xmin * lb.newW + lb.padX
                val by1 = b.ymin * lb.newH + lb.padY
                val bx2 = b.xmax * lb.newW + lb.padX
                val by2 = b.ymax * lb.newH + lb.padY
                val inter = max(0f, min(bx2, d.x2) - max(bx1, d.x1)) *
                    max(0f, min(by2, d.y2) - max(by1, d.y1))
                inter / ((d.x2 - d.x1) * (d.y2 - d.y1)).coerceAtLeast(1f) > 0.6f
            }
        }
        if (chosen.isEmpty()) return null
        return decodeMask(source, inf, chosen, invert)
    }

    /** Letterbox: rasio asli dipertahankan, sisa kanvas 640x640 diisi abu-abu. */
    private fun runYoloInferenceRaw(source: Bitmap): Inference {
        val env = ortEnv!!
        val session = ortSession!!
        val scale = min(INPUT_SIZE.toFloat() / source.width, INPUT_SIZE.toFloat() / source.height)
        val newW = (source.width * scale).roundToInt().coerceIn(1, INPUT_SIZE)
        val newH = (source.height * scale).roundToInt().coerceIn(1, INPUT_SIZE)
        val lb = Letterbox(scale, newW, newH, (INPUT_SIZE - newW) / 2, (INPUT_SIZE - newH) / 2)

        val input = Bitmap.createBitmap(INPUT_SIZE, INPUT_SIZE, Bitmap.Config.ARGB_8888)
        Canvas(input).apply {
            drawColor(Color.rgb(114, 114, 114))
            val dst = RectF(lb.padX.toFloat(), lb.padY.toFloat(), (lb.padX + newW).toFloat(), (lb.padY + newH).toFloat())
            drawBitmap(source, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
        }
        val plane = INPUT_SIZE * INPUT_SIZE
        val pixels = IntArray(plane)
        input.getPixels(pixels, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE)
        input.recycle()
        val data = FloatArray(3 * plane)
        for (i in 0 until plane) {
            val c = pixels[i]
            data[i] = Color.red(c) / 255f
            data[plane + i] = Color.green(c) / 255f
            data[2 * plane + i] = Color.blue(c) / 255f
        }

        CrashLog.step("YOLO: inferensi ${source.width}x${source.height}")
        var detRaw: Array<FloatArray>? = null
        var protos: Array<Array<FloatArray>>? = null
        val shape = longArrayOf(1, 3, INPUT_SIZE.toLong(), INPUT_SIZE.toLong())
        OnnxTensor.createTensor(env, FloatBuffer.wrap(data), shape).use { tensor ->
            session.run(mapOf(session.inputNames.first() to tensor)).use { result ->
                for (i in 0 until result.size()) {
                    val inner = (result[i].value as? Array<*>)?.firstOrNull() as? Array<*> ?: continue
                    @Suppress("UNCHECKED_CAST")
                    when (inner.firstOrNull()) {
                        is FloatArray -> detRaw = inner as Array<FloatArray>
                        is Array<*> -> protos = inner as Array<Array<FloatArray>>
                    }
                }
            }
        }
        CrashLog.step("YOLO: inferensi selesai")
        val det = checkNotNull(detRaw) { "Output deteksi tidak dikenali" }
        val proto = checkNotNull(protos) { "Output prototype mask tidak ada" }
        return Inference(parseYoloDetections(det), proto, lb)
    }

    private fun parseYoloDetections(det: Array<FloatArray>): List<Detection> {
        if (det.size < 84) return emptyList()
        val numAnchors = det[0].size
        val numClasses = (det.size - 4 - 32).coerceAtLeast(1)
        val candidates = mutableListOf<Detection>()

        for (a in 0 until numAnchors) {
            var bestClass = 0
            var bestConf = 0f
            for (c in 0 until numClasses) {
                val conf = det[4 + c][a]
                if (conf > bestConf) {
                    bestConf = conf
                    bestClass = c
                }
            }
            if (bestConf < 0.25f) continue

            var cx = det[0][a]
            var cy = det[1][a]
            var bw = det[2][a]
            var bh = det[3][a]
            if (cx <= 2f && cy <= 2f && bw <= 2f && bh <= 2f) {
                cx *= INPUT_SIZE
                cy *= INPUT_SIZE
                bw *= INPUT_SIZE
                bh *= INPUT_SIZE
            }
            val x1 = (cx - bw * 0.5f).coerceIn(0f, INPUT_SIZE.toFloat())
            val y1 = (cy - bh * 0.5f).coerceIn(0f, INPUT_SIZE.toFloat())
            val x2 = (cx + bw * 0.5f).coerceIn(0f, INPUT_SIZE.toFloat())
            val y2 = (cy + bh * 0.5f).coerceIn(0f, INPUT_SIZE.toFloat())
            if (x2 - x1 < 4f || y2 - y1 < 4f) continue

            val coeffs = FloatArray(32)
            val coeffBase = 4 + numClasses
            for (k in 0 until 32) {
                coeffs[k] = if (coeffBase + k < det.size) det[coeffBase + k][a] else 0f
            }
            candidates.add(Detection(bestClass, bestConf, x1, y1, x2, y2, coeffs))
        }

        candidates.sortByDescending { it.conf }
        val kept = mutableListOf<Detection>()
        for (cand in candidates) {
            var suppressed = false
            for (k in kept) {
                if (cand.classId == k.classId && iou(cand, k) > 0.45f) {
                    suppressed = true
                    break
                }
            }
            if (!suppressed) {
                kept.add(cand)
                if (kept.size >= 24) break
            }
        }
        return kept
    }

    private fun iou(a: Detection, b: Detection): Float {
        val ix1 = max(a.x1, b.x1)
        val iy1 = max(a.y1, b.y1)
        val ix2 = min(a.x2, b.x2)
        val iy2 = min(a.y2, b.y2)
        val inter = max(0f, ix2 - ix1) * max(0f, iy2 - iy1)
        val areaA = (a.x2 - a.x1) * (a.y2 - a.y1)
        val areaB = (b.x2 - b.x1) * (b.y2 - b.y1)
        val union = (areaA + areaB - inter).coerceAtLeast(1e-5f)
        return inter / union
    }

    private fun runYoloSegInference(
        source: Bitmap,
        type: DetectedObjectType,
        tapX: Float,
        tapY: Float
    ): Bitmap {
        val inf = runYoloInferenceRaw(source)
        val lb = inf.box
        val detections = inf.detections
        val chosen = when (type) {
            DetectedObjectType.PERSON -> detections.filter { it.classId == 0 }
            DetectedObjectType.MOTORCYCLE -> detections.filter { it.classId == 3 || it.classId == 1 }
            DetectedObjectType.FULL_SUBJECT, DetectedObjectType.BACKGROUND -> mainSubject(detections, lb)
            DetectedObjectType.TAP_SELECT -> {
                val tx = tapX * lb.newW + lb.padX
                val ty = tapY * lb.newH + lb.padY
                listOfNotNull(
                    detections.filter { tx in it.x1..it.x2 && ty in it.y1..it.y2 }
                        .minByOrNull { (it.x2 - it.x1) * (it.y2 - it.y1) }
                )
            }
            DetectedObjectType.SKY -> emptyList()
        }

        if (chosen.isEmpty()) {
            if (type == DetectedObjectType.TAP_SELECT) {
                activeBackend = "Seleksi Warna Offline"
                return generateFloodMask(source, tapX, tapY)
            }
            fail("Objek '${type.label}' tidak terdeteksi")
            return emptyMask(source)
        }
        return decodeMask(source, inf, chosen, invert = (type == DetectedObjectType.BACKGROUND))
    }

    /** Subjek utama (besar dan dekat tengah) beserta orang/kendaraan yang menempel padanya. */
    private fun mainSubject(detections: List<Detection>, lb: Letterbox): List<Detection> {
        val candidates = detections.filter { it.classId in FOREGROUND_CLASSES }.ifEmpty { detections }
        val main = candidates.maxByOrNull { d ->
            val cx = ((d.x1 + d.x2) * 0.5f - lb.padX) / lb.newW - 0.5f
            val cy = ((d.y1 + d.y2) * 0.5f - lb.padY) / lb.newH - 0.5f
            (d.x2 - d.x1) * (d.y2 - d.y1) * d.conf * (1f - hypot(cx, cy).coerceAtMost(0.8f))
        } ?: return emptyList()
        return candidates.filter { d ->
            val inter = max(0f, min(main.x2, d.x2) - max(main.x1, d.x1)) *
                max(0f, min(main.y2, d.y2) - max(main.y1, d.y1))
            val smaller = min((main.x2 - main.x1) * (main.y2 - main.y1), (d.x2 - d.x1) * (d.y2 - d.y1))
            d === main || inter / smaller.coerceAtLeast(1f) > 0.2f
        }
    }

    private fun detectYoloDistractions(source: Bitmap): Bitmap? {
        val inf = runYoloInferenceRaw(source)
        val subject = mainSubject(inf.detections, inf.box)
        val areaLimit = 0.22f * inf.box.newW * inf.box.newH
        val others = inf.detections.filter { d ->
            subject.none { it === d } && (d.x2 - d.x1) * (d.y2 - d.y1) < areaLimit
        }
        if (others.isEmpty()) return null
        return decodeMask(source, inf, others, invert = false)
    }

    /**
     * Peta probabilitas disampel bilinear langsung ke koordinat foto asli (padding letterbox
     * otomatis terbuang), lalu dipetakan dari 0.42..0.85 menjadi alpha 0..255, lalu tepinya disesuaikan dengan foto.
     */
    private fun decodeMask(
        source: Bitmap,
        inf: Inference,
        chosen: List<Detection>,
        invert: Boolean
    ): Bitmap {
        val protos = inf.protos
        val pCount = protos.size.coerceAtMost(32)
        val ph = protos[0].size
        val pw = protos[0][0].size
        val toProto = pw.toFloat() / INPUT_SIZE
        val prob = FloatArray(pw * ph)
        for (d in chosen) {
            val x1 = ((d.x1 * toProto).toInt() - 2).coerceIn(0, pw - 1)
            val y1 = ((d.y1 * toProto).toInt() - 2).coerceIn(0, ph - 1)
            val x2 = ((d.x2 * toProto).toInt() + 2).coerceIn(0, pw - 1)
            val y2 = ((d.y2 * toProto).toInt() + 2).coerceIn(0, ph - 1)
            for (y in y1..y2) {
                for (x in x1..x2) {
                    var sum = 0f
                    for (k in 0 until pCount) sum += d.coeffs[k] * protos[k][y][x]
                    val p = 1f / (1f + exp(-sum))
                    if (p > prob[y * pw + x]) prob[y * pw + x] = p
                }
            }
        }

        val workScale = min(1f, 1024f / max(source.width, source.height))
        val w = (source.width * workScale).roundToInt().coerceAtLeast(1)
        val h = (source.height * workScale).roundToInt().coerceAtLeast(1)
        val lb = inf.box
        val coarse = FloatArray(w * h)
        for (y in 0 until h) {
            val py = ((lb.padY + (y + 0.5f) * lb.newH / h) * toProto - 0.5f).coerceIn(0f, ph - 1f)
            val y0 = py.toInt()
            val y1 = min(y0 + 1, ph - 1)
            val fy = py - y0
            for (x in 0 until w) {
                val px = ((lb.padX + (x + 0.5f) * lb.newW / w) * toProto - 0.5f).coerceIn(0f, pw - 1f)
                val x0 = px.toInt()
                val x1 = min(x0 + 1, pw - 1)
                val fx = px - x0
                val top = prob[y0 * pw + x0] * (1f - fx) + prob[y0 * pw + x1] * fx
                val bottom = prob[y1 * pw + x0] * (1f - fx) + prob[y1 * pw + x1] * fx
                val value = top * (1f - fy) + bottom * fy
                coarse[y * w + x] = ((value - 0.42f) / 0.43f).coerceIn(0f, 1f)
            }
        }

        val refined = refineEdges(source, coarse, w, h)
        val alpha = IntArray(w * h) { (refined[it] * 255f).roundToInt().coerceIn(0, 255) }
        val tmp = IntArray(w * h)
        boxBlur(alpha, tmp, lineCount = h, len = w, lineStride = w, step = 1, r = 1)
        boxBlur(tmp, alpha, lineCount = w, len = h, lineStride = 1, step = w, r = 1)

        for (i in alpha.indices) {
            val a = if (invert) 255 - alpha[i] else alpha[i]
            alpha[i] = Color.argb(a, 255, 255, 255)
        }
        val small = Bitmap.createBitmap(alpha, w, h, Bitmap.Config.ARGB_8888)
        if (w == source.width && h == source.height) return small
        val full = Bitmap.createScaledBitmap(small, source.width, source.height, true)
        small.recycle()
        return full
    }

    private fun refineEdges(source: Bitmap, mask: FloatArray, w: Int, h: Int): FloatArray {
        val scaled = Bitmap.createScaledBitmap(source, w, h, true)
        val px = IntArray(w * h)
        scaled.getPixels(px, 0, w, 0, 0, w, h)
        if (scaled !== source) scaled.recycle()
        val guide = FloatArray(w * h) { i ->
            val c = px[i]
            val r = Color.red(c)
            val g = Color.green(c)
            val b = Color.blue(c)
            (0.5f * luma(c) + 0.5f * (maxOf(r, g, b) - minOf(r, g, b))) / 255f
        }

        val radius = (max(w, h) / 128).coerceAtLeast(2)
        val meanI = boxMean(guide, w, h, radius)
        val meanP = boxMean(mask, w, h, radius)
        val corrIp = boxMean(FloatArray(w * h) { guide[it] * mask[it] }, w, h, radius)
        val corrIi = boxMean(FloatArray(w * h) { guide[it] * guide[it] }, w, h, radius)
        val a = FloatArray(w * h) { i ->
            (corrIp[i] - meanI[i] * meanP[i]) / (corrIi[i] - meanI[i] * meanI[i] + 0.0016f)
        }
        val b = FloatArray(w * h) { meanP[it] - a[it] * meanI[it] }
        val meanA = boxMean(a, w, h, radius)
        val meanB = boxMean(b, w, h, radius)

        return FloatArray(w * h) { i ->
            if (meanP[i] <= 0.02f || meanP[i] >= 0.98f) mask[i]
            else {
                val q = (meanA[i] * guide[i] + meanB[i]).coerceIn(0f, 1f)
                ((q - 0.15f) / 0.7f).coerceIn(0f, 1f)
            }
        }
    }

    private fun boxMean(src: FloatArray, w: Int, h: Int, r: Int): FloatArray {
        val size = 2 * r + 1
        val tmp = FloatArray(w * h)
        val out = FloatArray(w * h)
        for (y in 0 until h) {
            val row = y * w
            var sum = 0f
            for (i in -r..r) sum += src[row + i.coerceIn(0, w - 1)]
            for (x in 0 until w) {
                tmp[row + x] = sum / size
                sum += src[row + min(x + r + 1, w - 1)] - src[row + max(x - r, 0)]
            }
        }
        for (x in 0 until w) {
            var sum = 0f
            for (i in -r..r) sum += tmp[i.coerceIn(0, h - 1) * w + x]
            for (y in 0 until h) {
                out[y * w + x] = sum / size
                sum += tmp[min(y + r + 1, h - 1) * w + x] - tmp[max(y - r, 0) * w + x]
            }
        }
        return out
    }

    private fun boxBlur(
        src: IntArray, dst: IntArray, lineCount: Int, len: Int, lineStride: Int, step: Int, r: Int
    ) {
        for (line in 0 until lineCount) {
            val start = line * lineStride
            var sum = 0
            for (i in -r..r) sum += src[start + i.coerceIn(0, len - 1) * step]
            for (i in 0 until len) {
                dst[start + i * step] = sum / (2 * r + 1)
                sum += src[start + (i + r + 1).coerceAtMost(len - 1) * step] -
                    src[start + (i - r).coerceAtLeast(0) * step]
            }
        }
    }

    private fun generateSkyMask(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        val mask = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val px = IntArray(w * h)
        source.getPixels(px, 0, w, 0, 0, w, h)
        val out = IntArray(w * h)
        for (y in 0 until (h * 0.65f).toInt()) {
            val yWeight = 1f - (y.toFloat() / (h * 0.65f))
            for (x in 0 until w) {
                val c = px[y * w + x]
                val lum = luma(c) / 255f
                val blueBias = ((Color.blue(c) - Color.red(c)) / 255f).coerceAtLeast(0f)
                val score = (lum * 0.65f + blueBias * 0.85f) * (0.38f + yWeight * 0.62f)
                val alpha = ((score - 0.24f) * 3.2f * 255f).toInt().coerceIn(0, 255)
                out[y * w + x] = Color.argb(alpha, 255, 255, 255)
            }
        }
        mask.setPixels(out, 0, w, 0, 0, w, h)
        return mask
    }

    private fun generateFloodMask(source: Bitmap, tapX: Float, tapY: Float): Bitmap {
        val w = source.width
        val h = source.height
        val mask = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val px = IntArray(w * h)
        source.getPixels(px, 0, w, 0, 0, w, h)
        val tx = (tapX * w).toInt().coerceIn(0, w - 1)
        val ty = (tapY * h).toInt().coerceIn(0, h - 1)
        val seed = px[ty * w + tx]
        val sr = Color.red(seed).toFloat()
        val sg = Color.green(seed).toFloat()
        val sb = Color.blue(seed).toFloat()
        val visited = BooleanArray(w * h)
        val out = IntArray(w * h)
        val queue = ArrayDeque<Int>(4096)
        val startIdx = ty * w + tx
        queue.addLast(startIdx)
        visited[startIdx] = true
        var count = 0
        val maxPixels = (w * h * 0.35f).toInt()
        val dirs = intArrayOf(-1, 1, -w, w)
        while (queue.isNotEmpty() && count < maxPixels) {
            val idx = queue.removeFirst()
            val x = idx % w
            val y = idx / w
            val dist = hypot((x - tx).toFloat() / w, (y - ty).toFloat() / h)
            if (dist > 0.36f) continue
            val c = px[idx]
            val cd = hypot(Color.red(c) - sr, hypot(Color.green(c) - sg, Color.blue(c) - sb))
            if (cd > 68f) continue
            out[idx] = Color.argb(255, 255, 255, 255)
            count++
            for (d in dirs) {
                val nIdx = idx + d
                if (nIdx < 0 || nIdx >= w * h || visited[nIdx]) continue
                val nx = nIdx % w
                if (abs(nx - x) > 1) continue
                visited[nIdx] = true
                queue.addLast(nIdx)
            }
        }
        mask.setPixels(out, 0, w, 0, 0, w, h)
        return mask
    }

    private fun luma(color: Int): Float =
        0.2126f * Color.red(color) + 0.7152f * Color.green(color) + 0.0722f * Color.blue(color)

    fun close() {
        rmbgSession?.close()
        rmbgSession = null
        ortSession?.close()
        ortSession = null
        ortEnv?.close()
        ortEnv = null
    }
}
