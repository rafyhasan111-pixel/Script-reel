package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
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
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.media.AudioRecorderHelper
import com.example.data.model.CustomVoiceMode
import com.example.data.model.CustomVoiceProfile
import com.example.data.model.VoiceLanguageOption
import com.example.data.model.VoicePersona
import kotlinx.coroutines.delay
import java.io.File

@Composable
fun VoiceStudioSection(
    voiceLanguage: VoiceLanguageOption,
    selectedPersona: VoicePersona,
    speechRate: Float,
    speechPitch: Float,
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
    var previewLocaleTag by remember(voiceLanguage) {
        mutableStateOf(
            if (voiceLanguage == VoiceLanguageOption.BENGALI_BD) "bn-BD" else "en-US"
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

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.RecordVoiceOver,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = "Voiceover & Custom Voice",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Text(
                        text = "${VoicePersona.entries.size} BN+EN Voices",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            // Language selector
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
                        label = { Text(lang.label) },
                        modifier = Modifier.testTag("voice_lang_${lang.name}"),
                    )
                }
            }

            // 12 Studio AI Voices horizontal selector with EN / বাংলা live preview toggle
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Studio AI Voices (Tap ▶ to test)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("en-US" to "EN", "bn-BD" to "বাংলা").forEach { (tag, label) ->
                            val active = previewLocaleTag == tag
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (active) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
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
                                    color = if (active) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    VoicePersona.entries.forEach { persona ->
                        val isSelected = activeCustomVoice == null && persona == selectedPersona
                        val isPreviewing = previewingVoiceId == persona.name
                        val isMatchedByCustom = activeCustomVoice?.mode == CustomVoiceMode.MATCH_VOICE_STYLE &&
                            activeCustomVoice.matchedPersona == persona

                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = when {
                                isSelected -> MaterialTheme.colorScheme.primaryContainer
                                isMatchedByCustom -> MaterialTheme.colorScheme.secondaryContainer
                                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                            },
                            border = BorderStroke(
                                width = if (isSelected || isMatchedByCustom) 1.5.dp else 1.dp,
                                color = when {
                                    isSelected -> MaterialTheme.colorScheme.primary
                                    isMatchedByCustom -> MaterialTheme.colorScheme.secondary
                                    else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                                },
                            ),
                            modifier = Modifier
                                .width(156.dp)
                                .clip(MaterialTheme.shapes.medium)
                                .clickable { onSelectPersona(persona) }
                                .testTag("voice_persona_${persona.name}"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            text = persona.displayName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Text(
                                        text = persona.genderTag,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (persona.preferFemaleTts) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.secondary
                                        },
                                    )
                                    Text(
                                        text = persona.styleLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }

                                IconButton(
                                    onClick = { onPreviewPersona(persona, previewLocaleTag) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("preview_voice_${persona.name}"),
                                ) {
                                    if (isPreviewing) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Filled.PlayArrow,
                                            contentDescription = "Preview ${persona.displayName} voice",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Pace & Pitch Sliders (disabled only when direct full audio recording is active)
            val isDirectNarration = activeCustomVoice != null &&
                customVoiceMode == CustomVoiceMode.DIRECT_NARRATION
            if (!isDirectNarration) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Speaking Pace", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "${String.format("%.2f", speechRate)}x",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                    Slider(
                        value = speechRate,
                        onValueChange = onSpeechRateChange,
                        valueRange = 0.75f..1.45f,
                        modifier = Modifier.testTag("speech_rate_slider"),
                    )
                }

                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Voice Tone Pitch", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = when {
                                speechPitch < 0.92f -> "Deep"
                                speechPitch > 1.08f -> "Bright"
                                else -> "Natural"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.tertiary,
                        )
                    }
                    Slider(
                        value = speechPitch,
                        onValueChange = onSpeechPitchChange,
                        valueRange = 0.80f..1.25f,
                        modifier = Modifier.testTag("speech_pitch_slider"),
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

            // Custom Voice Studio Sub-section
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.GraphicEq,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "Custom Voice Studio",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                // Mode toggle (honest clear choice)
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
                                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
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
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                // Upload & Record buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = { audioPickerLauncher.launch(arrayOf("audio/*")) },
                        enabled = !isRecording && !isAnalyzingVoice,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("upload_custom_voice_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Upload,
                            contentDescription = "Upload voice audio file",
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
                                containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.16f),
                                contentColor = MaterialTheme.colorScheme.error,
                            )
                        } else {
                            ButtonDefaults.outlinedButtonColors()
                        },
                        border = if (isRecording) {
                            BorderStroke(1.dp, MaterialTheme.colorScheme.error)
                        } else {
                            ButtonDefaults.outlinedButtonBorder(enabled = !isAnalyzingVoice)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("record_custom_voice_button"),
                    ) {
                        Icon(
                            imageVector = if (isRecording) Icons.Filled.Stop else Icons.Filled.Mic,
                            contentDescription = if (isRecording) "Stop recording" else "Record your voice",
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isRecording) "Stop (${recordSeconds}s)" else "Record Voice",
                            maxLines = 1,
                        )
                    }
                }

                // Live analyzing indicator
                if (isAnalyzingVoice) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text(
                                text = "Analyzing your voice tone, pace & pitch…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }

                // Feedback banner
                if (!voiceFeedbackMessage.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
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
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = onDismissVoiceFeedback,
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Dismiss message",
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }

                // Saved custom voice profiles
                if (savedCustomVoices.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Saved Custom Voices",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        savedCustomVoices.forEach { profile ->
                            val isSelected = activeCustomVoice?.id == profile.id
                            val isPreviewing = previewingVoiceId == profile.id
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                },
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                                    },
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
                                                if (isSelected) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.25f)
                                                }
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = if (isSelected) Icons.Filled.CheckCircle else Icons.Filled.AudioFile,
                                            contentDescription = null,
                                            tint = if (isSelected) Color.White else MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = profile.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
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
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                        } else {
                                            Icon(
                                                imageVector = Icons.Filled.PlayArrow,
                                                contentDescription = "Play ${profile.name}",
                                                tint = MaterialTheme.colorScheme.primary,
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
        }
    }
}
