package com.iot.esp32flasher.usb

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.hoho.android.usbserial.driver.UsbSerialDriver
import com.hoho.android.usbserial.driver.UsbSerialPort
import com.hoho.android.usbserial.driver.UsbSerialProber
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.IOException

data class UsbDeviceSummary(
    val deviceId: Int,
    val displayName: String,
    val vendorId: Int,
    val productId: Int,
    val driverName: String,
    val hasPermission: Boolean
) {
    val vidPidHex: String
        get() = "VID:0x%04X PID:0x%04X".format(vendorId, productId)
}

sealed class UsbConnectionState {
    data object Disconnected : UsbConnectionState()
    data class PermissionPending(val device: UsbDeviceSummary) : UsbConnectionState()
    data class Connected(val device: UsbDeviceSummary) : UsbConnectionState()
    data class Error(val message: String) : UsbConnectionState()
}

class UsbDeviceController(
    private val context: Context,
    private val onConnectionChanged: (UsbSerialPort?, UsbDeviceSummary?) -> Unit
) {
    companion object {
        const val ACTION_USB_PERMISSION = "com.iot.esp32flasher.USB_PERMISSION"
    }

    private val usbManager = context.getSystemService(Context.USB_SERVICE) as UsbManager

    private val _availableDevices = MutableStateFlow<List<UsbDeviceSummary>>(emptyList())
    val availableDevices: StateFlow<List<UsbDeviceSummary>> = _availableDevices.asStateFlow()

    private val _connectionState = MutableStateFlow<UsbConnectionState>(UsbConnectionState.Disconnected)
    val connectionState: StateFlow<UsbConnectionState> = _connectionState.asStateFlow()

    private var activePort: UsbSerialPort? = null
    private var activeSummary: UsbDeviceSummary? = null
    private var isRegistered = false

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            when (intent.action) {
                ACTION_USB_PERMISSION -> {
                    val device = getUsbDeviceExtra(intent)
                    val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                    refreshDevices()
                    if (granted && device != null) {
                        openDevice(device.deviceId)
                    } else {
                        _connectionState.value = UsbConnectionState.Error(
                            "Izin akses USB ditolak. Colok ulang atau klik Hubungkan kembali."
                        )
                    }
                }

                UsbManager.ACTION_USB_DEVICE_ATTACHED -> {
                    refreshDevices()
                    val device = getUsbDeviceExtra(intent)
                    if (device != null && activePort == null) {
                        connectDevice(device.deviceId)
                    }
                }

                UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                    val device = getUsbDeviceExtra(intent)
                    if (device != null && activeSummary?.deviceId == device.deviceId) {
                        disconnect()
                    }
                    refreshDevices()
                }
            }
        }
    }

    fun register() {
        if (isRegistered) return
        val filter = IntentFilter().apply {
            addAction(ACTION_USB_PERMISSION)
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        ContextCompat.registerReceiver(
            context,
            usbReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        isRegistered = true
        refreshDevices()
    }

    fun unregister() {
        if (!isRegistered) return
        try {
            context.unregisterReceiver(usbReceiver)
        } catch (_: IllegalArgumentException) {
            // Receiver already unregistered
        }
        isRegistered = false
    }

    fun refreshDevices(): List<UsbDeviceSummary> {
        val drivers = UsbSerialProber.getDefaultProber().findAllDrivers(usbManager)
        val summaries = drivers.map { driver -> driver.toSummary() }
        _availableDevices.value = summaries
        if (summaries.isEmpty() && activePort == null) {
            _connectionState.value = UsbConnectionState.Disconnected
        }
        return summaries
    }

    fun connectFirstAvailable() {
        val drivers = UsbSerialProber.getDefaultProber().findAllDrivers(usbManager)
        _availableDevices.value = drivers.map { it.toSummary() }
        val first = drivers.firstOrNull()
        if (first == null) {
            _connectionState.value = UsbConnectionState.Error(
                "Tidak ada perangkat USB Serial terdeteksi. Pastikan kabel USB OTG terpasang ke ESP32."
            )
            return
        }
        connectDevice(first.device.deviceId)
    }

    fun connectDevice(deviceId: Int) {
        val driver = UsbSerialProber.getDefaultProber()
            .findAllDrivers(usbManager)
            .firstOrNull { it.device.deviceId == deviceId }

        if (driver == null) {
            _connectionState.value = UsbConnectionState.Error("Perangkat USB tidak lagi terhubung.")
            refreshDevices()
            return
        }

        val device = driver.device
        val summary = driver.toSummary()

        if (!usbManager.hasPermission(device)) {
            _connectionState.value = UsbConnectionState.PermissionPending(summary)
            val permissionIntent = Intent(ACTION_USB_PERMISSION).apply {
                setPackage(context.packageName)
            }
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val pendingIntent = PendingIntent.getBroadcast(context, 0, permissionIntent, flags)
            usbManager.requestPermission(device, pendingIntent)
            return
        }

        openDevice(deviceId)
    }

    private fun openDevice(deviceId: Int) {
        disconnect()
        val driver = UsbSerialProber.getDefaultProber()
            .findAllDrivers(usbManager)
            .firstOrNull { it.device.deviceId == deviceId }
            ?: run {
                _connectionState.value = UsbConnectionState.Error("Driver USB Serial tidak ditemukan.")
                return
            }

        val connection = usbManager.openDevice(driver.device)
        if (connection == null) {
            _connectionState.value = UsbConnectionState.Error(
                "Gagal membuka koneksi USB. Coba cabut lalu pasang kembali kabel OTG."
            )
            return
        }

        val port = driver.ports.firstOrNull()
        if (port == null) {
            connection.close()
            _connectionState.value = UsbConnectionState.Error("Port serial tidak tersedia pada perangkat ini.")
            return
        }

        try {
            port.open(connection)
            port.setParameters(115200, 8, UsbSerialPort.STOPBITS_1, UsbSerialPort.PARITY_NONE)
            val summary = driver.toSummary(hasPermissionOverride = true)
            activePort = port
            activeSummary = summary
            _connectionState.value = UsbConnectionState.Connected(summary)
            onConnectionChanged(port, summary)
        } catch (e: IOException) {
            try {
                port.close()
            } catch (_: IOException) {
            }
            _connectionState.value = UsbConnectionState.Error("Gagal membuka port serial: ${e.message}")
            onConnectionChanged(null, null)
        }
    }

    fun disconnect() {
        val port = activePort
        activePort = null
        activeSummary = null
        if (port != null) {
            try {
                port.close()
            } catch (_: IOException) {
            }
        }
        _connectionState.value = UsbConnectionState.Disconnected
        onConnectionChanged(null, null)
    }

    fun getActivePort(): UsbSerialPort? = activePort

    private fun UsbSerialDriver.toSummary(hasPermissionOverride: Boolean? = null): UsbDeviceSummary {
        val dev = device
        val product = dev.productName?.takeIf { it.isNotBlank() }
        val manufacturer = dev.manufacturerName?.takeIf { it.isNotBlank() }
        val driverSimpleName = javaClass.simpleName.removeSuffix("SerialDriver")
        val label = listOfNotNull(manufacturer, product).joinToString(" ").ifBlank {
            "$driverSimpleName USB-Serial"
        }
        return UsbDeviceSummary(
            deviceId = dev.deviceId,
            displayName = label,
            vendorId = dev.vendorId,
            productId = dev.productId,
            driverName = driverSimpleName,
            hasPermission = hasPermissionOverride ?: usbManager.hasPermission(dev)
        )
    }

    @Suppress("DEPRECATION")
    private fun getUsbDeviceExtra(intent: Intent): UsbDevice? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
        } else {
            intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
        }
    }
}
