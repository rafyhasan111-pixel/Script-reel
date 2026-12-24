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
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Second expansion pack of 20 distinct, script-adaptive 2D procedural vector scenes
 * for both Noir Vector and Warm Explainer modes — bringing total procedural scenes to ~40.
 * Zero paid APIs required.
 */
object VectorExtendedScenesPack2 {

    enum class Motif {
        TARGET_BULLSEYE,
        ROCKET_LAUNCH,
        VOLCANO_ERUPT,
        HEART_PULSE,
        DIAMOND_PRESSURE,
        ICEBERG_MIND,
        TROPHY_PODIUM,
        MEGAPHONE_VOICE,
        LIGHTBULB_IDEA,
        MOUNTAIN_PEAK,
        SEED_TO_TREE,
        RADAR_SCAN,
        DOMINO_CHAIN,
        LOCKED_PADLOCK,
        BRIDGE_CROSS,
        CANDLE_HOPE,
        SPEED_GAUGE,
        WORLD_NETWORK,
        PUZZLE_FIT,
        METEOR_IMPACT,
    }

    private data class Palette(
        val primary: Int,
        val secondary: Int,
        val accent: Int,
        val darkFill: Int,
        val softStroke: Int,
        val glowMint: Int,
    )

    private fun palette(theme: VectorExtendedScenes.Theme): Palette =
        if (theme == VectorExtendedScenes.Theme.NOIR) {
            Palette(
                primary = Color.rgb(244, 210, 134),
                secondary = Color.rgb(229, 50, 45),
                accent = Color.rgb(255, 230, 168),
                darkFill = Color.rgb(20, 16, 26),
                softStroke = Color.rgb(190, 204, 226),
                glowMint = Color.rgb(72, 214, 178),
            )
        } else {
            Palette(
                primary = Color.rgb(245, 162, 35),
                secondary = Color.rgb(234, 108, 28),
                accent = Color.rgb(255, 236, 182),
                darkFill = Color.rgb(38, 18, 8),
                softStroke = Color.rgb(248, 208, 140),
                glowMint = Color.rgb(76, 198, 132),
            )
        }

    /** Matches Bengali + English script keywords to Pack 2 motifs. */
    fun matchKeywordMotif(text: String): Motif? {
        val t = text.lowercase()
        return when {
            anyIn(t, "ফোকাস", "নিশানা", "একাগ্র", "টার্গেট", "target", "bullseye", "aim", "sharp focus", "laser focus") ->
                Motif.TARGET_BULLSEYE
            anyIn(t, "রকেট", "উড়ান", "শুরু কর", "লঞ্চ", "rocket", "launch", "startup", "skyrocket", "takeoff", "boost") ->
                Motif.ROCKET_LAUNCH
            anyIn(t, "বিস্ফোরণ", "ক্ষোভ", "আগ্নেয়", "ফেটে", "অতিরিক্ত রাগ", "volcano", "erupt", "explode", "burst", "lava", "fury") ->
                Motif.VOLCANO_ERUPT
            anyIn(t, "ভালোবাস", "হৃদয়", "মন ভাঙ", "আবেগ", "অনুভূতি", "প্রেম", "heart", "love", "emotion", "pulse", "feeling", "empathy") ->
                Motif.HEART_PULSE
            anyIn(t, "হীরা", "মূল্যবান", "অমূল্য", "বিশুদ্ধ", "diamond", "gem", "rare", "precious", "shine", "value") ->
                Motif.DIAMOND_PRESSURE
            anyIn(t, "বরফ", "অদৃশ্য", "গভীর", "অবচেতন", "ভেতরে", "iceberg", "subconscious", "hidden", "beneath", "deep down", "unseen") ->
                Motif.ICEBERG_MIND
            anyIn(t, "ট্রফি", "চ্যাম্পিয়ন", "পুরস্কার", "সেরা", "প্রথম", "trophy", "champion", "award", "prize", "victory", "number one", "podium") ->
                Motif.TROPHY_PODIUM
            anyIn(t, "মাইক", "কণ্ঠ", "প্রচার", "বার্তা", "চিৎকার", "বক্তব্য", "megaphone", "speak", "voice", "broadcast", "announce", "shout") ->
                Motif.MEGAPHONE_VOICE
            anyIn(t, "আইডিয়া", "বাতি", "আবিষ্কার", "সৃজনশীল", "মাথায় আস", "idea", "lightbulb", "bulb", "creative", "genius", "insight", "epiphany") ->
                Motif.LIGHTBULB_IDEA
            anyIn(t, "পাহাড়", "চূড়া", "সংগ্রাম", "কঠিন পথ", "অতিক্রম", "mountain", "peak", "summit", "climb up", "challenge", "obstacle") ->
                Motif.MOUNTAIN_PEAK
            anyIn(t, "বীজ", "গাছ", "ফল", "বেড়ে ওঠ", "প্রকৃতি", "seed", "tree", "bloom", "plant", "sprout", "compound", "grow") ->
                Motif.SEED_TO_TREE
            anyIn(t, "রাডার", "পর্যবেক্ষণ", "সতর্ক", "বিশ্লেষণ", "খুঁজ", "radar", "scan", "detect", "observe", "analyze", "aware", "watch") ->
                Motif.RADAR_SCAN
            anyIn(t, "ডমিনো", "ফলাফল", "কারণ", "পরম্পরা", "প্রতিক্রিয়া", "domino", "ripple", "consequence", "chain reaction", "effect", "cause") ->
                Motif.DOMINO_CHAIN
            anyIn(t, "তালা", "গোপনীয়", "লক", "বন্ধ", "বিশ্বস্ত", "padlock", "lock", "privacy", "secret", "secure", "closed") ->
                Motif.LOCKED_PADLOCK
            anyIn(t, "সেতু", "সংযোগ", "যোগাযোগ", "মিলন", "bridge", "connect", "cross", "gap", "relationship", "bond") ->
                Motif.BRIDGE_CROSS
            anyIn(t, "আশা", "আলো", "প্রদীপ", "মোমবাতি", "অন্ধকার", "জ্ঞান", "candle", "hope", "light", "flame", "wisdom", "darkness") ->
                Motif.CANDLE_HOPE
            anyIn(t, "গতি", "দ্রুত", "তাড়া", "স্পিড", "সীমা ছাড়া", "speed", "fast", "gauge", "urgent", "rush", "velocity", "limit") ->
                Motif.SPEED_GAUGE
            anyIn(t, "বিশ্ব", "পৃথিবী", "নেটওয়ার্ক", "ইন্টারনেট", "সারা", "world", "globe", "global", "internet", "network", "reach", "viral") ->
                Motif.WORLD_NETWORK
            anyIn(t, "ধাঁধা", "টুকরো", "দল", "সম্পূর্ণ", "মিলে", "puzzle", "piece", "team", "system", "complete", "fit together") ->
                Motif.PUZZLE_FIT
            anyIn(t, "আকস্মিক", "ধাক্কা", "সংকট", "উল্কা", "বিপদ", "বিপর্যয়", "meteor", "crash", "impact", "crisis", "sudden", "shock") ->
                Motif.METEOR_IMPACT
            else -> null
        }
    }

    fun draw(
        canvas: Canvas,
        rect: RectF,
        minDim: Float,
        motif: Motif,
        p: Float,
        theme: VectorExtendedScenes.Theme,
    ) {
        val pal = palette(theme)
        when (motif) {
            Motif.TARGET_BULLSEYE -> drawTargetBullseye(canvas, rect, minDim, p, pal)
            Motif.ROCKET_LAUNCH -> drawRocketLaunch(canvas, rect, minDim, p, pal)
            Motif.VOLCANO_ERUPT -> drawVolcanoErupt(canvas, rect, minDim, p, pal)
            Motif.HEART_PULSE -> drawHeartPulse(canvas, rect, minDim, p, pal)
            Motif.DIAMOND_PRESSURE -> drawDiamondPressure(canvas, rect, minDim, p, pal)
            Motif.ICEBERG_MIND -> drawIcebergMind(canvas, rect, minDim, p, pal)
            Motif.TROPHY_PODIUM -> drawTrophyPodium(canvas, rect, minDim, p, pal)
            Motif.MEGAPHONE_VOICE -> drawMegaphoneVoice(canvas, rect, minDim, p, pal)
            Motif.LIGHTBULB_IDEA -> drawLightbulbIdea(canvas, rect, minDim, p, pal)
            Motif.MOUNTAIN_PEAK -> drawMountainPeak(canvas, rect, minDim, p, pal)
            Motif.SEED_TO_TREE -> drawSeedToTree(canvas, rect, minDim, p, pal)
            Motif.RADAR_SCAN -> drawRadarScan(canvas, rect, minDim, p, pal)
            Motif.DOMINO_CHAIN -> drawDominoChain(canvas, rect, minDim, p, pal)
            Motif.LOCKED_PADLOCK -> drawLockedPadlock(canvas, rect, minDim, p, pal)
            Motif.BRIDGE_CROSS -> drawBridgeCross(canvas, rect, minDim, p, pal)
            Motif.CANDLE_HOPE -> drawCandleHope(canvas, rect, minDim, p, pal)
            Motif.SPEED_GAUGE -> drawSpeedGauge(canvas, rect, minDim, p, pal)
            Motif.WORLD_NETWORK -> drawWorldNetwork(canvas, rect, minDim, p, pal)
            Motif.PUZZLE_FIT -> drawPuzzleFit(canvas, rect, minDim, p, pal)
            Motif.METEOR_IMPACT -> drawMeteorImpact(canvas, rect, minDim, p, pal)
        }
    }

    private fun drawTargetBullseye(canvas: Canvas, r: RectF, minDim: Float, p: Float, pal: Palette) {
        val cx = r.centerX()
        val cy = r.centerY()
        val maxR = min(r.width(), r.height()) * 0.36f
        val hit = easeOutCubic(((p - 0.12f) / 0.32f).coerceIn(0f, 1f))
        val shock = ((p - 0.44f) / 0.40f).coerceIn(0f, 1f)

        // Concentric target rings
        val ringColors = intArrayOf(pal.darkFill, pal.softStroke, pal.darkFill, pal.secondary, pal.primary)
        for (i in 0 until 5) {
            val rad = maxR * (1f - i * 0.19f)
            canvas.drawCircle(cx, cy, rad, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ringColors[i] })
        }
        // Impact shockwave ring after arrow lands
        if (shock > 0f && shock < 1f) {
            canvas.drawCircle(
                cx, cy, maxR * (0.25f + shock * 0.95f),
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = maxOf(3f, minDim * 0.008f)
                    color = withAlpha(pal.accent, ((1f - shock) * 230).toInt())
                },
            )
        }
        // Flying arrow sliding into center
        val dist = (1f - hit) * r.width() * 0.44f
        val ax = cx + dist * 0.78f
        val ay = cy - dist * 0.62f
        val tailX = ax + maxR * 0.92f
        val tailY = ay - maxR * 0.72f
        canvas.drawLine(
            tailX, tailY, ax, ay,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE; strokeWidth = maxOf(5f, minDim * 0.013f); strokeCap = Paint.Cap.ROUND
            },
        )
        // Arrow fletching feathers
        val fP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pal.secondary; strokeWidth = maxOf(4f, minDim * 0.011f); strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(tailX, tailY, tailX - minDim * 0.015f, tailY - minDim * 0.055f, fP)
        canvas.drawLine(tailX, tailY, tailX + minDim * 0.055f, tailY + minDim * 0.012f, fP)
        // Glowing center pinpoint
        canvas.drawCircle(cx, cy, maxR * 0.09f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
    }

    private fun drawRocketLaunch(canvas: Canvas, r: RectF, minDim: Float, p: Float, pal: Palette) {
        val cx = r.centerX()
        val lift = easeOutCubic((p / 0.85f).coerceIn(0f, 1f)) * r.height() * 0.40f
        val ry = r.bottom - r.height() * 0.28f - lift
        val rw = min(r.width(), r.height()) * 0.16f
        val rh = rw * 2.1f

        // Moving background speed streaks
        val streakP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(pal.softStroke, 110); strokeWidth = maxOf(2f, minDim * 0.004f); strokeCap = Paint.Cap.ROUND
        }
        for (i in 0 until 8) {
            val sx = r.left + r.width() * (0.10f + i * 0.115f)
            val sy = r.top + r.height() * (((p * 1.9f + i * 0.23f) % 0.88f) + 0.06f)
            canvas.drawLine(sx, sy, sx, sy + minDim * 0.075f, streakP)
        }
        // Smoke clouds puffing near launchpad
        val smokeP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(pal.softStroke, 65) }
        val puffGrow = (0.6f + 0.8f * p)
        canvas.drawCircle(cx - rw * 1.1f, r.bottom - r.height() * 0.14f, rw * 0.72f * puffGrow, smokeP)
        canvas.drawCircle(cx + rw * 1.1f, r.bottom - r.height() * 0.14f, rw * 0.68f * puffGrow, smokeP)
        canvas.drawCircle(cx, r.bottom - r.height() * 0.12f, rw * 0.90f * puffGrow, smokeP)

        // Flickering rocket exhaust flame
        val flicker = 0.85f + 0.28f * sin(p * PI * 14.0).toFloat()
        val flame = Path().apply {
            moveTo(cx - rw * 0.34f, ry + rh * 0.44f)
            lineTo(cx, ry + rh * (0.44f + 0.52f * flicker))
            lineTo(cx + rw * 0.34f, ry + rh * 0.44f)
            close()
        }
        canvas.drawPath(
            flame,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, ry + rh * 0.44f, 0f, ry + rh * 1.1f,
                    intArrayOf(Color.WHITE, pal.primary, pal.secondary),
                    null, Shader.TileMode.CLAMP,
                )
            },
        )
        // Fins
        val finP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.secondary }
        val lFin = Path().apply {
            moveTo(cx - rw * 0.46f, ry + rh * 0.14f)
            lineTo(cx - rw * 0.98f, ry + rh * 0.48f)
            lineTo(cx - rw * 0.40f, ry + rh * 0.42f)
            close()
        }
        val rFin = Path().apply {
            moveTo(cx + rw * 0.46f, ry + rh * 0.14f)
            lineTo(cx + rw * 0.98f, ry + rh * 0.48f)
            lineTo(cx + rw * 0.40f, ry + rh * 0.42f)
            close()
        }
        canvas.drawPath(lFin, finP)
        canvas.drawPath(rFin, finP)

        // Fuselage body & nose cone
        canvas.drawOval(RectF(cx - rw * 0.52f, ry - rh * 0.52f, cx + rw * 0.52f, ry + rh * 0.52f), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        canvas.drawArc(RectF(cx - rw * 0.52f, ry - rh * 0.52f, cx + rw * 0.52f, ry - rh * 0.04f), 180f, 180f, true, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.secondary })
        // Glowing porthole window
        canvas.drawCircle(cx, ry - rh * 0.04f, rw * 0.24f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.darkFill })
        canvas.drawCircle(cx, ry - rh * 0.04f, rw * 0.17f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.primary })
    }

    private fun drawVolcanoErupt(canvas: Canvas, r: RectF, minDim: Float, p: Float, pal: Palette) {
        val cx = r.centerX()
        val floorY = r.bottom - r.height() * 0.12f
        val peakY = r.centerY() + r.height() * 0.02f

        // Overhead magma glow
        val pulse = 0.78f + 0.22f * sin(p * PI * 8.0).toFloat()
        canvas.drawCircle(
            cx, peakY, minDim * 0.26f * pulse,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    cx, peakY, minDim * 0.26f * pulse,
                    intArrayOf(withAlpha(pal.secondary, 175), Color.TRANSPARENT),
                    null, Shader.TileMode.CLAMP,
                )
            },
        )
        // Erupting magma arcs & flying lava droplets
        for (i in 0 until 10) {
            val t = ((p * 1.4f + i * 0.13f) % 1f)
            val spread = (i - 4.5f) * r.width() * 0.08f
            val ex = cx + spread * t
            val ey = peakY - sin(t * PI).toFloat() * r.height() * (0.28f + (i % 3) * 0.09f)
            val alpha = ((1f - t) * 255).toInt()
            canvas.drawCircle(ex, ey, minDim * (0.015f + (i % 2) * 0.008f), Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = withAlpha(if (i % 2 == 0) pal.primary else pal.secondary, alpha)
            })
        }
        // Dark volcano cone
        val cone = Path().apply {
            moveTo(cx - r.width() * 0.42f, floorY)
            lineTo(cx - r.width() * 0.12f, peakY)
            lineTo(cx + r.width() * 0.12f, peakY)
            lineTo(cx + r.width() * 0.42f, floorY)
            close()
        }
        canvas.drawPath(cone, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.darkFill })
        canvas.drawPath(cone, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = maxOf(3f, minDim * 0.008f); color = pal.secondary
        })
        // Glowing lava stream down center
        val lava = Path().apply {
            moveTo(cx - r.width() * 0.08f, peakY)
            lineTo(cx + r.width() * 0.08f, peakY)
            lineTo(cx + r.width() * 0.03f, peakY + r.height() * 0.14f)
            lineTo(cx + r.width() * 0.07f, floorY - r.height() * 0.08f)
            lineTo(cx - r.width() * 0.04f, peakY + r.height() * 0.18f)
            close()
        }
        canvas.drawPath(lava, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.primary })
    }

    private fun drawHeartPulse(canvas: Canvas, r: RectF, minDim: Float, p: Float, pal: Palette) {
        val cx = r.centerX()
        val cy = r.centerY() - r.height() * 0.08f
        val beat = 1f + 0.12f * abs(sin(p * PI * 4.0)).toFloat()
        val s = min(r.width(), r.height()) * 0.28f * beat

        // Pulsing aura behind heart
        canvas.drawCircle(
            cx, cy, s * 1.45f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    cx, cy, s * 1.45f,
                    intArrayOf(withAlpha(pal.secondary, 130), Color.TRANSPARENT),
                    null, Shader.TileMode.CLAMP,
                )
            },
        )
        // Smooth geometric heart
        val heart = Path().apply {
            moveTo(cx, cy + s * 0.85f)
            cubicTo(cx - s * 1.35f, cy + s * 0.05f, cx - s * 1.05f, cy - s * 1.05f, cx, cy - s * 0.28f)
            cubicTo(cx + s * 1.05f, cy - s * 1.05f, cx + s * 1.35f, cy + s * 0.05f, cx, cy + s * 0.85f)
            close()
        }
        canvas.drawPath(heart, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, cy - s, 0f, cy + s,
                intArrayOf(pal.secondary, Color.rgb(122, 16, 26)),
                null, Shader.TileMode.CLAMP,
            )
        })
        // Live ECG waveform across bottom
        val waveY = r.bottom - r.height() * 0.16f
        val leftX = r.left + r.width() * 0.08f
        val rightX = r.right - r.width() * 0.08f
        val ecg = Path()
        val steps = 48
        for (i in 0..steps) {
            val t = i / steps.toFloat()
            val x = leftX + (rightX - leftX) * t
            val phase = (t - p) % 1f
            val local = if (phase < 0f) phase + 1f else phase
            val dy = when {
                local in 0.45f..0.49f -> -minDim * 0.09f
                local in 0.49f..0.53f -> minDim * 0.07f
                local in 0.53f..0.56f -> -minDim * 0.03f
                else -> 0f
            }
            if (i == 0) ecg.moveTo(x, waveY + dy) else ecg.lineTo(x, waveY + dy)
        }
        canvas.drawPath(ecg, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = maxOf(4f, minDim * 0.009f); color = pal.accent; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        })
    }

    private fun drawDiamondPressure(canvas: Canvas, r: RectF, minDim: Float, p: Float, pal: Palette) {
        val cx = r.centerX()
        val cy = r.centerY()
        val w = min(r.width(), r.height()) * 0.48f
        val h = w * 0.92f
        val bob = sin(p * PI * 2.0).toFloat() * minDim * 0.025f

        canvas.drawCircle(
            cx, cy + bob, w * 0.95f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    cx, cy + bob, w * 0.95f,
                    intArrayOf(withAlpha(pal.accent, 115), Color.TRANSPARENT),
                    null, Shader.TileMode.CLAMP,
                )
            },
        )
        val topY = cy - h * 0.48f + bob
        val midY = cy - h * 0.14f + bob
        val botY = cy + h * 0.54f + bob

        val outline = Path().apply {
            moveTo(cx - w * 0.34f, topY)
            lineTo(cx + w * 0.34f, topY)
            lineTo(cx + w * 0.56f, midY)
            lineTo(cx, botY)
            lineTo(cx - w * 0.56f, midY)
            close()
        }
        canvas.drawPath(outline, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(cx - w * 0.5f, topY, cx + w * 0.5f, botY, intArrayOf(Color.WHITE, pal.primary, pal.secondary), null, Shader.TileMode.CLAMP)
        })
        // Internal crystal facet lines
        val fP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(pal.darkFill, 140); strokeWidth = maxOf(2.5f, minDim * 0.006f) }
        canvas.drawLine(cx - w * 0.56f, midY, cx + w * 0.56f, midY, fP)
        canvas.drawLine(cx - w * 0.34f, topY, cx - w * 0.20f, midY, fP)
        canvas.drawLine(cx + w * 0.34f, topY, cx + w * 0.20f, midY, fP)
        canvas.drawLine(cx - w * 0.20f, midY, cx, botY, fP)
        canvas.drawLine(cx + w * 0.20f, midY, cx, botY, fP)

        // Orbiting sparkles
        for (i in 0 until 4) {
            val a = i * PI / 2.0 + p * 2.2
            val sx = cx + cos(a).toFloat() * w * 0.72f
            val sy = cy + bob + sin(a).toFloat() * h * 0.52f
            val sr = minDim * (0.022f + 0.015f * sin(p * PI * 6.0 + i).toFloat())
            drawStarShape(canvas, sx, sy, sr, Color.WHITE)
        }
    }

    private fun drawIcebergMind(canvas: Canvas, r: RectF, minDim: Float, p: Float, pal: Palette) {
        val cx = r.centerX()
        val waterY = r.top + r.height() * 0.38f

        // Above-water glowing tip
        val tip = Path().apply {
            moveTo(cx - r.width() * 0.14f, waterY)
            lineTo(cx, waterY - r.height() * 0.22f)
            lineTo(cx + r.width() * 0.16f, waterY)
            close()
        }
        canvas.drawPath(tip, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })

        // Submerged ocean tint block
        canvas.drawRect(
            r.left + r.width() * 0.06f, waterY, r.right - r.width() * 0.06f, r.bottom - r.height() * 0.08f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(0f, waterY, 0f, r.bottom, intArrayOf(withAlpha(pal.glowMint, 75), withAlpha(pal.darkFill, 200)), null, Shader.TileMode.CLAMP)
            },
        )
        // Massive hidden underwater iceberg mass
        val base = Path().apply {
            moveTo(cx - r.width() * 0.14f, waterY)
            lineTo(cx - r.width() * 0.34f, waterY + r.height() * 0.18f)
            lineTo(cx - r.width() * 0.22f, r.bottom - r.height() * 0.12f)
            lineTo(cx + r.width() * 0.06f, r.bottom - r.height() * 0.10f)
            lineTo(cx + r.width() * 0.34f, waterY + r.height() * 0.24f)
            lineTo(cx + r.width() * 0.16f, waterY)
            close()
        }
        canvas.drawPath(base, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(pal.softStroke, 195) })
        canvas.drawPath(base, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = maxOf(3f, minDim * 0.007f); color = pal.primary
        })
        // Rippling surface wave line
        val wave = Path()
        for (i in 0..24) {
            val t = i / 24f
            val wx = r.left + r.width() * (0.06f + 0.88f * t)
            val wy = waterY + sin(t * PI * 4.0 + p * PI * 4.0).toFloat() * minDim * 0.012f
            if (i == 0) wave.moveTo(wx, wy) else wave.lineTo(wx, wy)
        }
        canvas.drawPath(wave, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = maxOf(4f, minDim * 0.009f); color = pal.primary
        })
    }

    private fun drawTrophyPodium(canvas: Canvas, r: RectF, minDim: Float, p: Float, pal: Palette) {
        val cx = r.centerX()
        val floorY = r.bottom - r.height() * 0.12f
        val rise = easeOutCubic((p / 0.45f).coerceIn(0f, 1f))
        val podW = r.width() * 0.20f

        // Tiered 2 - 1 - 3 podium blocks
        val heights = listOf(0.18f, 0.28f, 0.13f)
        val labels = listOf("2", "1", "3")
        val xs = listOf(cx - podW * 1.05f, cx, cx + podW * 1.05f)
        for (i in 0..2) {
            val bh = r.height() * heights[i] * rise
            val box = RectF(xs[i] - podW * 0.46f, floorY - bh, xs[i] + podW * 0.46f, floorY)
            canvas.drawRoundRect(box, 10f, 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (i == 1) pal.primary else pal.darkFill
            })
            canvas.drawRoundRect(box, 10f, 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = maxOf(3f, minDim * 0.007f); color = pal.primary
            })
            if (bh > minDim * 0.08f) {
                canvas.drawText(labels[i], xs[i], box.centerY() + minDim * 0.025f, TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (i == 1) pal.darkFill else Color.WHITE; textSize = minDim * 0.07f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); textAlign = Paint.Align.CENTER
                })
            }
        }
        // Golden trophy cup perched above #1 block
        val cupBaseY = floorY - r.height() * 0.28f * rise
        val cupR = minDim * 0.105f
        canvas.drawRect(cx - cupR * 0.4f, cupBaseY - cupR * 0.26f, cx + cupR * 0.4f, cupBaseY, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.accent })
        canvas.drawRect(cx - cupR * 0.14f, cupBaseY - cupR * 0.65f, cx + cupR * 0.14f, cupBaseY - cupR * 0.26f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.primary })
        canvas.drawArc(
            RectF(cx - cupR, cupBaseY - cupR * 1.95f, cx + cupR, cupBaseY - cupR * 0.55f),
            0f, 180f, true, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.accent },
        )
        // Falling celebratory confetti sparkles
        for (i in 0 until 8) {
            val sx = r.left + r.width() * (0.14f + i * 0.105f)
            val sy = r.top + r.height() * (((p * 1.1f + i * 0.17f) % 0.65f) + 0.06f)
            canvas.drawCircle(sx, sy, minDim * 0.014f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (i % 2 == 0) pal.primary else Color.WHITE })
        }
    }

    private fun drawMegaphoneVoice(canvas: Canvas, r: RectF, minDim: Float, p: Float, pal: Palette) {
        val cx = r.centerX() - r.width() * 0.08f
        val cy = r.centerY()
        val s = min(r.width(), r.height()) * 0.28f

        // Megaphone cone body
        val cone = Path().apply {
            moveTo(cx - s * 0.65f, cy - s * 0.22f)
            lineTo(cx + s * 0.48f, cy - s * 0.72f)
            lineTo(cx + s * 0.48f, cy + s * 0.72f)
            lineTo(cx - s * 0.65f, cy + s * 0.22f)
            close()
        }
        canvas.drawPath(cone, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.primary })
        canvas.drawRoundRect(
            RectF(cx - s * 0.52f, cy + s * 0.18f, cx - s * 0.28f, cy + s * 0.78f),
            12f, 12f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.secondary },
        )
        // Animated expanding soundwave arcs radiating outward
        val arcP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = maxOf(4f, minDim * 0.011f); strokeCap = Paint.Cap.ROUND
        }
        for (i in 0 until 3) {
            val phase = (p * 1.5f + i * 0.33f) % 1f
            val rad = s * (0.35f + phase * 1.15f)
            arcP.color = withAlpha(Color.WHITE, ((1f - phase) * 235).toInt())
            canvas.drawArc(RectF(cx + s * 0.45f - rad, cy - rad, cx + s * 0.45f + rad, cy + rad), -45f, 90f, false, arcP)
        }
    }

    private fun drawLightbulbIdea(canvas: Canvas, r: RectF, minDim: Float, p: Float, pal: Palette) {
        val cx = r.centerX()
        val cy = r.centerY() - r.height() * 0.04f
        val rad = min(r.width(), r.height()) * 0.24f
        val glow = 0.6f + 0.4f * sin(p * PI * 4.0).toFloat()

        // Radiating golden rays
        val rayP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(pal.accent, (220 * glow).toInt()); strokeWidth = maxOf(4f, minDim * 0.010f); strokeCap = Paint.Cap.ROUND
        }
        for (i in 0 until 8) {
            val a = (-135.0 + i * 38.5) * PI / 180.0
            val r0 = rad * 1.25f
            val r1 = rad * (1.58f + 0.16f * glow)
            canvas.drawLine(cx + cos(a).toFloat() * r0, cy + sin(a).toFloat() * r0, cx + cos(a).toFloat() * r1, cy + sin(a).toFloat() * r1, rayP)
        }
        // Soft aura
        canvas.drawCircle(cx, cy, rad * 1.75f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(cx, cy, rad * 1.75f, intArrayOf(withAlpha(pal.primary, (150 * glow).toInt()), Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
        })
        // Glass bulb + glowing core
        canvas.drawCircle(cx, cy, rad, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.accent })
        canvas.drawRect(cx - rad * 0.44f, cy + rad * 0.72f, cx + rad * 0.44f, cy + rad * 1.24f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.darkFill })
        canvas.drawRect(cx - rad * 0.44f, cy + rad * 0.78f, cx + rad * 0.44f, cy + rad * 0.90f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.softStroke })
        canvas.drawRect(cx - rad * 0.44f, cy + rad * 1.00f, cx + rad * 0.44f, cy + rad * 1.12f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.softStroke })
        // Inner bright filament spark
        drawStarShape(canvas, cx, cy, rad * 0.36f, Color.WHITE)
    }

    private fun drawMountainPeak(canvas: Canvas, r: RectF, minDim: Float, p: Float, pal: Palette) {
        val floorY = r.bottom - r.height() * 0.10f
        val peakX = r.centerX() + r.width() * 0.04f
        val peakY = r.top + r.height() * 0.22f

        // Background mountain range
        val back = Path().apply {
            moveTo(r.left + r.width() * 0.04f, floorY)
            lineTo(r.left + r.width() * 0.28f, r.top + r.height() * 0.42f)
            lineTo(r.left + r.width() * 0.54f, floorY)
            close()
        }
        canvas.drawPath(back, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(pal.darkFill, 175) })

        // Main hero mountain
        val main = Path().apply {
            moveTo(r.left + r.width() * 0.16f, floorY)
            lineTo(peakX, peakY)
            lineTo(r.right - r.width() * 0.06f, floorY)
            close()
        }
        canvas.drawPath(main, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, peakY, 0f, floorY, intArrayOf(pal.primary, pal.darkFill), null, Shader.TileMode.CLAMP)
        })
        // Snow cap highlight
        val cap = Path().apply {
            moveTo(peakX, peakY)
            lineTo(peakX - r.width() * 0.09f, peakY + r.height() * 0.18f)
            lineTo(peakX, peakY + r.height() * 0.13f)
            lineTo(peakX + r.width() * 0.10f, peakY + r.height() * 0.18f)
            close()
        }
        canvas.drawPath(cap, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })

        // Waving summit flag
        val poleTop = peakY - minDim * 0.14f
        canvas.drawLine(peakX, peakY, peakX, poleTop, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; strokeWidth = maxOf(4f, minDim * 0.009f) })
        val flutter = sin(p * PI * 6.0).toFloat() * minDim * 0.014f
        val flag = Path().apply {
            moveTo(peakX, poleTop)
            lineTo(peakX + minDim * 0.13f, poleTop + minDim * 0.03f + flutter)
            lineTo(peakX, poleTop + minDim * 0.075f)
            close()
        }
        canvas.drawPath(flag, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.secondary })
    }

    private fun drawSeedToTree(canvas: Canvas, r: RectF, minDim: Float, p: Float, pal: Palette) {
        val cx = r.centerX()
        val floorY = r.bottom - r.height() * 0.14f
        val grow = easeOutCubic((p / 0.72f).coerceIn(0f, 1f))

        // Ground mound
        canvas.drawOval(RectF(cx - r.width() * 0.28f, floorY - minDim * 0.025f, cx + r.width() * 0.28f, floorY + minDim * 0.045f), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.darkFill })
        // Growing trunk & branches
        val trunkH = r.height() * 0.44f * grow
        val topY = floorY - trunkH
        canvas.drawLine(cx, floorY, cx, topY, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pal.primary; strokeWidth = maxOf(6f, minDim * 0.018f); strokeCap = Paint.Cap.ROUND
        })
        if (grow > 0.35f) {
            val br = ((grow - 0.35f) / 0.65f).coerceIn(0f, 1f)
            val bP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.primary; strokeWidth = maxOf(4f, minDim * 0.011f); strokeCap = Paint.Cap.ROUND }
            canvas.drawLine(cx, topY + trunkH * 0.35f, cx - r.width() * 0.18f * br, topY + trunkH * 0.05f, bP)
            canvas.drawLine(cx, topY + trunkH * 0.35f, cx + r.width() * 0.18f * br, topY + trunkH * 0.05f, bP)
        }
        // Blooming golden canopy clusters
        if (grow > 0.22f) {
            val cr = minDim * 0.11f * grow
            canvas.drawCircle(cx, topY - cr * 0.2f, cr, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.glowMint })
            canvas.drawCircle(cx - cr * 0.9f, topY + cr * 0.35f, cr * 0.72f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.primary })
            canvas.drawCircle(cx + cr * 0.9f, topY + cr * 0.35f, cr * 0.72f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.accent })
        }
    }

    private fun drawRadarScan(canvas: Canvas, r: RectF, minDim: Float, p: Float, pal: Palette) {
        val cx = r.centerX()
        val cy = r.centerY()
        val rad = min(r.width(), r.height()) * 0.36f

        canvas.drawCircle(cx, cy, rad, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.darkFill })
        val gridP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = maxOf(2f, minDim * 0.004f); color = withAlpha(pal.glowMint, 125) }
        for (i in 1..3) { canvas.drawCircle(cx, cy, rad * (i / 3f), gridP) }
        canvas.drawLine(cx - rad, cy, cx + rad, cy, gridP)
        canvas.drawLine(cx, cy - rad, cx, cy + rad, gridP)

        // Rotating radar sweep wedge
        val deg = p * 360f
        canvas.drawArc(
            RectF(cx - rad, cy - rad, cx + rad, cy + rad),
            deg - 42f, 42f, true,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(pal.glowMint, 105) },
        )
        // Detected target blips pulsing
        val blips = listOf(-0.36f to -0.26f, 0.42f to -0.18f, -0.18f to 0.44f)
        blips.forEachIndexed { idx, (bx, by) ->
            val pulse = 0.45f + 0.55f * abs(sin(p * PI * 4.0 + idx * 1.4)).toFloat()
            canvas.drawCircle(cx + bx * rad, cy + by * rad, minDim * 0.022f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = withAlpha(if (idx == 0) pal.secondary else pal.accent, (255 * pulse).toInt())
            })
        }
    }

    private fun drawDominoChain(canvas: Canvas, r: RectF, minDim: Float, p: Float, pal: Palette) {
        val count = 6
        val floorY = r.bottom - r.height() * 0.16f
        val dw = minDim * 0.048f
        val dh = r.height() * 0.36f
        val spacing = (r.width() * 0.72f) / (count - 1)
        val startX = r.centerX() - (spacing * (count - 1)) * 0.5f

        for (i in 0 until count) {
            val x = startX + i * spacing
            val trigger = i * 0.12f
            val fall = easeOutCubic(((p - trigger) / 0.22f).coerceIn(0f, 1f))
            val angle = fall * (if (i == count - 1) 82f else 56f)
            canvas.save()
            canvas.translate(x + dw * 0.5f, floorY)
            canvas.rotate(angle)
            canvas.drawRoundRect(
                RectF(-dw, -dh, 0f, 0f), 8f, 8f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (i == count - 1 && fall > 0.3f) pal.secondary else if (i % 2 == 0) pal.primary else Color.WHITE
                },
            )
            canvas.restore()
        }
        canvas.drawLine(r.left + r.width() * 0.08f, floorY, r.right - r.width() * 0.08f, floorY, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pal.softStroke; strokeWidth = maxOf(3f, minDim * 0.006f)
        })
    }

    private fun drawLockedPadlock(canvas: Canvas, r: RectF, minDim: Float, p: Float, pal: Palette) {
        val cx = r.centerX()
        val cy = r.centerY() + r.height() * 0.06f
        val bw = min(r.width(), r.height()) * 0.42f
        val bh = bw * 0.78f
        val lift = easeOutCubic(((p - 0.35f) / 0.30f).coerceIn(0f, 1f)) * bh * 0.22f

        // Metallic U-shaped shackle lifting smoothly
        val shRect = RectF(cx - bw * 0.29f, cy - bh * 0.96f - lift, cx + bw * 0.29f, cy - bh * 0.12f - lift)
        canvas.drawArc(shRect, 180f, 180f, false, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = maxOf(10f, bw * 0.15f); color = pal.softStroke; strokeCap = Paint.Cap.ROUND
        })
        // Body plate
        val body = RectF(cx - bw * 0.5f, cy - bh * 0.48f, cx + bw * 0.5f, cy + bh * 0.52f)
        canvas.drawRoundRect(body, bw * 0.10f, bw * 0.10f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(body.left, body.top, body.right, body.bottom, intArrayOf(pal.accent, pal.primary), null, Shader.TileMode.CLAMP)
        })
        // Keyhole silhouette
        canvas.drawCircle(cx, body.centerY() - bh * 0.06f, bw * 0.11f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.darkFill })
        canvas.drawRect(cx - bw * 0.055f, body.centerY() - bh * 0.02f, cx + bw * 0.055f, body.centerY() + bh * 0.22f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.darkFill })
    }

    private fun drawBridgeCross(canvas: Canvas, r: RectF, minDim: Float, p: Float, pal: Palette) {
        val deckY = r.centerY() + r.height() * 0.08f
        val leftX = r.left + r.width() * 0.08f
        val rightX = r.right - r.width() * 0.08f

        // Twin suspension towers
        val t1 = leftX + (rightX - leftX) * 0.25f
        val t2 = leftX + (rightX - leftX) * 0.75f
        val tTop = r.top + r.height() * 0.22f
        val tP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.primary; strokeWidth = maxOf(6f, minDim * 0.016f) }
        canvas.drawLine(t1, tTop, t1, deckY + r.height() * 0.22f, tP)
        canvas.drawLine(t2, tTop, t2, deckY + r.height() * 0.22f, tP)

        // Sweeping suspension cable curve
        val cable = Path().apply {
            moveTo(leftX, deckY)
            quadTo(t1, tTop, r.centerX(), deckY - r.height() * 0.06f)
            moveTo(r.centerX(), deckY - r.height() * 0.06f)
            quadTo(t2, tTop, rightX, deckY)
        }
        canvas.drawPath(cable, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = maxOf(3f, minDim * 0.008f); color = pal.softStroke
        })
        // Bridge deck
        canvas.drawLine(leftX, deckY, rightX, deckY, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; strokeWidth = maxOf(6f, minDim * 0.014f); strokeCap = Paint.Cap.ROUND
        })
        // Moving golden light traveler crossing the bridge
        val tx = leftX + (rightX - leftX) * p
        canvas.drawCircle(tx, deckY - minDim * 0.025f, minDim * 0.036f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.accent })
        canvas.drawCircle(tx, deckY - minDim * 0.025f, minDim * 0.088f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(tx, deckY - minDim * 0.025f, minDim * 0.088f, intArrayOf(withAlpha(pal.primary, 165), Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
        })
    }

    private fun drawCandleHope(canvas: Canvas, r: RectF, minDim: Float, p: Float, pal: Palette) {
        val cx = r.centerX()
        val floorY = r.bottom - r.height() * 0.12f
        val cw = minDim * 0.12f
        val ch = r.height() * 0.38f
        val topY = floorY - ch
        val sway = sin(p * PI * 6.0).toFloat() * minDim * 0.018f

        // Warm radial halo filling the dark scene
        canvas.drawCircle(cx, topY - minDim * 0.08f, min(r.width(), r.height()) * 0.44f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx, topY - minDim * 0.08f, min(r.width(), r.height()) * 0.44f,
                intArrayOf(withAlpha(pal.primary, 155), Color.TRANSPARENT), null, Shader.TileMode.CLAMP,
            )
        })
        // Wax pillar
        canvas.drawRoundRect(RectF(cx - cw * 0.5f, topY, cx + cw * 0.5f, floorY), 10f, 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.accent })
        // Animated teardrop flame
        val fTipY = topY - minDim * 0.18f
        val outer = Path().apply {
            moveTo(cx, topY - minDim * 0.01f)
            quadTo(cx - minDim * 0.068f, topY - minDim * 0.08f, cx + sway, fTipY)
            quadTo(cx + minDim * 0.068f, topY - minDim * 0.08f, cx, topY - minDim * 0.01f)
            close()
        }
        canvas.drawPath(outer, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.secondary })
        val inner = Path().apply {
            moveTo(cx, topY - minDim * 0.02f)
            quadTo(cx - minDim * 0.032f, topY - minDim * 0.06f, cx + sway * 0.6f, topY - minDim * 0.12f)
            quadTo(cx + minDim * 0.032f, topY - minDim * 0.06f, cx, topY - minDim * 0.02f)
            close()
        }
        canvas.drawPath(inner, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
    }

    private fun drawSpeedGauge(canvas: Canvas, r: RectF, minDim: Float, p: Float, pal: Palette) {
        val cx = r.centerX()
        val cy = r.bottom - r.height() * 0.22f
        val rad = min(r.width() * 0.40f, r.height() * 0.54f)
        val arcRect = RectF(cx - rad, cy - rad, cx + rad, cy + rad)
        val strokeW = maxOf(10f, minDim * 0.038f)

        val gaugeP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; this.strokeWidth = strokeW; strokeCap = Paint.Cap.ROUND }
        gaugeP.color = pal.glowMint
        canvas.drawArc(arcRect, 180f, 65f, false, gaugeP)
        gaugeP.color = pal.primary
        canvas.drawArc(arcRect, 245f, 60f, false, gaugeP)
        gaugeP.color = pal.secondary
        canvas.drawArc(arcRect, 305f, 55f, false, gaugeP)

        // Sweeping speedometer needle climbing smoothly
        val sweep = easeOutCubic((p / 0.85f).coerceIn(0f, 1f))
        val angleDeg = 180.0 + sweep * 165.0
        val radA = angleDeg * PI / 180.0
        canvas.drawLine(
            cx, cy, cx + cos(radA).toFloat() * rad * 0.82f, cy + sin(radA).toFloat() * rad * 0.82f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; strokeWidth = maxOf(6f, minDim * 0.014f); strokeCap = Paint.Cap.ROUND },
        )
        canvas.drawCircle(cx, cy, minDim * 0.042f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.primary })
    }

    private fun drawWorldNetwork(canvas: Canvas, r: RectF, minDim: Float, p: Float, pal: Palette) {
        val cx = r.centerX()
        val cy = r.centerY()
        val rad = min(r.width(), r.height()) * 0.34f

        canvas.drawCircle(cx, cy, rad, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.darkFill })
        val wireP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = maxOf(2.5f, minDim * 0.006f); color = withAlpha(pal.softStroke, 170) }
        canvas.drawCircle(cx, cy, rad, wireP)
        canvas.drawOval(RectF(cx - rad * 0.48f, cy - rad, cx + rad * 0.48f, cy + rad), wireP)
        canvas.drawLine(cx - rad, cy, cx + rad, cy, wireP)
        canvas.drawLine(cx - rad * 0.86f, cy - rad * 0.46f, cx + rad * 0.86f, cy - rad * 0.46f, wireP)
        canvas.drawLine(cx - rad * 0.86f, cy + rad * 0.46f, cx + rad * 0.86f, cy + rad * 0.46f, wireP)

        // Pulsing connected global hubs
        val nodes = (0 until 5).map { i ->
            val a = i * (2 * PI / 5.0) + p * 1.1
            (cx + cos(a).toFloat() * rad * 0.72f) to (cy + sin(a).toFloat() * rad * 0.56f)
        }
        val linkP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.primary; strokeWidth = maxOf(2.5f, minDim * 0.005f) }
        for (i in nodes.indices) {
            val next = nodes[(i + 1) % nodes.size]
            canvas.drawLine(nodes[i].first, nodes[i].second, next.first, next.second, linkP)
        }
        nodes.forEach { (nx, ny) ->
            canvas.drawCircle(nx, ny, minDim * 0.024f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.accent })
        }
    }

    private fun drawPuzzleFit(canvas: Canvas, r: RectF, minDim: Float, p: Float, pal: Palette) {
        val cx = r.centerX()
        val cy = r.centerY()
        val s = min(r.width(), r.height()) * 0.25f
        val snap = easeOutCubic(((p - 0.14f) / 0.46f).coerceIn(0f, 1f))
        val gap = (1f - snap) * r.width() * 0.18f

        // Left puzzle piece
        val lp = RectF(cx - s * 1.02f - gap, cy - s * 0.5f, cx - gap, cy + s * 0.5f)
        canvas.drawRoundRect(lp, 16f, 16f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.primary })
        canvas.drawCircle(lp.right, lp.centerY(), s * 0.20f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.primary })

        // Right interlocking puzzle piece
        val rp = RectF(cx + gap, cy - s * 0.5f, cx + s * 1.02f + gap, cy + s * 0.5f)
        canvas.drawRoundRect(rp, 16f, 16f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.glowMint })
        canvas.drawCircle(rp.left, rp.centerY(), s * 0.20f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (snap > 0.90f) pal.primary else pal.darkFill
        })

        // Completion sparkle ring once pieces lock
        if (snap > 0.85f) {
            canvas.drawCircle(cx, cy, s * 0.65f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = maxOf(4f, minDim * 0.01f); color = Color.WHITE
            })
        }
    }

    private fun drawMeteorImpact(canvas: Canvas, r: RectF, minDim: Float, p: Float, pal: Palette) {
        val fall = (p / 0.62f).coerceIn(0f, 1f)
        val startX = r.left + r.width() * 0.16f
        val startY = r.top + r.height() * 0.12f
        val endX = r.centerX() + r.width() * 0.12f
        val endY = r.bottom - r.height() * 0.20f
        val mx = startX + (endX - startX) * fall
        val my = startY + (endY - startY) * fall

        // Fiery meteor trail
        val trail = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(mx - minDim * 0.24f, my - minDim * 0.24f, mx, my, intArrayOf(Color.TRANSPARENT, pal.secondary, pal.accent), null, Shader.TileMode.CLAMP)
            strokeWidth = maxOf(10f, minDim * 0.044f); strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(mx - minDim * 0.24f, my - minDim * 0.24f, mx, my, trail)
        canvas.drawCircle(mx, my, minDim * 0.048f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })

        // Expanding ground shockwave on impact
        if (p > 0.56f) {
            val blast = ((p - 0.56f) / 0.44f).coerceIn(0f, 1f)
            canvas.drawOval(
                RectF(endX - blast * r.width() * 0.36f, endY - blast * minDim * 0.08f, endX + blast * r.width() * 0.36f, endY + blast * minDim * 0.08f),
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE; strokeWidth = maxOf(4f, minDim * 0.012f); color = withAlpha(pal.accent, ((1f - blast) * 255).toInt())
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

    private fun anyIn(text: String, vararg keys: String): Boolean = keys.any { it in text }

    private fun easeOutCubic(x: Float): Float {
        val inv = 1f - x.coerceIn(0f, 1f)
        return 1f - inv * inv * inv
    }

    private fun withAlpha(color: Int, alpha: Int): Int {
        return Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
    }
}
