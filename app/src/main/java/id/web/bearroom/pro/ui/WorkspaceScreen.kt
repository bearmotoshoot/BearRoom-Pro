package id.web.bearroom.pro.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Sort
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Scale
import id.web.bearroom.pro.data.GridFitMode
import id.web.bearroom.pro.data.PhotoFlag
import id.web.bearroom.pro.data.WorkspaceFilter
import id.web.bearroom.pro.data.WorkspaceSortBy
import id.web.bearroom.pro.ui.components.SettingsDialog
import id.web.bearroom.pro.ui.theme.BearColors
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WorkspaceScreen(
    viewModel: EditorViewModel,
    onImportPhotos: () -> Unit,
    onImportFolder: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    var showMenu by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showDateMenu by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    var confirmPurgeRejected by remember { mutableStateOf(false) }
    var confirmExitApp by remember { mutableStateOf(false) }
    var swipeDragX by remember { mutableFloatStateOf(0f) }
    var swipeDragY by remember { mutableFloatStateOf(0f) }

    BackHandler(enabled = !state.settingsOpen && !state.showExportSheet) {
        when {
            state.cullingMode -> viewModel.closeCullingMode()
            state.selectionMode -> viewModel.toggleSelectionMode()
            confirmExitApp -> confirmExitApp = false
            else -> confirmExitApp = true
        }
    }

    val visibleItems = state.visibleWorkspacePhotos
    val hasResumeTarget = state.lastEditedPhotoId != null && state.photos.any { it.id == state.lastEditedPhotoId }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(BearColors.CyanGlow.copy(alpha = 0.52f), BearColors.Background, BearColors.Background)
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Header Ringkas (Hanya judul + statistik + menu •••)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("BearRoom Pro", color = BearColors.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text(
                    "${state.photos.size} foto · ${state.editedCount} diedit · ${state.ratedCount} ★ · ${state.pickedCount} pick",
                    color = BearColors.TextSecondary,
                    fontSize = 11.sp
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (state.photos.isNotEmpty()) {
                    TextButton(onClick = { viewModel.toggleSelectionMode() }) {
                        Text(
                            if (state.selectionMode) "Selesai" else "Pilih",
                            color = BearColors.PrimaryCyan,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (state.selectionMode) {
                        TextButton(onClick = { viewModel.selectAllWorkspace() }) {
                            Text("Semua", color = BearColors.TextPrimary, fontSize = 12.sp)
                        }
                    }
                }
                Box {
                    IconButton(onClick = { showMenu = true }) {
                        Icon(Icons.Outlined.MoreVert, "Menu Lainnya", tint = BearColors.TextSecondary)
                    }
                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false },
                        containerColor = BearColors.SurfaceElevated
                    ) {
                        DropdownMenuItem(
                            text = { Text("Sortir Cepat (Culling)", color = BearColors.PrimaryCyan) },
                            leadingIcon = { Icon(Icons.Outlined.PlayArrow, null, tint = BearColors.PrimaryCyan) },
                            onClick = { showMenu = false; viewModel.openCullingMode() }
                        )
                        DropdownMenuItem(
                            text = { Text("Cek Buram & Terpotong", color = BearColors.TextPrimary) },
                            leadingIcon = { Icon(Icons.Outlined.WarningAmber, null, tint = Color(0xFFFBBF24)) },
                            onClick = { showMenu = false; viewModel.analyzeWorkspaceCulling() }
                        )
                        DropdownMenuItem(
                            text = { Text("Impor 1 Folder Penuh", color = BearColors.TextPrimary) },
                            leadingIcon = { Icon(Icons.Outlined.CreateNewFolder, null, tint = BearColors.PrimaryCyan) },
                            onClick = { showMenu = false; onImportFolder() }
                        )
                        DropdownMenuItem(
                            text = { Text("Ekspor Hanya Pick (${state.pickedCount})", color = Color(0xFF4ADE80)) },
                            leadingIcon = { Icon(Icons.Outlined.Download, null, tint = Color(0xFF4ADE80)) },
                            onClick = { showMenu = false; viewModel.openPickExportSheet() }
                        )
                        DropdownMenuItem(
                            text = { Text("Kepadatan Grid (${state.gridColumns} kolom)", color = BearColors.TextPrimary) },
                            leadingIcon = { Icon(Icons.Outlined.GridView, null, tint = BearColors.TextSecondary) },
                            onClick = { showMenu = false; viewModel.cycleGridColumns() }
                        )
                        DropdownMenuItem(
                            text = { Text("Rasio Grid: ${state.gridFitMode.label}", color = BearColors.TextPrimary) },
                            leadingIcon = { Icon(Icons.Outlined.AspectRatio, null, tint = if (state.gridFitMode == GridFitMode.FIT) BearColors.PrimaryCyan else BearColors.TextSecondary) },
                            onClick = { showMenu = false; viewModel.toggleGridFitMode() }
                        )
                        if (state.rejectedCount > 0) {
                            DropdownMenuItem(
                                text = { Text("Keluarkan Ditolak (${state.rejectedCount})", color = Color(0xFFFBBF24)) },
                                leadingIcon = { Icon(Icons.Outlined.DeleteSweep, null, tint = Color(0xFFFBBF24)) },
                                onClick = { showMenu = false; confirmPurgeRejected = true }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Pengaturan", color = BearColors.TextPrimary) },
                            onClick = { showMenu = false; viewModel.setSettingsOpen(true) }
                        )
                        if (state.photos.isNotEmpty()) {
                            DropdownMenuItem(
                                text = { Text("Bersihkan Ruang Kerja", color = BearColors.Danger) },
                                onClick = { showMenu = false; confirmClear = true }
                            )
                        }
                    }
                }
            }
        }

        // Bilah Lanjutkan Foto Terakhir (Quick Resume)
        if (hasResumeTarget && !state.lastEditedPhotoName.isNullOrBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(BearColors.CyanGlow)
                    .border(1.dp, BearColors.PrimaryCyan.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                    .clickable { viewModel.resumeLastEditedPhoto() }
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                    Icon(Icons.Outlined.History, null, tint = BearColors.PrimaryCyan, modifier = Modifier.size(16.dp))
                    Text(
                        "Lanjutkan: ${state.lastEditedPhotoName}",
                        color = BearColors.TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                }
                Text("Buka →", color = BearColors.PrimaryCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }

        // Bilah Pencarian, Urutkan, Filter Hari & Filter Kualitas ala Lightroom (saat ada foto)
        if (state.photos.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = state.searchQuery,
                        onValueChange = viewModel::setSearchQuery,
                        placeholder = { Text("Cari nama file...", fontSize = 12.sp) },
                        leadingIcon = { Icon(Icons.Outlined.Search, null, modifier = Modifier.size(16.dp)) },
                        trailingIcon = {
                            if (state.searchQuery.isNotEmpty()) {
                                IconButton(onClick = { viewModel.setSearchQuery("") }) {
                                    Icon(Icons.Outlined.Close, null, modifier = Modifier.size(16.dp))
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.weight(1f).height(48.dp)
                    )
                    Box {
                        FilterChip(
                            selected = false,
                            onClick = { showSortMenu = true },
                            leadingIcon = { Icon(Icons.Outlined.Sort, null, modifier = Modifier.size(14.dp)) },
                            label = { Text(state.sortBy.label, fontSize = 11.sp) }
                        )
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false },
                            containerColor = BearColors.SurfaceElevated
                        ) {
                            WorkspaceSortBy.entries.forEach { sort ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            sort.label,
                                            color = if (state.sortBy == sort) BearColors.PrimaryCyan else BearColors.TextPrimary
                                        )
                                    },
                                    onClick = {
                                        viewModel.setSortBy(sort)
                                        showSortMenu = false
                                    }
                                )
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box {
                        FilterChip(
                            selected = state.dateFilter.isNotEmpty(),
                            onClick = { showDateMenu = true },
                            leadingIcon = { Icon(Icons.Outlined.CalendarToday, null, modifier = Modifier.size(13.dp)) },
                            label = { Text(state.dateFilter.ifEmpty { "Semua Hari" }, fontSize = 11.sp) }
                        )
                        DropdownMenu(
                            expanded = showDateMenu,
                            onDismissRequest = { showDateMenu = false },
                            containerColor = BearColors.SurfaceElevated
                        ) {
                            DropdownMenuItem(
                                text = { Text("Semua Hari", color = if (state.dateFilter.isEmpty()) BearColors.PrimaryCyan else BearColors.TextPrimary) },
                                onClick = { viewModel.setDateFilter(""); showDateMenu = false }
                            )
                            state.availableDates.forEach { d ->
                                DropdownMenuItem(
                                    text = { Text(d, color = if (state.dateFilter == d) BearColors.PrimaryCyan else BearColors.TextPrimary) },
                                    onClick = { viewModel.setDateFilter(d); showDateMenu = false }
                                )
                            }
                        }
                    }
                    FilterChip(
                        selected = false,
                        onClick = { viewModel.openCullingMode() },
                        leadingIcon = { Icon(Icons.Outlined.PlayArrow, null, tint = BearColors.PrimaryCyan, modifier = Modifier.size(14.dp)) },
                        label = { Text("Sortir Cepat", color = BearColors.PrimaryCyan, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
                    )
                    WorkspaceFilter.entries.forEach { flt ->
                        val suffix = when (flt) {
                            WorkspaceFilter.BLURRY -> if (state.blurryCount > 0) " (${state.blurryCount})" else ""
                            WorkspaceFilter.CROPPED -> if (state.croppedCount > 0) " (${state.croppedCount})" else ""
                            else -> ""
                        }
                        FilterChip(
                            selected = state.filter == flt,
                            onClick = { viewModel.setFilter(flt) },
                            label = { Text("${flt.label}$suffix", fontSize = 11.sp) }
                        )
                    }
                }
            }
        }

        if (state.isImporting || state.isAnalyzingCulling) {
            Column(modifier = Modifier.fillMaxWidth()) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = BearColors.PrimaryCyan
                )
                state.cullingProgressText?.let { msg ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(msg, color = BearColors.PrimaryCyan, fontSize = 10.sp)
                        if (state.isAnalyzingCulling) {
                            TextButton(
                                onClick = { viewModel.cancelCullingAnalysis() },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier.height(22.dp)
                            ) {
                                Text("Batal", color = BearColors.Danger, fontSize = 10.sp)
                            }
                        }
                    }
                }
            }
        }

        // Grid Foto Hemat Memori (mulus untuk 1.500–5.000+ foto)
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (state.photos.isEmpty()) {
                Column(
                    modifier = Modifier.align(Alignment.Center).padding(horizontal = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Outlined.AddPhotoAlternate, null, tint = BearColors.PrimaryCyan, modifier = Modifier.size(44.dp))
                    Spacer(Modifier.height(12.dp))
                    Text("Ruang Kerja Kosong", color = BearColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Mendukung 1.500–5.000+ foto per sesi tanpa menyalin file asli. Pilih foto atau impor 1 folder sekaligus.",
                        color = BearColors.TextSecondary,
                        fontSize = 12.sp
                    )
                    Spacer(Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onImportPhotos,
                            colors = ButtonDefaults.buttonColors(containerColor = BearColors.PrimaryCyan),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("+ Impor Foto", color = BearColors.Background, fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = onImportFolder,
                            colors = ButtonDefaults.buttonColors(containerColor = BearColors.CyanGlow),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Impor Folder", color = BearColors.PrimaryCyan, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(state.gridColumns),
                    contentPadding = PaddingValues(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(visibleItems, key = { (_, p) -> p.id }) { (origIdx, photo) ->
                        val req = remember(photo.uri, state.gridColumns) {
                            val px = if (state.gridColumns >= 5) 220 else 320
                            ImageRequest.Builder(context)
                                .data(photo.uri)
                                .size(px, px)
                                .scale(Scale.FILL)
                                .crossfade(false)
                                .build()
                        }
                        Box(
                            modifier = Modifier
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(6.dp))
                                .border(
                                    width = if (photo.selectedInWorkspace) 2.dp else 1.dp,
                                    color = if (photo.selectedInWorkspace) BearColors.PrimaryCyan else BearColors.Border,
                                    shape = RoundedCornerShape(6.dp)
                                )
                                .combinedClickable(
                                    onClick = {
                                        if (state.selectionMode) viewModel.toggleSelectPhoto(origIdx)
                                        else viewModel.openEditor(origIdx)
                                    },
                                    onLongClick = { viewModel.toggleSelectPhoto(origIdx) }
                                )
                        ) {
                            AsyncImage(
                                model = req,
                                contentDescription = photo.displayName,
                                contentScale = if (state.gridFitMode == GridFitMode.FIT) ContentScale.Fit else ContentScale.Crop,
                                modifier = Modifier.fillMaxSize().background(BearColors.Background),
                                alpha = if (photo.flag == PhotoFlag.REJECT) 0.45f else 1f
                            )
                            // Lencana Edit / Flag / Rating ringkas
                            Row(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(4.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(BearColors.Background.copy(alpha = 0.78f))
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (photo.isEdited) {
                                    Icon(Icons.Outlined.Tune, "Diedit", tint = BearColors.PrimaryCyan, modifier = Modifier.size(10.dp))
                                }
                                if (photo.flag == PhotoFlag.PICK) {
                                    Icon(Icons.Outlined.Flag, "Pick", tint = Color(0xFF4ADE80), modifier = Modifier.size(10.dp))
                                } else if (photo.flag == PhotoFlag.REJECT) {
                                    Icon(Icons.Outlined.Close, "Ditolak", tint = BearColors.Danger, modifier = Modifier.size(10.dp))
                                }
                                if (photo.rating > 0) {
                                    Text("${photo.rating}★", color = Color(0xFFFACC15), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            if (photo.isBlurry == true || photo.isSubjectCropped == true) {
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(4.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(Color(0xCC451A03))
                                        .padding(horizontal = 4.dp, vertical = 2.dp),
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Outlined.WarningAmber, null, tint = Color(0xFFFBBF24), modifier = Modifier.size(10.dp))
                                    Text(
                                        text = if (photo.isBlurry == true) "Buram" else "Potong",
                                        color = Color(0xFFFDE68A),
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            if (state.selectionMode) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(if (photo.selectedInWorkspace) BearColors.PrimaryCyan else BearColors.Background.copy(alpha = 0.72f))
                                        .border(1.dp, BearColors.PrimaryCyan, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (photo.selectedInWorkspace) {
                                        Icon(Icons.Outlined.Check, null, tint = BearColors.Background, modifier = Modifier.size(12.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            state.exportProgress?.let { prog ->
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(BearColors.SurfaceElevated.copy(alpha = 0.96f))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (state.isExportPaused) "Dijeda ${prog.currentIndex}/${prog.total} · ${prog.fileName}" else "Mengekspor ${prog.currentIndex}/${prog.total} · ${prog.fileName}",
                            color = BearColors.TextPrimary,
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f),
                            maxLines = 1
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick = { viewModel.togglePauseExport() }) {
                                Text(if (state.isExportPaused) "Lanjut" else "Jeda", color = BearColors.PrimaryCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            TextButton(onClick = { viewModel.cancelExport() }) {
                                Text("Batal", color = BearColors.Danger, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    LinearProgressIndicator(
                        progress = { prog.percent / 100f },
                        modifier = Modifier.fillMaxWidth(),
                        color = BearColors.PrimaryCyan
                    )
                }
            }
        }

        // Bilah Aksi Bawah (Mode Pilih Banyak vs Impor Foto/Folder)
        if (state.selectionMode) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(BearColors.SurfaceElevated)
                    .border(1.dp, BearColors.Border)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = false,
                        onClick = { viewModel.bulkSetFlag(PhotoFlag.PICK) },
                        leadingIcon = { Icon(Icons.Outlined.Flag, null, tint = Color(0xFF4ADE80), modifier = Modifier.size(14.dp)) },
                        label = { Text("Pick", fontSize = 11.sp) }
                    )
                    FilterChip(
                        selected = false,
                        onClick = { viewModel.bulkSetFlag(PhotoFlag.REJECT) },
                        leadingIcon = { Icon(Icons.Outlined.Close, null, tint = BearColors.Danger, modifier = Modifier.size(14.dp)) },
                        label = { Text("Tolak", fontSize = 11.sp) }
                    )
                    FilterChip(
                        selected = false,
                        onClick = { viewModel.bulkSetRating(5) },
                        leadingIcon = { Icon(Icons.Outlined.Star, null, tint = Color(0xFFFACC15), modifier = Modifier.size(14.dp)) },
                        label = { Text("5★", fontSize = 11.sp) }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = { viewModel.pasteSettingsToSelectedInWorkspace() },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.ContentPaste, null, tint = BearColors.TextPrimary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Tempel", color = BearColors.TextPrimary, fontSize = 11.sp)
                    }
                    Button(
                        onClick = { viewModel.openBatchExportSheet() },
                        colors = ButtonDefaults.buttonColors(containerColor = BearColors.PrimaryCyan),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1.4f)
                    ) {
                        Icon(Icons.Outlined.Download, null, tint = BearColors.Background, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Ekspor (${state.selectedCount})", color = BearColors.Background, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = { viewModel.removeSelectedFromWorkspace() }) {
                        Icon(Icons.Outlined.RemoveCircleOutline, "Keluarkan dari Daftar", tint = BearColors.Danger)
                    }
                }
            }
        } else if (state.photos.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(BearColors.Surface)
                    .border(1.dp, BearColors.Border)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onImportFolder) {
                    Icon(Icons.Outlined.CreateNewFolder, null, tint = BearColors.PrimaryCyan, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Impor Folder", color = BearColors.PrimaryCyan, fontSize = 12.sp)
                }
                Button(
                    onClick = onImportPhotos,
                    colors = ButtonDefaults.buttonColors(containerColor = BearColors.PrimaryCyan),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("+ Impor Foto", color = BearColors.Background, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }
    }

    if (confirmPurgeRejected) {
        AlertDialog(
            onDismissRequest = { confirmPurgeRejected = false },
            containerColor = BearColors.SurfaceElevated,
            title = { Text("Keluarkan Foto Ditolak?", color = BearColors.TextPrimary, fontWeight = FontWeight.SemiBold) },
            text = { Text("${state.rejectedCount} foto berstatus Tolak akan dikeluarkan dari daftar sesi ini. File asli di galeri HP tetap aman.", color = BearColors.TextSecondary, fontSize = 13.sp) },
            confirmButton = {
                TextButton(onClick = { confirmPurgeRejected = false; viewModel.purgeRejectedPhotos() }) {
                    Text("Keluarkan (${state.rejectedCount})", color = Color(0xFFFBBF24), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmPurgeRejected = false }) {
                    Text("Batal", color = BearColors.TextSecondary)
                }
            }
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            containerColor = BearColors.SurfaceElevated,
            title = { Text("Bersihkan Ruang Kerja?", color = BearColors.TextPrimary, fontWeight = FontWeight.SemiBold) },
            text = { Text("Daftar ${state.photos.size} foto dan draft edit sementara akan dihapus. File asli di galeri HP tetap aman.", color = BearColors.TextSecondary, fontSize = 13.sp) },
            confirmButton = {
                TextButton(onClick = { confirmClear = false; viewModel.clearWorkspace() }) {
                    Text("Bersihkan", color = BearColors.Danger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) {
                    Text("Batal", color = BearColors.TextSecondary)
                }
            }
        )
    }

    // Overlay Mode Seleksi Cepat (Culling Mode) Layar Penuh
    if (state.cullingMode && visibleItems.isNotEmpty()) {
        val safeIdx = state.cullingIndex.coerceIn(0, visibleItems.lastIndex)
        val (origIdx, activeItem) = visibleItems[safeIdx]
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(BearColors.Background)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(activeItem.displayName, color = BearColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text("${safeIdx + 1} / ${visibleItems.size} · Skor Tajam: ${activeItem.sharpnessScore ?: "–"}", color = BearColors.TextSecondary, fontSize = 11.sp)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { viewModel.openEditor(origIdx) }) {
                            Text("Edit", color = BearColors.PrimaryCyan, fontWeight = FontWeight.Bold)
                        }
                        IconButton(onClick = { viewModel.closeCullingMode() }) {
                            Icon(Icons.Outlined.Close, "Tutup Sortir", tint = BearColors.TextPrimary)
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp)
                        .pointerInput(origIdx, visibleItems.size) {
                            detectDragGestures(
                                onDragEnd = {
                                    val dx = swipeDragX
                                    val dy = swipeDragY
                                    swipeDragX = 0f
                                    swipeDragY = 0f
                                    if (abs(dx) > 100f && abs(dx) > abs(dy)) {
                                        if (dx < 0f) viewModel.stepCulling(1)
                                        else viewModel.stepCulling(-1)
                                    } else if (abs(dy) > 100f && abs(dy) > abs(dx)) {
                                        if (dy < 0f) viewModel.setPhotoFlag(origIdx, PhotoFlag.PICK)
                                        else viewModel.setPhotoFlag(origIdx, PhotoFlag.REJECT)
                                    }
                                },
                                onDragCancel = {
                                    swipeDragX = 0f
                                    swipeDragY = 0f
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    swipeDragX += dragAmount.x
                                    swipeDragY += dragAmount.y
                                }
                            )
                        }
                ) {
                    AsyncImage(
                        model = activeItem.uri,
                        contentDescription = activeItem.displayName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .offset { IntOffset((swipeDragX * 0.25f).roundToInt(), (swipeDragY * 0.25f).roundToInt()) }
                    )
                    if (abs(swipeDragX) > 36f || abs(swipeDragY) > 36f) {
                        val isHoriz = abs(swipeDragX) >= abs(swipeDragY)
                        val hintText = when {
                            isHoriz && swipeDragX < 0f -> "Berikutnya →"
                            isHoriz -> "← Sebelumnya"
                            swipeDragY < 0f -> "↑ Pick"
                            else -> "↓ Tolak"
                        }
                        val pillBg = when {
                            !isHoriz && swipeDragY < 0f -> Color(0xDD064E3B)
                            !isHoriz && swipeDragY > 0f -> Color(0xDD7F1D1D)
                            else -> BearColors.CyanGlow
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 14.dp)
                                .clip(RoundedCornerShape(100.dp))
                                .background(pillBg)
                                .padding(horizontal = 14.dp, vertical = 5.dp)
                        ) {
                            Text(hintText, color = BearColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (activeItem.isBlurry == true || activeItem.isSubjectCropped == true) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(8.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xDD451A03))
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Outlined.WarningAmber, null, tint = Color(0xFFFBBF24), modifier = Modifier.size(14.dp))
                            Text(
                                buildString {
                                    if (activeItem.isBlurry == true) append("Terdeteksi Buram")
                                    if (activeItem.isBlurry == true && activeItem.isSubjectCropped == true) append(" · ")
                                    if (activeItem.isSubjectCropped == true) append("Objek Terpotong (${activeItem.croppedEdges.joinToString("/")})")
                                },
                                color = Color(0xFFFDE68A),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    IconButton(
                        onClick = { viewModel.stepCulling(-1) },
                        modifier = Modifier.align(Alignment.CenterStart).background(BearColors.Background.copy(alpha = 0.65f), CircleShape)
                    ) {
                        Icon(Icons.Outlined.ChevronLeft, "Sebelumnya", tint = BearColors.TextPrimary)
                    }
                    IconButton(
                        onClick = { viewModel.stepCulling(1) },
                        modifier = Modifier.align(Alignment.CenterEnd).background(BearColors.Background.copy(alpha = 0.65f), CircleShape)
                    ) {
                        Icon(Icons.Outlined.ChevronRight, "Berikutnya", tint = BearColors.TextPrimary)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = activeItem.flag == PhotoFlag.PICK,
                        onClick = { viewModel.setPhotoFlag(origIdx, PhotoFlag.PICK) },
                        leadingIcon = { Icon(Icons.Outlined.Flag, null, tint = Color(0xFF4ADE80), modifier = Modifier.size(15.dp)) },
                        label = { Text("Pick", fontSize = 12.sp) }
                    )
                    FilterChip(
                        selected = activeItem.flag == PhotoFlag.REJECT,
                        onClick = { viewModel.setPhotoFlag(origIdx, PhotoFlag.REJECT) },
                        leadingIcon = { Icon(Icons.Outlined.Close, null, tint = BearColors.Danger, modifier = Modifier.size(15.dp)) },
                        label = { Text("Tolak", fontSize = 12.sp) }
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        for (star in 1..5) {
                            Text(
                                text = "★",
                                color = if (activeItem.rating >= star) Color(0xFFFACC15) else BearColors.TextSecondary.copy(alpha = 0.4f),
                                fontSize = 20.sp,
                                modifier = Modifier
                                    .clickable { viewModel.setPhotoRating(origIdx, star) }
                                    .padding(horizontal = 3.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (state.settingsOpen) {
        SettingsDialog(
            colorSpace = state.exportSettings.colorSpace,
            hapticSnap = state.hapticSnap,
            keepScreenOn = state.keepScreenOn,
            inpaintBackend = state.inpaintBackend,
            segmentBackend = state.segmentBackend,
            activeLutName = state.activeLutName,
            aiConfig = state.aiConfig,
            aiDiagnostics = state.aiDiagnostics,
            onAiConfigChange = viewModel::updateAiConfig,
            onResetAiCooldowns = viewModel::resetAiCooldowns,
            onColorSpaceChange = { cs -> viewModel.updateExportSettings(state.exportSettings.copy(colorSpace = cs)) },
            onHapticSnapChange = viewModel::setHapticSnap,
            onKeepScreenOnChange = viewModel::setKeepScreenOn,
            onBackupDraft = viewModel::backupToDocuments,
            onRestoreDraft = viewModel::restoreFromDocuments,
            onClearCache = viewModel::clearCache,
            onDismiss = { viewModel.setSettingsOpen(false) }
        )
    }

    if (confirmExitApp) {
        AlertDialog(
            onDismissRequest = { confirmExitApp = false },
            containerColor = BearColors.SurfaceElevated,
            title = {
                Text(
                    "Keluar dari BearRoom Pro?",
                    color = BearColors.TextPrimary,
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Text(
                    "Semua foto yang sudah diimpor dan riwayat edit Anda tetap tersimpan.",
                    color = BearColors.TextSecondary,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmExitApp = false
                        (context as? Activity)?.finish()
                    }
                ) {
                    Text("Keluar", color = BearColors.Danger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmExitApp = false }) {
                    Text("Batal", color = BearColors.TextSecondary)
                }
            }
        )
    }
}

