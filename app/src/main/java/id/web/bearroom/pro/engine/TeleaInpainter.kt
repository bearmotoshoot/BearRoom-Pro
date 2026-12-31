package id.web.bearroom.pro.engine

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.max
import kotlin.math.min

/**
 * Fast offline Exemplar / Telea-inspired Fast-Marching Inpainting fallback.
 * Guarantees APK runs immediately without crashing if `assets/models/lama_fp32.onnx` is not bundled yet.
 */
object TeleaInpainter {

    fun inpaint(source: Bitmap, mask: Bitmap, passes: Int = 20, seed: Int = 0): Bitmap {
        val w = source.width
        val h = source.height
        val px = IntArray(w * h)
        val mp = IntArray(w * h)
        source.getPixels(px, 0, w, 0, 0, w, h)
        mask.getPixels(mp, 0, w, 0, 0, w, h)

        val unknown = BooleanArray(w * h)
        val rBuf = FloatArray(w * h)
        val gBuf = FloatArray(w * h)
        val bBuf = FloatArray(w * h)

        for (i in px.indices) {
            val c = px[i]
            rBuf[i] = Color.red(c).toFloat()
            gBuf[i] = Color.green(c).toFloat()
            bBuf[i] = Color.blue(c).toFloat()
            unknown[i] = Color.alpha(mp[i]) > 32
        }

        // Bobot arah berbasis seed agar tombol "Regenerasi" menghasilkan variasi tambalan alami
        val dirBias = seed % 4
        val topBias = if (dirBias == 1) 1.55f else 1.0f
        val botBias = if (dirBias == 2) 1.55f else 1.0f
        val sideBias = if (dirBias == 3) 1.45f else 1.0f
        val relaxPasses = (passes + (seed % 3) * 6).coerceIn(10, 42)

        // Phase 1: Inward boundary propagation (Telea onion-peel fill)
        val nextKnown = unknown.copyOf()
        var remaining = unknown.count { it }
        var safety = 0
        while (remaining > 0 && safety < max(w, h)) {
            safety++
            var changed = false
            for (y in 1 until h - 1) {
                for (x in 1 until w - 1) {
                    val idx = y * w + x
                    if (!unknown[idx]) continue
                    var sumR = 0f
                    var sumG = 0f
                    var sumB = 0f
                    var wSum = 0f
                    for (dy in -1..1) {
                        for (dx in -1..1) {
                            if (dx == 0 && dy == 0) continue
                            val nIdx = (y + dy) * w + (x + dx)
                            if (!unknown[nIdx]) {
                                var weight = if (dx == 0 || dy == 0) 1.0f else 0.707f
                                if (dy < 0) weight *= topBias
                                if (dy > 0) weight *= botBias
                                if (dx != 0) weight *= sideBias
                                sumR += rBuf[nIdx] * weight
                                sumG += gBuf[nIdx] * weight
                                sumB += bBuf[nIdx] * weight
                                wSum += weight
                            }
                        }
                    }
                    if (wSum > 0f) {
                        rBuf[idx] = sumR / wSum
                        gBuf[idx] = sumG / wSum
                        bBuf[idx] = sumB / wSum
                        nextKnown[idx] = false
                        changed = true
                        remaining--
                    }
                }
            }
            System.arraycopy(nextKnown, 0, unknown, 0, unknown.size)
            if (!changed) break
        }

        // Phase 2: Iterative harmonic relaxation inside erased region for smooth texture match
        repeat(relaxPasses) {
            for (y in 1 until h - 1) {
                for (x in 1 until w - 1) {
                    val idx = y * w + x
                    if (Color.alpha(mp[idx]) <= 32) continue
                    val n = idx - w
                    val s = idx + w
                    val e = idx + 1
                    val ww = idx - 1
                    rBuf[idx] = (rBuf[n] + rBuf[s] + rBuf[e] + rBuf[ww]) * 0.25f
                    gBuf[idx] = (gBuf[n] + gBuf[s] + gBuf[e] + gBuf[ww]) * 0.25f
                    bBuf[idx] = (bBuf[n] + bBuf[s] + bBuf[e] + bBuf[ww]) * 0.25f
                }
            }
        }

        // Phase 3: Subtle synthetic micro-grain matching when regenerating so area looks organic
        val grainAmp = if (seed > 0) 2.6f else 1.2f
        for (i in px.indices) {
            var r = rBuf[i]
            var g = gBuf[i]
            var b = bBuf[i]
            if (Color.alpha(mp[i]) > 32) {
                val hVal = kotlin.math.sin((i + seed * 97) * 12.9898) * 43758.5453
                val n = ((hVal - kotlin.math.floor(hVal)) - 0.5).toFloat() * grainAmp
                r += n; g += n; b += n
            }
            px[i] = Color.rgb(
                min(255, max(0, r.toInt())),
                min(255, max(0, g.toInt())),
                min(255, max(0, b.toInt()))
            )
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }
}
