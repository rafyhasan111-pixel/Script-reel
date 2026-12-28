package com.example.data.media

import android.content.Context
import com.example.data.model.BackgroundSoundCue
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Generates a subtle, royalty-free dark cinematic suspense drone + low pulse bed
 * purely in memory so psychology / viral reels carry rich atmosphere under narration.
 */
object DarkAmbientAudioBed {

    fun mixIntoPcm16(
        voicePcm: ShortArray,
        sampleRate: Int,
        sceneCutTimesMs: List<Long> = emptyList(),
        ambientGain: Float = 0.16f,
        sceneSoundCues: List<Pair<Long, BackgroundSoundCue>> = emptyList(),
    ) {
        if (voicePcm.isEmpty() || sampleRate <= 0) return
        val cutSamples = sceneCutTimesMs.map { ((it * sampleRate) / 1000L).toInt() }
        val cueSamples = sceneSoundCues.map { (ms, cue) -> ((ms * sampleRate) / 1000L).toInt() to cue }
        var cutIdx = 0
        var cueIdx = 0
        val fadeSamples = (sampleRate * 0.8f).toInt().coerceAtLeast(1)
        val total = voicePcm.size

        // Minor-key dark drone frequencies (A1, E2, C3 tension pad)
        val invSr = 1.0 / sampleRate
        var phaseSub = 0.0
        var phaseFifth = 0.0
        var phasePad = 0.0
        var phaseLfo = 0.0
        var phasePulse = 0.0

        var envLevel = 0.0
        var smoothDuck = 1.0
        val attackCoeff = exp(-1.0 / (sampleRate * 0.012))
        val releaseCoeff = exp(-1.0 / (sampleRate * 0.280))

        for (i in 0 until total) {
            val t = i * invSr

            while (cueIdx + 1 < cueSamples.size && i >= cueSamples[cueIdx + 1].first) {
                cueIdx++
            }
            val activeCue = cueSamples.getOrNull(cueIdx)?.second ?: BackgroundSoundCue.DARK_DRONE

            // Gentle breathing LFO
            phaseLfo += 2.0 * PI * (if (activeCue == BackgroundSoundCue.RISING_SWELL) 0.24 else 0.14) * invSr
            val breathe = 0.65 + 0.35 * sin(phaseLfo)

            // Chord movement tuned by scene cue (Royal Chamber uses deeper stately D-minor/A-minor resonance)
            val chordPhase = (t / 8.0) % 3.0
            val rootHz = when (activeCue) {
                BackgroundSoundCue.ROYAL_CHAMBER -> when {
                    chordPhase < 1.0 -> 49.0   // G1 stately low
                    chordPhase < 2.0 -> 36.71  // D1 regal bass
                    else -> 41.20              // E1
                }
                else -> when {
                    chordPhase < 1.0 -> 55.0   // A1
                    chordPhase < 2.0 -> 43.65  // F1
                    else -> 49.0               // G1
                }
            }
            val fifthHz = rootHz * 1.498
            val minorThirdHz = rootHz * (if (activeCue == BackgroundSoundCue.ROYAL_CHAMBER) 2.0 else 2.378)

            phaseSub += 2.0 * PI * rootHz * invSr
            phaseFifth += 2.0 * PI * fifthHz * invSr
            phasePad += 2.0 * PI * minorThirdHz * invSr
            phasePulse += 2.0 * PI * (if (activeCue == BackgroundSoundCue.TENSION_PULSE) 1.15 else 0.85) * invSr

            val sub = sin(phaseSub) * 0.55
            val fifth = sin(phaseFifth) * (if (activeCue == BackgroundSoundCue.ROYAL_CHAMBER) 0.34 else 0.25) * breathe
            val pad = sin(phasePad) * 0.14 * (0.5 + 0.5 * sin(phaseLfo * 1.7))

            // Subtle heartbeat-like low pulse (pronounced during TENSION_PULSE)
            val pulseWave = ((sin(phasePulse) + 1.0) * 0.5)
            val pulseWeight = when (activeCue) {
                BackgroundSoundCue.TENSION_PULSE -> 0.42
                BackgroundSoundCue.QUIET_ATMOSPHERE -> 0.06
                BackgroundSoundCue.RISING_SWELL -> 0.30
                else -> 0.24
            }
            val heartbeat = pulseWave * pulseWave * pulseWave * sin(phaseSub) * pulseWeight

            val cueGainScale = when (activeCue) {
                BackgroundSoundCue.QUIET_ATMOSPHERE -> 0.55
                BackgroundSoundCue.RISING_SWELL -> 1.18
                BackgroundSoundCue.ROYAL_CHAMBER -> 1.08
                else -> 1.0
            }

            // Soft cinematic low thud at each visual cut
            while (cutIdx < cutSamples.size && cutSamples[cutIdx] + sampleRate / 2 < i) {
                cutIdx++
            }
            val cutHit = if (cutIdx < cutSamples.size) {
                val delta = i - cutSamples[cutIdx]
                if (delta in 0..(sampleRate / 2)) {
                    val dt = delta * invSr
                    val env = exp(-dt * 9.5)
                    val dropHz = 95.0 * exp(-dt * 4.2) + 38.0
                    sin(2.0 * PI * dropHz * dt) * env * 0.42
                } else {
                    0.0
                }
            } else {
                0.0
            }

            // Smooth fade-in and fade-out
            val edgeEnv = when {
                i < fadeSamples -> i.toDouble() / fadeSamples
                i > total - fadeSamples -> (total - i).toDouble() / fadeSamples
                else -> 1.0
            }

            val ambientSample = (sub + fifth + pad + heartbeat + cutHit) * edgeEnv * ambientGain * cueGainScale
            val voiceSample = voicePcm[i].toInt() / 32768.0
            // Smooth envelope-following sidechain ducking (zero abrupt pumping/buzzing on voice!)
            val absV = kotlin.math.abs(voiceSample)
            val coeff = if (absV > envLevel) attackCoeff else releaseCoeff
            envLevel = coeff * envLevel + (1.0 - coeff) * absV
            val targetDuck = if (envLevel > 0.04) 0.42 else 1.0
            smoothDuck = 0.999 * smoothDuck + 0.001 * targetDuck
            val mixed = (voiceSample + ambientSample * smoothDuck).toFloat()
            voicePcm[i] = AudioVoiceProcessor.softLimitPcm16(mixed)
        }
    }

    /**
     * Generates (once and caches) a seamless 24-second dark ambient WAV loop for live preview playback.
     */
    fun getOrCreatePreviewLoopWav(context: Context): File {
        val outDir = File(context.cacheDir, "ambient").apply { mkdirs() }
        val wavFile = File(outDir, "dark_cinematic_loop_v1.wav")
        if (wavFile.exists() && wavFile.length() > 10_000L) {
            return wavFile
        }
        val sampleRate = 22050
        val seconds = 24
        val totalSamples = sampleRate * seconds
        val pcm = ShortArray(totalSamples)
        mixIntoPcm16(
            voicePcm = pcm,
            sampleRate = sampleRate,
            sceneCutTimesMs = listOf(0L, 8000L, 16000L),
            ambientGain = 0.24f,
        )
        writeMonoWav16(wavFile, pcm, sampleRate)
        return wavFile
    }

    private fun writeMonoWav16(file: File, pcm: ShortArray, sampleRate: Int) {
        val dataBytes = pcm.size * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(36 + dataBytes)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16)
            putShort(1) // PCM
            putShort(1) // mono
            putInt(sampleRate)
            putInt(sampleRate * 2)
            putShort(2)
            putShort(16)
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataBytes)
        }.array()

        val sampleBuf = ByteBuffer.allocate(dataBytes).order(ByteOrder.LITTLE_ENDIAN)
        for (s in pcm) {
            sampleBuf.putShort(s)
        }
        FileOutputStream(file).use { out ->
            out.write(header)
            out.write(sampleBuf.array())
        }
    }
}
