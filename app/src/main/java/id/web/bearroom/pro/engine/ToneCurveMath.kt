package id.web.bearroom.pro.engine

import android.graphics.Bitmap
import android.graphics.Color
import id.web.bearroom.pro.data.CurvePoint
import id.web.bearroom.pro.data.ParametricCurveState
import kotlin.math.exp

/**
 * Helper interpolasi Natural Cubic Spline untuk Kurva Nada (hingga 16 titik)
 * & kurva parametrik (Sorotan, Terang, Gelap, Bayangan) untuk 1D LUT OpenGL ES 3.0.
 */
object ToneCurveMath {

    fun sampleChannelLut(
        points: List<CurvePoint>,
        parametric: ParametricCurveState? = null
    ): FloatArray {
        val sorted = points.sortedBy { it.x }.ifEmpty {
            listOf(CurvePoint(0f, 0f), CurvePoint(1f, 1f))
        }
        val n = sorted.size
        val out = FloatArray(256)

        if (n < 2) {
            for (i in 0 until 256) out[i] = i / 255f
        } else {
            val xs = FloatArray(n) { sorted[it].x }
            val ys = FloatArray(n) { sorted[it].y }
            val m = FloatArray(n)

            // Monotone Cubic Hermite tangents (Fritsch-Carlson) agar tidak overshoot
            val dx = FloatArray(n - 1) { (xs[it + 1] - xs[it]).coerceAtLeast(1e-5f) }
            val dy = FloatArray(n - 1) { ys[it + 1] - ys[it] }
            val sec = FloatArray(n - 1) { dy[it] / dx[it] }

            m[0] = sec[0]
            m[n - 1] = sec[n - 2]
            for (i in 1 until n - 1) {
                m[i] = if (sec[i - 1] * sec[i] <= 0f) 0f else (sec[i - 1] + sec[i]) * 0.5f
            }

            for (k in 0 until 256) {
                val x = k / 255f
                var y = when {
                    x <= xs[0] -> ys[0]
                    x >= xs[n - 1] -> ys[n - 1]
                    else -> {
                        var seg = 0
                        for (i in 0 until n - 1) {
                            if (x >= xs[i] && x <= xs[i + 1]) {
                                seg = i
                                break
                            }
                        }
                        val h = dx[seg]
                        val t = ((x - xs[seg]) / h).coerceIn(0f, 1f)
                        val t2 = t * t
                        val t3 = t2 * t
                        val h00 = 2f * t3 - 3f * t2 + 1f
                        val h10 = t3 - 2f * t2 + t
                        val h01 = -2f * t3 + 3f * t2
                        val h11 = t3 - t2
                        h00 * ys[seg] + h10 * h * m[seg] + h01 * ys[seg + 1] + h11 * h * m[seg + 1]
                    }
                }
                if (parametric != null) {
                    y += evalParametricDelta(x, parametric)
                }
                out[k] = y.coerceIn(0f, 1f)
            }
        }
        return out
    }

    private fun evalParametricDelta(x: Float, p: ParametricCurveState): Float {
        val sh = (p.shadows / 100f) * 0.16f * gauss(x, 0.18f, 0.16f)
        val dk = (p.darks / 100f) * 0.14f * gauss(x, 0.36f, 0.16f)
        val lt = (p.lights / 100f) * 0.14f * gauss(x, 0.64f, 0.16f)
        val hi = (p.highlights / 100f) * 0.16f * gauss(x, 0.84f, 0.16f)
        return sh + dk + lt + hi
    }

    private fun gauss(x: Float, center: Float, width: Float): Float {
        val d = (x - center) / width
        return exp(-d * d)
    }

    fun computeHistogram(bitmap: Bitmap): Triple<FloatArray, FloatArray, FloatArray> {
        val w = bitmap.width
        val h = bitmap.height
        val step = (maxOf(w, h) / 200).coerceAtLeast(1)
        val rBins = FloatArray(64)
        val gBins = FloatArray(64)
        val bBins = FloatArray(64)
        for (y in 0 until h step step) {
            for (x in 0 until w step step) {
                val c = bitmap.getPixel(x, y)
                rBins[Color.red(c) shr 2]++
                gBins[Color.green(c) shr 2]++
                bBins[Color.blue(c) shr 2]++
            }
        }
        val maxVal = maxOf(rBins.maxOrNull() ?: 1f, gBins.maxOrNull() ?: 1f, bBins.maxOrNull() ?: 1f, 1f)
        for (i in 0 until 64) {
            rBins[i] /= maxVal
            gBins[i] /= maxVal
            bBins[i] /= maxVal
        }
        return Triple(rBins, gBins, bBins)
    }

    /** Koreksi Otomatis 1-Ketuk berbasis statistik luminans & keseimbangan putih RGB. */
    fun computeAutoEnhance(bitmap: Bitmap): id.web.bearroom.pro.data.EditState {
        val w = bitmap.width
        val h = bitmap.height
        val step = (maxOf(w, h) / 140).coerceAtLeast(1)
        var sumR = 0.0; var sumG = 0.0; var sumB = 0.0
        var sumL = 0.0; var count = 0
        val lumaHist = IntArray(256)
        for (y in 0 until h step step) {
            for (x in 0 until w step step) {
                val c = bitmap.getPixel(x, y)
                val r = Color.red(c)
                val g = Color.green(c)
                val b = Color.blue(c)
                val l = (0.2126 * r + 0.7152 * g + 0.0722 * b).toInt().coerceIn(0, 255)
                lumaHist[l]++
                sumR += r; sumG += g; sumB += b; sumL += l; count++
            }
        }
        if (count == 0) return id.web.bearroom.pro.data.EditState()
        val avgL = (sumL / count).toFloat() / 255f
        val avgR = (sumR / count).toFloat()
        val avgG = (sumG / count).toFloat()
        val avgB = (sumB / count).toFloat()

        var acc = 0
        var p05 = 0; var p95 = 255
        for (i in 0..255) {
            acc += lumaHist[i]
            if (acc >= count * 0.05 && p05 == 0) p05 = i
            if (acc >= count * 0.95 && p95 == 255) p95 = i
        }
        val spread = (p95 - p05).toFloat().coerceAtLeast(40f)
        val exposure = ((0.47f - avgL) * 2.2f).coerceIn(-1.2f, 1.4f)
        val contrast = ((165f - spread) * 0.25f).coerceIn(-15f, 32f)
        val highlights = if (p95 > 230) -22f else -10f
        val shadows = if (p05 < 32) 26f else 12f
        val temp = ((avgB - avgR) * 0.28f).coerceIn(-22f, 22f)
        val tint = ((avgG - (avgR + avgB) * 0.5f) * -0.22f).coerceIn(-14f, 14f)

        return id.web.bearroom.pro.data.EditState(
            exposure = (exposure * 100f).toInt() / 100f,
            contrast = contrast,
            highlights = highlights,
            shadows = shadows,
            whites = 8f,
            blacks = -6f,
            temp = temp,
            tint = tint,
            vibrance = 18f,
            clarity = 8f
        )
    }

    /** Estimasi sudut kemiringan cakrawala menggunakan gradien Sobel. */
    fun estimateHorizonAngleDeg(bitmap: Bitmap): Float {
        val w = bitmap.width
        val h = bitmap.height
        val step = (maxOf(w, h) / 160).coerceAtLeast(2)
        val bins = FloatArray(181) // -45..+45 (resolusi 0.5°)
        fun lum(px: Int, py: Int): Float {
            val c = bitmap.getPixel(px.coerceIn(0, w - 1), py.coerceIn(0, h - 1))
            return 0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)
        }
        var y = step
        while (y < h - step) {
            var x = step
            while (x < w - step) {
                val gx = lum(x + step, y) - lum(x - step, y)
                val gy = lum(x, y + step) - lum(x, y - step)
                val mag = kotlin.math.hypot(gx, gy)
                if (mag > 26f) {
                    val deg = Math.toDegrees(kotlin.math.atan2(gy.toDouble(), gx.toDouble())).toFloat()
                    val norm = when {
                        deg in -45f..45f -> deg
                        deg > 45f && deg <= 135f -> deg - 90f
                        deg < -45f && deg >= -135f -> deg + 90f
                        else -> continue
                    }
                    val idx = ((norm + 45f) * 2f).toInt().coerceIn(0, 180)
                    bins[idx] += mag
                }
                x += step
            }
            y += step
        }
        var bestIdx = 90
        var bestVal = 0f
        for (i in 60..120) {
            if (bins[i] > bestVal) {
                bestVal = bins[i]
                bestIdx = i
            }
        }
        val angle = -(bestIdx / 2f - 45f)
        return if (kotlin.math.abs(angle) > 0.3f && kotlin.math.abs(angle) <= 15f) angle else 0f
    }
}

