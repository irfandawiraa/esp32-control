package com.iot.esp32flasher.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.SystemUpdateAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.iot.esp32flasher.firmware.FirmwareItem
import com.iot.esp32flasher.ui.FlasherUiState
import com.iot.esp32flasher.ui.components.UsbStatusBanner
import com.iot.esp32flasher.ui.theme.TerminalBg
import com.iot.esp32flasher.ui.theme.TerminalError
import com.iot.esp32flasher.ui.theme.TerminalSuccess
import com.iot.esp32flasher.ui.theme.TerminalText
import com.iot.esp32flasher.usb.UsbConnectionState
import com.iot.esp32flasher.usb.UsbDeviceSummary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FlasherScreen(
    usbState: UsbConnectionState,
    availableDevices: List<UsbDeviceSummary>,
    flasherState: FlasherUiState,
    firmwares: List<FirmwareItem>,
    onRefreshUsb: () -> Unit,
    onConnectUsb: (Int?) -> Unit,
    onDisconnectUsb: () -> Unit,
    onToggleFirmware: (String) -> Unit,
    onGoToFirmwareTab: () -> Unit,
    onSetBaudRate: (Int) -> Unit,
    onSetEraseBeforeFlash: (Boolean) -> Unit,
    onSetVerifyMd5: (Boolean) -> Unit,
    onSetRebootAfterFlash: (Boolean) -> Unit,
    onDetectChip: () -> Unit,
    onFlashClick: () -> Unit,
    onEraseAllClick: () -> Unit,
    onResetEsp: () -> Unit,
    onCancelOperation: () -> Unit,
    onClearLogs: () -> Unit
) {
    val isConnected = usbState is UsbConnectionState.Connected
    var showEraseDialog by remember { mutableStateOf(false) }

    if (showEraseDialog) {
        AlertDialog(
            onDismissRequest = { showEraseDialog = false },
            icon = { Icon(Icons.Default.DeleteForever, contentDescription = null) },
            title = { Text("Hapus Seluruh Flash ESP32?") },
            text = {
                Text(
                    "Operasi ERASE_FLASH akan menghapus bootloader, tabel partisi, NVS (Wi-Fi/konfigurasi), " +
                        "dan seluruh firmware di ESP32-WROOM-32E. Proses memerlukan 5–20 detik."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showEraseDialog = false
                        onEraseAllClick()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Ya, Erase Flash")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEraseDialog = false }) {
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
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        UsbStatusBanner(
            connectionState = usbState,
            availableDevices = availableDevices,
            isBusy = flasherState.isBusy,
            onRefresh = onRefreshUsb,
            onConnect = onConnectUsb,
            onDisconnect = onDisconnectUsb
        )

        // Chip info card
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Memory,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Target: ESP32-WROOM-32E",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = onDetectChip,
                            enabled = isConnected && !flasherState.isBusy
                        ) {
                            Text("Cek Chip")
                        }
                        OutlinedButton(
                            onClick = onResetEsp,
                            enabled = isConnected && !flasherState.isBusy
                        ) {
                            Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    }
                }

                flasherState.chipInfo?.let { info ->
                    HorizontalDivider()
                    Text(
                        text = "${info.chipName} • Flash ${info.flashSizeMb} MB (${info.flashManufacturer})",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "MAC: ${info.macAddress} • ${info.features}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Firmware selection card
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Pilih Firmware (Data Aplikasi)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    TextButton(onClick = onGoToFirmwareTab) {
                        Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Download")
                    }
                }

                if (firmwares.isEmpty()) {
                    Text(
                        text = "Belum ada firmware tersimpan. Buka tab Firmware untuk mengunduh file .bin dari URL.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    firmwares.forEach { fw ->
                        val checked = fw.id in flasherState.selectedFirmwareIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(enabled = !flasherState.isBusy) { onToggleFirmware(fw.id) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { onToggleFirmware(fw.id) },
                                enabled = !flasherState.isBusy
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = fw.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "Offset ${fw.offsetHex} • ${fw.sizeReadable} • MD5 ${fw.md5.take(10)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // Flash options card
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Pengaturan Flash",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Kecepatan Baudrate",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(115200, 460800, 921600).forEach { baud ->
                        FilterChip(
                            selected = flasherState.baudRate == baud,
                            onClick = { onSetBaudRate(baud) },
                            enabled = !flasherState.isBusy,
                            label = { Text("$baud") }
                        )
                    }
                }

                SettingSwitchRow(
                    title = "Erase Flash sebelum Install",
                    subtitle = "Hapus seluruh flash terlebih dahulu agar bersih total",
                    checked = flasherState.eraseBeforeFlash,
                    enabled = !flasherState.isBusy,
                    onCheckedChange = onSetEraseBeforeFlash
                )
                SettingSwitchRow(
                    title = "Verifikasi MD5 Checksum",
                    subtitle = "Pastikan hasil tulis di flash identik 100%",
                    checked = flasherState.verifyMd5,
                    enabled = !flasherState.isBusy,
                    onCheckedChange = onSetVerifyMd5
                )
                SettingSwitchRow(
                    title = "Hard Reset otomatis setelah selesai",
                    subtitle = "Langsung jalankan firmware baru",
                    checked = flasherState.rebootAfterFlash,
                    enabled = !flasherState.isBusy,
                    onCheckedChange = onSetRebootAfterFlash
                )
            }
        }

        // Progress & feedback banner
        flasherState.progress?.let { prog ->
            if (flasherState.isBusy || prog.fraction >= 1f) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = prog.stage,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${(prog.fraction * 100).toInt()}%",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        LinearProgressIndicator(
                            progress = { prog.fraction.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (prog.detail.isNotBlank()) {
                            Text(
                                text = prog.detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        flasherState.lastError?.let { err ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
            ) {
                Text(
                    text = err,
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }

        flasherState.lastSuccess?.let { ok ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
            ) {
                Text(
                    text = ok,
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }

        // Action buttons
        if (flasherState.isBusy) {
            OutlinedButton(
                onClick = onCancelOperation,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
            ) {
                Icon(Icons.Default.Close, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Batalkan Proses")
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onFlashClick,
                    enabled = isConnected && flasherState.selectedFirmwareIds.isNotEmpty(),
                    modifier = Modifier.weight(1.3f)
                ) {
                    Icon(Icons.Default.SystemUpdateAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Install Firmware")
                }

                Button(
                    onClick = { showEraseDialog = true },
                    enabled = isConnected,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Erase Flash")
                }
            }
        }

        // Live Operation Log
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Log Proses",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    TextButton(onClick = onClearLogs) {
                        Text("Bersihkan")
                    }
                }
                val logListState = rememberLazyListState()
                LaunchedEffect(flasherState.logs.size) {
                    if (flasherState.logs.isNotEmpty()) {
                        logListState.animateScrollToItem(flasherState.logs.lastIndex)
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(TerminalBg)
                        .padding(10.dp)
                ) {
                    LazyColumn(
                        state = logListState,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        items(flasherState.logs) { line ->
                            val lineColor = when {
                                line.contains("ERROR:", ignoreCase = true) -> TerminalError
                                line.contains("selesai", ignoreCase = true) ||
                                    line.contains("cocok", ignoreCase = true) ||
                                    line.contains("aktif!", ignoreCase = true) -> TerminalSuccess
                                else -> TerminalText
                            }
                            Text(
                                text = line,
                                color = lineColor,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.5.sp,
                                lineHeight = 15.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled
        )
    }
}
