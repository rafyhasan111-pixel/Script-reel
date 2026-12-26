package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoGraph
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.AspectRatioOption
import com.example.data.model.CreationMode
import com.example.data.model.StoryImageEngine
import com.example.data.model.VideoCategory
import com.example.data.model.VideoDurationTarget
import com.example.data.model.VisualSourceMode
import com.example.data.model.VisualStyle
import com.example.data.model.VoiceLanguageOption
import com.example.data.model.VoiceToneStyle
import com.example.ui.viewmodel.GenerationState
import com.example.ui.viewmodel.StudioViewModel

@Composable
fun CreateStudioScreen(
    viewModel: StudioViewModel,
    onProjectReady: (String) -> Unit,
    onOpenPhotosVault: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val creationMode by viewModel.creationMode.collectAsStateWithLifecycle()
    val videoCategory by viewModel.videoCategory.collectAsStateWithLifecycle()
    val storyImageEngine by viewModel.storyImageEngine.collectAsStateWithLifecycle()
    val promptText by viewModel.promptText.collectAsStateWithLifecycle()
    val targetDurationSeconds by viewModel.targetDurationSeconds.collectAsStateWithLifecycle()
    val voiceToneStyle by viewModel.voiceToneStyle.collectAsStateWithLifecycle()

    val scriptText by viewModel.scriptText.collectAsStateWithLifecycle()
    val aspectRatio by viewModel.aspectRatio.collectAsStateWithLifecycle()
    val visualStyle by viewModel.visualStyle.collectAsStateWithLifecycle()
    val voiceLanguage by viewModel.voiceLanguage.collectAsStateWithLifecycle()
    val selectedVoicePersona by viewModel.selectedVoicePersona.collectAsStateWithLifecycle()
    val speechRate by viewModel.speechRate.collectAsStateWithLifecycle()
    val speechPitch by viewModel.speechPitch.collectAsStateWithLifecycle()
    val voiceEngineSettings by viewModel.voiceEngineSettings.collectAsStateWithLifecycle()
    val savedCustomVoices by viewModel.savedCustomVoices.collectAsStateWithLifecycle()
    val activeCustomVoice by viewModel.activeCustomVoice.collectAsStateWithLifecycle()
    val customVoiceMode by viewModel.customVoiceMode.collectAsStateWithLifecycle()
    val isAnalyzingVoice by viewModel.isAnalyzingVoice.collectAsStateWithLifecycle()
    val previewingVoiceId by viewModel.previewingVoiceId.collectAsStateWithLifecycle()
    val voiceFeedbackMessage by viewModel.voiceFeedbackMessage.collectAsStateWithLifecycle()
    val visualSourceMode by viewModel.visualSourceMode.collectAsStateWithLifecycle()
    val showCaptions by viewModel.showCaptions.collectAsStateWithLifecycle()
    val enableAmbientMusic by viewModel.enableAmbientMusic.collectAsStateWithLifecycle()
    val attachedClips by viewModel.attachedClipUris.collectAsStateWithLifecycle()
    val vaultPhotos by viewModel.vaultPhotos.collectAsStateWithLifecycle()
    val generationState by viewModel.generationState.collectAsStateWithLifecycle()

    LaunchedEffect(generationState) {
        if (generationState is GenerationState.Ready) {
            val projectId = (generationState as GenerationState.Ready).projectId
            viewModel.resetGenerationState()
            onProjectReady(projectId)
        }
    }

    val pickClipsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 8)
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.addAttachedClips(uris)
        }
    }

    val wordCount = scriptText.trim().split(Regex("\\s+")).count { it.isNotBlank() }
    val estSeconds = (wordCount * 0.45f / speechRate).toInt().coerceAtLeast(if (wordCount > 0) 4 else 0)
    val estLabel = if (estSeconds > 0) formatDurationSeconds(estSeconds) else "0s"

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Hero Studio Banner
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(148.dp),
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_studio_hero),
                            contentDescription = "ScriptReel motion graphics studio banner",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color(0x660B0E14),
                                            Color(0xEE0B0E14),
                                        )
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(18.dp),
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                                shape = CircleShape,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AutoAwesome,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = "AI VIDEO STUDIO",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (creationMode == CreationMode.SCRIPT_TO_AI_STORY) {
                                    "Script → AI Story + Lyrics"
                                } else {
                                    when (videoCategory) {
                                        VideoCategory.DOCUMENTARY -> "Documentary Studio"
                                        VideoCategory.ANIMATION -> "2D Animation Studio"
                                        VideoCategory.ANIMATION_3D -> "3D Animation Studio"
                                        VideoCategory.MOTION_GRAPHICS -> "Motion Graphics Studio"
                                        VideoCategory.PSYCHOLOGY_REEL -> "Psychology Reel Studio"
                                        VideoCategory.DARK_TIKTOK_EDIT -> "Dark Edit Studio"
                                        VideoCategory.VECTOR_NOIR_LAWS -> "Noir Vector Studio"
                                        VideoCategory.PODCAST_AVATAR -> "Podcast Host Studio"
                                        VideoCategory.WARM_EXPLAINER_REEL -> "Explainer Reel Studio"
                                    }
                                },
                                style = MaterialTheme.typography.headlineMedium,
                                color = Color.White,
                            )
                            Text(
                                text = if (creationMode == CreationMode.SCRIPT_TO_AI_STORY) {
                                    "Split script → Generate all images (ChatGPT / Built-in AI) → Voice → Live synced lyrics video."
                                } else {
                                    videoCategory.subtitle
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFFD2DBE8),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                // Mode Selector Pill Bar
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        ModeTogglePill(
                            label = "Prompt",
                            icon = Icons.Filled.RecordVoiceOver,
                            selected = creationMode == CreationMode.PROMPT_TO_VOICE_CLIPS,
                            onClick = { viewModel.setCreationMode(CreationMode.PROMPT_TO_VOICE_CLIPS) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("mode_prompt_voice_clips"),
                        )
                        ModeTogglePill(
                            label = "Script",
                            icon = Icons.Filled.MovieCreation,
                            selected = creationMode == CreationMode.SCRIPT_TO_MOTION,
                            onClick = { viewModel.setCreationMode(CreationMode.SCRIPT_TO_MOTION) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("mode_script_motion"),
                        )
                        ModeTogglePill(
                            label = CreationMode.SCRIPT_TO_AI_STORY.label,
                            icon = Icons.Filled.AutoStories,
                            selected = creationMode == CreationMode.SCRIPT_TO_AI_STORY,
                            onClick = { viewModel.setCreationMode(CreationMode.SCRIPT_TO_AI_STORY) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("mode_script_ai_story"),
                        )
                    }
                }

                if (creationMode == CreationMode.SCRIPT_TO_AI_STORY) {
                    // AI Story 4-Step Auto Pipeline & Image Engine Card
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "AI Story Image → Voice Pipeline",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    shape = RoundedCornerShape(6.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Subtitles,
                                            contentDescription = "Live lyrics enabled",
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Text(
                                            text = "Lyrics ON",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        )
                                    }
                                }
                            }

                            Text(
                                text = "1. Split Script  →  2. Generate All Images  →  3. Create Voice  →  4. Sync Video + Live Lyrics",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                StoryImageEngine.entries.forEach { engine ->
                                    val selected = engine == storyImageEngine
                                    val isKeyMissing = engine == StoryImageEngine.CHATGPT_OPENAI && !viewModel.isOpenAiKeyConfigured
                                    Surface(
                                        shape = MaterialTheme.shapes.medium,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                        },
                                        border = BorderStroke(
                                            width = if (selected) 1.5.dp else 1.dp,
                                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(74.dp)
                                            .clip(MaterialTheme.shapes.medium)
                                            .clickable { viewModel.setStoryImageEngine(engine) }
                                            .testTag("story_image_engine_${engine.name}"),
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                text = engine.label,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = if (isKeyMissing) "Needs OPENAI_API_KEY" else "Ready",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (isKeyMissing) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                            if (storyImageEngine == StoryImageEngine.CHATGPT_OPENAI && !viewModel.isOpenAiKeyConfigured) {
                                Text(
                                    text = "ChatGPT image generation-er jonno AI Studio Secrets panel-e OPENAI_API_KEY add korun, athoba key charai chalate 'Built-in AI' select korun.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                } else {
                // Video Type Selector Card (Documentary / 2D Animation / 3D Animation / Motion Graphics / Psychology Reel)
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Video Type",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(6.dp),
                            ) {
                                Text(
                                    text = videoCategory.shortTag,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            val gridRows = listOf(
                                listOf(VideoCategory.VECTOR_NOIR_LAWS, VideoCategory.WARM_EXPLAINER_REEL),
                                listOf(VideoCategory.ANIMATION, VideoCategory.ANIMATION_3D),
                                listOf(VideoCategory.DOCUMENTARY, VideoCategory.MOTION_GRAPHICS),
                                listOf(VideoCategory.PSYCHOLOGY_REEL, VideoCategory.DARK_TIKTOK_EDIT),
                            )
                            gridRows.forEach { rowItems ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    rowItems.forEach { cat ->
                                        VideoCategoryOptionCard(
                                            category = cat,
                                            selected = cat == videoCategory,
                                            showSubtitle = rowItems.size == 1,
                                            onClick = { viewModel.setVideoCategory(cat) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("video_category_${cat.name}"),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                }

                if (creationMode == CreationMode.PROMPT_TO_VOICE_CLIPS) {
                    // Quick Prompt Starters
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Quick Topic Prompts",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            viewModel.promptPresets.forEach { preset ->
                                AssistChip(
                                    onClick = { viewModel.applyPromptPreset(preset) },
                                    label = {
                                        Text(
                                            text = preset.label,
                                            style = MaterialTheme.typography.labelLarge,
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.RecordVoiceOver,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    },
                                    colors = AssistChipDefaults.assistChipColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                        labelColor = MaterialTheme.colorScheme.onSurface,
                                        leadingIconContentColor = MaterialTheme.colorScheme.primary,
                                    ),
                                    modifier = Modifier.testTag("prompt_preset_${preset.label}"),
                                )
                            }
                        }
                    }

                    // Prompt Composer Card
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Your Video Prompt",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    shape = RoundedCornerShape(8.dp),
                                ) {
                                    Text(
                                        text = "No Clips • Auto",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = promptText,
                                onValueChange = viewModel::updatePromptText,
                                placeholder = {
                                    Text(
                                        text = stringResource(R.string.prompt_input_hint),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                    )
                                },
                                minLines = 3,
                                maxLines = 6,
                                shape = MaterialTheme.shapes.medium,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                                    focusedContainerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.6f),
                                    unfocusedContainerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.4f),
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("prompt_input_field"),
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                SectionLabel(
                                    icon = Icons.Outlined.Timer,
                                    title = "Target Duration",
                                )
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(8.dp),
                                ) {
                                    Text(
                                        text = if (targetDurationSeconds <= 0) "Auto • Script" else formatDurationSeconds(targetDurationSeconds),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                VideoDurationTarget.entries.forEach { target ->
                                    FilterChip(
                                        selected = target.targetSeconds == targetDurationSeconds,
                                        onClick = { viewModel.setDurationTarget(target) },
                                        label = { Text(target.label) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        ),
                                        modifier = Modifier.testTag("duration_chip_${target.name}"),
                                    )
                                }
                            }
                            if (targetDurationSeconds <= 0) {
                                Text(
                                    text = "Video duration will automatically match the exact spoken length of your generated script.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                Column {
                                    Slider(
                                        value = targetDurationSeconds.coerceIn(15, 600).toFloat(),
                                        onValueChange = { viewModel.setCustomDurationSeconds(it.toInt()) },
                                        valueRange = 15f..600f,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("duration_slider"),
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = "15s",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Text(
                                            text = if (targetDurationSeconds >= 240) {
                                                "Long Video • Multi-Chapter Auto"
                                            } else {
                                                "Custom length up to 10 min"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (targetDurationSeconds >= 240) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                        )
                                        Text(
                                            text = "10m",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }

                            SectionLabel(
                                icon = Icons.Outlined.RecordVoiceOver,
                                title = "Voice Storytelling Tone",
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                VoiceToneStyle.entries.forEach { tone ->
                                    FilterChip(
                                        selected = tone == voiceToneStyle,
                                        onClick = { viewModel.setVoiceToneStyle(tone) },
                                        label = { Text(tone.label) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                        ),
                                        modifier = Modifier.testTag("tone_chip_${tone.name}"),
                                    )
                                }
                            }
                        }
                    }
                } else {
                    // Quick Script Ideas
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Quick Starters",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            viewModel.presets.forEach { preset ->
                                AssistChip(
                                    onClick = { viewModel.applyPreset(preset) },
                                    label = {
                                        Text(
                                            text = preset.label,
                                            style = MaterialTheme.typography.labelLarge,
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.MovieCreation,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    },
                                    colors = AssistChipDefaults.assistChipColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                        labelColor = MaterialTheme.colorScheme.onSurface,
                                        leadingIconContentColor = MaterialTheme.colorScheme.secondary,
                                    ),
                                    modifier = Modifier.testTag("preset_chip_${preset.label}"),
                                )
                            }
                        }
                    }

                    // Script Editor Card
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Your Video Script",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(8.dp),
                                ) {
                                    Text(
                                        text = "$wordCount words • ~$estLabel",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = scriptText,
                                onValueChange = viewModel::updateScriptText,
                                placeholder = {
                                    Text(
                                        text = stringResource(R.string.script_input_hint),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                    )
                                },
                                minLines = 5,
                                maxLines = 9,
                                shape = MaterialTheme.shapes.medium,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                                    focusedContainerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.6f),
                                    unfocusedContainerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.4f),
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("script_input_field"),
                            )

                            if (scriptText.isNotBlank()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                ) {
                                    IconButton(
                                        onClick = { viewModel.updateScriptText("") },
                                        modifier = Modifier.testTag("clear_script_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = "Clear script",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Optional Personal Clips Card (shared by both modes)
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Custom Clips (Optional)",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = "Optional: leave empty for auto AI Art or pure motion graphics with zero stock clips.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            OutlinedButton(
                                onClick = {
                                    pickClipsLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                    )
                                },
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.testTag("attach_clips_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.VideoLibrary,
                                    contentDescription = "Attach personal video or image clips",
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (attachedClips.isEmpty()) {
                                        stringResource(R.string.attach_clips_cta)
                                    } else {
                                        "${attachedClips.size} Clip(s)"
                                    }
                                )
                            }
                        }

                        if (attachedClips.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                attachedClips.forEachIndexed { idx, uri ->
                                    InputChipBadge(
                                        label = "Clip #${idx + 1}",
                                        onRemove = { viewModel.removeAttachedClip(uri) },
                                    )
                                }
                            }
                        }
                    }
                }

                // Aspect Ratio & Visual Style
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        SectionLabel(
                            icon = Icons.Outlined.AspectRatio,
                            title = "Video Format",
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            AspectRatioOption.entries.forEach { option ->
                                val selected = option == aspectRatio
                                FilterChip(
                                    selected = selected,
                                    onClick = { viewModel.setAspectRatio(option) },
                                    label = { Text(option.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("ratio_chip_${option.name}"),
                                )
                            }
                        }

                        SectionLabel(
                            icon = Icons.Outlined.Palette,
                            title = "Color & Caption Theme",
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            VisualStyle.entries.forEach { style ->
                                val selected = style == visualStyle
                                FilterChip(
                                    selected = selected,
                                    onClick = { viewModel.setVisualStyle(style) },
                                    leadingIcon = {
                                        Box(
                                            modifier = Modifier
                                                .size(12.dp)
                                                .clip(CircleShape)
                                                .background(Color(style.primaryHex))
                                        )
                                    },
                                    label = { Text(style.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    ),
                                    modifier = Modifier.testTag("style_chip_${style.name}"),
                                )
                            }
                        }

                        // Visual Source Selector (shared across Prompt & Script modes)
                        Text(
                            text = "Visuals Source",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            VisualSourceMode.entries.forEach { source ->
                                val selected = source == visualSourceMode
                                FilterChip(
                                    selected = selected,
                                    onClick = { viewModel.setVisualSourceMode(source) },
                                    label = {
                                        Text(
                                            text = source.label,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    ),
                                    modifier = Modifier.testTag("visual_source_${source.name}"),
                                )
                            }
                        }
                        Text(
                            text = when (visualSourceMode) {
                                VisualSourceMode.PRESENTER_VIDEO -> "Full-bleed 16:9 YouTube host video with zero black bars, looped automatically to match your exact voiceover length (supports up to 15 min)."
                                VisualSourceMode.AI_ART -> "Zero stock clips: generates custom dark editorial AI art per beat (uses rich animated motion graphics if offline)."
                                VisualSourceMode.MY_PHOTOS -> "AI reads your script to pick the best photos, smart zoom / no-zoom motion, and live synced lyrics."
                                VisualSourceMode.MOTION_ONLY -> "Zero clips & instant build: pure animated dark/kinetic motion graphics synced strictly to your script."
                                VisualSourceMode.SMART_MIX -> "AI Director mixes bespoke AI Art with optional web stock footage per beat."
                                VisualSourceMode.REAL_CLIPS -> "Optional: searches web stock clips instead of AI artwork."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (visualSourceMode == VisualSourceMode.MY_PHOTOS) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (vaultPhotos.isEmpty()) {
                                    MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)
                                } else {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (vaultPhotos.isEmpty()) {
                                        MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
                                    } else {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                    },
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (vaultPhotos.isEmpty()) {
                                                "No saved photos yet"
                                            } else {
                                                "${vaultPhotos.size} Gallery photo(s) ready for AI"
                                            },
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = if (vaultPhotos.isEmpty()) {
                                                "Upload photos in Photos tab first so AI can pick them."
                                            } else {
                                                "AI matches mood & meaning to each scene automatically."
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    OutlinedButton(
                                        onClick = onOpenPhotosVault,
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("open_photo_vault_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.PhotoLibrary,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (vaultPhotos.isEmpty()) "Add Photos" else "Manage",
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Dark Ambient Music",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = "Subtle suspense drone & low beat under the voiceover.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Switch(
                                checked = enableAmbientMusic,
                                onCheckedChange = viewModel::setEnableAmbientMusic,
                                modifier = Modifier.testTag("ambient_music_switch"),
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Show Bottom Captions",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = "Keep Off for ultra-clean Viral Box / Dark Frame look.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Switch(
                                checked = showCaptions,
                                onCheckedChange = viewModel::setShowCaptions,
                                modifier = Modifier.testTag("captions_switch"),
                            )
                        }
                    }
                }

                // R8 Documentary Studio Voice Engine (17 Real AI Voices + 48 Laws Mode + Custom Voice)
                val recommendedVoices = androidx.compose.runtime.remember(
                    creationMode,
                    promptText,
                    scriptText,
                    visualStyle,
                    voiceLanguage,
                    voiceToneStyle,
                    voiceEngineSettings.is48LawsCinematicMode,
                ) {
                    viewModel.recommendedVoicesForCurrentInput()
                }
                VoiceStudioSection(
                    voiceLanguage = voiceLanguage,
                    selectedPersona = selectedVoicePersona,
                    recommendedVoices = recommendedVoices,
                    speechRate = speechRate,
                    speechPitch = speechPitch,
                    engineSettings = voiceEngineSettings,
                    savedCustomVoices = savedCustomVoices,
                    activeCustomVoice = activeCustomVoice,
                    customVoiceMode = customVoiceMode,
                    isAnalyzingVoice = isAnalyzingVoice,
                    previewingVoiceId = previewingVoiceId,
                    voiceFeedbackMessage = voiceFeedbackMessage,
                    onSelectLanguage = viewModel::setVoiceLanguage,
                    onSelectPersona = viewModel::selectVoicePersona,
                    onPreviewPersona = viewModel::previewVoice,
                    onSpeechRateChange = viewModel::setSpeechRate,
                    onSpeechPitchChange = viewModel::setSpeechPitch,
                    onToggle48LawsMode = viewModel::set48LawsCinematicMode,
                    onVoiceVolumeChange = viewModel::setVoiceVolume,
                    onEmotionIntensityChange = viewModel::setEmotionIntensity,
                    onPauseDurationChange = viewModel::setPauseDurationMs,
                    onPronunciationHintChange = viewModel::setPronunciationHint,
                    onNaturalSpeechModeChange = viewModel::setNaturalSpeechMode,
                    onDramaticDeliveryModeChange = viewModel::setDramaticDeliveryMode,
                    onSelectCustomVoiceMode = viewModel::setCustomVoiceMode,
                    onImportCustomVoiceUri = viewModel::importCustomVoiceUri,
                    onRecordedCustomVoiceFile = viewModel::addRecordedCustomVoice,
                    onSelectCustomVoice = viewModel::selectCustomVoice,
                    onPreviewCustomVoice = viewModel::previewCustomVoice,
                    onDeleteCustomVoice = viewModel::deleteCustomVoice,
                    onDismissVoiceFeedback = viewModel::clearVoiceFeedback,
                )

                // Error Banner if generation failed
                if (generationState is GenerationState.Error) {
                    val errState = generationState as GenerationState.Error
                    val context = LocalContext.current
                    Surface(
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = errState.message,
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(onClick = viewModel::resetGenerationState) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Dismiss error",
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                            if (!errState.debugToken.isNullOrBlank()) {
                                val tokenValue = errState.debugToken
                                Surface(
                                    color = MaterialTheme.colorScheme.background.copy(alpha = 0.85f),
                                    shape = MaterialTheme.shapes.small,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = tokenValue,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        clipboard.setPrimaryClip(ClipData.newPlainText("App Check Debug Token", tokenValue))
                                        Toast.makeText(context, "Debug token copied", Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("copy_debug_token_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ContentCopy,
                                        contentDescription = "Copy debug token",
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Copy Debug Token")
                                }
                            }
                        }
                    }
                }

                // Primary Generate CTA
                Button(
                    onClick = viewModel::generateCurrentMode,
                    enabled = generationState !is GenerationState.Processing,
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    contentPadding = PaddingValues(vertical = 16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("generate_video_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.GraphicEq,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = when (creationMode) {
                            CreationMode.PROMPT_TO_VOICE_CLIPS -> stringResource(R.string.generate_voice_clips_cta)
                            CreationMode.SCRIPT_TO_MOTION -> stringResource(R.string.generate_video_cta)
                            CreationMode.SCRIPT_TO_AI_STORY -> "Generate Images → Voice → Video"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }

        // Fullscreen Processing Overlay
        AnimatedVisibility(
            visible = generationState is GenerationState.Processing,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            val state = generationState as? GenerationState.Processing
            if (state != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xE6080B10)),
                    contentAlignment = Alignment.Center,
                ) {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .padding(24.dp)
                            .widthIn(max = 420.dp)
                            .fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(56.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.AutoAwesome,
                                        contentDescription = "Generating video",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(28.dp),
                                    )
                                }
                            }
                            Text(
                                text = "Step ${state.stepIndex} of ${state.totalSteps}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                            Text(
                                text = state.label,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            LinearProgressIndicator(
                                progress = { state.progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(CircleShape),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeTogglePill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)) else null,
        modifier = modifier
            .height(48.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun VideoCategoryOptionCard(
    category: VideoCategory,
    selected: Boolean,
    showSubtitle: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val icon = when (category) {
        VideoCategory.DOCUMENTARY -> Icons.Filled.MovieCreation
        VideoCategory.ANIMATION -> Icons.Filled.Animation
        VideoCategory.ANIMATION_3D -> Icons.Filled.ViewInAr
        VideoCategory.MOTION_GRAPHICS -> Icons.Filled.AutoGraph
        VideoCategory.PSYCHOLOGY_REEL -> Icons.Filled.Psychology
        VideoCategory.DARK_TIKTOK_EDIT -> Icons.Filled.Bolt
        VideoCategory.VECTOR_NOIR_LAWS -> Icons.Filled.AccountBalance
        VideoCategory.PODCAST_AVATAR -> Icons.Filled.RecordVoiceOver
        VideoCategory.WARM_EXPLAINER_REEL -> Icons.Filled.Lightbulb
    }
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        },
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
        ),
        modifier = modifier
            .height(if (showSubtitle) 82.dp else 74.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = category.label,
                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                Surface(
                    color = if (selected) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    shape = RoundedCornerShape(4.dp),
                ) {
                    Text(
                        text = category.shortTag,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
            }
            Column {
                Text(
                    text = category.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (showSubtitle) {
                    Text(
                        text = category.subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun InputChipBadge(
    label: String,
    onRemove: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 10.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            IconButton(onClick = onRemove) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Remove $label",
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
    }
}

private fun formatDurationSeconds(seconds: Int): String {
    val safe = seconds.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return when {
        mins == 0 -> "${secs}s"
        secs == 0 -> "${mins}m 00s"
        else -> "${mins}m %02ds".format(secs)
    }
}
