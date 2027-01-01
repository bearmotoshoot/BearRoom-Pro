package id.web.bearroom.pro.engine

import android.graphics.Bitmap
import android.graphics.Color
import id.web.bearroom.pro.data.CurvePoint
import id.web.bearroom.pro.data.ParametricCurveState
import kotlin.math.exp
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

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

            // Monotone Cubic Hermite tangents (Fritsch-Carlson lengkap) agar tidak overshoot / anjlok di highlight
            val dx = FloatArray(n - 1) { (xs[it + 1] - xs[it]).coerceAtLeast(1e-5f) }
            val dy = FloatArray(n - 1) { ys[it + 1] - ys[it] }
            val sec = FloatArray(n - 1) { dy[it] / dx[it] }

            m[0] = sec[0]
            m[n - 1] = sec[n - 2]
            for (i in 1 until n - 1) {
                m[i] = if (sec[i - 1] * sec[i] <= 0f) 0f else (sec[i - 1] + sec[i]) * 0.5f
            }
            for (i in 0 until n - 1) {
                val s = sec[i]
                if (kotlin.math.abs(s) < 1e-6f) {
                    m[i] = 0f
                    m[i + 1] = 0f
                } else {
                    val alpha = m[i] / s
                    val beta = m[i + 1] / s
                    val h2 = alpha * alpha + beta * beta
                    if (h2 > 9f) {
                        val tau = 3f / kotlin.math.sqrt(h2)
                        m[i] = tau * alpha * s
                        m[i + 1] = tau * beta * s
                    }
                }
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
        val samples = extractHistogramSamples(bitmap)
        return computeLiveHistogram(samples, id.web.bearroom.pro.data.EditState())
    }

    /** Ekstrak ~5.000 piksel sampel sekali per foto agar pembaruan histogram saat geser slider < 1 md. */
    fun extractHistogramSamples(bitmap: Bitmap): IntArray {
        val w = bitmap.width.coerceAtLeast(1)
        val h = bitmap.height.coerceAtLeast(1)
        val step = (maxOf(w, h) / 80).coerceAtLeast(1)
        val cols = (w + step - 1) / step
        val rows = (h + step - 1) / step
        val out = IntArray(cols * rows)
        val row = IntArray(w)
        var outIdx = 0
        var y = 0
        while (y < h && outIdx < out.size) {
            bitmap.getPixels(row, 0, w, 0, y, w, 1)
            var x = 0
            while (x < w && outIdx < out.size) {
                out[outIdx++] = row[x]
                x += step
            }
            y += step
        }
        return if (outIdx == out.size) out else out.copyOf(outIdx)
    }

    /** Hitung histogram RGB real-time berdasarkan setelan cahaya, warna, & kurva aktif. */
    fun computeLiveHistogram(
        samples: IntArray,
        edit: id.web.bearroom.pro.data.EditState
    ): Triple<FloatArray, FloatArray, FloatArray> {
        val rBins = FloatArray(64)
        val gBins = FloatArray(64)
        val bBins = FloatArray(64)
        if (samples.isEmpty()) return Triple(rBins, gBins, bBins)

        val temp = edit.temp / 100f
        val tint = edit.tint / 100f
        val wbR = 1f + temp * 0.24f - tint * 0.05f
        val wbG = 1f + tint * 0.16f
        val wbB = 1f - temp * 0.26f - tint * 0.05f

        val wbPeak = maxOf(1f, wbR, wbG, wbB)
        val conAmt = edit.contrast / 100f
        val shAmt = edit.shadows / 100f
        val hiAmt = edit.highlights / 100f
        val blAmt = edit.blacks / 100f
        val whAmt = edit.whites / 100f
        val satAmt = edit.saturation / 100f
        val vibAmt = edit.vibrance / 100f

        val hasCurve = edit.toneCurve != id.web.bearroom.pro.data.ToneCurveState()
        val parametric = if (edit.toneCurve.mode == id.web.bearroom.pro.data.CurveMode.PARAMETRIC) edit.toneCurve.parametric else null
        val mLut = if (hasCurve) sampleChannelLut(edit.toneCurve.master, parametric) else null
        val rLut = if (hasCurve) sampleChannelLut(edit.toneCurve.red) else null
        val gLut = if (hasCurve) sampleChannelLut(edit.toneCurve.green) else null
        val bLut = if (hasCurve) sampleChannelLut(edit.toneCurve.blue) else null

        val rgb = FloatArray(3)

        for (c in samples) {
            var r = ((c ushr 16) and 0xFF) / 255f
            var g = ((c ushr 8) and 0xFF) / 255f
            var b = (c and 0xFF) / 255f

            rgb[0] = r * wbR; rgb[1] = g * wbG; rgb[2] = b * wbB
            applyTone(rgb, edit.exposure, wbPeak, shAmt, hiAmt, blAmt, whAmt, conAmt)
            r = rgb[0]; g = rgb[1]; b = rgb[2]

            if (mLut != null && rLut != null && gLut != null && bLut != null) {
                val mr = mLut[(r * 255f).toInt().coerceIn(0, 255)]
                val mg = mLut[(g * 255f).toInt().coerceIn(0, 255)]
                val mb = mLut[(b * 255f).toInt().coerceIn(0, 255)]
                r = rLut[(mr * 255f).toInt().coerceIn(0, 255)]
                g = gLut[(mg * 255f).toInt().coerceIn(0, 255)]
                b = bLut[(mb * 255f).toInt().coerceIn(0, 255)]
            }

            if (satAmt != 0f || vibAmt != 0f) {
                rgb[0] = r; rgb[1] = g; rgb[2] = b
                applySaturation(rgb, satAmt, vibAmt)
                r = rgb[0]; g = rgb[1]; b = rgb[2]
            }

            rBins[(r * 63f).toInt().coerceIn(0, 63)]++
            gBins[(g * 63f).toInt().coerceIn(0, 63)]++
            bBins[(b * 63f).toInt().coerceIn(0, 63)]++
        }

        val maxVal = maxOf(rBins.maxOrNull() ?: 1f, gBins.maxOrNull() ?: 1f, bBins.maxOrNull() ?: 1f, 1f)
        for (i in 0 until 64) {
            rBins[i] /= maxVal
            gBins[i] /= maxVal
            bBins[i] /= maxVal
        }
        return Triple(rBins, gBins, bBins)
    }

    private fun toLinear(c: Float): Float =
        if (c <= 0.04045f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f)

    private fun toSrgb(c: Float): Float =
        if (c <= 0.0031308f) c * 12.92f else 1.055f * c.pow(1f / 2.4f) - 0.055f

    private fun smooth(e0: Float, e1: Float, x: Float): Float {
        val t = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /** Harus sama dengan applyTone() di shader. [rgb] diubah langsung. */
    private fun applyTone(
        rgb: FloatArray, ev: Float, peak: Float,
        sh: Float, hi: Float, bl: Float, wh: Float, con: Float
    ) {
        val gain = 2f.pow(ev)
        for (i in 0..2) rgb[i] = toLinear(rgb[i].coerceAtLeast(0f)) * gain
        val white = max(1f, toLinear(peak) * gain)
        val m = maxOf(rgb[0], rgb[1], rgb[2])
        val knee = 0.6f
        if (white > 1.0001f && m > knee) {
            val x = (m - knee) / (1f - knee)
            val xMax = (white - knee) / (1f - knee)
            val f = x * (1f + x / (xMax * xMax)) / (1f + x)
            val scale = (knee + (1f - knee) * min(f, 1f)) / m
            for (i in 0..2) rgb[i] *= scale
        }
        for (i in 0..2) rgb[i] = toSrgb(rgb[i].coerceIn(0f, 1f))

        val lum = 0.2126f * rgb[0] + 0.7152f * rgb[1] + 0.0722f * rgb[2]
        val d = sh * smooth(0.55f, 0f, lum) * 0.42f * (0.2f + lum) +
            hi * smooth(0.45f, 1f, lum) * 0.30f +
            bl * smooth(0.24f, 0f, lum) * 0.22f +
            wh * smooth(0.76f, 1f, lum) * 0.22f
        for (i in 0..2) {
            var c = rgb[i]
            c = (if (d >= 0f) c + d * 1.4f * (1f - c) * sqrt(c + 0.04f) else c * (1f + d)).coerceIn(0f, 1f)
            c = if (con >= 0f) c + (c * c * (3f - 2f * c) - c) * con * 0.8f else (c - 0.5f) * (1f + con * 0.5f) + 0.5f
            rgb[i] = c.coerceIn(0f, 1f)
        }
    }

    /** Harus sama dengan blok Vibrance + safeSaturate() di shader. */
    private fun applySaturation(rgb: FloatArray, sat: Float, vib: Float) {
        val mx = maxOf(rgb[0], rgb[1], rgb[2])
        val mn = minOf(rgb[0], rgb[1], rgb[2])
        val s = (mx - mn) / (mx + 1e-4f)
        val skin = if (rgb[0] > rgb[1] && rgb[1] > rgb[2]) 0.75f else 1f
        var f = (1f + sat + vib * (1f - s * 0.85f) * skin * 0.65f).coerceAtLeast(0f)
        val l = 0.2126f * rgb[0] + 0.7152f * rgb[1] + 0.0722f * rgb[2]
        if (f > 1f) {
            var limit = 100f
            for (i in 0..2) {
                val d = rgb[i] - l
                if (d > 1e-4f) limit = min(limit, (1f - l) / d)
                else if (d < -1e-4f) limit = min(limit, l / -d)
            }
            val room = (limit - 1f).coerceAtLeast(1e-4f)
            f = 1f + room * (1f - exp(-(f - 1f) / room))
        }
        for (i in 0..2) rgb[i] = (l + (rgb[i] - l) * f).coerceIn(0f, 1f)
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
        // Koreksi EV dihitung di ruang linear, hanya separuh jarak agar suasana foto terjaga,
        // dan dibatasi agar bagian terang (p95) tidak didorong melewati putih.
        val targetEv = log2(toLinear(0.47f) / toLinear(avgL.coerceAtLeast(0.04f))) * 0.5f
        val headroom = log2(toLinear(0.97f) / toLinear((p95 / 255f).coerceAtLeast(0.04f))).coerceAtLeast(0f) + 0.3f
        val exposure = min(targetEv, headroom).coerceIn(-1.2f, 1.2f)
        val contrast = ((165f - spread) * 0.25f).coerceIn(-15f, 35f)
        val highlights = (if (p95 > 230) -22f else -10f).coerceIn(-35f, 35f)
        val shadows = (if (p05 < 32) 22f else 10f).coerceIn(-35f, 35f)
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

    /** Render cepat pratinjau Preset pada bitmap kecil (mis. 72px) untuk kartu Preset ala Lightroom. */
    fun renderPresetThumbnail(source: Bitmap, edit: id.web.bearroom.pro.data.EditState): Bitmap {
        val w = source.width.coerceAtLeast(1)
        val h = source.height.coerceAtLeast(1)
        val px = IntArray(w * h)
        source.getPixels(px, 0, w, 0, 0, w, h)

        val temp = edit.temp / 100f
        val tint = edit.tint / 100f
        val wbR = 1f + temp * 0.24f - tint * 0.05f
        val wbG = 1f + tint * 0.16f
        val wbB = 1f - temp * 0.26f - tint * 0.05f
        val conAmt = edit.contrast / 100f
        val shAmt = edit.shadows / 100f
        val hiAmt = edit.highlights / 100f
        val blAmt = edit.blacks / 100f
        val whAmt = edit.whites / 100f
        val satAmt = edit.saturation / 100f
        val vibAmt = edit.vibrance / 100f
        val isBw = edit.colorMixer.isBlackAndWhite || satAmt <= -0.99f

        val hasCurve = edit.toneCurve != id.web.bearroom.pro.data.ToneCurveState()
        val param = if (edit.toneCurve.mode == id.web.bearroom.pro.data.CurveMode.PARAMETRIC) edit.toneCurve.parametric else null
        val mLut = if (hasCurve) sampleChannelLut(edit.toneCurve.master, param) else null

        fun wheelRgb(wh: id.web.bearroom.pro.data.ColorWheel): FloatArray {
            val s = (wh.saturation / 100f).coerceIn(0f, 1f)
            val rad = Math.toRadians(wh.hue.toDouble())
            return floatArrayOf(
                (kotlin.math.cos(rad) * s).toFloat(),
                (kotlin.math.cos(rad - 2.0 * Math.PI / 3.0) * s).toFloat(),
                (kotlin.math.cos(rad + 2.0 * Math.PI / 3.0) * s).toFloat()
            )
        }
        val gSh = wheelRgb(edit.colorGrading.shadows)
        val gHi = wheelRgb(edit.colorGrading.highlights)
        val gGl = wheelRgb(edit.colorGrading.global)

        for (i in px.indices) {
            val c = px[i]
            val rgb = floatArrayOf(
                (((c ushr 16) and 0xFF) / 255f) * wbR,
                (((c ushr 8) and 0xFF) / 255f) * wbG,
                ((c and 0xFF) / 255f) * wbB
            )
            applyTone(rgb, edit.exposure, maxOf(1f, wbR, wbG, wbB), shAmt, hiAmt, blAmt, whAmt, conAmt)
            var r = rgb[0]
            var g = rgb[1]
            var b = rgb[2]

            if (mLut != null) {
                r = mLut[(r * 255f).toInt().coerceIn(0, 255)]
                g = mLut[(g * 255f).toInt().coerceIn(0, 255)]
                b = mLut[(b * 255f).toInt().coerceIn(0, 255)]
            }

            val l2 = 0.2126f * r + 0.7152f * g + 0.0722f * b
            r = (r + gSh[0] * (1f - l2) * 0.30f + gHi[0] * l2 * 0.30f + gGl[0] * 0.22f).coerceIn(0f, 1f)
            g = (g + gSh[1] * (1f - l2) * 0.30f + gHi[1] * l2 * 0.30f + gGl[1] * 0.22f).coerceIn(0f, 1f)
            b = (b + gSh[2] * (1f - l2) * 0.30f + gHi[2] * l2 * 0.30f + gGl[2] * 0.22f).coerceIn(0f, 1f)

            if (isBw) {
                val bw = (0.2126f * r + 0.7152f * g + 0.0722f * b).coerceIn(0f, 1f)
                r = bw; g = bw; b = bw
            } else if (satAmt != 0f || vibAmt != 0f) {
                rgb[0] = r; rgb[1] = g; rgb[2] = b
                applySaturation(rgb, satAmt, vibAmt)
                r = rgb[0]; g = rgb[1]; b = rgb[2]
            }

            px[i] = Color.argb(255, (r * 255f).toInt().coerceIn(0, 255), (g * 255f).toInt().coerceIn(0, 255), (b * 255f).toInt().coerceIn(0, 255))
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }
}

