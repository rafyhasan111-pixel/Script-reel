package com.example.data.media

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.example.data.model.PsychologyAnimationType
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Procedural dark psychology editorial animations rendered smoothly on Canvas
 * for both live preview and exported MP4 videos (zero external clips needed).
 */
object PsychologyAnimations {

    private val spiralKeywords = listOf(
        "বোকা", "লেবেলিং", "সাইকোলজি", "সাইকোলজিক্যাল", "গেম", "মগজ", "মন", "বিভ্রান্ত", "হিপনোট", "ব্রেইন",
        "mind game", "mind", "psycholog", "brain", "hypno", "labeling", "label", "gaslight", "confus", "boka", "mon", "trick"
    )
    private val puppetKeywords = listOf(
        "নিয়ন্ত্রণ", "পাপেট", "সুতো", "কন্ট্রোল", "ব্যবহার", "শাসন", "পাওয়ার", "ক্ষমতা", "দাস", "হুকুম",
        "control", "puppet", "string", "manipulat", "power", "obey", "master", "khotoma", "niyontron", "law"
    )
    private val maskKeywords = listOf(
        "মুখোশ", "পরিচয়", "আসল", "নকল", "ভান", "ইগো", "দ্বিমুখী", "ছদ্মবেশ", "লুকানো", "অহংকার",
        "mask", "fake", "identity", "ego", "persona", "pretend", "hide", "hidden", "mukhos", "porichoy", "two-faced"
    )
    private val eyeKeywords = listOf(
        "সাবধান", "নজর", "লক্ষ্য", "চোখ", "দেখছে", "সতর্ক", "খেয়াল", "সচেতন", "পর্যবেক্ষণ",
        "watch", "eye", "observ", "careful", "notice", "beware", "danger", "attention", "chokh", "nozor", "sabdhan"
    )
    private val mazeKeywords = listOf(
        "সন্দেহ", "ভয়", "ফাঁদ", "সিদ্ধান্ত", "চিন্তা", "ওভারথিঙ্ক", "ভুল", "ধাঁধা", "আটকে", "দোটানা",
        "doubt", "fear", "trap", "overthink", "anxiety", "maze", "decision", "confuse", "lost", "sondoh", "bhoy", "chinta"
    )
    private val mirrorKeywords = listOf(
        "আত্মবিশ্বাস", "ভেঙে", "একা", "কষ্ট", "আঘাত", "আয়না", "ট্রমা", "দুর্বল", "হতাশ", "হার",
        "confidence", "broken", "shatter", "alone", "hurt", "mirror", "trauma", "weak", "lonely", "atmobishwas"
    )
    private val pulseKeywords = listOf(
        "সত্য", "ধাক্কা", "রাগ", "হঠাৎ", "হৃদয়", "অনুভূতি", "চাপ", "টেনশন", "জরুরি", "জাগো",
        "truth", "shock", "anger", "heart", "pulse", "emotion", "stress", "tension", "wake", "adrenaline"
    )

    fun detectFromText(text: String): PsychologyAnimationType {
        val lower = text.lowercase()
        return when {
            spiralKeywords.any { it in lower } -> PsychologyAnimationType.HYPNOTIC_SPIRAL
            puppetKeywords.any { it in lower } -> PsychologyAnimationType.PUPPET_STRINGS
            maskKeywords.any { it in lower } -> PsychologyAnimationType.DUAL_MASK
            eyeKeywords.any { it in lower } -> PsychologyAnimationType.WATCHING_EYE
            mazeKeywords.any { it in lower } -> PsychologyAnimationType.MIND_MAZE
            mirrorKeywords.any { it in lower } -> PsychologyAnimationType.SHATTERED_MIRROR
            pulseKeywords.any { it in lower } -> PsychologyAnimationType.HEARTBEAT_PULSE
            else -> PsychologyAnimationType.NONE
        }
    }

    fun resolveForScene(
        assigned: PsychologyAnimationType,
        narrationText: String,
        headline: String,
    ): PsychologyAnimationType {
        if (assigned != PsychologyAnimationType.NONE) return assigned
        return detectFromText("$headline $narrationText")
    }

    fun draw(
        canvas: Canvas,
        rect: RectF,
        type: PsychologyAnimationType,
        progress: Float,
        accentColor: Int = Color.rgb(217, 43, 43),
        overlayMode: Boolean = false,
    ) {
        if (type == PsychologyAnimationType.NONE) return
        val p = progress.coerceIn(0f, 1f)
        val alphaScale = if (overlayMode) 0.36f else 1.0f

        canvas.save()
        canvas.clipRect(rect)

        if (!overlayMode) {
            canvas.drawRect(rect, Paint().apply { color = Color.rgb(6, 5, 8) })
        }

        when (type) {
            PsychologyAnimationType.HYPNOTIC_SPIRAL ->
                drawHypnoticSpiral(canvas, rect, p, accentColor, alphaScale, overlayMode)
            PsychologyAnimationType.WATCHING_EYE ->
                drawWatchingEye(canvas, rect, p, accentColor, alphaScale, overlayMode)
            PsychologyAnimationType.PUPPET_STRINGS ->
                drawPuppetStrings(canvas, rect, p, accentColor, alphaScale, overlayMode)
            PsychologyAnimationType.DUAL_MASK ->
                drawDualMask(canvas, rect, p, accentColor, alphaScale, overlayMode)
            PsychologyAnimationType.MIND_MAZE ->
                drawMindMaze(canvas, rect, p, accentColor, alphaScale, overlayMode)
            PsychologyAnimationType.HEARTBEAT_PULSE ->
                drawHeartbeatPulse(canvas, rect, p, accentColor, alphaScale, overlayMode)
            PsychologyAnimationType.SHATTERED_MIRROR ->
                drawShatteredMirror(canvas, rect, p, accentColor, alphaScale, overlayMode)
            PsychologyAnimationType.NONE -> Unit
        }

        canvas.restore()
    }

    private fun drawHypnoticSpiral(
        canvas: Canvas,
        rect: RectF,
        p: Float,
        accent: Int,
        alphaScale: Float,
        overlayMode: Boolean,
    ) {
        val cx = rect.centerX()
        val cy = rect.centerY() * 0.98f
        val minDim = min(rect.width(), rect.height())

        if (!overlayMode) {
            val bgGlow = RadialGradient(
                cx, cy, minDim * 0.72f,
                intArrayOf(withAlpha(accent, 185), Color.rgb(42, 4, 6), Color.BLACK),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(rect, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = bgGlow })
        }

        // Rotating concentric crimson hypnotic spiral arcs
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        val spin = p * 220f
        for (i in 1..8) {
            val r = minDim * (0.09f + i * 0.068f)
            ringPaint.strokeWidth = maxOf(2f, minDim * (0.022f - i * 0.0014f))
            ringPaint.color = if (i % 2 == 0) {
                withAlpha(accent, (195 * alphaScale).toInt())
            } else {
                withAlpha(Color.WHITE, (75 * alphaScale).toInt())
            }
            val arcRect = RectF(cx - r, cy - r, cx + r, cy + r)
            val start = spin * (if (i % 2 == 0) 1f else -1f) + i * 38f
            canvas.drawArc(arcRect, start, 155f, false, ringPaint)
            canvas.drawArc(arcRect, start + 185f, 125f, false, ringPaint)
        }

        if (!overlayMode) {
            // Iconic dark head silhouette with glowing crimson mind window & pulsing "?"
            val headR = minDim * 0.21f
            val headRect = RectF(cx - headR * 0.88f, cy - headR * 1.02f, cx + headR * 0.88f, cy + headR * 0.92f)
            val silhouettePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(8, 8, 10) }

            // Shoulders
            val shoulderPath = Path().apply {
                moveTo(cx - headR * 1.55f, rect.bottom + 8f)
                quadTo(cx - headR * 1.3f, cy + headR * 0.95f, cx, cy + headR * 0.78f)
                quadTo(cx + headR * 1.3f, cy + headR * 0.95f, cx + headR * 1.55f, rect.bottom + 8f)
                close()
            }
            canvas.drawPath(shoulderPath, silhouettePaint)
            canvas.drawOval(headRect, silhouettePaint)

            // Glowing crimson forehead core
            val coreGlow = RadialGradient(
                cx, cy - headR * 0.14f, headR * 0.62f,
                intArrayOf(withAlpha(accent, 235), withAlpha(accent, 110), Color.TRANSPARENT),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawCircle(cx, cy - headR * 0.14f, headR * 0.62f, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = coreGlow })

            val pulseScale = 0.94f + 0.10f * sin(p * 4f * PI).toFloat()
            canvas.save()
            canvas.scale(pulseScale, pulseScale, cx, cy - headR * 0.14f)
            val qPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = headR * 0.78f
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                setShadowLayer(minDim * 0.02f, 0f, 0f, accent)
            }
            canvas.drawText("?", cx, cy + headR * 0.12f, qPaint)
            canvas.restore()
        }
    }

    private fun drawWatchingEye(
        canvas: Canvas,
        rect: RectF,
        p: Float,
        accent: Int,
        alphaScale: Float,
        overlayMode: Boolean,
    ) {
        val cx = rect.centerX()
        val cy = rect.centerY()
        val minDim = min(rect.width(), rect.height())

        if (!overlayMode) {
            val bg = RadialGradient(
                cx, cy, minDim * 0.70f,
                intArrayOf(withAlpha(accent, 120), Color.rgb(18, 6, 8), Color.BLACK),
                floatArrayOf(0f, 0.6f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(rect, Paint().apply { shader = bg })
        }

        // Tension radar rays radiating behind the eye
        val rayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(accent, (95 * alphaScale).toInt())
            strokeWidth = maxOf(1.5f, minDim * 0.004f)
        }
        val rayCount = 16
        for (i in 0 until rayCount) {
            val angle = (i * (360f / rayCount) + p * 28f) * (PI / 180.0)
            val r0 = minDim * 0.24f
            val r1 = minDim * 0.56f
            canvas.drawLine(
                cx + (cos(angle) * r0).toFloat(),
                cy + (sin(angle) * r0).toFloat(),
                cx + (cos(angle) * r1).toFloat(),
                cy + (sin(angle) * r1).toFloat(),
                rayPaint,
            )
        }

        // Smooth blinking eyelid curve
        val blinkPhase = abs(sin((p * 1.8f + 0.15f) * PI)).toFloat()
        val openFactor = if (blinkPhase < 0.16f) (blinkPhase / 0.16f).coerceIn(0.08f, 1f) else 1f
        val eyeW = minDim * 0.34f
        val eyeH = minDim * 0.18f * openFactor

        val eyePath = Path().apply {
            moveTo(cx - eyeW, cy)
            quadTo(cx, cy - eyeH * 1.55f, cx + eyeW, cy)
            quadTo(cx, cy + eyeH * 1.55f, cx - eyeW, cy)
            close()
        }

        if (!overlayMode) {
            canvas.drawPath(eyePath, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(242, 240, 236) })
        }
        val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(if (overlayMode) accent else Color.WHITE, (220 * alphaScale).toInt())
            style = Paint.Style.STROKE
            strokeWidth = maxOf(2.5f, minDim * 0.009f)
        }
        canvas.drawPath(eyePath, outlinePaint)

        // Tracking crimson iris & dilated pupil
        canvas.save()
        canvas.clipPath(eyePath)
        val lookX = sin(p * 2f * PI).toFloat() * eyeW * 0.26f
        val irisR = minDim * 0.115f
        canvas.drawCircle(cx + lookX, cy, irisR, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(accent, (235 * alphaScale).toInt())
        })
        val pupilR = irisR * (0.42f + 0.12f * sin(p * 4f * PI).toFloat())
        canvas.drawCircle(cx + lookX, cy, pupilR, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(Color.BLACK, (245 * alphaScale).toInt())
        })
        canvas.drawCircle(cx + lookX - irisR * 0.28f, cy - irisR * 0.26f, irisR * 0.16f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(Color.WHITE, (215 * alphaScale).toInt())
        })
        canvas.restore()
    }

    private fun drawPuppetStrings(
        canvas: Canvas,
        rect: RectF,
        p: Float,
        accent: Int,
        alphaScale: Float,
        overlayMode: Boolean,
    ) {
        val cx = rect.centerX()
        val minDim = min(rect.width(), rect.height())
        val sway = sin(p * 2.5f * PI).toFloat() * minDim * 0.045f

        if (!overlayMode) {
            val bg = LinearGradient(
                cx, rect.top, cx, rect.bottom,
                intArrayOf(Color.rgb(24, 8, 8), Color.rgb(6, 5, 8), Color.rgb(18, 4, 6)),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(rect, Paint().apply { shader = bg })
        }

        // Cross control bar hovering near the top of the frame
        val barY = rect.top + rect.height() * 0.16f
        val barW = minDim * 0.42f
        val barTilt = sin(p * 2.5f * PI).toFloat() * minDim * 0.025f
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(accent, (220 * alphaScale).toInt())
            strokeWidth = maxOf(3f, minDim * 0.012f)
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(cx - barW / 2f, barY - barTilt, cx + barW / 2f, barY + barTilt, barPaint)

        // Anchors on floating puppet silhouette below
        val headY = rect.centerY() - minDim * 0.05f
        val shoulderY = headY + minDim * 0.19f
        val leftHandX = cx - minDim * 0.20f + sway * 0.7f
        val rightHandX = cx + minDim * 0.20f + sway * 0.7f
        val leftHandY = shoulderY + minDim * 0.10f - barTilt * 1.4f
        val rightHandY = shoulderY + minDim * 0.10f + barTilt * 1.4f

        // Crisp taut strings
        val stringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(Color.WHITE, (195 * alphaScale).toInt())
            strokeWidth = maxOf(1.4f, minDim * 0.0042f)
        }
        canvas.drawLine(cx - barW * 0.42f, barY - barTilt, leftHandX, leftHandY, stringPaint)
        canvas.drawLine(cx + barW * 0.42f, barY + barTilt, rightHandX, rightHandY, stringPaint)
        canvas.drawLine(cx - barW * 0.16f, barY - barTilt * 0.4f, cx - minDim * 0.07f + sway * 0.45f, shoulderY, stringPaint)
        canvas.drawLine(cx + barW * 0.16f, barY + barTilt * 0.4f, cx + minDim * 0.07f + sway * 0.45f, shoulderY, stringPaint)
        canvas.drawLine(cx, barY, cx + sway * 0.35f, headY - minDim * 0.08f, stringPaint)

        // Minimalist editorial puppet figure
        if (!overlayMode) {
            val figPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(232, 224, 214) }
            val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent }
            canvas.save()
            canvas.translate(sway * 0.35f, 0f)
            canvas.rotate(sin(p * 2.5f * PI).toFloat() * 6f, cx, headY)
            // Head
            canvas.drawCircle(cx, headY, minDim * 0.082f, figPaint)
            // Torso diamond
            val torso = Path().apply {
                moveTo(cx, shoulderY - minDim * 0.05f)
                lineTo(cx + minDim * 0.12f, shoulderY + minDim * 0.04f)
                lineTo(cx, shoulderY + minDim * 0.25f)
                lineTo(cx - minDim * 0.12f, shoulderY + minDim * 0.04f)
                close()
            }
            canvas.drawPath(torso, accentPaint)
            // Arms
            val limbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(232, 224, 214)
                strokeWidth = minDim * 0.018f
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawLine(cx - minDim * 0.11f, shoulderY + minDim * 0.03f, leftHandX - sway * 0.35f, leftHandY, limbPaint)
            canvas.drawLine(cx + minDim * 0.11f, shoulderY + minDim * 0.03f, rightHandX - sway * 0.35f, rightHandY, limbPaint)
            canvas.restore()
        }
    }

    private fun drawDualMask(
        canvas: Canvas,
        rect: RectF,
        p: Float,
        accent: Int,
        alphaScale: Float,
        overlayMode: Boolean,
    ) {
        val cx = rect.centerX()
        val cy = rect.centerY()
        val minDim = min(rect.width(), rect.height())
        val split = sin(p * PI).toFloat() * minDim * 0.11f

        if (!overlayMode) {
            val bg = RadialGradient(
                cx, cy, minDim * 0.65f,
                intArrayOf(withAlpha(accent, 145), Color.rgb(20, 6, 12), Color.BLACK),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(rect, Paint().apply { shader = bg })
        }

        val maskW = minDim * 0.21f
        val maskH = minDim * 0.27f

        // Inner glowing shadow eye slit revealed behind the split mask
        if (split > minDim * 0.015f) {
            val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = withAlpha(accent, (220 * alphaScale).toInt())
            }
            canvas.drawRect(
                RectF(cx - split * 0.7f, cy - maskH * 0.85f, cx + split * 0.7f, cy + maskH * 0.85f),
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(Color.BLACK, (210 * alphaScale).toInt()) },
            )
            canvas.drawCircle(cx, cy - maskH * 0.1f, minDim * 0.032f, corePaint)
        }

        // Left half mask (Stark Ivory)
        canvas.save()
        canvas.clipRect(rect.left, rect.top, cx - split, rect.bottom)
        val leftRect = RectF(cx - split - maskW, cy - maskH, cx - split + maskW, cy + maskH)
        canvas.drawOval(
            leftRect,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = withAlpha(Color.rgb(240, 238, 234), (245 * alphaScale).toInt())
            },
        )
        canvas.drawOval(
            RectF(cx - split - maskW * 0.62f, cy - maskH * 0.22f, cx - split - maskW * 0.20f, cy - maskH * 0.02f),
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(Color.rgb(30, 12, 58), (245 * alphaScale).toInt()) },
        )
        canvas.restore()

        // Right half mask (Crimson Shadow)
        canvas.save()
        canvas.clipRect(cx + split, rect.top, rect.right, rect.bottom)
        val rightRect = RectF(cx + split - maskW, cy - maskH, cx + split + maskW, cy + maskH)
        canvas.drawOval(
            rightRect,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = withAlpha(accent, (235 * alphaScale).toInt())
            },
        )
        canvas.drawOval(
            RectF(cx + split + maskW * 0.20f, cy - maskH * 0.22f, cx + split + maskW * 0.62f, cy - maskH * 0.02f),
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(Color.BLACK, (245 * alphaScale).toInt()) },
        )
        canvas.restore()

        // Crisp split border lines
        val crackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(Color.WHITE, (185 * alphaScale).toInt())
            strokeWidth = maxOf(1.6f, minDim * 0.0045f)
        }
        canvas.drawLine(cx - split, cy - maskH, cx - split, cy + maskH, crackPaint)
        canvas.drawLine(cx + split, cy - maskH, cx + split, cy + maskH, crackPaint)
    }

    private fun drawMindMaze(
        canvas: Canvas,
        rect: RectF,
        p: Float,
        accent: Int,
        alphaScale: Float,
        overlayMode: Boolean,
    ) {
        val cx = rect.centerX()
        val cy = rect.centerY()
        val minDim = min(rect.width(), rect.height())

        if (!overlayMode) {
            canvas.drawRect(rect, Paint().apply { color = Color.rgb(10, 10, 14) })
        }

        val wallPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.SQUARE
        }
        for (i in 1..6) {
            val r = minDim * (0.08f + i * 0.068f)
            val rot = p * 95f * (if (i % 2 == 0) 1f else -1f) + i * 44f
            wallPaint.strokeWidth = maxOf(2f, minDim * 0.011f)
            wallPaint.color = if (i % 2 == 0) {
                withAlpha(Color.WHITE, (185 * alphaScale).toInt())
            } else {
                withAlpha(accent, (210 * alphaScale).toInt())
            }
            val arcRect = RectF(cx - r, cy - r, cx + r, cy + r)
            canvas.drawArc(arcRect, rot, 130f, false, wallPaint)
            canvas.drawArc(arcRect, rot + 165f, 145f, false, wallPaint)
        }

        // Pulsing trapped thought spark orbiting inside the labyrinth
        val sparkAngle = p * 4f * PI
        val sparkR = minDim * (0.14f + 0.14f * abs(sin(p * 2f * PI)).toFloat())
        val sx = cx + (cos(sparkAngle) * sparkR).toFloat()
        val sy = cy + (sin(sparkAngle) * sparkR).toFloat()
        val sparkGlow = RadialGradient(
            sx, sy, minDim * 0.09f,
            intArrayOf(withAlpha(Color.WHITE, (240 * alphaScale).toInt()), withAlpha(accent, (190 * alphaScale).toInt()), Color.TRANSPARENT),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(sx, sy, minDim * 0.09f, Paint().apply { shader = sparkGlow })
    }

    private fun drawHeartbeatPulse(
        canvas: Canvas,
        rect: RectF,
        p: Float,
        accent: Int,
        alphaScale: Float,
        overlayMode: Boolean,
    ) {
        val cx = rect.centerX()
        val cy = rect.centerY()
        val minDim = min(rect.width(), rect.height())

        if (!overlayMode) {
            val pulse = abs(sin(p * 4f * PI)).toFloat()
            val bg = RadialGradient(
                cx, cy, minDim * (0.55f + 0.25f * pulse),
                intArrayOf(withAlpha(accent, (140 + pulse * 85).toInt()), Color.rgb(18, 4, 6), Color.BLACK),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(rect, Paint().apply { shader = bg })
        }

        // Expanding shockwave rings
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = maxOf(1.6f, minDim * 0.005f)
        }
        for (i in 0 until 3) {
            val rp = (p * 2f + i * 0.33f) % 1f
            ringPaint.color = withAlpha(accent, ((1f - rp) * 190 * alphaScale).toInt())
            canvas.drawCircle(cx, cy, minDim * 0.08f + rp * minDim * 0.45f, ringPaint)
        }

        // Sharp ECG / Tension waveform line
        val ecg = Path()
        val w = rect.width()
        val steps = 80
        val headProgress = (p * 1.25f).coerceIn(0f, 1f)
        val maxStep = (steps * headProgress).toInt().coerceAtLeast(1)
        for (i in 0..maxStep) {
            val t = i.toFloat() / steps
            val x = rect.left + t * w
            val wave = when {
                t in 0.28f..0.32f -> -0.22f * sin(((t - 0.28f) / 0.04f) * PI).toFloat()
                t in 0.44f..0.48f -> 0.20f * sin(((t - 0.44f) / 0.04f) * PI).toFloat()
                t in 0.48f..0.52f -> -0.82f * sin(((t - 0.48f) / 0.04f) * PI).toFloat()
                t in 0.52f..0.57f -> 0.45f * sin(((t - 0.52f) / 0.05f) * PI).toFloat()
                t in 0.72f..0.77f -> -0.28f * sin(((t - 0.72f) / 0.05f) * PI).toFloat()
                else -> 0f
            }
            val y = cy + wave * minDim * 0.32f
            if (i == 0) ecg.moveTo(x, y) else ecg.lineTo(x, y)
        }
        val ecgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(Color.WHITE, (245 * alphaScale).toInt())
            style = Paint.Style.STROKE
            strokeWidth = maxOf(2.5f, minDim * 0.0085f)
            strokeJoin = Paint.Join.ROUND
            setShadowLayer(minDim * 0.018f, 0f, 0f, accent)
        }
        canvas.drawPath(ecg, ecgPaint)
    }

    private fun drawShatteredMirror(
        canvas: Canvas,
        rect: RectF,
        p: Float,
        accent: Int,
        alphaScale: Float,
        overlayMode: Boolean,
    ) {
        val cx = rect.centerX()
        val cy = rect.centerY()
        val minDim = min(rect.width(), rect.height())
        val drift = (p * p) * minDim * 0.14f

        if (!overlayMode) {
            canvas.drawRect(rect, Paint().apply { color = Color.rgb(12, 12, 16) })
        }

        val shardCount = 9
        val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = maxOf(1.6f, minDim * 0.0045f)
            color = withAlpha(Color.WHITE, (220 * alphaScale).toInt())
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

        for (i in 0 until shardCount) {
            val a1 = (i * (360f / shardCount)) * (PI / 180.0)
            val a2 = ((i + 0.88f) * (360f / shardCount)) * (PI / 180.0)
            val mid = (a1 + a2) / 2.0
            val offsetX = (cos(mid) * drift * (0.6f + (i % 3) * 0.25f)).toFloat()
            val offsetY = (sin(mid) * drift * (0.6f + (i % 2) * 0.35f)).toFloat()
            val outerR = minDim * (0.28f + (i % 3) * 0.08f)

            val path = Path().apply {
                moveTo(cx + offsetX, cy + offsetY)
                lineTo(cx + offsetX + (cos(a1) * outerR).toFloat(), cy + offsetY + (sin(a1) * outerR).toFloat())
                lineTo(cx + offsetX + (cos(a2) * outerR * 0.85f).toFloat(), cy + offsetY + (sin(a2) * outerR * 0.85f).toFloat())
                close()
            }
            fillPaint.color = when {
                i % 3 == 0 -> withAlpha(accent, (150 * alphaScale).toInt())
                i % 2 == 0 -> withAlpha(Color.rgb(215, 222, 232), (80 * alphaScale).toInt())
                else -> withAlpha(Color.rgb(34, 34, 42), (140 * alphaScale).toInt())
            }
            if (!overlayMode) {
                canvas.drawPath(path, fillPaint)
            }
            canvas.drawPath(path, edgePaint)
        }
    }

    private fun withAlpha(color: Int, alpha: Int): Int {
        return Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
    }
}
