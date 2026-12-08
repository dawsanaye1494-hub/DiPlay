package com.shilapi.xcertplay.voice.asr

import com.shilapi.xcertplay.voice.OnlineConfig
import org.json.JSONObject
import java.io.DataOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL

class OnlineException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Small client for the OpenAI-compatible endpoints (OpenAI, Groq, a self-hosted gateway...).
 * Multipart is written by hand so the module needs no HTTP library.
 */
internal object OnlineHttp {
    fun postJson(config: OnlineConfig, path: String, payload: JSONObject, timeoutMs: Int = 60_000): JSONObject =
        JSONObject(String(request(config, path, payload.toString().toByteArray(), "application/json", timeoutMs), Charsets.UTF_8))

    fun postForBytes(config: OnlineConfig, path: String, payload: JSONObject, timeoutMs: Int = 60_000): ByteArray =
        request(config, path, payload.toString().toByteArray(), "application/json", timeoutMs)

    fun postMultipart(
        config: OnlineConfig,
        path: String,
        fields: Map<String, String>,
        fileField: String,
        fileName: String,
        mime: String,
        file: ByteArray,
        timeoutMs: Int = 120_000,
    ): JSONObject {
        val boundary = "DiPlayVoice" + System.nanoTime().toString(16)
        val body = java.io.ByteArrayOutputStream(file.size + 4096)
        DataOutputStream(body).use { out ->
            for ((name, value) in fields) {
                out.writeBytes("--$boundary\r\n")
                out.writeBytes("Content-Disposition: form-data; name=\"$name\"\r\n\r\n")
                out.write(value.toByteArray(Charsets.UTF_8))
                out.writeBytes("\r\n")
            }
            out.writeBytes("--$boundary\r\n")
            out.writeBytes("Content-Disposition: form-data; name=\"$fileField\"; filename=\"$fileName\"\r\n")
            out.writeBytes("Content-Type: $mime\r\n\r\n")
            out.write(file)
            out.writeBytes("\r\n--$boundary--\r\n")
        }
        return JSONObject(String(request(config, path, body.toByteArray(), "multipart/form-data; boundary=$boundary", timeoutMs), Charsets.UTF_8))
    }

    private fun request(
        config: OnlineConfig,
        path: String,
        body: ByteArray,
        contentType: String,
        timeoutMs: Int,
    ): ByteArray {
        if (!config.configured) throw OnlineException("အွန်လိုင်း ဝန်ဆောင်မှု မသတ်မှတ်ရသေးပါ။")
        val connection = try {
            (URL(config.endpoint(path)).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 15_000
                readTimeout = timeoutMs
                setRequestProperty("Content-Type", contentType)
                setRequestProperty("Accept", "application/json, audio/*")
                setRequestProperty("Authorization", "Bearer ${config.apiKey}")
                setRequestProperty("User-Agent", "DiPlay-voice/1.0")
            }
        } catch (error: IOException) {
            throw OnlineException("အွန်လိုင်း လိပ်စာ မမှန်ပါ။", error)
        }
        try {
            connection.outputStream.use { it.write(body) }
            val code = connection.responseCode
            if (code !in 200..299) {
                val detail = runCatching { connection.errorStream?.bufferedReader()?.use { it.readText() } }
                    .getOrNull().orEmpty().take(300)
                throw OnlineException(messageFor(code, detail))
            }
            return connection.inputStream.use { it.readBytes() }
        } catch (timeout: SocketTimeoutException) {
            throw OnlineException("အွန်လိုင်း ဆက်သွယ်မှု အချိန်ကျော်သွားပါသည်။", timeout)
        } catch (error: OnlineException) {
            throw error
        } catch (error: IOException) {
            throw OnlineException("အင်တာနက် ချိတ်ဆက်မှု မရပါ။", error)
        } finally {
            connection.disconnect()
        }
    }

    private fun messageFor(code: Int, detail: String): String = when (code) {
        401 -> "API key မမှန်ပါ။ (401)"
        403 -> "အွန်လိုင်း ဝန်ဆောင်မှုက ခွင့်မပြုပါ။ (403)"
        404 -> "အွန်လိုင်း ဝန်ဆောင်မှု လိပ်စာ သို့မဟုတ် မော်ဒယ်အမည် မမှန်ပါ။ (404)"
        429 -> "အသုံးပြုမှု ကန့်သတ်ချက် ပြည့်နေပါသည်။ (429)"
        else -> "အွန်လိုင်း ဆက်သွယ်မှု မအောင်မြင်ပါ။ (HTTP $code)" +
            if (detail.isBlank()) "" else "\n${detail.trim()}"
    }
}
