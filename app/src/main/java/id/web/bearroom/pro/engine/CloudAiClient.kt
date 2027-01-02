package id.web.bearroom.pro.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Base64
import id.web.bearroom.pro.data.AiKeyConfig
import id.web.bearroom.pro.data.CloudflareCredentials
import id.web.bearroom.pro.data.IndexedApiKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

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
    val modelUsed: String = "",
    val errorNote: String? = null,
    val httpCode: Int? = null
)

data class CloudAiDiagnostics(
    val activeGeminiSlot: Int = 0,
    val totalGeminiConfigured: Int = 0,
    val geminiCooldownCount: Int = 0,
    val lastGeminiError: String? = null,
    val activeCloudflareSlot: Int = 0,
    val totalCloudflareConfigured: Int = 0,
    val lastCloudflareModel: String = "",
    val lastCloudflareError: String? = null
) {
    val geminiStatusText: String
        get() = when {
            totalGeminiConfigured == 0 -> "Gemini: Belum ada key diisi (0/11)"
            activeGeminiSlot > 0 -> "Gemini Key #$activeGeminiSlot/${AiKeyConfig.GEMINI_SLOT_COUNT} Aktif"
            else -> "Gemini: $totalGeminiConfigured/${AiKeyConfig.GEMINI_SLOT_COUNT} key siap"
        }

    val cloudflareStatusText: String
        get() = when {
            totalCloudflareConfigured == 0 -> "Cloudflare: Belum ada akun diisi (0/2)"
            activeCloudflareSlot > 0 -> "Cloudflare Akun #$activeCloudflareSlot/${AiKeyConfig.CLOUDFLARE_SLOT_COUNT} Aktif"
            else -> "Cloudflare: $totalCloudflareConfigured/${AiKeyConfig.CLOUDFLARE_SLOT_COUNT} akun siap"
        }
}

/**
 * Klien Cloud AI resmi BearRoom Pro:
 * 1. Gemini 3.5 Flash Lite (`gemini-3.5-flash-lite`) untuk Smart Object Finder & Masking presisi
 *    dengan input gambar terkompresi maks 768px, rotasi Round-Robin 11 slot key, dan cooldown 60 detik.
 * 2. Cloudflare Workers AI FLUX.2 Klein (`multipart/form-data`, `steps=4` terkunci):
 *    - Hapus AI standar: `@cf/black-forest-labs/flux-2-klein-4b`
 *    - Regenerasi kualitas tinggi: `@cf/black-forest-labs/flux-2-klein-9b`
 *    dengan auto-failover antara Akun #1 dan Akun #2.
 */
object CloudAiClient {

    const val GEMINI_MODEL = "gemini-3.5-flash-lite"
    const val CLOUDFLARE_MODEL_FAST = "@cf/black-forest-labs/flux-2-klein-4b"
    const val CLOUDFLARE_MODEL_QUALITY = "@cf/black-forest-labs/flux-2-klein-9b"
    const val FLUX_ERASE_PROMPT =
        "Replace the solid magenta area with the natural background that belongs behind it, matching texture, lighting, perspective and lines. No magenta, no new objects. Keep everything else unchanged."
    private const val FLUX_LOCKED_STEPS = "4"
    private const val GEMINI_MAX_SIDE_PX = 768
    private const val GEMINI_COOLDOWN_MS = 60_000L
    private const val CLOUDFLARE_COOLDOWN_MS = 60_000L

    private val geminiRoundRobinCursor = AtomicInteger(0)
    private val geminiCooldownUntil = ConcurrentHashMap<Int, Long>()
    private val cloudflareCooldownUntil = ConcurrentHashMap<Int, Long>()

    @Volatile private var lastActiveGeminiSlot: Int = 0
    @Volatile private var lastGeminiError: String? = null
    @Volatile private var lastActiveCloudflareSlot: Int = 0
    @Volatile private var lastCloudflareModel: String = ""
    @Volatile private var lastCloudflareError: String? = null

    fun isNetworkConnected(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun getDiagnostics(config: AiKeyConfig): CloudAiDiagnostics {
        val now = System.currentTimeMillis()
        val gSlots = config.indexedGeminiKeys()
        val cSlots = config.activeCloudflareSlots()
        val cooldowns = gSlots.count { (geminiCooldownUntil[it.slotNumber] ?: 0L) > now }
        return CloudAiDiagnostics(
            activeGeminiSlot = lastActiveGeminiSlot.takeIf { slot -> gSlots.any { it.slotNumber == slot } }
                ?: gSlots.firstOrNull()?.slotNumber ?: 0,
            totalGeminiConfigured = gSlots.size,
            geminiCooldownCount = cooldowns,
            lastGeminiError = lastGeminiError,
            activeCloudflareSlot = lastActiveCloudflareSlot.takeIf { slot -> cSlots.any { it.slotNumber == slot } }
                ?: cSlots.firstOrNull()?.slotNumber ?: 0,
            totalCloudflareConfigured = cSlots.size,
            lastCloudflareModel = lastCloudflareModel,
            lastCloudflareError = lastCloudflareError
        )
    }

    fun clearDiagnostics() {
        geminiCooldownUntil.clear()
        cloudflareCooldownUntil.clear()
        lastGeminiError = null
        lastCloudflareError = null
    }

    private fun describeHttpError(code: Int, body: String): String {
        val label = when (code) {
            400 -> "400 Bad Request"
            401 -> "401 Unauthorized"
            403 -> "403 Forbidden"
            404 -> "404 Not Found"
            408 -> "408 Request Timeout"
            410 -> "410 Gone (Model pensiun)"
            413 -> "413 Payload Too Large"
            429 -> "429 Rate Limit / Kuota habis"
            in 500..599 -> "$code Server Error"
            else -> "HTTP $code"
        }
        val detail = extractErrorMessage(body)
        return if (detail.isNotBlank()) "$label · ${detail.take(80)}" else label
    }

    private fun extractErrorMessage(raw: String): String {
        if (raw.isBlank()) return ""
        return runCatching {
            val obj = JSONObject(raw)
            obj.optJSONObject("error")?.optString("message")
                ?.takeIf { it.isNotBlank() }
                ?: obj.optJSONArray("errors")?.optJSONObject(0)?.optString("message")
                ?: ""
        }.getOrDefault("")
    }

    /**
     * Meminta `gemini-3.5-flash-lite` mendeteksi bounding box ternormalisasi [ymin, xmin, ymax, xmax] (0..1000).
     * Gambar otomatis dikompres ke maks 768px dengan rotasi round-robin 11 key + cooldown 60 detik.
     */
    suspend fun detectObjectsWithGemini(
        source: Bitmap,
        targetDescription: String,
        geminiKeys: List<IndexedApiKey>,
        tapX: Float? = null,
        tapY: Float? = null
    ): CloudAiResult<List<NormalizedBox>> = withContext(Dispatchers.IO) {
        val validSlots = geminiKeys.filter { it.value.isNotBlank() }
        if (validSlots.isEmpty()) {
            val err = "API Key Gemini belum diisi di Pengaturan"
            lastGeminiError = err
            return@withContext CloudAiResult(errorNote = err)
        }

        val jpegB64 = try {
            val scaled = scaleMaxSide(source, GEMINI_MAX_SIDE_PX)
            val encoded = ByteArrayOutputStream().use { baos ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 82, baos)
                Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            }
            if (scaled !== source && !scaled.isRecycled) scaled.recycle()
            encoded
        } catch (oom: OutOfMemoryError) {
            val err = "OOM saat mengompres gambar untuk Gemini"
            lastGeminiError = err
            return@withContext CloudAiResult(errorNote = err)
        } catch (t: Throwable) {
            val err = "Gagal menyiapkan gambar: ${t.message ?: "error"}"
            lastGeminiError = err
            return@withContext CloudAiResult(errorNote = err)
        }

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

        val now = System.currentTimeMillis()
        val startOffset = (geminiRoundRobinCursor.getAndIncrement() and Int.MAX_VALUE) % validSlots.size
        val ordered = List(validSlots.size) { i -> validSlots[(startOffset + i) % validSlots.size] }
        val nonCooldown = ordered.filter { (geminiCooldownUntil[it.slotNumber] ?: 0L) <= now }
        // Jika semua key sedang cooldown, tetap coba berurutan sebagai upaya terakhir
        val attemptOrder = if (nonCooldown.isNotEmpty()) nonCooldown else ordered

        var lastErr = "Semua API Key Gemini sedang tidak tersedia"
        var lastCode: Int? = null

        for (slot in attemptOrder) {
            val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$GEMINI_MODEL:generateContent")
            var conn: HttpURLConnection? = null
            try {
                conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 10_000
                    readTimeout = 18_000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    setRequestProperty("x-goog-api-key", slot.value.trim())
                }
                conn.outputStream.use { os ->
                    os.write(bodyJson.toByteArray(StandardCharsets.UTF_8))
                }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val respText = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()

                if (code !in 200..299) {
                    lastCode = code
                    lastErr = "Key #${slot.slotNumber}: ${describeHttpError(code, respText)}"
                    lastGeminiError = lastErr
                    if (code == 429 || code == 403 || code == 408 || code in 500..599) {
                        geminiCooldownUntil[slot.slotNumber] = System.currentTimeMillis() + GEMINI_COOLDOWN_MS
                    }
                    continue
                }

                val boxes = parseGeminiBoxesResponse(respText)
                lastActiveGeminiSlot = slot.slotNumber
                geminiCooldownUntil.remove(slot.slotNumber)
                lastGeminiError = null
                // Geser kursor ke slot berikutnya untuk rotasi round-robin merata
                val idxInValid = validSlots.indexOfFirst { it.slotNumber == slot.slotNumber }
                if (idxInValid >= 0) {
                    geminiRoundRobinCursor.set((idxInValid + 1) % validSlots.size)
                }
                return@withContext CloudAiResult(
                    value = boxes,
                    usedSlot = slot.slotNumber,
                    modelUsed = GEMINI_MODEL
                )
            } catch (_: SocketTimeoutException) {
                geminiCooldownUntil[slot.slotNumber] = System.currentTimeMillis() + GEMINI_COOLDOWN_MS
                lastErr = "Key #${slot.slotNumber}: Timeout (cooldown 60d)"
                lastGeminiError = lastErr
            } catch (t: Throwable) {
                val msg = t.message.orEmpty()
                if (msg.contains("quota", ignoreCase = true) || msg.contains("rate", ignoreCase = true)) {
                    geminiCooldownUntil[slot.slotNumber] = System.currentTimeMillis() + GEMINI_COOLDOWN_MS
                }
                lastErr = "Key #${slot.slotNumber}: ${msg.ifBlank { "error jaringan" }}"
                lastGeminiError = lastErr
            } finally {
                conn?.disconnect()
            }
        }
        CloudAiResult(errorNote = lastErr, httpCode = lastCode, modelUsed = GEMINI_MODEL)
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
     * Menghapus & meregenerasi area mask menggunakan Cloudflare Workers AI FLUX.2 Klein
     * melalui `multipart/form-data` ke `https://api.cloudflare.com/client/v4/accounts/{ACCOUNT_ID}/ai/run/{MODEL_ID}`.
     * - Hapus standar: `@cf/black-forest-labs/flux-2-klein-4b`
     * - Regenerasi:    `@cf/black-forest-labs/flux-2-klein-9b`
     * Field `steps` selalu dikunci ke `"4"`.
     */
    suspend fun inpaintWithCloudflareFlux(
        highlightedCrop: Bitmap,
        cloudflareSlots: List<CloudflareCredentials>,
        isRegenerate: Boolean = false,
        prompt: String = FLUX_ERASE_PROMPT
    ): CloudAiResult<Bitmap> = withContext(Dispatchers.IO) {
        val slots = cloudflareSlots.filter { it.isValid }
        if (slots.isEmpty()) {
            val err = "API Key Cloudflare belum diisi di Pengaturan"
            lastCloudflareError = err
            return@withContext CloudAiResult(errorNote = err)
        }

        val modelId = if (isRegenerate) CLOUDFLARE_MODEL_QUALITY else CLOUDFLARE_MODEL_FAST
        lastCloudflareModel = modelId

        val imgBytes = try {
            ByteArrayOutputStream().use { baos ->
                highlightedCrop.compress(Bitmap.CompressFormat.PNG, 100, baos)
                baos.toByteArray()
            }
        } catch (oom: OutOfMemoryError) {
            val err = "OOM saat mengodekan PNG untuk Cloudflare FLUX.2"
            lastCloudflareError = err
            return@withContext CloudAiResult(errorNote = err, modelUsed = modelId)
        }

        val safePrompt = prompt.ifBlank { FLUX_ERASE_PROMPT }
        val now = System.currentTimeMillis()
        val nonCooldown = slots.filter { (cloudflareCooldownUntil[it.slotNumber] ?: 0L) <= now }
        val attemptOrder = if (nonCooldown.isNotEmpty()) nonCooldown else slots

        var lastErr = "Gagal menghubungi Cloudflare Workers AI"
        var lastCode: Int? = null

        for (slot in attemptOrder) {
            val endpoint = "https://api.cloudflare.com/client/v4/accounts/${slot.accountId.trim()}/ai/run/$modelId"
            val boundary = "----BearRoomFluxBoundary${UUID.randomUUID().toString().replace("-", "")}"
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 15_000
                    readTimeout = 60_000
                    doOutput = true
                    setRequestProperty("Authorization", "Bearer ${slot.apiToken.trim()}")
                    setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
                }

                DataOutputStream(conn.outputStream).use { out ->
                    writeFormField(out, boundary, "prompt", safePrompt)
                    writeFormField(out, boundary, "steps", FLUX_LOCKED_STEPS)
                    writeFileField(out, boundary, "input_image_0", "crop.png", "image/png", imgBytes)
                    out.writeBytes("--$boundary--\r\n")
                    out.flush()
                }

                val code = conn.responseCode
                val contentType = conn.contentType.orEmpty().lowercase()

                if (code !in 200..299) {
                    val errBody = conn.errorStream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()
                    lastCode = code
                    lastErr = "Akun #${slot.slotNumber}: ${describeHttpError(code, errBody)}"
                    lastCloudflareError = lastErr
                    if (code == 429 || code == 403 || code == 408 || code in 500..599) {
                        cloudflareCooldownUntil[slot.slotNumber] = System.currentTimeMillis() + CLOUDFLARE_COOLDOWN_MS
                    }
                    continue
                }

                val rawBytes = conn.inputStream.use { it.readBytes() }
                val decoded = decodeCloudflareImageResponse(rawBytes, contentType)
                if (decoded != null) {
                    lastActiveCloudflareSlot = slot.slotNumber
                    cloudflareCooldownUntil.remove(slot.slotNumber)
                    lastCloudflareError = null
                    return@withContext CloudAiResult(
                        value = decoded,
                        usedSlot = slot.slotNumber,
                        modelUsed = modelId
                    )
                }

                lastErr = "Akun #${slot.slotNumber}: respons gambar FLUX.2 tidak valid"
                lastCloudflareError = lastErr
            } catch (_: SocketTimeoutException) {
                cloudflareCooldownUntil[slot.slotNumber] = System.currentTimeMillis() + CLOUDFLARE_COOLDOWN_MS
                lastErr = "Akun #${slot.slotNumber}: Timeout menghubungi FLUX.2"
                lastCloudflareError = lastErr
            } catch (_: OutOfMemoryError) {
                lastErr = "Akun #${slot.slotNumber}: OOM saat mendekode gambar FLUX.2"
                lastCloudflareError = lastErr
            } catch (t: Throwable) {
                lastErr = "Akun #${slot.slotNumber}: ${t.message ?: "error jaringan"}"
                lastCloudflareError = lastErr
            } finally {
                conn?.disconnect()
            }
        }
        CloudAiResult(errorNote = lastErr, httpCode = lastCode, modelUsed = modelId)
    }

    private fun decodeCloudflareImageResponse(rawBytes: ByteArray, contentType: String): Bitmap? {
        if (rawBytes.isEmpty()) return null
        val opts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        if (contentType.startsWith("image/")) {
            return BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, opts)
        }
        // Cloudflare REST v4 envelope: {"result": {"image": "<base64>"}, "success": true} atau {"image": "<base64>"}
        val asText = runCatching { String(rawBytes, StandardCharsets.UTF_8).trim() }.getOrNull().orEmpty()
        if (asText.startsWith("{")) {
            val b64 = runCatching {
                val obj = JSONObject(asText)
                val nested = obj.optJSONObject("result")?.optString("image").orEmpty()
                nested.ifBlank { obj.optString("image", "") }
            }.getOrDefault("")
            if (b64.isNotBlank()) {
                val cleaned = b64.substringAfter("base64,", b64)
                val imgBytes = runCatching { Base64.decode(cleaned, Base64.DEFAULT) }.getOrNull()
                if (imgBytes != null && imgBytes.isNotEmpty()) {
                    return BitmapFactory.decodeByteArray(imgBytes, 0, imgBytes.size, opts)
                }
            }
        }
        // Fallback: coba decode langsung sebagai bitmap bytes
        return runCatching { BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, opts) }.getOrNull()
    }

    private fun writeFormField(out: DataOutputStream, boundary: String, name: String, value: String) {
        out.writeBytes("--$boundary\r\n")
        out.writeBytes("Content-Disposition: form-data; name=\"$name\"\r\n\r\n")
        out.write(value.toByteArray(StandardCharsets.UTF_8))
        out.writeBytes("\r\n")
    }

    private fun writeFileField(
        out: DataOutputStream,
        boundary: String,
        name: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray
    ) {
        out.writeBytes("--$boundary\r\n")
        out.writeBytes("Content-Disposition: form-data; name=\"$name\"; filename=\"$fileName\"\r\n")
        out.writeBytes("Content-Type: $mimeType\r\n\r\n")
        out.write(bytes)
        out.writeBytes("\r\n")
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
