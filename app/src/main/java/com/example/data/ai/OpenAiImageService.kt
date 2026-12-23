package com.example.data.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import com.example.BuildConfig
import com.example.data.model.AspectRatioOption
import com.example.data.model.SceneBeatRole
import com.example.data.model.VisualStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

private const val TAG = "OpenAiImageService"
private const val OPENAI_IMAGES_URL = "https://api.openai.com/v1/images/generations"
private const val DEFAULT_PLACEHOLDER = "OPENAI_API_KEY_DEFAULT_VALUE"

private val SUPPORTED_MODELS = listOf(
    "gpt-image-2.6-flare",
    "gpt-image-2.6-sunburst",
    "gpt-image-2.5-flare",
    "gpt-image-2",
)

class OpenAiBillingException(message: String) : IOException(message)

/**
 * Generates scene artwork using OpenAI's ChatGPT Image API (GPT Image 2.6 / 2.5 / 2).
 * Reads the key strictly from BuildConfig.OPENAI_API_KEY configured via the AI Studio Secrets panel.
 */
class OpenAiImageService {

    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    fun isConfigured(): Boolean {
        val key = BuildConfig.OPENAI_API_KEY.trim()
        return key.isNotBlank() &&
            key != DEFAULT_PLACEHOLDER &&
            !key.contains("YOUR_OPENAI", ignoreCase = true)
    }

    suspend fun generateSceneImage(
        prompt: String,
        aspectRatio: AspectRatioOption,
        visualStyle: VisualStyle,
        beatRole: SceneBeatRole,
    ): Bitmap = withContext(Dispatchers.IO) {
        val apiKey = BuildConfig.OPENAI_API_KEY.trim()
        if (!isConfigured()) {
            throw IllegalStateException(
                "OPENAI_API_KEY set kora nei. AI Studio Secrets panel-e OPENAI_API_KEY add korun, athoba 'Built-in AI' select korun."
            )
        }

        val styledPrompt = buildStyledPrompt(prompt, visualStyle, beatRole)
        val size = sizeForAspectRatio(aspectRatio)
        val errors = mutableListOf<String>()

        for (model in SUPPORTED_MODELS) {
            try {
                return@withContext callImagesEndpoint(
                    apiKey = apiKey,
                    model = model,
                    prompt = styledPrompt,
                    size = size,
                )
            } catch (e: IOException) {
                val msg = e.message.orEmpty()
                Log.w(TAG, "$model failed: $msg")
                errors.add("$model: $msg")
                val isBillingError = msg.contains("no credits", ignoreCase = true) ||
                    msg.contains("credits remaining", ignoreCase = true) ||
                    msg.contains("insufficient_quota", ignoreCase = true) ||
                    msg.contains("billing", ignoreCase = true)
                if (isBillingError) {
                    throw OpenAiBillingException(msg)
                }
                val isAuthError = msg.contains("HTTP 401") ||
                    msg.contains("Incorrect API key", ignoreCase = true) ||
                    msg.contains("invalid_api_key", ignoreCase = true)
                if (isAuthError) {
                    throw e
                }
            }
        }

        val summary = errors.firstOrNull() ?: "ChatGPT image generation failed."
        Log.e(TAG, "All OpenAI image models failed: ${errors.joinToString(" | ")}")
        throw IOException(summary)
    }

    private fun callImagesEndpoint(
        apiKey: String,
        model: String,
        prompt: String,
        size: String,
    ): Bitmap {
        // GPT Image models do not accept the legacy `response_format` parameter.
        val bodyJson = JSONObject().apply {
            put("model", model)
            put("prompt", prompt)
            put("n", 1)
            put("size", size)
        }

        val request = Request.Builder()
            .url(OPENAI_IMAGES_URL)
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(bodyJson.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val errMsg = runCatching {
                    JSONObject(raw).optJSONObject("error")?.optString("message")
                }.getOrNull().orEmpty()
                val summary = errMsg.ifBlank { "HTTP ${response.code}" }
                throw IOException("ChatGPT ($model, HTTP ${response.code}) error: $summary")
            }

            val root = JSONObject(raw)
            val dataArr = root.optJSONArray("data")
                ?: throw IOException("ChatGPT returned empty image data.")
            val first = dataArr.optJSONObject(0)
                ?: throw IOException("ChatGPT returned no image item.")

            val b64 = first.optString("b64_json", "")
            if (b64.isNotBlank()) {
                val bytes = Base64.decode(b64, Base64.DEFAULT)
                return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    ?: throw IOException("Could not decode ChatGPT image bytes.")
            }

            val url = first.optString("url", "")
            if (url.isNotBlank()) {
                val imgReq = Request.Builder().url(url).build()
                client.newCall(imgReq).execute().use { imgRes ->
                    if (!imgRes.isSuccessful) {
                        throw IOException("Failed downloading generated image (HTTP ${imgRes.code}).")
                    }
                    val bytes = imgRes.body?.bytes()
                        ?: throw IOException("Downloaded image was empty.")
                    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        ?: throw IOException("Could not decode downloaded image.")
                }
            }

            throw IOException("ChatGPT response contained neither b64_json nor url.")
        }
    }

    private fun sizeForAspectRatio(aspectRatio: AspectRatioOption): String {
        return when (aspectRatio) {
            AspectRatioOption.PORTRAIT_9_16 -> "1024x1536"
            AspectRatioOption.LANDSCAPE_16_9 -> "1536x1024"
            AspectRatioOption.SQUARE_1_1 -> "1024x1024"
        }
    }

    private fun buildStyledPrompt(
        prompt: String,
        visualStyle: VisualStyle,
        beatRole: SceneBeatRole,
    ): String {
        val roleHint = when (beatRole) {
            SceneBeatRole.HOOK -> "dramatic opening frame, striking composition"
            SceneBeatRole.TENSION -> "high contrast suspenseful lighting and deep shadows"
            SceneBeatRole.CLIMAX -> "cinematic climactic visual payoff with rim glow"
            SceneBeatRole.OUTRO -> "iconic serene closing visual"
            SceneBeatRole.PROOF -> "crisp storytelling realism and detail"
            SceneBeatRole.BUILDUP -> "atmospheric depth and clear focal subject"
        }
        val styleHint = when (visualStyle) {
            VisualStyle.POWER_48_LAWS ->
                "Dark historical documentary cinematography, black and deep navy grading, antique gold rim lighting, royal atmosphere"
            VisualStyle.DARK_BOX_EDITION ->
                "Bold dark psychology editorial art illustration, crimson black and ivory contrast, textured ink grain"
            VisualStyle.DARK_VIRAL_FRAME ->
                "Moody chiaroscuro dark cinema film still, dramatic lighting, deep shadows"
            VisualStyle.TIKTOK_DARK_EDIT ->
                "Dark atmospheric anime cinema still, moody midnight blue and blood crimson lighting, glowing eyes or stark silhouette, deep black shadows, dramatic psychological tension"
            else ->
                "Vibrant cinematic storytelling illustration, high detail, volumetric lighting, rich colors"
        }
        return "$styleHint, $roleHint, NO text, NO words, NO letters, NO watermark: $prompt"
    }
}
