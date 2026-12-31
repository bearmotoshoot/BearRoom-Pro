package id.web.bearroom.pro.data

import android.content.Context
import android.os.Environment
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class PhotoDraftRecord(
    val id: String,
    val uriString: String,
    val displayName: String,
    val exifSummary: String = "",
    val editState: EditState = EditState(),
    val rating: Int = 0,
    val flag: PhotoFlag = PhotoFlag.NONE,
    val importedAt: Long = 0L,
    val capturedDate: String = "",
    val isBlurry: Boolean? = null,
    val sharpnessScore: Int? = null,
    val isSubjectCropped: Boolean? = null,
    val croppedEdges: List<String> = emptyList()
)

@Serializable
data class WorkspaceDraftSnapshot(
    val version: Int = 2,
    val lastEditedPhotoId: String? = null,
    val lastEditedPhotoName: String? = null,
    val items: List<PhotoDraftRecord> = emptyList()
)

/**
 * Penyimpanan auto-save draft ringan berbasis JSON di filesDir.
 * Tidak menyalin file foto asli sehingga aman untuk sesi 1.500–5.000+ foto.
 */
object WorkspaceDraftStore {
    private const val FILE_NAME = "bearroom_draft.json"
    private const val BAK_FILE_NAME = "bearroom_draft.bak"
    private const val BACKUP_FILE_NAME = "bearroom_backup.json"
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
    }

    @Synchronized
    fun save(
        context: Context,
        records: List<PhotoDraftRecord>,
        lastEditedPhotoId: String? = null,
        lastEditedPhotoName: String? = null
    ) {
        runCatching {
            val file = File(context.filesDir, FILE_NAME)
            val bak = File(context.filesDir, BAK_FILE_NAME)
            val tmp = File(context.filesDir, "$FILE_NAME.tmp")
            val payload = WorkspaceDraftSnapshot(
                items = records,
                lastEditedPhotoId = lastEditedPhotoId,
                lastEditedPhotoName = lastEditedPhotoName
            )
            tmp.writeText(json.encodeToString(payload))
            if (tmp.exists() && tmp.length() > 0L) {
                // Simpan salinan terakhir yang valid ke .bak sebelum menimpa file utama
                if (file.exists() && file.length() > 0L) {
                    runCatching { file.copyTo(bak, overwrite = true) }
                }
                val renamed = tmp.renameTo(file)
                if (!renamed) {
                    // Fallback aman jika filesystem menolak rename overwrite
                    tmp.copyTo(file, overwrite = true)
                    tmp.delete()
                }
            }
        }
    }

    private fun decodeFile(file: File): WorkspaceDraftSnapshot? {
        if (!file.exists() || file.length() == 0L) return null
        return runCatching {
            val text = file.readText()
            if (text.isBlank()) null else json.decodeFromString<WorkspaceDraftSnapshot>(text)
        }.getOrNull()
    }

    fun loadSnapshot(context: Context): WorkspaceDraftSnapshot {
        val primary = decodeFile(File(context.filesDir, FILE_NAME))
        if (primary != null) return primary
        // Fallback otomatis ke cadangan .bak jika draft utama korup / terpotong saat mati daya
        val fallback = decodeFile(File(context.filesDir, BAK_FILE_NAME))
        return fallback ?: WorkspaceDraftSnapshot()
    }

    fun load(context: Context): List<PhotoDraftRecord> = loadSnapshot(context).items

    fun clear(context: Context) {
        runCatching { File(context.filesDir, FILE_NAME).delete() }
        runCatching { File(context.filesDir, BAK_FILE_NAME).delete() }
    }

    private fun backupFile(context: Context): File {
        val docs = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS)
            ?: File(context.filesDir, "backup")
        val dir = File(docs, "BearRoomPro")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, BACKUP_FILE_NAME)
    }

    fun exportBackup(
        context: Context,
        records: List<PhotoDraftRecord>,
        lastEditedPhotoId: String? = null,
        lastEditedPhotoName: String? = null
    ): Result<File> = runCatching {
        val target = backupFile(context)
        val payload = WorkspaceDraftSnapshot(
            items = records,
            lastEditedPhotoId = lastEditedPhotoId,
            lastEditedPhotoName = lastEditedPhotoName
        )
        target.writeText(json.encodeToString(payload))
        target
    }

    fun importBackup(context: Context): Result<WorkspaceDraftSnapshot> = runCatching {
        val target = backupFile(context)
        require(target.exists()) { "File cadangan belum ditemukan" }
        json.decodeFromString<WorkspaceDraftSnapshot>(target.readText())
    }
}

