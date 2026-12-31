package com.iot.esp32flasher.esp

import java.nio.ByteBuffer
import java.nio.ByteOrder

object Esp32Protocol {
    // Standard ROM & Stub opcodes (verified against espressif/esptool)
    const val CMD_FLASH_BEGIN = 0x02
    const val CMD_FLASH_DATA = 0x03
    const val CMD_FLASH_END = 0x04
    const val CMD_MEM_BEGIN = 0x05
    const val CMD_MEM_END = 0x06
    const val CMD_MEM_DATA = 0x07
    const val CMD_SYNC = 0x08
    const val CMD_WRITE_REG = 0x09
    const val CMD_READ_REG = 0x0A
    const val CMD_SPI_SET_PARAMS = 0x0B
    const val CMD_SPI_ATTACH = 0x0D
    const val CMD_CHANGE_BAUDRATE = 0x0F
    const val CMD_FLASH_DEFL_BEGIN = 0x10
    const val CMD_FLASH_DEFL_DATA = 0x11
    const val CMD_FLASH_DEFL_END = 0x12
    const val CMD_SPI_FLASH_MD5 = 0x13

    // Stub-only opcodes
    const val CMD_ERASE_FLASH = 0xD0
    const val CMD_ERASE_REGION = 0xD1

    const val DIR_REQUEST = 0x00
    const val DIR_RESPONSE = 0x01

    const val CHECKSUM_MAGIC = 0xEF
    const val ESP_RAM_BLOCK = 0x1800
    const val STUB_FLASH_WRITE_SIZE = 0x4000
    const val ROM_FLASH_WRITE_SIZE = 0x400
    const val FLASH_SECTOR_SIZE = 4096

    // ESP32-WROOM-32E hardware registers
    const val CHIP_DETECT_MAGIC_REG_ADDR = 0x40001000L
    const val ESP32_CHIP_MAGIC = 0x00F01D83L
    const val EFUSE_RD_REG_BASE = 0x3FF5A000L

    // ESP32 SPI peripheral registers for JEDEC Flash ID detection
    const val SPI_REG_BASE = 0x3FF42000L
    const val SPI_CMD_REG = SPI_REG_BASE + 0x00L
    const val SPI_USR_REG = SPI_REG_BASE + 0x1CL
    const val SPI_USR1_REG = SPI_REG_BASE + 0x20L
    const val SPI_USR2_REG = SPI_REG_BASE + 0x24L
    const val SPI_MOSI_DLEN_REG = SPI_REG_BASE + 0x28L
    const val SPI_MISO_DLEN_REG = SPI_REG_BASE + 0x2CL
    const val SPI_W0_REG = SPI_REG_BASE + 0x80L

    // ESP32 RTC Watchdog registers (from ESP-IDF soc/esp32/register/soc/rtc_cntl_reg.h)
    // RTC_WDT_STG_SEL_RESET_RTC (4) triggers a full RTC+digital reset that re-samples GPIO0!
    const val RTC_CNTL_BASE = 0x3FF48000L
    const val RTC_CNTL_WDTCONFIG0_REG = RTC_CNTL_BASE + 0x8CL
    const val RTC_CNTL_WDTCONFIG1_REG = RTC_CNTL_BASE + 0x90L
    const val RTC_CNTL_WDTFEED_REG = RTC_CNTL_BASE + 0xA0L
    const val RTC_CNTL_WDTWPROTECT_REG = RTC_CNTL_BASE + 0xA4L
    const val RTC_CNTL_WDT_WKEY = 0x50D83AA1L
    const val RTC_CNTL_WDT_FEED_BIT = 1L shl 31
    // WDT_EN (bit 31) | STG0=RESET_RTC (4 << 28) | CPU_RST_LEN (7 << 14) | SYS_RST_LEN (7 << 11)
    // | PROCPU_RESET_EN (bit 9) | APPCPU_RESET_EN (bit 8)
    const val RTC_CNTL_WDT_RESET_RTC_CONFIG = 0xC001FB00L

    const val SPI_USR_BIT = 1L shl 18
    const val SPI_USR_COMMAND = 1L shl 31
    const val SPI_USR_MISO = 1L shl 28
    const val SPI_USR_MOSI = 1L shl 27

    fun checksum(data: ByteArray, initial: Int = CHECKSUM_MAGIC): Int {
        var state = initial and 0xFF
        for (b in data) {
            state = state xor (b.toInt() and 0xFF)
        }
        return state and 0xFF
    }

    fun buildCommandPacket(op: Int, data: ByteArray = ByteArray(0), chk: Int = 0): ByteArray {
        val buf = ByteBuffer.allocate(8 + data.size).order(ByteOrder.LITTLE_ENDIAN)
        buf.put(DIR_REQUEST.toByte())
        buf.put(op.toByte())
        buf.putShort(data.size.toShort())
        buf.putInt(chk)
        buf.put(data)
        return buf.array()
    }

    fun packUInt32LE(vararg values: Long): ByteArray {
        val buf = ByteBuffer.allocate(values.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (v in values) {
            buf.putInt(v.toInt())
        }
        return buf.array()
    }

    fun buildSyncPayload(): ByteArray {
        val payload = ByteArray(36)
        payload[0] = 0x07
        payload[1] = 0x07
        payload[2] = 0x12
        payload[3] = 0x20
        for (i in 4 until 36) {
            payload[i] = 0x55
        }
        return payload
    }

    data class ResponsePacket(
        val direction: Int,
        val op: Int,
        val size: Int,
        val value: Long,
        val data: ByteArray
    )

    fun parseResponse(raw: ByteArray): ResponsePacket {
        if (raw.size < 8) {
            throw SlipProtocolException("Paket respons terlalu pendek (${raw.size} byte)")
        }
        val buf = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)
        val direction = buf.get().toInt() and 0xFF
        val op = buf.get().toInt() and 0xFF
        val size = buf.short.toInt() and 0xFFFF
        val value = buf.int.toLong() and 0xFFFFFFFFL
        val data = raw.copyOfRange(8, raw.size)
        return ResponsePacket(direction, op, size, value, data)
    }

    fun describeErrorCode(code: Int): String = when (code and 0xFF) {
        0x05 -> "Received message is invalid (0x05)"
        0x06 -> "Failed to act on received message (0x06)"
        0x07 -> "Invalid CRC in message (0x07)"
        0x08 -> "Flash write error (0x08)"
        0x09 -> "Flash read error (0x09)"
        0x0A -> "Flash read length error (0x0A)"
        0x0B -> "Deflate / zlib error (0x0B)"
        0xC0 -> "Bad data length (0xC0)"
        0xC1 -> "Bad data checksum (0xC1)"
        0xC2 -> "Bad blocksize (0xC2)"
        0xC3 -> "Invalid command (0xC3)"
        0xC4 -> "Failed SPI operation (0xC4)"
        0xC5 -> "Failed SPI unlock (0xC5)"
        0xC6 -> "Not in flash mode (0xC6)"
        0xC7 -> "Inflate error (0xC7)"
        0xC8 -> "Not enough data (0xC8)"
        0xC9 -> "Too much data (0xC9)"
        0xFF -> "Command not implemented (0xFF)"
        else -> "Error code 0x%02X".format(code and 0xFF)
    }

    fun flashSizeFromJedecId(jedecId: Long): Int? {
        // SPI RDID returns [manufacturer, memory_type, capacity_code] in little-endian W0 register:
        // byte 0 = manufacturer, byte 1 = type, byte 2 = capacity (e.g. 0x16 -> 2^22 = 4MB)
        val sizeCode = ((jedecId ushr 16) and 0xFF).toInt()
        return when (sizeCode) {
            0x14 -> 1 * 1024 * 1024
            0x15 -> 2 * 1024 * 1024
            0x16 -> 4 * 1024 * 1024
            0x17 -> 8 * 1024 * 1024
            0x18 -> 16 * 1024 * 1024
            0x19 -> 32 * 1024 * 1024
            else -> null
        }
    }

    fun manufacturerNameFromJedecId(jedecId: Long): String {
        return when ((jedecId and 0xFF).toInt()) {
            0x20 -> "XMC / Micron"
            0x5E -> "Zbit"
            0x68 -> "Boya"
            0x85 -> "Puya"
            0xC8 -> "GigaDevice"
            0xEF -> "Winbond"
            0xC2 -> "Macronix"
            0xE0 -> "BergMicro"
            0xA1 -> "Fudan"
            else -> "0x%02X".format((jedecId and 0xFF).toInt())
        }
    }
}
