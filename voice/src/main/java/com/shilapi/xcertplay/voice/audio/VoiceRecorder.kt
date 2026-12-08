package com.shilapi.xcertplay.voice.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import java.util.ArrayDeque
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max

/**
 * Records one utterance from the head-unit microphone.
 *
 * The detector decides when speech starts and ends, so the driver taps once and then talks. The
 * recorder keeps 300 ms before the first speech frame (the detector needs that long to be sure)
 * and trims the silence after the last one.
 */
class VoiceRecorder(private val context: Context) {
    interface Callback {
        fun onAmplitude(level: Float)
        fun onSpeechStart()
        fun onFinished(samples: ShortArray)
        fun onError(message: String)
    }

    private var record: AudioRecord? = null
    private var thread: Thread? = null
    private val delivered = AtomicBoolean(false)

    @Volatile private var active = false

    val isRecording: Boolean get() = active

    fun start(callback: Callback) {
        if (active) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            callback.onError("မိုက်ခရိုဖုန်း ခွင့်ပြုချက် မရှိပါ။")
            return
        }
        val recorder = openRecorder()
        if (recorder == null) {
            callback.onError("မိုက်ခရိုဖုန်းကို အသုံးပြုနိုင်ခြင်း မရှိပါ။ အခြားအက်ပ်က ယူထားနိုင်ပါသည်။")
            return
        }
        try {
            recorder.startRecording()
        } catch (error: IllegalStateException) {
            recorder.release()
            callback.onError("မိုက်ခရိုဖုန်း မစတင်နိုင်ပါ။")
            return
        }
        if (recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
            recorder.release()
            callback.onError("မိုက်ခရိုဖုန်း မစတင်နိုင်ပါ။")
            return
        }
        record = recorder
        delivered.set(false)
        active = true
        thread = Thread({ capture(recorder, callback) }, "diplay-voice-record").apply {
            isDaemon = true
            start()
        }
    }

    /** Ends the utterance now and delivers what was captured. */
    fun stop() {
        if (!active) return
        runCatching { record?.stop() }
    }

    /** Ends without delivering anything (screen closed, permission lost). */
    fun cancel() {
        active = false
        runCatching { record?.stop() }
        runCatching { thread?.join(400) }
        runCatching { record?.release() }
        record = null
        thread = null
        delivered.set(true)
    }

    private fun capture(recorder: AudioRecord, callback: Callback) {
        val frameSamples = 320
        val frame = ShortArray(frameSamples)
        val pending = ShortArray(frameSamples * 2)
        var pendingSize = 0
        val detector = VoiceActivityDetector(sampleRate = SAMPLE_RATE, frameSamples = frameSamples)
        val preRoll = ArrayDeque<ShortArray>()
        val collected = ArrayList<ShortArray>(600)
        var lastSpeechFrame = -1
        var lastAmplitudeReport = 0L
        var finished = false

        fun emitFinished(samples: ShortArray) {
            if (!delivered.compareAndSet(false, true)) return
            active = false
            callback.onFinished(samples)
        }

        fun finish() {
            if (finished) return
            finished = true
            active = false
            runCatching { recorder.stop() }
            // Keep 300 ms after the last speech frame; anything later is the car's noise floor.
            val keep = if (lastSpeechFrame >= 0) (lastSpeechFrame + 15).coerceAtMost(collected.size) else collected.size
            var size = 0
            for (i in 0 until keep) size += collected[i].size
            val output = ShortArray(size)
            var offset = 0
            for (i in 0 until keep) {
                collected[i].copyInto(output, offset)
                offset += collected[i].size
            }
            emitFinished(output)
        }

        try {
            while (active && !finished) {
                val read = recorder.read(frame, 0, frame.size, AudioRecord.READ_BLOCKING)
                if (read < 0) {
                    if (read == AudioRecord.ERROR_DEAD_OBJECT) {
                        if (!delivered.compareAndSet(false, true)) return
                        active = false
                        callback.onError("မိုက်ခရိုဖုန်း ချိတ်ဆက်မှု ပြတ်သွားပါသည်။")
                        return
                    }
                    continue
                }
                if (read == 0) continue
                frame.copyInto(pending, pendingSize, 0, read)
                pendingSize += read
                if (pendingSize < frameSamples) continue
                val chunk = pending.copyOf(frameSamples)
                pending.copyInto(pending, 0, frameSamples, pendingSize)
                pendingSize -= frameSamples

                val level = detector.levelDb(chunk)
                val now = System.currentTimeMillis()
                if (now - lastAmplitudeReport >= 50) {
                    lastAmplitudeReport = now
                    callback.onAmplitude(((level + 60.0) / 60.0).toFloat().coerceIn(0f, 1f))
                }
                when (detector.onFrame(chunk)) {
                    VoiceActivityDetector.Event.WAIT -> {
                        preRoll.addLast(chunk)
                        while (preRoll.size > 15) preRoll.removeFirst()
                    }
                    VoiceActivityDetector.Event.START -> {
                        collected.addAll(preRoll)
                        preRoll.clear()
                        collected.add(chunk)
                        lastSpeechFrame = collected.size - 1
                        callback.onSpeechStart()
                    }
                    VoiceActivityDetector.Event.CONTINUE -> {
                        collected.add(chunk)
                        if (level > detector.speechThresholdDb) lastSpeechFrame = collected.size - 1
                    }
                    VoiceActivityDetector.Event.END -> {
                        collected.add(chunk)
                        finish()
                    }
                }
                if (!finished && collected.isNotEmpty() && collected.size * 20 >= 12_000) finish()
            }
            if (!finished) {
                // stop() was called: close the utterance with whatever was captured.
                finish()
            }
        } catch (error: Exception) {
            if (!delivered.compareAndSet(false, true)) return
            active = false
            callback.onError("အသံ ဖမ်းယူမှု မအောင်မြင်ပါ။")
        } finally {
            runCatching { recorder.release() }
            record = null
        }
    }

    private fun openRecorder(): AudioRecord? {
        val channel = AudioFormat.CHANNEL_IN_MONO
        val encoding = AudioFormat.ENCODING_PCM_16BIT
        val minBuffer = AudioRecord.getMinBufferSize(SAMPLE_RATE, channel, encoding)
        if (minBuffer <= 0) return null
        val bufferBytes = max(minBuffer, 320 * 8 * 2)
        // VOICE_RECOGNITION adds the head unit's noise suppression and AGC when its DSP offers it.
        val sources = intArrayOf(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.MIC,
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
        )
        for (source in sources) {
            var candidate: AudioRecord? = null
            try {
                candidate = AudioRecord.Builder()
                    .setAudioSource(source)
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(SAMPLE_RATE)
                            .setEncoding(encoding)
                            .setChannelMask(channel)
                            .build(),
                    )
                    .setBufferSizeInBytes(bufferBytes)
                    .build()
                if (candidate.state == AudioRecord.STATE_INITIALIZED) return candidate
            } catch (error: Exception) {
                // The next source may still work; some head units reject VOICE_RECOGNITION.
            }
            runCatching { candidate?.release() }
        }
        return null
    }

    companion object {
        const val SAMPLE_RATE = 16_000
    }
}
