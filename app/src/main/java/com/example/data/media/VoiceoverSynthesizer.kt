package com.example.data.media

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.data.model.VoicePersona
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume

private const val TAG = "VoiceoverSynthesizer"
private const val GEMINI_TTS_MODEL = "gemini-3.1-flash-tts-preview"
private const val GEMINI_TTS_TIMEOUT_MS = 28_000L

data class SynthesizedAudioResult(
    val wavFile: File?,
    val durationMs: Long,
    val usedTtsFile: Boolean,
    val usedGeminiVoice: Boolean = false,
)

class VoiceoverSynthesizer(private val context: Context) {

    @Volatile
    private var tts: TextToSpeech? = null
    private var initDeferred: CompletableDeferred<Boolean>? = null
    private var previewPlayer: MediaPlayer? = null

    private suspend fun ensureInitialized(): TextToSpeech? = withContext(Dispatchers.Main) {
        tts?.let { return@withContext it }

        val existingDeferred = initDeferred
        if (existingDeferred != null) {
            val ok = existingDeferred.await()
            return@withContext if (ok) tts else null
        }

        val deferred = CompletableDeferred<Boolean>()
        initDeferred = deferred
        lateinit var engine: TextToSpeech
        engine = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts = engine
                deferred.complete(true)
            } else {
                Log.w(TAG, "TextToSpeech init failed with status=$status")
                deferred.complete(false)
            }
        }
        val ok = withTimeoutOrNull(8_000L) { deferred.await() } ?: false
        if (ok) tts else null
    }

    private fun configureTtsParams(
        engine: TextToSpeech,
        localeTag: String,
        speechRate: Float,
        speechPitch: Float,
        persona: VoicePersona? = null,
    ) {
        val targetLocale = Locale.forLanguageTag(localeTag)
        val langResult = engine.setLanguage(targetLocale)
        if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            Log.w(TAG, "Locale $localeTag unavailable ($langResult); falling back to default")
            engine.setLanguage(Locale.US)
        }
        if (persona != null) {
            runCatching {
                val activeLocale = engine.voice?.locale ?: targetLocale
                val candidates = engine.voices.orEmpty().filter {
                    it.locale.language.equals(activeLocale.language, ignoreCase = true)
                }
                if (candidates.isNotEmpty()) {
                    val wantFemale = persona.preferFemaleTts
                    val matched = candidates.firstOrNull { v ->
                        val n = v.name.lowercase()
                        if (wantFemale) {
                            n.contains("female") || n.contains("sfg") || n.contains("tpf") || n.contains("lpf")
                        } else {
                            n.contains("male") || n.contains("sfb") || n.contains("tpd") || n.contains("iom")
                        }
                    } ?: candidates[persona.ordinal % candidates.size]
                    engine.voice = matched
                }
            }
        }
        engine.setSpeechRate(speechRate.coerceIn(0.6f, 1.8f))
        engine.setPitch(speechPitch.coerceIn(0.6f, 1.6f))
    }

    suspend fun synthesizeSceneVoiceover(
        projectId: String,
        sceneId: String,
        text: String,
        localeTag: String,
        speechRate: Float,
        speechPitch: Float,
        fallbackDurationMs: Long,
        persona: VoicePersona = VoicePersona.KORE,
        styleDirection: String? = null,
    ): SynthesizedAudioResult {
        val cleanText = text.trim()
        if (cleanText.isBlank()) {
            return SynthesizedAudioResult(null, fallbackDurationMs, false)
        }

        val outDir = File(context.filesDir, "voiceover/$projectId").apply { mkdirs() }
        val wavFile = File(outDir, "$sceneId.wav")
        if (wavFile.exists()) wavFile.delete()

        // 1. Primary: Gemini 3.1 Flash TTS with selected studio persona
        val geminiResult = trySynthesizeWithGeminiTts(
            text = cleanText,
            wavFile = wavFile,
            persona = persona,
            speechRate = speechRate,
            styleDirection = styleDirection,
            localeTag = localeTag,
        )
        if (geminiResult != null) {
            return geminiResult
        }

        // 2. Fallback: On-device Android TextToSpeech
        return synthesizeWithAndroidTts(
            cleanText = cleanText,
            wavFile = wavFile,
            localeTag = localeTag,
            speechRate = speechRate,
            speechPitch = speechPitch,
            fallbackDurationMs = fallbackDurationMs,
            persona = persona,
        )
    }

    @OptIn(com.google.firebase.ai.type.PublicPreviewAPI::class)
    private suspend fun trySynthesizeWithGeminiTts(
        text: String,
        wavFile: File,
        persona: VoicePersona,
        speechRate: Float,
        styleDirection: String?,
        localeTag: String,
    ): SynthesizedAudioResult? = withContext(Dispatchers.IO) {
        try {
            val config = generationConfig {
                responseModalities = listOf(ResponseModality.AUDIO)
                speechConfig = SpeechConfig(voice = Voice(persona.geminiVoiceName))
            }
            val model = Firebase.ai.generativeModel(
                modelName = GEMINI_TTS_MODEL,
                generationConfig = config,
            )

            val paceDesc = when {
                speechRate <= 0.88f -> "slow, deliberate pace"
                speechRate >= 1.15f -> "brisk, energetic pace"
                else -> "natural balanced pace"
            }
            val direction = styleDirection?.takeIf { it.isNotBlank() } ?: persona.stylePromptHint
            val langHint = if (localeTag.startsWith("bn", ignoreCase = true)) {
                " in natural Bengali"
            } else if (localeTag.startsWith("hi", ignoreCase = true)) {
                " in natural Hindi"
            } else {
                ""
            }
            val ttsPrompt = "Read the following script aloud$langHint with a $direction and $paceDesc. " +
                "Speak only the script text clearly with no intro or extra commentary:\n\n$text"

            val response = withTimeout(GEMINI_TTS_TIMEOUT_MS) {
                model.generateContent(ttsPrompt)
            }

            val audioPart = response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<InlineDataPart>()
                ?.firstOrNull { it.mimeType.startsWith("audio/", ignoreCase = true) }
                ?: return@withContext null

            val rawBytes = audioPart.inlineData
            if (rawBytes.size < 256) return@withContext null

            saveAudioPartToWav(rawBytes, audioPart.mimeType, wavFile)
            val durationMs = readWavDurationMs(wavFile)
            if (durationMs > 300L) {
                SynthesizedAudioResult(
                    wavFile = wavFile,
                    durationMs = durationMs + 400L,
                    usedTtsFile = true,
                    usedGeminiVoice = true,
                )
            } else {
                wavFile.delete()
                null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Gemini TTS failed for ${persona.geminiVoiceName}; falling back to Android TTS", e)
            wavFile.delete()
            null
        }
    }

    private fun saveAudioPartToWav(bytes: ByteArray, mimeType: String, outFile: File) {
        val lowerMime = mimeType.lowercase()
        val isAlreadyWav = lowerMime.contains("wav") ||
            (bytes.size > 12 && bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte())
        if (isAlreadyWav) {
            FileOutputStream(outFile).use { it.write(bytes) }
            return
        }

        // Parse PCM sample rate from mimeType (e.g. "audio/L16;codec=pcm;rate=24000")
        val rateMatch = Regex("rate=(\\d+)", RegexOption.IGNORE_CASE).find(mimeType)
        val sampleRate = rateMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 24_000
        writePcm16MonoWav(bytes, sampleRate, outFile)
    }

    private fun writePcm16MonoWav(pcmBytes: ByteArray, sampleRate: Int, outFile: File) {
        val channels = 1
        val bitsPerSample = 16
        val byteRate = sampleRate * channels * (bitsPerSample / 8)
        val blockAlign = channels * (bitsPerSample / 8)
        val totalDataLen = pcmBytes.size
        val totalAudioLen = totalDataLen + 36

        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(totalAudioLen)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // PCM chunk size
            putShort(1.toShort()) // Audio format: PCM
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort(blockAlign.toShort())
            putShort(bitsPerSample.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(totalDataLen)
        }.array()

        FileOutputStream(outFile).use { out ->
            out.write(header)
            out.write(pcmBytes)
        }
    }

    private suspend fun synthesizeWithAndroidTts(
        cleanText: String,
        wavFile: File,
        localeTag: String,
        speechRate: Float,
        speechPitch: Float,
        fallbackDurationMs: Long,
        persona: VoicePersona?,
    ): SynthesizedAudioResult {
        val engine = ensureInitialized()
        if (engine == null) {
            return SynthesizedAudioResult(
                null,
                estimateSpeechDurationMs(cleanText, speechRate, fallbackDurationMs),
                false,
                usedGeminiVoice = false,
            )
        }

        val synthesized = withTimeoutOrNull(25_000L) {
            suspendCancellableCoroutine<Boolean> { cont ->
                val utteranceId = "utt_${UUID.randomUUID()}"
                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) {}
                    override fun onDone(id: String?) {
                        if (id == utteranceId && cont.isActive) {
                            cont.resume(true)
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(id: String?) {
                        if (id == utteranceId && cont.isActive) {
                            cont.resume(false)
                        }
                    }

                    override fun onError(id: String?, errorCode: Int) {
                        if (id == utteranceId && cont.isActive) {
                            Log.w(TAG, "TTS synthesizeToFile errorCode=$errorCode")
                            cont.resume(false)
                        }
                    }
                })

                configureTtsParams(engine, localeTag, speechRate, speechPitch, persona)
                val params = Bundle().apply {
                    putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, utteranceId)
                }
                val result = engine.synthesizeToFile(cleanText, params, wavFile, utteranceId)
                if (result != TextToSpeech.SUCCESS && cont.isActive) {
                    cont.resume(false)
                }
            }
        } ?: false

        if (synthesized && wavFile.exists() && wavFile.length() > 128L) {
            val wavDuration = readWavDurationMs(wavFile)
            if (wavDuration > 400L) {
                return SynthesizedAudioResult(
                    wavFile = wavFile,
                    durationMs = wavDuration + 450L,
                    usedTtsFile = true,
                    usedGeminiVoice = false,
                )
            }
        }

        wavFile.delete()
        return SynthesizedAudioResult(
            wavFile = null,
            durationMs = estimateSpeechDurationMs(cleanText, speechRate, fallbackDurationMs),
            usedTtsFile = false,
            usedGeminiVoice = false,
        )
    }

    suspend fun previewPersonaVoice(
        persona: VoicePersona,
        localeTag: String,
        speechRate: Float,
        speechPitch: Float,
        styleDirection: String? = null,
    ): Boolean {
        stopAudioPreview()
        val isBn = localeTag.startsWith("bn", ignoreCase = true)
        val isHi = localeTag.startsWith("hi", ignoreCase = true)
        val sampleText = when {
            isBn -> "হ্যালো! আমি ${persona.displayName}, আপনার ভিডিওর জন্য আমার কণ্ঠস্বর ব্যবহার করতে পারেন।"
            isHi -> "नमस्ते! मैं ${persona.displayName} हूँ, आपके वीडियो के लिए तैयार हूँ।"
            else -> "Hello! I am ${persona.displayName}, ready to narrate your next video story."
        }

        val cacheDir = File(context.cacheDir, "voice_previews").apply { mkdirs() }
        val previewFile = File(cacheDir, "preview_${persona.name.lowercase()}_${if (isBn) "bn" else if (isHi) "hi" else "en"}.wav")

        // Reuse cached preview if already synthesized with no custom style override
        if (styleDirection.isNullOrBlank() && previewFile.exists() && previewFile.length() > 1024L) {
            playAudioFile(previewFile)
            return true
        }

        val targetFile = if (styleDirection.isNullOrBlank()) {
            previewFile
        } else {
            File(cacheDir, "preview_custom_${System.currentTimeMillis()}.wav")
        }

        val geminiResult = trySynthesizeWithGeminiTts(
            text = sampleText,
            wavFile = targetFile,
            persona = persona,
            speechRate = speechRate,
            styleDirection = styleDirection,
            localeTag = localeTag,
        )
        if (geminiResult?.wavFile != null) {
            playAudioFile(geminiResult.wavFile)
            return true
        }

        speakLive(sampleText, localeTag, speechRate, speechPitch, persona)
        return false
    }

    suspend fun playAudioFile(file: File): Boolean = withContext(Dispatchers.Main) {
        if (!file.exists()) return@withContext false
        stopAudioPreview()
        runCatching {
            val player = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                prepare()
                setOnCompletionListener {
                    runCatching { release() }
                    if (previewPlayer === this) previewPlayer = null
                }
                start()
            }
            previewPlayer = player
            true
        }.getOrDefault(false)
    }

    fun stopAudioPreview() {
        runCatching {
            previewPlayer?.let {
                if (it.isPlaying) it.stop()
                it.release()
            }
        }
        previewPlayer = null
        stopLiveSpeech()
    }

    suspend fun speakLive(
        text: String,
        localeTag: String,
        speechRate: Float,
        speechPitch: Float,
        persona: VoicePersona? = null,
    ) {
        val engine = ensureInitialized() ?: return
        withContext(Dispatchers.Main) {
            configureTtsParams(engine, localeTag, speechRate, speechPitch, persona)
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "live_${System.currentTimeMillis()}")
        }
    }

    fun stopLiveSpeech() {
        runCatching { tts?.stop() }
    }

    fun release() {
        stopAudioPreview()
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        initDeferred = null
    }

    private fun estimateSpeechDurationMs(text: String, rate: Float, fallbackMs: Long): Long {
        val words = text.split(Regex("\\s+")).count { it.isNotBlank() }.coerceAtLeast(3)
        val ms = ((words * 420f) / rate.coerceIn(0.6f, 1.8f)).toLong()
        return maxOf(ms, fallbackMs).coerceIn(3200L, 35000L)
    }

    companion object {
        data class WavFormat(
            val sampleRate: Int,
            val channels: Int,
            val bitsPerSample: Int,
            val dataOffset: Int,
            val dataSize: Int,
        )

        fun readAudioDurationMs(file: File): Long {
            if (!file.exists() || file.length() < 128L) return 0L
            if (file.extension.equals("wav", ignoreCase = true)) {
                val wavDur = readWavDurationMs(file)
                if (wavDur > 0L) return wavDur
            }
            val retriever = MediaMetadataRetriever()
            return try {
                retriever.setDataSource(file.absolutePath)
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L
            } catch (e: Exception) {
                Log.w(TAG, "Failed to read audio duration for ${file.name}", e)
                0L
            } finally {
                runCatching { retriever.release() }
            }
        }

        fun decodeAudioToMonoPcm16(file: File, targetSampleRate: Int): ShortArray {
            if (!file.exists()) return ShortArray(0)
            if (file.extension.equals("wav", ignoreCase = true)) {
                val wavPcm = readAndResampleWavToMono16(file, targetSampleRate)
                if (wavPcm.isNotEmpty()) return wavPcm
            }
            return decodeCompressedAudioToMono16(file, targetSampleRate)
        }

        fun readAndResampleWavToMono16(file: File, targetSampleRate: Int): ShortArray {
            val fmt = parseWavHeader(file) ?: return ShortArray(0)
            val payloadSize = (file.length() - fmt.dataOffset).toInt().coerceAtLeast(0)
            if (payloadSize <= 0) return ShortArray(0)

            val rawBytes = ByteArray(minOf(payloadSize, fmt.dataSize.takeIf { it > 0 } ?: payloadSize))
            FileInputStream(file).use { fis ->
                fis.skip(fmt.dataOffset.toLong())
                var readTotal = 0
                while (readTotal < rawBytes.size) {
                    val r = fis.read(rawBytes, readTotal, rawBytes.size - readTotal)
                    if (r <= 0) break
                    readTotal += r
                }
            }

            val bytesPerSample = (fmt.bitsPerSample / 8).coerceAtLeast(1)
            val frameCount = rawBytes.size / (bytesPerSample * fmt.channels)
            if (frameCount <= 0) return ShortArray(0)

            val monoSrc = ShortArray(frameCount)
            val bb = ByteBuffer.wrap(rawBytes).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until frameCount) {
                val byteIdx = i * fmt.channels * bytesPerSample
                monoSrc[i] = if (bytesPerSample >= 2 && byteIdx + 1 < rawBytes.size) {
                    bb.getShort(byteIdx)
                } else {
                    ((rawBytes[byteIdx].toInt() and 0xFF) - 128).shl(8).toShort()
                }
            }
            return resampleMono(monoSrc, fmt.sampleRate, targetSampleRate)
        }

        private fun decodeCompressedAudioToMono16(file: File, targetSampleRate: Int): ShortArray {
            val extractor = MediaExtractor()
            var codec: MediaCodec? = null
            return try {
                extractor.setDataSource(file.absolutePath)
                var audioTrackIdx = -1
                var inputFormat: MediaFormat? = null
                for (i in 0 until extractor.trackCount) {
                    val fmt = extractor.getTrackFormat(i)
                    val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                    if (mime.startsWith("audio/")) {
                        audioTrackIdx = i
                        inputFormat = fmt
                        break
                    }
                }
                if (audioTrackIdx < 0 || inputFormat == null) return ShortArray(0)

                extractor.selectTrack(audioTrackIdx)
                val mime = inputFormat.getString(MediaFormat.KEY_MIME)!!
                var sampleRate = inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                var channels = inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)

                codec = MediaCodec.createDecoderByType(mime).apply {
                    configure(inputFormat, null, null, 0)
                    start()
                }

                val collected = ArrayList<Short>(sampleRate * 4)
                val info = MediaCodec.BufferInfo()
                var sawInputEos = false
                var sawOutputEos = false

                while (!sawOutputEos) {
                    if (!sawInputEos) {
                        val inIdx = codec.dequeueInputBuffer(5_000L)
                        if (inIdx >= 0) {
                            val inBuf = codec.getInputBuffer(inIdx)!!
                            val readSize = extractor.readSampleData(inBuf, 0)
                            if (readSize < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                sawInputEos = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, readSize, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }

                    val outIdx = codec.dequeueOutputBuffer(info, 5_000L)
                    if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        val outFmt = codec.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                        }
                    } else if (outIdx >= 0) {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0) {
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            val chunk = ByteArray(info.size)
                            outBuf.get(chunk)
                            val bb = ByteBuffer.wrap(chunk).order(ByteOrder.LITTLE_ENDIAN)
                            val frameSize = channels * 2
                            val frames = chunk.size / frameSize
                            for (f in 0 until frames) {
                                var sum = 0
                                for (c in 0 until channels) {
                                    sum += bb.getShort(f * frameSize + c * 2).toInt()
                                }
                                collected.add((sum / channels).toShort())
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            sawOutputEos = true
                        }
                    }
                }

                val srcPcm = ShortArray(collected.size) { collected[it] }
                resampleMono(srcPcm, sampleRate, targetSampleRate)
            } catch (e: Exception) {
                Log.w(TAG, "Failed decoding audio file ${file.name}", e)
                ShortArray(0)
            } finally {
                runCatching { codec?.stop() }
                runCatching { codec?.release() }
                runCatching { extractor.release() }
            }
        }

        private fun resampleMono(src: ShortArray, srcRate: Int, dstRate: Int): ShortArray {
            if (src.isEmpty() || srcRate <= 0 || srcRate == dstRate) return src
            val outCount = ((src.size.toLong() * dstRate) / srcRate).toInt().coerceAtLeast(1)
            val resampled = ShortArray(outCount)
            val ratio = srcRate.toFloat() / dstRate.toFloat()
            for (i in 0 until outCount) {
                val srcIdx = (i * ratio).toInt().coerceIn(0, src.size - 1)
                resampled[i] = src[srcIdx]
            }
            return resampled
        }

        fun parseWavHeader(file: File): WavFormat? {
            if (!file.exists() || file.length() < 44L) return null
            return try {
                RandomAccessFile(file, "r").use { raf ->
                    val header = ByteArray(minOf(4096, file.length().toInt()))
                    raf.readFully(header)
                    val bb = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
                    if (header[0] != 'R'.code.toByte() || header[1] != 'I'.code.toByte()) return null

                    var pos = 12
                    var sampleRate = 22050
                    var channels = 1
                    var bitsPerSample = 16
                    var dataOffset = -1
                    var dataSize = 0

                    while (pos + 8 <= header.size) {
                        val id = String(header, pos, 4, Charsets.US_ASCII)
                        val chunkSize = bb.getInt(pos + 4)
                        val bodyPos = pos + 8
                        if (id == "fmt " && bodyPos + 16 <= header.size) {
                            channels = bb.getShort(bodyPos + 2).toInt() and 0xFFFF
                            sampleRate = bb.getInt(bodyPos + 4)
                            bitsPerSample = bb.getShort(bodyPos + 14).toInt() and 0xFFFF
                        } else if (id == "data") {
                            dataOffset = bodyPos
                            dataSize = chunkSize.coerceAtLeast(0)
                            break
                        }
                        if (chunkSize <= 0) break
                        pos = bodyPos + chunkSize + (chunkSize % 2)
                    }

                    if (dataOffset < 0) return null
                    WavFormat(sampleRate, channels.coerceAtLeast(1), bitsPerSample.coerceAtLeast(8), dataOffset, dataSize)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to parse WAV header", e)
                null
            }
        }

        fun readWavDurationMs(file: File): Long {
            val fmt = parseWavHeader(file) ?: return 0L
            val bytesPerSec = fmt.sampleRate.toLong() * fmt.channels * (fmt.bitsPerSample / 8)
            if (bytesPerSec <= 0L) return 0L
            val actualDataBytes = minOf(fmt.dataSize.toLong(), (file.length() - fmt.dataOffset).coerceAtLeast(0L))
            return (actualDataBytes * 1000L) / bytesPerSec
        }
    }
}
