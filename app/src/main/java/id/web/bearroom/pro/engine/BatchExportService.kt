package id.web.bearroom.pro.engine

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import id.web.bearroom.pro.MainActivity
import id.web.bearroom.pro.data.ExportSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Pengendali bersama antara EditorViewModel dan BatchExportService
 * sehingga antrean ribuan foto aman dari batas Binder (TransactionTooLargeException).
 */
object BatchExportController {
    val isPaused = AtomicBoolean(false)
    val isCancelled = AtomicBoolean(false)

    private val _progress = MutableStateFlow<ExportProgress?>(null)
    val progress: StateFlow<ExportProgress?> = _progress.asStateFlow()

    private val _pausedState = MutableStateFlow(false)
    val pausedState: StateFlow<Boolean> = _pausedState.asStateFlow()

    private val _lastSummary = MutableStateFlow<ExportBatchSummary?>(null)
    val lastSummary: StateFlow<ExportBatchSummary?> = _lastSummary.asStateFlow()

    @Volatile
    var pendingJobs: List<ExportJob> = emptyList()
    @Volatile
    var pendingSettings: ExportSettings = ExportSettings()
    @Volatile
    var pendingCubeLut: CubeLut? = null
    @Volatile
    var pendingLutStrength: Float = 85f

    fun enqueue(
        jobs: List<ExportJob>,
        settings: ExportSettings,
        cubeLut: CubeLut?,
        lutStrength: Float
    ) {
        pendingJobs = jobs
        pendingSettings = settings
        pendingCubeLut = cubeLut
        pendingLutStrength = lutStrength
        isPaused.set(false)
        isCancelled.set(false)
        _pausedState.value = false
        _lastSummary.value = null
    }

    fun pause() {
        isPaused.set(true)
        _pausedState.value = true
    }

    fun resume() {
        isPaused.set(false)
        _pausedState.value = false
    }

    fun togglePause() {
        if (isPaused.get()) resume() else pause()
    }

    fun cancel() {
        isCancelled.set(true)
        isPaused.set(false)
        _pausedState.value = false
    }

    internal fun updateProgress(p: ExportProgress?) {
        _progress.value = p
    }

    internal fun publishSummary(summary: ExportBatchSummary) {
        _lastSummary.value = summary
    }

    fun clearLastSummary() {
        _lastSummary.value = null
    }
}

/**
 * Foreground Service khusus ekspor batch agar proses ratusan foto 24MP tetap berjalan
 * stabil saat pengguna pindah aplikasi atau layar terkunci, dengan tombol Jeda / Lanjut / Batal.
 */
class BatchExportService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var exportJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE -> {
                BatchExportController.pause()
                BatchExportController.progress.value?.let { notifyProgress(it, true) }
            }
            ACTION_RESUME -> {
                BatchExportController.resume()
                BatchExportController.progress.value?.let { notifyProgress(it, false) }
            }
            ACTION_CANCEL -> {
                BatchExportController.cancel()
                BatchExportController.progress.value?.let { notifyProgress(it.copy(fileName = "Membatalkan..."), false) }
            }
            else -> startExportRun()
        }
        return START_NOT_STICKY
    }

    private fun startExportRun() {
        val jobs = BatchExportController.pendingJobs
        val settings = BatchExportController.pendingSettings
        val lut = BatchExportController.pendingCubeLut
        val lutStrength = BatchExportController.pendingLutStrength
        if (jobs.isEmpty()) {
            stopSelf()
            return
        }

        val initialProg = ExportProgress(0, jobs.size, "Menyiapkan...", 0)
        BatchExportController.updateProgress(initialProg)
        startForegroundSafe(buildNotification(initialProg, false))

        exportJob?.cancel()
        exportJob = scope.launch {
            val summary = BatchExportManager.exportSequential(
                context = applicationContext,
                jobs = jobs,
                settings = settings,
                cubeLut = lut,
                lutStrength = lutStrength,
                isPaused = { BatchExportController.isPaused.get() },
                isCancelled = { BatchExportController.isCancelled.get() }
            ) { progress ->
                BatchExportController.updateProgress(progress)
                notifyProgress(progress, BatchExportController.isPaused.get())
            }
            BatchExportController.publishSummary(summary)
            BatchExportController.updateProgress(null)
            notifyDone(summary, settings.outputSubfolder)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_DETACH)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(false)
            }
            stopSelf()
        }
    }

    private fun startForegroundSafe(notification: Notification) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Ekspor Batch BearRoom Pro",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Progres ekspor foto resolusi tinggi di latar belakang"
                setShowBadge(false)
            }
            mgr.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(progress: ExportProgress, paused: Boolean): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val toggleActionIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, BatchExportService::class.java).apply {
                action = if (paused) ACTION_RESUME else ACTION_PAUSE
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val cancelIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, BatchExportService::class.java).apply { action = ACTION_CANCEL },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val title = if (paused) {
            "Ekspor Dijeda (${progress.currentIndex}/${progress.total})"
        } else {
            "Mengekspor ${progress.currentIndex}/${progress.total} foto"
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle(title)
            .setContentText(progress.fileName)
            .setProgress(100, progress.percent.coerceIn(0, 100), false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent)
            .addAction(0, if (paused) "Lanjut" else "Jeda", toggleActionIntent)
            .addAction(0, "Batal", cancelIntent)
            .build()
    }

    private fun notifyProgress(progress: ExportProgress, paused: Boolean) {
        val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        runCatching { mgr.notify(NOTIFICATION_ID, buildNotification(progress, paused)) }
    }

    private fun notifyDone(summary: ExportBatchSummary, subfolder: String) {
        val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val folder = subfolder.ifBlank { "BearRoomPro" }
        val text = when {
            summary.cancelled -> "Dibatalkan · ${summary.savedUris.size} foto sempat tersimpan"
            summary.skippedCount > 0 -> "Berhasil ${summary.savedUris.size} · Dilewati ${summary.skippedCount}"
            else -> "${summary.savedUris.size} foto tersimpan di Pictures/$folder"
        }
        val done = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload_done)
            .setContentTitle(if (summary.cancelled) "Ekspor Dibatalkan" else "Ekspor Batch Selesai")
            .setContentText(text)
            .setAutoCancel(true)
            .build()
        runCatching { mgr.notify(NOTIFICATION_ID + 1, done) }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        exportJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "bearroom_export"
        const val NOTIFICATION_ID = 4401
        const val ACTION_START = "id.web.bearroom.pro.action.EXPORT_START"
        const val ACTION_PAUSE = "id.web.bearroom.pro.action.EXPORT_PAUSE"
        const val ACTION_RESUME = "id.web.bearroom.pro.action.EXPORT_RESUME"
        const val ACTION_CANCEL = "id.web.bearroom.pro.action.EXPORT_CANCEL"
    }
}
