package com.example.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaPlayer
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.media.DarkAmbientAudioBed
import com.example.data.media.MotionGraphicsRenderer
import com.example.data.media.PsychologyAnimations
import com.example.data.model.BackgroundSoundCue
import com.example.data.model.CameraMovement
import com.example.data.model.CustomVoiceMode
import com.example.data.model.MotionTemplate
import com.example.data.model.NarrationEmotion
import com.example.data.model.PsychologyAnimationType
import com.example.data.model.SceneItem
import com.example.data.model.TransitionType
import com.example.data.model.VideoProject
import com.example.ui.viewmodel.ClipSearchState
import com.example.ui.viewmodel.ExportState
import com.example.ui.viewmodel.StudioViewModel
import kotlinx.coroutines.delay
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoPreviewScreen(
    projectId: String,
    viewModel: StudioViewModel,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)

    val project by viewModel.observeProject(projectId).collectAsStateWithLifecycle(initialValue = null)
    val exportState by viewModel.exportState.collectAsStateWithLifecycle()
    val clipSearchState by viewModel.clipSearchState.collectAsStateWithLifecycle()
    val sceneEditMessage by viewModel.sceneEditMessage.collectAsStateWithLifecycle()
    val isSceneUpdating by viewModel.isSceneUpdating.collectAsStateWithLifecycle()
    val isRevoicing by viewModel.isRevoicing.collectAsStateWithLifecycle()
    val revoiceProgress by viewModel.revoiceProgress.collectAsStateWithLifecycle()
    val revoiceStatusText by viewModel.revoiceStatusText.collectAsStateWithLifecycle()
    val previewingVoiceId by viewModel.previewingVoiceId.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    LaunchedEffect(sceneEditMessage) {
        sceneEditMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSceneEditMessage()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.resetExportState()
        }
    }

    val currentProject = project
    if (currentProject == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator()
        }
        return
    }

    val isPodcastHostStyle = currentProject.visualStyle == com.example.data.model.VisualStyle.PODCAST_TALKING_HEAD
    var presenterVideoFile by remember { mutableStateOf<File?>(null) }
    LaunchedEffect(isPodcastHostStyle) {
        if (isPodcastHostStyle && presenterVideoFile == null) {
            presenterVideoFile = com.example.data.media.PodcastPresenterEngine.ensureVideoFileAsync(context)
        }
    }

    // Load cached clip frames windowed around active scene to keep RAM low on long videos
    val sceneFramesMap = remember { mutableStateMapOf<String, List<Bitmap>>() }
    var activeSceneIdx by remember { mutableIntStateOf(0) }
    LaunchedEffect(currentProject.scenes, activeSceneIdx, isPodcastHostStyle) {
        if (isPodcastHostStyle) return@LaunchedEffect
        val scenesList = currentProject.scenes
        val windowIndices = (maxOf(0, activeSceneIdx - 1)..minOf(scenesList.lastIndex, activeSceneIdx + 1)).toSet()
        val keepIds = windowIndices.map { scenesList[it].id }.toSet()
        sceneFramesMap.keys.toList().forEach { id ->
            if (id !in keepIds) {
                sceneFramesMap.remove(id)
            }
        }
        windowIndices.forEach { idx ->
            val scene = scenesList[idx]
            if (scene.photoBeats.isEmpty() && !sceneFramesMap.containsKey(scene.id)) {
                val frames = viewModel.clipMatcherService.loadFramesForScene(
                    localPath = scene.clipLocalPath,
                    userPickedUri = scene.userPickedUri,
                    frameCount = 12,
                )
                sceneFramesMap[scene.id] = frames
            }
        }
    }

    // Playback timing & voiceover audio sync
    val scenes = currentProject.scenes
    val totalDurationMs = remember(scenes) { scenes.sumOf { it.durationMs }.coerceAtLeast(1000L) }
    var isPlaying by remember { mutableStateOf(true) }
    var playheadMs by remember { mutableLongStateOf(0L) }
    var lastSpokenSceneId by remember { mutableStateOf<String?>(null) }

    val mediaPlayer = remember { MediaPlayer() }
    val ambientPlayer = remember { MediaPlayer() }
    var ambientPrepared by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { mediaPlayer.stop() }
            runCatching { mediaPlayer.release() }
            runCatching { ambientPlayer.stop() }
            runCatching { ambientPlayer.release() }
            viewModel.voiceoverSynthesizer.stopLiveSpeech()
        }
    }

    LaunchedEffect(isPlaying, currentProject.enableAmbientMusic) {
        if (!currentProject.enableAmbientMusic || !isPlaying) {
            runCatching { if (ambientPlayer.isPlaying) ambientPlayer.pause() }
            return@LaunchedEffect
        }
        runCatching {
            if (!ambientPrepared) {
                val loopFile = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    DarkAmbientAudioBed.getOrCreatePreviewLoopWav(context)
                }
                ambientPlayer.reset()
                ambientPlayer.setDataSource(loopFile.absolutePath)
                ambientPlayer.isLooping = true
                ambientPlayer.setVolume(0.24f, 0.24f)
                ambientPlayer.prepare()
                ambientPrepared = true
            }
            if (!ambientPlayer.isPlaying) {
                ambientPlayer.start()
            }
        }
    }

    // Determine active scene from playheadMs
    val (computedSceneIdx, activeSceneStartMs) = remember(playheadMs, scenes) {
        var acc = 0L
        var foundIdx = 0
        var foundStart = 0L
        for (i in scenes.indices) {
            if (playheadMs >= acc) {
                foundIdx = i
                foundStart = acc
            }
            acc += scenes[i].durationMs
        }
        foundIdx to foundStart
    }
    LaunchedEffect(computedSceneIdx) {
        activeSceneIdx = computedSceneIdx
    }
    val activeScene = scenes.getOrNull(computedSceneIdx)

    val isDirectNarration = currentProject.customVoiceMode == CustomVoiceMode.DIRECT_NARRATION &&
        !currentProject.customVoiceAudioPath.isNullOrBlank() &&
        File(currentProject.customVoiceAudioPath).exists()
    var directPlayerPreparedPath by remember { mutableStateOf<String?>(null) }

    // Synchronize voiceover playback when scene changes, voice file updates, or direct full narration is active
    LaunchedEffect(
        isPlaying,
        activeScene?.id,
        activeScene?.voiceoverWavPath,
        currentProject.voiceVolume,
        isDirectNarration,
        currentProject.customVoiceAudioPath,
    ) {
        if (!isPlaying || activeScene == null) {
            runCatching { if (mediaPlayer.isPlaying) mediaPlayer.pause() }
            viewModel.voiceoverSynthesizer.stopLiveSpeech()
            if (!isPlaying) lastSpokenSceneId = null
            return@LaunchedEffect
        }

        if (isDirectNarration) {
            val path = currentProject.customVoiceAudioPath!!
            runCatching {
                if (directPlayerPreparedPath != path) {
                    mediaPlayer.reset()
                    mediaPlayer.setDataSource(path)
                    mediaPlayer.prepare()
                    directPlayerPreparedPath = path
                }
                val previewVol = currentProject.voiceVolume.coerceIn(0.4f, 1.0f)
                mediaPlayer.setVolume(previewVol, previewVol)
                val targetMs = playheadMs.toInt().coerceIn(0, (mediaPlayer.duration - 100).coerceAtLeast(0))
                if (kotlin.math.abs(mediaPlayer.currentPosition - targetMs) > 600 || !mediaPlayer.isPlaying) {
                    mediaPlayer.seekTo(targetMs)
                    mediaPlayer.start()
                }
            }
            return@LaunchedEffect
        }

        directPlayerPreparedPath = null
        val activePlaybackKey = "${activeScene.id}|${activeScene.voiceoverWavPath.orEmpty()}"
        if (lastSpokenSceneId != activePlaybackKey) {
            lastSpokenSceneId = activePlaybackKey
            val wavPath = activeScene.voiceoverWavPath
            if (!wavPath.isNullOrBlank() && File(wavPath).exists()) {
                runCatching {
                    mediaPlayer.reset()
                    mediaPlayer.setDataSource(wavPath)
                    val previewVol = currentProject.voiceVolume.coerceIn(0.4f, 1.0f)
                    mediaPlayer.setVolume(previewVol, previewVol)
                    mediaPlayer.prepare()
                    mediaPlayer.start()
                }.onFailure {
                    viewModel.voiceoverSynthesizer.speakLive(
                        text = activeScene.narrationText,
                        localeTag = currentProject.detectedLocaleTag,
                        speechRate = currentProject.speechRate,
                        speechPitch = currentProject.speechPitch,
                        persona = currentProject.voicePersona,
                    )
                }
            } else {
                viewModel.voiceoverSynthesizer.speakLive(
                    text = activeScene.narrationText,
                    localeTag = currentProject.detectedLocaleTag,
                    speechRate = currentProject.speechRate,
                    speechPitch = currentProject.speechPitch,
                    persona = currentProject.voicePersona,
                )
            }
        }
    }

    // 30fps playback clock
    LaunchedEffect(isPlaying, totalDurationMs, isDirectNarration) {
        if (!isPlaying) return@LaunchedEffect
        var lastTick = System.currentTimeMillis()
        while (isPlaying) {
            delay(33L)
            val now = System.currentTimeMillis()
            val delta = (now - lastTick).coerceIn(0L, 120L)
            lastTick = now
            val next = playheadMs + delta
            if (next >= totalDurationMs) {
                playheadMs = 0L
                lastSpokenSceneId = null
                if (isDirectNarration) {
                    runCatching {
                        mediaPlayer.seekTo(0)
                        mediaPlayer.start()
                    }
                }
            } else {
                playheadMs = next
            }
        }
    }

    var editingScene by remember { mutableStateOf<SceneItem?>(null) }
    var showEditVoiceSheet by remember { mutableStateOf(false) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = currentProject.title,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val voiceLabel = if (isDirectNarration) "Custom Voice" else currentProject.voicePersona.displayName
                        Text(
                            text = "${currentProject.videoCategory.shortTag} • ${currentProject.aspectRatio.tag} • $voiceLabel • ${scenes.size} scenes",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("preview_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showEditVoiceSheet = true },
                        modifier = Modifier.testTag("edit_voice_top_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = "Edit Voice",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Live Motion Graphics Canvas Player
                val ratioFloat = currentProject.aspectRatio.width.toFloat() / currentProject.aspectRatio.height.toFloat()
                val maxPreviewHeight = if (ratioFloat < 1f) 420.dp else 260.dp

                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .height(maxPreviewHeight)
                            .aspectRatio(ratioFloat)
                            .clip(MaterialTheme.shapes.large)
                            .clickable { isPlaying = !isPlaying }
                            .testTag("video_preview_canvas"),
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            if (activeScene != null) {
                                val sceneElapsed = (playheadMs - activeSceneStartMs).coerceAtLeast(0L)
                                val sceneProgress = (sceneElapsed.toFloat() / activeScene.durationMs.coerceAtLeast(1L))
                                    .coerceIn(0f, 1f)
                                val globalProgress = (playheadMs.toFloat() / totalDurationMs.toFloat())
                                    .coerceIn(0f, 1f)
                                val frames = sceneFramesMap[activeScene.id].orEmpty()

                                if (isPodcastHostStyle) {
                                    // Instant native 24fps hardware-decoded looping presenter video (zero frame caching wait!)
                                    val hostFile = presenterVideoFile
                                    if (hostFile != null) {
                                        PresenterLoopVideoView(
                                            videoFile = hostFile,
                                            isPlaying = isPlaying,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(Color.Black),
                                        )
                                    }
                                    // Crisp transparent overlay for bold word-by-word purple-pill captions
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        drawIntoCanvas { canvas ->
                                            com.example.data.media.PodcastPresenterEngine.drawCaptionsOverlay(
                                                canvas = canvas.nativeCanvas,
                                                w = size.width,
                                                h = size.height,
                                                scene = activeScene,
                                                sceneProgress = sceneProgress,
                                                showCaptions = currentProject.showCaptions,
                                            )
                                        }
                                    }
                                } else {
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        drawIntoCanvas { canvas ->
                                            MotionGraphicsRenderer.drawSceneFrame(
                                                canvas = canvas.nativeCanvas,
                                                width = size.width.toInt(),
                                                height = size.height.toInt(),
                                                scene = activeScene,
                                                visualStyle = currentProject.visualStyle,
                                                frames = frames,
                                                sceneProgress = sceneProgress,
                                                globalProgress = globalProgress,
                                                sceneNumber = computedSceneIdx,
                                                totalScenes = scenes.size,
                                                isRealClipsFocus = !activeScene.clipLocalPath.isNullOrBlank() ||
                                                    !activeScene.userPickedUri.isNullOrBlank(),
                                                headerTitle = currentProject.title,
                                                headerSubtitle = currentProject.headerSubtitle,
                                                showCaptions = currentProject.showCaptions,
                                                lyricsMode = currentProject.hasLyricsMode,
                                                prevSceneLastBeat = scenes.getOrNull(computedSceneIdx - 1)?.photoBeats?.lastOrNull(),
                                                globalElapsedMs = playheadMs,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Playback Transport Bar
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            IconButton(
                                onClick = { isPlaying = !isPlaying },
                                modifier = Modifier.testTag("play_pause_button"),
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause preview" else "Play preview",
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }

                            Slider(
                                value = playheadMs.toFloat(),
                                onValueChange = { newMs ->
                                    playheadMs = newMs.toLong()
                                    lastSpokenSceneId = null
                                    if (isDirectNarration && directPlayerPreparedPath != null) {
                                        runCatching {
                                            mediaPlayer.seekTo(newMs.toInt().coerceIn(0, (mediaPlayer.duration - 100).coerceAtLeast(0)))
                                        }
                                    }
                                },
                                valueRange = 0f..totalDurationMs.toFloat(),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("timeline_scrubber"),
                            )

                            Text(
                                text = "${formatTimeMs(playheadMs)} / ${formatTimeMs(totalDurationMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                    }
                }

                // Post-Generation Voice Editor Card
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Voiceover",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = if (isDirectNarration) {
                                        "Custom Recording"
                                    } else {
                                        currentProject.voicePersona.displayName
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val toneLabel = when {
                                    currentProject.speechPitch <= 0.78f -> "Extra Deep"
                                    currentProject.speechPitch <= 0.92f -> "Deep"
                                    currentProject.speechPitch > 1.24f -> "Thin"
                                    currentProject.speechPitch > 1.06f -> "Light"
                                    else -> "Normal"
                                }
                                Text(
                                    text = "$toneLabel (${"%.2f".format(currentProject.speechPitch)}x) • Speed ${"%.2f".format(currentProject.speechRate)}x",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            OutlinedButton(
                                onClick = { showEditVoiceSheet = true },
                                enabled = !isRevoicing,
                                modifier = Modifier.testTag("edit_voice_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Edit,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Edit Voice")
                            }
                        }
                        if (isRevoicing) {
                            LinearProgressIndicator(
                                progress = { revoiceProgress.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Text(
                                text = revoiceStatusText.ifBlank { "Updating voice…" },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }

                // Export / Share MP4 Actions
                ExportSectionCard(
                    project = currentProject,
                    exportState = exportState,
                    onExportMp4 = { viewModel.exportMp4(currentProject) },
                    onSaveGallery = { mp4Path -> viewModel.saveExportedVideoToGallery(currentProject, mp4Path) },
                    onShareMp4 = { mp4Path ->
                        val file = File(mp4Path)
                        if (file.exists()) {
                            val uri = FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.fileprovider",
                                file,
                            )
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "video/mp4"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Share ScriptReel Video"))
                        }
                    },
                )

                // AI Director Analysis & Quality Control Summary
                if (currentProject.directorNotes.isNotBlank() || currentProject.qcSummary.isNotBlank()) {
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        ),
                        border = BorderStroke(
                            1.dp,
                            if (currentProject.isPower48Theme) Color(0xFFD4AF37).copy(alpha = 0.55f)
                            else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                        ),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "AI Director & QC Plan",
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                if (currentProject.isPower48Theme) {
                                    Surface(
                                        color = Color(0xFF0A162C),
                                        shape = RoundedCornerShape(6.dp),
                                        border = BorderStroke(1.dp, Color(0xFFD4AF37).copy(alpha = 0.7f)),
                                    ) {
                                        Text(
                                            text = "48 Laws Navy",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFFD4AF37),
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                            }
                            if (currentProject.directorNotes.isNotBlank()) {
                                Text(
                                    text = currentProject.directorNotes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (currentProject.qcSummary.isNotBlank()) {
                                Text(
                                    text = currentProject.qcSummary,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary,
                                )
                            }
                        }
                    }
                }

                // Scene Storyboard Cards (Tap any scene to jump or edit!)
                Text(
                    text = "Storyboard Scenes (Tap to jump, Edit to customize clip/motion)",
                    style = MaterialTheme.typography.titleMedium,
                )

                scenes.forEachIndexed { idx, scene ->
                    val isCurrent = idx == computedSceneIdx
                    val sceneStartMs = scenes.take(idx).sumOf { it.durationMs }
                    SceneTimelineCard(
                        scene = scene,
                        index = idx,
                        isActive = isCurrent,
                        onJump = {
                            playheadMs = sceneStartMs
                            lastSpokenSceneId = null
                            if (isDirectNarration && directPlayerPreparedPath != null) {
                                runCatching {
                                    mediaPlayer.seekTo(sceneStartMs.toInt().coerceIn(0, (mediaPlayer.duration - 100).coerceAtLeast(0)))
                                }
                            }
                            isPlaying = true
                        },
                        onEdit = {
                            isPlaying = false
                            editingScene = scene
                            viewModel.searchClipsForScene(scene.clipSearchQuery)
                        },
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    if (showEditVoiceSheet) {
        LaunchedEffect(Unit) { isPlaying = false }
        EditVoiceBottomSheet(
            project = currentProject,
            isRevoicing = isRevoicing,
            revoiceProgress = revoiceProgress,
            revoiceStatusText = revoiceStatusText,
            previewingVoiceId = previewingVoiceId,
            onPreviewVoice = { persona, rate, pitch ->
                viewModel.previewVoiceWithSettings(
                    persona = persona,
                    localeTag = currentProject.detectedLocaleTag,
                    speechRate = rate,
                    speechPitch = pitch,
                )
            },
            onStopPreview = { viewModel.stopVoicePreview() },
            onApply = { persona, rate, pitch, volume ->
                viewModel.revoiceProject(
                    project = currentProject,
                    persona = persona,
                    speechRate = rate,
                    speechPitch = pitch,
                    voiceVolume = volume,
                    onComplete = {
                        showEditVoiceSheet = false
                        playheadMs = 0L
                        lastSpokenSceneId = null
                        isPlaying = true
                    },
                )
            },
            onDismiss = { showEditVoiceSheet = false },
        )
    }

    // Scene Editor Modal Sheet
    val targetScene = editingScene?.let { sel ->
        currentProject.scenes.find { it.id == sel.id } ?: sel
    }
    if (targetScene != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { editingScene = null },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            SceneEditorSheetContent(
                project = currentProject,
                scene = targetScene,
                clipSearchState = clipSearchState,
                isUpdating = isSceneUpdating,
                onSaveDetails = { headline, sub, narration, template, transition, psychAnim, camera, soundCue, emotion ->
                    viewModel.updateSceneDetails(
                        project = currentProject,
                        sceneId = targetScene.id,
                        headline = headline,
                        subtitle = sub,
                        narration = narration,
                        motionTemplate = template,
                        transitionType = transition,
                        psychologyAnimation = psychAnim,
                        cameraMovement = camera,
                        backgroundSoundCue = soundCue,
                        narrationEmotion = emotion,
                    )
                },
                onSearchClips = { query -> viewModel.searchClipsForScene(query) },
                onSelectClipCandidate = { candidate ->
                    viewModel.applyClipCandidateToScene(currentProject, targetScene.id, candidate)
                },
                onPickUserMedia = { uri ->
                    viewModel.applyUserPickedMediaToScene(currentProject, targetScene.id, uri)
                },
                onGenerateAiArt = {
                    viewModel.generateAiArtworkForScene(currentProject, targetScene.id)
                },
                onAutoPickVisual = {
                    viewModel.autoPickVisualForScene(currentProject, targetScene.id)
                },
                onClose = { editingScene = null },
            )
        }
    }
}

@Composable
private fun ExportSectionCard(
    project: VideoProject,
    exportState: ExportState,
    onExportMp4: () -> Unit,
    onSaveGallery: (String) -> Unit,
    onShareMp4: (String) -> Unit,
) {
    val existingMp4 = project.exportedMp4Path?.takeIf { File(it).exists() }
    val activeMp4 = (exportState as? ExportState.Done)?.mp4Path ?: existingMp4

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (exportState) {
                is ExportState.Exporting -> {
                    Text(
                        text = exportState.status,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                    LinearProgressIndicator(
                        progress = { exportState.progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(CircleShape),
                    )
                }

                is ExportState.Error -> {
                    Text(
                        text = exportState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Button(
                        onClick = onExportMp4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("retry_export_mp4_button"),
                    ) {
                        Text("Retry MP4 Export")
                    }
                }

                else -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = onExportMp4,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("export_mp4_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.VideoFile,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (activeMp4 == null) stringResource(R.string.export_mp4_cta) else "Re-Render MP4")
                        }

                        if (activeMp4 != null) {
                            OutlinedButton(
                                onClick = { onSaveGallery(activeMp4) },
                                modifier = Modifier.testTag("save_gallery_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Download,
                                    contentDescription = "Save MP4 to Gallery",
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            OutlinedButton(
                                onClick = { onShareMp4(activeMp4) },
                                modifier = Modifier.testTag("share_video_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Share,
                                    contentDescription = "Share MP4 video",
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

@Composable
private fun SceneTimelineCard(
    scene: SceneItem,
    index: Int,
    isActive: Boolean,
    onJump: () -> Unit,
    onEdit: () -> Unit,
) {
    val thumbModel: Any? = scene.userPickedUri
        ?: scene.clipLocalPath?.takeIf { !it.endsWith(".mp4", true) && !it.endsWith(".webm", true) }?.let { File(it) }
        ?: scene.clipThumbnailUrl

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = if (isActive) {
                MaterialTheme.colorScheme.surfaceContainerHigh
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(
            width = if (isActive) 1.5.dp else 1.dp,
            color = if (isActive) Color(scene.accentHex) else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onJump)
            .testTag("scene_card_$index"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(width = 58.dp, height = 74.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(Color(scene.accentHex).copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center,
            ) {
                if (thumbModel != null) {
                    AsyncImage(
                        model = thumbModel,
                        contentDescription = "Scene ${index + 1} visual",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.Movie,
                        contentDescription = null,
                        tint = Color(scene.accentHex),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        color = Color(scene.accentHex).copy(alpha = 0.2f),
                        shape = RoundedCornerShape(6.dp),
                    ) {
                        Text(
                            text = "S${index + 1} • ${scene.beatRole.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(scene.accentHex),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(6.dp),
                    ) {
                        Text(
                            text = scene.motionTemplate.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    Text(
                        text = "${String.format("%.1f", scene.durationMs / 1000f)}s",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                val resolvedPsychAnim = remember(scene.psychologyAnimation, scene.narrationText, scene.motionHeadline) {
                    PsychologyAnimations.resolveForScene(
                        assigned = scene.psychologyAnimation,
                        narrationText = scene.narrationText,
                        headline = scene.motionHeadline,
                    )
                }
                if (resolvedPsychAnim != PsychologyAnimationType.NONE) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(6.dp),
                    ) {
                        Text(
                            text = resolvedPsychAnim.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }

                Text(
                    text = scene.motionHeadline,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = scene.narrationText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (scene.visualDescription.isNotBlank()) {
                    Text(
                        text = scene.visualDescription,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = "${scene.narrationEmotion.label} • ${scene.cameraMovement.label} • ${scene.backgroundSoundCue.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            IconButton(
                onClick = onEdit,
                modifier = Modifier.testTag("edit_scene_button_$index"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Edit,
                    contentDescription = "Edit scene ${index + 1}",
                    tint = MaterialTheme.colorScheme.secondary,
                )
            }
        }
    }
}

@Composable
private fun SceneEditorSheetContent(
    project: VideoProject,
    scene: SceneItem,
    clipSearchState: ClipSearchState,
    isUpdating: Boolean,
    onSaveDetails: (String, String, String, MotionTemplate, TransitionType, PsychologyAnimationType, CameraMovement, BackgroundSoundCue, NarrationEmotion) -> Unit,
    onSearchClips: (String) -> Unit,
    onSelectClipCandidate: (com.example.data.model.ClipCandidate) -> Unit,
    onPickUserMedia: (android.net.Uri) -> Unit,
    onGenerateAiArt: () -> Unit,
    onAutoPickVisual: () -> Unit,
    onClose: () -> Unit,
) {
    var headline by remember(scene.id) { mutableStateOf(scene.motionHeadline) }
    var subtitle by remember(scene.id) { mutableStateOf(scene.captionSubtitle) }
    var narration by remember(scene.id) { mutableStateOf(scene.narrationText) }
    var motionTemplate by remember(scene.id) { mutableStateOf(scene.motionTemplate) }
    var transitionType by remember(scene.id) { mutableStateOf(scene.transitionType) }
    var cameraMovement by remember(scene.id) { mutableStateOf(scene.cameraMovement) }
    var backgroundSoundCue by remember(scene.id) { mutableStateOf(scene.backgroundSoundCue) }
    var narrationEmotion by remember(scene.id) { mutableStateOf(scene.narrationEmotion) }
    var psychAnimation by remember(scene.id) {
        mutableStateOf(
            PsychologyAnimations.resolveForScene(
                assigned = scene.psychologyAnimation,
                narrationText = scene.narrationText,
                headline = scene.motionHeadline,
            )
        )
    }
    var clipQuery by remember(scene.id) { mutableStateOf(scene.clipSearchQuery) }

    val singleMediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onPickUserMedia(uri)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Edit Scene ${scene.sceneIndex + 1}",
                style = MaterialTheme.typography.headlineMedium,
            )
            if (isUpdating) {
                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
            }
        }

        OutlinedTextField(
            value = headline,
            onValueChange = { headline = it },
            label = { Text("Kinetic Headline") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("edit_headline_field"),
        )

        OutlinedTextField(
            value = subtitle,
            onValueChange = { subtitle = it },
            label = { Text("Caption Overlay") },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("edit_subtitle_field"),
        )

        OutlinedTextField(
            value = narration,
            onValueChange = { narration = it },
            label = { Text("Voiceover Narration Line") },
            minLines = 2,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("edit_narration_field"),
        )

        Text("Motion Graphic Layout", style = MaterialTheme.typography.labelMedium)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MotionTemplate.entries.forEach { tpl ->
                FilterChip(
                    selected = tpl == motionTemplate,
                    onClick = { motionTemplate = tpl },
                    label = { Text(tpl.label) },
                )
            }
        }

        Text("Transition", style = MaterialTheme.typography.labelMedium)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TransitionType.entries.forEach { tr ->
                FilterChip(
                    selected = tr == transitionType,
                    onClick = { transitionType = tr },
                    label = { Text(tr.label) },
                )
            }
        }

        Text("Camera Movement", style = MaterialTheme.typography.labelMedium)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CameraMovement.entries.forEach { cam ->
                FilterChip(
                    selected = cam == cameraMovement,
                    onClick = { cameraMovement = cam },
                    label = { Text(cam.label) },
                    modifier = Modifier.testTag("camera_move_chip_${cam.name.lowercase()}"),
                )
            }
        }

        Text("Background Sound Cue", style = MaterialTheme.typography.labelMedium)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BackgroundSoundCue.entries.forEach { cue ->
                FilterChip(
                    selected = cue == backgroundSoundCue,
                    onClick = { backgroundSoundCue = cue },
                    label = { Text(cue.label) },
                    modifier = Modifier.testTag("sound_cue_chip_${cue.name.lowercase()}"),
                )
            }
        }

        Text("Psych Animation", style = MaterialTheme.typography.labelMedium)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PsychologyAnimationType.entries.forEach { anim ->
                FilterChip(
                    selected = anim == psychAnimation,
                    onClick = { psychAnimation = anim },
                    label = { Text(anim.label) },
                    modifier = Modifier.testTag("psych_anim_chip_${anim.name.lowercase()}"),
                )
            }
        }

        Text("Narration Emotion", style = MaterialTheme.typography.labelMedium)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            NarrationEmotion.entries.forEach { emotion ->
                FilterChip(
                    selected = emotion == narrationEmotion,
                    onClick = { narrationEmotion = emotion },
                    label = { Text(emotion.label) },
                    modifier = Modifier.testTag("emotion_chip_${emotion.name.lowercase()}"),
                )
            }
        }

        Button(
            onClick = {
                onSaveDetails(
                    headline,
                    subtitle,
                    narration,
                    motionTemplate,
                    transitionType,
                    psychAnimation,
                    cameraMovement,
                    backgroundSoundCue,
                    narrationEmotion,
                )
                onClose()
            },
            enabled = !isUpdating,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("save_scene_details_button"),
        ) {
            Text("Save Motion & Voiceover")
        }

        // Visual Clip Replacement Section
        Text("Swap Video Clip / Backdrop", style = MaterialTheme.typography.titleMedium)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = onAutoPickVisual,
                enabled = !isUpdating,
                modifier = Modifier
                    .weight(1f)
                    .testTag("auto_pick_scene_visual_button"),
            ) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Auto AI", maxLines = 1)
            }

            OutlinedButton(
                onClick = {
                    singleMediaPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                    )
                },
                enabled = !isUpdating,
                modifier = Modifier
                    .weight(1f)
                    .testTag("pick_scene_media_button"),
            ) {
                Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("My Clip", maxLines = 1)
            }

            OutlinedButton(
                onClick = onGenerateAiArt,
                enabled = !isUpdating,
                modifier = Modifier
                    .weight(1f)
                    .testTag("generate_scene_ai_art_button"),
            ) {
                Icon(Icons.Filled.Movie, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("AI Art", maxLines = 1)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = clipQuery,
                onValueChange = { clipQuery = it },
                label = { Text("Find Similar Clip (English)") },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("clip_search_query_field"),
            )
            IconButton(
                onClick = { onSearchClips(clipQuery) },
                modifier = Modifier.testTag("search_clips_button"),
            ) {
                Icon(Icons.Filled.Search, contentDescription = "Search similar clips")
            }
        }

        when (clipSearchState) {
            is ClipSearchState.Loading -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(26.dp))
                }
            }

            is ClipSearchState.Error -> {
                Text(
                    text = clipSearchState.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            is ClipSearchState.Results -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    clipSearchState.candidates.forEachIndexed { idx, candidate ->
                        Card(
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .size(width = 112.dp, height = 84.dp)
                                .clip(MaterialTheme.shapes.small)
                                .clickable(enabled = !isUpdating) {
                                    onSelectClipCandidate(candidate)
                                }
                                .testTag("clip_candidate_$idx"),
                        ) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                AsyncImage(
                                    model = candidate.thumbnailUrl,
                                    contentDescription = candidate.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                Surface(
                                    color = Color(0xAA000000),
                                    shape = RoundedCornerShape(4.dp),
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(4.dp),
                                ) {
                                    Text(
                                        text = if (candidate.isVideo) "CLIP" else "IMG",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            ClipSearchState.Idle -> Unit
        }

        Spacer(modifier = Modifier.height(20.dp))
    }
}

@Composable
private fun PresenterLoopVideoView(
    videoFile: File,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
) {
    val playerHolder = remember(videoFile.absolutePath) { mutableStateOf<MediaPlayer?>(null) }
    val playingState = androidx.compose.runtime.rememberUpdatedState(isPlaying)

    DisposableEffect(videoFile.absolutePath) {
        onDispose {
            playerHolder.value?.let { mp ->
                runCatching { if (mp.isPlaying) mp.stop() }
                runCatching { mp.release() }
            }
            playerHolder.value = null
        }
    }

    LaunchedEffect(isPlaying, playerHolder.value) {
        val mp = playerHolder.value ?: return@LaunchedEffect
        runCatching {
            if (isPlaying && !mp.isPlaying) {
                mp.start()
            } else if (!isPlaying && mp.isPlaying) {
                mp.pause()
            }
        }
    }

    androidx.compose.ui.viewinterop.AndroidView(
        modifier = modifier,
        factory = { ctx ->
            android.view.TextureView(ctx).apply {
                surfaceTextureListener = object : android.view.TextureView.SurfaceTextureListener {
                    private var videoW = 1280
                    private var videoH = 720

                    override fun onSurfaceTextureAvailable(
                        surfaceTexture: android.graphics.SurfaceTexture,
                        width: Int,
                        height: Int,
                    ) {
                        val surface = android.view.Surface(surfaceTexture)
                        val mp = MediaPlayer()
                        try {
                            mp.setSurface(surface)
                            mp.setDataSource(videoFile.absolutePath)
                            mp.setVolume(0f, 0f)
                            mp.isLooping = true
                            mp.setOnVideoSizeChangedListener { _, vw, vh ->
                                videoW = vw
                                videoH = vh
                                applyCenterCropTransform(this@apply, videoW, videoH, this@apply.width, this@apply.height)
                            }
                            mp.setOnPreparedListener { prepared ->
                                videoW = prepared.videoWidth.takeIf { it > 0 } ?: 1280
                                videoH = prepared.videoHeight.takeIf { it > 0 } ?: 720
                                applyCenterCropTransform(this@apply, videoW, videoH, this@apply.width, this@apply.height)
                                playerHolder.value = prepared
                                if (playingState.value) {
                                    runCatching { prepared.start() }
                                }
                            }
                            mp.prepareAsync()
                        } catch (_: Exception) {
                            runCatching { mp.release() }
                            runCatching { surface.release() }
                        }
                    }

                    override fun onSurfaceTextureSizeChanged(
                        surfaceTexture: android.graphics.SurfaceTexture,
                        width: Int,
                        height: Int,
                    ) {
                        applyCenterCropTransform(this@apply, videoW, videoH, width, height)
                    }

                    override fun onSurfaceTextureDestroyed(
                        surfaceTexture: android.graphics.SurfaceTexture,
                    ): Boolean {
                        playerHolder.value?.let { mp ->
                            runCatching { if (mp.isPlaying) mp.stop() }
                            runCatching { mp.release() }
                        }
                        playerHolder.value = null
                        return true
                    }

                    override fun onSurfaceTextureUpdated(
                        surfaceTexture: android.graphics.SurfaceTexture,
                    ) = Unit
                }
            }
        },
    )
}

private fun applyCenterCropTransform(
    textureView: android.view.TextureView,
    videoWidth: Int,
    videoHeight: Int,
    viewWidth: Int,
    viewHeight: Int,
) {
    if (videoWidth <= 0 || videoHeight <= 0 || viewWidth <= 0 || viewHeight <= 0) return
    val scaleX = viewWidth.toFloat() / videoWidth.toFloat()
    val scaleY = viewHeight.toFloat() / videoHeight.toFloat()
    val maxScale = maxOf(scaleX, scaleY)
    val matrix = android.graphics.Matrix().apply {
        setScale(
            (videoWidth * maxScale) / viewWidth.toFloat(),
            (videoHeight * maxScale) / viewHeight.toFloat(),
            viewWidth / 2f,
            viewHeight / 2f,
        )
    }
    textureView.setTransform(matrix)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditVoiceBottomSheet(
    project: VideoProject,
    isRevoicing: Boolean,
    revoiceProgress: Float,
    revoiceStatusText: String,
    previewingVoiceId: String?,
    onPreviewVoice: (com.example.data.model.VoicePersona, Float, Float) -> Unit,
    onStopPreview: () -> Unit,
    onApply: (com.example.data.model.VoicePersona, Float, Float, Float) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedPersona by remember(project.id) { mutableStateOf(project.voicePersona) }
    var speechRate by remember(project.id) { mutableFloatStateOf(project.speechRate.coerceIn(0.75f, 1.25f)) }
    var speechPitch by remember(project.id) { mutableFloatStateOf(project.speechPitch.coerceIn(0.65f, 1.45f)) }
    var voiceVolume by remember(project.id) { mutableFloatStateOf(project.voiceVolume.coerceIn(0.50f, 1.50f)) }
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Deep Male, 1 = All Male, 2 = Female

    val deepMaleSet = remember {
        listOf(
            com.example.data.model.VoicePersona.MOTIVATIONAL_DEEP_MALE,
            com.example.data.model.VoicePersona.MOTIVATIONAL_PASSION_MALE,
            com.example.data.model.VoicePersona.DEEP_ROKTOBANDU_MALE,
            com.example.data.model.VoicePersona.DEEP_CINEMATIC_MALE,
            com.example.data.model.VoicePersona.DARK_MYSTERIOUS_MALE,
            com.example.data.model.VoicePersona.ROYAL_HISTORICAL_MALE,
            com.example.data.model.VoicePersona.POWERFUL_NARRATOR_MALE,
        )
    }
    val visibleVoices = remember(selectedTab) {
        when (selectedTab) {
            0 -> deepMaleSet
            1 -> com.example.data.model.VoicePersona.entries.filter { !it.preferFemaleTts }
            else -> com.example.data.model.VoicePersona.entries.filter { it.preferFemaleTts }
        }
    }

    ModalBottomSheet(
        onDismissRequest = {
            if (!isRevoicing) {
                onStopPreview()
                onDismiss()
            }
        },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Edit Video Voice",
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = "Choose a deep male voice and adjust depth, speed & volume for your full video.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf("Deep Male", "All Male", "Female").forEachIndexed { idx, label ->
                    FilterChip(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        label = { Text(label) },
                        modifier = Modifier.testTag("voice_edit_tab_$idx"),
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                visibleVoices.forEach { persona ->
                    val isSelected = persona == selectedPersona
                    val isPreviewing = previewingVoiceId == persona.name
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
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
                            .clickable(enabled = !isRevoicing) {
                                selectedPersona = persona
                                speechRate = persona.defaultRate.coerceIn(0.75f, 1.25f)
                                speechPitch = persona.defaultPitch.coerceIn(0.65f, 1.45f)
                            }
                            .testTag("edit_voice_item_${persona.name}"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = persona.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${persona.styleLabel} • Gemini ${persona.geminiVoiceName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(
                                onClick = {
                                    onPreviewVoice(
                                        persona,
                                        if (isSelected) speechRate else persona.defaultRate,
                                        if (isSelected) speechPitch else persona.defaultPitch,
                                    )
                                },
                                enabled = !isRevoicing,
                                modifier = Modifier.testTag("edit_voice_preview_${persona.name}"),
                            ) {
                                Icon(
                                    imageVector = if (isPreviewing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = if (isPreviewing) "Stop preview" else "Preview voice",
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val toneTag = when {
                    speechPitch <= 0.78f -> "Extra Deep • মোটা"
                    speechPitch <= 0.92f -> "Deep • ভারী"
                    speechPitch > 1.24f -> "Thin • চিকন"
                    speechPitch > 1.06f -> "Light • হালকা"
                    else -> "Normal • স্বাভাবিক"
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Voice Tone (মোটা ↔ চিকন)", style = MaterialTheme.typography.labelMedium)
                    Text(toneTag, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
                Slider(
                    value = speechPitch,
                    onValueChange = { speechPitch = it },
                    valueRange = 0.65f..1.45f,
                    enabled = !isRevoicing,
                    modifier = Modifier.testTag("edit_voice_pitch_slider"),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChip(
                        selected = speechPitch <= 0.80f,
                        onClick = {
                            speechPitch = 0.72f
                            onPreviewVoice(selectedPersona, speechRate, 0.72f)
                        },
                        enabled = !isRevoicing,
                        label = { Text("মোটা (Deep)") },
                        modifier = Modifier.testTag("tone_preset_thick"),
                    )
                    FilterChip(
                        selected = speechPitch in 0.94f..1.06f,
                        onClick = {
                            speechPitch = 1.00f
                            onPreviewVoice(selectedPersona, speechRate, 1.00f)
                        },
                        enabled = !isRevoicing,
                        label = { Text("Normal") },
                        modifier = Modifier.testTag("tone_preset_normal"),
                    )
                    FilterChip(
                        selected = speechPitch >= 1.24f,
                        onClick = {
                            speechPitch = 1.32f
                            onPreviewVoice(selectedPersona, speechRate, 1.32f)
                        },
                        enabled = !isRevoicing,
                        label = { Text("চিকন (Thin)") },
                        modifier = Modifier.testTag("tone_preset_thin"),
                    )
                }
                OutlinedButton(
                    onClick = { onPreviewVoice(selectedPersona, speechRate, speechPitch) },
                    enabled = !isRevoicing,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("test_voice_tone_button"),
                ) {
                    Icon(
                        imageVector = if (previewingVoiceId == selectedPersona.name) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        if (previewingVoiceId == selectedPersona.name) "Stop Tone Preview"
                        else "Listen (${selectedPersona.geminiVoiceName} • $toneTag)"
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Speaking Speed", style = MaterialTheme.typography.labelMedium)
                    Text("${"%.2f".format(speechRate)}x", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
                Slider(
                    value = speechRate,
                    onValueChange = { speechRate = it },
                    valueRange = 0.75f..1.25f,
                    enabled = !isRevoicing,
                    modifier = Modifier.testTag("edit_voice_rate_slider"),
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Voice Volume", style = MaterialTheme.typography.labelMedium)
                    Text("${(voiceVolume * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
                Slider(
                    value = voiceVolume,
                    onValueChange = { voiceVolume = it },
                    valueRange = 0.50f..1.50f,
                    enabled = !isRevoicing,
                    modifier = Modifier.testTag("edit_voice_volume_slider"),
                )
            }

            if (isRevoicing) {
                LinearProgressIndicator(
                    progress = { revoiceProgress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = revoiceStatusText.ifBlank { "Applying new voice…" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            Button(
                onClick = { onApply(selectedPersona, speechRate, speechPitch, voiceVolume) },
                enabled = !isRevoicing,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("apply_voice_button"),
            ) {
                if (isRevoicing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Updating Voice…")
                } else {
                    Text("Apply Voice to Video")
                }
            }
        }
    }
}

private fun formatTimeMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "%d:%02d".format(min, sec)
}
