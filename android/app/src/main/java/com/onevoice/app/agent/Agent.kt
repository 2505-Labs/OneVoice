package com.onevoice.app.agent

import android.graphics.Bitmap
import com.onevoice.app.ai.OpenRouterClient
import com.onevoice.app.ai.VisionTask
import com.onevoice.app.nav.findDestination
import com.onevoice.app.nav.navigationIntro
import com.onevoice.app.vision.DetectedObject
import com.onevoice.app.vision.FrameCapture
import com.onevoice.app.vision.ImagePosition
import com.onevoice.app.vision.VisionModels
import com.onevoice.app.vision.positionPhrase
import com.onevoice.app.vision.summarizeDetections
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AgentResult(
    val spoken: String,
    val status: Status = Status.OK,
    val detections: List<DetectedObject> = emptyList(),
) {
    enum class Status { OK, UNCERTAIN, NEEDS_CAMERA, KEY_NOT_SET, ERROR }
}

/**
 * Vision tools prefer OpenRouter Vision. ML Kit is offline / failure fallback only.
 */
class Agent(
    private val vision: VisionModels = VisionModels(),
    private val openRouter: OpenRouterClient = OpenRouterClient(),
) {
    var lastSpoken: String = ""
    private var navId: String? = null
    private var navStep: Int = 0

    val openRouterReady: Boolean
        get() = openRouter.hasKey

    suspend fun handle(
        utterance: String,
        frameProvider: suspend () -> Bitmap?,
        cameraOn: Boolean,
    ): AgentResult {
        val intent = parseIntent(utterance)
        val result = when (intent.kind) {
            IntentKind.HELP -> AgentResult(helpMessage())
            IntentKind.STOP -> {
                navId = null
                navStep = 0
                AgentResult("Stopped.")
            }
            IntentKind.REPEAT -> AgentResult(lastSpoken.ifBlank { "I have nothing to repeat yet." })
            IntentKind.SLOWER -> AgentResult("I will speak more slowly. Say your next request when ready.")
            IntentKind.NAVIGATE -> handleNavigate(intent)
            IntentKind.DESCRIBE,
            IntentKind.READ_TEXT,
            IntentKind.FIND_OBJECT,
            IntentKind.OBSTACLE,
            IntentKind.PEOPLE,
            -> {
                if (!cameraOn) {
                    AgentResult(
                        "Camera assistance is off. Please turn on the camera and ask again.",
                        AgentResult.Status.NEEDS_CAMERA,
                    )
                } else {
                    val bitmap = frameProvider()
                    if (bitmap == null) {
                        AgentResult(
                            "I could not capture a clear frame. Please steady the phone and try again.",
                            AgentResult.Status.ERROR,
                        )
                    } else {
                        try {
                            when (intent.kind) {
                                IntentKind.DESCRIBE -> visionWithOpenRouter(
                                    bitmap,
                                    VisionTask.DESCRIBE,
                                    fallback = { describeFallback(it) },
                                )
                                IntentKind.READ_TEXT -> visionWithOpenRouter(
                                    bitmap,
                                    VisionTask.READ_TEXT,
                                    fallback = { readTextFallback(it) },
                                )
                                IntentKind.FIND_OBJECT -> visionWithOpenRouter(
                                    bitmap,
                                    VisionTask.FIND_OBJECT,
                                    target = intent.target,
                                    fallback = { findObjectFallback(it, intent.target) },
                                )
                                IntentKind.OBSTACLE -> visionWithOpenRouter(
                                    bitmap,
                                    VisionTask.OBSTACLE,
                                    fallback = { obstaclesFallback(it) },
                                )
                                IntentKind.PEOPLE -> visionWithOpenRouter(
                                    bitmap,
                                    VisionTask.PEOPLE,
                                    fallback = { peopleFallback(it) },
                                )
                                else -> AgentResult(helpMessage(), AgentResult.Status.UNCERTAIN)
                            }
                        } finally {
                            if (!bitmap.isRecycled) bitmap.recycle()
                        }
                    }
                }
            }
            IntentKind.UNKNOWN -> AgentResult(
                "I am not sure what you need. ${helpMessage()}",
                AgentResult.Status.UNCERTAIN,
            )
        }
        lastSpoken = result.spoken
        return result
    }

    private suspend fun visionWithOpenRouter(
        bitmap: Bitmap,
        task: VisionTask,
        target: String? = null,
        fallback: suspend (Bitmap) -> AgentResult,
    ): AgentResult {
        val cloud = withContext(Dispatchers.IO) {
            openRouter.analyze(
                jpegBase64 = FrameCapture.toJpegBase64(bitmap),
                task = task,
                target = target,
            )
        }

        if (cloud.ok) {
            return AgentResult(cloud.spoken, AgentResult.Status.OK)
        }

        if (cloud.keyMissing) {
            val offline = fallback(bitmap)
            return offline.copy(
                spoken = "OpenRouter key not set. Using on-device fallback. ${offline.spoken}",
                status = AgentResult.Status.KEY_NOT_SET,
            )
        }

        val offline = fallback(bitmap)
        return offline.copy(
            spoken = "${cloud.spoken} ${offline.spoken}",
            status = AgentResult.Status.UNCERTAIN,
        )
    }

    private suspend fun describeFallback(bitmap: Bitmap): AgentResult {
        val detections = vision.detectObjects(bitmap)
        return AgentResult(
            spoken = "${summarizeDetections(detections)} I may miss glass, holes, or low obstacles.",
            status = if (detections.isEmpty()) AgentResult.Status.UNCERTAIN else AgentResult.Status.OK,
            detections = detections,
        )
    }

    private suspend fun readTextFallback(bitmap: Bitmap): AgentResult {
        val (text, confidence) = vision.readText(bitmap)
        if (text.isBlank() || confidence < 0.35f) {
            return AgentResult(
                "I couldn't read that clearly. Please move closer, steady the camera, or change the angle.",
                AgentResult.Status.UNCERTAIN,
            )
        }
        val uncertain = confidence < 0.6f
        val spoken = if (uncertain) {
            "The text appears to say: $text. The reading is uncertain — please verify important details."
        } else {
            "The text appears to say: $text."
        }
        return AgentResult(spoken, if (uncertain) AgentResult.Status.UNCERTAIN else AgentResult.Status.OK)
    }

    private suspend fun findObjectFallback(bitmap: Bitmap, target: String?): AgentResult {
        if (target.isNullOrBlank()) {
            return AgentResult(
                "What would you like me to find? For example, say find my bottle.",
                AgentResult.Status.UNCERTAIN,
            )
        }
        val detections = vision.detectObjects(bitmap)
        val matches = detections.filter { it.label.contains(target, ignoreCase = true) }
        if (matches.isEmpty()) {
            return AgentResult(
                "I may not have found a $target in this view. Keep scanning slowly and ask again.",
                AgentResult.Status.UNCERTAIN,
                detections,
            )
        }
        val best = matches.first()
        return AgentResult(
            "I can see what looks like a ${best.label} ${positionPhrase(best.position)}. Please move closer to confirm.",
            if (best.confidence > 0.5f) AgentResult.Status.OK else AgentResult.Status.UNCERTAIN,
            matches,
        )
    }

    private suspend fun obstaclesFallback(bitmap: Bitmap): AgentResult {
        val detections = vision.detectObjects(bitmap)
        val blockers = setOf(
            "chair", "couch", "person", "bicycle", "car", "plant", "bag", "backpack", "bottle",
        )
        val obstacles = detections.filter { det ->
            blockers.any { det.label.contains(it, ignoreCase = true) } &&
                (det.position == ImagePosition.CENTER || det.position == ImagePosition.LEFT)
        }
        if (obstacles.isEmpty()) {
            return AgentResult(
                "I do not see an obvious object in the centre of the camera view, but that does not mean the path is clear. Please continue using your cane or guide.",
                AgentResult.Status.UNCERTAIN,
                detections,
            )
        }
        val first = obstacles.first()
        return AgentResult(
            "There may be a ${first.label} ${positionPhrase(first.position)}. Please stop and check your surroundings. This is an aid, not a safety guarantee.",
            AgentResult.Status.OK,
            obstacles,
        )
    }

    private suspend fun peopleFallback(bitmap: Bitmap): AgentResult {
        val detections = vision.detectObjects(bitmap)
        val people = detections.filter { it.label.contains("person", ignoreCase = true) }
        return when {
            people.isEmpty() -> AgentResult(
                "I do not clearly see a person in the current camera view.",
                AgentResult.Status.UNCERTAIN,
                detections,
            )
            people.size == 1 -> AgentResult(
                "A person appears to be ${positionPhrase(people.first().position)}.",
                AgentResult.Status.OK,
                people,
            )
            else -> AgentResult(
                "I can see ${people.size} people nearby in the camera view.",
                AgentResult.Status.OK,
                people,
            )
        }
    }

    private fun handleNavigate(intent: Intent): AgentResult {
        val query = intent.target ?: intent.raw
        val dest = findDestination(query)
            ?: return AgentResult(
                "I only have a small demo map right now: reception, lift, pharmacy, or exit.",
                AgentResult.Status.UNCERTAIN,
            )

        if (navId != dest.id) {
            navId = dest.id
            navStep = 1
            return AgentResult(navigationIntro(dest))
        }

        if (navStep >= dest.steps.size) {
            navId = null
            navStep = 0
            return AgentResult(
                "I cannot verify that you have arrived at ${dest.name} without a reliable location reference. Please confirm with a landmark or staff.",
            )
        }
        val spoken = dest.steps[navStep]
        navStep += 1
        if (navStep >= dest.steps.size) {
            navId = null
            navStep = 0
        }
        return AgentResult(spoken)
    }

    fun close() {
        vision.close()
    }
}
