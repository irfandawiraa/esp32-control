package com.iot.esp32flasher.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.iot.esp32flasher.usb.UsbConnectionState
import com.iot.esp32flasher.usb.UsbDeviceSummary

@Composable
fun UsbStatusBanner(
    connectionState: UsbConnectionState,
    availableDevices: List<UsbDeviceSummary>,
    isBusy: Boolean,
    onRefresh: () -> Unit,
    onConnect: (Int?) -> Unit,
    onDisconnect: () -> Unit
) {
    val containerColor = when (connectionState) {
        is UsbConnectionState.Connected -> MaterialTheme.colorScheme.secondaryContainer
        is UsbConnectionState.Error -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = containerColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Usb,
                    contentDescription = "USB Status",
                    modifier = Modifier.size(24.dp),
                    tint = when (connectionState) {
                        is UsbConnectionState.Connected -> MaterialTheme.colorScheme.onSecondaryContainer
                        is UsbConnectionState.Error -> MaterialTheme.colorScheme.onErrorContainer
                        else -> MaterialTheme.colorScheme.primary
                    }
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    when (connectionState) {
                        is UsbConnectionState.Connected -> {
                            Text(
                                text = "Terhubung: ${connectionState.device.displayName}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = "${connectionState.device.driverName} • ${connectionState.device.vidPidHex}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                            )
                        }
                        is UsbConnectionState.PermissionPending -> {
                            Text(
                                text = "Menunggu izin USB...",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Tekan OK pada dialog izin USB Android.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        is UsbConnectionState.Error -> {
                            Text(
                                text = "Koneksi USB Bermasalah",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                text = connectionState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                        UsbConnectionState.Disconnected -> {
                            val subtitle = if (availableDevices.isEmpty()) {
                                "Colokkan ESP32-WROOM-32E dengan kabel USB OTG."
                            } else {
                                "Terdeteksi ${availableDevices.size} perangkat (${availableDevices.first().driverName})."
                            }
                            Text(
                                text = "USB Belum Terhubung",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (connectionState is UsbConnectionState.Connected) {
                    FilledTonalButton(
                        onClick = onDisconnect,
                        enabled = !isBusy
                    ) {
                        Icon(Icons.Default.LinkOff, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Putus")
                    }
                } else {
                    IconButton(onClick = onRefresh, enabled = !isBusy) {
                        Icon(Icons.Default.Refresh, contentDescription = "Scan USB")
                    }
                    Button(
                        onClick = { onConnect(availableDevices.firstOrNull()?.deviceId) },
                        enabled = !isBusy
                    ) {
                        Text("Hubungkan")
                    }
                }
            }
        }
    }
}
