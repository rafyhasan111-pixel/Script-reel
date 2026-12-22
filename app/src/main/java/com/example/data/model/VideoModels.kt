package com.example.data.model

import java.util.UUID

enum class CreationMode(val label: String) {
    SCRIPT_TO_MOTION("Script → Doc"),
    PROMPT_TO_VOICE_CLIPS("Prompt → Doc"),
}

enum class VideoDurationTarget(
    val label: String,
    val targetSeconds: Int,
    val sceneCountRange: String,
) {
    AUTO_SCRIPT("Auto", 0, "natural"),
    SHORT_15("15s", 15, "3 to 4"),
    REEL_30("30s", 30, "5 to 6"),
    MINUTE_1("1m", 60, "8 to 10"),
    MINUTES_2("2m", 120, "12 to 15"),
    MINUTES_3("3m", 180, "15 to 20"),
    MINUTES_5("5m", 300, "20 to 25"),
}

enum class VoiceToneStyle(
    val label: String,
    val instruction: String,
) {
    DOCUMENTARY("Documentary", "informative, cinematic documentary narrator"),
    STORYTELLING("Storyteller", "warm, engaging human storyteller"),
    ENERGETIC("Energetic", "punchy, dynamic social media creator"),
    CALM("Calm & Poetic", "soothing, reflective, poetic narrator"),
}

enum class VoicePersona(
    val displayName: String,
    val genderTag: String,
    val styleLabel: String,
    val geminiVoiceName: String,
    val stylePromptHint: String,
    val defaultRate: Float = 1.0f,
    val defaultPitch: Float = 1.0f,
    val preferFemaleTts: Boolean = false,
) {
    KORE(
        displayName = "Kore",
        genderTag = "Female",
        styleLabel = "Warm & Clear",
        geminiVoiceName = "Kore",
        stylePromptHint = "warm, clear, expressive studio narrator",
        defaultRate = 1.0f,
        defaultPitch = 1.04f,
        preferFemaleTts = true,
    ),
    CHARON(
        displayName = "Charon",
        genderTag = "Male",
        styleLabel = "Deep Documentary",
        geminiVoiceName = "Charon",
        stylePromptHint = "deep, authoritative cinematic documentary narrator",
        defaultRate = 0.94f,
        defaultPitch = 0.86f,
        preferFemaleTts = false,
    ),
    PUCK(
        displayName = "Puck",
        genderTag = "Male",
        styleLabel = "Energetic Creator",
        geminiVoiceName = "Puck",
        stylePromptHint = "upbeat, energetic, engaging social media creator",
        defaultRate = 1.08f,
        defaultPitch = 1.02f,
        preferFemaleTts = false,
    ),
    AOEDE(
        displayName = "Aoede",
        genderTag = "Female",
        styleLabel = "Calm & Poetic",
        geminiVoiceName = "Aoede",
        stylePromptHint = "gentle, calm, melodic and poetic storyteller",
        defaultRate = 0.92f,
        defaultPitch = 1.02f,
        preferFemaleTts = true,
    ),
    FENRIR(
        displayName = "Fenrir",
        genderTag = "Male",
        styleLabel = "Bold Trailer",
        geminiVoiceName = "Fenrir",
        stylePromptHint = "bold, dramatic, intense movie-trailer voiceover",
        defaultRate = 0.95f,
        defaultPitch = 0.84f,
        preferFemaleTts = false,
    ),
    LEDA(
        displayName = "Leda",
        genderTag = "Female",
        styleLabel = "Youthful Reels",
        geminiVoiceName = "Leda",
        stylePromptHint = "bright, youthful, friendly short-video creator",
        defaultRate = 1.06f,
        defaultPitch = 1.08f,
        preferFemaleTts = true,
    ),
    ORUS(
        displayName = "Orus",
        genderTag = "Male",
        styleLabel = "News Anchor",
        geminiVoiceName = "Orus",
        stylePromptHint = "crisp, confident, steady broadcast news anchor",
        defaultRate = 1.0f,
        defaultPitch = 0.93f,
        preferFemaleTts = false,
    ),
    ZEPHYR(
        displayName = "Zephyr",
        genderTag = "Female",
        styleLabel = "Modern Bright",
        geminiVoiceName = "Zephyr",
        stylePromptHint = "bright, modern, articulate explainer voice",
        defaultRate = 1.02f,
        defaultPitch = 1.05f,
        preferFemaleTts = true,
    ),
    ACHIRD(
        displayName = "Achird",
        genderTag = "Male",
        styleLabel = "Friendly Story",
        geminiVoiceName = "Achird",
        stylePromptHint = "friendly, natural, conversational storyteller",
        defaultRate = 1.0f,
        defaultPitch = 0.98f,
        preferFemaleTts = false,
    ),
    SULAFAT(
        displayName = "Sulafat",
        genderTag = "Female",
        styleLabel = "Warm Storyteller",
        geminiVoiceName = "Sulafat",
        stylePromptHint = "rich, warm, empathetic audiobook storyteller",
        defaultRate = 0.96f,
        defaultPitch = 0.98f,
        preferFemaleTts = true,
    ),
    ALGENIB(
        displayName = "Algenib",
        genderTag = "Male",
        styleLabel = "Deep Mystery",
        geminiVoiceName = "Algenib",
        stylePromptHint = "low, gravelly, suspenseful mystery narrator",
        defaultRate = 0.90f,
        defaultPitch = 0.82f,
        preferFemaleTts = false,
    ),
    GACRUX(
        displayName = "Gacrux",
        genderTag = "Female",
        styleLabel = "Classic Narrator",
        geminiVoiceName = "Gacrux",
        stylePromptHint = "mature, poised, classic documentary narrator",
        defaultRate = 0.96f,
        defaultPitch = 0.94f,
        preferFemaleTts = true,
    ),
}

enum class CustomVoiceMode(val label: String, val subtitle: String) {
    MATCH_VOICE_STYLE(
        label = "Match My Voice Style",
        subtitle = "AI analyzes your sample's tone, pace & pitch to narrate any script",
    ),
    DIRECT_NARRATION(
        label = "Use My Full Recording",
        subtitle = "Plays your exact uploaded/recorded voice track directly over the video",
    ),
}

data class CustomVoiceProfile(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val audioPath: String,
    val mode: CustomVoiceMode,
    val matchedPersonaName: String,
    val matchedRate: Float,
    val matchedPitch: Float,
    val styleSummary: String,
    val stylePromptHint: String,
    val durationMs: Long = 0L,
    val createdAtMs: Long = System.currentTimeMillis(),
) {
    val matchedPersona: VoicePersona
        get() = runCatching { VoicePersona.valueOf(matchedPersonaName) }.getOrDefault(VoicePersona.KORE)
}

enum class AspectRatioOption(
    val label: String,
    val tag: String,
    val width: Int,
    val height: Int,
) {
    PORTRAIT_9_16("9:16 Reels", "9:16", 720, 1280),
    LANDSCAPE_16_9("16:9 Wide", "16:9", 1280, 720),
    SQUARE_1_1("1:1 Square", "1:1", 1080, 1080),
}

enum class VisualStyle(
    val label: String,
    val primaryHex: Long,
    val secondaryHex: Long,
    val bgHex: Long,
    val isDarkFramed: Boolean = false,
) {
    DARK_BOX_EDITION("Dark Box", 0xFFD92B2B, 0xFFF0F0F0, 0xFF000000, isDarkFramed = true),
    DARK_VIRAL_FRAME("Viral Frame", 0xFFE5322D, 0xFFFFFFFF, 0xFF000000, isDarkFramed = true),
    KINETIC_NEON("Kinetic Neon", 0xFFFF6B4A, 0xFF22D3EE, 0xFF0B0E14),
    EDITORIAL_LUXE("Editorial Luxe", 0xFFFBBF24, 0xFFF8FAFC, 0xFF141218),
    CYBER_WAVE("Cyber Wave", 0xFF38BDF8, 0xFFA855F7, 0xFF080D1A),
    EMERALD_PULSE("Emerald Pulse", 0xFF34D399, 0xFFFBBF24, 0xFF071612),
}

enum class VisualSourceMode(val label: String, val subtitle: String) {
    AI_ART("AI Art", "Bespoke AI scenes + motion (no clips)"),
    MOTION_ONLY("No Clips", "Pure animated motion graphics only"),
    SMART_MIX("Auto Mix", "AI Art + optional web clips"),
    REAL_CLIPS("Web Clips", "Optional stock footage"),
}

enum class SceneVisualType(val label: String) {
    AI_ART("AI Art"),
    REAL_CLIP("Real Clip"),
}

enum class SceneBeatRole(val label: String) {
    HOOK("Hook"),
    BUILDUP("Buildup"),
    TENSION("Tension"),
    PROOF("Proof"),
    CLIMAX("Climax"),
    OUTRO("Outro"),
}

enum class PsychologyAnimationType(val label: String) {
    NONE("None"),
    HYPNOTIC_SPIRAL("Mind Spiral"),
    WATCHING_EYE("Watching Eye"),
    PUPPET_STRINGS("Puppet Control"),
    DUAL_MASK("Dual Mask"),
    MIND_MAZE("Mind Maze"),
    HEARTBEAT_PULSE("Tension Pulse"),
    SHATTERED_MIRROR("Broken Mirror"),
}

enum class MotionTemplate(val label: String) {
    KINETIC_TYPOGRAPHY("Kinetic Type"),
    LOWER_THIRD_SPLIT("Split Lower-Third"),
    SPOTLIGHT_CARD("Spotlight Card"),
    DATA_PULSE_BARS("Waveform Pulse"),
    CINEMATIC_CAPTION("Cinema Frame"),
    DARK_VIRAL_FRAME("Viral Box"),
}

enum class TransitionType(val label: String) {
    CROSSFADE("Crossfade"),
    SLIDE_LEFT("Slide Wipe"),
    ZOOM_PUSH("Zoom Push"),
    WIPE_UP("Reveal Up"),
}

enum class VoiceLanguageOption(
    val label: String,
    val localeTag: String,
) {
    AUTO("Auto Detect", "auto"),
    ENGLISH_US("English (US)", "en-US"),
    BENGALI_BD("বাংলা (Bengali)", "bn-BD"),
    HINDI_IN("हिन्दी (Hindi)", "hi-IN"),
}

data class ClipCandidate(
    val title: String,
    val mediaUrl: String,
    val thumbnailUrl: String,
    val isVideo: Boolean,
)

data class SceneItem(
    val id: String = UUID.randomUUID().toString(),
    val sceneIndex: Int,
    val narrationText: String,
    val motionHeadline: String,
    val captionSubtitle: String,
    val motionTemplate: MotionTemplate,
    val transitionType: TransitionType,
    val clipSearchQuery: String,
    val fallbackClipQuery: String = "",
    val aiImagePrompt: String,
    val accentHex: Long,
    val durationMs: Long,
    val clipLocalPath: String? = null,
    val clipThumbnailUrl: String? = null,
    val clipIsVideo: Boolean = false,
    val voiceoverWavPath: String? = null,
    val userPickedUri: String? = null,
    val recommendedVisualType: SceneVisualType = SceneVisualType.AI_ART,
    val beatRole: SceneBeatRole = SceneBeatRole.BUILDUP,
    val energyLevel: Int = 5,
    val visualReason: String = "",
    val psychologyAnimation: PsychologyAnimationType = PsychologyAnimationType.NONE,
)

data class VideoProject(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val headerSubtitle: String = "",
    val script: String,
    val creationMode: CreationMode = CreationMode.SCRIPT_TO_MOTION,
    val aspectRatio: AspectRatioOption,
    val visualStyle: VisualStyle,
    val voiceLanguage: VoiceLanguageOption,
    val voicePersona: VoicePersona = VoicePersona.KORE,
    val speechRate: Float = 1.0f,
    val speechPitch: Float = 1.0f,
    val detectedLocaleTag: String = "en-US",
    val customVoiceAudioPath: String? = null,
    val customVoiceMode: CustomVoiceMode = CustomVoiceMode.MATCH_VOICE_STYLE,
    val showCaptions: Boolean = true,
    val enableAmbientMusic: Boolean = false,
    val scenes: List<SceneItem> = emptyList(),
    val exportedMp4Path: String? = null,
    val createdAtMs: Long = System.currentTimeMillis(),
)

data class ScriptPreset(
    val label: String,
    val languageHint: VoiceLanguageOption,
    val style: VisualStyle,
    val ratio: AspectRatioOption,
    val script: String,
    val visualSource: VisualSourceMode = VisualSourceMode.REAL_CLIPS,
    val preferredPersona: VoicePersona? = null,
    val showCaptions: Boolean = true,
    val enableAmbientMusic: Boolean = false,
)

data class PromptPreset(
    val label: String,
    val languageHint: VoiceLanguageOption,
    val tone: VoiceToneStyle,
    val duration: VideoDurationTarget,
    val ratio: AspectRatioOption,
    val prompt: String,
    val style: VisualStyle = VisualStyle.KINETIC_NEON,
    val visualSource: VisualSourceMode = VisualSourceMode.REAL_CLIPS,
    val preferredPersona: VoicePersona? = null,
    val showCaptions: Boolean = true,
    val enableAmbientMusic: Boolean = false,
)
