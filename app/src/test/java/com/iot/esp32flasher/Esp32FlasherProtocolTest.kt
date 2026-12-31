package com.iot.esp32flasher

import com.iot.esp32flasher.esp.Esp32Flasher
import com.iot.esp32flasher.esp.Esp32Protocol
import com.iot.esp32flasher.esp.EspStubLoader
import com.iot.esp32flasher.esp.FlashSegment
import com.iot.esp32flasher.esp.SlipCodec
import com.iot.esp32flasher.usb.SerialTransport
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.ArrayDeque
import java.util.zip.Inflater

class Esp32FlasherProtocolTest {

    @Test
    fun officialEsp32StubAssetParsesCleanly() {
        val assetFile = File("src/main/assets/esp32_stub.json")
        assertTrue("esp32_stub.json harus ada di assets", assetFile.exists())
        val stub = EspStubLoader.parseJson(assetFile.readText())
        assertEquals(1074521688L, stub.entry)
        assertTrue(stub.text.isNotEmpty())
        assertTrue(stub.data.isNotEmpty())
    }

    @Test
    fun fullFlashAndEraseFlowAgainstSimulatedEsp32Wroom32E() = runTest {
        val assetFile = File("src/main/assets/esp32_stub.json")
        val stub = EspStubLoader.parseJson(assetFile.readText())
        val mockEsp = SimulatedEsp32Transport()

        val logs = mutableListOf<String>()
        val flasher = Esp32Flasher(
            transport = mockEsp,
            stub = stub,
            onLog = { logs.add(it) }
        )

        // 1. Test full chip erase
        val eraseInfo = flasher.eraseAllFlash(baudRate = 460800)
        assertEquals(4, eraseInfo.flashSizeMb)
        assertEquals("Winbond", eraseInfo.flashManufacturer)
        assertEquals("24:6F:28:AA:BB:CC", eraseInfo.macAddress)
        assertTrue("ERASE_FLASH command harus terkirim", mockEsp.eraseFlashCalled)
        assertEquals(460800, mockEsp.peakBaudRate)
        assertEquals(115200, mockEsp.currentBaudRate)
        assertTrue("RTC Watchdog reset harus dipicu", mockEsp.rtcWdtResetArmed)

        // 2. Test compressed firmware flashing + MD5 verification
        mockEsp.rtcWdtResetArmed = false
        val firmwarePayload = ByteArray(25_000) { idx -> ((idx * 31) and 0xFF).toByte() }
        val flashInfo = flasher.flashFirmware(
            segments = listOf(FlashSegment("app.bin", 0x10000L, firmwarePayload)),
            baudRate = 460800,
            eraseBeforeFlash = true,
            verifyMd5 = true,
            rebootAfter = true
        )
        assertEquals(4, flashInfo.flashSizeMb)
        assertArrayEquals(firmwarePayload, mockEsp.inflatedFlashData)
        assertEquals(0x10000L, mockEsp.lastFlashOffset)
        assertEquals(115200, mockEsp.currentBaudRate)
        assertTrue("RTC Watchdog reset harus dipicu setelah flash", mockEsp.rtcWdtResetArmed)
    }

    /**
     * Simulates an ESP32-WROOM-32E ROM bootloader transitioning into the Espressif Stub Flasher.
     */
    private class SimulatedEsp32Transport : SerialTransport {
        override var currentBaudRate: Int = 115200
            private set

        private val rxQueue = ArrayDeque<Byte>()
        private val compressedAccum = ByteArrayOutputStream()
        var eraseFlashCalled = false
        var peakBaudRate = 115200
        var rtcWdtResetArmed = false
        var lastFlashOffset = -1L
        var inflatedFlashData = ByteArray(0)
        private var isStub = false

        override fun setParameters(baudRate: Int, dataBits: Int, stopBits: Int, parity: Int) {
            currentBaudRate = baudRate
            if (baudRate > peakBaudRate) peakBaudRate = baudRate
        }

        override fun setDtr(value: Boolean) = Unit
        override fun setRts(value: Boolean) = Unit

        override fun flushInput() {
            rxQueue.clear()
        }

        override fun close() = Unit

        override fun read(buffer: ByteArray, timeoutMs: Int): Int {
            var count = 0
            while (count < buffer.size && rxQueue.isNotEmpty()) {
                buffer[count++] = rxQueue.removeFirst()
            }
            return count
        }

        override fun write(data: ByteArray, timeoutMs: Int) {
            val raw = decodeSingleSlip(data)
            val buf = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)
            val direction = buf.get().toInt() and 0xFF
            require(direction == Esp32Protocol.DIR_REQUEST)
            val op = buf.get().toInt() and 0xFF
            val size = buf.short.toInt() and 0xFFFF
            val chk = buf.int
            val payload = raw.copyOfRange(8, 8 + size)

            when (op) {
                Esp32Protocol.CMD_SYNC -> {
                    repeat(8) { enqueueResponse(op, 0L, byteArrayOf(0, 0, 0, 0)) }
                }

                Esp32Protocol.CMD_READ_REG -> {
                    val addr = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xFFFFFFFFL
                    val value = when (addr) {
                        Esp32Protocol.CHIP_DETECT_MAGIC_REG_ADDR -> Esp32Protocol.ESP32_CHIP_MAGIC
                        Esp32Protocol.EFUSE_RD_REG_BASE + 8L -> 0x0000246FL // MAC bytes 0..1 = 24:6F
                        Esp32Protocol.EFUSE_RD_REG_BASE + 4L -> 0x28AABBCCL // MAC bytes 2..5 = 28:AA:BB:CC
                        Esp32Protocol.EFUSE_RD_REG_BASE + 12L -> (1L shl 13) // Dual core, Wi-Fi, BT, 240MHz
                        Esp32Protocol.SPI_CMD_REG -> 0L // SPI command done
                        Esp32Protocol.SPI_W0_REG -> 0x001640EFL // Winbond 4MB JEDEC ID
                        else -> 0L
                    }
                    enqueueResponse(op, value, okStatus())
                }

                Esp32Protocol.CMD_WRITE_REG -> {
                    val b = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
                    val addr = b.int.toLong() and 0xFFFFFFFFL
                    val value = b.int.toLong() and 0xFFFFFFFFL
                    if (addr == Esp32Protocol.RTC_CNTL_WDTCONFIG0_REG &&
                        value == Esp32Protocol.RTC_CNTL_WDT_RESET_RTC_CONFIG
                    ) {
                        rtcWdtResetArmed = true
                    }
                    enqueueResponse(op, 0L, okStatus())
                }

                Esp32Protocol.CMD_SPI_ATTACH,
                Esp32Protocol.CMD_SPI_SET_PARAMS,
                Esp32Protocol.CMD_MEM_BEGIN -> {
                    enqueueResponse(op, 0L, okStatus())
                }

                Esp32Protocol.CMD_MEM_DATA -> {
                    val chunk = payload.copyOfRange(16, payload.size)
                    assertEquals(Esp32Protocol.checksum(chunk), chk)
                    enqueueResponse(op, 0L, okStatus())
                }

                Esp32Protocol.CMD_MEM_END -> {
                    enqueueResponse(op, 0L, okStatus())
                    isStub = true
                    enqueueRawSlip("OHAI".toByteArray(Charsets.US_ASCII))
                }

                Esp32Protocol.CMD_CHANGE_BAUDRATE -> {
                    val b = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
                    val newBaud = b.int
                    val oldBaud = b.int
                    if (isStub) {
                        assertEquals(currentBaudRate, oldBaud)
                    }
                    require(newBaud > 0)
                    enqueueResponse(op, 0L, okStatus())
                }

                Esp32Protocol.CMD_ERASE_FLASH -> {
                    require(isStub) { "ERASE_FLASH requires stub" }
                    eraseFlashCalled = true
                    enqueueResponse(op, 0L, okStatus())
                }

                Esp32Protocol.CMD_FLASH_DEFL_BEGIN -> {
                    require(payload.size == 20) { "Stub FLASH_DEFL_BEGIN must send 5 uint32s" }
                    val b = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
                    b.int // uncompressed size
                    b.int // num blocks
                    b.int // block size
                    lastFlashOffset = b.int.toLong() and 0xFFFFFFFFL
                    compressedAccum.reset()
                    enqueueResponse(op, 0L, okStatus())
                }

                Esp32Protocol.CMD_FLASH_DEFL_DATA -> {
                    val block = payload.copyOfRange(16, payload.size)
                    assertEquals(Esp32Protocol.checksum(block), chk)
                    compressedAccum.write(block)
                    enqueueResponse(op, 0L, okStatus())
                }

                Esp32Protocol.CMD_SPI_FLASH_MD5 -> {
                    inflatedFlashData = zlibInflate(compressedAccum.toByteArray())
                    val md5Bytes = MessageDigest.getInstance("MD5").digest(inflatedFlashData)
                    enqueueResponse(op, 0L, md5Bytes + byteArrayOf(0, 0))
                }

                Esp32Protocol.CMD_FLASH_DEFL_END -> {
                    enqueueResponse(op, 0L, okStatus())
                }

                else -> error("Unexpected opcode 0x%02X".format(op))
            }
        }

        private fun okStatus(): ByteArray = if (isStub) byteArrayOf(0, 0) else byteArrayOf(0, 0, 0, 0)

        private fun enqueueResponse(op: Int, value: Long, data: ByteArray) {
            val pkt = ByteBuffer.allocate(8 + data.size).order(ByteOrder.LITTLE_ENDIAN)
            pkt.put(Esp32Protocol.DIR_RESPONSE.toByte())
            pkt.put(op.toByte())
            pkt.putShort(data.size.toShort())
            pkt.putInt(value.toInt())
            pkt.put(data)
            enqueueRawSlip(pkt.array())
        }

        private fun enqueueRawSlip(payload: ByteArray) {
            for (b in SlipCodec.encode(payload)) {
                rxQueue.addLast(b)
            }
        }

        private fun decodeSingleSlip(encoded: ByteArray): ByteArray {
            val out = ByteArrayOutputStream()
            var esc = false
            var started = false
            for (b in encoded) {
                if (!started) {
                    if (b == SlipCodec.END) started = true
                    continue
                }
                if (esc) {
                    out.write(if (b == SlipCodec.ESC_END) 0xC0 else 0xDB)
                    esc = false
                } else if (b == SlipCodec.ESC) {
                    esc = true
                } else if (b == SlipCodec.END) {
                    if (out.size() > 0) break
                } else {
                    out.write(b.toInt() and 0xFF)
                }
            }
            return out.toByteArray()
        }

        private fun zlibInflate(compressed: ByteArray): ByteArray {
            val inflater = Inflater()
            inflater.setInput(compressed)
            val out = ByteArrayOutputStream()
            val buf = ByteArray(4096)
            try {
                while (!inflater.finished()) {
                    val count = inflater.inflate(buf)
                    if (count == 0 && inflater.needsInput()) break
                    out.write(buf, 0, count)
                }
            } finally {
                inflater.end()
            }
            return out.toByteArray()
        }
    }
}
