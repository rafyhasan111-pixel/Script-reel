package com.example.data.media

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.example.data.model.MotionTemplate
import com.example.data.model.SceneItem
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Procedural 2D Animation & Motion Graphics Studio Engine (Remotion / explainer style).
 * Renders crisp vector-like charts, animated stats, timelines, concept mind maps,
 * split comparisons, and layered 2D animated character stages directly on Canvas
 * for both real-time preview and exported MP4 videos.
 */
object StudioAnimationEngine {

    fun isProMotionTemplate(template: MotionTemplate): Boolean = template in listOf(
        MotionTemplate.ANIMATED_INFOGRAPHIC,
        MotionTemplate.TIMELINE_REVEAL,
        MotionTemplate.CHARACTER_SILHOUETTE,
        MotionTemplate.MIND_MAP_NODES,
        MotionTemplate.SPLIT_COMPARISON,
    ) || Studio3DEngine.is3DTemplate(template)

    fun drawTemplate(
        canvas: Canvas,
        w: Float,
        h: Float,
        scene: SceneItem,
        accent: Int,
        secondary: Int,
        p: Float,
        sceneNumber: Int,
        totalScenes: Int,
        drawSubtitle: (String) -> Unit,
    ) {
        when (scene.motionTemplate) {
            MotionTemplate.ANIMATED_INFOGRAPHIC ->
                drawAnimatedInfographic(canvas, w, h, scene, accent, secondary, p, drawSubtitle)

            MotionTemplate.TIMELINE_REVEAL ->
                drawTimelineReveal(canvas, w, h, scene, accent, secondary, p, sceneNumber, totalScenes, drawSubtitle)

            MotionTemplate.CHARACTER_SILHOUETTE ->
                draw2DAnimatedStage(canvas, w, h, scene, accent, secondary, p, sceneNumber, drawSubtitle)

            MotionTemplate.MIND_MAP_NODES ->
                drawMindMapNodes(canvas, w, h, scene, accent, secondary, p, drawSubtitle)

            MotionTemplate.SPLIT_COMPARISON ->
                drawSplitComparison(canvas, w, h, scene, accent, secondary, p, drawSubtitle)

            else -> Unit
        }
    }

    private fun drawTechGridBackdrop(canvas: Canvas, w: Float, h: Float, accent: Int, p: Float) {
        val step = min(w, h) * 0.085f
        val offset = (p * step * 0.5f) % step
        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(Color.WHITE, 14)
            strokeWidth = maxOf(1f, min(w, h) * 0.0018f)
        }
        var x = offset
        while (x < w) {
            canvas.drawLine(x, 0f, x, h, gridPaint)
            x += step
        }
        var y = offset
        while (y < h) {
            canvas.drawLine(0f, y, w, y, gridPaint)
            y += step
        }
        // Subtle corner accent glow
        val glow = RadialGradient(
            w * 0.85f,
            h * 0.14f,
            min(w, h) * 0.65f,
            intArrayOf(withAlpha(accent, 52), Color.TRANSPARENT),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, w, h, Paint().apply { shader = glow })
    }

    // ── 1. Animated Infographic / Radial Stat & Comparison Bars ──
    private fun drawAnimatedInfographic(
        canvas: Canvas,
        w: Float,
        h: Float,
        scene: SceneItem,
        accent: Int,
        secondary: Int,
        p: Float,
        drawSubtitle: (String) -> Unit,
    ) {
        val minDim = min(w, h)
        drawTechGridBackdrop(canvas, w, h, accent, p)

        val ease = easeOutCubic((p / 0.58f).coerceIn(0f, 1f))
        val targetNumber = extractPrimaryNumber(scene.motionHeadline + " " + scene.narrationText)
            ?: ((scene.energyLevel * 9 + 12).coerceIn(25, 98))
        val suffix = if ("%" in scene.motionHeadline || "%" in scene.narrationText) "%" else ""
        val displayedNumber = (targetNumber * ease).toInt().coerceAtLeast(1)

        // Headline at top
        drawCenteredText(
            canvas = canvas,
            text = scene.motionHeadline.trim().ifBlank { "KEY INSIGHT" },
            w = w,
            y = h * 0.13f,
            textSize = minDim * 0.058f,
            color = Color.WHITE,
            bold = true,
            maxLines = 2,
        )

        // Central glowing radial progress ring
        val cx = w * 0.5f
        val cy = h * 0.41f
        val radius = minDim * 0.23f
        val strokeW = minDim * 0.030f
        val ringRect = RectF(cx - radius, cy - radius, cx + radius, cy + radius)

        canvas.drawCircle(
            cx,
            cy,
            radius,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = strokeW
                color = withAlpha(Color.WHITE, 26)
            },
        )
        val pctFraction = if (targetNumber in 1..100) targetNumber / 100f else 0.78f
        val sweep = 360f * pctFraction * ease
        canvas.drawArc(
            ringRect,
            -90f,
            sweep,
            false,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = strokeW
                strokeCap = Paint.Cap.ROUND
                shader = LinearGradient(ringRect.left, ringRect.top, ringRect.right, ringRect.bottom, accent, secondary, Shader.TileMode.CLAMP)
            },
        )

        // Orbiting spark dot on arc tip
        val tipAngle = Math.toRadians((-90f + sweep).toDouble())
        val tipX = cx + (radius * cos(tipAngle)).toFloat()
        val tipY = cy + (radius * sin(tipAngle)).toFloat()
        canvas.drawCircle(tipX, tipY, strokeW * 0.8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })

        // Animated counter inside ring
        val numPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = minDim * 0.135f
            typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("$displayedNumber$suffix", cx, cy + numPaint.textSize * 0.34f, numPaint)

        // Three animated data bars below the ring
        val barAreaW = w * 0.76f
        val barLeft = (w - barAreaW) / 2f
        val barH = minDim * 0.022f
        val labels = listOf("IMPACT", "CLARITY", "RETENTION")
        val targets = listOf(0.88f, 0.74f, (scene.energyLevel / 10f).coerceIn(0.45f, 0.96f))
        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(210, 210, 224, 240)
            textSize = minDim * 0.024f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        labels.forEachIndexed { idx, label ->
            val rowY = h * 0.59f + idx * (minDim * 0.068f)
            val delay = (idx * 0.10f)
            val rowEase = easeOutCubic(((p - delay) / 0.45f).coerceIn(0f, 1f))
            canvas.drawText(label, barLeft, rowY - minDim * 0.012f, labelPaint)
            canvas.drawRoundRect(
                RectF(barLeft, rowY, barLeft + barAreaW, rowY + barH),
                barH / 2f,
                barH / 2f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(Color.WHITE, 26) },
            )
            val fillW = (barAreaW * targets[idx] * rowEase).coerceAtLeast(barH)
            canvas.drawRoundRect(
                RectF(barLeft, rowY, barLeft + fillW, rowY + barH),
                barH / 2f,
                barH / 2f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(barLeft, 0f, barLeft + barAreaW, 0f, accent, secondary, Shader.TileMode.CLAMP)
                },
            )
        }

        drawSubtitle(scene.captionSubtitle)
    }

    // ── 2. Timeline Flow Reveal ──
    private fun drawTimelineReveal(
        canvas: Canvas,
        w: Float,
        h: Float,
        scene: SceneItem,
        accent: Int,
        secondary: Int,
        p: Float,
        sceneNumber: Int,
        totalScenes: Int,
        drawSubtitle: (String) -> Unit,
    ) {
        val minDim = min(w, h)
        drawTechGridBackdrop(canvas, w, h, secondary, p)

        drawCenteredText(
            canvas = canvas,
            text = scene.motionHeadline.trim().ifBlank { "STEP ${sceneNumber + 1}" },
            w = w,
            y = h * 0.125f,
            textSize = minDim * 0.056f,
            color = Color.WHITE,
            bold = true,
            maxLines = 2,
        )

        val spineX = w * 0.19f
        val startY = h * 0.28f
        val endY = h * 0.66f
        val lineEase = easeOutCubic((p / 0.65f).coerceIn(0f, 1f))
        val curY = startY + (endY - startY) * lineEase

        // Background track line
        canvas.drawLine(
            spineX,
            startY,
            spineX,
            endY,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = withAlpha(Color.WHITE, 34)
                strokeWidth = maxOf(3f, minDim * 0.008f)
                pathEffect = DashPathEffect(floatArrayOf(12f, 10f), 0f)
            },
        )
        // Animated active spine
        canvas.drawLine(
            spineX,
            startY,
            spineX,
            curY,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(0f, startY, 0f, endY, accent, secondary, Shader.TileMode.CLAMP)
                strokeWidth = maxOf(4f, minDim * 0.011f)
                strokeCap = Paint.Cap.ROUND
            },
        )

        val words = scene.narrationText.trim()
            .split(Regex("[,.;।!?]+"))
            .map { it.trim() }
            .filter { it.length > 3 }
        val stepItems = listOf(
            words.getOrNull(0) ?: scene.motionHeadline.ifBlank { "Context & Setup" },
            words.getOrNull(1) ?: scene.visualReason.ifBlank { "Key Insight" },
            words.getOrNull(2) ?: "Next Action • Scene ${sceneNumber + 1}/$totalScenes",
        )

        stepItems.forEachIndexed { idx, text ->
            val nodeY = startY + (endY - startY) * (idx / 2f)
            val trigger = idx * 0.22f
            val localEase = easeOutCubic(((p - trigger) / 0.35f).coerceIn(0f, 1f))
            if (localEase <= 0.01f) return@forEachIndexed

            // Glowing node
            val nodeR = minDim * 0.030f * (0.6f + 0.4f * localEase)
            canvas.drawCircle(
                spineX,
                nodeY,
                nodeR * 1.45f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(accent, (65 * localEase).toInt()) },
            )
            canvas.drawCircle(
                spineX,
                nodeY,
                nodeR,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (idx == 1) secondary else accent },
            )
            val badgePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = minDim * 0.025f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("0${idx + 1}", spineX, nodeY + badgePaint.textSize * 0.35f, badgePaint)

            // Slide-in milestone card
            val slideX = (1f - localEase) * w * 0.14f
            val cardLeft = spineX + minDim * 0.085f + slideX
            val cardRight = w * 0.90f + slideX
            val cardH = minDim * 0.105f
            val cardRect = RectF(cardLeft, nodeY - cardH / 2f, cardRight, nodeY + cardH / 2f)
            canvas.drawRoundRect(
                cardRect,
                minDim * 0.024f,
                minDim * 0.024f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((190 * localEase).toInt(), 14, 22, 38)
                },
            )
            canvas.drawRoundRect(
                cardRect,
                minDim * 0.024f,
                minDim * 0.024f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = maxOf(1.5f, minDim * 0.003f)
                    color = withAlpha(if (idx == 1) secondary else accent, (150 * localEase).toInt())
                },
            )

            val cardTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb((245 * localEase).toInt(), 245, 248, 255)
                textSize = minDim * 0.030f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val maxW = (cardRect.width() - minDim * 0.05f).toInt().coerceAtLeast(60)
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, cardTextPaint, maxW)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setMaxLines(2)
                .build()
            canvas.save()
            canvas.translate(cardRect.left + minDim * 0.025f, cardRect.centerY() - layout.height / 2f)
            layout.draw(canvas)
            canvas.restore()
        }

        drawSubtitle(scene.captionSubtitle)
    }

    // ── 3. Layered 2D Animation Stage (Parallax + Spotlight + Animated Silhouette Character) ──
    private fun draw2DAnimatedStage(
        canvas: Canvas,
        w: Float,
        h: Float,
        scene: SceneItem,
        accent: Int,
        secondary: Int,
        p: Float,
        sceneNumber: Int,
        drawSubtitle: (String) -> Unit,
    ) {
        val minDim = min(w, h)

        // Glowing celestial / studio horizon orb
        val orbX = w * (0.28f + 0.44f * p)
        val orbY = h * 0.30f
        val orbR = minDim * 0.24f
        canvas.drawCircle(
            orbX,
            orbY,
            orbR * 1.45f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    orbX, orbY, orbR * 1.45f,
                    intArrayOf(withAlpha(accent, 145), withAlpha(secondary, 45), Color.TRANSPARENT),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP,
                )
            },
        )
        canvas.drawCircle(
            orbX,
            orbY,
            orbR * 0.56f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(orbX - orbR, orbY - orbR, orbX + orbR, orbY + orbR, Color.WHITE, accent, Shader.TileMode.CLAMP)
            },
        )

        // Animated sweeping spotlight beams
        val beamAngle = sin((p * 2f + sceneNumber * 0.5f) * PI).toFloat() * w * 0.14f
        val beamPath = Path().apply {
            moveTo(w * 0.5f, 0f)
            lineTo(w * 0.12f + beamAngle, h * 0.72f)
            lineTo(w * 0.88f + beamAngle, h * 0.72f)
            close()
        }
        canvas.drawPath(
            beamPath,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, 0f, h * 0.72f,
                    intArrayOf(withAlpha(secondary, 55), Color.TRANSPARENT),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP,
                )
            },
        )

        // Back parallax hill layer
        drawParallaxWave(canvas, w, h, baseY = h * 0.58f, amp = h * 0.045f, phase = p * 1.4f + sceneNumber, color = Color.rgb(16, 26, 48))
        // Mid parallax wave
        drawParallaxWave(canvas, w, h, baseY = h * 0.635f, amp = h * 0.036f, phase = p * 2.1f + 1.2f, color = Color.rgb(10, 16, 30))

        // Stylized animated 2D silhouette character (breathing + subtle gesture sway)
        val charX = w * (0.42f + 0.16f * sin(p * PI).toFloat())
        val bob = sin(p * 4f * PI).toFloat() * minDim * 0.008f
        val groundY = h * 0.65f + bob
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(6, 9, 18)
        }
        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(accent, 190)
            style = Paint.Style.STROKE
            strokeWidth = maxOf(2f, minDim * 0.0045f)
        }

        // Cloak / torso
        val torso = Path().apply {
            moveTo(charX - minDim * 0.09f, groundY)
            quadTo(charX - minDim * 0.065f, groundY - minDim * 0.19f, charX, groundY - minDim * 0.21f)
            quadTo(charX + minDim * 0.065f, groundY - minDim * 0.19f, charX + minDim * 0.09f, groundY)
            close()
        }
        canvas.drawPath(torso, bodyPaint)
        canvas.drawPath(torso, rimPaint)

        // Floating animated head with rim glow
        val headY = groundY - minDim * 0.265f
        val headR = minDim * 0.048f
        canvas.drawCircle(charX, headY, headR, bodyPaint)
        canvas.drawCircle(charX, headY, headR, rimPaint)

        // Flowing animated scarf/energy ribbon trailing behind
        val scarf = Path().apply {
            moveTo(charX, groundY - minDim * 0.195f)
            val wave1 = sin(p * 6f * PI).toFloat() * minDim * 0.032f
            val wave2 = cos(p * 6f * PI).toFloat() * minDim * 0.025f
            cubicTo(
                charX - minDim * 0.10f, groundY - minDim * 0.21f + wave1,
                charX - minDim * 0.19f, groundY - minDim * 0.15f + wave2,
                charX - minDim * 0.26f, groundY - minDim * 0.19f - wave1 * 0.5f,
            )
        }
        canvas.drawPath(
            scarf,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accent
                style = Paint.Style.STROKE
                strokeWidth = minDim * 0.015f
                strokeCap = Paint.Cap.ROUND
            },
        )

        // Foreground ground plate
        canvas.drawRect(0f, h * 0.655f, w, h, Paint().apply { color = Color.rgb(4, 7, 14) })

        // Floating animated firefly/motion sparks
        val sparkPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        for (i in 0 until 16) {
            val ph = (p + i * 0.13f + sceneNumber * 0.07f) % 1f
            val sx = w * (((i * 0.19f + 0.06f) % 0.90f) + 0.03f * sin(ph * 2f * PI).toFloat())
            val sy = h * (0.68f - 0.58f * ph)
            sparkPaint.color = if (i % 2 == 0) withAlpha(accent, 195) else withAlpha(secondary, 175)
            canvas.drawCircle(sx, sy, maxOf(1.8f, minDim * (0.0045f + (i % 3) * 0.002f)), sparkPaint)
        }

        // Bold animated story headline at upper area
        drawCenteredText(
            canvas = canvas,
            text = scene.motionHeadline.trim(),
            w = w,
            y = h * 0.11f,
            textSize = minDim * 0.066f,
            color = Color.WHITE,
            bold = true,
            maxLines = 2,
        )

        drawSubtitle(scene.captionSubtitle)
    }

    // ── 4. Concept Mind Map / Connected Nodes ──
    private fun drawMindMapNodes(
        canvas: Canvas,
        w: Float,
        h: Float,
        scene: SceneItem,
        accent: Int,
        secondary: Int,
        p: Float,
        drawSubtitle: (String) -> Unit,
    ) {
        val minDim = min(w, h)
        drawTechGridBackdrop(canvas, w, h, accent, p)

        val cx = w * 0.5f
        val cy = h * 0.42f
        val orbitR = minDim * 0.28f

        val words = scene.narrationText.trim()
            .split(Regex("\\s+"))
            .map { it.trim(',', '.', ';', '!', '?', '।') }
            .filter { it.length >= 3 }
            .distinct()
        val satLabels = listOf(
            words.getOrNull(0) ?: "IDEA",
            words.getOrNull(2) ?: "LOGIC",
            words.getOrNull(4) ?: "IMPACT",
            words.getOrNull(6) ?: "ACTION",
        )

        val angles = listOf(-140f, -40f, 38f, 142f)
        val packetT = (p * 1.8f) % 1f

        angles.forEachIndexed { idx, deg ->
            val rad = Math.toRadians(deg.toDouble())
            val nx = cx + (orbitR * cos(rad)).toFloat()
            val ny = cy + (orbitR * sin(rad)).toFloat()
            val nodeEase = easeOutCubic(((p - idx * 0.10f) / 0.32f).coerceIn(0f, 1f))
            if (nodeEase <= 0.01f) return@forEachIndexed

            val ex = cx + (nx - cx) * nodeEase
            val ey = cy + (ny - cy) * nodeEase

            // Glowing connector line
            canvas.drawLine(
                cx, cy, ex, ey,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = withAlpha(if (idx % 2 == 0) accent else secondary, (185 * nodeEase).toInt())
                    strokeWidth = maxOf(2f, minDim * 0.0055f)
                },
            )
            // Moving data pulse dot along connector
            val px = cx + (ex - cx) * packetT
            val py = cy + (ey - cy) * packetT
            canvas.drawCircle(px, py, minDim * 0.009f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })

            // Satellite node pill
            val pillW = minDim * 0.24f
            val pillH = minDim * 0.075f
            val pillRect = RectF(ex - pillW / 2f, ey - pillH / 2f, ex + pillW / 2f, ey + pillH / 2f)
            canvas.drawRoundRect(
                pillRect, pillH / 2f, pillH / 2f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(225, 13, 21, 38) },
            )
            canvas.drawRoundRect(
                pillRect, pillH / 2f, pillH / 2f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = maxOf(1.5f, minDim * 0.0035f)
                    color = if (idx % 2 == 0) accent else secondary
                },
            )
            val txtPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = minDim * 0.025f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val label = satLabels[idx].take(12)
            canvas.drawText(label, ex, ey + txtPaint.textSize * 0.35f, txtPaint)
        }

        // Central pulsing core node
        val pulse = 1f + 0.05f * sin(p * 4f * PI).toFloat()
        val coreR = minDim * 0.13f * pulse
        canvas.drawCircle(
            cx, cy, coreR * 1.35f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    cx, cy, coreR * 1.35f,
                    intArrayOf(withAlpha(accent, 140), Color.TRANSPARENT),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP,
                )
            },
        )
        canvas.drawCircle(cx, cy, coreR, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(9, 15, 29) })
        canvas.drawCircle(
            cx, cy, coreR,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = maxOf(2.5f, minDim * 0.006f)
                color = accent
            },
        )
        val coreText = scene.motionHeadline.trim().ifBlank { "CORE" }
        val corePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = minDim * 0.028f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val maxCoreW = (coreR * 1.7f).toInt().coerceAtLeast(48)
        val layout = StaticLayout.Builder.obtain(coreText, 0, coreText.length, corePaint, maxCoreW)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setMaxLines(2)
            .build()
        canvas.save()
        canvas.translate(cx - maxCoreW / 2f, cy - layout.height / 2f)
        layout.draw(canvas)
        canvas.restore()

        drawSubtitle(scene.captionSubtitle)
    }

    // ── 5. Split Comparison Card (VS) ──
    private fun drawSplitComparison(
        canvas: Canvas,
        w: Float,
        h: Float,
        scene: SceneItem,
        accent: Int,
        secondary: Int,
        p: Float,
        drawSubtitle: (String) -> Unit,
    ) {
        val minDim = min(w, h)
        drawTechGridBackdrop(canvas, w, h, secondary, p)

        drawCenteredText(
            canvas = canvas,
            text = scene.motionHeadline.trim().ifBlank { "COMPARE" },
            w = w,
            y = h * 0.13f,
            textSize = minDim * 0.056f,
            color = Color.WHITE,
            bold = true,
            maxLines = 2,
        )

        val ease = easeOutCubic((p / 0.36f).coerceIn(0f, 1f))
        val slideOffset = (1f - ease) * w * 0.25f
        val topY = h * 0.28f
        val botY = h * 0.64f
        val gap = minDim * 0.028f
        val halfW = (w * 0.88f - gap) / 2f
        val leftRect = RectF(w * 0.06f - slideOffset, topY, w * 0.06f + halfW - slideOffset, botY)
        val rightRect = RectF(w * 0.06f + halfW + gap + slideOffset, topY, w * 0.94f + slideOffset, botY)

        // Left card
        canvas.drawRoundRect(leftRect, minDim * 0.032f, minDim * 0.032f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(accent, 42) })
        canvas.drawRoundRect(
            leftRect, minDim * 0.032f, minDim * 0.032f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = maxOf(2f, minDim * 0.0045f)
                color = accent
            },
        )
        // Right card
        canvas.drawRoundRect(rightRect, minDim * 0.032f, minDim * 0.032f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(secondary, 42) })
        canvas.drawRoundRect(
            rightRect, minDim * 0.032f, minDim * 0.032f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = maxOf(2f, minDim * 0.0045f)
                color = secondary
            },
        )

        val splitParts = scene.narrationText.trim().split(Regex("[,.;।!?]+")).map { it.trim() }.filter { it.isNotBlank() }
        val leftTxt = splitParts.getOrNull(0) ?: "OLD WAY"
        val rightTxt = splitParts.getOrNull(1) ?: scene.captionSubtitle.ifBlank { "SMART WAY" }

        drawCardText(canvas, leftRect, "A", leftTxt, accent, minDim)
        drawCardText(canvas, rightRect, "B", rightTxt, secondary, minDim)

        // Pulsing VS badge in center
        val pulse = 1f + 0.08f * sin(p * 4f * PI).toFloat()
        val vsR = minDim * 0.056f * pulse
        val cy = (topY + botY) / 2f
        canvas.drawCircle(w / 2f, cy, vsR, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(6, 10, 20) })
        canvas.drawCircle(
            w / 2f, cy, vsR,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = maxOf(2f, minDim * 0.005f)
                color = Color.WHITE
            },
        )
        val vsPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = minDim * 0.038f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("VS", w / 2f, cy + vsPaint.textSize * 0.35f, vsPaint)

        drawSubtitle(scene.captionSubtitle)
    }

    private fun drawCardText(canvas: Canvas, rect: RectF, tag: String, body: String, color: Int, minDim: Float) {
        val tagPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = minDim * 0.068f
            typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(tag, rect.centerX(), rect.top + minDim * 0.095f, tagPaint)

        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = Color.WHITE
            textSize = minDim * 0.030f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val maxW = (rect.width() - minDim * 0.05f).toInt().coerceAtLeast(48)
        val layout = StaticLayout.Builder.obtain(body.take(80), 0, body.take(80).length, bodyPaint, maxW)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setMaxLines(4)
            .build()
        canvas.save()
        canvas.translate(rect.centerX() - maxW / 2f, rect.centerY() - layout.height / 2f + minDim * 0.02f)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun drawParallaxWave(canvas: Canvas, w: Float, h: Float, baseY: Float, amp: Float, phase: Float, color: Int) {
        val path = Path().apply {
            moveTo(0f, h)
            val steps = 20
            for (i in 0..steps) {
                val x = (w / steps) * i
                val y = baseY + sin((i * 0.45f) + phase * PI).toFloat() * amp
                lineTo(x, y)
            }
            lineTo(w, h)
            close()
        }
        canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
    }

    private fun drawCenteredText(
        canvas: Canvas,
        text: String,
        w: Float,
        y: Float,
        textSize: Float,
        color: Int,
        bold: Boolean,
        maxLines: Int,
    ) {
        if (text.isBlank()) return
        val maxW = (w * 0.86f).toInt().coerceAtLeast(80)
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            this.textSize = textSize
            typeface = Typeface.create(Typeface.DEFAULT, if (bold) Typeface.BOLD else Typeface.NORMAL)
            setShadowLayer(textSize * 0.16f, 0f, textSize * 0.05f, Color.argb(175, 0, 0, 0))
        }
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, maxW)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setMaxLines(maxLines)
            .build()
        canvas.save()
        canvas.translate((w - maxW) / 2f, y)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun extractPrimaryNumber(text: String): Int? {
        val match = Regex("\\b(\\d{1,3})\\b").find(text)
        return match?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceIn(1, 999)
    }

    private fun easeOutCubic(x: Float): Float {
        val inv = 1f - x.coerceIn(0f, 1f)
        return 1f - inv * inv * inv
    }

    private fun withAlpha(color: Int, alpha: Int): Int {
        return Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
    }
}
