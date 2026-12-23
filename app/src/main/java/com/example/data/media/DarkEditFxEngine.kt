package com.example.data.media

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.example.data.model.SceneBeatRole
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * Free real-time procedural animation & CapCut-style edit FX engine for Dark Edit videos.
 * Works identically inside live preview and MP4 export (zero paid APIs required).
 */
object DarkEditFxEngine {

    enum class ProceduralMotif {
        GLOWING_EYES,
        CRIMSON_CLOCK,
        FLOATING_WATER_EYES,
        BLINDFOLD_CROWD,
        CRIMSON_CORRIDOR,
        MIRROR_SHADOW,
    }

    data class BeatCameraTransform(
        val zoom: Float,
        val shakeX: Float,
        val shakeY: Float,
        val rotationDeg: Float,
    )

    fun computeBeatCamera(
        p: Float,
        beatRole: SceneBeatRole,
        sceneNumber: Int,
        minDim: Float,
    ): BeatCameraTransform {
        val highEnergy = beatRole == SceneBeatRole.HOOK ||
            beatRole == SceneBeatRole.CLIMAX ||
            beatRole == SceneBeatRole.TENSION

        // Crisp velocity zoom-punch on entry + subtle heartbeat pulse
        val entryDecay = (1f - (p / 0.22f).coerceIn(0f, 1f)).pow(2.4f)
        val punchZoom = if (highEnergy) 0.13f * entryDecay else 0.06f * entryDecay
        val heartbeat = if (highEnergy) {
            (sin(p * PI * 4.0).toFloat().coerceAtLeast(0f)).pow(4f) * 0.022f
        } else {
            sin(p * PI * 2.0).toFloat() * 0.008f
        }

        // Decaying micro camera shake on dramatic entries
        val shakeAmp = if (highEnergy) minDim * 0.014f * entryDecay else minDim * 0.004f * entryDecay
        val shakeX = sin((p * 62f + sceneNumber * 1.9f).toDouble()).toFloat() * shakeAmp
        val shakeY = cos((p * 54f + sceneNumber * 2.7f).toDouble()).toFloat() * shakeAmp * 0.65f

        // Tiny moody Dutch tilt settling smoothly to level
        val dir = if (sceneNumber % 2 == 0) 1f else -1f
        val rot = if (highEnergy) dir * 1.6f * entryDecay else dir * 0.6f * entryDecay

        return BeatCameraTransform(
            zoom = 1f + punchZoom + heartbeat,
            shakeX = shakeX,
            shakeY = shakeY,
            rotationDeg = rot,
        )
    }

    fun selectMotif(sceneNumber: Int, narrationText: String, beatRole: SceneBeatRole): ProceduralMotif {
        val lower = narrationText.lowercase()
        return when {
            "সময়" in lower || "সেকেন্ড" in lower || "অপেক্ষা" in lower || "time" in lower || "wait" in lower || "second" in lower ->
                ProceduralMotif.CRIMSON_CLOCK
            "চোখ" in lower || "তাকা" in lower || "eye" in lower || "stare" in lower || "look" in lower ->
                if (sceneNumber % 2 == 0) ProceduralMotif.GLOWING_EYES else ProceduralMotif.FLOATING_WATER_EYES
            "মনোযোগ" in lower || "watch" in lower || "focus" in lower || "attention" in lower ->
                ProceduralMotif.FLOATING_WATER_EYES
            "আলাদা" in lower || "অন্যদের" in lower || "crowd" in lower || "different" in lower || "alone" in lower ->
                ProceduralMotif.BLINDFOLD_CROWD
            "আয়না" in lower || "নিজে" in lower || "ভয়" in lower || "shadow" in lower || "mirror" in lower || "nervous" in lower ->
                ProceduralMotif.MIRROR_SHADOW
            "রহস্য" in lower || "গোপন" in lower || "পথ" in lower || "কণ্ঠ" in lower || "voice" in lower || "secret" in lower || "mystery" in lower ->
                ProceduralMotif.CRIMSON_CORRIDOR
            beatRole == SceneBeatRole.HOOK -> ProceduralMotif.GLOWING_EYES
            beatRole == SceneBeatRole.CLIMAX -> ProceduralMotif.CRIMSON_CORRIDOR
            beatRole == SceneBeatRole.OUTRO -> ProceduralMotif.BLINDFOLD_CROWD
            else -> ProceduralMotif.entries[sceneNumber % ProceduralMotif.entries.size]
        }
    }

    fun drawProceduralScene(
        canvas: Canvas,
        rect: RectF,
        motif: ProceduralMotif,
        p: Float,
        cyan: Int,
        crimson: Int,
        sceneNumber: Int,
    ) {
        when (motif) {
            ProceduralMotif.GLOWING_EYES -> drawGlowingEyesScene(canvas, rect, p, crimson)
            ProceduralMotif.CRIMSON_CLOCK -> drawCrimsonClockScene(canvas, rect, p, crimson)
            ProceduralMotif.FLOATING_WATER_EYES -> drawFloatingWaterEyesScene(canvas, rect, p, cyan)
            ProceduralMotif.BLINDFOLD_CROWD -> drawBlindfoldCrowdScene(canvas, rect, p, crimson, cyan)
            ProceduralMotif.CRIMSON_CORRIDOR -> drawCrimsonCorridorScene(canvas, rect, p, crimson)
            ProceduralMotif.MIRROR_SHADOW -> drawMirrorShadowScene(canvas, rect, p, cyan, crimson, sceneNumber)
        }
    }

    fun drawAmbientEmbers(
        canvas: Canvas,
        rect: RectF,
        p: Float,
        accent: Int,
        sceneNumber: Int,
    ) {
        val count = 18
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        for (i in 0 until count) {
            val seed = (i * 37 + sceneNumber * 13) % 100
            val baseX = (seed / 100f)
            val driftX = sin((p * 2.2f + i * 0.9f).toDouble()).toFloat() * 0.03f
            val yFrac = ((seed * 0.73f + p * (0.28f + (i % 4) * 0.08f)) % 1f)
            val x = rect.left + (baseX + driftX).coerceIn(0f, 1f) * rect.width()
            val y = rect.bottom - yFrac * rect.height()
            val r = rect.height() * (0.004f + (i % 3) * 0.0025f)
            val fade = sin(yFrac * PI).toFloat().coerceIn(0f, 1f)
            val col = if (i % 3 == 0) accent else Color.WHITE
            paint.color = withAlpha(col, (fade * 120f).toInt())
            canvas.drawCircle(x, y, r, paint)
        }
    }

    fun drawRgbGlitchAccent(
        canvas: Canvas,
        rect: RectF,
        p: Float,
        beatRole: SceneBeatRole,
        cyan: Int,
        crimson: Int,
        sceneNumber: Int,
    ) {
        val isEntryBurst = p < 0.14f
        val isMidFlicker = (beatRole == SceneBeatRole.CLIMAX || beatRole == SceneBeatRole.TENSION) &&
            p in 0.48f..0.55f
        if (!isEntryBurst && !isMidFlicker) return

        val intensity = if (isEntryBurst) {
            (1f - p / 0.14f).pow(1.6f)
        } else {
            sin(((p - 0.48f) / 0.07f) * PI).toFloat() * 0.7f
        }
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val strips = 5
        for (i in 0 until strips) {
            val hSeed = ((i * 53 + sceneNumber * 19 + (p * 40f).toInt() * 7) % 100) / 100f
            val y = rect.top + hSeed * rect.height()
            val bh = rect.height() * (0.006f + (i % 3) * 0.005f)
            val offset = (if (i % 2 == 0) -1f else 1f) * rect.width() * 0.03f * intensity
            barPaint.color = withAlpha(if (i % 2 == 0) cyan else crimson, (intensity * 95f).toInt())
            canvas.drawRect(rect.left + offset, y, rect.right + offset, y + bh, barPaint)
        }
    }

    fun drawBeatTransition(
        canvas: Canvas,
        rect: RectF,
        p: Float,
        sceneNumber: Int,
        beatRole: SceneBeatRole,
        cyan: Int,
    ) {
        val useOrbFlash = beatRole == SceneBeatRole.CLIMAX ||
            beatRole == SceneBeatRole.HOOK ||
            sceneNumber % 3 == 2

        if (useOrbFlash && p < 0.16f) {
            // Soft incandescent white-cyan flash bloom like viral TikTok edit cuts
            val t = 1f - (p / 0.16f)
            val radius = maxOf(rect.width(), rect.height()) * (0.18f + (1f - t) * 0.75f)
            val grad = RadialGradient(
                rect.centerX(),
                rect.centerY(),
                radius,
                intArrayOf(
                    Color.argb((t * 215f).toInt().coerceIn(0, 255), 255, 255, 255),
                    withAlpha(cyan, (t * 90f).toInt()),
                    Color.TRANSPARENT,
                ),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(rect, Paint().apply { shader = grad })
        } else if (p < 0.12f) {
            val darkAlpha = ((1f - p / 0.12f) * 235f).toInt()
            canvas.drawRect(rect, Paint().apply { color = Color.argb(darkAlpha.coerceIn(0, 255), 0, 0, 0) })
        }

        if (p > 0.90f) {
            val darkAlpha = (((p - 0.90f) / 0.10f) * 225f).toInt()
            canvas.drawRect(rect, Paint().apply { color = Color.argb(darkAlpha.coerceIn(0, 255), 0, 0, 0) })
        }
    }

    /** Subtle moving red eye glint overlay on top of dark artwork for hypnotic hook/tension beats. */
    fun drawSubtleEyeGlowOverlay(
        canvas: Canvas,
        rect: RectF,
        p: Float,
        crimson: Int,
        beatRole: SceneBeatRole,
    ) {
        if (beatRole != SceneBeatRole.HOOK && beatRole != SceneBeatRole.TENSION) return
        val pulse = (0.35f + 0.65f * (sin(p * PI * 3.0).toFloat() * 0.5f + 0.5f))
        val eyeY = rect.top + rect.height() * 0.46f
        val gap = rect.width() * 0.052f
        val r = rect.height() * 0.055f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        for (sign in listOf(-1f, 1f)) {
            val ex = rect.centerX() + sign * gap
            paint.shader = RadialGradient(
                ex, eyeY, r,
                intArrayOf(withAlpha(crimson, (pulse * 75f).toInt()), Color.TRANSPARENT),
                null,
                Shader.TileMode.CLAMP,
            )
            canvas.drawCircle(ex, eyeY, r, paint)
        }
    }

    // --- Procedural Dark Edit Scenes (inspired by the uploaded viral TikTok psychology edit) ---

    private fun drawGlowingEyesScene(canvas: Canvas, rect: RectF, p: Float, crimson: Int) {
        val bg = RadialGradient(
            rect.centerX(), rect.centerY() * 0.96f, rect.width() * 0.68f,
            intArrayOf(Color.rgb(18, 28, 42), Color.rgb(6, 9, 15), Color.BLACK),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(rect, Paint().apply { shader = bg })

        // Dark hooded head silhouette
        val headW = rect.width() * 0.28f
        val headH = rect.height() * 0.68f
        val silPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(4, 5, 9) }
        canvas.drawOval(
            RectF(rect.centerX() - headW * 0.5f, rect.centerY() - headH * 0.44f, rect.centerX() + headW * 0.5f, rect.centerY() + headH * 0.58f),
            silPaint,
        )
        canvas.drawOval(
            RectF(rect.centerX() - headW * 0.98f, rect.bottom - headH * 0.42f, rect.centerX() + headW * 0.98f, rect.bottom + headH * 0.45f),
            silPaint,
        )

        // Blinking twin crimson eyes + eerie horizontal light flare
        val blinkFactor = when {
            p in 0.40f..0.44f -> 0.15f
            p in 0.44f..0.48f -> 1f
            else -> 0.72f + 0.28f * sin(p * PI * 3.0).toFloat()
        }
        val eyeY = rect.centerY() - rect.height() * 0.04f
        val eyeGap = rect.width() * 0.068f
        val glowR = rect.height() * (0.14f + 0.03f * sin(p * PI * 4.0).toFloat())
        val eyePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(245, 255, 210, 200) }
        for (sign in listOf(-1f, 1f)) {
            val ex = rect.centerX() + sign * eyeGap
            eyePaint.shader = RadialGradient(
                ex, eyeY, glowR,
                intArrayOf(
                    withAlpha(crimson, (215 * blinkFactor).toInt()),
                    withAlpha(crimson, (90 * blinkFactor).toInt()),
                    Color.TRANSPARENT,
                ),
                floatArrayOf(0f, 0.40f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawCircle(ex, eyeY, glowR, eyePaint)
            val rw = rect.width() * 0.022f
            val rh = rect.height() * 0.016f * blinkFactor
            canvas.drawOval(RectF(ex - rw, eyeY - rh, ex + rw, eyeY + rh), corePaint)
        }
    }

    private fun drawCrimsonClockScene(canvas: Canvas, rect: RectF, p: Float, crimson: Int) {
        val bg = RadialGradient(
            rect.centerX(), rect.top + rect.height() * 0.38f, rect.width() * 0.65f,
            intArrayOf(Color.rgb(90, 8, 12), Color.rgb(18, 4, 6), Color.BLACK),
            floatArrayOf(0f, 0.56f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(rect, Paint().apply { shader = bg })

        val cx = rect.centerX()
        val cy = rect.top + rect.height() * 0.39f
        val r = min(rect.width(), rect.height()) * 0.28f

        // Glowing clock face
        canvas.drawCircle(
            cx, cy, r * 1.45f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    cx, cy, r * 1.45f,
                    intArrayOf(withAlpha(crimson, 145), Color.TRANSPARENT),
                    null, Shader.TileMode.CLAMP,
                )
            },
        )
        canvas.drawCircle(cx, cy, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(225, 22, 22) })
        canvas.drawCircle(
            cx, cy, r,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = r * 0.08f
                color = Color.rgb(28, 4, 4)
            },
        )

        // Hour ticks
        val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            strokeWidth = r * 0.045f
            strokeCap = Paint.Cap.ROUND
        }
        for (i in 0 until 12) {
            val a = (i * 30.0) * PI / 180.0
            canvas.drawLine(
                cx + cos(a).toFloat() * r * 0.72f,
                cy + sin(a).toFloat() * r * 0.72f,
                cx + cos(a).toFloat() * r * 0.88f,
                cy + sin(a).toFloat() * r * 0.88f,
                tickPaint,
            )
        }

        // Rotating hands
        val minAngle = (-90.0 + p * 180.0) * PI / 180.0
        val hrAngle = (-145.0 + p * 18.0) * PI / 180.0
        canvas.drawLine(cx, cy, cx + cos(hrAngle).toFloat() * r * 0.45f, cy + sin(hrAngle).toFloat() * r * 0.45f, tickPaint.apply { strokeWidth = r * 0.08f })
        canvas.drawLine(cx, cy, cx + cos(minAngle).toFloat() * r * 0.68f, cy + sin(minAngle).toFloat() * r * 0.68f, tickPaint.apply { strokeWidth = r * 0.055f })
        canvas.drawCircle(cx, cy, r * 0.08f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK })

        // Observing foreground silhouette at bottom
        val headR = rect.height() * 0.14f
        val silPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(8, 2, 3) }
        canvas.drawCircle(cx, rect.bottom - headR * 1.15f, headR, silPaint)
        canvas.drawOval(RectF(cx - headR * 2.2f, rect.bottom - headR * 0.4f, cx + headR * 2.2f, rect.bottom + headR * 1.8f), silPaint)
    }

    private fun drawFloatingWaterEyesScene(canvas: Canvas, rect: RectF, p: Float, cyan: Int) {
        canvas.drawColor(Color.rgb(4, 10, 18))
        val cx = rect.centerX()
        val waterY = rect.bottom - rect.height() * 0.24f

        // Expanding dark water ripples
        val ripplePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = maxOf(1.5f, rect.height() * 0.008f)
        }
        for (i in 0 until 5) {
            val phase = (p + i * 0.2f) % 1f
            val rx = rect.width() * (0.08f + phase * 0.34f)
            val ry = rect.height() * (0.03f + phase * 0.11f)
            ripplePaint.color = withAlpha(Color.WHITE, ((1f - phase) * 145f).toInt())
            canvas.drawOval(RectF(cx - rx, waterY - ry, cx + rx, waterY + ry), ripplePaint)
        }

        // Tiny crouched silhouette center
        val silPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(200, 215, 228) }
        canvas.drawOval(RectF(cx - rect.width() * 0.055f, waterY - rect.height() * 0.08f, cx + rect.width() * 0.055f, waterY + rect.height() * 0.02f), silPaint)

        // Floating surreal white watching eyes hovering above
        val positions = listOf(
            Triple(0.22f, 0.34f, 0.052f),
            Triple(0.39f, 0.19f, 0.036f),
            Triple(0.56f, 0.42f, 0.044f),
            Triple(0.75f, 0.26f, 0.056f),
            Triple(0.84f, 0.48f, 0.032f),
        )
        val scleraPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(232, 238, 245) }
        val pupilPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(6, 10, 16) }
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(cyan, 55) }
        positions.forEachIndexed { idx, (xf, yf, rf) ->
            val bob = sin((p * PI * 2.0 + idx * 1.3)).toFloat() * rect.height() * 0.025f
            val ex = rect.left + xf * rect.width()
            val ey = rect.top + yf * rect.height() + bob
            val erx = rect.width() * rf
            val ery = erx * 0.56f
            canvas.drawOval(RectF(ex - erx * 1.3f, ey - ery * 1.35f, ex + erx * 1.3f, ey + ery * 1.35f), glowPaint)
            canvas.drawOval(RectF(ex - erx, ey - ery, ex + erx, ey + ery), scleraPaint)
            val lookX = (cx - ex) * 0.08f
            val lookY = (waterY - ey) * 0.08f
            canvas.drawCircle(ex + lookX, ey + lookY, ery * 0.52f, pupilPaint)
        }
    }

    private fun drawBlindfoldCrowdScene(canvas: Canvas, rect: RectF, p: Float, crimson: Int, cyan: Int) {
        canvas.drawColor(Color.rgb(6, 8, 11))
        val floorY = rect.bottom - rect.height() * 0.14f
        canvas.drawRect(rect.left, floorY, rect.right, rect.bottom, Paint().apply { color = Color.rgb(18, 20, 25) })

        val crowdPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(46, 56, 62) }
        val bandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = crimson }
        val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }

        // Marching blindfolded silhouettes drifting right
        for (i in 0 until 7) {
            val baseX = rect.left + rect.width() * (0.06f + i * 0.14f) + p * rect.width() * 0.05f
            val stride = sin((p * PI * 4.0 + i * 0.9)).toFloat() * rect.height() * 0.025f
            val topY = floorY - rect.height() * (0.40f + (i % 2) * 0.08f)
            val isHero = i == 4
            val pnt = if (isHero) whitePaint else crowdPaint
            if (isHero) {
                canvas.drawCircle(
                    baseX, topY + rect.height() * 0.18f, rect.height() * 0.24f,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = RadialGradient(
                            baseX, topY + rect.height() * 0.18f, rect.height() * 0.24f,
                            intArrayOf(withAlpha(cyan, 95), Color.TRANSPARENT), null, Shader.TileMode.CLAMP,
                        )
                    },
                )
            }
            val headR = rect.height() * 0.065f
            canvas.drawCircle(baseX, topY, headR, pnt)
            // Red blindfold band
            canvas.drawRect(baseX - headR * 1.08f, topY - headR * 0.22f, baseX + headR * 1.08f, topY + headR * 0.20f, bandPaint)
            // Torso
            canvas.drawRoundRect(
                RectF(baseX - headR * 0.65f, topY + headR, baseX + headR * 0.65f, floorY - headR * 1.4f),
                headR * 0.35f, headR * 0.35f, pnt,
            )
            // Legs
            val legPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = pnt.color
                strokeWidth = headR * 0.42f
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawLine(baseX - headR * 0.2f, floorY - headR * 1.5f, baseX - headR * 0.4f + stride, floorY, legPaint)
            canvas.drawLine(baseX + headR * 0.2f, floorY - headR * 1.5f, baseX + headR * 0.4f - stride, floorY, legPaint)
        }
    }

    private fun drawCrimsonCorridorScene(canvas: Canvas, rect: RectF, p: Float, crimson: Int) {
        canvas.drawColor(Color.rgb(18, 4, 14))
        val cx = rect.centerX()
        val cy = rect.centerY()
        val doorScale = 0.20f + 0.12f * p
        val dw = rect.width() * doorScale
        val dh = rect.height() * (0.48f + 0.20f * p)

        // Glowing doorway ahead
        canvas.drawRect(
            cx - dw * 0.5f, cy - dh * 0.5f, cx + dw * 0.5f, cy + dh * 0.5f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    cx, cy, maxOf(dw, dh) * 1.1f,
                    intArrayOf(Color.rgb(255, 225, 240), withAlpha(crimson, 185), Color.rgb(36, 4, 22)),
                    floatArrayOf(0f, 0.38f, 1f), Shader.TileMode.CLAMP,
                )
            },
        )

        // Perspective receding corridor pillars
        val pillarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(12, 2, 10) }
        val trimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(crimson, 115)
            strokeWidth = maxOf(1.5f, rect.width() * 0.004f)
        }
        for (i in 0 until 4) {
            val depth = ((i * 0.25f + p * 0.25f) % 1f)
            val span = 0.15f + depth * 0.42f
            for (sign in listOf(-1f, 1f)) {
                val x = cx + sign * rect.width() * span
                val pw = rect.width() * (0.015f + depth * 0.04f)
                canvas.drawRect(x - pw * 0.5f, rect.top, x + pw * 0.5f, rect.bottom, pillarPaint)
                canvas.drawLine(x - sign * pw * 0.5f, rect.top, x - sign * pw * 0.5f, rect.bottom, trimPaint)
            }
        }

        // Lone walking silhouette into the light
        val figH = rect.height() * (0.38f + 0.08f * (1f - p))
        val figPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
        val figTop = rect.bottom - figH
        canvas.drawCircle(cx, figTop + figH * 0.14f, figH * 0.11f, figPaint)
        val path = Path().apply {
            moveTo(cx - figH * 0.20f, figTop + figH * 0.28f)
            lineTo(cx + figH * 0.20f, figTop + figH * 0.28f)
            lineTo(cx + figH * 0.15f, rect.bottom)
            lineTo(cx - figH * 0.15f, rect.bottom)
            close()
        }
        canvas.drawPath(path, figPaint)
    }

    private fun drawMirrorShadowScene(
        canvas: Canvas,
        rect: RectF,
        p: Float,
        cyan: Int,
        crimson: Int,
        sceneNumber: Int,
    ) {
        val bg = LinearGradient(
            rect.left, rect.top, rect.right, rect.bottom,
            intArrayOf(Color.rgb(6, 22, 26), Color.rgb(4, 10, 14), Color.rgb(22, 6, 12)),
            null, Shader.TileMode.CLAMP,
        )
        canvas.drawRect(rect, Paint().apply { shader = bg })

        val splitX = rect.centerX()
        val headR = rect.height() * 0.14f
        val leftX = splitX - rect.width() * 0.18f
        val rightX = splitX + rect.width() * 0.18f
        val headY = rect.centerY() - headR * 0.35f

        // Real figure (left)
        val realPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(12, 20, 26) }
        canvas.drawCircle(leftX, headY, headR, realPaint)
        canvas.drawOval(RectF(leftX - headR * 1.4f, headY + headR * 0.9f, leftX + headR * 1.4f, rect.bottom + headR), realPaint)

        // Shadow reflection (right) with eerie pulsing eye glow
        val pulse = 0.65f + 0.35f * sin(p * PI * 3.0).toFloat()
        val rimCol = if (sceneNumber % 2 == 0) cyan else crimson
        val shadowGlow = RadialGradient(
            rightX, headY, headR * 1.9f,
            intArrayOf(withAlpha(rimCol, (130 * pulse).toInt()), Color.TRANSPARENT),
            null, Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(rightX, headY, headR * 1.9f, Paint().apply { shader = shadowGlow })
        val mirrorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(6, 10, 14) }
        canvas.drawCircle(rightX, headY, headR, mirrorPaint)
        canvas.drawOval(RectF(rightX - headR * 1.5f, headY + headR * 0.9f, rightX + headR * 1.5f, rect.bottom + headR), mirrorPaint)
        // Twin glowing reflection eyes
        val eyePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(rimCol, (235 * pulse).toInt()) }
        canvas.drawCircle(rightX - headR * 0.32f, headY - headR * 0.08f, headR * 0.10f, eyePaint)
        canvas.drawCircle(rightX + headR * 0.32f, headY - headR * 0.08f, headR * 0.10f, eyePaint)

        // Glowing center mirror divider line
        canvas.drawLine(
            splitX, rect.top, splitX, rect.bottom,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = withAlpha(Color.WHITE, 95)
                strokeWidth = maxOf(1.5f, rect.width() * 0.004f)
            },
        )
    }

    private fun withAlpha(color: Int, alpha: Int): Int {
        return Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
    }
}
