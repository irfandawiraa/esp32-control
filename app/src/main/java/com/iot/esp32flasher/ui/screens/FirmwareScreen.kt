package com.iot.esp32flasher.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iot.esp32flasher.firmware.FirmwareItem
import com.iot.esp32flasher.firmware.OffsetPresets
import com.iot.esp32flasher.ui.FirmwareUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FirmwareScreen(
    firmwareState: FirmwareUiState,
    selectedFirmwareIds: Set<String>,
    onDownload: (url: String, name: String, offset: Long) -> Unit,
    onCancelDownload: () -> Unit,
    onUpdateOffset: (id: String, newOffset: Long) -> Unit,
    onDeleteFirmware: (id: String) -> Unit,
    onSelectFirmware: (id: String) -> Unit,
    onUseForFlash: (id: String) -> Unit,
    onDismissBanner: () -> Unit
) {
    var showDownloadSheet by remember { mutableStateOf(false) }
    var editingOffsetItem by remember { mutableStateOf<FirmwareItem?>(null) }
    var detailItem by remember { mutableStateOf<FirmwareItem?>(null) }
    var deleteConfirmItem by remember { mutableStateOf<FirmwareItem?>(null) }

    val dateFmt = remember { SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()) }

    // Download Bottom Sheet
    if (showDownloadSheet) {
        var urlInput by remember { mutableStateOf("") }
        var nameInput by remember { mutableStateOf("") }
        var offsetInput by remember { mutableStateOf("0x0") }
        var showManualOffset by remember { mutableStateOf(false) }
        var offsetError by remember { mutableStateOf<String?>(null) }

        ModalBottomSheet(
            onDismissRequest = { showDownloadSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Unduh firmware dari URL",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    TextButton(onClick = { showDownloadSheet = false }) {
                        Text("Batal")
                    }
                }

                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = { Text("Link file firmware (.bin)") },
                    placeholder = { Text("https://example.com/firmware.bin") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text("Nama firmware (opsional)") },
                    placeholder = { Text("Contoh: BioDrop Sensor v2.1") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Tipe file firmware",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = offsetInput.equals("0x0", ignoreCase = true),
                            onClick = {
                                offsetInput = "0x0"
                                offsetError = null
                            },
                            label = { Text("Lengkap (Standar)") }
                        )
                        FilterChip(
                            selected = offsetInput.equals("0x10000", ignoreCase = true),
                            onClick = {
                                offsetInput = "0x10000"
                                offsetError = null
                            },
                            label = { Text("Aplikasi Saja") }
                        )
                        FilterChip(
                            selected = showManualOffset,
                            onClick = { showManualOffset = !showManualOffset },
                            label = { Text("Atur manual") }
                        )
                    }
                }

                AnimatedVisibility(visible = showManualOffset) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OffsetPresets.all.forEach { preset ->
                                FilterChip(
                                    selected = offsetInput.equals(preset.hex, ignoreCase = true),
                                    onClick = {
                                        offsetInput = preset.hex
                                        offsetError = null
                                    },
                                    label = { Text("${preset.hex} · ${preset.label}") }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = offsetInput,
                            onValueChange = {
                                offsetInput = it
                                offsetError = null
                            },
                            label = { Text("Alamat offset flash (hex)") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            isError = offsetError != null,
                            supportingText = offsetError?.let { err -> { Text(err) } },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))

                Button(
                    onClick = {
                        val parsed = OffsetPresets.parseOffset(offsetInput)
                        if (parsed == null) {
                            showManualOffset = true
                            offsetError = "Format offset tidak valid (contoh: 0x0 atau 0x10000)"
                            return@Button
                        }
                        showDownloadSheet = false
                        onDownload(urlInput, nameInput, parsed)
                    },
                    enabled = urlInput.isNotBlank() && !firmwareState.isDownloading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = CircleShape
                ) {
                    Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Unduh & Simpan")
                }
            }
        }
    }

    // Edit Offset Dialog
    editingOffsetItem?.let { item ->
        var modalOffset by remember(item.id) { mutableStateOf(item.offsetHex) }
        var modalError by remember(item.id) { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { editingOffsetItem = null },
            title = { Text("Ubah tipe / offset flash") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(item.name, style = MaterialTheme.typography.bodySmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OffsetPresets.all.forEach { preset ->
                            FilterChip(
                                selected = modalOffset.equals(preset.hex, ignoreCase = true),
                                onClick = {
                                    modalOffset = preset.hex
                                    modalError = null
                                },
                                label = { Text("${preset.label} (${preset.hex})") }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = modalOffset,
                        onValueChange = {
                            modalOffset = it
                            modalError = null
                        },
                        label = { Text("Alamat offset (hex)") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        isError = modalError != null,
                        supportingText = modalError?.let { err -> { Text(err) } }
                    )
                }
            },
            confirmButton = {
                Button(
                    shape = CircleShape,
                    onClick = {
                        val parsed = OffsetPresets.parseOffset(modalOffset)
                        if (parsed == null) {
                            modalError = "Format offset tidak valid"
                        } else {
                            onUpdateOffset(item.id, parsed)
                            editingOffsetItem = null
                        }
                    }
                ) {
                    Text("Simpan")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingOffsetItem = null }) {
                    Text("Batal")
                }
            }
        )
    }

    // File Details Dialog (tucks technical URL & MD5 cleanly out of the main list)
    detailItem?.let { item ->
        AlertDialog(
            onDismissRequest = { detailItem = null },
            title = { Text(item.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Ukuran: ${item.sizeReadable}\nTipe: ${friendlyFirmwareType(item.flashOffset)} (${item.offsetHex})\nDiunduh: ${dateFmt.format(Date(item.downloadedAtMillis))}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "Sumber URL:\n${item.sourceUrl}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "MD5: ${item.md5}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { detailItem = null }) {
                    Text("Tutup")
                }
            }
        )
    }

    // Delete Confirm Dialog
    deleteConfirmItem?.let { item ->
        AlertDialog(
            onDismissRequest = { deleteConfirmItem = null },
            title = { Text("Hapus firmware?") },
            text = { Text("File '${item.name}' akan dihapus dari penyimpanan aplikasi.") },
            confirmButton = {
                Button(
                    shape = CircleShape,
                    onClick = {
                        onDeleteFirmware(item.id)
                        deleteConfirmItem = null
                    }
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirmItem = null }) {
                    Text("Batal")
                }
            }
        )
    }

    // ==================== OPEN FLAT MATERIAL 3 LIST LAYOUT ====================
    Column(modifier = Modifier.fillMaxSize()) {
        // Clean header with + Unduh pill button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Firmware",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Tersimpan aman di aplikasi",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Button(
                onClick = { showDownloadSheet = true },
                enabled = !firmwareState.isDownloading,
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Unduh")
            }
        }

        // Inline download progress strip (shown only while downloading)
        AnimatedVisibility(visible = firmwareState.isDownloading) {
            val prog = firmwareState.downloadProgress
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val label = if (prog != null && prog.fraction >= 0f) {
                        "Mengunduh... ${(prog.fraction * 100).toInt()}% (${prog.bytesRead / 1024} / ${prog.totalBytes / 1024} KB)"
                    } else {
                        "Mengunduh... ${(prog?.bytesRead ?: 0L) / 1024} KB"
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    TextButton(
                        onClick = onCancelDownload,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) {
                        Text("Batal")
                    }
                }
                if (prog != null && prog.fraction >= 0f) {
                    LinearProgressIndicator(
                        progress = { prog.fraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp),
                        strokeCap = StrokeCap.Round
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp),
                        strokeCap = StrokeCap.Round
                    )
                }
            }
        }

        // Feedback strip
        firmwareState.downloadError?.let { err ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onDismissBanner)
                    .background(MaterialTheme.colorScheme.errorContainer)
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        firmwareState.downloadSuccess?.let { ok ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onDismissBanner)
                    .background(MaterialTheme.colorScheme.secondaryContainer)
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = ok,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        if (firmwareState.items.isEmpty()) {
            // Clean empty state
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.CloudDownload,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Text(
                        text = "Belum ada firmware",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Unduh file .bin dari link URL untuk menyimpannya di aplikasi dan memasangnya ke ESP32.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(4.dp))
                    Button(
                        onClick = { showDownloadSheet = true },
                        shape = CircleShape
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Unduh Firmware Baru")
                    }
                }
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                itemsIndexed(firmwareState.items, key = { _, item -> item.id }) { index, item ->
                    val isSelected = item.id in selectedFirmwareIds
                    var menuExpanded by remember(item.id) { mutableStateOf(false) }

                    ListItem(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectFirmware(item.id) },
                        colors = ListItemDefaults.colors(
                            containerColor = if (isSelected) {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            } else {
                                Color.Transparent
                            }
                        ),
                        leadingContent = {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surfaceContainerHigh
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isSelected) Icons.Rounded.Check else Icons.Rounded.Description,
                                    contentDescription = null,
                                    tint = if (isSelected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        },
                        headlineContent = {
                            Text(
                                text = item.name,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        supportingContent = {
                            Text(
                                text = "${item.sizeReadable} · ${friendlyFirmwareType(item.flashOffset)} · ${dateFmt.format(Date(item.downloadedAtMillis))}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        trailingContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (isSelected) {
                                    TextButton(
                                        onClick = { onUseForFlash(item.id) },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Text("Pasang", fontWeight = FontWeight.SemiBold)
                                    }
                                }
                                Box {
                                    IconButton(onClick = { menuExpanded = true }) {
                                        Icon(
                                            Icons.Rounded.MoreVert,
                                            contentDescription = "Menu lainnya",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = menuExpanded,
                                        onDismissRequest = { menuExpanded = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Pilih & Pasang") },
                                            leadingIcon = { Icon(Icons.Rounded.Check, contentDescription = null) },
                                            onClick = {
                                                menuExpanded = false
                                                onUseForFlash(item.id)
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Unduh ulang dari URL") },
                                            leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null) },
                                            enabled = !firmwareState.isDownloading,
                                            onClick = {
                                                menuExpanded = false
                                                onDownload(item.sourceUrl, item.name, item.flashOffset)
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Ubah tipe / offset") },
                                            leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                                            onClick = {
                                                menuExpanded = false
                                                editingOffsetItem = item
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Info file & MD5") },
                                            leadingIcon = { Icon(Icons.Rounded.Info, contentDescription = null) },
                                            onClick = {
                                                menuExpanded = false
                                                detailItem = item
                                            }
                                        )
                                        HorizontalDivider()
                                        DropdownMenuItem(
                                            text = {
                                                Text("Hapus", color = MaterialTheme.colorScheme.error)
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    Icons.Rounded.DeleteOutline,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.error
                                                )
                                            },
                                            onClick = {
                                                menuExpanded = false
                                                deleteConfirmItem = item
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    )
                    if (index < firmwareState.items.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 72.dp, end = 20.dp),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                    }
                }

                item {
                    Text(
                        text = "Ketuk firmware untuk memilih sebagai file aktif, atau tekan + Unduh untuk menambahkan file .bin baru.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)
                    )
                }
            }
        }
    }
}
