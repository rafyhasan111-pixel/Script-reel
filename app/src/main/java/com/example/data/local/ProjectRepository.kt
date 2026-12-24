package com.example.data.local

import com.example.data.model.AspectRatioOption
import com.example.data.model.BackgroundSoundCue
import com.example.data.model.CameraMovement
import com.example.data.model.CreationMode
import com.example.data.model.MotionTemplate
import com.example.data.model.NarrationEmotion
import com.example.data.model.PsychologyAnimationType
import com.example.data.model.SceneBeatRole
import com.example.data.model.SceneItem
import com.example.data.model.SceneVisualType
import com.example.data.model.TransitionType
import com.example.data.model.CustomVoiceMode
import com.example.data.model.VideoCategory
import com.example.data.model.VideoProject
import com.example.data.model.VisualStyle
import com.example.data.model.VoiceLanguageOption
import com.example.data.model.VoicePersona
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import com.example.data.model.PhotoBeat

class ProjectRepository(private val dao: ScriptReelDao) {

    fun observeProjects(): Flow<List<VideoProject>> =
        dao.observeAllProjects().map { list -> list.map { it.toDomain() } }

    fun observeProject(projectId: String): Flow<VideoProject?> =
        dao.observeProject(projectId).map { it?.toDomain() }

    suspend fun getProject(projectId: String): VideoProject? =
        dao.getProjectById(projectId)?.toDomain()

    suspend fun saveProject(project: VideoProject) {
        val projectEntity = ProjectEntity(
            id = project.id,
            title = project.title,
            headerSubtitle = project.headerSubtitle,
            script = project.script,
            creationModeName = project.creationMode.name,
            aspectRatioName = project.aspectRatio.name,
            visualStyleName = project.visualStyle.name,
            voiceLanguageName = project.voiceLanguage.name,
            voicePersonaName = project.voicePersona.name,
            speechRate = project.speechRate,
            speechPitch = project.speechPitch,
            detectedLocaleTag = project.detectedLocaleTag,
            customVoiceAudioPath = project.customVoiceAudioPath,
            customVoiceModeName = project.customVoiceMode.name,
            showCaptions = project.showCaptions,
            enableAmbientMusic = project.enableAmbientMusic,
            directorNotes = project.directorNotes,
            isPower48Theme = project.isPower48Theme,
            qcSummary = project.qcSummary,
            voiceVolume = project.voiceVolume,
            videoCategoryName = project.videoCategory.name,
            exportedMp4Path = project.exportedMp4Path,
            createdAtMs = project.createdAtMs,
        )
        val sceneEntities = project.scenes.mapIndexed { idx, scene ->
            SceneEntity(
                id = scene.id,
                projectId = project.id,
                sceneIndex = idx,
                narrationText = scene.narrationText,
                motionHeadline = scene.motionHeadline,
                captionSubtitle = scene.captionSubtitle,
                motionTemplateName = scene.motionTemplate.name,
                transitionTypeName = scene.transitionType.name,
                clipSearchQuery = scene.clipSearchQuery,
                fallbackClipQuery = scene.fallbackClipQuery,
                aiImagePrompt = scene.aiImagePrompt,
                accentHex = scene.accentHex,
                durationMs = scene.durationMs,
                clipLocalPath = scene.clipLocalPath,
                clipThumbnailUrl = scene.clipThumbnailUrl,
                clipIsVideo = scene.clipIsVideo,
                voiceoverWavPath = scene.voiceoverWavPath,
                userPickedUri = scene.userPickedUri,
                recommendedVisualTypeName = scene.recommendedVisualType.name,
                beatRoleName = scene.beatRole.name,
                energyLevel = scene.energyLevel.coerceIn(1, 10),
                visualReason = scene.visualReason,
                psychologyAnimationName = scene.psychologyAnimation.name,
                visualDescription = scene.visualDescription,
                cameraMovementName = scene.cameraMovement.name,
                backgroundSoundCueName = scene.backgroundSoundCue.name,
                qcPassed = scene.qcPassed,
                narrationEmotionName = scene.narrationEmotion.name,
                photoBeatsJson = encodePhotoBeats(scene.photoBeats),
            )
        }
        dao.saveProjectWithScenes(projectEntity, sceneEntities)
    }

    suspend fun updateExportedMp4Path(projectId: String, mp4Path: String?) {
        dao.updateExportedMp4Path(projectId, mp4Path)
    }

    suspend fun deleteProject(projectId: String) {
        dao.deleteProject(projectId)
    }
}

private fun ProjectWithScenes.toDomain(): VideoProject {
    return VideoProject(
        id = project.id,
        title = project.title,
        headerSubtitle = project.headerSubtitle,
        script = project.script,
        creationMode = runCatching { CreationMode.valueOf(project.creationModeName) }
            .getOrDefault(CreationMode.SCRIPT_TO_MOTION),
        videoCategory = runCatching { VideoCategory.valueOf(project.videoCategoryName) }
            .getOrDefault(VideoCategory.DOCUMENTARY),
        aspectRatio = runCatching { AspectRatioOption.valueOf(project.aspectRatioName) }
            .getOrDefault(AspectRatioOption.PORTRAIT_9_16),
        visualStyle = runCatching { VisualStyle.valueOf(project.visualStyleName) }
            .getOrDefault(VisualStyle.KINETIC_NEON),
        voiceLanguage = runCatching { VoiceLanguageOption.valueOf(project.voiceLanguageName) }
            .getOrDefault(VoiceLanguageOption.AUTO),
        voicePersona = VoicePersona.fromStorage(project.voicePersonaName),
        speechRate = project.speechRate,
        speechPitch = project.speechPitch,
        detectedLocaleTag = project.detectedLocaleTag,
        customVoiceAudioPath = project.customVoiceAudioPath,
        customVoiceMode = runCatching { CustomVoiceMode.valueOf(project.customVoiceModeName) }
            .getOrDefault(CustomVoiceMode.MATCH_VOICE_STYLE),
        showCaptions = project.showCaptions,
        enableAmbientMusic = project.enableAmbientMusic,
        directorNotes = project.directorNotes,
        isPower48Theme = project.isPower48Theme,
        qcSummary = project.qcSummary,
        voiceVolume = project.voiceVolume.coerceIn(0.4f, 1.5f),
        exportedMp4Path = project.exportedMp4Path,
        createdAtMs = project.createdAtMs,
        scenes = scenes.sortedBy { it.sceneIndex }.map { entity ->
            SceneItem(
                id = entity.id,
                sceneIndex = entity.sceneIndex,
                narrationText = entity.narrationText,
                motionHeadline = entity.motionHeadline,
                captionSubtitle = entity.captionSubtitle,
                motionTemplate = runCatching { MotionTemplate.valueOf(entity.motionTemplateName) }
                    .getOrDefault(MotionTemplate.KINETIC_TYPOGRAPHY),
                transitionType = runCatching { TransitionType.valueOf(entity.transitionTypeName) }
                    .getOrDefault(TransitionType.CROSSFADE),
                clipSearchQuery = entity.clipSearchQuery,
                fallbackClipQuery = entity.fallbackClipQuery,
                aiImagePrompt = entity.aiImagePrompt,
                accentHex = entity.accentHex,
                durationMs = entity.durationMs,
                clipLocalPath = entity.clipLocalPath,
                clipThumbnailUrl = entity.clipThumbnailUrl,
                clipIsVideo = entity.clipIsVideo,
                voiceoverWavPath = entity.voiceoverWavPath,
                userPickedUri = entity.userPickedUri,
                recommendedVisualType = runCatching { SceneVisualType.valueOf(entity.recommendedVisualTypeName) }
                    .getOrDefault(SceneVisualType.AI_ART),
                beatRole = runCatching { SceneBeatRole.valueOf(entity.beatRoleName) }
                    .getOrDefault(SceneBeatRole.BUILDUP),
                energyLevel = entity.energyLevel.coerceIn(1, 10),
                visualReason = entity.visualReason,
                psychologyAnimation = runCatching { PsychologyAnimationType.valueOf(entity.psychologyAnimationName) }
                    .getOrDefault(PsychologyAnimationType.NONE),
                visualDescription = entity.visualDescription,
                cameraMovement = runCatching { CameraMovement.valueOf(entity.cameraMovementName) }
                    .getOrDefault(CameraMovement.SLOW_ZOOM_IN),
                backgroundSoundCue = runCatching { BackgroundSoundCue.valueOf(entity.backgroundSoundCueName) }
                    .getOrDefault(BackgroundSoundCue.DARK_DRONE),
                qcPassed = entity.qcPassed,
                narrationEmotion = runCatching { NarrationEmotion.valueOf(entity.narrationEmotionName) }
                    .getOrDefault(NarrationEmotion.SERIOUS),
                photoBeats = decodePhotoBeats(entity.photoBeatsJson),
            )
        },
    )
}

private fun encodePhotoBeats(beats: List<PhotoBeat>): String {
    if (beats.isEmpty()) return ""
    val arr = JSONArray()
    beats.forEach { b ->
        arr.put(
            JSONObject().apply {
                put("phraseText", b.phraseText)
                put("photoLocalPath", b.photoLocalPath)
                put("startFraction", b.startFraction.toDouble())
                put("endFraction", b.endFraction.toDouble())
                put("cameraMovement", b.cameraMovement.name)
                put("energyLevel", b.energyLevel)
                put("transitionKind", b.transitionKind)
                put("reason", b.reason)
            }
        )
    }
    return arr.toString()
}

private fun decodePhotoBeats(raw: String): List<PhotoBeat> {
    if (raw.isBlank()) return emptyList()
    return runCatching {
        val arr = JSONArray(raw)
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val path = obj.optString("photoLocalPath", "")
                if (path.isBlank()) continue
                add(
                    PhotoBeat(
                        phraseText = obj.optString("phraseText", ""),
                        photoLocalPath = path,
                        startFraction = obj.optDouble("startFraction", 0.0).toFloat().coerceIn(0f, 1f),
                        endFraction = obj.optDouble("endFraction", 1.0).toFloat().coerceIn(0f, 1f),
                        cameraMovement = runCatching {
                            CameraMovement.valueOf(obj.optString("cameraMovement", CameraMovement.SLOW_ZOOM_IN.name))
                        }.getOrDefault(CameraMovement.SLOW_ZOOM_IN),
                        energyLevel = obj.optInt("energyLevel", 5).coerceIn(1, 10),
                        transitionKind = obj.optString("transitionKind", "CROSS_DISSOLVE"),
                        reason = obj.optString("reason", ""),
                    )
                )
            }
        }
    }.getOrDefault(emptyList())
}
