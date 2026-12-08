package com.shilapi.xcertplay.voice

import android.content.Context

/** How the assistant chooses between the on-device model and a cloud speech service. */
enum class RecognitionMode { AUTO, OFFLINE, ONLINE }

/** The engine that will actually handle the next utterance. */
enum class EngineChoice { OFFLINE, ONLINE }

data class OnlineConfig(
    val baseUrl: String = DEFAULT_BASE_URL,
    val apiKey: String = "",
    val asrModel: String = "whisper-1",
    val chatModel: String = "gpt-4.1-mini",
    val ttsModel: String = "gpt-4o-mini-tts",
) {
    val configured: Boolean
        get() = apiKey.isNotBlank() && (baseUrl.startsWith("https://") || baseUrl.startsWith("http://"))

    fun endpoint(path: String): String = baseUrl.trimEnd('/') + path

    companion object {
        const val DEFAULT_BASE_URL = "https://api.openai.com/v1"
    }
}

data class AssistantSettingsSnapshot(
    val mode: RecognitionMode,
    val speakReplies: Boolean,
    val autoListen: Boolean,
    val pauseMedia: Boolean,
    val onlineChat: Boolean,
    val onlineTts: Boolean,
    val online: OnlineConfig,
)

/**
 * Voice preferences live next to the CarPlay settings, but in their own file: the assistant can be
 * reset or backed up without touching the connection configuration.
 *
 * The API key is stored in this app's private preferences. It is never written to diagnostics or
 * logs; the settings screen says so next to the field.
 */
class AssistantSettings(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    var mode: RecognitionMode
        get() = prefs.getString(KEY_MODE, RecognitionMode.AUTO.name)
            ?.let { runCatching { RecognitionMode.valueOf(it) }.getOrNull() } ?: RecognitionMode.AUTO
        set(value) = prefs.edit().putString(KEY_MODE, value.name).apply()

    var speakReplies: Boolean
        get() = prefs.getBoolean(KEY_SPEAK, true)
        set(value) = prefs.edit().putBoolean(KEY_SPEAK, value).apply()

    var autoListen: Boolean
        get() = prefs.getBoolean(KEY_AUTO_LISTEN, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_LISTEN, value).apply()

    var pauseMedia: Boolean
        get() = prefs.getBoolean(KEY_PAUSE_MEDIA, true)
        set(value) = prefs.edit().putBoolean(KEY_PAUSE_MEDIA, value).apply()

    var onlineChat: Boolean
        get() = prefs.getBoolean(KEY_ONLINE_CHAT, true)
        set(value) = prefs.edit().putBoolean(KEY_ONLINE_CHAT, value).apply()

    var onlineTts: Boolean
        get() = prefs.getBoolean(KEY_ONLINE_TTS, true)
        set(value) = prefs.edit().putBoolean(KEY_ONLINE_TTS, value).apply()

    var online: OnlineConfig
        get() = OnlineConfig(
            baseUrl = prefs.getString(KEY_BASE_URL, OnlineConfig.DEFAULT_BASE_URL).orEmpty(),
            apiKey = prefs.getString(KEY_API_KEY, "").orEmpty(),
            asrModel = prefs.getString(KEY_ASR_MODEL, "whisper-1").orEmpty().ifBlank { "whisper-1" },
            chatModel = prefs.getString(KEY_CHAT_MODEL, "gpt-4.1-mini").orEmpty().ifBlank { "gpt-4.1-mini" },
            ttsModel = prefs.getString(KEY_TTS_MODEL, "gpt-4o-mini-tts").orEmpty().ifBlank { "gpt-4o-mini-tts" },
        )
        set(value) {
            prefs.edit()
                .putString(KEY_BASE_URL, value.baseUrl.trim())
                .putString(KEY_API_KEY, value.apiKey.trim())
                .putString(KEY_ASR_MODEL, value.asrModel.trim())
                .putString(KEY_CHAT_MODEL, value.chatModel.trim())
                .putString(KEY_TTS_MODEL, value.ttsModel.trim())
                .apply()
        }

    fun snapshot(): AssistantSettingsSnapshot = AssistantSettingsSnapshot(
        mode = mode,
        speakReplies = speakReplies,
        autoListen = autoListen,
        pauseMedia = pauseMedia,
        onlineChat = onlineChat,
        onlineTts = onlineTts,
        online = online,
    )

    /**
     * Offline is preferred whenever it is installed: it answers in a tunnel, costs no data and keeps
     * the recording on the head unit. Online is the fallback in AUTO and the requirement in ONLINE.
     */
    fun chooseEngine(offlineReady: Boolean, onlineReady: Boolean): EngineChoice? = when (mode) {
        RecognitionMode.OFFLINE -> if (offlineReady) EngineChoice.OFFLINE else null
        RecognitionMode.ONLINE -> if (onlineReady) EngineChoice.ONLINE else null
        RecognitionMode.AUTO -> when {
            offlineReady -> EngineChoice.OFFLINE
            onlineReady -> EngineChoice.ONLINE
            else -> null
        }
    }

    private companion object {
        const val FILE = "myanmar_voice_assistant"
        const val KEY_MODE = "mode"
        const val KEY_SPEAK = "speak_replies"
        const val KEY_AUTO_LISTEN = "auto_listen"
        const val KEY_PAUSE_MEDIA = "pause_media"
        const val KEY_ONLINE_CHAT = "online_chat"
        const val KEY_ONLINE_TTS = "online_tts"
        const val KEY_BASE_URL = "online_base_url"
        const val KEY_API_KEY = "online_api_key"
        const val KEY_ASR_MODEL = "online_asr_model"
        const val KEY_CHAT_MODEL = "online_chat_model"
        const val KEY_TTS_MODEL = "online_tts_model"
    }
}
