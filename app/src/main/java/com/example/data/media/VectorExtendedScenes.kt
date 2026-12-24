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
import android.text.TextPaint
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Extended script-adaptive 2D procedural vector scenes for both Noir Vector and Warm Explainer modes.
 * Allows short and long (5-10 min) scripts on ANY topic to display rich, meaning-matched,
 * non-repeating animated visuals with zero paid APIs.
 */
object VectorExtendedScenes {

    enum class Theme { NOIR, WARM }

    enum class ExtendedMotif {
        RISING_WEALTH,
        BROKEN_MASK,
        SUCCESS_STAIRS,
        BALANCE_SCALE,
        CROWN_MIRROR,
        UNLOCK_KEY,
        STORM_PRESSURE,
        SAND_HOURGLASS,
        BREAKING_CHAINS,
        DEFENSE_SHIELD,
        MAGNET_INFLUENCE,
        STRATEGY_FORK,
        TRUTH_COMPASS,
        ENERGY_BATTERY,
    }

    private data class Palette(
        val primary: Int,
        val secondary: Int,
        val accent: Int,
        val darkFill: Int,
        val softStroke: Int,
    )

    private fun palette(theme: Theme): Palette = if (theme == Theme.NOIR) {
        Palette(
            primary = Color.rgb(244, 210, 134), // antique gold
            secondary = Color.rgb(229, 50, 45), // crimson
            accent = Color.rgb(255, 224, 150),
            darkFill = Color.rgb(22, 18, 28),
            softStroke = Color.rgb(185, 198, 220),
        )
    } else {
        Palette(
            primary = Color.rgb(245, 162, 35), // warm amber
            secondary = Color.rgb(234, 118, 28), // bright orange
            accent = Color.rgb(255, 232, 168),
            darkFill = Color.rgb(38, 18, 8),
            softStroke = Color.rgb(245, 200, 130),
        )
    }

    /** Picks a meaning-matched extended motif from Bengali + English script keywords, or null if base motif fits best. */
    fun matchKeywordMotif(text: String): ExtendedMotif? {
        val t = text.lowercase()
        return when {
            anyIn(t, "টাকা", "অর্থ", "ধনী", "আয়", "লাভ", "ব্যবসা", "বাজেট", "ইনকাম", "money", "wealth", "income", "profit", "rich", "business", "invest", "financial") ->
                ExtendedMotif.RISING_WEALTH
            anyIn(t, "মুখোশ", "ভুয়া", "মিথ্যা", "প্রতার", "ছলনা", "বিশ্বাসঘাত", "নকল", "mask", "fake", "betray", "lie", "deceive", "hypocrit") ->
                ExtendedMotif.BROKEN_MASK
            anyIn(t, "সফল", "উন্নতি", "ধাপ", "লক্ষ্য", "স্বপ্ন", "শীর্ষ", "জয়", "success", "goal", "growth", "climb", "ladder", "achieve", "rise", "step", "win") ->
                ExtendedMotif.SUCCESS_STAIRS
            anyIn(t, "তুলনা", "পছন্দ", "সিদ্ধান্ত", "বনাম", "পার্থক্য", "সঠিক", "ভুল", "balance", "choice", "decide", "compare", "vs", "versus", "decision") ->
                ExtendedMotif.BALANCE_SCALE
            anyIn(t, "আয়না", "আত্মবিশ্বাস", "পরিচয়", "নিজের মূল্য", "গর্ব", "mirror", "confidence", "identity", "reflection", "self-worth", "ego") ->
                ExtendedMotif.CROWN_MIRROR
            anyIn(t, "চাবি", "সমাধান", "উত্তর", "উন্মোচন", "দরজা", "খুল", "key", "unlock", "solution", "answer", "secret door", "formula") ->
                ExtendedMotif.UNLOCK_KEY
            anyIn(t, "রাগ", "চাপ", "কষ্ট", "দুঃখ", "টেনশন", "ঝড়", "উদ্বেগ", "ভয়ানক", "anger", "stress", "pressure", "storm", "anxiety", "pain", "hurt", "panic") ->
                ExtendedMotif.STORM_PRESSURE
            anyIn(t, "অভ্যাস", "প্রতিদিন", "ধৈর্য", "রুটিন", "শৃঙ্খলা", "বালি", "hourglass", "habit", "daily", "routine", "discipline", "patience", "consistency") ->
                ExtendedMotif.SAND_HOURGLASS
            anyIn(t, "শিকল", "ফাঁদ", "মুক্ত", "বন্দী", "আসক্তি", "ভাঙ", "chain", "trap", "freedom", "escape", "addict", "prison", "break free") ->
                ExtendedMotif.BREAKING_CHAINS
            anyIn(t, "সীমা", "রক্ষা", "সুরক্ষা", "ঢাল", "আক্রমণ", "নিরাপদ", "shield", "protect", "boundary", "guard", "defend", "safe") ->
                ExtendedMotif.DEFENSE_SHIELD
            anyIn(t, "আকর্ষণ", "সম্মান", "নেতৃত্ব", "প্রভাব", "অনুসরণ", "ক্যারিশমা", "magnet", "attract", "leader", "influence", "charisma", "respect") ->
                ExtendedMotif.MAGNET_INFLUENCE
            anyIn(t, "ভবিষ্যৎ", "কৌশল", "যাত্রা", "পরিকল্পনা", "রাস্তা", "দুটো পথ", "future", "strategy", "journey", "roadmap", "plan", "direction", "path") ->
                ExtendedMotif.STRATEGY_FORK
            anyIn(t, "সত্য", "স্পষ্ট", "কম্পাস", "দিকনির্দেশ", "লক্ষ্যস্থল", "compass", "truth", "clarity", "focus point", "purpose", "north") ->
                ExtendedMotif.TRUTH_COMPASS
            anyIn(t, "এনার্জি", "শক্তি", "ক্লান্ত", "শান্তি", "রিচার্জ", "ব্যালেন্স", "energy", "battery", "burnout", "tired", "recharge", "calm", "peace") ->
                ExtendedMotif.ENERGY_BATTERY
            else -> null
        }
    }

    fun draw(
        canvas: Canvas,
        rect: RectF,
        minDim: Float,
        motif: ExtendedMotif,
        p: Float,
        theme: Theme,
    ) {
        val pal = palette(theme)
        when (motif) {
            ExtendedMotif.RISING_WEALTH -> drawRisingWealth(canvas, rect, minDim, p, pal)
            ExtendedMotif.BROKEN_MASK -> drawBrokenMask(canvas, rect, minDim, p, pal)
            ExtendedMotif.SUCCESS_STAIRS -> drawSuccessStairs(canvas, rect, minDim, p, pal)
            ExtendedMotif.BALANCE_SCALE -> drawBalanceScale(canvas, rect, minDim, p, pal)
            ExtendedMotif.CROWN_MIRROR -> drawCrownMirror(canvas, rect, minDim, p, pal)
            ExtendedMotif.UNLOCK_KEY -> drawUnlockKey(canvas, rect, minDim, p, pal)
            ExtendedMotif.STORM_PRESSURE -> drawStormPressure(canvas, rect, minDim, p, pal)
            ExtendedMotif.SAND_HOURGLASS -> drawSandHourglass(canvas, rect, minDim, p, pal)
            ExtendedMotif.BREAKING_CHAINS -> drawBreakingChains(canvas, rect, minDim, p, pal)
            ExtendedMotif.DEFENSE_SHIELD -> drawDefenseShield(canvas, rect, minDim, p, pal)
            ExtendedMotif.MAGNET_INFLUENCE -> drawMagnetInfluence(canvas, rect, minDim, p, pal)
            ExtendedMotif.STRATEGY_FORK -> drawStrategyFork(canvas, rect, minDim, p, pal)
            ExtendedMotif.TRUTH_COMPASS -> drawTruthCompass(canvas, rect, minDim, p, pal)
            ExtendedMotif.ENERGY_BATTERY -> drawEnergyBattery(canvas, rect, minDim, p, pal)
        }
    }

    private fun drawRisingWealth(canvas: Canvas, r: RectF, minDim: Float, p: Float, pal: Palette) {
        val floorY = r.bottom - r.height() * 0.14f
        val barCount = 5
        val gap = r.width() * 0.045f
        val barW = (r.width() * 0.72f - gap * (barCount - 1)) / barCount
        val startX = r.centerX() - (barW * barCount + gap * (barCount - 1)) * 0.5f
        val heights = listOf(0.18f, 0.30f, 0.44f, 0.56f, 0.72f)
        val grow = easeOutCubic((p / 0.55f).coerceIn(0f, 1f))

        val points = mutableListOf<Pair<Float, Float>>()
        for (i in 0 until barCount) {
            val stagger = ((grow * barCount - i * 0.5f)).coerceIn(0f, 1f)
            val bh = r.height() * heights[i] * stagger
            val left = startX + i * (barW + gap)
            val rect = RectF(left, floorY - bh, left + barW, floorY)
            canvas.drawRoundRect(
                rect, minDim * 0.018f, minDim * 0.018f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        0f, rect.top, 0f, rect.bottom,
                        intArrayOf(pal.primary, pal.secondary),
                        null, Shader.TileMode.CLAMP,
                    )
                },
            )
            points.add(rect.centerX() to (rect.top - minDim * 0.03f))
        }
        // Upward trend arrow
        val trend = Path()
        points.forEachIndexed { idx, (px, py) -> if (idx == 0) trend.moveTo(px, py) else trend.lineTo(px, py) }
        canvas.drawPath(trend, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = maxOf(4f, minDim * 0.01f); color = Color.WHITE; strokeCap = Paint.Cap.ROUND
        })
        // Floating coin badge above peak
        val last = points.last()
        val coinR = minDim * 0.068f
        val bob = sin(p * PI * 3.0).toFloat() * minDim * 0.015f
        canvas.drawCircle(last.first, last.second - coinR * 0.9f + bob, coinR, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.primary })
        canvas.drawText("$", last.first, last.second - coinR * 0.62f + bob, TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pal.darkFill; textSize = coinR * 1.18f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); textAlign = Paint.Align.CENTER
        })
    }

    private fun drawBrokenMask(canvas: Canvas, r: RectF, minDim: Float, p: Float, pal: Palette) {
        val cx = r.centerX()
        val cy = r.centerY()
        val mw = min(r.width(), r.height()) * 0.48f
        val mh = mw * 1.24f
        val split = easeOutCubic(((p - 0.18f) / 0.55f).coerceIn(0f, 1f)) * mw * 0.24f

        // Dark hidden face emerging behind
        canvas.drawOval(RectF(cx - mw * 0.46f, cy - mh * 0.48f, cx + mw * 0.46f, cy + mh * 0.48f), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.darkFill })
        val eyeP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.secondary }
        canvas.drawCircle(cx - mw * 0.18f, cy - mh * 0.08f, mw * 0.07f, eyeP)
        canvas.drawCircle(cx + mw * 0.18f, cy - mh * 0.08f, mw * 0.07f, eyeP)

        // Left half of white smiling mask
        canvas.save()
        canvas.translate(-split, -split * 0.18f)
        canvas.rotate(-split * 0.08f, cx, cy)
        val leftClip = RectF(cx - mw * 0.6f, cy - mh * 0.6f, cx, cy + mh * 0.6f)
        canvas.clipRect(leftClip)
        drawMaskFace(canvas, cx, cy, mw, mh, pal.accent, Color.BLACK)
        canvas.restore()

        // Right half of white smiling mask
        canvas.save()
        canvas.translate(split, split * 0.18f)
        canvas.rotate(split * 0.08f, cx, cy)
        val rightClip = RectF(cx, cy - mh * 0.6f, cx + mw * 0.6f, cy + mh * 0.6f)
        canvas.clipRect(rightClip)
        drawMaskFace(canvas, cx, cy, mw, mh, pal.accent, Color.BLACK)
        canvas.restore()

        // Jagged glowing crack line down center
        val crack = Path().apply {
            moveTo(cx, cy - mh * 0.46f)
            lineTo(cx - mw * 0.06f, cy - mh * 0.15f)
            lineTo(cx + mw * 0.07f, cy + mh * 0.10f)
            lineTo(cx - mw * 0.04f, cy + mh * 0.46f)
        }
        canvas.drawPath(crack, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = maxOf(3f, minDim * 0.008f)
            color = withAlpha(pal.secondary, (240 * (1f - split / (mw * 0.45f))).toInt().coerceAtLeast(80))
        })
    }

    private fun drawMaskFace(canvas: Canvas, cx: Float, cy: Float, mw: Float, mh: Float, fill: Int, ink: Int) {
        val ov = RectF(cx - mw * 0.48f, cy - mh * 0.48f, cx + mw * 0.48f, cy + mh * 0.48f)
        canvas.drawOval(ov, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fill })
        canvas.drawOval(ov, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = mw * 0.03f; color = ink })
        canvas.drawCircle(cx - mw * 0.18f, cy - mh * 0.08f, mw * 0.07f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink })
        canvas.drawCircle(cx + mw * 0.18f, cy - mh * 0.08f, mw * 0.07f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink })
        canvas.drawArc(RectF(cx - mw * 0.22f, cy + mh * 0.06f, cx + mw * 0.22f, cy + mh * 0.30f), 10f, 160f, false, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = mw * 0.04f; color = ink; strokeCap = Paint.Cap.ROUND
        })
    }

    private fun drawSuccessStairs(canvas: Canvas, r: RectF, minDim: Float, p: Float, pal: Palette) {
        val steps = 5
        val leftBase = r.left + r.width() * 0.12f
        val stepW = r.width() * 0.155f
        val stepH = r.height() * 0.125f
        val floorY = r.bottom - r.height() * 0.12f

        for (i in 0 until steps) {
            val sx = leftBase + i * stepW
            val sy = floorY - (i + 1) * stepH
            canvas.drawRect(
                sx, sy, sx + stepW + 2f, floorY,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (i == steps - 1) pal.primary else pal.darkFill
                },
            )
            canvas.drawRect(
                sx, sy, sx + stepW + 2f, sy + minDim * 0.014f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.primary },
            )
        }
        // Climbing silhouette gliding step-by-step up to the summit star
        val climbIdx = (p * (steps - 0.1f)).coerceIn(0f, steps - 1f)
        val figX = leftBase + (climbIdx + 0.5f) * stepW
        val figY = floorY - (climbIdx + 1f) * stepH
        val headR = minDim * 0.036f
        canvas.drawCircle(figX, figY - headR * 3.1f, headR, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        canvas.drawRoundRect(
            RectF(figX - headR * 0.72f, figY - headR * 2.1f, figX + headR * 0.72f, figY),
            headR * 0.3f, headR * 0.3f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE },
        )
        // Summit glowing star
        val topX = leftBase + (steps - 0.5f) * stepW
        val topY = floorY - steps * stepH - minDim * 0.13f
        val pulse = 0.8f + 0.2f * sin(p * PI * 4.0).toFloat()
        canvas.drawCircle(
            topX, topY, minDim * 0.09f * pulse,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(topX, topY, minDim * 0.09f * pulse, intArrayOf(withAlpha(pal.primary, 185), Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
            },
        )
        drawStarShape(canvas, topX, topY, minDim * 0.048f, pal.accent)
    }

    private fun drawBalanceScale(canvas: Canvas, r: RectF, minDim: Float, p: Float, pal: Palette) {
        val cx = r.centerX()
        val pivotY = r.top + r.height() * 0.28f
        val floorY = r.bottom - r.height() * 0.14f
        val tiltDeg = sin(p * PI * 2.0).toFloat() * 14f

        // Center pillar + base
        canvas.drawRect(cx - minDim * 0.015f, pivotY, cx + minDim * 0.015f, floorY, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.primary })
        canvas.drawRoundRect(RectF(cx - r.width() * 0.22f, floorY - minDim * 0.025f, cx + r.width() * 0.22f, floorY + minDim * 0.015f), minDim * 0.015f, minDim * 0.015f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.primary })

        // Tilting crossbar + hanging pans
        val armLen = r.width() * 0.34f
        val rad = tiltDeg * PI / 180.0
        val lx = cx - cos(rad).toFloat() * armLen
        val ly = pivotY - sin(rad).toFloat() * armLen
        val rx = cx + cos(rad).toFloat() * armLen
        val ry = pivotY + sin(rad).toFloat() * armLen

        val beamP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.accent; strokeWidth = maxOf(5f, minDim * 0.014f); strokeCap = Paint.Cap.ROUND }
        canvas.drawLine(lx, ly, rx, ry, beamP)
        canvas.drawCircle(cx, pivotY, minDim * 0.028f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.secondary })

        listOf(lx to ly to pal.primary, rx to ry to pal.secondary).forEach { (pt, orbCol) ->
            val panY = pt.second + r.height() * 0.28f
            val cordP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.softStroke; strokeWidth = maxOf(2f, minDim * 0.005f) }
            canvas.drawLine(pt.first, pt.second, pt.first - r.width() * 0.09f, panY, cordP)
            canvas.drawLine(pt.first, pt.second, pt.first + r.width() * 0.09f, panY, cordP)
            canvas.drawArc(RectF(pt.first - r.width() * 0.12f, panY - minDim * 0.025f, pt.first + r.width() * 0.12f, panY + minDim * 0.055f), 0f, 180f, true, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.primary })
            canvas.drawCircle(pt.first, panY - minDim * 0.048f, minDim * 0.044f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = orbCol })
        }
    }

    private fun drawCrownMirror(canvas: Canvas, r: RectF, minDim: Float, p: Float, pal: Palette) {
        val cx = r.centerX()
        val mirrorRect = RectF(cx - r.width() * 0.26f, r.top + r.height() * 0.12f, cx + r.width() * 0.26f, r.bottom - r.height() * 0.12f)
        val glow = 0.6f + 0.4f * sin(p * PI * 3.0).toFloat()

        // Ornate upright glowing mirror
        canvas.drawOval(
            RectF(mirrorRect.left - minDim * 0.04f, mirrorRect.top - minDim * 0.04f, mirrorRect.right + minDim * 0.04f, mirrorRect.bottom + minDim * 0.04f),
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(cx, mirrorRect.centerY(), mirrorRect.height() * 0.6f, intArrayOf(withAlpha(pal.primary, (115 * glow).toInt()), Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
            },
        )
        canvas.drawOval(mirrorRect, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(mirrorRect.left, mirrorRect.top, mirrorRect.right, mirrorRect.bottom, intArrayOf(pal.darkFill, Color.rgb(42, 48, 66), pal.darkFill), null, Shader.TileMode.CLAMP)
        })
        canvas.drawOval(mirrorRect, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = maxOf(6f, minDim * 0.018f); color = pal.primary
        })

        // Crowned reflection silhouette inside mirror
        val figY = mirrorRect.bottom - mirrorRect.height() * 0.16f
        val headR = minDim * 0.068f
        canvas.drawCircle(cx, mirrorRect.top + mirrorRect.height() * 0.36f, headR, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        canvas.drawOval(RectF(cx - headR * 1.45f, mirrorRect.top + mirrorRect.height() * 0.46f, cx + headR * 1.45f, figY), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.accent })

        // Floating golden crown rising onto reflection
        val crownDrop = (1f - easeOutCubic((p / 0.45f).coerceIn(0f, 1f))) * minDim * 0.08f
        drawCrown(canvas, cx, mirrorRect.top + mirrorRect.height() * 0.25f - crownDrop, headR * 1.5f, headR * 0.92f, pal.primary)
    }

    private fun drawUnlockKey(canvas: Canvas, r: RectF, minDim: Float, p: Float, pal: Palette) {
        val cx = r.centerX()
        val cy = r.centerY()
        val unlock = easeOutCubic(((p - 0.15f) / 0.55f).coerceIn(0f, 1f))

        // Glowing keyhole circle
        val lockR = minDim * 0.16f
        canvas.drawCircle(
            cx, cy, lockR * (1.2f + 0.5f * unlock),
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(cx, cy, lockR * 1.7f, intArrayOf(withAlpha(pal.primary, (140 * unlock).toInt()), Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
            },
        )
        canvas.drawCircle(cx, cy, lockR, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.darkFill })
        canvas.drawCircle(cx, cy, lockR, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = maxOf(5f, minDim * 0.014f); color = pal.primary
        })

        // Sliding ornate golden key rotating into place
        val slideX = (1f - unlock) * r.width() * 0.34f
        canvas.save()
        canvas.translate(cx - slideX, cy)
        canvas.rotate(-30f * (1f - unlock))
        val kw = minDim * 0.16f
        canvas.drawCircle(-kw * 0.55f, 0f, kw * 0.30f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = maxOf(5f, minDim * 0.015f); color = pal.accent })
        val shaft = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.accent; strokeWidth = maxOf(6f, minDim * 0.018f); strokeCap = Paint.Cap.ROUND }
        canvas.drawLine(-kw * 0.25f, 0f, kw * 0.85f, 0f, shaft)
        canvas.drawLine(kw * 0.52f, 0f, kw * 0.52f, kw * 0.24f, shaft)
        canvas.drawLine(kw * 0.78f, 0f, kw * 0.78f, kw * 0.18f, shaft)
        canvas.restore()
    }

    private fun drawStormPressure(canvas: Canvas, r: RectF, minDim: Float, p: Float, pal: Palette) {
        val cx = r.centerX()
        val cloudY = r.top + r.height() * 0.26f
        val flash = if ((p in 0.22f..0.28f) || (p in 0.62f..0.68f)) 1f else 0f

        // Dark storm cloud
        val cloudP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(32, 34, 46) }
        val cr = minDim * 0.095f
        canvas.drawCircle(cx - cr * 1.0f, cloudY + cr * 0.15f, cr * 0.85f, cloudP)
        canvas.drawCircle(cx, cloudY - cr * 0.20f, cr * 1.15f, cloudP)
        canvas.drawCircle(cx + cr * 1.0f, cloudY + cr * 0.15f, cr * 0.85f, cloudP)

        // Jagged lightning bolt striking downward
        val bolt = Path().apply {
            moveTo(cx + cr * 0.1f, cloudY + cr * 0.55f)
            lineTo(cx - cr * 0.45f, r.centerY() + minDim * 0.04f)
            lineTo(cx + cr * 0.12f, r.centerY() + minDim * 0.04f)
            lineTo(cx - cr * 0.25f, r.bottom - r.height() * 0.22f)
        }
        canvas.drawPath(bolt, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = maxOf(5f, minDim * 0.015f)
            color = if (flash > 0f) Color.WHITE else pal.secondary; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        })

        // Rain streaks falling smoothly
        val rainP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(pal.softStroke, 125); strokeWidth = maxOf(2f, minDim * 0.004f) }
        for (i in 0 until 12) {
            val rx = r.left + r.width() * (0.12f + (i / 11f) * 0.76f)
            val ry = r.top + r.height() * (0.34f + ((p * 2.2f + i * 0.19f) % 0.58f))
            canvas.drawLine(rx, ry, rx - minDim * 0.015f, ry + minDim * 0.05f, rainP)
        }
    }

    private fun drawSandHourglass(canvas: Canvas, r: RectF, minDim: Float, p: Float, pal: Palette) {
        val cx = r.centerX()
        val cy = r.centerY()
        val hw = min(r.width(), r.height()) * 0.24f
        val hh = min(r.width(), r.height()) * 0.36f

        val topSand = (1f - p).coerceIn(0.08f, 0.92f)
        val botSand = p.coerceIn(0.08f, 0.92f)

        // Frame caps
        val capP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.primary }
        canvas.drawRoundRect(RectF(cx - hw * 1.18f, cy - hh - minDim * 0.03f, cx + hw * 1.18f, cy - hh + minDim * 0.015f), 12f, 12f, capP)
        canvas.drawRoundRect(RectF(cx - hw * 1.18f, cy + hh - minDim * 0.015f, cx + hw * 1.18f, cy + hh + minDim * 0.03f), 12f, 12f, capP)

        // Glass outline
        val glass = Path().apply {
            moveTo(cx - hw, cy - hh)
            lineTo(cx + hw, cy - hh)
            lineTo(cx + hw * 0.12f, cy)
            lineTo(cx + hw, cy + hh)
            lineTo(cx - hw, cy + hh)
            lineTo(cx - hw * 0.12f, cy)
            close()
        }
        canvas.drawPath(glass, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(pal.darkFill, 190) })
        canvas.drawPath(glass, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = maxOf(4f, minDim * 0.01f); color = pal.softStroke })

        // Top draining golden sand
        val sandP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.primary }
        val topPath = Path().apply {
            val topY = cy - hh * topSand
            val topHalfW = hw * topSand
            moveTo(cx - topHalfW, topY)
            lineTo(cx + topHalfW, topY)
            lineTo(cx, cy - minDim * 0.01f)
            close()
        }
        canvas.drawPath(topPath, sandP)

        // Falling stream & bottom pile
        canvas.drawLine(cx, cy, cx, cy + hh - hh * botSand * 0.6f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.accent; strokeWidth = maxOf(3f, minDim * 0.008f) })
        val botPath = Path().apply {
            val peakY = cy + hh * (1f - botSand * 0.85f)
            moveTo(cx - hw * 0.92f, cy + hh)
            lineTo(cx, peakY)
            lineTo(cx + hw * 0.92f, cy + hh)
            close()
        }
        canvas.drawPath(botPath, sandP)
    }

    private fun drawBreakingChains(canvas: Canvas, r: RectF, minDim: Float, p: Float, pal: Palette) {
        val cx = r.centerX()
        val cy = r.centerY()
        val snap = easeOutCubic(((p - 0.25f) / 0.45f).coerceIn(0f, 1f))
        val gap = snap * minDim * 0.14f
        val linkP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = maxOf(6f, minDim * 0.020f); color = pal.softStroke
        }
        // Left links pulling away
        for (i in 0..2) {
            val lx = cx - gap - minDim * (0.09f + i * 0.12f)
            canvas.drawRoundRect(RectF(lx - minDim * 0.075f, cy - minDim * 0.036f, lx + minDim * 0.075f, cy + minDim * 0.036f), minDim * 0.036f, minDim * 0.036f, linkP)
        }
        // Right links pulling away
        for (i in 0..2) {
            val rx = cx + gap + minDim * (0.09f + i * 0.12f)
            canvas.drawRoundRect(RectF(rx - minDim * 0.075f, cy - minDim * 0.036f, rx + minDim * 0.075f, cy + minDim * 0.036f), minDim * 0.036f, minDim * 0.036f, linkP)
        }
        // Center spark burst when chain snaps
        if (snap > 0f) {
            val spP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(pal.primary, (255 * (1f - snap * 0.4f)).toInt()); strokeWidth = maxOf(3f, minDim * 0.008f); strokeCap = Paint.Cap.ROUND }
            for (i in 0 until 8) {
                val a = i * 45.0 * PI / 180.0
                val d0 = minDim * 0.02f + snap * minDim * 0.06f
                val d1 = d0 + minDim * 0.075f
                canvas.drawLine(cx + cos(a).toFloat() * d0, cy + sin(a).toFloat() * d0, cx + cos(a).toFloat() * d1, cy + sin(a).toFloat() * d1, spP)
            }
        }
    }

    private fun drawDefenseShield(canvas: Canvas, r: RectF, minDim: Float, p: Float, pal: Palette) {
        val cx = r.centerX()
        val cy = r.centerY()
        val s = min(r.width(), r.height()) * 0.30f
        val pulse = 0.85f + 0.15f * sin(p * PI * 4.0).toFloat()

        // Glowing aura ring
        canvas.drawCircle(cx, cy, s * 1.45f * pulse, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(cx, cy, s * 1.45f * pulse, intArrayOf(withAlpha(pal.primary, 125), Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
        })
        val shield = Path().apply {
            moveTo(cx, cy - s)
            lineTo(cx + s * 0.88f, cy - s * 0.56f)
            lineTo(cx + s * 0.72f, cy + s * 0.34f)
            lineTo(cx, cy + s * 1.02f)
            lineTo(cx - s * 0.72f, cy + s * 0.34f)
            lineTo(cx - s * 0.88f, cy - s * 0.56f)
            close()
        }
        canvas.drawPath(shield, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.darkFill })
        canvas.drawPath(shield, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = maxOf(6f, minDim * 0.018f); color = pal.primary })

        // Center checkmark
        val ck = Path().apply {
            moveTo(cx - s * 0.30f, cy + s * 0.04f)
            lineTo(cx - s * 0.06f, cy + s * 0.28f)
            lineTo(cx + s * 0.34f, cy - s * 0.22f)
        }
        canvas.drawPath(ck, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = maxOf(6f, minDim * 0.018f); color = Color.WHITE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        })
    }

    private fun drawMagnetInfluence(canvas: Canvas, r: RectF, minDim: Float, p: Float, pal: Palette) {
        val cx = r.centerX()
        val cy = r.centerY()
        val ringP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = maxOf(2.5f, minDim * 0.005f) }

        // Pulling inward field rings
        for (i in 0 until 4) {
            val phase = (1f - ((p * 1.2f + i * 0.25f) % 1f))
            ringP.color = withAlpha(pal.primary, ((1f - phase) * 190f).toInt())
            canvas.drawCircle(cx, cy, min(r.width(), r.height()) * (0.12f + phase * 0.36f), ringP)
        }
        // Central glowing emblem
        canvas.drawCircle(cx, cy, minDim * 0.11f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.secondary })
        drawStarShape(canvas, cx, cy, minDim * 0.065f, Color.WHITE)

        // Orbiting nodes being attracted inward
        for (i in 0 until 6) {
            val a = i * 60.0 * PI / 180.0 + p * 1.4
            val dist = min(r.width(), r.height()) * (0.42f - 0.18f * p)
            canvas.drawCircle(cx + cos(a).toFloat() * dist, cy + sin(a).toFloat() * dist, minDim * 0.025f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.accent })
        }
    }

    private fun drawStrategyFork(canvas: Canvas, r: RectF, minDim: Float, p: Float, pal: Palette) {
        val cx = r.centerX()
        val stemBot = r.bottom - r.height() * 0.08f
        val forkY = r.centerY() + r.height() * 0.08f
        val pathW = maxOf(6f, minDim * 0.018f)

        val dimP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = pathW; color = withAlpha(pal.softStroke, 110); strokeCap = Paint.Cap.ROUND }
        val activeP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = pathW; color = pal.primary; strokeCap = Paint.Cap.ROUND }

        canvas.drawLine(cx, stemBot, cx, forkY, activeP)
        canvas.drawLine(cx, forkY, r.left + r.width() * 0.22f, r.top + r.height() * 0.18f, dimP)
        canvas.drawLine(cx, forkY, r.right - r.width() * 0.22f, r.top + r.height() * 0.18f, activeP)

        // Moving golden beacon traveling along the winning path
        val beaconX = if (p < 0.4f) cx else cx + ((p - 0.4f) / 0.6f) * (r.right - r.width() * 0.22f - cx)
        val beaconY = if (p < 0.4f) stemBot + (p / 0.4f) * (forkY - stemBot) else forkY + ((p - 0.4f) / 0.6f) * (r.top + r.height() * 0.18f - forkY)
        canvas.drawCircle(beaconX, beaconY, minDim * 0.042f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        canvas.drawCircle(beaconX, beaconY, minDim * 0.095f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(beaconX, beaconY, minDim * 0.095f, intArrayOf(withAlpha(pal.primary, 165), Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
        })
    }

    private fun drawTruthCompass(canvas: Canvas, r: RectF, minDim: Float, p: Float, pal: Palette) {
        val cx = r.centerX()
        val cy = r.centerY()
        val rad = min(r.width(), r.height()) * 0.34f

        canvas.drawCircle(cx, cy, rad, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.darkFill })
        canvas.drawCircle(cx, cy, rad, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = maxOf(5f, minDim * 0.014f); color = pal.primary })

        // Rotating needle settling smoothly onto true North
        val wobble = sin(p * PI * 5.0).toFloat() * (1f - easeOutCubic(p)) * 75f
        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(wobble)
        val north = Path().apply { moveTo(0f, -rad * 0.78f); lineTo(rad * 0.14f, 0f); lineTo(-rad * 0.14f, 0f); close() }
        val south = Path().apply { moveTo(0f, rad * 0.78f); lineTo(rad * 0.14f, 0f); lineTo(-rad * 0.14f, 0f); close() }
        canvas.drawPath(north, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.secondary })
        canvas.drawPath(south, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.softStroke })
        canvas.drawCircle(0f, 0f, rad * 0.11f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.primary })
        canvas.restore()

        canvas.drawText("N", cx, cy - rad - minDim * 0.03f, TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pal.primary; textSize = minDim * 0.056f; typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD); textAlign = Paint.Align.CENTER
        })
    }

    private fun drawEnergyBattery(canvas: Canvas, r: RectF, minDim: Float, p: Float, pal: Palette) {
        val cx = r.centerX()
        val cy = r.centerY()
        val bw = r.width() * 0.34f
        val bh = r.height() * 0.62f
        val box = RectF(cx - bw * 0.5f, cy - bh * 0.5f, cx + bw * 0.5f, cy + bh * 0.5f)
        val capW = bw * 0.42f
        canvas.drawRoundRect(RectF(cx - capW * 0.5f, box.top - minDim * 0.045f, cx + capW * 0.5f, box.top), 8f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.primary })
        canvas.drawRoundRect(box, minDim * 0.04f, minDim * 0.04f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.darkFill })
        canvas.drawRoundRect(box, minDim * 0.04f, minDim * 0.04f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = maxOf(5f, minDim * 0.014f); color = pal.primary })

        val levels = 5
        val litCount = (1 + (p * levels).toInt()).coerceIn(1, levels)
        val pad = minDim * 0.025f
        val slotH = (box.height() - pad * (levels + 1)) / levels
        for (i in 0 until levels) {
            if (i >= litCount) continue
            val bottom = box.bottom - pad - i * (slotH + pad)
            canvas.drawRoundRect(
                RectF(box.left + pad, bottom - slotH, box.right - pad, bottom),
                minDim * 0.016f, minDim * 0.016f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (i >= 3) Color.rgb(52, 211, 153) else pal.primary
                },
            )
        }
    }

    private fun drawStarShape(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        val path = Path()
        for (i in 0 until 10) {
            val a = (-90.0 + i * 36.0) * PI / 180.0
            val rad = if (i % 2 == 0) r else r * 0.45f
            val x = cx + cos(a).toFloat() * rad
            val y = cy + sin(a).toFloat() * rad
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
    }

    private fun drawCrown(canvas: Canvas, cx: Float, bottomY: Float, w: Float, h: Float, color: Int) {
        val crown = Path().apply {
            moveTo(cx - w * 0.5f, bottomY)
            lineTo(cx - w * 0.55f, bottomY - h * 0.78f)
            lineTo(cx - w * 0.18f, bottomY - h * 0.34f)
            lineTo(cx, bottomY - h)
            lineTo(cx + w * 0.18f, bottomY - h * 0.34f)
            lineTo(cx + w * 0.55f, bottomY - h * 0.78f)
            lineTo(cx + w * 0.5f, bottomY)
            close()
        }
        canvas.drawPath(crown, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
    }

    private fun anyIn(text: String, vararg keys: String): Boolean = keys.any { it in text }

    private fun easeOutCubic(x: Float): Float {
        val inv = 1f - x.coerceIn(0f, 1f)
        return 1f - inv * inv * inv
    }

    private fun withAlpha(color: Int, alpha: Int): Int {
        return Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
    }
}
