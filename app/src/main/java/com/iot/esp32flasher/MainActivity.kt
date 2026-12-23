package com.iot.esp32flasher

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.iot.esp32flasher.ui.MainViewModel
import com.iot.esp32flasher.ui.screens.FirmwareScreen
import com.iot.esp32flasher.ui.screens.FlasherScreen
import com.iot.esp32flasher.ui.screens.SerialMonitorScreen
import com.iot.esp32flasher.ui.theme.ESP32FlasherTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ESP32FlasherTheme {
                BioDropFlasherApp(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        viewModel.refreshUsbDevices()
    }
}

@Composable
private fun BioDropFlasherApp(viewModel: MainViewModel) {
    val usbState by viewModel.usbConnectionState.collectAsState()
    val availableDevices by viewModel.availableUsbDevices.collectAsState()
    val flasherState by viewModel.flasherState.collectAsState()
    val firmwareState by viewModel.firmwareState.collectAsState()
    val serialState by viewModel.serialState.collectAsState()

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        bottomBar = {
            androidx.compose.foundation.layout.Column {
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    tonalElevation = 0.dp
                ) {
                    NavigationBarItem(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        icon = {
                            Icon(
                                imageVector = if (selectedTab == 0) Icons.Rounded.Bolt else Icons.Outlined.Bolt,
                                contentDescription = "Beranda"
                            )
                        },
                        label = { Text("Beranda") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        icon = {
                            Icon(
                                imageVector = if (selectedTab == 1) Icons.Rounded.CloudDownload else Icons.Outlined.CloudDownload,
                                contentDescription = "Firmware"
                            )
                        },
                        label = { Text("Firmware") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        icon = {
                            Icon(
                                imageVector = if (selectedTab == 2) Icons.Rounded.Terminal else Icons.Outlined.Terminal,
                                contentDescription = "Monitor"
                            )
                        },
                        label = { Text("Monitor") }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (selectedTab) {
                0 -> FlasherScreen(
                    usbState = usbState,
                    availableDevices = availableDevices,
                    flasherState = flasherState,
                    firmwares = firmwareState.items,
                    onRefreshUsb = viewModel::refreshUsbDevices,
                    onConnectUsb = viewModel::connectUsb,
                    onDisconnectUsb = viewModel::disconnectUsb,
                    onToggleFirmware = viewModel::toggleFirmwareSelection,
                    onGoToFirmwareTab = { selectedTab = 1 },
                    onSetBaudRate = viewModel::setFlashBaudRate,
                    onSetEraseBeforeFlash = viewModel::setEraseBeforeFlash,
                    onSetVerifyMd5 = viewModel::setVerifyMd5,
                    onSetRebootAfterFlash = viewModel::setRebootAfterFlash,
                    onDetectChip = viewModel::detectChip,
                    onFlashClick = viewModel::flashSelectedFirmwares,
                    onEraseAllClick = viewModel::eraseAllFlash,
                    onResetEsp = viewModel::resetEsp32,
                    onCancelOperation = viewModel::cancelFlashOperation,
                    onClearLogs = viewModel::clearFlashLogs
                )

                1 -> FirmwareScreen(
                    firmwareState = firmwareState,
                    selectedFirmwareIds = flasherState.selectedFirmwareIds,
                    onDownload = viewModel::downloadFirmwareFromUrl,
                    onCancelDownload = viewModel::cancelDownload,
                    onUpdateOffset = viewModel::updateFirmwareOffset,
                    onDeleteFirmware = viewModel::deleteFirmware,
                    onSelectFirmware = viewModel::selectSingleFirmware,
                    onUseForFlash = { id ->
                        viewModel.selectSingleFirmware(id)
                        selectedTab = 0
                    },
                    onDismissBanner = viewModel::clearDownloadBanner
                )

                2 -> SerialMonitorScreen(
                    usbState = usbState,
                    isFlasherBusy = flasherState.isBusy,
                    serialState = serialState,
                    onStart = viewModel::startSerialMonitor,
                    onStop = viewModel::stopSerialMonitor,
                    onSetBaudRate = viewModel::setSerialBaudRate,
                    onSetAutoScroll = viewModel::setSerialAutoScroll,
                    onSetLineEnding = viewModel::setSerialLineEnding,
                    onResetEsp = viewModel::resetEsp32,
                    onClear = viewModel::clearSerialOutput,
                    onSend = viewModel::sendSerialText
                )
            }
        }
    }
}
