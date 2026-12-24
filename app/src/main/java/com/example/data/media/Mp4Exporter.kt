package com.example.data.media

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import com.example.data.model.VideoProject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

private const val TAG = "Mp4Exporter"

class Mp4Exporter(
    private val context: Context,
    private val clipMatcherService: ClipMatcherService,
) {

    data class EncodedAudioTrack(
        val format: MediaFormat,
        val samples: List<Pair<ByteArray, MediaCodec.BufferInfo>>,
    )

    suspend fun exportProjectToMp4(
        project: VideoProject,
        onProgress: (Float, String) -> Unit,
    ): File = withContext(Dispatchers.Default) {
        val scenes = project.scenes
        require(scenes.isNotEmpty()) { "Project has no scenes to export." }

        onProgress(0.05f, "Preparing timeline & voiceover audio…")
        val isRealClipsFocus = scenes.any { !it.clipLocalPath.isNullOrBlank() || !it.userPickedUri.isNullOrBlank() }

        val width = project.aspectRatio.width
        val height = project.aspectRatio.height
        val fps = 24

        onProgress(0.15f, "Encoding voiceover audio track…")
        val totalDurationMs = scenes.sumOf { it.durationMs }.coerceAtLeast(1000L)
        val pcmBuffer = buildTimelinePcmAudio(project, sampleRate = 44100)
        val encodedAudio = encodePcmToAac(pcmBuffer, sampleRate = 44100)

        val exportDir = File(context.filesDir, "exports").apply { mkdirs() }
        val safeName = project.title
            .lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "scriptreel_video" }
        val outFile = File(exportDir, "${safeName}_${project.id.take(6)}.mp4")
        if (outFile.exists()) outFile.delete()

        val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var muxerStarted = false
        var videoTrackIndex = -1
        var audioTrackIndex = -1

        val videoFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, 3_600_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val videoEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        videoEncoder.configure(videoFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val inputSurface = videoEncoder.createInputSurface()
        videoEncoder.start()

        var loadedSceneIdx = -1
        var activeFrames: List<Bitmap> = emptyList()

        try {
            val bufferInfo = MediaCodec.BufferInfo()
            var frameIndex = 0L
            val totalFrames = ((totalDurationMs / 1000.0) * fps).toLong().coerceAtLeast(24L)

            val sceneStartTimes = LongArray(scenes.size)
            var acc = 0L
            scenes.forEachIndexed { idx, s ->
                sceneStartTimes[idx] = acc
                acc += s.durationMs
            }

            fun drainVideoEncoder(endOfStream: Boolean) {
                if (endOfStream) {
                    videoEncoder.signalEndOfInputStream()
                }
                while (true) {
                    val outIdx = videoEncoder.dequeueOutputBuffer(bufferInfo, 10_000L)
                    if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                        if (!endOfStream) break
                    } else if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        if (!muxerStarted) {
                            videoTrackIndex = muxer.addTrack(videoEncoder.outputFormat)
                            if (encodedAudio != null) {
                                audioTrackIndex = muxer.addTrack(encodedAudio.format)
                            }
                            muxer.start()
                            muxerStarted = true
                        }
                    } else if (outIdx >= 0) {
                        val encodedData = videoEncoder.getOutputBuffer(outIdx)
                        if (encodedData != null && bufferInfo.size > 0 && muxerStarted &&
                            (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0
                        ) {
                            encodedData.position(bufferInfo.offset)
                            encodedData.limit(bufferInfo.offset + bufferInfo.size)
                            muxer.writeSampleData(videoTrackIndex, encodedData, bufferInfo)
                        }
                        videoEncoder.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            break
                        }
                    }
                }
            }

            onProgress(0.25f, "Rendering motion graphics frames…")
            while (frameIndex < totalFrames) {
                val timeMs = (frameIndex * 1000L) / fps
                var activeSceneIdx = 0
                for (i in scenes.indices) {
                    if (timeMs >= sceneStartTimes[i]) {
                        activeSceneIdx = i
                    }
                }
                val scene = scenes[activeSceneIdx]
                if (loadedSceneIdx != activeSceneIdx) {
                    activeFrames.forEach { bmp ->
                        if (!bmp.isRecycled) bmp.recycle()
                    }
                    activeFrames = if (scene.photoBeats.isNotEmpty()) {
                        // SeamlessPhotoReelRenderer loads and LRU-caches multi-beat photos directly.
                        emptyList()
                    } else {
                        clipMatcherService.loadFramesForScene(
                            localPath = scene.clipLocalPath,
                            userPickedUri = scene.userPickedUri,
                            frameCount = 16,
                        )
                    }
                    loadedSceneIdx = activeSceneIdx
                }

                val sceneElapsed = (timeMs - sceneStartTimes[activeSceneIdx]).coerceAtLeast(0L)
                val sceneProgress = (sceneElapsed.toFloat() / scene.durationMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
                val globalProgress = (timeMs.toFloat() / totalDurationMs.coerceAtLeast(1L)).coerceIn(0f, 1f)

                val canvas = inputSurface.lockCanvas(null)
                try {
                    MotionGraphicsRenderer.drawSceneFrame(
                        canvas = canvas,
                        width = width,
                        height = height,
                        scene = scene,
                        visualStyle = project.visualStyle,
                        frames = activeFrames,
                        sceneProgress = sceneProgress,
                        globalProgress = globalProgress,
                        sceneNumber = activeSceneIdx,
                        totalScenes = scenes.size,
                        isRealClipsFocus = isRealClipsFocus,
                        headerTitle = project.title,
                        headerSubtitle = project.headerSubtitle,
                        showCaptions = project.showCaptions,
                        lyricsMode = project.hasLyricsMode,
                        prevSceneLastBeat = scenes.getOrNull(activeSceneIdx - 1)?.photoBeats?.lastOrNull(),
                    )
                } finally {
                    inputSurface.unlockCanvasAndPost(canvas)
                }

                drainVideoEncoder(endOfStream = false)
                frameIndex++

                if (frameIndex % 12L == 0L) {
                    val pct = 0.25f + 0.65f * (frameIndex.toFloat() / totalFrames.toFloat())
                    onProgress(pct.coerceIn(0.25f, 0.90f), "Rendering MP4 (${(pct * 100).toInt()}%)…")
                }
            }

            onProgress(0.92f, "Muxing voiceover & finalizing MP4…")
            drainVideoEncoder(endOfStream = true)

            if (muxerStarted && encodedAudio != null && audioTrackIndex >= 0) {
                for ((bytes, info) in encodedAudio.samples) {
                    val buf = ByteBuffer.wrap(bytes)
                    muxer.writeSampleData(audioTrackIndex, buf, info)
                }
            }
        } finally {
            runCatching { videoEncoder.stop() }
            runCatching { videoEncoder.release() }
            runCatching { inputSurface.release() }
            if (muxerStarted) {
                runCatching { muxer.stop() }
            }
            runCatching { muxer.release() }
            activeFrames.forEach { bmp ->
                if (!bmp.isRecycled) bmp.recycle()
            }
        }

        onProgress(1f, "Export complete!")
        outFile
    }

    private fun buildTimelinePcmAudio(project: VideoProject, sampleRate: Int): ShortArray {
        val totalDurationMs = project.scenes.sumOf { it.durationMs }.coerceAtLeast(1000L)
        val totalSamples = ((totalDurationMs * sampleRate) / 1000L).toInt()
        val output = ShortArray(totalSamples)

        val voiceGain = project.voiceVolume.coerceIn(0.4f, 1.5f)

        // If user chose full direct narration recording/upload, decode that continuous track directly
        val directPath = project.customVoiceAudioPath
        if (project.customVoiceMode == com.example.data.model.CustomVoiceMode.DIRECT_NARRATION &&
            !directPath.isNullOrBlank()
        ) {
            val directFile = File(directPath)
            if (directFile.exists()) {
                val decoded = VoiceoverSynthesizer.decodeAudioToMonoPcm16(directFile, sampleRate)
                val copyLen = minOf(decoded.size, output.size)
                if (copyLen > 0) {
                    for (i in 0 until copyLen) {
                        val scaled = (decoded[i] * voiceGain).toInt()
                            .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        output[i] = scaled.toShort()
                    }
                    if (project.enableAmbientMusic) {
                        var tMs = 0L
                        val cuts = mutableListOf<Long>()
                        val cues = mutableListOf<Pair<Long, com.example.data.model.BackgroundSoundCue>>()
                        project.scenes.forEach { s ->
                            cuts.add(tMs)
                            cues.add(tMs to s.backgroundSoundCue)
                            tMs += s.durationMs
                        }
                        DarkAmbientAudioBed.mixIntoPcm16(
                            voicePcm = output,
                            sampleRate = sampleRate,
                            sceneCutTimesMs = cuts,
                            ambientGain = 0.14f,
                            sceneSoundCues = cues,
                        )
                    }
                    return output
                }
            }
        }

        var cursorSamples = 0
        val sceneCutTimesMs = mutableListOf<Long>()
        val sceneSoundCues = mutableListOf<Pair<Long, com.example.data.model.BackgroundSoundCue>>()
        var elapsedMs = 0L
        for (scene in project.scenes) {
            sceneCutTimesMs.add(elapsedMs)
            sceneSoundCues.add(elapsedMs to scene.backgroundSoundCue)
            elapsedMs += scene.durationMs
            val sceneSampleCount = ((scene.durationMs * sampleRate) / 1000L).toInt()
            val wavFile = scene.voiceoverWavPath?.let { File(it) }
            if (wavFile != null && wavFile.exists()) {
                val decoded = VoiceoverSynthesizer.readAndResampleWavToMono16(wavFile, sampleRate)
                val copyLen = minOf(decoded.size, sceneSampleCount, output.size - cursorSamples)
                if (copyLen > 0) {
                    for (i in 0 until copyLen) {
                        val scaled = (decoded[i] * voiceGain).toInt()
                            .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        output[cursorSamples + i] = scaled.toShort()
                    }
                }
            }
            cursorSamples += sceneSampleCount
            if (cursorSamples >= output.size) break
        }
        if (project.enableAmbientMusic) {
            DarkAmbientAudioBed.mixIntoPcm16(
                voicePcm = output,
                sampleRate = sampleRate,
                sceneCutTimesMs = sceneCutTimesMs,
                ambientGain = 0.14f,
                sceneSoundCues = sceneSoundCues,
            )
        }
        return output
    }

    private fun encodePcmToAac(pcmSamples: ShortArray, sampleRate: Int): EncodedAudioTrack? {
        return try {
            val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, 1).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 96_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16_384)
            }
            val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()

            val encodedSamples = mutableListOf<Pair<ByteArray, MediaCodec.BufferInfo>>()
            var outputFormat: MediaFormat? = null
            val outInfo = MediaCodec.BufferInfo()
            var sampleCursor = 0
            var inputDone = false
            var outputDone = false

            try {
                while (!outputDone) {
                    if (!inputDone) {
                        val inIdx = encoder.dequeueInputBuffer(5_000L)
                        if (inIdx >= 0) {
                            val inBuf = encoder.getInputBuffer(inIdx)!!
                            inBuf.clear()
                            if (sampleCursor >= pcmSamples.size) {
                                val ptsUs = (sampleCursor.toLong() * 1_000_000L) / sampleRate
                                encoder.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                val maxShorts = inBuf.remaining() / 2
                                val chunk = minOf(maxShorts, pcmSamples.size - sampleCursor)
                                val ptsUs = (sampleCursor.toLong() * 1_000_000L) / sampleRate
                                for (i in 0 until chunk) {
                                    val s = pcmSamples[sampleCursor + i]
                                    inBuf.put((s.toInt() and 0xFF).toByte())
                                    inBuf.put(((s.toInt() ushr 8) and 0xFF).toByte())
                                }
                                encoder.queueInputBuffer(inIdx, 0, chunk * 2, ptsUs, 0)
                                sampleCursor += chunk
                            }
                        }
                    }

                    val outIdx = encoder.dequeueOutputBuffer(outInfo, 5_000L)
                    if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        outputFormat = encoder.outputFormat
                    } else if (outIdx >= 0) {
                        val outBuf = encoder.getOutputBuffer(outIdx)
                        if (outBuf != null && outInfo.size > 0 &&
                            (outInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0
                        ) {
                            val bytes = ByteArray(outInfo.size)
                            outBuf.position(outInfo.offset)
                            outBuf.get(bytes)
                            val copyInfo = MediaCodec.BufferInfo().apply {
                                set(0, bytes.size, outInfo.presentationTimeUs, outInfo.flags)
                            }
                            encodedSamples.add(bytes to copyInfo)
                        }
                        encoder.releaseOutputBuffer(outIdx, false)
                        if ((outInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            } finally {
                runCatching { encoder.stop() }
                runCatching { encoder.release() }
            }

            outputFormat?.let { EncodedAudioTrack(it, encodedSamples) }
        } catch (e: Exception) {
            Log.w(TAG, "AAC encoding skipped; exporting video-only MP4", e)
            null
        }
    }

    suspend fun saveMp4ToGallery(mp4File: File, title: String): Uri? = withContext(Dispatchers.IO) {
        if (!mp4File.exists()) return@withContext null
        val displayName = "${title.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "ScriptReel" }}_${System.currentTimeMillis()}.mp4"
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/ScriptReel")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return@withContext null
        try {
            resolver.openOutputStream(uri)?.use { out ->
                mp4File.inputStream().use { input ->
                    input.copyTo(out)
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val updateValues = ContentValues().apply {
                    put(MediaStore.Video.Media.IS_PENDING, 0)
                }
                resolver.update(uri, updateValues, null, null)
            }
            uri
        } catch (e: Exception) {
            Log.e(TAG, "Failed saving video to gallery", e)
            resolver.delete(uri, null, null)
            null
        }
    }
}
