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
import com.example.data.model.BackgroundSoundCue
import com.example.data.model.CustomVoiceMode
import com.example.data.model.VideoProject
import com.example.data.model.VisualStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

private const val TAG = "Mp4Exporter"
private const val EXPORT_FPS = 24
private const val AUDIO_SAMPLE_RATE = 44_100
private const val AAC_FRAME_SAMPLES = 1024

class Mp4Exporter(
    private val context: Context,
    private val clipMatcherService: ClipMatcherService,
) {

    data class EncodedAudioTrack(
        val format: MediaFormat,
        val samples: List<Pair<ByteArray, MediaCodec.BufferInfo>>,
        val hasAudibleSignal: Boolean,
    )

    suspend fun exportProjectToMp4(
        project: VideoProject,
        onProgress: (Float, String) -> Unit,
    ): File = withContext(Dispatchers.Default) {
        val scenes = project.scenes
        require(scenes.isNotEmpty()) { "Project has no scenes to export." }

        onProgress(0.05f, "Preparing timeline & voiceover audio…")
        val isPodcastHost = project.visualStyle == VisualStyle.PODCAST_TALKING_HEAD
        if (isPodcastHost) {
            onProgress(0.08f, "Preparing host studio video frames…")
            PodcastPresenterEngine.ensureFramesReady(context) { p, label ->
                onProgress(0.05f + 0.08f * p, label)
            }
        }
        val isRealClipsFocus = !isPodcastHost && scenes.any { !it.clipLocalPath.isNullOrBlank() || !it.userPickedUri.isNullOrBlank() }

        val width = project.aspectRatio.width
        val height = project.aspectRatio.height
        val totalDurationMs = scenes.sumOf { it.durationMs }.coerceAtLeast(1000L)
        val fps = if (totalDurationMs > 360_000L) 20 else EXPORT_FPS
        // Always export crisp 44.1kHz audio even on long 10-15 min videos (never downgrade to 24kHz)
        val exportSampleRate = AUDIO_SAMPLE_RATE

        onProgress(0.14f, "Encoding voiceover audio track…")
        val pcmBuffer = buildTimelinePcmAudio(project, sampleRate = exportSampleRate)
        val hasAudibleSignal = pcmBuffer.any { it > 40 || it < -40 }
        val encodedAudio = encodePcmToAacWithFallback(pcmBuffer, exportSampleRate, hasAudibleSignal)
        if (encodedAudio != null) {
            Log.d(TAG, "Encoded ${encodedAudio.samples.size} AAC audio samples @ ${exportSampleRate}Hz (audible=$hasAudibleSignal)")
        } else {
            Log.w(TAG, "No AAC audio track produced; exporting video-only MP4")
        }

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
        var audioWriteCursor = 0
        var lastAudioPtsUs = -1L
        var videoFramesWritten = 0L
        var lastVideoPtsUs = -1L

        val isLongVideo = totalDurationMs > 360_000L
        val targetBitrate = when {
            width >= 1080 && height >= 1080 -> if (isLongVideo) 6_000_000 else 7_500_000
            width >= 1280 || height >= 1280 -> if (isLongVideo) 5_000_000 else 6_500_000
            else -> 4_500_000
        }

        var videoEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        val highQualityFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, targetBitrate)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            setInteger(MediaFormat.KEY_BITRATE_MODE, MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                setInteger(MediaFormat.KEY_PROFILE, MediaCodecInfo.CodecProfileLevel.AVCProfileHigh)
                setInteger(MediaFormat.KEY_LEVEL, MediaCodecInfo.CodecProfileLevel.AVCLevel32)
            }
        }
        try {
            videoEncoder.configure(highQualityFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        } catch (e: Exception) {
            Log.w(TAG, "High-profile AVC encoder config rejected; recreating encoder with standard HD AVC", e)
            runCatching { videoEncoder.release() }
            videoEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            val fallbackFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, targetBitrate)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            videoEncoder.configure(fallbackFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        }
        val inputSurface = videoEncoder.createInputSurface()
        videoEncoder.start()

        var loadedSceneIdx = -1
        var activeFrames: List<Bitmap> = emptyList()

        try {
            val bufferInfo = MediaCodec.BufferInfo()
            var frameIndex = 0L
            val totalFrames = ((totalDurationMs / 1000.0) * fps).toLong().coerceAtLeast(fps.toLong())

            val sceneStartTimes = LongArray(scenes.size)
            var acc = 0L
            scenes.forEachIndexed { idx, s ->
                sceneStartTimes[idx] = acc
                acc += s.durationMs
            }

            // Write encoded AAC audio packets interleaved strictly up to [maxPtsUs]
            fun writeAudioUpTo(maxPtsUs: Long) {
                if (!muxerStarted || encodedAudio == null || audioTrackIndex < 0) return
                val samples = encodedAudio.samples
                while (audioWriteCursor < samples.size) {
                    val (bytes, info) = samples[audioWriteCursor]
                    if (info.presentationTimeUs > maxPtsUs) break
                    val safePts = if (info.presentationTimeUs <= lastAudioPtsUs) lastAudioPtsUs + 1L else info.presentationTimeUs
                    lastAudioPtsUs = safePts
                    val writeInfo = MediaCodec.BufferInfo().apply {
                        set(0, bytes.size, safePts, info.flags)
                    }
                    muxer.writeSampleData(audioTrackIndex, ByteBuffer.wrap(bytes), writeInfo)
                    audioWriteCursor++
                }
            }

            fun drainVideoEncoder(endOfStream: Boolean) {
                if (endOfStream) {
                    videoEncoder.signalEndOfInputStream()
                }
                val timeoutUs = if (endOfStream) 10_000L else 0L
                while (true) {
                    val outIdx = videoEncoder.dequeueOutputBuffer(bufferInfo, timeoutUs)
                    if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                        if (!endOfStream) break
                    } else if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        if (!muxerStarted) {
                            videoTrackIndex = muxer.addTrack(videoEncoder.outputFormat)
                            if (encodedAudio != null && encodedAudio.samples.isNotEmpty()) {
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
                            // Override wall-clock Surface PTS with exact deterministic frame-counter PTS
                            // so software-rendered videos always run at true 1x speed in perfect voice sync!
                            val deterministicPtsUs = (videoFramesWritten * 1_000_000L) / fps
                            val safePts = if (deterministicPtsUs <= lastVideoPtsUs) lastVideoPtsUs + 1L else deterministicPtsUs
                            lastVideoPtsUs = safePts
                            videoFramesWritten++

                            bufferInfo.presentationTimeUs = safePts
                            encodedData.position(bufferInfo.offset)
                            encodedData.limit(bufferInfo.offset + bufferInfo.size)
                            muxer.writeSampleData(videoTrackIndex, encodedData, bufferInfo)

                            // Interleave matching AAC audio packets right beside video for universal playback
                            writeAudioUpTo(safePts + 120_000L)
                        }
                        videoEncoder.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            break
                        }
                    }
                }
            }

            onProgress(0.24f, "Rendering video frames…")
            var activeSceneIdx = 0
            while (frameIndex < totalFrames) {
                val timeMs = (frameIndex * 1000L) / fps
                while (activeSceneIdx + 1 < scenes.size && timeMs >= sceneStartTimes[activeSceneIdx + 1]) {
                    activeSceneIdx++
                }
                val scene = scenes[activeSceneIdx]
                if (loadedSceneIdx != activeSceneIdx) {
                    activeFrames.forEach { bmp ->
                        if (!bmp.isRecycled) bmp.recycle()
                    }
                    activeFrames = if (isPodcastHost || scene.photoBeats.isNotEmpty()) {
                        // PodcastPresenterEngine & SeamlessPhotoReelRenderer manage LRU-cached frames directly.
                        emptyList()
                    } else {
                        clipMatcherService.loadFramesForScene(
                            localPath = scene.clipLocalPath,
                            userPickedUri = scene.userPickedUri,
                            frameCount = 10,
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
                        globalElapsedMs = timeMs,
                    )
                } finally {
                    inputSurface.unlockCanvasAndPost(canvas)
                }

                drainVideoEncoder(endOfStream = false)
                frameIndex++

                if (frameIndex % 10L == 0L || frameIndex == totalFrames) {
                    val pct = 0.24f + 0.68f * (frameIndex.toFloat() / totalFrames.toFloat())
                    onProgress(pct.coerceIn(0.24f, 0.92f), "Exporting MP4 (${(pct * 100).toInt()}%)…")
                }
            }

            onProgress(0.94f, "Syncing voiceover & finalizing MP4…")
            drainVideoEncoder(endOfStream = true)
            // Flush any tail audio samples beyond the final video frame timestamp
            writeAudioUpTo(Long.MAX_VALUE)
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

        // Direct narration track (uploaded/recorded MP3, M4A, WAV, or bundled RoktoBandu voice)
        val directPath = project.customVoiceAudioPath
        if (project.customVoiceMode == CustomVoiceMode.DIRECT_NARRATION && !directPath.isNullOrBlank()) {
            val directFile = File(directPath)
            if (directFile.exists()) {
                val decoded = VoiceoverSynthesizer.decodeAudioToMonoPcm16(directFile, sampleRate)
                val copyLen = minOf(decoded.size, output.size)
                if (copyLen > 0) {
                    for (i in 0 until copyLen) {
                        val scaled = (decoded[i] / 32768f) * voiceGain
                        output[i] = AudioVoiceProcessor.softLimitPcm16(scaled)
                    }
                    if (project.enableAmbientMusic) {
                        var tMs = 0L
                        val cuts = mutableListOf<Long>()
                        val cues = mutableListOf<Pair<Long, BackgroundSoundCue>>()
                        project.scenes.forEach { s ->
                            cuts.add(tMs)
                            cues.add(tMs to s.backgroundSoundCue)
                            tMs += s.durationMs
                        }
                        DarkAmbientAudioBed.mixIntoPcm16(
                            voicePcm = output,
                            sampleRate = sampleRate,
                            sceneCutTimesMs = cuts,
                            ambientGain = 0.09f,
                            sceneSoundCues = cues,
                        )
                    }
                    return output
                }
            }
        }

        // Per-scene synthesized voiceover files (supports WAV, MP3, M4A, OGG)
        var cursorSamples = 0
        val sceneCutTimesMs = mutableListOf<Long>()
        val sceneSoundCues = mutableListOf<Pair<Long, BackgroundSoundCue>>()
        var elapsedMs = 0L
        var missingVoiceScenes = 0
        for (scene in project.scenes) {
            sceneCutTimesMs.add(elapsedMs)
            sceneSoundCues.add(elapsedMs to scene.backgroundSoundCue)
            elapsedMs += scene.durationMs
            val sceneSampleCount = ((scene.durationMs * sampleRate) / 1000L).toInt()
            val wavFile = scene.voiceoverWavPath?.let { File(it) }
            if (wavFile != null && wavFile.exists()) {
                val decoded = VoiceoverSynthesizer.decodeAudioToMonoPcm16(wavFile, sampleRate)
                val copyLen = minOf(decoded.size, sceneSampleCount, output.size - cursorSamples)
                if (copyLen > 0) {
                    for (i in 0 until copyLen) {
                        val scaled = (decoded[i] / 32768f) * voiceGain
                        output[cursorSamples + i] = AudioVoiceProcessor.softLimitPcm16(scaled)
                    }
                } else {
                    missingVoiceScenes++
                }
            } else {
                missingVoiceScenes++
            }
            cursorSamples += sceneSampleCount
            if (cursorSamples >= output.size) break
        }
        if (missingVoiceScenes > 0) {
            Log.w(TAG, "$missingVoiceScenes/${project.scenes.size} scenes had no local voiceover file during export")
        }
        if (project.enableAmbientMusic) {
            DarkAmbientAudioBed.mixIntoPcm16(
                voicePcm = output,
                sampleRate = sampleRate,
                sceneCutTimesMs = sceneCutTimesMs,
                ambientGain = 0.09f,
                sceneSoundCues = sceneSoundCues,
            )
        }
        return output
    }

    private fun encodePcmToAacWithFallback(
        pcmSamples: ShortArray,
        sourceSampleRate: Int,
        hasAudibleSignal: Boolean,
    ): EncodedAudioTrack? {
        if (pcmSamples.isEmpty()) return null
        val configs = listOf(
            sourceSampleRate to 128_000,
            48_000 to 128_000,
            sourceSampleRate to 96_000,
            24_000 to 96_000,
        ).distinct()
        for ((rate, bitrate) in configs) {
            val samples = if (rate == sourceSampleRate) {
                pcmSamples
            } else {
                AudioVoiceProcessor.resampleMonoHq(pcmSamples, sourceSampleRate, rate)
            }
            val track = encodePcmToAac(samples, rate, bitrate, hasAudibleSignal)
            if (track != null && track.samples.isNotEmpty()) {
                return track
            }
        }
        return null
    }

    private fun encodePcmToAac(
        pcmSamples: ShortArray,
        sampleRate: Int,
        bitrate: Int,
        hasAudibleSignal: Boolean,
    ): EncodedAudioTrack? {
        return try {
            val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, 1).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16_384)
            }
            val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()

            val encodedSamples = ArrayList<Pair<ByteArray, MediaCodec.BufferInfo>>(pcmSamples.size / AAC_FRAME_SAMPLES + 16)
            var outputFormat: MediaFormat? = null
            val outInfo = MediaCodec.BufferInfo()
            var sampleCursor = 0
            var inputDone = false
            var outputDone = false

            try {
                while (!outputDone) {
                    if (!inputDone) {
                        val inIdx = encoder.dequeueInputBuffer(2_000L)
                        if (inIdx >= 0) {
                            val inBuf = encoder.getInputBuffer(inIdx)!!
                            inBuf.clear()
                            inBuf.order(ByteOrder.LITTLE_ENDIAN)
                            if (sampleCursor >= pcmSamples.size) {
                                val ptsUs = (sampleCursor.toLong() * 1_000_000L) / sampleRate
                                encoder.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                val maxShorts = inBuf.remaining() / 2
                                val chunk = minOf(AAC_FRAME_SAMPLES, maxShorts, pcmSamples.size - sampleCursor)
                                val ptsUs = (sampleCursor.toLong() * 1_000_000L) / sampleRate
                                // Bulk ShortBuffer write is ~10x faster than byte-by-byte loops
                                inBuf.asShortBuffer().put(pcmSamples, sampleCursor, chunk)
                                inBuf.position(chunk * 2)
                                encoder.queueInputBuffer(inIdx, 0, chunk * 2, ptsUs, 0)
                                sampleCursor += chunk
                            }
                        }
                    }

                    // Drain all ready output packets on every cycle so encoder queue never stalls
                    while (true) {
                        val outIdx = encoder.dequeueOutputBuffer(outInfo, if (inputDone) 5_000L else 0L)
                        if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                            break
                        } else if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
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
                                break
                            }
                        }
                    }
                }
            } finally {
                runCatching { encoder.stop() }
                runCatching { encoder.release() }
            }

            outputFormat?.let { EncodedAudioTrack(it, encodedSamples, hasAudibleSignal) }
        } catch (e: Exception) {
            Log.w(TAG, "AAC encoding failed at ${sampleRate}Hz", e)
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
                    input.copyTo(out, bufferSize = 64 * 1024)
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
