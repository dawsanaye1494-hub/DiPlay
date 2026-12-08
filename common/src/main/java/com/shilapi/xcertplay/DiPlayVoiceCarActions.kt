package com.shilapi.xcertplay

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.view.KeyEvent
import com.shilapi.xcertplay.voice.CarActions
import com.shilapi.xcertplay.voice.VoiceAssistantActivity
import com.shilapi.xcertplay.voice.nlu.MyanmarText

/**
 * Runs a recognised command against the head unit: media keys reach the CarPlay media session,
 * volume uses the music stream, and app launching only considers launcher activities.
 */
class DiPlayVoiceCarActions(private val context: Context) : CarActions {
    private val audio: AudioManager? = context.getSystemService(AudioManager::class.java)

    override fun play() = mediaKey(KeyEvent.KEYCODE_MEDIA_PLAY)
    override fun pause() = mediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE)
    override fun playPause() = mediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
    override fun next() = mediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
    override fun previous() = mediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)

    override fun volumeUp() {
        runCatching { audio?.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI) }
    }

    override fun volumeDown() {
        runCatching { audio?.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI) }
    }

    override fun mute() {
        runCatching { audio?.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, 0) }
    }

    override fun unmute() {
        runCatching { audio?.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0) }
    }

    override fun isMusicActive(): Boolean = runCatching { audio?.isMusicActive == true }.getOrDefault(false)

    override fun pauseMusic() = pause()
    override fun resumeMusic() = play()

    override fun openCarPlay(): Boolean {
        if (!CarPlayBackgroundSession.hasSession()) {
            context.startActivity(
                Intent(context, DiPlayActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            return false
        }
        val intent = CarPlayScreen.intent(context).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        val started = (context as? Activity)?.let { OwnScreenStart.start(it, intent) }
            ?: runCatching {
                context.startActivity(Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            }.getOrDefault(false)
        return started
    }

    override fun openDiPlaySettings() {
        context.startActivity(
            Intent(context, DiPlayActivity::class.java)
                .putExtra("page", "settings")
                .putExtra(VoiceAssistantActivity.EXTRA_OPEN_SETTINGS, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    override fun goHome() {
        context.startActivity(
            Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    override fun launchApp(name: String): String? {
        val query = MyanmarText.normalize(name)
        if (query.isBlank()) return null
        val english = APP_ALIASES[query] ?: query
        val manager = context.packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        @Suppress("DEPRECATION")
        val resolved = if (Build.VERSION.SDK_INT >= 33) {
            manager.queryIntentActivities(launcher, android.content.pm.PackageManager.ResolveInfoFlags.of(0))
        } else {
            manager.queryIntentActivities(launcher, 0)
        }
        val best = resolved.asSequence()
            .filter { it.activityInfo.packageName != context.packageName }
            .mapNotNull { info ->
                val label = runCatching { info.loadLabel(manager).toString() }.getOrDefault("")
                if (label.isBlank()) return@mapNotNull null
                val haystack = "$label ${info.activityInfo.packageName}".lowercase()
                val score = when {
                    label.equals(english, ignoreCase = true) -> 4
                    label.lowercase().startsWith(english) -> 3
                    label.lowercase().contains(english) -> 2
                    haystack.contains(english) -> 1
                    else -> 0
                }
                if (score == 0) null else Triple(score, label, info)
            }
            .maxByOrNull { it.first }
            ?: return null
        val info = best.third
        val launch = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(ComponentName(info.activityInfo.packageName, info.activityInfo.name))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(launch)
            best.second
        }.getOrElse {
            val fallback = manager.getLaunchIntentForPackage(info.activityInfo.packageName) ?: return null
            runCatching { context.startActivity(fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); best.second }.getOrNull()
        }
    }

    override fun dial(target: String): Boolean {
        val number = MyanmarText.phoneNumber(target)
        if (number.length < 3) return false
        return runCatching {
            context.startActivity(
                Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            true
        }.getOrDefault(false)
    }

    override fun nowPlaying(): String? = CarPlayMediaKeys.currentTitle()

    private fun mediaKey(code: Int) {
        val manager = audio ?: return
        runCatching {
            manager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
            manager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        }
    }

    private companion object {
        /** Burmese names drivers use for common head-unit apps. */
        val APP_ALIASES = mapOf(
            "youtube" to "youtube",
            "ယူကျု့" to "youtube",
            "facebook" to "facebook",
            "ဖေ့စ်ဘွတ်" to "facebook",
            "viber" to "viber",
            "ဗိုက်ဘာ" to "viber",
            "telegram" to "telegram",
            "တယ်လီဂရမ်" to "telegram",
            "spotify" to "spotify",
            "maps" to "maps",
            "မြေပုံ" to "maps",
            "google maps" to "maps",
            "phone" to "phone",
            "ဖုန်း" to "phone",
            "dialer" to "phone",
            "messages" to "messages",
            "မက်ဆေ့" to "messages",
            "camera" to "camera",
            "ကင်မရာ" to "camera",
        )
    }
}
