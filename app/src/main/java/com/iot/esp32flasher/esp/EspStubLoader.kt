package com.iot.esp32flasher.esp

import android.content.Context
import org.json.JSONObject
import java.io.ByteArrayOutputStream

data class EspStub(
    val entry: Long,
    val textStart: Long,
    val text: ByteArray,
    val dataStart: Long,
    val data: ByteArray
)

object EspStubLoader {
    private const val ASSET_NAME = "esp32_stub.json"

    fun loadFromAssets(context: Context): EspStub {
        val jsonText = context.assets.open(ASSET_NAME).bufferedReader().use { it.readText() }
        return parseJson(jsonText)
    }

    fun parseJson(jsonText: String): EspStub {
        val obj = JSONObject(jsonText)
        return EspStub(
            entry = obj.getLong("entry"),
            textStart = obj.getLong("text_start"),
            text = decodeBase64(obj.getString("text")),
            dataStart = obj.getLong("data_start"),
            data = if (obj.has("data")) decodeBase64(obj.getString("data")) else ByteArray(0)
        )
    }

    /**
     * Pure-Kotlin RFC 4648 Base64 decoder so stub loading works identically on Android API 24+
     * and JVM unit tests without Android framework dependencies.
     */
    internal fun decodeBase64(input: String): ByteArray {
        val table = IntArray(256) { -1 }
        for (i in 0..25) table['A'.code + i] = i
        for (i in 0..25) table['a'.code + i] = i + 26
        for (i in 0..9) table['0'.code + i] = i + 52
        table['+'.code] = 62
        table['/'.code] = 63

        val out = ByteArrayOutputStream(input.length * 3 / 4)
        var buffer = 0
        var bits = 0
        for (ch in input) {
            if (ch == '=') break
            val code = ch.code
            if (code >= 256) continue
            val value = table[code]
            if (value == -1) continue
            buffer = (buffer shl 6) or value
            bits += 6
            if (bits >= 8) {
                bits -= 8
                out.write((buffer ushr bits) and 0xFF)
            }
        }
        return out.toByteArray()
    }
}
