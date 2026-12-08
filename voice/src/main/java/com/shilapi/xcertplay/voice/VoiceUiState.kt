package com.shilapi.xcertplay.voice

import com.shilapi.xcertplay.voice.asr.ModelProgress

enum class VoicePhase { IDLE, LISTENING, THINKING, SPEAKING }

enum class VoiceRole { USER, ASSISTANT }

data class VoiceMessage(val role: VoiceRole, val text: String, val id: Long = System.nanoTime())

data class VoiceStatus(
    val offlineReady: Boolean,
    val onlineConfigured: Boolean,
    val networkOnline: Boolean,
    val burmeseTts: Boolean?,
    val offlineTtsReady: Boolean = false,
) {
    val onlineReady: Boolean get() = onlineConfigured && networkOnline
}

data class VoiceUiState(
    val phase: VoicePhase = VoicePhase.IDLE,
    val amplitude: Float = 0f,
    val messages: List<VoiceMessage> = emptyList(),
    val error: String? = null,
    val status: VoiceStatus = VoiceStatus(false, false, false, null),
    val settings: AssistantSettingsSnapshot? = null,
    val download: ModelProgress? = null,
    val ttsDownload: ModelProgress? = null,
    val busy: Boolean = false,
)
