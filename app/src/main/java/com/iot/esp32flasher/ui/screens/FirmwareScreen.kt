package com.iot.esp32flasher.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SystemUpdateAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iot.esp32flasher.firmware.FirmwareItem
import com.iot.esp32flasher.firmware.OffsetPresets
import com.iot.esp32flasher.ui.FirmwareUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FirmwareScreen(
    firmwareState: FirmwareUiState,
    onDownload: (url: String, name: String, offset: Long) -> Unit,
    onCancelDownload: () -> Unit,
    onUpdateOffset: (id: String, newOffset: Long) -> Unit,
    onDeleteFirmware: (id: String) -> Unit,
    onUseForFlash: (id: String) -> Unit
) {
    var urlInput by remember { mutableStateOf("") }
    var nameInput by remember { mutableStateOf("") }
    var offsetInput by remember { mutableStateOf("0x0") }
    var offsetError by remember { mutableStateOf<String?>(null) }

    var editingOffsetItem by remember { mutableStateOf<FirmwareItem?>(null) }
    var deleteConfirmItem by remember { mutableStateOf<FirmwareItem?>(null) }

    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()) }

    editingOffsetItem?.let { item ->
        var modalOffset by remember(item.id) { mutableStateOf(item.offsetHex) }
        var modalError by remember(item.id) { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { editingOffsetItem = null },
            title = { Text("Ubah Alamat Offset Flash") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(item.name, style = MaterialTheme.typography.bodySmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OffsetPresets.all.forEach { preset ->
                            FilterChip(
                                selected = modalOffset.equals(preset.hex, ignoreCase = true),
                                onClick = {
                                    modalOffset = preset.hex
                                    modalError = null
                                },
                                label = { Text("${preset.hex} (${preset.label})") }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = modalOffset,
                        onValueChange = {
                            modalOffset = it
                            modalError = null
                        },
                        label = { Text("Offset (hex, misal 0x0 atau 0x10000)") },
                        singleLine = true,
                        isError = modalError != null,
                        supportingText = modalError?.let { err -> { Text(err) } }
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val parsed = OffsetPresets.parseOffset(modalOffset)
                    if (parsed == null) {
                        modalError = "Format offset tidak valid"
                    } else {
                        onUpdateOffset(item.id, parsed)
                        editingOffsetItem = null
                    }
                }) {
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

    deleteConfirmItem?.let { item ->
        AlertDialog(
            onDismissRequest = { deleteConfirmItem = null },
            title = { Text("Hapus Firmware?") },
            text = { Text("File '${item.name}' akan dihapus dari penyimpanan aplikasi.") },
            confirmButton = {
                Button(onClick = {
                    onDeleteFirmware(item.id)
                    deleteConfirmItem = null
                }) {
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Download form card
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Download Firmware (.bin) dari URL",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "File akan diunduh langsung ke penyimpanan privat aplikasi (tidak butuh izin storage eksternal).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = { Text("URL File Firmware (.bin)") },
                    placeholder = { Text("https://example.com/firmware.bin") },
                    singleLine = true,
                    enabled = !firmwareState.isDownloading,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text("Nama Firmware (opsional)") },
                    placeholder = { Text("Otomatis dari nama file URL") },
                    singleLine = true,
                    enabled = !firmwareState.isDownloading,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Preset Offset Flash ESP32",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OffsetPresets.all.forEach { preset ->
                        FilterChip(
                            selected = offsetInput.equals(preset.hex, ignoreCase = true),
                            onClick = {
                                offsetInput = preset.hex
                                offsetError = null
                            },
                            enabled = !firmwareState.isDownloading,
                            label = { Text("${preset.hex} • ${preset.label}") }
                        )
                    }
                }

                OutlinedTextField(
                    value = offsetInput,
                    onValueChange = {
                        offsetInput = it
                        offsetError = null
                    },
                    label = { Text("Alamat Offset Flash (Hex / Desimal)") },
                    singleLine = true,
                    enabled = !firmwareState.isDownloading,
                    isError = offsetError != null,
                    supportingText = offsetError?.let { err -> { Text(err) } },
                    modifier = Modifier.fillMaxWidth()
                )

                if (firmwareState.isDownloading) {
                    val prog = firmwareState.downloadProgress
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (prog != null && prog.fraction >= 0f) {
                            LinearProgressIndicator(
                                progress = { prog.fraction },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = "Mengunduh: ${prog.bytesRead / 1024} KB / ${prog.totalBytes / 1024} KB (${(prog.fraction * 100).toInt()}%)",
                                style = MaterialTheme.typography.bodySmall
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Text(
                                text = "Mengunduh: ${(prog?.bytesRead ?: 0L) / 1024} KB...",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        OutlinedButton(
                            onClick = onCancelDownload,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Batalkan Download")
                        }
                    }
                } else {
                    Button(
                        onClick = {
                            val parsedOffset = OffsetPresets.parseOffset(offsetInput)
                            if (parsedOffset == null) {
                                offsetError = "Offset tidak valid (contoh: 0x0 atau 0x10000)"
                                return@Button
                            }
                            onDownload(urlInput, nameInput, parsedOffset)
                        },
                        enabled = urlInput.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Download & Simpan ke Aplikasi")
                    }
                }

                firmwareState.downloadError?.let { err ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = err,
                            modifier = Modifier.padding(10.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }

                firmwareState.downloadSuccess?.let { ok ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = ok,
                            modifier = Modifier.padding(10.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }
        }

        // Saved firmwares list
        Text(
            text = "Firmware Tersimpan (${firmwareState.items.size})",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )

        if (firmwareState.items.isEmpty()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Belum ada file firmware di penyimpanan aplikasi. Masukkan URL .bin di atas untuk mulai mengunduh.",
                    modifier = Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            firmwareState.items.forEach { item ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Offset: ${item.offsetHex} • ${item.sizeReadable} • ${dateFmt.format(Date(item.downloadedAtMillis))}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(onClick = { editingOffsetItem = item }) {
                                Icon(Icons.Default.Edit, contentDescription = "Ubah Offset")
                            }
                            IconButton(onClick = { deleteConfirmItem = item }) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = "Hapus",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }

                        Text(
                            text = item.sourceUrl,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "MD5: ${item.md5}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { onUseForFlash(item.id) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.SystemUpdateAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Pilih & Flash")
                            }
                            OutlinedButton(
                                onClick = { onDownload(item.sourceUrl, item.name, item.flashOffset) },
                                enabled = !firmwareState.isDownloading
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Unduh Ulang")
                            }
                        }
                    }
                }
            }
        }
    }
}
