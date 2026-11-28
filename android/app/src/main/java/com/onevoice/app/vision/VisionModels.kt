package com.onevoice.app.vision

import android.graphics.Bitmap
import android.graphics.Rect
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.objects.ObjectDetection
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await

enum class ImagePosition { LEFT, CENTER, RIGHT }

data class DetectedObject(
    val label: String,
    val confidence: Float,
    val position: ImagePosition,
    val box: Rect,
)

class VisionModels {
    private val textRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    private val objectDetector = ObjectDetection.getClient(
        ObjectDetectorOptions.Builder()
            .setDetectorMode(ObjectDetectorOptions.SINGLE_IMAGE_MODE)
            .enableMultipleObjects()
            .enableClassification()
            .build(),
    )

    suspend fun detectObjects(bitmap: Bitmap): List<DetectedObject> {
        val image = InputImage.fromBitmap(bitmap, 0)
        val results = objectDetector.process(image).await()
        return results.mapNotNull { obj ->
            val label = obj.labels.maxByOrNull { it.confidence } ?: return@mapNotNull null
            DetectedObject(
                label = label.text.ifBlank { "object" },
                confidence = label.confidence,
                position = positionFromBox(obj.boundingBox, bitmap.width),
                box = obj.boundingBox,
            )
        }.sortedByDescending { it.confidence }
    }

    suspend fun readText(bitmap: Bitmap): Pair<String, Float> {
        val image = InputImage.fromBitmap(bitmap, 0)
        val result = textRecognizer.process(image).await()
        val text = result.text.replace(Regex("\\s+"), " ").trim()
        // ML Kit does not expose a single confidence; use length heuristic for UX only.
        val confidence = when {
            text.isEmpty() -> 0f
            text.length < 4 -> 0.4f
            else -> 0.75f
        }
        return text to confidence
    }

    fun close() {
        textRecognizer.close()
        objectDetector.close()
    }
}

fun positionFromBox(box: Rect, imageWidth: Int): ImagePosition {
    val centerX = (box.left + box.right) / 2f / imageWidth.coerceAtLeast(1)
    return when {
        centerX < 0.33f -> ImagePosition.LEFT
        centerX > 0.66f -> ImagePosition.RIGHT
        else -> ImagePosition.CENTER
    }
}

fun positionPhrase(position: ImagePosition): String = when (position) {
    ImagePosition.LEFT -> "towards your left"
    ImagePosition.RIGHT -> "towards your right"
    ImagePosition.CENTER -> "ahead"
}

fun summarizeDetections(items: List<DetectedObject>, limit: Int = 4): String {
    if (items.isEmpty()) {
        return "I cannot clearly identify recognisable objects in this view."
    }
    val picked = items.take(limit)
    if (picked.size == 1) {
        val item = picked.first()
        return "There appears to be a ${item.label} ${positionPhrase(item.position)}."
    }
    val parts = picked.mapIndexed { index, item ->
        val prefix = if (index == picked.lastIndex) "and " else ""
        "$prefix a ${item.label} ${positionPhrase(item.position)}"
    }
    return "There is${parts.joinToString(",")}."
}
