package com.onevoice.app.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.onevoice.app.agent.Agent
import com.onevoice.app.vision.CameraController
import com.onevoice.app.voice.SpeechIn
import com.onevoice.app.voice.SpeechOut
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LogItem(
    val role: String,
    val text: String,
)

data class UiState(
    val cameraOn: Boolean = false,
    val listening: Boolean = false,
    val speaking: Boolean = false,
    val processing: Boolean = false,
    val lastHeard: String = "",
    val lastSpoken: String = WELCOME,
    val partial: String = "",
    val openRouterReady: Boolean = false,
    val showSafety: Boolean = false,
    val logs: List<LogItem> = listOf(LogItem("assistant", WELCOME)),
) {
    companion object {
        const val WELCOME =
            "OneVoice is ready. Works with TalkBack. Turn on the camera, then speak or tap a command."
    }
}

class AssistantViewModel(app: Application) : AndroidViewModel(app) {
    private val agent = Agent()
    private val speechOut = SpeechOut(app)
    private val speechIn = SpeechIn(app)
    val cameraController = CameraController(app)

    private val _state = MutableStateFlow(
        UiState(openRouterReady = agent.openRouterReady),
    )
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        speechOut.onSpeakingChanged = { speaking ->
            _state.update { it.copy(speaking = speaking) }
        }
        val keyNote = if (agent.openRouterReady) {
            "OpenRouter Vision is ready."
        } else {
            "OpenRouter key not set — vision will use on-device fallback."
        }
        announce("${UiState.WELCOME} $keyNote", vibrate = false)
    }

    fun setCameraOn(on: Boolean) {
        _state.update { it.copy(cameraOn = on) }
        announce(
            if (on) "Camera assistance started. Point the camera outward."
            else "Camera assistance stopped.",
        )
    }

    fun onCameraError(message: String) {
        _state.update {
            it.copy(logs = (it.logs + LogItem("system", message)).takeLast(50))
        }
        announce("Camera error: $message", warn = true)
    }

    fun toggleSafety() {
        _state.update { it.copy(showSafety = !it.showSafety) }
    }

    fun startListening() {
        val current = _state.value
        if (current.listening || current.processing) return
        speechOut.stop()
        speechOut.vibrate(SpeechOut.VibKind.START)
        _state.update { it.copy(listening = true, partial = "") }
        speechIn.start(
            onPartial = { text -> _state.update { it.copy(partial = text) } },
            onFinal = { text ->
                _state.update { it.copy(listening = false, partial = "") }
                handleUtterance(text)
            },
            onError = { err ->
                _state.update {
                    it.copy(
                        listening = false,
                        logs = (it.logs + LogItem("system", err)).takeLast(50),
                    )
                }
            },
            onEnd = { _state.update { it.copy(listening = false) } },
        )
    }

    fun stopAll() {
        speechIn.stop()
        speechOut.stop()
        _state.update {
            it.copy(
                listening = false,
                speaking = false,
                processing = false,
                logs = (it.logs + LogItem("system", "Stopped.")).takeLast(50),
            )
        }
    }

    fun runQuickPrompt(prompt: String) = handleUtterance(prompt)

    fun slower() {
        speechOut.slower()
        announce("Speaking slower.")
    }

    private fun handleUtterance(utterance: String) {
        val text = utterance.trim()
        if (text.isEmpty() || _state.value.processing) return

        _state.update {
            it.copy(
                lastHeard = text,
                processing = true,
                logs = (it.logs + LogItem("user", text)).takeLast(50),
            )
        }
        speechOut.stop()
        _state.update {
            it.copy(logs = (it.logs + LogItem("system", "Analysing…")).takeLast(50))
        }

        viewModelScope.launch {
            try {
                if (text.contains("slower", ignoreCase = true)) speechOut.slower()
                val result = agent.handle(
                    utterance = text,
                    cameraOn = _state.value.cameraOn,
                    frameProvider = { captureFrame() },
                )
                val warn = WARN_REGEX.containsMatchIn(result.spoken)
                announce(result.spoken, warn = warn)
            } catch (e: Exception) {
                announce(
                    "I hit a problem: ${e.message ?: "unknown error"}. Please try again.",
                    warn = true,
                )
            } finally {
                _state.update { it.copy(processing = false) }
            }
        }
    }

    private suspend fun captureFrame(): Bitmap? {
        return try {
            cameraController.captureBitmap(maxSide = 768)
        } catch (_: Exception) {
            null
        }
    }

    private fun announce(text: String, warn: Boolean = false, vibrate: Boolean = true) {
        _state.update {
            it.copy(
                lastSpoken = text,
                logs = (it.logs + LogItem("assistant", text)).takeLast(50),
            )
        }
        if (vibrate) {
            speechOut.vibrate(if (warn) SpeechOut.VibKind.WARN else SpeechOut.VibKind.DONE)
        }
        speechOut.speak(text)
    }

    override fun onCleared() {
        speechIn.stop()
        speechOut.shutdown()
        cameraController.shutdown()
        agent.close()
        super.onCleared()
    }

    companion object {
        private val WARN_REGEX =
            Regex("obstacle|stop and check|may be|uncertain|key not set", RegexOption.IGNORE_CASE)
    }
}
