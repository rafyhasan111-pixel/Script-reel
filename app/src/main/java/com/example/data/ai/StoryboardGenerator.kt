package com.example.data.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.media.PsychologyAnimations
import com.example.data.model.AspectRatioOption
import com.example.data.model.BackgroundSoundCue
import com.example.data.model.CameraMovement
import com.example.data.model.MotionTemplate
import com.example.data.model.NarrationEmotion
import com.example.data.model.PsychologyAnimationType
import com.example.data.model.SceneBeatRole
import com.example.data.model.SceneItem
import com.example.data.model.SceneVisualType
import com.example.data.model.TransitionType
import com.example.data.model.VideoCategory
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "StoryboardGenerator"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val VOICE_ANALYSIS_TIMEOUT_MS = 30_000L
private const val IMAGE_GEN_TIMEOUT_MS = 60_000L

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

data class StoryboardPlan(
    val title: String,
    val headerSubtitle: String = "",
    val detectedLocaleTag: String,
    val assembledScript: String,
    val scenes: List<SceneItem>,
    val directorNotes: String = "",
    val isPower48Theme: Boolean = false,
    val resolvedVisualStyle: VisualStyle = VisualStyle.DARK_BOX_EDITION,
    val qcSummary: String = "",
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
            "directorNotes" to Schema.string(
                description = "Concise 1-2 sentence full-script analysis summarizing overall meaning, dominant emotion, historical/psychological context, and visual direction plan"
            ),
            "isPower48Theme" to Schema.boolean(
                description = "True if the script relates to The 48 Laws of Power by Robert Greene, power dynamics, royal/historical strategy, kings, emperors, political manipulation, or Machiavellian psychology"
            ),
            "scenes" to Schema.array(
                description = "Sequential scenes covering the full requested duration and narration without dropping or altering meaning",
                items = Schema.obj(
                    properties = mapOf(
                        "narrationText" to Schema.string(
                            description = "Exact spoken voiceover sentence or segment for this scene in the original script language"
                        ),
                        "visualDescription" to Schema.string(
                            description = "Clear 1-sentence visual description proving exactly how the visual represents this narration line"
                        ),
                        "motionHeadline" to Schema.string(
                            description = "Punchy, high-impact 2 to 4 word THUMBNAIL headline highlighting the single most important topic/key point of this voiceover line, in the SAME language as narrationText (e.g. Bengali for Bengali script, English for English script)"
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
                            description = "Smooth cinematic transition into this scene"
                        ),
                        "cameraMovement" to Schema.enumeration(
                            values = CameraMovement.entries.map { it.name },
                            description = "Cinematic camera movement for this shot: SLOW_ZOOM_IN (intense reveal/close-up), SLOW_ZOOM_OUT (context/grand empire), DOLLY_LEFT or DOLLY_RIGHT (narrative movement), PAN_UP (royal authority/scale), or STATIC_HOLD (solemn truth)"
                        ),
                        "backgroundSoundCue" to Schema.enumeration(
                            values = BackgroundSoundCue.entries.map { it.name },
                            description = "Atmospheric sound mood under this scene: ROYAL_CHAMBER (power/48 Laws/history), TENSION_PULSE (manipulation/warning), RISING_SWELL (climax/reveal), QUIET_ATMOSPHERE (reflection/outro), or DARK_DRONE (general suspense)"
                        ),
                        "clipSearchQuery" to Schema.string(
                            description = "Short 1 to 2 concrete, widely filmed English nouns for Wikimedia Commons stock search strictly matching the narration meaning (e.g., 'chess king', 'royal palace', 'crown shadow', 'ocean waves')"
                        ),
                        "fallbackClipQuery" to Schema.string(
                            description = "1 single broad concrete English noun matching the scene meaning"
                        ),
                        "aiImagePrompt" to Schema.string(
                            description = "Detailed photorealistic cinematic film-still prompt in English strictly visualizing the exact meaning of narrationText (NO random traffic/nature, NO cartoons, NO text/letters)"
                        ),
                        "accentHex" to Schema.string(
                            description = "Refined hex color matching mood (#D4AF37 gold or #93B4E8 steel blue for 48 Laws, #D92B2B crimson for dark psychology)"
                        ),
                        "estimatedDurationMs" to Schema.integer(
                            description = "Estimated spoken duration in milliseconds between 2400 and 22000"
                        ),
                        "recommendedVisualType" to Schema.enumeration(
                            values = SceneVisualType.entries.map { it.name },
                            description = "Choose AI_ART for psychology, emotion, manipulation, 48 Laws of Power metaphors, historical royalty, or dramatic reveals; choose REAL_CLIP only when real footage literally matches the sentence"
                        ),
                        "beatRole" to Schema.enumeration(
                            values = SceneBeatRole.entries.map { it.name },
                            description = "Story role of this beat: HOOK (opening scroll-stopper), BUILDUP (context), TENSION (warning/twist/conflict), PROOF (real-world fact/example), CLIMAX (peak reveal), or OUTRO (memorable closing takeaway)"
                        ),
                        "energyLevel" to Schema.integer(
                            description = "Visual pacing energy from 1 (calm reflective) to 10 (intense urgent climax)"
                        ),
                        "visualReason" to Schema.string(
                            description = "Very short 4 to 8 word rationale for why this visual fits this exact spoken line (e.g., 'Metaphor for emotional manipulation', 'Royal court embodies Law 7')"
                        ),
                        "psychologyAnimation" to Schema.enumeration(
                            values = PsychologyAnimationType.entries.map { it.name },
                            description = "Psychological motion graphic overlay for psychological/mindset lines: HYPNOTIC_SPIRAL (mind games/labeling/confusion/brainwashing), WATCHING_EYE (warning/observation/attention/danger), PUPPET_STRINGS (control/manipulation/power/obedience), DUAL_MASK (fake persona/ego/hidden identity/two-faced), MIND_MAZE (doubt/overthinking/fear/trap/anxiety), HEARTBEAT_PULSE (shock/truth reveal/anger/stress/urgency), SHATTERED_MIRROR (broken confidence/trauma/loneliness/hurt), or NONE for neutral scenes"
                        ),
                        "narrationEmotion" to Schema.enumeration(
                            values = NarrationEmotion.entries.map { it.name },
                            description = "Exact vocal emotion for narrating this sentence: NEUTRAL, SERIOUS, MYSTERIOUS, DRAMATIC, SUSPENSEFUL, EMOTIONAL, CONFIDENT, AUTHORITATIVE, INSPIRATIONAL, SAD, CALM, or AGGRESSIVE"
                        ),
                    ),
                ),
            ),
        ),
        optionalProperties = listOf(
            "headerSubtitle",
            "directorNotes",
            "isPower48Theme",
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
            "You are an advanced AI Documentary Video Director, Script Analyst, Cinematographer, Visual Storyteller, and Voice Synchronization Engine.\n" +
                "FINAL RULE: SCRIPT MEANING MUST ALWAYS CONTROL VISUAL SELECTION. Never prioritize decorative/random footage over contextually accurate visuals.\n" +
                "1. FULL SCRIPT ANALYSIS: Read the entire script first to understand its meaning, emotion, context, and intention. Summarize this in directorNotes. Preserve the original script meaning without dropping sentences.\n" +
                "2. MEANING-BASED SCENE MATCHING: For every scene, first identify the exact narrationText, write a clear visualDescription explaining how the visual portrays that exact sentence, and craft an aiImagePrompt that literally depicts it. NEVER contradict the narration (e.g., for 'মানুষকে নিয়ন্ত্রণ করার সবচেয়ে বড় অস্ত্র হলো তার আবেগ' show a dark cinematic close-up of a mysterious strategist influencing another person's emotions in dramatic shadows — NEVER traffic or random nature).\n" +
                "3. THE 48 LAWS OF POWER STYLE: If the script touches The 48 Laws of Power by Robert Greene, power dynamics, kings, emperors, strategy, manipulation, or royal courts, set isPower48Theme = true and design EVERY scene with: dark psychological atmosphere, black and deep navy color grading, chiaroscuro shadows, historical royal environments, ancient kings/emperors/political strategists, chess, masks, crowns, mirrors, and sophisticated power metaphors. ZERO cartoons, childish animation, or unrelated stock clips.\n" +
                "4. CINEMATIC EDITING & SOUND: Assign varied, intentional cameraMovement (SLOW_ZOOM_IN, SLOW_ZOOM_OUT, DOLLY_LEFT, DOLLY_RIGHT, PAN_UP, STATIC_HOLD), smooth transitions, and backgroundSoundCue (ROYAL_CHAMBER, TENSION_PULSE, RISING_SWELL, QUIET_ATMOSPHERE, DARK_DRONE) so every cut feels directed by a master documentary editor. Never repeat consecutive aiImagePrompts or clipSearchQueries.\n" +
                "5. PSYCHOLOGICAL MOTIFS: Whenever a line talks about psychology, mind games, manipulation, ego, masks, doubt, fear, confidence, warnings, power, or shocking truths (in Bengali, Banglish, or English), assign the matching psychologyAnimation motif; otherwise NONE.\n" +
                "6. SENTENCE-LEVEL EMOTION: Vary narrationEmotion across scenes based on meaning (never make every sentence identical — e.g. 'মানুষকে নিয়ন্ত্রণ করতে হলে প্রথমে তার আবেগকে বুঝতে হবে' -> MYSTERIOUS, 'ইতিহাসে সবচেয়ে শক্তিশালী মানুষরা কখনোই নিজেদের পরিকল্পনা প্রকাশ করেনি' -> AUTHORITATIVE or SUSPENSEFUL).\n" +
                "7. VOICEOVER: Write natural, documentary-grade narration in authentic Bengali (bn-BD / bn-IN) when requested in Bengali/Banglish, crisp English (en-US / en-GB) when English, Hindi (hi-IN), or Arabic (ar-EG)."
        )
    }

    private fun storyboardJsonOnlyConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryStoryboardModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = storyboardConfig(ThinkingLevel.LOW),
            systemInstruction = systemDirectorInstruction,
        )
    }

    private val secondaryStoryboardModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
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

    private val rescueJsonOnlyModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = storyboardJsonOnlyConfig(ThinkingLevel.MINIMAL),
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

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (isNonRetryableAuthError(e)) {
            return false
        }
        if (e is RequestTimeoutException || e is QuotaExceededException || e is ServerException) {
            return true
        }
        val message = buildString {
            append(e.message.orEmpty())
            append(' ')
            append(e.cause?.message.orEmpty())
        }.lowercase()
        if (TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
            TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        ) {
            return true
        }
        // Firebase AI SDK sometimes wraps overloaded/503 responses in UnknownException or generic subclasses
        val simpleName = e::class.java.simpleName.lowercase()
        return "unknown" in simpleName ||
            "unavailable" in simpleName ||
            "timeout" in simpleName ||
            "firebaseai" in simpleName
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        primaryTimeoutMs: Long = PRIMARY_TIMEOUT_MS,
        fallbackTimeoutMs: Long = FALLBACK_TIMEOUT_MS,
        block: suspend (GenerativeModel) -> T,
    ): T {
        return runWithModelChain(
            attempts = listOf(
                Triple("primary", primary, primaryTimeoutMs),
                Triple("fallback", fallback, fallbackTimeoutMs),
            ),
            block = block,
        )
    }

    private suspend fun <T> runWithModelChain(
        attempts: List<Triple<String, GenerativeModel, Long>>,
        block: suspend (GenerativeModel) -> T,
    ): T {
        var lastError: Exception? = null
        for ((index, attempt) in attempts.withIndex()) {
            val (label, model, timeoutMs) = attempt
            try {
                return withTimeout(timeoutMs) { block(model) }
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                Log.w(TAG, "Model attempt '$label' timed out after ${timeoutMs}ms", e)
                lastError = e
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Model attempt '$label' failed (${e::class.java.simpleName}: ${e.message})", e)
                if (isNonRetryableAuthError(e)) {
                    throw e
                }
                lastError = e
            }
            if (index < attempts.lastIndex) {
                delay(700L * (index + 1))
            }
        }
        throw lastError ?: IllegalStateException("AI servers are currently busy. Please try again.")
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
        val persona = VoicePersona.fromStorage(
            obj.optString("matchedPersona", VoicePersona.DEEP_CINEMATIC_MALE.name)
        )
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
        videoCategory: VideoCategory = VideoCategory.DOCUMENTARY,
    ): StoryboardPlan {
        val auto48Laws = videoCategory == VideoCategory.DOCUMENTARY && detectPower48Laws(script)
        val effectiveStyle = if (auto48Laws) VisualStyle.POWER_48_LAWS else visualStyle
        val wordCount = script.trim().split(Regex("\\s+")).count { it.isNotBlank() }
        val targetSceneCount = if (effectiveStyle.isDarkFramed || videoCategory == VideoCategory.PSYCHOLOGY_REEL) {
            (wordCount / 8).coerceIn(6, 26)
        } else {
            (wordCount / 11).coerceIn(5, 28)
        }
        val prompt = buildString {
            appendLine("VIDEO PRODUCTION CATEGORY: ${videoCategory.label.uppercase()} (${videoCategory.subtitle}).")
            if (auto48Laws) {
                appendLine("THEME DETECTED: THE 48 LAWS OF POWER (Robert Greene). Use isPower48Theme=true, black & deep navy color grading, historical royal environments, ancient kings/emperors/strategists, chess, crowns, mirrors, masks, dramatic chiaroscuro documentary cinematography. NO cartoons or random stock footage.")
            }
            when (videoCategory) {
                VideoCategory.ANIMATION ->
                    appendLine("Direct this script into a vivid 2D ANIMATED STORY video with $targetSceneCount animated beats covering EVERY sentence. Rotate motionTemplate across CHARACTER_SILHOUETTE, MIND_MAP_NODES, TIMELINE_REVEAL, and KINETIC_TYPOGRAPHY (plus matching psychologyAnimation motifs).")
                VideoCategory.ANIMATION_3D ->
                    appendLine("Direct this script into a cinematic 3D ANIMATED video with $targetSceneCount depth-filled 3D beats covering EVERY sentence. Rotate motionTemplate across CUBE_CAROUSEL_3D, HOLO_SPHERE_3D, FLOATING_CARDS_3D, and TUNNEL_PORTAL_3D! Write vivid 3D CGI scene descriptions suitable for Pixar / Unreal Engine 5 style depth renders.")
                VideoCategory.MOTION_GRAPHICS ->
                    appendLine("Direct this script into a sleek MOTION GRAPHICS EXPLAINER video (Remotion / modern studio style) with $targetSceneCount crisp animated beats covering EVERY sentence. Rotate motionTemplate across ANIMATED_INFOGRAPHIC, TIMELINE_REVEAL, MIND_MAP_NODES, SPLIT_COMPARISON, DATA_PULSE_BARS, and KINETIC_TYPOGRAPHY. Include concrete numbers or percentages in motionHeadline whenever relevant!")
                VideoCategory.PSYCHOLOGY_REEL ->
                    appendLine("Direct this script into a high-retention dark psychology reel with $targetSceneCount rapid visual cuts covering EVERY sentence without dropping or altering meaning.")
                VideoCategory.DARK_TIKTOK_EDIT ->
                    appendLine("Direct this script into a viral TikTok/Reels DARK PSYCHOLOGY EDIT with $targetSceneCount fast, moody visual cuts (2 to 3.5 seconds each!) covering EVERY sentence. Match the vibe of dark atmospheric anime/cinema psychology edits: glowing red eyes in shadow, lone figure under dark blue moonlight, red glowing clock silhouette, surreal floating eyes in dark water, dark mirror reflection, shadow figure in crimson corridor, crowd of red-blindfolded silhouettes with one figure breaking free.")
                VideoCategory.VECTOR_NOIR_LAWS ->
                    appendLine("Direct this script into a sleek minimalist NOIR LAWS VECTOR REEL (like The 48 Laws of Power motion-graphic reels) with $targetSceneCount dramatic animated vector scenes. Give each beat a crisp English uppercase header in motionHeadline (e.g. 'LAW 1: NEVER OUTSHINE', 'LAW 3: CONCEAL INTENTIONS', 'LAW 33: FIND WEAKNESS') and keep narrationText punchy and suspenseful.")
                VideoCategory.PODCAST_AVATAR ->
                    appendLine("Direct this script into a high-retention PODCAST HOST TALKING-HEAD reel with $targetSceneCount crisp short beats (3 to 5 seconds each) covering EVERY sentence word-for-word so purple word-by-word captions stay tight and readable.")
                VideoCategory.WARM_EXPLAINER_REEL ->
                    appendLine("Direct this script into a warm amber VECTOR EXPLAINER REEL with $targetSceneCount structured beats. Start with a bold hook, label each point clearly ('নাম্বার ১', 'নাম্বার ২', 'নাম্বার ৩' or short 2-3 word headline), and end with a memorable question CTA.")
                VideoCategory.DOCUMENTARY ->
                    if (effectiveStyle.isDarkFramed) {
                        appendLine("Direct this script into a high-retention cinematic dark documentary with $targetSceneCount meaning-matched visual cuts covering EVERY sentence without dropping or altering meaning:")
                    } else {
                        appendLine("Direct this script into a CapCut-style multi-scene cinematic documentary with $targetSceneCount meaning-matched visual beats covering EVERY single sentence without dropping any text:")
                    }
            }
            appendLine("---")
            appendLine(script.trim())
            appendLine("---")
            appendLine("Target aspect ratio: ${aspectRatio.tag}")
            appendLine("Visual style mood: ${effectiveStyle.label}")
            if (voiceLanguage != VoiceLanguageOption.AUTO) {
                appendLine("Preferred narration locale: ${voiceLanguage.localeTag}")
            }
            appendLine("Editing rules:")
            if (effectiveStyle == VisualStyle.POWER_48_LAWS && videoCategory != VideoCategory.MOTION_GRAPHICS && videoCategory != VideoCategory.ANIMATION && videoCategory != VideoCategory.ANIMATION_3D) {
                appendLine("- projectTitle should be sharp and authoritative like 'The Laws - 7/48', 'LAW 01', or 'THE ART OF POWER'.")
                appendLine("- Every beat's aiImagePrompt MUST be a photorealistic 35mm documentary still in black and deep navy color grading with subtle warm gold/candlelight highlights, royal historical or dark psychological composition strictly illustrating the spoken sentence, NO text, NO cartoons.")
                appendLine("- Prefer ROYAL_CHAMBER, TENSION_PULSE, and RISING_SWELL backgroundSoundCue values with deliberate SLOW_ZOOM_IN, PAN_UP, DOLLY_LEFT, and DOLLY_RIGHT camera movements.")
            } else if (effectiveStyle == VisualStyle.DARK_BOX_EDITION && videoCategory == VideoCategory.PSYCHOLOGY_REEL) {
                appendLine("- projectTitle MUST be a punchy 2-3 word English uppercase hook like 'BE CLEVER', 'STAY SILENT', 'READ MINDS', 'POWER MOVE'.")
                appendLine("- headerSubtitle MUST be a matching 2-3 word Bengali subtitle like 'চালাক হও', 'নীরব থাকো', 'মন পড়ো' (if narration is Bengali/Banglish).")
                appendLine("- Every beat's aiImagePrompt MUST describe a striking, dark psychology editorial illustration (no embedded text, rich ink/painted grain texture, dramatic crimson red/black/ivory contrast, symbolic metaphor matching that exact sentence).")
                appendLine("- Pace cuts tightly (2.5 to 4.5 seconds per beat) so visuals constantly change like a viral Shorts reel.")
            } else if (effectiveStyle == VisualStyle.TIKTOK_DARK_EDIT || videoCategory == VideoCategory.DARK_TIKTOK_EDIT) {
                appendLine("- Pace cuts tightly (2.0 to 3.5 seconds per beat) with crisp dip-to-black cuts between every phrase.")
                appendLine("- Every beat's aiImagePrompt MUST describe a moody, dark atmospheric anime/cinematic digital art still (deep midnight blue, blood crimson accents, pitch-black shadows, glowing eyes, intense silhouettes, mirrors, clocks, shadow corridors, surreal psychological metaphors matching that exact sentence). NO text, NO watermarks.")
                appendLine("- Keep narrationEmotion mostly MYSTERIOUS, SERIOUS, SUSPENSEFUL, or AUTHORITATIVE, and backgroundSoundCue TENSION_PULSE or DARK_DRONE.")
            } else if (effectiveStyle == VisualStyle.DARK_VIRAL_FRAME && videoCategory != VideoCategory.MOTION_GRAPHICS && videoCategory != VideoCategory.ANIMATION && videoCategory != VideoCategory.ANIMATION_3D) {
                appendLine("- projectTitle should be a short dramatic hook like 'The Laws - 7/48', 'Dark Rule - 1/3', or 'Power Principle'.")
                appendLine("- Every beat's aiImagePrompt MUST describe a moody chiaroscuro dark cinema still (no embedded text, silhouette or intense close-up, deep shadows, crimson/amber rim lighting, matching that exact line).")
                appendLine("- Pace cuts tightly (2.5 to 4.5 seconds per beat) so clips cut sharply to black between beats.")
            } else {
                appendLine("- Split long sentences or paragraphs into brisk 3.5 to 6.5 second cuts where every single shot strictly visualizes the spoken narration.")
            }
            appendLine("- Preserve ALL of the user's script text and original language (Bengali, English, or mixed Bangla-English) across narrationText.")
            appendLine("- Every scene MUST have a unique visualDescription, unique aiImagePrompt, and unique short English clipSearchQuery.")
            when (videoCategory) {
                VideoCategory.ANIMATION -> appendLine("- Use ONLY CHARACTER_SILHOUETTE, MIND_MAP_NODES, TIMELINE_REVEAL, KINETIC_TYPOGRAPHY, or SPOTLIGHT_CARD templates.")
                VideoCategory.ANIMATION_3D -> appendLine("- Use ONLY CUBE_CAROUSEL_3D, HOLO_SPHERE_3D, FLOATING_CARDS_3D, or TUNNEL_PORTAL_3D templates.")
                VideoCategory.MOTION_GRAPHICS -> appendLine("- Use ONLY ANIMATED_INFOGRAPHIC, TIMELINE_REVEAL, MIND_MAP_NODES, SPLIT_COMPARISON, DATA_PULSE_BARS, or KINETIC_TYPOGRAPHY templates.")
                else -> appendLine("- Prefer ${if (effectiveStyle.isDarkFramed) "DARK_VIRAL_FRAME" else "CINEMATIC_CAPTION and LOWER_THIRD_SPLIT"} template.")
            }
        }

        val defaultTpl = when (videoCategory) {
            VideoCategory.ANIMATION -> MotionTemplate.CHARACTER_SILHOUETTE
            VideoCategory.ANIMATION_3D -> MotionTemplate.CUBE_CAROUSEL_3D
            VideoCategory.MOTION_GRAPHICS -> MotionTemplate.ANIMATED_INFOGRAPHIC
            else -> if (effectiveStyle.isDarkFramed) MotionTemplate.DARK_VIRAL_FRAME else MotionTemplate.CINEMATIC_CAPTION
        }
        val rawJson = streamStructuredJson(prompt)
        return parseStoryboardJson(
            rawJson = rawJson,
            visualStyle = effectiveStyle,
            voiceLanguage = voiceLanguage,
            defaultTemplateOverride = defaultTpl,
            explicitScript = script.trim(),
            forcedPower48 = auto48Laws,
            videoCategory = videoCategory,
        )
    }

    suspend fun generateVoiceDrivenStoryboard(
        topicPrompt: String,
        targetSeconds: Int,
        toneStyle: VoiceToneStyle,
        aspectRatio: AspectRatioOption,
        visualStyle: VisualStyle,
        voiceLanguage: VoiceLanguageOption,
        videoCategory: VideoCategory = VideoCategory.DOCUMENTARY,
    ): StoryboardPlan {
        val auto48Laws = videoCategory == VideoCategory.DOCUMENTARY && detectPower48Laws(topicPrompt)
        val effectiveStyle = if (auto48Laws) VisualStyle.POWER_48_LAWS else visualStyle
        val isAutoLength = targetSeconds <= 0
        val safeSeconds = if (isAutoLength) 0 else targetSeconds.coerceIn(15, 300)
        val sceneCount = if (isAutoLength) {
            if (effectiveStyle.isDarkFramed || videoCategory == VideoCategory.PSYCHOLOGY_REEL) "6 to 14" else "5 to 12"
        } else if (effectiveStyle.isDarkFramed) {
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
            appendLine("VIDEO PRODUCTION CATEGORY: ${videoCategory.label.uppercase()} (${videoCategory.subtitle}).")
            appendLine("The user gave a topic/prompt:")
            appendLine("\"${topicPrompt.trim()}\"")
            if (auto48Laws) {
                appendLine("THEME DETECTED: THE 48 LAWS OF POWER (Robert Greene). Set isPower48Theme=true. Use black & deep navy color grading, historical royal environments, ancient kings/emperors/strategists, chess, crowns, masks, mirrors, dramatic chiaroscuro documentary cinematography. NO cartoons.")
            }
            appendLine()
            appendLine("Task:")
            if (isAutoLength) {
                appendLine("1. Write a complete, gripping, natural voiceover script in a ${toneStyle.instruction} style whose length STRICTLY FOLLOWS the scope of the prompt (a short tip or single trick -> ~30-45s; 3 points/traits -> ~45-65s; 5 laws/deep topic -> ~75-120s; broad story/documentary -> ~2-3 min). Never pad artificially or cut off points mentioned in the prompt.")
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
            when (videoCategory) {
                VideoCategory.ANIMATION -> {
                    appendLine("2. Design $sceneCount vivid 2D ANIMATED scenes using CHARACTER_SILHOUETTE, MIND_MAP_NODES, TIMELINE_REVEAL, and KINETIC_TYPOGRAPHY.")
                    appendLine("3. Include expressive psychologyAnimation motifs where relevant so every beat feels alive with motion.")
                }
                VideoCategory.ANIMATION_3D -> {
                    appendLine("2. Design $sceneCount dynamic 3D ANIMATED scenes rotating across CUBE_CAROUSEL_3D, HOLO_SPHERE_3D, FLOATING_CARDS_3D, and TUNNEL_PORTAL_3D.")
                    appendLine("3. Write dramatic 3D CGI scene prompts (volumetric lighting, Unreal Engine 5 depth, sleek glass/metallic textures) matching each narration beat.")
                }
                VideoCategory.MOTION_GRAPHICS -> {
                    appendLine("2. Design $sceneCount sleek MOTION GRAPHICS explainer beats using ANIMATED_INFOGRAPHIC, TIMELINE_REVEAL, MIND_MAP_NODES, SPLIT_COMPARISON, DATA_PULSE_BARS, and KINETIC_TYPOGRAPHY.")
                    appendLine("3. Keep headlines ultra-crisp and include real stats/numbers (e.g. '80%', '3 Steps', 'Law 7') wherever helpful for animated counters.")
                }
                else -> {
                    if (effectiveStyle == VisualStyle.POWER_48_LAWS) {
                        appendLine("2. projectTitle should be sharp and regal like 'The Laws - 7/48', 'LAW 07', or 'POWER & STRATEGY'.")
                        appendLine("3. Break into $sceneCount meaning-matched scenes. Every aiImagePrompt MUST be a photorealistic 35mm documentary still in black and deep navy grading with dramatic shadows, subtle antique gold rim light, historical royal courts/emperors/chess/masks/mirrors matching the exact line.")
                    } else if (effectiveStyle == VisualStyle.DARK_BOX_EDITION) {
                        appendLine("2. projectTitle MUST be a punchy 2-3 word English uppercase hook like 'BE CLEVER', 'DARK MIND', 'SILENT POWER'. headerSubtitle MUST be a matching 2-3 word Bengali subtitle (e.g. 'চালাক হও') if narration is Bengali.")
                        appendLine("3. Cut into $sceneCount rapid visual beats (2.5 to 4.5 seconds each). Every aiImagePrompt MUST describe a bold, dark psychology editorial art illustration (no embedded text, rich textured ink/canvas, dramatic crimson/black/ivory contrast, powerful metaphor matching the spoken line).")
                    } else if (effectiveStyle == VisualStyle.TIKTOK_DARK_EDIT || videoCategory == VideoCategory.DARK_TIKTOK_EDIT) {
                        appendLine("2. Write a gripping viral short-form Dark Psychology script: 1 hypnotic hook line opening with a bold promise, 3-4 sharp practical psychological tricks (eye contact, silence, low voice, mystery, mirroring, active listening), and a crisp closing follow/CTA line.")
                        appendLine("3. Cut into $sceneCount rapid moody visual beats (2.0 to 3.5 seconds per beat!). Every aiImagePrompt MUST describe a dark atmospheric anime/cinematic psychological visual (glowing red eyes in darkness, lone silhouette under dark blue moon, crimson glowing wall clock, dark mirror reflection, surreal floating eyes in dark water, shadow monster, figure walking into magenta/red corridor, red-blindfolded crowd with one white figure breaking away — strictly matching each spoken line, NO text, NO letters, NO watermarks).")
                        appendLine("4. Set transitionType to FADE_BLACK or ZOOM_PUNCH and cameraMovement to SLOW_ZOOM_IN, SLOW_ZOOM_OUT, or DOLLY_LEFT.")
                    } else if (effectiveStyle == VisualStyle.VECTOR_NOIR_LAWS || videoCategory == VideoCategory.VECTOR_NOIR_LAWS) {
                        appendLine("2. Format like a viral 48 Laws of Power animated vector reel: bold hook introducing the book/principle, separate beats for each numbered Law/Rule (with crisp uppercase English motionHeadline like 'LAW 1: NEVER OUTSHINE'), suspenseful psychological insight, and a clean follow CTA outro beat.")
                        appendLine("3. Cut into $sceneCount crisp beats (3.5 to 5.5 seconds each) with narrationEmotion AUTHORITATIVE, MYSTERIOUS, or SERIOUS.")
                    } else if (effectiveStyle == VisualStyle.WARM_EXPLAINER || videoCategory == VideoCategory.WARM_EXPLAINER_REEL) {
                        appendLine("2. Format like a warm minimalist vector explainer reel: set headerSubtitle to a 1-word Bengali/English category pill (e.g. 'মনোবিজ্ঞান' or 'PSYCHOLOGY'), open with a punchy hook, structure points cleanly (Point 1 social/friendly, Point 2 keep working/focus, Point 3 patience/clock, etc.), and end with an engaging question CTA ('তুমি কি তাদের একজন?').")
                        appendLine("3. Cut into $sceneCount crisp beats (3.5 to 5.5 seconds each) with clear energetic storytelling.")
                    } else if (effectiveStyle == VisualStyle.DARK_VIRAL_FRAME) {
                        appendLine("2. projectTitle should be a short dramatic hook like 'The Laws - 7/48' or 'Power Rule - 1/5' (so the last number stands out in crimson red).")
                        appendLine("3. Cut into $sceneCount rapid visual beats (2.5 to 4.5 seconds each). Every aiImagePrompt MUST describe a dramatic chiaroscuro dark cinema film still (no text, moody shadows, crimson rim light, intense visual storytelling).")
                    } else if (effectiveStyle == VisualStyle.PODCAST_TALKING_HEAD || videoCategory == VideoCategory.PODCAST_AVATAR) {
                        appendLine("2. Write an authoritative, captivating podcast monologue in the target language (Bengali/Banglish or English): sharp opening hook, clear insight/story, psychological takeaway, and crisp closing line.")
                        appendLine("3. Cut into $sceneCount short spoken beats (3 to 5 seconds per beat) so word-by-word purple subtitles stay punchy and readable beneath the talking-head host video.")
                    } else {
                        appendLine("2. Cut the documentary into $sceneCount fast, engaging visual beats (~4 to 7 seconds per clip for reels/shorts, ~6 to 10 seconds per clip for longer 2-5 min documentaries) where every visual strictly matches its narration.")
                    }
                }
            }
            appendLine("4. Give EVERY beat a unique visualDescription, unique aiImagePrompt, intentional cameraMovement, appropriate backgroundSoundCue, and unique English clipSearchQuery.")
            appendLine("5. Target aspect ratio: ${aspectRatio.tag}, visual palette: ${effectiveStyle.label}.")
        }

        val defaultTpl = when (videoCategory) {
            VideoCategory.ANIMATION -> MotionTemplate.CHARACTER_SILHOUETTE
            VideoCategory.ANIMATION_3D -> MotionTemplate.CUBE_CAROUSEL_3D
            VideoCategory.MOTION_GRAPHICS -> MotionTemplate.ANIMATED_INFOGRAPHIC
            else -> if (effectiveStyle.isDarkFramed) MotionTemplate.DARK_VIRAL_FRAME else MotionTemplate.CINEMATIC_CAPTION
        }
        val rawJson = streamStructuredJson(prompt)
        return parseStoryboardJson(
            rawJson = rawJson,
            visualStyle = effectiveStyle,
            voiceLanguage = voiceLanguage,
            defaultTemplateOverride = defaultTpl,
            explicitScript = null,
            forcedPower48 = auto48Laws,
            videoCategory = videoCategory,
        )
    }

    /**
     * Detects explicit duration requests typed inside a prompt (Bengali or English digits),
     * e.g., "2 মিনিটের ভিডিও", "৫ মিনিট", "45 seconds", "3 min". Returns null if unspecified.
     */
    fun inferRequestedDurationSeconds(prompt: String): Int? {
        val normalized = prompt.lowercase()
            .replace("০", "0").replace("১", "1").replace("২", "2")
            .replace("৩", "3").replace("৪", "4").replace("৫", "5")
            .replace("৬", "6").replace("৭", "7").replace("৮", "8").replace("৯", "9")

        val minRegex = Regex("""(\d+(?:\.\d+)?)\s*(?:minutes?|mins?|min\.?|miniter|minit|মিনিটের|মিনিট|মিঃ)""")
        minRegex.find(normalized)?.groupValues?.getOrNull(1)?.toFloatOrNull()?.let { mins ->
            return (mins * 60f).toInt().coerceIn(15, 900)
        }
        val secRegex = Regex("""(\d+)\s*(?:seconds?|secs?|sec\.?|সেকেন্ডের|সেকেন্ড)""")
        secRegex.find(normalized)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { secs ->
            return secs.coerceIn(15, 900)
        }
        return null
    }

    /**
     * Produces 4–15 minute long YouTube videos reliably by splitting into balanced chapters
     * and generating each chapter sequentially (avoiding single-call JSON truncation).
     */
    suspend fun generateLongVoiceDrivenStoryboard(
        topicPrompt: String,
        targetSeconds: Int,
        toneStyle: VoiceToneStyle,
        aspectRatio: AspectRatioOption,
        visualStyle: VisualStyle,
        voiceLanguage: VoiceLanguageOption,
        videoCategory: VideoCategory = VideoCategory.DOCUMENTARY,
        onChapterProgress: (chapterIndex: Int, totalChapters: Int, chapterTitle: String) -> Unit = { _, _, _ -> },
    ): StoryboardPlan {
        val safeTotal = targetSeconds.coerceIn(240, 900)
        val chapterCount = when {
            safeTotal <= 330 -> 3
            safeTotal <= 480 -> 4
            safeTotal <= 630 -> 5
            safeTotal <= 780 -> 6
            else -> 7
        }
        val baseSecPerChapter = safeTotal / chapterCount
        val auto48Laws = videoCategory == VideoCategory.DOCUMENTARY && detectPower48Laws(topicPrompt)
        val effectiveStyle = if (auto48Laws) VisualStyle.POWER_48_LAWS else visualStyle

        val chapters = generateChapterOutline(
            topicPrompt = topicPrompt,
            chapterCount = chapterCount,
            toneStyle = toneStyle,
            voiceLanguage = voiceLanguage,
        )

        val allScenes = mutableListOf<SceneItem>()
        val scriptParts = mutableListOf<String>()
        var detectedLocale = if (voiceLanguage != VoiceLanguageOption.AUTO) voiceLanguage.localeTag else "en-US"
        var projectTitle = chapters.firstOrNull()?.first?.take(34).orEmpty().ifBlank { "Long Documentary" }
        var headerSubtitle = ""
        var isPower48 = auto48Laws

        for ((idx, chapterPair) in chapters.withIndex()) {
            val (chapterTitle, chapterFocus) = chapterPair
            val chapterSeconds = if (idx == chapters.lastIndex) {
                (safeTotal - baseSecPerChapter * (chapterCount - 1)).coerceIn(60, 180)
            } else {
                baseSecPerChapter.coerceIn(60, 150)
            }
            onChapterProgress(idx + 1, chapters.size, chapterTitle)

            val continuityNote = buildString {
                appendLine("LONG VIDEO CHAPTER ${idx + 1} OF ${chapters.size}: \"$chapterTitle\"")
                appendLine("OVERALL TOPIC: \"${topicPrompt.trim()}\"")
                appendLine("CHAPTER FOCUS: $chapterFocus")
                if (idx == 0) {
                    appendLine("POSITION: Opening chapter — start with a gripping scroll-stopping hook introducing the whole journey.")
                } else if (idx == chapters.lastIndex) {
                    appendLine("POSITION: Final closing chapter — synthesize the big takeaway and end with a memorable closing line.")
                } else {
                    appendLine("POSITION: Middle chapter — smoothly transition from the previous chapter without repeating the intro hook or doing a final outro yet.")
                }
            }

            val plan = generateVoiceDrivenStoryboard(
                topicPrompt = continuityNote,
                targetSeconds = chapterSeconds,
                toneStyle = toneStyle,
                aspectRatio = aspectRatio,
                visualStyle = effectiveStyle,
                voiceLanguage = voiceLanguage,
                videoCategory = videoCategory,
            )

            if (idx == 0) {
                projectTitle = plan.title.ifBlank { projectTitle }
                headerSubtitle = plan.headerSubtitle
                detectedLocale = plan.detectedLocaleTag
                isPower48 = isPower48 || plan.isPower48Theme
            }
            scriptParts.add(plan.assembledScript.trim())

            // Re-assign unique sequential IDs and clean scene numbering across chapters
            plan.scenes.forEachIndexed { localIdx, scene ->
                val newSceneNum = allScenes.size + 1
                allScenes.add(
                    scene.copy(
                        id = "ch${idx + 1}_s${localIdx + 1}_${newSceneNum}",
                        beatRole = when {
                            idx == 0 && localIdx == 0 -> SceneBeatRole.HOOK
                            idx == chapters.lastIndex && localIdx == plan.scenes.lastIndex -> SceneBeatRole.OUTRO
                            localIdx == 0 -> SceneBeatRole.BUILDUP
                            else -> scene.beatRole
                        },
                        visualReason = if (localIdx == 0) {
                            "Chapter ${idx + 1}: $chapterTitle"
                        } else {
                            scene.visualReason
                        },
                    )
                )
            }
        }

        val totalMin = safeTotal / 60
        return StoryboardPlan(
            title = projectTitle,
            headerSubtitle = headerSubtitle,
            detectedLocaleTag = detectedLocale,
            assembledScript = scriptParts.filter { it.isNotBlank() }.joinToString("\n\n"),
            scenes = allScenes,
            directorNotes = "Multi-chapter ${totalMin}m production (${chapters.size} chapters, ${allScenes.size} scenes): " +
                chapters.joinToString(" → ") { it.first },
            isPower48Theme = isPower48,
            resolvedVisualStyle = if (isPower48) VisualStyle.POWER_48_LAWS else effectiveStyle,
        )
    }

    /**
     * Splits very long user-authored scripts (> 300 words) into balanced sentence chunks
     * so every single sentence is converted into scenes with zero token truncation.
     */
    suspend fun generateLongScriptStoryboard(
        script: String,
        aspectRatio: AspectRatioOption,
        visualStyle: VisualStyle,
        voiceLanguage: VoiceLanguageOption,
        videoCategory: VideoCategory = VideoCategory.DOCUMENTARY,
        onChapterProgress: (chunkIndex: Int, totalChunks: Int, preview: String) -> Unit = { _, _, _ -> },
    ): StoryboardPlan {
        val chunks = chunkLongScript(script.trim(), targetWordsPerChunk = 160)
        if (chunks.size <= 1) {
            return generateStoryboard(script, aspectRatio, visualStyle, voiceLanguage, videoCategory)
        }

        val allScenes = mutableListOf<SceneItem>()
        var projectTitle = "Long Video"
        var headerSubtitle = ""
        var detectedLocale = if (voiceLanguage != VoiceLanguageOption.AUTO) voiceLanguage.localeTag else "en-US"
        var isPower48 = videoCategory == VideoCategory.DOCUMENTARY && detectPower48Laws(script)
        var resolvedStyle = if (isPower48) VisualStyle.POWER_48_LAWS else visualStyle

        for ((idx, chunk) in chunks.withIndex()) {
            val preview = chunk.take(36).replace('\n', ' ').trim()
            onChapterProgress(idx + 1, chunks.size, "Part ${idx + 1}: $preview…")
            val partPlan = generateStoryboard(
                script = chunk,
                aspectRatio = aspectRatio,
                visualStyle = resolvedStyle,
                voiceLanguage = voiceLanguage,
                videoCategory = videoCategory,
            )
            if (idx == 0) {
                projectTitle = partPlan.title.ifBlank { projectTitle }
                headerSubtitle = partPlan.headerSubtitle
                detectedLocale = partPlan.detectedLocaleTag
                isPower48 = isPower48 || partPlan.isPower48Theme
                resolvedStyle = partPlan.resolvedVisualStyle
            }
            partPlan.scenes.forEachIndexed { localIdx, scene ->
                val newNum = allScenes.size + 1
                allScenes.add(
                    scene.copy(
                        id = "pt${idx + 1}_s${localIdx + 1}_${newNum}",
                        beatRole = when {
                            idx == 0 && localIdx == 0 -> SceneBeatRole.HOOK
                            idx == chunks.lastIndex && localIdx == partPlan.scenes.lastIndex -> SceneBeatRole.OUTRO
                            else -> scene.beatRole
                        },
                    )
                )
            }
        }

        return StoryboardPlan(
            title = projectTitle,
            headerSubtitle = headerSubtitle,
            detectedLocaleTag = detectedLocale,
            assembledScript = script.trim(),
            scenes = allScenes,
            directorNotes = "Chunked long-script production (${chunks.size} parts, ${allScenes.size} scenes, full script preserved).",
            isPower48Theme = isPower48,
            resolvedVisualStyle = resolvedStyle,
        )
    }

    private suspend fun generateChapterOutline(
        topicPrompt: String,
        chapterCount: Int,
        toneStyle: VoiceToneStyle,
        voiceLanguage: VoiceLanguageOption,
    ): List<Pair<String, String>> {
        val langNote = when (voiceLanguage) {
            VoiceLanguageOption.BENGALI_BD -> "Write chapter titles in natural Bengali."
            VoiceLanguageOption.ENGLISH_US -> "Write chapter titles in crisp English."
            else -> "Match the language of the topic prompt."
        }
        val outlinePrompt = buildString {
            appendLine("Create a $chapterCount-chapter outline for a long ${toneStyle.instruction} video about:")
            appendLine("\"${topicPrompt.trim()}\"")
            appendLine(langNote)
            appendLine("Return ONLY valid JSON: {\"chapters\":[{\"title\":\"...\",\"focus\":\"one sentence describing what this chapter covers without repeating other chapters\"}]}")
        }
        return runCatching {
            val raw = withTimeout(FALLBACK_TIMEOUT_MS) {
                val buf = StringBuilder()
                rescueJsonOnlyModel.generateContentStream(outlinePrompt).collect { chunk ->
                    chunk.text?.let { buf.append(it) }
                }
                buf.toString().trim()
            }
            val start = raw.indexOf('{')
            val end = raw.lastIndexOf('}')
            val json = JSONObject(if (start >= 0 && end > start) raw.substring(start, end + 1) else raw)
            val arr = json.optJSONArray("chapters") ?: throw IllegalStateException("No chapters array")
            val parsed = mutableListOf<Pair<String, String>>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val t = obj.optString("title").trim()
                val f = obj.optString("focus").trim()
                if (t.isNotBlank() && f.isNotBlank()) parsed.add(t to f)
            }
            if (parsed.size >= 2) parsed.take(chapterCount) else throw IllegalStateException("Too few chapters")
        }.getOrElse {
            Log.w(TAG, "Chapter outline fallback used", it)
            (0 until chapterCount).map { idx ->
                when (idx) {
                    0 -> "Introduction & Hook" to "Open strongly, set the stakes, and introduce the core mystery or lesson."
                    chapterCount - 1 -> "Conclusion & Key Takeaway" to "Bring every insight together with a powerful memorable ending."
                    else -> "Chapter ${idx + 1}: Deep Dive" to "Explore key psychology, examples, or turning points (part ${idx + 1} of $chapterCount)."
                }
            }
        }
    }

    private fun chunkLongScript(script: String, targetWordsPerChunk: Int): List<String> {
        val sentences = script
            .split(Regex("(?<=[।.!?\\n])\\s+"))
            .map { it.trim() }
            .filter { it.isNotBlank() }
        if (sentences.isEmpty()) return listOf(script)

        val chunks = mutableListOf<String>()
        val current = mutableListOf<String>()
        var wordCount = 0
        for (sentence in sentences) {
            val sWords = sentence.split(Regex("\\s+")).count { it.isNotBlank() }
            if (current.isNotEmpty() && wordCount + sWords > targetWordsPerChunk) {
                chunks.add(current.joinToString(" "))
                current.clear()
                wordCount = 0
            }
            current.add(sentence)
            wordCount += sWords
        }
        if (current.isNotEmpty()) {
            chunks.add(current.joinToString(" "))
        }
        return chunks
    }

    private suspend fun streamStructuredJson(prompt: String): String {
        val rawJson = try {
            runWithModelChain(
                attempts = listOf(
                    Triple("gemini-4-hydrogen", primaryStoryboardModel, PRIMARY_TIMEOUT_MS),
                    Triple("gemini-3.8-flash", secondaryStoryboardModel, PRIMARY_TIMEOUT_MS),
                    Triple("gemini-3.5-flash-lite", fallbackStoryboardModel, FALLBACK_TIMEOUT_MS),
                ),
            ) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                    }
                }
                val result = buffer.toString()
                if (result.isBlank()) {
                    throw IllegalStateException("Empty storyboard stream")
                }
                // Validate JSON completeness before accepting
                JSONObject(result)
                result
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isNonRetryableAuthError(e)) {
                throw e
            }
            Log.w(TAG, "All structured schema models failed; attempting schema-free JSON rescue", e)
            val rescuePrompt = prompt + "\n\nReturn ONLY a valid JSON object with keys: " +
                "projectTitle, headerSubtitle, detectedLocaleTag, directorNotes, isPower48Theme, and scenes " +
                "(array of objects with narrationText, visualDescription, motionHeadline, captionSubtitle, " +
                "motionTemplate, transitionType, cameraMovement, backgroundSoundCue, clipSearchQuery, fallbackClipQuery, " +
                "aiImagePrompt, accentHex, estimatedDurationMs, recommendedVisualType, beatRole, energyLevel, visualReason, " +
                "psychologyAnimation, narrationEmotion)."
            var rescueParsed: String? = null
            var lastRescueErr: Exception? = null
            for (attempt in 0 until 2) {
                delay(1_100L * (attempt + 1))
                try {
                    val rescueText = withTimeout(FALLBACK_TIMEOUT_MS) {
                        val buffer = StringBuilder()
                        rescueJsonOnlyModel.generateContentStream(rescuePrompt).collect { chunk ->
                            val delta = chunk.text
                            if (!delta.isNullOrEmpty()) {
                                buffer.append(delta)
                            }
                        }
                        buffer.toString()
                    }.trim()
                    val startIdx = rescueText.indexOf('{')
                    val endIdx = rescueText.lastIndexOf('}')
                    val candidate = if (startIdx >= 0 && endIdx > startIdx) {
                        rescueText.substring(startIdx, endIdx + 1)
                    } else {
                        rescueText
                    }
                    // Validate JSON completeness before accepting
                    JSONObject(candidate)
                    rescueParsed = candidate
                    break
                } catch (re: CancellationException) {
                    throw re
                } catch (re: Exception) {
                    if (isNonRetryableAuthError(re)) throw re
                    Log.w(TAG, "Schema-free JSON rescue attempt ${attempt + 1} failed", re)
                    lastRescueErr = re
                }
            }
            rescueParsed ?: throw (lastRescueErr ?: e)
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
        forcedPower48: Boolean = false,
        videoCategory: VideoCategory = VideoCategory.DOCUMENTARY,
    ): StoryboardPlan {
        val root = JSONObject(rawJson)
        val title = root.optString("projectTitle", "Untitled Motion Reel").ifBlank { "Motion Reel" }
        val headerSubtitle = root.optString("headerSubtitle", "").trim()
        val directorNotes = root.optString("directorNotes", "").trim()
        val aiFlagPower48 = root.optBoolean("isPower48Theme", false)
        val isPower48 = videoCategory == VideoCategory.DOCUMENTARY &&
            (forcedPower48 || aiFlagPower48 || detectPower48Laws("$title $directorNotes ${explicitScript.orEmpty()}"))
        val resolvedStyle = if (isPower48) VisualStyle.POWER_48_LAWS else visualStyle
        val detectedLocale = if (voiceLanguage != VoiceLanguageOption.AUTO) {
            voiceLanguage.localeTag
        } else {
            root.optString("detectedLocaleTag", "en-US").ifBlank { "en-US" }
        }

        val animRotation = listOf(
            MotionTemplate.CHARACTER_SILHOUETTE,
            MotionTemplate.MIND_MAP_NODES,
            MotionTemplate.TIMELINE_REVEAL,
            MotionTemplate.KINETIC_TYPOGRAPHY,
        )
        val anim3DRotation = listOf(
            MotionTemplate.CUBE_CAROUSEL_3D,
            MotionTemplate.HOLO_SPHERE_3D,
            MotionTemplate.FLOATING_CARDS_3D,
            MotionTemplate.TUNNEL_PORTAL_3D,
        )
        val mgfxRotation = listOf(
            MotionTemplate.ANIMATED_INFOGRAPHIC,
            MotionTemplate.TIMELINE_REVEAL,
            MotionTemplate.MIND_MAP_NODES,
            MotionTemplate.SPLIT_COMPARISON,
            MotionTemplate.DATA_PULSE_BARS,
        )

        val scenesArray = root.getJSONArray("scenes")
        val scenes = buildList {
            for (i in 0 until scenesArray.length()) {
                val obj = scenesArray.getJSONObject(i)
                val fallbackTpl = when (videoCategory) {
                    VideoCategory.ANIMATION -> animRotation[i % animRotation.size]
                    VideoCategory.ANIMATION_3D -> anim3DRotation[i % anim3DRotation.size]
                    VideoCategory.MOTION_GRAPHICS -> mgfxRotation[i % mgfxRotation.size]
                    else -> defaultTemplateOverride ?: MotionTemplate.entries[i % MotionTemplate.entries.size]
                }
                val parsedTpl = runCatching {
                    MotionTemplate.valueOf(obj.optString("motionTemplate"))
                }.getOrDefault(fallbackTpl)
                val template = when (videoCategory) {
                    VideoCategory.ANIMATION ->
                        if (parsedTpl == MotionTemplate.DARK_VIRAL_FRAME || parsedTpl == MotionTemplate.CINEMATIC_CAPTION) {
                            fallbackTpl
                        } else {
                            parsedTpl
                        }
                    VideoCategory.ANIMATION_3D ->
                        if (parsedTpl in anim3DRotation) parsedTpl else fallbackTpl
                    VideoCategory.MOTION_GRAPHICS ->
                        if (parsedTpl == MotionTemplate.DARK_VIRAL_FRAME || parsedTpl == MotionTemplate.CINEMATIC_CAPTION) {
                            fallbackTpl
                        } else {
                            parsedTpl
                        }
                    else -> if (resolvedStyle.isDarkFramed) MotionTemplate.DARK_VIRAL_FRAME else parsedTpl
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
                    if (isPower48 || resolvedStyle.isDarkFramed) {
                        SceneVisualType.AI_ART
                    } else {
                        when (beatRole) {
                            SceneBeatRole.HOOK, SceneBeatRole.TENSION, SceneBeatRole.CLIMAX -> SceneVisualType.AI_ART
                            else -> SceneVisualType.REAL_CLIP
                        }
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

                val defaultCam = when (beatRole) {
                    SceneBeatRole.HOOK -> CameraMovement.SLOW_ZOOM_IN
                    SceneBeatRole.CLIMAX -> CameraMovement.SLOW_ZOOM_IN
                    SceneBeatRole.OUTRO -> CameraMovement.SLOW_ZOOM_OUT
                    SceneBeatRole.TENSION -> if (i % 2 == 0) CameraMovement.DOLLY_LEFT else CameraMovement.DOLLY_RIGHT
                    SceneBeatRole.PROOF -> CameraMovement.PAN_UP
                    SceneBeatRole.BUILDUP -> if (i % 2 == 0) CameraMovement.DOLLY_RIGHT else CameraMovement.SLOW_ZOOM_IN
                }
                val cameraMovement = runCatching {
                    CameraMovement.valueOf(obj.optString("cameraMovement", defaultCam.name))
                }.getOrDefault(defaultCam)

                val defaultSound = when {
                    isPower48 && beatRole in listOf(SceneBeatRole.HOOK, SceneBeatRole.PROOF, SceneBeatRole.BUILDUP) ->
                        BackgroundSoundCue.ROYAL_CHAMBER
                    beatRole == SceneBeatRole.TENSION -> BackgroundSoundCue.TENSION_PULSE
                    beatRole == SceneBeatRole.CLIMAX -> BackgroundSoundCue.RISING_SWELL
                    beatRole == SceneBeatRole.OUTRO -> BackgroundSoundCue.QUIET_ATMOSPHERE
                    else -> BackgroundSoundCue.DARK_DRONE
                }
                val soundCue = runCatching {
                    BackgroundSoundCue.valueOf(obj.optString("backgroundSoundCue", defaultSound.name))
                }.getOrDefault(defaultSound)

                val accentHex = parseHexColor(obj.optString("accentHex"), resolvedStyle.primaryHex)
                val beatNarration = obj.optString("narrationText").trim()
                val beatWords = beatNarration.split(Regex("\\s+")).count { it.isNotBlank() }
                val naturalMs = if (beatWords > 0) {
                    ((beatWords / 2.25f) * 1000L).toLong().coerceIn(2200L, 25000L)
                } else {
                    if (resolvedStyle.isDarkFramed) 3400L else 5200L
                }
                val estimatedMs = obj.optLong("estimatedDurationMs", naturalMs)
                    .takeIf { it > 1500L }
                    ?.coerceIn(2000L, 25000L)
                    ?: naturalMs

                val beatHeadline = obj.optString("motionHeadline").trim()
                val rawVisualDesc = obj.optString("visualDescription").trim()
                val rawAiPrompt = obj.optString("aiImagePrompt", "").trim()
                val finalAiPrompt = rawAiPrompt.ifBlank {
                    rawVisualDesc.ifBlank { "cinematic atmospheric frame representing: $beatHeadline" }
                }
                val finalVisualDesc = rawVisualDesc.ifBlank {
                    "Meaning-matched cinematic shot for: $beatHeadline"
                }

                val rawPsychAnim = runCatching {
                    PsychologyAnimationType.valueOf(obj.optString("psychologyAnimation", "NONE"))
                }.getOrDefault(PsychologyAnimationType.NONE)
                val resolvedPsychAnim = PsychologyAnimations.resolveForScene(
                    assigned = rawPsychAnim,
                    narrationText = beatNarration,
                    headline = beatHeadline,
                )
                val rawEmotion = runCatching {
                    NarrationEmotion.valueOf(obj.optString("narrationEmotion", ""))
                }.getOrNull()
                val resolvedEmotion = rawEmotion ?: detectEmotionFromText(beatNarration, beatRole, isPower48)

                add(
                    SceneItem(
                        sceneIndex = i,
                        narrationText = beatNarration,
                        motionHeadline = beatHeadline,
                        captionSubtitle = obj.optString("captionSubtitle").trim(),
                        motionTemplate = template,
                        transitionType = transition,
                        clipSearchQuery = obj.optString("clipSearchQuery", if (isPower48) "chess king" else "cinema shadow").trim(),
                        fallbackClipQuery = obj.optString("fallbackClipQuery", if (isPower48) "crown" else "shadow").trim(),
                        aiImagePrompt = finalAiPrompt,
                        accentHex = accentHex,
                        durationMs = estimatedMs,
                        recommendedVisualType = if (isPower48) SceneVisualType.AI_ART else recommendedType,
                        beatRole = beatRole,
                        energyLevel = energyLevel,
                        visualReason = visualReason,
                        psychologyAnimation = resolvedPsychAnim,
                        visualDescription = finalVisualDesc,
                        cameraMovement = cameraMovement,
                        backgroundSoundCue = soundCue,
                        qcPassed = true,
                        narrationEmotion = resolvedEmotion,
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
            assembledScript.any { it in '\u0600'..'\u06FF' } -> "ar-EG"
            assembledScript.any { it in '\u0900'..'\u097F' } -> "hi-IN"
            else -> detectedLocale
        }

        val (qcScenes, qcSummary) = runQualityControl(
            scenes = scenes,
            isPower48Theme = isPower48,
        )
        val notes = directorNotes.ifBlank {
            if (isPower48) {
                "48 Laws of Power direction: black & deep navy grading, royal strategic metaphors, voice-synced cuts."
            } else {
                "Meaning-first documentary edit with synced voiceover pacing and tailored camera moves."
            }
        }

        return StoryboardPlan(
            title = title,
            headerSubtitle = headerSubtitle,
            detectedLocaleTag = resolvedLocale,
            assembledScript = assembledScript,
            scenes = qcScenes,
            directorNotes = notes,
            isPower48Theme = isPower48,
            resolvedVisualStyle = resolvedStyle,
            qcSummary = qcSummary,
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

    companion object {
        private val POWER_48_KEYWORDS = listOf(
            "48 laws", "robert greene", "law of power", "laws of power",
            "law 1", "law 2", "law 3", "law 4", "law 5", "law 6", "law 7", "law 8", "law 9",
            "law number", "7/48", "1/48", "48", "machiavelli", "emperor", "throne",
            "royal court", "monarch", "dynasty", "empire", "chess", "political strategist",
            "ল নাম্বার", "৪৮ ল", "48 ল", "পাওয়ার", "ক্ষমতা", "সম্রাট", "রাজা", "সিংহাসন",
            "কৌশল", "দাবা", "মুকুট", "রাজনীতি", "রণনীতি", "অন্যকে দিয়ে কাজ", "রবার্ট গ্রিন",
            "law number seven", "power game", "master the game", "never outshine",
        )

        fun detectEmotionFromText(
            text: String,
            beatRole: SceneBeatRole = SceneBeatRole.BUILDUP,
            isPower48: Boolean = false,
        ): NarrationEmotion {
            val l = text.lowercase()
            return when {
                listOf("সাবধান", "ভয়", "ফাঁদ", "বিপদ", "গোপন", "সন্দেহ", "danger", "beware", "secret", "trap", "fear").any { it in l } ->
                    NarrationEmotion.SUSPENSEFUL
                listOf("আবেগ", "নিয়ন্ত্রণ", "মুখোশ", "মাইন্ড", "মন", "নীরবতা", "emotion", "manipulat", "silence", "hidden", "mask").any { it in l } ->
                    NarrationEmotion.MYSTERIOUS
                listOf("ক্ষমতা", "সম্রাট", "রাজা", "শাসন", "ইতিহাস", "কৌশল", "power", "emperor", "king", "law", "command", "authority").any { it in l } ->
                    NarrationEmotion.AUTHORITATIVE
                listOf("কষ্ট", "একা", "হার", "ভাঙ", "দুঃখ", "hurt", "alone", "lost", "broken", "sad").any { it in l } ->
                    NarrationEmotion.SAD
                listOf("স্বপ্ন", "আত্মবিশ্বাস", "সফল", "বিশ্বাস", "dream", "rise", "succeed", "believe", "inspire").any { it in l } ->
                    NarrationEmotion.INSPIRATIONAL
                listOf("রাগ", "যুদ্ধ", "আক্রমণ", "ক্রোধ", "anger", "war", "attack", "fight", "destroy").any { it in l } ->
                    NarrationEmotion.AGGRESSIVE
                beatRole == SceneBeatRole.CLIMAX -> NarrationEmotion.DRAMATIC
                beatRole == SceneBeatRole.OUTRO -> NarrationEmotion.CONFIDENT
                beatRole == SceneBeatRole.HOOK && isPower48 -> NarrationEmotion.MYSTERIOUS
                beatRole == SceneBeatRole.TENSION -> NarrationEmotion.SUSPENSEFUL
                isPower48 -> NarrationEmotion.SERIOUS
                else -> NarrationEmotion.CONFIDENT
            }
        }

        fun detectPower48Laws(text: String): Boolean {
            val lower = text.lowercase()
            return POWER_48_KEYWORDS.count { it in lower } >= 1 && (
                "48" in lower || "robert greene" in lower || "রবার্ট গ্রিন" in lower ||
                    "law" in lower || "ল নাম্বার" in lower || "সম্রাট" in lower ||
                    "emperor" in lower || "throne" in lower || "ক্ষমতা" in lower || "power" in lower
                )
        }

        fun runQualityControl(
            scenes: List<SceneItem>,
            isPower48Theme: Boolean,
        ): Pair<List<SceneItem>, String> {
            if (scenes.isEmpty()) return scenes to "QC: No scenes found"
            val seenPrompts = mutableSetOf<String>()
            var duplicateCount = 0
            var passedCount = 0

            val checked = scenes.mapIndexed { idx, scene ->
                val normPrompt = scene.aiImagePrompt.trim().lowercase()
                val isDuplicate = normPrompt.isNotBlank() && !seenPrompts.add(normPrompt)
                if (isDuplicate) duplicateCount++

                val hasMeaning = scene.narrationText.isNotBlank() && scene.aiImagePrompt.isNotBlank()
                val hasTiming = scene.durationMs >= 1500L
                val passed = hasMeaning && hasTiming && !isDuplicate
                if (passed) passedCount++

                scene.copy(
                    sceneIndex = idx,
                    qcPassed = passed,
                    visualDescription = scene.visualDescription.ifBlank {
                        "Context-matched frame for: ${scene.motionHeadline}"
                    },
                )
            }

            val totalSec = checked.sumOf { it.durationMs } / 1000.0
            val modeTag = if (isPower48Theme) "48 Laws Deep Navy" else "Meaning-Matched"
            val dupNote = if (duplicateCount == 0) "0 duplicate visuals" else "$duplicateCount duplicate flagged"
            val summary = "QC Passed $passedCount/${checked.size} • $modeTag • $dupNote • ${String.format("%.1f", totalSec)}s synced"
            return checked to summary
        }
    }

    suspend fun generateSceneArtwork(
        prompt: String,
        aspectRatio: AspectRatioOption,
        visualStyle: VisualStyle = VisualStyle.KINETIC_NEON,
        beatRole: SceneBeatRole = SceneBeatRole.BUILDUP,
        videoCategory: VideoCategory = VideoCategory.DOCUMENTARY,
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

        val styleDirective = when {
            videoCategory == VideoCategory.ANIMATION_3D ->
                "Ultra-detailed cinematic 3D CGI render, Unreal Engine 5 and Octane Render quality, volumetric lighting, realistic glass and metallic reflections, deep atmospheric depth of field, sleek glowing rim lights, $roleCue, absolutely NO text, NO letters, NO watermarks"
            visualStyle == VisualStyle.POWER_48_LAWS ->
                "Premium photorealistic historical documentary film still inspired by The 48 Laws of Power, dark psychological atmosphere, black and deep navy blue color grading (#040812), dramatic chiaroscuro shadows, subtle antique gold candlelight rim light, royal palace/throne room/ancient kings/emperors/strategists/chess/masks/crowns/mirrors symbolism, 35mm anamorphic cinema lens, $roleCue, ABSOLUTELY NO cartoons, NO anime, NO childish graphics, NO text, NO letters, NO watermarks"
            visualStyle == VisualStyle.DARK_BOX_EDITION ->
                "Bold dark psychology editorial art illustration, surreal minimalist metaphor, rich paper/canvas ink grain texture, high-contrast crimson red, stark black, off-white, and subtle amber palette, $roleCue, absolutely NO text or letters or watermarks"
            visualStyle == VisualStyle.DARK_VIRAL_FRAME ->
                "Moody dark cinematic film still, chiaroscuro lighting, dramatic red or cold cyan rim light, deep shadows, high contrast 35mm movie frame, $roleCue, absolutely NO text or letters or watermarks"
            visualStyle == VisualStyle.TIKTOK_DARK_EDIT ->
                "Dark moody anime-inspired cinematic psychological illustration, deep midnight blue and pure black shadows with dramatic crimson red or cold ice-cyan glowing accents, high contrast, haunting silhouettes, surreal emotional atmosphere, widescreen dark cinema still aesthetic, $roleCue, absolutely NO text, NO subtitles, NO letters, NO watermark"
            else ->
                "Cinematic photorealistic documentary video frame, atmospheric lighting, high contrast, $roleCue, absolutely NO cartoons, NO embedded text or watermarks"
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
