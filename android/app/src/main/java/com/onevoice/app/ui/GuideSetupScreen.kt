package com.onevoice.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.onevoice.app.settings.GuideSettings
import com.onevoice.app.settings.ListenMode
import com.onevoice.app.voice.SpeechOut
import java.util.Locale

private val Accent = Color(0xFFF5C542)
private val Ink = Color(0xFFF3F1EA)
private val Muted = Color(0xFFA9B4BC)
private val PanelColor = Color(0xFF182028)
private val Good = Color(0xFF6FBF8A)
private val Warn = Color(0xFFE08A3C)

/**
 * One-time setup for a sighted guide (family member, carer, trainer).
 * After this, the blind user only uses the full-screen assistant.
 */
@Composable
fun GuideSetupScreen(state: UiState, vm: AssistantViewModel) {
    val context = LocalContext.current
    var draft by remember { mutableStateOf(state.settings) }

    fun granted(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    var micGranted by remember { mutableStateOf(granted(Manifest.permission.RECORD_AUDIO)) }
    var cameraGranted by remember { mutableStateOf(granted(Manifest.permission.CAMERA)) }
    var askedOnce by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        askedOnce = true
        micGranted = granted(Manifest.permission.RECORD_AUDIO)
        cameraGranted = granted(Manifest.permission.CAMERA)
    }

    // Re-check permissions when returning from Android settings.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                micGranted = granted(Manifest.permission.RECORD_AUDIO)
                cameraGranted = granted(Manifest.permission.CAMERA)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler(enabled = state.settings.setupDone) { vm.closeGuideSettings() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF101418))
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("GUIDE SETUP", color = Accent, fontSize = 12.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
        Text(
            text = if (state.settings.setupDone) "Guide settings" else "Set up OneVoice",
            color = Ink,
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = "Do this once for the person who will use OneVoice. After setup, the whole " +
                "screen becomes one big button and everything works by voice. They won't need to see the screen.",
            color = Muted,
            fontSize = 15.sp,
        )

        // 1. Permissions -----------------------------------------------------
        SectionTitle("1. Permissions")
        Panel {
            PermissionRow("Microphone", "Needed to hear voice commands.", micGranted, required = true)
            PermissionRow("Camera", "Needed to describe surroundings and read signs.", cameraGranted, required = false)
            if (!micGranted || !cameraGranted) {
                Button(
                    onClick = {
                        permissionLauncher.launch(
                            arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA),
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color(0xFF1A1404)),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                ) { Text("Allow microphone and camera", fontWeight = FontWeight.Bold) }
                if (askedOnce) {
                    TextButton(onClick = {
                        context.startActivity(
                            Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null),
                            ),
                        )
                    }) { Text("Not asking any more? Open Android app settings", color = Accent) }
                }
            }
        }

        // 2. Listening mode -------------------------------------------------
        SectionTitle("2. How should OneVoice listen?")
        Column(
            modifier = Modifier.selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ModeCard(
                title = "Tap to talk",
                body = "Tap anywhere on the screen, then speak one command. Tap again to stop " +
                    "listening or to stop OneVoice talking. Best for battery and privacy.",
                selected = draft.listenMode == ListenMode.TAP,
                onSelect = { draft = draft.copy(listenMode = ListenMode.TAP) },
            )
            ModeCard(
                title = "Always listening",
                body = "OneVoice listens all the time while the app is open, so no tapping is needed. " +
                    "Tap the screen to pause or resume. The screen stays on and it uses more battery.",
                selected = draft.listenMode == ListenMode.ALWAYS,
                onSelect = { draft = draft.copy(listenMode = ListenMode.ALWAYS) },
            )
        }

        // 3. Voice ------------------------------------------------------------
        SectionTitle("3. Voice")
        Panel {
            Text(
                "Speaking speed: ${String.format(Locale.US, "%.1f", draft.speechRate)}×",
                color = Ink,
                fontSize = 16.sp,
            )
            Slider(
                value = draft.speechRate,
                onValueChange = { draft = draft.copy(speechRate = it) },
                valueRange = SpeechOut.MIN_RATE..SpeechOut.MAX_RATE,
                steps = 9,
                colors = SliderDefaults.colors(thumbColor = Accent, activeTrackColor = Accent),
            )
            OutlinedButton(
                onClick = { vm.previewVoice(draft.speechRate) },
                border = BorderStroke(1.dp, Accent),
            ) { Text("Test voice", color = Accent) }
        }

        // 4. Camera and screen -----------------------------------------------
        SectionTitle("4. Camera and screen")
        Panel {
            SwitchRow(
                title = "Start camera automatically",
                caption = "Turn the camera on as soon as OneVoice opens. They can also say \"camera on\" or \"camera off\".",
                checked = draft.autoCamera,
                onChange = { draft = draft.copy(autoCamera = it) },
            )
            val always = draft.listenMode == ListenMode.ALWAYS
            SwitchRow(
                title = "Keep screen on",
                caption = if (always) {
                    "Always on in Always listening mode."
                } else {
                    "Stops the phone locking while OneVoice is open."
                },
                checked = always || draft.keepScreenOn,
                enabled = !always,
                onChange = { draft = draft.copy(keepScreenOn = it) },
            )
        }

        // Vision service status ----------------------------------------------
        SectionTitle("5. Vision service (OpenRouter)")
        Panel {
            Text(
                text = when {
                    state.apiKeyOnDevice -> "OpenRouter key saved securely on this phone."
                    state.openRouterReady -> "Using the OpenRouter key built into this app version."
                    else -> "OpenRouter key not set. OneVoice will use the basic on-device fallback, " +
                        "which recognises far less."
                },
                color = if (state.openRouterReady) Good else Warn,
                fontSize = 14.sp,
            )

            var keyInput by remember { mutableStateOf("") }
            OutlinedTextField(
                value = keyInput,
                onValueChange = { keyInput = it },
                label = { Text(if (state.apiKeyOnDevice) "Replace API key" else "OpenRouter API key") },
                placeholder = { Text("sk-or-…") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = {
                    vm.saveApiKey(keyInput)
                    keyInput = ""
                }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Ink,
                    unfocusedTextColor = Ink,
                    focusedBorderColor = Accent,
                    focusedLabelColor = Accent,
                    cursorColor = Accent,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                "Stored encrypted with the phone's Android Keystore. It is never shown again or included in the app.",
                color = Muted,
                fontSize = 12.sp,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        vm.saveApiKey(keyInput)
                        keyInput = ""
                    },
                    enabled = keyInput.isNotBlank() && !state.keyTestRunning,
                    colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color(0xFF1A1404)),
                ) { Text("Save key") }
                val canTest = state.openRouterReady && !state.keyTestRunning
                OutlinedButton(
                    onClick = { vm.testApiKey() },
                    enabled = canTest,
                    border = BorderStroke(1.dp, if (canTest) Accent else Color(0x44FFFFFF)),
                ) {
                    Text(
                        if (state.keyTestRunning) "Testing…" else "Test",
                        color = if (canTest) Accent else Color(0x66FFFFFF),
                    )
                }
                if (state.apiKeyOnDevice) {
                    TextButton(onClick = { vm.removeApiKey() }, enabled = !state.keyTestRunning) {
                        Text("Remove", color = Warn)
                    }
                }
            }
            state.keyMessage?.let { message ->
                Text(
                    text = message,
                    color = if (state.keyMessageIsError) Warn else Good,
                    fontSize = 14.sp,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }

        Surface(color = Color(0x33F5C542), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "To come back here later, press and hold anywhere on the OneVoice screen for 3 seconds.",
                color = Ink,
                fontSize = 14.sp,
                modifier = Modifier.padding(14.dp),
            )
        }

        Button(
            onClick = { vm.finishGuideSetup(draft) },
            enabled = micGranted,
            colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color(0xFF1A1404)),
            modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp),
        ) {
            Text(
                if (state.settings.setupDone) "Save and return to OneVoice" else "Finish setup and hand over",
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
            )
        }
        if (!micGranted) {
            Text("Allow the microphone to continue.", color = Warn, fontSize = 13.sp)
        } else if (!cameraGranted) {
            Text("Camera not allowed: vision commands won't work until it is.", color = Warn, fontSize = 13.sp)
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        color = Accent,
        fontSize = 17.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 6.dp).semantics { heading() },
    )
}

@Composable
private fun Panel(content: @Composable () -> Unit) {
    Surface(color = PanelColor, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            content()
        }
    }
}

@Composable
private fun PermissionRow(name: String, why: String, granted: Boolean, required: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.weight(1f)) {
            Text(name + if (required) " (required)" else "", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(why, color = Muted, fontSize = 13.sp)
        }
        Text(
            text = if (granted) "Allowed" else "Not allowed",
            color = if (granted) Good else Warn,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun ModeCard(title: String, body: String, selected: Boolean, onSelect: () -> Unit) {
    Surface(
        color = if (selected) Color(0x26F5C542) else PanelColor,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(2.dp, if (selected) Accent else Color(0x22FFFFFF)),
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onSelect, role = Role.RadioButton),
    ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
            RadioButton(
                selected = selected,
                onClick = null,
                colors = RadioButtonDefaults.colors(selectedColor = Accent),
            )
            Column(modifier = Modifier.padding(start = 10.dp)) {
                Text(title, color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(body, color = Muted, fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    caption: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange),
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(caption, color = Muted, fontSize = 13.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            colors = SwitchDefaults.colors(checkedTrackColor = Accent),
        )
    }
}
