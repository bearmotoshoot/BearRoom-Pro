package id.web.bearroom.pro.engine

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import java.io.File

/** Catatan diagnosa force close: langkah terakhir, error Java, dan alasan aplikasi ditutup Android. */
object CrashLog {
    @Volatile private var dir: File? = null

    fun init(context: Context) { dir = context.filesDir }

    /** Ditulis langsung ke disk supaya tetap ada walau crash-nya native. */
    @Synchronized
    fun step(text: String) {
        val file = File(dir ?: return, "crash_steps.txt")
        runCatching {
            val lines = if (file.exists()) file.readLines().takeLast(29) else emptyList()
            val rt = Runtime.getRuntime()
            val line = "${System.currentTimeMillis() % 1_000_000} $text (heap ${(rt.totalMemory() - rt.freeMemory()) shr 20}/${rt.maxMemory() shr 20} MB)"
            file.writeText((lines + line).joinToString("\n"))
        }
    }

    fun error(throwable: Throwable) {
        val d = dir ?: return
        runCatching { File(d, "crash_trace.txt").writeText(throwable.stackTraceToString().take(6000)) }
    }

    fun report(context: Context): String = buildString {
        appendLine("${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}")
        if (Build.VERSION.SDK_INT >= 30) {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            am.getHistoricalProcessExitReasons(context.packageName, 0, 5)
                .filter {
                    it.reason == ApplicationExitInfo.REASON_CRASH ||
                        it.reason == ApplicationExitInfo.REASON_CRASH_NATIVE ||
                        it.reason == ApplicationExitInfo.REASON_LOW_MEMORY ||
                        it.reason == ApplicationExitInfo.REASON_ANR ||
                        it.reason == ApplicationExitInfo.REASON_SIGNALED
                }
                .forEach { appendLine("Keluar: reason=${it.reason} status=${it.status} pss=${it.pss / 1024}MB ${it.description.orEmpty()}") }
        }
        listOf("crash_trace.txt", "crash_steps.txt").forEach { name ->
            val file = File(context.filesDir, name)
            if (file.exists()) appendLine("--- $name ---\n${file.readText()}")
        }
    }
}
