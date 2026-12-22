package com.iot.esp32flasher.firmware

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Downloads ESP32 firmware .bin files from HTTP/HTTPS URLs and persists them inside
 * app-private storage (context.filesDir/firmwares) with JSON metadata.
 */
class FirmwareRepository(
    private val storageDir: File,
    private val httpClient: OkHttpClient = defaultHttpClient()
) {
    companion object {
        private const val INDEX_FILE_NAME = "firmwares_index.json"

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private val indexFile: File
        get() = File(storageDir, INDEX_FILE_NAME)

    init {
        if (!storageDir.exists()) {
            storageDir.mkdirs()
        }
    }

    suspend fun listFirmwares(): List<FirmwareItem> = withContext(Dispatchers.IO) {
        loadIndex().filter { item -> File(storageDir, item.fileName).exists() }
            .sortedByDescending { it.downloadedAtMillis }
    }

    suspend fun downloadFirmware(
        url: String,
        displayName: String,
        flashOffset: Long,
        onProgress: (DownloadProgress) -> Unit = {}
    ): FirmwareItem = withContext(Dispatchers.IO) {
        val trimmedUrl = url.trim()
        if (!trimmedUrl.startsWith("http://") && !trimmedUrl.startsWith("https://")) {
            throw IOException("URL harus diawali http:// atau https://")
        }

        if (!storageDir.exists()) {
            storageDir.mkdirs()
        }

        val request = Request.Builder()
            .url(trimmedUrl)
            .header("User-Agent", "ESP32FlasherAndroid/1.0")
            .build()

        val id = UUID.randomUUID().toString()
        val finalFileName = "fw_$id.bin"
        val tempFile = File(storageDir, "$finalFileName.tmp")
        val finalFile = File(storageDir, finalFileName)

        try {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Download gagal (HTTP ${response.code} ${response.message})")
                }
                val body = response.body ?: throw IOException("Respons server kosong.")
                val totalBytes = body.contentLength()
                val md5 = MessageDigest.getInstance("MD5")
                var bytesReadTotal = 0L

                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val count = input.read(buffer)
                            if (count == -1) break
                            output.write(buffer, 0, count)
                            md5.update(buffer, 0, count)
                            bytesReadTotal += count
                            onProgress(DownloadProgress(bytesReadTotal, totalBytes))
                        }
                        output.flush()
                    }
                }

                if (bytesReadTotal <= 0L) {
                    throw IOException("File firmware kosong (0 byte).")
                }

                if (!tempFile.renameTo(finalFile)) {
                    tempFile.copyTo(finalFile, overwrite = true)
                    tempFile.delete()
                }

                val inferredName = displayName.trim().ifEmpty {
                    inferNameFromUrl(trimmedUrl)
                }

                val item = FirmwareItem(
                    id = id,
                    name = inferredName,
                    sourceUrl = trimmedUrl,
                    fileName = finalFileName,
                    sizeBytes = bytesReadTotal,
                    md5 = md5.digest().joinToString("") { "%02x".format(it.toInt() and 0xFF) },
                    flashOffset = flashOffset,
                    downloadedAtMillis = System.currentTimeMillis()
                )

                val current = loadIndex().toMutableList()
                current.add(0, item)
                saveIndex(current)
                item
            }
        } catch (e: Exception) {
            if (tempFile.exists()) tempFile.delete()
            if (finalFile.exists()) finalFile.delete()
            throw e
        }
    }

    suspend fun updateOffset(id: String, newOffset: Long): List<FirmwareItem> = withContext(Dispatchers.IO) {
        val updated = loadIndex().map { item ->
            if (item.id == id) item.copy(flashOffset = newOffset) else item
        }
        saveIndex(updated)
        updated.filter { File(storageDir, it.fileName).exists() }
            .sortedByDescending { it.downloadedAtMillis }
    }

    suspend fun deleteFirmware(id: String): List<FirmwareItem> = withContext(Dispatchers.IO) {
        val current = loadIndex()
        val target = current.firstOrNull { it.id == id }
        if (target != null) {
            File(storageDir, target.fileName).delete()
        }
        val remaining = current.filterNot { it.id == id }
        saveIndex(remaining)
        remaining.filter { File(storageDir, it.fileName).exists() }
            .sortedByDescending { it.downloadedAtMillis }
    }

    suspend fun readFirmwareBytes(item: FirmwareItem): ByteArray = withContext(Dispatchers.IO) {
        val file = File(storageDir, item.fileName)
        if (!file.exists()) {
            throw IOException("File firmware '${item.name}' tidak ditemukan di penyimpanan aplikasi.")
        }
        file.readBytes()
    }

    private fun loadIndex(): List<FirmwareItem> {
        if (!indexFile.exists()) return emptyList()
        return try {
            val raw = indexFile.readText()
            if (raw.isBlank()) return emptyList()
            val arr = JSONArray(raw)
            (0 until arr.length()).map { idx -> FirmwareItem.fromJson(arr.getJSONObject(idx)) }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveIndex(items: List<FirmwareItem>) {
        if (!storageDir.exists()) storageDir.mkdirs()
        val arr = JSONArray()
        items.forEach { arr.put(it.toJson()) }
        indexFile.writeText(arr.toString(2))
    }

    private fun inferNameFromUrl(url: String): String {
        val withoutQuery = url.substringBefore('?').substringBefore('#')
        val segment = withoutQuery.substringAfterLast('/')
        return segment.ifBlank { "firmware_${System.currentTimeMillis()}.bin" }
    }
}
