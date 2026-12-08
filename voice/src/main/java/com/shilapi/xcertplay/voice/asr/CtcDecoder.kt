package com.shilapi.xcertplay.voice.asr

/** Greedy CTC collapse used by the freococo export: drop blanks, merge repeats, look up syllables. */
object CtcDecoder {
    fun decode(ids: LongArray, vocabulary: Array<String>, blankId: Long = 0L, unknownId: Long = 1L): String {
        val text = StringBuilder(ids.size)
        var previous = -1L
        for (id in ids) {
            if (id != previous) {
                if (id > blankId && id != unknownId) {
                    vocabulary.getOrNull(id.toInt())?.let(text::append)
                }
                previous = id
            }
        }
        return text.toString().replace(Regex("\\s+"), " ").trim()
    }
}
