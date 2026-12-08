package com.shilapi.xcertplay.voice.audio

import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Energy-based endpointing for one 16 kHz mono microphone stream.
 *
 * A head unit's microphone has a different noise floor in every car, so the detector calibrates on
 * the first [calibrationFrames] frames and then needs [startFrames] consecutive frames above the
 * calibrated threshold before it calls the utterance started. It ends after [silenceMs] of quiet,
 * so the driver does not have to tap the screen again.
 */
class VoiceActivityDetector(
    private val sampleRate: Int = 16_000,
    private val frameSamples: Int = 320,
    private val calibrationFrames: Int = 15,
    private val startFrames: Int = 3,
    private val silenceMs: Int = 900,
    private val maxMs: Int = 12_000,
    private val minSpeechMs: Int = 350,
) {
    enum class Event { WAIT, START, CONTINUE, END }

    private var calibrationSum = 0.0
    private var calibrationSeen = 0
    private var thresholdDb = -42.0
    private var above = 0
    private var below = 0
    private var speechFrames = 0
    private var totalFrames = 0

    var started = false
        private set
    var finished = false
        private set

    /** The calibrated speech threshold; [Double.NaN] until calibration ends. */
    val speechThresholdDb: Double get() = if (calibrationSeen >= calibrationFrames) thresholdDb else Double.NaN

    val frameMillis: Int get() = frameSamples * 1000 / sampleRate

    fun reset() {
        calibrationSum = 0.0
        calibrationSeen = 0
        thresholdDb = -42.0
        above = 0
        below = 0
        speechFrames = 0
        totalFrames = 0
        started = false
        finished = false
    }

    fun levelDb(frame: ShortArray): Double {
        if (frame.isEmpty()) return -120.0
        var sum = 0.0
        for (sample in frame) {
            val value = sample / 32768.0
            sum += value * value
        }
        val rms = sqrt(sum / frame.size)
        return 20.0 * log10(max(rms, 1e-7))
    }

    fun onFrame(frame: ShortArray): Event {
        val level = levelDb(frame)
        if (calibrationSeen < calibrationFrames) {
            val rms = 10.0.pow(level / 20.0)
            calibrationSum += rms * rms
            calibrationSeen++
            if (calibrationSeen == calibrationFrames) {
                val floor = 10.0 * log10(max(calibrationSum / calibrationFrames, 1e-12))
                // A very quiet cabin would otherwise set the threshold at the noise floor and
                // start on every compressor hiss; -42 dBFS is the lowest useful speaking level.
                thresholdDb = max(floor + 9.0, -42.0)
            }
            return Event.WAIT
        }

        totalFrames++
        if (level > thresholdDb) {
            above++
            below = 0
        } else {
            above = 0
            below++
        }

        if (!started) {
            if (above >= startFrames) {
                started = true
                speechFrames = above
                return Event.START
            }
            return Event.WAIT
        }

        speechFrames = if (level > thresholdDb) speechFrames + 1 else speechFrames
        val silenceFrames = silenceMs / frameMillis
        if (below >= silenceFrames) {
            return if (speechFrames * frameMillis >= minSpeechMs) {
                finished = true
                Event.END
            } else {
                // A door slam is not speech: go back to waiting without closing the session.
                started = false
                speechFrames = 0
                above = 0
                Event.WAIT
            }
        }
        if (totalFrames * frameMillis >= maxMs) {
            finished = true
            return Event.END
        }
        return Event.CONTINUE
    }
}

private fun Double.pow(exponent: Double): Double = Math.pow(this, exponent)
