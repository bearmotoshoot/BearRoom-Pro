package id.web.bearroom.pro

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.WindowManager
import androidx.core.content.ContextCompat
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import id.web.bearroom.pro.ui.AppRoute
import id.web.bearroom.pro.ui.EditorScreen
import id.web.bearroom.pro.ui.EditorViewModel
import id.web.bearroom.pro.ui.WorkspaceScreen
import id.web.bearroom.pro.ui.components.ExportSheet
import id.web.bearroom.pro.ui.theme.BearRoomTheme

class MainActivity : ComponentActivity() {

    private val viewModel: EditorViewModel by viewModels()

    // Mendukung batas maksimum galeri perangkat (hingga 5.000 foto per sesi)
    private val pickMultipleMedia = registerForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(
            maxItems = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                MediaStore.getPickImagesMaxLimit().coerceAtLeast(1000)
            } else {
                5000
            }
        )
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importPhotos(uris)
        }
    }

    // Impor 1 folder penuh sekaligus (ideal untuk sesi 1.500–5.000+ foto dari SD Card / DCIM)
    private val pickFolder = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            runCatching {
                contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            viewModel.importFolder(treeUri)
        }
    }

    // Pilih folder output ekspor kustom via Storage Access Framework (SAF)
    private val pickOutputFolder = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            runCatching {
                contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            viewModel.setOutputTreeUri(treeUri)
        }
    }

    // Izin notifikasi runtime Android 13+ agar banner progres & tombol Jeda/Batal ekspor selalu tampil
    private val requestNotificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Ekspor tetap berjalan aman walau izin ditolak */ }

    // Pemilih file preset Lightroom .xmp (100% offline)
    private val pickXmpPreset = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val name = uri.lastPathSegment?.substringAfterLast('/') ?: "Preset XMP"
            viewModel.importXmpPreset(uri, name)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        handleIncomingIntent(intent)

        setContent {
            BearRoomTheme {
                val state by viewModel.uiState.collectAsState()
                val shouldKeepOn = state.keepScreenOn && (state.route == AppRoute.EDITOR || state.exportProgress != null || state.cullingMode)
                LaunchedEffect(shouldKeepOn) {
                    if (shouldKeepOn) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }
                when (state.route) {
                    AppRoute.WORKSPACE -> {
                        WorkspaceScreen(
                            viewModel = viewModel,
                            onImportPhotos = {
                                pickMultipleMedia.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onImportFolder = {
                                pickFolder.launch(null)
                            }
                        )
                        if (state.showExportSheet && state.exportBatchMode) {
                            val isPick = state.exportTargetMode == id.web.bearroom.pro.data.ExportTargetMode.PICKED
                            ExportSheet(
                                isBatchMode = true,
                                batchLabel = if (isPick) "Ekspor Pick" else "Ekspor Terpilih",
                                photoCount = if (isPick) state.pickedCount else state.selectedCount,
                                settings = state.exportSettings,
                                onSettingsChange = viewModel::updateExportSettings,
                                onPickOutputFolder = { pickOutputFolder.launch(null) },
                                onExport = viewModel::startExport,
                                onDismiss = viewModel::dismissExportSheet
                            )
                        }
                    }
                    AppRoute.EDITOR -> {
                        EditorScreen(
                            viewModel = viewModel,
                            onPickOutputFolder = { pickOutputFolder.launch(null) },
                            onImportXmpPreset = { pickXmpPreset.launch(arrayOf("*/*")) }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val uris = mutableListOf<Uri>()
        when (intent.action) {
            Intent.ACTION_VIEW -> intent.data?.let { uris.add(it) }
            Intent.ACTION_SEND -> {
                val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                uri?.let { uris.add(it) }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val list = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
                }
                list?.let { uris.addAll(it) }
            }
        }
        if (uris.isNotEmpty()) viewModel.importPhotos(uris)
    }
}
