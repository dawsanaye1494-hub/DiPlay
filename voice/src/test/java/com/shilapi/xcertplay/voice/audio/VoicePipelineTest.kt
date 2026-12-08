package com.shilapi.xcertplay.voice.audio

import com.shilapi.xcertplay.voice.asr.CtcDecoder
import com.shilapi.xcertplay.voice.nlu.MyanmarText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoicePipelineTest {
    private fun tone(value: Short = 8000) = ShortArray(320) { value }
    private fun silence() = ShortArray(320)

    @Test fun detectsSpeechAndEndsAfterSilence() {
        val detector = VoiceActivityDetector()
        repeat(15) { assertEquals(VoiceActivityDetector.Event.WAIT, detector.onFrame(silence())) }
        var started = false
        repeat(25) { if (detector.onFrame(tone()) == VoiceActivityDetector.Event.START) started = true }
        assertTrue(started)
        var ended = false
        repeat(60) { if (detector.onFrame(silence()) == VoiceActivityDetector.Event.END) ended = true }
        assertTrue(ended)
        assertTrue(detector.finished)
    }

    @Test fun ignoresADoorSlam() {
        val detector = VoiceActivityDetector()
        repeat(15) { detector.onFrame(silence()) }
        repeat(4) { detector.onFrame(tone()) }
        repeat(60) { detector.onFrame(silence()) }
        assertFalse(detector.finished)
    }

    @Test fun collapsesRepeatedCtcIds() {
        val vocab = arrayOf("<blank>", "<unk>", "သီ", "ချင်း", "ဖွင့်", "ပါ")
        val ids = longArrayOf(0, 0, 2, 2, 0, 3, 0, 4, 4, 5, 0)
        assertEquals("သီချင်းဖွင့်ပါ", CtcDecoder.decode(ids, vocab))
    }

    @Test fun writesAValidWavHeader() {
        val wav = PcmWav.encode(ShortArray(1600) { 1000 })
        assertEquals(44 + 3200, wav.size)
        assertEquals("RIFF", String(wav, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(wav, 8, 4, Charsets.US_ASCII))
        assertEquals(16_000, (wav[24].toInt() and 0xFF) or ((wav[25].toInt() and 0xFF) shl 8))
    }

    @Test fun normalisationKeepsMyanmarVowelSigns() {
        assertEquals("သီချင်း ဖွင့်ပါ", MyanmarText.normalize("သီချင်း၊ ဖွင့်ပါ။"))
        assertEquals("09 790", MyanmarText.normalize("၀၉ ၇၉၀"))
        assertEquals("09790000123", MyanmarText.phoneNumber("၀၉-၇၉၀ ၀၀၀ ၁၂၃"))
    }
}
