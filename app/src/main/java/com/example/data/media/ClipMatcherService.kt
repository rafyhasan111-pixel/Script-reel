package com.example.data.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import com.example.data.model.ClipCandidate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

private const val TAG = "ClipMatcherService"
private const val MAX_VIDEO_BYTES = 22L * 1024L * 1024L
private const val MAX_IMAGE_BYTES = 5L * 1024L * 1024L

private val STOPWORDS = setOf(
    "the", "and", "for", "with", "from", "into", "over", "under", "about",
    "that", "this", "these", "those", "your", "their", "our", "very", "more",
    "most", "some", "many", "such", "when", "where", "what", "which", "while",
    "how", "why", "who", "are", "was", "were", "been", "being", "have", "has",
    "had", "will", "would", "could", "should", "can", "may", "might", "also",
    "just", "only", "like", "near", "showing", "video", "clip", "footage",
    "scene", "stock", "shot", "view", "hd", "4k", "real", "cinematic",
)

class ClipMatcherService(private val context: Context) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(28, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val request = chain.request().newBuilder()
                .header("User-Agent", "ScriptReelAndroid/1.1 (https://scriptreel.app)")
                .build()
            chain.proceed(request)
        }
        .build()

    suspend fun searchMatchingClips(
        query: String,
        fallbackQuery: String = "",
        excludeUrls: Set<String> = emptySet(),
        limit: Int = 10,
    ): List<ClipCandidate> = withContext(Dispatchers.IO) {
        val primaryTokens = extractKeywords(query)
        val fallbackTokens = extractKeywords(fallbackQuery)

        val videoQueries = buildList {
            if (primaryTokens.isNotEmpty()) {
                add(primaryTokens.take(3).joinToString(" "))
            }
            if (primaryTokens.size >= 2) {
                add(primaryTokens.take(2).joinToString(" "))
            }
            if (fallbackTokens.isNotEmpty()) {
                add(fallbackTokens.take(2).joinToString(" "))
            }
            val strongestPrimary = primaryTokens.maxByOrNull { it.length }
            if (!strongestPrimary.isNullOrBlank()) {
                add(strongestPrimary)
            }
            val firstFallback = fallbackTokens.firstOrNull()
            if (!firstFallback.isNullOrBlank()) {
                add(firstFallback)
            }
        }.map { it.trim() }
            .filter { it.length >= 2 }
            .distinctBy { it.lowercase() }

        val finalVideoQueries = videoQueries.ifEmpty { listOf("nature", "city") }
        val results = mutableListOf<ClipCandidate>()

        // Multi-tier video search cascade on Wikimedia Commons
        for (q in finalVideoQueries) {
            val freshVideoCount = results.count { it.isVideo && it.mediaUrl !in excludeUrls }
            if (freshVideoCount >= 3) break
            results += queryWikimedia(
                search = "filetype:video $q",
                limit = limit,
                preferVideo = true,
            )
        }

        // Photo fallback cascade only if real video clips are scarce
        val hasFreshVideo = results.any { it.isVideo && it.mediaUrl !in excludeUrls }
        if (!hasFreshVideo) {
            for (q in finalVideoQueries) {
                val freshCount = results.count { it.mediaUrl !in excludeUrls }
                if (freshCount >= 4) break
                results += queryWikimedia(
                    search = q,
                    limit = limit,
                    preferVideo = false,
                )
            }
        }

        // Ultimate safety net if everything returned empty
        if (results.isEmpty()) {
            results += queryWikimedia(
                search = "filetype:video nature",
                limit = 6,
                preferVideo = true,
            )
            if (results.isEmpty()) {
                results += queryWikimedia(
                    search = "landscape sky",
                    limit = 6,
                    preferVideo = false,
                )
            }
        }

        results
            .distinctBy { it.mediaUrl }
            .sortedWith(
                compareByDescending<ClipCandidate> { it.isVideo }
                    .thenByDescending { it.mediaUrl.contains(".mp4", ignoreCase = true) }
            )
            .let { list ->
                val fresh = list.filter { it.mediaUrl !in excludeUrls }
                fresh.ifEmpty { list }
            }
            .take(limit)
    }

    private fun extractKeywords(raw: String): List<String> {
        return raw.lowercase()
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .split(Regex("\\s+"))
            .map { it.trim() }
            .filter { it.length >= 3 && it !in STOPWORDS }
            .distinct()
    }

    private fun queryWikimedia(
        search: String,
        limit: Int,
        preferVideo: Boolean,
    ): List<ClipCandidate> {
        return try {
            val encoded = URLEncoder.encode(search, "UTF-8")
            val props = if (preferVideo) {
                "prop=videoinfo|imageinfo&viprop=url|mime|derivatives&iiprop=url|mime|thumbmime&iiurlwidth=720"
            } else {
                "prop=imageinfo&iiprop=url|mime|thumbmime&iiurlwidth=720"
            }
            val url = "https://commons.wikimedia.org/w/api.php" +
                "?action=query&generator=search&gsrnamespace=6&gsrsearch=$encoded" +
                "&gsrlimit=$limit&$props&format=json"
            val request = Request.Builder().url(url).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return emptyList()
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return emptyList()
                val json = JSONObject(body)
                val pages = json.optJSONObject("query")?.optJSONObject("pages") ?: return emptyList()
                val results = mutableListOf<ClipCandidate>()
                val keys = pages.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val page = pages.getJSONObject(key)
                    val title = page.optString("title", "").removePrefix("File:")

                    val videoInfo = page.optJSONArray("videoinfo")?.optJSONObject(0)
                    val imageInfo = page.optJSONArray("imageinfo")?.optJSONObject(0)
                    val info = videoInfo ?: imageInfo ?: continue

                    val mime = info.optString("mime", "")
                    val rawUrl = info.optString("url", "")
                    val thumbUrl = imageInfo?.optString("thumburl").orEmpty()
                        .ifBlank { info.optString("thumburl", rawUrl) }

                    // Pick compact MP4/WebM derivative stream (360p-720p); skip .ogv
                    val derivativeUrl = extractBestVideoDerivativeUrl(videoInfo ?: imageInfo)

                    val rawIsOgv = rawUrl.endsWith(".ogv", true) ||
                        rawUrl.endsWith(".ogg", true) ||
                        mime.contains("ogg", true)

                    val isVideo = !derivativeUrl.isNullOrBlank() || (mime.startsWith("video/") && !rawIsOgv)
                    val isImage = mime == "image/jpeg" || mime == "image/png" || mime == "image/webp"

                    if (preferVideo && isVideo) {
                        val chosenVideoUrl = derivativeUrl ?: rawUrl
                        if (chosenVideoUrl.isNotBlank() &&
                            !chosenVideoUrl.endsWith(".ogv", true) &&
                            !chosenVideoUrl.endsWith(".ogg", true)
                        ) {
                            results.add(
                                ClipCandidate(
                                    title = title,
                                    mediaUrl = chosenVideoUrl,
                                    thumbnailUrl = thumbUrl.ifBlank { chosenVideoUrl },
                                    isVideo = true,
                                )
                            )
                        }
                    } else if (!preferVideo && isImage && (thumbUrl.isNotBlank() || rawUrl.isNotBlank())) {
                        results.add(
                            ClipCandidate(
                                title = title,
                                mediaUrl = thumbUrl.ifBlank { rawUrl },
                                thumbnailUrl = thumbUrl.ifBlank { rawUrl },
                                isVideo = false,
                            )
                        )
                    }
                }
                results
            }
        } catch (e: Exception) {
            Log.w(TAG, "Wikimedia query failed for '$search'", e)
            emptyList()
        }
    }

    private fun extractBestVideoDerivativeUrl(infoObj: JSONObject?): String? {
        val derivatives = infoObj?.optJSONArray("derivatives") ?: return null
        var bestUrl: String? = null
        var bestScore = -1
        for (i in 0 until derivatives.length()) {
            val d = derivatives.optJSONObject(i) ?: continue
            val src = d.optString("src", "")
            val type = d.optString("type", "")
            val width = d.optInt("width", 0)
            if (src.isBlank()) continue
            if (src.endsWith(".ogv", true) || src.endsWith(".ogg", true) || type.contains("ogg", true)) {
                continue
            }
            val isMp4 = type.contains("mp4", true) || src.endsWith(".mp4", true)
            val isWebm = type.contains("webm", true) || src.endsWith(".webm", true)
            if (!isMp4 && !isWebm) continue

            // Strongly prefer MP4 (reliable hardware decoding on all Android phones) at 360p-720p
            val mp4Bonus = if (isMp4) 80 else 0
            val sizeScore = when (width) {
                in 360..720 -> 100
                in 240..359 -> 70
                in 721..1080 -> 55
                else -> 25
            }
            val score = mp4Bonus + sizeScore
            if (score > bestScore) {
                bestScore = score
                bestUrl = src
            }
        }
        return bestUrl
    }

    suspend fun downloadClipAsset(
        projectId: String,
        sceneId: String,
        candidate: ClipCandidate,
    ): File? = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, "clips/$projectId").apply { mkdirs() }
        val ext = when {
            candidate.isVideo && candidate.mediaUrl.contains(".mp4", ignoreCase = true) -> "mp4"
            candidate.isVideo && candidate.mediaUrl.contains(".webm", ignoreCase = true) -> "webm"
            candidate.isVideo -> "mp4"
            else -> "jpg"
        }
        val targetFile = File(dir, "$sceneId.$ext")

        val downloadedPrimary = downloadUrlToFile(
            url = candidate.mediaUrl,
            target = targetFile,
            maxBytes = if (candidate.isVideo) MAX_VIDEO_BYTES else MAX_IMAGE_BYTES,
        )
        if (downloadedPrimary && hasPlayableMediaFrames(targetFile)) {
            return@withContext targetFile
        } else if (targetFile.exists()) {
            targetFile.delete()
        }

        if (candidate.thumbnailUrl.isNotBlank() && candidate.thumbnailUrl != candidate.mediaUrl) {
            val thumbFile = File(dir, "${sceneId}_thumb.jpg")
            if (downloadUrlToFile(candidate.thumbnailUrl, thumbFile, MAX_IMAGE_BYTES) &&
                hasPlayableMediaFrames(thumbFile)
            ) {
                return@withContext thumbFile
            } else if (thumbFile.exists()) {
                thumbFile.delete()
            }
        }
        null
    }

    suspend fun hasPlayableMediaFrames(file: File): Boolean = withContext(Dispatchers.IO) {
        if (!file.exists() || file.length() < 1024L) return@withContext false
        val name = file.name.lowercase()
        if (name.endsWith(".mp4") || name.endsWith(".webm")) {
            val retriever = MediaMetadataRetriever()
            return@withContext try {
                retriever.setDataSource(file.absolutePath)
                val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L
                if (durationMs <= 0L) return@withContext false
                val frame = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                val valid = frame != null
                frame?.recycle()
                valid
            } catch (e: Exception) {
                Log.w(TAG, "Video validation failed for ${file.name}", e)
                false
            } finally {
                runCatching { retriever.release() }
            }
        }

        return@withContext try {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, options)
            options.outWidth > 16 && options.outHeight > 16
        } catch (_: Exception) {
            false
        }
    }

    suspend fun saveBitmapToSceneClip(
        projectId: String,
        sceneId: String,
        bitmap: Bitmap,
    ): File = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, "clips/$projectId").apply { mkdirs() }
        val file = File(dir, "${sceneId}_ai.jpg")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
        }
        file
    }

    private fun downloadUrlToFile(url: String, target: File, maxBytes: Long): Boolean {
        return try {
            val request = Request.Builder().url(url).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return false
                val body = response.body ?: return false
                val contentLength = body.contentLength()
                if (contentLength > maxBytes) {
                    return false
                }
                body.byteStream().use { input ->
                    FileOutputStream(target).use { output ->
                        val buffer = ByteArray(8192)
                        var total = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            total += read
                            if (total > maxBytes) {
                                target.delete()
                                return false
                            }
                            output.write(buffer, 0, read)
                        }
                    }
                }
                target.exists() && target.length() > 1024L
            }
        } catch (e: Exception) {
            Log.w(TAG, "Download failed for $url", e)
            target.delete()
            false
        }
    }

    suspend fun loadFramesForScene(
        localPath: String?,
        userPickedUri: String?,
        frameCount: Int = 16,
    ): List<Bitmap> = withContext(Dispatchers.IO) {
        if (!userPickedUri.isNullOrBlank()) {
            val uri = Uri.parse(userPickedUri)
            val videoFrames = extractVideoFramesFromUri(uri, frameCount)
            if (videoFrames.isNotEmpty()) return@withContext videoFrames

            val imageBitmap = decodeImageFromUri(uri)
            if (imageBitmap != null) return@withContext listOf(imageBitmap)
        }

        if (!localPath.isNullOrBlank()) {
            val file = File(localPath)
            if (file.exists()) {
                if (localPath.endsWith(".mp4", true) || localPath.endsWith(".webm", true)) {
                    val videoFrames = extractVideoFramesFromFile(file, frameCount)
                    if (videoFrames.isNotEmpty()) return@withContext videoFrames
                }
                val bmp = decodeSampledBitmap(file.absolutePath, 1080, 1080)
                if (bmp != null) return@withContext listOf(bmp)
            }
        }

        emptyList()
    }

    private fun extractVideoFramesFromFile(file: File, count: Int): List<Bitmap> {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            extractFrames(retriever, count)
        } catch (e: Exception) {
            Log.w(TAG, "Video frame extraction failed for ${file.name}", e)
            emptyList()
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun extractVideoFramesFromUri(uri: Uri, count: Int): List<Bitmap> {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            extractFrames(retriever, count)
        } catch (_: Exception) {
            emptyList()
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun extractFrames(retriever: MediaMetadataRetriever, count: Int): List<Bitmap> {
        val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            ?.toLongOrNull() ?: return emptyList()
        if (durationMs <= 0L) return emptyList()

        val frames = mutableListOf<Bitmap>()
        val safeCount = count.coerceIn(1, 20)
        for (i in 0 until safeCount) {
            val timeUs = ((durationMs * 1000L) * i / safeCount.coerceAtLeast(1))
                .coerceAtLeast(0L)
            val frame = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            if (frame != null) {
                frames.add(scaleDownIfNeeded(frame, 1080))
            }
        }
        return frames
    }

    private fun decodeImageFromUri(uri: Uri): Bitmap? {
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val raw = BitmapFactory.decodeStream(stream) ?: return null
                scaleDownIfNeeded(raw, 1080)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to decode URI image $uri", e)
            null
        }
    }

    private fun decodeSampledBitmap(path: String, reqWidth: Int, reqHeight: Int): Bitmap? {
        return try {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, options)
            options.inSampleSize = calculateInSampleSize(options, reqWidth, reqHeight)
            options.inJustDecodeBounds = false
            BitmapFactory.decodeFile(path, options)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to decode bitmap $path", e)
            null
        }
    }

    private fun calculateInSampleSize(
        options: BitmapFactory.Options,
        reqWidth: Int,
        reqHeight: Int,
    ): Int {
        val (height, width) = options.outHeight to options.outWidth
        var inSampleSize = 1
        if (height > reqHeight || width > reqWidth) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            while (halfHeight / inSampleSize >= reqHeight && halfWidth / inSampleSize >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxEdge: Int): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= maxEdge && height <= maxEdge) return bitmap
        val ratio = width.toFloat() / height.toFloat()
        val newW = if (width >= height) maxEdge else (maxEdge * ratio).toInt().coerceAtLeast(1)
        val newH = if (height > width) maxEdge else (maxEdge / ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }
}
