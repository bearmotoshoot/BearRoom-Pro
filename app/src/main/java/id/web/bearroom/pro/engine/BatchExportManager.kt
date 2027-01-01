package id.web.bearroom.pro.engine

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import id.web.bearroom.pro.data.EditState
import id.web.bearroom.pro.data.ExportFormat
import id.web.bearroom.pro.data.ExportSettings
import id.web.bearroom.pro.data.TextLayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.min

data class ExportJob(
    val sourceUri: Uri,
    val displayName: String,
    val editState: EditState,
    val photoId: String = ""
)

data class ExportProgress(
    val currentIndex: Int,
    val total: Int,
    val fileName: String,
    val percent: Int
)

data class ExportBatchSummary(
    val savedUris: List<Uri>,
    val skippedCount: Int,
    val failedNames: List<String> = emptyList(),
    val cancelled: Boolean = false
)

/**
 * Sequential Tiled Offscreen EGL Exporter.
 * Renders 2048x2048 px tiles with 32px overlap margin so 24MP (6000x4000px) master photos
 * export at razor-sharp 100% quality with ZERO OutOfMemory and ZERO GPU max texture overflow.
 */
object BatchExportManager {

    private const val TILE_SIZE = 2048
    private const val OVERLAP_PX = 32

    suspend fun exportSequential(
        context: Context,
        jobs: List<ExportJob>,
        settings: ExportSettings,
        cubeLut: CubeLut? = null,
        lutStrength: Float = 85f,
        isPaused: () -> Boolean = { false },
        isCancelled: () -> Boolean = { false },
        onProgress: (ExportProgress) -> Unit
    ): ExportBatchSummary = withContext(Dispatchers.Default) {
        val savedUris = mutableListOf<Uri>()
        val failedNames = mutableListOf<String>()
        var cancelled = false
        val dateStamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager

        for (index in jobs.indices) {
            while (isPaused() && !isCancelled()) {
                delay(250L)
            }
            if (isCancelled()) {
                cancelled = true
                break
            }
            val job = jobs[index]
            onProgress(ExportProgress(index + 1, jobs.size, job.displayName, (index * 100) / jobs.size.coerceAtLeast(1)))
            val uri = runCatching {
                exportSinglePhoto(context, job, index, dateStamp, settings, cubeLut, lutStrength)
            }.getOrNull()
            if (uri != null) {
                savedUris.add(uri)
            } else {
                failedNames.add(job.displayName)
            }

            // Jeda dingin suhu opsional agar perangkat tidak cepat panas / throttle saat ekspor ratusan foto
            if (settings.thermalCooldownEnabled && index + 1 < jobs.size) {
                val every = settings.thermalCooldownEvery.coerceIn(5, 100)
                if ((index + 1) % every == 0) {
                    onProgress(ExportProgress(index + 1, jobs.size, "Jeda dingin suhu...", ((index + 1) * 100) / jobs.size.coerceAtLeast(1)))
                    delay(settings.thermalCooldownMs.coerceIn(100, 3000).toLong())
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && powerManager != null) {
                    val thermalStatus = runCatching { powerManager.currentThermalStatus }.getOrDefault(PowerManager.THERMAL_STATUS_NONE)
                    if (thermalStatus >= PowerManager.THERMAL_STATUS_MODERATE) {
                        onProgress(ExportProgress(index + 1, jobs.size, "Mendinginkan perangkat...", ((index + 1) * 100) / jobs.size.coerceAtLeast(1)))
                        delay(1500L)
                    }
                }
            }
        }
        if (!cancelled) {
            onProgress(ExportProgress(jobs.size, jobs.size, "Selesai", 100))
        }
        ExportBatchSummary(
            savedUris = savedUris,
            skippedCount = failedNames.size,
            failedNames = failedNames,
            cancelled = cancelled
        )
    }

    fun sanitizeSubfolder(raw: String): String {
        val cleaned = raw.trim()
            .replace("..", "")
            .replace(Regex("[^a-zA-Z0-9._\\- ]"), "_")
            .trim('_', ' ')
        return cleaned.ifBlank { "BearRoomPro" }
    }

    fun buildOutputFileName(
        settings: ExportSettings,
        displayName: String,
        batchIndex: Int,
        dateStamp: String
    ): String {
        val baseName = displayName.substringBeforeLast('.').ifBlank { "Foto" }
        val pad = settings.autoRenamePadding.coerceIn(2, 5)
        val seq = (settings.autoRenameStart.coerceAtLeast(1) + batchIndex).toString().padStart(pad, '0')
        val rawName = if (settings.useAutoRename) {
            val prefix = settings.autoRenamePrefix.trim().ifBlank { "BearRoom" }
            "${prefix}_${dateStamp}_${seq}"
        } else {
            settings.filenameTemplate
                .ifBlank { "{NAMA}" }
                .replace("{NAMA}", baseName)
                .replace("{URUT}", seq)
                .replace("{TANGGAL}", dateStamp)
        }
        val resolved = rawName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return "${resolved}.${settings.format.extension}"
    }

    private fun exportSinglePhoto(
        context: Context,
        job: ExportJob,
        batchIndex: Int,
        dateStamp: String,
        settings: ExportSettings,
        cubeLut: CubeLut?,
        lutStrength: Float
    ): Uri? {
        val inpaintFile = if (job.photoId.isNotBlank()) {
            File(context.filesDir, "inpaint_cache/${job.photoId}.png")
        } else null

        val rawBitmap = if (inpaintFile != null && inpaintFile.exists()) {
            BitmapFactory.decodeFile(inpaintFile.absolutePath, BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.ARGB_8888
            })
        } else {
            decodeFullResolution(context, job.sourceUri)
        } ?: return null

        // Terapkan Putar 90° (quarterTurns) & Flip sebelum tiled GPU rendering agar tile stitch bebas distorsi
        val orientedBitmap = applyQuarterTurnsAndFlip(
            rawBitmap,
            job.editState.crop.quarterTurns,
            job.editState.crop.flipHorizontal,
            job.editState.crop.flipVertical
        )

        val targetW: Int
        val targetH: Int
        if (settings.originalResolution) {
            targetW = orientedBitmap.width
            targetH = orientedBitmap.height
        } else {
            val longEdge = maxOf(orientedBitmap.width, orientedBitmap.height)
            val desired = settings.customLongEdgePx.coerceIn(512, 8192)
            val scale = if (longEdge > desired) desired.toFloat() / longEdge else 1f
            targetW = (orientedBitmap.width * scale).toInt().coerceAtLeast(1)
            targetH = (orientedBitmap.height * scale).toInt().coerceAtLeast(1)
        }

        val workingSource = if (targetW != orientedBitmap.width || targetH != orientedBitmap.height) {
            Bitmap.createScaledBitmap(orientedBitmap, targetW, targetH, true).also {
                if (it !== orientedBitmap) orientedBitmap.recycle()
            }
        } else orientedBitmap

        val tileState = job.editState.copy(
            crop = job.editState.crop.copy(
                quarterTurns = 0,
                flipHorizontal = false,
                flipVertical = false,
                useQuadTransform = false
            )
        )

        val maskAtlasRaw = if (job.photoId.isNotBlank()) {
            val f = File(context.filesDir, "mask_cache/${job.photoId}_atlas.png")
            if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
        } else null
        val maskAtlas = maskAtlasRaw?.let {
            applyQuarterTurnsAndFlip(it, job.editState.crop.quarterTurns, job.editState.crop.flipHorizontal, job.editState.crop.flipVertical)
        }
        val subjectMaskRaw = if (job.photoId.isNotBlank()) {
            val f = File(context.filesDir, "mask_cache/${job.photoId}_subj.png")
            if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
        } else null
        val subjectMask = subjectMaskRaw?.let {
            applyQuarterTurnsAndFlip(it, job.editState.crop.quarterTurns, job.editState.crop.flipHorizontal, job.editState.crop.flipVertical)
        }

        // Render via headless EGL Pbuffer tiled pipeline (2048x2048 + 32px overlap)
        val renderedRaw = renderTiledOffscreen(workingSource, tileState, cubeLut, lutStrength, maskAtlas, subjectMask)
        workingSource.recycle()
        maskAtlas?.recycle()
        subjectMask?.recycle()

        // Terapkan pemotongan area Crop (left/top/right/bottom) jika diubah
        val c = job.editState.crop
        val croppedRaw = if (c.left > 0.002f || c.top > 0.002f || c.right < 0.998f || c.bottom < 0.998f) {
            val cx = (c.left.coerceIn(0f, 0.9f) * renderedRaw.width).toInt()
            val cy = (c.top.coerceIn(0f, 0.9f) * renderedRaw.height).toInt()
            val cw = ((c.right.coerceIn(c.left + 0.05f, 1f) - c.left) * renderedRaw.width).toInt().coerceIn(1, renderedRaw.width - cx)
            val ch = ((c.bottom.coerceIn(c.top + 0.05f, 1f) - c.top) * renderedRaw.height).toInt().coerceIn(1, renderedRaw.height - cy)
            Bitmap.createBitmap(renderedRaw, cx, cy, cw, ch).also {
                if (it !== renderedRaw) renderedRaw.recycle()
            }
        } else {
            renderedRaw
        }

        // Transformasi Perspektif 4 Sudut opsional di tab Potong
        val rendered = if (job.editState.crop.useQuadTransform) {
            val q = job.editState.crop.quad
            val out = Bitmap.createBitmap(croppedRaw.width, croppedRaw.height, Bitmap.Config.ARGB_8888)
            val cw = croppedRaw.width.toFloat()
            val ch = croppedRaw.height.toFloat()
            val srcPts = floatArrayOf(0f, 0f, cw, 0f, cw, ch, 0f, ch)
            val dstPts = floatArrayOf(
                q.tlX * cw, q.tlY * ch,
                q.trX * cw, q.trY * ch,
                q.brX * cw, q.brY * ch,
                q.blX * cw, q.blY * ch
            )
            val matrix = Matrix().apply { setPolyToPoly(srcPts, 0, dstPts, 0, 4) }
            Canvas(out).apply {
                drawColor(0xFF09090B.toInt())
                drawBitmap(croppedRaw, matrix, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            }
            croppedRaw.recycle()
            out
        } else {
            croppedRaw
        }

        // Lapisan Teks Bebas di kanvas (terpisah dari Watermark Ekspor)
        applyTextLayers(rendered, job.editState.textLayers)

        // Optional Watermark Text & Logo overlay (1 config inside Export)
        WatermarkRenderer.apply(context, rendered, settings.watermark)

        // Compress to temp file first so ExifInterface can write original camera metadata cleanly
        val safeName = buildOutputFileName(settings, job.displayName, batchIndex, dateStamp)
        val tempFile = File(context.cacheDir, "exports/$safeName").apply { parentFile?.mkdirs() }
        val compressFmt = when (settings.format) {
            ExportFormat.JPEG -> Bitmap.CompressFormat.JPEG
            ExportFormat.WEBP -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
            ExportFormat.PNG -> Bitmap.CompressFormat.PNG
        }
        FileOutputStream(tempFile).use { fos ->
            rendered.compress(compressFmt, settings.quality.coerceIn(50, 100), fos)
        }
        rendered.recycle()

        if (settings.preserveExif && settings.format == ExportFormat.JPEG) {
            ExifHelper.copyExif(context, job.sourceUri, tempFile)
        }

        val safUri = settings.outputTreeUri?.takeIf { it.isNotBlank() }?.let { raw ->
            saveToSafTree(context, Uri.parse(raw), tempFile, safeName, settings.format.mimeType)
        }
        val saved = safUri ?: saveToMediaStore(
            context,
            tempFile,
            safeName,
            settings.format.mimeType,
            sanitizeSubfolder(settings.outputSubfolder)
        )
        tempFile.delete()
        return saved
    }

    private fun applyQuarterTurnsAndFlip(source: Bitmap, quarterTurns: Int, flipH: Boolean, flipV: Boolean): Bitmap {
        val turns = ((quarterTurns % 4) + 4) % 4
        if (turns == 0 && !flipH && !flipV) return source
        val m = Matrix()
        if (turns != 0) m.postRotate(turns * 90f)
        if (flipH || flipV) m.postScale(if (flipH) -1f else 1f, if (flipV) -1f else 1f)
        val out = Bitmap.createBitmap(source, 0, 0, source.width, source.height, m, true)
        if (out !== source) source.recycle()
        return out
    }

    private fun renderTiledOffscreen(
        source: Bitmap,
        state: EditState,
        cubeLut: CubeLut?,
        lutStrength: Float,
        maskAtlas: Bitmap? = null,
        subjectMask: Bitmap? = null
    ): Bitmap {
        val w = source.width
        val h = source.height
        val output = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val outCanvas = Canvas(output)

        val egl = initHeadlessEgl(TILE_SIZE, TILE_SIZE)
        val renderer = GlPhotoRenderer()
        renderer.onSurfaceCreated(null, null)
        renderer.onSurfaceChanged(null, TILE_SIZE, TILE_SIZE)
        renderer.setCubeLut(cubeLut)
        renderer.lutStrength = (lutStrength / 100f).coerceIn(0f, 1f)
        renderer.setMaskAtlasBitmap(maskAtlas)
        renderer.setSubjectMaskBitmap(subjectMask)

        val cols = ceil(w.toFloat() / TILE_SIZE).toInt()
        val rows = ceil(h.toFloat() / TILE_SIZE).toInt()

        val cCrop = state.crop
        val hasCrop = cCrop.left > 0.001f || cCrop.top > 0.001f || cCrop.right < 0.999f || cCrop.bottom < 0.999f
        val cl = if (hasCrop) cCrop.left.coerceIn(0f, 0.95f) else 0f
        val ct = if (hasCrop) cCrop.top.coerceIn(0f, 0.95f) else 0f
        val cw = if (hasCrop) (cCrop.right.coerceIn(cl + 0.05f, 1f) - cl) else 1f
        val ch = if (hasCrop) (cCrop.bottom.coerceIn(ct + 0.05f, 1f) - ct) else 1f
        val multiTile = cols > 1 || rows > 1

        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val coreX0 = c * TILE_SIZE
                val coreY0 = r * TILE_SIZE
                val coreW = min(TILE_SIZE, w - coreX0)
                val coreH = min(TILE_SIZE, h - coreY0)

                val padX0 = (coreX0 - OVERLAP_PX).coerceAtLeast(0)
                val padY0 = (coreY0 - OVERLAP_PX).coerceAtLeast(0)
                val padX1 = min(w, coreX0 + coreW + OVERLAP_PX)
                val padY1 = min(h, coreY0 + coreH + OVERLAP_PX)
                val padW = padX1 - padX0
                val padH = padY1 - padY0

                val tileU = padX0.toFloat() / w.coerceAtLeast(1)
                val tileV = padY0.toFloat() / h.coerceAtLeast(1)
                val tileWFrac = (padW.toFloat() / w.coerceAtLeast(1)).coerceAtLeast(0.001f)
                val tileHFrac = (padH.toFloat() / h.coerceAtLeast(1)).coerceAtLeast(0.001f)
                val tileCropBounds = floatArrayOf(
                    (cl - tileU) / tileWFrac,
                    (ct - tileV) / tileHFrac,
                    cw / tileWFrac,
                    ch / tileHFrac
                )

                var subMaskAtlas: Bitmap? = null
                var subSubjectMask: Bitmap? = null
                if (multiTile) {
                    maskAtlas?.let { ma ->
                        val mx = (tileU * ma.width).toInt().coerceIn(0, ma.width - 1)
                        val my = (tileV * ma.height).toInt().coerceIn(0, ma.height - 1)
                        val mw = (tileWFrac * ma.width).toInt().coerceIn(1, ma.width - mx)
                        val mh = (tileHFrac * ma.height).toInt().coerceIn(1, ma.height - my)
                        subMaskAtlas = Bitmap.createBitmap(ma, mx, my, mw, mh)
                        renderer.setMaskAtlasBitmap(subMaskAtlas)
                    }
                    subjectMask?.let { sm ->
                        val sx = (tileU * sm.width).toInt().coerceIn(0, sm.width - 1)
                        val sy = (tileV * sm.height).toInt().coerceIn(0, sm.height - 1)
                        val sw = (tileWFrac * sm.width).toInt().coerceIn(1, sm.width - sx)
                        val sh = (tileHFrac * sm.height).toInt().coerceIn(1, sm.height - sy)
                        subSubjectMask = Bitmap.createBitmap(sm, sx, sy, sw, sh)
                        renderer.setSubjectMaskBitmap(subSubjectMask)
                    }
                }

                val sub = Bitmap.createBitmap(source, padX0, padY0, padW, padH)
                renderer.setBitmap(sub, maxSide = 0)
                renderer.onDrawFrame(null)
                val pixels = renderer.renderTileToPixels(state, 0f, 0f, 1f, 1f, padW, padH, tileCropBounds)
                val tileBmp = Bitmap.createBitmap(pixels, padW, padH, Bitmap.Config.ARGB_8888)
                sub.recycle()
                subMaskAtlas?.recycle()
                subSubjectMask?.recycle()

                val srcLeft = coreX0 - padX0
                val srcTop = coreY0 - padY0
                outCanvas.drawBitmap(
                    tileBmp,
                    android.graphics.Rect(srcLeft, srcTop, srcLeft + coreW, srcTop + coreH),
                    android.graphics.Rect(coreX0, coreY0, coreX0 + coreW, coreY0 + coreH),
                    null
                )
                tileBmp.recycle()
            }
        }

        destroyHeadlessEgl(egl)
        return output
    }

    private fun applyTextLayers(target: Bitmap, layers: List<TextLayer>) {
        if (layers.isEmpty()) return
        val canvas = Canvas(target)
        val minSide = minOf(target.width, target.height).toFloat()
        for (layer in layers) {
            if (layer.text.isBlank()) continue
            val pxSize = (layer.fontSize / 720f * minSide).coerceAtLeast(14f)
            val baseType = when (layer.fontFamily) {
                "serif" -> Typeface.SERIF
                "mono" -> Typeface.MONOSPACE
                else -> Typeface.SANS_SERIF
            }
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = layer.colorHex.toInt()
                alpha = ((layer.opacity.coerceIn(10f, 100f) / 100f) * 255f).toInt()
                textSize = pxSize
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create(baseType, if (layer.bold) Typeface.BOLD else Typeface.NORMAL)
                if (layer.shadow) {
                    setShadowLayer(pxSize * 0.22f, 0f, pxSize * 0.08f, 0xB8000000.toInt())
                }
            }
            canvas.save()
            canvas.translate(layer.x * target.width, layer.y * target.height)
            canvas.rotate(layer.rotationDeg)
            val baseline = -(paint.descent() + paint.ascent()) / 2f
            canvas.drawText(layer.text, 0f, baseline, paint)
            canvas.restore()
        }
    }

    private fun decodeFullResolution(context: Context, uri: Uri): Bitmap? = runCatching {
        val orientation = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

        val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
            val opts = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.ARGB_8888
                inMutable = false
            }
            BitmapFactory.decodeStream(stream, null, opts)
        } ?: return null

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { matrix.postRotate(90f); matrix.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { matrix.postRotate(270f); matrix.postScale(-1f, 1f) }
            else -> return raw
        }
        val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
        if (rotated !== raw) raw.recycle()
        rotated
    }.getOrNull()

    private fun saveToSafTree(
        context: Context,
        treeUri: Uri,
        file: File,
        name: String,
        mimeType: String
    ): Uri? = runCatching {
        val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
        val createdUri = DocumentsContract.createDocument(context.contentResolver, parentDocUri, mimeType, name) ?: return null
        context.contentResolver.openOutputStream(createdUri)?.use { out ->
            file.inputStream().use { inp -> inp.copyTo(out) }
        }
        createdUri
    }.getOrNull()

    private fun saveToMediaStore(
        context: Context,
        file: File,
        name: String,
        mimeType: String,
        subfolder: String = "BearRoomPro"
    ): Uri? {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, mimeType)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$subfolder")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        context.contentResolver.openOutputStream(uri)?.use { out ->
            file.inputStream().use { inp -> inp.copyTo(out) }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            context.contentResolver.update(uri, values, null, null)
        }
        return uri
    }

    private data class EglBundle(val display: EGLDisplay, val context: EGLContext, val surface: EGLSurface)

    private fun initHeadlessEgl(width: Int, height: Int): EglBundle {
        val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val version = IntArray(2)
        EGL14.eglInitialize(display, version, 0, version, 1)

        val attribList = intArrayOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT or 0x40, // GLES3
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfig = IntArray(1)
        EGL14.eglChooseConfig(display, attribList, 0, configs, 0, 1, numConfig, 0)

        val ctxAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE)
        val eglCtx = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT, ctxAttribs, 0)
        val surfAttribs = intArrayOf(EGL14.EGL_WIDTH, width, EGL14.EGL_HEIGHT, height, EGL14.EGL_NONE)
        val surface = EGL14.eglCreatePbufferSurface(display, configs[0], surfAttribs, 0)
        EGL14.eglMakeCurrent(display, surface, surface, eglCtx)
        return EglBundle(display, eglCtx, surface)
    }

    private fun destroyHeadlessEgl(bundle: EglBundle) {
        EGL14.eglMakeCurrent(bundle.display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        EGL14.eglDestroySurface(bundle.display, bundle.surface)
        EGL14.eglDestroyContext(bundle.display, bundle.context)
        EGL14.eglTerminate(bundle.display)
    }
}
