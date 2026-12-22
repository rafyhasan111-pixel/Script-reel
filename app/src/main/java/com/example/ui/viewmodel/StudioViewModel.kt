package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.StoryboardGenerator
import com.example.data.local.CustomVoiceStore
import com.example.data.local.ProjectRepository
import com.example.data.local.ScriptReelDatabase
import com.example.data.media.ClipMatcherService
import com.example.data.media.Mp4Exporter
import com.example.data.media.VoiceoverSynthesizer
import com.example.data.model.AspectRatioOption
import com.example.data.model.BackgroundSoundCue
import com.example.data.model.CameraMovement
import com.example.data.model.ClipCandidate
import com.example.data.model.CreationMode
import com.example.data.model.CustomVoiceMode
import com.example.data.model.CustomVoiceProfile
import com.example.data.model.MotionTemplate
import com.example.data.model.NarrationEmotion
import com.example.data.model.PromptPreset
import com.example.data.model.PsychologyAnimationType
import com.example.data.model.SceneItem
import com.example.data.model.SceneVisualType
import com.example.data.model.ScriptPreset
import com.example.data.model.TransitionType
import com.example.data.model.VideoDurationTarget
import com.example.data.model.VideoProject
import com.example.data.model.VisualSourceMode
import com.example.data.model.VisualStyle
import com.example.data.model.VoiceEngineSettings
import com.example.data.model.VoiceLanguageOption
import com.example.data.model.VoicePersona
import com.example.data.model.VoiceToneStyle
import com.example.firebase.readDebugAppCheckToken
import com.google.firebase.FirebaseApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

private const val TAG = "StudioViewModel"
private const val MAX_VOICE_ANALYSIS_BYTES = 10 * 1024 * 1024

sealed interface GenerationState {
    data object Idle : GenerationState
    data class Processing(
        val stepIndex: Int,
        val totalSteps: Int,
        val label: String,
        val progress: Float,
    ) : GenerationState

    data class Ready(val projectId: String) : GenerationState
    data class Error(
        val message: String,
        val debugToken: String? = null,
    ) : GenerationState
}

sealed interface ExportState {
    data object Idle : ExportState
    data class Exporting(val progress: Float, val status: String) : ExportState
    data class Done(val mp4Path: String, val gallerySaved: Boolean = false) : ExportState
    data class Error(val message: String) : ExportState
}

sealed interface ClipSearchState {
    data object Idle : ClipSearchState
    data object Loading : ClipSearchState
    data class Results(val candidates: List<ClipCandidate>) : ClipSearchState
    data class Error(val message: String) : ClipSearchState
}

class StudioViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = ProjectRepository(
        ScriptReelDatabase.getInstance(application).dao()
    )
    private val customVoiceStore = CustomVoiceStore(application)
    private val storyboardGenerator = StoryboardGenerator()
    val clipMatcherService = ClipMatcherService(application)
    val voiceoverSynthesizer = VoiceoverSynthesizer(application)
    private val mp4Exporter = Mp4Exporter(application, clipMatcherService)

    val projects: StateFlow<List<VideoProject>> = repository.observeProjects()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // Studio Mode
    private val _creationMode = MutableStateFlow(CreationMode.PROMPT_TO_VOICE_CLIPS)
    val creationMode: StateFlow<CreationMode> = _creationMode.asStateFlow()

    // Prompt -> Voice & Real Clips state
    private val _promptText = MutableStateFlow("")
    val promptText: StateFlow<String> = _promptText.asStateFlow()

    private val _targetDurationSeconds = MutableStateFlow(0)
    val targetDurationSeconds: StateFlow<Int> = _targetDurationSeconds.asStateFlow()

    private val _voiceToneStyle = MutableStateFlow(VoiceToneStyle.DOCUMENTARY)
    val voiceToneStyle: StateFlow<VoiceToneStyle> = _voiceToneStyle.asStateFlow()

    // Script -> Motion Graphics state
    private val _scriptText = MutableStateFlow("")
    val scriptText: StateFlow<String> = _scriptText.asStateFlow()

    private val _aspectRatio = MutableStateFlow(AspectRatioOption.PORTRAIT_9_16)
    val aspectRatio: StateFlow<AspectRatioOption> = _aspectRatio.asStateFlow()

    private val _visualStyle = MutableStateFlow(VisualStyle.DARK_BOX_EDITION)
    val visualStyle: StateFlow<VisualStyle> = _visualStyle.asStateFlow()

    private val _voiceLanguage = MutableStateFlow(VoiceLanguageOption.AUTO)
    val voiceLanguage: StateFlow<VoiceLanguageOption> = _voiceLanguage.asStateFlow()

    private val _selectedVoicePersona = MutableStateFlow(VoicePersona.DEEP_CINEMATIC_MALE)
    val selectedVoicePersona: StateFlow<VoicePersona> = _selectedVoicePersona.asStateFlow()

    private val _speechRate = MutableStateFlow(0.94f)
    val speechRate: StateFlow<Float> = _speechRate.asStateFlow()

    private val _speechPitch = MutableStateFlow(0.92f)
    val speechPitch: StateFlow<Float> = _speechPitch.asStateFlow()

    private val _voiceEngineSettings = MutableStateFlow(VoiceEngineSettings())
    val voiceEngineSettings: StateFlow<VoiceEngineSettings> = _voiceEngineSettings.asStateFlow()

    // Custom Voice Studio state
    private val _savedCustomVoices = MutableStateFlow<List<CustomVoiceProfile>>(emptyList())
    val savedCustomVoices: StateFlow<List<CustomVoiceProfile>> = _savedCustomVoices.asStateFlow()

    private val _activeCustomVoice = MutableStateFlow<CustomVoiceProfile?>(null)
    val activeCustomVoice: StateFlow<CustomVoiceProfile?> = _activeCustomVoice.asStateFlow()

    private val _customVoiceMode = MutableStateFlow(CustomVoiceMode.MATCH_VOICE_STYLE)
    val customVoiceMode: StateFlow<CustomVoiceMode> = _customVoiceMode.asStateFlow()

    private val _isAnalyzingVoice = MutableStateFlow(false)
    val isAnalyzingVoice: StateFlow<Boolean> = _isAnalyzingVoice.asStateFlow()

    private val _previewingVoiceId = MutableStateFlow<String?>(null)
    val previewingVoiceId: StateFlow<String?> = _previewingVoiceId.asStateFlow()

    private val _voiceFeedbackMessage = MutableStateFlow<String?>(null)
    val voiceFeedbackMessage: StateFlow<String?> = _voiceFeedbackMessage.asStateFlow()

    private val _visualSourceMode = MutableStateFlow(VisualSourceMode.AI_ART)
    val visualSourceMode: StateFlow<VisualSourceMode> = _visualSourceMode.asStateFlow()

    private val _showCaptions = MutableStateFlow(false)
    val showCaptions: StateFlow<Boolean> = _showCaptions.asStateFlow()

    private val _enableAmbientMusic = MutableStateFlow(true)
    val enableAmbientMusic: StateFlow<Boolean> = _enableAmbientMusic.asStateFlow()

    private val _useAiGeneratedVisuals = MutableStateFlow(true)
    val useAiGeneratedVisuals: StateFlow<Boolean> = _useAiGeneratedVisuals.asStateFlow()

    private val _attachedClipUris = MutableStateFlow<List<Uri>>(emptyList())
    val attachedClipUris: StateFlow<List<Uri>> = _attachedClipUris.asStateFlow()

    private val _generationState = MutableStateFlow<GenerationState>(GenerationState.Idle)
    val generationState: StateFlow<GenerationState> = _generationState.asStateFlow()

    private val _exportState = MutableStateFlow<ExportState>(ExportState.Idle)
    val exportState: StateFlow<ExportState> = _exportState.asStateFlow()

    private val _clipSearchState = MutableStateFlow<ClipSearchState>(ClipSearchState.Idle)
    val clipSearchState: StateFlow<ClipSearchState> = _clipSearchState.asStateFlow()

    private val _sceneEditMessage = MutableStateFlow<String?>(null)
    val sceneEditMessage: StateFlow<String?> = _sceneEditMessage.asStateFlow()

    private val _isSceneUpdating = MutableStateFlow(false)
    val isSceneUpdating: StateFlow<Boolean> = _isSceneUpdating.asStateFlow()

    init {
        _savedCustomVoices.value = customVoiceStore.loadProfiles()
    }

    val promptPresets: List<PromptPreset> = listOf(
        PromptPreset(
            label = "Be Clever (BN)",
            languageHint = VoiceLanguageOption.BENGALI_BD,
            tone = VoiceToneStyle.DOCUMENTARY,
            duration = VideoDurationTarget.AUTO_SCRIPT,
            ratio = AspectRatioOption.PORTRAIT_9_16,
            prompt = "কেউ তোমাকে বারবার বোকা বললে সাইকোলজিক্যাল লেবেলিং ইফেক্ট কীভাবে কাজ করে এবং কীভাবে চালাক হয়ে নিজের আত্মবিশ্বাস ধরে রাখবে",
            style = VisualStyle.DARK_BOX_EDITION,
            visualSource = VisualSourceMode.AI_ART,
            preferredPersona = VoicePersona.DARK_MYSTERIOUS_MALE,
            showCaptions = false,
            enableAmbientMusic = true,
        ),
        PromptPreset(
            label = "The Laws 7/48",
            languageHint = VoiceLanguageOption.BENGALI_BD,
            tone = VoiceToneStyle.DOCUMENTARY,
            duration = VideoDurationTarget.AUTO_SCRIPT,
            ratio = AspectRatioOption.PORTRAIT_9_16,
            prompt = "The 48 Laws of Power এর Law 7: অন্যকে দিয়ে কাজ করিয়ে নাও কিন্তু ক্রেডিট সবসময় নিজের রাখো — একটি ডার্ক সিনেম্যাটিক বাংলা ভিডিও",
            style = VisualStyle.POWER_48_LAWS,
            visualSource = VisualSourceMode.AI_ART,
            preferredPersona = VoicePersona.DEEP_CINEMATIC_MALE,
            showCaptions = false,
            enableAmbientMusic = true,
        ),
        PromptPreset(
            label = "মহাকাশ রহস্য (BN)",
            languageHint = VoiceLanguageOption.BENGALI_BD,
            tone = VoiceToneStyle.DOCUMENTARY,
            duration = VideoDurationTarget.AUTO_SCRIPT,
            ratio = AspectRatioOption.PORTRAIT_9_16,
            prompt = "মহাকাশের ব্ল্যাক হোল এবং নক্ষত্রের জন্ম নিয়ে একটি রোমাঞ্চকর ডকুমেন্টারি ভিডিও তৈরি করো",
            style = VisualStyle.DARK_VIRAL_FRAME,
            visualSource = VisualSourceMode.AI_ART,
            preferredPersona = VoicePersona.DEEP_CINEMATIC_MALE,
            showCaptions = true,
            enableAmbientMusic = true,
        ),
        PromptPreset(
            label = "Ocean Mysteries",
            languageHint = VoiceLanguageOption.ENGLISH_US,
            tone = VoiceToneStyle.DOCUMENTARY,
            duration = VideoDurationTarget.AUTO_SCRIPT,
            ratio = AspectRatioOption.LANDSCAPE_16_9,
            prompt = "Explore the hidden wonders of the deep ocean, glowing sea creatures, and underwater coral reefs",
            style = VisualStyle.CYBER_WAVE,
            visualSource = VisualSourceMode.AI_ART,
            showCaptions = true,
            enableAmbientMusic = true,
        ),
        PromptPreset(
            label = "বর্ষার শহর (BN)",
            languageHint = VoiceLanguageOption.BENGALI_BD,
            tone = VoiceToneStyle.CALM,
            duration = VideoDurationTarget.AUTO_SCRIPT,
            ratio = AspectRatioOption.PORTRAIT_9_16,
            prompt = "বর্ষার বিকেলে শহরের বৃষ্টি, মেঘলা আকাশ আর শান্ত প্রকৃতির ওপর একটি আবেগপূর্ণ ভিডিও",
            style = VisualStyle.EDITORIAL_LUXE,
            visualSource = VisualSourceMode.AI_ART,
            showCaptions = true,
            enableAmbientMusic = true,
        ),
    )

    val presets: List<ScriptPreset> = listOf(
        ScriptPreset(
            label = "সাইকোলজি (Dark Box)",
            languageHint = VoiceLanguageOption.BENGALI_BD,
            style = VisualStyle.DARK_BOX_EDITION,
            ratio = AspectRatioOption.PORTRAIT_9_16,
            visualSource = VisualSourceMode.AI_ART,
            preferredPersona = VoicePersona.DARK_MYSTERIOUS_MALE,
            showCaptions = false,
            enableAmbientMusic = true,
            script = "কেউ তোমাকে বোকা বলেছে, আর তুমি সত্যিই নিজেকে বোকা ভাবতে শুরু করেছো? তাহলে সাবধান! কারণ তোমার সঙ্গে একটা সাইকোলজিক্যাল গেম খেলা হচ্ছে। সাইকোলজিতে একে বলা হয় লেবেলিং ইফেক্ট। মনে রেখো, কেউ তোমাকে কী নামে ডাকছে সেটাই তোমার পরিচয় নয়।",
        ),
        ScriptPreset(
            label = "The Laws 7/48",
            languageHint = VoiceLanguageOption.BENGALI_BD,
            style = VisualStyle.POWER_48_LAWS,
            ratio = AspectRatioOption.PORTRAIT_9_16,
            visualSource = VisualSourceMode.AI_ART,
            preferredPersona = VoicePersona.DEEP_CINEMATIC_MALE,
            showCaptions = false,
            enableAmbientMusic = true,
            script = "ভাবো এটা কেমন হবে যে কাজ অন্য মানুষ করবে, নাম টাকা পাওয়ার সবকিছুই তোমার হবে। এটাই হলো ল নাম্বার সেভেন। তুমি একটু লক্ষ্য করলেই দেখতে পারবে, একা মানুষ কোনোদিনও জিনিয়াস হতে পারে না। জিনিয়াস তো সেই যে অন্যের স্কিল আর ট্যালেন্টকে নিজের করে ব্যবহার করতে জানে।",
        ),
        ScriptPreset(
            label = "বাংলা মোটিভেশন",
            languageHint = VoiceLanguageOption.BENGALI_BD,
            style = VisualStyle.KINETIC_NEON,
            ratio = AspectRatioOption.PORTRAIT_9_16,
            script = "সফলতা একদিনে আসে না, কিন্তু প্রতিদিন ছোট ছোট পদক্ষেপে তৈরি হয়। আজ থেকেই শুরু করুন আপনার স্বপ্নের প্রজেক্ট। নতুন কিছু শিখুন, ভুল থেকে এগিয়ে যান, আর নিজের ওপর বিশ্বাস রাখুন। সময়ই একদিন আপনার পরিশ্রমের গল্প বলবে।",
        ),
        ScriptPreset(
            label = "AI Future (EN)",
            languageHint = VoiceLanguageOption.ENGLISH_US,
            style = VisualStyle.CYBER_WAVE,
            ratio = AspectRatioOption.PORTRAIT_9_16,
            script = "Every great idea starts with a single sentence. Today, creators are turning raw scripts into kinetic stories in seconds. Dynamic motion graphics bring bold words to life, matched clips set the mood, and clear voiceover connects with every viewer.",
        ),
    )

    fun setCreationMode(mode: CreationMode) {
        _creationMode.value = mode
        if (_generationState.value is GenerationState.Error) {
            _generationState.value = GenerationState.Idle
        }
    }

    fun updatePromptText(value: String) {
        _promptText.value = value
    }

    fun setDurationTarget(target: VideoDurationTarget) {
        _targetDurationSeconds.value = target.targetSeconds
    }

    fun setCustomDurationSeconds(seconds: Int) {
        _targetDurationSeconds.value = seconds.coerceIn(15, 300)
    }

    fun setVoiceToneStyle(tone: VoiceToneStyle) {
        _voiceToneStyle.value = tone
    }

    fun applyPromptPreset(preset: PromptPreset) {
        _promptText.value = preset.prompt
        _voiceLanguage.value = preset.languageHint
        _voiceToneStyle.value = preset.tone
        _targetDurationSeconds.value = preset.duration.targetSeconds
        _aspectRatio.value = preset.ratio
        _visualStyle.value = preset.style
        _visualSourceMode.value = preset.visualSource
        _useAiGeneratedVisuals.value = preset.visualSource != VisualSourceMode.REAL_CLIPS
        _showCaptions.value = preset.showCaptions
        _enableAmbientMusic.value = preset.enableAmbientMusic
        preset.preferredPersona?.let { persona ->
            if (_activeCustomVoice.value == null) {
                _selectedVoicePersona.value = persona
                _speechRate.value = persona.defaultRate
                _speechPitch.value = persona.defaultPitch
            }
        }
    }

    fun updateScriptText(value: String) {
        _scriptText.value = value
    }

    fun applyPreset(preset: ScriptPreset) {
        _scriptText.value = preset.script
        _voiceLanguage.value = preset.languageHint
        _visualStyle.value = preset.style
        _aspectRatio.value = preset.ratio
        _visualSourceMode.value = preset.visualSource
        _useAiGeneratedVisuals.value = preset.visualSource != VisualSourceMode.REAL_CLIPS
        _showCaptions.value = preset.showCaptions
        _enableAmbientMusic.value = preset.enableAmbientMusic
        preset.preferredPersona?.let { persona ->
            if (_activeCustomVoice.value == null) {
                _selectedVoicePersona.value = persona
                _speechRate.value = persona.defaultRate
                _speechPitch.value = persona.defaultPitch
            }
        }
    }

    fun setAspectRatio(ratio: AspectRatioOption) {
        _aspectRatio.value = ratio
    }

    fun setVisualStyle(style: VisualStyle) {
        _visualStyle.value = style
        if (style.isDarkFramed) {
            _showCaptions.value = false
            _enableAmbientMusic.value = true
            _visualSourceMode.value = VisualSourceMode.AI_ART
            _useAiGeneratedVisuals.value = true
            if (_activeCustomVoice.value == null) {
                val suggested = if (style == VisualStyle.DARK_BOX_EDITION) {
                    VoicePersona.DARK_MYSTERIOUS_MALE
                } else {
                    VoicePersona.DEEP_CINEMATIC_MALE
                }
                _selectedVoicePersona.value = suggested
                _speechRate.value = suggested.defaultRate
                _speechPitch.value = suggested.defaultPitch
            }
        } else {
            _showCaptions.value = true
        }
    }

    fun setVisualSourceMode(mode: VisualSourceMode) {
        _visualSourceMode.value = mode
        _useAiGeneratedVisuals.value = mode != VisualSourceMode.REAL_CLIPS
    }

    fun setShowCaptions(show: Boolean) {
        _showCaptions.value = show
    }

    fun setEnableAmbientMusic(enabled: Boolean) {
        _enableAmbientMusic.value = enabled
    }

    fun setVoiceLanguage(lang: VoiceLanguageOption) {
        _voiceLanguage.value = lang
    }

    fun set48LawsCinematicMode(enabled: Boolean) {
        _voiceEngineSettings.value = _voiceEngineSettings.value.copy(
            is48LawsCinematicMode = enabled,
            emotionIntensity = if (enabled) 0.90f else 0.72f,
            pauseDurationMs = if (enabled) 650 else 420,
            naturalSpeechMode = true,
            dramaticDeliveryMode = enabled,
        )
        if (enabled) {
            if (_activeCustomVoice.value == null &&
                _selectedVoicePersona.value != VoicePersona.DEEP_CINEMATIC_MALE &&
                _selectedVoicePersona.value != VoicePersona.DARK_MYSTERIOUS_MALE
            ) {
                _selectedVoicePersona.value = VoicePersona.DEEP_CINEMATIC_MALE
            }
            _speechRate.value = 0.90f
            _speechPitch.value = 0.88f
            _voiceToneStyle.value = VoiceToneStyle.DOCUMENTARY
            _enableAmbientMusic.value = true
            _visualStyle.value = VisualStyle.POWER_48_LAWS
            _voiceFeedbackMessage.value = "48 Laws Cinematic Mode active: deep dark narration, dramatic pauses & orchestral ambience."
        }
    }

    fun setVoiceVolume(volume: Float) {
        _voiceEngineSettings.value = _voiceEngineSettings.value.copy(
            voiceVolume = volume.coerceIn(0.4f, 1.4f)
        )
    }

    fun setEmotionIntensity(intensity: Float) {
        _voiceEngineSettings.value = _voiceEngineSettings.value.copy(
            emotionIntensity = intensity.coerceIn(0.1f, 1.0f)
        )
    }

    fun setPauseDurationMs(ms: Int) {
        _voiceEngineSettings.value = _voiceEngineSettings.value.copy(
            pauseDurationMs = ms.coerceIn(150, 1200)
        )
    }

    fun setPronunciationHint(hint: String) {
        _voiceEngineSettings.value = _voiceEngineSettings.value.copy(
            pronunciationHint = hint.take(240)
        )
    }

    fun setNaturalSpeechMode(enabled: Boolean) {
        _voiceEngineSettings.value = _voiceEngineSettings.value.copy(
            naturalSpeechMode = enabled
        )
    }

    fun setDramaticDeliveryMode(enabled: Boolean) {
        _voiceEngineSettings.value = _voiceEngineSettings.value.copy(
            dramaticDeliveryMode = enabled
        )
    }

    fun recommendedVoicesForCurrentInput(): List<VoicePersona> {
        val text = if (_creationMode.value == CreationMode.PROMPT_TO_VOICE_CLIPS) {
            _promptText.value
        } else {
            _scriptText.value
        }
        val settings = _voiceEngineSettings.value
        val isPower48 = settings.is48LawsCinematicMode ||
            _visualStyle.value == VisualStyle.POWER_48_LAWS ||
            StoryboardGenerator.detectPower48Laws(text)
        return when {
            isPower48 -> listOf(VoicePersona.DEEP_CINEMATIC_MALE, VoicePersona.DARK_MYSTERIOUS_MALE)
            _voiceLanguage.value == VoiceLanguageOption.ENGLISH_GB ->
                listOf(VoicePersona.BRITISH_DOCUMENTARY_MALE, VoicePersona.BRITISH_DOCUMENTARY_FEMALE)
            _voiceLanguage.value == VoiceLanguageOption.ENGLISH_US ->
                listOf(VoicePersona.DEEP_CINEMATIC_MALE, VoicePersona.AMERICAN_DOCUMENTARY_MALE)
            _voiceToneStyle.value == VoiceToneStyle.CALM ->
                listOf(VoicePersona.CALM_NARRATOR_MALE, VoicePersona.CALM_NARRATOR_FEMALE)
            else -> listOf(VoicePersona.DEEP_CINEMATIC_MALE, VoicePersona.DARK_MYSTERIOUS_MALE)
        }
    }

    fun selectVoicePersona(persona: VoicePersona) {
        _selectedVoicePersona.value = persona
        _activeCustomVoice.value = null
        _speechRate.value = persona.defaultRate
        _speechPitch.value = persona.defaultPitch
    }

    fun stopVoicePreview() {
        voiceoverSynthesizer.stopAudioPreview()
        _previewingVoiceId.value = null
    }

    fun previewVoice(persona: VoicePersona, previewLocaleOverride: String? = null) {
        if (_previewingVoiceId.value == persona.name) {
            stopVoicePreview()
            return
        }
        viewModelScope.launch {
            _previewingVoiceId.value = persona.name
            try {
                val settings = _voiceEngineSettings.value
                val localeTag = previewLocaleOverride ?: if (_voiceLanguage.value == VoiceLanguageOption.AUTO) {
                    persona.accentHint.ifBlank { "bn-BD" }
                } else {
                    _voiceLanguage.value.localeTag
                }
                val usedAiVoice = voiceoverSynthesizer.previewPersonaVoice(
                    persona = persona,
                    localeTag = localeTag,
                    speechRate = if (persona == _selectedVoicePersona.value) _speechRate.value else persona.defaultRate,
                    speechPitch = if (persona == _selectedVoicePersona.value) _speechPitch.value else persona.defaultPitch,
                    engineSettings = settings,
                    emotion = if (settings.is48LawsCinematicMode) NarrationEmotion.MYSTERIOUS else NarrationEmotion.SERIOUS,
                )
                val langLabel = when {
                    localeTag.startsWith("bn-IN", ignoreCase = true) -> "বাংলা (IN)"
                    localeTag.startsWith("bn", ignoreCase = true) -> "বাংলা (BD)"
                    localeTag.startsWith("en-GB", ignoreCase = true) -> "English (UK)"
                    localeTag.startsWith("hi", ignoreCase = true) -> "Hindi"
                    localeTag.startsWith("ar", ignoreCase = true) -> "Arabic"
                    else -> "English (US)"
                }
                _voiceFeedbackMessage.value = if (usedAiVoice) {
                    "${persona.displayName} • Real AI (${persona.geminiVoiceName}) • $langLabel"
                } else {
                    "${persona.displayName} • Device TTS fallback ($langLabel)"
                }
            } finally {
                _previewingVoiceId.value = null
            }
        }
    }

    fun setCustomVoiceMode(mode: CustomVoiceMode) {
        _customVoiceMode.value = mode
        _activeCustomVoice.value?.let { current ->
            val updated = current.copy(mode = mode)
            _activeCustomVoice.value = updated
            val newList = _savedCustomVoices.value.map { if (it.id == updated.id) updated else it }
            _savedCustomVoices.value = newList
            customVoiceStore.saveProfiles(newList)
        }
    }

    fun importCustomVoiceUri(uri: Uri, mode: CustomVoiceMode) {
        viewModelScope.launch {
            _isAnalyzingVoice.value = true
            _voiceFeedbackMessage.value = null
            val copied = withContext(Dispatchers.IO) {
                customVoiceStore.copyAudioUriToStorage(uri)
            }
            if (copied == null) {
                _isAnalyzingVoice.value = false
                _voiceFeedbackMessage.value = "Could not read selected audio file. Please pick an MP3, M4A, or WAV file."
                return@launch
            }
            val (file, label) = copied
            processAndSaveCustomVoice(file, label, mode)
        }
    }

    fun addRecordedCustomVoice(file: File, mode: CustomVoiceMode) {
        viewModelScope.launch {
            _isAnalyzingVoice.value = true
            _voiceFeedbackMessage.value = null
            val name = "My Voice #${_savedCustomVoices.value.size + 1}"
            processAndSaveCustomVoice(file, name, mode)
        }
    }

    private suspend fun processAndSaveCustomVoice(
        file: File,
        label: String,
        mode: CustomVoiceMode,
    ) {
        try {
            val durationMs = withContext(Dispatchers.IO) {
                VoiceoverSynthesizer.readAudioDurationMs(file)
            }
            var matchedPersona = _selectedVoicePersona.value
            var matchedRate = _speechRate.value
            var matchedPitch = _speechPitch.value
            var summary = "Custom recorded narration"
            var styleHint = matchedPersona.stylePromptHint

            if (mode == CustomVoiceMode.MATCH_VOICE_STYLE) {
                val readyError = verifyFirebaseReady()
                if (readyError == null) {
                    val analysis = runCatching {
                        val bytes = withContext(Dispatchers.IO) {
                            file.inputStream().use { input ->
                                val maxRead = minOf(file.length(), MAX_VOICE_ANALYSIS_BYTES.toLong()).toInt()
                                val buf = ByteArray(maxRead)
                                var offset = 0
                                while (offset < maxRead) {
                                    val r = input.read(buf, offset, maxRead - offset)
                                    if (r <= 0) break
                                    offset += r
                                }
                                if (offset == buf.size) buf else buf.copyOf(offset)
                            }
                        }
                        val mime = audioMimeForExtension(file.extension)
                        storyboardGenerator.analyzeCustomVoiceSample(bytes, mime)
                    }.getOrNull()

                    if (analysis != null) {
                        matchedPersona = analysis.matchedPersona
                        matchedRate = analysis.speechRate
                        matchedPitch = analysis.speechPitch
                        summary = analysis.styleSummary
                        styleHint = analysis.stylePromptHint
                    } else {
                        summary = "Saved sample • Using ${matchedPersona.displayName} style"
                    }
                }
            } else {
                summary = "Full recording (${(durationMs / 1000L).coerceAtLeast(1L)}s)"
            }

            val profile = CustomVoiceProfile(
                name = label,
                audioPath = file.absolutePath,
                mode = mode,
                matchedPersonaName = matchedPersona.name,
                matchedRate = matchedRate,
                matchedPitch = matchedPitch,
                styleSummary = summary,
                stylePromptHint = styleHint,
                durationMs = durationMs,
            )

            val updatedList = listOf(profile) + _savedCustomVoices.value
            _savedCustomVoices.value = updatedList
            customVoiceStore.saveProfiles(updatedList)
            _activeCustomVoice.value = profile
            _customVoiceMode.value = mode

            if (mode == CustomVoiceMode.MATCH_VOICE_STYLE) {
                _selectedVoicePersona.value = matchedPersona
                _speechRate.value = matchedRate
                _speechPitch.value = matchedPitch
                _voiceFeedbackMessage.value = "Voice matched to ${matchedPersona.displayName} ($summary)."
            } else {
                _voiceFeedbackMessage.value = "Ready! Your full recording (${(durationMs / 1000L).coerceAtLeast(1L)}s) will narrate the video."
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed saving custom voice", e)
            _voiceFeedbackMessage.value = e.localizedMessage ?: "Failed to process custom voice."
        } finally {
            _isAnalyzingVoice.value = false
        }
    }

    fun selectCustomVoice(profile: CustomVoiceProfile?) {
        _activeCustomVoice.value = profile
        if (profile != null) {
            _customVoiceMode.value = profile.mode
            if (profile.mode == CustomVoiceMode.MATCH_VOICE_STYLE) {
                _selectedVoicePersona.value = profile.matchedPersona
                _speechRate.value = profile.matchedRate
                _speechPitch.value = profile.matchedPitch
            }
        }
    }

    fun previewCustomVoice(profile: CustomVoiceProfile, previewLocaleOverride: String? = null) {
        if (_previewingVoiceId.value == profile.id) {
            stopVoicePreview()
            return
        }
        viewModelScope.launch {
            _previewingVoiceId.value = profile.id
            try {
                val settings = _voiceEngineSettings.value
                if (profile.mode == CustomVoiceMode.DIRECT_NARRATION) {
                    voiceoverSynthesizer.playAudioFile(File(profile.audioPath), settings.voiceVolume)
                } else {
                    val localeTag = previewLocaleOverride ?: if (_voiceLanguage.value == VoiceLanguageOption.AUTO) {
                        "bn-BD"
                    } else {
                        _voiceLanguage.value.localeTag
                    }
                    voiceoverSynthesizer.previewPersonaVoice(
                        persona = profile.matchedPersona,
                        localeTag = localeTag,
                        speechRate = profile.matchedRate,
                        speechPitch = profile.matchedPitch,
                        styleDirection = profile.stylePromptHint,
                        engineSettings = settings,
                        emotion = if (settings.is48LawsCinematicMode) NarrationEmotion.MYSTERIOUS else NarrationEmotion.SERIOUS,
                    )
                }
            } finally {
                _previewingVoiceId.value = null
            }
        }
    }

    fun deleteCustomVoice(profile: CustomVoiceProfile) {
        customVoiceStore.deleteProfileFile(profile)
        val updated = _savedCustomVoices.value.filterNot { it.id == profile.id }
        _savedCustomVoices.value = updated
        customVoiceStore.saveProfiles(updated)
        if (_activeCustomVoice.value?.id == profile.id) {
            _activeCustomVoice.value = null
        }
    }

    fun clearVoiceFeedback() {
        _voiceFeedbackMessage.value = null
    }

    fun setSpeechRate(rate: Float) {
        _speechRate.value = rate
    }

    fun setSpeechPitch(pitch: Float) {
        _speechPitch.value = pitch
    }

    fun setUseAiGeneratedVisuals(enabled: Boolean) {
        _useAiGeneratedVisuals.value = enabled
    }

    fun addAttachedClips(uris: List<Uri>) {
        _attachedClipUris.value = (_attachedClipUris.value + uris).distinct().take(12)
    }

    fun removeAttachedClip(uri: Uri) {
        _attachedClipUris.value = _attachedClipUris.value.filterNot { it == uri }
    }

    fun resetGenerationState() {
        _generationState.value = GenerationState.Idle
    }

    fun resetExportState() {
        _exportState.value = ExportState.Idle
    }

    fun clearSceneEditMessage() {
        _sceneEditMessage.value = null
    }

    fun observeProject(projectId: String) = repository.observeProject(projectId)

    private fun verifyFirebaseReady(): String? {
        val ctx = getApplication<Application>()
        if (FirebaseApp.getApps(ctx).isEmpty()) {
            runCatching { FirebaseApp.initializeApp(ctx) }
        }
        return if (FirebaseApp.getApps(ctx).isEmpty()) {
            "Firebase is not configured in this APK build (app/google-services.json was missing when compiled). " +
                "Please ensure app/google-services.json is present in your repository before building the APK."
        } else {
            null
        }
    }

    private fun buildGenerationError(e: Exception, fallback: String): GenerationState.Error {
        val rawMsg = e.localizedMessage ?: fallback
        val isAppCheckError = rawMsg.contains("App Check", ignoreCase = true) ||
            rawMsg.contains("token is invalid", ignoreCase = true)
        if (isAppCheckError) {
            val token = readDebugAppCheckToken(getApplication())
            if (!token.isNullOrBlank()) {
                return GenerationState.Error(
                    message = "This debug APK's App Check token is not registered in Firebase Console yet. " +
                        "Tap Copy Token below, then add it under Firebase Console → App Check → Apps → ScriptReel → Manage debug tokens.",
                    debugToken = token,
                )
            }
        }
        return GenerationState.Error(rawMsg)
    }

    private fun audioMimeForExtension(ext: String): String = when (ext.lowercase()) {
        "mp3" -> "audio/mp3"
        "wav" -> "audio/wav"
        "ogg", "opus" -> "audio/ogg"
        "flac" -> "audio/flac"
        "aac" -> "audio/aac"
        else -> "audio/mp4"
    }

    private fun distributeDurationAcrossScenes(scenes: List<SceneItem>, totalDurationMs: Long): List<SceneItem> {
        if (scenes.isEmpty() || totalDurationMs <= 0L) return scenes
        val weights = scenes.map { scene ->
            scene.narrationText.trim().split(Regex("\\s+")).count { it.isNotBlank() }.coerceAtLeast(3).toFloat()
        }
        val weightSum = weights.sum().coerceAtLeast(1f)
        var allocated = 0L
        return scenes.mapIndexed { idx, scene ->
            val dur = if (idx == scenes.lastIndex) {
                (totalDurationMs - allocated).coerceAtLeast(1800L)
            } else {
                ((totalDurationMs * (weights[idx] / weightSum)).toLong()).coerceAtLeast(1800L)
            }
            allocated += dur
            scene.copy(durationMs = dur, voiceoverWavPath = null)
        }
    }

    private suspend fun fetchVerifiedClip(
        projectId: String,
        scene: SceneItem,
        excludeUrls: MutableSet<String>?,
    ): SceneItem {
        val candidates = clipMatcherService.searchMatchingClips(
            query = scene.clipSearchQuery,
            fallbackQuery = scene.fallbackClipQuery,
            excludeUrls = excludeUrls ?: emptySet(),
            limit = 10,
        )
        val ordered = if (excludeUrls != null) {
            candidates.filter { it.mediaUrl !in excludeUrls }.ifEmpty { candidates }
        } else {
            candidates
        }

        // Try up to 3 top candidates and verify each actually decodes frames before accepting
        for (candidate in ordered.take(3)) {
            val cachedFile = clipMatcherService.downloadClipAsset(projectId, scene.id, candidate)
            if (cachedFile != null) {
                excludeUrls?.add(candidate.mediaUrl)
                return scene.copy(
                    clipLocalPath = cachedFile.absolutePath,
                    clipThumbnailUrl = candidate.thumbnailUrl,
                    clipIsVideo = cachedFile.extension.lowercase() in listOf("mp4", "webm"),
                )
            }
        }
        return scene
    }

    private suspend fun resolveVisualForScene(
        projectId: String,
        scene: SceneItem,
        visualStyle: VisualStyle,
        aspectRatio: AspectRatioOption,
        visualSource: VisualSourceMode,
        excludeUrls: MutableSet<String>,
    ): SceneItem {
        // Pure Motion / No-Clips mode: instant kinetic dark cinema graphics synced to voiceover
        if (visualSource == VisualSourceMode.MOTION_ONLY) {
            return scene.copy(
                clipLocalPath = null,
                clipThumbnailUrl = null,
                clipIsVideo = false,
                recommendedVisualType = SceneVisualType.AI_ART,
                visualReason = "Pure animated motion graphics (no clips)",
            )
        }

        val wantAiArt = when (visualSource) {
            VisualSourceMode.AI_ART -> true
            VisualSourceMode.REAL_CLIPS -> false
            VisualSourceMode.SMART_MIX -> scene.recommendedVisualType == SceneVisualType.AI_ART
            VisualSourceMode.MOTION_ONLY -> true
        }

        if (wantAiArt) {
            // Try bespoke AI artwork (with 1 clean retry) — never pull ugly random stock clips in AI_ART mode
            repeat(2) {
                val bmp = runCatching {
                    storyboardGenerator.generateSceneArtwork(
                        prompt = scene.aiImagePrompt,
                        aspectRatio = aspectRatio,
                        visualStyle = visualStyle,
                        beatRole = scene.beatRole,
                    )
                }.getOrNull()
                if (bmp != null) {
                    val saved = clipMatcherService.saveBitmapToSceneClip(projectId, scene.id, bmp)
                    return scene.copy(
                        clipLocalPath = saved.absolutePath,
                        clipIsVideo = false,
                        recommendedVisualType = SceneVisualType.AI_ART,
                    )
                }
            }
            // In AI_ART mode, keep clip-free animated cinema motion canvas rather than random stock clips
            if (visualSource == VisualSourceMode.AI_ART) {
                return scene.copy(
                    clipLocalPath = null,
                    clipThumbnailUrl = null,
                    clipIsVideo = false,
                    recommendedVisualType = SceneVisualType.AI_ART,
                    visualReason = "Animated motion scene (AI art unavailable)",
                )
            }
            // Only SMART_MIX falls back to web clips when explicitly selected
            return fetchVerifiedClip(projectId, scene, excludeUrls)
        } else {
            val matched = fetchVerifiedClip(projectId, scene, excludeUrls)
            if (!matched.clipLocalPath.isNullOrBlank()) {
                return matched.copy(recommendedVisualType = SceneVisualType.REAL_CLIP)
            }
            // Upgrade to bespoke AI art when no real stock clip fits cleanly
            if (visualSource == VisualSourceMode.SMART_MIX) {
                val bmp = runCatching {
                    storyboardGenerator.generateSceneArtwork(
                        prompt = scene.aiImagePrompt,
                        aspectRatio = aspectRatio,
                        visualStyle = visualStyle,
                        beatRole = scene.beatRole,
                    )
                }.getOrNull()
                if (bmp != null) {
                    val saved = clipMatcherService.saveBitmapToSceneClip(projectId, scene.id, bmp)
                    return scene.copy(
                        clipLocalPath = saved.absolutePath,
                        clipIsVideo = false,
                        recommendedVisualType = SceneVisualType.AI_ART,
                        visualReason = "Upgraded to AI Art (no ideal stock clip)",
                    )
                }
            }
            return matched
        }
    }

    fun generateCurrentMode() {
        when (_creationMode.value) {
            CreationMode.SCRIPT_TO_MOTION -> generateVideoProject()
            CreationMode.PROMPT_TO_VOICE_CLIPS -> generateFromPromptVoiceAndClips()
        }
    }

    private fun generateFromPromptVoiceAndClips() {
        val rawPrompt = _promptText.value.trim()
        if (rawPrompt.length < 4) {
            _generationState.value = GenerationState.Error("Please enter a prompt or topic idea to generate the voice & clips.")
            return
        }

        verifyFirebaseReady()?.let { configError ->
            _generationState.value = GenerationState.Error(configError)
            return
        }

        val chosenRatio = _aspectRatio.value
        val chosenStyle = _visualStyle.value
        val chosenVisualSource = _visualSourceMode.value
        val chosenShowCaptions = _showCaptions.value
        val chosenAmbient = _enableAmbientMusic.value
        val chosenVoice = _voiceLanguage.value
        val chosenRate = _speechRate.value
        val chosenPitch = _speechPitch.value
        val chosenEngineSettings = _voiceEngineSettings.value
        val targetSeconds = _targetDurationSeconds.value
        val chosenTone = _voiceToneStyle.value
        val userClips = _attachedClipUris.value
        val customVoice = _activeCustomVoice.value
        val activeMode = _customVoiceMode.value
        val useDirectNarration = customVoice != null &&
            activeMode == CustomVoiceMode.DIRECT_NARRATION &&
            File(customVoice.audioPath).exists()
        val activePersona = if (customVoice?.mode == CustomVoiceMode.MATCH_VOICE_STYLE) {
            customVoice.matchedPersona
        } else {
            _selectedVoicePersona.value
        }
        val styleDirection = if (customVoice?.mode == CustomVoiceMode.MATCH_VOICE_STYLE) {
            customVoice.stylePromptHint
        } else {
            "${activePersona.stylePromptHint}, ${chosenTone.instruction}"
        }

        viewModelScope.launch {
            try {
                _generationState.value = GenerationState.Processing(
                    stepIndex = 1,
                    totalSteps = 4,
                    label = if (targetSeconds <= 0) {
                        "Writing natural-length script from your topic…"
                    } else {
                        "Writing ~${targetSeconds}s voice narration from your prompt…"
                    },
                    progress = 0.16f,
                )

                val plan = storyboardGenerator.generateVoiceDrivenStoryboard(
                    topicPrompt = rawPrompt,
                    targetSeconds = targetSeconds,
                    toneStyle = chosenTone,
                    aspectRatio = chosenRatio,
                    visualStyle = chosenStyle,
                    voiceLanguage = chosenVoice,
                )

                val projectId = UUID.randomUUID().toString()

                val voicedScenes = if (useDirectNarration && customVoice != null) {
                    val customDurationMs = withContext(Dispatchers.IO) {
                        VoiceoverSynthesizer.readAudioDurationMs(File(customVoice.audioPath))
                            .coerceAtLeast(if (targetSeconds > 0) targetSeconds * 1000L else 4000L)
                    }
                    _generationState.value = GenerationState.Processing(
                        stepIndex = 2,
                        totalSteps = 4,
                        label = "Syncing scenes to your recorded voice (${customDurationMs / 1000L}s)…",
                        progress = 0.50f,
                    )
                    distributeDurationAcrossScenes(plan.scenes, customDurationMs)
                } else {
                    _generationState.value = GenerationState.Processing(
                        stepIndex = 2,
                        totalSteps = 4,
                        label = "Creating ${activePersona.displayName} AI voiceover (${plan.scenes.size} segments)…",
                        progress = 0.42f,
                    )
                    mutableListOf<SceneItem>().apply {
                        for ((idx, scene) in plan.scenes.withIndex()) {
                            val pct = 0.25f + 0.30f * ((idx + 1).toFloat() / plan.scenes.size)
                            _generationState.value = GenerationState.Processing(
                                stepIndex = 2,
                                totalSteps = 4,
                                label = "Voicing segment ${idx + 1} of ${plan.scenes.size} (${activePersona.displayName})…",
                                progress = pct,
                            )
                            val effectiveEngine = chosenEngineSettings.copy(
                                is48LawsCinematicMode = chosenEngineSettings.is48LawsCinematicMode || plan.isPower48Theme,
                            )
                            val audio = voiceoverSynthesizer.synthesizeSceneVoiceover(
                                projectId = projectId,
                                sceneId = scene.id,
                                text = scene.narrationText,
                                localeTag = plan.detectedLocaleTag,
                                speechRate = chosenRate,
                                speechPitch = chosenPitch,
                                fallbackDurationMs = scene.durationMs,
                                persona = activePersona,
                                styleDirection = styleDirection,
                                emotion = scene.narrationEmotion,
                                engineSettings = effectiveEngine,
                            )
                            add(
                                scene.copy(
                                    voiceoverWavPath = audio.wavFile?.absolutePath,
                                    durationMs = audio.durationMs,
                                )
                            )
                        }
                    }
                }

                _generationState.value = GenerationState.Processing(
                    stepIndex = 3,
                    totalSteps = 4,
                    label = "Finding & verifying real video clips for each beat…",
                    progress = 0.72f,
                )

                val effectiveStyle = plan.resolvedVisualStyle
                val effectiveSource = if (plan.isPower48Theme && chosenVisualSource == VisualSourceMode.REAL_CLIPS) {
                    VisualSourceMode.AI_ART
                } else {
                    chosenVisualSource
                }
                val usedClipUrls = mutableSetOf<String>()
                val finalScenes = mutableListOf<SceneItem>()
                for ((idx, scene) in voicedScenes.withIndex()) {
                    val pct = 0.58f + 0.34f * ((idx + 1).toFloat() / voicedScenes.size)
                    val stepVerb = when (effectiveSource) {
                        VisualSourceMode.REAL_CLIPS -> "Matching clip"
                        VisualSourceMode.MOTION_ONLY -> "Styling motion frame"
                        VisualSourceMode.AI_ART -> "Creating AI art"
                        VisualSourceMode.SMART_MIX -> "AI Director picking ${scene.beatRole.label.lowercase()} (${scene.recommendedVisualType.label})"
                    }
                    _generationState.value = GenerationState.Processing(
                        stepIndex = 3,
                        totalSteps = 4,
                        label = "$stepVerb • ${idx + 1}/${voicedScenes.size}…",
                        progress = pct,
                    )
                    val pickedUri = userClips.getOrNull(idx)?.toString()
                    if (pickedUri != null) {
                        finalScenes.add(scene.copy(userPickedUri = pickedUri))
                        continue
                    }
                    finalScenes.add(
                        resolveVisualForScene(
                            projectId = projectId,
                            scene = scene,
                            visualStyle = effectiveStyle,
                            aspectRatio = chosenRatio,
                            visualSource = effectiveSource,
                            excludeUrls = usedClipUrls,
                        )
                    )
                }

                _generationState.value = GenerationState.Processing(
                    stepIndex = 4,
                    totalSteps = 4,
                    label = "Running quality control & syncing timeline…",
                    progress = 0.96f,
                )

                val (qcScenes, qcSummary) = StoryboardGenerator.runQualityControl(
                    scenes = finalScenes,
                    isPower48Theme = plan.isPower48Theme,
                )

                val project = VideoProject(
                    id = projectId,
                    title = plan.title,
                    headerSubtitle = plan.headerSubtitle,
                    script = plan.assembledScript,
                    creationMode = CreationMode.PROMPT_TO_VOICE_CLIPS,
                    aspectRatio = chosenRatio,
                    visualStyle = effectiveStyle,
                    voiceLanguage = chosenVoice,
                    voicePersona = activePersona,
                    speechRate = chosenRate,
                    speechPitch = chosenPitch,
                    voiceVolume = chosenEngineSettings.voiceVolume,
                    detectedLocaleTag = plan.detectedLocaleTag,
                    customVoiceAudioPath = if (useDirectNarration) customVoice?.audioPath else null,
                    customVoiceMode = activeMode,
                    showCaptions = chosenShowCaptions,
                    enableAmbientMusic = chosenAmbient || plan.isPower48Theme || chosenEngineSettings.is48LawsCinematicMode,
                    directorNotes = plan.directorNotes,
                    isPower48Theme = plan.isPower48Theme || chosenEngineSettings.is48LawsCinematicMode,
                    qcSummary = qcSummary,
                    scenes = qcScenes,
                )
                repository.saveProject(project)
                _generationState.value = GenerationState.Ready(projectId)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Prompt video generation timed out", e)
                _generationState.value = GenerationState.Error(
                    "AI generation timed out. Please check your connection and try again."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed prompt-to-voice-clips pipeline", e)
                _generationState.value = buildGenerationError(e, "Failed to generate voice & clips video.")
            }
        }
    }

    fun generateVideoProject() {
        val rawScript = _scriptText.value.trim()
        if (rawScript.length < 10) {
            _generationState.value = GenerationState.Error("Please enter a script with at least a couple of sentences.")
            return
        }

        verifyFirebaseReady()?.let { configError ->
            _generationState.value = GenerationState.Error(configError)
            return
        }

        val chosenRatio = _aspectRatio.value
        val chosenStyle = _visualStyle.value
        val chosenVisualSource = _visualSourceMode.value
        val chosenShowCaptions = _showCaptions.value
        val chosenAmbient = _enableAmbientMusic.value
        val chosenVoice = _voiceLanguage.value
        val chosenRate = _speechRate.value
        val chosenPitch = _speechPitch.value
        val chosenEngineSettings = _voiceEngineSettings.value
        val userClips = _attachedClipUris.value
        val customVoice = _activeCustomVoice.value
        val activeMode = _customVoiceMode.value
        val useDirectNarration = customVoice != null &&
            activeMode == CustomVoiceMode.DIRECT_NARRATION &&
            File(customVoice.audioPath).exists()
        val activePersona = if (customVoice?.mode == CustomVoiceMode.MATCH_VOICE_STYLE) {
            customVoice.matchedPersona
        } else {
            _selectedVoicePersona.value
        }
        val styleDirection = if (customVoice?.mode == CustomVoiceMode.MATCH_VOICE_STYLE) {
            customVoice.stylePromptHint
        } else {
            activePersona.stylePromptHint
        }

        viewModelScope.launch {
            try {
                _generationState.value = GenerationState.Processing(
                    stepIndex = 1,
                    totalSteps = 4,
                    label = "AI Director is structuring scenes & motion cues…",
                    progress = 0.15f,
                )

                val plan = storyboardGenerator.generateStoryboard(
                    script = rawScript,
                    aspectRatio = chosenRatio,
                    visualStyle = chosenStyle,
                    voiceLanguage = chosenVoice,
                )

                val projectId = UUID.randomUUID().toString()

                _generationState.value = GenerationState.Processing(
                    stepIndex = 2,
                    totalSteps = 4,
                    label = "Cutting documentary & matching unique real clips…",
                    progress = 0.45f,
                )

                val effectiveStyle = plan.resolvedVisualStyle
                val effectiveSource = if (plan.isPower48Theme && chosenVisualSource == VisualSourceMode.REAL_CLIPS) {
                    VisualSourceMode.AI_ART
                } else {
                    chosenVisualSource
                }
                val usedClipUrls = mutableSetOf<String>()
                val enrichedWithClips = mutableListOf<SceneItem>()
                for ((idx, scene) in plan.scenes.withIndex()) {
                    val pct = 0.30f + 0.35f * ((idx + 1).toFloat() / plan.scenes.size)
                    val stepVerb = when (effectiveSource) {
                        VisualSourceMode.REAL_CLIPS -> "Matching documentary clip"
                        VisualSourceMode.MOTION_ONLY -> "Styling motion frame"
                        VisualSourceMode.AI_ART -> "Creating AI art"
                        VisualSourceMode.SMART_MIX -> "AI Director picking ${scene.beatRole.label.lowercase()} (${scene.recommendedVisualType.label})"
                    }
                    _generationState.value = GenerationState.Processing(
                        stepIndex = 2,
                        totalSteps = 4,
                        label = "$stepVerb • ${idx + 1}/${plan.scenes.size}…",
                        progress = pct,
                    )
                    val pickedUri = userClips.getOrNull(idx)?.toString()
                    if (pickedUri != null) {
                        enrichedWithClips.add(scene.copy(userPickedUri = pickedUri))
                        continue
                    }

                    enrichedWithClips.add(
                        resolveVisualForScene(
                            projectId = projectId,
                            scene = scene,
                            visualStyle = effectiveStyle,
                            aspectRatio = chosenRatio,
                            visualSource = effectiveSource,
                            excludeUrls = usedClipUrls,
                        )
                    )
                }

                val finalScenes = if (useDirectNarration && customVoice != null) {
                    val customDurationMs = withContext(Dispatchers.IO) {
                        VoiceoverSynthesizer.readAudioDurationMs(File(customVoice.audioPath))
                            .coerceAtLeast(enrichedWithClips.size * 3000L)
                    }
                    _generationState.value = GenerationState.Processing(
                        stepIndex = 3,
                        totalSteps = 4,
                        label = "Syncing documentary cuts to your recorded voice…",
                        progress = 0.80f,
                    )
                    distributeDurationAcrossScenes(enrichedWithClips, customDurationMs)
                } else {
                    _generationState.value = GenerationState.Processing(
                        stepIndex = 3,
                        totalSteps = 4,
                        label = "Synthesizing ${activePersona.displayName} Bangla/English voiceover…",
                        progress = 0.78f,
                    )
                    mutableListOf<SceneItem>().apply {
                        val effectiveEngine = chosenEngineSettings.copy(
                            is48LawsCinematicMode = chosenEngineSettings.is48LawsCinematicMode || plan.isPower48Theme,
                        )
                        for (scene in enrichedWithClips) {
                            val audio = voiceoverSynthesizer.synthesizeSceneVoiceover(
                                projectId = projectId,
                                sceneId = scene.id,
                                text = scene.narrationText,
                                localeTag = plan.detectedLocaleTag,
                                speechRate = chosenRate,
                                speechPitch = chosenPitch,
                                fallbackDurationMs = scene.durationMs,
                                persona = activePersona,
                                styleDirection = styleDirection,
                                emotion = scene.narrationEmotion,
                                engineSettings = effectiveEngine,
                            )
                            add(
                                scene.copy(
                                    voiceoverWavPath = audio.wavFile?.absolutePath,
                                    durationMs = audio.durationMs,
                                )
                            )
                        }
                    }
                }

                _generationState.value = GenerationState.Processing(
                    stepIndex = 4,
                    totalSteps = 4,
                    label = "Running quality control & finalizing timeline…",
                    progress = 0.95f,
                )

                val (qcScenes, qcSummary) = StoryboardGenerator.runQualityControl(
                    scenes = finalScenes,
                    isPower48Theme = plan.isPower48Theme,
                )

                val project = VideoProject(
                    id = projectId,
                    title = plan.title,
                    headerSubtitle = plan.headerSubtitle,
                    script = rawScript,
                    creationMode = CreationMode.SCRIPT_TO_MOTION,
                    aspectRatio = chosenRatio,
                    visualStyle = effectiveStyle,
                    voiceLanguage = chosenVoice,
                    voicePersona = activePersona,
                    speechRate = chosenRate,
                    speechPitch = chosenPitch,
                    voiceVolume = chosenEngineSettings.voiceVolume,
                    detectedLocaleTag = plan.detectedLocaleTag,
                    customVoiceAudioPath = if (useDirectNarration) customVoice?.audioPath else null,
                    customVoiceMode = activeMode,
                    showCaptions = chosenShowCaptions,
                    enableAmbientMusic = chosenAmbient || plan.isPower48Theme || chosenEngineSettings.is48LawsCinematicMode,
                    directorNotes = plan.directorNotes,
                    isPower48Theme = plan.isPower48Theme || chosenEngineSettings.is48LawsCinematicMode,
                    qcSummary = qcSummary,
                    scenes = qcScenes,
                )
                repository.saveProject(project)
                _generationState.value = GenerationState.Ready(projectId)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Storyboard generation timed out", e)
                _generationState.value = GenerationState.Error(
                    "AI generation timed out. Please check your connection and try again."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to build video project", e)
                _generationState.value = buildGenerationError(e, "Failed to generate video project.")
            }
        }
    }

    fun updateSceneDetails(
        project: VideoProject,
        sceneId: String,
        headline: String,
        subtitle: String,
        narration: String,
        motionTemplate: MotionTemplate,
        transitionType: TransitionType,
        psychologyAnimation: PsychologyAnimationType,
        cameraMovement: CameraMovement,
        backgroundSoundCue: BackgroundSoundCue,
        narrationEmotion: NarrationEmotion,
    ) {
        viewModelScope.launch {
            _isSceneUpdating.value = true
            try {
                val target = project.scenes.find { it.id == sceneId } ?: return@launch
                val narrationChanged = target.narrationText != narration.trim()
                val emotionChanged = target.narrationEmotion != narrationEmotion
                val isDirect = project.customVoiceMode == CustomVoiceMode.DIRECT_NARRATION &&
                    !project.customVoiceAudioPath.isNullOrBlank()
                val updatedScene = if ((narrationChanged || emotionChanged) && narration.isNotBlank() && !isDirect) {
                    val effectiveEngine = _voiceEngineSettings.value.copy(
                        is48LawsCinematicMode = project.isPower48Theme || _voiceEngineSettings.value.is48LawsCinematicMode,
                        voiceVolume = project.voiceVolume,
                    )
                    val audio = voiceoverSynthesizer.synthesizeSceneVoiceover(
                        projectId = project.id,
                        sceneId = target.id,
                        text = narration.trim(),
                        localeTag = project.detectedLocaleTag,
                        speechRate = project.speechRate,
                        speechPitch = project.speechPitch,
                        fallbackDurationMs = target.durationMs,
                        persona = project.voicePersona,
                        styleDirection = project.voicePersona.stylePromptHint,
                        emotion = narrationEmotion,
                        engineSettings = effectiveEngine,
                    )
                    target.copy(
                        motionHeadline = headline.trim(),
                        captionSubtitle = subtitle.trim(),
                        narrationText = narration.trim(),
                        motionTemplate = motionTemplate,
                        transitionType = transitionType,
                        psychologyAnimation = psychologyAnimation,
                        cameraMovement = cameraMovement,
                        backgroundSoundCue = backgroundSoundCue,
                        narrationEmotion = narrationEmotion,
                        voiceoverWavPath = audio.wavFile?.absolutePath,
                        durationMs = audio.durationMs,
                    )
                } else {
                    target.copy(
                        motionHeadline = headline.trim(),
                        captionSubtitle = subtitle.trim(),
                        narrationText = narration.trim(),
                        motionTemplate = motionTemplate,
                        transitionType = transitionType,
                        psychologyAnimation = psychologyAnimation,
                        cameraMovement = cameraMovement,
                        backgroundSoundCue = backgroundSoundCue,
                        narrationEmotion = narrationEmotion,
                    )
                }

                val updatedScenes = project.scenes.map { if (it.id == sceneId) updatedScene else it }
                val (qcScenes, qcSummary) = StoryboardGenerator.runQualityControl(
                    scenes = updatedScenes,
                    isPower48Theme = project.isPower48Theme,
                )
                val updatedProject = project.copy(
                    scenes = qcScenes,
                    qcSummary = qcSummary,
                    exportedMp4Path = null,
                )
                repository.saveProject(updatedProject)
                _sceneEditMessage.value = "Scene updated & synced"
            } catch (e: Exception) {
                Log.e(TAG, "Failed updating scene", e)
                _sceneEditMessage.value = e.localizedMessage ?: "Failed to update scene"
            } finally {
                _isSceneUpdating.value = false
            }
        }
    }

    fun searchClipsForScene(query: String) {
        viewModelScope.launch {
            _clipSearchState.value = ClipSearchState.Loading
            try {
                val results = clipMatcherService.searchMatchingClips(query = query, limit = 10)
                if (results.isEmpty()) {
                    _clipSearchState.value = ClipSearchState.Error("No matching clips found for \"$query\".")
                } else {
                    _clipSearchState.value = ClipSearchState.Results(results)
                }
            } catch (e: Exception) {
                _clipSearchState.value = ClipSearchState.Error(e.localizedMessage ?: "Clip search failed.")
            }
        }
    }

    fun applyClipCandidateToScene(
        project: VideoProject,
        sceneId: String,
        candidate: ClipCandidate,
    ) {
        viewModelScope.launch {
            _isSceneUpdating.value = true
            try {
                val file = clipMatcherService.downloadClipAsset(project.id, sceneId, candidate)
                if (file == null) {
                    _sceneEditMessage.value = "Could not download playable clip."
                    return@launch
                }
                val updatedProject = project.copy(
                    scenes = project.scenes.map { scene ->
                        if (scene.id == sceneId) {
                            scene.copy(
                                clipLocalPath = file.absolutePath,
                                clipThumbnailUrl = candidate.thumbnailUrl,
                                clipIsVideo = file.extension.lowercase() in listOf("mp4", "webm"),
                                userPickedUri = null,
                            )
                        } else {
                            scene
                        }
                    },
                    exportedMp4Path = null,
                )
                repository.saveProject(updatedProject)
                _sceneEditMessage.value = "Applied matched clip"
            } catch (e: Exception) {
                _sceneEditMessage.value = e.localizedMessage ?: "Failed to apply clip"
            } finally {
                _isSceneUpdating.value = false
            }
        }
    }

    fun applyUserPickedMediaToScene(
        project: VideoProject,
        sceneId: String,
        uri: Uri,
    ) {
        viewModelScope.launch {
            val updatedProject = project.copy(
                scenes = project.scenes.map { scene ->
                    if (scene.id == sceneId) {
                        scene.copy(userPickedUri = uri.toString())
                    } else {
                        scene
                    }
                },
                exportedMp4Path = null,
            )
            repository.saveProject(updatedProject)
            _sceneEditMessage.value = "Attached your clip to scene"
        }
    }

    fun autoPickVisualForScene(
        project: VideoProject,
        sceneId: String,
    ) {
        val scene = project.scenes.find { it.id == sceneId } ?: return
        viewModelScope.launch {
            _isSceneUpdating.value = true
            try {
                val otherUrls = project.scenes
                    .filter { it.id != sceneId }
                    .mapNotNull { it.clipThumbnailUrl }
                    .toMutableSet()
                val updatedScene = resolveVisualForScene(
                    projectId = project.id,
                    scene = scene,
                    visualStyle = project.visualStyle,
                    aspectRatio = project.aspectRatio,
                    visualSource = VisualSourceMode.SMART_MIX,
                    excludeUrls = otherUrls,
                ).copy(userPickedUri = null)
                val updatedProject = project.copy(
                    scenes = project.scenes.map { if (it.id == sceneId) updatedScene else it },
                    exportedMp4Path = null,
                )
                repository.saveProject(updatedProject)
                _sceneEditMessage.value = "AI picked ${updatedScene.recommendedVisualType.label} for ${updatedScene.beatRole.label}"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Auto visual pick failed", e)
                _sceneEditMessage.value = e.localizedMessage ?: "Auto pick failed."
            } finally {
                _isSceneUpdating.value = false
            }
        }
    }

    fun generateAiArtworkForScene(
        project: VideoProject,
        sceneId: String,
    ) {
        val scene = project.scenes.find { it.id == sceneId } ?: return
        viewModelScope.launch {
            _isSceneUpdating.value = true
            try {
                val bitmap = storyboardGenerator.generateSceneArtwork(
                    prompt = scene.aiImagePrompt,
                    aspectRatio = project.aspectRatio,
                    visualStyle = project.visualStyle,
                    beatRole = scene.beatRole,
                )
                val file = clipMatcherService.saveBitmapToSceneClip(project.id, sceneId, bitmap)
                val updatedProject = project.copy(
                    scenes = project.scenes.map { item ->
                        if (item.id == sceneId) {
                            item.copy(
                                clipLocalPath = file.absolutePath,
                                clipIsVideo = false,
                                userPickedUri = null,
                                recommendedVisualType = SceneVisualType.AI_ART,
                            )
                        } else {
                            item
                        }
                    },
                    exportedMp4Path = null,
                )
                repository.saveProject(updatedProject)
                _sceneEditMessage.value = "AI scene backdrop generated"
            } catch (e: TimeoutCancellationException) {
                _sceneEditMessage.value = "AI image generation timed out after 60s."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI scene artwork failed", e)
                _sceneEditMessage.value = e.localizedMessage ?: "AI scene artwork failed."
            } finally {
                _isSceneUpdating.value = false
            }
        }
    }

    fun exportMp4(project: VideoProject) {
        viewModelScope.launch {
            _exportState.value = ExportState.Exporting(0.02f, "Starting MP4 video encoder…")
            try {
                val file = mp4Exporter.exportProjectToMp4(project) { progress, status ->
                    _exportState.value = ExportState.Exporting(progress, status)
                }
                repository.updateExportedMp4Path(project.id, file.absolutePath)
                _exportState.value = ExportState.Done(file.absolutePath, gallerySaved = false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "MP4 export failed", e)
                _exportState.value = ExportState.Error(e.localizedMessage ?: "MP4 export failed.")
            }
        }
    }

    fun saveExportedVideoToGallery(project: VideoProject, mp4Path: String) {
        viewModelScope.launch {
            val uri = mp4Exporter.saveMp4ToGallery(File(mp4Path), project.title)
            if (uri != null) {
                _exportState.value = ExportState.Done(mp4Path, gallerySaved = true)
                _sceneEditMessage.value = "Saved to Movies/ScriptReel in Gallery"
            } else {
                _sceneEditMessage.value = "Could not save video to Gallery"
            }
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            repository.deleteProject(projectId)
        }
    }

    override fun onCleared() {
        super.onCleared()
        voiceoverSynthesizer.release()
    }
}
