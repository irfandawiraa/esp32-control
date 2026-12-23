package com.iot.esp32flasher.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.iot.esp32flasher.ui.LineEnding
import com.iot.esp32flasher.ui.SerialMonitorUiState
import com.iot.esp32flasher.ui.theme.ConsoleAccent
import com.iot.esp32flasher.ui.theme.ConsoleBgDark
import com.iot.esp32flasher.ui.theme.ConsoleBgLight
import com.iot.esp32flasher.ui.theme.ConsoleSuccess
import com.iot.esp32flasher.ui.theme.ConsoleText
import com.iot.esp32flasher.ui.theme.StatusAmberDot
import com.iot.esp32flasher.ui.theme.StatusGreenDot
import com.iot.esp32flasher.usb.UsbConnectionState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SerialMonitorScreen(
    usbState: UsbConnectionState,
    isFlasherBusy: Boolean,
    serialState: SerialMonitorUiState,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onSetBaudRate: (Int) -> Unit,
    onSetAutoScroll: (Boolean) -> Unit,
    onSetLineEnding: (LineEnding) -> Unit,
    onResetEsp: () -> Unit,
    onClear: () -> Unit,
    onSend: (String) -> Unit
) {
    val isConnected = usbState is UsbConnectionState.Connected
    var commandInput by remember { mutableStateOf("") }
    var showSettingsSheet by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val consoleBg = if (isSystemInDarkTheme()) ConsoleBgDark else ConsoleBgLight

    LaunchedEffect(serialState.lines.size, serialState.autoScroll) {
        if (serialState.autoScroll && serialState.lines.isNotEmpty()) {
            listState.scrollToItem(serialState.lines.lastIndex)
        }
    }

    if (showSettingsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSettingsSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Pengaturan monitor",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    TextButton(onClick = { showSettingsSheet = false }) {
                        Text("Selesai")
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Baudrate",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(115200, 9600, 74880, 460800, 921600).forEach { baud ->
                            FilterChip(
                                selected = serialState.baudRate == baud,
                                onClick = { onSetBaudRate(baud) },
                                label = { Text("$baud") }
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Akhiran baris saat kirim perintah",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LineEnding.entries.forEach { ending ->
                            FilterChip(
                                selected = serialState.lineEnding == ending,
                                onClick = { onSetLineEnding(ending) },
                                label = { Text(ending.label) }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Gulir otomatis ke bawah",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Ikuti pesan terbaru dari ESP32",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = serialState.autoScroll,
                        onCheckedChange = onSetAutoScroll
                    )
                }

                FilledTonalButton(
                    onClick = {
                        onClear()
                        showSettingsSheet = false
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                    shape = CircleShape
                ) {
                    Icon(Icons.Rounded.ClearAll, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Bersihkan layar monitor")
                }
            }
        }
    }

    // ==================== FULL-BLEED FLAT MONITOR LAYOUT ====================
    Column(modifier = Modifier.fillMaxSize()) {
        // Clean Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 16.dp, top = 16.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Monitor",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val dotColor = when {
                        serialState.isRunning -> StatusGreenDot
                        isConnected -> StatusAmberDot
                        else -> MaterialTheme.colorScheme.outline
                    }
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                    val subtitle = when {
                        serialState.isRunning -> "Aktif · ${serialState.baudRate} bps"
                        isConnected -> "Dijeda · ${serialState.baudRate} bps"
                        else -> "USB belum terhubung"
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (serialState.isRunning) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilledTonalIconButton(
                    onClick = { if (serialState.isRunning) onStop() else onStart() },
                    enabled = (isConnected && !isFlasherBusy) || serialState.isRunning,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = if (serialState.isRunning) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        contentColor = if (serialState.isRunning) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    )
                ) {
                    Icon(
                        imageVector = if (serialState.isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (serialState.isRunning) "Jeda Monitor" else "Mulai Monitor"
                    )
                }

                FilledTonalIconButton(
                    onClick = onResetEsp,
                    enabled = isConnected && !isFlasherBusy,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    )
                ) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = "Restart ESP32")
                }

                FilledTonalIconButton(
                    onClick = { showSettingsSheet = true },
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    )
                ) {
                    Icon(Icons.Rounded.Tune, contentDescription = "Pengaturan Monitor")
                }
            }
        }

        serialState.error?.let { err ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.errorContainer)
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }

        // Full-bleed edge-to-edge console (no boxed margin)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(consoleBg)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            if (serialState.lines.isEmpty()) {
                Text(
                    text = if (isConnected) {
                        "Ketuk tombol ▶ di kanan atas untuk mulai memantau pesan dari ESP32..."
                    } else {
                        "Hubungkan ESP32 lewat kabel USB OTG di menu Beranda terlebih dahulu."
                    },
                    color = ConsoleText.copy(alpha = 0.55f),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    lineHeight = 18.sp
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    items(serialState.lines) { line ->
                        val color = when {
                            line.startsWith("[SYSTEM]") -> ConsoleAccent
                            line.startsWith("> ") -> ConsoleSuccess
                            else -> ConsoleText
                        }
                        Text(
                            text = line,
                            color = color,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )
                    }
                }
            }
        }

        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)

        // Clean docked chat-style pill input bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (commandInput.isEmpty()) {
                    Text(
                        text = if (isConnected) "Kirim perintah ke perangkat..." else "Hubungkan USB untuk mengirim perintah",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                BasicTextField(
                    value = commandInput,
                    onValueChange = { commandInput = it },
                    enabled = isConnected && !isFlasherBusy,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (commandInput.isNotEmpty()) {
                                onSend(commandInput)
                                commandInput = ""
                            }
                        }
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            FilledIconButton(
                onClick = {
                    onSend(commandInput)
                    commandInput = ""
                },
                enabled = isConnected && !isFlasherBusy && commandInput.isNotEmpty(),
                modifier = Modifier.size(44.dp)
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.Send,
                    contentDescription = "Kirim perintah",
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
