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
import com.example.data.model.NarrationEmotion
import com.example.data.model.VoiceEngineSettings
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
    val fallbackReason: String? = null,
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
        val candidatesToTry = buildList {
            when {
                localeTag.startsWith("bn-IN", ignoreCase = true) -> {
                    add(Locale.forLanguageTag("bn-IN"))
                    add(Locale.forLanguageTag("bn-BD"))
                }
                localeTag.startsWith("bn", ignoreCase = true) -> {
                    add(Locale.forLanguageTag("bn-BD"))
                    add(Locale.forLanguageTag("bn-IN"))
                }
                localeTag.startsWith("hi", ignoreCase = true) -> add(Locale.forLanguageTag("hi-IN"))
                localeTag.startsWith("ar", ignoreCase = true) -> {
                    add(Locale.forLanguageTag("ar-EG"))
                    add(Locale.forLanguageTag("ar-SA"))
                }
                localeTag.startsWith("en-GB", ignoreCase = true) -> {
                    add(Locale.UK)
                    add(Locale.US)
                }
                else -> add(Locale.forLanguageTag(localeTag))
            }
            add(Locale.US)
        }

        var chosenLocale = Locale.US
        for (loc in candidatesToTry) {
            val res = engine.setLanguage(loc)
            if (res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED) {
                chosenLocale = loc
                break
            }
        }

        if (persona != null) {
            runCatching {
                val matchingVoices = engine.voices.orEmpty().filter {
                    it.locale.language.equals(chosenLocale.language, ignoreCase = true)
                }
                if (matchingVoices.isNotEmpty()) {
                    val wantFemale = persona.preferFemaleTts
                    val matched = matchingVoices.firstOrNull { v ->
                        val n = v.name.lowercase()
                        if (wantFemale) {
                            n.contains("female") || n.contains("sfg") || n.contains("tpf") || n.contains("lpf") || n.contains("#female")
                        } else {
                            n.contains("male") || n.contains("sfb") || n.contains("tpd") || n.contains("iom") || n.contains("#male")
                        }
                    } ?: matchingVoices[persona.ordinal % matchingVoices.size]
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
        persona: VoicePersona = VoicePersona.DEEP_CINEMATIC_MALE,
        styleDirection: String? = null,
        emotion: NarrationEmotion = NarrationEmotion.SERIOUS,
        engineSettings: VoiceEngineSettings = VoiceEngineSettings(),
    ): SynthesizedAudioResult {
        val cleanText = text.trim()
        if (cleanText.isBlank()) {
            return SynthesizedAudioResult(null, fallbackDurationMs, false)
        }

        val outDir = File(context.filesDir, "voiceover/$projectId").apply { mkdirs() }
        val wavFile = File(outDir, "$sceneId.wav")
        if (wavFile.exists()) wavFile.delete()

        val effectiveLocale = resolveEffectiveLocaleTag(cleanText, localeTag, persona)
        val pauseMs = engineSettings.pauseDurationMs.toLong().coerceIn(150L, 1400L)

        // 1. Primary: Gemini 3.1 Flash TTS with emotion, accent, pronunciation & cinematic delivery
        val geminiResult = trySynthesizeWithGeminiTts(
            text = cleanText,
            wavFile = wavFile,
            persona = persona,
            speechRate = speechRate,
            speechPitch = speechPitch,
            styleDirection = styleDirection,
            localeTag = effectiveLocale,
            emotion = emotion,
            engineSettings = engineSettings,
            trailingPauseMs = pauseMs,
        )
        if (geminiResult != null) {
            return geminiResult
        }

        // 2. Fallback: On-device Android TextToSpeech with smart locale & gender matching
        return synthesizeWithAndroidTts(
            cleanText = cleanText,
            wavFile = wavFile,
            localeTag = effectiveLocale,
            speechRate = speechRate,
            speechPitch = speechPitch,
            fallbackDurationMs = fallbackDurationMs,
            persona = persona,
            trailingPauseMs = pauseMs,
        )
    }

    @OptIn(com.google.firebase.ai.type.PublicPreviewAPI::class)
    private suspend fun trySynthesizeWithGeminiTts(
        text: String,
        wavFile: File,
        persona: VoicePersona,
        speechRate: Float,
        speechPitch: Float,
        styleDirection: String?,
        localeTag: String,
        emotion: NarrationEmotion = NarrationEmotion.SERIOUS,
        engineSettings: VoiceEngineSettings = VoiceEngineSettings(),
        trailingPauseMs: Long = 350L,
        skipShaping: Boolean = false,
    ): SynthesizedAudioResult? = withContext(Dispatchers.IO) {
        val paceDesc = when {
            speechRate <= 0.86f -> "slow, deliberate, authoritative documentary pace"
            speechRate <= 0.94f -> "measured, controlled cinematic pace"
            speechRate >= 1.15f -> "brisk, energetic pace"
            else -> "natural balanced documentary pace"
        }
        val pitchDesc = when {
            speechPitch <= 0.78f -> "extra deep, thick, heavy, booming bass male voice with strong chest resonance"
            speechPitch <= 0.88f -> "very deep bass-baritone chest register with warm studio microphone proximity resonance"
            speechPitch <= 0.96f -> "low warm resonant register"
            speechPitch >= 1.25f -> "thin, sharp, bright, light high-pitched youthful voice"
            speechPitch >= 1.10f -> "lighter, brighter, crisper higher vocal register"
            else -> "natural balanced vocal register"
        }
        val intensityDesc = when {
            engineSettings.emotionIntensity >= 0.82f -> "strong, gripping"
            engineSettings.emotionIntensity >= 0.45f -> "clear, expressive"
            else -> "subtle, restrained"
        }
        val deliveryModeDesc = buildList {
            if (engineSettings.naturalSpeechMode) add("authentic human breathing and natural phrasing")
            if (engineSettings.dramaticDeliveryMode || engineSettings.is48LawsCinematicMode) {
                add("dramatic psychological pauses after key words, zero robotic flatness")
            }
            if (engineSettings.is48LawsCinematicMode) {
                add("dark, authoritative storytelling worthy of Robert Greene's The 48 Laws of Power")
            }
        }.joinToString(", ")

        val direction = styleDirection?.takeIf { it.isNotBlank() } ?: persona.stylePromptHint
        val hasBengali = text.any { it in '\u0980'..'\u09FF' }
        val hasArabic = text.any { it in '\u0600'..'\u06FF' }
        val hasDevanagari = text.any { it in '\u0900'..'\u097F' }
        val hasLatin = text.any { it in 'a'..'z' || it in 'A'..'Z' }

        val bcp47 = when {
            hasBengali && localeTag.startsWith("bn-IN", ignoreCase = true) -> "bn-IN"
            hasBengali || localeTag.startsWith("bn", ignoreCase = true) -> "bn-BD"
            hasArabic || localeTag.startsWith("ar", ignoreCase = true) -> "ar-EG"
            hasDevanagari || localeTag.startsWith("hi", ignoreCase = true) -> "hi-IN"
            localeTag.startsWith("en-GB", ignoreCase = true) || persona.accentHint == "en-GB" -> "en-GB"
            else -> "en-US"
        }
        val langHint = when {
            bcp47 == "bn-IN" && hasLatin -> "in natural West Bengal Bengali with crisp English pronunciation for English words"
            bcp47 == "bn-IN" -> "in natural, expressive West Bengal Bengali"
            bcp47.startsWith("bn") && hasLatin -> "in natural, human-sounding Bangladeshi Bengali with accurate English pronunciation for English words"
            bcp47.startsWith("bn") -> "in natural, authentic Bangladeshi Bengali"
            bcp47.startsWith("ar") -> "in clear, dignified Arabic"
            bcp47.startsWith("hi") -> "in natural, expressive Hindi"
            bcp47 == "en-GB" -> "in refined, crisp British English (RP documentary accent)"
            else -> "in crisp, authoritative American English"
        }
        val pronNote = engineSettings.pronunciationHint.trim()
            .takeIf { it.isNotBlank() }
            ?.let { " Pronunciation guidance: $it." }
            .orEmpty()

        val ttsPrompt = "Read the following documentary narration $langHint. " +
            "Voice identity: $direction. " +
            "Emotion for this exact line: ${emotion.label} ($intensityDesc — ${emotion.deliveryHint}). " +
            "Cadence: $paceDesc, $pitchDesc" +
            (if (deliveryModeDesc.isNotBlank()) ", $deliveryModeDesc" else "") +
            ".$pronNote Speak ONLY the script text below with no intro or extra commentary:\n\n$text"

        // Retry with explicit BCP-47 languageCode first, then voice-only fallback if language code is rejected
        val attempts = listOf(bcp47, bcp47, null)
        for ((idx, attemptLangCode) in attempts.withIndex()) {
            try {
                val speechCfg = if (attemptLangCode != null) {
                    SpeechConfig(voice = Voice(persona.geminiVoiceName), languageCode = attemptLangCode)
                } else {
                    SpeechConfig(voice = Voice(persona.geminiVoiceName))
                }
                val config = generationConfig {
                    responseModalities = listOf(ResponseModality.AUDIO)
                    speechConfig = speechCfg
                }
                val model = Firebase.ai.generativeModel(
                    modelName = GEMINI_TTS_MODEL,
                    generationConfig = config,
                )

                val response = withTimeout(GEMINI_TTS_TIMEOUT_MS) {
                    model.generateContent(ttsPrompt)
                }

                val audioPart = response.candidates.firstOrNull()
                    ?.content?.parts?.filterIsInstance<InlineDataPart>()
                    ?.firstOrNull {
                        val m = it.mimeType.lowercase()
                        m.startsWith("audio/") || m.contains("pcm") || m.contains("wav") || m.contains("mpeg")
                    }

                if (audioPart != null && audioPart.inlineData.size >= 256) {
                    val isDeepPersona = isDeepMalePersona(persona)
                    saveAudioPartToWav(
                        bytes = audioPart.inlineData,
                        mimeType = audioPart.mimeType,
                        outFile = wavFile,
                        speechPitch = speechPitch,
                        isDeepPersona = isDeepPersona,
                        skipShaping = skipShaping,
                    )
                    val durationMs = readWavDurationMs(wavFile)
                    if (durationMs > 300L) {
                        return@withContext SynthesizedAudioResult(
                            wavFile = wavFile,
                            durationMs = durationMs + trailingPauseMs,
                            usedTtsFile = true,
                            usedGeminiVoice = true,
                        )
                    } else {
                        wavFile.delete()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Gemini TTS attempt ${idx + 1} (lang=$attemptLangCode) failed for ${persona.geminiVoiceName}", e)
                wavFile.delete()
                val msg = e.message.orEmpty().lowercase()
                // Do not retry auth / App Check errors
                if ("app check" in msg || "403" in msg || "401" in msg) {
                    return@withContext null
                }
                if (idx < attempts.lastIndex) {
                    kotlinx.coroutines.delay(700L * (idx + 1))
                }
            }
        }
        null
    }

    private fun saveAudioPartToWav(
        bytes: ByteArray,
        mimeType: String,
        outFile: File,
        speechPitch: Float = 1.0f,
        isDeepPersona: Boolean = false,
        skipShaping: Boolean = false,
    ) {
        val safePitch = speechPitch.coerceIn(0.65f, 1.45f)
        val lowerMime = mimeType.lowercase()
        val isAlreadyWav = lowerMime.contains("wav") ||
            (bytes.size > 12 && bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte())
        if (isAlreadyWav) {
            if (!skipShaping && bytes.size > 44) {
                val sampleRate = ByteBuffer.wrap(bytes, 24, 4).order(ByteOrder.LITTLE_ENDIAN).int.coerceIn(8_000, 48_000)
                val pcmCopy = bytes.copyOfRange(44, bytes.size)
                val shaped = AudioVoiceProcessor.processVoicePcm16(pcmCopy, sampleRate, safePitch, isDeepPersona)
                writePcm16MonoWav(shaped, sampleRate, outFile)
            } else {
                FileOutputStream(outFile).use { it.write(bytes) }
            }
            return
        }

        // Parse PCM sample rate from mimeType (e.g. "audio/L16;codec=pcm;rate=24000")
        val rateMatch = Regex("rate=(\\d+)", RegexOption.IGNORE_CASE).find(mimeType)
        val sampleRate = rateMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 24_000
        val processed = if (!skipShaping) {
            AudioVoiceProcessor.processVoicePcm16(bytes, sampleRate, safePitch, isDeepPersona)
        } else {
            bytes
        }
        writePcm16MonoWav(processed, sampleRate, outFile)
    }

    private fun processExistingWavFile(
        srcWav: File,
        dstWav: File,
        speechPitch: Float,
        isDeepPersona: Boolean,
        isFallbackTts: Boolean = false,
    ): Boolean {
        val fmt = parseWavHeader(srcWav) ?: return false
        val totalBytes = (srcWav.length() - fmt.dataOffset).toInt().coerceAtLeast(0)
        val readSize = minOf(totalBytes, fmt.dataSize.takeIf { it > 0 } ?: totalBytes)
        if (readSize < 64) return false

        val rawBytes = ByteArray(readSize)
        FileInputStream(srcWav).use { fis ->
            fis.skip(fmt.dataOffset.toLong())
            var readTotal = 0
            while (readTotal < rawBytes.size) {
                val r = fis.read(rawBytes, readTotal, rawBytes.size - readTotal)
                if (r <= 0) break
                readTotal += r
            }
        }
        // Convert to mono 16-bit PCM if the source WAV has multiple channels
        val monoBytes = if (fmt.channels <= 1 && fmt.bitsPerSample == 16) {
            rawBytes
        } else {
            val bytesPerSample = (fmt.bitsPerSample / 8).coerceAtLeast(1)
            val frames = rawBytes.size / (bytesPerSample * fmt.channels)
            val out = ByteArray(frames * 2)
            val srcBb = ByteBuffer.wrap(rawBytes).order(ByteOrder.LITTLE_ENDIAN)
            val dstBb = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until frames) {
                val idx = i * fmt.channels * bytesPerSample
                val sample = if (bytesPerSample >= 2 && idx + 1 < rawBytes.size) {
                    srcBb.getShort(idx)
                } else {
                    (((rawBytes[idx].toInt() and 0xFF) - 128) shl 8).toShort()
                }
                dstBb.putShort(i * 2, sample)
            }
            out
        }
        val shaped = AudioVoiceProcessor.processVoicePcm16(
            pcmBytes = monoBytes,
            sampleRate = fmt.sampleRate.coerceIn(8_000, 48_000),
            speechPitch = speechPitch.coerceIn(0.65f, 1.45f),
            isDeepPersona = isDeepPersona,
            isFallbackTts = isFallbackTts,
        )
        writePcm16MonoWav(shaped, fmt.sampleRate.coerceIn(8_000, 48_000), dstWav)
        return dstWav.exists() && dstWav.length() > 128L
    }

    private fun isDeepMalePersona(persona: VoicePersona?): Boolean {
        return persona == VoicePersona.MOTIVATIONAL_DEEP_MALE ||
            persona == VoicePersona.MOTIVATIONAL_PASSION_MALE ||
            persona == VoicePersona.DEEP_ROKTOBANDU_MALE ||
            persona == VoicePersona.DEEP_CINEMATIC_MALE ||
            persona == VoicePersona.DARK_MYSTERIOUS_MALE ||
            persona == VoicePersona.ROYAL_HISTORICAL_MALE ||
            persona == VoicePersona.POWERFUL_NARRATOR_MALE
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
        trailingPauseMs: Long = 450L,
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
            // Apply real pitch/thickness & broadcast clarity EQ to Android TTS fallback too!
            val shapedTmp = File(wavFile.parentFile, "${wavFile.nameWithoutExtension}_shaped.wav")
            val shapedOk = withContext(Dispatchers.IO) {
                runCatching {
                    processExistingWavFile(
                        srcWav = wavFile,
                        dstWav = shapedTmp,
                        speechPitch = speechPitch,
                        isDeepPersona = isDeepMalePersona(persona),
                        isFallbackTts = true,
                    )
                }.getOrDefault(false)
            }
            if (shapedOk && shapedTmp.exists()) {
                wavFile.delete()
                shapedTmp.renameTo(wavFile)
            } else {
                shapedTmp.delete()
            }
            val wavDuration = readWavDurationMs(wavFile)
            if (wavDuration > 400L) {
                return SynthesizedAudioResult(
                    wavFile = wavFile,
                    durationMs = wavDuration + trailingPauseMs,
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
        engineSettings: VoiceEngineSettings = VoiceEngineSettings(),
        emotion: NarrationEmotion = NarrationEmotion.MYSTERIOUS,
    ): Boolean {
        stopAudioPreview()
        val isBn = localeTag.startsWith("bn", ignoreCase = true)
        val isBnIn = localeTag.startsWith("bn-IN", ignoreCase = true)
        val isHi = localeTag.startsWith("hi", ignoreCase = true)
        val isAr = localeTag.startsWith("ar", ignoreCase = true)
        val isGb = localeTag.startsWith("en-GB", ignoreCase = true) || (!isBn && !isHi && !isAr && persona.accentHint == "en-GB")
        val sampleText = when {
            isBn -> "ক্ষমতা কখনো সরাসরি অর্জন করা যায় না। কখনো কখনো নীরবতাই সবচেয়ে শক্তিশালী অস্ত্র।"
            isHi -> "शक्ति हमेशा सीधे हासिल नहीं होती। कभी-कभी खामोशी ही सबसे ताकतवर हथियार होती है।"
            isAr -> "القوة لا تُكتسب دائمًا بالقوة المباشرة. أحيانًا يكون الصمت هو السلاح الأقوى."
            else -> "Power is not always gained through strength. Sometimes, silence is the most powerful weapon."
        }
        val effectiveTag = when {
            isBnIn -> "bn-IN"
            isBn -> "bn-BD"
            isHi -> "hi-IN"
            isAr -> "ar-EG"
            isGb -> "en-GB"
            else -> "en-US"
        }

        val cacheDir = File(context.cacheDir, "voice_previews").apply { mkdirs() }
        val langKey = effectiveTag.replace('-', '_').lowercase()
        val rawPreviewFile = File(cacheDir, "r8_raw_preview_v5_${persona.name.lowercase()}_${langKey}.wav")
        val pitchBucket = (speechPitch.coerceIn(0.65f, 1.45f) * 100f).toInt()
        val shapedPreviewFile = File(cacheDir, "r8_shaped_v5_${persona.name.lowercase()}_${langKey}_p${pitchBucket}.wav")

        val isDefaultStyle = engineSettings.pronunciationHint.isBlank()
        // If we have a cached RAW Gemini preview for this persona+language, reshape it in ~40ms
        // so moving the মোটা ↔ চিকন slider gives INSTANT, genuinely audible tone feedback!
        if (isDefaultStyle && rawPreviewFile.exists() && rawPreviewFile.length() > 1024L) {
            val shapedOk = withContext(Dispatchers.IO) {
                processExistingWavFile(
                    srcWav = rawPreviewFile,
                    dstWav = shapedPreviewFile,
                    speechPitch = speechPitch,
                    isDeepPersona = isDeepMalePersona(persona),
                )
            }
            if (shapedOk) {
                playAudioFile(shapedPreviewFile, engineSettings.voiceVolume)
                return true
            }
        }

        // Synthesize fresh preview from Gemini TTS (save unshaped raw base for instant tone slider changes)
        val freshTarget = if (isDefaultStyle) {
            rawPreviewFile
        } else {
            File(cacheDir, "preview_custom_${System.currentTimeMillis()}.wav")
        }

        val geminiResult = trySynthesizeWithGeminiTts(
            text = sampleText,
            wavFile = freshTarget,
            persona = persona,
            speechRate = speechRate,
            speechPitch = 1.0f, // Keep raw base neutral so our DSP pitch shifter scales cleanly in both directions!
            styleDirection = styleDirection,
            localeTag = effectiveTag,
            emotion = emotion,
            engineSettings = engineSettings,
            skipShaping = isDefaultStyle,
        )
        if (geminiResult?.wavFile != null) {
            val shapedOk = withContext(Dispatchers.IO) {
                processExistingWavFile(
                    srcWav = geminiResult.wavFile,
                    dstWav = shapedPreviewFile,
                    speechPitch = speechPitch,
                    isDeepPersona = isDeepMalePersona(persona),
                )
            }
            playAudioFile(if (shapedOk) shapedPreviewFile else geminiResult.wavFile, engineSettings.voiceVolume)
            return true
        }

        // Fallback: synthesize via Android TTS to WAV and run real DSP shaping so preview ALWAYS matches video tone!
        val fallbackRaw = File(cacheDir, "preview_tts_fallback_${System.currentTimeMillis()}.wav")
        val ttsRes = synthesizeWithAndroidTts(
            cleanText = sampleText,
            wavFile = fallbackRaw,
            localeTag = effectiveTag,
            speechRate = speechRate,
            speechPitch = speechPitch,
            fallbackDurationMs = 4000L,
            persona = persona,
            trailingPauseMs = 150L,
        )
        if (ttsRes.wavFile != null) {
            playAudioFile(ttsRes.wavFile, engineSettings.voiceVolume)
        } else {
            speakLive(sampleText, effectiveTag, speechRate, speechPitch, persona)
        }
        return false
    }

    suspend fun playAudioFile(file: File, volume: Float = 1.0f): Boolean = withContext(Dispatchers.Main) {
        if (!file.exists()) return@withContext false
        stopAudioPreview()
        val clampedVol = volume.coerceIn(0.35f, 1.0f)
        runCatching {
            val player = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setVolume(clampedVol, clampedVol)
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
        fun resolveEffectiveLocaleTag(
            text: String,
            preferredLocale: String,
            persona: VoicePersona? = null,
        ): String {
            val hasBengali = text.any { it in '\u0980'..'\u09FF' }
            if (hasBengali) {
                return if (preferredLocale.startsWith("bn-IN", ignoreCase = true)) "bn-IN" else "bn-BD"
            }
            val hasArabic = text.any { it in '\u0600'..'\u06FF' }
            if (hasArabic) return "ar-EG"
            val hasDevanagari = text.any { it in '\u0900'..'\u097F' }
            if (hasDevanagari) return "hi-IN"
            return when {
                preferredLocale.startsWith("bn-IN", ignoreCase = true) -> "bn-IN"
                preferredLocale.startsWith("bn", ignoreCase = true) -> "bn-BD"
                preferredLocale.startsWith("ar", ignoreCase = true) -> "ar-EG"
                preferredLocale.startsWith("hi", ignoreCase = true) -> "hi-IN"
                preferredLocale.startsWith("en-GB", ignoreCase = true) -> "en-GB"
                preferredLocale.equals("auto", ignoreCase = true) ->
                    if (persona?.accentHint == "en-GB") "en-GB" else "en-US"
                else -> preferredLocale.ifBlank { "en-US" }
            }
        }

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

                var pcmCapacity = maxOf(sampleRate * 16, 65_536)
                var pcmBuf = ShortArray(pcmCapacity)
                var pcmLen = 0
                val info = MediaCodec.BufferInfo()
                var sawInputEos = false
                var sawOutputEos = false
                var tempShorts = ShortArray(8_192)
                var tempBytes = ByteArray(16_384)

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

                    val outIdx = codec.dequeueOutputBuffer(info, if (sawInputEos) 5_000L else 2_000L)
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
                            if (tempBytes.size < info.size) {
                                tempBytes = ByteArray(info.size)
                            }
                            outBuf.get(tempBytes, 0, info.size)
                            val shortCount = info.size / 2
                            if (tempShorts.size < shortCount) {
                                tempShorts = ShortArray(shortCount)
                            }
                            ByteBuffer.wrap(tempBytes, 0, shortCount * 2)
                                .order(ByteOrder.LITTLE_ENDIAN)
                                .asShortBuffer()
                                .get(tempShorts, 0, shortCount)

                            val frames = shortCount / channels
                            if (pcmLen + frames > pcmCapacity) {
                                var newCap = pcmCapacity * 2
                                while (newCap < pcmLen + frames) newCap *= 2
                                pcmBuf = pcmBuf.copyOf(newCap)
                                pcmCapacity = newCap
                            }
                            if (channels == 1) {
                                System.arraycopy(tempShorts, 0, pcmBuf, pcmLen, frames)
                            } else {
                                var srcIdx = 0
                                for (f in 0 until frames) {
                                    var sum = 0
                                    for (c in 0 until channels) {
                                        sum += tempShorts[srcIdx++].toInt()
                                    }
                                    pcmBuf[pcmLen + f] = (sum / channels).toShort()
                                }
                            }
                            pcmLen += frames
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            sawOutputEos = true
                        }
                    }
                }

                val srcPcm = if (pcmLen == pcmBuf.size) pcmBuf else pcmBuf.copyOf(pcmLen)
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
            return AudioVoiceProcessor.resampleMonoHq(src, srcRate, dstRate)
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
