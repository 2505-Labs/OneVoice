package com.onevoice.app.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel

private val Accent = Color(0xFFF5C542)
private val Muted = Color(0xFFA9B4BC)
private val Panel = Color(0xCC182028)
private val Ink = Color(0xFFF3F1EA)

private val visionPrompts = listOf(
    "Describe what's around me",
    "Read this sign",
    "Find my bottle",
    "Is there an obstacle",
    "Is anyone nearby",
    "Take me to reception",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AssistantScreen(vm: AssistantViewModel = viewModel()) {
    val state by vm.state.collectAsState()
    val context = LocalContext.current

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        if (grants[Manifest.permission.CAMERA] == true && !state.cameraOn) {
            vm.setCameraOn(true)
        }
    }

    fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    fun requestCorePermissions() {
        permissionLauncher.launch(
            arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO),
        )
    }

    fun ensureCameraToggle() {
        if (hasPermission(Manifest.permission.CAMERA)) {
            vm.setCameraOn(!state.cameraOn)
        } else {
            requestCorePermissions()
        }
    }

    fun ensureListen() {
        if (hasPermission(Manifest.permission.RECORD_AUDIO)) {
            vm.startListening()
        } else {
            requestCorePermissions()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0C1014), Color(0xFF152028), Color(0xFF101820)),
                ),
            )
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "ONEVOICE · ANDROID",
            color = Accent,
            letterSpacing = 2.sp,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "OneVoice",
            color = Ink,
            fontSize = 40.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 42.sp,
        )
        Text(
            text = "Voice-first vision navigation for blind users. OpenRouter Vision + TalkBack-friendly controls.",
            color = Muted,
            fontSize = 15.sp,
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusChip(if (state.cameraOn) "Camera on" else "Camera off")
            StatusChip(
                when {
                    state.listening -> "Listening"
                    state.processing -> "Analysing"
                    state.speaking -> "Speaking"
                    else -> "Idle"
                },
            )
            StatusChip(
                if (state.openRouterReady) "OpenRouter ready" else "OpenRouter key not set",
            )
        }

        CameraPreview(
            enabled = state.cameraOn,
            controller = vm.cameraController,
            onCameraError = vm::onCameraError,
            modifier = Modifier
                .fillMaxWidth()
                .height(280.dp),
        )

        Surface(
            color = Panel,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = state.partial.ifBlank { state.lastSpoken },
                    color = Ink,
                    fontSize = 18.sp,
                    modifier = Modifier.semantics {
                        liveRegion = LiveRegionMode.Assertive
                        contentDescription = state.lastSpoken
                    },
                )
                HorizontalDivider(color = Color(0x22FFFFFF))
                state.logs.takeLast(8).forEach { item ->
                    Text(
                        text = "${item.role.uppercase()}: ${item.text}",
                        color = when (item.role) {
                            "user" -> Color(0xFF8EC8E0)
                            "system" -> Muted
                            else -> Ink
                        },
                        fontSize = 13.sp,
                    )
                }
                if (state.lastHeard.isNotBlank()) {
                    Text(text = "Last heard: ${state.lastHeard}", color = Muted, fontSize = 12.sp)
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = { ensureListen() },
                enabled = !state.processing,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Accent,
                    contentColor = Color(0xFF1A1404),
                ),
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    if (state.listening) "Listening…" else "Listen",
                    fontWeight = FontWeight.Bold,
                )
            }
            Button(
                onClick = { ensureCameraToggle() },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF22303A)),
                modifier = Modifier.weight(1f),
            ) {
                Text(if (state.cameraOn) "Stop camera" else "Start camera")
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = vm::stopAll,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF5A2A2A)),
            ) { Text("Stop") }
            Button(
                onClick = vm::slower,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF22303A)),
            ) { Text("Slower") }
            Button(
                onClick = vm::toggleSafety,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF22303A)),
            ) { Text(if (state.showSafety) "Hide safety" else "Safety") }
        }

        Text("Vision commands", color = Accent, fontWeight = FontWeight.Bold)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            visionPrompts.forEach { prompt ->
                TextButton(
                    onClick = { vm.runQuickPrompt(prompt) },
                    enabled = !state.processing,
                ) {
                    Text(prompt, color = Accent)
                }
            }
            TextButton(
                onClick = { vm.runQuickPrompt("Help") },
                enabled = !state.processing,
            ) {
                Text("Help", color = Accent)
            }
        }

        Text("Coming next", color = Muted, fontWeight = FontWeight.Bold)
        Text(
            text = "WhatsApp messaging · Shopping · UPI payments (QR + fingerprint confirm)",
            color = Muted,
            fontSize = 13.sp,
        )

        if (state.showSafety) {
            Surface(
                color = Color(0x33F5C542),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("Safety boundaries", color = Accent, fontWeight = FontWeight.Bold)
                    Text(
                        text = "OneVoice is an assistive aid, not a replacement for a white cane, guide dog, or orientation training. " +
                            "It never promises a clear path. Camera text and detections can be wrong — verify important info. " +
                            "Works alongside TalkBack; say stop, repeat, or slower anytime.",
                        color = Ink,
                        fontSize = 13.sp,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "Assistive aid only — never claims a path is clear.",
            color = Muted,
            fontSize = 12.sp,
        )
    }
}

@Composable
private fun StatusChip(label: String) {
    Surface(color = Color(0x22FFFFFF), shape = RoundedCornerShape(50)) {
        Text(
            text = label,
            color = Muted,
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}
