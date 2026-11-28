package com.onevoice.app.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.onevoice.app.settings.ListenMode

private val Accent = Color(0xFFF5C542)
private val Ink = Color(0xFFF3F1EA)
private val Muted = Color(0xFFA9B4BC)
private val Thinking = Color(0xFF7FB3D5)
private val Speaking = Color(0xFF6FBF8A)
private val Idle = Color(0xFF55616B)

/** How long the guide must hold the screen to open guide settings. */
private const val GUIDE_HOLD_MS = 3_000L

private data class Status(
    val title: String,
    val hint: String,
    val tapAction: String,
    val color: Color,
    val pulsing: Boolean,
)

private fun statusFor(state: UiState): Status {
    val tap = state.settings.listenMode == ListenMode.TAP
    return when {
        state.processing -> Status("Thinking…", "Tap to stop.", "Stop", Thinking, pulsing = true)
        state.speaking -> Status("Speaking", "Tap to stop.", "Stop speaking", Speaking, pulsing = false)
        state.listening && tap -> Status("Listening…", "Speak now. Tap to cancel.", "Cancel listening", Accent, pulsing = true)
        tap -> Status("Tap to talk", "Tap anywhere on the screen, then speak.", "Talk", Idle, pulsing = false)
        state.listeningPaused -> Status("Paused", "Tap anywhere to resume listening.", "Resume listening", Idle, pulsing = false)
        // Always-listening: show "Listening" between mic restarts so the screen doesn't flicker.
        else -> Status("Listening…", "Just speak. Tap to pause.", "Pause listening", Accent, pulsing = true)
    }
}

/**
 * Blind-first assistant: the whole screen is one button.
 * Tap = talk / stop (Tap mode) or pause / resume (Always mode).
 * Hold for 3 seconds = guide settings.
 */
@Composable
fun AssistantScreen(state: UiState, vm: AssistantViewModel) {
    val status = statusFor(state)

    // Keep the screen awake when the guide asked for it (always on in Always-listening mode).
    val view = LocalView.current
    val keepAwake = state.settings.keepScreenOn || state.settings.listenMode == ListenMode.ALWAYS
    DisposableEffect(keepAwake) {
        view.keepScreenOn = keepAwake
        onDispose { view.keepScreenOn = false }
    }

    // Pause the microphone when the app goes to the background.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> vm.onAppForeground()
                Lifecycle.Event.ON_STOP -> vm.onAppBackground()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Long-press needs a deliberate 3-second hold so the user doesn't open settings by accident.
    val baseConfig = LocalViewConfiguration.current
    val holdConfig = remember(baseConfig) {
        object : ViewConfiguration by baseConfig {
            override val longPressTimeoutMillis: Long get() = GUIDE_HOLD_MS
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        // Camera runs underneath (needed for vision); dimmed so the status is easy to read.
        CameraPreview(
            enabled = state.cameraOn,
            controller = vm.cameraController,
            onCameraError = vm::onCameraError,
            modifier = Modifier.fillMaxSize(),
        )

        CompositionLocalProvider(LocalViewConfiguration provides holdConfig) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xE6000000))
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { vm.onScreenTap() },
                            onLongPress = { vm.openGuideSettings() },
                        )
                    }
                    // One node for TalkBack: double-tap = tap action, double-tap-and-hold = guide settings.
                    .clearAndSetSemantics {
                        contentDescription = "${status.title} ${status.hint}"
                        onClick(label = status.tapAction) {
                            vm.onScreenTap()
                            true
                        }
                        onLongClick(label = "Open guide settings") {
                            vm.openGuideSettings()
                            true
                        }
                    }
                    .safeDrawingPadding()
                    .padding(24.dp),
            ) {
                Text(
                    text = buildString {
                        append(if (state.settings.listenMode == ListenMode.TAP) "TAP TO TALK" else "ALWAYS LISTENING")
                        append(" · CAMERA ")
                        append(if (state.cameraOn) "ON" else "OFF")
                    },
                    color = Muted,
                    fontSize = 13.sp,
                    letterSpacing = 1.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.TopCenter),
                )

                Column(
                    modifier = Modifier.align(Alignment.Center).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    StatusOrb(color = status.color, pulsing = status.pulsing)
                    Spacer(Modifier.height(32.dp))
                    Text(
                        text = status.title,
                        color = Ink,
                        fontSize = 46.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = status.hint,
                        color = Muted,
                        fontSize = 20.sp,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(28.dp))
                    val transcript = state.partial.ifBlank { state.lastSpoken }
                    if (transcript.isNotBlank()) {
                        Text(
                            text = transcript,
                            color = Ink,
                            fontSize = 22.sp,
                            lineHeight = 30.sp,
                            textAlign = TextAlign.Center,
                            maxLines = 6,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Text(
                    text = "Guide: hold the screen for 3 seconds for settings",
                    color = Color(0xFF6B7780),
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
    }
}

@Composable
private fun StatusOrb(color: Color, pulsing: Boolean) {
    val transition = rememberInfiniteTransition(label = "orb")
    val pulse by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 700), RepeatMode.Reverse),
        label = "orbScale",
    )
    Box(
        modifier = Modifier
            .size(160.dp)
            .scale(if (pulsing) pulse else 1f)
            .background(color.copy(alpha = 0.25f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Box(modifier = Modifier.size(96.dp).background(color, CircleShape))
    }
}
