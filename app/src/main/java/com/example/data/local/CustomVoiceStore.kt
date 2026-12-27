package com.example.data.local

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.R
import com.example.data.model.CustomVoiceMode
import com.example.data.model.CustomVoiceProfile
import com.example.data.model.VoicePersona
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class CustomVoiceStore(private val context: Context) {

    private val prefs by lazy {
        context.getSharedPreferences("scriptreel_custom_voices", Context.MODE_PRIVATE)
    }

    fun loadProfiles(): List<CustomVoiceProfile> {
        val raw = prefs.getString(KEY_PROFILES, null)
        val loaded = if (raw.isNullOrBlank()) {
            emptyList()
        } else {
            runCatching {
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        val path = obj.optString("audioPath")
                        if (path.isBlank() || !File(path).exists()) continue
                        add(
                            CustomVoiceProfile(
                                id = obj.optString("id", UUID.randomUUID().toString()),
                                name = obj.optString("name", "Custom Voice"),
                                audioPath = path,
                                mode = runCatching {
                                    CustomVoiceMode.valueOf(obj.optString("mode"))
                                }.getOrDefault(CustomVoiceMode.MATCH_VOICE_STYLE),
                                matchedPersonaName = obj.optString("matchedPersonaName", VoicePersona.POWERFUL_DOCUMENTARY_FEMALE.name),
                                matchedRate = obj.optDouble("matchedRate", 1.0).toFloat(),
                                matchedPitch = obj.optDouble("matchedPitch", 1.0).toFloat(),
                                styleSummary = obj.optString("styleSummary"),
                                stylePromptHint = obj.optString("stylePromptHint"),
                                durationMs = obj.optLong("durationMs", 0L),
                                createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis()),
                            )
                        )
                    }
                }
            }.getOrDefault(emptyList())
        }

        val alreadySeeded = prefs.getBoolean(KEY_SEEDED_ROKTOBANDU, false)
        val hasBundled = loaded.any { it.id == BUNDLED_ROKTOBANDU_ID }
        if (!alreadySeeded || !hasBundled) {
            val bundled = ensureBundledRoktoBanduProfile()
            if (bundled != null && !alreadySeeded) {
                val updated = listOf(bundled) + loaded.filterNot { it.id == BUNDLED_ROKTOBANDU_ID }
                saveProfiles(updated)
                prefs.edit().putBoolean(KEY_SEEDED_ROKTOBANDU, true).apply()
                return updated
            }
        }
        return loaded
    }

    private fun ensureBundledRoktoBanduProfile(): CustomVoiceProfile? {
        return runCatching {
            val dir = File(context.filesDir, "custom_voices").apply { mkdirs() }
            val outFile = File(dir, "roktobandu_voice.mp3")
            if (!outFile.exists() || outFile.length() < 1024L) {
                context.resources.openRawResource(R.raw.roktobandu_voice).use { input ->
                    FileOutputStream(outFile).use { output ->
                        input.copyTo(output, bufferSize = 32 * 1024)
                    }
                }
            }
            if (!outFile.exists() || outFile.length() < 1024L) return null
            val durationMs = com.example.data.media.VoiceoverSynthesizer.readAudioDurationMs(outFile)
            CustomVoiceProfile(
                id = BUNDLED_ROKTOBANDU_ID,
                name = "RoktoBandu (BN Male)",
                audioPath = outFile.absolutePath,
                mode = CustomVoiceMode.MATCH_VOICE_STYLE,
                matchedPersonaName = VoicePersona.DEEP_ROKTOBANDU_MALE.name,
                matchedRate = 0.90f,
                matchedPitch = 0.84f,
                styleSummary = "Very deep, warm, velvety Bengali male bass tone (studio match)",
                stylePromptHint = "extremely deep, warm, velvety bass-baritone Bangladeshi Bengali male studio narrator with rich low chest resonance, calm poised radio confidence, crisp standard Bangla diction, sincere warmth, and thoughtful pauses",
                durationMs = durationMs,
            )
        }.getOrNull()
    }

    fun saveProfiles(profiles: List<CustomVoiceProfile>) {
        val arr = JSONArray()
        profiles.forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("audioPath", p.audioPath)
                    put("mode", p.mode.name)
                    put("matchedPersonaName", p.matchedPersonaName)
                    put("matchedRate", p.matchedRate.toDouble())
                    put("matchedPitch", p.matchedPitch.toDouble())
                    put("styleSummary", p.styleSummary)
                    put("stylePromptHint", p.stylePromptHint)
                    put("durationMs", p.durationMs)
                    put("createdAtMs", p.createdAtMs)
                }
            )
        }
        prefs.edit().putString(KEY_PROFILES, arr.toString()).apply()
    }

    fun copyAudioUriToStorage(uri: Uri): Pair<File, String>? {
        return runCatching {
            val dir = File(context.filesDir, "custom_voices").apply { mkdirs() }
            val displayName = resolveDisplayName(uri) ?: "voice_${System.currentTimeMillis()}.m4a"
            val ext = displayName.substringAfterLast('.', "").lowercase()
                .takeIf { it in listOf("m4a", "mp3", "wav", "ogg", "aac", "3gp", "opus", "flac") }
                ?: mimeExtension(context.contentResolver.getType(uri))
            val outFile = File(dir, "cv_${UUID.randomUUID().toString().take(8)}.$ext")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(outFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return null
            if (!outFile.exists() || outFile.length() < 256L) return null
            outFile to displayName.substringBeforeLast('.').take(28).ifBlank { "My Voice" }
        }.getOrNull()
    }

    fun deleteProfileFile(profile: CustomVoiceProfile) {
        runCatching { File(profile.audioPath).delete() }
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()
    }

    private fun mimeExtension(mime: String?): String = when {
        mime == null -> "m4a"
        "wav" in mime -> "wav"
        "mpeg" in mime || "mp3" in mime -> "mp3"
        "ogg" in mime || "opus" in mime -> "ogg"
        "flac" in mime -> "flac"
        "aac" in mime -> "aac"
        else -> "m4a"
    }

    companion object {
        private const val KEY_PROFILES = "saved_voice_profiles_json"
        private const val KEY_SEEDED_ROKTOBANDU = "seeded_roktobandu_v3"
        private const val BUNDLED_ROKTOBANDU_ID = "bundled_roktobandu_voice"
    }
}
