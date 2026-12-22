package com.example.data.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.media.PsychologyAnimations
import com.example.data.model.AspectRatioOption
import com.example.data.model.MotionTemplate
import com.example.data.model.PsychologyAnimationType
import com.example.data.model.SceneBeatRole
import com.example.data.model.SceneItem
import com.example.data.model.SceneVisualType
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
    val headerSubtitle: String = "",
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
            "projectTitle" to Schema.string(description = "Short punchy 2 to 4 word title for the video header (e.g., 'BE CLEVER', 'The Laws - 7/48', 'DARK FOCUS')"),
            "headerSubtitle" to Schema.string(description = "Short 2 to 3 word subtitle directly under the title (if narration is Bengali and projectTitle is English, write Bengali like 'চালাক হও'; otherwise leave short or empty)"),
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
                            description = "Estimated spoken duration in milliseconds between 2400 and 22000"
                        ),
                        "recommendedVisualType" to Schema.enumeration(
                            values = SceneVisualType.entries.map { it.name },
                            description = "Choose AI_ART for hooks, psychology, inner emotions, surreal metaphors, or dramatic reveals; choose REAL_CLIP for real-world places, crowds, weather, nature, technology, science, travel, or concrete documentary proof"
                        ),
                        "beatRole" to Schema.enumeration(
                            values = SceneBeatRole.entries.map { it.name },
                            description = "Story role of this beat: HOOK (opening scroll-stopper), BUILDUP (context), TENSION (warning/twist/conflict), PROOF (real-world fact/example), CLIMAX (peak reveal), or OUTRO (memorable closing takeaway)"
                        ),
                        "energyLevel" to Schema.integer(
                            description = "Visual pacing energy from 1 (calm reflective) to 10 (intense urgent climax)"
                        ),
                        "visualReason" to Schema.string(
                            description = "Very short 4 to 8 word rationale for why this visual fits this exact spoken line (e.g., 'Metaphor for mental manipulation', 'Real crowd grounds the claim', 'Scroll-stopping opening silhouette')"
                        ),
                        "psychologyAnimation" to Schema.enumeration(
                            values = PsychologyAnimationType.entries.map { it.name },
                            description = "Psychological motion graphic overlay for psychological/mindset lines: HYPNOTIC_SPIRAL (mind games/labeling/confusion/brainwashing), WATCHING_EYE (warning/observation/attention/danger), PUPPET_STRINGS (control/manipulation/power/obedience), DUAL_MASK (fake persona/ego/hidden identity/two-faced), MIND_MAZE (doubt/overthinking/fear/trap/anxiety), HEARTBEAT_PULSE (shock/truth reveal/anger/stress/urgency), SHATTERED_MIRROR (broken confidence/trauma/loneliness/hurt), or NONE for neutral scenes"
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
            "You are an elite viral Shorts/Reels & CapCut documentary retention editor, visual director, and voiceover strategist. " +
                "Your #1 job is deciding THE MOST ATTRACTIVE, emotionally resonant visual for EVERY SINGLE spoken beat so viewers never swipe away.\n" +
                "Smart visual selection rules:\n" +
                "- Pick recommendedVisualType = AI_ART for scroll-stopping HOOKs, psychological concepts, inner emotions, warnings, metaphors, dark philosophy, imagination, or CLIMAX reveals where stylized symbolic art hits far harder than stock video.\n" +
                "- Pick recommendedVisualType = REAL_CLIP for real-world PROOF, concrete everyday scenes, crowds, cities, nature, weather, travel, technology, history, or physical action where authentic footage builds trust.\n" +
                "- Vary the pacing with energyLevel (1-10) and beatRole (HOOK, BUILDUP, TENSION, PROOF, CLIMAX, OUTRO): open with energy 8-10 HOOK (~2.5-3.5s), alternate tension & grounded proof in the middle, peak at CLIMAX, and land cleanly at OUTRO.\n" +
                "- NEVER repeat the same clipSearchQuery across consecutive beats. Always use short, literal, widely filmed 1-2 word English nouns for clipSearchQuery/fallbackClipQuery even when narration is Bengali, Hindi, or mixed Bangla-English.\n" +
                "- Write a concise 4-8 word visualReason explaining why your chosen visual matches that exact line.\n" +
                "- Whenever a spoken line talks about psychology, mind games, manipulation, ego, masks, doubt, fear, confidence, warnings, power, or shocking truths (in Bengali, Banglish, or English), assign the matching psychologyAnimation motif; otherwise use NONE.\n" +
                "- Write natural, documentary-grade voiceover narration in authentic Bengali (bn-BD) when requested in Bengali/Banglish, crisp English (en-US) when requested in English, and preserve mixed bilingual words smoothly."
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
        val targetSceneCount = if (visualStyle.isDarkFramed) {
            (wordCount / 8).coerceIn(6, 26)
        } else {
            (wordCount / 11).coerceIn(5, 28)
        }
        val prompt = buildString {
            if (visualStyle.isDarkFramed) {
                appendLine("Turn this script into a high-retention dark viral psychology/documentary reel with $targetSceneCount rapid visual cuts covering EVERY sentence without dropping text:")
            } else {
                appendLine("Turn this script into a CapCut-style multi-clip documentary video with $targetSceneCount fast-paced visual beats covering EVERY single sentence without dropping any text:")
            }
            appendLine("---")
            appendLine(script.trim())
            appendLine("---")
            appendLine("Target aspect ratio: ${aspectRatio.tag}")
            appendLine("Visual style mood: ${visualStyle.label}")
            if (voiceLanguage != VoiceLanguageOption.AUTO) {
                appendLine("Preferred narration locale: ${voiceLanguage.localeTag}")
            }
            appendLine("Editing rules:")
            if (visualStyle == VisualStyle.DARK_BOX_EDITION) {
                appendLine("- projectTitle MUST be a punchy 2-3 word English uppercase hook like 'BE CLEVER', 'STAY SILENT', 'READ MINDS', 'POWER MOVE'.")
                appendLine("- headerSubtitle MUST be a matching 2-3 word Bengali subtitle like 'চালাক হও', 'নীরব থাকো', 'মন পড়ো' (if narration is Bengali/Banglish).")
                appendLine("- Every beat's aiImagePrompt MUST describe a striking, surreal dark psychology editorial illustration (no embedded text, rich ink/painted grain texture, dramatic crimson red/black/ivory/gold contrast, symbolic metaphor matching that exact sentence).")
                appendLine("- Pace cuts tightly (2.5 to 4.5 seconds per beat) so visuals constantly change like a viral Shorts reel.")
            } else if (visualStyle == VisualStyle.DARK_VIRAL_FRAME) {
                appendLine("- projectTitle should be a short dramatic hook like 'The Laws - 7/48', 'Dark Rule - 1/3', or 'Power Principle'.")
                appendLine("- Every beat's aiImagePrompt MUST describe a moody chiaroscuro dark cinema still (no embedded text, silhouette or intense close-up, deep shadows, crimson/amber rim lighting, matching that exact line).")
                appendLine("- Pace cuts tightly (2.5 to 4.5 seconds per beat) so clips cut sharply to black between beats.")
            } else {
                appendLine("- Split long sentences or paragraphs into brisk 3.5 to 6.5 second documentary cuts so different real video clips continuously play behind the narrator.")
            }
            appendLine("- Preserve ALL of the user's script text and original language (Bengali, English, or mixed Bangla-English) across narrationText.")
            appendLine("- Give EVERY scene a DIFFERENT, concrete 1-2 word English clipSearchQuery (e.g., 'city street', 'ocean waves', 'sunrise clouds', 'clock ticking', 'crowd walking') and a 1-word fallbackClipQuery so every cut displays fresh real footage.")
            appendLine("- Prefer ${if (visualStyle.isDarkFramed) "DARK_VIRAL_FRAME" else "CINEMATIC_CAPTION and LOWER_THIRD_SPLIT"} template.")
        }

        val rawJson = streamStructuredJson(prompt)
        return parseStoryboardJson(
            rawJson = rawJson,
            visualStyle = visualStyle,
            voiceLanguage = voiceLanguage,
            defaultTemplateOverride = if (visualStyle.isDarkFramed) MotionTemplate.DARK_VIRAL_FRAME else MotionTemplate.CINEMATIC_CAPTION,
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
        val isAutoLength = targetSeconds <= 0
        val safeSeconds = if (isAutoLength) 0 else targetSeconds.coerceIn(15, 300)
        val sceneCount = if (isAutoLength) {
            if (visualStyle.isDarkFramed) "6 to 14" else "5 to 12"
        } else if (visualStyle.isDarkFramed) {
            when {
                safeSeconds <= 20 -> "5 to 7"
                safeSeconds <= 45 -> "8 to 12"
                safeSeconds <= 75 -> "12 to 16"
                safeSeconds <= 135 -> "16 to 22"
                else -> "22 to 28"
            }
        } else {
            when {
                safeSeconds <= 20 -> "4 to 5"
                safeSeconds <= 45 -> "6 to 9"
                safeSeconds <= 75 -> "10 to 13"
                safeSeconds <= 135 -> "15 to 19"
                safeSeconds <= 200 -> "19 to 23"
                else -> "22 to 28"
            }
        }
        val approxTotalWords = if (isAutoLength) 0 else (safeSeconds * 2.3f).toInt()
        val prompt = buildString {
            appendLine("The user gave a video topic/prompt:")
            appendLine("\"${topicPrompt.trim()}\"")
            appendLine()
            appendLine("Task:")
            if (isAutoLength) {
                appendLine("1. Write a complete, gripping, natural voiceover script in a ${toneStyle.instruction} style. Let the topic naturally decide the exact script length (no artificial padding or abrupt cutting — typically 40s to 110s when spoken).")
            } else {
                appendLine("1. Write an engaging, high-retention voiceover script lasting approximately $safeSeconds seconds (around $approxTotalWords words total) in a ${toneStyle.instruction} style.")
            }
            if (voiceLanguage == VoiceLanguageOption.BENGALI_BD) {
                appendLine("   Write narrationText, motionHeadline, and captionSubtitle in natural, expressive Bangladeshi Bengali (bn-BD). Natural English technical terms are okay where appropriate.")
            } else if (voiceLanguage == VoiceLanguageOption.ENGLISH_US) {
                appendLine("   Write narrationText, motionHeadline, and captionSubtitle in crisp, natural documentary English (en-US).")
            } else if (voiceLanguage != VoiceLanguageOption.AUTO) {
                appendLine("   Write narrationText, motionHeadline, and captionSubtitle in language locale ${voiceLanguage.localeTag}.")
            } else {
                appendLine("   Match the language of the user's topic prompt (if written in Bengali or Banglish asking for Bangla, write natural Bengali; if English, write crisp English).")
            }
            if (visualStyle == VisualStyle.DARK_BOX_EDITION) {
                appendLine("2. projectTitle MUST be a punchy 2-3 word English uppercase hook like 'BE CLEVER', 'DARK MIND', 'SILENT POWER'. headerSubtitle MUST be a matching 2-3 word Bengali subtitle (e.g. 'চালাক হও') if narration is Bengali.")
                appendLine("3. Cut into $sceneCount rapid visual beats (2.5 to 4.5 seconds each). Every aiImagePrompt MUST describe a bold, surreal dark psychology editorial art illustration (no embedded text, rich textured ink/canvas, dramatic crimson/black/ivory contrast, powerful metaphor matching the spoken line).")
            } else if (visualStyle == VisualStyle.DARK_VIRAL_FRAME) {
                appendLine("2. projectTitle should be a short dramatic hook like 'The Laws - 7/48' or 'Power Rule - 1/5' (so the last number stands out in crimson red).")
                appendLine("3. Cut into $sceneCount rapid visual beats (2.5 to 4.5 seconds each). Every aiImagePrompt MUST describe a dramatic chiaroscuro dark cinema film still (no text, moody shadows, crimson rim light, intense visual storytelling).")
            } else {
                appendLine("2. Cut the documentary into $sceneCount fast, engaging visual beats (~4 to 7 seconds per clip for reels/shorts, ~6 to 10 seconds per clip for longer 2-5 min documentaries) so the footage changes constantly like a CapCut documentary edit.")
            }
            appendLine("4. For EACH beat, assign a UNIQUE, short, concrete 1-2 word English noun query for clipSearchQuery (e.g., 'rain street', 'galaxy stars', 'coral reef', 'chess king', 'dark corridor') and a single broad English noun for fallbackClipQuery. NEVER repeat the same query in back-to-back beats.")
            appendLine("5. Target aspect ratio: ${aspectRatio.tag}, visual palette: ${visualStyle.label}.")
            appendLine("6. Prefer ${if (visualStyle.isDarkFramed) "DARK_VIRAL_FRAME" else "CINEMATIC_CAPTION or LOWER_THIRD_SPLIT"} motion template.")
        }

        val rawJson = streamStructuredJson(prompt)
        return parseStoryboardJson(
            rawJson = rawJson,
            visualStyle = visualStyle,
            voiceLanguage = voiceLanguage,
            defaultTemplateOverride = if (visualStyle.isDarkFramed) MotionTemplate.DARK_VIRAL_FRAME else MotionTemplate.CINEMATIC_CAPTION,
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
        val headerSubtitle = root.optString("headerSubtitle", "").trim()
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
                val template = if (visualStyle.isDarkFramed) {
                    MotionTemplate.DARK_VIRAL_FRAME
                } else {
                    runCatching {
                        MotionTemplate.valueOf(obj.optString("motionTemplate"))
                    }.getOrDefault(fallbackTpl)
                }

                val beatRole = runCatching {
                    SceneBeatRole.valueOf(obj.optString("beatRole"))
                }.getOrDefault(
                    when {
                        i == 0 -> SceneBeatRole.HOOK
                        i == scenesArray.length() - 1 -> SceneBeatRole.OUTRO
                        i == scenesArray.length() - 2 -> SceneBeatRole.CLIMAX
                        else -> SceneBeatRole.BUILDUP
                    }
                )
                val recommendedType = runCatching {
                    SceneVisualType.valueOf(obj.optString("recommendedVisualType"))
                }.getOrDefault(
                    when (beatRole) {
                        SceneBeatRole.HOOK, SceneBeatRole.TENSION, SceneBeatRole.CLIMAX -> SceneVisualType.AI_ART
                        else -> if (visualStyle.isDarkFramed) SceneVisualType.AI_ART else SceneVisualType.REAL_CLIP
                    }
                )
                val energyLevel = obj.optInt(
                    "energyLevel",
                    when (beatRole) {
                        SceneBeatRole.HOOK -> 9
                        SceneBeatRole.CLIMAX -> 9
                        SceneBeatRole.TENSION -> 8
                        SceneBeatRole.PROOF -> 6
                        SceneBeatRole.OUTRO -> 4
                        SceneBeatRole.BUILDUP -> 5
                    }
                ).coerceIn(1, 10)
                val visualReason = obj.optString("visualReason").trim().ifBlank {
                    "${beatRole.label} • Best fit: ${recommendedType.label}"
                }

                val transition = runCatching {
                    TransitionType.valueOf(obj.optString("transitionType"))
                }.getOrDefault(
                    when (beatRole) {
                        SceneBeatRole.HOOK, SceneBeatRole.CLIMAX -> TransitionType.ZOOM_PUSH
                        SceneBeatRole.TENSION -> TransitionType.SLIDE_LEFT
                        else -> TransitionType.CROSSFADE
                    }
                )

                val accentHex = parseHexColor(obj.optString("accentHex"), visualStyle.primaryHex)
                val beatNarration = obj.optString("narrationText").trim()
                val beatWords = beatNarration.split(Regex("\\s+")).count { it.isNotBlank() }
                val naturalMs = if (beatWords > 0) {
                    ((beatWords / 2.25f) * 1000L).toLong().coerceIn(2200L, 25000L)
                } else {
                    if (visualStyle.isDarkFramed) 3400L else 5200L
                }
                val estimatedMs = obj.optLong("estimatedDurationMs", naturalMs)
                    .takeIf { it > 1500L }
                    ?.coerceIn(2000L, 25000L)
                    ?: naturalMs

                val beatHeadline = obj.optString("motionHeadline").trim()
                val rawPsychAnim = runCatching {
                    PsychologyAnimationType.valueOf(obj.optString("psychologyAnimation", "NONE"))
                }.getOrDefault(PsychologyAnimationType.NONE)
                val resolvedPsychAnim = PsychologyAnimations.resolveForScene(
                    assigned = rawPsychAnim,
                    narrationText = beatNarration,
                    headline = beatHeadline,
                )

                add(
                    SceneItem(
                        sceneIndex = i,
                        narrationText = beatNarration,
                        motionHeadline = beatHeadline,
                        captionSubtitle = obj.optString("captionSubtitle").trim(),
                        motionTemplate = template,
                        transitionType = transition,
                        clipSearchQuery = obj.optString("clipSearchQuery", "nature").trim(),
                        fallbackClipQuery = obj.optString("fallbackClipQuery", "sky").trim(),
                        aiImagePrompt = obj.optString("aiImagePrompt", "cinematic atmospheric scene").trim(),
                        accentHex = accentHex,
                        durationMs = estimatedMs,
                        recommendedVisualType = recommendedType,
                        beatRole = beatRole,
                        energyLevel = energyLevel,
                        visualReason = visualReason,
                        psychologyAnimation = resolvedPsychAnim,
                    )
                )
            }
        }

        if (scenes.isEmpty()) {
            throw IllegalStateException("Storyboard contained zero scenes.")
        }

        val assembledScript = explicitScript ?: scenes.joinToString(" ") { it.narrationText }
        val resolvedLocale = when {
            voiceLanguage != VoiceLanguageOption.AUTO -> voiceLanguage.localeTag
            assembledScript.any { it in '\u0980'..'\u09FF' } -> "bn-BD"
            assembledScript.any { it in '\u0900'..'\u097F' } -> "hi-IN"
            else -> detectedLocale
        }

        return StoryboardPlan(
            title = title,
            headerSubtitle = headerSubtitle,
            detectedLocaleTag = resolvedLocale,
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
        visualStyle: VisualStyle = VisualStyle.KINETIC_NEON,
        beatRole: SceneBeatRole = SceneBeatRole.BUILDUP,
    ): Bitmap {
        val targetAspect = if (visualStyle.isDarkFramed) {
            if (visualStyle == VisualStyle.DARK_BOX_EDITION) {
                AspectRatio.SQUARE_1x1
            } else {
                AspectRatio.LANDSCAPE_16x9
            }
        } else {
            when (aspectRatio) {
                AspectRatioOption.PORTRAIT_9_16 -> AspectRatio.PORTRAIT_9x16
                AspectRatioOption.LANDSCAPE_16_9 -> AspectRatio.LANDSCAPE_16x9
                AspectRatioOption.SQUARE_1_1 -> AspectRatio.SQUARE_1x1
            }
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

        val roleCue = when (beatRole) {
            SceneBeatRole.HOOK -> "ultra-compelling scroll-stopping opening composition, dramatic eye contact or bold silhouette"
            SceneBeatRole.TENSION -> "high psychological tension, stark shadow split, suspenseful dramatic angle"
            SceneBeatRole.CLIMAX -> "powerful grand climactic payoff composition, intense rim glow, maximum visual drama"
            SceneBeatRole.OUTRO -> "memorable calm closing frame, iconic minimalist visual lingering impact"
            SceneBeatRole.PROOF -> "grounded crisp documentary editorial realism, clear storytelling detail"
            SceneBeatRole.BUILDUP -> "atmospheric storytelling depth, clear focal subject"
        }

        val styleDirective = when (visualStyle) {
            VisualStyle.DARK_BOX_EDITION ->
                "Bold dark psychology editorial art illustration, surreal minimalist metaphor, rich paper/canvas ink grain texture, high-contrast crimson red, stark black, off-white, and subtle amber palette, $roleCue, absolutely NO text or letters or watermarks"
            VisualStyle.DARK_VIRAL_FRAME ->
                "Moody dark cinematic film still, chiaroscuro lighting, dramatic red or cold cyan rim light, deep shadows, high contrast 35mm movie frame, $roleCue, absolutely NO text or letters or watermarks"
            else ->
                "Cinematic motion-graphics video frame, atmospheric lighting, high contrast, $roleCue, absolutely NO embedded text or watermarks"
        }

        val response = withTimeout(IMAGE_GEN_TIMEOUT_MS) {
            imageModel.generateContent("$styleDirective: $prompt")
        }
        val imagePart = response.candidates.firstOrNull()
            ?.content?.parts?.filterIsInstance<ImagePart>()
            ?.firstOrNull()

        return imagePart?.image
            ?: throw IllegalStateException("No scene image was returned by Gemini.")
    }
}
