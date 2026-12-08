package com.shilapi.xcertplay.voice.tts

import android.content.Context
import com.shilapi.xcertplay.voice.asr.ModelProgress
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Installs the optional Burmese MMS-VITS graph in app-private storage. */
class MmsTtsModelInstaller(context: Context) {
    val directory = File(context.filesDir, "voice/tts/mms-mya")
    val modelFile = File(directory, MODEL_NAME)
    val tokensFile = File(directory, TOKENS_NAME)
    private val assets = context.applicationContext.assets

    @Volatile private var cancelled = false

    fun isInstalled(): Boolean {
        ensureTokens()
        return modelFile.isFile && modelFile.length() == MODEL_SIZE_BYTES
    }

    fun cancel() {
        cancelled = true
    }

    fun download(onProgress: (ModelProgress) -> Unit): Result<Unit> {
        cancelled = false
        return runCatching {
            if (!directory.exists() && !directory.mkdirs()) {
                throw IOException("Could not create private TTS model directory")
            }
            ensureTokens()
            val needed = MODEL_SIZE_BYTES * 2 + 32L * 1024 * 1024
            if (directory.usableSpace < needed) {
                throw IOException("At least 250 MiB of free space is needed for model download")
            }
            val part = File(directory, "$MODEL_NAME.part")
            part.delete()
            val connection = (URL(MODEL_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 60_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "DiPlay-voice/1.0")
            }
            try {
                val code = connection.responseCode
                if (code !in 200..299) throw IOException("TTS model download failed (HTTP $code)")
                var copied = 0L
                var lastReport = 0L
                connection.inputStream.use { input ->
                    FileOutputStream(part).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            if (cancelled) throw IOException("Cancelled")
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            copied += read
                            if (copied - lastReport >= 512 * 1024) {
                                lastReport = copied
                                onProgress(ModelProgress(copied, MODEL_SIZE_BYTES))
                            }
                        }
                        output.fd.sync()
                    }
                }
                if (copied != MODEL_SIZE_BYTES) throw IOException("The TTS model download is incomplete")
                onProgress(ModelProgress(copied, MODEL_SIZE_BYTES))
                verifySha256(part)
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

    fun delete() {
        modelFile.delete()
        File(directory, "$MODEL_NAME.part").delete()
    }

    private fun ensureTokens() {
        if (tokensFile.isFile && tokensFile.length() == TOKENS_SIZE_BYTES) return
        directory.mkdirs()
        val part = File(directory, "$TOKENS_NAME.part")
        assets.open(TOKENS_ASSET).use { input ->
            FileOutputStream(part).use { output ->
                input.copyTo(output)
                output.fd.sync()
            }
        }
        if (part.length() != TOKENS_SIZE_BYTES || sha256(part) != TOKENS_SHA256) {
            part.delete()
            throw IOException("The bundled TTS token list failed its checksum")
        }
        if (!part.renameTo(tokensFile)) {
            part.copyTo(tokensFile, overwrite = true)
            part.delete()
        }
    }

    private fun verifySha256(file: File) {
        if (sha256(file) != MODEL_SHA256) {
            file.delete()
            throw IOException("The TTS model failed its SHA-256 checksum")
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(256 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        const val MODEL_NAME = "mms-mya.onnx"
        const val TOKENS_NAME = "tokens.txt"
        const val TOKENS_ASSET = "mms-mya-tokens.txt"
        const val MODEL_SIZE_BYTES = 114_031_620L
        const val MODEL_URL =
            "https://huggingface.co/willwade/mms-tts-multilingual-models-onnx/resolve/" +
                "4f49fc254f11ddb0e35fbf25b6e48b04463a6779/mya/model.onnx"
        const val MODEL_SHA256 = "2dd0874209259565df110160dbad655bbb09855d8210882b640f0fc82bd4a42a"
        const val TOKENS_SHA256 = "cd0a6ecfb0c91dde4d8ced1a6f8d18a7bc48086a438a179ae00230b86d5e76e3"
        const val TOKENS_SIZE_BYTES = 385L
        private const val REQUIRED_SPACE_MARGIN_BYTES = 32L * 1024 * 1024
    }
}
