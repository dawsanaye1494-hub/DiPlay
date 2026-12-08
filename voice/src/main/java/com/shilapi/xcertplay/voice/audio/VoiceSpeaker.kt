package com.shilapi.xcertplay.voice.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.shilapi.xcertplay.voice.OnlineConfig
import com.shilapi.xcertplay.voice.asr.OnlineException
import com.shilapi.xcertplay.voice.asr.OnlineTts
import java.io.File
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max

/**
 * Speaks replies with the head unit's own Burmese voice when it has one. Many Chinese head units
 * ship only Chinese/English TTS, so an optional cloud voice stands in; the screen always shows the
 * reply as text either way.
 */
class VoiceSpeaker(private val context: Context) {
    private val main = Handler(Looper.getMainLooper())
    private val initLatch = CountDownLatch(1)
    private var tts: TextToSpeech? = null
    private var mediaPlayer: MediaPlayer? = null
    private var doneTimeout: Runnable? = null

    @Volatile private var prepared = false
    @Volatile private var burmeseVoice: Boolean? = null

    fun prepare() {
        if (prepared) return
        prepared = true
        tts = TextToSpeech(context.applicationContext) { status ->
            val engine = tts
            if (status == TextToSpeech.SUCCESS && engine != null) {
                val result = runCatching { engine.setLanguage(Burmese) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
                burmeseVoice = result == TextToSpeech.LANG_AVAILABLE ||
                    result == TextToSpeech.LANG_COUNTRY_AVAILABLE ||
                    result == TextToSpeech.LANG_COUNTRY_VAR_AVAILABLE
                runCatching {
                    engine.setSpeechRate(0.95f)
                    engine.setPitch(1.0f)
                }
            } else {
                burmeseVoice = false
            }
            initLatch.countDown()
        }
    }

    /** null while the engine is still starting; false means the device has no Burmese voice. */
    fun burmeseAvailable(): Boolean? = burmeseVoice

    /**
     * Speaks [text]. [onDone] runs exactly once, on the main thread, after the audio ends or after
     * a bounded timeout, so the assistant can never stay stuck in "speaking".
     */
    fun speak(text: String, online: OnlineConfig?, allowOnline: Boolean, onDone: () -> Unit) {
        prepare()
        val finished = AtomicBoolean(false)
        fun finish() {
            if (!finished.compareAndSet(false, true)) return
            main.removeCallbacksAndMessages(null)
            onDone()
        }
        val timeout = Runnable { finish() }
        doneTimeout = timeout
        main.postDelayed(timeout, max(8_000L, text.length * 140L).coerceAtMost(30_000L))

        Thread({
            initLatch.await(6, TimeUnit.SECONDS)
            val engine = tts
            val localVoice = burmeseVoice == true
            if (localVoice && engine != null) {
                main.post {
                    val id = "diplay-voice-${System.nanoTime()}"
                    engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) = Unit
                        override fun onDone(utteranceId: String?) = finish()
                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) = finish()
                        override fun onError(utteranceId: String?, errorCode: Int) = finish()
                    })
                    val queued = engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
                    if (queued != TextToSpeech.SUCCESS) finish()
                }
                return@Thread
            }
            if (allowOnline && online != null && online.configured) {
                try {
                    val audio = OnlineTts(online).synthesize(text)
                    main.post { playCloud(audio, ::finish) }
                    return@Thread
                } catch (_: OnlineException) {
                    // Fall through to text only.
                } catch (_: Exception) {
                    // Fall through to text only.
                }
            }
            main.post { finish() }
        }, "diplay-voice-speak").apply { isDaemon = true }.start()
    }

    private fun playCloud(audio: ByteArray, onDone: () -> Unit) {
        stopCloud()
        runCatching {
            val file = File(context.cacheDir, "voice_reply.mp3").apply { writeBytes(audio) }
            mediaPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                setDataSource(file.absolutePath)
                setOnCompletionListener {
                    stopCloud()
                    onDone()
                }
                setOnErrorListener { _, _, _ ->
                    stopCloud()
                    onDone()
                    true
                }
                prepare()
                start()
            }
        }.onFailure { onDone() }
    }

    fun stop() {
        doneTimeout?.let { main.removeCallbacks(it) }
        doneTimeout = null
        runCatching { tts?.stop() }
        stopCloud()
    }

    private fun stopCloud() {
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
    }

    fun shutdown() {
        stop()
        runCatching { tts?.shutdown() }
        tts = null
    }

    private companion object {
        val Burmese: Locale = Locale("my", "MM")
    }
}
