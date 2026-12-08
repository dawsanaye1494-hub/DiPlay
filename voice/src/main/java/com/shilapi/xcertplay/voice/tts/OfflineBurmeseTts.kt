package com.shilapi.xcertplay.voice.tts

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.Closeable
import java.io.File
import java.nio.FloatBuffer
import java.nio.LongBuffer
import java.util.ArrayList
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** CPU-only Burmese VITS inference. The graph and token list are loaded from app-private storage. */
class OfflineBurmeseTts(private val directory: File) : Closeable {
    @Volatile private var session: OrtSession? = null
    private var encoder: MmsTextEncoder? = null
    private val environment = OrtEnvironment.getEnvironment()

    val isReady: Boolean
        get() = File(directory, MmsTtsModelInstaller.MODEL_NAME).isFile &&
            File(directory, MmsTtsModelInstaller.MODEL_NAME).length() == MmsTtsModelInstaller.MODEL_SIZE_BYTES

    @Synchronized
    fun load() {
        if (session != null) return
        val model = File(directory, MmsTtsModelInstaller.MODEL_NAME)
        val tokens = File(directory, MmsTtsModelInstaller.TOKENS_NAME)
        require(model.isFile && model.length() == MmsTtsModelInstaller.MODEL_SIZE_BYTES) {
            "The offline Burmese voice model is not downloaded"
        }
        require(tokens.isFile) { "The offline Burmese voice token list is missing" }
        val parsed = tokens.bufferedReader(Charsets.UTF_8).use(MmsTextEncoder::from)
        val options = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(Runtime.getRuntime().availableProcessors().coerceIn(1, 4))
            setInterOpNumThreads(1)
            setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
        }
        try {
            val loaded = environment.createSession(model.absolutePath, options)
            encoder = parsed
            session = loaded
        } finally {
            options.close()
        }
    }

    @Synchronized
    fun synthesize(text: String): ShortArray {
        load()
        val ids = checkNotNull(encoder).encode(text)
        require(ids.isNotEmpty()) { "No Burmese text was available for offline speech" }
        require(ids.size <= MAX_TOKEN_COUNT) { "Reply is too long for offline Burmese speech" }
        val active = checkNotNull(session)
        val x = OnnxTensor.createTensor(environment, LongBuffer.wrap(ids), longArrayOf(1, ids.size.toLong()))
        val xLength = OnnxTensor.createTensor(environment, LongBuffer.wrap(longArrayOf(ids.size.toLong())), longArrayOf(1))
        val noiseScale = floatTensor(0.667f)
        val lengthScale = floatTensor(1.0f)
        val noiseScaleW = floatTensor(0.8f)
        try {
            val inputs = mapOf(
                "x" to x,
                "x_length" to xLength,
                "noise_scale" to noiseScale,
                "length_scale" to lengthScale,
                "noise_scale_w" to noiseScaleW,
            )
            active.run(inputs).use { result ->
                val waveform = collectFloats(result[0].value)
                require(waveform.isNotEmpty()) { "Offline TTS produced no audio" }
                val peak = waveform.maxOf(::abs).coerceAtLeast(MIN_PEAK)
                val gain = min(TARGET_PEAK / peak, MAX_GAIN)
                return ShortArray(waveform.size) { index ->
                    (waveform[index].coerceIn(-1f, 1f) * gain)
                        .coerceIn(-1f, 1f)
                        .times(Short.MAX_VALUE)
                        .toInt()
                        .toShort()
                }
            }
        } finally {
            x.close()
            xLength.close()
            noiseScale.close()
            lengthScale.close()
            noiseScaleW.close()
        }
    }

    private fun floatTensor(value: Float): OnnxTensor = OnnxTensor.createTensor(
        environment,
        FloatBuffer.wrap(floatArrayOf(value)),
        longArrayOf(1),
    )

    private fun collectFloats(value: Any?): FloatArray {
        val values = ArrayList<Float>()
        fun visit(item: Any?) {
            when (item) {
                is FloatArray -> item.forEach(values::add)
                is Array<*> -> item.forEach(::visit)
                is Iterable<*> -> item.forEach(::visit)
                is Number -> values += item.toFloat()
            }
        }
        visit(value)
        return FloatArray(values.size) { values[it] }
    }

    @Synchronized
    override fun close() {
        runCatching { session?.close() }
        session = null
        encoder = null
    }

    companion object {
        const val SAMPLE_RATE = 16_000
        const val MODEL_CREDIT = "Burmese TTS: Meta MMS-TTS-MYA · CC-BY-NC 4.0; ONNX export by Will Wade."
        private const val MAX_TOKEN_COUNT = 512
        private const val TARGET_PEAK = 0.82f
        private const val MAX_GAIN = 8.0f
        private const val MIN_PEAK = 0.0001f
    }
}
