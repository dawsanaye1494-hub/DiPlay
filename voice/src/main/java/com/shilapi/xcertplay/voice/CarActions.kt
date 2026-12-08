package com.shilapi.xcertplay.voice

/** The car-side operations a recognised command can run. Implemented by the DiPlay app. */
interface CarActions {
    fun play()
    fun pause()
    fun playPause()
    fun next()
    fun previous()
    fun volumeUp()
    fun volumeDown()
    fun mute()
    fun unmute()
    fun isMusicActive(): Boolean
    fun pauseMusic()
    fun resumeMusic()
    /** True when a CarPlay screen was opened; false when no session is connected. */
    fun openCarPlay(): Boolean
    fun openDiPlaySettings()
    fun goHome()
    /** Returns the launched app's label, or null when no launcher app matches. */
    fun launchApp(name: String): String?
    /** Opens the dialer for a number or name; false when the target is empty. */
    fun dial(target: String): Boolean
    fun nowPlaying(): String?
}
