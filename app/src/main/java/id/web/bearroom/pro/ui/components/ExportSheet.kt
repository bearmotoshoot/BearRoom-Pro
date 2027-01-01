package id.web.bearroom.pro.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.LinearGradient
import android.graphics.Paint as AndroidPaint
import android.graphics.Shader
import android.os.Environment
import android.os.StatFs
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.web.bearroom.pro.data.ColorSpaceOption
import id.web.bearroom.pro.data.ExportFormat
import id.web.bearroom.pro.data.ExportSettings
import id.web.bearroom.pro.data.ExportSizePreset
import id.web.bearroom.pro.data.WatermarkMode
import id.web.bearroom.pro.data.WatermarkPosition
import id.web.bearroom.pro.engine.WatermarkRenderer
import id.web.bearroom.pro.ui.theme.BearColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun ExportSheet(
    isBatchMode: Boolean,
    batchLabel: String = "Ekspor Terpilih",
    photoCount: Int,
    settings: ExportSettings,
    onSettingsChange: (ExportSettings) -> Unit,
    onPickOutputFolder: (() -> Unit)? = null,
    onPickWatermarkLogo: (() -> Unit)? = null,
    previewBitmap: Bitmap? = null,
    sourceWidthPx: Int = 0,
    sourceHeightPx: Int = 0,
    onExport: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val freeMb = remember {
        runCatching {
            val stat = StatFs(Environment.getExternalStorageDirectory().path)
            (stat.availableBytes / (1024L * 1024L)).toFloat()
        }.getOrDefault(-1f)
    }
    val dateStamp = remember { SimpleDateFormat("yyyyMMdd", Locale.US).format(Date()) }
    val previewSeq = settings.autoRenameStart.coerceAtLeast(1).toString().padStart(settings.autoRenamePadding.coerceIn(2, 5), '0')
    val previewName = if (settings.useAutoRename) {
        val pref = settings.autoRenamePrefix.trim().ifBlank { "BearRoom" }
        "${pref}_${dateStamp}_${previewSeq}.${settings.format.extension}"
    } else {
        settings.filenameTemplate.ifBlank { "{NAMA}" }
            .replace("{NAMA}", "DSC04812")
            .replace("{URUT}", previewSeq)
            .replace("{TANGGAL}", dateStamp) + ".${settings.format.extension}"
    }

    // Siapkan kanvas pratinjau ukuran kecil agar live preview watermark responsif tanpa lag
    val previewBaseBitmap = remember(previewBitmap) {
        val src = previewBitmap?.takeIf { !it.isRecycled && it.width > 8 && it.height > 8 }
        if (src != null) {
            val maxW = 540
            val scale = (maxW.toFloat() / maxOf(src.width, src.height)).coerceAtMost(1f)
            val tw = (src.width * scale).roundToInt().coerceAtLeast(120)
            val th = (src.height * scale).roundToInt().coerceAtLeast(90)
            Bitmap.createScaledBitmap(src, tw, th, true)
        } else {
            val bw = 480
            val bh = 300
            Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888).also { bmp ->
                val c = AndroidCanvas(bmp)
                val bgPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        0f, 0f, bw.toFloat(), bh.toFloat(),
                        intArrayOf(0xFF1F2937.toInt(), 0xFF334155.toInt(), 0xFF18181B.toInt()),
                        null,
                        Shader.TileMode.CLAMP
                    )
                }
                c.drawRect(0f, 0f, bw.toFloat(), bh.toFloat(), bgPaint)
                val horizonPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                    color = 0x33FFFFFF
                    strokeWidth = 1.5f
                }
                c.drawLine(0f, bh * 0.62f, bw.toFloat(), bh * 0.62f, horizonPaint)
            }
        }
    }

    val renderedWatermarkPreview by produceState<Bitmap?>(
        initialValue = null,
        key1 = previewBaseBitmap,
        key2 = settings.watermark
    ) {
        if (settings.watermark.mode == WatermarkMode.NONE) {
            value = null
            return@produceState
        }
        value = withContext(Dispatchers.Default) {
            val copy = previewBaseBitmap.copy(Bitmap.Config.ARGB_8888, true)
            WatermarkRenderer.apply(context, copy, settings.watermark)
            copy
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = BearColors.SurfaceElevated
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (isBatchMode) "$batchLabel ($photoCount Foto)" else "Ekspor Foto Master (1 Foto)",
                color = BearColors.TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold
            )

            // Preset Ukuran Cepat
            Text("Preset Ukuran Cepat", color = BearColors.TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    ExportSizePreset.MASTER to { settings.copy(sizePreset = ExportSizePreset.MASTER, originalResolution = true, format = ExportFormat.JPEG, quality = 100) },
                    ExportSizePreset.IG_4_5 to { settings.copy(sizePreset = ExportSizePreset.IG_4_5, originalResolution = false, customLongEdgePx = 1350, format = ExportFormat.JPEG, quality = 92) },
                    ExportSizePreset.STORY_9_16 to { settings.copy(sizePreset = ExportSizePreset.STORY_9_16, originalResolution = false, customLongEdgePx = 1920, format = ExportFormat.JPEG, quality = 92) },
                    ExportSizePreset.WA_LIGHT to { settings.copy(sizePreset = ExportSizePreset.WA_LIGHT, originalResolution = false, customLongEdgePx = 1600, format = ExportFormat.JPEG, quality = 80) }
                ).forEach { (preset, builder) ->
                    FilterChip(
                        selected = settings.sizePreset == preset,
                        onClick = { onSettingsChange(builder()) },
                        label = { Text(preset.label, fontSize = 11.sp) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Resolusi Penuh (Asli)", color = BearColors.TextPrimary, fontSize = 13.sp)
                    Text("Ekspor 1:1 sesuai dimensi asli kamera tanpa resize", color = BearColors.TextSecondary, fontSize = 10.sp)
                }
                Switch(
                    checked = settings.originalResolution,
                    onCheckedChange = {
                        onSettingsChange(settings.copy(originalResolution = it, sizePreset = if (it) ExportSizePreset.MASTER else ExportSizePreset.CUSTOM))
                    },
                    colors = SwitchDefaults.colors(checkedTrackColor = BearColors.PrimaryCyan)
                )
            }

            if (!settings.originalResolution) {
                PrecisionSlider(
                    label = "Sisi Terpanjang Kustom",
                    value = settings.customLongEdgePx.toFloat(),
                    range = 1080f..4096f,
                    unit = " px",
                    defaultValue = 2048f,
                    onValueChange = { onSettingsChange(settings.copy(customLongEdgePx = it.toInt(), sizePreset = ExportSizePreset.CUSTOM)) }
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ExportFormat.entries.forEach { fmt ->
                    FilterChip(
                        selected = settings.format == fmt,
                        onClick = { onSettingsChange(settings.copy(format = fmt)) },
                        label = { Text(fmt.label, fontSize = 11.sp) }
                    )
                }
            }

            if (settings.format != ExportFormat.PNG) {
                PrecisionSlider(
                    label = "Kualitas",
                    value = settings.quality.toFloat(),
                    range = 50f..100f,
                    unit = "%",
                    defaultValue = 100f,
                    onValueChange = { onSettingsChange(settings.copy(quality = it.toInt())) }
                )
            }

            // Estimasi ukuran file real-time berdasarkan dimensi asli foto (atau sisi kustom)
            val hasTrueSize = sourceWidthPx > 0 && sourceHeightPx > 0
            val estW: Int
            val estH: Int
            if (settings.originalResolution) {
                estW = if (hasTrueSize) sourceWidthPx else 4000
                estH = if (hasTrueSize) sourceHeightPx else 3000
            } else {
                val targetLong = settings.customLongEdgePx
                if (hasTrueSize) {
                    if (sourceWidthPx >= sourceHeightPx) {
                        estW = targetLong
                        estH = (targetLong.toFloat() * sourceHeightPx / sourceWidthPx.coerceAtLeast(1)).roundToInt()
                    } else {
                        estH = targetLong
                        estW = (targetLong.toFloat() * sourceWidthPx / sourceHeightPx.coerceAtLeast(1)).roundToInt()
                    }
                } else {
                    estW = targetLong
                    estH = (targetLong * 2) / 3
                }
            }
            val mp = (estW.toLong() * estH.toLong()) / 1_000_000f
            val estMb = when (settings.format) {
                ExportFormat.PNG -> mp * 2.1f
                ExportFormat.WEBP -> mp * (0.08f + (settings.quality / 100f) * 0.24f)
                ExportFormat.JPEG -> mp * (0.12f + (settings.quality / 100f) * 0.36f)
            }
            val totalEstMb = estMb * photoCount.coerceAtLeast(1)
            val idLocale = Locale.forLanguageTag("id-ID")
            val isTightStorage = freeMb > 0f && totalEstMb > freeMb * 0.9f
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = buildString {
                        if (settings.originalResolution && !hasTrueSize) {
                            append("Resolusi Penuh Asli · Estimasi ≈ ${String.format(idLocale, "%.1f", estMb)} MB/foto")
                        } else {
                            append("Estimasi: ≈ ${String.format(idLocale, "%.1f", estMb)} MB/foto · $estW × $estH px")
                        }
                        if (isBatchMode && photoCount > 1) {
                            append(" · Total ≈ ${String.format(idLocale, "%.0f", totalEstMb)} MB")
                        }
                    },
                    color = if (isTightStorage) Color(0xFFFBBF24) else BearColors.PrimaryCyan,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
                if (freeMb > 0f) {
                    val freeText = if (freeMb >= 1024f) "${String.format(idLocale, "%.1f", freeMb / 1024f)} GB" else "${freeMb.toInt()} MB"
                    Text(
                        text = if (isTightStorage) {
                            "Peringatan: ruang tersisa $freeText mungkin tidak cukup! File gagal akan dilewati."
                        } else {
                            "Ruang perangkat tersisa: $freeText · file bermasalah dilewati otomatis"
                        },
                        color = if (isTightStorage) Color(0xFFF87171) else BearColors.TextSecondary,
                        fontSize = 10.sp
                    )
                }
            }

            Text("Ruang Warna", color = BearColors.TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ColorSpaceOption.entries.forEach { cs ->
                    FilterChip(
                        selected = settings.colorSpace == cs,
                        onClick = { onSettingsChange(settings.copy(colorSpace = cs)) },
                        label = { Text(cs.label, fontSize = 11.sp) }
                    )
                }
            }

            // Penamaan File & Auto-Rename Opsional Kustom
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Auto-Rename Kustom", color = BearColors.TextPrimary, fontSize = 13.sp)
                    Text("Opsional: prefiks, {TANGGAL}, nomor urut {URUT}", color = BearColors.TextSecondary, fontSize = 10.sp)
                }
                Switch(
                    checked = settings.useAutoRename,
                    onCheckedChange = { onSettingsChange(settings.copy(useAutoRename = it)) },
                    colors = SwitchDefaults.colors(checkedTrackColor = BearColors.PrimaryCyan)
                )
            }

            if (settings.useAutoRename) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = settings.autoRenamePrefix,
                        onValueChange = { onSettingsChange(settings.copy(autoRenamePrefix = it)) },
                        label = { Text("Prefiks") },
                        placeholder = { Text("Sunmori") },
                        modifier = Modifier.weight(1.4f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = settings.autoRenameStart.toString(),
                        onValueChange = { raw ->
                            val n = raw.filter { it.isDigit() }.toIntOrNull()?.coerceAtLeast(1) ?: 1
                            onSettingsChange(settings.copy(autoRenameStart = n))
                        },
                        label = { Text("Awal") },
                        modifier = Modifier.weight(0.7f),
                        singleLine = true
                    )
                }
            } else {
                OutlinedTextField(
                    value = settings.filenameTemplate,
                    onValueChange = { onSettingsChange(settings.copy(filenameTemplate = it)) },
                    label = { Text("Template ({NAMA}, {URUT}, {TANGGAL})") },
                    placeholder = { Text("{NAMA}") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
            }
            Text("Contoh: $previewName", color = BearColors.PrimaryCyan, fontSize = 10.sp, fontFamily = FontFamily.Monospace)

            // Folder Output Kustom + SAF
            OutlinedTextField(
                value = settings.outputSubfolder,
                onValueChange = { onSettingsChange(settings.copy(outputSubfolder = it)) },
                label = { Text("Subfolder Output (Pictures/...)") },
                placeholder = { Text("BearRoomPro") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            if (onPickOutputFolder != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(onClick = onPickOutputFolder, modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (settings.outputTreeUri.isNullOrBlank()) "Pilih Folder Kustom (SAF)" else "Ganti Folder SAF",
                            color = BearColors.PrimaryCyan,
                            fontSize = 11.sp
                        )
                    }
                    if (!settings.outputTreeUri.isNullOrBlank()) {
                        OutlinedButton(onClick = { onSettingsChange(settings.copy(outputTreeUri = null)) }) {
                            Text("Reset", color = BearColors.TextSecondary, fontSize = 11.sp)
                        }
                    }
                }
            }

            // Opsi Jeda Dingin Suhu (Thermal Cooldown)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Jeda Dingin Suhu", color = BearColors.TextPrimary, fontSize = 13.sp)
                    Text("Jeda mikro otomatis saat ekspor batch besar", color = BearColors.TextSecondary, fontSize = 10.sp)
                }
                Switch(
                    checked = settings.thermalCooldownEnabled,
                    onCheckedChange = { onSettingsChange(settings.copy(thermalCooldownEnabled = it)) },
                    colors = SwitchDefaults.colors(checkedTrackColor = BearColors.PrimaryCyan)
                )
            }
            if (settings.thermalCooldownEnabled) {
                PrecisionSlider(
                    label = "Setiap Berapa Foto",
                    value = settings.thermalCooldownEvery.toFloat(),
                    range = 5f..60f,
                    unit = " foto",
                    defaultValue = 25f,
                    onValueChange = { onSettingsChange(settings.copy(thermalCooldownEvery = it.toInt())) }
                )
                PrecisionSlider(
                    label = "Durasi Jeda",
                    value = settings.thermalCooldownMs.toFloat(),
                    range = 150f..2000f,
                    unit = " ms",
                    defaultValue = 350f,
                    onValueChange = { onSettingsChange(settings.copy(thermalCooldownMs = it.toInt())) }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Pertahankan Metadata EXIF Kamera", color = BearColors.TextPrimary, fontSize = 13.sp)
                Switch(
                    checked = settings.preserveExif,
                    onCheckedChange = { onSettingsChange(settings.copy(preserveExif = it)) },
                    colors = SwitchDefaults.colors(checkedTrackColor = BearColors.PrimaryCyan)
                )
            }

            // Watermark & Live Preview ala Lightroom Mobile
            Text("Tanda Air (Watermark)", color = BearColors.TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                WatermarkMode.entries.forEach { mode ->
                    FilterChip(
                        selected = settings.watermark.mode == mode,
                        onClick = { onSettingsChange(settings.copy(watermark = settings.watermark.copy(mode = mode))) },
                        label = { Text(mode.label, fontSize = 11.sp) }
                    )
                }
            }

            if (settings.watermark.mode != WatermarkMode.NONE) {
                // Kotak Live Preview Watermark Real-Time
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(172.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(BearColors.Background)
                        .border(1.dp, BearColors.Border, RoundedCornerShape(10.dp))
                ) {
                    val bmpToShow = renderedWatermarkPreview?.takeIf { !it.isRecycled } ?: previewBaseBitmap
                    Image(
                        bitmap = bmpToShow.asImageBitmap(),
                        contentDescription = "Pratinjau Watermark",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                    Text(
                        text = "Pratinjau Langsung",
                        color = BearColors.TextPrimary,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(BearColors.Background.copy(alpha = 0.76f))
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }

                if (settings.watermark.mode == WatermarkMode.LOGO || settings.watermark.mode == WatermarkMode.TEXT_AND_LOGO) {
                    if (onPickWatermarkLogo != null) {
                        OutlinedButton(onClick = onPickWatermarkLogo, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = if (settings.watermark.logoUri.isNullOrBlank()) "Pilih File Logo PNG..." else "Ganti Logo PNG Terpilih",
                                color = BearColors.PrimaryCyan,
                                fontSize = 11.sp
                            )
                        }
                    }
                }

                if (settings.watermark.mode == WatermarkMode.TEXT || settings.watermark.mode == WatermarkMode.TEXT_AND_LOGO) {
                    OutlinedTextField(
                        value = settings.watermark.text,
                        onValueChange = { onSettingsChange(settings.copy(watermark = settings.watermark.copy(text = it))) },
                        label = { Text("Teks Watermark") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    // Font & Warna & Bayangan
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf("sans" to "Sans", "serif" to "Serif", "mono" to "Mono").forEach { (key, lbl) ->
                            FilterChip(
                                selected = settings.watermark.fontFamily == key,
                                onClick = { onSettingsChange(settings.copy(watermark = settings.watermark.copy(fontFamily = key))) },
                                label = { Text(lbl, fontSize = 10.5.sp) }
                            )
                        }
                        listOf(
                            0xFFFFFFFFL to "Putih",
                            0xFF111827L to "Hitam",
                            0xFFFACC15L to "Emas"
                        ).forEach { (hex, lbl) ->
                            FilterChip(
                                selected = settings.watermark.textColorHex == hex,
                                onClick = { onSettingsChange(settings.copy(watermark = settings.watermark.copy(textColorHex = hex))) },
                                label = { Text(lbl, fontSize = 10.5.sp) }
                            )
                        }
                        FilterChip(
                            selected = settings.watermark.dropShadow,
                            onClick = { onSettingsChange(settings.copy(watermark = settings.watermark.copy(dropShadow = !settings.watermark.dropShadow))) },
                            label = { Text("Bayangan", fontSize = 10.5.sp) }
                        )
                    }
                }

                // Pemilih Posisi 9-Titik ala Lightroom + Diagonal
                Text("Posisi Tanda Air", color = BearColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val anchorRows = listOf(
                        listOf(WatermarkPosition.TOP_LEFT, WatermarkPosition.TOP_CENTER, WatermarkPosition.TOP_RIGHT),
                        listOf(WatermarkPosition.CENTER_LEFT, WatermarkPosition.CENTER, WatermarkPosition.CENTER_RIGHT),
                        listOf(WatermarkPosition.BOTTOM_LEFT, WatermarkPosition.BOTTOM_CENTER, WatermarkPosition.BOTTOM_RIGHT)
                    )
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(BearColors.Surface)
                            .border(1.dp, BearColors.Border, RoundedCornerShape(8.dp))
                            .padding(5.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        anchorRows.forEach { rowPositions ->
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                rowPositions.forEach { pos ->
                                    val selected = settings.watermark.position == pos
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(if (selected) BearColors.PrimaryCyan else BearColors.SurfaceElevated)
                                            .border(
                                                0.8.dp,
                                                if (selected) BearColors.PrimaryCyan else BearColors.Border,
                                                RoundedCornerShape(4.dp)
                                            )
                                            .clickable {
                                                onSettingsChange(settings.copy(watermark = settings.watermark.copy(position = pos)))
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(RoundedCornerShape(100.dp))
                                                .background(if (selected) BearColors.Background else BearColors.TextSecondary)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    FilterChip(
                        selected = settings.watermark.position == WatermarkPosition.TILE_DIAGONAL,
                        onClick = {
                            val nextPos = if (settings.watermark.position == WatermarkPosition.TILE_DIAGONAL) {
                                WatermarkPosition.BOTTOM_RIGHT
                            } else {
                                WatermarkPosition.TILE_DIAGONAL
                            }
                            onSettingsChange(settings.copy(watermark = settings.watermark.copy(position = nextPos)))
                        },
                        label = { Text("Pola Diagonal Berulang", fontSize = 11.sp) }
                    )
                }

                PrecisionSlider(
                    label = "Ukuran",
                    value = settings.watermark.sizePercent,
                    range = 5f..45f,
                    unit = "%",
                    defaultValue = 16f,
                    onValueChange = { onSettingsChange(settings.copy(watermark = settings.watermark.copy(sizePercent = it))) }
                )
                if (settings.watermark.position != WatermarkPosition.TILE_DIAGONAL) {
                    PrecisionSlider(
                        label = "Jarak Tepi (Margin)",
                        value = settings.watermark.marginPercent,
                        range = 0f..15f,
                        unit = "%",
                        defaultValue = 4f,
                        onValueChange = { onSettingsChange(settings.copy(watermark = settings.watermark.copy(marginPercent = it))) }
                    )
                }
                PrecisionSlider(
                    label = "Opasitas",
                    value = settings.watermark.opacityPercent,
                    range = 10f..100f,
                    unit = "%",
                    defaultValue = 82f,
                    onValueChange = { onSettingsChange(settings.copy(watermark = settings.watermark.copy(opacityPercent = it))) }
                )
            }

            Spacer(Modifier.height(4.dp))
            Button(
                onClick = onExport,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = BearColors.PrimaryCyan)
            ) {
                Text(
                    text = if (isBatchMode) "Mulai $batchLabel ($photoCount Foto)" else "Simpan Foto Master",
                    color = BearColors.Background,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
