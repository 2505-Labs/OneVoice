package com.onevoice.app.ui

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.onevoice.app.BuildConfig
import com.onevoice.app.agent.Agent
import com.onevoice.app.ai.OpenRouterClient
import com.onevoice.app.settings.ApiKeyStore
import com.onevoice.app.agent.isCameraOffCommand
import com.onevoice.app.agent.isCameraOnCommand
import com.onevoice.app.agent.isPauseListeningCommand
import com.onevoice.app.settings.GuideSettings
import com.onevoice.app.settings.ListenMode
import com.onevoice.app.settings.SettingsStore
import com.onevoice.app.vision.CameraController
import com.onevoice.app.voice.SpeechIn
import com.onevoice.app.voice.SpeechOut
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class Screen {
    /** Visual setup screen, used by a sighted guide. */
    GUIDE_SETUP,

    /** Blind-first full-screen assistant. */
    ASSISTANT,
}

data class UiState(
    val screen: Screen,
    val settings: GuideSettings,
    val cameraOn: Boolean = false,
    val listening: Boolean = false,
    val speaking: Boolean = false,
    val processing: Boolean = false,
    /** Always-listening mode only: the user tapped to pause. */
    val listeningPaused: Boolean = false,
    val lastHeard: String = "",
    val lastSpoken: String = "",
    val partial: String = "",
    val openRouterReady: Boolean = false,
    /** An OpenRouter key has been saved (encrypted) on this device. */
    val apiKeyOnDevice: Boolean = false,
    val keyTestRunning: Boolean = false,
    /** Result of the last key save / connection test, shown in guide settings. */
    val keyMessage: String? = null,
    val keyMessageIsError: Boolean = false,
)

class AssistantViewModel(app: Application) : AndroidViewModel(app) {
    private val store = SettingsStore(app)
    private val keyStore = ApiKeyStore(app)

    // Key saved on the device (guide settings) wins; a build-time key is only a dev fallback.
    private val openRouter = OpenRouterClient(
        keyProvider = { keyStore.get()?.takeIf { it.isNotBlank() } ?: BuildConfig.OPENROUTER_API_KEY },
    )
    private val agent = Agent(openRouter = openRouter)
    private val speechOut = SpeechOut(app)
    private val speechIn = SpeechIn(app)
    val cameraController = CameraController(app)

    private var workJob: Job? = null
    private var relistenJob: Job? = null
    private var listenErrorStreak = 0
    private var heardSomething = false
    private var userCancelledListen = false
    private var lastListenError: String? = null
    private var inForeground = true

    private val _state = MutableStateFlow(
        store.load().let { saved ->
            UiState(
                screen = if (saved.setupDone) Screen.ASSISTANT else Screen.GUIDE_SETUP,
                settings = saved,
                cameraOn = saved.setupDone && saved.autoCamera && hasPermission(Manifest.permission.CAMERA),
                openRouterReady = agent.openRouterReady,
                apiKeyOnDevice = keyStore.get() != null,
            )
        },
    )
    val state: StateFlow<UiState> = _state.asStateFlow()

    private val settings: GuideSettings
        get() = _state.value.settings

    /** True when OneVoice should keep re-opening the microphone by itself. */
    private val alwaysListeningActive: Boolean
        get() {
            val s = _state.value
            return inForeground &&
                s.screen == Screen.ASSISTANT &&
                s.settings.listenMode == ListenMode.ALWAYS &&
                !s.listeningPaused
        }

    init {
        speechOut.setRate(settings.speechRate)
        speechOut.onSpeakingChanged = { speaking ->
            _state.update { it.copy(speaking = speaking) }
            if (!speaking) scheduleRelisten(RELISTEN_AFTER_SPEECH_MS)
        }
        if (_state.value.screen == Screen.ASSISTANT) {
            announce(introFor(settings.listenMode), vibrate = false)
        } else {
            announce(
                "OneVoice guide setup. Please ask a sighted helper to finish setting up the app.",
                vibrate = false,
            )
        }
    }

    // ---------------------------------------------------------------------
    // Guide setup
    // ---------------------------------------------------------------------

    fun previewVoice(rate: Float) {
        speechOut.setRate(rate)
        speechOut.speak("This is how OneVoice will sound.")
    }

    /** Encrypt and save the guide's OpenRouter key, then run a real test request. */
    fun saveApiKey(raw: String) {
        val key = raw.trim()
        val problem = when {
            key.isEmpty() -> "Paste the OpenRouter API key first."
            !key.startsWith("sk-or-") -> "That doesn't look like an OpenRouter key. OpenRouter keys start with sk-or-."
            key.any { it.isWhitespace() } -> "The key contains spaces. Copy it again without extra characters."
            else -> null
        }
        if (problem != null) {
            _state.update { it.copy(keyMessage = problem, keyMessageIsError = true) }
            return
        }
        try {
            keyStore.save(key)
        } catch (e: Exception) {
            Log.w(TAG, "saving key failed: ${e.javaClass.simpleName}")
            _state.update {
                it.copy(keyMessage = "Couldn't save the key securely on this phone.", keyMessageIsError = true)
            }
            return
        }
        _state.update {
            it.copy(apiKeyOnDevice = true, openRouterReady = agent.openRouterReady, keyMessage = null)
        }
        testApiKey()
    }

    fun removeApiKey() {
        keyStore.clear()
        _state.update {
            it.copy(
                apiKeyOnDevice = false,
                openRouterReady = agent.openRouterReady,
                keyMessage = "Key removed from this phone.",
                keyMessageIsError = false,
            )
        }
    }

    /** Sends a small real request to OpenRouter and reports the result. */
    fun testApiKey() {
        if (_state.value.keyTestRunning) return
        _state.update { it.copy(keyTestRunning = true, keyMessage = "Testing OpenRouter…", keyMessageIsError = false) }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { openRouter.testConnection() }
            _state.update {
                it.copy(
                    keyTestRunning = false,
                    keyMessage = result.spoken,
                    keyMessageIsError = !result.ok,
                    openRouterReady = agent.openRouterReady,
                )
            }
            announce(result.spoken, warn = !result.ok)
        }
    }

    fun finishGuideSetup(newSettings: GuideSettings) {
        val saved = newSettings.copy(
            setupDone = true,
            // Always-listening needs the screen awake to keep the mic available.
            keepScreenOn = newSettings.keepScreenOn || newSettings.listenMode == ListenMode.ALWAYS,
        )
        store.save(saved)
        speechOut.setRate(saved.speechRate)
        listenErrorStreak = 0
        _state.update {
            it.copy(
                screen = Screen.ASSISTANT,
                settings = saved,
                listeningPaused = false,
                cameraOn = saved.autoCamera && hasPermission(Manifest.permission.CAMERA),
            )
        }
        announce(introFor(saved.listenMode))
    }

    /** Leave guide settings without saving (back button). */
    fun closeGuideSettings() {
        if (!settings.setupDone) return
        speechOut.setRate(settings.speechRate)
        _state.update { it.copy(screen = Screen.ASSISTANT, listeningPaused = false) }
        announce(introFor(settings.listenMode))
    }

    /** Hidden gesture on the assistant screen: hold for a few seconds. */
    fun openGuideSettings() {
        if (_state.value.screen == Screen.GUIDE_SETUP) return
        interrupt()
        relistenJob?.cancel()
        _state.update { it.copy(screen = Screen.GUIDE_SETUP) }
        speechOut.vibrate(SpeechOut.VibKind.WARN)
        announce(
            "Guide settings opened. If you are not the guide, press the back button to return.",
            vibrate = false,
        )
    }

    // ---------------------------------------------------------------------
    // Blind-first assistant screen
    // ---------------------------------------------------------------------

    /** A tap anywhere on the assistant screen. */
    fun onScreenTap() {
        val s = _state.value
        if (s.screen != Screen.ASSISTANT) return

        when (s.settings.listenMode) {
            ListenMode.TAP -> when {
                s.listening -> {
                    interrupt()
                    announce("Stopped listening.")
                }
                s.processing || s.speaking || speechOut.isBusy -> {
                    interrupt()
                    speechOut.vibrate(SpeechOut.VibKind.DONE)
                }
                else -> startListening()
            }

            ListenMode.ALWAYS -> when {
                s.listeningPaused -> {
                    listenErrorStreak = 0
                    _state.update { it.copy(listeningPaused = false) }
                    speechOut.vibrate(SpeechOut.VibKind.START)
                    announce("Listening.", vibrate = false)
                }
                s.processing || s.speaking || speechOut.isBusy -> {
                    // Interrupt the answer, then keep listening.
                    interrupt()
                    speechOut.vibrate(SpeechOut.VibKind.DONE)
                    scheduleRelisten(RELISTEN_AFTER_SILENCE_MS)
                }
                else -> pauseListening("Listening paused. Tap the screen to resume.")
            }
        }
    }

    fun onAppForeground() {
        inForeground = true
        if (alwaysListeningActive) scheduleRelisten(RELISTEN_FALLBACK_MS)
    }

    fun onAppBackground() {
        inForeground = false
        relistenJob?.cancel()
        interrupt()
    }

    fun onCameraError(message: String) {
        announce("Camera error: $message", warn = true)
    }

    private fun startListening() {
        val s = _state.value
        if (s.listening || s.processing) return

        if (!hasPermission(Manifest.permission.RECORD_AUDIO)) {
            if (s.settings.listenMode == ListenMode.ALWAYS) {
                pauseListening(MIC_MISSING)
            } else {
                announce(MIC_MISSING, warn = true)
            }
            return
        }

        val tapMode = s.settings.listenMode == ListenMode.TAP
        speechOut.stop()
        // In always-listening mode the mic re-opens every few seconds; don't buzz each time.
        if (tapMode) speechOut.vibrate(SpeechOut.VibKind.START)
        heardSomething = false
        userCancelledListen = false
        lastListenError = null
        _state.update { it.copy(listening = true, partial = "") }

        speechIn.start(
            onPartial = { text -> _state.update { it.copy(partial = text) } },
            onFinal = { text ->
                heardSomething = true
                listenErrorStreak = 0
                _state.update { it.copy(listening = false, partial = "") }
                handleUtterance(text)
            },
            onError = { message ->
                listenErrorStreak += 1
                lastListenError = message
            },
            onEnd = {
                _state.update { it.copy(listening = false, partial = "") }
                onListenEnded(tapMode)
            },
        )
    }

    private fun onListenEnded(tapMode: Boolean) {
        if (heardSomething || userCancelledListen) return

        if (tapMode) {
            if (_state.value.screen == Screen.ASSISTANT) {
                announce(
                    lastListenError?.let { "$it Tap the screen to try again." }
                        ?: "I didn't catch that. Tap the screen and try again.",
                    warn = lastListenError != null,
                )
            }
            return
        }

        if (!alwaysListeningActive) return
        if (listenErrorStreak >= MAX_LISTEN_ERRORS) {
            listenErrorStreak = 0
            pauseListening(
                "I'm having trouble hearing. Listening is paused. Tap the screen to try again.",
            )
            return
        }
        val backoff = if (listenErrorStreak > 0) 1_500L * listenErrorStreak else RELISTEN_AFTER_SILENCE_MS
        scheduleRelisten(backoff)
    }

    private fun scheduleRelisten(delayMs: Long) {
        if (!alwaysListeningActive) return
        relistenJob?.cancel()
        relistenJob = viewModelScope.launch {
            delay(delayMs)
            val s = _state.value
            if (alwaysListeningActive && !s.listening && !s.processing && !s.speaking && !speechOut.isBusy) {
                startListening()
            }
        }
    }

    private fun pauseListening(message: String) {
        _state.update { it.copy(listeningPaused = true) }
        relistenJob?.cancel()
        interrupt()
        announce(message)
    }

    /** Stop listening, speaking and any running vision request. */
    private fun interrupt() {
        workJob?.cancel()
        workJob = null
        userCancelledListen = true
        speechIn.stop()
        speechOut.stop()
        _state.update {
            it.copy(listening = false, speaking = false, processing = false, partial = "")
        }
    }

    private fun handleUtterance(utterance: String) {
        val text = utterance.trim()
        if (text.isEmpty() || _state.value.processing) return
        Log.i(TAG, "heard: $text")
        _state.update { it.copy(lastHeard = text) }

        // Device commands that don't need the vision agent.
        when {
            isPauseListeningCommand(text) -> {
                if (settings.listenMode == ListenMode.ALWAYS) {
                    pauseListening("Listening paused. Tap the screen to resume.")
                } else {
                    announce("Okay.")
                }
                return
            }
            isCameraOnCommand(text) -> {
                setCamera(true)
                return
            }
            isCameraOffCommand(text) -> {
                setCamera(false)
                return
            }
        }

        _state.update { it.copy(processing = true) }
        speechOut.stop()

        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            val self = coroutineContext[Job]
            try {
                if (text.contains("slower", ignoreCase = true)) {
                    speechOut.slower()
                    saveSettings(settings.copy(speechRate = speechOut.rate))
                }
                val result = agent.handle(
                    utterance = text,
                    cameraOn = _state.value.cameraOn,
                    frameProvider = { captureFrame() },
                )
                announce(result.spoken, warn = WARN_REGEX.containsMatchIn(result.spoken))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                announce(
                    "I hit a problem: ${e.message ?: "unknown error"}. Please try again.",
                    warn = true,
                )
            } finally {
                if (workJob === self) {
                    workJob = null
                    _state.update { it.copy(processing = false) }
                    scheduleRelisten(RELISTEN_FALLBACK_MS)
                }
            }
        }
        workJob = job
        job.start()
    }

    private fun setCamera(on: Boolean) {
        if (on && !hasPermission(Manifest.permission.CAMERA)) {
            announce(
                "Camera permission is missing. Ask your guide to allow it in guide settings.",
                warn = true,
            )
            return
        }
        _state.update { it.copy(cameraOn = on) }
        announce(if (on) "Camera on. Point the phone outward." else "Camera off.")
    }

    private suspend fun captureFrame(): Bitmap? {
        return try {
            cameraController.captureBitmap(maxSide = 768)
        } catch (_: Exception) {
            null
        }
    }

    private fun announce(text: String, warn: Boolean = false, vibrate: Boolean = true) {
        Log.i(TAG, "say: $text")
        _state.update { it.copy(lastSpoken = text) }
        if (vibrate) {
            speechOut.vibrate(if (warn) SpeechOut.VibKind.WARN else SpeechOut.VibKind.DONE)
        }
        speechOut.speak(text)
    }

    private fun saveSettings(newSettings: GuideSettings) {
        store.save(newSettings)
        _state.update { it.copy(settings = newSettings) }
    }

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(getApplication(), permission) ==
            PackageManager.PERMISSION_GRANTED

    private fun introFor(mode: ListenMode): String {
        val vision = if (agent.openRouterReady) "" else " Vision is in basic offline mode."
        return when (mode) {
            ListenMode.TAP ->
                "OneVoice is ready. Tap anywhere on the screen, then speak. " +
                    "Tap again to stop. Say help to hear what I can do.$vision"
            ListenMode.ALWAYS ->
                "OneVoice is ready and listening. Just speak, no tapping needed. " +
                    "Tap the screen to pause. Say help to hear what I can do.$vision"
        }
    }

    override fun onCleared() {
        relistenJob?.cancel()
        workJob?.cancel()
        speechIn.stop()
        speechOut.shutdown()
        cameraController.shutdown()
        agent.close()
        super.onCleared()
    }

    companion object {
        private const val TAG = "OneVoice"
        private const val RELISTEN_AFTER_SPEECH_MS = 350L
        private const val RELISTEN_AFTER_SILENCE_MS = 300L
        private const val RELISTEN_FALLBACK_MS = 1_500L
        private const val MAX_LISTEN_ERRORS = 5

        private const val MIC_MISSING =
            "Microphone permission is missing. Ask your guide to allow it in guide settings."

        private val WARN_REGEX =
            Regex("obstacle|stop and check|may be|uncertain|key not set", RegexOption.IGNORE_CASE)
    }
}
