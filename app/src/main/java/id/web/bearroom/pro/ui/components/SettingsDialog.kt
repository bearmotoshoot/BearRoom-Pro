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
    onAiConfigChange: (AiKeyConfig) -> Unit,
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

                    val keyVisual = if (showKeys) VisualTransformation.None else PasswordVisualTransformation()

                    Text(
                        "Gemini 3.5 Flash Lite (Masking & Smart Finder)",
                        color = BearColors.TextPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                    OutlinedTextField(
                        value = draftAi.geminiKey1,
                        onValueChange = { draftAi = draftAi.copy(geminiKey1 = it) },
                        label = { Text("Gemini API Key #1", fontSize = 10.sp) },
                        singleLine = true,
                        visualTransformation = keyVisual,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = draftAi.geminiKey2,
                        onValueChange = { draftAi = draftAi.copy(geminiKey2 = it) },
                        label = { Text("Gemini API Key #2 (Cadangan)", fontSize = 10.sp) },
                        singleLine = true,
                        visualTransformation = keyVisual,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(Modifier.height(2.dp))
                    Text(
                        "Cloudflare Workers AI (Hapus Objek & Regenerasi)",
                        color = BearColors.TextPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text("Slot #1 (Utama)", color = BearColors.TextSecondary, fontSize = 10.sp)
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

                    Text("Slot #2 (Cadangan)", color = BearColors.TextSecondary, fontSize = 10.sp)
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
                        "Disimpan terenkripsi AndroidKeyStore · Otomatis rotasi ke Slot #2 bila limit.",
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
                    Text("migan_pipeline_v2.onnx · $inpaintBackend", color = BearColors.TextPrimary, fontSize = 11.sp)
                    Text("yolov8n-seg.onnx · $segmentBackend", color = BearColors.TextPrimary, fontSize = 11.sp)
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
