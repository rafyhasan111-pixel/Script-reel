package com.example.data.media

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.ForegroundColorSpan
import com.example.data.model.SceneBeatRole
import com.example.data.model.SceneItem
import kotlin.math.min
import kotlin.math.sin

/**
 * Renders bold, high-contrast YouTube/Reels thumbnail-style topic callouts synced to the voiceover.
 *
 * Works seamlessly across Bengali, Banglish, English, Hindi, and Arabic via StaticLayout,
 * pairing a tilted kicker badge, heavy-stroked dual-tone bold typography, a subtle backdrop glow,
 * and a voice-synced accent progress bar.
 */
object ThumbnailTopicOverlay {

    private val THUMB_GOLD = Color.rgb(255, 212, 59)
    private val FILLER_WORDS = setOf(
        "the", "and", "that", "with", "this", "from", "your", "have", "will", "into",
        "about", "just", "they", "them", "been", "were", "what", "when", "where",
        "এবং", "আর", "কিন্তু", "তবে", "তাই", "যে", "ও", "বা", "করে", "হয়", "হবে", "ছিল", "আছে",
    )

    fun resolveTopicHeadline(scene: SceneItem, headerTitle: String = ""): String {
        val raw = scene.motionHeadline.trim()
        if (raw.isNotBlank() && !raw.equals(headerTitle.trim(), ignoreCase = true)) {
            val words = raw.split(Regex("\\s+")).filter { it.isNotBlank() }
            return if (words.size > 5) words.take(5).joinToString(" ") else raw
        }
        // Fallback: extract punchy 2-4 key words from the spoken narration
        val narration = scene.narrationText.trim()
        if (narration.isBlank()) return ""
        val cleanWords = narration
            .replace(Regex("[।.,;!?\"'()\\[\\]{}]"), " ")
            .split(Regex("\\s+"))
            .filter { it.length >= 2 && it.lowercase() !in FILLER_WORDS }
        val picked = if (cleanWords.size >= 3) cleanWords.take(3) else narration.split(Regex("\\s+")).take(3)
        return picked.joinToString(" ").trim().take(36)
    }

    private fun kickerForRole(role: SceneBeatRole): String = when (role) {
        SceneBeatRole.HOOK -> "HOOK"
        SceneBeatRole.TENSION -> "WARNING"
        SceneBeatRole.CLIMAX -> "KEY TRUTH"
        SceneBeatRole.PROOF -> "KEY FACT"
        SceneBeatRole.OUTRO -> "TAKEAWAY"
        SceneBeatRole.BUILDUP -> "TOPIC"
    }

    /**
     * Draws a voice-synced thumbnail headline banner centered horizontally at [centerY].
     */
    fun drawThumbnailTopicBanner(
        canvas: Canvas,
        w: Float,
        h: Float,
        centerY: Float,
        scene: SceneItem,
        accentColor: Int,
        p: Float,
        headerTitle: String = "",
        compactMode: Boolean = false,
        showKicker: Boolean = true,
    ) {
        val headline = resolveTopicHeadline(scene, headerTitle)
        if (headline.isBlank()) return

        val minDim = min(w, h)
        val clampedP = p.coerceIn(0f, 1f)

        // Voice-synced spring pop-in (0..0.13), rock-steady hold (0.13..0.86), soft exit lift (0.86..1.0)
        val enterT = (clampedP / 0.13f).coerceIn(0f, 1f)
        val exitT = ((1f - clampedP) / 0.14f).coerceIn(0f, 1f)
        val visibility = min(enterT, exitT)
        if (visibility <= 0.02f) return

        val alpha = (easeOutCubic(visibility) * 255f).toInt().coerceIn(0, 255)
        val springScale = if (clampedP < 0.13f) {
            easeOutBack(enterT)
        } else if (clampedP > 0.86f) {
            0.94f + 0.06f * exitT
        } else {
            1.0f + 0.012f * sin(clampedP * Math.PI * 3.0).toFloat()
        }
        val liftY = if (clampedP < 0.13f) {
            (1f - easeOutCubic(enterT)) * minDim * 0.032f
        } else if (clampedP > 0.86f) {
            -(1f - exitT) * minDim * 0.024f
        } else {
            0f
        }

        // Ensure highlight color pops brightly like a creator thumbnail
        val lum = (Color.red(accentColor) * 0.299 + Color.green(accentColor) * 0.587 + Color.blue(accentColor) * 0.114)
        val popAccent = if (lum > 110) accentColor else THUMB_GOLD
        val badgeBg = if (lum > 90) accentColor else Color.rgb(229, 50, 45)
        val badgeTextColor = if (lum > 165) Color.rgb(12, 14, 20) else Color.WHITE

        // Build dual-tone thumbnail spannable (alternates bright white & gold/accent on power words)
        val words = headline.split(Regex("\\s+")).filter { it.isNotBlank() }
        val fillSpan = SpannableStringBuilder()
        words.forEachIndexed { idx, word ->
            val start = fillSpan.length
            fillSpan.append(word)
            val isHighlight = when {
                words.size == 1 -> true
                words.size == 2 -> idx == 1
                else -> idx % 2 == 1 || idx == words.lastIndex
            }
            val color = if (isHighlight) popAccent else Color.WHITE
            fillSpan.setSpan(ForegroundColorSpan(color), start, fillSpan.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (idx < words.lastIndex) fillSpan.append(" ")
        }

        val maxTextW = (w * (if (compactMode) 0.80f else 0.84f)).toInt().coerceAtLeast(80)
        val baseTextSize = minDim * (if (compactMode) 0.049f else 0.068f)
        val boldTypeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)

        val strokePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = baseTextSize
            typeface = boldTypeface
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
            strokeWidth = maxOf(6f, baseTextSize * 0.24f)
            color = Color.argb((alpha * 0.96f).toInt().coerceIn(0, 255), 5, 7, 12)
            setShadowLayer(minDim * 0.022f, 0f, minDim * 0.008f, Color.argb((alpha * 0.88f).toInt().coerceIn(0, 255), 0, 0, 0))
        }
        val fillPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = baseTextSize
            typeface = boldTypeface
            style = Paint.Style.FILL
            this.alpha = alpha
        }

        val strokeLayout = StaticLayout.Builder.obtain(headline, 0, headline.length, strokePaint, maxTextW)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(0f, 1.06f)
            .setMaxLines(2)
            .build()

        val fillLayout = StaticLayout.Builder.obtain(fillSpan, 0, fillSpan.length, fillPaint, maxTextW)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(0f, 1.06f)
            .setMaxLines(2)
            .build()

        // Measure actual drawn text width across lines for a snug thumbnail backing plate
        var measuredW = 0f
        for (i in 0 until fillLayout.lineCount) {
            measuredW = maxOf(measuredW, fillLayout.getLineWidth(i))
        }
        val padH = minDim * (if (compactMode) 0.030f else 0.042f)
        val padV = minDim * (if (compactMode) 0.016f else 0.022f)
        val plateW = (measuredW + padH * 2f).coerceIn(w * 0.28f, w * 0.92f)
        val plateH = fillLayout.height + padV * 2f

        canvas.save()
        canvas.translate(w * 0.5f, centerY + liftY)
        canvas.scale(springScale, springScale)

        val plateRect = RectF(-plateW * 0.5f, -plateH * 0.5f, plateW * 0.5f, plateH * 0.5f)

        // Subtle high-contrast translucent thumbnail backing pill (readable on bright OR dark frames)
        val plateAlpha = (alpha * (if (compactMode) 0.62f else 0.58f)).toInt().coerceIn(0, 200)
        canvas.drawRoundRect(
            plateRect,
            minDim * 0.026f,
            minDim * 0.026f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(plateAlpha, 6, 9, 18) },
        )
        // Thin accent side glow bar on left edge for sharp editorial thumbnail polish
        val barRect = RectF(plateRect.left, plateRect.top + minDim * 0.01f, plateRect.left + maxOf(5f, minDim * 0.010f), plateRect.bottom - minDim * 0.01f)
        canvas.drawRoundRect(
            barRect,
            minDim * 0.006f,
            minDim * 0.006f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(alpha, Color.red(popAccent), Color.green(popAccent), Color.blue(popAccent))
            },
        )

        // Small tilted kicker pill ("HOOK", "WARNING", "KEY TRUTH") anchored above plate
        if (showKicker) {
            val kickerText = kickerForRole(scene.beatRole)
            val kickerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = minDim * (if (compactMode) 0.023f else 0.027f)
                typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
                letterSpacing = 0.08f
                color = Color.argb(alpha, Color.red(badgeTextColor), Color.green(badgeTextColor), Color.blue(badgeTextColor))
            }
            val kTextW = kickerPaint.measureText(kickerText)
            val kPadX = minDim * 0.022f
            val kH = kickerPaint.textSize * 1.55f
            val kW = kTextW + kPadX * 2f
            val kBottom = plateRect.top + kH * 0.28f
            val kRect = RectF(-kW * 0.5f, kBottom - kH, kW * 0.5f, kBottom)

            canvas.save()
            canvas.rotate(-2.4f, 0f, kRect.centerY())
            canvas.drawRoundRect(
                kRect,
                minDim * 0.012f,
                minDim * 0.012f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(alpha, Color.red(badgeBg), Color.green(badgeBg), Color.blue(badgeBg))
                    setShadowLayer(minDim * 0.012f, 0f, minDim * 0.004f, Color.argb((alpha * 0.7f).toInt(), 0, 0, 0))
                },
            )
            val fm = kickerPaint.fontMetrics
            val baseline = kRect.centerY() - (fm.ascent + fm.descent) * 0.5f
            canvas.drawText(kickerText, -kTextW * 0.5f, baseline, kickerPaint)
            canvas.restore()
        }

        // Draw heavy black stroke pass, then crisp dual-tone fill pass
        canvas.save()
        canvas.translate(-maxTextW * 0.5f, -fillLayout.height * 0.5f)
        strokeLayout.draw(canvas)
        fillLayout.draw(canvas)
        canvas.restore()

        // Voice-synced animated accent underline bar under the headline
        val lineY = plateRect.bottom - maxOf(4f, minDim * 0.006f)
        val lineFullW = plateW * 0.78f
        val lineCurrW = lineFullW * clampedP.coerceIn(0.08f, 1f)
        canvas.drawRoundRect(
            RectF(-lineCurrW * 0.5f, lineY, lineCurrW * 0.5f, lineY + maxOf(4f, minDim * 0.008f)),
            minDim * 0.005f,
            minDim * 0.005f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb((alpha * 0.92f).toInt().coerceIn(0, 255), Color.red(popAccent), Color.green(popAccent), Color.blue(popAccent))
            },
        )

        canvas.restore()
    }

    private fun easeOutCubic(x: Float): Float {
        val inv = 1f - x.coerceIn(0f, 1f)
        return 1f - inv * inv * inv
    }

    private fun easeOutBack(x: Float): Float {
        val t = x.coerceIn(0f, 1f)
        val c1 = 1.70158f
        val c3 = c1 + 1f
        val u = t - 1f
        return 1f + c3 * u * u * u + c1 * u * u
    }
}
