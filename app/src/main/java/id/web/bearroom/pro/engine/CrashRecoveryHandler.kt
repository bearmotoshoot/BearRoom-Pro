package id.web.bearroom.pro.engine

import android.content.Context
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Uncaught exception safety net that snapshots a lightweight recovery log
 * and runs any registered draft-save callback before delegating to the OS handler.
 */
class CrashRecoveryHandler private constructor(
    private val appContext: Context,
    private val defaultHandler: Thread.UncaughtExceptionHandler?,
) : Thread.UncaughtExceptionHandler {

    override fun uncaughtException(thread: Thread, throwable: Throwable) {
        CrashLog.error(throwable)
        try {
            onBeforeCrash?.invoke()
            val logFile = File(appContext.filesDir, "last_crash_recovery.txt")
            val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
            val summary = buildString {
                appendLine("BearRoom Pro Crash Recovery")
                appendLine("Time: $stamp")
                appendLine("Thread: ${thread.name}")
                appendLine("Message: ${throwable.javaClass.simpleName}: ${throwable.message}")
            }
            logFile.writeText(summary)
        } catch (t: Throwable) {
            Log.e(TAG, "Failed writing crash recovery snapshot", t)
        } finally {
            defaultHandler?.uncaughtException(thread, throwable)
        }
    }

    companion object {
        private const val TAG = "BearRoomCrashGuard"

        @Volatile
        var onBeforeCrash: (() -> Unit)? = null

        fun install(context: Context) {
            val current = Thread.getDefaultUncaughtExceptionHandler()
            if (current is CrashRecoveryHandler) return
            Thread.setDefaultUncaughtExceptionHandler(
                CrashRecoveryHandler(context.applicationContext, current),
            )
        }

        fun consumeLastCrashSummary(context: Context): String? {
            val file = File(context.filesDir, "last_crash_recovery.txt")
            if (!file.exists()) return null
            val text = runCatching { file.readText() }.getOrNull()
            runCatching { file.delete() }
            return text
        }
    }
}
