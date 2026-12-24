package com.example.data.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.model.CameraMovement
import com.example.data.model.SceneItem
import com.example.data.model.VaultPhoto
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "PhotoVaultAiService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|500|502|503|504)\\b")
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
    "something unexpected",
    "internal error",
    "internal server",
    "try again later",
    "busy",
    "temporarily",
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
                        "transitionKind" to Schema.enumeration(
                            values = listOf("CROSS_DISSOLVE", "SOFT_ZOOM_FLOW", "WHIP_PAN"),
                            description = "How this photo blends seamlessly from the previous photo: CROSS_DISSOLVE (invisible silky cinema dissolve for emotional/calm lines), SOFT_ZOOM_FLOW (flowing push-through blend for tension/reveals), WHIP_PAN (fast directional motion blend for punchy short keyword cuts)",
                        ),
                        "reason" to Schema.string(description = "Short 4 to 8 word reason why this photo and zoom/no-zoom choice fit this line"),
                    ),
                ),
            ),
        ),
    )

    private fun analysisConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = photoAnalysisSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private fun matchConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = matchSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    // Fast lightweight tagging leads with gemini-3.5-flash-lite (MINIMAL) to avoid burst latency/timeouts
    private val primaryAnalysisModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = analysisConfig(ThinkingLevel.MINIMAL),
        )
    }

    private val fallbackAnalysisModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = analysisConfig(ThinkingLevel.LOW),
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

    private val rescueMatchModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            },
        )
    }

    private fun isNonRetryableAuthError(e: Exception): Boolean {
        val message = buildString {
            append(e.message.orEmpty())
            append(' ')
            append(e.cause?.message.orEmpty())
        }.lowercase()
        return "app check" in message ||
            "api key" in message ||
            "permission denied" in message ||
            "unauthenticated" in message ||
            NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (isNonRetryableAuthError(e)) return false
        if (e is RequestTimeoutException || e is QuotaExceededException || e is ServerException) return true
        val message = buildString {
            append(e.message.orEmpty())
            append(' ')
            append(e.cause?.message.orEmpty())
        }.lowercase()
        if (TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
            TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        ) {
            return true
        }
        val simpleName = e::class.java.simpleName.lowercase()
        return "unknown" in simpleName ||
            "unavailable" in simpleName ||
            "timeout" in simpleName ||
            "firebaseai" in simpleName
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T,
    ): T {
        val attempts = listOf(
            Triple("primary", primary, PRIMARY_TIMEOUT_MS),
            Triple("fallback", fallback, FALLBACK_TIMEOUT_MS),
            Triple("fallback-retry", fallback, FALLBACK_TIMEOUT_MS),
        )
        var lastError: Exception? = null
        for ((index, attempt) in attempts.withIndex()) {
            val (label, model, timeoutMs) = attempt
            try {
                return withTimeout(timeoutMs) { block(model) }
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                Log.w(TAG, "Attempt '$label' timed out after ${timeoutMs}ms", e)
                lastError = e
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (isNonRetryableAuthError(e)) throw e
                Log.w(TAG, "Attempt '$label' failed (${e::class.java.simpleName}: ${e.message})", e)
                if (!isTransientFailure(e) && index >= 1) throw e
                lastError = e
            }
            if (index < attempts.lastIndex) {
                delay(900L * (index + 1))
            }
        }
        throw lastError ?: IllegalStateException("AI servers are currently busy. Please try again.")
    }

    /** Analyzes a single uploaded Gallery photo with Gemini Vision to generate searchable metadata. */
    suspend fun analyzePhoto(bitmap: Bitmap): VaultPhotoAnalysis {
        val jpegBytes = ByteArrayOutputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
            out.toByteArray()
        }
        val promptText = "Analyze this photo carefully for a video editing media vault. " +
            "Return a short descriptive title, a clear 1-sentence caption of what is actually visible, " +
            "8-14 searchable English tags (subjects, setting, mood, colors, storytelling concepts), and a single dominant mood word. " +
            "Base every detail strictly on what appears in the image."

        val jpegPrompt = content {
            inlineData(jpegBytes, "image/jpeg")
            text(promptText)
        }

        val jsonText = try {
            runWithFallback(primaryAnalysisModel, fallbackAnalysisModel) { model ->
                val sb = StringBuilder()
                model.generateContentStream(jpegPrompt).collect { chunk ->
                    sb.append(chunk.text.orEmpty())
                }
                val result = sb.toString().trim()
                if (result.isBlank()) {
                    throw IllegalStateException("AI returned an empty analysis for this photo.")
                }
                JSONObject(result)
                result
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isNonRetryableAuthError(e)) throw e
            Log.w(TAG, "Structured photo analysis failed; trying schema-free JSON rescue", e)
            delay(1_000L)
            val rescuePrompt = content {
                inlineData(jpegBytes, "image/jpeg")
                text(
                    promptText +
                        "\nReturn ONLY valid JSON: {\"title\":\"...\",\"caption\":\"...\",\"tags\":[\"...\"],\"mood\":\"dark|calm|happy|dramatic|inspiring|sad|professional|romantic|mysterious|energetic\"}"
                )
            }
            val raw = withTimeout(FALLBACK_TIMEOUT_MS) {
                val sb = StringBuilder()
                rescueMatchModel.generateContentStream(rescuePrompt).collect { chunk ->
                    sb.append(chunk.text.orEmpty())
                }
                sb.toString().trim()
            }
            val startIdx = raw.indexOf('{')
            val endIdx = raw.lastIndexOf('}')
            val candidate = if (startIdx >= 0 && endIdx > startIdx) raw.substring(startIdx, endIdx + 1) else raw
            if (candidate.isBlank()) throw e
            JSONObject(candidate)
            candidate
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
            } else {
                val rawCsv = obj.optString("tags", "")
                rawCsv.split(",").map { it.trim().lowercase() }.filter { it.isNotBlank() }.forEach { tag ->
                    if (tag !in this) add(tag)
                }
            }
        }
        return VaultPhotoAnalysis(title = title, caption = caption, tags = tags, mood = mood)
    }

    private data class PhraseBeatDraft(
        val sceneIdx: Int,
        val globalBeatIdx: Int,
        val phraseText: String,
        val startFraction: Float,
        val endFraction: Float,
        val sceneEmotion: String,
        val beatRole: String,
    )

    /**
     * Splits a spoken scene narration into fast, natural short phrase/clause beats (~1.6s–3.4s each)
     * so photos change dynamically on short clauses & key words while voiceover plays continuously.
     */
    private fun splitSceneIntoMicroBeats(scene: SceneItem, sceneIdx: Int, startGlobalIdx: Int): List<PhraseBeatDraft> {
        val text = scene.narrationText.trim()
        if (text.isBlank()) {
            return listOf(
                PhraseBeatDraft(
                    sceneIdx = sceneIdx,
                    globalBeatIdx = startGlobalIdx,
                    phraseText = scene.motionHeadline.ifBlank { "Scene ${sceneIdx + 1}" },
                    startFraction = 0f,
                    endFraction = 1f,
                    sceneEmotion = scene.narrationEmotion.name,
                    beatRole = scene.beatRole.name,
                )
            )
        }

        // First split cleanly on Bengali & English punctuation / major connectors
        val clauseRegex = Regex("(?<=[।.,;!?—–:])\\s+|\\s+(?=(?:এবং|কিন্তু|তাই|আর|কারণ|যখন|তখন|তবে|যদি|অথবা|and|but|because|when|then|so|while|which|or)\\b)", RegexOption.IGNORE_CASE)
        val rawClauses = text.split(clauseRegex).map { it.trim() }.filter { it.isNotBlank() }

        // Ensure beats are punchy: break long clauses (> 6 words) into ~4-5 word visual phrases, merge tiny 1-word fragments
        val maxWordsPerBeat = if (scene.durationMs >= 6500L) 5 else 6
        val refined = mutableListOf<String>()
        for (clause in rawClauses.ifEmpty { listOf(text) }) {
            val words = clause.split(Regex("\\s+")).filter { it.isNotBlank() }
            if (words.size <= maxWordsPerBeat) {
                if (words.size == 1 && refined.isNotEmpty() && refined.last().split(Regex("\\s+")).size < 4) {
                    refined[refined.lastIndex] = "${refined.last()} ${words[0]}"
                } else {
                    refined.add(clause)
                }
            } else {
                var i = 0
                while (i < words.size) {
                    val remaining = words.size - i
                    val take = when {
                        remaining <= maxWordsPerBeat -> remaining
                        remaining <= maxWordsPerBeat + 2 -> remaining / 2
                        else -> 4
                    }
                    refined.add(words.subList(i, i + take).joinToString(" "))
                    i += take
                }
            }
        }

        // Also enforce a target max ~3.4s per photo beat even for very slow narration
        val maxBeatsAllowed = ((scene.durationMs / 1600L).toInt()).coerceIn(1, 10)
        val finalPhrases = if (refined.size > maxBeatsAllowed) {
            val merged = mutableListOf<String>()
            val step = refined.size.toFloat() / maxBeatsAllowed.toFloat()
            var prev = 0
            for (b in 1..maxBeatsAllowed) {
                val next = (b * step).toInt().coerceIn(prev + 1, refined.size)
                merged.add(refined.subList(prev, next).joinToString(" "))
                prev = next
                if (prev >= refined.size) break
            }
            merged
        } else {
            refined
        }

        // Allocate time fractions proportionally to phrase length (chars + slight pause weight)
        val weights = finalPhrases.map { maxOf(3, it.replace(Regex("\\s+"), "").length).toFloat() }
        val totalW = weights.sum().coerceAtLeast(1f)
        var cursor = 0f
        return finalPhrases.mapIndexed { idx, phrase ->
            val start = cursor
            val end = if (idx == finalPhrases.lastIndex) 1f else (cursor + weights[idx] / totalW).coerceIn(start + 0.05f, 1f)
            cursor = end
            PhraseBeatDraft(
                sceneIdx = sceneIdx,
                globalBeatIdx = startGlobalIdx + idx,
                phraseText = phrase,
                startFraction = start,
                endFraction = end,
                sceneEmotion = scene.narrationEmotion.name,
                beatRole = scene.beatRole.name,
            )
        }
    }

    /**
     * Phrase-level AI photo matcher for seamless "one continuous motion video" output.
     * Splits every sentence into short clauses/keywords and matches EVERY beat to the best
     * photo from the user's Vault with smart zoom / no-zoom + silky cross-dissolve transitions.
     */
    suspend fun matchPhotoBeatsToScenes(
        scenes: List<SceneItem>,
        photos: List<VaultPhoto>,
    ): List<SceneItem> {
        if (scenes.isEmpty() || photos.isEmpty()) return scenes
        val validIds = photos.map { it.id }.toSet()
        val byId = photos.associateBy { it.id }

        // Build global micro-beat list across the entire script
        val allDrafts = mutableListOf<PhraseBeatDraft>()
        scenes.forEachIndexed { sIdx, scene ->
            allDrafts.addAll(splitSceneIntoMicroBeats(scene, sIdx, allDrafts.size))
        }

        // Fast path if user only has 1 photo saved
        if (photos.size == 1) {
            val sole = photos.first()
            val byScene = allDrafts.groupBy { it.sceneIdx }
            return scenes.mapIndexed { sIdx, scene ->
                val beats = byScene[sIdx].orEmpty().mapIndexed { bIdx, d ->
                    com.example.data.model.PhotoBeat(
                        phraseText = d.phraseText,
                        photoLocalPath = sole.localPath,
                        startFraction = d.startFraction,
                        endFraction = d.endFraction,
                        cameraMovement = if (bIdx % 3 == 2) CameraMovement.STATIC_HOLD else CameraMovement.SLOW_ZOOM_IN,
                        energyLevel = 4,
                        transitionKind = "CROSS_DISSOLVE",
                        reason = "From your Photo Vault: ${sole.title}",
                    )
                }
                scene.copy(
                    clipLocalPath = sole.localPath,
                    clipThumbnailUrl = null,
                    clipIsVideo = false,
                    photoBeats = beats,
                    cameraMovement = beats.firstOrNull()?.cameraMovement ?: scene.cameraMovement,
                    visualReason = "From your Photo Vault: ${sole.title}",
                )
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

        data class BeatDecision(
            val photoId: String,
            val cameraMovement: CameraMovement,
            val energyLevel: Int,
            val transitionKind: String,
            val reason: String,
        )

        val decisions = mutableMapOf<Int, BeatDecision>()
        val chunkSize = 12
        for (start in allDrafts.indices step chunkSize) {
            val end = (start + chunkSize).coerceAtMost(allDrafts.size)
            val slice = allDrafts.subList(start, end)
            val prevPhotoId = decisions[start - 1]?.photoId.orEmpty()
            val beatBlock = buildString {
                slice.forEach { d ->
                    val durMs = ((d.endFraction - d.startFraction) * scenes[d.sceneIdx].durationMs).toLong()
                    appendLine(
                        "sceneIndex=${d.globalBeatIdx} | durMs=$durMs | role=${d.beatRole} | emotion=${d.sceneEmotion} | " +
                            "phrase=\"${d.phraseText.take(160)}\""
                    )
                }
            }

            val promptText = """
                You are a master film editor creating ONE seamless, flowing motion video from a creator's personal Gallery photos.
                The script is broken into SHORT phrase/keyword beats (each 1.5s-3.5s long) so photos shift naturally with the spoken words instead of sitting still too long.
                The narration may be Bengali, Banglish, or English — understand the deep meaning, emotion, metaphors, and imagery of EVERY short phrase!
                For EACH sceneIndex (beat) below:
                1. Pick the BEST semantically & emotionally matching photoId from the PHOTO VAULT (strictly use ONLY listed IDs).
                2. Strongly avoid repeating the exact same photo back-to-back${if (prevPhotoId.isNotBlank()) " (the previous beat used \"$prevPhotoId\")" else ""}. Try to use the full variety of matching photos across the video!
                3. Smart Zoom / No-Zoom rules:
                   - STATIC_HOLD (NO zoom at all!): when the photo has readable text/quotes/screenshots/logos, tight face portraits, or the phrase is a calm solemn truth.
                   - SLOW_ZOOM_IN: focus, tension, hook, reveal, intense keyword.
                   - SLOW_ZOOM_OUT: big picture, release, reflection, ending.
                   - DOLLY_LEFT / DOLLY_RIGHT: story motion, change, journey, contrast.
                   - PAN_UP: growth, power, ambition, rising hope.
                4. Choose transitionKind to make separate photos blend like ONE continuous motion video:
                   - CROSS_DISSOLVE (invisible silky cinema dissolve — best for emotional/smooth lines)
                   - SOFT_ZOOM_FLOW (zoom-through blend — best for tension/reveal transitions)
                   - WHIP_PAN (fast directional blur glide — best for energetic short keyword beats)
                5. Return energyLevel 1-10 (1-3 subtle/still, 4-6 silky glide, 7-10 intense push) and a 4-8 word reason.

                PHOTO VAULT:
                $photoCatalog

                SHORT PHRASE / KEYWORD BEATS TO MATCH:
                $beatBlock
            """.trimIndent()

            val jsonText = try {
                runWithFallback(primaryMatchModel, fallbackMatchModel) { model ->
                    val sb = StringBuilder()
                    model.generateContentStream(promptText).collect { chunk ->
                        sb.append(chunk.text.orEmpty())
                    }
                    val result = sb.toString()
                    if (result.isBlank()) throw IllegalStateException("Empty photo match stream")
                    JSONObject(result)
                    result
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (isNonRetryableAuthError(e)) throw e
                Log.w(TAG, "Structured photo match failed for chunk $start..$end; trying schema-free JSON rescue", e)
                runCatching {
                    delay(1_000L)
                    val rescuePrompt = promptText + "\n\nReturn ONLY valid JSON: {\"matches\":[{\"sceneIndex\":0,\"photoId\":\"...\",\"cameraMovement\":\"STATIC_HOLD|SLOW_ZOOM_IN|SLOW_ZOOM_OUT|DOLLY_LEFT|DOLLY_RIGHT|PAN_UP\",\"energyLevel\":5,\"transitionKind\":\"CROSS_DISSOLVE|SOFT_ZOOM_FLOW|WHIP_PAN\",\"reason\":\"...\"}]}"
                    val raw = withTimeout(FALLBACK_TIMEOUT_MS) {
                        val sb = StringBuilder()
                        rescueMatchModel.generateContentStream(rescuePrompt).collect { chunk ->
                            sb.append(chunk.text.orEmpty())
                        }
                        sb.toString().trim()
                    }
                    val s = raw.indexOf('{')
                    val t = raw.lastIndexOf('}')
                    if (s >= 0 && t > s) raw.substring(s, t + 1) else raw
                }.getOrElse { rescueErr ->
                    if (rescueErr is CancellationException) throw rescueErr
                    Log.w(TAG, "Rescue photo match also hit transient error for chunk $start..$end; continuing gracefully", rescueErr)
                    ""
                }
            }
            if (jsonText.isBlank()) continue

            val root = runCatching { JSONObject(jsonText) }.getOrNull() ?: continue
            val arr = root.optJSONArray("matches") ?: continue
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val beatIdx = item.optInt("sceneIndex", -1)
                val photoId = item.optString("photoId", "").trim()
                val rawMove = item.optString("cameraMovement", CameraMovement.SLOW_ZOOM_IN.name).trim()
                val move = runCatching { CameraMovement.valueOf(rawMove) }.getOrDefault(CameraMovement.SLOW_ZOOM_IN)
                val energy = item.optInt("energyLevel", if (move == CameraMovement.STATIC_HOLD) 2 else 5).coerceIn(1, 10)
                val transition = item.optString("transitionKind", "CROSS_DISSOLVE").trim()
                    .takeIf { it in setOf("CROSS_DISSOLVE", "SOFT_ZOOM_FLOW", "WHIP_PAN") } ?: "CROSS_DISSOLVE"
                val reason = item.optString("reason", "Matched to phrase meaning").trim()
                if (beatIdx in start until end && photoId in validIds) {
                    decisions[beatIdx] = BeatDecision(
                        photoId = photoId,
                        cameraMovement = move,
                        energyLevel = energy,
                        transitionKind = transition,
                        reason = reason.ifBlank { "AI matched phrase" },
                    )
                }
            }
        }

        // Convert global beat decisions back onto each scene's photoBeats list
        val draftsByScene = allDrafts.groupBy { it.sceneIdx }
        var lastUsedPhotoId: String? = null
        return scenes.mapIndexed { sIdx, scene ->
            val drafts = draftsByScene[sIdx].orEmpty()
            val beats = drafts.mapIndexed { bIdx, d ->
                val dec = decisions[d.globalBeatIdx]
                val chosenPhoto = dec?.photoId?.let { byId[it] } ?: run {
                    // Fallback picks a different photo than the immediately preceding beat
                    photos.firstOrNull { it.id != lastUsedPhotoId } ?: photos[d.globalBeatIdx % photos.size]
                }
                lastUsedPhotoId = chosenPhoto.id
                com.example.data.model.PhotoBeat(
                    phraseText = d.phraseText,
                    photoLocalPath = chosenPhoto.localPath,
                    startFraction = d.startFraction,
                    endFraction = d.endFraction,
                    cameraMovement = dec?.cameraMovement ?: if (bIdx % 3 == 2) CameraMovement.STATIC_HOLD else CameraMovement.SLOW_ZOOM_IN,
                    energyLevel = dec?.energyLevel ?: 5,
                    transitionKind = dec?.transitionKind ?: "CROSS_DISSOLVE",
                    reason = dec?.reason ?: "Vault match: ${chosenPhoto.title}",
                )
            }
            val lead = beats.firstOrNull()
            scene.copy(
                clipLocalPath = lead?.photoLocalPath ?: scene.clipLocalPath,
                clipThumbnailUrl = null,
                clipIsVideo = false,
                photoBeats = beats,
                cameraMovement = lead?.cameraMovement ?: scene.cameraMovement,
                energyLevel = lead?.energyLevel ?: scene.energyLevel,
                visualReason = if (beats.size > 1) {
                    "${beats.size} seamless photo cuts synced to phrases"
                } else {
                    lead?.reason ?: scene.visualReason
                },
            )
        }
    }
}
