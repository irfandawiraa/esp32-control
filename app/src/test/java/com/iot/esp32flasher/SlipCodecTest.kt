package com.iot.esp32flasher

import com.iot.esp32flasher.esp.Esp32Protocol
import com.iot.esp32flasher.esp.SlipCodec
import com.iot.esp32flasher.esp.SlipReader
import com.iot.esp32flasher.usb.SerialTransport
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayOutputStream

class SlipCodecTest {

    @Test
    fun encodeAndDecodeSpecialBytes() {
        val original = byteArrayOf(
            0x00, 0xC0.toByte(), 0xDB.toByte(), 0x01, 0xDC.toByte(), 0xDD.toByte(), 0xFF.toByte()
        )
        val encoded = SlipCodec.encode(original)

        // Prepend boot log garbage + two back-to-back SLIP packets
        val stream = ByteArrayOutputStream().apply {
            write("ets Jul 29 2019 12:21:46\r\n".toByteArray())
            write(encoded)
            write(SlipCodec.encode("OHAI".toByteArray()))
        }.toByteArray()

        val transport = ByteArrayReadTransport(stream)
        val reader = SlipReader(transport)

        val first = reader.readPacket(1000)
        val second = reader.readPacket(1000)

        assertArrayEquals(original, first)
        assertArrayEquals("OHAI".toByteArray(), second)
    }

    @Test
    fun checksumMatchesEsptoolXorWith0xEF() {
        val data = byteArrayOf(0x01, 0x02, 0x03, 0x04)
        // 0xEF ^ 1 ^ 2 ^ 3 ^ 4 = 0xEB
        assertEquals(0xEB, Esp32Protocol.checksum(data))
    }

    @Test
    fun jedecFlashSizeDecoding() {
        // Winbond 4MB: manufacturer 0xEF, type 0x40, capacity 0x16
        val winbond4Mb = 0x001640EFL
        assertEquals(4 * 1024 * 1024, Esp32Protocol.flashSizeFromJedecId(winbond4Mb))
        assertEquals("Winbond", Esp32Protocol.manufacturerNameFromJedecId(winbond4Mb))

        // GigaDevice 16MB: manufacturer 0xC8, type 0x40, capacity 0x18
        val gd16Mb = 0x001840C8L
        assertEquals(16 * 1024 * 1024, Esp32Protocol.flashSizeFromJedecId(gd16Mb))
        assertEquals("GigaDevice", Esp32Protocol.manufacturerNameFromJedecId(gd16Mb))
    }

    private class ByteArrayReadTransport(private val bytes: ByteArray) : SerialTransport {
        private var pos = 0
        override val currentBaudRate: Int = 115200
        override fun setParameters(baudRate: Int, dataBits: Int, stopBits: Int, parity: Int) = Unit
        override fun setDtr(value: Boolean) = Unit
        override fun setRts(value: Boolean) = Unit
        override fun write(data: ByteArray, timeoutMs: Int) = Unit
        override fun read(buffer: ByteArray, timeoutMs: Int): Int {
            if (pos >= bytes.size) return 0
            val count = minOf(buffer.size, 7, bytes.size - pos)
            System.arraycopy(bytes, pos, buffer, 0, count)
            pos += count
            return count
        }
        override fun flushInput() = Unit
        override fun close() = Unit
    }
}
