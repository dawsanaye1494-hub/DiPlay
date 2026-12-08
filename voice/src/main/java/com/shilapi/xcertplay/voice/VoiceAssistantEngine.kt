package com.shilapi.xcertplay.voice

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.core.content.ContextCompat
import com.shilapi.xcertplay.voice.asr.EngineUnavailable
import com.shilapi.xcertplay.voice.asr.ModelInstaller
import com.shilapi.xcertplay.voice.asr.OfflineBurmeseAsr
import com.shilapi.xcertplay.voice.asr.OnlineBurmeseAsr
import com.shilapi.xcertplay.voice.asr.OnlineChat
import com.shilapi.xcertplay.voice.audio.VoiceRecorder
import com.shilapi.xcertplay.voice.audio.VoiceSpeaker
import com.shilapi.xcertplay.voice.tts.MmsTtsModelInstaller
import com.shilapi.xcertplay.voice.tts.OfflineBurmeseTts
import com.shilapi.xcertplay.voice.nlu.AssistantCommand
import com.shilapi.xcertplay.voice.nlu.CommandParser
import com.shilapi.xcertplay.voice.nlu.MyanmarText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * One conversation loop: record → transcribe (offline ONNX or cloud) → parse → run the car action →
 * speak. All state is exposed as [state]; the Compose screen only renders it.
 */
class VoiceAssistantEngine(
    context: Context,
    private val actions: CarActions,
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val settings = AssistantSettings(appContext)
    private val installer = ModelInstaller(appContext)
    private val ttsInstaller = MmsTtsModelInstaller(appContext)
    private val offline = OfflineBurmeseAsr(installer.dir)
    private val offlineTts = OfflineBurmeseTts(ttsInstaller.directory)
    private val recorder = VoiceRecorder(appContext)
    private val speaker = VoiceSpeaker(appContext, offlineTts)
    private val _state = MutableStateFlow(VoiceUiState())
    val state: StateFlow<VoiceUiState> = _state.asStateFlow()

    private var pausedForListening = false
    private var stopRequested = false

    init {
        installer.ensureVocabulary()
        speaker.prepare()
        refresh()
    }

    fun refresh() {
        _state.update {
            it.copy(
                status = VoiceStatus(
                    offlineReady = installer.isInstalled(),
                    onlineConfigured = settings.online.configured,
                    networkOnline = networkOnline(),
                    burmeseTts = speaker.burmeseAvailable(),
                    offlineTtsReady = ttsInstaller.isInstalled(),
                ),
                settings = settings.snapshot(),
            )
        }
    }

    fun hasMicrophonePermission(): Boolean =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun toggleListening() {
        when (_state.value.phase) {
            VoicePhase.LISTENING -> stopListening()
            VoicePhase.THINKING -> cancel()
            VoicePhase.SPEAKING -> {
                speaker.stop()
                finishTurn()
                startListening()
            }
            VoicePhase.IDLE -> startListening()
        }
    }

    fun startListening() {
        if (_state.value.phase != VoicePhase.IDLE) return
        if (!hasMicrophonePermission()) {
            setError("မိုက်ခရိုဖုန်း ခွင့်ပြုချက် ပေးပါ။")
            return
        }
        refresh()
        val choice = settings.chooseEngine(installer.isInstalled(), _state.value.status.onlineReady)
        if (choice == null) {
            setError(missingEngineMessage())
            return
        }
        stopRequested = false
        _state.update { it.copy(phase = VoicePhase.LISTENING, amplitude = 0f, error = null) }
        if (settings.pauseMedia && actions.isMusicActive()) {
            actions.pauseMusic()
            pausedForListening = true
        }
        recorder.start(object : VoiceRecorder.Callback {
            override fun onAmplitude(level: Float) {
                if (_state.value.phase == VoicePhase.LISTENING) {
                    _state.update { it.copy(amplitude = level) }
                }
            }

            override fun onSpeechStart() = Unit

            override fun onFinished(samples: ShortArray) {
                handleUtterance(samples)
            }

            override fun onError(message: String) {
                scope.launch { fail(message) }
            }
        })
    }

    fun stopListening() {
        recorder.stop()
    }

    fun reportPermissionDenied() {
        setError("မိုက်ခရိုဖုန်း ခွင့်ပြုချက် မရှိပါ။ စက်ဆက်တင်မှ ခွင့်ပြုပြီးမှ ထပ်ကြိုးစားပါ။")
    }

    fun cancel() {
        recorder.cancel()
        speaker.stop()
        pausedForListening = false
        _state.update { it.copy(phase = VoicePhase.IDLE, amplitude = 0f) }
    }

    fun downloadModel() {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, error = null, download = com.shilapi.xcertplay.voice.asr.ModelProgress(0, -1)) }
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                installer.download { progress -> _state.update { it.copy(download = progress) } }
            }
            result.exceptionOrNull()?.let { error ->
                val cancelled = error.message == "Cancelled"
                _state.update {
                    it.copy(
                        busy = false,
                        download = null,
                        error = if (cancelled) "ဒေါင်းလုဒ် ရပ်လိုက်ပါပြီ။" else "မော်ဒယ် ဒေါင်းလုဒ် မအောင်မြင်ပါ။ ${error.message.orEmpty()}",
                    )
                }
            } ?: run {
                offline.close()
                _state.update { it.copy(busy = false, download = null, error = null) }
            }
            refresh()
        }
    }

    fun cancelDownload() {
        installer.cancel()
    }

    fun downloadTtsModel() {
        if (_state.value.busy) return
        _state.update {
            it.copy(busy = true, error = null, ttsDownload = com.shilapi.xcertplay.voice.asr.ModelProgress(0, MmsTtsModelInstaller.MODEL_SIZE_BYTES))
        }
        scope.launch {
            offlineTts.close()
            val result = withContext(Dispatchers.IO) {
                ttsInstaller.download { progress -> _state.update { it.copy(ttsDownload = progress) } }
            }
            result.exceptionOrNull()?.let { error ->
                val cancelled = error.message == "Cancelled"
                _state.update {
                    it.copy(
                        busy = false,
                        ttsDownload = null,
                        error = if (cancelled) "ဒေါင်းလုဒ် ရပ်လိုက်ပါပြီ။" else "အော့ဖ်လိုင်း TTS မော်ဒယ် ဒေါင်းလုဒ် မအောင်မြင်ပါ။ ${error.message.orEmpty()}",
                    )
                }
            } ?: run {
                _state.update { it.copy(busy = false, ttsDownload = null, error = null) }
            }
            refresh()
        }
    }

    fun cancelTtsModelDownload() {
        ttsInstaller.cancel()
    }

    fun deleteTtsModel() {
        if (_state.value.phase == VoicePhase.LISTENING || _state.value.busy) return
        offlineTts.close()
        ttsInstaller.delete()
        refresh()
    }

    fun deleteModel() {
        if (_state.value.phase == VoicePhase.LISTENING) return
        offline.close()
        installer.delete()
        refresh()
    }

    fun saveSettings(snapshot: AssistantSettingsSnapshot) {
        settings.mode = snapshot.mode
        settings.speakReplies = snapshot.speakReplies
        settings.autoListen = snapshot.autoListen
        settings.pauseMedia = snapshot.pauseMedia
        settings.onlineChat = snapshot.onlineChat
        settings.onlineTts = snapshot.onlineTts
        settings.online = snapshot.online
        refresh()
    }

    fun testVoice() {
        val text = "မြန်မာ အသံ စမ်းသပ်မှု အောင်မြင်ပါသည်။"
        speaker.speak(text, settings.online.takeIf { settings.onlineTts }, settings.onlineTts) { }
    }

    /** Runs a typed/example phrase through the same pipeline without opening the microphone. */
    fun submitText(text: String) {
        if (text.isBlank() || _state.value.phase == VoicePhase.THINKING) return
        if (_state.value.phase == VoicePhase.LISTENING) recorder.cancel()
        speaker.stop()
        _state.update {
            it.copy(
                phase = VoicePhase.THINKING,
                amplitude = 0f,
                error = null,
                messages = it.messages + VoiceMessage(VoiceRole.USER, text),
            )
        }
        scope.launch {
            val reply = try {
                execute(text)
            } catch (error: Exception) {
                "တောင်းဆိုချက်ကို မဆောင်ရွက်နိုင်ပါ။ ${error.message.orEmpty()}"
            }
            respond(reply)
        }
    }

    fun shutdown() {
        recorder.cancel()
        speaker.shutdown()
        offline.close()
        offlineTts.close()
        scope.cancel()
    }

    private fun handleUtterance(samples: ShortArray) {
        if (samples.size < VoiceRecorder.SAMPLE_RATE / 3) {
            scope.launch { fail("မကြားရပါ။ ခလုတ်ကို နှိပ်ပြီး ထပ်ပြောပါ။") }
            return
        }
        _state.update { it.copy(phase = VoicePhase.THINKING, amplitude = 0f, error = null) }
        scope.launch {
            val text = try {
                withContext(Dispatchers.Default) { transcribe(samples) }
            } catch (error: Exception) {
                fail(error.message ?: "အသံမှ စာသားသို့ ပြောင်းလဲမှု မအောင်မြင်ပါ။")
                return@launch
            }
            if (text.isBlank()) {
                fail("မကြားရပါ။ ခလုတ်ကို နှိပ်ပြီး ထပ်ပြောပါ။")
                return@launch
            }
            _state.update { it.copy(messages = it.messages + VoiceMessage(VoiceRole.USER, text)) }
            val reply = try {
                execute(text)
            } catch (error: Exception) {
                "တောင်းဆိုချက်ကို မဆောင်ရွက်နိုင်ပါ။ ${error.message.orEmpty()}"
            }
            respond(reply)
        }
    }

    private fun transcribe(samples: ShortArray): String {
        val status = _state.value.status
        val choice = settings.chooseEngine(installer.isInstalled(), status.onlineReady)
            ?: throw EngineUnavailable(missingEngineMessage())
        return when (choice) {
            EngineChoice.OFFLINE -> offline.transcribe(samples)
            EngineChoice.ONLINE -> OnlineBurmeseAsr(settings.online).transcribe(samples)
        }
    }

    private suspend fun execute(text: String): String {
        val command = CommandParser.parse(text)
        val reply = withContext(Dispatchers.Main.immediate) { runCommand(command) }
        if (command != AssistantCommand.Unknown) return reply
        if (settings.onlineChat && _state.value.status.onlineReady) {
            return try {
                withContext(Dispatchers.IO) { OnlineChat(settings.online).answer(text) }
            } catch (error: Exception) {
                "$reply\n${error.message.orEmpty()}"
            }
        }
        return reply
    }

    private fun runCommand(command: AssistantCommand): String = when (command) {
        AssistantCommand.PlayMusic -> {
            pausedForListening = false
            actions.play()
            "သီချင်း ဖွင့်ပေးလိုက်ပါပြီ။"
        }
        AssistantCommand.PauseMusic -> {
            pausedForListening = false
            actions.pause()
            "သီချင်း ခေတ္တရပ်ထားပါပြီ။"
        }
        AssistantCommand.NextTrack -> {
            pausedForListening = false
            actions.next()
            "နောက်တစ်ပုဒ် ပြောင်းပေးလိုက်ပါပြီ။"
        }
        AssistantCommand.PreviousTrack -> {
            pausedForListening = false
            actions.previous()
            "ရှေ့တစ်ပုဒ် ပြန်တီးပေးလိုက်ပါပြီ။"
        }
        AssistantCommand.VolumeUp -> { actions.volumeUp(); "အသံ မြှင့်ပေးလိုက်ပါပြီ။" }
        AssistantCommand.VolumeDown -> { actions.volumeDown(); "အသံ လျှော့ပေးလိုက်ပါပြီ။" }
        AssistantCommand.Mute -> { actions.mute(); "အသံ ပိတ်ထားပါပြီ။" }
        AssistantCommand.Unmute -> { actions.unmute(); "အသံ ပြန်ဖွင့်ပေးလိုက်ပါပြီ။" }
        AssistantCommand.OpenCarPlay -> if (actions.openCarPlay()) {
            "CarPlay ကို ဖွင့်ပေးလိုက်ပါပြီ။"
        } else {
            "CarPlay မချိတ်ဆက်ရသေးပါ။ ဖုန်းကို ချိတ်ပြီးမှ ထပ်ကြိုးစားပါ။"
        }
        AssistantCommand.OpenSettings -> { actions.openDiPlaySettings(); "ဆက်တင်များ ဖွင့်ပေးလိုက်ပါပြီ။" }
        AssistantCommand.GoHome -> { actions.goHome(); "ပင်မစာမျက်နှာသို့ သွားပါပြီ။" }
        is AssistantCommand.OpenApp -> {
            val label = actions.launchApp(command.name)
            if (label != null) "$label ကို ဖွင့်ပေးလိုက်ပါပြီ။"
            else "${command.name} ဆိုတဲ့ အက်ပ် မတွေ့ပါ။"
        }
        is AssistantCommand.Call -> if (actions.dial(command.target)) {
            "ဖုန်းခေါ်ဆိုမှု ဖွင့်ပေးလိုက်ပါပြီ။"
        } else {
            "ဖုန်းနံပါတ် သို့မဟုတ် ခေါ်လိုသူ၏ အမည်ကို ပြောပါ။"
        }
        AssistantCommand.TellTime -> MyanmarText.spokenTime()
        AssistantCommand.TellDate -> MyanmarText.spokenDate()
        AssistantCommand.WhatIsPlaying -> actions.nowPlaying()?.let { "အခု $it ကို တီးနေပါတယ်။" }
            ?: "အခုတီးနေတဲ့ သီချင်းအမည်ကို မသိပါ။"
        AssistantCommand.Help -> HELP
        AssistantCommand.StopListening -> { stopRequested = true; "ရပ်လိုက်ပါပြီ။" }
        AssistantCommand.Unknown -> HELP
    }

    private fun respond(reply: String) {
        _state.update {
            it.copy(
                phase = VoicePhase.SPEAKING,
                messages = it.messages + VoiceMessage(VoiceRole.ASSISTANT, reply),
            )
        }
        if (stopRequested || !settings.speakReplies) {
            finishTurn()
            return
        }
        speaker.speak(
            reply,
            settings.online.takeIf { settings.onlineTts },
            settings.onlineTts,
        ) {
            scope.launch { finishTurn() }
        }
    }

    private fun fail(message: String) {
        _state.update { it.copy(phase = VoicePhase.IDLE, amplitude = 0f, error = message) }
        if (pausedForListening) {
            actions.resumeMusic()
            pausedForListening = false
        }
    }

    private fun finishTurn() {
        if (pausedForListening) {
            actions.resumeMusic()
            pausedForListening = false
        }
        _state.update { it.copy(phase = VoicePhase.IDLE, amplitude = 0f) }
    }

    private fun setError(message: String) {
        _state.update { it.copy(error = message, phase = VoicePhase.IDLE) }
    }

    private fun missingEngineMessage(): String = when (settings.mode) {
        RecognitionMode.OFFLINE -> "အော့ဖ်လိုင်း မော်ဒယ် မရှိသေးပါ။ ဆက်တင်ထဲမှာ ဒေါင်းလုဒ်လုပ်ပါ။"
        RecognitionMode.ONLINE -> "အွန်လိုင်း ဝန်ဆောင်မှု မသတ်မှတ်ရသေးပါ သို့မဟုတ် အင်တာနက် မရပါ။"
        RecognitionMode.AUTO -> "အော့ဖ်လိုင်း မော်ဒယ် မရှိသေးပါ၊ အွန်လိုင်းလည်း မသတ်မှတ်ရသေးပါ။ ဆက်တင်ထဲမှာ ပြင်ဆင်ပါ။"
    }

    private fun networkOnline(): Boolean {
        val manager = appContext.getSystemService(ConnectivityManager::class.java) ?: return false
        val network = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    companion object {
        const val HELP =
            "ကျွန်ုပ် လုပ်နိုင်တာတွေ — သီချင်း ဖွင့် သို့မဟုတ် ရပ်၊ နောက်တစ်ပုဒ် ပြောင်း၊ " +
                "အသံ မြှင့် သို့မဟုတ် လျှော့၊ CarPlay ဖွင့်၊ အက်ပ် ဖွင့်၊ အချိန်နဲ့ ရက်စွဲ ပြော၊ ဆက်တင် ဖွင့်။ " +
                "ဥပမာ — “သီချင်း ဖွင့်ပါ”၊ “အသံ မြှင့်ပါ”၊ “YouTube ဖွင့်ပါ”။"
    }
}
