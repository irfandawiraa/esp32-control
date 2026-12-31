package com.iot.esp32flasher.esp

import com.iot.esp32flasher.usb.SerialTransport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.zip.Deflater

data class EspChipInfo(
    val chipName: String,
    val chipMagic: Long,
    val macAddress: String,
    val features: String,
    val flashSizeBytes: Int,
    val flashManufacturer: String
) {
    val flashSizeMb: Int
        get() = flashSizeBytes / (1024 * 1024)
}

data class FlashSegment(
    val name: String,
    val offset: Long,
    val data: ByteArray
)

data class FlashProgress(
    val stage: String,
    val fraction: Float,
    val detail: String = ""
)

class EspFlashException(message: String, cause: Throwable? = null) : IOException(message, cause)

/**
 * Full ESP32-WROOM-32E bootloader + official stub flasher implementation over SerialTransport.
 * Supports auto-reset, chip/MAC/flash-size detection, high-speed baud switching,
 * full erase (ERASE_FLASH), region erase (ERASE_REGION), compressed flashing (FLASH_DEFL),
 * MD5 verification (SPI_FLASH_MD5), and hard reset.
 */
class Esp32Flasher(
    private val transport: SerialTransport,
    private val stub: EspStub,
    private val onLog: (String) -> Unit = {},
    private val onProgress: (FlashProgress) -> Unit = {}
) {
    companion object {
        const val DEFAULT_BAUD = 115200
        const val DEFAULT_TIMEOUT_MS = 3000
        const val SYNC_TIMEOUT_MS = 250
        const val CHIP_ERASE_TIMEOUT_MS = 120_000
        const val WRITE_BLOCK_ATTEMPTS = 3
        const val DEFAULT_FLASH_SIZE_BYTES = 4 * 1024 * 1024 // ESP32-WROOM-32E default 4MB
    }

    private val slipReader = SlipReader(transport)
    private var isStubRunning = false

    suspend fun enterBootloader() {
        onLog("Memasukkan ESP32 ke mode bootloader (DTR/RTS auto-reset)...")
        // Atomic ClassicReset sequence (prevents USB frame jitter between DTR and RTS):
        // 1. Pull EN low while IO0 stays high (DTR=false, RTS=true)
        // 2. Release EN while holding IO0 low (DTR=true, RTS=false)
        // 3. Release IO0 (DTR=false, RTS=false)
        transport.setControlLines(dtr = false, rts = true)
        delay(100)
        transport.setControlLines(dtr = true, rts = false)
        delay(50)
        transport.setControlLines(dtr = false, rts = false)
        delay(50)
        transport.flushInput()
        slipReader.reset()
    }

    /**
     * Triggers an ESP32 RTC Watchdog full RTC+System reset via UART registers.
     * Unlike SW_SYS_RST, RTC_WDT_STG_SEL_RESET_RTC (4) re-samples the GPIO0 strapping pin,
     * allowing the chip to exit bootloader and boot user firmware even on boards where
     * RTS is not wired to EN (manual BOOT button boards).
     */
    private suspend fun triggerRtcWatchdogReset() {
        onLog("Mengirim RTC Watchdog reset ke ESP32...")
        try {
            // Ensure DTR/RTS are deasserted so GPIO0 is HIGH when strapping is re-sampled
            transport.setControlLines(dtr = false, rts = false)
            delay(20)
            writeReg(Esp32Protocol.RTC_CNTL_WDTWPROTECT_REG, Esp32Protocol.RTC_CNTL_WDT_WKEY)
            writeReg(Esp32Protocol.RTC_CNTL_WDTCONFIG1_REG, 2000L) // ~13 ms timeout at 150 kHz RTC clk
            writeReg(Esp32Protocol.RTC_CNTL_WDTCONFIG0_REG, Esp32Protocol.RTC_CNTL_WDT_RESET_RTC_CONFIG)
            writeReg(Esp32Protocol.RTC_CNTL_WDTFEED_REG, Esp32Protocol.RTC_CNTL_WDT_FEED_BIT)
            writeReg(Esp32Protocol.RTC_CNTL_WDTWPROTECT_REG, 0L)
            delay(120)
        } catch (_: Exception) {
            // Expected if the watchdog fires immediately before sending the last ACK
        }
    }

    suspend fun hardReset() {
        onLog("Merestart ESP32...")
        // 1. If bootloader/stub is still reachable, arm RTC Watchdog full reset first so boards
        //    without working RTS->EN auto-reset still reboot cleanly into normal firmware.
        if (isStubRunning) {
            triggerRtcWatchdogReset()
        }

        // 2. Restore UART baudrate back to standard 115200 bps
        if (transport.currentBaudRate != DEFAULT_BAUD) {
            try {
                transport.setParameters(DEFAULT_BAUD)
            } catch (_: Exception) {
            }
        }

        // 3. Also perform atomic RTS->EN hard reset pulse (200 ms hold for boards with EN capacitors)
        transport.setControlLines(dtr = false, rts = true)
        delay(200)
        transport.setControlLines(dtr = false, rts = false)
        delay(150)
        transport.flushInput()
        slipReader.reset()
        isStubRunning = false
    }

    suspend fun connectAndLoadStub(targetBaudRate: Int = 460800): EspChipInfo {
        currentCoroutineContext().ensureActive()
        isStubRunning = false
        transport.setParameters(DEFAULT_BAUD)
        transport.flushInput()
        slipReader.reset()

        onProgress(FlashProgress("Menghubungkan ke ESP32...", 0.05f, "Sinkronisasi ROM bootloader"))
        syncWithRetries()

        onProgress(FlashProgress("Mendeteksi chip ESP32...", 0.12f))
        val magic = readReg(Esp32Protocol.CHIP_DETECT_MAGIC_REG_ADDR)
        val chipName = if (magic == Esp32Protocol.ESP32_CHIP_MAGIC) {
            "ESP32 (WROOM-32E compatible)"
        } else {
            "ESP32 Family (magic=0x%08X)".format(magic)
        }
        val mac = readMacAddress()
        val features = readChipFeatures()
        onLog("Chip terdeteksi: $chipName")
        onLog("MAC Address: $mac | Fitur: $features")

        // Attach default SPI flash pins before stub / flash detection
        spiAttach()

        onProgress(FlashProgress("Mengunggah Stub Flasher...", 0.20f))
        uploadAndRunStub()

        if (targetBaudRate != DEFAULT_BAUD) {
            onProgress(FlashProgress("Menaikkan baudrate ke $targetBaudRate...", 0.28f))
            changeBaudRate(targetBaudRate)
        }

        // Detect actual SPI flash size (4MB / 8MB / 16MB on WROOM-32E modules)
        val (flashSize, manufacturer) = detectFlashSize()
        onLog("SPI Flash: ${flashSize / (1024 * 1024)} MB ($manufacturer)")
        setSpiFlashParams(flashSize)

        return EspChipInfo(
            chipName = chipName,
            chipMagic = magic,
            macAddress = mac,
            features = features,
            flashSizeBytes = flashSize,
            flashManufacturer = manufacturer
        )
    }

    suspend fun detectChipOnly(): EspChipInfo {
        val info = connectAndLoadStub(DEFAULT_BAUD)
        hardReset()
        onProgress(FlashProgress("Deteksi selesai", 1f, "${info.chipName} (${info.flashSizeMb} MB)"))
        return info
    }

    suspend fun eraseAllFlash(baudRate: Int = 460800): EspChipInfo {
        val startTime = System.currentTimeMillis()
        val info = connectAndLoadStub(baudRate)

        onProgress(FlashProgress("Menghapus seluruh flash (${info.flashSizeMb} MB)...", 0.45f, "Tunggu 5–20 detik"))
        onLog("Menjalankan ERASE_FLASH (menghapus seluruh isi flash)...")
        checkCommand(
            description = "erase flash",
            op = Esp32Protocol.CMD_ERASE_FLASH,
            timeoutMs = CHIP_ERASE_TIMEOUT_MS
        )

        val elapsedSec = (System.currentTimeMillis() - startTime) / 1000.0
        onLog("Erase flash selesai dalam %.2f detik.".format(elapsedSec))
        hardReset()
        onProgress(FlashProgress("Erase flash selesai!", 1f, "Selesai dalam %.1f detik".format(elapsedSec)))
        return info
    }

    suspend fun eraseRegion(offset: Long, size: Long, baudRate: Int = 460800): EspChipInfo {
        if (offset % Esp32Protocol.FLASH_SECTOR_SIZE != 0L || size % Esp32Protocol.FLASH_SECTOR_SIZE != 0L || size <= 0) {
            throw EspFlashException("Offset dan ukuran erase region harus kelipatan 4096 byte (0x1000).")
        }
        val info = connectAndLoadStub(baudRate)
        onProgress(
            FlashProgress(
                "Menghapus region 0x%X (%d KB)...".format(offset, size / 1024),
                0.5f
            )
        )
        onLog("Menjalankan ERASE_REGION offset=0x%X size=%d byte...".format(offset, size))
        val timeoutMs = maxOf(10_000, ((size / (1024 * 1024.0)) * 30_000).toInt() + 10_000)
        checkCommand(
            description = "erase region",
            op = Esp32Protocol.CMD_ERASE_REGION,
            data = Esp32Protocol.packUInt32LE(offset, size),
            timeoutMs = timeoutMs
        )
        onLog("Erase region selesai.")
        hardReset()
        onProgress(FlashProgress("Erase region selesai!", 1f))
        return info
    }

    suspend fun flashFirmware(
        segments: List<FlashSegment>,
        baudRate: Int = 460800,
        eraseBeforeFlash: Boolean = false,
        verifyMd5: Boolean = true,
        rebootAfter: Boolean = true
    ): EspChipInfo {
        if (segments.isEmpty()) {
            throw EspFlashException("Tidak ada file firmware yang dipilih untuk di-flash.")
        }
        val totalStart = System.currentTimeMillis()
        val info = connectAndLoadStub(baudRate)

        if (eraseBeforeFlash) {
            onProgress(FlashProgress("Menghapus seluruh flash sebelum install...", 0.30f, "ERASE_FLASH"))
            onLog("Menghapus seluruh flash sebelum menulis firmware...")
            checkCommand(
                description = "erase flash before write",
                op = Esp32Protocol.CMD_ERASE_FLASH,
                timeoutMs = CHIP_ERASE_TIMEOUT_MS
            )
            onLog("Flash bersih.")
        }

        val totalUncompressed = segments.sumOf { it.data.size.toLong() }.coerceAtLeast(1L)
        var writtenUncompressedSoFar = 0L
        val baseProgress = if (eraseBeforeFlash) 0.35f else 0.30f
        val writeSpan = 0.62f

        for ((index, seg) in segments.withIndex()) {
            currentCoroutineContext().ensureActive()
            if (seg.data.isEmpty()) continue
            if (seg.offset + seg.data.size > info.flashSizeBytes) {
                throw EspFlashException(
                    "Firmware '${seg.name}' (offset 0x%X + %d byte) melebihi kapasitas flash %d MB."
                        .format(seg.offset, seg.data.size, info.flashSizeMb)
                )
            }

            onLog(
                "Menyiapkan segmen [${index + 1}/${segments.size}] '${seg.name}' " +
                    "(${seg.data.size} byte) ke offset 0x%X...".format(seg.offset)
            )
            val compressed = zlibCompress(seg.data)
            val blockSize = Esp32Protocol.STUB_FLASH_WRITE_SIZE
            val numBlocks = (compressed.size + blockSize - 1) / blockSize
            onLog("Kompresi zlib: ${seg.data.size} -> ${compressed.size} byte ($numBlocks blok)")

            // Stub FLASH_DEFL_BEGIN expects 5 uint32s: [uncompressed_size, num_blocks, block_size, offset, encrypted=0]
            val beginParams = Esp32Protocol.packUInt32LE(
                seg.data.size.toLong(),
                numBlocks.toLong(),
                blockSize.toLong(),
                seg.offset,
                0L
            )
            checkCommand(
                description = "flash_defl_begin",
                op = Esp32Protocol.CMD_FLASH_DEFL_BEGIN,
                data = beginParams,
                timeoutMs = 15_000
            )

            val segStartTime = System.currentTimeMillis()
            for (seq in 0 until numBlocks) {
                currentCoroutineContext().ensureActive()
                val from = seq * blockSize
                val to = minOf(from + blockSize, compressed.size)
                val block = compressed.copyOfRange(from, to)
                writeDeflatedBlock(block, seq)

                val segFraction = (seq + 1).toFloat() / numBlocks.toFloat()
                val overallBytes = writtenUncompressedSoFar + (seg.data.size * segFraction).toLong()
                val overallFraction = baseProgress + writeSpan * (overallBytes.toFloat() / totalUncompressed.toFloat())
                val elapsedSec = ((System.currentTimeMillis() - segStartTime) / 1000.0).coerceAtLeast(0.05)
                val kbps = ((seg.data.size * segFraction) / 1024.0) / elapsedSec

                onProgress(
                    FlashProgress(
                        stage = "Flashing ${seg.name} (${(segFraction * 100).toInt()}%)",
                        fraction = overallFraction.coerceIn(0f, 0.95f),
                        detail = "Blok ${seq + 1}/$numBlocks • %.1f KB/s • offset 0x%X".format(kbps, seg.offset)
                    )
                )
            }

            writtenUncompressedSoFar += seg.data.size

            if (verifyMd5) {
                onProgress(
                    FlashProgress(
                        stage = "Verifikasi MD5 ${seg.name}...",
                        fraction = (baseProgress + writeSpan * (writtenUncompressedSoFar.toFloat() / totalUncompressed.toFloat())).coerceAtMost(0.96f)
                    )
                )
                val expectedMd5 = md5Hex(seg.data)
                val deviceMd5 = readFlashMd5(seg.offset, seg.data.size.toLong())
                if (!expectedMd5.equals(deviceMd5, ignoreCase = true)) {
                    throw EspFlashException(
                        "Verifikasi MD5 GAGAL untuk '${seg.name}'! Expected=$expectedMd5, Device=$deviceMd5"
                    )
                }
                onLog("MD5 cocok: $deviceMd5")
            }
        }

        // Finish compressed flash mode (stay in stub, then perform clean RTS hard reset)
        checkCommand(
            description = "flash_defl_end",
            op = Esp32Protocol.CMD_FLASH_DEFL_END,
            data = Esp32Protocol.packUInt32LE(1L), // 1 = stay in bootloader, 0 = reboot
            timeoutMs = DEFAULT_TIMEOUT_MS
        )

        if (rebootAfter) {
            onProgress(FlashProgress("Merestart ESP32...", 0.98f))
            hardReset()
        }

        val totalSec = (System.currentTimeMillis() - totalStart) / 1000.0
        onLog("Flashing selesai sukses dalam %.2f detik!".format(totalSec))
        onProgress(FlashProgress("Install firmware selesai!", 1f, "Sukses dalam %.1f detik".format(totalSec)))
        return info
    }

    private suspend fun syncWithRetries() {
        var lastError: Exception? = null
        for (attempt in 1..10) {
            currentCoroutineContext().ensureActive()
            if (attempt == 1 || attempt == 4 || attempt == 7) {
                enterBootloader()
            }
            try {
                onLog("Mencoba sync bootloader (percobaan $attempt/10)...")
                syncOnce()
                onLog("Terhubung ke ESP32 ROM bootloader!")
                return
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                delay(120)
            }
        }
        throw EspFlashException(
            "Gagal terhubung ke bootloader ESP32 setelah 10 percobaan. " +
                "Coba tahan tombol BOOT pada board ESP32-WROOM-32E saat menekan Flash/Erase.",
            lastError
        )
    }

    private fun syncOnce() {
        transport.flushInput()
        slipReader.reset()
        command(
            op = Esp32Protocol.CMD_SYNC,
            data = Esp32Protocol.buildSyncPayload(),
            timeoutMs = SYNC_TIMEOUT_MS
        )
        // ESP32 sends up to 7 additional sync responses; drain them cleanly
        repeat(7) {
            try {
                slipReader.readPacket(60)
            } catch (_: SlipTimeoutException) {
                return
            }
        }
    }

    private suspend fun uploadAndRunStub() {
        onLog("Mengunggah stub flasher (text=${stub.text.size} B, data=${stub.data.size} B)...")
        uploadRamSegment(stub.text, stub.textStart)
        if (stub.data.isNotEmpty()) {
            uploadRamSegment(stub.data, stub.dataStart)
        }

        onLog("Menjalankan stub flasher (entry=0x%08X)...".format(stub.entry))
        // MEM_END: [executeFlag (0=execute, 1=do not execute), entryAddress]
        try {
            checkCommand(
                description = "mem_end (run stub)",
                op = Esp32Protocol.CMD_MEM_END,
                data = Esp32Protocol.packUInt32LE(0L, stub.entry),
                timeoutMs = 500
            )
        } catch (_: SlipTimeoutException) {
            // ROM bootloader may jump to stub immediately before sending MEM_END reply
        }

        // Wait for stub greeting packet "OHAI"
        val greetingDeadline = System.currentTimeMillis() + 3000
        var gotGreeting = false
        while (System.currentTimeMillis() < greetingDeadline) {
            currentCoroutineContext().ensureActive()
            val pkt = slipReader.readPacket(1500)
            if (pkt.contentEquals("OHAI".toByteArray(Charsets.US_ASCII))) {
                gotGreeting = true
                break
            }
        }
        if (!gotGreeting) {
            throw EspFlashException("Stub flasher tidak merespons (tidak menerima paket OHAI).")
        }
        isStubRunning = true
        onLog("Stub flasher aktif!")
    }

    private suspend fun uploadRamSegment(segment: ByteArray, loadAddr: Long) {
        val blockSize = Esp32Protocol.ESP_RAM_BLOCK
        val blocks = (segment.size + blockSize - 1) / blockSize
        checkCommand(
            description = "mem_begin",
            op = Esp32Protocol.CMD_MEM_BEGIN,
            data = Esp32Protocol.packUInt32LE(
                segment.size.toLong(),
                blocks.toLong(),
                blockSize.toLong(),
                loadAddr
            )
        )
        for (seq in 0 until blocks) {
            currentCoroutineContext().ensureActive()
            val from = seq * blockSize
            val to = minOf(from + blockSize, segment.size)
            val chunk = segment.copyOfRange(from, to)
            val header = Esp32Protocol.packUInt32LE(chunk.size.toLong(), seq.toLong(), 0L, 0L)
            checkCommand(
                description = "mem_data #$seq",
                op = Esp32Protocol.CMD_MEM_DATA,
                data = header + chunk,
                chk = Esp32Protocol.checksum(chunk)
            )
        }
    }

    private suspend fun changeBaudRate(newBaud: Int) {
        val oldBaud = if (isStubRunning) transport.currentBaudRate.toLong() else 0L
        checkCommand(
            description = "change baudrate to $newBaud",
            op = Esp32Protocol.CMD_CHANGE_BAUDRATE,
            data = Esp32Protocol.packUInt32LE(newBaud.toLong(), oldBaud)
        )
        transport.setParameters(newBaud)
        delay(60)
        transport.flushInput()
        slipReader.reset()
        onLog("Baudrate diubah ke $newBaud bps.")
    }

    private fun spiAttach() {
        // 8 zero bytes = use default ESP32 SPI flash pins
        checkCommand(
            description = "spi_attach",
            op = Esp32Protocol.CMD_SPI_ATTACH,
            data = Esp32Protocol.packUInt32LE(0L, 0L)
        )
    }

    private fun setSpiFlashParams(totalSizeBytes: Int) {
        checkCommand(
            description = "spi_set_params",
            op = Esp32Protocol.CMD_SPI_SET_PARAMS,
            data = Esp32Protocol.packUInt32LE(
                0L, // fl_id
                totalSizeBytes.toLong(),
                64L * 1024L, // block_size
                4L * 1024L,  // sector_size
                256L,        // page_size
                0xFFFFL      // status_mask
            )
        )
    }

    private fun detectFlashSize(): Pair<Int, String> {
        return try {
            val jedecId = runSpiFlashRdid()
            val detected = Esp32Protocol.flashSizeFromJedecId(jedecId)
            val mfg = Esp32Protocol.manufacturerNameFromJedecId(jedecId)
            if (detected != null) {
                detected to mfg
            } else {
                DEFAULT_FLASH_SIZE_BYTES to "$mfg (default 4MB)"
            }
        } catch (e: Exception) {
            onLog("Deteksi ukuran flash otomatis dilewati (${e.message}), memakai default 4 MB.")
            DEFAULT_FLASH_SIZE_BYTES to "Default 4MB"
        }
    }

    /**
     * Reads 24-bit JEDEC SPI Flash ID (command 0x9F) via ESP32 SPI0 registers,
     * matching esptool's run_spiflash_command(0x9F, b"", 24).
     */
    private fun runSpiFlashRdid(): Long {
        val oldSpiUsr = readReg(Esp32Protocol.SPI_USR_REG)
        val oldSpiUsr2 = readReg(Esp32Protocol.SPI_USR2_REG)
        try {
            writeReg(Esp32Protocol.SPI_MISO_DLEN_REG, 23L) // 24 bits - 1
            writeReg(Esp32Protocol.SPI_USR_REG, Esp32Protocol.SPI_USR_COMMAND or Esp32Protocol.SPI_USR_MISO)
            writeReg(Esp32Protocol.SPI_USR2_REG, (7L shl 28) or 0x9FL) // 8-bit command 0x9F
            writeReg(Esp32Protocol.SPI_W0_REG, 0L)
            writeReg(Esp32Protocol.SPI_CMD_REG, Esp32Protocol.SPI_USR_BIT)

            val deadline = System.currentTimeMillis() + 1000
            while (System.currentTimeMillis() < deadline) {
                val cmdStatus = readReg(Esp32Protocol.SPI_CMD_REG)
                if ((cmdStatus and Esp32Protocol.SPI_USR_BIT) == 0L) {
                    break
                }
            }
            return readReg(Esp32Protocol.SPI_W0_REG) and 0xFFFFFFL
        } finally {
            writeReg(Esp32Protocol.SPI_USR_REG, oldSpiUsr)
            writeReg(Esp32Protocol.SPI_USR2_REG, oldSpiUsr2)
        }
    }

    private fun readReg(addr: Long): Long {
        val resp = checkCommand(
            description = "read_reg 0x%08X".format(addr),
            op = Esp32Protocol.CMD_READ_REG,
            data = Esp32Protocol.packUInt32LE(addr)
        )
        return resp.value
    }

    private fun writeReg(addr: Long, value: Long, mask: Long = 0xFFFFFFFFL, delayUs: Long = 0L) {
        checkCommand(
            description = "write_reg 0x%08X".format(addr),
            op = Esp32Protocol.CMD_WRITE_REG,
            data = Esp32Protocol.packUInt32LE(addr, value, mask, delayUs)
        )
    }

    private fun readMacAddress(): String {
        val word2 = readReg(Esp32Protocol.EFUSE_RD_REG_BASE + 8L)
        val word1 = readReg(Esp32Protocol.EFUSE_RD_REG_BASE + 4L)
        val b0 = (word2 ushr 8) and 0xFF
        val b1 = word2 and 0xFF
        val b2 = (word1 ushr 24) and 0xFF
        val b3 = (word1 ushr 16) and 0xFF
        val b4 = (word1 ushr 8) and 0xFF
        val b5 = word1 and 0xFF
        return "%02X:%02X:%02X:%02X:%02X:%02X".format(b0, b1, b2, b3, b4, b5)
    }

    private fun readChipFeatures(): String {
        val word3 = readReg(Esp32Protocol.EFUSE_RD_REG_BASE + 12L)
        val list = mutableListOf("Wi-Fi")
        if ((word3 and (1L shl 1)) == 0L) list.add("BT")
        if ((word3 and 1L) != 0L) list.add("Single Core") else list.add("Dual Core")
        if ((word3 and (1L shl 13)) != 0L) {
            list.add(if ((word3 and (1L shl 12)) != 0L) "160MHz" else "240MHz")
        }
        return list.joinToString(", ")
    }

    private fun writeDeflatedBlock(block: ByteArray, seq: Int) {
        var lastError: Exception? = null
        val header = Esp32Protocol.packUInt32LE(block.size.toLong(), seq.toLong(), 0L, 0L)
        val payload = header + block
        val chk = Esp32Protocol.checksum(block)

        repeat(WRITE_BLOCK_ATTEMPTS) { attempt ->
            try {
                checkCommand(
                    description = "flash_defl_data seq=$seq",
                    op = Esp32Protocol.CMD_FLASH_DEFL_DATA,
                    data = payload,
                    chk = chk,
                    timeoutMs = 10_000
                )
                return
            } catch (e: Exception) {
                lastError = e
                onLog("Retry blok #$seq (${attempt + 1}/$WRITE_BLOCK_ATTEMPTS): ${e.message}")
            }
        }
        throw EspFlashException("Gagal menulis blok #$seq setelah $WRITE_BLOCK_ATTEMPTS percobaan", lastError)
    }

    private fun readFlashMd5(offset: Long, size: Long): String {
        val respLen = if (isStubRunning) 16 else 32
        val timeoutMs = maxOf(5000, ((size / (1024 * 1024.0)) * 8000).toInt() + 5000)
        val resp = checkCommand(
            description = "spi_flash_md5",
            op = Esp32Protocol.CMD_SPI_FLASH_MD5,
            data = Esp32Protocol.packUInt32LE(offset, size, 0L, 0L),
            respDataLen = respLen,
            timeoutMs = timeoutMs
        )
        return if (isStubRunning) {
            resp.data.copyOfRange(0, 16).joinToString("") { "%02x".format(it.toInt() and 0xFF) }
        } else {
            String(resp.data, 0, 32, Charsets.US_ASCII).lowercase()
        }
    }

    private fun command(
        op: Int,
        data: ByteArray = ByteArray(0),
        chk: Int = 0,
        timeoutMs: Int = DEFAULT_TIMEOUT_MS
    ): Esp32Protocol.ResponsePacket {
        val packet = Esp32Protocol.buildCommandPacket(op, data, chk)
        transport.write(SlipCodec.encode(packet), timeoutMs)

        val deadline = System.currentTimeMillis() + timeoutMs
        for (attempt in 0 until 100) {
            val remaining = (deadline - System.currentTimeMillis()).toInt()
            if (remaining <= 0) {
                throw SlipTimeoutException("Timeout menunggu respons command 0x%02X".format(op))
            }
            val raw = slipReader.readPacket(remaining)
            if (raw.size < 8) continue
            val resp = Esp32Protocol.parseResponse(raw)
            if (resp.direction == Esp32Protocol.DIR_RESPONSE && resp.op == op) {
                return resp
            }
        }
        throw EspFlashException("Tidak menerima respons cocok untuk command 0x%02X".format(op))
    }

    private fun checkCommand(
        description: String,
        op: Int,
        data: ByteArray = ByteArray(0),
        chk: Int = 0,
        respDataLen: Int = 0,
        timeoutMs: Int = DEFAULT_TIMEOUT_MS
    ): Esp32Protocol.ResponsePacket {
        val resp = command(op, data, chk, timeoutMs)
        val statusBytesLen = 2
        if (resp.data.size < respDataLen + statusBytesLen) {
            if (resp.data.size >= 2 && resp.data[0].toInt() != 0) {
                val errCode = resp.data[1].toInt() and 0xFF
                throw EspFlashException("Gagal $description: ${Esp32Protocol.describeErrorCode(errCode)}")
            }
            throw EspFlashException(
                "Gagal $description: respons status terlalu pendek (${resp.data.size} byte)"
            )
        }
        val statusFlag = resp.data[respDataLen].toInt() and 0xFF
        val statusError = resp.data[respDataLen + 1].toInt() and 0xFF
        if (statusFlag != 0) {
            throw EspFlashException("Gagal $description: ${Esp32Protocol.describeErrorCode(statusError)}")
        }
        return resp
    }

    private fun zlibCompress(input: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.BEST_COMPRESSION)
        deflater.setInput(input)
        deflater.finish()
        val out = ByteArrayOutputStream(input.size)
        val buf = ByteArray(8192)
        try {
            while (!deflater.finished()) {
                val count = deflater.deflate(buf)
                if (count > 0) out.write(buf, 0, count)
            }
        } finally {
            deflater.end()
        }
        return out.toByteArray()
    }

    private fun md5Hex(data: ByteArray): String {
        val digest = MessageDigest.getInstance("MD5").digest(data)
        return digest.joinToString("") { "%02x".format(it.toInt() and 0xFF) }
    }
}
