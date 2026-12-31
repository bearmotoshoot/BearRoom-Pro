package id.web.bearroom.pro.engine

import android.content.Context
import android.net.Uri
import kotlin.math.floor

/**
 * Parser & Trilinear Sampler 3D LUT (.cube) 100% offline.
 * Mendukung ukuran LUT standar (17³, 33³, 64³) tanpa dependensi eksternal.
 */
data class CubeLut(
    val title: String,
    val size: Int,
    val data: FloatArray // size^3 * 3 (R, G, B)
) {
    fun sample(rIn: Float, gIn: Float, bIn: Float): FloatArray {
        val maxIdx = (size - 1).toFloat()
        val r = rIn.coerceIn(0f, 1f) * maxIdx
        val g = gIn.coerceIn(0f, 1f) * maxIdx
        val b = bIn.coerceIn(0f, 1f) * maxIdx

        val r0 = floor(r).toInt().coerceIn(0, size - 1)
        val g0 = floor(g).toInt().coerceIn(0, size - 1)
        val b0 = floor(b).toInt().coerceIn(0, size - 1)
        val r1 = (r0 + 1).coerceAtMost(size - 1)
        val g1 = (g0 + 1).coerceAtMost(size - 1)
        val b1 = (b0 + 1).coerceAtMost(size - 1)

        val dr = r - r0
        val dg = g - g0
        val db = b - b0

        val c000 = idx(r0, g0, b0)
        val c100 = idx(r1, g0, b0)
        val c010 = idx(r0, g1, b0)
        val c110 = idx(r1, g1, b0)
        val c001 = idx(r0, g0, b1)
        val c101 = idx(r1, g0, b1)
        val c011 = idx(r0, g1, b1)
        val c111 = idx(r1, g1, b1)

        val out = FloatArray(3)
        for (ch in 0..2) {
            val c00 = data[c000 + ch] * (1f - dr) + data[c100 + ch] * dr
            val c10 = data[c010 + ch] * (1f - dr) + data[c110 + ch] * dr
            val c01 = data[c001 + ch] * (1f - dr) + data[c101 + ch] * dr
            val c11 = data[c011 + ch] * (1f - dr) + data[c111 + ch] * dr
            val c0 = c00 * (1f - dg) + c10 * dg
            val c1 = c01 * (1f - dg) + c11 * dg
            out[ch] = (c0 * (1f - db) + c1 * db).coerceIn(0f, 1f)
        }
        return out
    }

    private fun idx(r: Int, g: Int, b: Int): Int = ((b * size + g) * size + r) * 3

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CubeLut) return false
        return title == other.title && size == other.size && data.contentEquals(other.data)
    }

    override fun hashCode(): Int {
        var result = title.hashCode()
        result = 31 * result + size
        result = 31 * result + data.contentHashCode()
        return result
    }
}

object CubeLutParser {
    fun parseFromUri(context: Context, uri: Uri, fallbackName: String = "LUT Kustom"): CubeLut? {
        val text = runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
        }.getOrNull() ?: return null
        return parse(text, fallbackName)
    }

    fun parse(content: String, fallbackName: String = "LUT Kustom"): CubeLut? {
        var title = fallbackName.removeSuffix(".cube")
        var size = 0
        val values = ArrayList<Float>()

        content.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#")) return@forEach
            when {
                line.startsWith("TITLE", ignoreCase = true) -> {
                    title = line.substringAfter(' ').trim().trim('"').ifEmpty { title }
                }
                line.startsWith("LUT_3D_SIZE", ignoreCase = true) -> {
                    size = line.substringAfter(' ').trim().toIntOrNull() ?: 0
                }
                line.startsWith("DOMAIN_", ignoreCase = true) -> Unit
                else -> {
                    val parts = line.split(Regex("\\s+"))
                    if (parts.size >= 3) {
                        val r = parts[0].toFloatOrNull()
                        val g = parts[1].toFloatOrNull()
                        val b = parts[2].toFloatOrNull()
                        if (r != null && g != null && b != null) {
                            values.add(r)
                            values.add(g)
                            values.add(b)
                        }
                    }
                }
            }
        }

        if (size < 2 || values.size != size * size * size * 3) return null
        return CubeLut(title = title, size = size, data = values.toFloatArray())
    }
}
