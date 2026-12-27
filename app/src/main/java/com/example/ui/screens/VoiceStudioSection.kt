package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.media.AudioRecorderHelper
import com.example.data.model.CustomVoiceMode
import com.example.data.model.CustomVoiceProfile
import com.example.data.model.VoiceEngineSettings
import com.example.data.model.VoiceLanguageOption
import com.example.data.model.VoicePersona
import kotlinx.coroutines.delay
import java.io.File
import kotlin.math.abs
import kotlin.math.sin

// R8 Documentary Studio dark navy & neon cyan accent tokens
private val StudioBlack = Color(0xFF05070E)
private val StudioNavy = Color(0xFF0B1428)
private val StudioNavyElevated = Color(0xFF101D38)
private val StudioCyan = Color(0xFF22D3EE)
private val StudioBlue = Color(0xFF3B82F6)
private val StudioGold = Color(0xFFD4AF37)
private val StudioTextMuted = Color(0xFF94A3B8)
private val StudioBorder = Color(0xFF1E3256)

@Composable
fun VoiceStudioSection(
    voiceLanguage: VoiceLanguageOption,
    selectedPersona: VoicePersona,
    recommendedVoices: List<VoicePersona>,
    speechRate: Float,
    speechPitch: Float,
    engineSettings: VoiceEngineSettings,
    savedCustomVoices: List<CustomVoiceProfile>,
    activeCustomVoice: CustomVoiceProfile?,
    customVoiceMode: CustomVoiceMode,
    isAnalyzingVoice: Boolean,
    previewingVoiceId: String?,
    voiceFeedbackMessage: String?,
    onSelectLanguage: (VoiceLanguageOption) -> Unit,
    onSelectPersona: (VoicePersona) -> Unit,
    onPreviewPersona: (VoicePersona, String) -> Unit,
    onSpeechRateChange: (Float) -> Unit,
    onSpeechPitchChange: (Float) -> Unit,
    onToggle48LawsMode: (Boolean) -> Unit,
    onVoiceVolumeChange: (Float) -> Unit,
    onEmotionIntensityChange: (Float) -> Unit,
    onPauseDurationChange: (Int) -> Unit,
    onPronunciationHintChange: (String) -> Unit,
    onNaturalSpeechModeChange: (Boolean) -> Unit,
    onDramaticDeliveryModeChange: (Boolean) -> Unit,
    onSelectCustomVoiceMode: (CustomVoiceMode) -> Unit,
    onImportCustomVoiceUri: (android.net.Uri, CustomVoiceMode) -> Unit,
    onRecordedCustomVoiceFile: (File, CustomVoiceMode) -> Unit,
    onSelectCustomVoice: (CustomVoiceProfile?) -> Unit,
    onPreviewCustomVoice: (CustomVoiceProfile, String) -> Unit,
    onDeleteCustomVoice: (CustomVoiceProfile) -> Unit,
    onDismissVoiceFeedback: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val recorder = remember(context) { AudioRecorderHelper(context) }
    var isRecording by remember { mutableStateOf(false) }
    var recordSeconds by remember { mutableIntStateOf(0) }
    var showFemaleTab by remember { mutableStateOf(selectedPersona.preferFemaleTts) }
    var showAdvancedSettings by remember { mutableStateOf(false) }
    var previewLocaleTag by remember(voiceLanguage) {
        mutableStateOf(
            when (voiceLanguage) {
                VoiceLanguageOption.BENGALI_IN -> "bn-IN"
                VoiceLanguageOption.BENGALI_BD -> "bn-BD"
                VoiceLanguageOption.ENGLISH_GB -> "en-GB"
                VoiceLanguageOption.ENGLISH_US -> "en-US"
                VoiceLanguageOption.HINDI_IN -> "hi-IN"
                VoiceLanguageOption.ARABIC -> "ar-EG"
                VoiceLanguageOption.AUTO -> "bn-BD"
            }
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            if (isRecording) {
                recorder.cancelRecording()
            }
        }
    }

    LaunchedEffect(isRecording) {
        if (!isRecording) {
            recordSeconds = 0
            return@LaunchedEffect
        }
        while (isRecording) {
            delay(1000L)
            recordSeconds++
            if (recordSeconds >= 180) {
                val saved = recorder.stopRecording()
                isRecording = false
                if (saved != null) {
                    onRecordedCustomVoiceFile(saved, customVoiceMode)
                }
            }
        }
    }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportCustomVoiceUri(uri, customVoiceMode)
        }
    }

    val recordPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val started = recorder.startRecording()
            if (started != null) {
                isRecording = true
            } else {
                Toast.makeText(context, "Could not start microphone recorder.", Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(context, "Microphone permission is required to record your voice.", Toast.LENGTH_SHORT).show()
        }
    }

    val filteredVoices = remember(showFemaleTab) {
        if (showFemaleTab) VoicePersona.femaleVoices else VoicePersona.maleVoices
    }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = StudioBlack),
        border = BorderStroke(
            width = if (engineSettings.is48LawsCinematicMode) 1.5.dp else 1.dp,
            color = if (engineSettings.is48LawsCinematicMode) StudioGold.copy(alpha = 0.72f) else StudioCyan.copy(alpha = 0.45f),
        ),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.verticalGradient(
                        listOf(StudioNavy, StudioBlack)
                    )
                )
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // ── R8 Studio Header ──
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                Brush.linearGradient(listOf(StudioBlue.copy(alpha = 0.35f), StudioCyan.copy(alpha = 0.25f)))
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.RecordVoiceOver,
                            contentDescription = null,
                            tint = StudioCyan,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    Column {
                        Text(
                            text = "R8 Documentary Studio",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "Multi-Voice AI Narration Engine",
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioTextMuted,
                        )
                    }
                }
                Surface(
                    color = StudioCyan.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, StudioCyan.copy(alpha = 0.55f)),
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Text(
                        text = "${VoicePersona.entries.size} Real AI",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = StudioCyan,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            // ── 48 Laws Cinematic Mode Toggle ──
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (engineSettings.is48LawsCinematicMode) {
                    StudioGold.copy(alpha = 0.12f)
                } else {
                    StudioNavyElevated
                },
                border = BorderStroke(
                    width = if (engineSettings.is48LawsCinematicMode) 1.5.dp else 1.dp,
                    color = if (engineSettings.is48LawsCinematicMode) StudioGold else StudioBorder,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onToggle48LawsMode(!engineSettings.is48LawsCinematicMode) }
                    .testTag("mode_48_laws_cinematic"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = if (engineSettings.is48LawsCinematicMode) StudioGold else StudioCyan,
                        modifier = Modifier.size(20.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "48 LAWS CINEMATIC MODE",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.6.sp,
                            color = if (engineSettings.is48LawsCinematicMode) StudioGold else Color.White,
                        )
                        Text(
                            text = "Deep dark voice • Dramatic pauses • Sentence emotions • Dark orchestral bed",
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioTextMuted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Switch(
                        checked = engineSettings.is48LawsCinematicMode,
                        onCheckedChange = onToggle48LawsMode,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = StudioBlack,
                            checkedTrackColor = StudioGold,
                            uncheckedThumbColor = Color.White,
                            uncheckedTrackColor = StudioBorder,
                        ),
                        modifier = Modifier.testTag("switch_48_laws_mode"),
                    )
                }
            }

            // ── Language Selection (6 Languages + Auto) ──
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Narration Language",
                    style = MaterialTheme.typography.labelMedium,
                    color = StudioTextMuted,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    VoiceLanguageOption.entries.forEach { lang ->
                        FilterChip(
                            selected = lang == voiceLanguage,
                            onClick = { onSelectLanguage(lang) },
                            label = { Text(lang.label, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = StudioCyan.copy(alpha = 0.22f),
                                selectedLabelColor = StudioCyan,
                                containerColor = StudioNavyElevated,
                                labelColor = Color.White.copy(alpha = 0.85f),
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = lang == voiceLanguage,
                                selectedBorderColor = StudioCyan,
                                borderColor = StudioBorder,
                            ),
                            modifier = Modifier.testTag("voice_lang_${lang.name}"),
                        )
                    }
                }
            }

            // ── Preview Language Bar (uses requested BN & EN samples) ──
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Sample Preview",
                    style = MaterialTheme.typography.labelMedium,
                    color = StudioTextMuted,
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(
                        "bn-BD" to "বাংলা",
                        "en-US" to "EN-US",
                        "en-GB" to "EN-GB",
                        "hi-IN" to "HI",
                        "ar-EG" to "AR",
                    ).forEach { (tag, label) ->
                        val active = previewLocaleTag == tag
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (active) StudioBlue else StudioNavyElevated,
                            border = BorderStroke(1.dp, if (active) StudioCyan else StudioBorder),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { previewLocaleTag = tag }
                                .testTag("preview_lang_${tag.replace('-', '_')}"),
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (active) Color.White else StudioTextMuted,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }

            // ── RECOMMENDED FOR YOUR SCRIPT ──
            if (recommendedVoices.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(StudioCyan)
                        )
                        Text(
                            text = "RECOMMENDED FOR YOUR SCRIPT",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                            color = StudioCyan,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        recommendedVoices.take(2).forEach { persona ->
                            val isSelected = activeCustomVoice == null && persona == selectedPersona
                            val isPreviewing = previewingVoiceId == persona.name
                            VoicePersonaCard(
                                persona = persona,
                                isSelected = isSelected,
                                isPreviewing = isPreviewing,
                                isRecommended = true,
                                isMatchedByCustom = activeCustomVoice?.mode == CustomVoiceMode.MATCH_VOICE_STYLE &&
                                    activeCustomVoice.matchedPersona == persona,
                                onSelect = {
                                    showFemaleTab = persona.preferFemaleTts
                                    onSelectPersona(persona)
                                },
                                onPreview = { onPreviewPersona(persona, previewLocaleTag) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            // ── Male (9) / Female (8) Filter Tabs ──
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(StudioNavyElevated)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                listOf(
                    false to "Male (${VoicePersona.maleVoices.size})",
                    true to "Female (${VoicePersona.femaleVoices.size})",
                ).forEach { (isFemale, title) ->
                    val selected = showFemaleTab == isFemale
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = if (selected) StudioBlue.copy(alpha = 0.35f) else Color.Transparent,
                        border = if (selected) BorderStroke(1.dp, StudioCyan.copy(alpha = 0.75f)) else null,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .clickable { showFemaleTab = isFemale }
                            .testTag(if (isFemale) "tab_female_voices" else "tab_male_voices"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) StudioCyan else StudioTextMuted,
                            )
                        }
                    }
                }
            }

            // ── Filtered Voice Cards (each backed by a unique real Gemini voice) ──
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                filteredVoices.forEach { persona ->
                    val isSelected = activeCustomVoice == null && persona == selectedPersona
                    val isPreviewing = previewingVoiceId == persona.name
                    val isMatchedByCustom = activeCustomVoice?.mode == CustomVoiceMode.MATCH_VOICE_STYLE &&
                        activeCustomVoice.matchedPersona == persona
                    VoicePersonaCard(
                        persona = persona,
                        isSelected = isSelected,
                        isPreviewing = isPreviewing,
                        isRecommended = false,
                        isMatchedByCustom = isMatchedByCustom,
                        onSelect = { onSelectPersona(persona) },
                        onPreview = { onPreviewPersona(persona, previewLocaleTag) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // ── Feedback Banner (live voice engine status) ──
            if (!voiceFeedbackMessage.isNullOrBlank()) {
                Surface(
                    color = StudioBlue.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, StudioCyan.copy(alpha = 0.5f)),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = voiceFeedbackMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = onDismissVoiceFeedback,
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Dismiss message",
                                tint = StudioCyan,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }

            // ── Advanced Voice Settings (Collapsible) ──
            val isDirectNarration = activeCustomVoice != null &&
                customVoiceMode == CustomVoiceMode.DIRECT_NARRATION
            if (!isDirectNarration) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = StudioNavyElevated,
                    border = BorderStroke(1.dp, StudioBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showAdvancedSettings = !showAdvancedSettings }
                        .testTag("toggle_advanced_voice_settings"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Tune,
                                contentDescription = null,
                                tint = StudioCyan,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "Advanced Voice Settings",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                            )
                        }
                        Icon(
                            imageVector = if (showAdvancedSettings) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = if (showAdvancedSettings) "Collapse settings" else "Expand settings",
                            tint = StudioCyan,
                        )
                    }
                }

                AnimatedVisibility(visible = showAdvancedSettings) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(StudioNavyElevated.copy(alpha = 0.72f))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        StudioSliderRow(
                            label = "Speaking Speed",
                            valueText = "${String.format("%.2f", speechRate)}x",
                            value = speechRate,
                            valueRange = 0.75f..1.45f,
                            onValueChange = onSpeechRateChange,
                            testTag = "speech_rate_slider",
                        )
                        StudioSliderRow(
                            label = "Voice Tone (মোটা ↔ চিকন)",
                            valueText = when {
                                speechPitch <= 0.78f -> "Extra Deep"
                                speechPitch <= 0.92f -> "Deep"
                                speechPitch > 1.24f -> "Thin"
                                speechPitch > 1.06f -> "Light"
                                else -> "Normal"
                            },
                            value = speechPitch,
                            valueRange = 0.65f..1.45f,
                            onValueChange = onSpeechPitchChange,
                            testTag = "speech_pitch_slider",
                        )
                        StudioSliderRow(
                            label = "Voice Volume",
                            valueText = "${(engineSettings.voiceVolume * 100).toInt()}%",
                            value = engineSettings.voiceVolume,
                            valueRange = 0.50f..1.40f,
                            onValueChange = onVoiceVolumeChange,
                            testTag = "voice_volume_slider",
                        )
                        StudioSliderRow(
                            label = "Emotion Intensity",
                            valueText = "${(engineSettings.emotionIntensity * 100).toInt()}%",
                            value = engineSettings.emotionIntensity,
                            valueRange = 0.10f..1.00f,
                            onValueChange = onEmotionIntensityChange,
                            testTag = "emotion_intensity_slider",
                        )
                        StudioSliderRow(
                            label = "Pause Duration",
                            valueText = "${engineSettings.pauseDurationMs} ms",
                            value = engineSettings.pauseDurationMs.toFloat(),
                            valueRange = 150f..1200f,
                            onValueChange = { onPauseDurationChange(it.toInt()) },
                            testTag = "pause_duration_slider",
                        )

                        OutlinedTextField(
                            value = engineSettings.pronunciationHint,
                            onValueChange = onPronunciationHintChange,
                            label = { Text("Pronunciation Adjustment (Optional)") },
                            placeholder = { Text("e.g. Machiavelli as mah-kee-uh-VEL-ee") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = StudioCyan,
                                unfocusedBorderColor = StudioBorder,
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedLabelColor = StudioCyan,
                                unfocusedLabelColor = StudioTextMuted,
                                focusedPlaceholderColor = StudioTextMuted.copy(alpha = 0.6f),
                                unfocusedPlaceholderColor = StudioTextMuted.copy(alpha = 0.5f),
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pronunciation_hint_field"),
                        )

                        StudioSwitchRow(
                            title = "Natural Speech Mode",
                            subtitle = "Human breathing & organic phrasing via prompt direction",
                            checked = engineSettings.naturalSpeechMode,
                            onCheckedChange = onNaturalSpeechModeChange,
                            testTag = "natural_speech_switch",
                        )
                        StudioSwitchRow(
                            title = "Dramatic Delivery Mode",
                            subtitle = "Commanding pauses & intense psychological cadence",
                            checked = engineSettings.dramaticDeliveryMode,
                            onCheckedChange = onDramaticDeliveryModeChange,
                            testTag = "dramatic_delivery_switch",
                        )
                    }
                }
            }

            HorizontalDivider(color = StudioBorder.copy(alpha = 0.7f))

            // ── Custom Voice Studio (Preserved) ──
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.GraphicEq,
                        contentDescription = null,
                        tint = StudioCyan,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "Custom Voice Studio",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CustomVoiceMode.entries.forEach { mode ->
                        val selected = mode == customVoiceMode
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectCustomVoiceMode(mode) },
                            label = {
                                Text(
                                    text = if (mode == CustomVoiceMode.MATCH_VOICE_STYLE) {
                                        "Match My Style"
                                    } else {
                                        "Use My Recording"
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = StudioBlue.copy(alpha = 0.3f),
                                selectedLabelColor = StudioCyan,
                                containerColor = StudioNavyElevated,
                                labelColor = Color.White.copy(alpha = 0.85f),
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                selectedBorderColor = StudioCyan,
                                borderColor = StudioBorder,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("custom_voice_mode_${mode.name}"),
                        )
                    }
                }

                Text(
                    text = customVoiceMode.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioTextMuted,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = { audioPickerLauncher.launch(arrayOf("audio/*")) },
                        enabled = !isRecording && !isAnalyzingVoice,
                        shape = MaterialTheme.shapes.small,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        border = BorderStroke(1.dp, StudioBorder),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("upload_custom_voice_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Upload,
                            contentDescription = "Upload voice audio file",
                            tint = StudioCyan,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Upload Audio", maxLines = 1)
                    }

                    OutlinedButton(
                        onClick = {
                            if (isRecording) {
                                val recorded = recorder.stopRecording()
                                isRecording = false
                                if (recorded != null) {
                                    onRecordedCustomVoiceFile(recorded, customVoiceMode)
                                }
                            } else {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    val started = recorder.startRecording()
                                    if (started != null) {
                                        isRecording = true
                                    } else {
                                        Toast.makeText(context, "Could not start microphone recorder.", Toast.LENGTH_SHORT).show()
                                    }
                                } else {
                                    recordPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        },
                        enabled = !isAnalyzingVoice,
                        shape = MaterialTheme.shapes.small,
                        colors = if (isRecording) {
                            ButtonDefaults.outlinedButtonColors(
                                containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.2f),
                                contentColor = MaterialTheme.colorScheme.error,
                            )
                        } else {
                            ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                        },
                        border = if (isRecording) {
                            BorderStroke(1.dp, MaterialTheme.colorScheme.error)
                        } else {
                            BorderStroke(1.dp, StudioBorder)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("record_custom_voice_button"),
                    ) {
                        Icon(
                            imageVector = if (isRecording) Icons.Filled.Stop else Icons.Filled.Mic,
                            contentDescription = if (isRecording) "Stop recording" else "Record your voice",
                            tint = if (isRecording) MaterialTheme.colorScheme.error else StudioCyan,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isRecording) "Stop (${recordSeconds}s)" else "Record Voice",
                            maxLines = 1,
                        )
                    }
                }

                if (isAnalyzingVoice) {
                    Surface(
                        color = StudioBlue.copy(alpha = 0.16f),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = StudioCyan,
                            )
                            Text(
                                text = "Analyzing your voice tone, pace & pitch…",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White,
                            )
                        }
                    }
                }

                if (savedCustomVoices.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Saved Custom Voices",
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioTextMuted,
                        )
                        savedCustomVoices.forEach { profile ->
                            val isSelected = activeCustomVoice?.id == profile.id
                            val isPreviewing = previewingVoiceId == profile.id
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = if (isSelected) StudioBlue.copy(alpha = 0.25f) else StudioNavyElevated,
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) StudioCyan else StudioBorder,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.small)
                                    .clickable {
                                        onSelectCustomVoice(if (isSelected) null else profile)
                                    }
                                    .testTag("custom_voice_item_${profile.id}"),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (isSelected) StudioCyan else StudioBlue.copy(alpha = 0.25f)
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = if (isSelected) Icons.Filled.CheckCircle else Icons.Filled.AudioFile,
                                            contentDescription = null,
                                            tint = if (isSelected) StudioBlack else StudioCyan,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = profile.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        val durText = if (profile.durationMs > 0L) {
                                            "${profile.durationMs / 1000L}s • "
                                        } else {
                                            ""
                                        }
                                        val modeText = if (profile.mode == CustomVoiceMode.DIRECT_NARRATION) {
                                            "Full Audio Track"
                                        } else {
                                            "Matched: ${profile.matchedPersona.displayName}"
                                        }
                                        Text(
                                            text = "$durText$modeText",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = StudioTextMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }

                                    IconButton(
                                        onClick = { onPreviewCustomVoice(profile, previewLocaleTag) },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("preview_custom_voice_${profile.id}"),
                                    ) {
                                        if (isPreviewing) {
                                            AnimatedWaveformBars(color = StudioCyan)
                                        } else {
                                            Icon(
                                                imageVector = Icons.Filled.PlayArrow,
                                                contentDescription = "Play ${profile.name}",
                                                tint = StudioCyan,
                                            )
                                        }
                                    }

                                    IconButton(
                                        onClick = { onDeleteCustomVoice(profile) },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("delete_custom_voice_${profile.id}"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Delete,
                                            contentDescription = "Delete ${profile.name}",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // ── Subtle Developer Credit ──
            Text(
                text = "Developed by RAFI HASAN",
                style = MaterialTheme.typography.labelSmall,
                color = StudioTextMuted.copy(alpha = 0.7f),
                letterSpacing = 0.6.sp,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        }
    }
}

@Composable
private fun VoicePersonaCard(
    persona: VoicePersona,
    isSelected: Boolean,
    isPreviewing: Boolean,
    isRecommended: Boolean,
    isMatchedByCustom: Boolean,
    onSelect: () -> Unit,
    onPreview: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = when {
            isSelected -> StudioBlue.copy(alpha = 0.24f)
            isRecommended -> StudioNavyElevated
            else -> StudioNavy.copy(alpha = 0.8f)
        },
        border = BorderStroke(
            width = if (isSelected || isMatchedByCustom) 1.5.dp else 1.dp,
            color = when {
                isSelected -> StudioCyan
                isMatchedByCustom -> StudioGold
                isRecommended -> StudioBlue.copy(alpha = 0.65f)
                else -> StudioBorder
            },
        ),
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onSelect)
            .testTag(if (isRecommended) "rec_voice_${persona.name}" else "voice_persona_${persona.name}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = "Selected voice",
                            tint = StudioCyan,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    Text(
                        text = persona.displayName,
                        style = if (isRecommended) {
                            MaterialTheme.typography.labelLarge
                        } else {
                            MaterialTheme.typography.titleSmall
                        },
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = persona.styleLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioTextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Real AI • ${persona.geminiVoiceName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioCyan.copy(alpha = 0.9f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (persona.accentHint.isNotBlank()) {
                        Text(
                            text = if (persona.accentHint == "en-GB") "UK" else "US",
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioGold,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            IconButton(
                onClick = onPreview,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("preview_voice_${persona.name}"),
            ) {
                if (isPreviewing) {
                    AnimatedWaveformBars(color = StudioCyan)
                } else {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(StudioCyan.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = "Preview ${persona.displayName} voice",
                            tint = StudioCyan,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AnimatedWaveformBars(color: Color) {
    val transition = rememberInfiniteTransition(label = "voice_waveform")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 750, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "waveform_phase",
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.height(20.dp),
    ) {
        repeat(4) { idx ->
            val amp = 0.35f + 0.65f * abs(sin(phase + idx * 0.9f))
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height((18f * amp).dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(color)
            )
        }
    }
}

@Composable
private fun StudioSliderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    testTag: String,
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = Color.White)
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelSmall,
                color = StudioCyan,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = StudioCyan,
                activeTrackColor = StudioCyan,
                inactiveTrackColor = StudioBorder,
            ),
            modifier = Modifier.testTag(testTag),
        )
    }
}

@Composable
private fun StudioSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = StudioTextMuted,
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = StudioBlack,
                checkedTrackColor = StudioCyan,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = StudioBorder,
            ),
            modifier = Modifier.testTag(testTag),
        )
    }
}
