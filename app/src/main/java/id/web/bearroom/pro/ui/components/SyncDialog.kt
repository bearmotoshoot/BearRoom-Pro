package id.web.bearroom.pro.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.web.bearroom.pro.data.SyncSelection
import id.web.bearroom.pro.ui.theme.BearColors

@Composable
fun SyncDialog(
    isCopyMode: Boolean,
    selection: SyncSelection,
    onSelectionChange: (SyncSelection) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BearColors.SurfaceElevated,
        titleContentColor = BearColors.TextPrimary,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isCopyMode) "Salin Setelan" else "Sinkronkan Foto",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row {
                    TextButton(onClick = {
                        onSelectionChange(SyncSelection(true, true, true, true, true, true, true, true, true))
                    }) { Text("Semua", color = BearColors.PrimaryCyan, fontSize = 12.sp) }
                    TextButton(onClick = {
                        onSelectionChange(SyncSelection(false, false, false, false, false, false, false, false, false))
                    }) { Text("Nihil", color = BearColors.TextSecondary, fontSize = 12.sp) }
                }
            }
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                CheckRow("Cahaya", "Pencahayaan, Kontras, Sorotan, Bayangan, Putih, Hitam", selection.light) {
                    onSelectionChange(selection.copy(light = it))
                }
                CheckRow("Kurva Nada", "RGB (Master), Merah, Hijau, Biru & Parametrik", selection.toneCurve) {
                    onSelectionChange(selection.copy(toneCurve = it))
                }
                CheckRow("Warna", "Suhu, Corak, Getaran, Saturasi", selection.color) {
                    onSelectionChange(selection.copy(color = it))
                }
                CheckRow("Pencampur Warna (HSL) & Roda Gradasi", "8 kanal HSL + Bayangan/Midtone/Sorotan", selection.colorMixerAndGrading) {
                    onSelectionChange(selection.copy(colorMixerAndGrading = it))
                }
                CheckRow("Efek", "Tekstur, Kejernihan, Kabut, Vinyet, Butiran", selection.effects) {
                    onSelectionChange(selection.copy(effects = it))
                }
                CheckRow("Detail", "Penajaman & Pengurangan Noise", selection.detail) {
                    onSelectionChange(selection.copy(detail = it))
                }
                CheckRow("Masking", "Layer Kuas, Radial, Linear, & Deteksi Objek", selection.masking) {
                    onSelectionChange(selection.copy(masking = it))
                }
                CheckRow("Blur Lensa", "Bokeh & Titik Fokus", selection.lensBlur) {
                    onSelectionChange(selection.copy(lensBlur = it))
                }
                CheckRow("Optik & Potong", "Distorsi, Rotasi, Rasio Aspek", selection.opticsAndCrop) {
                    onSelectionChange(selection.copy(opticsAndCrop = it))
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = BearColors.PrimaryCyan)
            ) {
                Text(if (isCopyMode) "Salin Setelan" else "Sinkronkan", color = androidx.compose.ui.graphics.Color.White, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal", color = BearColors.TextSecondary)
            }
        }
    )
}

@Composable
private fun CheckRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onChange,
            colors = CheckboxDefaults.colors(
                checkedColor = BearColors.PrimaryCyan,
                checkmarkColor = androidx.compose.ui.graphics.Color.White,
                uncheckedColor = BearColors.Border
            )
        )
        Column(modifier = Modifier.padding(start = 6.dp)) {
            Text(title, color = BearColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = BearColors.TextSecondary, fontSize = 11.sp)
        }
    }
}
