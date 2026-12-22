package com.iot.esp32flasher

import com.iot.esp32flasher.firmware.FirmwareRepository
import com.iot.esp32flasher.firmware.OffsetPresets
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class FirmwareRepositoryTest {

    @Test
    fun parseOffsetsHandlesHexAndDecimal() {
        assertEquals(0L, OffsetPresets.parseOffset("0x0"))
        assertEquals(0x1000L, OffsetPresets.parseOffset("0x1000"))
        assertEquals(0x10000L, OffsetPresets.parseOffset("0x10000"))
        assertEquals(65536L, OffsetPresets.parseOffset("65536"))
        assertNull(OffsetPresets.parseOffset("invalid"))
        assertNull(OffsetPresets.parseOffset(""))
    }

    @Test
    fun downloadPersistUpdateOffsetAndDeleteFirmware() = runTest {
        val tempDir = Files.createTempDirectory("fw_repo_test").toFile()
        val expectedBytes = "ESP32_FIRMWARE_BINARY_TEST_CONTENT".toByteArray()

        val fakeHttpClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(expectedBytes.toResponseBody("application/octet-stream".toMediaType()))
                    .build()
            }
            .build()

        val repo = FirmwareRepository(tempDir, fakeHttpClient)
        val saved = repo.downloadFirmware(
            url = "https://example.com/releases/v1.2/sensor_wroom32e.bin",
            displayName = "",
            flashOffset = 0x10000L
        )

        assertEquals("sensor_wroom32e.bin", saved.name)
        assertEquals(expectedBytes.size.toLong(), saved.sizeBytes)
        assertEquals("0x10000", saved.offsetHex)
        assertArrayEquals(expectedBytes, repo.readFirmwareBytes(saved))

        // Update offset to merged 0x0
        val updated = repo.updateOffset(saved.id, 0x0L)
        assertEquals(1, updated.size)
        assertEquals(0x0L, updated.first().flashOffset)

        // Delete removes both index entry and binary file
        val afterDelete = repo.deleteFirmware(saved.id)
        assertTrue(afterDelete.isEmpty())
        tempDir.deleteRecursively()
    }
}
