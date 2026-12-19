package com.example.data.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.model.AspectRatioOption
import com.example.data.model.MotionTemplate
import com.example.data.model.SceneItem
import com.example.data.model.TransitionType
import com.example.data.model.VisualStyle
import com.example.data.model.VoiceLanguageOption
import com.example.data.model.VoicePersona
import com.example.data.model.VoiceToneStyle
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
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

private const val TAG = "StoryboardGenerator"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val VOICE_ANALYSIS_TIMEOUT_MS = 30_000L
private const val IMAGE_GEN_TIMEOUT_MS = 60_000L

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

data class StoryboardPlan(
    val title: String,
    val detectedLocaleTag: String,
    val assembledScript: String,
    val scenes: List<SceneItem>,
)

data class CustomVoiceAnalysis(
    val matchedPersona: VoicePersona,
    val speechRate: Float,
    val speechPitch: Float,
    val styleSummary: String,
    val stylePromptHint: String,
)

class StoryboardGenerator {

    private val storyboardSchema = Schema.obj(
        properties = mapOf(
            "projectTitle" to Schema.string(description = "Short 2 to 5 word title for this video project"),
            "detectedLocaleTag" to Schema.string(
                description = "BCP-47 locale tag of the script narration, such as en-US, bn-BD, or hi-IN"
            ),
            "scenes" to Schema.array(
                description = "Sequential scenes covering the full requested duration and narration",
                items = Schema.obj(
                    properties = mapOf(
                        "narrationText" to Schema.string(
                            description = "Spoken voiceover line or paragraph for this scene in the target language"
                        ),
                        "motionHeadline" to Schema.string(
                            description = "Bold 2 to 5 word headline shown on screen"
                        ),
                        "captionSubtitle" to Schema.string(
                            description = "Short readable lower-third caption matching the voiceover"
                        ),
                        "motionTemplate" to Schema.enumeration(
                            values = MotionTemplate.entries.map { it.name },
                            description = "Motion graphic layout style for this scene"
                        ),
                        "transitionType" to Schema.enumeration(
                            values = TransitionType.entries.map { it.name },
                            description = "Visual transition into this scene"
                        ),
                        "clipSearchQuery" to Schema.string(
                            description = "Short 1 to 2 concrete, widely filmed English nouns for Wikimedia Commons real stock video search (NO poetic phrases or adjectives; e.g., 'ocean waves', 'city night', 'mountain sunrise', 'rain street', 'galaxy stars', 'forest river')"
                        ),
                        "fallbackClipQuery" to Schema.string(
                            description = "1 single broad concrete English noun for fallback real video search (e.g., 'ocean', 'city', 'mountain', 'rain', 'space', 'forest')"
                        ),
                        "aiImagePrompt" to Schema.string(
                            description = "Detailed cinematic scene visual prompt in English for backdrop generation"
                        ),
                        "accentHex" to Schema.string(
                            description = "Vivid hex color such as #FF6B4A or #22D3EE matching the scene mood"
                        ),
                        "estimatedDurationMs" to Schema.integer(
                            description = "Estimated spoken duration in milliseconds between 3200 and 22000"
                        ),
                    ),
                ),
            ),
        ),
    )

    private val voiceAnalysisSchema = Schema.obj(
        properties = mapOf(
            "matchedPersona" to Schema.enumeration(
                values = VoicePersona.entries.map { it.name },
                description = "Closest matching prebuilt studio voice persona for the uploaded speaker sample"
            ),
            "speechRate" to Schema.double(
                description = "Estimated natural speaking pace multiplier between 0.80 and 1.35"
            ),
            "speechPitch" to Schema.double(
                description = "Estimated relative voice pitch multiplier between 0.82 and 1.20 (lower for deeper voices, higher for brighter voices)"
            ),
            "styleSummary" to Schema.string(
                description = "Concise 4 to 8 word description of the speaker's vocal profile (e.g., 'Deep, calm, measured male narrator')"
            ),
            "stylePromptHint" to Schema.string(
                description = "Short TTS delivery direction capturing pace, warmth, energy, and clarity (e.g., 'calm, warm, measured pace with deep resonance and clear diction')"
            ),
        ),
    )

    private fun storyboardConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = storyboardSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun voiceAnalysisConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = voiceAnalysisSchema
        maxOutputTokens = 1024
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val systemDirectorInstruction = content {
        text(
            "You are an expert voiceover writer, film editor, and motion graphics director. " +
                "For clipSearchQuery and fallbackClipQuery, ALWAYS use short, literal, widely filmed English nouns " +
                "(1-2 words max, like 'ocean waves', 'train night', 'solar panel', 'rocket launch', 'forest mist') " +
                "that reliably return real stock footage on Wikimedia Commons — NEVER use abstract or poetic phrases. " +
                "Do this even when narrationText, motionHeadline, and captionSubtitle are in Bengali, Hindi, or another language. " +
                "When asked for longer videos (60 seconds to 5 minutes), write rich, complete multi-sentence narration segments so total spoken duration genuinely matches the requested length."
        )
    }

    private val primaryStoryboardModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = storyboardConfig(ThinkingLevel.LOW),
            systemInstruction = systemDirectorInstruction,
        )
    }

    private val fallbackStoryboardModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = storyboardConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemDirectorInstruction,
        )
    }

    private val primaryVoiceAnalysisModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = voiceAnalysisConfig(ThinkingLevel.LOW),
        )
    }

    private val fallbackVoiceAnalysisModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = voiceAnalysisConfig(ThinkingLevel.MINIMAL),
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        primaryTimeoutMs: Long = PRIMARY_TIMEOUT_MS,
        fallbackTimeoutMs: Long = FALLBACK_TIMEOUT_MS,
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(primaryTimeoutMs) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${primaryTimeoutMs}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient failure; falling back", e)
        }
        return withTimeout(fallbackTimeoutMs) { block(fallback) }
    }

    suspend fun analyzeCustomVoiceSample(
        audioBytes: ByteArray,
        mimeType: String,
    ): CustomVoiceAnalysis {
        val personaDescriptions = VoicePersona.entries.joinToString("\n") {
            "- ${it.name}: ${it.genderTag}, ${it.styleLabel} (${it.stylePromptHint})"
        }
        val promptContent = com.google.firebase.ai.type.Content(
            parts = listOf(
                InlineDataPart(audioBytes, mimeType),
                com.google.firebase.ai.type.TextPart(
                    "Listen carefully to this speaker's voice sample and analyze its gender/register, pitch, speaking pace, warmth, and delivery energy.\n" +
                        "Pick the closest matching studio voice persona from this list:\n" +
                        personaDescriptions + "\n\n" +
                        "Return JSON with matchedPersona, speechRate (0.80 to 1.35), speechPitch (0.82 to 1.20), " +
                        "a brief styleSummary (4 to 8 words), and a concise stylePromptHint for directing TTS narration."
                ),
            )
        )

        val rawJson = runWithFallback(
            primary = primaryVoiceAnalysisModel,
            fallback = fallbackVoiceAnalysisModel,
            primaryTimeoutMs = VOICE_ANALYSIS_TIMEOUT_MS,
            fallbackTimeoutMs = VOICE_ANALYSIS_TIMEOUT_MS,
        ) { model ->
            model.generateContent(promptContent).text.orEmpty()
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("Empty voice analysis response.")
        }

        val obj = JSONObject(rawJson)
        val persona = runCatching {
            VoicePersona.valueOf(obj.optString("matchedPersona", VoicePersona.KORE.name))
        }.getOrDefault(VoicePersona.KORE)
        val rate = obj.optDouble("speechRate", persona.defaultRate.toDouble())
            .toFloat()
            .coerceIn(0.80f, 1.35f)
        val pitch = obj.optDouble("speechPitch", persona.defaultPitch.toDouble())
            .toFloat()
            .coerceIn(0.82f, 1.20f)
        val summary = obj.optString("styleSummary", "${persona.genderTag} • ${persona.styleLabel}")
            .trim()
            .ifBlank { "${persona.genderTag} • ${persona.styleLabel}" }
        val hint = obj.optString("stylePromptHint", persona.stylePromptHint)
            .trim()
            .ifBlank { persona.stylePromptHint }

        return CustomVoiceAnalysis(
            matchedPersona = persona,
            speechRate = rate,
            speechPitch = pitch,
            styleSummary = summary,
            stylePromptHint = hint,
        )
    }

    suspend fun generateStoryboard(
        script: String,
        aspectRatio: AspectRatioOption,
        visualStyle: VisualStyle,
        voiceLanguage: VoiceLanguageOption,
    ): StoryboardPlan {
        val wordCount = script.trim().split(Regex("\\s+")).count { it.isNotBlank() }
        val targetSceneCount = (wordCount / 18).coerceIn(4, 24)
        val prompt = buildString {
            appendLine("Create a $targetSceneCount-scene motion-graphics video storyboard covering EVERY part of this user script:")
            appendLine("---")
            appendLine(script.trim())
            appendLine("---")
            appendLine("Target aspect ratio: ${aspectRatio.tag}")
            appendLine("Visual style mood: ${visualStyle.label}")
            if (voiceLanguage != VoiceLanguageOption.AUTO) {
                appendLine("Preferred narration locale: ${voiceLanguage.localeTag}")
            }
            appendLine("Preserve all of the user's script text and language across the scenes' narrationText without truncating.")
            appendLine("CRITICAL for clipSearchQuery & fallbackClipQuery: use short, literal 1-2 word English nouns that exist as real stock video footage (e.g., 'city street', 'ocean waves', 'sunrise clouds'), with NO poetic phrasing.")
        }

        val rawJson = streamStructuredJson(prompt)
        return parseStoryboardJson(
            rawJson = rawJson,
            visualStyle = visualStyle,
            voiceLanguage = voiceLanguage,
            defaultTemplateOverride = null,
            explicitScript = script.trim(),
        )
    }

    suspend fun generateVoiceDrivenStoryboard(
        topicPrompt: String,
        targetSeconds: Int,
        toneStyle: VoiceToneStyle,
        aspectRatio: AspectRatioOption,
        visualStyle: VisualStyle,
        voiceLanguage: VoiceLanguageOption,
    ): StoryboardPlan {
        val safeSeconds = targetSeconds.coerceIn(15, 300)
        val sceneCount = when {
            safeSeconds <= 20 -> "3 to 4"
            safeSeconds <= 45 -> "5 to 7"
            safeSeconds <= 75 -> "8 to 10"
            safeSeconds <= 135 -> "12 to 15"
            safeSeconds <= 200 -> "15 to 19"
            else -> "18 to 24"
        }
        val approxTotalWords = (safeSeconds * 2.3f).toInt()
        val prompt = buildString {
            appendLine("The user gave a video topic/prompt:")
            appendLine("\"${topicPrompt.trim()}\"")
            appendLine()
            appendLine("Task:")
            appendLine("1. Write an engaging, natural spoken voiceover narration lasting approximately $safeSeconds seconds (around $approxTotalWords words total) in a ${toneStyle.instruction} style.")
            if (voiceLanguage != VoiceLanguageOption.AUTO) {
                appendLine("   Write narrationText, motionHeadline, and captionSubtitle in language locale ${voiceLanguage.localeTag}.")
            } else {
                appendLine("   Match the language of the user's topic prompt (e.g., if Bengali/Banglish request for Bengali, write natural Bengali; if English, write English).")
            }
            appendLine("2. Split the voiceover into $sceneCount sequential spoken beats (scenes). For longer videos, give each scene 1 to 3 rich spoken sentences (~8-15 seconds per scene) so total audio reaches ~$safeSeconds seconds.")
            appendLine("3. For EACH voice beat, pick distinct, short, concrete 1-2 word English nouns for clipSearchQuery (e.g., 'rain street', 'galaxy stars', 'coral reef', 'solar panel') and a single broad English noun for fallbackClipQuery (e.g., 'rain', 'space', 'ocean', 'energy') so real video footage is reliably found and matched to the voice.")
            appendLine("4. Target aspect ratio: ${aspectRatio.tag}, visual palette: ${visualStyle.label}.")
            appendLine("5. Prefer CINEMATIC_CAPTION or LOWER_THIRD_SPLIT motion templates so the real video clips remain clearly visible behind the voice-synced captions.")
        }

        val rawJson = streamStructuredJson(prompt)
        return parseStoryboardJson(
            rawJson = rawJson,
            visualStyle = visualStyle,
            voiceLanguage = voiceLanguage,
            defaultTemplateOverride = MotionTemplate.CINEMATIC_CAPTION,
            explicitScript = null,
        )
    }

    private suspend fun streamStructuredJson(prompt: String): String {
        val rawJson = runWithFallback(
            primary = primaryStoryboardModel,
            fallback = fallbackStoryboardModel,
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }
        if (rawJson.isBlank()) {
            throw IllegalStateException("AI director returned an empty storyboard.")
        }
        return rawJson
    }

    private fun parseStoryboardJson(
        rawJson: String,
        visualStyle: VisualStyle,
        voiceLanguage: VoiceLanguageOption,
        defaultTemplateOverride: MotionTemplate?,
        explicitScript: String?,
    ): StoryboardPlan {
        val root = JSONObject(rawJson)
        val title = root.optString("projectTitle", "Untitled Motion Reel").ifBlank { "Motion Reel" }
        val detectedLocale = if (voiceLanguage != VoiceLanguageOption.AUTO) {
            voiceLanguage.localeTag
        } else {
            root.optString("detectedLocaleTag", "en-US").ifBlank { "en-US" }
        }

        val scenesArray = root.getJSONArray("scenes")
        val scenes = buildList {
            for (i in 0 until scenesArray.length()) {
                val obj = scenesArray.getJSONObject(i)
                val fallbackTpl = defaultTemplateOverride
                    ?: MotionTemplate.entries[i % MotionTemplate.entries.size]
                val template = runCatching {
                    MotionTemplate.valueOf(obj.optString("motionTemplate"))
                }.getOrDefault(fallbackTpl)

                val transition = runCatching {
                    TransitionType.valueOf(obj.optString("transitionType"))
                }.getOrDefault(TransitionType.entries[i % TransitionType.entries.size])

                val accentHex = parseHexColor(obj.optString("accentHex"), visualStyle.primaryHex)
                val estimatedMs = obj.optLong("estimatedDurationMs", 5500L).coerceIn(3000L, 25000L)

                add(
                    SceneItem(
                        sceneIndex = i,
                        narrationText = obj.optString("narrationText").trim(),
                        motionHeadline = obj.optString("motionHeadline").trim(),
                        captionSubtitle = obj.optString("captionSubtitle").trim(),
                        motionTemplate = template,
                        transitionType = transition,
                        clipSearchQuery = obj.optString("clipSearchQuery", "nature").trim(),
                        fallbackClipQuery = obj.optString("fallbackClipQuery", "sky").trim(),
                        aiImagePrompt = obj.optString("aiImagePrompt", "cinematic atmospheric scene").trim(),
                        accentHex = accentHex,
                        durationMs = estimatedMs,
                    )
                )
            }
        }

        if (scenes.isEmpty()) {
            throw IllegalStateException("Storyboard contained zero scenes.")
        }

        val assembledScript = explicitScript ?: scenes.joinToString(" ") { it.narrationText }

        return StoryboardPlan(
            title = title,
            detectedLocaleTag = detectedLocale,
            assembledScript = assembledScript,
            scenes = scenes,
        )
    }

    private fun parseHexColor(hexString: String, fallback: Long): Long {
        val cleaned = hexString.trim().removePrefix("#")
        return when (cleaned.length) {
            6 -> ("FF$cleaned").toLongOrNull(16) ?: fallback
            8 -> cleaned.toLongOrNull(16) ?: fallback
            else -> fallback
        }
    }

    suspend fun generateSceneArtwork(
        prompt: String,
        aspectRatio: AspectRatioOption,
    ): Bitmap {
        val targetAspect = when (aspectRatio) {
            AspectRatioOption.PORTRAIT_9_16 -> AspectRatio.PORTRAIT_9x16
            AspectRatioOption.LANDSCAPE_16_9 -> AspectRatio.LANDSCAPE_16x9
            AspectRatioOption.SQUARE_1_1 -> AspectRatio.SQUARE_1x1
        }
        val config = generationConfig {
            responseModalities = listOf(ResponseModality.IMAGE)
            imageConfig = ImageConfig.builder()
                .setAspectRatio(targetAspect)
                .setImageSize(ImageSize.SIZE_1K)
                .build()
        }
        val imageModel = Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = config,
        )

        val response = withTimeout(IMAGE_GEN_TIMEOUT_MS) {
            imageModel.generateContent(
                "Cinematic motion-graphics video frame, atmospheric lighting, high contrast, no embedded text: $prompt"
            )
        }
        val imagePart = response.candidates.firstOrNull()
            ?.content?.parts?.filterIsInstance<ImagePart>()
            ?.firstOrNull()

        return imagePart?.image
            ?: throw IllegalStateException("No scene image was returned by Gemini.")
    }
}
