package com.onevoice.app.settings

import android.content.Context

/** How the blind user talks to OneVoice once the guide has finished setup. */
enum class ListenMode {
    /** Tap anywhere to speak one command; tap again to stop. */
    TAP,

    /** Listens continuously while the app is open; tap to pause / resume. */
    ALWAYS,
}

/** Choices made once by a sighted guide on the setup screen. */
data class GuideSettings(
    val setupDone: Boolean = false,
    val listenMode: ListenMode = ListenMode.TAP,
    val speechRate: Float = 1.0f,
    val autoCamera: Boolean = true,
    val keepScreenOn: Boolean = true,
)

class SettingsStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("onevoice_guide_settings", Context.MODE_PRIVATE)

    fun load(): GuideSettings = GuideSettings(
        setupDone = prefs.getBoolean(KEY_SETUP_DONE, false),
        listenMode = prefs.getString(KEY_LISTEN_MODE, null)
            ?.let { runCatching { ListenMode.valueOf(it) }.getOrNull() }
            ?: ListenMode.TAP,
        speechRate = prefs.getFloat(KEY_SPEECH_RATE, 1.0f),
        autoCamera = prefs.getBoolean(KEY_AUTO_CAMERA, true),
        keepScreenOn = prefs.getBoolean(KEY_KEEP_SCREEN_ON, true),
    )

    fun save(settings: GuideSettings) {
        prefs.edit()
            .putBoolean(KEY_SETUP_DONE, settings.setupDone)
            .putString(KEY_LISTEN_MODE, settings.listenMode.name)
            .putFloat(KEY_SPEECH_RATE, settings.speechRate)
            .putBoolean(KEY_AUTO_CAMERA, settings.autoCamera)
            .putBoolean(KEY_KEEP_SCREEN_ON, settings.keepScreenOn)
            .apply()
    }

    private companion object {
        const val KEY_SETUP_DONE = "setup_done"
        const val KEY_LISTEN_MODE = "listen_mode"
        const val KEY_SPEECH_RATE = "speech_rate"
        const val KEY_AUTO_CAMERA = "auto_camera"
        const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
    }
}
