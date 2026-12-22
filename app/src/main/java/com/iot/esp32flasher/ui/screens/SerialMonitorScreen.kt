package com.iot.esp32flasher.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.iot.esp32flasher.ui.LineEnding
import com.iot.esp32flasher.ui.SerialMonitorUiState
import com.iot.esp32flasher.ui.theme.TerminalAccent
import com.iot.esp32flasher.ui.theme.TerminalBg
import com.iot.esp32flasher.ui.theme.TerminalSuccess
import com.iot.esp32flasher.ui.theme.TerminalText
import com.iot.esp32flasher.usb.UsbConnectionState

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
    val listState = rememberLazyListState()

    LaunchedEffect(serialState.lines.size, serialState.autoScroll) {
        if (serialState.autoScroll && serialState.lines.isNotEmpty()) {
            listState.scrollToItem(serialState.lines.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Control bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (serialState.isRunning) {
                OutlinedButton(
                    onClick = onStop,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Pause")
                }
            } else {
                Button(
                    onClick = onStart,
                    enabled = isConnected && !isFlasherBusy,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Mulai Monitor")
                }
            }

            OutlinedButton(
                onClick = onResetEsp,
                enabled = isConnected && !isFlasherBusy
            ) {
                Icon(Icons.Default.RestartAlt, contentDescription = "Reset ESP32", modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Reset")
            }

            IconButton(onClick = onClear) {
                Icon(Icons.Default.ClearAll, contentDescription = "Bersihkan")
            }
        }

        // Baudrate + auto-scroll chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(115200, 9600, 74880, 460800, 921600).forEach { baud ->
                FilterChip(
                    selected = serialState.baudRate == baud,
                    onClick = { onSetBaudRate(baud) },
                    label = { Text("$baud") }
                )
            }
            FilterChip(
                selected = serialState.autoScroll,
                onClick = { onSetAutoScroll(!serialState.autoScroll) },
                label = { Text("Auto-scroll") }
            )
        }

        serialState.error?.let { err ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
            ) {
                Text(
                    text = err,
                    modifier = Modifier.padding(10.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }

        // Terminal output
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(10.dp))
                .background(TerminalBg)
                .padding(10.dp)
        ) {
            if (serialState.lines.isEmpty()) {
                Text(
                    text = if (isConnected) {
                        "Tekan 'Mulai Monitor' untuk melihat output UART ESP32..."
                    } else {
                        "Hubungkan ESP32-WROOM-32E via USB OTG terlebih dahulu."
                    },
                    color = TerminalText.copy(alpha = 0.55f),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items(serialState.lines) { line ->
                        val color = when {
                            line.startsWith("[SYSTEM]") -> TerminalAccent
                            line.startsWith("> ") -> TerminalSuccess
                            else -> TerminalText
                        }
                        Text(
                            text = line,
                            color = color,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        )
                    }
                }
            }
        }

        // Line ending selector + Send command input
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LineEnding.entries.forEach { ending ->
                FilterChip(
                    selected = serialState.lineEnding == ending,
                    onClick = { onSetLineEnding(ending) },
                    label = { Text(ending.label) }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = commandInput,
                onValueChange = { commandInput = it },
                placeholder = { Text("Kirim perintah serial...") },
                singleLine = true,
                enabled = isConnected && !isFlasherBusy,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = {
                    if (commandInput.isNotEmpty()) {
                        onSend(commandInput)
                        commandInput = ""
                    }
                }),
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = {
                    onSend(commandInput)
                    commandInput = ""
                },
                enabled = isConnected && !isFlasherBusy && commandInput.isNotEmpty()
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Kirim")
            }
        }
    }
}
