package id.web.bearroom.pro.ui.components

import android.os.Environment
import android.os.StatFs
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.web.bearroom.pro.data.AiEngineMode
import id.web.bearroom.pro.data.AiKeyConfig
import id.web.bearroom.pro.data.ColorSpaceOption
import id.web.bearroom.pro.engine.CloudAiClient
import id.web.bearroom.pro.engine.CloudAiDiagnostics
import id.web.bearroom.pro.engine.LamaModel
import id.web.bearroom.pro.engine.CrashLog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import id.web.bearroom.pro.ui.theme.BearColors
import java.util.Locale

@Composable
fun SettingsDialog(
    colorSpace: ColorSpaceOption,
    hapticSnap: Boolean,
    keepScreenOn: Boolean,
    inpaintBackend: String,
    segmentBackend: String,
    activeLutName: String?,
    aiConfig: AiKeyConfig,
    aiDiagnostics: CloudAiDiagnostics = CloudAiDiagnostics(),
    onAiConfigChange: (AiKeyConfig) -> Unit,
    onResetAiCooldowns: () -> Unit = {},
    onColorSpaceChange: (ColorSpaceOption) -> Unit,
    onHapticSnapChange: (Boolean) -> Unit,
    onKeepScreenOnChange: (Boolean) -> Unit,
    onBackupDraft: () -> Unit,
    onRestoreDraft: () -> Unit,
    onClearCache: () -> Unit,
    onDismiss: () -> Unit
) {
    var draftAi by remember(aiConfig) { mutableStateOf(aiConfig) }
    var showKeys by remember { mutableStateOf(false) }
    var showAllGeminiSlots by remember { mutableStateOf(false) }
    var bulkGeminiText by remember { mutableStateOf("") }

    val freeStorageLabel = remember {
        runCatching {
            val stat = StatFs(Environment.getExternalStorageDirectory().path)
            val gb = stat.availableBytes / (1024.0 * 1024.0 * 1024.0)
            "${String.format(Locale.forLanguageTag("id-ID"), "%.1f", gb)} GB tersedia"
        }.getOrDefault("Tidak diketahui")
    }

    AlertDialog(
        onDismissRequest = {
            onAiConfigChange(draftAi)
            onDismiss()
        },
        containerColor = BearColors.SurfaceElevated,
        title = {
            Text(
                text = "Pengaturan BearRoom Pro",
                color = BearColors.TextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OfflineEraserPicker()
                CrashReportButton()

                // Mode Pemrosesan AI (Offline vs Online Cloud AI)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(BearColors.Surface)
                        .border(1.dp, BearColors.Border, RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Mode Pemrosesan AI",
                            color = BearColors.PrimaryCyan,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        IconButton(
                            onClick = { showKeys = !showKeys },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                if (showKeys) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                                contentDescription = "Tampilkan/Sembunyikan API Key",
                                tint = BearColors.TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        AiEngineMode.entries.forEach { mode ->
                            FilterChip(
                                selected = draftAi.mode == mode,
                                onClick = {
                                    draftAi = draftAi.copy(mode = mode)
                                    onAiConfigChange(draftAi)
                                },
                                label = {
                                    Text(
                                        if (mode == AiEngineMode.OFFLINE) "Offline" else "Online AI",
                                        fontSize = 11.sp
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Indikator Status Aktif & Diagnostik HTTP
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(BearColors.SurfaceElevated)
                            .border(1.dp, BearColors.Border, RoundedCornerShape(8.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Status & Diagnostik AI Online",
                                color = BearColors.PrimaryCyan,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            TextButton(
                                onClick = onResetAiCooldowns,
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                modifier = Modifier.height(24.dp)
                            ) {
                                Text("Reset Cooldown", color = BearColors.PrimaryCyan, fontSize = 9.5.sp)
                            }
                        }
                        Text(
                            text = buildString {
                                append(aiDiagnostics.geminiStatusText)
                                if (aiDiagnostics.geminiCooldownCount > 0) {
                                    append(" · ${aiDiagnostics.geminiCooldownCount} cooldown")
                                }
                            },
                            color = BearColors.TextPrimary,
                            fontSize = 10.5.sp
                        )
                        if (!aiDiagnostics.lastGeminiError.isNullOrBlank()) {
                            Text(
                                "Error Gemini terakhir: ${aiDiagnostics.lastGeminiError}",
                                color = androidx.compose.ui.graphics.Color(0xFFFF8A80),
                                fontSize = 9.5.sp
                            )
                        }
                        Text(
                            text = buildString {
                                append(aiDiagnostics.cloudflareStatusText)
                                if (aiDiagnostics.lastCloudflareModel.isNotBlank()) {
                                    val shortModel = aiDiagnostics.lastCloudflareModel.substringAfterLast('/')
                                    append(" · $shortModel")
                                }
                            },
                            color = BearColors.TextPrimary,
                            fontSize = 10.5.sp
                        )
                        if (!aiDiagnostics.lastCloudflareError.isNullOrBlank()) {
                            Text(
                                "Error Cloudflare terakhir: ${aiDiagnostics.lastCloudflareError}",
                                color = androidx.compose.ui.graphics.Color(0xFFFF8A80),
                                fontSize = 9.5.sp
                            )
                        }
                    }

                    val keyVisual = if (showKeys) VisualTransformation.None else PasswordVisualTransformation()
                    val normalizedGemini = draftAi.normalizedGeminiKeys()
                    val filledGeminiCount = normalizedGemini.count { it.isNotEmpty() }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Gemini 3.5 Flash Lite ($filledGeminiCount/${AiKeyConfig.GEMINI_SLOT_COUNT} Slot)",
                                color = BearColors.TextPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                "Smart Finder & Masking · kompres maks 768px · rotasi otomatis",
                                color = BearColors.TextSecondary,
                                fontSize = 9.5.sp
                            )
                        }
                    }

                    // Kotak Tempel Massal (Bulk Paste)
                    OutlinedTextField(
                        value = bulkGeminiText,
                        onValueChange = { bulkGeminiText = it },
                        label = { Text("Tempel Massal (Bulk Paste) 11 Key", fontSize = 10.sp) },
                        placeholder = { Text("Pisahkan dengan koma atau baris baru...", fontSize = 10.sp) },
                        minLines = 2,
                        maxLines = 4,
                        visualTransformation = keyVisual,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                draftAi = draftAi.withBulkGeminiKeys(bulkGeminiText)
                                bulkGeminiText = ""
                                onAiConfigChange(draftAi)
                            },
                            enabled = bulkGeminiText.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = BearColors.PrimaryCyan),
                            modifier = Modifier.weight(1f).height(34.dp),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                        ) {
                            Text("Terapkan ke 11 Slot", color = BearColors.Background, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Button(
                            onClick = {
                                draftAi = draftAi.copy(geminiKeys = List(AiKeyConfig.GEMINI_SLOT_COUNT) { "" })
                                bulkGeminiText = ""
                                onAiConfigChange(draftAi)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = BearColors.SurfaceElevated),
                            modifier = Modifier
                                .height(34.dp)
                                .border(1.dp, BearColors.Border, RoundedCornerShape(8.dp)),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 0.dp)
                        ) {
                            Text("Kosongkan", color = BearColors.TextSecondary, fontSize = 10.sp)
                        }
                    }

                    TextButton(
                        onClick = { showAllGeminiSlots = !showAllGeminiSlots },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                        modifier = Modifier.height(28.dp)
                    ) {
                        Text(
                            if (showAllGeminiSlots) "Sembunyikan Daftar 11 Slot" else "Lihat / Edit 11 Slot Key (#1 - #11)",
                            color = BearColors.PrimaryCyan,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    if (showAllGeminiSlots) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            normalizedGemini.forEachIndexed { idx, keyValue ->
                                OutlinedTextField(
                                    value = keyValue,
                                    onValueChange = { next ->
                                        draftAi = draftAi.withGeminiSlot(idx, next)
                                    },
                                    label = { Text("Gemini Key #${idx + 1}", fontSize = 10.sp) },
                                    singleLine = true,
                                    visualTransformation = keyVisual,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(2.dp))
                    Text(
                        "Cloudflare Workers AI · FLUX.2 Klein (2 Akun)",
                        color = BearColors.TextPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        "Hapus: flux-2-klein-4b · Regenerasi: flux-2-klein-9b · steps=4 · Smart Crop",
                        color = BearColors.TextSecondary,
                        fontSize = 9.5.sp
                    )
                    Text("Akun #1 (Utama)", color = BearColors.TextSecondary, fontSize = 10.sp)
                    OutlinedTextField(
                        value = draftAi.cfAccount1,
                        onValueChange = { draftAi = draftAi.copy(cfAccount1 = it) },
                        label = { Text("Account ID #1", fontSize = 10.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = draftAi.cfToken1,
                        onValueChange = { draftAi = draftAi.copy(cfToken1 = it) },
                        label = { Text("API Token #1", fontSize = 10.sp) },
                        singleLine = true,
                        visualTransformation = keyVisual,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text("Akun #2 (Cadangan / Auto-Failover)", color = BearColors.TextSecondary, fontSize = 10.sp)
                    OutlinedTextField(
                        value = draftAi.cfAccount2,
                        onValueChange = { draftAi = draftAi.copy(cfAccount2 = it) },
                        label = { Text("Account ID #2", fontSize = 10.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = draftAi.cfToken2,
                        onValueChange = { draftAi = draftAi.copy(cfToken2 = it) },
                        label = { Text("API Token #2", fontSize = 10.sp) },
                        singleLine = true,
                        visualTransformation = keyVisual,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text(
                        "Disimpan terenkripsi AndroidKeyStore AES-256-GCM · Cooldown 60 dtk jika 429/timeout · Auto-fallback ke MI-GAN v2 offline bila kedua akun gagal.",
                        color = BearColors.TextSecondary,
                        fontSize = 9.5.sp
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Ruang Warna Default", color = BearColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ColorSpaceOption.entries.forEach { cs ->
                            FilterChip(
                                selected = colorSpace == cs,
                                onClick = { onColorSpaceChange(cs) },
                                label = { Text(cs.label, fontSize = 11.sp) }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Layar Tetap Menyala", color = BearColors.TextPrimary, fontSize = 13.sp)
                        Text("Cegah layar tidur saat edit & ekspor massal", color = BearColors.TextSecondary, fontSize = 11.sp)
                    }
                    Switch(
                        checked = keepScreenOn,
                        onCheckedChange = onKeepScreenOnChange,
                        colors = SwitchDefaults.colors(checkedTrackColor = BearColors.PrimaryCyan)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Haptic Snap di Titik 0", color = BearColors.TextPrimary, fontSize = 13.sp)
                        Text("Getar halus saat slider menyentuh nilai tengah", color = BearColors.TextSecondary, fontSize = 11.sp)
                    }
                    Switch(
                        checked = hapticSnap,
                        onCheckedChange = onHapticSnapChange,
                        colors = SwitchDefaults.colors(checkedTrackColor = BearColors.PrimaryCyan)
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(BearColors.Surface)
                        .border(1.dp, BearColors.Border, RoundedCornerShape(8.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("Status Engine & Penyimpanan", color = BearColors.PrimaryCyan, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Text("Online Deteksi · ${CloudAiClient.GEMINI_MODEL}", color = BearColors.TextPrimary, fontSize = 11.sp)
                    Text("Online Hapus · flux-2-klein-4b / 9b", color = BearColors.TextPrimary, fontSize = 11.sp)
                    Text("Hapus · $inpaintBackend", color = BearColors.TextSecondary, fontSize = 11.sp)
                    Text("Offline · yolov8n-seg.onnx · $segmentBackend", color = BearColors.TextSecondary, fontSize = 11.sp)
                    Text("LUT 3D Aktif · ${activeLutName ?: "Belum dimuat"}", color = BearColors.TextSecondary, fontSize = 11.sp)
                    Text("Penyimpanan · $freeStorageLabel", color = BearColors.TextSecondary, fontSize = 11.sp)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = onBackupDraft,
                        colors = ButtonDefaults.buttonColors(containerColor = BearColors.Surface),
                        modifier = Modifier.weight(1f).border(1.dp, BearColors.Border, RoundedCornerShape(8.dp))
                    ) {
                        Text("Cadangkan", color = BearColors.PrimaryCyan, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = onRestoreDraft,
                        colors = ButtonDefaults.buttonColors(containerColor = BearColors.Surface),
                        modifier = Modifier.weight(1f).border(1.dp, BearColors.Border, RoundedCornerShape(8.dp))
                    ) {
                        Text("Pulihkan", color = BearColors.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    }
                }

                Spacer(Modifier.height(2.dp))
                Button(
                    onClick = onClearCache,
                    colors = ButtonDefaults.buttonColors(containerColor = BearColors.Surface),
                    modifier = Modifier.fillMaxWidth().border(1.dp, BearColors.Border, RoundedCornerShape(8.dp))
                ) {
                    Text("Bersihkan Cache Thumbnail", color = BearColors.TextPrimary, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onAiConfigChange(draftAi)
                onDismiss()
            }) {
                Text("Simpan & Selesai", color = BearColors.PrimaryCyan, fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
private fun OfflineEraserPicker() {
    val context = LocalContext.current
    LaunchedEffect(Unit) { LamaModel.refresh(context) }
    val progress = LamaModel.progress

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Hapus Objek Offline", color = BearColors.PrimaryCyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = !LamaModel.useLama,
                onClick = { LamaModel.select(context, false) },
                label = { Text("Cepat (MI-GAN)", fontSize = 11.sp) }
            )
            FilterChip(
                selected = LamaModel.useLama,
                enabled = LamaModel.downloaded,
                onClick = { LamaModel.select(context, true) },
                label = { Text("Kualitas (LaMa)", fontSize = 11.sp) }
            )
        }
        if (!LamaModel.downloaded) {
            TextButton(onClick = { LamaModel.download(context) }, enabled = progress == null) {
                Text(
                    if (progress == null) "Unduh LaMa (±208 MB, pakai Wi-Fi)" else "Mengunduh $progress%",
                    fontSize = 11.sp
                )
            }
        }
        LamaModel.error?.let { Text(it, color = BearColors.TextSecondary, fontSize = 11.sp) }
    }
}

@Composable
private fun CrashReportButton() {
    val context = LocalContext.current
    TextButton(onClick = {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Laporan crash", CrashLog.report(context)))
        Toast.makeText(context, "Laporan crash disalin", Toast.LENGTH_SHORT).show()
    }) {
        Text("Salin Laporan Crash", fontSize = 11.sp)
    }
}
