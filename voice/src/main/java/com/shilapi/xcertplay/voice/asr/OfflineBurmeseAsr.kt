package com.shilapi.xcertplay.voice.asr

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import org.json.JSONObject
import java.io.Closeable
import java.io.File
import java.nio.FloatBuffer

/**
 * On-device Burmese/English recognition with freococo's CTC model.
 *
 * The ONNX graph contains its own log-mel front end and takes 16 kHz mono float samples in
 * [-1, 1]. It returns one greedy syllable id per frame, so no beam search or language model is
 * needed here. Audio never leaves the head unit.
 *
 * Model: "freococo/myanmar_asr" by freococo, Apache-2.0, ONNX export by thura2.
 */
class OfflineBurmeseAsr(private val directory: File) : Closeable {
    private var environment: OrtEnvironment? = null
    private var session: OrtSession? = null
    private var inputName: String = "audio"
    private var vocabulary: Array<String> = emptyArray()

    val isReady: Boolean get() = session != null

    @Synchronized
    fun load() {
        if (session != null) return
        val model = File(directory, ModelInstaller.MODEL_NAME)
        val vocab = File(directory, ModelInstaller.VOCAB_NAME)
        require(model.isFile) { "The offline model is not downloaded" }
        require(vocab.isFile) { "The offline vocabulary is missing" }
        vocabulary = readVocabulary(vocab)
        val env = OrtEnvironment.getEnvironment()
        val options = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(Runtime.getRuntime().availableProcessors().coerceIn(1, 4))
            setInterOpNumThreads(1)
            setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
        }
        val created = env.createSession(model.absolutePath, options)
        inputName = created.inputNames.firstOrNull() ?: "audio"
        environment = env
        session = created
    }

    fun transcribe(samples: ShortArray): String {
        if (samples.size < SAMPLE_RATE / 4) return ""
        load()
        val env = environment ?: return ""
        val active = session ?: return ""
        val audio = FloatArray(samples.size) { samples[it] / 32768.0f }
        OnnxTensor.createTensor(env, FloatBuffer.wrap(audio), longArrayOf(1, audio.size.toLong())).use { tensor ->
            active.run(mapOf(inputName to tensor)).use { result ->
                val ids = result[0].value.toIdArray()
                return decode(ids)
            }
        }
    }

    private fun decode(ids: LongArray): String {
        return CtcDecoder.decode(ids, vocabulary)
    }

    private fun readVocabulary(file: File): Array<String> {
        val json = JSONObject(file.readText())
        var max = 0
        val keys = json.keys()
        while (keys.hasNext()) {
            val id = json.optInt(keys.next(), -1)
            if (id > max) max = id
        }
        val values = Array(max + 1) { "" }
        val iterator = json.keys()
        while (iterator.hasNext()) {
            val key = iterator.next()
            val id = json.optInt(key, -1)
            if (id in values.indices) values[id] = key
        }
        return values
    }

    override fun close() {
        runCatching { session?.close() }
        session = null
        environment = null
    }

    companion object {
        const val SAMPLE_RATE = 16_000
        const val CREDIT = "Offline recognition: freococo/myanmar_asr (Apache-2.0)"
    }
}

private fun Any?.toIdArray(): LongArray = when (this) {
    is LongArray -> this
    is Array<*> -> (firstOrNull() as? LongArray) ?: LongArray(0)
    is IntArray -> LongArray(size) { this[it].toLong() }
    else -> LongArray(0)
}
