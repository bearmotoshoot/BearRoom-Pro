package id.web.bearroom.pro.ui

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import id.web.bearroom.pro.data.AiEngineMode
import id.web.bearroom.pro.data.AiKeyConfig
import id.web.bearroom.pro.data.AiKeyVault
import id.web.bearroom.pro.data.AspectRatioOption
import id.web.bearroom.pro.data.ColorGradingState
import id.web.bearroom.pro.data.ColorMixerState
import id.web.bearroom.pro.data.CropState
import id.web.bearroom.pro.data.DetectedObjectType
import id.web.bearroom.pro.data.EditState
import id.web.bearroom.pro.data.ExportSettings
import id.web.bearroom.pro.data.ExportTargetMode
import id.web.bearroom.pro.data.GridFitMode
import id.web.bearroom.pro.data.HistoryEntry
import id.web.bearroom.pro.data.LensBlurMode
import id.web.bearroom.pro.data.MaskAdjustments
import id.web.bearroom.pro.data.MaskLayer
import id.web.bearroom.pro.data.MaskOperation
import id.web.bearroom.pro.data.MaskPoint
import id.web.bearroom.pro.data.MaskType
import id.web.bearroom.pro.data.PhotoDraftRecord
import id.web.bearroom.pro.data.PhotoFlag
import id.web.bearroom.pro.data.PresetItem
import id.web.bearroom.pro.data.PresetRepository
import id.web.bearroom.pro.data.SyncSelection
import id.web.bearroom.pro.data.ToneCurveState
import id.web.bearroom.pro.data.WatermarkMode
import id.web.bearroom.pro.data.WorkspaceDraftStore
import id.web.bearroom.pro.data.WorkspaceFilter
import id.web.bearroom.pro.data.WorkspaceSortBy
import id.web.bearroom.pro.engine.BatchExportController
import id.web.bearroom.pro.engine.BatchExportManager
import id.web.bearroom.pro.engine.BatchExportService
import id.web.bearroom.pro.engine.CloudAiClient
import id.web.bearroom.pro.engine.CloudAiDiagnostics
import id.web.bearroom.pro.engine.CrashRecoveryHandler
import id.web.bearroom.pro.engine.CubeLut
import id.web.bearroom.pro.engine.CubeLutParser
import id.web.bearroom.pro.engine.CullingAnalyzer
import id.web.bearroom.pro.engine.ExifHelper
import id.web.bearroom.pro.engine.ExportJob
import id.web.bearroom.pro.engine.ExportProgress
import id.web.bearroom.pro.engine.ObjectSegmenter
import id.web.bearroom.pro.engine.OnnxInpainter
import id.web.bearroom.pro.engine.PhotoExifInfo
import id.web.bearroom.pro.engine.ToneCurveMath
import id.web.bearroom.pro.engine.XmpPresetParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class PhotoItem(
    val id: String = UUID.randomUUID().toString(),
    val uri: Uri,
    val displayName: String,
    val exifSummary: String = "",
    val editState: EditState = EditState(),
    val undoStack: List<EditState> = emptyList(),
    val redoStack: List<EditState> = emptyList(),
    val historyEntries: List<HistoryEntry> = emptyList(),
    val selectedInWorkspace: Boolean = false,
    val rating: Int = 0, // 0..5
    val flag: PhotoFlag = PhotoFlag.NONE,
    val importedAt: Long = System.currentTimeMillis(),
    val capturedDate: String = "",
    val isBlurry: Boolean? = null,
    val sharpnessScore: Int? = null,
    val isSubjectCropped: Boolean? = null,
    val croppedEdges: List<String> = emptyList()
) {
    val isEdited: Boolean get() = editState.hasEdits()
}

enum class AppRoute { WORKSPACE, EDITOR }

enum class EditorTab(val label: String) {
    CROP("Potong"),
    LIGHT("Cahaya"),
    COLOR("Warna"),
    EFFECTS("Efek"),
    DETAIL("Detail"),
    MASKING("Masking"),
    LENS_BLUR("Blur Lensa"),
    HEAL("Hapus AI"),
    TEXT("Teks"),
    PRESETS("Preset")
}

enum class HealMode(val label: String) {
    BRUSH("Kuas"),
    TAP_OBJECT("Ketuk Objek"),
    CLONE_STAMP("Clone Stamp")
}

data class EditorUiState(
    val route: AppRoute = AppRoute.WORKSPACE,
    val selectionMode: Boolean = false,
    val photos: List<PhotoItem> = emptyList(),
    val activeIndex: Int = 0,
    val activeTab: EditorTab = EditorTab.LIGHT,
    val lightSubTab: Int = 0, // 0 = Dasar, 1 = Kurva
    val colorSubTab: Int = 0, // 0 = Dasar, 1 = Mixer HSL, 2 = Grading, 3 = Kalibrasi
    val maskSubTab: Int = 0,  // 0 = Cahaya, 1 = Warna, 2 = Rentang
    val filmstripExpanded: Boolean = false, // Tersembunyi secara default agar kanvas lega
    val showHistogram: Boolean = true,
    val showShadowClip: Boolean = false,
    val showHighlightClip: Boolean = false,
    val clipboardState: EditState? = null,
    val syncSelection: SyncSelection = SyncSelection(),
    val showSyncDialog: Boolean = false,
    val isCopyMode: Boolean = false,
    val showExportSheet: Boolean = false,
    val exportBatchMode: Boolean = false,
    val exportTargetMode: ExportTargetMode = ExportTargetMode.SELECTED,
    val exportSettings: ExportSettings = ExportSettings(),
    val exportProgress: ExportProgress? = null,
    val isExportPaused: Boolean = false,
    val activeMaskIndex: Int = -1,
    val showMaskOverlay: Boolean = true,
    val maskBrushSize: Float = 42f,
    /** 0 = kuas nonaktif (layer objek), 1 = tambah, 2 = hapus. */
    val maskBrushMode: Int = 0,
    val showObjectPicker: Boolean = false,
    val pendingMaskOp: MaskOperation = MaskOperation.ADD,
    val tapSelectActive: Boolean = false,
    val wbPickMode: Boolean = false,
    val targetColorPickMode: Boolean = false,
    val curvePickMode: Boolean = false,
    val selectedHslIndex: Int = 0,
    val gradingSubTab: Int = 0, // 0=Semua, 1=Bayangan, 2=Midtone, 3=Sorotan, 4=Global
    val cloneSourceNx: Float = -1f,
    val cloneSourceNy: Float = -1f,
    val clonePickingSource: Boolean = true,
    val activeTextLayerId: String? = null,
    val healMode: HealMode = HealMode.BRUSH,
    val eraseBrushSize: Float = 36f,
    val canUndoErase: Boolean = false,
    val canRegenerateErase: Boolean = false,
    val activeEraseBounds: RectF? = null,
    val eraseSeed: Int = 0,
    val presets: List<PresetItem> = PresetRepository.builtInPresets,
    val presetCategoryFilter: String = "Semua",
    val favoritePresetIds: Set<String> = setOf("cine_teal", "nordic_matte"),
    val presetIntensity: Float = 100f,
    val selectedPresetId: String? = null,
    val activeLutName: String? = null,
    val activeCubeLut: CubeLut? = null,
    val lutStrength: Float = 85f,
    val splitCompare: Boolean = false,
    val settingsOpen: Boolean = false,
    val hapticSnap: Boolean = true,
    val keepScreenOn: Boolean = true,
    val showHistoryDialog: Boolean = false,
    val showInfoOverlay: Boolean = false,
    val activePhotoExifInfo: PhotoExifInfo? = null,
    // Organisasi Ruang Kerja untuk 1.500–5.000+ foto ala Lightroom
    val searchQuery: String = "",
    val sortBy: WorkspaceSortBy = WorkspaceSortBy.IMPORT_DESC,
    val filter: WorkspaceFilter = WorkspaceFilter.ALL,
    val dateFilter: String = "",
    val lastEditedPhotoId: String? = null,
    val lastEditedPhotoName: String? = null,
    val cullingMode: Boolean = false,
    val cullingIndex: Int = 0,
    val isAnalyzingCulling: Boolean = false,
    val cullingProgressText: String? = null,
    val gridColumns: Int = 3,
    val gridFitMode: GridFitMode = GridFitMode.CROP,
    val isImporting: Boolean = false,
    val currentBitmap: Bitmap? = null,
    val activeSourceWidthPx: Int = 0,
    val activeSourceHeightPx: Int = 0,
    val presetThumbSource: Bitmap? = null,
    val maskAtlasBitmap: Bitmap? = null,
    val subjectMaskBitmap: Bitmap? = null,
    val statusMessage: String? = null,
    val isInpainting: Boolean = false,
    val isSegmenting: Boolean = false,
    val inpaintBackend: String = "MI-GAN AI",
    val segmentBackend: String = "YOLOv8n-Seg AI",
    val aiConfig: AiKeyConfig = AiKeyConfig(),
    val aiDiagnostics: CloudAiDiagnostics = CloudAiDiagnostics(),
    val smartMaskQuery: String = ""
) {
    val activePhoto: PhotoItem? get() = photos.getOrNull(activeIndex)
    val activeEdit: EditState get() = activePhoto?.editState ?: EditState()
    val selectedCount: Int get() = photos.count { it.selectedInWorkspace }
    val editedCount: Int get() = photos.count { it.isEdited }
    val pickedCount: Int get() = photos.count { it.flag == PhotoFlag.PICK }
    val rejectedCount: Int get() = photos.count { it.flag == PhotoFlag.REJECT }
    val ratedCount: Int get() = photos.count { it.rating > 0 }
    val blurryCount: Int get() = photos.count { it.isBlurry == true }
    val croppedCount: Int get() = photos.count { it.isSubjectCropped == true }
    val availableDates: List<String>
        get() = photos.map { it.capturedDate }.filter { it.isNotBlank() }.distinct().sortedDescending()

    val visibleWorkspacePhotos: List<Pair<Int, PhotoItem>>
        get() {
            val q = searchQuery.trim().lowercase()
            val filtered = photos.mapIndexedNotNull { idx, p ->
                val matchesSearch = q.isEmpty() || p.displayName.lowercase().contains(q)
                val matchesDate = dateFilter.isEmpty() || p.capturedDate == dateFilter
                val matchesFilter = when (filter) {
                    WorkspaceFilter.ALL -> true
                    WorkspaceFilter.EDITED -> p.isEdited
                    WorkspaceFilter.UNEDITED -> !p.isEdited
                    WorkspaceFilter.PICKED -> p.flag == PhotoFlag.PICK
                    WorkspaceFilter.REJECTED -> p.flag == PhotoFlag.REJECT
                    WorkspaceFilter.RATED -> p.rating > 0
                    WorkspaceFilter.BLURRY -> p.isBlurry == true
                    WorkspaceFilter.CROPPED -> p.isSubjectCropped == true
                }
                if (matchesSearch && matchesDate && matchesFilter) idx to p else null
            }
            return when (sortBy) {
                WorkspaceSortBy.IMPORT_DESC -> filtered.sortedByDescending { it.second.importedAt }
                WorkspaceSortBy.IMPORT_ASC -> filtered.sortedBy { it.second.importedAt }
                WorkspaceSortBy.NAME_ASC -> filtered.sortedBy { it.second.displayName.lowercase() }
                WorkspaceSortBy.NAME_DESC -> filtered.sortedByDescending { it.second.displayName.lowercase() }
                WorkspaceSortBy.RATING_DESC -> filtered.sortedByDescending { it.second.rating }
                WorkspaceSortBy.EDITED_FIRST -> filtered.sortedByDescending { if (it.second.isEdited) 1 else 0 }
            }
        }
}

class EditorViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(
        EditorUiState(
            presets = PresetRepository.builtInPresets + PresetRepository.loadCustomPresets(application)
        )
    )
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    private val inpainter by lazy { OnnxInpainter(application) }
    private val segmenter by lazy { ObjectSegmenter(application) }
    private val eraseUndoStack = mutableListOf<Bitmap>()
    private var lastPreEraseBitmap: Bitmap? = null
    private var lastEraseMask: Bitmap? = null
    private val layerMaskBitmaps = LinkedHashMap<String, Bitmap>()
    private var autoSaveJob: Job? = null
    private var loadBitmapJob: Job? = null
    private var cullingJob: Job? = null

    private val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val imageExtensions = setOf(
        "jpg", "jpeg", "png", "webp", "heic", "heif", "dng", "raw", "bmp", "arw", "cr2", "nef", "raf"
    )

    init {
        CrashRecoveryHandler.onBeforeCrash = { saveDraftSync() }
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                // Bersihkan cache lama jika melebihi 150MB agar penyimpanan internal tidak penuh
                val inpaintDir = File(getApplication<Application>().filesDir, "inpaint_cache")
                val maskDir = File(getApplication<Application>().filesDir, "mask_cache")
                listOf(inpaintDir, maskDir).forEach { dir ->
                    if (dir.exists() && dir.isDirectory) {
                        val files = dir.listFiles()
                        if (files != null && files.sumOf { it.length() } > 150L * 1024 * 1024) {
                            files.sortBy { it.lastModified() }
                            for (f in files.take(files.size / 2)) {
                                runCatching { f.delete() }
                            }
                        }
                    }
                }
            }
            val snapshot = WorkspaceDraftStore.loadSnapshot(getApplication())
            val restored = snapshot.items.map { rec ->
                PhotoItem(
                    id = rec.id,
                    uri = Uri.parse(rec.uriString),
                    displayName = rec.displayName,
                    exifSummary = rec.exifSummary,
                    editState = rec.editState,
                    rating = rec.rating,
                    flag = rec.flag,
                    importedAt = rec.importedAt,
                    capturedDate = rec.capturedDate,
                    isBlurry = rec.isBlurry,
                    sharpnessScore = rec.sharpnessScore,
                    isSubjectCropped = rec.isSubjectCropped,
                    croppedEdges = rec.croppedEdges
                )
            }
            val loadedAi = withContext(Dispatchers.IO) {
                AiKeyVault.load(getApplication())
            }
            val crashNote = CrashRecoveryHandler.consumeLastCrashSummary(getApplication())
            _uiState.update {
                val merged = (restored + it.photos).distinctBy { p -> p.uri.toString() }
                it.copy(
                    photos = merged,
                    lastEditedPhotoId = it.lastEditedPhotoId ?: snapshot.lastEditedPhotoId,
                    lastEditedPhotoName = it.lastEditedPhotoName ?: snapshot.lastEditedPhotoName,
                    aiConfig = loadedAi,
                    aiDiagnostics = CloudAiClient.getDiagnostics(loadedAi),
                    inpaintBackend = if (loadedAi.mode == AiEngineMode.ONLINE && loadedAi.activeCloudflareSlots().isNotEmpty()) "FLUX.2 Klein Online" else inpainter.activeBackend,
                    segmentBackend = if (loadedAi.mode == AiEngineMode.ONLINE && loadedAi.indexedGeminiKeys().isNotEmpty()) "Gemini 3.5 Flash Lite" else segmenter.activeBackend,
                    statusMessage = if (crashNote != null) "Draft dipulihkan otomatis setelah penutupan mendadak" else it.statusMessage
                )
            }
            draftRestored = true
            saveDraftSync()
        }
        viewModelScope.launch {
            BatchExportController.progress.collect { prog ->
                _uiState.update { it.copy(exportProgress = prog) }
            }
        }
        viewModelScope.launch {
            BatchExportController.pausedState.collect { paused ->
                _uiState.update { it.copy(isExportPaused = paused) }
            }
        }
        viewModelScope.launch {
            BatchExportController.lastSummary.collect { summary ->
                if (summary != null) {
                    val folder = BatchExportManager.sanitizeSubfolder(_uiState.value.exportSettings.outputSubfolder)
                    val msg = when {
                        summary.cancelled -> "Dibatalkan · ${summary.savedUris.size} foto sempat tersimpan"
                        summary.skippedCount > 0 -> "Berhasil ${summary.savedUris.size} · Dilewati ${summary.skippedCount} foto"
                        else -> "${summary.savedUris.size} foto tersimpan di Pictures/$folder"
                    }
                    _uiState.update {
                        it.copy(
                            exportProgress = null,
                            isExportPaused = false,
                            selectionMode = if (it.exportTargetMode == ExportTargetMode.SELECTED) false else it.selectionMode,
                            statusMessage = msg
                        )
                    }
                    BatchExportController.clearLastSummary()
                }
            }
        }
    }

    private fun toDraftRecords(photos: List<PhotoItem>): List<PhotoDraftRecord> = photos.map { p ->
        PhotoDraftRecord(
            id = p.id,
            uriString = p.uri.toString(),
            displayName = p.displayName,
            exifSummary = p.exifSummary,
            editState = p.editState,
            rating = p.rating,
            flag = p.flag,
            importedAt = p.importedAt,
            capturedDate = p.capturedDate,
            isBlurry = p.isBlurry,
            sharpnessScore = p.sharpnessScore,
            isSubjectCropped = p.isSubjectCropped,
            croppedEdges = p.croppedEdges
        )
    }

    @Volatile
    private var draftRestored = false

    private fun saveDraftSync() {
        if (!draftRestored) return
        val state = _uiState.value
        WorkspaceDraftStore.save(
            getApplication(),
            toDraftRecords(state.photos),
            state.lastEditedPhotoId,
            state.lastEditedPhotoName
        )
    }

    private fun scheduleAutoSave() {
        autoSaveJob?.cancel()
        autoSaveJob = viewModelScope.launch(Dispatchers.IO) {
            delay(500L)
            saveDraftSync()
        }
    }

    private fun resolveDisplayName(ctx: Application, uri: Uri, fallbackIdx: Int): String {
        runCatching {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val name = c.getString(0)
                    if (!name.isNullOrBlank()) return name
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':')
            ?.takeIf { it.isNotBlank() } ?: "IMG_${fallbackIdx + 1}.JPG"
    }

    /** Impor selektif cepat: mendukung 1.500–5.000+ foto tanpa menyalin file asli. */
    fun importPhotos(uris: List<Uri>, preResolvedNames: List<String>? = null) {
        if (uris.isEmpty()) return
        val ctx = getApplication<Application>()
        _uiState.update { it.copy(isImporting = true) }
        viewModelScope.launch(Dispatchers.IO) {
            val baseTime = System.currentTimeMillis()
            val today = dayFmt.format(Date(baseTime))
            val skipHeavyExif = uris.size > 150
            val newItems = uris.take(5000).mapIndexed { idx, uri ->
                val name = preResolvedNames?.getOrNull(idx)?.takeIf { it.isNotBlank() }
                    ?: if (uris.size <= 300) resolveDisplayName(ctx, uri, idx)
                    else uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':') ?: "IMG_${idx + 1}.JPG"
                val exif = if (skipHeavyExif) "" else ExifHelper.readSummary(ctx, uri)
                PhotoItem(
                    uri = uri,
                    displayName = name,
                    exifSummary = exif,
                    importedAt = baseTime + idx,
                    capturedDate = today
                )
            }
            _uiState.update { state ->
                val existingUris = state.photos.mapTo(HashSet()) { it.uri.toString() }
                val unique = newItems.filterNot { it.uri.toString() in existingUris }
                state.copy(
                    photos = (state.photos + unique).take(5000),
                    isImporting = false,
                    statusMessage = "${unique.size} foto ditambahkan (Total ${state.photos.size + unique.size})"
                )
            }
            saveDraftSync()
        }
    }

    /** Impor 1 folder penuh sekaligus secara rekursif ke seluruh subfolder via Storage Access Framework. */
    fun importFolder(treeUri: Uri) {
        val ctx = getApplication<Application>()
        _uiState.update { it.copy(isImporting = true) }
        viewModelScope.launch(Dispatchers.IO) {
            val collectedUris = mutableListOf<Uri>()
            val collectedNames = mutableListOf<String>()
            runCatching {
                val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
                val queue = ArrayDeque<String>()
                val visitedDirs = HashSet<String>()
                queue.addLast(rootDocId)
                visitedDirs.add(rootDocId)

                val projection = arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_MIME_TYPE,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME
                )

                while (queue.isNotEmpty() && collectedUris.size < 5000) {
                    val dirId = queue.removeFirst()
                    val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, dirId)
                    runCatching {
                        ctx.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                            while (cursor.moveToNext() && collectedUris.size < 5000) {
                                val childId = cursor.getString(0) ?: continue
                                val mime = cursor.getString(1) ?: ""
                                val dispName = cursor.getString(2) ?: ""
                                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                                    if (!dispName.startsWith(".") && visitedDirs.add(childId)) {
                                        queue.addLast(childId)
                                    }
                                } else {
                                    val ext = dispName.substringAfterLast('.', "").lowercase()
                                    val isImg = mime.startsWith("image/", ignoreCase = true) || ext in imageExtensions
                                    if (isImg) {
                                        collectedUris.add(DocumentsContract.buildDocumentUriUsingTree(treeUri, childId))
                                        collectedNames.add(dispName.ifBlank { "IMG_${collectedUris.size}.JPG" })
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (collectedUris.isNotEmpty()) {
                importPhotos(collectedUris, collectedNames)
            } else {
                _uiState.update { it.copy(isImporting = false, statusMessage = "Tidak ada file gambar di folder tersebut") }
            }
        }
    }

    fun openEditor(index: Int) {
        val target = _uiState.value.photos.getOrNull(index) ?: return
        clearEraseHistory()
        _uiState.update {
            it.copy(
                activeIndex = index,
                lastEditedPhotoId = target.id,
                lastEditedPhotoName = target.displayName,
                route = AppRoute.EDITOR,
                cullingMode = false,
                activeMaskIndex = -1,
                selectionMode = false,
                canUndoErase = false,
                canRegenerateErase = false,
                activeEraseBounds = null,
                eraseSeed = 0
            )
        }
        loadActiveBitmap()
        scheduleAutoSave()
    }

    fun resumeLastEditedPhoto() {
        val id = _uiState.value.lastEditedPhotoId ?: return
        val idx = _uiState.value.photos.indexOfFirst { it.id == id }
        if (idx >= 0) openEditor(idx)
    }

    fun prevPhoto() {
        val s = _uiState.value
        if (s.photos.size <= 1) return
        val prevIdx = if (s.activeIndex > 0) s.activeIndex - 1 else s.photos.lastIndex
        selectPhotoInFilmstrip(prevIdx)
    }

    fun nextPhoto() {
        val s = _uiState.value
        if (s.photos.size <= 1) return
        val nextIdx = if (s.activeIndex < s.photos.lastIndex) s.activeIndex + 1 else 0
        selectPhotoInFilmstrip(nextIdx)
    }

    fun setDateFilter(date: String) {
        _uiState.update { it.copy(dateFilter = date) }
    }

    fun openCullingMode() {
        if (_uiState.value.visibleWorkspacePhotos.isEmpty()) return
        _uiState.update { it.copy(cullingMode = true, cullingIndex = 0) }
    }

    fun closeCullingMode() {
        _uiState.update { it.copy(cullingMode = false) }
    }

    fun stepCulling(delta: Int) {
        _uiState.update { s ->
            val list = s.visibleWorkspacePhotos
            if (list.isEmpty()) return@update s
            val next = (s.cullingIndex + delta).coerceIn(0, list.lastIndex)
            s.copy(cullingIndex = next)
        }
    }

    /** Analisis offline foto buram (fokus subjek/wajah) paralel terbatas + dapat dibatalkan */
    fun analyzeWorkspaceCulling() {
        val snapshot = _uiState.value.photos
        if (snapshot.isEmpty() || _uiState.value.isAnalyzingCulling) return
        val ctx = getApplication<Application>()
        _uiState.update { it.copy(isAnalyzingCulling = true, cullingProgressText = "Memeriksa 0 / ${snapshot.size}...") }
        cullingJob?.cancel()
        cullingJob = viewModelScope.launch(Dispatchers.IO) {
            val sem = Semaphore(2)
            val done = AtomicInteger(0)
            val results = java.util.concurrent.ConcurrentHashMap<String, id.web.bearroom.pro.engine.CullingMetrics>()
            coroutineScope {
                snapshot.map { p ->
                    async {
                        if (!isActive) return@async
                        sem.withPermit {
                            if (!isActive) return@withPermit
                            runCatching {
                                results[p.id] = CullingAnalyzer.analyze(ctx, p.uri)
                            }
                            val finished = done.incrementAndGet()
                            if (finished == 1 || finished % 5 == 0 || finished == snapshot.size) {
                                _uiState.update { it.copy(cullingProgressText = "Memeriksa $finished / ${snapshot.size}...") }
                            }
                        }
                    }
                }.awaitAll()
            }
            val wasCancelled = !isActive
            var blurTotal = 0
            var cropTotal = 0
            _uiState.update { s ->
                val nextPhotos = s.photos.map { p ->
                    val m = results[p.id] ?: return@map p
                    if (m.isBlurry) blurTotal++
                    if (m.isSubjectCropped) cropTotal++
                    p.copy(
                        isBlurry = m.isBlurry,
                        sharpnessScore = m.sharpnessScore,
                        isSubjectCropped = m.isSubjectCropped,
                        croppedEdges = m.croppedEdges
                    )
                }
                s.copy(
                    photos = nextPhotos,
                    isAnalyzingCulling = false,
                    cullingProgressText = null,
                    statusMessage = if (wasCancelled) {
                        "Analisis dibatalkan (${done.get()}/${snapshot.size})"
                    } else {
                        "Analisis subjek/wajah selesai: $blurTotal buram · $cropTotal terpotong"
                    }
                )
            }
            scheduleAutoSave()
        }
    }

    fun cancelCullingAnalysis() {
        cullingJob?.cancel()
        cullingJob = null
        _uiState.update {
            it.copy(
                isAnalyzingCulling = false,
                cullingProgressText = null,
                statusMessage = "Analisis culling dibatalkan"
            )
        }
    }

    fun backToWorkspace() {
        _uiState.update { it.copy(route = AppRoute.WORKSPACE, tapSelectActive = false) }
    }

    fun toggleSelectionMode() {
        _uiState.update { s ->
            val nextMode = !s.selectionMode
            s.copy(
                selectionMode = nextMode,
                photos = if (!nextMode) s.photos.map { it.copy(selectedInWorkspace = false) } else s.photos
            )
        }
    }

    fun toggleSelectPhoto(index: Int) {
        _uiState.update { s ->
            val updated = s.photos.mapIndexed { i, p ->
                if (i == index) p.copy(selectedInWorkspace = !p.selectedInWorkspace) else p
            }
            s.copy(photos = updated, selectionMode = true)
        }
    }

    fun setSearchQuery(q: String) {
        _uiState.update { it.copy(searchQuery = q) }
    }

    fun setSortBy(sort: WorkspaceSortBy) {
        _uiState.update { it.copy(sortBy = sort) }
    }

    fun setFilter(filter: WorkspaceFilter) {
        _uiState.update { it.copy(filter = filter) }
    }

    fun cycleGridColumns() {
        _uiState.update { s ->
            val next = when (s.gridColumns) {
                3 -> 4
                4 -> 5
                else -> 3
            }
            s.copy(gridColumns = next)
        }
    }

    fun toggleGridFitMode() {
        _uiState.update { s ->
            s.copy(gridFitMode = if (s.gridFitMode == GridFitMode.CROP) GridFitMode.FIT else GridFitMode.CROP)
        }
    }

    fun purgeRejectedPhotos() {
        _uiState.update { s ->
            val count = s.rejectedCount
            if (count == 0) return@update s
            s.copy(
                photos = s.photos.filterNot { it.flag == PhotoFlag.REJECT },
                activeIndex = 0,
                statusMessage = "$count foto ditolak dikeluarkan (file asli aman)"
            )
        }
        scheduleAutoSave()
    }

    fun toggleInfoOverlay() {
        val nextShow = !_uiState.value.showInfoOverlay
        _uiState.update { it.copy(showInfoOverlay = nextShow) }
        if (nextShow) {
            val active = _uiState.value.activePhoto ?: return
            val ctx = getApplication<Application>()
            viewModelScope.launch(Dispatchers.IO) {
                val info = ExifHelper.readDetailedInfo(ctx, active.uri)
                _uiState.update { it.copy(activePhotoExifInfo = info) }
            }
        }
    }

    fun setOutputTreeUri(uri: Uri) {
        _uiState.update {
            it.copy(
                exportSettings = it.exportSettings.copy(outputTreeUri = uri.toString()),
                statusMessage = "Folder output kustom SAF aktif"
            )
        }
    }

    fun setPhotoRating(index: Int, rating: Int) {
        val clamped = rating.coerceIn(0, 5)
        _uiState.update { s ->
            val list = s.photos.toMutableList()
            val item = list.getOrNull(index) ?: return@update s
            list[index] = item.copy(rating = if (item.rating == clamped) 0 else clamped)
            s.copy(photos = list)
        }
        scheduleAutoSave()
    }

    fun setPhotoFlag(index: Int, flag: PhotoFlag) {
        _uiState.update { s ->
            val list = s.photos.toMutableList()
            val item = list.getOrNull(index) ?: return@update s
            list[index] = item.copy(flag = if (item.flag == flag) PhotoFlag.NONE else flag)
            s.copy(photos = list)
        }
        scheduleAutoSave()
    }

    fun bulkSetFlag(flag: PhotoFlag) {
        _uiState.update { s ->
            s.copy(
                photos = s.photos.map { if (it.selectedInWorkspace) it.copy(flag = flag) else it },
                statusMessage = "Flag '${flag.label}' diterapkan ke ${s.selectedCount} foto"
            )
        }
        scheduleAutoSave()
    }

    fun bulkSetRating(rating: Int) {
        _uiState.update { s ->
            s.copy(
                photos = s.photos.map { if (it.selectedInWorkspace) it.copy(rating = rating.coerceIn(0, 5)) else it },
                statusMessage = "Rating $rating★ diterapkan ke ${s.selectedCount} foto"
            )
        }
        scheduleAutoSave()
    }

    fun selectAllWorkspace() {
        _uiState.update { s ->
            val visibleIndices = s.visibleWorkspacePhotos.mapTo(HashSet()) { it.first }
            val allVisibleSelected = visibleIndices.isNotEmpty() && visibleIndices.all { s.photos[it].selectedInWorkspace }
            s.copy(
                selectionMode = true,
                photos = s.photos.mapIndexed { idx, p ->
                    if (idx in visibleIndices) p.copy(selectedInWorkspace = !allVisibleSelected) else p
                }
            )
        }
    }

    fun removeSelectedFromWorkspace() {
        _uiState.update { s ->
            val kept = s.photos.filterNot { it.selectedInWorkspace }
            s.copy(
                photos = kept,
                selectionMode = false,
                activeIndex = 0,
                statusMessage = "Foto dikeluarkan dari daftar (file asli aman)"
            )
        }
        scheduleAutoSave()
    }

    fun clearWorkspace() {
        WorkspaceDraftStore.clear(getApplication())
        _uiState.update {
            it.copy(
                photos = emptyList(),
                selectionMode = false,
                activeIndex = 0,
                currentBitmap = null,
                route = AppRoute.WORKSPACE,
                statusMessage = "Ruang kerja dibersihkan (file galeri aman)"
            )
        }
    }

    fun selectPhotoInFilmstrip(index: Int) {
        val target = _uiState.value.photos.getOrNull(index) ?: return
        if (index == _uiState.value.activeIndex) return
        clearEraseHistory()
        _uiState.update {
            it.copy(
                activeIndex = index,
                lastEditedPhotoId = target.id,
                lastEditedPhotoName = target.displayName,
                activeMaskIndex = -1,
                canUndoErase = false,
                canRegenerateErase = false,
                activeEraseBounds = null,
                eraseSeed = 0
            )
        }
        loadActiveBitmap()
        scheduleAutoSave()
    }

    private fun clearEraseHistory() {
        eraseUndoStack.forEach { it.recycle() }
        eraseUndoStack.clear()
        lastPreEraseBitmap = null
        lastEraseMask?.recycle()
        lastEraseMask = null
    }

    private fun inpaintCacheFile(photoId: String): File {
        val dir = File(getApplication<Application>().filesDir, "inpaint_cache")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, "$photoId.png")
    }

    private fun maskAtlasCacheFile(photoId: String): File {
        val dir = File(getApplication<Application>().filesDir, "mask_cache")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, "${photoId}_atlas.png")
    }

    private fun subjectMaskCacheFile(photoId: String): File {
        val dir = File(getApplication<Application>().filesDir, "mask_cache")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, "${photoId}_subj.png")
    }

    private fun loadActiveBitmap() {
        val photo = _uiState.value.activePhoto ?: return
        val targetId = photo.id
        val ctx = getApplication<Application>()
        loadBitmapJob?.cancel()
        loadBitmapJob = viewModelScope.launch(Dispatchers.IO) {
            val orientation = runCatching {
                ctx.contentResolver.openInputStream(photo.uri)?.use { es ->
                    ExifInterface(es).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                }
            }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

            var srcW = 0
            var srcH = 0
            runCatching {
                ctx.contentResolver.openInputStream(photo.uri)?.use { stream ->
                    val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeStream(stream, null, boundsOpts)
                    val swapAxes = orientation == ExifInterface.ORIENTATION_ROTATE_90 ||
                        orientation == ExifInterface.ORIENTATION_ROTATE_270 ||
                        orientation == ExifInterface.ORIENTATION_TRANSPOSE ||
                        orientation == ExifInterface.ORIENTATION_TRANSVERSE
                    srcW = if (swapAxes) boundsOpts.outHeight else boundsOpts.outWidth
                    srcH = if (swapAxes) boundsOpts.outWidth else boundsOpts.outHeight
                }
            }

            val cachedFile = inpaintCacheFile(targetId)
            val bmp = if (cachedFile.exists() && photo.editState.inpaintVersion > 0) {
                runCatching {
                    BitmapFactory.decodeFile(cachedFile.absolutePath, BitmapFactory.Options().apply {
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    })
                }.getOrNull()
            } else {
                null
            } ?: runCatching {
                val raw = ctx.contentResolver.openInputStream(photo.uri)?.use { stream ->
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeStream(stream, null, opts)
                    val maxSide = maxOf(opts.outWidth, opts.outHeight)
                    var sample = 1
                    while (maxSide / sample > 1600) sample *= 2
                    ctx.contentResolver.openInputStream(photo.uri)?.use { s2 ->
                        BitmapFactory.decodeStream(s2, null, BitmapFactory.Options().apply {
                            inSampleSize = sample
                            inPreferredConfig = Bitmap.Config.ARGB_8888
                        })
                    }
                } ?: return@runCatching null

                val matrix = Matrix()
                when (orientation) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
                    ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
                    ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
                    ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
                    ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
                    ExifInterface.ORIENTATION_TRANSPOSE -> { matrix.postRotate(90f); matrix.postScale(-1f, 1f) }
                    ExifInterface.ORIENTATION_TRANSVERSE -> { matrix.postRotate(270f); matrix.postScale(-1f, 1f) }
                    else -> return@runCatching raw
                }
                val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
                if (rotated !== raw) raw.recycle()
                rotated
            }.getOrNull()

            if (srcW <= 0 && bmp != null) {
                srcW = bmp.width
                srcH = bmp.height
            }

            val loadedAtlas = runCatching {
                val f = maskAtlasCacheFile(targetId)
                if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
            }.getOrNull()
            val loadedSubj = runCatching {
                val f = subjectMaskCacheFile(targetId)
                if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
            }.getOrNull()

            val thumbSrc = bmp?.let { b ->
                runCatching {
                    val tw = 72
                    val th = (tw.toFloat() * b.height / b.width.coerceAtLeast(1)).roundToInt().coerceIn(32, 96)
                    Bitmap.createScaledBitmap(b, tw, th, true)
                }.getOrNull()
            }

            if (!isActive || _uiState.value.activePhoto?.id != targetId) {
                bmp?.recycle()
                thumbSrc?.recycle()
                loadedAtlas?.recycle()
                loadedSubj?.recycle()
                return@launch
            }
            withContext(Dispatchers.Main) {
                val previous = _uiState.value.currentBitmap
                val prevThumb = _uiState.value.presetThumbSource
                _uiState.update {
                    it.copy(
                        currentBitmap = bmp,
                        activeSourceWidthPx = srcW,
                        activeSourceHeightPx = srcH,
                        presetThumbSource = thumbSrc,
                        maskAtlasBitmap = loadedAtlas,
                        subjectMaskBitmap = loadedSubj
                    )
                }
                if (previous != null && previous !== bmp && !previous.isRecycled && eraseUndoStack.none { it === previous }) {
                    previous.recycle()
                }
                if (prevThumb != null && prevThumb !== thumbSrc && !prevThumb.isRecycled) {
                    prevThumb.recycle()
                }
            }
        }
    }

    fun updateEdit(recordHistory: Boolean = false, historyLabel: String? = null, transform: (EditState) -> EditState) {
        _uiState.update { state ->
            val photo = state.activePhoto ?: return@update state
            val next = transform(photo.editState)
            if (next == photo.editState) return@update state
            val nextHistory = if (recordHistory) {
                val entry = HistoryEntry(
                    label = historyLabel ?: "Perubahan ${_uiState.value.activeTab.label}",
                    state = next
                )
                (photo.historyEntries + entry).takeLast(30)
            } else {
                photo.historyEntries
            }
            val updatedPhoto = photo.copy(
                editState = next,
                undoStack = if (recordHistory) (photo.undoStack + photo.editState).takeLast(40) else photo.undoStack,
                redoStack = if (recordHistory) emptyList() else photo.redoStack,
                historyEntries = nextHistory
            )
            val list = state.photos.toMutableList().apply { set(state.activeIndex, updatedPhoto) }
            state.copy(photos = list)
        }
        scheduleAutoSave()
    }

    /** Simpan satu entri undo/riwayat bersih setelah gesture selesai (mis. drag kurva atau terapkan crop). */
    fun commitHistorySnapshot(before: EditState, label: String) {
        _uiState.update { state ->
            val photo = state.activePhoto ?: return@update state
            if (before == photo.editState) return@update state
            val entry = HistoryEntry(label = label, state = photo.editState)
            val updatedPhoto = photo.copy(
                undoStack = (photo.undoStack + before).takeLast(40),
                redoStack = emptyList(),
                historyEntries = (photo.historyEntries + entry).takeLast(30)
            )
            state.copy(photos = state.photos.toMutableList().apply { set(state.activeIndex, updatedPhoto) })
        }
        scheduleAutoSave()
    }

    fun setShowHistoryDialog(show: Boolean) {
        _uiState.update { it.copy(showHistoryDialog = show) }
    }

    fun jumpToHistory(entryIndex: Int) {
        _uiState.update { state ->
            val photo = state.activePhoto ?: return@update state
            val entry = photo.historyEntries.getOrNull(entryIndex) ?: return@update state
            val updated = photo.copy(
                editState = entry.state,
                undoStack = (photo.undoStack + photo.editState).takeLast(40),
                redoStack = emptyList()
            )
            state.copy(
                photos = state.photos.toMutableList().apply { set(state.activeIndex, updated) },
                showHistoryDialog = false,
                statusMessage = "Kembali ke: ${entry.label}"
            )
        }
        scheduleAutoSave()
    }

    fun undo() {
        val before = _uiState.value.activeEdit.inpaintVersion
        _uiState.update { state ->
            val photo = state.activePhoto ?: return@update state
            val prev = photo.undoStack.lastOrNull() ?: return@update state
            val updated = photo.copy(
                editState = prev,
                undoStack = photo.undoStack.dropLast(1),
                redoStack = photo.redoStack + photo.editState
            )
            state.copy(photos = state.photos.toMutableList().apply { set(state.activeIndex, updated) })
        }
        syncInpaintBitmap(before)
        scheduleAutoSave()
    }

    fun redo() {
        val before = _uiState.value.activeEdit.inpaintVersion
        _uiState.update { state ->
            val photo = state.activePhoto ?: return@update state
            val next = photo.redoStack.lastOrNull() ?: return@update state
            val updated = photo.copy(
                editState = next,
                undoStack = photo.undoStack + photo.editState,
                redoStack = photo.redoStack.dropLast(1)
            )
            state.copy(photos = state.photos.toMutableList().apply { set(state.activeIndex, updated) })
        }
        syncInpaintBitmap(before)
        scheduleAutoSave()
    }

    fun setTab(tab: EditorTab) {
        _uiState.update { it.copy(activeTab = tab, tapSelectActive = false, curvePickMode = false, wbPickMode = false, targetColorPickMode = false) }
    }

    fun cancelPickModes() {
        _uiState.update { it.copy(tapSelectActive = false, curvePickMode = false, wbPickMode = false, targetColorPickMode = false) }
    }

    fun setLightSubTab(subTab: Int) {
        _uiState.update { it.copy(lightSubTab = subTab, curvePickMode = false) }
    }

    fun setColorSubTab(subTab: Int) {
        _uiState.update { it.copy(colorSubTab = subTab, wbPickMode = false, targetColorPickMode = false) }
    }

    fun setGradingSubTab(subTab: Int) {
        _uiState.update { it.copy(gradingSubTab = subTab.coerceIn(0, 4)) }
    }

    fun toggleBlackAndWhite() {
        updateEdit(recordHistory = true, historyLabel = "Hitam & Putih (B&W)") { cur ->
            val nextBw = !cur.colorMixer.isBlackAndWhite
            cur.copy(colorMixer = cur.colorMixer.copy(isBlackAndWhite = nextBw))
        }
    }

    fun toggleCurvePickMode() {
        _uiState.update { it.copy(curvePickMode = !it.curvePickMode, wbPickMode = false, targetColorPickMode = false) }
    }

    fun sampleToneCurveLumaAt(nx: Float, ny: Float): Float {
        val bmp = _uiState.value.currentBitmap ?: return 0.5f
        val px = (nx * bmp.width).toInt().coerceIn(0, bmp.width - 1)
        val py = (ny * bmp.height).toInt().coerceIn(0, bmp.height - 1)
        val c = bmp.getPixel(px, py)
        return ((0.2126f * Color.red(c) + 0.7152f * Color.green(c) + 0.0722f * Color.blue(c)) / 255f).coerceIn(0.05f, 0.95f)
    }

    fun adjustToneCurveAtLuma(lumaX: Float, baseY: Float, deltaY: Float) {
        val safeX = lumaX.coerceIn(0.05f, 0.95f)
        val nextY = (baseY + deltaY).coerceIn(0f, 1f)
        updateEdit { cur ->
            val pts = cur.toneCurve.master.sortedBy { it.x }.toMutableList()
            val nearIdx = pts.indexOfFirst { abs(it.x - safeX) < 0.045f }
            if (nearIdx in 1 until pts.lastIndex) {
                pts[nearIdx] = pts[nearIdx].copy(y = nextY)
            } else if (pts.size < 16) {
                pts.add(id.web.bearroom.pro.data.CurvePoint(safeX, nextY))
            }
            cur.copy(toneCurve = cur.toneCurve.copy(master = pts.sortedBy { it.x }))
        }
    }

    fun setMaskSubTab(subTab: Int) {
        _uiState.update { it.copy(maskSubTab = subTab) }
    }

    fun setMaskBrushMode(mode: Int) {
        _uiState.update { it.copy(maskBrushMode = mode.coerceIn(0, 2)) }
    }

    fun setMaskBrushSize(size: Float) {
        _uiState.update { it.copy(maskBrushSize = size.coerceIn(14f, 110f)) }
    }

    fun toggleFilmstrip() {
        _uiState.update { it.copy(filmstripExpanded = !it.filmstripExpanded) }
    }

    fun toggleHistogram() {
        _uiState.update { it.copy(showHistogram = !it.showHistogram) }
    }

    fun toggleShadowClip() {
        _uiState.update { it.copy(showShadowClip = !it.showShadowClip) }
    }

    fun toggleHighlightClip() {
        _uiState.update { it.copy(showHighlightClip = !it.showHighlightClip) }
    }

    fun toggleMaskOverlay() {
        _uiState.update { it.copy(showMaskOverlay = !it.showMaskOverlay) }
    }

    fun openCopyDialog() {
        _uiState.update { it.copy(showSyncDialog = true, isCopyMode = true) }
    }

    fun openSyncDialog() {
        _uiState.update { it.copy(showSyncDialog = true, isCopyMode = false) }
    }

    fun dismissSyncDialog() {
        _uiState.update { it.copy(showSyncDialog = false) }
    }

    fun updateSyncSelection(selection: SyncSelection) {
        _uiState.update { it.copy(syncSelection = selection) }
    }

    fun confirmCopyOrSync() {
        _uiState.update { state ->
            val active = state.activePhoto ?: return@update state.copy(showSyncDialog = false)
            if (state.isCopyMode) {
                state.copy(
                    clipboardState = active.editState,
                    showSyncDialog = false,
                    statusMessage = "Setelan disalin ke papan klip"
                )
            } else {
                val updated = state.photos.mapIndexed { idx, p ->
                    if (idx == state.activeIndex) p
                    else p.copy(
                        editState = state.syncSelection.applyFrom(active.editState, p.editState),
                        undoStack = (p.undoStack + p.editState).takeLast(40)
                    )
                }
                state.copy(
                    photos = updated,
                    showSyncDialog = false,
                    statusMessage = "Sinkronisasi diterapkan ke ${updated.size} foto"
                )
            }
        }
    }

    fun pasteSettingsToSelectedInWorkspace() {
        val clip = _uiState.value.clipboardState ?: run {
            _uiState.update { it.copy(statusMessage = "Belum ada setelan yang disalin") }
            return
        }
        val sel = _uiState.value.syncSelection
        _uiState.update { state ->
            val count = state.photos.count { it.selectedInWorkspace }
            val updated = state.photos.map { p ->
                if (!p.selectedInWorkspace) p
                else p.copy(
                    editState = sel.applyFrom(clip, p.editState),
                    undoStack = (p.undoStack + p.editState).takeLast(40)
                )
            }
            state.copy(
                photos = updated,
                statusMessage = "Setelan ditempel ke $count foto terpilih"
            )
        }
    }

    fun selectMask(index: Int) {
        _uiState.update { it.copy(activeMaskIndex = index) }
    }

    fun toggleMaskVisibility(index: Int) {
        updateEdit(recordHistory = true, historyLabel = "Visibilitas Mask") { e ->
            val list = e.masks.toMutableList()
            val cur = list.getOrNull(index) ?: return@updateEdit e
            list[index] = cur.copy(visible = !cur.visible)
            e.copy(masks = list)
        }
        rebuildAndPersistMaskAtlas()
    }

    fun toggleMaskInvert(index: Int) {
        updateEdit(recordHistory = true, historyLabel = "Balik Mask") { e ->
            val list = e.masks.toMutableList()
            val cur = list.getOrNull(index) ?: return@updateEdit e
            list[index] = cur.copy(inverted = !cur.inverted)
            e.copy(masks = list)
        }
    }

    fun removeMask(index: Int) {
        val removedId = _uiState.value.activeEdit.masks.getOrNull(index)?.id
        if (removedId != null) {
            layerMaskBitmaps.remove(removedId)?.recycle()
        }
        updateEdit(recordHistory = true, historyLabel = "Hapus Mask") { e ->
            val next = e.masks.filterIndexed { i, _ -> i != index }
            e.copy(masks = next)
        }
        _uiState.update { s ->
            val newSize = s.activeEdit.masks.size
            s.copy(activeMaskIndex = (index.coerceAtMost(newSize - 1)).coerceAtLeast(-1))
        }
        rebuildAndPersistMaskAtlas()
    }

    fun updateMaskLayer(index: Int, recordHistory: Boolean = false, transform: (MaskLayer) -> MaskLayer) {
        updateEdit(recordHistory = recordHistory) { e ->
            val list = e.masks.toMutableList()
            val cur = list.getOrNull(index) ?: return@updateEdit e
            list[index] = transform(cur)
            e.copy(masks = list)
        }
    }

    fun paintMaskBrushStroke(maskIndex: Int, strokes: List<MaskPoint>) {
        val layer = _uiState.value.activeEdit.masks.getOrNull(maskIndex) ?: return
        val src = _uiState.value.currentBitmap ?: return
        if (strokes.isEmpty()) return

        val aw = minOf(1024, src.width).coerceAtLeast(64)
        val ah = (aw.toFloat() * src.height / src.width.coerceAtLeast(1)).roundToInt().coerceAtLeast(64)
        val existing = layerMaskBitmaps[layer.id]
        val bmp = if (existing != null && !existing.isRecycled && existing.width == aw && existing.height == ah) {
            existing
        } else {
            Bitmap.createBitmap(aw, ah, Bitmap.Config.ARGB_8888).also {
                // Pertahankan isi masker lama bila ukurannya berbeda
                if (existing != null && !existing.isRecycled) {
                    Canvas(it).drawBitmap(existing, null, RectF(0f, 0f, aw.toFloat(), ah.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
                }
                existing?.recycle()
                layerMaskBitmaps[layer.id] = it
            }
        }
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            alpha = ((layer.flow / 100f) * 255f).toInt().coerceIn(25, 255)
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            strokeWidth = (strokes.first().radius * 2f * aw).coerceAtLeast(4f)
            maskFilter = android.graphics.BlurMaskFilter(3f, android.graphics.BlurMaskFilter.Blur.NORMAL)
            if (_uiState.value.maskBrushMode == 2) {
                alpha = 255
                xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_OUT)
            }
        }
        if (strokes.size == 1) {
            val pt = strokes.first()
            c.drawCircle(pt.x * aw, pt.y * ah, p.strokeWidth / 2f, Paint(p).apply { style = Paint.Style.FILL })
        } else {
            val path = android.graphics.Path()
            strokes.forEachIndexed { idx, pt ->
                if (idx == 0) path.moveTo(pt.x * aw, pt.y * ah)
                else path.lineTo(pt.x * aw, pt.y * ah)
            }
            c.drawPath(path, p)
        }
        rebuildAndPersistMaskAtlas()
    }

    private fun rebuildAndPersistMaskAtlas() {
        val photo = _uiState.value.activePhoto ?: return
        val visible = _uiState.value.activeEdit.masks.filter { it.visible }.take(4)
        val slotLayers = visible.filter { it.type == MaskType.OBJECT || it.type == MaskType.BRUSH }
            .take(3)
            .map { m -> layerMaskBitmaps[m.id]?.takeIf { !it.isRecycled } }

        val firstValid = slotLayers.firstOrNull { it != null }
        if (firstValid == null) {
            _uiState.update { it.copy(maskAtlasBitmap = null) }
            viewModelScope.launch(Dispatchers.IO) {
                runCatching { maskAtlasCacheFile(photo.id).delete() }
            }
            return
        }

        viewModelScope.launch(Dispatchers.Default) {
            val aw = firstValid.width.coerceIn(64, 1024)
            val ah = firstValid.height.coerceIn(64, 2048)
            val plane = aw * ah
            val rArr = IntArray(plane)
            val gArr = IntArray(plane)
            val bArr = IntArray(plane)
            slotLayers.getOrNull(0)?.let { src ->
                val s = if (src.width == aw && src.height == ah) src else Bitmap.createScaledBitmap(src, aw, ah, true)
                s.getPixels(rArr, 0, aw, 0, 0, aw, ah)
                if (s !== src) s.recycle()
            }
            slotLayers.getOrNull(1)?.let { src ->
                val s = if (src.width == aw && src.height == ah) src else Bitmap.createScaledBitmap(src, aw, ah, true)
                s.getPixels(gArr, 0, aw, 0, 0, aw, ah)
                if (s !== src) s.recycle()
            }
            slotLayers.getOrNull(2)?.let { src ->
                val s = if (src.width == aw && src.height == ah) src else Bitmap.createScaledBitmap(src, aw, ah, true)
                s.getPixels(bArr, 0, aw, 0, 0, aw, ah)
                if (s !== src) s.recycle()
            }
            val packed = IntArray(plane)
            for (i in 0 until plane) {
                val r = Color.alpha(rArr[i])
                val g = Color.alpha(gArr[i])
                val b = Color.alpha(bArr[i])
                // Alpha = 255 wajib agar Android ARGB_8888 tidak mem-premultiply channel R/G/B jadi 0!
                packed[i] = Color.argb(255, r, g, b)
            }
            val atlas = Bitmap.createBitmap(packed, aw, ah, Bitmap.Config.ARGB_8888)
            runCatching {
                FileOutputStream(maskAtlasCacheFile(photo.id)).use { fos ->
                    atlas.compress(Bitmap.CompressFormat.PNG, 100, fos)
                }
            }
            withContext(Dispatchers.Main) {
                _uiState.update { it.copy(maskAtlasBitmap = atlas) }
            }
        }
    }

    fun addMask(type: MaskType, op: MaskOperation = MaskOperation.ADD) {
        val count = _uiState.value.activeEdit.masks.size + 1
        val label = when (type) {
            MaskType.RADIAL -> "Radial $count"
            MaskType.LINEAR -> "Linear $count"
            MaskType.BRUSH -> "Kuas $count"
            MaskType.OBJECT -> "Objek $count"
            MaskType.LUMA_RANGE -> "Rentang Luma $count"
            MaskType.COLOR_RANGE -> "Rentang Warna $count"
        }
        val layer = MaskLayer(
            id = UUID.randomUUID().toString(),
            name = label,
            type = type,
            operation = op
        )
        updateEdit(recordHistory = true) { it.copy(masks = it.masks + layer) }
        _uiState.update { it.copy(activeMaskIndex = it.activeEdit.masks.lastIndex) }
    }

    fun openObjectDetection(op: MaskOperation) {
        _uiState.update { it.copy(showObjectPicker = true, pendingMaskOp = op) }
    }

    fun dismissObjectPicker() {
        _uiState.update { it.copy(showObjectPicker = false) }
    }

    fun startMaskTapSelect() {
        _uiState.update {
            it.copy(
                showObjectPicker = false,
                tapSelectActive = true,
                statusMessage = "Ketuk objek di foto yang ingin di-mask"
            )
        }
    }

    fun applyDetectedObject(type: DetectedObjectType, tapX: Float = 0.5f, tapY: Float = 0.5f) {
        val op = _uiState.value.pendingMaskOp
        val cfg = _uiState.value.aiConfig
        val useOnline = cfg.mode == AiEngineMode.ONLINE
        _uiState.update { it.copy(showObjectPicker = false, tapSelectActive = false, isSegmenting = true) }
        viewModelScope.launch {
            val bmp = _uiState.value.currentBitmap
            val maskBmp = bmp?.let {
                segmenter.segmentObject(
                    source = it,
                    type = type,
                    tapX = tapX,
                    tapY = tapY,
                    useOnline = useOnline,
                    geminiKeys = cfg.indexedGeminiKeys()
                )
            }
            val failure = segmenter.lastError
            if (failure != null) {
                maskBmp?.recycle()
                _uiState.update {
                    it.copy(
                        isSegmenting = false,
                        segmentBackend = segmenter.activeBackend,
                        aiDiagnostics = CloudAiClient.getDiagnostics(cfg),
                        statusMessage = failure
                    )
                }
                return@launch
            }
            val bounds = maskBmp?.let { computeNormalizedMaskBounds(it) }
            val cx = bounds?.centerX() ?: 0.5f
            val cy = bounds?.centerY() ?: 0.5f

            val layerId = UUID.randomUUID().toString()
            if (maskBmp != null && bmp != null) {
                val aw = minOf(1024, bmp.width).coerceAtLeast(64)
                val ah = (aw.toFloat() * bmp.height / bmp.width.coerceAtLeast(1)).roundToInt().coerceAtLeast(64)
                val scaled = Bitmap.createScaledBitmap(maskBmp, aw, ah, true)
                maskBmp.recycle()
                layerMaskBitmaps[layerId] = scaled
            }

            val layer = MaskLayer(
                id = layerId,
                name = "${op.symbol} ${type.label}",
                type = MaskType.OBJECT,
                operation = op,
                objectType = type,
                inverted = false,
                centerX = cx,
                centerY = cy,
                radiusX = 0f,
                radiusY = 0f
            )
            updateEdit(recordHistory = true) { it.copy(masks = it.masks + layer) }
            _uiState.update {
                it.copy(
                    isSegmenting = false,
                    segmentBackend = segmenter.activeBackend,
                    aiDiagnostics = CloudAiClient.getDiagnostics(cfg),
                    activeMaskIndex = it.activeEdit.masks.lastIndex,
                    statusMessage = "${if (op == MaskOperation.SUBTRACT) "Dikecualikan" else "Masking dibuat"}: ${type.label} (${segmenter.activeBackend})"
                )
            }
            rebuildAndPersistMaskAtlas()
        }
    }

    fun setSmartMaskQuery(query: String) {
        _uiState.update { it.copy(smartMaskQuery = query) }
    }

    fun applySmartMaskQuery(rawQuery: String) {
        val query = rawQuery.trim()
        if (query.isEmpty()) return
        val cfg = _uiState.value.aiConfig
        val keys = cfg.indexedGeminiKeys()
        if (keys.isEmpty()) {
            _uiState.update {
                it.copy(
                    showObjectPicker = false,
                    settingsOpen = true,
                    statusMessage = "Masukkan minimal 1 API Key Gemini 3.5 Flash Lite di Pengaturan"
                )
            }
            return
        }
        val op = _uiState.value.pendingMaskOp
        val bmp = _uiState.value.currentBitmap ?: return
        _uiState.update { it.copy(showObjectPicker = false, tapSelectActive = false, isSegmenting = true) }
        viewModelScope.launch {
            val maskBmp = segmenter.segmentSmartQuery(bmp, query, keys)
            if (maskBmp == null) {
                _uiState.update {
                    it.copy(
                        isSegmenting = false,
                        aiDiagnostics = CloudAiClient.getDiagnostics(cfg),
                        statusMessage = "Objek '$query' tidak ditemukan atau jaringan tidak tersedia"
                    )
                }
                return@launch
            }
            val bounds = computeNormalizedMaskBounds(maskBmp)
            val cx = bounds?.centerX() ?: 0.5f
            val cy = bounds?.centerY() ?: 0.5f

            val layerId = UUID.randomUUID().toString()
            val aw = minOf(1024, bmp.width).coerceAtLeast(64)
            val ah = (aw.toFloat() * bmp.height / bmp.width.coerceAtLeast(1)).roundToInt().coerceAtLeast(64)
            val scaled = Bitmap.createScaledBitmap(maskBmp, aw, ah, true)
            maskBmp.recycle()
            layerMaskBitmaps[layerId] = scaled

            val layer = MaskLayer(
                id = layerId,
                name = "${op.symbol} ${query.take(16)}",
                type = MaskType.OBJECT,
                operation = op,
                objectType = DetectedObjectType.TAP_SELECT,
                inverted = false,
                centerX = cx,
                centerY = cy,
                radiusX = 0f,
                radiusY = 0f
            )
            updateEdit(recordHistory = true) { it.copy(masks = it.masks + layer) }
            _uiState.update {
                it.copy(
                    isSegmenting = false,
                    smartMaskQuery = "",
                    segmentBackend = segmenter.activeBackend,
                    aiDiagnostics = CloudAiClient.getDiagnostics(cfg),
                    activeMaskIndex = it.activeEdit.masks.lastIndex,
                    statusMessage = "Smart Finder: '$query' berhasil di-mask (${segmenter.activeBackend})"
                )
            }
            rebuildAndPersistMaskAtlas()
        }
    }

    fun setLensBlurMode(mode: LensBlurMode) {
        val currentAmount = _uiState.value.activeEdit.lensBlur.amount
        val nextAmount = if (mode != LensBlurMode.OFF && currentAmount < 5f) 55f else currentAmount
        updateEdit(recordHistory = true, historyLabel = "Blur Lensa") {
            it.copy(lensBlur = it.lensBlur.copy(mode = mode, amount = nextAmount))
        }
        if (mode == LensBlurMode.AUTO_SUBJECT) {
            computeLensBlurSubjectMask()
        }
    }

    fun setLensBlurSubjectType(type: DetectedObjectType) {
        updateEdit(recordHistory = true, historyLabel = "Subjek Blur: ${type.label}") {
            it.copy(lensBlur = it.lensBlur.copy(mode = LensBlurMode.AUTO_SUBJECT, subjectType = type))
        }
        computeLensBlurSubjectMask()
    }

    fun computeLensBlurSubjectMask() {
        val bmp = _uiState.value.currentBitmap ?: return
        val photo = _uiState.value.activePhoto ?: return
        val subjType = _uiState.value.activeEdit.lensBlur.subjectType
        val cfg = _uiState.value.aiConfig
        val useOnline = cfg.mode == AiEngineMode.ONLINE
        _uiState.update { it.copy(isSegmenting = true) }
        viewModelScope.launch(Dispatchers.Default) {
            val seg = segmenter.segmentObject(
                source = bmp,
                type = subjType,
                useOnline = useOnline,
                geminiKeys = cfg.indexedGeminiKeys()
            )
            val failure = segmenter.lastError
            if (failure != null) {
                seg.recycle()
                withContext(Dispatchers.Main) {
                    _uiState.update { it.copy(isSegmenting = false, statusMessage = failure) }
                }
                return@launch
            }
            val sw = minOf(1024, bmp.width).coerceAtLeast(64)
            val sh = (sw.toFloat() * bmp.height / bmp.width.coerceAtLeast(1)).roundToInt().coerceAtLeast(64)
            val scaled = Bitmap.createScaledBitmap(seg, sw, sh, true)
            seg.recycle()

            val px = IntArray(sw * sh)
            scaled.getPixels(px, 0, sw, 0, 0, sw, sh)
            scaled.recycle()
            for (i in px.indices) {
                val a = Color.alpha(px[i])
                px[i] = Color.argb(255, a, a, a)
            }
            val subjBmp = Bitmap.createBitmap(px, sw, sh, Bitmap.Config.ARGB_8888)
            runCatching {
                FileOutputStream(subjectMaskCacheFile(photo.id)).use { fos ->
                    subjBmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
                }
            }
            withContext(Dispatchers.Main) {
                _uiState.update {
                    it.copy(
                        isSegmenting = false,
                        segmentBackend = segmenter.activeBackend,
                        aiDiagnostics = CloudAiClient.getDiagnostics(cfg),
                        subjectMaskBitmap = subjBmp,
                        statusMessage = "Fokus subjek otomatis aktif (${segmenter.activeBackend})"
                    )
                }
            }
        }
    }

    fun rotateCrop90(deltaTurns: Int) {
        updateEdit(recordHistory = true, historyLabel = "Putar 90°") { cur ->
            val next = ((cur.crop.quarterTurns + deltaTurns) % 4 + 4) % 4
            cur.copy(crop = cur.crop.copy(quarterTurns = next))
        }
    }

    fun toggleFlipHorizontal() {
        updateEdit(recordHistory = true, historyLabel = "Balik Horizontal") { cur ->
            cur.copy(crop = cur.crop.copy(flipHorizontal = !cur.crop.flipHorizontal))
        }
    }

    fun toggleFlipVertical() {
        updateEdit(recordHistory = true, historyLabel = "Balik Vertikal") { cur ->
            cur.copy(crop = cur.crop.copy(flipVertical = !cur.crop.flipVertical))
        }
    }

    fun setHealMode(mode: HealMode) {
        _uiState.update { it.copy(healMode = mode) }
    }

    fun setEraseBrushSize(size: Float) {
        _uiState.update { it.copy(eraseBrushSize = size.coerceIn(12f, 96f)) }
    }

    fun resetCrop() {
        updateEdit(recordHistory = true) { it.copy(crop = CropState()) }
    }

    fun setCropAspectRatio(opt: AspectRatioOption) {
        val bmp = _uiState.value.currentBitmap
        updateEdit(recordHistory = true, historyLabel = "Rasio ${opt.label}") { cur ->
            val targetRatio = opt.ratio
            if (opt == AspectRatioOption.ORIGINAL) {
                cur.copy(crop = cur.crop.copy(aspectRatio = opt, left = 0f, top = 0f, right = 1f, bottom = 1f))
            } else if (targetRatio == null || bmp == null) {
                cur.copy(crop = cur.crop.copy(aspectRatio = opt))
            } else {
                val oddTurns = ((cur.crop.quarterTurns % 2) + 2) % 2 == 1
                val effW = (if (oddTurns) bmp.height else bmp.width).coerceAtLeast(1).toFloat()
                val effH = (if (oddTurns) bmp.width else bmp.height).coerceAtLeast(1).toFloat()
                val imgAspect = effW / effH
                val normW: Float
                val normH: Float
                if (targetRatio > imgAspect) {
                    normW = 1f
                    normH = (imgAspect / targetRatio).coerceIn(0.15f, 1f)
                } else {
                    normH = 1f
                    normW = (targetRatio / imgAspect).coerceIn(0.15f, 1f)
                }
                val l = ((1f - normW) * 0.5f).coerceIn(0f, 0.85f)
                val t = ((1f - normH) * 0.5f).coerceIn(0f, 0.85f)
                cur.copy(
                    crop = cur.crop.copy(
                        aspectRatio = opt,
                        left = l,
                        top = t,
                        right = (l + normW).coerceIn(l + 0.1f, 1f),
                        bottom = (t + normH).coerceIn(t + 0.1f, 1f)
                    )
                )
            }
        }
    }

    /** Koreksi Otomatis 1-Ketuk berbasis statistik luminans & RGB */
    fun autoEnhance() {
        val bmp = _uiState.value.currentBitmap ?: return
        viewModelScope.launch(Dispatchers.Default) {
            val suggestion = ToneCurveMath.computeAutoEnhance(bmp)
            withContext(Dispatchers.Main) {
                updateEdit(recordHistory = true) { cur ->
                    cur.copy(
                        exposure = suggestion.exposure,
                        contrast = suggestion.contrast,
                        highlights = suggestion.highlights,
                        shadows = suggestion.shadows,
                        whites = suggestion.whites,
                        blacks = suggestion.blacks,
                        temp = suggestion.temp,
                        tint = suggestion.tint,
                        vibrance = suggestion.vibrance,
                        clarity = suggestion.clarity
                    )
                }
                _uiState.update { it.copy(statusMessage = "Koreksi otomatis diterapkan") }
            }
        }
    }

    /** Luruskan cakrawala otomatis (Sobel gradient histogram) */
    fun autoStraighten() {
        val bmp = _uiState.value.currentBitmap ?: return
        viewModelScope.launch(Dispatchers.Default) {
            val angle = ToneCurveMath.estimateHorizonAngleDeg(bmp)
            withContext(Dispatchers.Main) {
                updateEdit(recordHistory = true) { cur ->
                    cur.copy(crop = cur.crop.copy(rotationDeg = angle))
                }
                _uiState.update {
                    it.copy(statusMessage = if (angle != 0f) "Diluruskan otomatis (${String.format("%.1f", angle)}°)" else "Cakrawala sudah lurus")
                }
            }
        }
    }

    fun isTabModified(tab: EditorTab, e: EditState): Boolean = when (tab) {
        EditorTab.CROP -> e.crop != CropState()
        EditorTab.LIGHT -> e.exposure != 0f || e.contrast != 0f || e.highlights != 0f || e.shadows != 0f || e.whites != 0f || e.blacks != 0f || e.toneCurve != ToneCurveState()
        EditorTab.COLOR -> e.temp != 0f || e.tint != 0f || e.vibrance != 0f || e.saturation != 0f || e.colorMixer != ColorMixerState() || e.colorGrading != ColorGradingState() || e.colorCalibration != id.web.bearroom.pro.data.ColorCalibrationState()
        EditorTab.EFFECTS -> e.texture != 0f || e.clarity != 0f || e.dehaze != 0f || e.vignetteAmount != 0f || e.grainAmount != 0f || e.lensDistortion != 0f
        EditorTab.DETAIL -> e.sharpenAmount != 0f || e.noiseLuminance != 0f || e.noiseColor != 0f
        EditorTab.MASKING -> e.masks.isNotEmpty()
        EditorTab.LENS_BLUR -> (e.lensBlur.mode != id.web.bearroom.pro.data.LensBlurMode.OFF && e.lensBlur.amount > 0f) || e.lensBlurRadius > 0f
        EditorTab.HEAL -> eraseUndoStack.isNotEmpty()
        EditorTab.TEXT -> e.textLayers.isNotEmpty()
        EditorTab.PRESETS -> _uiState.value.selectedPresetId != null || _uiState.value.activeLutName != null
    }

    fun resetActiveTab() {
        val tab = _uiState.value.activeTab
        updateEdit(recordHistory = true) { e ->
            when (tab) {
                EditorTab.CROP -> e.copy(crop = CropState())
                EditorTab.LIGHT -> e.copy(exposure = 0f, contrast = 0f, highlights = 0f, shadows = 0f, whites = 0f, blacks = 0f, toneCurve = ToneCurveState())
                EditorTab.COLOR -> e.copy(temp = 0f, tint = 0f, vibrance = 0f, saturation = 0f, colorMixer = ColorMixerState(), colorGrading = ColorGradingState(), colorCalibration = id.web.bearroom.pro.data.ColorCalibrationState())
                EditorTab.EFFECTS -> e.copy(texture = 0f, clarity = 0f, dehaze = 0f, vignetteAmount = 0f, grainAmount = 0f, lensDistortion = 0f)
                EditorTab.DETAIL -> e.copy(sharpenAmount = 0f, sharpenRadius = 1f, sharpenDetail = 25f, sharpenMasking = 0f, noiseLuminance = 0f, noiseColor = 0f)
                EditorTab.MASKING -> e.copy(masks = emptyList())
                EditorTab.LENS_BLUR -> e.copy(lensBlur = id.web.bearroom.pro.data.LensBlurState(), lensBlurRadius = 0f, lensFocalDepth = 1f, lensFocusRange = 0.2f, lensBokehBoost = 0.8f)
                EditorTab.HEAL -> e
                EditorTab.TEXT -> e.copy(textLayers = emptyList())
                EditorTab.PRESETS -> EditState(crop = e.crop)
            }
        }
        if (tab == EditorTab.MASKING) {
            layerMaskBitmaps.clear()
            _uiState.update { it.copy(activeMaskIndex = -1, maskAtlasBitmap = null) }
        }
        if (tab == EditorTab.LENS_BLUR) {
            _uiState.update { it.copy(subjectMaskBitmap = null) }
        }
        if (tab == EditorTab.PRESETS) {
            _uiState.update { it.copy(selectedPresetId = null, activeLutName = null, presetIntensity = 100f) }
        }
        _uiState.update { it.copy(statusMessage = "Tab ${tab.label} direset") }
    }

    fun toggleWbPickMode() {
        _uiState.update { it.copy(wbPickMode = !it.wbPickMode, targetColorPickMode = false) }
    }

    fun toggleTargetColorPickMode() {
        _uiState.update { it.copy(targetColorPickMode = !it.targetColorPickMode, wbPickMode = false) }
    }

    fun setSelectedHslIndex(idx: Int) {
        _uiState.update { it.copy(selectedHslIndex = idx.coerceIn(0, 7)) }
    }

    fun pickWhiteBalanceAt(nx: Float, ny: Float) {
        val bmp = _uiState.value.currentBitmap ?: return
        val px = (nx * bmp.width).toInt().coerceIn(0, bmp.width - 1)
        val py = (ny * bmp.height).toInt().coerceIn(0, bmp.height - 1)
        val color = bmp.getPixel(px, py)
        val r = Color.red(color).toFloat()
        val g = Color.green(color).toFloat()
        val b = Color.blue(color).toFloat()
        val avg = max(1f, (r + g + b) / 3f)
        val tempAdjust = (((b - r) / avg) * 90f).coerceIn(-100f, 100f)
        val tintAdjust = ((((r + b) / 2f - g) / avg) * 90f).coerceIn(-100f, 100f)
        updateEdit(recordHistory = true, historyLabel = "Pipet WB") {
            it.copy(temp = tempAdjust, tint = tintAdjust)
        }
        _uiState.update { it.copy(wbPickMode = false, statusMessage = "White Balance disesuaikan ke titik netral") }
    }

    fun sampleTargetHslChannel(nx: Float, ny: Float): Int {
        val bmp = _uiState.value.currentBitmap ?: return _uiState.value.selectedHslIndex
        val px = (nx * bmp.width).toInt().coerceIn(0, bmp.width - 1)
        val py = (ny * bmp.height).toInt().coerceIn(0, bmp.height - 1)
        val color = bmp.getPixel(px, py)
        val hsv = FloatArray(3)
        Color.colorToHSV(color, hsv)
        val centers = floatArrayOf(0f, 30f, 58f, 118f, 180f, 224f, 276f, 322f)
        var bestIdx = 0
        var bestDist = 999f
        for (i in centers.indices) {
            val dRaw = abs(hsv[0] - centers[i])
            val d = min(dRaw, 360f - dRaw)
            if (d < bestDist) { bestDist = d; bestIdx = i }
        }
        _uiState.update { it.copy(selectedHslIndex = bestIdx) }
        return bestIdx
    }

    fun adjustHslSaturation(channelIdx: Int, newSat: Float) {
        val clamped = newSat.coerceIn(-100f, 100f)
        updateEdit { e ->
            val cur = e.colorMixer.asArray()[channelIdx.coerceIn(0, 7)]
            e.copy(colorMixer = e.colorMixer.updated(channelIdx, cur.copy(saturation = clamped)))
        }
    }

    fun setCloneSource(nx: Float, ny: Float) {
        _uiState.update {
            it.copy(
                cloneSourceNx = nx.coerceIn(0f, 1f),
                cloneSourceNy = ny.coerceIn(0f, 1f),
                clonePickingSource = false,
                statusMessage = "Titik sumber Clone Stamp siap — sapu area tujuan"
            )
        }
    }

    fun enableCloneSourcePick() {
        _uiState.update { it.copy(clonePickingSource = true) }
    }

    fun applyCloneStampStroke(srcNx: Float, srcNy: Float, dstNx: Float, dstNy: Float) {
        val src = _uiState.value.currentBitmap ?: return
        val w = src.width
        val h = src.height
        val mutable = if (src.isMutable) src.copy(Bitmap.Config.ARGB_8888, true) else src.copy(Bitmap.Config.ARGB_8888, true)
        val rPx = (_uiState.value.eraseBrushSize * 0.8f).roundToInt().coerceIn(6, 48)
        val r2 = rPx * rPx
        val soft = rPx * 0.48f
        val cx = (dstNx * w).roundToInt()
        val cy = (dstNy * h).roundToInt()
        val sx0 = (srcNx * w).roundToInt()
        val sy0 = (srcNy * h).roundToInt()
        for (dy in -rPx..rPx) {
            val py = cy + dy
            val sy = sy0 + dy
            if (py !in 0 until h || sy !in 0 until h) continue
            for (dx in -rPx..rPx) {
                val d2 = dx * dx + dy * dy
                if (d2 > r2) continue
                val px = cx + dx
                val sx = sx0 + dx
                if (px !in 0 until w || sx !in 0 until w) continue
                val dist = sqrt(d2.toFloat())
                val a = if (dist <= soft) 1f else (1f - (dist - soft) / (rPx - soft)).coerceIn(0f, 1f)
                val dc = src.getPixel(px, py)
                val sc = src.getPixel(sx, sy)
                val rr = (Color.red(dc) * (1f - a) + Color.red(sc) * a).roundToInt()
                val gg = (Color.green(dc) * (1f - a) + Color.green(sc) * a).roundToInt()
                val bb = (Color.blue(dc) * (1f - a) + Color.blue(sc) * a).roundToInt()
                mutable.setPixel(px, py, Color.argb(255, rr, gg, bb))
            }
        }
        _uiState.update { it.copy(currentBitmap = mutable, canUndoErase = eraseUndoStack.isNotEmpty()) }
        persistCloneBitmapDebounced(mutable)
    }

    private var cloneSaveJob: Job? = null
    private fun persistCloneBitmapDebounced(bmp: Bitmap) {
        val photo = _uiState.value.activePhoto ?: return
        cloneSaveJob?.cancel()
        cloneSaveJob = viewModelScope.launch(Dispatchers.IO) {
            delay(350L)
            persistInpaintedBitmap(photo.id, bmp)
        }
    }

    private fun persistInpaintedBitmap(photoId: String, bmp: Bitmap) {
        runCatching {
            FileOutputStream(inpaintCacheFile(photoId)).use { fos ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
            }
        }
        viewModelScope.launch(Dispatchers.Main) {
            updateEdit(recordHistory = true, historyLabel = "Hapus AI") {
                val next = it.inpaintVersion + 1
                if (_uiState.value.activePhoto?.id == photoId) {
                    runCatching { inpaintCacheFile(photoId).copyTo(inpaintVersionFile(photoId, next), overwrite = true) }
                }
                it.copy(inpaintVersion = next)
            }
        }
    }

    fun pushCloneUndoSnapshot() {
        val src = _uiState.value.currentBitmap ?: return
        eraseUndoStack.add(src.copy(Bitmap.Config.ARGB_8888, false))
        if (eraseUndoStack.size > 10) eraseUndoStack.removeAt(0).recycle()
        _uiState.update { it.copy(canUndoErase = true) }
    }

    fun addTextLayer() {
        val layer = id.web.bearroom.pro.data.TextLayer(id = UUID.randomUUID().toString())
        updateEdit(recordHistory = true, historyLabel = "Tambah Teks") {
            it.copy(textLayers = it.textLayers + layer)
        }
        _uiState.update { it.copy(activeTextLayerId = layer.id) }
    }

    fun selectTextLayer(id: String) {
        _uiState.update { it.copy(activeTextLayerId = id) }
    }

    fun updateTextLayer(id: String, transform: (id.web.bearroom.pro.data.TextLayer) -> id.web.bearroom.pro.data.TextLayer) {
        updateEdit { e ->
            e.copy(textLayers = e.textLayers.map { if (it.id == id) transform(it) else it })
        }
    }

    fun removeTextLayer(id: String) {
        updateEdit(recordHistory = true, historyLabel = "Hapus Teks") { e ->
            e.copy(textLayers = e.textLayers.filterNot { it.id == id })
        }
        _uiState.update { it.copy(activeTextLayerId = null) }
    }

    fun importXmpPreset(uri: Uri, name: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val preset = XmpPresetParser.parseFromUri(getApplication(), uri, name)
            withContext(Dispatchers.Main) {
                if (preset != null) {
                    val next = _uiState.value.presets + preset
                    PresetRepository.saveCustomPresets(getApplication(), next.filter { !it.isBuiltIn })
                    _uiState.update {
                        it.copy(
                            presets = next,
                            selectedPresetId = preset.id,
                            statusMessage = "Preset .xmp '${preset.name}' diimpor & diterapkan"
                        )
                    }
                    applyPresetWithIntensity(preset, 100f)
                } else {
                    _uiState.update { it.copy(statusMessage = "File .xmp Lightroom tidak valid") }
                }
            }
        }
    }

    fun toggleSplitCompare() {
        _uiState.update { it.copy(splitCompare = !it.splitCompare) }
    }

    fun setSettingsOpen(open: Boolean) {
        _uiState.update { it.copy(settingsOpen = open) }
    }

    fun setHapticSnap(enabled: Boolean) {
        _uiState.update { it.copy(hapticSnap = enabled) }
    }

    fun setKeepScreenOn(enabled: Boolean) {
        _uiState.update { it.copy(keepScreenOn = enabled) }
    }

    fun updateAiConfig(config: AiKeyConfig) {
        _uiState.update {
            it.copy(
                aiConfig = config,
                aiDiagnostics = CloudAiClient.getDiagnostics(config),
                inpaintBackend = if (config.mode == AiEngineMode.ONLINE && config.activeCloudflareSlots().isNotEmpty()) "FLUX.2 Klein Online" else inpainter.activeBackend,
                segmentBackend = if (config.mode == AiEngineMode.ONLINE && config.indexedGeminiKeys().isNotEmpty()) "Gemini 3.5 Flash Lite" else segmenter.activeBackend
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            AiKeyVault.save(getApplication(), config)
        }
    }

    fun resetAiCooldowns() {
        CloudAiClient.clearDiagnostics()
        val cfg = _uiState.value.aiConfig
        _uiState.update {
            it.copy(
                aiDiagnostics = CloudAiClient.getDiagnostics(cfg),
                statusMessage = "Cooldown & log error AI online direset"
            )
        }
    }

    private fun showFallbackToastIfNeeded() {
        val msg = inpainter.lastFallbackToastMessage ?: return
        Toast.makeText(getApplication(), msg, Toast.LENGTH_SHORT).show()
    }

    fun setAiMode(mode: AiEngineMode) {
        updateAiConfig(_uiState.value.aiConfig.copy(mode = mode))
    }

    fun backupToDocuments() {
        val state = _uiState.value
        viewModelScope.launch(Dispatchers.IO) {
            val res = WorkspaceDraftStore.exportBackup(
                getApplication(),
                toDraftRecords(state.photos),
                state.lastEditedPhotoId,
                state.lastEditedPhotoName
            )
            _uiState.update {
                it.copy(
                    statusMessage = res.fold(
                        onSuccess = { f -> "Cadangan tersimpan: ${f.name}" },
                        onFailure = { e -> "Gagal mencadangkan: ${e.message}" }
                    )
                )
            }
        }
    }

    fun restoreFromDocuments() {
        viewModelScope.launch(Dispatchers.IO) {
            val res = WorkspaceDraftStore.importBackup(getApplication())
            _uiState.update { s ->
                res.fold(
                    onSuccess = { snap ->
                        val items = snap.items.map { rec ->
                            PhotoItem(
                                id = rec.id,
                                uri = Uri.parse(rec.uriString),
                                displayName = rec.displayName,
                                exifSummary = rec.exifSummary,
                                editState = rec.editState,
                                rating = rec.rating,
                                flag = rec.flag,
                                importedAt = rec.importedAt,
                                capturedDate = rec.capturedDate,
                                isBlurry = rec.isBlurry,
                                sharpnessScore = rec.sharpnessScore,
                                isSubjectCropped = rec.isSubjectCropped,
                                croppedEdges = rec.croppedEdges
                            )
                        }
                        s.copy(
                            photos = items,
                            lastEditedPhotoId = snap.lastEditedPhotoId,
                            lastEditedPhotoName = snap.lastEditedPhotoName,
                            statusMessage = "Cadangan dipulihkan (${items.size} foto)"
                        )
                    },
                    onFailure = { e ->
                        s.copy(statusMessage = "Gagal memulihkan: ${e.message}")
                    }
                )
            }
        }
    }

    fun toggleFavoritePreset(id: String) {
        _uiState.update { s ->
            val next = if (id in s.favoritePresetIds) s.favoritePresetIds - id else s.favoritePresetIds + id
            s.copy(favoritePresetIds = next)
        }
    }

    fun applyPresetWithIntensity(preset: PresetItem, intensity: Float = _uiState.value.presetIntensity) {
        val t = (intensity / 100f).coerceIn(0f, 1f)
        val p = preset.state
        val defaultMixer = ColorMixerState()
        val defaultGrading = ColorGradingState()
        val defaultCal = id.web.bearroom.pro.data.ColorCalibrationState()
        val defaultCurve = ToneCurveState()
        _uiState.update { it.copy(selectedPresetId = preset.id, presetIntensity = intensity) }
        updateEdit(recordHistory = true) { cur ->
            val srcArr = p.colorMixer.asArray()
            val blendedMixer = if (p.colorMixer != defaultMixer) {
                var m = defaultMixer.copy(isBlackAndWhite = p.colorMixer.isBlackAndWhite)
                srcArr.forEachIndexed { idx, ch ->
                    m = m.updated(
                        idx,
                        id.web.bearroom.pro.data.HslChannel(
                            hue = ch.hue * t,
                            saturation = ch.saturation * t,
                            luminance = ch.luminance * t
                        )
                    )
                }
                m
            } else cur.colorMixer
            val blendedCal = if (p.colorCalibration != defaultCal) {
                id.web.bearroom.pro.data.ColorCalibrationState(
                    shadowTint = p.colorCalibration.shadowTint * t,
                    redHue = p.colorCalibration.redHue * t,
                    redSat = p.colorCalibration.redSat * t,
                    greenHue = p.colorCalibration.greenHue * t,
                    greenSat = p.colorCalibration.greenSat * t,
                    blueHue = p.colorCalibration.blueHue * t,
                    blueSat = p.colorCalibration.blueSat * t
                )
            } else cur.colorCalibration
            val blendedGrading = if (p.colorGrading != defaultGrading) {
                ColorGradingState(
                    shadows = p.colorGrading.shadows.copy(
                        saturation = p.colorGrading.shadows.saturation * t,
                        luminance = p.colorGrading.shadows.luminance * t
                    ),
                    midtones = p.colorGrading.midtones.copy(
                        saturation = p.colorGrading.midtones.saturation * t,
                        luminance = p.colorGrading.midtones.luminance * t
                    ),
                    highlights = p.colorGrading.highlights.copy(
                        saturation = p.colorGrading.highlights.saturation * t,
                        luminance = p.colorGrading.highlights.luminance * t
                    ),
                    global = p.colorGrading.global.copy(
                        saturation = p.colorGrading.global.saturation * t,
                        luminance = p.colorGrading.global.luminance * t
                    ),
                    blending = p.colorGrading.blending,
                    balance = p.colorGrading.balance * t
                )
            } else cur.colorGrading
            val blendedCurve = if (p.toneCurve != defaultCurve) p.toneCurve else cur.toneCurve
            cur.copy(
                exposure = p.exposure * t,
                contrast = p.contrast * t,
                highlights = p.highlights * t,
                shadows = p.shadows * t,
                whites = p.whites * t,
                blacks = p.blacks * t,
                toneCurve = blendedCurve,
                temp = p.temp * t,
                tint = p.tint * t,
                vibrance = p.vibrance * t,
                saturation = p.saturation * t,
                colorMixer = blendedMixer,
                colorGrading = blendedGrading,
                colorCalibration = blendedCal,
                texture = p.texture * t,
                clarity = p.clarity * t,
                dehaze = p.dehaze * t,
                vignetteAmount = p.vignetteAmount * t,
                grainAmount = p.grainAmount * t,
                sharpenAmount = if (p.sharpenAmount > 0f) p.sharpenAmount * t else cur.sharpenAmount,
                noiseLuminance = if (p.noiseLuminance > 0f) p.noiseLuminance * t else cur.noiseLuminance,
                noiseColor = if (p.noiseColor > 0f) p.noiseColor * t else cur.noiseColor
            )
        }
    }

    fun setPresetCategoryFilter(cat: String) {
        _uiState.update { it.copy(presetCategoryFilter = cat) }
    }

    fun exportSelectedPresetAsXmp(): String? {
        val selId = _uiState.value.selectedPresetId
        val preset = _uiState.value.presets.firstOrNull { it.id == selId } ?: _uiState.value.presets.firstOrNull() ?: return null
        return XmpPresetParser.exportPresetToXmp(preset)
    }

    fun setPresetIntensity(intensity: Float) {
        val clamped = intensity.coerceIn(0f, 100f)
        val id = _uiState.value.selectedPresetId
        val preset = _uiState.value.presets.firstOrNull { it.id == id }
        _uiState.update { it.copy(presetIntensity = clamped) }
        if (preset != null) {
            applyPresetWithIntensity(preset, clamped)
        }
    }

    fun setLutStrength(strength: Float) {
        _uiState.update { it.copy(lutStrength = strength.coerceIn(0f, 100f)) }
    }

    fun loadCubeLut(uri: Uri, name: String = "LUT Kustom") {
        viewModelScope.launch(Dispatchers.IO) {
            val lut = CubeLutParser.parseFromUri(getApplication(), uri, name)
            withContext(Dispatchers.Main) {
                if (lut != null) {
                    _uiState.update {
                        it.copy(
                            activeCubeLut = lut,
                            activeLutName = lut.title,
                            statusMessage = "LUT 3D '${lut.title}' (${lut.size}³) aktif"
                        )
                    }
                } else {
                    _uiState.update { it.copy(statusMessage = "Format file .cube tidak valid") }
                }
            }
        }
    }

    fun clearCubeLut() {
        _uiState.update { it.copy(activeCubeLut = null, activeLutName = null) }
    }

    fun pasteSettingsToActive() {
        val clip = _uiState.value.clipboardState ?: run {
            _uiState.update { it.copy(statusMessage = "Belum ada setelan yang disalin") }
            return
        }
        val sel = _uiState.value.syncSelection
        updateEdit(recordHistory = true) { cur -> sel.applyFrom(clip, cur) }
        _uiState.update { it.copy(statusMessage = "Setelan ditempel ke foto aktif") }
    }

    private fun inpaintVersionFile(photoId: String, version: Int) =
        File(inpaintCacheFile(photoId).parentFile, "${photoId}_v$version.png")

    private fun syncInpaintBitmap(before: Int) {
        val photo = _uiState.value.activePhoto ?: return
        val target = photo.editState.inpaintVersion
        if (target == before) return
        cloneSaveJob?.cancel()
        val current = inpaintCacheFile(photo.id)
        if (target == 0) {
            current.delete()
        } else {
            val saved = inpaintVersionFile(photo.id, target)
            if (!saved.exists()) {
                _uiState.update { it.copy(statusMessage = "Riwayat gambar Hapus AI ini sudah tidak tersedia") }
                return
            }
            saved.copyTo(current, overwrite = true)
        }
        eraseUndoStack.clear()
        lastPreEraseBitmap = null
        lastEraseMask?.recycle()
        lastEraseMask = null
        _uiState.update { it.copy(canUndoErase = false, canRegenerateErase = false) }
        loadActiveBitmap()
    }

    fun resetAllEdits() {
        val before = _uiState.value.activeEdit.inpaintVersion
        updateEdit(recordHistory = true) { EditState() }
        syncInpaintBitmap(before)
        _uiState.update {
            it.copy(
                selectedPresetId = null,
                activeCubeLut = null,
                activeLutName = null,
                statusMessage = "Semua setelan direset ke awal"
            )
        }
    }

    fun clearCache() {
        runCatching { getApplication<Application>().cacheDir.deleteRecursively() }
        _uiState.update { it.copy(statusMessage = "Cache thumbnail dibersihkan") }
    }

    /**
     * Auto-Generatif saat jari diangkat (ACTION_UP) setelah menyapu kuas di tab Hapus AI.
     * Tidak memerlukan tombol "Hapus" terpisah.
     */
    fun autoEraseWithMask(mask: Bitmap) {
        val src = _uiState.value.currentBitmap ?: return
        val bounds = computeNormalizedMaskBounds(mask) ?: run {
            mask.recycle()
            return
        }
        val cfg = _uiState.value.aiConfig
        val useOnline = cfg.mode == AiEngineMode.ONLINE
        val preCopy = src.copy(Bitmap.Config.ARGB_8888, false)
        eraseUndoStack.add(preCopy)
        if (eraseUndoStack.size > 10) eraseUndoStack.removeAt(0).recycle()
        lastPreEraseBitmap = preCopy
        lastEraseMask?.recycle()
        lastEraseMask = mask.copy(Bitmap.Config.ARGB_8888, false)

        _uiState.update {
            it.copy(
                isInpainting = true,
                activeEraseBounds = bounds,
                eraseSeed = 0
            )
        }
        viewModelScope.launch {
            val result = inpainter.eraseObject(
                source = preCopy,
                mask = mask,
                variationSeed = 0,
                useOnline = useOnline,
                cloudflareSlots = cfg.activeCloudflareSlots()
            )
            mask.recycle()
            _uiState.value.activePhoto?.let { p ->
                withContext(Dispatchers.IO) { persistInpaintedBitmap(p.id, result) }
            }
            showFallbackToastIfNeeded()
            _uiState.update {
                it.copy(
                    currentBitmap = result,
                    inpaintBackend = inpainter.activeBackend,
                    aiDiagnostics = CloudAiClient.getDiagnostics(cfg),
                    isInpainting = false,
                    activeEraseBounds = null,
                    canUndoErase = eraseUndoStack.isNotEmpty(),
                    canRegenerateErase = lastPreEraseBitmap != null && lastEraseMask != null,
                    statusMessage = "Objek dihapus otomatis (${inpainter.activeBackend})"
                )
            }
        }
    }

    /**
     * Mode "Ketuk Objek" (Tap-to-Remove) memakai YOLOv8n-Seg / Gemini 3.5 Flash Lite
     * lalu langsung menghapus objek tersebut dengan Cloudflare AI Online atau MI-GAN / LaMa Offline.
     */
    fun tapToRemoveObject(normX: Float, normY: Float) {
        val src = _uiState.value.currentBitmap ?: return
        val cfg = _uiState.value.aiConfig
        val useOnline = cfg.mode == AiEngineMode.ONLINE
        _uiState.update {
            it.copy(
                isInpainting = true,
                activeEraseBounds = RectF(
                    (normX - 0.14f).coerceIn(0f, 1f),
                    (normY - 0.14f).coerceIn(0f, 1f),
                    (normX + 0.14f).coerceIn(0f, 1f),
                    (normY + 0.14f).coerceIn(0f, 1f)
                )
            )
        }
        viewModelScope.launch {
            val mask = segmenter.segmentObject(
                source = src,
                type = DetectedObjectType.TAP_SELECT,
                tapX = normX,
                tapY = normY,
                useOnline = useOnline,
                geminiKeys = cfg.indexedGeminiKeys()
            )
            val bounds = computeNormalizedMaskBounds(mask)
            if (bounds == null) {
                mask.recycle()
                _uiState.update {
                    it.copy(
                        isInpainting = false,
                        aiDiagnostics = CloudAiClient.getDiagnostics(cfg),
                        activeEraseBounds = null,
                        statusMessage = "Objek tidak terdeteksi di titik ketukan"
                    )
                }
                return@launch
            }
            val preCopy = src.copy(Bitmap.Config.ARGB_8888, false)
            eraseUndoStack.add(preCopy)
            if (eraseUndoStack.size > 10) eraseUndoStack.removeAt(0).recycle()
            lastPreEraseBitmap = preCopy
            lastEraseMask?.recycle()
            lastEraseMask = mask.copy(Bitmap.Config.ARGB_8888, false)

            _uiState.update { it.copy(activeEraseBounds = bounds, eraseSeed = 0) }
            val result = inpainter.eraseObject(
                source = preCopy,
                mask = mask,
                variationSeed = 0,
                useOnline = useOnline,
                cloudflareSlots = cfg.activeCloudflareSlots()
            )
            mask.recycle()
            _uiState.value.activePhoto?.let { p ->
                withContext(Dispatchers.IO) { persistInpaintedBitmap(p.id, result) }
            }
            showFallbackToastIfNeeded()
            _uiState.update {
                it.copy(
                    currentBitmap = result,
                    inpaintBackend = inpainter.activeBackend,
                    segmentBackend = segmenter.activeBackend,
                    aiDiagnostics = CloudAiClient.getDiagnostics(cfg),
                    isInpainting = false,
                    activeEraseBounds = null,
                    canUndoErase = eraseUndoStack.isNotEmpty(),
                    canRegenerateErase = lastPreEraseBitmap != null && lastEraseMask != null,
                    statusMessage = "Objek terhapus sekali ketuk (${inpainter.activeBackend})"
                )
            }
        }
    }

    /** Urungkan (Undo) penghapusan otomatis terakhir */
    fun undoLastErase() = undo()

    /** Regenerasi tambalan dengan sedikit variasi / seed baru */
    fun regenerateLastErase() {
        val pre = lastPreEraseBitmap ?: return
        val mask = lastEraseMask ?: return
        val cfg = _uiState.value.aiConfig
        val useOnline = cfg.mode == AiEngineMode.ONLINE
        val nextSeed = _uiState.value.eraseSeed + 1
        val bounds = computeNormalizedMaskBounds(mask)
        _uiState.update {
            it.copy(
                isInpainting = true,
                activeEraseBounds = bounds,
                eraseSeed = nextSeed
            )
        }
        viewModelScope.launch {
            val result = inpainter.eraseObject(
                source = pre,
                mask = mask,
                variationSeed = nextSeed,
                useOnline = useOnline,
                cloudflareSlots = cfg.activeCloudflareSlots(),
                isRegenerate = true
            )
            _uiState.value.activePhoto?.let { p ->
                withContext(Dispatchers.IO) { persistInpaintedBitmap(p.id, result) }
            }
            showFallbackToastIfNeeded()
            _uiState.update {
                it.copy(
                    currentBitmap = result,
                    inpaintBackend = inpainter.activeBackend,
                    aiDiagnostics = CloudAiClient.getDiagnostics(cfg),
                    isInpainting = false,
                    activeEraseBounds = null,
                    statusMessage = "Tambalan diregenerasi #$nextSeed (${inpainter.activeBackend})"
                )
            }
        }
    }

    fun detectDistractionsForAiErase() {
        val src = _uiState.value.currentBitmap ?: return
        val cfg = _uiState.value.aiConfig
        val useOnline = cfg.mode == AiEngineMode.ONLINE
        _uiState.update { it.copy(isInpainting = true) }
        viewModelScope.launch {
            val distractionMask = segmenter.detectDistractions(
                source = src,
                useOnline = useOnline,
                geminiKeys = cfg.indexedGeminiKeys()
            )
            val bounds = computeNormalizedMaskBounds(distractionMask)
            if (bounds == null) {
                distractionMask.recycle()
                _uiState.update {
                    it.copy(
                        isInpainting = false,
                        aiDiagnostics = CloudAiClient.getDiagnostics(cfg),
                        statusMessage = "Tidak ada objek pengganggu terdeteksi"
                    )
                }
                return@launch
            }
            val preCopy = src.copy(Bitmap.Config.ARGB_8888, false)
            eraseUndoStack.add(preCopy)
            if (eraseUndoStack.size > 10) eraseUndoStack.removeAt(0).recycle()
            lastPreEraseBitmap = preCopy
            lastEraseMask?.recycle()
            lastEraseMask = distractionMask.copy(Bitmap.Config.ARGB_8888, false)
            _uiState.update { it.copy(activeEraseBounds = bounds, eraseSeed = 0) }
            val result = inpainter.eraseObject(
                source = preCopy,
                mask = distractionMask,
                variationSeed = 0,
                useOnline = useOnline,
                cloudflareSlots = cfg.activeCloudflareSlots()
            )
            distractionMask.recycle()
            _uiState.value.activePhoto?.let { p ->
                withContext(Dispatchers.IO) { persistInpaintedBitmap(p.id, result) }
            }
            showFallbackToastIfNeeded()
            _uiState.update {
                it.copy(
                    currentBitmap = result,
                    inpaintBackend = inpainter.activeBackend,
                    segmentBackend = segmenter.activeBackend,
                    aiDiagnostics = CloudAiClient.getDiagnostics(cfg),
                    isInpainting = false,
                    activeEraseBounds = null,
                    canUndoErase = eraseUndoStack.isNotEmpty(),
                    canRegenerateErase = true,
                    statusMessage = "Objek pengganggu dibersihkan otomatis (${inpainter.activeBackend})"
                )
            }
        }
    }

    private fun computeNormalizedMaskBounds(mask: Bitmap): RectF? {
        val w = mask.width
        val h = mask.height
        val row = IntArray(w)
        var minX = w
        var minY = h
        var maxX = -1
        var maxY = -1
        val step = (minOf(w, h) / 180).coerceAtLeast(1)
        var y = 0
        while (y < h) {
            mask.getPixels(row, 0, w, 0, y, w, 1)
            var x = 0
            while (x < w) {
                if (Color.alpha(row[x]) > 32) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
                x += step
            }
            y += step
        }
        return if (maxX >= minX && maxY >= minY) {
            RectF(
                minX.toFloat() / w,
                minY.toFloat() / h,
                maxX.toFloat() / w,
                maxY.toFloat() / h
            )
        } else null
    }

    fun saveCustomPreset(name: String) {
        val trimmed = name.trim().ifEmpty { return }
        val custom = PresetItem(
            id = UUID.randomUUID().toString(),
            name = trimmed,
            category = "Kustom",
            state = _uiState.value.activeEdit,
            isBuiltIn = false
        )
        val next = _uiState.value.presets + custom
        PresetRepository.saveCustomPresets(getApplication(), next.filter { !it.isBuiltIn })
        _uiState.update { it.copy(presets = next, statusMessage = "Preset '$trimmed' disimpan") }
    }

    /** Ekspor satuan (1 foto aktif) dari Layar Editor */
    fun openSingleExportSheet() {
        _uiState.update { it.copy(showExportSheet = true, exportBatchMode = false) }
    }

    /** Ekspor banyak foto terpilih (Batch) dari Halaman Awal Ruang Kerja */
    fun openBatchExportSheet() {
        if (_uiState.value.selectedCount == 0) {
            _uiState.update { it.copy(statusMessage = "Pilih minimal 1 foto untuk diekspor") }
            return
        }
        _uiState.update { it.copy(showExportSheet = true, exportBatchMode = true, exportTargetMode = ExportTargetMode.SELECTED) }
    }

    /** Ekspor semua foto berstatus Pick dalam 1 ketuk */
    fun openPickExportSheet() {
        if (_uiState.value.pickedCount == 0) {
            _uiState.update { it.copy(statusMessage = "Belum ada foto berstatus Pick") }
            return
        }
        _uiState.update { it.copy(showExportSheet = true, exportBatchMode = true, exportTargetMode = ExportTargetMode.PICKED) }
    }

    fun dismissExportSheet() {
        _uiState.update { it.copy(showExportSheet = false) }
    }

    fun updateExportSettings(settings: ExportSettings) {
        _uiState.update { it.copy(exportSettings = settings) }
    }

    fun setWatermarkLogoUri(uri: Uri?) {
        _uiState.update { s ->
            val cur = s.exportSettings.watermark
            val nextMode = if (uri != null && cur.mode == WatermarkMode.NONE) WatermarkMode.LOGO else cur.mode
            s.copy(exportSettings = s.exportSettings.copy(watermark = cur.copy(mode = nextMode, logoUri = uri?.toString())))
        }
    }

    fun togglePauseExport() {
        BatchExportController.togglePause()
    }

    fun cancelExport() {
        BatchExportController.cancel()
    }

    fun startExport() {
        val state = _uiState.value
        val jobs = if (state.exportBatchMode) {
            val targetList = if (state.exportTargetMode == ExportTargetMode.PICKED) {
                state.photos.filter { it.flag == PhotoFlag.PICK }
            } else {
                state.photos.filter { it.selectedInWorkspace }
            }
            targetList.map { ExportJob(it.uri, it.displayName, it.editState, photoId = it.id) }
        } else {
            val p = state.activePhoto ?: return
            listOf(ExportJob(p.uri, p.displayName, p.editState, photoId = p.id))
        }
        if (jobs.isEmpty()) return

        _uiState.update { it.copy(showExportSheet = false) }
        val ctx = getApplication<Application>()

        // Untuk ekspor batch, jalankan via ForegroundService agar tetap hidup saat pindah app / layar mati
        if (state.exportBatchMode || jobs.size > 1) {
            BatchExportController.enqueue(
                jobs = jobs,
                settings = state.exportSettings,
                cubeLut = state.activeCubeLut,
                lutStrength = state.lutStrength
            )
            val svcIntent = Intent(ctx, BatchExportService::class.java).apply {
                action = BatchExportService.ACTION_START
            }
            runCatching {
                ContextCompat.startForegroundService(ctx, svcIntent)
            }.onFailure {
                // Fallback in-process coroutine jika ForegroundService dibatasi sistem
                viewModelScope.launch {
                    val summary = BatchExportManager.exportSequential(
                        context = ctx,
                        jobs = jobs,
                        settings = state.exportSettings,
                        cubeLut = state.activeCubeLut,
                        lutStrength = state.lutStrength,
                        isPaused = { BatchExportController.isPaused.get() },
                        isCancelled = { BatchExportController.isCancelled.get() }
                    ) { progress ->
                        BatchExportController.updateProgress(progress)
                    }
                    BatchExportController.publishSummary(summary)
                }
            }
            return
        }

        // Ekspor satuan (1 foto dari Editor) langsung di coroutine
        viewModelScope.launch {
            val summary = BatchExportManager.exportSequential(
                context = ctx,
                jobs = jobs,
                settings = state.exportSettings,
                cubeLut = state.activeCubeLut,
                lutStrength = state.lutStrength
            ) { progress ->
                _uiState.update { it.copy(exportProgress = progress) }
            }
            val folder = BatchExportManager.sanitizeSubfolder(state.exportSettings.outputSubfolder)
            val msg = if (summary.skippedCount > 0) {
                "Berhasil ${summary.savedUris.size} · Dilewati ${summary.skippedCount} foto"
            } else {
                "${summary.savedUris.size} foto tersimpan di Pictures/$folder"
            }
            _uiState.update {
                it.copy(
                    exportProgress = null,
                    statusMessage = msg
                )
            }
        }
    }

    fun clearStatus() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    override fun onCleared() {
        super.onCleared()
        inpainter.close()
        segmenter.close()
    }
}
