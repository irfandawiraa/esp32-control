package com.iot.esp32flasher.esp

import com.iot.esp32flasher.usb.SerialTransport
import java.io.ByteArrayOutputStream
import java.io.IOException

object SlipCodec {
    const val END: Byte = 0xC0.toByte()
    const val ESC: Byte = 0xDB.toByte()
    const val ESC_END: Byte = 0xDC.toByte()
    const val ESC_ESC: Byte = 0xDD.toByte()

    fun encode(payload: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(payload.size + 16)
        out.write(END.toInt() and 0xFF)
        for (b in payload) {
            when (b) {
                END -> {
                    out.write(ESC.toInt() and 0xFF)
                    out.write(ESC_END.toInt() and 0xFF)
                }
                ESC -> {
                    out.write(ESC.toInt() and 0xFF)
                    out.write(ESC_ESC.toInt() and 0xFF)
                }
                else -> out.write(b.toInt() and 0xFF)
            }
        }
        out.write(END.toInt() and 0xFF)
        return out.toByteArray()
    }
}

class SlipTimeoutException(message: String) : IOException(message)
class SlipProtocolException(message: String) : IOException(message)

/**
 * Streaming SLIP packet reader matching esptool's slip_reader semantics.
 * Preserves unread bytes across calls so back-to-back SLIP packets are never dropped.
 */
class SlipReader(private val transport: SerialTransport) {
    private var pending = ByteArray(0)
    private var pendingPos = 0
    private val readChunk = ByteArray(4096)

    fun reset() {
        pending = ByteArray(0)
        pendingPos = 0
    }

    fun readPacket(timeoutMs: Int): ByteArray {
        val deadline = System.currentTimeMillis() + timeoutMs
        val packet = ByteArrayOutputStream(256)
        var inPacket = false
        var inEscape = false

        while (true) {
            if (pendingPos >= pending.size) {
                val remaining = (deadline - System.currentTimeMillis()).toInt()
                if (remaining <= 0) {
                    throw SlipTimeoutException("Timeout membaca paket SLIP (${timeoutMs} ms)")
                }
                val count = transport.read(readChunk, minOf(remaining, 250).coerceAtLeast(10))
                if (count <= 0) {
                    continue
                }
                pending = readChunk.copyOf(count)
                pendingPos = 0
            }

            while (pendingPos < pending.size) {
                val b = pending[pendingPos++]
                if (!inPacket) {
                    if (b == SlipCodec.END) {
                        inPacket = true
                        inEscape = false
                        packet.reset()
                    }
                    // Ignore non-SLIP boot log bytes before frame start
                } else {
                    if (inEscape) {
                        when (b) {
                            SlipCodec.ESC_END -> packet.write(SlipCodec.END.toInt() and 0xFF)
                            SlipCodec.ESC_ESC -> packet.write(SlipCodec.ESC.toInt() and 0xFF)
                            else -> throw SlipProtocolException(
                                "Byte escape SLIP tidak valid: 0x%02X".format(b.toInt() and 0xFF)
                            )
                        }
                        inEscape = false
                    } else {
                        when (b) {
                            SlipCodec.END -> {
                                if (packet.size() > 0) {
                                    return packet.toByteArray()
                                }
                                // Consecutive 0xC0 delimiter: stay inPacket waiting for actual payload
                            }
                            SlipCodec.ESC -> inEscape = true
                            else -> packet.write(b.toInt() and 0xFF)
                        }
                    }
                }
            }
        }
    }
}
