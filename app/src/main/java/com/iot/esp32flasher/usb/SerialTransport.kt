package com.iot.esp32flasher.usb

import com.hoho.android.usbserial.driver.UsbSerialPort
import java.io.IOException

interface SerialTransport {
    val currentBaudRate: Int
    fun setParameters(baudRate: Int, dataBits: Int = 8, stopBits: Int = 1, parity: Int = 0)
    fun setDtr(value: Boolean)
    fun setRts(value: Boolean)
    fun setControlLines(dtr: Boolean, rts: Boolean) {
        setDtr(dtr)
        setRts(rts)
    }
    fun write(data: ByteArray, timeoutMs: Int = 3000)
    fun read(buffer: ByteArray, timeoutMs: Int = 1000): Int
    fun flushInput()
    fun close()
}

class UsbSerialTransport(
    private val port: UsbSerialPort,
    initialBaudRate: Int = 115200
) : SerialTransport {

    @Volatile
    private var _baudRate: Int = initialBaudRate

    override val currentBaudRate: Int
        get() = _baudRate

    init {
        setParameters(initialBaudRate)
    }

    override fun setParameters(baudRate: Int, dataBits: Int, stopBits: Int, parity: Int) {
        val mappedStopBits = when (stopBits) {
            2 -> UsbSerialPort.STOPBITS_2
            else -> UsbSerialPort.STOPBITS_1
        }
        val mappedParity = when (parity) {
            1 -> UsbSerialPort.PARITY_ODD
            2 -> UsbSerialPort.PARITY_EVEN
            else -> UsbSerialPort.PARITY_NONE
        }
        port.setParameters(baudRate, dataBits, mappedStopBits, mappedParity)
        _baudRate = baudRate
    }

    override fun setDtr(value: Boolean) {
        port.dtr = value
    }

    override fun setRts(value: Boolean) {
        port.rts = value
    }

    override fun setControlLines(dtr: Boolean, rts: Boolean) {
        port.dtr = dtr
        port.rts = rts
    }

    override fun write(data: ByteArray, timeoutMs: Int) {
        if (data.isEmpty()) return
        // Write in chunks to avoid USB bulk transfer buffer limits on some Android devices
        val maxChunk = 4096
        var offset = 0
        while (offset < data.size) {
            val end = minOf(offset + maxChunk, data.size)
            val chunk = if (offset == 0 && end == data.size) data else data.copyOfRange(offset, end)
            port.write(chunk, timeoutMs)
            offset = end
        }
    }

    override fun read(buffer: ByteArray, timeoutMs: Int): Int {
        return port.read(buffer, timeoutMs)
    }

    override fun flushInput() {
        try {
            port.purgeHwBuffers(true, false)
        } catch (_: UnsupportedOperationException) {
            // Some USB serial drivers do not implement purgeHwBuffers
        } catch (_: IOException) {
            // Ignore purge errors and fall back to draining read buffer
        }

        val drain = ByteArray(1024)
        var attempts = 0
        while (attempts < 10) {
            val readCount = try {
                port.read(drain, 20)
            } catch (_: IOException) {
                0
            }
            if (readCount <= 0) break
            attempts++
        }
    }

    override fun close() {
        try {
            port.close()
        } catch (_: IOException) {
            // Ignore errors on close
        }
    }
}
