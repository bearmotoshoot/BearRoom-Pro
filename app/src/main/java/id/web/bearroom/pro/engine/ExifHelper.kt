package id.web.bearroom.pro.engine

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.exifinterface.media.ExifInterface
import java.io.File

data class PhotoExifInfo(
    val camera: String = "Kamera / Lokal",
    val lens: String = "–",
    val shutter: String = "–",
    val aperture: String = "–",
    val iso: String = "–",
    val focal: String = "–",
    val resolution: String = "–",
    val date: String = "–",
    val fileSize: String = "–"
)

object ExifHelper {

    private val PRESERVED_TAGS = listOf(
        ExifInterface.TAG_MAKE,
        ExifInterface.TAG_MODEL,
        ExifInterface.TAG_LENS_MAKE,
        ExifInterface.TAG_LENS_MODEL,
        ExifInterface.TAG_LENS_SPECIFICATION,
        ExifInterface.TAG_DATETIME,
        ExifInterface.TAG_DATETIME_ORIGINAL,
        ExifInterface.TAG_DATETIME_DIGITIZED,
        ExifInterface.TAG_EXPOSURE_TIME,
        ExifInterface.TAG_F_NUMBER,
        ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
        ExifInterface.TAG_FOCAL_LENGTH,
        ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM,
        ExifInterface.TAG_WHITE_BALANCE,
        ExifInterface.TAG_FLASH,
        ExifInterface.TAG_METERING_MODE,
        ExifInterface.TAG_EXPOSURE_PROGRAM,
        ExifInterface.TAG_EXPOSURE_BIAS_VALUE,
        ExifInterface.TAG_COLOR_SPACE,
        ExifInterface.TAG_GPS_LATITUDE,
        ExifInterface.TAG_GPS_LATITUDE_REF,
        ExifInterface.TAG_GPS_LONGITUDE,
        ExifInterface.TAG_GPS_LONGITUDE_REF,
        ExifInterface.TAG_GPS_ALTITUDE,
        ExifInterface.TAG_GPS_ALTITUDE_REF,
        ExifInterface.TAG_GPS_TIMESTAMP,
        ExifInterface.TAG_GPS_DATESTAMP,
        ExifInterface.TAG_COPYRIGHT,
        ExifInterface.TAG_ARTIST
    )

    fun copyExif(context: Context, sourceUri: Uri, targetFile: File) {
        runCatching {
            val srcStream = context.contentResolver.openInputStream(sourceUri) ?: return
            srcStream.use { stream ->
                val srcExif = ExifInterface(stream)
                val dstExif = ExifInterface(targetFile.absolutePath)
                PRESERVED_TAGS.forEach { tag ->
                    srcExif.getAttribute(tag)?.let { value ->
                        dstExif.setAttribute(tag, value)
                    }
                }
                dstExif.setAttribute(ExifInterface.TAG_SOFTWARE, "BearRoom Pro")
                dstExif.setAttribute(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL.toString()
                )
                dstExif.saveAttributes()
            }
        }
    }

    fun readSummary(context: Context, uri: Uri): String = runCatching {
        val stream = context.contentResolver.openInputStream(uri) ?: return ""
        stream.use { s ->
            val exif = ExifInterface(s)
            val model = exif.getAttribute(ExifInterface.TAG_MODEL) ?: ""
            val focal = exif.getAttribute(ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM)?.let { "${it}mm" } ?: ""
            val fNum = exif.getAttribute(ExifInterface.TAG_F_NUMBER)?.let { "f/$it" } ?: ""
            val iso = exif.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY)?.let { "ISO $it" } ?: ""
            listOf(model, focal, fNum, iso).filter { it.isNotBlank() }.joinToString(" · ")
        }
    }.getOrDefault("")

    fun readDetailedInfo(context: Context, uri: Uri): PhotoExifInfo = runCatching {
        var sizeText = "–"
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val bytes = c.getLong(0)
                if (bytes > 0L) {
                    sizeText = if (bytes < 1024L * 1024L) {
                        "${bytes / 1024L} KB"
                    } else {
                        String.format(java.util.Locale.forLanguageTag("id-ID"), "%.1f MB", bytes / (1024f * 1024f))
                    }
                }
            }
        }
        val stream = context.contentResolver.openInputStream(uri) ?: return PhotoExifInfo(fileSize = sizeText)
        stream.use { s ->
            val exif = ExifInterface(s)
            val model = exif.getAttribute(ExifInterface.TAG_MODEL)?.takeIf { it.isNotBlank() } ?: "Kamera / Lokal"
            val lens = exif.getAttribute(ExifInterface.TAG_LENS_MODEL)?.takeIf { it.isNotBlank() } ?: "–"
            val expRaw = exif.getAttributeDouble(ExifInterface.TAG_EXPOSURE_TIME, 0.0)
            val shutter = if (expRaw > 0.0) {
                if (expRaw >= 1.0) "${String.format(java.util.Locale.US, "%.1f", expRaw)}s"
                else "1/${(1.0 / expRaw).toInt().coerceAtLeast(1)}"
            } else "–"
            val fRaw = exif.getAttribute(ExifInterface.TAG_F_NUMBER)?.takeIf { it.isNotBlank() }
            val aperture = if (fRaw != null) "f/$fRaw" else "–"
            val isoRaw = exif.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY)?.takeIf { it.isNotBlank() }
            val iso = if (isoRaw != null) "ISO $isoRaw" else "–"
            val focalRaw = exif.getAttribute(ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM)?.takeIf { it.isNotBlank() }
            val focal = if (focalRaw != null) "${focalRaw}mm" else "–"
            val w = exif.getAttributeInt(ExifInterface.TAG_IMAGE_WIDTH, 0)
            val h = exif.getAttributeInt(ExifInterface.TAG_IMAGE_LENGTH, 0)
            val res = if (w > 0 && h > 0) "$w × $h px" else "–"
            val date = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                ?: exif.getAttribute(ExifInterface.TAG_DATETIME)
                ?: "–"
            PhotoExifInfo(
                camera = model,
                lens = lens,
                shutter = shutter,
                aperture = aperture,
                iso = iso,
                focal = focal,
                resolution = res,
                date = date,
                fileSize = sizeText
            )
        }
    }.getOrDefault(PhotoExifInfo())
}
