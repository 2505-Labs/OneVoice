package com.onevoice.app.ai

import com.onevoice.app.BuildConfig
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

enum class VisionTask {
    DESCRIBE,
    READ_TEXT,
    FIND_OBJECT,
    OBSTACLE,
    PEOPLE,
}

data class OpenRouterResult(
    val ok: Boolean,
    val spoken: String,
    val keyMissing: Boolean = false,
)

/**
 * Primary vision brain via OpenRouter multimodal models.
 * Callers may fall back to on-device ML Kit only if the key is missing or the request fails.
 */
class OpenRouterClient(
    private val apiKey: String = BuildConfig.OPENROUTER_API_KEY,
    private val model: String = BuildConfig.OPENROUTER_MODEL.ifBlank {
        "openai/gpt-4o-mini"
    },
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()

    val hasKey: Boolean
        get() = apiKey.isNotBlank()

    fun analyze(
        jpegBase64: String,
        task: VisionTask,
        target: String? = null,
        userQuestion: String? = null,
    ): OpenRouterResult {
        if (!hasKey) {
            return OpenRouterResult(
                ok = false,
                spoken = "OpenRouter key not set. Add OPENROUTER_API_KEY in local.properties.",
                keyMissing = true,
            )
        }

        val question = userQuestion ?: promptFor(task, target)

        return try {
            val body = JSONObject()
                .put("model", model)
                .put(
                    "messages",
                    JSONArray()
                        .put(
                            JSONObject()
                                .put("role", "system")
                                .put("content", SYSTEM_PROMPT),
                        )
                        .put(
                            JSONObject()
                                .put("role", "user")
                                .put(
                                    "content",
                                    JSONArray()
                                        .put(JSONObject().put("type", "text").put("text", question))
                                        .put(
                                            JSONObject()
                                                .put("type", "image_url")
                                                .put(
                                                    "image_url",
                                                    JSONObject().put(
                                                        "url",
                                                        "data:image/jpeg;base64,$jpegBase64",
                                                    ),
                                                ),
                                        ),
                                ),
                        ),
                )
                .put("max_tokens", 220)

            val request = Request.Builder()
                .url("https://openrouter.ai/api/v1/chat/completions")
                .addHeader("Authorization", "Bearer $apiKey")
                .addHeader("Content-Type", "application/json")
                .addHeader("HTTP-Referer", "https://onevoice.app")
                .addHeader("X-Title", "OneVoice")
                .post(body.toString().toRequestBody("application/json".toMediaType()))
                .build()

            client.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val detail = runCatching {
                        JSONObject(raw).optString("error").ifBlank {
                            JSONObject(raw).optJSONObject("error")?.optString("message").orEmpty()
                        }
                    }.getOrDefault("")
                    return OpenRouterResult(
                        ok = false,
                        spoken = "OpenRouter vision failed (${response.code})" +
                            (if (detail.isNotBlank()) ": $detail" else "") +
                            ". Falling back if possible.",
                    )
                }
                val content = JSONObject(raw)
                    .optJSONArray("choices")
                    ?.optJSONObject(0)
                    ?.optJSONObject("message")
                    ?.optString("content")
                    ?.trim()
                    .orEmpty()

                if (content.isBlank()) {
                    OpenRouterResult(ok = false, spoken = "OpenRouter returned an empty vision answer.")
                } else {
                    OpenRouterResult(ok = true, spoken = content)
                }
            }
        } catch (e: Exception) {
            OpenRouterResult(
                ok = false,
                spoken = "OpenRouter is unreachable (${e.javaClass.simpleName}). Falling back if possible.",
            )
        }
    }

    companion object {
        private const val SYSTEM_PROMPT =
            "You are OneVoice, an assistive vision guide for blind users in India. " +
                "Reply in short spoken English (1–3 sentences). Use left/centre/right. " +
                "Never say the path is clear. Never identify people by name or face. " +
                "If unsure, say so. For text, read it aloud accurately; support English and Indian languages when visible. " +
                "Do not invent details that are not in the image."

        fun promptFor(task: VisionTask, target: String?): String = when (task) {
            VisionTask.DESCRIBE ->
                "Describe what is around the user from this camera view. Mention useful landmarks, furniture, doors, and people positions."

            VisionTask.READ_TEXT ->
                "Read all clearly visible text in this image aloud (signs, boards, labels, screens). " +
                    "If text is unclear, say so and suggest moving closer. Prefer the most important sign first."

            VisionTask.FIND_OBJECT ->
                "Help the user find: ${target ?: "the requested object"}. " +
                    "If you see it, say where it is (left/centre/right) and ask them to move closer to confirm. " +
                    "If not visible, say you may not have found it and ask them to scan slowly."

            VisionTask.OBSTACLE ->
                "Warn about objects that may be in or near the walking path in this view. " +
                    "Be cautious. Never claim the path is clear. If nothing obvious, say you do not see an obvious obstacle but that does not mean the path is safe."

            VisionTask.PEOPLE ->
                "Describe whether people are visible and roughly where (left/centre/right). Do not identify who they are."
        }
    }
}
