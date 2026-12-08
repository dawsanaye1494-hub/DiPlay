package com.shilapi.xcertplay.voice.tts

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class MmsTextEncoderTest {
    private val encoder = MmsTextEncoder.fromText(
        "က 7\nမ 11\nပ 19\nါ 25\n  56\n",
    )

    @Test
    fun mapsMyanmarCharactersAndKeepsSpaces() {
        assertArrayEquals(longArrayOf(7, 56, 11), encoder.encode("က မ"))
    }

    @Test
    fun replacesMyanmarPunctuationWithAWordBoundary() {
        assertArrayEquals(longArrayOf(7, 56, 11), encoder.encode("က၊မ။"))
    }

    @Test
    fun skipsUnsupportedLatinTextWithoutJoiningBurmeseWords() {
        assertArrayEquals(longArrayOf(7, 56, 11), encoder.encode("က Google မ"))
    }

    @Test
    fun parserRetainsSingleSpaceToken() {
        assertEquals(56, encoder.encode("က မ")[1].toInt())
    }

    @Test
    fun mapsIndependentMyanmarCharactersToTheirModelIds() {
        assertArrayEquals(longArrayOf(19, 25), encoder.encode("ပါ"))
    }
}
