package com.example.data.media

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume

private const val TAG = "VoiceoverSynthesizer"

data class SynthesizedAudioResult(
    val wavFile: File?,
    val durationMs: Long,
    val usedTtsFile: Boolean,
)

class VoiceoverSynthesizer(private val context: Context) {

    @Volatile
    private var tts: TextToSpeech? = null
    private var initDeferred: CompletableDeferred<Boolean>? = null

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
    ) {
        val targetLocale = Locale.forLanguageTag(localeTag)
        val langResult = engine.setLanguage(targetLocale)
        if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            Log.w(TAG, "Locale $localeTag unavailable ($langResult); falling back to default")
            engine.setLanguage(Locale.US)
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
    ): SynthesizedAudioResult {
        val cleanText = text.trim()
        if (cleanText.isBlank()) {
            return SynthesizedAudioResult(null, fallbackDurationMs, false)
        }

        val engine = ensureInitialized()
        if (engine == null) {
            return SynthesizedAudioResult(null, estimateSpeechDurationMs(cleanText, speechRate, fallbackDurationMs), false)
        }

        val outDir = File(context.filesDir, "voiceover/$projectId").apply { mkdirs() }
        val wavFile = File(outDir, "$sceneId.wav")
        if (wavFile.exists()) wavFile.delete()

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

                configureTtsParams(engine, localeTag, speechRate, speechPitch)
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
                    durationMs = wavDuration + 450L, // slight breath pad between scenes
                    usedTtsFile = true,
                )
            }
        }

        wavFile.delete()
        return SynthesizedAudioResult(
            wavFile = null,
            durationMs = estimateSpeechDurationMs(cleanText, speechRate, fallbackDurationMs),
            usedTtsFile = false,
        )
    }

    suspend fun speakLive(
        text: String,
        localeTag: String,
        speechRate: Float,
        speechPitch: Float,
    ) {
        val engine = ensureInitialized() ?: return
        withContext(Dispatchers.Main) {
            configureTtsParams(engine, localeTag, speechRate, speechPitch)
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "live_${System.currentTimeMillis()}")
        }
    }

    fun stopLiveSpeech() {
        runCatching { tts?.stop() }
    }

    fun release() {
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
