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
import com.example.data.model.SceneBeatRole
import com.example.data.model.SceneItem
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * Pure 2D procedural vector motion-graphics engine replicating two flagship viral reel styles:
 * 1) Noir Laws Vector — starry dark obsidian space, warm gold spotlight & serif headers,
 *    crisp minimal psychological illustrations (brain neural net, throne, chess + eye cone,
 *    puppet strings, weakness icons, CTA), floating white captions with vivid crimson keywords.
 * 2) Warm Explainer Card — burnt-amber radial sunburst rays, category pill + bold headline,
 *    friendly animated vector character (social orbit, laptop + live % progress bar,
 *    ticking clock + crossed-out speech bubble, shadow payoff, CTA), rounded black-gold caption box.
 */
object VectorReelStylesEngine {

    private val NOIR_BG_TOP = Color.rgb(6, 5, 10)
    private val NOIR_BG_BOT = Color.rgb(22, 8, 12)
    private val NOIR_GOLD = Color.rgb(244, 210, 134)
    private val NOIR_CRIMSON = Color.rgb(229, 50, 45)
    private val NOIR_PEACH = Color.rgb(235, 136, 98)

    private val WARM_CENTER = Color.rgb(154, 70, 22)
    private val WARM_MID = Color.rgb(74, 30, 10)
    private val WARM_EDGE = Color.rgb(20, 8, 3)
    private val WARM_AMBER = Color.rgb(245, 162, 35)
    private val WARM_ORANGE = Color.rgb(234, 118, 28)
    private val WARM_GREEN = Color.rgb(46, 178, 118)
    private val WARM_RED = Color.rgb(226, 62, 54)

    // ═══════════════════════════════════════════════════════════════════════════
    // STYLE 1: NOIR LAWS VECTOR (48 Laws of Power minimalist animated vector art)
    // ═══════════════════════════════════════════════════════════════════════════

    fun drawNoirLawsVectorScene(
        canvas: Canvas,
        w: Float,
        h: Float,
        scene: SceneItem,
        p: Float,
        sceneNumber: Int,
        totalScenes: Int,
        headerTitle: String,
        showCaptions: Boolean,
    ) {
        val minDim = min(w, h)
        val isOutro = scene.beatRole == SceneBeatRole.OUTRO || sceneNumber == totalScenes - 1

        // 1. Deep starry obsidian-to-crimson gradient backdrop
        canvas.drawRect(
            0f, 0f, w, h,
            Paint().apply {
                shader = LinearGradient(
                    0f, 0f, 0f, h,
                    intArrayOf(NOIR_BG_TOP, Color.rgb(14, 10, 18), NOIR_BG_BOT),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP,
                )
            },
        )
        drawFloatingStars(canvas, w, h, p, sceneNumber, NOIR_GOLD)

        // Entry fade settle
        val entry = easeOutCubic((p / 0.16f).coerceIn(0f, 1f))
        val exitFade = if (p > 0.90f) 1f - ((p - 0.90f) / 0.10f) else 1f

        // 2. Top gold serif header + crimson divider line
        if (!isOutro) {
            val topLabel = buildNoirHeaderLabel(scene, headerTitle, sceneNumber)
            drawNoirGoldHeader(canvas, w, h, minDim, topLabel, scene.motionHeadline, entry)
        }

        // 3. Center procedural vector illustration chosen by narration meaning
        val centerArea = RectF(w * 0.06f, h * 0.21f, w * 0.94f, h * 0.72f)
        canvas.save()
        val pulseScale = 0.97f + 0.03f * entry
        canvas.translate(centerArea.centerX(), centerArea.centerY())
        canvas.scale(pulseScale, pulseScale)
        canvas.translate(-centerArea.centerX(), -centerArea.centerY())

        if (isOutro) {
            drawNoirOutroCta(canvas, w, h, minDim, centerArea, p, headerTitle)
        } else {
            val lower = "${scene.narrationText} ${scene.motionHeadline} ${scene.visualDescription}".lowercase()
            val extMotif = VectorExtendedScenes.matchKeywordMotif(lower)
            val extMotif2 = VectorExtendedScenesPack2.matchKeywordMotif(lower)
            when {
                sceneNumber == 0 || "বই" in lower || "48" in lower || "book" in lower ->
                    drawNoirSpotlightBook(canvas, centerArea, minDim, p)
                extMotif != null ->
                    VectorExtendedScenes.draw(canvas, centerArea, minDim, extMotif, p, VectorExtendedScenes.Theme.NOIR)
                extMotif2 != null ->
                    VectorExtendedScenesPack2.draw(canvas, centerArea, minDim, extMotif2, p, VectorExtendedScenes.Theme.NOIR)
                "চিন্তা" in lower || "মগজ" in lower || "বুদ্ধি" in lower || "brain" in lower || "mind" in lower || "talk" in lower ->
                    drawNoirBrainWaveform(canvas, centerArea, minDim, p)
                "ছাপিয়ে" in lower || "বড়" in lower || "সিংহাসন" in lower || "রাজা" in lower || "master" in lower || "outshine" in lower || "king" in lower ->
                    drawNoirThroneOutshine(canvas, centerArea, minDim, p)
                "গোপন" in lower || "লুকিয়ে" in lower || "উদ্দেশ্য" in lower || "conceal" in lower || "secret" in lower || "plan" in lower ->
                    drawNoirChessEyeTrap(canvas, centerArea, minDim, p)
                "মনোযোগ" in lower || "নীরব" in lower || "অদৃশ্য" in lower || "attention" in lower || "crowd" in lower || "silent" in lower ->
                    drawNoirCrowdSpotlight(canvas, centerArea, minDim, p)
                "দুর্বল" in lower || "ভয়" in lower || "আকাঙ্ক্ষা" in lower || "weakness" in lower || "fear" in lower || "insecurity" in lower ->
                    drawNoirWeaknessIcons(canvas, centerArea, minDim, p)
                "নিয়ন্ত্রণ" in lower || "কন্ট্রোল" in lower || "পাপেট" in lower || "control" in lower || "puppet" in lower ->
                    drawNoirPuppetControl(canvas, centerArea, minDim, p)
                else -> {
                    // Rich 40-scene cycle across core + Pack 1 + Pack 2 so long scripts stay richly varied
                    val p1Size = VectorExtendedScenes.ExtendedMotif.entries.size
                    val p2Size = VectorExtendedScenesPack2.Motif.entries.size
                    val total = 6 + p1Size + p2Size
                    val slot = ((sceneNumber * 11 + scene.id.hashCode().and(0xFF)) % total + total) % total
                    when {
                        slot == 0 -> drawNoirSpotlightBook(canvas, centerArea, minDim, p)
                        slot == 1 -> drawNoirBrainWaveform(canvas, centerArea, minDim, p)
                        slot == 2 -> drawNoirThroneOutshine(canvas, centerArea, minDim, p)
                        slot == 3 -> drawNoirChessEyeTrap(canvas, centerArea, minDim, p)
                        slot == 4 -> drawNoirCrowdSpotlight(canvas, centerArea, minDim, p)
                        slot == 5 -> drawNoirWeaknessIcons(canvas, centerArea, minDim, p)
                        slot < 6 + p1Size -> VectorExtendedScenes.draw(
                            canvas, centerArea, minDim,
                            VectorExtendedScenes.ExtendedMotif.entries[slot - 6],
                            p, VectorExtendedScenes.Theme.NOIR,
                        )
                        else -> VectorExtendedScenesPack2.draw(
                            canvas, centerArea, minDim,
                            VectorExtendedScenesPack2.Motif.entries[(slot - 6 - p1Size) % p2Size],
                            p, VectorExtendedScenes.Theme.NOIR,
                        )
                    }
                }
            }
        }
        canvas.restore()

        // 4. Bottom floating borderless white caption with vivid crimson keywords
        if (showCaptions && !isOutro) {
            val caption = scene.narrationText.ifBlank { scene.captionSubtitle.ifBlank { scene.motionHeadline } }
            drawKeywordCaption(
                canvas = canvas,
                w = w,
                centerY = h * 0.80f,
                minDim = minDim,
                text = caption,
                highlightColor = NOIR_CRIMSON,
                p = p,
                textSizeRatio = 0.062f,
                bold = true,
                boxed = false,
            )
        }

        // Smooth dip between beats
        if (exitFade < 1f) {
            canvas.drawRect(0f, 0f, w, h, Paint().apply {
                color = Color.argb(((1f - exitFade) * 190f).toInt().coerceIn(0, 255), 0, 0, 0)
            })
        }
    }

    private fun buildNoirHeaderLabel(scene: SceneItem, headerTitle: String, sceneNumber: Int): String {
        val raw = if (sceneNumber == 0 && headerTitle.isNotBlank()) headerTitle else scene.motionHeadline
        return raw.uppercase().take(30).ifBlank { "LAW ${sceneNumber + 1}" }
    }

    private fun drawNoirGoldHeader(
        canvas: Canvas,
        w: Float,
        h: Float,
        minDim: Float,
        label: String,
        sub: String,
        entry: Float,
    ) {
        val topY = h * 0.088f
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(NOIR_GOLD, (255 * entry).toInt())
            textSize = minDim * 0.056f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            letterSpacing = 0.06f
            textAlign = Paint.Align.CENTER
            setShadowLayer(minDim * 0.018f, 0f, 0f, withAlpha(NOIR_GOLD, 120))
        }
        canvas.drawText(label, w * 0.5f, topY, titlePaint)

        // Subtle second line if short ASCII tagline fits cleanly
        if (sub.isNotBlank() && sub.uppercase() != label && sub.length <= 34) {
            val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = withAlpha(Color.WHITE, (220 * entry).toInt())
                textSize = minDim * 0.032f
                typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
                letterSpacing = 0.08f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(sub.uppercase(), w * 0.5f, topY + minDim * 0.054f, subPaint)
        }

        // Signature thin crimson horizontal divider
        val lineW = w * 0.28f * entry
        val lineY = topY + minDim * 0.086f
        canvas.drawLine(
            w * 0.5f - lineW * 0.5f,
            lineY,
            w * 0.5f + lineW * 0.5f,
            lineY,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = withAlpha(NOIR_CRIMSON, 235)
                strokeWidth = maxOf(2f, minDim * 0.005f)
                strokeCap = Paint.Cap.ROUND
            },
        )
    }

    private fun drawNoirSpotlightBook(canvas: Canvas, rect: RectF, minDim: Float, p: Float) {
        val cx = rect.centerX()
        val floorY = rect.bottom - rect.height() * 0.08f
        val beamOpen = easeOutCubic((p / 0.28f).coerceIn(0f, 1f))

        // Tall glowing amber doorway beam
        val beamW = rect.width() * (0.28f * beamOpen).coerceAtLeast(0.02f)
        canvas.drawRect(
            cx - beamW * 0.5f, rect.top + rect.height() * 0.02f,
            cx + beamW * 0.5f, floorY,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, rect.top, 0f, floorY,
                    intArrayOf(Color.TRANSPARENT, withAlpha(NOIR_PEACH, 170), Color.rgb(255, 200, 150)),
                    floatArrayOf(0f, 0.45f, 1f),
                    Shader.TileMode.CLAMP,
                )
            },
        )

        // Perspective floor runway path
        val pathPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, floorY - rect.height() * 0.02f, 0f, rect.bottom + minDim * 0.14f,
                intArrayOf(withAlpha(NOIR_PEACH, 145), Color.TRANSPARENT),
                null, Shader.TileMode.CLAMP,
            )
        }
        canvas.drawPath(
            Path().apply {
                moveTo(cx - beamW * 0.5f, floorY)
                lineTo(cx + beamW * 0.5f, floorY)
                lineTo(cx + rect.width() * 0.42f, rect.bottom + minDim * 0.14f)
                lineTo(cx - rect.width() * 0.42f, rect.bottom + minDim * 0.14f)
                close()
            },
            pathPaint,
        )

        // Dark standing silhouette casting long shadow
        val figH = rect.height() * 0.40f
        drawNoirGeometricPerson(canvas, cx, floorY, figH, Color.rgb(16, 12, 16), withAlpha(NOIR_GOLD, 160))

        // Floating tilted crimson-gold book emerging gently above the head
        val bob = sin(p * PI * 2.0).toFloat() * rect.height() * 0.018f
        val bookReveal = easeOutCubic(((p - 0.12f) / 0.25f).coerceIn(0f, 1f))
        if (bookReveal > 0f) {
            val bw = rect.width() * 0.34f
            val bh = bw * 1.28f
            val bx = cx
            val by = rect.top + rect.height() * 0.26f + bob - (1f - bookReveal) * rect.height() * 0.06f
            canvas.save()
            canvas.translate(bx, by)
            canvas.rotate(-8f + sin(p * PI).toFloat() * 3f)
            val bookRect = RectF(-bw * 0.5f, -bh * 0.5f, bw * 0.5f, bh * 0.5f)
            canvas.drawRoundRect(
                bookRect, bw * 0.06f, bw * 0.06f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        bookRect.left, bookRect.top, bookRect.right, bookRect.bottom,
                        intArrayOf(Color.rgb(138, 28, 28), Color.rgb(66, 10, 12)),
                        null, Shader.TileMode.CLAMP,
                    )
                    alpha = (255 * bookReveal).toInt()
                },
            )
            // Book spine edge & gold emblem lines
            canvas.drawRoundRect(
                bookRect, bw * 0.06f, bw * 0.06f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = maxOf(2f, bw * 0.025f)
                    color = withAlpha(NOIR_GOLD, (200 * bookReveal).toInt())
                },
            )
            val numPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = withAlpha(NOIR_GOLD, (245 * bookReveal).toInt())
                textSize = bw * 0.42f
                typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("48", 0f, bw * 0.14f, numPaint)
            canvas.drawText(
                "POWER",
                0f, bw * 0.36f,
                numPaint.apply { textSize = bw * 0.13f; letterSpacing = 0.14f },
            )
            canvas.restore()
        }
    }

    private fun drawNoirBrainWaveform(canvas: Canvas, rect: RectF, minDim: Float, p: Float) {
        val cx = rect.centerX() - rect.width() * 0.05f
        val cy = rect.centerY()
        val headR = min(rect.width(), rect.height()) * 0.36f
        val shiftRed = (p / 0.55f).coerceIn(0f, 1f)
        val nodeColor = blendColor(Color.rgb(175, 222, 255), NOIR_CRIMSON, shiftRed)

        // Side-profile head silhouette
        drawSideProfileHead(
            canvas = canvas,
            cx = cx,
            cy = cy,
            r = headR,
            fillColor = Color.argb(145, 28, 30, 42),
            strokeColor = Color.argb(175, 195, 210, 232),
            strokeW = maxOf(2f, minDim * 0.0045f),
        )

        // Glowing constellation brain network inside head
        val brainCx = cx - headR * 0.14f
        val brainCy = cy - headR * 0.16f
        canvas.drawCircle(
            brainCx, brainCy, headR * 0.56f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    brainCx, brainCy, headR * 0.56f,
                    intArrayOf(withAlpha(nodeColor, 125), Color.TRANSPARENT),
                    null, Shader.TileMode.CLAMP,
                )
            },
        )
        val pts = (0 until 12).map { i ->
            val a = i * (2 * PI / 12.0) + p * 0.4
            val dist = headR * (0.14f + (i % 3) * 0.12f)
            (brainCx + cos(a).toFloat() * dist) to (brainCy + sin(a).toFloat() * dist * 0.78f)
        }
        val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(nodeColor, 130)
            strokeWidth = maxOf(1.5f, minDim * 0.003f)
        }
        for (i in pts.indices) {
            for (j in i + 1 until pts.size) {
                if ((i + j) % 3 == 0) {
                    canvas.drawLine(pts[i].first, pts[i].second, pts[j].first, pts[j].second, edgePaint)
                }
            }
        }
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        pts.forEachIndexed { idx, (px, py) ->
            val r = minDim * (0.008f + (idx % 2) * 0.004f)
            canvas.drawCircle(px, py, r, dotPaint)
        }

        // Animated voice sine waveform emerging forward from the mouth
        val mouthX = cx + headR * 0.72f
        val mouthY = cy + headR * 0.18f
        val waveLen = rect.right - mouthX
        if (waveLen > 20f) {
            val path = Path()
            val steps = 36
            for (i in 0..steps) {
                val t = i / steps.toFloat()
                val wx = mouthX + t * waveLen
                val env = sin(t * PI).toFloat()
                val wy = mouthY + sin((t * 14f - p * 12f).toDouble()).toFloat() * headR * 0.18f * env
                if (i == 0) path.moveTo(wx, wy) else path.lineTo(wx, wy)
            }
            canvas.drawPath(
                path,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = maxOf(2.5f, minDim * 0.0055f)
                    color = nodeColor
                },
            )
        }
    }

    private fun drawNoirThroneOutshine(canvas: Canvas, rect: RectF, minDim: Float, p: Float) {
        val cx = rect.centerX()
        val floorY = rect.bottom - rect.height() * 0.06f
        val stepCount = 5
        val stepH = rect.height() * 0.068f
        val topY = floorY - stepCount * stepH

        // Symmetrical dark pyramid steps
        for (i in 0 until stepCount) {
            val frac = (stepCount - i) / stepCount.toFloat()
            val sw = rect.width() * (0.34f + frac * 0.50f)
            val sy = topY + i * stepH
            val shade = 18 + (stepCount - i) * 6
            canvas.drawRect(
                cx - sw * 0.5f, sy, cx + sw * 0.5f, sy + stepH,
                Paint().apply { color = Color.rgb(shade, shade + 4, shade + 12) },
            )
        }

        // Ominous throne aura turning from dark navy to crimson threat
        val threat = ((p - 0.35f) / 0.45f).coerceIn(0f, 1f)
        val archW = rect.width() * 0.36f
        val archH = rect.height() * 0.44f
        val archBottom = topY + stepH * 0.2f
        val archTop = archBottom - archH
        canvas.drawOval(
            RectF(cx - archW * 0.65f, archTop - archH * 0.15f, cx + archW * 0.65f, archBottom + archH * 0.12f),
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    cx, archTop + archH * 0.5f, archW * 0.78f,
                    intArrayOf(withAlpha(NOIR_CRIMSON, (65 + threat * 130).toInt()), Color.TRANSPARENT),
                    null, Shader.TileMode.CLAMP,
                )
            },
        )
        canvas.drawOval(
            RectF(cx - archW * 0.5f, archTop, cx + archW * 0.5f, archBottom + archH * 0.24f),
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(16, 12, 18) },
        )

        // Seated king silhouette + bright gold crown
        val kingHeadY = archTop + archH * 0.34f
        val kingR = archW * 0.18f
        canvas.drawCircle(cx, kingHeadY, kingR, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(54, 58, 70) })
        canvas.drawOval(
            RectF(cx - kingR * 2.1f, kingHeadY + kingR * 0.8f, cx + kingR * 2.1f, archBottom + stepH * 0.3f),
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(66, 22, 24) },
        )
        drawGoldCrown(canvas, cx, kingHeadY - kingR * 0.9f, kingR * 1.45f, kingR * 0.92f)

        // Smaller outlined challenger figure below glowing brighter gold!
        val heroX = cx - rect.width() * 0.29f + p * rect.width() * 0.08f
        val heroGlow = ((p - 0.15f) / 0.55f).coerceIn(0f, 1f)
        if (heroGlow > 0f) {
            canvas.drawCircle(
                heroX, floorY - rect.height() * 0.14f, minDim * 0.16f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        heroX, floorY - rect.height() * 0.14f, minDim * 0.16f,
                        intArrayOf(withAlpha(NOIR_GOLD, (heroGlow * 135).toInt()), Color.TRANSPARENT),
                        null, Shader.TileMode.CLAMP,
                    )
                },
            )
        }
        drawNoirGeometricPerson(
            canvas, heroX, floorY, rect.height() * 0.28f,
            Color.argb(145, 42, 40, 32),
            blendColor(Color.rgb(130, 145, 165), NOIR_GOLD, heroGlow),
        )
    }

    private fun drawNoirChessEyeTrap(canvas: Canvas, rect: RectF, minDim: Float, p: Float) {
        val cx = rect.centerX()
        val floorY = rect.bottom - rect.height() * 0.14f
        val eyeY = rect.top + rect.height() * 0.24f

        // Crimson watching eye overhead
        val erx = rect.width() * 0.24f
        val ery = erx * 0.50f
        // Red searchlight cone pointing onto Pawn
        val pawnX = rect.left + rect.width() * 0.24f
        val conePath = Path().apply {
            moveTo(cx - erx * 0.16f, eyeY + ery * 0.25f)
            lineTo(cx + erx * 0.16f, eyeY + ery * 0.25f)
            lineTo(pawnX + rect.width() * 0.12f, floorY)
            lineTo(pawnX - rect.width() * 0.14f, floorY)
            close()
        }
        canvas.drawPath(
            conePath,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, eyeY, 0f, floorY,
                    intArrayOf(withAlpha(NOIR_CRIMSON, 175), withAlpha(NOIR_CRIMSON, 32)),
                    null, Shader.TileMode.CLAMP,
                )
            },
        )

        // Eye sclera, red iris, pupil
        canvas.drawOval(
            RectF(cx - erx, eyeY - ery, cx + erx, eyeY + ery),
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(22, 18, 22)
                style = Paint.Style.FILL
            },
        )
        canvas.drawOval(
            RectF(cx - erx, eyeY - ery, cx + erx, eyeY + ery),
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(220, 225, 232)
                style = Paint.Style.STROKE
                strokeWidth = maxOf(2f, minDim * 0.004f)
            },
        )
        canvas.drawCircle(cx, eyeY, ery * 0.68f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = NOIR_CRIMSON })
        canvas.drawCircle(cx - erx * 0.08f, eyeY, ery * 0.34f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK })

        // Chess Pawn (left, targeted) & Chess King (right, hidden shadow)
        drawChessPiece(canvas, pawnX, floorY, rect.height() * 0.28f, isKing = false, rimColor = Color.rgb(190, 200, 220))
        drawChessPiece(canvas, rect.right - rect.width() * 0.22f, floorY, rect.height() * 0.42f, isKing = true, rimColor = Color.rgb(125, 130, 145))

        // Animated red targeting corner brackets snapping around the pawn
        val snap = easeOutCubic(((p - 0.15f) / 0.30f).coerceIn(0f, 1f))
        if (snap > 0f) {
            val pad = rect.width() * (0.14f - 0.03f * snap)
            val bRect = RectF(pawnX - pad, floorY - rect.height() * 0.32f, pawnX + pad, floorY + rect.height() * 0.03f)
            drawCornerBrackets(canvas, bRect, minDim * 0.042f, withAlpha(NOIR_CRIMSON, (240 * snap).toInt()), maxOf(2.5f, minDim * 0.006f))
        }
    }

    private fun drawNoirCrowdSpotlight(canvas: Canvas, rect: RectF, minDim: Float, p: Float) {
        val cx = rect.centerX()
        val floorY = rect.bottom - rect.height() * 0.16f

        // Bright warm spotlight cone from top center
        val conePath = Path().apply {
            moveTo(cx - rect.width() * 0.07f, rect.top)
            lineTo(cx + rect.width() * 0.07f, rect.top)
            lineTo(cx + rect.width() * 0.36f, floorY)
            lineTo(cx - rect.width() * 0.36f, floorY)
            close()
        }
        canvas.drawPath(
            conePath,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, rect.top, 0f, floorY,
                    intArrayOf(withAlpha(NOIR_GOLD, 185), withAlpha(NOIR_GOLD, 28)),
                    null, Shader.TileMode.CLAMP,
                )
            },
        )

        // Expanding concentric radar rings behind the lone figure
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = maxOf(1.5f, minDim * 0.003f)
        }
        for (i in 0 until 4) {
            val phase = (p * 1.1f + i * 0.25f) % 1f
            ringPaint.color = withAlpha(NOIR_GOLD, ((1f - phase) * 145f).toInt())
            canvas.drawCircle(cx, floorY - rect.height() * 0.26f, rect.width() * (0.12f + phase * 0.36f), ringPaint)
        }

        // Standing central hero glowing gold
        drawNoirGeometricPerson(canvas, cx, floorY, rect.height() * 0.42f, Color.rgb(32, 36, 48), NOIR_GOLD)

        // Foreground dark curved crowd heads looking up
        val crowdPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(12, 14, 22) }
        val headR = rect.width() * 0.068f
        for (i in 0 until 8) {
            val fx = rect.left + rect.width() * (i / 7f)
            val archDrop = ((i - 3.5f) * (i - 3.5f)) * rect.height() * 0.008f
            val hy = floorY + rect.height() * 0.08f + archDrop
            canvas.drawCircle(fx, hy, headR, crowdPaint)
            canvas.drawOval(RectF(fx - headR * 1.25f, hy + headR * 0.6f, fx + headR * 1.25f, rect.bottom + headR * 2f), crowdPaint)
        }
    }

    private fun drawNoirWeaknessIcons(canvas: Canvas, rect: RectF, minDim: Float, p: Float) {
        val cx = rect.centerX()
        val cy = rect.centerY()
        val headR = min(rect.width(), rect.height()) * 0.38f

        // Background dim head silhouette
        drawSideProfileHead(
            canvas, cx, cy, headR,
            fillColor = Color.argb(120, 26, 26, 36),
            strokeColor = Color.argb(110, 145, 150, 165),
            strokeW = maxOf(1.5f, minDim * 0.0035f),
        )

        // Three iconic weakness emblems revealing in order: Fear (!), Desire (Flame), Insecurity (Cracked Shield)
        val iconR = minDim * 0.11f
        val y = cy
        val xs = listOf(cx - rect.width() * 0.28f, cx, cx + rect.width() * 0.28f)
        val show1 = easeOutCubic((p / 0.28f).coerceIn(0f, 1f))
        val show2 = easeOutCubic(((p - 0.22f) / 0.28f).coerceIn(0f, 1f))
        val show3 = easeOutCubic(((p - 0.44f) / 0.28f).coerceIn(0f, 1f))

        // 1. Warning triangle (Fear)
        if (show1 > 0f) {
            val s = iconR * (0.75f + 0.25f * show1)
            val tri = Path().apply {
                moveTo(xs[0], y - s)
                lineTo(xs[0] + s, y + s * 0.85f)
                lineTo(xs[0] - s, y + s * 0.85f)
                close()
            }
            canvas.drawPath(tri, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(Color.rgb(90, 14, 14), (210 * show1).toInt()) })
            canvas.drawPath(tri, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = maxOf(3f, minDim * 0.008f)
                color = withAlpha(NOIR_CRIMSON, (255 * show1).toInt())
            })
            val bang = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = withAlpha(Color.WHITE, (255 * show1).toInt())
                textSize = s * 1.1f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("!", xs[0], y + s * 0.56f, bang)
        }

        // 2. Amber Desire Flame
        if (show2 > 0f) {
            val s = iconR * (0.75f + 0.25f * show2)
            val flame = Path().apply {
                moveTo(xs[1], y - s * 1.05f)
                quadTo(xs[1] + s * 0.95f, y + s * 0.1f, xs[1], y + s * 0.9f)
                quadTo(xs[1] - s * 0.95f, y + s * 0.1f, xs[1], y - s * 1.05f)
                close()
            }
            canvas.drawPath(flame, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, y - s, 0f, y + s,
                    intArrayOf(Color.rgb(255, 224, 120), NOIR_PEACH, Color.rgb(180, 62, 16)),
                    null, Shader.TileMode.CLAMP,
                )
                alpha = (255 * show2).toInt()
            })
        }

        // 3. Cracked Insecurity Shield
        if (show3 > 0f) {
            val s = iconR * (0.75f + 0.25f * show3)
            val shield = Path().apply {
                moveTo(xs[2], y - s)
                lineTo(xs[2] + s * 0.85f, y - s * 0.58f)
                lineTo(xs[2] + s * 0.72f, y + s * 0.35f)
                lineTo(xs[2], y + s * 0.95f)
                lineTo(xs[2] - s * 0.72f, y + s * 0.35f)
                lineTo(xs[2] - s * 0.85f, y - s * 0.58f)
                close()
            }
            canvas.drawPath(shield, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(Color.rgb(22, 32, 48), (210 * show3).toInt()) })
            canvas.drawPath(shield, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = maxOf(3f, minDim * 0.007f)
                color = withAlpha(Color.rgb(165, 200, 235), (255 * show3).toInt())
            })
            val crack = Path().apply {
                moveTo(xs[2] + s * 0.06f, y - s * 0.75f)
                lineTo(xs[2] - s * 0.14f, y - s * 0.1f)
                lineTo(xs[2] + s * 0.18f, y + s * 0.25f)
                lineTo(xs[2] - s * 0.04f, y + s * 0.72f)
            }
            canvas.drawPath(crack, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = maxOf(2.5f, minDim * 0.006f)
                color = withAlpha(NOIR_CRIMSON, (255 * show3).toInt())
            })
        }
    }

    private fun drawNoirPuppetControl(canvas: Canvas, rect: RectF, minDim: Float, p: Float) {
        val cx = rect.centerX()
        val cy = rect.centerY() + rect.height() * 0.08f
        val headR = min(rect.width(), rect.height()) * 0.30f

        drawSideProfileHead(
            canvas, cx, cy, headR,
            fillColor = Color.argb(185, 28, 22, 26),
            strokeColor = withAlpha(NOIR_GOLD, 160),
            strokeW = maxOf(2f, minDim * 0.004f),
        )

        // Marionette wooden/gold crossbar gently swaying
        val barY = rect.top + rect.height() * 0.10f
        val sway = sin(p * PI * 2.0).toFloat() * 5f
        val barW = rect.width() * 0.38f
        val anchorPts = listOf(-0.42f, -0.14f, 0.16f, 0.42f)
        val targets = listOf(
            (cx - headR * 0.7f) to (cy - headR * 0.45f),
            (cx - headR * 0.2f) to (cy - headR * 0.7f),
            (cx + headR * 0.55f) to (cy - headR * 0.25f),
            (cx + headR * 0.78f) to (cy + headR * 0.35f),
        )

        val stringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(NOIR_CRIMSON, 230)
            strokeWidth = maxOf(2f, minDim * 0.0045f)
        }
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(255, 165, 120) }

        anchorPts.forEachIndexed { idx, frac ->
            val ax = cx + frac * barW
            val ay = barY + sway * frac * 2f
            val (tx, ty) = targets[idx]
            canvas.drawLine(ax, ay, tx, ty, stringPaint)
            canvas.drawCircle(tx, ty, minDim * 0.011f, dotPaint)
        }
        canvas.save()
        canvas.translate(cx, barY)
        canvas.rotate(sway)
        canvas.drawRoundRect(
            RectF(-barW * 0.52f, -minDim * 0.018f, barW * 0.52f, minDim * 0.018f),
            minDim * 0.01f, minDim * 0.01f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(172, 118, 64) },
        )
        canvas.restore()
    }

    private fun drawNoirOutroCta(canvas: Canvas, w: Float, h: Float, minDim: Float, rect: RectF, p: Float, title: String) {
        val cx = w * 0.5f
        val cy = h * 0.45f
        val entry = easeOutCubic((p / 0.28f).coerceIn(0f, 1f))
        val ringR = minDim * 0.22f
        canvas.drawCircle(
            cx, cy, ringR * 1.45f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    cx, cy, ringR * 1.45f,
                    intArrayOf(withAlpha(Color.rgb(234, 118, 28), (115 * entry).toInt()), Color.TRANSPARENT),
                    null, Shader.TileMode.CLAMP,
                )
            },
        )
        canvas.drawCircle(cx, cy, ringR * entry, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(22, 18, 16) })
        canvas.drawCircle(
            cx, cy, ringR * entry,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = maxOf(3f, minDim * 0.007f)
                color = withAlpha(NOIR_GOLD, 240)
            },
        )
        val badgeText = title.split(" ").take(2).joinToString(" ").uppercase().ifBlank { "POWER" }.take(10)
        canvas.drawText(
            badgeText, cx, cy + minDim * 0.025f,
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = NOIR_GOLD; textSize = minDim * 0.068f
                typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            },
        )

        // Glowing pill follow CTA button
        val btnW = w * 0.58f
        val btnH = minDim * 0.125f
        val btnRect = RectF(cx - btnW * 0.5f, h * 0.69f, cx + btnW * 0.5f, h * 0.69f + btnH)
        canvas.drawRoundRect(
            btnRect, btnH * 0.5f, btnH * 0.5f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    btnRect.left, 0f, btnRect.right, 0f,
                    intArrayOf(NOIR_CRIMSON, WARM_ORANGE), null, Shader.TileMode.CLAMP,
                )
            },
        )
        canvas.drawText(
            "ফলো করো", cx, btnRect.centerY() + minDim * 0.022f,
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE; textSize = minDim * 0.058f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            },
        )
    }

    // ═══════════════════════════════════════════════════════════════════════════
    // STYLE 2: WARM EXPLAINER CARD (Burnt-amber sunburst + vector character + %)
    // ═══════════════════════════════════════════════════════════════════════════

    fun drawWarmExplainerCardScene(
        canvas: Canvas,
        w: Float,
        h: Float,
        scene: SceneItem,
        p: Float,
        sceneNumber: Int,
        totalScenes: Int,
        headerTitle: String,
        headerSubtitle: String,
        showCaptions: Boolean,
    ) {
        val minDim = min(w, h)
        val isOutro = scene.beatRole == SceneBeatRole.OUTRO || sceneNumber == totalScenes - 1
        val entry = easeOutCubic((p / 0.18f).coerceIn(0f, 1f))

        // 1. Rich burnt-amber radial sunburst backdrop with gently rotating rays
        canvas.drawRect(
            0f, 0f, w, h,
            Paint().apply {
                shader = RadialGradient(
                    w * 0.5f, h * 0.44f, maxOf(w, h) * 0.72f,
                    intArrayOf(WARM_CENTER, WARM_MID, WARM_EDGE),
                    floatArrayOf(0f, 0.50f, 1f),
                    Shader.TileMode.CLAMP,
                )
            },
        )
        drawSunburstRays(canvas, w * 0.5f, h * 0.44f, maxOf(w, h) * 0.95f, p)

        // 2. Top category pill badge + bold white/orange headline + orange underline
        val pillLabel = if (sceneNumber == 0) {
            headerSubtitle.ifBlank { "সাইকোলজি" }.take(18)
        } else {
            "নাম্বার ${sceneNumber}"
        }
        drawWarmTopHeader(
            canvas = canvas,
            w = w,
            h = h,
            minDim = minDim,
            pillText = pillLabel,
            headline = if (sceneNumber == 0 && headerTitle.isNotBlank()) headerTitle else scene.motionHeadline,
            entry = entry,
        )

        // 3. Center cute minimalist vector character + contextual animation props
        val centerArea = RectF(w * 0.06f, h * 0.24f, w * 0.94f, h * 0.72f)
        if (isOutro) {
            drawWarmOutroCtaCard(canvas, w, h, minDim, scene.motionHeadline, entry)
        } else {
            val lower = "${scene.narrationText} ${scene.motionHeadline} ${scene.visualDescription}".lowercase()
            val extMotif = VectorExtendedScenes.matchKeywordMotif(lower)
            val extMotif2 = VectorExtendedScenesPack2.matchKeywordMotif(lower)
            when {
                sceneNumber == 0 -> drawWarmIntroSilhouette(canvas, centerArea, minDim, p)
                extMotif != null ->
                    VectorExtendedScenes.draw(canvas, centerArea, minDim, extMotif, p, VectorExtendedScenes.Theme.WARM)
                extMotif2 != null ->
                    VectorExtendedScenesPack2.draw(canvas, centerArea, minDim, extMotif2, p, VectorExtendedScenes.Theme.WARM)
                "কাজ" in lower || "working" in lower || "focus" in lower || "%" in lower || "laptop" in lower ->
                    drawWarmLaptopProgress(canvas, centerArea, minDim, p)
                "অপেক্ষা" in lower || "সময়" in lower || "ঘড়ি" in lower || "অসম্মান" in lower || "wait" in lower || "clock" in lower || "respect" in lower ->
                    drawWarmClockSpeechScene(canvas, centerArea, minDim, p)
                "মানুষ" in lower || "বন্ধু" in lower || "মেশা" in lower || "social" in lower || "friend" in lower ->
                    drawWarmSocialOrbit(canvas, centerArea, minDim, p)
                else -> {
                    // Rich 37-scene cycle so even 10-minute explainer scripts feel bespoke & dynamic
                    val p1Size = VectorExtendedScenes.ExtendedMotif.entries.size
                    val p2Size = VectorExtendedScenesPack2.Motif.entries.size
                    val total = 3 + p1Size + p2Size
                    val slot = ((sceneNumber * 7 + scene.id.hashCode().and(0xFF)) % total + total) % total
                    when {
                        slot == 0 -> drawWarmSocialOrbit(canvas, centerArea, minDim, p)
                        slot == 1 -> drawWarmLaptopProgress(canvas, centerArea, minDim, p)
                        slot == 2 -> drawWarmClockSpeechScene(canvas, centerArea, minDim, p)
                        slot < 3 + p1Size -> VectorExtendedScenes.draw(
                            canvas, centerArea, minDim,
                            VectorExtendedScenes.ExtendedMotif.entries[slot - 3],
                            p, VectorExtendedScenes.Theme.WARM,
                        )
                        else -> VectorExtendedScenesPack2.draw(
                            canvas, centerArea, minDim,
                            VectorExtendedScenesPack2.Motif.entries[(slot - 3 - p1Size) % p2Size],
                            p, VectorExtendedScenes.Theme.WARM,
                        )
                    }
                }
            }
        }

        // 4. Signature rounded black-gold-bordered caption box with amber keywords
        if (showCaptions) {
            val caption = scene.narrationText.ifBlank { scene.captionSubtitle.ifBlank { scene.motionHeadline } }
            drawKeywordCaption(
                canvas = canvas,
                w = w,
                centerY = h * 0.80f,
                minDim = minDim,
                text = caption,
                highlightColor = WARM_AMBER,
                p = p,
                textSizeRatio = 0.048f,
                bold = true,
                boxed = true,
            )
        }
    }

    private fun drawSunburstRays(canvas: Canvas, cx: Float, cy: Float, radius: Float, p: Float) {
        val rayCount = 16
        val angleStep = (2.0 * PI) / rayCount
        val rot = p * 0.14
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(26, 255, 198, 120) }
        for (i in 0 until rayCount) {
            val a0 = i * angleStep + rot
            val a1 = a0 + angleStep * 0.42
            val path = Path().apply {
                moveTo(cx, cy)
                lineTo(cx + cos(a0).toFloat() * radius, cy + sin(a0).toFloat() * radius)
                lineTo(cx + cos(a1).toFloat() * radius, cy + sin(a1).toFloat() * radius)
                close()
            }
            canvas.drawPath(path, paint)
        }
    }

    private fun drawWarmTopHeader(
        canvas: Canvas,
        w: Float,
        h: Float,
        minDim: Float,
        pillText: String,
        headline: String,
        entry: Float,
    ) {
        val cx = w * 0.5f
        val pillY = h * 0.072f
        val pillPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = minDim * 0.040f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val pw = maxOf(minDim * 0.24f, pillPaint.measureText(pillText) + minDim * 0.075f)
        val ph = minDim * 0.076f
        val pillRect = RectF(cx - pw * 0.5f, pillY, cx + pw * 0.5f, pillY + ph)
        canvas.drawRoundRect(
            pillRect, ph * 0.5f, ph * 0.5f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = WARM_ORANGE },
        )
        canvas.drawText(pillText, cx, pillRect.centerY() + minDim * 0.015f, pillPaint)

        // Bold white headline with last word in orange
        val cleanHead = headline.trim().ifBlank { "গুরুত্বপূর্ণ নিয়ম" }.take(28)
        val hWords = cleanHead.split(Regex("\\s+"))
        val headY = pillRect.bottom + minDim * 0.095f
        val hPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = minDim * 0.078f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val spaceW = hPaint.measureText(" ")
        val totalW = hWords.sumOf { hPaint.measureText(it).toDouble() }.toFloat() + spaceW * (hWords.size - 1).coerceAtLeast(0)
        var cursorX = cx - totalW * 0.5f
        hWords.forEachIndexed { idx, word ->
            hPaint.color = if (idx == hWords.lastIndex && hWords.size > 1) WARM_ORANGE else Color.WHITE
            canvas.drawText(word, cursorX, headY, hPaint)
            cursorX += hPaint.measureText(word) + spaceW
        }

        val lineW = w * 0.34f * entry
        canvas.drawLine(
            cx - lineW * 0.5f, headY + minDim * 0.032f,
            cx + lineW * 0.5f, headY + minDim * 0.032f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = WARM_GREEN
                strokeWidth = maxOf(3f, minDim * 0.008f)
                strokeCap = Paint.Cap.ROUND
            },
        )
    }

    private fun drawWarmIntroSilhouette(canvas: Canvas, rect: RectF, minDim: Float, p: Float) {
        val cx = rect.centerX()
        val floorY = rect.bottom - rect.height() * 0.14f

        // Floor shadow
        canvas.drawOval(
            RectF(cx - rect.width() * 0.18f, floorY - minDim * 0.015f, cx + rect.width() * 0.18f, floorY + minDim * 0.03f),
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(120, 0, 0, 0) },
        )

        // Glowing-eye dark shadow character
        val charH = rect.height() * 0.62f
        val headR = charH * 0.18f
        val headY = floorY - charH + headR
        val darkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(18, 12, 8) }
        canvas.drawCircle(cx, headY, headR, darkPaint)
        canvas.drawRoundRect(
            RectF(cx - headR * 1.15f, headY + headR * 0.9f, cx + headR * 1.15f, floorY - headR * 1.2f),
            headR * 0.45f, headR * 0.45f, darkPaint,
        )
        canvas.drawRoundRect(RectF(cx - headR * 0.72f, floorY - headR * 1.4f, cx - headR * 0.16f, floorY), headR * 0.25f, headR * 0.25f, darkPaint)
        canvas.drawRoundRect(RectF(cx + headR * 0.16f, floorY - headR * 1.4f, cx + headR * 0.72f, floorY), headR * 0.25f, headR * 0.25f, darkPaint)

        // Warm glowing eyes & confident smile
        val pulse = 0.75f + 0.25f * sin(p * PI * 4.0).toFloat()
        val eyePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(WARM_AMBER, (255 * pulse).toInt()) }
        canvas.drawCircle(cx - headR * 0.34f, headY - headR * 0.08f, headR * 0.14f, eyePaint)
        canvas.drawCircle(cx + headR * 0.34f, headY - headR * 0.08f, headR * 0.14f, eyePaint)
        canvas.drawArc(
            RectF(cx - headR * 0.35f, headY + headR * 0.08f, cx + headR * 0.35f, headY + headR * 0.56f),
            12f, 156f, false,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = maxOf(3f, headR * 0.09f)
                color = WARM_AMBER; strokeCap = Paint.Cap.ROUND
            },
        )

        // Animated step badges sliding in on right/bottom later in the intro
        if (p > 0.38f) {
            val steps = listOf("01", "02", "03")
            val reveal = easeOutCubic(((p - 0.38f) / 0.30f).coerceIn(0f, 1f))
            steps.forEachIndexed { idx, num ->
                val pillW = rect.width() * 0.18f
                val pillH = minDim * 0.085f
                val x = cx + (idx - 1) * (pillW + minDim * 0.03f)
                val y = floorY + minDim * 0.035f + (1f - reveal) * minDim * 0.04f
                canvas.drawRoundRect(
                    RectF(x - pillW * 0.5f, y, x + pillW * 0.5f, y + pillH),
                    pillH * 0.5f, pillH * 0.5f,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(18, 10, 6) },
                )
                canvas.drawRoundRect(
                    RectF(x - pillW * 0.5f, y, x + pillW * 0.5f, y + pillH),
                    pillH * 0.5f, pillH * 0.5f,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE; strokeWidth = maxOf(2f, minDim * 0.004f)
                        color = WARM_AMBER
                    },
                )
                canvas.drawText(
                    num, x, y + pillH * 0.65f,
                    TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = WARM_AMBER; textSize = minDim * 0.042f
                        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                        textAlign = Paint.Align.CENTER
                    },
                )
            }
        }
    }

    private fun drawWarmSocialOrbit(canvas: Canvas, rect: RectF, minDim: Float, p: Float) {
        val cx = rect.centerX()
        val cy = rect.centerY() - rect.height() * 0.04f
        val orbitR = min(rect.width(), rect.height()) * 0.42f

        // Concentric glowing orbit rings
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = maxOf(2f, minDim * 0.004f)
            color = withAlpha(WARM_ORANGE, 95)
        }
        canvas.drawCircle(cx, cy, orbitR * 0.68f, ringPaint)
        canvas.drawCircle(cx, cy, orbitR, ringPaint)

        // 7 orbiting social profile node badges connected by radial spokes
        val nodeCount = 7
        val nodeR = minDim * 0.056f
        val spokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(WARM_AMBER, 130)
            strokeWidth = maxOf(2f, minDim * 0.004f)
        }
        for (i in 0 until nodeCount) {
            val angle = i * (2.0 * PI / nodeCount) + p * 0.45
            val nx = cx + cos(angle).toFloat() * orbitR
            val ny = cy + sin(angle).toFloat() * orbitR
            canvas.drawLine(cx, cy, nx, ny, spokePaint)
            canvas.drawCircle(nx, ny, nodeR, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(34, 16, 8) })
            canvas.drawCircle(nx, ny, nodeR, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = maxOf(2.5f, minDim * 0.006f); color = WARM_ORANGE
            })
            // Simple user icon inside circle
            canvas.drawCircle(nx, ny - nodeR * 0.22f, nodeR * 0.26f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = WARM_AMBER })
            canvas.drawArc(
                RectF(nx - nodeR * 0.48f, ny + nodeR * 0.05f, nx + nodeR * 0.48f, ny + nodeR * 0.85f),
                180f, 180f, true,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = WARM_AMBER },
            )
        }

        // Cute friendly waving character in center
        drawFriendlyWarmCharacter(canvas, cx, rect.bottom - rect.height() * 0.14f, rect.height() * 0.62f, waving = true, eyesClosed = false, p = p)

        // Floating pill badge (Simple / Not Easy)
        val isPositive = p < 0.58f
        val badgeText = if (isPositive) "✓  Simple" else "✕  Rare"
        val badgeCol = if (isPositive) WARM_GREEN else WARM_RED
        val bw = rect.width() * 0.34f
        val bh = minDim * 0.088f
        val bx = rect.left + rect.width() * 0.05f
        val by = rect.bottom - bh - rect.height() * 0.02f
        canvas.drawRoundRect(
            RectF(bx, by, bx + bw, by + bh), bh * 0.5f, bh * 0.5f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(18, 22, 20) },
        )
        canvas.drawRoundRect(
            RectF(bx, by, bx + bw, by + bh), bh * 0.5f, bh * 0.5f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = maxOf(2.5f, minDim * 0.005f); color = badgeCol
            },
        )
        canvas.drawText(
            badgeText, bx + bw * 0.5f, by + bh * 0.66f,
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE; textSize = minDim * 0.042f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            },
        )
    }

    private fun drawWarmLaptopProgress(canvas: Canvas, rect: RectF, minDim: Float, p: Float) {
        val cx = rect.centerX()
        val deskY = rect.bottom - rect.height() * 0.24f

        // Character sitting calmly focused
        drawFriendlyWarmCharacter(canvas, cx, deskY + rect.height() * 0.16f, rect.height() * 0.66f, waving = false, eyesClosed = false, p = p)

        // Sleek desk + glowing laptop front
        canvas.drawRoundRect(
            RectF(rect.left + rect.width() * 0.08f, deskY, rect.right - rect.width() * 0.08f, deskY + minDim * 0.032f),
            minDim * 0.015f, minDim * 0.015f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(108, 62, 24) },
        )
        val lapW = rect.width() * 0.30f
        val lapH = lapW * 0.62f
        val lapRect = RectF(cx - lapW * 0.5f, deskY - lapH, cx + lapW * 0.5f, deskY)
        canvas.drawRoundRect(lapRect, minDim * 0.02f, minDim * 0.02f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(22, 34, 48) })
        canvas.drawRoundRect(lapRect, minDim * 0.02f, minDim * 0.02f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = maxOf(2.5f, minDim * 0.005f); color = Color.rgb(185, 222, 245)
        })
        // Screen code lines
        val lp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(138, 208, 245); strokeWidth = maxOf(2f, minDim * 0.005f); strokeCap = Paint.Cap.ROUND }
        for (i in 0 until 3) {
            val ly = lapRect.top + lapH * (0.28f + i * 0.22f)
            canvas.drawLine(lapRect.left + lapW * 0.18f, ly, lapRect.left + lapW * (0.68f + (i % 2) * 0.14f), ly, lp)
        }

        // Live animated percentage progress bar underneath the desk
        val pct = (4 + (p * 94f).toInt()).coerceIn(4, 98)
        canvas.drawText(
            "কাজ চলছে… $pct%", cx, deskY + minDim * 0.095f,
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = WARM_AMBER; textSize = minDim * 0.044f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            },
        )
        val barRect = RectF(rect.left + rect.width() * 0.10f, deskY + minDim * 0.118f, rect.right - rect.width() * 0.10f, deskY + minDim * 0.156f)
        canvas.drawRoundRect(barRect, barRect.height() * 0.5f, barRect.height() * 0.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(26, 14, 6) })
        val fillW = (barRect.width() * (pct / 100f)).coerceAtLeast(barRect.height())
        canvas.drawRoundRect(
            RectF(barRect.left, barRect.top, barRect.left + fillW, barRect.bottom),
            barRect.height() * 0.5f, barRect.height() * 0.5f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = WARM_ORANGE },
        )
    }

    private fun drawWarmClockSpeechScene(canvas: Canvas, rect: RectF, minDim: Float, p: Float) {
        val cx = rect.centerX()
        val cy = rect.centerY() - rect.height() * 0.08f
        val r = min(rect.width(), rect.height()) * 0.36f

        // Giant dark analog ticking clock behind character
        canvas.drawCircle(cx, cy, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(38, 18, 6) })
        canvas.drawCircle(cx, cy, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = maxOf(4f, minDim * 0.01f); color = WARM_ORANGE
        })
        val tickP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = WARM_AMBER; strokeWidth = maxOf(2f, minDim * 0.005f); strokeCap = Paint.Cap.ROUND }
        for (i in 0 until 12) {
            val a = i * 30.0 * PI / 180.0
            canvas.drawLine(
                cx + cos(a).toFloat() * r * 0.80f, cy + sin(a).toFloat() * r * 0.80f,
                cx + cos(a).toFloat() * r * 0.90f, cy + sin(a).toFloat() * r * 0.90f, tickP,
            )
        }
        val minA = (-90.0 + p * 270.0) * PI / 180.0
        canvas.drawLine(cx, cy, cx + cos(minA).toFloat() * r * 0.72f, cy + sin(minA).toFloat() * r * 0.72f, tickP.apply { strokeWidth = maxOf(4f, minDim * 0.01f) })
        canvas.drawLine(cx, cy, cx, cy - r * 0.48f, tickP.apply { strokeWidth = maxOf(5f, minDim * 0.012f) })

        // Calm closed-eye smiling character
        drawFriendlyWarmCharacter(canvas, cx, rect.bottom - rect.height() * 0.06f, rect.height() * 0.56f, waving = false, eyesClosed = true, p = p)

        // Floating speech bubble with red X crossing it out (silent patience!)
        val bx = cx + rect.width() * 0.24f
        val by = rect.top + rect.height() * 0.14f
        val bRect = RectF(bx - rect.width() * 0.18f, by - minDim * 0.07f, bx + rect.width() * 0.18f, by + minDim * 0.07f)
        canvas.drawRoundRect(bRect, minDim * 0.03f, minDim * 0.03f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(255, 248, 236) })
        canvas.drawText(
            "অসম্মান!", bRect.centerX(), bRect.centerY() + minDim * 0.018f,
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(32, 16, 8); textSize = minDim * 0.044f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            },
        )
        if (p > 0.30f) {
            val cross = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = WARM_RED; strokeWidth = maxOf(5f, minDim * 0.012f); strokeCap = Paint.Cap.ROUND
            }
            val xProg = easeOutCubic(((p - 0.30f) / 0.25f).coerceIn(0f, 1f))
            canvas.drawLine(bRect.left + 8f, bRect.top + 8f, bRect.left + 8f + (bRect.width() - 16f) * xProg, bRect.top + 8f + (bRect.height() - 16f) * xProg, cross)
            canvas.drawLine(bRect.right - 8f, bRect.top + 8f, bRect.right - 8f - (bRect.width() - 16f) * xProg, bRect.top + 8f + (bRect.height() - 16f) * xProg, cross)
        }
    }

    private fun drawWarmOutroCtaCard(canvas: Canvas, w: Float, h: Float, minDim: Float, headline: String, entry: Float) {
        val cx = w * 0.5f
        val cardW = w * 0.78f
        val cardH = minDim * 0.44f
        val cardRect = RectF(cx - cardW * 0.5f, h * 0.46f - cardH * 0.5f, cx + cardW * 0.5f, h * 0.46f + cardH * 0.5f)
        canvas.drawRoundRect(cardRect, minDim * 0.055f, minDim * 0.055f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(235, 18, 10, 6) })
        canvas.drawRoundRect(cardRect, minDim * 0.055f, minDim * 0.055f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = maxOf(3f, minDim * 0.007f); color = WARM_AMBER
        })
        canvas.drawText(
            headline.ifBlank { "তুমি কি তাদের একজন?" }.take(24),
            cx, cardRect.top + cardH * 0.36f,
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = WARM_ORANGE; textSize = minDim * 0.062f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            },
        )
        val btnW = cardW * 0.62f * entry.coerceAtLeast(0.7f)
        val btnH = minDim * 0.115f
        val btnRect = RectF(cx - btnW * 0.5f, cardRect.bottom - btnH - cardH * 0.14f, cx + btnW * 0.5f, cardRect.bottom - cardH * 0.14f)
        canvas.drawRoundRect(btnRect, btnH * 0.5f, btnH * 0.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = WARM_ORANGE })
        canvas.drawText(
            "▶  ফলো করো", cx, btnRect.centerY() + minDim * 0.02f,
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE; textSize = minDim * 0.052f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            },
        )
    }

    private fun drawFriendlyWarmCharacter(
        canvas: Canvas,
        cx: Float,
        feetY: Float,
        height: Float,
        waving: Boolean,
        eyesClosed: Boolean,
        p: Float,
    ) {
        val headR = height * 0.19f
        val bodyTop = feetY - height * 0.62f
        val headCy = bodyTop - headR * 0.78f
        val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK; style = Paint.Style.STROKE; strokeWidth = maxOf(3f, height * 0.015f)
        }
        val skin = Color.rgb(232, 206, 178)
        val hoodie = Color.rgb(104, 38, 42)
        val pants = Color.rgb(34, 34, 38)

        // Arms
        val armPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = hoodie; strokeWidth = headR * 0.44f; strokeCap = Paint.Cap.ROUND }
        canvas.drawLine(cx - headR * 0.9f, bodyTop + headR * 0.35f, cx - headR * 1.15f, bodyTop + headR * 1.45f, armPaint)
        if (waving) {
            val wave = sin(p * PI * 6.0).toFloat() * headR * 0.25f
            canvas.drawLine(cx + headR * 0.9f, bodyTop + headR * 0.35f, cx + headR * 1.55f + wave, headCy + headR * 0.2f, armPaint)
            canvas.drawCircle(cx + headR * 1.55f + wave, headCy + headR * 0.2f, headR * 0.22f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = skin })
        } else {
            canvas.drawLine(cx + headR * 0.9f, bodyTop + headR * 0.35f, cx + headR * 1.15f, bodyTop + headR * 1.45f, armPaint)
        }

        // Legs
        val legRectL = RectF(cx - headR * 0.72f, feetY - height * 0.24f, cx - headR * 0.14f, feetY)
        val legRectR = RectF(cx + headR * 0.14f, feetY - height * 0.24f, cx + headR * 0.72f, feetY)
        canvas.drawRoundRect(legRectL, headR * 0.15f, headR * 0.15f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pants })
        canvas.drawRoundRect(legRectR, headR * 0.15f, headR * 0.15f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pants })

        // Hoodie torso + pocket
        val bodyRect = RectF(cx - headR * 1.05f, bodyTop, cx + headR * 1.05f, feetY - height * 0.20f)
        canvas.drawRoundRect(bodyRect, headR * 0.35f, headR * 0.35f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = hoodie })
        canvas.drawRoundRect(bodyRect, headR * 0.35f, headR * 0.35f, outline)

        // Hair cap & face
        canvas.drawCircle(cx, headCy, headR * 1.04f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(34, 24, 18) })
        canvas.drawCircle(cx, headCy + headR * 0.08f, headR * 0.92f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = skin })
        canvas.drawCircle(cx, headCy + headR * 0.08f, headR * 0.92f, outline)
        // Top hair arc
        canvas.drawArc(
            RectF(cx - headR * 0.96f, headCy - headR * 0.92f, cx + headR * 0.96f, headCy + headR * 0.25f),
            180f, 180f, true, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(34, 24, 18) },
        )

        // Eyes & calm smile
        val eyeP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; strokeWidth = maxOf(3f, headR * 0.11f); style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
        if (eyesClosed) {
            canvas.drawArc(RectF(cx - headR * 0.48f, headCy - headR * 0.05f, cx - headR * 0.12f, headCy + headR * 0.18f), 10f, 160f, false, eyeP)
            canvas.drawArc(RectF(cx + headR * 0.12f, headCy - headR * 0.05f, cx + headR * 0.48f, headCy + headR * 0.18f), 10f, 160f, false, eyeP)
        } else {
            canvas.drawCircle(cx - headR * 0.32f, headCy + headR * 0.02f, headR * 0.11f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK })
            canvas.drawCircle(cx + headR * 0.32f, headCy + headR * 0.02f, headR * 0.11f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK })
        }
        canvas.drawArc(RectF(cx - headR * 0.28f, headCy + headR * 0.24f, cx + headR * 0.28f, headCy + headR * 0.56f), 10f, 160f, false, eyeP)
    }

    // ═══════════════════════════════════════════════════════════════════════════
    // SHARED VECTOR PRIMITIVES & KEYWORD HIGHLIGHT CAPTIONS
    // ═══════════════════════════════════════════════════════════════════════════

    private fun drawKeywordCaption(
        canvas: Canvas,
        w: Float,
        centerY: Float,
        minDim: Float,
        text: String,
        highlightColor: Int,
        p: Float,
        textSizeRatio: Float,
        bold: Boolean,
        boxed: Boolean,
    ) {
        val allWords = text.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (allWords.isEmpty()) return

        val phraseSize = if (boxed) 9 else 5
        val activeGlobal = (p * allWords.size).toInt().coerceIn(0, allWords.lastIndex)
        val phraseStart = (activeGlobal / phraseSize) * phraseSize
        val slice = allWords.subList(phraseStart, (phraseStart + phraseSize).coerceAtMost(allWords.size))
        val activeLocal = (activeGlobal - phraseStart).coerceIn(0, slice.lastIndex)

        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = minDim * textSizeRatio
            typeface = Typeface.create(Typeface.DEFAULT, if (bold) Typeface.BOLD else Typeface.NORMAL)
            if (!boxed) setShadowLayer(minDim * 0.016f, 0f, minDim * 0.004f, Color.BLACK)
        }
        val spaceW = paint.measureText(" ")
        val maxLineW = if (boxed) w * 0.78f else w * 0.86f
        val lines = mutableListOf<List<Pair<Int, String>>>()
        var curr = mutableListOf<Pair<Int, String>>()
        var currW = 0f
        slice.forEachIndexed { idx, word ->
            val ww = paint.measureText(word)
            val add = if (curr.isEmpty()) ww else spaceW + ww
            if (curr.isNotEmpty() && currW + add > maxLineW) {
                lines.add(curr)
                curr = mutableListOf(idx to word)
                currW = ww
            } else {
                curr.add(idx to word)
                currW += add
            }
        }
        if (curr.isNotEmpty()) lines.add(curr)

        val lineH = paint.textSize * 1.38f
        val totalH = lines.size * lineH

        if (boxed) {
            val padX = minDim * 0.055f
            val padY = minDim * 0.042f
            val boxRect = RectF(
                w * 0.07f,
                centerY - totalH * 0.5f - padY,
                w * 0.93f,
                centerY + totalH * 0.5f + padY,
            )
            canvas.drawRoundRect(
                boxRect, minDim * 0.04f, minDim * 0.04f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(232, 12, 8, 5) },
            )
            canvas.drawRoundRect(
                boxRect, minDim * 0.04f, minDim * 0.04f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE; strokeWidth = maxOf(2.5f, minDim * 0.005f)
                    color = WARM_AMBER
                },
            )
        }

        var baseline = centerY - totalH * 0.5f + paint.textSize * 0.92f
        for (line in lines) {
            val lw = line.sumOf { paint.measureText(it.second).toDouble() }.toFloat() + spaceW * (line.size - 1).coerceAtLeast(0)
            var x = w * 0.5f - lw * 0.5f
            for ((idx, word) in line) {
                paint.color = if (idx == activeLocal) highlightColor else Color.WHITE
                canvas.drawText(word, x, baseline, paint)
                x += paint.measureText(word) + spaceW
            }
            baseline += lineH
        }
    }

    private fun drawFloatingStars(canvas: Canvas, w: Float, h: Float, p: Float, seed: Int, tint: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        for (i in 0 until 26) {
            val sx = ((i * 53 + seed * 17) % 100) / 100f * w
            val sy = (((i * 71 + seed * 29) % 100) / 100f + p * 0.08f) % 1f * h
            val r = min(w, h) * (0.0025f + (i % 3) * 0.0018f)
            val twinkle = (0.35f + 0.65f * (sin(p * PI * 3.0 + i).toFloat() * 0.5f + 0.5f))
            paint.color = withAlpha(if (i % 5 == 0) tint else Color.WHITE, (twinkle * 165f).toInt())
            canvas.drawCircle(sx, sy, r, paint)
        }
    }

    private fun drawNoirGeometricPerson(canvas: Canvas, cx: Float, floorY: Float, h: Float, fill: Int, rim: Int) {
        val pFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fill }
        val pRim = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = rim; style = Paint.Style.STROKE; strokeWidth = maxOf(2f, h * 0.015f) }
        val headR = h * 0.12f
        val topY = floorY - h
        canvas.drawCircle(cx, topY + headR, headR, pFill)
        canvas.drawCircle(cx, topY + headR, headR, pRim)
        val torso = RectF(cx - headR * 1.4f, topY + headR * 2.2f, cx + headR * 1.4f, floorY - h * 0.36f)
        canvas.drawRoundRect(torso, headR * 0.25f, headR * 0.25f, pFill)
        canvas.drawRoundRect(torso, headR * 0.25f, headR * 0.25f, pRim)
        val legL = RectF(cx - headR * 0.85f, torso.bottom, cx - headR * 0.18f, floorY)
        val legR = RectF(cx + headR * 0.18f, torso.bottom, cx + headR * 0.85f, floorY)
        canvas.drawRect(legL, pFill); canvas.drawRect(legL, pRim)
        canvas.drawRect(legR, pFill); canvas.drawRect(legR, pRim)
    }

    private fun drawSideProfileHead(canvas: Canvas, cx: Float, cy: Float, r: Float, fillColor: Int, strokeColor: Int, strokeW: Float) {
        val path = Path().apply {
            moveTo(cx - r * 0.65f, cy + r * 0.98f)
            lineTo(cx - r * 0.62f, cy + r * 0.35f)
            quadTo(cx - r * 0.92f, cy - r * 0.10f, cx - r * 0.62f, cy - r * 0.62f)
            quadTo(cx - r * 0.12f, cy - r * 1.05f, cx + r * 0.45f, cy - r * 0.68f)
            lineTo(cx + r * 0.62f, cy - r * 0.24f)
            lineTo(cx + r * 0.88f, cy + r * 0.04f) // nose tip
            lineTo(cx + r * 0.64f, cy + r * 0.14f)
            lineTo(cx + r * 0.66f, cy + r * 0.34f) // lips
            lineTo(cx + r * 0.56f, cy + r * 0.52f) // chin
            lineTo(cx + r * 0.25f, cy + r * 0.62f)
            lineTo(cx + r * 0.25f, cy + r * 0.98f)
            close()
        }
        canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fillColor })
        canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = strokeW; color = strokeColor
        })
    }

    private fun drawGoldCrown(canvas: Canvas, cx: Float, bottomY: Float, w: Float, h: Float) {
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
        canvas.drawPath(crown, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = NOIR_GOLD })
    }

    private fun drawChessPiece(canvas: Canvas, cx: Float, floorY: Float, h: Float, isKing: Boolean, rimColor: Int) {
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(34, 38, 48) }
        val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = rimColor; style = Paint.Style.STROKE; strokeWidth = maxOf(2f, h * 0.018f) }
        val baseW = h * 0.52f
        val body = Path().apply {
            moveTo(cx - baseW * 0.5f, floorY)
            lineTo(cx + baseW * 0.5f, floorY)
            lineTo(cx + baseW * 0.22f, floorY - h * 0.68f)
            lineTo(cx - baseW * 0.22f, floorY - h * 0.68f)
            close()
        }
        canvas.drawPath(body, fill); canvas.drawPath(body, rim)
        val topR = baseW * (if (isKing) 0.26f else 0.24f)
        canvas.drawCircle(cx, floorY - h * 0.76f, topR, fill)
        canvas.drawCircle(cx, floorY - h * 0.76f, topR, rim)
        if (isKing) {
            val crossP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = rimColor; strokeWidth = maxOf(3f, h * 0.025f); strokeCap = Paint.Cap.ROUND }
            val topY = floorY - h * 0.76f - topR
            canvas.drawLine(cx, topY, cx, topY - h * 0.16f, crossP)
            canvas.drawLine(cx - h * 0.06f, topY - h * 0.10f, cx + h * 0.06f, topY - h * 0.10f, crossP)
        }
    }

    private fun drawCornerBrackets(canvas: Canvas, r: RectF, len: Float, color: Int, strokeW: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; strokeWidth = strokeW; strokeCap = Paint.Cap.SQUARE }
        canvas.drawLine(r.left, r.top, r.left + len, r.top, p)
        canvas.drawLine(r.left, r.top, r.left, r.top + len, p)
        canvas.drawLine(r.right - len, r.top, r.right, r.top, p)
        canvas.drawLine(r.right, r.top, r.right, r.top + len, p)
        canvas.drawLine(r.left, r.bottom, r.left + len, r.bottom, p)
        canvas.drawLine(r.left, r.bottom - len, r.left, r.bottom, p)
        canvas.drawLine(r.right - len, r.bottom, r.right, r.bottom, p)
        canvas.drawLine(r.right, r.bottom - len, r.right, r.bottom, p)
    }

    private fun easeOutCubic(x: Float): Float {
        val inv = 1f - x.coerceIn(0f, 1f)
        return 1f - inv * inv * inv
    }

    private fun blendColor(a: Int, b: Int, t: Float): Int {
        val f = t.coerceIn(0f, 1f)
        return Color.rgb(
            (Color.red(a) + (Color.red(b) - Color.red(a)) * f).toInt(),
            (Color.green(a) + (Color.green(b) - Color.green(a)) * f).toInt(),
            (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * f).toInt(),
        )
    }

    private fun withAlpha(color: Int, alpha: Int): Int {
        return Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
    }
}
