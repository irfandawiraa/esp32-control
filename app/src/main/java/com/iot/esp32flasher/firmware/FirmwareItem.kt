package com.iot.esp32flasher.firmware

import org.json.JSONObject

data class FirmwareItem(
    val id: String,
    val name: String,
    val sourceUrl: String,
    val fileName: String,
    val sizeBytes: Long,
    val md5: String,
    val flashOffset: Long,
    val downloadedAtMillis: Long
) {
    val offsetHex: String
        get() = "0x%X".format(flashOffset)

    val sizeReadable: String
        get() = when {
            sizeBytes >= 1024 * 1024 -> "%.2f MB".format(sizeBytes / (1024.0 * 1024.0))
            sizeBytes >= 1024 -> "%.1f KB".format(sizeBytes / 1024.0)
            else -> "$sizeBytes B"
        }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("sourceUrl", sourceUrl)
        put("fileName", fileName)
        put("sizeBytes", sizeBytes)
        put("md5", md5)
        put("flashOffset", flashOffset)
        put("downloadedAtMillis", downloadedAtMillis)
    }

    companion object {
        fun fromJson(obj: JSONObject): FirmwareItem = FirmwareItem(
            id = obj.getString("id"),
            name = obj.getString("name"),
            sourceUrl = obj.getString("sourceUrl"),
            fileName = obj.getString("fileName"),
            sizeBytes = obj.getLong("sizeBytes"),
            md5 = obj.optString("md5", ""),
            flashOffset = obj.optLong("flashOffset", 0x10000L),
            downloadedAtMillis = obj.optLong("downloadedAtMillis", 0L)
        )
    }
}

data class DownloadProgress(
    val bytesRead: Long,
    val totalBytes: Long
) {
    val fraction: Float
        get() = if (totalBytes > 0) (bytesRead.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else -1f
}

object OffsetPresets {
    data class Preset(val label: String, val offset: Long, val hex: String)

    val all = listOf(
        Preset("Merged Binary", 0x0L, "0x0"),
        Preset("Bootloader", 0x1000L, "0x1000"),
        Preset("Partitions", 0x8000L, "0x8000"),
        Preset("App Firmware", 0x10000L, "0x10000")
    )

    fun parseOffset(raw: String): Long? {
        val cleaned = raw.trim().lowercase()
        if (cleaned.isEmpty()) return null
        return try {
            val value = if (cleaned.startsWith("0x")) {
                cleaned.removePrefix("0x").toLong(16)
            } else {
                cleaned.toLong(10)
            }
            if (value < 0L) null else value
        } catch (_: NumberFormatException) {
            null
        }
    }
}
