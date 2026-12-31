package com.iot.esp32flasher.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hoho.android.usbserial.driver.UsbSerialPort
import com.iot.esp32flasher.esp.Esp32Flasher
import com.iot.esp32flasher.esp.EspChipInfo
import com.iot.esp32flasher.esp.EspStub
import com.iot.esp32flasher.esp.EspStubLoader
import com.iot.esp32flasher.esp.FlashProgress
import com.iot.esp32flasher.esp.FlashSegment
import com.iot.esp32flasher.firmware.DownloadProgress
import com.iot.esp32flasher.firmware.FirmwareItem
import com.iot.esp32flasher.firmware.FirmwareRepository
import com.iot.esp32flasher.usb.UsbConnectionState
import com.iot.esp32flasher.usb.UsbDeviceController
import com.iot.esp32flasher.usb.UsbDeviceSummary
import com.iot.esp32flasher.usb.UsbSerialTransport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class LineEnding(val label: String, val suffix: String) {
    CRLF("CR+LF", "\r\n"),
    LF("LF", "\n"),
    NONE("None", "")
}

data class FlasherUiState(
    val isBusy: Boolean = false,
    val progress: FlashProgress? = null,
    val chipInfo: EspChipInfo? = null,
    val selectedFirmwareIds: Set<String> = emptySet(),
    val baudRate: Int = 460800,
    val eraseBeforeFlash: Boolean = false,
    val verifyMd5: Boolean = true,
    val rebootAfterFlash: Boolean = true,
    val logs: List<String> = listOf("Siap. Hubungkan ESP32-WROOM-32E via kabel USB OTG."),
    val lastError: String? = null,
    val lastSuccess: String? = null
)

data class FirmwareUiState(
    val items: List<FirmwareItem> = emptyList(),
    val isDownloading: Boolean = false,
    val downloadProgress: DownloadProgress? = null,
    val downloadError: String? = null,
    val downloadSuccess: String? = null
)

data class SerialMonitorUiState(
    val isRunning: Boolean = false,
    val baudRate: Int = 115200,
    val autoScroll: Boolean = true,
    val lineEnding: LineEnding = LineEnding.CRLF,
    val lines: List<String> = emptyList(),
    val error: String? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val firmwareDir = File(application.filesDir, "firmwares")
    private val firmwareRepository = FirmwareRepository(firmwareDir)
    private val stub: EspStub by lazy { EspStubLoader.loadFromAssets(application) }

    val usbController = UsbDeviceController(application) { port, summary ->
        handleUsbPortChanged(port, summary)
    }

    val usbConnectionState: StateFlow<UsbConnectionState> = usbController.connectionState
    val availableUsbDevices: StateFlow<List<UsbDeviceSummary>> = usbController.availableDevices

    private val _flasherState = MutableStateFlow(FlasherUiState())
    val flasherState: StateFlow<FlasherUiState> = _flasherState.asStateFlow()

    private val _firmwareState = MutableStateFlow(FirmwareUiState())
    val firmwareState: StateFlow<FirmwareUiState> = _firmwareState.asStateFlow()

    private val _serialState = MutableStateFlow(SerialMonitorUiState())
    val serialState: StateFlow<SerialMonitorUiState> = _serialState.asStateFlow()

    private var activeFlashJob: Job? = null
    private var activeDownloadJob: Job? = null
    private var serialReadJob: Job? = null
    private val serialPartialLine = StringBuilder()

    private val timeFormatter = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    init {
        usbController.register()
        refreshFirmwares()
    }

    override fun onCleared() {
        super.onCleared()
        stopSerialMonitor()
        activeFlashJob?.cancel()
        activeDownloadJob?.cancel()
        usbController.disconnect()
        usbController.unregister()
    }

    private fun handleUsbPortChanged(port: UsbSerialPort?, summary: UsbDeviceSummary?) {
        if (port == null) {
            stopSerialMonitor()
            _flasherState.update { it.copy(chipInfo = null) }
            appendFlashLog("USB terputus.")
        } else if (summary != null) {
            appendFlashLog("USB terhubung: ${summary.displayName} (${summary.driverName}, ${summary.vidPidHex})")
        }
    }

    // ---------- USB Actions ----------

    fun refreshUsbDevices() {
        usbController.refreshDevices()
    }

    fun connectUsb(deviceId: Int? = null) {
        if (deviceId == null) {
            usbController.connectFirstAvailable()
        } else {
            usbController.connectDevice(deviceId)
        }
    }

    fun disconnectUsb() {
        activeFlashJob?.cancel()
        stopSerialMonitor()
        usbController.disconnect()
    }

    // ---------- Firmware Repository Actions ----------

    fun refreshFirmwares() {
        viewModelScope.launch {
            val items = firmwareRepository.listFirmwares()
            val validIds = items.map { it.id }.toSet()
            _firmwareState.update { it.copy(items = items) }
            _flasherState.update { state ->
                val kept = state.selectedFirmwareIds.intersect(validIds)
                val nextSelected = if (kept.isEmpty() && items.isNotEmpty()) {
                    setOf(items.first().id)
                } else {
                    kept
                }
                state.copy(selectedFirmwareIds = nextSelected)
            }
        }
    }

    fun downloadFirmwareFromUrl(url: String, customName: String, offset: Long) {
        if (_firmwareState.value.isDownloading) return
        activeDownloadJob = viewModelScope.launch {
            _firmwareState.update {
                it.copy(
                    isDownloading = true,
                    downloadProgress = DownloadProgress(0L, -1L),
                    downloadError = null,
                    downloadSuccess = null
                )
            }
            try {
                val downloaded = firmwareRepository.downloadFirmware(
                    url = url,
                    displayName = customName,
                    flashOffset = offset,
                    onProgress = { progress ->
                        _firmwareState.update { it.copy(downloadProgress = progress) }
                    }
                )
                val updatedList = firmwareRepository.listFirmwares()
                _firmwareState.update {
                    it.copy(
                        items = updatedList,
                        isDownloading = false,
                        downloadProgress = null,
                        downloadSuccess = "Tersimpan: ${downloaded.name} (${downloaded.sizeReadable})"
                    )
                }
                // Automatically select newly downloaded firmware
                _flasherState.update { it.copy(selectedFirmwareIds = setOf(downloaded.id)) }
                appendFlashLog("Firmware '${downloaded.name}' (${downloaded.sizeReadable}) diunduh ke penyimpanan aplikasi.")
            } catch (_: CancellationException) {
                _firmwareState.update {
                    it.copy(
                        isDownloading = false,
                        downloadProgress = null,
                        downloadError = "Download dibatalkan."
                    )
                }
            } catch (e: Exception) {
                _firmwareState.update {
                    it.copy(
                        isDownloading = false,
                        downloadProgress = null,
                        downloadError = e.message ?: "Gagal mengunduh firmware."
                    )
                }
            }
        }
    }

    fun cancelDownload() {
        activeDownloadJob?.cancel()
    }

    fun updateFirmwareOffset(id: String, newOffset: Long) {
        viewModelScope.launch {
            val updated = firmwareRepository.updateOffset(id, newOffset)
            _firmwareState.update { it.copy(items = updated) }
        }
    }

    fun deleteFirmware(id: String) {
        viewModelScope.launch {
            val updated = firmwareRepository.deleteFirmware(id)
            _firmwareState.update { it.copy(items = updated) }
            _flasherState.update { it.copy(selectedFirmwareIds = it.selectedFirmwareIds - id) }
        }
    }

    fun clearDownloadBanner() {
        _firmwareState.update { it.copy(downloadError = null, downloadSuccess = null) }
    }

    // ---------- Flasher Configuration ----------

    fun toggleFirmwareSelection(id: String) {
        _flasherState.update { state ->
            val next = if (id in state.selectedFirmwareIds) {
                state.selectedFirmwareIds - id
            } else {
                state.selectedFirmwareIds + id
            }
            state.copy(selectedFirmwareIds = next)
        }
    }

    fun selectSingleFirmware(id: String) {
        _flasherState.update { it.copy(selectedFirmwareIds = setOf(id)) }
    }

    fun setFlashBaudRate(baud: Int) {
        _flasherState.update { it.copy(baudRate = baud) }
    }

    fun setEraseBeforeFlash(enabled: Boolean) {
        _flasherState.update { it.copy(eraseBeforeFlash = enabled) }
    }

    fun setVerifyMd5(enabled: Boolean) {
        _flasherState.update { it.copy(verifyMd5 = enabled) }
    }

    fun setRebootAfterFlash(enabled: Boolean) {
        _flasherState.update { it.copy(rebootAfterFlash = enabled) }
    }

    fun clearFlashLogs() {
        _flasherState.update { it.copy(logs = emptyList(), lastError = null, lastSuccess = null) }
    }

    fun cancelFlashOperation() {
        activeFlashJob?.cancel()
    }

    // ---------- ESP32 Operations ----------

    fun detectChip() {
        runEspOperation("Deteksi Chip ESP32") { flasher ->
            val info = flasher.detectChipOnly()
            _flasherState.update {
                it.copy(
                    chipInfo = info,
                    lastSuccess = "Terdeteksi ${info.chipName} • Flash ${info.flashSizeMb} MB • MAC ${info.macAddress}"
                )
            }
        }
    }

    fun eraseAllFlash() {
        val baud = _flasherState.value.baudRate
        runEspOperation("Erase Full Flash") { flasher ->
            val info = flasher.eraseAllFlash(baudRate = baud)
            _flasherState.update {
                it.copy(
                    chipInfo = info,
                    lastSuccess = "Seluruh flash (${info.flashSizeMb} MB) berhasil dihapus!"
                )
            }
        }
    }

    fun flashSelectedFirmwares() {
        val state = _flasherState.value
        val selectedItems = _firmwareState.value.items
            .filter { it.id in state.selectedFirmwareIds }
            .sortedBy { it.flashOffset }

        if (selectedItems.isEmpty()) {
            _flasherState.update { it.copy(lastError = "Pilih minimal 1 file firmware terlebih dahulu.") }
            return
        }

        runEspOperation("Install Firmware") { flasher ->
            val segments = selectedItems.map { item ->
                val bytes = firmwareRepository.readFirmwareBytes(item)
                FlashSegment(
                    name = item.name,
                    offset = item.flashOffset,
                    data = bytes
                )
            }
            val info = flasher.flashFirmware(
                segments = segments,
                baudRate = state.baudRate,
                eraseBeforeFlash = state.eraseBeforeFlash,
                verifyMd5 = state.verifyMd5,
                rebootAfter = state.rebootAfterFlash
            )
            _flasherState.update {
                it.copy(
                    chipInfo = info,
                    lastSuccess = "Berhasil install ${segments.size} file firmware ke ESP32!"
                )
            }
        }
    }

    fun resetEsp32() {
        val port = usbController.getActivePort()
        if (port == null) {
            appendFlashLog("Tidak bisa reset: USB belum terhubung.")
            return
        }
        if (_flasherState.value.isBusy) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val transport = UsbSerialTransport(port, _serialState.value.baudRate)
                transport.setControlLines(dtr = false, rts = true)
                delay(200)
                transport.setControlLines(dtr = false, rts = false)
                delay(150)
                appendFlashLog("Hard reset ESP32 dikirim (atomic RTS 200 ms).")
                appendSerialLine("[SYSTEM] Hard reset dikirim ke ESP32")
            } catch (e: IOException) {
                appendFlashLog("Gagal mengirim reset: ${e.message}")
            }
        }
    }

    private fun runEspOperation(
        label: String,
        block: suspend (Esp32Flasher) -> Unit
    ) {
        if (_flasherState.value.isBusy) return
        val port = usbController.getActivePort()
        if (port == null) {
            _flasherState.update {
                it.copy(lastError = "ESP32 belum terhubung via USB OTG.")
            }
            return
        }

        val wasSerialRunning = _serialState.value.isRunning
        if (wasSerialRunning) {
            stopSerialMonitor()
            appendFlashLog("Serial Monitor dijeda otomatis selama proses $label.")
        }

        activeFlashJob = viewModelScope.launch {
            _flasherState.update {
                it.copy(
                    isBusy = true,
                    progress = FlashProgress("Memulai $label...", 0f),
                    lastError = null,
                    lastSuccess = null
                )
            }
            appendFlashLog("===== Mulai: $label =====")
            try {
                withContext(Dispatchers.IO) {
                    val transport = UsbSerialTransport(port, Esp32Flasher.DEFAULT_BAUD)
                    val flasher = Esp32Flasher(
                        transport = transport,
                        stub = stub,
                        onLog = { msg -> appendFlashLog(msg) },
                        onProgress = { prog ->
                            _flasherState.update { it.copy(progress = prog) }
                        }
                    )
                    block(flasher)
                }
            } catch (_: CancellationException) {
                appendFlashLog("Proses $label dibatalkan oleh pengguna.")
                _flasherState.update {
                    it.copy(lastError = "Proses $label dibatalkan.")
                }
            } catch (e: Exception) {
                val msg = e.message ?: "Terjadi kesalahan saat $label"
                appendFlashLog("ERROR: $msg")
                _flasherState.update { it.copy(lastError = msg) }
            } finally {
                _flasherState.update { it.copy(isBusy = false) }
                if (wasSerialRunning && usbController.getActivePort() != null) {
                    startSerialMonitor()
                }
            }
        }
    }

    private fun appendFlashLog(message: String) {
        val ts = timeFormatter.format(Date())
        val line = "[$ts] $message"
        _flasherState.update { state ->
            val updated = (state.logs + line).takeLast(500)
            state.copy(logs = updated)
        }
    }

    // ---------- Serial Monitor ----------

    fun setSerialBaudRate(baud: Int) {
        _serialState.update { it.copy(baudRate = baud) }
        val port = usbController.getActivePort()
        if (port != null && !_flasherState.value.isBusy) {
            viewModelScope.launch(Dispatchers.IO) {
                try {
                    port.setParameters(baud, 8, UsbSerialPort.STOPBITS_1, UsbSerialPort.PARITY_NONE)
                    appendSerialLine("[SYSTEM] Baudrate diubah ke $baud bps")
                } catch (e: IOException) {
                    _serialState.update { it.copy(error = "Gagal ubah baudrate: ${e.message}") }
                }
            }
        }
    }

    fun setSerialAutoScroll(enabled: Boolean) {
        _serialState.update { it.copy(autoScroll = enabled) }
    }

    fun setSerialLineEnding(ending: LineEnding) {
        _serialState.update { it.copy(lineEnding = ending) }
    }

    fun clearSerialOutput() {
        synchronized(serialPartialLine) {
            serialPartialLine.setLength(0)
        }
        _serialState.update { it.copy(lines = emptyList(), error = null) }
    }

    fun startSerialMonitor() {
        if (_flasherState.value.isBusy) {
            _serialState.update { it.copy(error = "Tunggu proses Flash/Erase selesai.") }
            return
        }
        val port = usbController.getActivePort()
        if (port == null) {
            _serialState.update { it.copy(error = "Hubungkan ESP32 via USB OTG terlebih dahulu.") }
            return
        }
        if (serialReadJob?.isActive == true) return

        val baud = _serialState.value.baudRate
        _serialState.update { it.copy(isRunning = true, error = null) }

        serialReadJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                port.setParameters(baud, 8, UsbSerialPort.STOPBITS_1, UsbSerialPort.PARITY_NONE)
                // Release DTR/RTS so ESP32 runs normally
                port.dtr = false
                port.rts = false
                appendSerialLine("[SYSTEM] Serial Monitor aktif ($baud bps)")

                val buffer = ByteArray(1024)
                while (isActive) {
                    val count = try {
                        port.read(buffer, 150)
                    } catch (e: IOException) {
                        if (isActive) {
                            _serialState.update {
                                it.copy(isRunning = false, error = "Koneksi serial terputus: ${e.message}")
                            }
                        }
                        break
                    }
                    if (count > 0) {
                        val chunk = String(buffer, 0, count, Charsets.UTF_8)
                        ingestSerialText(chunk)
                    }
                }
            } catch (e: Exception) {
                if (e !is CancellationException) {
                    _serialState.update {
                        it.copy(isRunning = false, error = "Serial Monitor error: ${e.message}")
                    }
                }
            } finally {
                _serialState.update { it.copy(isRunning = false) }
            }
        }
    }

    fun stopSerialMonitor() {
        serialReadJob?.cancel()
        serialReadJob = null
        _serialState.update { it.copy(isRunning = false) }
    }

    fun sendSerialText(text: String) {
        if (_flasherState.value.isBusy) return
        val port = usbController.getActivePort() ?: run {
            _serialState.update { it.copy(error = "USB belum terhubung.") }
            return
        }
        val payload = text + _serialState.value.lineEnding.suffix
        viewModelScope.launch(Dispatchers.IO) {
            try {
                port.write(payload.toByteArray(Charsets.UTF_8), 1500)
                appendSerialLine("> $text")
            } catch (e: IOException) {
                _serialState.update { it.copy(error = "Gagal mengirim data: ${e.message}") }
            }
        }
    }

    private fun ingestSerialText(chunk: String) {
        val completedLines = mutableListOf<String>()
        synchronized(serialPartialLine) {
            for (ch in chunk) {
                when (ch) {
                    '\r' -> Unit
                    '\n' -> {
                        completedLines.add(serialPartialLine.toString())
                        serialPartialLine.setLength(0)
                    }
                    else -> {
                        if (ch.code >= 32 || ch == '\t') {
                            serialPartialLine.append(ch)
                        }
                    }
                }
            }
            if (serialPartialLine.length > 240) {
                completedLines.add(serialPartialLine.toString())
                serialPartialLine.setLength(0)
            }
        }
        if (completedLines.isNotEmpty()) {
            _serialState.update { state ->
                val merged = (state.lines + completedLines).takeLast(1500)
                state.copy(lines = merged)
            }
        }
    }

    private fun appendSerialLine(line: String) {
        _serialState.update { state ->
            state.copy(lines = (state.lines + line).takeLast(1500))
        }
    }
}
