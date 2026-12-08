package com.shilapi.xcertplay.voice.asr

/** No recognition engine can run: the offline model is absent and no cloud service is configured. */
class EngineUnavailable(message: String) : Exception(message)
