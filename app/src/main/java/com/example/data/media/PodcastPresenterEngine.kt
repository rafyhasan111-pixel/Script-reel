package com.example.data.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaMetadataRetriever
import android.os.Build
import android.text.TextPaint
import android.util.Log
import android.util.LruCache
import com.example.R
import com.example.data.model.SceneItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

private const val TAG = "PodcastPresenterEngine"

/**
 * Manages the bundled looping talking-head presenter clip ("Personal Book" studio host)
 * and renders it inside the exact pure-black 16:9-in-9:16 podcast layout with
 * bold word-by-word purple-highlighted Bengali/English captions.
 */
object PodcastPresenterEngine {

    private const val CACHE_DIR_NAME = "presenter_frames_v2"
    private const val READY_FILE = "ready_v2.meta"
    private const val VIDEO_FILE_NAME = "presenter_avatar_clip.mp4"
    private const val FRAME_WIDTH = 1280
    private const val FRAME_HEIGHT = 720
    private const val TARGET_FPS = 10
    private const val LOOP_CROSSFADE_MS = 380L
    private const val DEFAULT_DURATION_MS = 7_900L

    private val extractMutex = Mutex()
    private val bitmapCache = object : LruCache<Int, Bitmap>(10) {
        override fun sizeOf(key: Int, value: Bitmap): Int = 1
    }

    @Volatile
    private var framesDir: File? = null

    @Volatile
    private var cachedFrameCount: Int = 0

    @Volatile
    private var cachedDurationMs: Long = DEFAULT_DURATION_MS

    @Volatile
    var isReady: Boolean = false
        private set

    /**
     * Copies the bundled MP4 to app storage (if missing) and extracts compact 1280x720
     * JPEG frames once on disk so both live preview and YouTube 16:9 MP4 export render
     * smoothly, crisply, and identically with zero black borders.
     */
    suspend fun ensureFramesReady(
        context: Context,
        onProgress: ((Float, String) -> Unit)? = null,
    ): Boolean = withContext(Dispatchers.IO) {
        if (isReady && cachedFrameCount > 0 && framesDir?.exists() == true) {
            return@withContext true
        }
        extractMutex.withLock {
            if (isReady && cachedFrameCount > 0 && framesDir?.exists() == true) {
                return@withLock true
            }
            // Clean up older low-res cache if present
            runCatching { File(context.cacheDir, "presenter_frames_v1").deleteRecursively() }
            val dir = File(context.cacheDir, CACHE_DIR_NAME).apply { mkdirs() }
            val readyFile = File(dir, READY_FILE)
            if (readyFile.exists()) {
                val parts = runCatching { readyFile.readText().trim().split(",") }.getOrNull()
                val count = parts?.getOrNull(0)?.toIntOrNull() ?: 0
                val dur = parts?.getOrNull(1)?.toLongOrNull() ?: DEFAULT_DURATION_MS
                if (count >= 10 && File(dir, frameFileName(0)).exists()) {
                    framesDir = dir
                    cachedFrameCount = count
                    cachedDurationMs = dur.coerceAtLeast(1000L)
                    isReady = true
                    return@withLock true
                }
            }

            onProgress?.invoke(0.05f, "Preparing HD host studio clip…")
            val videoFile = ensureVideoFile(context) ?: return@withLock false

            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(videoFile.absolutePath)
                val durationMs = retriever
                    .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull()
                    ?.coerceAtLeast(1000L)
                    ?: DEFAULT_DURATION_MS

                val frameCount = ((durationMs / 1000.0) * TARGET_FPS).toInt().coerceIn(24, 96)
                val stepUs = (durationMs * 1000L) / frameCount

                var savedCount = 0
                for (i in 0 until frameCount) {
                    val timeUs = (i * stepUs).coerceAtMost((durationMs - 40L).coerceAtLeast(0L) * 1000L)
                    val frameBmp = try {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                            retriever.getScaledFrameAtTime(
                                timeUs,
                                MediaMetadataRetriever.OPTION_CLOSEST,
                                FRAME_WIDTH,
                                FRAME_HEIGHT,
                            )
                        } else {
                            retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)?.let { raw ->
                                if (raw.width != FRAME_WIDTH || raw.height != FRAME_HEIGHT) {
                                    val scaled = Bitmap.createScaledBitmap(raw, FRAME_WIDTH, FRAME_HEIGHT, true)
                                    if (scaled !== raw) raw.recycle()
                                    scaled
                                } else {
                                    raw
                                }
                            }
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "Frame $i decode failed: ${e.message}")
                        null
                    }

                    if (frameBmp != null) {
                        val outFile = File(dir, frameFileName(savedCount))
                        FileOutputStream(outFile).use { fos ->
                            frameBmp.compress(Bitmap.CompressFormat.JPEG, 84, fos)
                        }
                        frameBmp.recycle()
                        savedCount++
                    }

                    if (i % 6 == 0 || i == frameCount - 1) {
                        val pct = 0.08f + 0.90f * ((i + 1).toFloat() / frameCount)
                        onProgress?.invoke(pct, "Caching HD host frames ${(pct * 100).toInt()}%…")
                    }
                }

                if (savedCount < 8) {
                    Log.e(TAG, "Insufficient host frames extracted: $savedCount")
                    return@withLock false
                }

                readyFile.writeText("$savedCount,$durationMs")
                framesDir = dir
                cachedFrameCount = savedCount
                cachedDurationMs = durationMs
                isReady = true
                onProgress?.invoke(1f, "Host clip ready")
                true
            } catch (e: Exception) {
                Log.e(TAG, "Failed extracting presenter frames", e)
                false
            } finally {
                runCatching { retriever.release() }
            }
        }
    }

    private fun ensureVideoFile(context: Context): File? {
        return runCatching {
            val dir = File(context.filesDir, "presenters").apply { mkdirs() }
            val outFile = File(dir, VIDEO_FILE_NAME)
            if (!outFile.exists() || outFile.length() < 10_000L) {
                context.resources.openRawResource(R.raw.presenter_avatar_clip).use { input ->
                    FileOutputStream(outFile).use { output ->
                        input.copyTo(output, bufferSize = 64 * 1024)
                    }
                }
            }
            outFile.takeIf { it.exists() && it.length() > 10_000L }
        }.getOrNull()
    }

    private fun frameFileName(index: Int): String = "f_${index.toString().padStart(3, '0')}.jpg"

    private fun loadCachedBitmap(index: Int): Bitmap? {
        val dir = framesDir ?: return null
        val count = cachedFrameCount
        if (count <= 0) return null
        val safeIdx = ((index % count) + count) % count
        bitmapCache.get(safeIdx)?.let { bmp ->
            if (!bmp.isRecycled) return bmp
        }
        val file = File(dir, frameFileName(safeIdx))
        if (!file.exists()) return null
        val decoded = runCatching {
            BitmapFactory.decodeFile(
                file.absolutePath,
                BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.RGB_565
                },
            )
        }.getOrNull() ?: return null
        bitmapCache.put(safeIdx, decoded)
        return decoded
    }

    /**
     * Draws the full-bleed talking-head presenter clip edge-to-edge with ZERO black bars:
     * - Smoothly looped presenter video (crossfaded across the wrap boundary to match any voiceover length)
     * - Very subtle studio breathing motion
     * - Bold white Bengali/English word-by-word captions with rounded purple active-word pill
     */
    fun drawPodcastPresenterScene(
        canvas: Canvas,
        w: Float,
        h: Float,
        scene: SceneItem,
        sceneProgress: Float,
        globalElapsedMs: Long,
        showCaptions: Boolean,
    ) {
        val minDim = min(w, h)
        val p = sceneProgress.coerceIn(0f, 1f)

        // Full-bleed canvas rect — ZERO black borders around the speaker video!
        val frameRect = RectF(0f, 0f, w, h)

        // Draw looping presenter frame with seamless wrap-around crossfade + gentle breathing scale
        val count = cachedFrameCount
        val duration = cachedDurationMs.coerceAtLeast(1000L)
        if (isReady && count > 0) {
            val localTimeMs = ((globalElapsedMs % duration) + duration) % duration
            val pos = (localTimeMs.toFloat() / duration.toFloat()) * count
            val idxA = pos.toInt().coerceIn(0, count - 1)
            val bmpA = loadCachedBitmap(idxA)

            // Gentle cinematic breathing zoom (keeps face, mic & studio signs crisp and edge-to-edge)
            val breathPhase = (globalElapsedMs.toFloat() / 14_000f) * (2f * PI.toFloat())
            val breathScale = 1.012f + 0.012f * sin(breathPhase)

            canvas.save()
            canvas.clipRect(frameRect)
            if (bmpA != null) {
                drawBitmapCenterCropScaled(canvas, frameRect, bmpA, breathScale, alpha = 255)
            }

            // Smooth crossfade at the end of the 7.9s loop back into frame 0
            val msToEnd = duration - localTimeMs
            if (msToEnd in 1 until LOOP_CROSSFADE_MS) {
                val blend = (1f - (msToEnd.toFloat() / LOOP_CROSSFADE_MS.toFloat())).coerceIn(0f, 1f)
                val bmpStart = loadCachedBitmap(0)
                if (bmpStart != null) {
                    drawBitmapCenterCropScaled(
                        canvas,
                        frameRect,
                        bmpStart,
                        breathScale,
                        alpha = (blend * 255f).toInt().coerceIn(0, 255),
                    )
                }
            }
            canvas.restore()
        } else {
            canvas.drawRect(
                frameRect,
                Paint().apply {
                    shader = LinearGradient(
                        0f, frameRect.top, 0f, frameRect.bottom,
                        intArrayOf(Color.rgb(16, 12, 26), Color.rgb(8, 8, 12)),
                        null, Shader.TileMode.CLAMP,
                    )
                },
            )
        }

        // Bold word-by-word purple-pill captions in the lower-third YouTube safe zone
        if (showCaptions && scene.narrationText.isNotBlank()) {
            val captionCenterY = h * 0.87f
            drawPurplePillWordCaptions(
                canvas = canvas,
                w = w,
                centerY = captionCenterY,
                minDim = minDim,
                text = scene.narrationText,
                p = p,
            )
        }
    }

    private fun drawBitmapCenterCropScaled(
        canvas: Canvas,
        dest: RectF,
        bmp: Bitmap,
        scale: Float,
        alpha: Int,
    ) {
        val bw = bmp.width.toFloat()
        val bh = bmp.height.toFloat()
        if (bw <= 0f || bh <= 0f) return
        val destAspect = dest.width() / dest.height().coerceAtLeast(1f)
        val bmpAspect = bw / bh
        val srcRect = if (bmpAspect > destAspect) {
            val cropW = bh * destAspect
            val left = ((bw - cropW) * 0.5f).toInt()
            Rect(left, 0, (left + cropW).toInt(), bh.toInt())
        } else {
            val cropH = bw / destAspect
            val top = ((bh - cropH) * 0.5f).toInt()
            Rect(0, top, bw.toInt(), (top + cropH).toInt())
        }

        val cx = dest.centerX()
        val cy = dest.centerY()
        val scaledW = dest.width() * scale
        val scaledH = dest.height() * scale
        val dstRect = RectF(
            cx - scaledW * 0.5f,
            cy - scaledH * 0.5f,
            cx + scaledW * 0.5f,
            cy + scaledH * 0.5f,
        )
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            this.alpha = alpha
        }
        canvas.drawBitmap(bmp, srcRect, dstRect, paint)
    }

    /**
     * Renders short, ultra-crisp Bengali/English phrase captions with heavy bold white text,
     * dark outline shadow, and a glowing rounded purple highlight pill behind the active word.
     */
    private fun drawPurplePillWordCaptions(
        canvas: Canvas,
        w: Float,
        centerY: Float,
        minDim: Float,
        text: String,
        p: Float,
    ) {
        val allWords = text.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (allWords.isEmpty()) return

        val phraseSize = 6
        val totalPhrases = ((allWords.size + phraseSize - 1) / phraseSize).coerceAtLeast(1)
        val activeGlobalFloat = (p * allWords.size).coerceIn(0f, allWords.size - 0.001f)
        val activeGlobalIdx = activeGlobalFloat.toInt().coerceIn(0, allWords.lastIndex)
        val phraseIdx = (activeGlobalIdx / phraseSize).coerceIn(0, totalPhrases - 1)
        val start = phraseIdx * phraseSize
        val end = (start + phraseSize).coerceAtMost(allWords.size)
        val phraseWords = allWords.subList(start, end)
        val activeLocalIdx = (activeGlobalIdx - start).coerceIn(0, phraseWords.lastIndex)
        val activeLocalFrac = (activeGlobalFloat - activeGlobalIdx).coerceIn(0f, 1f)

        val baseTextSize = minDim * 0.056f
        val maxLineWidth = w * 0.88f

        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = baseTextSize
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            color = Color.WHITE
        }
        val strokePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = baseTextSize
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            color = Color.argb(235, 0, 0, 0)
            style = Paint.Style.STROKE
            strokeWidth = baseTextSize * 0.16f
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
        }
        val spaceW = textPaint.measureText(" ") * 1.15f

        // Wrap into max 2 balanced lines
        val lines = mutableListOf<List<Pair<Int, String>>>()
        var current = mutableListOf<Pair<Int, String>>()
        var currentW = 0f
        phraseWords.forEachIndexed { localIdx, word ->
            val wordW = textPaint.measureText(word)
            val needed = if (current.isEmpty()) wordW else spaceW + wordW
            if (current.isNotEmpty() && currentW + needed > maxLineWidth && lines.isEmpty()) {
                lines.add(current)
                current = mutableListOf(localIdx to word)
                currentW = wordW
            } else {
                current.add(localIdx to word)
                currentW += needed
            }
        }
        if (current.isNotEmpty()) lines.add(current)

        val lineHeight = baseTextSize * 1.46f
        val totalH = lines.size * lineHeight
        var baselineY = centerY - totalH * 0.5f + baseTextSize * 0.92f
        val fm = textPaint.fontMetrics
        val padX = baseTextSize * 0.24f
        val padY = baseTextSize * 0.12f
        val pillRadius = baseTextSize * 0.24f

        for (line in lines) {
            val lineW = line.sumOf { textPaint.measureText(it.second).toDouble() }.toFloat() +
                spaceW * (line.size - 1).coerceAtLeast(0)
            var cursorX = (w - lineW) * 0.5f

            for ((localIdx, word) in line) {
                val wordW = textPaint.measureText(word)
                if (localIdx == activeLocalIdx) {
                    val pop = easeOutBack((activeLocalFrac / 0.28f).coerceIn(0f, 1f))
                    val scale = 1.0f + 0.06f * pop
                    val cx = cursorX + wordW * 0.5f
                    val pillTop = baselineY + fm.ascent - padY
                    val pillBottom = baselineY + fm.descent + padY
                    val cy = (pillTop + pillBottom) * 0.5f

                    val pillRect = RectF(
                        -wordW * 0.5f - padX,
                        pillTop - cy,
                        wordW * 0.5f + padX,
                        pillBottom - cy,
                    )
                    val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = LinearGradient(
                            pillRect.left, pillRect.top, pillRect.right, pillRect.bottom,
                            intArrayOf(Color.rgb(124, 58, 237), Color.rgb(168, 85, 247)),
                            null, Shader.TileMode.CLAMP,
                        )
                        setShadowLayer(baseTextSize * 0.32f, 0f, 0f, Color.argb(140, 147, 51, 234))
                    }

                    canvas.save()
                    canvas.translate(cx, cy)
                    canvas.scale(scale, scale)
                    canvas.drawRoundRect(pillRect, pillRadius, pillRadius, pillPaint)
                    canvas.drawText(word, -wordW * 0.5f, baselineY - cy, textPaint)
                    canvas.restore()
                } else {
                    // Crisp outlined bold white text (already spoken = 100%, upcoming = 88%)
                    val alpha = if (localIdx < activeLocalIdx) 255 else 225
                    strokePaint.alpha = (alpha * 0.90f).toInt()
                    textPaint.alpha = alpha
                    canvas.drawText(word, cursorX, baselineY, strokePaint)
                    canvas.drawText(word, cursorX, baselineY, textPaint)
                }
                cursorX += wordW + spaceW
            }
            baselineY += lineHeight
        }
        textPaint.alpha = 255
    }

    private fun easeOutBack(t: Float): Float {
        val c1 = 1.4f
        val c3 = c1 + 1f
        val x = t - 1f
        return (1f + c3 * x * x * x + c1 * x * x).coerceIn(0f, 1.15f)
    }
}
