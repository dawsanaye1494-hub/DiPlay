package com.shilapi.xcertplay.voice.asr

import com.shilapi.xcertplay.voice.OnlineConfig
import org.json.JSONObject

/** OpenAI-compatible speech synthesis; used only when the head unit has no Burmese TTS voice. */
class OnlineTts(private val config: OnlineConfig) {
    fun synthesize(text: String): ByteArray {
        val body = JSONObject()
            .put("model", config.ttsModel)
            .put("voice", "alloy")
            .put("input", text)
            .put("response_format", "mp3")
        return OnlineHttp.postForBytes(config, "/audio/speech", body, timeoutMs = 60_000)
    }
}
