package com.example.data.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.ForegroundColorSpan
import android.util.LruCache
import com.example.data.model.CameraMovement
import com.example.data.model.PhotoBeat
import com.example.data.model.SceneItem
import com.example.data.model.VisualStyle
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Seamless motion-video compositor for My Photos Vault videos.
 *
 * Instead of hard-cutting between standalone photos like a slideshow, this renderer:
 * 1) Switches photos on short spoken phrase/keyword beats (SceneItem.photoBeats).
 * 2) Cross-dissolves every outgoing beat into the incoming beat using matched momentum
 *    (CROSS_DISSOLVE, SOFT_ZOOM_FLOW, WHIP_PAN) + a silky optical light-leak veil across the cut.
 * 3) Respects AI-directed STATIC_HOLD (genuinely 1.0x still — zero zoom) vs smooth eased motion.
 * 4) Applies ONE unified continuous film grade, vignette, breathing light, floating motes,
 *    and word-by-word karaoke lyrics across the entire timeline so it feels like a single video!
 */
object SeamlessPhotoReelRenderer {

    private val bitmapCache = object : LruCache<String, Bitmap>(12) {
        override fun sizeOf(key: String, value: Bitmap): Int = 1
    }

    fun getBitmap(path: String): Bitmap? {
        if (path.isBlank()) return null
        bitmapCache.get(path)?.let { if (!it.isRecycled) return it }
        val file = File(path)
        if (!file.exists()) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            val maxDim = 1280
            var sample = 1
            while ((bounds.outWidth / sample) > maxDim * 2 || (bounds.outHeight / sample) > maxDim * 2) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeFile(file.absolutePath, opts)?.also {
                bitmapCache.put(path, it)
            }
        }.getOrNull()
    }

    fun drawSeamlessScene(
        canvas: Canvas,
        w: Float,
        h: Float,
        scene: SceneItem,
        prevSceneLastBeat: PhotoBeat?,
        visualStyle: VisualStyle,
        p: Float,
        globalProgress: Float,
        sceneNumber: Int,
        totalScenes: Int,
        showLyrics: Boolean,
    ) {
        val minDim = min(w, h)
        val accent = if (scene.accentHex != 0L) scene.accentHex.toInt() else visualStyle.primaryHex.toInt()
        val bg = visualStyle.bgHex.toInt()
        canvas.drawColor(bg)

        val beats = scene.photoBeats
        if (beats.isEmpty()) return

        // Find active phrase beat from sceneProgress
        val activeIdx = beats.indexOfFirst { p >= it.startFraction && p <= it.endFraction }
            .takeIf { it >= 0 } ?: beats.lastIndex
        val currBeat = beats[activeIdx]
        val beatSpan = (currBeat.endFraction - currBeat.startFraction).coerceAtLeast(0.01f)
        val beatP = ((p - currBeat.startFraction) / beatSpan).coerceIn(0f, 1f)

        // Blend window across start of beat (0f..0.34f) so separate photos melt seamlessly together
        val blendWindow = 0.34f
        val prevBeat: PhotoBeat? = when {
            activeIdx > 0 -> beats[activeIdx - 1]
            prevSceneLastBeat != null -> prevSceneLastBeat
            else -> null
        }

        val inBlend = prevBeat != null && beatP < blendWindow && prevBeat.photoLocalPath != currBeat.photoLocalPath
        val blendT = if (inBlend) easeInOutCubic((beatP / blendWindow).coerceIn(0f, 1f)) else 1f

        val prevBmp = if (inBlend) prevBeat?.let { getBitmap(it.photoLocalPath) } else null
        val currBmp = getBitmap(currBeat.photoLocalPath)

        if (prevBmp != null && prevBeat != null && currBmp != null) {
            when (currBeat.transitionKind) {
                "WHIP_PAN" -> {
                    val dir = if ((sceneNumber + activeIdx) % 2 == 0) 1f else -1f
                    // Keep outgoing frame full-bleed behind incoming slide to guarantee zero dark edge gap.
                    drawBeatLayer(
                        canvas, w, h, prevBmp, prevBeat.cameraMovement, prevBeat.energyLevel,
                        progress = 1f, alpha = 255,
                        extraZoom = 1f, shiftX = 0f,
                    )
                    drawBeatLayer(
                        canvas, w, h, currBmp, currBeat.cameraMovement, currBeat.energyLevel,
                        progress = beatP, alpha = (255 * blendT).toInt(),
                        extraZoom = 1f, shiftX = dir * (1f - blendT) * w * 0.16f,
                    )
                }
                "SOFT_ZOOM_FLOW" -> {
                    // Outgoing photo keeps zooming forward smoothly as incoming emerges through it
                    val outZoom = if (prevBeat.cameraMovement == CameraMovement.STATIC_HOLD) 1f else (1f + 0.08f * blendT)
                    val inZoom = if (currBeat.cameraMovement == CameraMovement.STATIC_HOLD) 1f else (1.06f - 0.06f * blendT)
                    drawBeatLayer(
                        canvas, w, h, prevBmp, prevBeat.cameraMovement, prevBeat.energyLevel,
                        progress = 1f, alpha = 255, extraZoom = outZoom, shiftX = 0f,
                    )
                    drawBeatLayer(
                        canvas, w, h, currBmp, currBeat.cameraMovement, currBeat.energyLevel,
                        progress = beatP, alpha = (255 * blendT).toInt(), extraZoom = inZoom, shiftX = 0f,
                    )
                }
                else -> {
                    // Silky CROSS_DISSOLVE: zero jump, pure movie dissolve
                    drawBeatLayer(
                        canvas, w, h, prevBmp, prevBeat.cameraMovement, prevBeat.energyLevel,
                        progress = 1f, alpha = 255, extraZoom = 1f, shiftX = 0f,
                    )
                    drawBeatLayer(
                        canvas, w, h, currBmp, currBeat.cameraMovement, currBeat.energyLevel,
                        progress = beatP, alpha = (255 * blendT).toInt(), extraZoom = 1f, shiftX = 0f,
                    )
                }
            }

            // Soft optical warm-light leak veil peaking at the midpoint of the dissolve so cuts look fused!
            val leakPeak = sin(blendT * PI).toFloat()
            if (leakPeak > 0.05f) {
                val leakX = w * (0.2f + 0.6f * ((sceneNumber + activeIdx) % 3) / 2f)
                val leakY = h * 0.42f
                val leakAlpha = (leakPeak * 58f).toInt().coerceIn(0, 70)
                canvas.drawRect(
                    0f, 0f, w, h,
                    Paint().apply {
                        shader = RadialGradient(
                            leakX, leakY, maxOf(w, h) * 0.72f,
                            intArrayOf(
                                Color.argb(leakAlpha, Color.red(accent), Color.green(accent), Color.blue(accent)),
                                Color.TRANSPARENT,
                            ),
                            null, Shader.TileMode.CLAMP,
                        )
                    },
                )
            }
        } else if (currBmp != null) {
            drawBeatLayer(
                canvas, w, h, currBmp, currBeat.cameraMovement, currBeat.energyLevel,
                progress = beatP, alpha = 255, extraZoom = 1f, shiftX = 0f,
            )
        }

        // Unified CONTINUOUS color grade & vignette across ALL photos so they belong to ONE film
        val continuousBreath = 0.04f + 0.025f * sin(globalProgress * PI * 6.0).toFloat()
        canvas.drawRect(
            0f, 0f, w, h,
            Paint().apply {
                color = Color.argb((continuousBreath * 255).toInt().coerceIn(6, 22), 16, 24, 42)
            },
        )
        val vignette = RadialGradient(
            w * 0.5f, h * 0.48f, maxOf(w, h) * 0.74f,
            intArrayOf(Color.TRANSPARENT, Color.argb(148, 4, 6, 12)),
            floatArrayOf(0.42f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, w, h, Paint().apply { shader = vignette })

        // Continuous bottom contrast scrim for readable lyrics
        val scrim = LinearGradient(
            0f, h * 0.52f, 0f, h,
            intArrayOf(Color.TRANSPARENT, Color.argb(145, 4, 8, 16), Color.argb(232, 4, 8, 16)),
            floatArrayOf(0f, 0.46f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, h * 0.52f, w, h, Paint().apply { shader = scrim })

        // Continuous drifting cinema light motes (never reset on photo cuts!)
        val motePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        for (i in 0 until 12) {
            val mx = w * (((i * 0.173f) + globalProgress * 0.45f * (if (i % 2 == 0) 1f else -1f)) % 1f).let { if (it < 0f) it + 1f else it }
            val my = h * (((i * 0.291f) - globalProgress * (0.9f + (i % 3) * 0.35f)) % 1f).let { if (it < 0f) it + 1f else it }
            val alpha = 26 + (i % 4) * 14
            motePaint.color = Color.argb(alpha, 255, 242, 210)
            canvas.drawCircle(mx, my, minDim * (0.0038f + (i % 3) * 0.002f), motePaint)
        }

        // Sleek minimal global timeline progress bar at very top
        val barH = maxOf(4f, minDim * 0.007f)
        canvas.drawRect(0f, 0f, w, barH, Paint().apply { color = Color.argb(85, 255, 255, 255) })
        canvas.drawRect(0f, 0f, w * globalProgress.coerceIn(0f, 1f), barH, Paint().apply { color = accent })

        // Voice-synced bold thumbnail-style topic headline in the upper-third safe zone
        ThumbnailTopicOverlay.drawThumbnailTopicBanner(
            canvas = canvas,
            w = w,
            h = h,
            centerY = h * 0.165f,
            scene = scene,
            accentColor = accent,
            p = p,
            compactMode = false,
            showKicker = true,
        )

        // Continuous word-by-word karaoke lyrics synced across the FULL spoken narration!
        if (showLyrics) {
            val lyricSource = scene.narrationText.trim().ifBlank { currBeat.phraseText }
            if (lyricSource.isNotBlank()) {
                val words = lyricSource.split(Regex("\\s+")).filter { it.isNotBlank() }
                val activeWordIdx = if (words.size > 1) {
                    (p * words.size * 0.96f).toInt().coerceIn(0, words.lastIndex)
                } else 0
                val windowSize = 10
                val startIdx = if (words.size > windowSize) {
                    (activeWordIdx - windowSize / 2).coerceIn(0, words.size - windowSize)
                } else 0
                val endIdx = (startIdx + windowSize).coerceAtMost(words.size)
                val slice = words.subList(startIdx, endIdx)
                val localActive = (activeWordIdx - startIdx).coerceIn(0, slice.lastIndex)

                val sb = SpannableStringBuilder()
                slice.forEachIndexed { i, word ->
                    val ws = sb.length
                    sb.append(word)
                    val col = when {
                        i == localActive -> accent
                        i < localActive -> Color.WHITE
                        else -> Color.argb(185, 224, 232, 245)
                    }
                    sb.setSpan(ForegroundColorSpan(col), ws, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    if (i < slice.lastIndex) sb.append(" ")
                }

                val maxTextW = (w * 0.84f).toInt().coerceAtLeast(80)
                val lyricPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    textSize = minDim * 0.056f
                    typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
                    color = Color.WHITE
                    setShadowLayer(minDim * 0.022f, 0f, minDim * 0.006f, Color.argb(235, 0, 0, 0))
                }
                val layout = StaticLayout.Builder.obtain(sb, 0, sb.length, lyricPaint, maxTextW)
                    .setAlignment(Layout.Alignment.ALIGN_CENTER)
                    .setLineSpacing(0f, 1.15f)
                    .setMaxLines(3)
                    .build()

                val dockY = h * 0.83f - layout.height * 0.5f
                canvas.save()
                canvas.translate((w - maxTextW) * 0.5f, dockY)
                layout.draw(canvas)
                canvas.restore()
            }
        }
    }

    private fun drawBeatLayer(
        canvas: Canvas,
        w: Float,
        h: Float,
        bmp: Bitmap,
        cameraMovement: CameraMovement,
        energyLevel: Int,
        progress: Float,
        alpha: Int,
        extraZoom: Float,
        shiftX: Float,
    ) {
        if (alpha <= 0) return
        val bw = bmp.width.toFloat().coerceAtLeast(1f)
        val bh = bmp.height.toFloat().coerceAtLeast(1f)
        val baseScale = maxOf(w / bw, h / bh)
        val eased = easeInOutCubic(progress.coerceIn(0f, 1f))
        val span = 0.055f + (energyLevel.coerceIn(1, 10) / 10f) * 0.115f

        val (moveZoom, panXFrac, panYFrac) = when (cameraMovement) {
            CameraMovement.SLOW_ZOOM_IN -> Triple(1.01f + span * eased, 0f, 0f)
            CameraMovement.SLOW_ZOOM_OUT -> Triple((1.01f + span) - span * eased, 0f, 0f)
            CameraMovement.DOLLY_LEFT -> Triple(1.11f, 0.34f - 0.68f * eased, 0f)
            CameraMovement.DOLLY_RIGHT -> Triple(1.11f, -0.34f + 0.68f * eased, 0f)
            CameraMovement.PAN_UP -> Triple(1.11f, 0f, 0.28f - 0.56f * eased)
            // STATIC_HOLD genuinely stays still at 1.0x with ZERO zoom!
            CameraMovement.STATIC_HOLD -> Triple(1.0f, 0f, 0f)
        }

        val scale = baseScale * moveZoom * extraZoom
        val scaledW = bw * scale
        val scaledH = bh * scale
        val maxPanX = ((scaledW - w) * 0.5f).coerceAtLeast(0f)
        val maxPanY = ((scaledH - h) * 0.5f).coerceAtLeast(0f)
        val left = (w - scaledW) * 0.5f + maxPanX * panXFrac + shiftX
        val top = (h - scaledH) * 0.5f + maxPanY * panYFrac

        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply {
            this.alpha = alpha.coerceIn(0, 255)
        }
        canvas.drawBitmap(bmp, null, RectF(left, top, left + scaledW, top + scaledH), paint)
    }

    private fun easeInOutCubic(x: Float): Float {
        val t = x.coerceIn(0f, 1f)
        return if (t < 0.5f) 4f * t * t * t else 1f - ((-2f * t + 2f) * (-2f * t + 2f) * (-2f * t + 2f)) / 2f
    }
}
