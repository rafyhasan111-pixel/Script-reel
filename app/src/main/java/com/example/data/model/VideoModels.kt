package com.example.data.model

import java.util.UUID

enum class CreationMode(val label: String) {
    SCRIPT_TO_MOTION("Script → Motion"),
    PROMPT_TO_VOICE_CLIPS("Prompt → Voice & Clips"),
}

enum class VideoDurationTarget(
    val label: String,
    val targetSeconds: Int,
    val sceneCountRange: String,
) {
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
) {
    KINETIC_NEON("Kinetic Neon", 0xFFFF6B4A, 0xFF22D3EE, 0xFF0B0E14),
    EDITORIAL_LUXE("Editorial Luxe", 0xFFFBBF24, 0xFFF8FAFC, 0xFF141218),
    CYBER_WAVE("Cyber Wave", 0xFF38BDF8, 0xFFA855F7, 0xFF080D1A),
    EMERALD_PULSE("Emerald Pulse", 0xFF34D399, 0xFFFBBF24, 0xFF071612),
}

enum class MotionTemplate(val label: String) {
    KINETIC_TYPOGRAPHY("Kinetic Type"),
    LOWER_THIRD_SPLIT("Split Lower-Third"),
    SPOTLIGHT_CARD("Spotlight Card"),
    DATA_PULSE_BARS("Waveform Pulse"),
    CINEMATIC_CAPTION("Cinema Frame"),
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
)

data class VideoProject(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val script: String,
    val creationMode: CreationMode = CreationMode.SCRIPT_TO_MOTION,
    val aspectRatio: AspectRatioOption,
    val visualStyle: VisualStyle,
    val voiceLanguage: VoiceLanguageOption,
    val speechRate: Float = 1.0f,
    val speechPitch: Float = 1.0f,
    val detectedLocaleTag: String = "en-US",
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
)

data class PromptPreset(
    val label: String,
    val languageHint: VoiceLanguageOption,
    val tone: VoiceToneStyle,
    val duration: VideoDurationTarget,
    val ratio: AspectRatioOption,
    val prompt: String,
)
