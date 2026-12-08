package com.shilapi.xcertplay.voice.asr

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class ModelProgress(val downloaded: Long, val total: Long) {
    val percent: Int get() = if (total > 0) ((downloaded * 100) / total).toInt().coerceIn(0, 100) else 0
}

/**
 * Owns the 78 MB Burmese acoustic model. The 60 KB syllable vocabulary ships in the APK, so the
 * driver downloads one file, and can also side-load it from a USB stick for a car without data.
 */
class ModelInstaller(private val context: Context) {
    val dir: File = File(context.filesDir, "voice/asr")
    val modelFile: File = File(dir, MODEL_NAME)
    val vocabFile: File = File(dir, VOCAB_NAME)

    @Volatile private var cancelled = false

    fun isInstalled(): Boolean {
        ensureVocabulary()
        return modelFile.isFile && modelFile.length() >= MIN_MODEL_BYTES
    }

    fun installedBytes(): Long = if (modelFile.isFile) modelFile.length() else 0L

    fun ensureVocabulary() {
        if (vocabFile.isFile && vocabFile.length() > 1_000) return
        runCatching {
            dir.mkdirs()
            context.assets.open("freococo-vocab.json").use { input ->
                FileOutputStream(vocabFile).use { output -> input.copyTo(output) }
            }
        }
    }

    fun cancel() {
        cancelled = true
    }

    fun download(onProgress: (ModelProgress) -> Unit): Result<Unit> {
        cancelled = false
        return runCatching {
            dir.mkdirs()
            ensureVocabulary()
            if (dir.usableSpace < REQUIRED_SPACE_BYTES) {
                throw IOException("Not enough free space for the offline model")
            }
            val part = File(dir, "$MODEL_NAME.part")
            part.delete()
            val connection = (URL(MODEL_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 45_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "DiPlay-voice/1.0")
            }
            try {
                val code = connection.responseCode
                if (code !in 200..299) throw IOException("Model download failed (HTTP $code)")
                val total = connection.contentLengthLong.takeIf { it > 0 } ?: -1L
                var copied = 0L
                var lastReport = 0L
                connection.inputStream.use { input ->
                    FileOutputStream(part).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            if (cancelled) throw IOException("Cancelled")
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            copied += read
                            if (copied - lastReport >= 512 * 1024) {
                                lastReport = copied
                                onProgress(ModelProgress(copied, total))
                            }
                        }
                        output.fd.sync()
                    }
                }
                if (copied < MIN_MODEL_BYTES) throw IOException("The downloaded model is incomplete")
                onProgress(ModelProgress(copied, if (total > 0) total else copied))
                verifyOrThrow(part)
                if (!part.renameTo(modelFile)) {
                    part.copyTo(modelFile, overwrite = true)
                    part.delete()
                }
            } finally {
                connection.disconnect()
                if (cancelled) part.delete()
            }
        }
    }

    fun importFrom(uri: Uri): Result<Unit> {
        cancelled = false
        return runCatching {
            dir.mkdirs()
            ensureVocabulary()
            val part = File(dir, "$MODEL_NAME.part")
            part.delete()
            val input = context.contentResolver.openInputStream(uri)
                ?: throw IOException("The selected file cannot be read")
            input.use { source ->
                FileOutputStream(part).use { output -> copyCancellable(source, output) }
            }
            if (part.length() < MIN_MODEL_BYTES) throw IOException("The selected file is not the Burmese model")
            verifyOrThrow(part)
            if (!part.renameTo(modelFile)) {
                part.copyTo(modelFile, overwrite = true)
                part.delete()
            }
        }
    }

    fun delete() {
        modelFile.delete()
        File(dir, "$MODEL_NAME.part").delete()
    }

    private fun copyCancellable(input: InputStream, output: FileOutputStream) {
        val buffer = ByteArray(64 * 1024)
        while (true) {
            if (cancelled) throw IOException("Cancelled")
            val read = input.read(buffer)
            if (read <= 0) break
            output.write(buffer, 0, read)
        }
    }

    private fun verifyOrThrow(file: File) {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(256 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        if (actual != MODEL_SHA256) {
            file.delete()
            throw IOException("The model file failed its checksum")
        }
    }

    companion object {
        const val MODEL_NAME = "freococo.onnx"
        const val VOCAB_NAME = "vocab.json"
        const val MODEL_URL =
            "https://huggingface.co/thura2/freococo-myanmar-asr-onnx/resolve/main/freococo.onnx"
        const val MODEL_SHA256 = "07f445eb6fd7b558e3d59accd8bdbd579f4af13ef15cd2efb8d271eca0209a3c"
        private const val MIN_MODEL_BYTES = 70L * 1024 * 1024
        private const val REQUIRED_SPACE_BYTES = 120L * 1024 * 1024
    }
}
