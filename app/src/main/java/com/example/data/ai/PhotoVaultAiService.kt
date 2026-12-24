package com.example.data.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.model.CameraMovement
import com.example.data.model.SceneItem
import com.example.data.model.VaultPhoto
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "PhotoVaultAiService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class VaultPhotoAnalysis(
    val title: String,
    val caption: String,
    val tags: List<String>,
    val mood: String,
)

data class VaultPhotoMatch(
    val sceneIndex: Int,
    val photoId: String,
    val reason: String,
    val cameraMovement: CameraMovement = CameraMovement.SLOW_ZOOM_IN,
    val energyLevel: Int = 5,
)

/**
 * Firebase AI Logic service for:
 * 1) Auto-analyzing uploaded Gallery photos (title, description, searchable tags, mood)
 * 2) Semantically matching saved Vault photos to every scene of a video script
 */
class PhotoVaultAiService {

    private val photoAnalysisSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Short 2 to 4 word descriptive title for this photo"),
            "caption" to Schema.string(description = "Concise 1-sentence description of the subject, action, setting, and lighting in the photo"),
            "tags" to Schema.array(
                items = Schema.string(),
                description = "8 to 14 concrete English keywords covering objects, people, emotions, colors, settings, and storytelling themes this photo fits (e.g., night, city, alone, success, office, money, friends, smiling, nature, sunset, dark, book, study)",
            ),
            "mood" to Schema.string(description = "Single dominant mood word: dark, calm, happy, dramatic, inspiring, sad, professional, romantic, mysterious, or energetic"),
        ),
    )

    private val matchSchema = Schema.obj(
        properties = mapOf(
            "matches" to Schema.array(
                description = "One entry per script scene selecting the single best-fitting photoId and smart camera motion direction",
                items = Schema.obj(
                    properties = mapOf(
                        "sceneIndex" to Schema.integer(description = "Exact zero-based index of the scene"),
                        "photoId" to Schema.string(description = "Exact id of the chosen photo from the provided catalog"),
                        "cameraMovement" to Schema.enumeration(
                            values = CameraMovement.entries.map { it.name },
                            description = "Smart zoom/motion direction for this photo and narration line: STATIC_HOLD (NO zoom — use for photos with text/documents/logos, tight portraits/close-ups, or calm solemn truth), SLOW_ZOOM_IN (focus/tension/reveal/climax), SLOW_ZOOM_OUT (big picture/conclusion/relief), DOLLY_LEFT or DOLLY_RIGHT (storytelling movement/journey), PAN_UP (hope/power/rising ambition)",
                        ),
                        "energyLevel" to Schema.integer(description = "Motion speed/zoom strength from 1 (very gentle or still) to 10 (dramatic intense push-in)"),
                        "reason" to Schema.string(description = "Short 4 to 8 word reason why this photo and zoom/no-zoom choice fit this line"),
                    ),
                ),
            ),
        ),
    )

    private fun analysisConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = photoAnalysisSchema
        maxOutputTokens = 2048
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private fun matchConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = matchSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryAnalysisModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = analysisConfig(ThinkingLevel.LOW),
        )
    }

    private val fallbackAnalysisModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = analysisConfig(ThinkingLevel.MINIMAL),
        )
    }

    private val primaryMatchModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = matchConfig(ThinkingLevel.LOW),
        )
    }

    private val fallbackMatchModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = matchConfig(ThinkingLevel.MINIMAL),
        )
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    /** Analyzes a single uploaded Gallery photo with Gemini Vision to generate searchable metadata. */
    suspend fun analyzePhoto(bitmap: Bitmap): VaultPhotoAnalysis {
        val prompt = content {
            image(bitmap)
            text(
                "Analyze this photo carefully for a video editing media vault. " +
                    "Return a short descriptive title, a clear 1-sentence caption of what is actually visible, " +
                    "8-14 searchable English tags (subjects, setting, mood, colors, storytelling concepts), and a single dominant mood word. " +
                    "Base every detail strictly on what appears in the image."
            )
        }

        val jsonText = runWithFallback(primaryAnalysisModel, fallbackAnalysisModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString()
        }
        if (jsonText.isBlank()) {
            throw IllegalStateException("AI returned an empty analysis for this photo.")
        }

        val obj = JSONObject(jsonText)
        val title = obj.optString("title", "Saved Photo").trim().ifBlank { "Saved Photo" }.take(40)
        val caption = obj.optString("caption", "").trim()
        val mood = obj.optString("mood", "neutral").trim().lowercase().ifBlank { "neutral" }
        val tagsArray = obj.optJSONArray("tags")
        val tags = buildList {
            if (tagsArray != null) {
                for (i in 0 until tagsArray.length()) {
                    val tag = tagsArray.optString(i).trim().lowercase()
                    if (tag.isNotBlank() && tag !in this) add(tag)
                }
            }
        }
        return VaultPhotoAnalysis(title = title, caption = caption, tags = tags, mood = mood)
    }

    /**
     * Given a storyboard's scenes (in any language — Bengali, English, etc.) and the user's saved
     * Photo Vault, selects the best-matching photoId for every scene with minimal repetition.
     */
    suspend fun matchPhotosToScenes(
        scenes: List<SceneItem>,
        photos: List<VaultPhoto>,
    ): Map<Int, VaultPhotoMatch> {
        if (scenes.isEmpty() || photos.isEmpty()) return emptyMap()
        val validIds = photos.map { it.id }.toSet()

        // Single-photo vault shortcut: no need to waste an AI round trip when only 1 choice exists
        if (photos.size == 1) {
            val sole = photos.first()
            return scenes.indices.associateWith { idx ->
                VaultPhotoMatch(idx, sole.id, "Matched your saved photo: ${sole.title}")
            }
        }

        val photoCatalog = buildString {
            photos.forEachIndexed { i, p ->
                appendLine(
                    "${i + 1}. id=\"${p.id}\" | title=\"${p.title}\" | mood=\"${p.mood}\" | " +
                        "orientation=\"${p.orientationLabel}\" | tags=\"${p.tagsDisplay}\" | caption=\"${p.caption}\""
                )
            }
        }

        val result = mutableMapOf<Int, VaultPhotoMatch>()
        // Chunk large 5-10 min scripts safely (up to 16 scenes per call) to stay well inside token budgets
        val chunkSize = 16
        for (start in scenes.indices step chunkSize) {
            val end = (start + chunkSize).coerceAtMost(scenes.size)
            val slice = scenes.subList(start, end)
            val sceneBlock = buildString {
                slice.forEachIndexed { offset, scene ->
                    val globalIdx = start + offset
                    appendLine(
                        "sceneIndex=$globalIdx | role=${scene.beatRole.name} | emotion=${scene.narrationEmotion.name} | " +
                            "narration=\"${scene.narrationText.take(240)}\" | visualIntent=\"${scene.visualDescription.ifBlank { scene.aiImagePrompt }.take(200)}\""
                    )
                }
            }
            val prevPhotoId = result[start - 1]?.photoId.orEmpty()
            val promptText = """
                You are an expert cinematic video editor matching a creator's personal Gallery photo library to every scene of a video script (the narration may be Bengali, English, or any language).
                Choose the MOST semantically and emotionally appropriate photoId from the Photo Vault for EACH sceneIndex below, AND decide whether that photo should ZOOM/MOVE or stay COMPLETELY STILL (STATIC_HOLD) based on both the script line and the photo's content.
                Rules:
                - ONLY use exact photoId values listed in the Photo Vault.
                - Understand the meaning and emotion of the narration line (not just literal words).
                - Maximize variety: avoid reusing the same photo back-to-back unless no other photo fits at all${if (prevPhotoId.isNotBlank()) " (the previous scene used \"$prevPhotoId\")" else ""}.
                - Smart Zoom / No-Zoom rules:
                  * Choose STATIC_HOLD (no zoom at all!) when the photo contains readable text, screenshots, quotes, documents, logos, tight face close-ups, or when the narration is calm/solemn/reflective truth that benefits from stillness.
                  * Choose SLOW_ZOOM_IN when the line is a hook, secret, tension, warning, emotional focus, or dramatic reveal.
                  * Choose SLOW_ZOOM_OUT when zooming back to show big-picture context, closure, sadness, or wide scenery.
                  * Choose DOLLY_LEFT or DOLLY_RIGHT for movement, progression, timelines, or storytelling transitions.
                  * Choose PAN_UP for ambition, growth, victory, tall buildings/mountains, or rising hope.
                - Vary cameraMovement naturally across consecutive scenes; never zoom every single photo identically.
                - Return energyLevel 1-10 (1-3 for subtle/still, 4-6 for smooth cinematic glide, 7-10 for dramatic push-in).
                - Return a concise 4-8 word reason in English explaining the photo & motion choice.

                PHOTO VAULT:
                $photoCatalog

                SCENES TO MATCH:
                $sceneBlock
            """.trimIndent()

            val jsonText = runWithFallback(primaryMatchModel, fallbackMatchModel) { model ->
                val sb = StringBuilder()
                model.generateContentStream(promptText).collect { chunk ->
                    sb.append(chunk.text.orEmpty())
                }
                sb.toString()
            }
            if (jsonText.isBlank()) continue

            val root = JSONObject(jsonText)
            val matchesArr = root.optJSONArray("matches") ?: continue
            for (i in 0 until matchesArr.length()) {
                val item = matchesArr.optJSONObject(i) ?: continue
                val sceneIdx = item.optInt("sceneIndex", -1)
                val photoId = item.optString("photoId", "").trim()
                val rawMove = item.optString("cameraMovement", CameraMovement.SLOW_ZOOM_IN.name).trim()
                val move = runCatching { CameraMovement.valueOf(rawMove) }.getOrDefault(CameraMovement.SLOW_ZOOM_IN)
                val energy = item.optInt("energyLevel", if (move == CameraMovement.STATIC_HOLD) 2 else 5).coerceIn(1, 10)
                val reason = item.optString("reason", "Matched to narration meaning").trim()
                if (sceneIdx in start until end && photoId in validIds) {
                    result[sceneIdx] = VaultPhotoMatch(
                        sceneIndex = sceneIdx,
                        photoId = photoId,
                        reason = reason.ifBlank { "AI matched your photo" },
                        cameraMovement = move,
                        energyLevel = energy,
                    )
                }
            }
        }

        // Fill any missing scene indexes strictly from real photos in the vault avoiding back-to-back repeats
        for (idx in scenes.indices) {
            if (idx !in result) {
                val prevId = result[idx - 1]?.photoId
                val fallbackPhoto = photos.firstOrNull { it.id != prevId } ?: photos[idx % photos.size]
                val scene = scenes[idx]
                result[idx] = VaultPhotoMatch(
                    sceneIndex = idx,
                    photoId = fallbackPhoto.id,
                    reason = "From your Photo Vault: ${fallbackPhoto.title}",
                    cameraMovement = scene.cameraMovement,
                    energyLevel = scene.energyLevel,
                )
            }
        }
        return result
    }
}
