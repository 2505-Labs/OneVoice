package com.onevoice.app.ui

import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.onevoice.app.vision.CameraController

@Composable
fun CameraPreview(
    enabled: Boolean,
    controller: CameraController,
    onCameraError: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    DisposableEffect(enabled, lifecycleOwner) {
        if (enabled) {
            controller.bind(lifecycleOwner, previewView, onCameraError)
        } else {
            controller.unbind()
        }
        onDispose {
            controller.unbind()
        }
    }

    Box(
        modifier = modifier.background(Color(0xFF0D1318)),
        contentAlignment = Alignment.Center,
    ) {
        if (!enabled) {
            Text(
                text = "Camera off\nTurn on camera assistance when you want vision help.",
                color = Color(0xFFA9B4BC),
                modifier = Modifier.padding(24.dp),
            )
        } else {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { previewView },
            )
        }
    }
}
