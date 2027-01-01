package id.web.bearroom.pro.engine

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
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

/**
 * Segmentasi objek offline berbasis YOLOv8n-Seg ONNX (`assets/models/yolov8n-seg.onnx`, ~13 MB).
 * Mendukung decoding penuh prototype mask 32×160×160 + deteksi 80 kelas COCO (orang, motor, sepeda, mobil, dll),
 * Tap-to-Select berbasis instance mask nyata, serta Deteksi Pengganggu otomatis.
 */
class ObjectSegmenter(private val context: Context) {

    private var ortEnv: OrtEnvironment? = null
    private var ortSession: OrtSession? = null
    var activeBackend: String = "Segmentasi Heuristik Cerdas"
        private set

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
        private const val INPUT_SIZE = 640
        private const val PROTO_SIZE = 160
        private val FOREGROUND_CLASSES = setOf(0, 1, 2, 3, 5, 7, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 26, 28)
    }

    suspend fun initialize(): Boolean = withContext(Dispatchers.IO) {
        if (ortSession != null) return@withContext true
        val exists = runCatching {
            context.assets.open(MODEL_ASSET_PATH).use { true }
        }.getOrDefault(false)

        if (!exists) {
            activeBackend = "Segmentasi Cerdas Offline (yolov8n-seg.onnx tidak ditemukan)"
            return@withContext false
        }

        val cachedModel = File(context.filesDir, "yolov8n-seg.onnx")
        if (!cachedModel.exists() || cachedModel.length() < 1024L * 1024L) {
            runCatching {
                context.assets.open(MODEL_ASSET_PATH).use { inp ->
                    cachedModel.outputStream().use { out -> inp.copyTo(out) }
                }
            }.onFailure {
                activeBackend = "Segmentasi Cerdas Offline"
                return@withContext false
            }
        }

        return@withContext runCatching {
            val env = OrtEnvironment.getEnvironment()
            val opts = OrtSession.SessionOptions().apply {
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                setIntraOpNumThreads(4)
                runCatching { addXnnpack(mapOf("intra_op_num_threads" to "4")) }
            }
            ortEnv = env
            ortSession = env.createSession(cachedModel.absolutePath, opts)
            activeBackend = "YOLOv8n-Seg AI Offline"
            true
        }.getOrElse {
            activeBackend = "Segmentasi Cerdas Offline"
            false
        }
    }

    /**
     * Menghasilkan bitmap mask ARGB (alpha 0..255) berukuran sama dengan [source].
     * Jika mode Online aktif & Gemini API Key tersedia, gunakan `gemini-3.5-flash-lite` (rotasi 11 key)
     * lalu disempurnakan dengan segmentasi YOLOv8n-Seg / foreground-edge di perangkat.
     */
    suspend fun segmentObject(
        source: Bitmap,
        type: DetectedObjectType,
        tapX: Float = 0.5f,
        tapY: Float = 0.5f,
        useOnline: Boolean = false,
        geminiKeys: List<IndexedApiKey> = emptyList()
    ): Bitmap = withContext(Dispatchers.Default) {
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

        if (type == DetectedObjectType.SKY) {
            activeBackend = "Deteksi Langit Offline"
            return@withContext generateSkyMask(source)
        }
        if (initialize() && ortSession != null && ortEnv != null) {
            activeBackend = "YOLOv8n-Seg AI Offline"
            runCatching {
                runYoloSegInference(source, type, tapX, tapY)
            }.getOrElse {
                generateFallbackMask(source, type, tapX, tapY)
            }
        } else {
            activeBackend = "Segmentasi Cerdas Offline"
            generateFallbackMask(source, type, tapX, tapY)
        }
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
     * Mengonversi bounding box dari Gemini 3.5 Flash Lite menjadi mask organik tajam:
     * mencocokkan dengan instance mask YOLOv8n-Seg jika tersedia, atau memakai ekstraksi kontras-tepi lokal.
     */
    private suspend fun refineBoxesToMask(
        source: Bitmap,
        boxes: List<NormalizedBox>,
        invert: Boolean
    ): Bitmap {
        val w = source.width
        val h = source.height
        val combinedAlpha = FloatArray(w * h)

        val yoloResult = if (initialize() && ortSession != null && ortEnv != null) {
            runCatching { runYoloInferenceRaw(source) }.getOrNull()
        } else null

        val srcPixels = IntArray(w * h)
        source.getPixels(srcPixels, 0, w, 0, 0, w, h)

        for (box in boxes) {
            val matchedYolo = yoloResult?.let { (dets, protos) ->
                if (dets.isEmpty() || protos.isEmpty()) null
                else {
                    val bx1 = box.xmin * INPUT_SIZE
                    val by1 = box.ymin * INPUT_SIZE
                    val bx2 = box.xmax * INPUT_SIZE
                    val by2 = box.ymax * INPUT_SIZE
                    val best = dets.maxByOrNull { d ->
                        val ix1 = max(bx1, d.x1)
                        val iy1 = max(by1, d.y1)
                        val ix2 = min(bx2, d.x2)
                        val iy2 = min(by2, d.y2)
                        val inter = max(0f, ix2 - ix1) * max(0f, iy2 - iy1)
                        val areaA = (bx2 - bx1) * (by2 - by1)
                        val areaB = (d.x2 - d.x1) * (d.y2 - d.y1)
                        inter / (areaA + areaB - inter).coerceAtLeast(1e-5f)
                    }
                    if (best != null) {
                        val ix1 = max(bx1, best.x1)
                        val iy1 = max(by1, best.y1)
                        val ix2 = min(bx2, best.x2)
                        val iy2 = min(by2, best.y2)
                        val inter = max(0f, ix2 - ix1) * max(0f, iy2 - iy1)
                        val boxArea = ((bx2 - bx1) * (by2 - by1)).coerceAtLeast(1f)
                        if (inter / boxArea > 0.35f) {
                            val m160 = decodeMergedMask160(listOf(best), protos, invert = false)
                            val scaled = Bitmap.createScaledBitmap(m160, w, h, true)
                            m160.recycle()
                            scaled
                        } else null
                    } else null
                }
            }

            if (matchedYolo != null) {
                val mPx = IntArray(w * h)
                matchedYolo.getPixels(mPx, 0, w, 0, 0, w, h)
                matchedYolo.recycle()
                for (i in combinedAlpha.indices) {
                    val a = Color.alpha(mPx[i]) / 255f
                    if (a > combinedAlpha[i]) combinedAlpha[i] = a
                }
            } else {
                // Ekstraksi foreground berbasis kontras warna tepi kotak + soft elliptical prior
                val x1 = (box.xmin * w).toInt().coerceIn(0, w - 1)
                val y1 = (box.ymin * h).toInt().coerceIn(0, h - 1)
                val x2 = (box.xmax * w).toInt().coerceIn(x1 + 1, w)
                val y2 = (box.ymax * h).toInt().coerceIn(y1 + 1, h)

                var bgR = 0f
                var bgG = 0f
                var bgB = 0f
                var bgCount = 0
                for (x in x1 until x2 step 2) {
                    val cTop = srcPixels[y1 * w + x]
                    val cBot = srcPixels[(y2 - 1) * w + x]
                    bgR += Color.red(cTop) + Color.red(cBot)
                    bgG += Color.green(cTop) + Color.green(cBot)
                    bgB += Color.blue(cTop) + Color.blue(cBot)
                    bgCount += 2
                }
                for (y in y1 until y2 step 2) {
                    val cLeft = srcPixels[y * w + x1]
                    val cRight = srcPixels[y * w + (x2 - 1)]
                    bgR += Color.red(cLeft) + Color.red(cRight)
                    bgG += Color.green(cLeft) + Color.green(cRight)
                    bgB += Color.blue(cLeft) + Color.blue(cRight)
                    bgCount += 2
                }
                val div = bgCount.coerceAtLeast(1).toFloat()
                bgR /= div; bgG /= div; bgB /= div

                val cx = (x1 + x2) * 0.5f
                val cy = (y1 + y2) * 0.5f
                val rx = ((x2 - x1) * 0.52f).coerceAtLeast(1f)
                val ry = ((y2 - y1) * 0.52f).coerceAtLeast(1f)

                for (y in y1 until y2) {
                    val dy = (y - cy) / ry
                    for (x in x1 until x2) {
                        val dx = (x - cx) / rx
                        val radial = hypot(dx, dy)
                        if (radial > 1.15f) continue
                        val c = srcPixels[y * w + x]
                        val dr = Color.red(c) - bgR
                        val dg = Color.green(c) - bgG
                        val db = Color.blue(c) - bgB
                        val colorDiff = hypot(dr, hypot(dg, db)) / 255f
                        val spatialWeight = (1f - (radial / 1.15f)).coerceIn(0f, 1f)
                        val fgScore = (colorDiff * 2.1f * 0.65f + spatialWeight * 0.72f)
                        val prob = ((fgScore - 0.30f) / 0.25f).coerceIn(0f, 1f)
                        val idx = y * w + x
                        if (prob > combinedAlpha[idx]) combinedAlpha[idx] = prob
                    }
                }
            }
        }

        val outPixels = IntArray(w * h)
        for (i in outPixels.indices) {
            val a = ((if (invert) 1f - combinedAlpha[i] else combinedAlpha[i]) * 255f).toInt().coerceIn(0, 255)
            outPixels[i] = Color.argb(a, 255, 255, 255)
        }
        return Bitmap.createBitmap(outPixels, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun runYoloInferenceRaw(source: Bitmap): Pair<List<Detection>, Array<Array<FloatArray>>> {
        val env = ortEnv!!
        val session = ortSession!!
        val scaled = Bitmap.createScaledBitmap(source, INPUT_SIZE, INPUT_SIZE, true)
        val pixels = IntArray(INPUT_SIZE * INPUT_SIZE)
        scaled.getPixels(pixels, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE)
        val plane = INPUT_SIZE * INPUT_SIZE
        val data = FloatArray(3 * plane)
        for (i in 0 until plane) {
            val c = pixels[i]
            data[i] = Color.red(c) / 255f
            data[plane + i] = Color.green(c) / 255f
            data[2 * plane + i] = Color.blue(c) / 255f
        }
        scaled.recycle()

        val tensor = OnnxTensor.createTensor(
            env,
            FloatBuffer.wrap(data),
            longArrayOf(1, 3, INPUT_SIZE.toLong(), INPUT_SIZE.toLong())
        )

        var detections: List<Detection> = emptyList()
        var protos: Array<Array<FloatArray>> = emptyArray()

        tensor.use { t ->
            session.run(mapOf(session.inputNames.first() to t)).use { result ->
                @Suppress("UNCHECKED_CAST")
                var detRaw: Array<FloatArray>? = null
                for (i in 0 until result.size()) {
                    val v = result[i].value
                    if (v is Array<*> && v.isNotEmpty()) {
                        val inner = v[0]
                        if (inner is Array<*> && inner.isNotEmpty()) {
                            val firstElem = inner[0]
                            if (firstElem is FloatArray) {
                                @Suppress("UNCHECKED_CAST")
                                detRaw = inner as Array<FloatArray>
                            } else if (firstElem is Array<*>) {
                                @Suppress("UNCHECKED_CAST")
                                protos = inner as Array<Array<FloatArray>>
                            }
                        }
                    }
                }
                if (detRaw != null) {
                    detections = parseYoloDetections(detRaw)
                }
            }
        }
        return detections to protos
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
        val (detections, protos) = runYoloInferenceRaw(source)
        if (detections.isEmpty() || protos.isEmpty()) {
            return generateFallbackMask(source, type, tapX, tapY)
        }

        val chosen = when (type) {
            DetectedObjectType.PERSON -> detections.filter { it.classId == 0 }
            DetectedObjectType.MOTORCYCLE -> detections.filter { it.classId == 3 || it.classId == 1 }
            DetectedObjectType.FULL_SUBJECT, DetectedObjectType.BACKGROUND -> {
                detections.filter { it.classId in FOREGROUND_CLASSES }.ifEmpty { detections }
            }
            DetectedObjectType.TAP_SELECT -> {
                val tx = tapX * INPUT_SIZE
                val ty = tapY * INPUT_SIZE
                val hitting = detections.filter { tx in it.x1..it.x2 && ty in it.y1..it.y2 }
                    .minByOrNull { (it.x2 - it.x1) * (it.y2 - it.y1) }
                if (hitting != null) listOf(hitting)
                else {
                    val closest = detections.minByOrNull { d ->
                        val cx = (d.x1 + d.x2) * 0.5f
                        val cy = (d.y1 + d.y2) * 0.5f
                        hypot(cx - tx, cy - ty)
                    }
                    if (closest != null) {
                        val dist = hypot(((closest.x1 + closest.x2) * 0.5f - tx) / INPUT_SIZE, ((closest.y1 + closest.y2) * 0.5f - ty) / INPUT_SIZE)
                        if (dist < 0.22f) listOf(closest) else emptyList()
                    } else emptyList()
                }
            }
            DetectedObjectType.SKY -> emptyList()
        }

        if (chosen.isEmpty()) {
            return generateFallbackMask(source, type, tapX, tapY)
        }

        val mask160 = decodeMergedMask160(chosen, protos, invert = (type == DetectedObjectType.BACKGROUND))
        val finalMask = Bitmap.createScaledBitmap(mask160, source.width, source.height, true)
        mask160.recycle()
        return finalMask
    }

    private fun detectYoloDistractions(source: Bitmap): Bitmap? {
        val (detections, protos) = runYoloInferenceRaw(source)
        if (detections.isEmpty() || protos.isEmpty()) return null

        // Subjek terbesar dekat tengah dipertahankan; objek lain di luar/kecil dianggap pengganggu
        val mainSubject = detections.maxByOrNull { (it.x2 - it.x1) * (it.y2 - it.y1) }
        val distractions = detections.filter { d ->
            if (d === mainSubject) return@filter false
            val areaNorm = ((d.x2 - d.x1) * (d.y2 - d.y1)) / (INPUT_SIZE * INPUT_SIZE)
            areaNorm < 0.22f
        }
        if (distractions.isEmpty()) return null

        val mask160 = decodeMergedMask160(distractions, protos, invert = false)
        val finalMask = Bitmap.createScaledBitmap(mask160, source.width, source.height, true)
        mask160.recycle()
        return finalMask
    }

    private fun decodeMergedMask160(
        detections: List<Detection>,
        protos: Array<Array<FloatArray>>,
        invert: Boolean
    ): Bitmap {
        val pCount = protos.size.coerceAtMost(32)
        val ph = protos[0].size.coerceAtMost(PROTO_SIZE)
        val pw = protos[0][0].size.coerceAtMost(PROTO_SIZE)
        val scale = pw.toFloat() / INPUT_SIZE

        val maxProb = FloatArray(pw * ph)
        for (d in detections) {
            val bx1 = (d.x1 * scale).toInt().coerceIn(0, pw - 1)
            val by1 = (d.y1 * scale).toInt().coerceIn(0, ph - 1)
            val bx2 = (d.x2 * scale).toInt().coerceIn(0, pw - 1)
            val by2 = (d.y2 * scale).toInt().coerceIn(0, ph - 1)
            for (y in by1..by2) {
                for (x in bx1..bx2) {
                    var sum = 0f
                    for (k in 0 until pCount) {
                        sum += d.coeffs[k] * protos[k][y][x]
                    }
                    val prob = 1f / (1f + exp(-sum))
                    val idx = y * pw + x
                    if (prob > maxProb[idx]) maxProb[idx] = prob
                }
            }
        }

        val outPixels = IntArray(pw * ph)
        for (i in outPixels.indices) {
            val p = maxProb[i]
            val soft = ((p - 0.38f) / 0.24f).coerceIn(0f, 1f)
            val alpha = ((if (invert) 1f - soft else soft) * 255f).toInt().coerceIn(0, 255)
            outPixels[i] = Color.argb(alpha, 255, 255, 255)
        }
        return Bitmap.createBitmap(outPixels, pw, ph, Bitmap.Config.ARGB_8888)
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

    private fun generateFallbackMask(
        source: Bitmap,
        type: DetectedObjectType,
        tapX: Float,
        tapY: Float
    ): Bitmap {
        val w = source.width
        val h = source.height
        val mask = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(mask)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }

        when (type) {
            DetectedObjectType.SKY -> return generateSkyMask(source)
            DetectedObjectType.FULL_SUBJECT -> canvas.drawOval(RectF(w * 0.24f, h * 0.16f, w * 0.76f, h * 0.88f), paint)
            DetectedObjectType.MOTORCYCLE -> canvas.drawOval(RectF(w * 0.22f, h * 0.44f, w * 0.78f, h * 0.88f), paint)
            DetectedObjectType.PERSON -> canvas.drawOval(RectF(w * 0.34f, h * 0.12f, w * 0.66f, h * 0.56f), paint)
            DetectedObjectType.BACKGROUND -> {
                val subject = generateFallbackMask(source, DetectedObjectType.FULL_SUBJECT, tapX, tapY)
                val sPx = IntArray(w * h)
                subject.getPixels(sPx, 0, w, 0, 0, w, h)
                for (i in sPx.indices) {
                    val a = 255 - Color.alpha(sPx[i])
                    sPx[i] = Color.argb(a, 255, 255, 255)
                }
                mask.setPixels(sPx, 0, w, 0, 0, w, h)
                subject.recycle()
            }
            DetectedObjectType.TAP_SELECT -> {
                // Edge-aware flood-fill region growing dari titik ketukan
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
            }
        }
        return mask
    }

    private fun luma(color: Int): Float =
        0.2126f * Color.red(color) + 0.7152f * Color.green(color) + 0.0722f * Color.blue(color)

    fun close() {
        ortSession?.close()
        ortSession = null
        ortEnv?.close()
        ortEnv = null
    }
}
