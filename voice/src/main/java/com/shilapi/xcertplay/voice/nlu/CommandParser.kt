package com.shilapi.xcertplay.voice.nlu

/** A car action understood without a network connection. */
sealed interface AssistantCommand {
    data object PlayMusic : AssistantCommand
    data object PauseMusic : AssistantCommand
    data object NextTrack : AssistantCommand
    data object PreviousTrack : AssistantCommand
    data object VolumeUp : AssistantCommand
    data object VolumeDown : AssistantCommand
    data object Mute : AssistantCommand
    data object Unmute : AssistantCommand
    data object OpenCarPlay : AssistantCommand
    data object OpenSettings : AssistantCommand
    data object GoHome : AssistantCommand
    data class OpenApp(val name: String) : AssistantCommand
    data class Call(val target: String) : AssistantCommand
    data object TellTime : AssistantCommand
    data object TellDate : AssistantCommand
    data object Help : AssistantCommand
    data object WhatIsPlaying : AssistantCommand
    data object StopListening : AssistantCommand
    data object Unknown : AssistantCommand
}

/**
 * Rule-based Burmese/English command understanding.
 *
 * Burmese has no reliable word spacing, and speech models often return a whole phrase without
 * spaces, so every rule is a substring test over the normalised phrase rather than a token match.
 * The rules run from the most specific command to the most general one: "သီချင်း နောက်တစ်ပုဒ်" is
 * Next, not Play, and "အသံ ဖွင့်" is Unmute, not Play.
 */
object CommandParser {
    private val musicNouns = arrayOf("သီချင်း", "တေး", "ဂီတ", "music", "song", "track")
    private val playVerbs = arrayOf("ဖွင့်", "တီး", "play", "resume", "ဆက်")
    private val openEnding = Regex("(?:ဖွင့်ပါ|ဖွင့်|open|launch)\\s*$")
    private val please = Regex("^(?:ကျေးဇူးပြု၍|ကျေးဇူးပြု|please)\\s*")

    fun parse(raw: String): AssistantCommand {
        val text = MyanmarText.normalize(raw)
        if (text.isBlank()) return AssistantCommand.Unknown

        if (text.hasAny("မလုပ်တော့", "ပယ်ဖျက်", "cancel", "never mind", "stop listening")) {
            return AssistantCommand.StopListening
        }

        val mentionsSound = text.hasAny("အသံ", "volume", "sound")
        if (mentionsSound) {
            if (text.hasAny("ပိတ်", "mute", "silence")) {
                return if (text.hasAny("ဖွင့်", "unmute", "on")) AssistantCommand.Unmute else AssistantCommand.Mute
            }
            if (text.hasAny("ဖွင့်", "unmute")) return AssistantCommand.Unmute
            if (text.hasAny("မြှင့်", "တိုး", "တင်", "ကျယ်", "up", "louder", "increase", "raise")) {
                return AssistantCommand.VolumeUp
            }
            if (text.hasAny("လျှော့", "ချ", "တို", "down", "lower", "decrease", "reduce")) {
                return AssistantCommand.VolumeDown
            }
        }
        if (text == "mute" || text == "unmute") {
            return if (text == "mute") AssistantCommand.Mute else AssistantCommand.Unmute
        }

        if (text.hasAny("နောက်တစ်ပုဒ်", "နောက်သီချင်း", "နောက်တေး", "နောက်တစ်ခု", "next")) {
            return AssistantCommand.NextTrack
        }
        if (text.hasAny("ရှေ့တစ်ပုဒ်", "ရှေ့သီချင်း", "ရှေ့တေး", "ရှေ့တစ်ခု", "previous", "prev")) {
            return AssistantCommand.PreviousTrack
        }

        if (text.hasAny("carplay", "ကားပလေ", "ဖုန်းချိတ်", "ကားဖုန်း", "apple car play")) {
            return AssistantCommand.OpenCarPlay
        }
        if (text.hasAny("ဆက်တင်", "setting")) return AssistantCommand.OpenSettings
        if (text.hasAny("ပင်မစာမျက်နှာ", "မူလစာမျက်နှာ", "go home", "home screen")) {
            return AssistantCommand.GoHome
        }
        if (text.hasAny("ဘာလုပ်နိုင်", "အကူအညီ", "help", "what can you do")) {
            return AssistantCommand.Help
        }
        if (text.hasAny("ဘာသီချင်း", "ဘာတီးနေ", "now playing", "what song")) {
            return AssistantCommand.WhatIsPlaying
        }
        if (text.hasAny("ဘယ်နှစ်နာရီ", "အချိန်ဘယ်", "အချိန်", "what time", "the time")) {
            return AssistantCommand.TellTime
        }
        if (text.hasAny("ဘယ်နေ့", "ရက်စွဲ", "what date", "what day", "the date")) {
            return AssistantCommand.TellDate
        }

        if (text.hasAny("ခေတ္တရပ်", "ရပ်ပါ", "ရပ်ထား", "သီချင်းရပ်", "pause", "stop music", "stop the music") || text == "stop") {
            return AssistantCommand.PauseMusic
        }

        val mentionsMusic = musicNouns.any { text.contains(it) }
        if (mentionsMusic && playVerbs.any { text.contains(it) }) return AssistantCommand.PlayMusic
        if (text == "play" || text == "ဖွင့်ပါ" || text == "တီးပါ" || text == "resume music") {
            return AssistantCommand.PlayMusic
        }

        if (text.hasAny("ဖုန်းဆက်", "ဖုန်းခေါ်", "call ")) {
            val number = Regex("\\+?[0-9][0-9 ]{4,}").find(text)?.value?.let(MyanmarText::phoneNumber).orEmpty()
            val after = when {
                text.contains("ဖုန်းဆက်") -> text.substringAfter("ဖုန်းဆက်")
                text.contains("ဖုန်းခေါ်") -> text.substringAfter("ဖုန်းခေါ်")
                else -> text.substringAfter("call")
            }.replace(Regex("\\s*(ပါ|ပေးပါ|ကို|ဆီကို)\\s*$"), "").trim()
            return AssistantCommand.Call(number.ifBlank { after })
        }

        val openPrefix = Regex("^(?:open|launch)\\s+(.+)$").find(text)
        if (openPrefix != null) {
            return AssistantCommand.OpenApp(openPrefix.groupValues[1].trim())
        }
        if (openEnding.containsMatchIn(text)) {
            var app = text.replace(please, "")
            app = app.replace(Regex("(?:ကို\\s*)?(?:ဖွင့်ပါ|ဖွင့်|open|launch)\\s*$"), "").trim()
            app = app.removePrefix("open ").removePrefix("launch ").trim()
            if (app.isNotBlank() && musicNouns.none { app.contains(it) }) {
                return AssistantCommand.OpenApp(app)
            }
        }

        return AssistantCommand.Unknown
    }
}
