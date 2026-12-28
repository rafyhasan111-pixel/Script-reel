package com.example.data.model

import java.util.UUID

enum class CreationMode(val label: String) {
    SCRIPT_TO_MOTION("Script → Doc"),
    PROMPT_TO_VOICE_CLIPS("Prompt → Doc"),
    SCRIPT_TO_AI_STORY("AI Story"),
}

enum class StoryImageEngine(
    val label: String,
    val subtitle: String,
) {
    CHATGPT_OPENAI("ChatGPT Image", "OpenAI GPT Image 2.6 via OPENAI_API_KEY"),
    BUILTIN_AI("Built-in AI", "Fast image generation • No API key needed"),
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
    MINUTES_5("5m", 300, "24 to 30"),
    MINUTES_7("7m", 420, "32 to 42"),
    MINUTES_10("10m", 600, "42 to 54"),
    MINUTES_12("12m", 720, "50 to 65"),
    MINUTES_15("15m", 900, "62 to 80"),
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
    val accentHint: String = "",
    val isPrimary: Boolean = false,
    val defaultRate: Float = 1.0f,
    val defaultPitch: Float = 1.0f,
    val preferFemaleTts: Boolean = false,
) {
    // ── PREMIUM MALE VOICES (each backed by a real Gemini 3.1 Flash TTS voice) ──
    MOTIVATIONAL_DEEP_MALE(
        displayName = "Motivational Deep Male",
        genderTag = "Male",
        styleLabel = "Heavy Bass • Motivational",
        geminiVoiceName = "Algenib",
        stylePromptHint = "extremely deep, heavy, powerful, gravelly bass-baritone male motivational speaker with booming chest resonance, commanding authority, inspiring passion, crisp Bengali and English diction, dramatic pauses, and close condenser microphone warmth",
        isPrimary = true,
        defaultRate = 0.91f,
        defaultPitch = 0.72f,
        preferFemaleTts = false,
    ),
    MOTIVATIONAL_PASSION_MALE(
        displayName = "Passionate Motivator Male",
        genderTag = "Male",
        styleLabel = "Energetic • Deep Male",
        geminiVoiceName = "Fenrir",
        stylePromptHint = "deep, bold, passionate, high-impact male motivational speaker with energetic conviction, strong chest projection, crisp Bangla and English clarity, and powerful rhythm",
        isPrimary = true,
        defaultRate = 0.95f,
        defaultPitch = 0.78f,
        preferFemaleTts = false,
    ),
    DEEP_ROKTOBANDU_MALE(
        displayName = "Deep Warm Male (RoktoBandu)",
        genderTag = "Male",
        styleLabel = "Primary • Deep Studio",
        geminiVoiceName = "Charon",
        stylePromptHint = "extremely deep, warm, velvety bass-baritone Bangladeshi Bengali male studio narrator with rich low chest resonance, poised radio confidence, clear standard Bangla diction, gentle heartfelt emotion, and calm thoughtful pauses",
        isPrimary = true,
        defaultRate = 0.90f,
        defaultPitch = 0.76f,
        preferFemaleTts = false,
    ),
    DEEP_CINEMATIC_MALE(
        displayName = "Deep Cinematic Male",
        genderTag = "Male",
        styleLabel = "Primary • 48 Laws",
        geminiVoiceName = "Charon",
        stylePromptHint = "very deep, rich, slow and controlled cinematic documentary narrator ideal for The 48 Laws of Power",
        isPrimary = true,
        defaultRate = 0.90f,
        defaultPitch = 0.78f,
        preferFemaleTts = false,
    ),
    DARK_MYSTERIOUS_MALE(
        displayName = "Dark Mysterious Male",
        genderTag = "Male",
        styleLabel = "Primary • Psychology",
        geminiVoiceName = "Algenib",
        stylePromptHint = "deep, gravelly, mysterious, suspenseful psychological narrator for manipulation, power, and strategy",
        isPrimary = true,
        defaultRate = 0.89f,
        defaultPitch = 0.85f,
        preferFemaleTts = false,
    ),
    ROYAL_HISTORICAL_MALE(
        displayName = "Royal Historical Male",
        genderTag = "Male",
        styleLabel = "Imperial • History",
        geminiVoiceName = "Orus",
        stylePromptHint = "authoritative, stately imperial documentary voice suited for ancient kings, emperors, and empires",
        defaultRate = 0.92f,
        defaultPitch = 0.90f,
        preferFemaleTts = false,
    ),
    POWERFUL_NARRATOR_MALE(
        displayName = "Powerful Narrator Male",
        genderTag = "Male",
        styleLabel = "Bold • Commanding",
        geminiVoiceName = "Alnilam",
        stylePromptHint = "strong, confident, firm, commanding documentary narration with clear weight and presence",
        defaultRate = 0.96f,
        defaultPitch = 0.91f,
        preferFemaleTts = false,
    ),
    EMOTIONAL_STORYTELLING_MALE(
        displayName = "Emotional Storytelling Male",
        genderTag = "Male",
        styleLabel = "Warm • Expressive",
        geminiVoiceName = "Enceladus",
        stylePromptHint = "intimate, expressive, natural emotional storytelling voice with subtle human vulnerability",
        defaultRate = 0.94f,
        defaultPitch = 0.97f,
        preferFemaleTts = false,
    ),
    PROFESSIONAL_DOCUMENTARY_MALE(
        displayName = "Professional Documentary Male",
        genderTag = "Male",
        styleLabel = "Clear • Analytical",
        geminiVoiceName = "Sadaltager",
        stylePromptHint = "clear, intelligent, knowledgeable, broadcast-grade documentary narration",
        defaultRate = 1.0f,
        defaultPitch = 0.95f,
        preferFemaleTts = false,
    ),
    CALM_NARRATOR_MALE(
        displayName = "Calm Narrator Male",
        genderTag = "Male",
        styleLabel = "Smooth • Relaxed",
        geminiVoiceName = "Algieba",
        stylePromptHint = "smooth, calm, relaxed, velvety storytelling narration",
        defaultRate = 0.92f,
        defaultPitch = 0.95f,
        preferFemaleTts = false,
    ),
    BRITISH_DOCUMENTARY_MALE(
        displayName = "British Documentary Male",
        genderTag = "Male",
        styleLabel = "UK • Refined",
        geminiVoiceName = "Rasalgethi",
        stylePromptHint = "refined, intelligent, articulate British BBC-style documentary narrator",
        accentHint = "en-GB",
        defaultRate = 0.96f,
        defaultPitch = 0.94f,
        preferFemaleTts = false,
    ),
    AMERICAN_DOCUMENTARY_MALE(
        displayName = "American Documentary Male",
        genderTag = "Male",
        styleLabel = "US • Crisp",
        geminiVoiceName = "Iapetus",
        stylePromptHint = "clear, crisp, modern American Netflix-style documentary narrator",
        accentHint = "en-US",
        defaultRate = 0.99f,
        defaultPitch = 0.96f,
        preferFemaleTts = false,
    ),

    // ── 8 PREMIUM FEMALE VOICES (each backed by a unique real Gemini 3.1 Flash TTS voice) ──
    DEEP_CINEMATIC_FEMALE(
        displayName = "Deep Cinematic Female",
        genderTag = "Female",
        styleLabel = "Rich • Cinematic",
        geminiVoiceName = "Gacrux",
        stylePromptHint = "mature, deep, poised, cinematic female documentary narrator",
        defaultRate = 0.92f,
        defaultPitch = 0.93f,
        preferFemaleTts = true,
    ),
    DARK_MYSTERIOUS_FEMALE(
        displayName = "Dark Mysterious Female",
        genderTag = "Female",
        styleLabel = "Suspense • Dark",
        geminiVoiceName = "Vindemiatrix",
        stylePromptHint = "haunting, composed, mysterious, suspenseful female narrator for dark psychology",
        defaultRate = 0.90f,
        defaultPitch = 0.95f,
        preferFemaleTts = true,
    ),
    POWERFUL_DOCUMENTARY_FEMALE(
        displayName = "Powerful Documentary Female",
        genderTag = "Female",
        styleLabel = "Firm • Commanding",
        geminiVoiceName = "Kore",
        stylePromptHint = "firm, authoritative, compelling female documentary host",
        defaultRate = 0.97f,
        defaultPitch = 0.99f,
        preferFemaleTts = true,
    ),
    EMOTIONAL_STORYTELLING_FEMALE(
        displayName = "Emotional Storytelling Female",
        genderTag = "Female",
        styleLabel = "Warm • Moving",
        geminiVoiceName = "Sulafat",
        stylePromptHint = "warm, empathetic, deeply moving female audiobook and documentary storyteller",
        defaultRate = 0.94f,
        defaultPitch = 1.0f,
        preferFemaleTts = true,
    ),
    CALM_NARRATOR_FEMALE(
        displayName = "Calm Narrator Female",
        genderTag = "Female",
        styleLabel = "Soft • Serene",
        geminiVoiceName = "Achernar",
        stylePromptHint = "soft, calm, soothing, measured female documentary narrator",
        defaultRate = 0.91f,
        defaultPitch = 1.02f,
        preferFemaleTts = true,
    ),
    PROFESSIONAL_DOCUMENTARY_FEMALE(
        displayName = "Professional Documentary Female",
        genderTag = "Female",
        styleLabel = "Clear • Crisp",
        geminiVoiceName = "Erinome",
        stylePromptHint = "clear, articulate, intelligent broadcast documentary female narrator",
        defaultRate = 1.0f,
        defaultPitch = 1.01f,
        preferFemaleTts = true,
    ),
    BRITISH_DOCUMENTARY_FEMALE(
        displayName = "British Documentary Female",
        genderTag = "Female",
        styleLabel = "UK • Refined",
        geminiVoiceName = "Despina",
        stylePromptHint = "smooth, poised, articulate British documentary female narrator",
        accentHint = "en-GB",
        defaultRate = 0.96f,
        defaultPitch = 1.0f,
        preferFemaleTts = true,
    ),
    AMERICAN_DOCUMENTARY_FEMALE(
        displayName = "American Documentary Female",
        genderTag = "Female",
        styleLabel = "US • Modern",
        geminiVoiceName = "Zephyr",
        stylePromptHint = "bright, clear, modern American documentary female narrator",
        accentHint = "en-US",
        defaultRate = 1.0f,
        defaultPitch = 1.03f,
        preferFemaleTts = true,
    );

    companion object {
        val maleVoices: List<VoicePersona>
            get() = entries.filter { !it.preferFemaleTts }

        val femaleVoices: List<VoicePersona>
            get() = entries.filter { it.preferFemaleTts }

        fun fromStorage(raw: String?): VoicePersona {
            if (raw.isNullOrBlank()) return DEEP_CINEMATIC_MALE
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }?.let { return it }
            return when (raw.uppercase()) {
                "CHARON" -> DEEP_CINEMATIC_MALE
                "ALGENIB" -> DARK_MYSTERIOUS_MALE
                "ORUS" -> ROYAL_HISTORICAL_MALE
                "FENRIR" -> POWERFUL_NARRATOR_MALE
                "ACHIRD" -> EMOTIONAL_STORYTELLING_MALE
                "PUCK" -> AMERICAN_DOCUMENTARY_MALE
                "GACRUX" -> DEEP_CINEMATIC_FEMALE
                "AOEDE" -> CALM_NARRATOR_FEMALE
                "KORE" -> POWERFUL_DOCUMENTARY_FEMALE
                "SULAFAT" -> EMOTIONAL_STORYTELLING_FEMALE
                "ZEPHYR", "LEDA" -> AMERICAN_DOCUMENTARY_FEMALE
                else -> DEEP_CINEMATIC_MALE
            }
        }
    }
}

enum class NarrationEmotion(val label: String, val deliveryHint: String) {
    NEUTRAL("Neutral", "balanced, poised documentary neutrality"),
    SERIOUS("Serious", "grave, serious, focused tone with weight on key nouns"),
    MYSTERIOUS("Mysterious", "low, hushed, enigmatic and psychologically intriguing delivery"),
    DRAMATIC("Dramatic", "heightened theatrical cadence with commanding pauses"),
    SUSPENSEFUL("Suspenseful", "slow, taut, anticipatory suspense building tension"),
    EMOTIONAL("Emotional", "warm, resonant, deeply felt human emotion"),
    CONFIDENT("Confident", "steady, assured, unwavering conviction"),
    AUTHORITATIVE("Authoritative", "imperial, firm, decisive voice of authority"),
    INSPIRATIONAL("Inspirational", "uplifting, purposeful, quietly empowering tone"),
    SAD("Sad", "somber, reflective, gentle melancholy"),
    CALM("Calm", "smooth, unhurried, peaceful clarity"),
    AGGRESSIVE("Aggressive", "sharp, forceful, urgent intensity"),
}

data class VoiceEngineSettings(
    val is48LawsCinematicMode: Boolean = false,
    val voiceVolume: Float = 1.0f,
    val emotionIntensity: Float = 0.75f,
    val pauseDurationMs: Int = 450,
    val pronunciationHint: String = "",
    val naturalSpeechMode: Boolean = true,
    val dramaticDeliveryMode: Boolean = false,
)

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
        get() = VoicePersona.fromStorage(matchedPersonaName)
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
    PODCAST_TALKING_HEAD("Podcast Host", 0xFF9333EA, 0xFFFFFFFF, 0xFF000000, isDarkFramed = true),
    DARK_BOX_EDITION("Dark Box", 0xFFD92B2B, 0xFFF0F0F0, 0xFF000000, isDarkFramed = true),
    DARK_VIRAL_FRAME("Viral Frame", 0xFFE5322D, 0xFFFFFFFF, 0xFF000000, isDarkFramed = true),
    TIKTOK_DARK_EDIT("Dark Edit", 0xFF38BDF8, 0xFFE5322D, 0xFF000000, isDarkFramed = true),
    VECTOR_NOIR_LAWS("Noir Laws", 0xFFEF4444, 0xFFF5D58E, 0xFF07060A, isDarkFramed = true),
    WARM_EXPLAINER("Explainer", 0xFFF59E0B, 0xFFFFFFFF, 0xFF3E1907, isDarkFramed = true),
    POWER_48_LAWS("48 Laws Navy", 0xFFD4AF37, 0xFF93B4E8, 0xFF040812, isDarkFramed = true),
    KINETIC_NEON("Kinetic Neon", 0xFFFF6B4A, 0xFF22D3EE, 0xFF0B0E14),
    EDITORIAL_LUXE("Editorial Luxe", 0xFFFBBF24, 0xFFF8FAFC, 0xFF141218),
    CYBER_WAVE("Cyber Wave", 0xFF38BDF8, 0xFFA855F7, 0xFF080D1A),
    EMERALD_PULSE("Emerald Pulse", 0xFF34D399, 0xFFFBBF24, 0xFF071612),
}

enum class VisualSourceMode(val label: String, val subtitle: String) {
    PRESENTER_VIDEO("Host Video", "Uses your bundled talking-head studio video"),
    AI_ART("AI Art", "Bespoke AI scenes + motion (no clips)"),
    MY_PHOTOS("My Photos", "AI picks best-matching photos from your Vault"),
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

enum class VideoCategory(
    val label: String,
    val shortTag: String,
    val subtitle: String,
    val defaultStyle: VisualStyle,
    val defaultSource: VisualSourceMode,
    val defaultShowCaptions: Boolean,
) {
    DOCUMENTARY(
        label = "Documentary",
        shortTag = "DOC",
        subtitle = "Cinematic storytelling, camera moves & synced voiceover",
        defaultStyle = VisualStyle.POWER_48_LAWS,
        defaultSource = VisualSourceMode.AI_ART,
        defaultShowCaptions = false,
    ),
    ANIMATION(
        label = "2D Animation",
        shortTag = "2D",
        subtitle = "Animated 2D scenes, silhouettes, particles & mind motifs",
        defaultStyle = VisualStyle.CYBER_WAVE,
        defaultSource = VisualSourceMode.MOTION_ONLY,
        defaultShowCaptions = true,
    ),
    ANIMATION_3D(
        label = "3D Animation",
        shortTag = "3D",
        subtitle = "Rotating 3D cubes, holo globe, depth cards & hyper tunnel",
        defaultStyle = VisualStyle.CYBER_WAVE,
        defaultSource = VisualSourceMode.MOTION_ONLY,
        defaultShowCaptions = true,
    ),
    MOTION_GRAPHICS(
        label = "Motion Graphics",
        shortTag = "MGFX",
        subtitle = "Kinetic stats, timelines, concept maps, VS cards & charts",
        defaultStyle = VisualStyle.KINETIC_NEON,
        defaultSource = VisualSourceMode.MOTION_ONLY,
        defaultShowCaptions = true,
    ),
    PSYCHOLOGY_REEL(
        label = "Psychology Reel",
        shortTag = "PSYCH",
        subtitle = "Dark viral box reels with automatic psychological animations",
        defaultStyle = VisualStyle.DARK_BOX_EDITION,
        defaultSource = VisualSourceMode.AI_ART,
        defaultShowCaptions = false,
    ),
    DARK_TIKTOK_EDIT(
        label = "Dark Edit",
        shortTag = "EDIT",
        subtitle = "Black letterbox bars, dark anime art, fast cuts & ice-blue word captions",
        defaultStyle = VisualStyle.TIKTOK_DARK_EDIT,
        defaultSource = VisualSourceMode.AI_ART,
        defaultShowCaptions = true,
    ),
    VECTOR_NOIR_LAWS(
        label = "Noir Vector",
        shortTag = "NOIR",
        subtitle = "48 Laws style animated vector art, gold serif header & red-accent captions",
        defaultStyle = VisualStyle.VECTOR_NOIR_LAWS,
        defaultSource = VisualSourceMode.MOTION_ONLY,
        defaultShowCaptions = true,
    ),
    PODCAST_AVATAR(
        label = "Podcast Host",
        shortTag = "HOST",
        subtitle = "Full-bleed 16:9 YouTube host video (no black bars), looped to match voice length",
        defaultStyle = VisualStyle.PODCAST_TALKING_HEAD,
        defaultSource = VisualSourceMode.PRESENTER_VIDEO,
        defaultShowCaptions = true,
    ),
    WARM_EXPLAINER_REEL(
        label = "Explainer Reel",
        shortTag = "EXPL",
        subtitle = "Warm amber sunburst, vector character, live % bar & gold caption box",
        defaultStyle = VisualStyle.WARM_EXPLAINER,
        defaultSource = VisualSourceMode.MOTION_ONLY,
        defaultShowCaptions = true,
    ),
}

enum class MotionTemplate(val label: String) {
    KINETIC_TYPOGRAPHY("Kinetic Type"),
    LOWER_THIRD_SPLIT("Split Lower-Third"),
    SPOTLIGHT_CARD("Spotlight Card"),
    DATA_PULSE_BARS("Waveform Pulse"),
    CINEMATIC_CAPTION("Cinema Frame"),
    DARK_VIRAL_FRAME("Viral Box"),
    ANIMATED_INFOGRAPHIC("Animated Stat"),
    TIMELINE_REVEAL("Timeline Flow"),
    CHARACTER_SILHOUETTE("2D Animation"),
    MIND_MAP_NODES("Concept Map"),
    SPLIT_COMPARISON("VS Compare"),
    CUBE_CAROUSEL_3D("3D Cube Stage"),
    HOLO_SPHERE_3D("3D Holo Globe"),
    FLOATING_CARDS_3D("3D Depth Cards"),
    TUNNEL_PORTAL_3D("3D Hyper Tunnel"),
}

enum class TransitionType(val label: String) {
    CROSSFADE("Crossfade"),
    SLIDE_LEFT("Slide Wipe"),
    ZOOM_PUSH("Zoom Push"),
    WIPE_UP("Reveal Up"),
}

enum class CameraMovement(val label: String) {
    SLOW_ZOOM_IN("Slow Zoom In"),
    SLOW_ZOOM_OUT("Slow Zoom Out"),
    DOLLY_LEFT("Dolly Left"),
    DOLLY_RIGHT("Dolly Right"),
    PAN_UP("Tilt Up"),
    STATIC_HOLD("Steady Hold"),
}

enum class BackgroundSoundCue(val label: String) {
    DARK_DRONE("Dark Drone"),
    TENSION_PULSE("Tension Pulse"),
    ROYAL_CHAMBER("Royal Chamber"),
    RISING_SWELL("Rising Swell"),
    QUIET_ATMOSPHERE("Quiet Atmosphere"),
}

enum class VoiceLanguageOption(
    val label: String,
    val localeTag: String,
) {
    AUTO("Auto Detect", "auto"),
    BENGALI_BD("বাংলা (BD)", "bn-BD"),
    BENGALI_IN("বাংলা (IN)", "bn-IN"),
    ENGLISH_US("English (US)", "en-US"),
    ENGLISH_GB("English (UK)", "en-GB"),
    HINDI_IN("हिन्दी (Hindi)", "hi-IN"),
    ARABIC("العربية (Arabic)", "ar-EG"),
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
    val visualDescription: String = "",
    val cameraMovement: CameraMovement = CameraMovement.SLOW_ZOOM_IN,
    val backgroundSoundCue: BackgroundSoundCue = BackgroundSoundCue.DARK_DRONE,
    val qcPassed: Boolean = true,
    val narrationEmotion: NarrationEmotion = NarrationEmotion.SERIOUS,
    val photoBeats: List<PhotoBeat> = emptyList(),
)

data class PhotoBeat(
    val phraseText: String,
    val photoLocalPath: String,
    val startFraction: Float,
    val endFraction: Float,
    val cameraMovement: CameraMovement = CameraMovement.SLOW_ZOOM_IN,
    val energyLevel: Int = 5,
    val transitionKind: String = "CROSS_DISSOLVE",
    val reason: String = "",
)

data class VideoProject(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val headerSubtitle: String = "",
    val script: String,
    val creationMode: CreationMode = CreationMode.SCRIPT_TO_MOTION,
    val videoCategory: VideoCategory = VideoCategory.DOCUMENTARY,
    val aspectRatio: AspectRatioOption,
    val visualStyle: VisualStyle,
    val voiceLanguage: VoiceLanguageOption,
    val voicePersona: VoicePersona = VoicePersona.DEEP_CINEMATIC_MALE,
    val speechRate: Float = 0.94f,
    val speechPitch: Float = 0.92f,
    val detectedLocaleTag: String = "en-US",
    val customVoiceAudioPath: String? = null,
    val customVoiceMode: CustomVoiceMode = CustomVoiceMode.MATCH_VOICE_STYLE,
    val showCaptions: Boolean = true,
    val enableAmbientMusic: Boolean = false,
    val directorNotes: String = "",
    val isPower48Theme: Boolean = false,
    val qcSummary: String = "",
    val voiceVolume: Float = 1.0f,
    val scenes: List<SceneItem> = emptyList(),
    val exportedMp4Path: String? = null,
    val createdAtMs: Long = System.currentTimeMillis(),
) {
    /** Enables full-bleed motion + live word-by-word karaoke lyrics overlay for AI Story & My Photos videos. */
    val hasLyricsMode: Boolean
        get() = creationMode == CreationMode.SCRIPT_TO_AI_STORY || directorNotes.startsWith("My Photos")
}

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
    val videoCategory: VideoCategory = VideoCategory.DOCUMENTARY,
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
    val videoCategory: VideoCategory = VideoCategory.DOCUMENTARY,
)

enum class PhotoAnalysisStatus(val label: String) {
    ANALYZING("Analyzing…"),
    READY("AI Ready"),
    FAILED("Needs Retry"),
}

data class VaultPhoto(
    val id: String = UUID.randomUUID().toString(),
    val localPath: String,
    val title: String,
    val caption: String,
    val tags: List<String>,
    val mood: String,
    val width: Int = 0,
    val height: Int = 0,
    val analysisStatus: PhotoAnalysisStatus = PhotoAnalysisStatus.ANALYZING,
    val errorMessage: String? = null,
    val createdAtMs: Long = System.currentTimeMillis(),
) {
    val tagsDisplay: String
        get() = tags.joinToString(", ")

    val orientationLabel: String
        get() = when {
            width <= 0 || height <= 0 -> "photo"
            height > width * 1.15f -> "portrait"
            width > height * 1.15f -> "landscape"
            else -> "square"
        }
}
