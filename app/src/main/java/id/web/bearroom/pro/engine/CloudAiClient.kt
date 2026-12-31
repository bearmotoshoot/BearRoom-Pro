package id.web.bearroom.pro.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Base64
import id.web.bearroom.pro.data.CloudflareCredentials
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedWriter
import java.io.ByteArrayOutputStream
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

data class NormalizedBox(
    val ymin: Float,
    val xmin: Float,
    val ymax: Float,
    val xmax: Float,
    val label: String = ""
)

data class CloudAiResult<T>(
    val value: T? = null,
    val usedSlot: Int = 0,
    val errorNote: String? = null
)

/**
 * Klien Cloud AI resmi:
 * 1. Gemini 3.5 Flash Lite (`gemini-3.5-flash-lite`) untuk Smart Object Finder & Masking presisi.
 * 2. Cloudflare Workers AI (`@cf/runwayml/stable-diffusion-v1-5-inpainting`) untuk Hapus Objek Generatif & Regenerasi.
 * Mendukung rotasi otomatis antar 2 slot API Key jika Slot #1 limit (429) atau gagal autentikasi.
 */
object CloudAiClient {

    private const val GEMINI_MODEL = "gemini-3.5-flash-lite"
    private const val CLOUDFLARE_INPAINT_MODEL = "@cf/runwayml/stable-diffusion-v1-5-inpainting"

    fun isNetworkConnected(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /**
     * Meminta `gemini-3.5-flash-lite` mendeteksi bounding box ternormalisasi [ymin, xmin, ymax, xmax] (0..1000)
     * untuk query objek atau titik ketukan.
     */
    suspend fun detectObjectsWithGemini(
        source: Bitmap,
        targetDescription: String,
        geminiKeys: List<String>,
        tapX: Float? = null,
        tapY: Float? = null
    ): CloudAiResult<List<NormalizedBox>> = withContext(Dispatchers.IO) {
        val keys = geminiKeys.map { it.trim() }.filter { it.isNotEmpty() }
        if (keys.isEmpty()) {
            return@withContext CloudAiResult(errorNote = "API Key Gemini belum diisi di Pengaturan")
        }

        val scaled = scaleMaxSide(source, 1024)
        val jpegB64 = ByteArrayOutputStream().use { baos ->
            scaled.compress(Bitmap.CompressFormat.JPEG, 84, baos)
            Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
        }
        if (scaled !== source) scaled.recycle()

        val tapHint = if (tapX != null && tapY != null) {
            val ty = (tapY * 1000f).toInt().coerceIn(0, 1000)
            val tx = (tapX * 1000f).toInt().coerceIn(0, 1000)
            " Fokus pada objek tepat di sekitar koordinat titik [y=$ty, x=$tx] (skala 0..1000)."
        } else ""

        val promptText = """
            Temukan seluruh objek yang sesuai dengan target berikut: "$targetDescription".$tapHint
            Kembalikan HANYA array JSON valid dengan format:
            [{"box_2d": [ymin, xmin, ymax, xmax], "label": "nama objek"}]
            Koordinat box_2d wajib bilangan bulat 0 sampai 1000 mengikuti dimensi gambar.
            Jika target tidak ditemukan, kembalikan array kosong [].
        """.trimIndent()

        val bodyJson = JSONObject().apply {
            put("contents", JSONArray().put(
                JSONObject().put("parts", JSONArray().apply {
                    put(JSONObject().put("text", promptText))
                    put(JSONObject().put("inlineData", JSONObject().apply {
                        put("mimeType", "image/jpeg")
                        put("data", jpegB64)
                    }))
                })
            ))
            put("generationConfig", JSONObject().apply {
                put("responseMimeType", "application/json")
                put("temperature", 0.1)
            })
        }.toString()

        var lastError = "Gagal menghubungi Gemini"
        for ((idx, key) in keys.withIndex()) {
            val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$GEMINI_MODEL:generateContent")
            var conn: HttpURLConnection? = null
            try {
                conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 12_000
                    readTimeout = 20_000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    setRequestProperty("x-goog-api-key", key)
                }
                conn.outputStream.use { os ->
                    os.write(bodyJson.toByteArray(StandardCharsets.UTF_8))
                }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val respText = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()
                if (code !in 200..299) {
                    lastError = "Gemini Slot #${idx + 1} HTTP $code"
                    continue
                }
                val boxes = parseGeminiBoxesResponse(respText)
                return@withContext CloudAiResult(value = boxes, usedSlot = idx + 1)
            } catch (t: Throwable) {
                lastError = "Gemini Slot #${idx + 1}: ${t.message ?: "error jaringan"}"
            } finally {
                conn?.disconnect()
            }
        }
        CloudAiResult(errorNote = lastError)
    }

    private fun parseGeminiBoxesResponse(responseJson: String): List<NormalizedBox> {
        val root = JSONObject(responseJson)
        val candidates = root.optJSONArray("candidates") ?: return emptyList()
        if (candidates.length() == 0) return emptyList()
        val parts = candidates.getJSONObject(0)
            .optJSONObject("content")
            ?.optJSONArray("parts") ?: return emptyList()

        val textBuilder = StringBuilder()
        for (i in 0 until parts.length()) {
            textBuilder.append(parts.getJSONObject(i).optString("text", ""))
        }
        var raw = textBuilder.toString().trim()
        if (raw.startsWith("```")) {
            raw = raw.removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        }

        val arr: JSONArray = when {
            raw.startsWith("[") -> JSONArray(raw)
            raw.startsWith("{") -> {
                val obj = JSONObject(raw)
                obj.optJSONArray("objects") ?: obj.optJSONArray("boxes") ?: JSONArray()
            }
            else -> return emptyList()
        }

        val out = mutableListOf<NormalizedBox>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val coords = item.optJSONArray("box_2d") ?: continue
            if (coords.length() < 4) continue
            val y1 = (coords.optDouble(0, 0.0) / 1000.0).toFloat().coerceIn(0f, 1f)
            val x1 = (coords.optDouble(1, 0.0) / 1000.0).toFloat().coerceIn(0f, 1f)
            val y2 = (coords.optDouble(2, 0.0) / 1000.0).toFloat().coerceIn(0f, 1f)
            val x2 = (coords.optDouble(3, 0.0) / 1000.0).toFloat().coerceIn(0f, 1f)
            if (x2 - x1 > 0.008f && y2 - y1 > 0.008f) {
                out.add(NormalizedBox(y1, x1, y2, x2, item.optString("label", "")))
            }
        }
        return out
    }

    /**
     * Menghapus & meregenerasi area mask menggunakan Cloudflare Workers AI
     * (`@cf/runwayml/stable-diffusion-v1-5-inpainting`).
     * [patchBitmap] & [maskBitmap] akan diskalakan ke 512x512 sebelum diunggah.
     */
    suspend fun inpaintWithCloudflare(
        patchBitmap: Bitmap,
        maskBitmap: Bitmap,
        prompt: String,
        variationSeed: Int,
        cloudflareSlots: List<CloudflareCredentials>
    ): CloudAiResult<Bitmap> = withContext(Dispatchers.IO) {
        val slots = cloudflareSlots.filter { it.isValid }
        if (slots.isEmpty()) {
            return@withContext CloudAiResult(errorNote = "API Key Cloudflare belum diisi di Pengaturan")
        }

        val size = 512
        val img512 = Bitmap.createScaledBitmap(patchBitmap, size, size, true)
        val msk512 = Bitmap.createScaledBitmap(maskBitmap, size, size, true)

        // Mask Cloudflare SD Inpainting: putih (255) = area dihapus/diganti, hitam (0) = dipertahankan
        val mPx = IntArray(size * size)
        msk512.getPixels(mPx, 0, size, 0, 0, size, size)
        for (i in mPx.indices) {
            val erase = Color.alpha(mPx[i]) > 32
            mPx[i] = if (erase) Color.WHITE else Color.BLACK
        }
        val bwMask = Bitmap.createBitmap(mPx, size, size, Bitmap.Config.ARGB_8888)

        val imgBytes = ByteArrayOutputStream().use { baos ->
            img512.compress(Bitmap.CompressFormat.JPEG, 92, baos)
            baos.toByteArray()
        }
        val maskBytes = ByteArrayOutputStream().use { baos ->
            bwMask.compress(Bitmap.CompressFormat.PNG, 100, baos)
            baos.toByteArray()
        }
        img512.recycle()
        msk512.recycle()
        bwMask.recycle()

        val safePrompt = prompt.ifBlank {
            "clean seamless natural background texture, realistic photography, matching lighting, no objects"
        }
        val seedVal = 104729 + variationSeed * 7919

        var lastError = "Gagal menghubungi Cloudflare AI"
        for ((idx, slot) in slots.withIndex()) {
            val endpoint = "https://api.cloudflare.com/client/v4/accounts/${slot.accountId}/ai/run/$CLOUDFLARE_INPAINT_MODEL"
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 15_000
                    readTimeout = 45_000
                    doOutput = true
                    setRequestProperty("Authorization", "Bearer ${slot.apiToken}")
                    setRequestProperty("Content-Type", "application/json")
                }

                // Stream uint8 integer JSON arrays langsung agar hemat RAM (hindari alokasi 150K object JSONArray)
                BufferedWriter(OutputStreamWriter(conn.outputStream, StandardCharsets.UTF_8), 32_768).use { w ->
                    w.write("{\"prompt\":")
                    w.write(JSONObject.quote(safePrompt))
                    w.write(",\"num_steps\":20,\"strength\":0.92,\"seed\":")
                    w.write(seedVal.toString())
                    w.write(",\"image\":[")
                    writeUint8Array(w, imgBytes)
                    w.write("],\"mask\":[")
                    writeUint8Array(w, maskBytes)
                    w.write("]}")
                }

                val code = conn.responseCode
                if (code !in 200..299) {
                    lastError = "Cloudflare Slot #${idx + 1} HTTP $code"
                    continue
                }
                val bytes = conn.inputStream.use { it.readBytes() }
                val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                })
                if (decoded != null) {
                    return@withContext CloudAiResult(value = decoded, usedSlot = idx + 1)
                }
                lastError = "Cloudflare Slot #${idx + 1}: respons gambar tidak valid"
            } catch (t: Throwable) {
                lastError = "Cloudflare Slot #${idx + 1}: ${t.message ?: "error jaringan"}"
            } finally {
                conn?.disconnect()
            }
        }
        CloudAiResult(errorNote = lastError)
    }

    private fun writeUint8Array(writer: BufferedWriter, bytes: ByteArray) {
        for (i in bytes.indices) {
            if (i > 0) writer.write(',')
            writer.write((bytes[i].toInt() and 0xFF).toString())
        }
    }

    private fun scaleMaxSide(src: Bitmap, maxSide: Int): Bitmap {
        val curMax = maxOf(src.width, src.height)
        if (curMax <= maxSide) return src
        val ratio = maxSide.toFloat() / curMax
        val nw = (src.width * ratio).toInt().coerceAtLeast(1)
        val nh = (src.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, nw, nh, true)
    }
}
