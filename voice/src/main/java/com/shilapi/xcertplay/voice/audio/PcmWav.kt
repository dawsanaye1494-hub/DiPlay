package com.shilapi.xcertplay.voice.audio

import java.io.ByteArrayOutputStream

/** Minimal 16-bit PCM WAV writer; the cloud transcription endpoints accept no raw PCM. */
object PcmWav {
    fun encode(samples: ShortArray, sampleRate: Int = 16_000, channels: Int = 1): ByteArray {
        val dataBytes = samples.size * 2
        val out = ByteArrayOutputStream(44 + dataBytes)
        fun ascii(value: String) = out.write(value.toByteArray(Charsets.US_ASCII))
        fun le16(value: Int) {
            out.write(value and 0xFF)
            out.write((value ushr 8) and 0xFF)
        }
        fun le32(value: Int) {
            out.write(value and 0xFF)
            out.write((value ushr 8) and 0xFF)
            out.write((value ushr 16) and 0xFF)
            out.write((value ushr 24) and 0xFF)
        }
        ascii("RIFF"); le32(36 + dataBytes); ascii("WAVE")
        ascii("fmt "); le32(16); le16(1); le16(channels); le32(sampleRate)
        le32(sampleRate * channels * 2); le16(channels * 2); le16(16)
        ascii("data"); le32(dataBytes)
        for (sample in samples) {
            out.write(sample.toInt() and 0xFF)
            out.write((sample.toInt() ushr 8) and 0xFF)
        }
        return out.toByteArray()
    }
}
