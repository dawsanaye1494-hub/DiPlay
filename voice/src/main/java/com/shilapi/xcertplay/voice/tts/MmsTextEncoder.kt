package com.shilapi.xcertplay.voice.tts

import java.io.BufferedReader
import java.io.StringReader
import java.text.Normalizer

/** Maps Burmese Unicode code points to the character IDs used by the MMS-MYA VITS graph. */
class MmsTextEncoder(private val tokenIds: Map<String, Int>) {
    fun encode(text: String): LongArray {
        val normalized = Normalizer.normalize(text, Normalizer.Form.NFC)
        val ids = ArrayList<Long>(normalized.length)
        val spaceId = tokenIds[" "]?.toLong()
        var pendingSpace = false
        var offset = 0
        while (offset < normalized.length) {
            val codePoint = normalized.codePointAt(offset)
            val token = String(Character.toChars(codePoint))
            offset += Character.charCount(codePoint)
            if (Character.isWhitespace(codePoint) || codePoint == 0x104A || codePoint == 0x104B) {
                pendingSpace = ids.isNotEmpty()
                continue
            }
            val id = tokenIds[token]
            if (id == null) {
                // The checkpoint has Burmese characters only. Skip unknown Latin words and
                // punctuation, but keep a word boundary so adjacent Burmese text stays legible.
                pendingSpace = ids.isNotEmpty()
                continue
            }
            if (pendingSpace && ids.isNotEmpty() && spaceId != null && ids.last() != spaceId) {
                ids += spaceId
            }
            pendingSpace = false
            ids += id.toLong()
        }
        return ids.toLongArray()
    }

    companion object {
        fun from(reader: BufferedReader): MmsTextEncoder {
            val tokens = LinkedHashMap<String, Int>()
            reader.useLines { lines ->
                lines.forEach { line ->
                    val separator = line.lastIndexOf(' ')
                    require(separator >= 0) { "Invalid MMS token row" }
                    val token = line.substring(0, separator)
                    val id = line.substring(separator + 1).trim().toInt()
                    require(tokens.put(token, id) == null) { "Duplicate MMS token" }
                }
            }
            require(tokens[" "] != null && tokens[" "] == 56) { "MMS space token is missing" }
            return MmsTextEncoder(tokens)
        }

        fun fromText(text: String): MmsTextEncoder = from(BufferedReader(StringReader(text)))
    }
}
