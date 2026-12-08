package com.shilapi.xcertplay.voice.asr

import com.shilapi.xcertplay.voice.OnlineConfig
import com.shilapi.xcertplay.voice.audio.PcmWav
import org.json.JSONArray
import org.json.JSONObject

/** Whisper-compatible transcription: multipart WAV in, `{"text": "..."}` out. */
class OnlineBurmeseAsr(private val config: OnlineConfig) {
    fun transcribe(samples: ShortArray): String {
        val wav = PcmWav.encode(samples)
        val response = OnlineHttp.postMultipart(
            config = config,
            path = "/audio/transcriptions",
            fields = mapOf(
                "model" to config.asrModel,
                "language" to "my",
                "response_format" to "json",
            ),
            fileField = "file",
            fileName = "speech.wav",
            mime = "audio/wav",
            file = wav,
        )
        val text = response.optString("text").trim()
        if (text.isBlank()) throw OnlineException("အွန်လိုင်းက စကားလုံး မထုတ်နိုင်ပါ။")
        return text
    }
}

/** Free-form Burmese answers for anything the offline command grammar does not understand. */
class OnlineChat(private val config: OnlineConfig) {
    fun answer(question: String): String {
        val messages = JSONArray()
            .put(JSONObject().put("role", "system").put("content", SYSTEM_PROMPT))
            .put(JSONObject().put("role", "user").put("content", question))
        val body = JSONObject()
            .put("model", config.chatModel)
            .put("messages", messages)
            .put("temperature", 0.4)
            .put("max_tokens", 300)
        val response = OnlineHttp.postJson(config, "/chat/completions", body)
        val choices = response.optJSONArray("choices")
        val content = choices?.optJSONObject(0)
            ?.optJSONObject("message")
            ?.optString("content")
            .orEmpty()
            .trim()
        if (content.isBlank()) throw OnlineException("အွန်လိုင်းက အဖြေ မပေးနိုင်ပါ။")
        return content
    }

    private companion object {
        const val SYSTEM_PROMPT =
            "သင်သည် DiPlay ကားအတွင်း အသံအကူအညီဖြစ်သည်။ မြန်မာဘာသာဖြင့် သဘာဝကျကျ၊ " +
                "အတိုချုပ်ဖြေပါ။ ကားမောင်းနေသူ နားထောင်ရုံဖြင့် နားလည်နိုင်ရမည်။ " +
                "ဖြေချက်၌ စာရင်းရှည်၊ မတ်ခေါင်းစဉ်၊ emoji မသုံးပါနှင့်။ " +
                "ကားထိန်းချုပ်မှုများကို ကိုယ်တိုင် လုပ်ဆောင်နိုင်သည်ဟု မပြောပါနှင့်။"
    }
}
