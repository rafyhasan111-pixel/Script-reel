package com.example.data.local

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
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
        val raw = prefs.getString(KEY_PROFILES, null) ?: return emptyList()
        return runCatching {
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
    }
}
