package id.web.bearroom.pro.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class CullingMetrics(
    val sharpnessScore: Int,
    val isBlurry: Boolean,
    val isSubjectCropped: Boolean,
    val croppedEdges: List<String> = emptyList(),
    val focusZoneLabel: String = "Subjek Tengah",
)

/**
 * Offline culling analyzer (zero network/cloud):
 * 1. Decodes a compact (~160px) bitmap safely via inSampleSize.
 * 2. Computes Laplacian variance on luminance for focus/blur detection.
 * 3. Compares border-band gradient density vs center contrast to flag large cropped subjects.
 */
object CullingAnalyzer {
    fun analyze(context: Context, uri: Uri): CullingMetrics {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }
        val origMax = max(bounds.outWidth, bounds.outHeight)
        if (origMax <= 0) {
            return CullingMetrics(sharpnessScore = 100, isBlurry = false, isSubjectCropped = false)
        }

        var sample = 1
        while (origMax / sample > 320) sample *= 2

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return CullingMetrics(sharpnessScore = 100, isBlurry = false, isSubjectCropped = false)

        val maxDim = 160
        val scale = min(1f, maxDim.toFloat() / max(decoded.width, decoded.height).toFloat())
        val w = max(16, (decoded.width * scale).roundToInt())
        val h = max(16, (decoded.height * scale).roundToInt())
        val bmp = if (decoded.width != w || decoded.height != h) {
            Bitmap.createScaledBitmap(decoded, w, h, true).also {
                if (it !== decoded) decoded.recycle()
            }
        } else {
            decoded
        }

        return try {
            val pixels = IntArray(w * h)
            bmp.getPixels(pixels, 0, w, 0, 0, w, h)
            val luma = FloatArray(w * h)
            for (i in pixels.indices) {
                val p = pixels[i]
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                luma[i] = 0.2126f * r + 0.7152f * g + 0.0722f * b
            }

            var lapSum = 0.0
            var lapSqSum = 0.0
            var lapCount = 0
            val grad = FloatArray(w * h)
            val lapMap = FloatArray(w * h)

            // Deteksi area kulit / wajah di bagian atas-tengah (fallback ke tengah untuk helm full-face / visor gelap)
            var skinCount = 0
            var faceMinX = w
            var faceMaxX = 0
            var faceMinY = h
            var faceMaxY = 0

            for (y in 1 until h - 1) {
                val row = y * w
                for (x in 1 until w - 1) {
                    val idx = row + x
                    val c = luma[idx]
                    val l = luma[idx - 1]
                    val r = luma[idx + 1]
                    val t = luma[idx - w]
                    val b = luma[idx + w]
                    val lap = (l + r + t + b - 4f * c)
                    lapMap[idx] = lap
                    lapSum += lap.toDouble()
                    lapSqSum += (lap * lap).toDouble()
                    lapCount++
                    grad[idx] = abs(r - l) + abs(b - t)

                    if (x in (w * 0.2f).toInt()..(w * 0.8f).toInt() && y in (h * 0.12f).toInt()..(h * 0.62f).toInt()) {
                        val p = pixels[idx]
                        val pr = (p shr 16) and 0xFF
                        val pg = (p shr 8) and 0xFF
                        val pb = p and 0xFF
                        val cb = 128f - 0.168736f * pr - 0.331264f * pg + 0.5f * pb
                        val cr = 128f + 0.5f * pr - 0.418688f * pg - 0.081312f * pb
                        if (cb in 77f..127f && cr in 133f..173f && c > 35f) {
                            skinCount++
                            if (x < faceMinX) faceMinX = x
                            if (x > faceMaxX) faceMaxX = x
                            if (y < faceMinY) faceMinY = y
                            if (y > faceMaxY) faceMaxY = y
                        }
                    }
                }
            }

            var focusX0 = (w * 0.25f).toInt()
            var focusX1 = (w * 0.75f).toInt()
            var focusY0 = (h * 0.22f).toInt()
            var focusY1 = (h * 0.78f).toInt()
            var focusZoneLabel = "Subjek Tengah"
            if (skinCount >= max(18, (w * h * 0.008f).toInt()) && faceMaxX > faceMinX + 6 && faceMaxY > faceMinY + 6) {
                focusX0 = max(1, faceMinX - 4)
                focusX1 = min(w - 1, faceMaxX + 4)
                focusY0 = max(1, faceMinY - 4)
                focusY1 = min(h - 1, faceMaxY + 4)
                focusZoneLabel = "Wajah/Subjek"
            }

            var subjSum = 0.0
            var subjSq = 0.0
            var subjCount = 0
            for (y in focusY0 until focusY1) {
                val row = y * w
                for (x in focusX0 until focusX1) {
                    val v = lapMap[row + x].toDouble()
                    subjSum += v
                    subjSq += v * v
                    subjCount++
                }
            }

            val globalMean = if (lapCount > 0) lapSum / lapCount else 0.0
            val globalVar = if (lapCount > 0) max(0.0, lapSqSum / lapCount - globalMean * globalMean) else 0.0
            val subjMean = if (subjCount > 0) subjSum / subjCount else 0.0
            val subjVar = if (subjCount > 0) max(0.0, subjSq / subjCount - subjMean * subjMean) else globalVar

            // Bobot 70% area subjek/wajah + 30% frame penuh agar bokeh halus tidak salah dianggap buram
            val lapVar = subjVar * 0.7 + globalVar * 0.3
            val sharpnessScore = min(100.0, (lapVar / 22.0) * 10.0).roundToInt()
            val isBlurry = lapVar < 75.0

            val band = max(3, (min(w, h) * 0.055f).roundToInt())
            var centerSum = 0f
            var centerCount = 0
            for (y in (h * 0.25f).toInt() until (h * 0.75f).toInt()) {
                val row = y * w
                for (x in (w * 0.25f).toInt() until (w * 0.75f).toInt()) {
                    centerSum += grad[row + x]
                    centerCount++
                }
            }
            val centerAvg = if (centerCount > 0) centerSum / centerCount else 1f
            val strongThresh = max(18f, centerAvg * 1.15f)

            fun checkEdge(x0: Int, x1: Int, y0: Int, y1: Int): Boolean {
                var sum = 0f
                var strong = 0
                var count = 0
                for (y in y0 until y1) {
                    val row = y * w
                    for (x in x0 until x1) {
                        val g = grad[row + x]
                        sum += g
                        if (g >= strongThresh) strong++
                        count++
                    }
                }
                if (count == 0 || centerAvg <= 8f) return false
                val mean = sum / count
                val strongRatio = strong.toFloat() / count.toFloat()
                return mean > centerAvg * 1.12f && strongRatio > 0.22f
            }

            val croppedEdges = buildList {
                if (checkEdge(band, w - band, 1, min(h - 1, band + 1))) add("Atas")
                if (checkEdge(band, w - band, max(1, h - band - 1), h - 1)) add("Bawah")
                if (checkEdge(1, min(w - 1, band + 1), band, h - band)) add("Kiri")
                if (checkEdge(max(1, w - band - 1), w - 1, band, h - band)) add("Kanan")
            }

            CullingMetrics(
                sharpnessScore = sharpnessScore,
                isBlurry = isBlurry,
                isSubjectCropped = croppedEdges.isNotEmpty(),
                croppedEdges = croppedEdges,
                focusZoneLabel = focusZoneLabel,
            )
        } finally {
            bmp.recycle()
        }
    }
}
