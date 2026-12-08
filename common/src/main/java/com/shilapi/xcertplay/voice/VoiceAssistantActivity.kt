package com.shilapi.xcertplay.voice

import android.Manifest
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.WindowCompat
import com.shilapi.xcertplay.DiPlayVoiceCarActions
import com.shilapi.xcertplay.voice.ui.VoiceAssistantScreen

/**
 * Full-screen voice assistant. It opens over CarPlay, records only while it is in front, and
 * releases the recognizer as soon as it closes.
 */
class VoiceAssistantActivity : ComponentActivity() {
    private lateinit var engine: VoiceAssistantEngine

    private val microphonePermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) engine.startListening() else engine.reportPermissionDenied()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        engine = VoiceAssistantEngine(applicationContext, DiPlayVoiceCarActions(this))
        val openSettings = intent.getBooleanExtra(EXTRA_OPEN_SETTINGS, false)
        setContent {
            VoiceAssistantScreen(
                engine = engine,
                onRequestMicrophone = ::requestMicrophone,
                onClose = { finish() },
                openSettingsInitially = openSettings,
            )
        }
    }

    override fun onResume() {
        super.onResume()
        engine.refresh()
    }

    override fun onDestroy() {
        engine.shutdown()
        super.onDestroy()
    }

    private fun requestMicrophone() {
        if (engine.hasMicrophonePermission()) {
            engine.startListening()
        } else {
            microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    companion object {
        const val EXTRA_OPEN_SETTINGS = "voice_open_settings"
    }
}
