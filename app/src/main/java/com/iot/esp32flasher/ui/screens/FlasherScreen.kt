package com.iot.esp32flasher.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.iot.esp32flasher.R
import com.iot.esp32flasher.firmware.FirmwareItem
import com.iot.esp32flasher.ui.FlasherUiState
import com.iot.esp32flasher.ui.theme.ConsoleAccent
import com.iot.esp32flasher.ui.theme.ConsoleBgDark
import com.iot.esp32flasher.ui.theme.ConsoleBgLight
import com.iot.esp32flasher.ui.theme.ConsoleError
import com.iot.esp32flasher.ui.theme.ConsoleSuccess
import com.iot.esp32flasher.ui.theme.ConsoleText
import com.iot.esp32flasher.ui.theme.StatusAmberDot
import com.iot.esp32flasher.ui.theme.StatusGreenDot
import com.iot.esp32flasher.ui.theme.StatusRedDot
import com.iot.esp32flasher.usb.UsbConnectionState
import com.iot.esp32flasher.usb.UsbDeviceSummary

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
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
    var showAdvancedSheet by remember { mutableStateOf(false) }
    var showLogSheet by remember { mutableStateOf(false) }

    val selectedFirmwares = remember(firmwares, flasherState.selectedFirmwareIds) {
        firmwares.filter { it.id in flasherState.selectedFirmwareIds }.sortedBy { it.flashOffset }
    }

    if (showEraseDialog) {
        AlertDialog(
            onDismissRequest = { showEraseDialog = false },
            icon = {
                Icon(
                    Icons.Rounded.DeleteForever,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text("Hapus seluruh memori ESP32?") },
            text = {
                Text(
                    "Semua data firmware, pengaturan Wi-Fi, dan memori internal di ESP32 akan dihapus bersih. Proses ini memerlukan sekitar 5–20 detik."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showEraseDialog = false
                        onEraseAllClick()
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Ya, Hapus")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEraseDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }

    if (showAdvancedSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAdvancedSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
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
                        text = "Opsi lanjutan",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    TextButton(onClick = { showAdvancedSheet = false }) {
                        Text("Selesai")
                    }
                }

                // Hardware probe row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Informasi perangkat ESP32",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        val chipDetail = flasherState.chipInfo?.let { info ->
                            "${info.chipName} · ${info.flashSizeMb} MB (${info.flashManufacturer})\nMAC: ${info.macAddress}"
                        } ?: "Ketuk cek untuk membaca detail chip & kapasitas memori"
                        Text(
                            text = chipDetail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    FilledTonalButton(
                        onClick = {
                            showAdvancedSheet = false
                            onDetectChip()
                        },
                        enabled = isConnected && !flasherState.isBusy,
                        shape = CircleShape
                    ) {
                        Text("Cek Chip")
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Baudrate selector
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Kecepatan unggah (baudrate)",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            115200 to "115200 (Aman)",
                            460800 to "460800 (Cepat)",
                            921600 to "921600 (Maks)"
                        ).forEach { (baud, label) ->
                            FilterChip(
                                selected = flasherState.baudRate == baud,
                                onClick = { onSetBaudRate(baud) },
                                enabled = !flasherState.isBusy,
                                label = { Text(label) }
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                FlatSwitchRow(
                    title = "Hapus memori sebelum pasang",
                    subtitle = "Bersihkan seluruh isi flash terlebih dahulu",
                    checked = flasherState.eraseBeforeFlash,
                    enabled = !flasherState.isBusy,
                    onCheckedChange = onSetEraseBeforeFlash
                )
                FlatSwitchRow(
                    title = "Verifikasi keutuhan file (MD5)",
                    subtitle = "Pastikan firmware terpasang tanpa kerusakan data",
                    checked = flasherState.verifyMd5,
                    enabled = !flasherState.isBusy,
                    onCheckedChange = onSetVerifyMd5
                )
                FlatSwitchRow(
                    title = "Restart otomatis setelah pasang",
                    subtitle = "Langsung jalankan perangkat usai pemasangan",
                    checked = flasherState.rebootAfterFlash,
                    enabled = !flasherState.isBusy,
                    onCheckedChange = onSetRebootAfterFlash
                )

                if (firmwares.size > 1) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(
                        text = "Pasang beberapa file sekaligus",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    firmwares.forEach { fw ->
                        val checked = fw.id in flasherState.selectedFirmwareIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !flasherState.isBusy) { onToggleFirmware(fw.id) }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { onToggleFirmware(fw.id) },
                                enabled = !flasherState.isBusy
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(fw.name, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "${friendlyFirmwareType(fw.flashOffset)} (${fw.offsetHex}) · ${fw.sizeReadable}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showLogSheet) {
        val consoleBg = if (isSystemInDarkTheme()) ConsoleBgDark else ConsoleBgLight
        ModalBottomSheet(
            onDismissRequest = { showLogSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Log proses",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row {
                        TextButton(onClick = onClearLogs) {
                            Text("Bersihkan")
                        }
                        TextButton(onClick = { showLogSheet = false }) {
                            Text("Tutup")
                        }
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
                        .height(300.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(consoleBg)
                        .padding(14.dp)
                ) {
                    if (flasherState.logs.isEmpty()) {
                        Text(
                            text = "Belum ada aktivitas.",
                            color = ConsoleText.copy(alpha = 0.55f),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp
                        )
                    } else {
                        LazyColumn(
                            state = logListState,
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            items(flasherState.logs) { line ->
                                val lineColor = when {
                                    line.contains("ERROR:", ignoreCase = true) -> ConsoleError
                                    line.contains("selesai", ignoreCase = true) ||
                                        line.contains("cocok", ignoreCase = true) ||
                                        line.contains("aktif!", ignoreCase = true) -> ConsoleSuccess
                                    line.contains("=====") -> ConsoleAccent
                                    else -> ConsoleText
                                }
                                Text(
                                    text = line,
                                    color = lineColor,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // ==================== OPEN FLAT MATERIAL 3 LAYOUT ====================
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        // Clean borderless app header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(id = R.drawable.ic_launcher_foreground),
                    contentDescription = "BioDrop Flasher",
                    modifier = Modifier.size(34.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "BioDrop Flasher",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
            if (!isConnected) {
                IconButton(onClick = onRefreshUsb, enabled = !flasherState.isBusy) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Scan ulang USB",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Open USB Connection Hero Section (NO card wrapper)
        val statusDotColor = when (usbState) {
            is UsbConnectionState.Connected -> StatusGreenDot
            is UsbConnectionState.Error -> StatusRedDot
            else -> StatusAmberDot
        }
        val statusIconBg = when (usbState) {
            is UsbConnectionState.Connected -> MaterialTheme.colorScheme.secondaryContainer
            is UsbConnectionState.Error -> MaterialTheme.colorScheme.errorContainer
            else -> MaterialTheme.colorScheme.surfaceContainerHigh
        }
        val statusIconTint = when (usbState) {
            is UsbConnectionState.Connected -> MaterialTheme.colorScheme.onSecondaryContainer
            is UsbConnectionState.Error -> MaterialTheme.colorScheme.onErrorContainer
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        }
        val statusTitle = when (usbState) {
            is UsbConnectionState.Connected -> "ESP32 Terhubung"
            is UsbConnectionState.PermissionPending -> "Menunggu izin USB..."
            is UsbConnectionState.Error -> "Koneksi USB bermasalah"
            UsbConnectionState.Disconnected -> "Belum tersambung"
        }
        val statusSubtitle = when (usbState) {
            is UsbConnectionState.Connected -> {
                flasherState.chipInfo?.let { info ->
                    "ESP32-WROOM-32E · Memori ${info.flashSizeMb} MB"
                } ?: "${usbState.device.displayName} (${usbState.device.driverName})"
            }
            is UsbConnectionState.PermissionPending -> "Tekan OK pada dialog izin USB Android"
            is UsbConnectionState.Error -> usbState.message
            UsbConnectionState.Disconnected -> {
                if (availableDevices.isEmpty()) {
                    "Colokkan kabel USB OTG ke board ESP32"
                } else {
                    "Terdeteksi ${availableDevices.first().driverName} · Ketuk Hubungkan"
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(CircleShape)
                    .background(statusIconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Usb,
                    contentDescription = null,
                    tint = statusIconTint,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(statusDotColor)
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = statusTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = statusSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(10.dp))
            if (isConnected) {
                FilledTonalButton(
                    onClick = onDisconnectUsb,
                    enabled = !flasherState.isBusy,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text("Putus")
                }
            } else {
                Button(
                    onClick = { onConnectUsb(availableDevices.firstOrNull()?.deviceId) },
                    enabled = !flasherState.isBusy,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text("Hubungkan")
                }
            }
        }

        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 20.dp),
            color = MaterialTheme.colorScheme.outlineVariant
        )

        // Flat M3 ListItem: Active Firmware
        val fwHeadline = when {
            selectedFirmwares.isEmpty() -> "Belum ada firmware dipilih"
            selectedFirmwares.size == 1 -> selectedFirmwares.first().name
            else -> "${selectedFirmwares.size} file firmware terpilih"
        }
        val fwSubtitle = when {
            selectedFirmwares.isEmpty() -> "Unduh file .bin dari link URL di menu Firmware"
            selectedFirmwares.size == 1 -> {
                val fw = selectedFirmwares.first()
                "${fw.sizeReadable} · ${friendlyFirmwareType(fw.flashOffset)}"
            }
            else -> selectedFirmwares.joinToString(", ") { it.name }
        }

        ListItem(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = !flasherState.isBusy, onClick = onGoToFirmwareTab)
                .padding(horizontal = 4.dp, vertical = 4.dp),
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            overlineContent = {
                Text(
                    text = "FIRMWARE AKTIF",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            headlineContent = {
                Text(
                    text = fwHeadline,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            supportingContent = {
                Text(
                    text = fwSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            trailingContent = {
                FilledTonalButton(
                    onClick = onGoToFirmwareTab,
                    enabled = !flasherState.isBusy,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Text(if (selectedFirmwares.isEmpty()) "Unduh" else "Ganti")
                }
            }
        )

        // Inline Progress Area (smoothly revealed when flashing/erasing)
        val prog = flasherState.progress
        AnimatedVisibility(visible = prog != null && (flasherState.isBusy || prog.fraction >= 1f)) {
            prog?.let { p ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = p.stage,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "${(p.fraction * 100).toInt()}%",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    LinearProgressIndicator(
                        progress = { p.fraction.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp),
                        strokeCap = StrokeCap.Round
                    )
                    Text(
                        text = p.detail.ifBlank {
                            if (flasherState.isBusy) "Jangan cabut kabel USB sampai proses selesai."
                            else "Perangkat siap digunakan."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Clean inline feedback messages
        flasherState.lastError?.let { err ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.errorContainer)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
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
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }

        flasherState.lastSuccess?.let { ok ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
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
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }

        // Open Primary & Secondary Pill Actions
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (flasherState.isBusy) {
                OutlinedButton(
                    onClick = onCancelOperation,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = CircleShape,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Batalkan Proses", style = MaterialTheme.typography.labelLarge)
                }
            } else {
                Button(
                    onClick = onFlashClick,
                    enabled = isConnected && selectedFirmwares.isNotEmpty(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = CircleShape
                ) {
                    Icon(Icons.Rounded.Bolt, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Pasang Firmware", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilledTonalButton(
                        onClick = onResetEsp,
                        enabled = isConnected,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp),
                        shape = CircleShape,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                    ) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Restart ESP")
                    }

                    FilledTonalButton(
                        onClick = { showEraseDialog = true },
                        enabled = isConnected,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp),
                        shape = CircleShape,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        )
                    ) {
                        Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Hapus Memori")
                    }
                }
            }
        }

        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 20.dp),
            color = MaterialTheme.colorScheme.outlineVariant
        )

        // Flat M3 ListItem: Opsi Lanjutan (opens ModalBottomSheet)
        val advancedSummary = buildString {
            append("${flasherState.baudRate} bps")
            if (flasherState.eraseBeforeFlash) append(" · Hapus dulu")
            if (flasherState.verifyMd5) append(" · Verifikasi aktif")
        }
        ListItem(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { showAdvancedSheet = true }
                .padding(horizontal = 4.dp),
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            headlineContent = {
                Text("Opsi lanjutan", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            },
            supportingContent = {
                Text(
                    text = advancedSummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            trailingContent = {
                Icon(
                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        )

        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 20.dp),
            color = MaterialTheme.colorScheme.outlineVariant
        )

        // Flat M3 ListItem: Log Proses (opens ModalBottomSheet)
        val lastLogPreview = flasherState.logs.lastOrNull() ?: "Belum ada catatan aktivitas"
        ListItem(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { showLogSheet = true }
                .padding(horizontal = 4.dp),
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            headlineContent = {
                Text("Log proses", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            },
            supportingContent = {
                Text(
                    text = lastLogPreview,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            trailingContent = {
                Icon(
                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        )

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun FlatSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled
        )
    }
}

internal fun friendlyFirmwareType(offset: Long): String = when (offset) {
    0x0L -> "Instalasi Lengkap"
    0x1000L -> "Bootloader"
    0x8000L -> "Partisi"
    0x10000L -> "Aplikasi Saja"
    else -> "Offset 0x%X".format(offset)
}
