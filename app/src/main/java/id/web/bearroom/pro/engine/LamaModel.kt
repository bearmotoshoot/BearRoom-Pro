package id.web.bearroom.pro.engine

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Unduhan model LaMa (±208 MB) dan pilihan mode offline Cepat / Kualitas. */
object LamaModel {
    private const val URL_MODEL =
        "https://huggingface.co/Carve/LaMa-ONNX/resolve/c3c0c9e468934d62e79c329e35d82dd09ff8c444/lama_fp32.onnx"
    private const val SHA256 = "1faef5301d78db7dda502fe59966957ec4b79dd64e16f03ed96913c7a4eb68d6"
    private const val SIZE = 208_044_816L
    private const val PREFS = "lama_model"
    private const val KEY_USE = "use_lama"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    var useLama by mutableStateOf(false)
        private set
    var progress by mutableStateOf<Int?>(null) // null = tidak sedang mengunduh
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var downloaded by mutableStateOf(false)
        private set

    fun file(context: Context) = File(context.filesDir, "lama_fp32.onnx")

    fun refresh(context: Context) {
        downloaded = file(context).length() == SIZE
        useLama = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_USE, false)
    }

    fun select(context: Context, lama: Boolean) {
        useLama = lama
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_USE, lama).apply()
    }

    fun download(context: Context) {
        if (progress != null) return
        val app = context.applicationContext
        progress = 0
        error = null
        scope.launch {
            val part = File(app.filesDir, "lama_fp32.part")
            runCatching {
                check(app.filesDir.usableSpace > SIZE + 50_000_000L) { "Penyimpanan tidak cukup" }
                val digest = MessageDigest.getInstance("SHA-256")
                val conn = URL(URL_MODEL).openConnection() as HttpURLConnection
                conn.connectTimeout = 20_000
                conn.readTimeout = 30_000
                try {
                    check(conn.responseCode == 200) { "HTTP ${conn.responseCode}" }
                    conn.inputStream.use { input ->
                        part.outputStream().use { out ->
                            val buf = ByteArray(64 * 1024)
                            var total = 0L
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                digest.update(buf, 0, n)
                                total += n
                                val pct = (total * 100 / SIZE).toInt().coerceAtMost(100)
                                if (pct != progress) progress = pct
                            }
                        }
                    }
                } finally {
                    conn.disconnect()
                }
                val hex = digest.digest().joinToString("") { "%02x".format(it) }
                check(hex == SHA256) { "File rusak, coba lagi" }
                check(part.renameTo(file(app))) { "Gagal menyimpan file" }
                downloaded = true
                select(app, true)
            }.onFailure {
                part.delete()
                error = it.message ?: "Unduhan gagal"
            }
            progress = null
        }
    }
}
