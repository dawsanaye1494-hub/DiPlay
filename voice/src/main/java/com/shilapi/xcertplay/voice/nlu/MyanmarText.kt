package com.shilapi.xcertplay.voice.nlu

import java.util.Calendar
import java.util.Locale

/** Normalisation and small spoken-form helpers shared by the parser and the reply writer. */
object MyanmarText {
    /**
     * Lower-cases, turns Myanmar digits into ASCII digits, and replaces punctuation with spaces.
     *
     * Myanmar vowel signs and tone marks are combining marks (Unicode category Mn), so
     * [Char.isLetterOrDigit] would delete them. The whole Myanmar block is kept as-is instead.
     */
    fun normalize(input: String): String {
        val out = StringBuilder(input.length)
        for (raw in input.lowercase(Locale.ROOT)) {
            when {
                raw in '\u1040'..'\u1049' -> out.append('0' + (raw - '\u1040'))
                raw == '\u104A' || raw == '\u104B' -> out.append(' ')
                raw in '\u1000'..'\u109F' -> out.append(raw)
                raw in '\uAA60'..'\uAA7F' -> out.append(raw)
                raw in '\uA9E0'..'\uA9FF' -> out.append(raw)
                raw.isLetterOrDigit() -> out.append(raw)
                raw == '+' || raw == '#' -> out.append(raw)
                raw.isWhitespace() -> out.append(' ')
                else -> out.append(' ')
            }
        }
        return out.toString().replace(Regex("\\s+"), " ").trim()
    }

    fun digits(value: Int): String = value.toString().map { c ->
        if (c in '0'..'9') '\u1040' + (c - '0') else c
    }.joinToString("")

    fun digits(value: String): String = value.map { c ->
        if (c in '0'..'9') '\u1040' + (c - '0') else c
    }.joinToString("")

    /** Phone numbers arrive with spaces, dashes and sometimes Burmese digits. */
    fun phoneNumber(input: String): String {
        val ascii = input.map { c -> if (c in '\u1040'..'\u1049') '0' + (c - '\u1040') else c }.joinToString("")
        return ascii.filter { it.isDigit() || it == '+' }.take(20)
    }

    private val weekdays = arrayOf(
        "တနင်္ဂနွေ", "တနင်္လာ", "အင်္ဂါ", "ဗုဒ္ဓဟူး", "ကြာသပတေး", "သောကြာ", "စနေ",
    )
    private val months = arrayOf(
        "ဇန်နဝါရီ", "ဖေဖော်ဝါရီ", "မတ်", "ဧပြီ", "မေ", "ဇွန်",
        "ဇူလိုင်", "ဩဂုတ်", "စက်တင်ဘာ", "အောက်တိုဘာ", "နိုဝင်ဘာ", "ဒီဇင်ဘာ",
    )

    fun spokenTime(calendar: Calendar = Calendar.getInstance()): String {
        val hour24 = calendar.get(Calendar.HOUR_OF_DAY)
        val minute = calendar.get(Calendar.MINUTE)
        val part = when (hour24) {
            in 5..11 -> "မနက်"
            in 12..15 -> "နေ့လယ်"
            in 16..18 -> "ညနေ"
            else -> "ည"
        }
        val hour12 = when (val h = hour24 % 12) { 0 -> 12; else -> h }
        val minutes = if (minute == 0) "" else " ${digits(minute)} မိနစ်"
        return "အခု $part ${digits(hour12)} နာရီ$minutes ဖြစ်ပါတယ်။"
    }

    fun spokenDate(calendar: Calendar = Calendar.getInstance()): String {
        val weekday = weekdays[calendar.get(Calendar.DAY_OF_WEEK) - 1]
        val month = months[calendar.get(Calendar.MONTH)]
        val day = digits(calendar.get(Calendar.DAY_OF_MONTH))
        val year = digits(calendar.get(Calendar.YEAR))
        return "ယနေ့ $month $day ရက်၊ $weekday နေ့၊ ခရစ်နှစ် $year ခုနှစ် ဖြစ်ပါတယ်။"
    }
}

/** Case-insensitive, order-independent keyword test used by the command parser. */
internal fun String.hasAny(vararg needles: String): Boolean {
    val compact = replace(" ", "")
    return needles.any { needle ->
        needle.isNotEmpty() && (contains(needle) || compact.contains(needle.replace(" ", "")))
    }
}
