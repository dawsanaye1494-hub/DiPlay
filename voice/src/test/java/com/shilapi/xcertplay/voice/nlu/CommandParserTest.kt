package com.shilapi.xcertplay.voice.nlu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandParserTest {
    @Test fun playsAndPausesMusic() {
        assertEquals(AssistantCommand.PlayMusic, CommandParser.parse("သီချင်းဖွင့်ပါ"))
        assertEquals(AssistantCommand.PlayMusic, CommandParser.parse("သီချင်း ဖွင့်"))
        assertEquals(AssistantCommand.PlayMusic, CommandParser.parse("play music"))
        assertEquals(AssistantCommand.PauseMusic, CommandParser.parse("ခေတ္တရပ်ပါ"))
        assertEquals(AssistantCommand.PauseMusic, CommandParser.parse("သီချင်း ရပ်ပါ"))
        assertEquals(AssistantCommand.PauseMusic, CommandParser.parse("pause"))
    }

    @Test fun changesTrack() {
        assertEquals(AssistantCommand.NextTrack, CommandParser.parse("နောက်တစ်ပုဒ်"))
        assertEquals(AssistantCommand.NextTrack, CommandParser.parse("နောက် သီချင်း"))
        assertEquals(AssistantCommand.PreviousTrack, CommandParser.parse("ရှေ့တစ်ပုဒ်"))
        assertEquals(AssistantCommand.PreviousTrack, CommandParser.parse("previous"))
    }

    @Test fun controlsVolumeBeforePlayback() {
        assertEquals(AssistantCommand.VolumeUp, CommandParser.parse("အသံ မြှင့်ပါ"))
        assertEquals(AssistantCommand.VolumeDown, CommandParser.parse("အသံလျှော့ပါ"))
        assertEquals(AssistantCommand.Mute, CommandParser.parse("အသံပိတ်ပါ"))
        assertEquals(AssistantCommand.Unmute, CommandParser.parse("အသံဖွင့်ပါ"))
        assertEquals(AssistantCommand.Mute, CommandParser.parse("mute"))
    }

    @Test fun opensCarPlaySettingsAndHome() {
        assertEquals(AssistantCommand.OpenCarPlay, CommandParser.parse("CarPlay ဖွင့်"))
        assertEquals(AssistantCommand.OpenCarPlay, CommandParser.parse("ဖုန်းချိတ်ပါ"))
        assertEquals(AssistantCommand.OpenSettings, CommandParser.parse("ဆက်တင် ဖွင့်"))
        assertEquals(AssistantCommand.GoHome, CommandParser.parse("ပင်မစာမျက်နှာ"))
    }

    @Test fun opensAppsByName() {
        assertEquals(AssistantCommand.OpenApp("youtube"), CommandParser.parse("YouTube ဖွင့်ပါ"))
        assertEquals(AssistantCommand.OpenApp("viber"), CommandParser.parse("viber ကို ဖွင့်"))
        assertEquals(AssistantCommand.OpenApp("maps"), CommandParser.parse("open maps"))
    }

    @Test fun dialsBurmeseDigits() {
        val command = CommandParser.parse("ဖုန်းဆက် ၀၉ ၇၉၀ ၀၀၀ ၁၂၃")
        assertTrue(command is AssistantCommand.Call)
        assertEquals("09790000123", (command as AssistantCommand.Call).target)
    }

    @Test fun tellsTimeAndDate() {
        assertEquals(AssistantCommand.TellTime, CommandParser.parse("ဘယ်နှစ်နာရီ ရှိလဲ"))
        assertEquals(AssistantCommand.TellTime, CommandParser.parse("အချိန် ဘယ်လောက်လဲ"))
        assertEquals(AssistantCommand.TellDate, CommandParser.parse("ဘယ်နေ့လဲ"))
    }

    @Test fun stopsAndFallsBackToHelp() {
        assertEquals(AssistantCommand.StopListening, CommandParser.parse("မလုပ်တော့"))
        assertEquals(AssistantCommand.Help, CommandParser.parse("ဘာလုပ်နိုင်လဲ"))
        assertEquals(AssistantCommand.Unknown, CommandParser.parse("တစ်ခုခု"))
        assertEquals(AssistantCommand.Unknown, CommandParser.parse(""))
    }
}
