package com.example.data.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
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
import com.example.data.model.CameraMovement
import com.example.data.model.MotionTemplate
import com.example.data.model.PsychologyAnimationType
import com.example.data.model.SceneItem
import com.example.data.model.TransitionType
import com.example.data.model.VisualStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

object MotionGraphicsRenderer {

    fun drawSceneFrame(
        canvas: Canvas,
        width: Int,
        height: Int,
        scene: SceneItem,
        visualStyle: VisualStyle,
        frames: List<Bitmap>,
        sceneProgress: Float, // 0f..1f
        globalProgress: Float, // 0f..1f
        sceneNumber: Int,
        totalScenes: Int,
        isRealClipsFocus: Boolean = false,
        headerTitle: String = "",
        headerSubtitle: String = "",
        showCaptions: Boolean = true,
        lyricsMode: Boolean = false,
        prevSceneLastBeat: com.example.data.model.PhotoBeat? = null,
        globalElapsedMs: Long = 0L,
    ) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val p = sceneProgress.coerceIn(0f, 1f)
        if (visualStyle == VisualStyle.PODCAST_TALKING_HEAD) {
            PodcastPresenterEngine.drawPodcastPresenterScene(
                canvas = canvas,
                w = w,
                h = h,
                scene = scene,
                sceneProgress = p,
                globalElapsedMs = globalElapsedMs,
                showCaptions = showCaptions,
            )
            return
        }
        if (scene.photoBeats.isNotEmpty()) {
            SeamlessPhotoReelRenderer.drawSeamlessScene(
                canvas = canvas,
                w = w,
                h = h,
                scene = scene,
                prevSceneLastBeat = prevSceneLastBeat,
                visualStyle = visualStyle,
                p = p,
                globalProgress = globalProgress,
                sceneNumber = sceneNumber,
                totalScenes = totalScenes,
                showLyrics = showCaptions,
            )
            return
        }
        if (lyricsMode) {
            drawAiStoryLyricsScene(
                canvas = canvas,
                w = w,
                h = h,
                scene = scene,
                visualStyle = visualStyle,
                frames = frames,
                p = p,
                globalProgress = globalProgress,
                sceneNumber = sceneNumber,
                totalScenes = totalScenes,
                showLyrics = showCaptions,
            )
            return
        }
        if (visualStyle == VisualStyle.VECTOR_NOIR_LAWS) {
            VectorReelStylesEngine.drawNoirLawsVectorScene(
                canvas = canvas,
                w = w,
                h = h,
                scene = scene,
                p = p,
                sceneNumber = sceneNumber,
                totalScenes = totalScenes,
                headerTitle = headerTitle,
                showCaptions = showCaptions,
            )
            return
        }
        if (visualStyle == VisualStyle.WARM_EXPLAINER) {
            VectorReelStylesEngine.drawWarmExplainerCardScene(
                canvas = canvas,
                w = w,
                h = h,
                scene = scene,
                p = p,
                sceneNumber = sceneNumber,
                totalScenes = totalScenes,
                headerTitle = headerTitle,
                headerSubtitle = headerSubtitle,
                showCaptions = showCaptions,
            )
            return
        }
        if (visualStyle == VisualStyle.TIKTOK_DARK_EDIT && !StudioAnimationEngine.isProMotionTemplate(scene.motionTemplate)) {
            drawTikTokDarkEditScene(
                canvas = canvas,
                w = w,
                h = h,
                scene = scene,
                visualStyle = visualStyle,
                frames = frames,
                p = p,
                sceneNumber = sceneNumber,
                showCaptions = showCaptions,
            )
            return
        }
        if (visualStyle.isDarkFramed && !StudioAnimationEngine.isProMotionTemplate(scene.motionTemplate)) {
            drawDarkFramedViralScene(
                canvas = canvas,
                w = w,
                h = h,
                scene = scene,
                visualStyle = visualStyle,
                frames = frames,
                p = p,
                sceneNumber = sceneNumber,
                headerTitle = headerTitle,
                headerSubtitle = headerSubtitle,
                showCaptions = showCaptions,
            )
            return
        }

        val accentColor = scene.accentHex.toInt()
        val secondaryColor = visualStyle.secondaryHex.toInt()
        val bgColor = visualStyle.bgHex.toInt()

        // 1. Base studio backdrop
        canvas.drawColor(bgColor)

        canvas.save()
        // Apply scene intro transition over first 16% of scene
        applyEntryTransition(canvas, w, h, p, scene.transitionType)

        // 2. Render matched video clip frames or Ken Burns backdrop
        if (frames.isNotEmpty()) {
            val frameIdx = if (frames.size > 1) {
                (p * frames.size).toInt().coerceIn(0, frames.size - 1)
            } else {
                0
            }
            val bmp = frames[frameIdx]
            drawKenBurnsBitmap(
                canvas = canvas,
                w = w,
                h = h,
                bmp = bmp,
                progress = if (frames.size > 1 && isRealClipsFocus) p * 0.35f else p,
                sceneIndex = sceneNumber,
                cameraMovement = scene.cameraMovement,
            )
        } else {
            drawAtmosphericGradient(canvas, w, h, accentColor, secondaryColor, bgColor, p)
        }

        // 3. Cinematic vignette & contrast scrim (lighter in Real Clips mode so video footage stays vivid)
        drawContrastScrim(canvas, w, h, bgColor, lighter = isRealClipsFocus && frames.isNotEmpty())

        // 4. Kinetic background motion graphics (subtle when real video clips are playing)
        if (!isRealClipsFocus || frames.isEmpty()) {
            drawKineticBackdrop(canvas, w, h, accentColor, secondaryColor, p)
        }

        // 4b. Automatic psychological editorial animation overlay when beat is psychological
        val psychAnim = PsychologyAnimations.resolveForScene(
            assigned = scene.psychologyAnimation,
            narrationText = scene.narrationText,
            headline = scene.motionHeadline,
        )
        if (psychAnim != PsychologyAnimationType.NONE) {
            PsychologyAnimations.draw(
                canvas = canvas,
                rect = RectF(0f, 0f, w, h),
                type = psychAnim,
                progress = p,
                accentColor = accentColor,
                overlayMode = true,
            )
        }

        // 5. Template-specific motion graphics & kinetic typography
        when (scene.motionTemplate) {
            MotionTemplate.KINETIC_TYPOGRAPHY ->
                drawKineticTypographyTemplate(canvas, w, h, scene, accentColor, secondaryColor, p)

            MotionTemplate.LOWER_THIRD_SPLIT ->
                drawSplitLowerThirdTemplate(canvas, w, h, scene, accentColor, secondaryColor, p)

            MotionTemplate.SPOTLIGHT_CARD ->
                drawSpotlightCardTemplate(canvas, w, h, scene, accentColor, secondaryColor, p)

            MotionTemplate.DATA_PULSE_BARS ->
                drawWaveformPulseTemplate(canvas, w, h, scene, accentColor, secondaryColor, p)

            MotionTemplate.CINEMATIC_CAPTION, MotionTemplate.DARK_VIRAL_FRAME ->
                drawCinemaFrameTemplate(canvas, w, h, scene, accentColor, secondaryColor, p)

            MotionTemplate.ANIMATED_INFOGRAPHIC,
            MotionTemplate.TIMELINE_REVEAL,
            MotionTemplate.CHARACTER_SILHOUETTE,
            MotionTemplate.MIND_MAP_NODES,
            MotionTemplate.SPLIT_COMPARISON ->
                StudioAnimationEngine.drawTemplate(
                    canvas = canvas,
                    w = w,
                    h = h,
                    scene = scene,
                    accent = accentColor,
                    secondary = secondaryColor,
                    p = p,
                    sceneNumber = sceneNumber,
                    totalScenes = totalScenes,
                    drawSubtitle = { subtitle ->
                        if (showCaptions && subtitle.isNotBlank()) {
                            drawSubtitleDock(canvas, w, h, subtitle, accentColor, p)
                        }
                    },
                )

            MotionTemplate.CUBE_CAROUSEL_3D,
            MotionTemplate.HOLO_SPHERE_3D,
            MotionTemplate.FLOATING_CARDS_3D,
            MotionTemplate.TUNNEL_PORTAL_3D ->
                Studio3DEngine.drawTemplate(
                    canvas = canvas,
                    w = w,
                    h = h,
                    scene = scene,
                    accent = accentColor,
                    secondary = secondaryColor,
                    p = p,
                    sceneNumber = sceneNumber,
                    totalScenes = totalScenes,
                    drawSubtitle = { subtitle ->
                        if (showCaptions && subtitle.isNotBlank()) {
                            drawSubtitleDock(canvas, w, h, subtitle, accentColor, p)
                        }
                    },
                )
        }

        canvas.restore()

        // 6. Top scene progress pills (always pinned cleanly above transitions)
        drawStoryProgressHeader(canvas, w, h, accentColor, sceneNumber, totalScenes, p, globalProgress)
        if (isRealClipsFocus) {
            drawDocumentaryCutBadge(canvas, w, h, accentColor, sceneNumber, totalScenes)
        }
    }

    /**
     * Viral TikTok / Reels Dark Psychology Edit layout:
     * - Pure #000000 top & bottom matte bars with ZERO HUD clutter or boxes
     * - Centered moody widescreen artwork window feathered seamlessly into black
     * - Snappy dip-to-black beat cuts & slow zoom / tension pulse
     * - Clean borderless word-by-word pop-in captions in the lower matte bar with ice-cyan highlight
     */
    private fun drawTikTokDarkEditScene(
        canvas: Canvas,
        w: Float,
        h: Float,
        scene: SceneItem,
        visualStyle: VisualStyle,
        frames: List<Bitmap>,
        p: Float,
        sceneNumber: Int,
        showCaptions: Boolean,
    ) {
        val minDim = min(w, h)
        val isPortrait = h >= w * 1.15f
        val cyan = visualStyle.primaryHex.toInt()
        val crimson = visualStyle.secondaryHex.toInt()

        // 1. Pure pitch-black canvas (matte bars)
        canvas.drawColor(Color.BLACK)

        // 2. Centered widescreen cinema window
        val winW = if (isPortrait) w else w * 0.86f
        val winH = if (isPortrait) (w * 0.68f).coerceAtMost(h * 0.44f) else h * 0.64f
        val winLeft = (w - winW) * 0.5f
        val winTop = if (isPortrait) h * 0.45f - winH * 0.5f else h * 0.44f - winH * 0.5f
        val winRect = RectF(winLeft, winTop, winLeft + winW, winTop + winH)

        // 3. Draw artwork or rich procedural dark psychology animation inside the window
        canvas.save()
        canvas.clipRect(winRect)

        // Beat camera impact: velocity zoom-punch, decaying micro-shake, subtle Dutch tilt
        val cam = DarkEditFxEngine.computeBeatCamera(p, scene.beatRole, sceneNumber, minDim)
        canvas.save()
        canvas.translate(winRect.centerX() + cam.shakeX, winRect.centerY() + cam.shakeY)
        canvas.rotate(cam.rotationDeg)
        canvas.scale(cam.zoom, cam.zoom)
        canvas.translate(-winRect.centerX(), -winRect.centerY())

        if (frames.isNotEmpty()) {
            val frameIdx = if (frames.size > 1) {
                (p * frames.size).toInt().coerceIn(0, frames.lastIndex)
            } else 0
            drawKenBurnsInRect(
                canvas = canvas,
                rect = winRect,
                bmp = frames[frameIdx],
                progress = p,
                sceneIndex = sceneNumber,
                energyLevel = 8,
                cameraMovement = scene.cameraMovement,
            )
            // Subtle cool-blue vs crimson mood tint alternating per beat
            val tintColor = if (sceneNumber % 3 == 1) crimson else Color.rgb(12, 34, 68)
            canvas.drawRect(winRect, Paint().apply { color = withAlpha(tintColor, 34) })
            DarkEditFxEngine.drawSubtleEyeGlowOverlay(canvas, winRect, p, crimson, scene.beatRole)
        } else {
            // Free procedural animated dark edit scenes (glowing eyes, crimson clock, water eyes, crowd, corridor, mirror)
            val motif = DarkEditFxEngine.selectMotif(sceneNumber, scene.narrationText, scene.beatRole)
            DarkEditFxEngine.drawProceduralScene(canvas, winRect, motif, p, cyan, crimson, sceneNumber)
        }

        // Subtle dark psychology motif overlay when beat is psychological
        val psychAnim = PsychologyAnimations.resolveForScene(
            assigned = scene.psychologyAnimation,
            narrationText = scene.narrationText,
            headline = scene.motionHeadline,
        )
        if (psychAnim != PsychologyAnimationType.NONE && frames.isNotEmpty()) {
            PsychologyAnimations.draw(
                canvas = canvas,
                rect = winRect,
                type = psychAnim,
                progress = p,
                accentColor = if (sceneNumber % 2 == 0) cyan else crimson,
                overlayMode = true,
            )
        }

        // Ambient drifting embers / sparks so every shot breathes with life
        DarkEditFxEngine.drawAmbientEmbers(
            canvas = canvas,
            rect = winRect,
            p = p,
            accent = if (sceneNumber % 2 == 0) cyan else crimson,
            sceneNumber = sceneNumber,
        )
        canvas.restore()

        // RGB chromatic glitch accent bars on entry/climax beats
        DarkEditFxEngine.drawRgbGlitchAccent(canvas, winRect, p, scene.beatRole, cyan, crimson, sceneNumber)

        // Subtle film grain texture for cinema polish
        drawSubtleFilmGrain(canvas, winRect, p, sceneNumber)

        // 4. Soft feathered fades melting top, bottom, and side edges seamlessly into pure black
        val topFadeH = winRect.height() * 0.24f
        canvas.drawRect(
            winRect.left,
            winRect.top,
            winRect.right,
            winRect.top + topFadeH,
            Paint().apply {
                shader = LinearGradient(
                    0f, winRect.top, 0f, winRect.top + topFadeH,
                    intArrayOf(Color.BLACK, Color.TRANSPARENT),
                    null,
                    Shader.TileMode.CLAMP,
                )
            },
        )
        val bottomFadeH = winRect.height() * 0.28f
        canvas.drawRect(
            winRect.left,
            winRect.bottom - bottomFadeH,
            winRect.right,
            winRect.bottom,
            Paint().apply {
                shader = LinearGradient(
                    0f, winRect.bottom - bottomFadeH, 0f, winRect.bottom,
                    intArrayOf(Color.TRANSPARENT, Color.BLACK),
                    null,
                    Shader.TileMode.CLAMP,
                )
            },
        )
        val sideFadeW = winRect.width() * 0.14f
        canvas.drawRect(
            winRect.left, winRect.top, winRect.left + sideFadeW, winRect.bottom,
            Paint().apply {
                shader = LinearGradient(
                    winRect.left, 0f, winRect.left + sideFadeW, 0f,
                    intArrayOf(Color.argb(215, 0, 0, 0), Color.TRANSPARENT),
                    null, Shader.TileMode.CLAMP,
                )
            },
        )
        canvas.drawRect(
            winRect.right - sideFadeW, winRect.top, winRect.right, winRect.bottom,
            Paint().apply {
                shader = LinearGradient(
                    winRect.right - sideFadeW, 0f, winRect.right, 0f,
                    intArrayOf(Color.TRANSPARENT, Color.argb(215, 0, 0, 0)),
                    null, Shader.TileMode.CLAMP,
                )
            },
        )

        // 5. Alternating white-cyan orb flash wipe & dip-to-black beat cuts
        DarkEditFxEngine.drawBeatTransition(canvas, winRect, p, sceneNumber, scene.beatRole, cyan)
        canvas.restore()

        // 5b. Bold thumbnail-style topic callout in the upper black matte bar synced to voice
        if (winRect.top >= minDim * 0.11f) {
            ThumbnailTopicOverlay.drawThumbnailTopicBanner(
                canvas = canvas,
                w = w,
                h = h,
                centerY = winRect.top * 0.54f,
                scene = scene,
                accentColor = if (sceneNumber % 2 == 0) cyan else crimson,
                p = p,
                compactMode = true,
                showKicker = true,
            )
        }

        // 6. Signature borderless word-by-word pop-in captions in the lower black matte bar
        if (showCaptions) {
            val captionSource = scene.narrationText.ifBlank { scene.captionSubtitle.ifBlank { scene.motionHeadline } }
            val captionCenterY = if (isPortrait) {
                (winRect.bottom + h * 0.085f).coerceAtMost(h * 0.80f)
            } else {
                (winRect.bottom + h * 0.095f).coerceAtMost(h * 0.88f)
            }
            drawTikTokWordPopCaptions(
                canvas = canvas,
                w = w,
                centerY = captionCenterY,
                minDim = minDim,
                text = captionSource,
                accentColor = cyan,
                p = p,
            )
        }
    }

    /**
     * Draws clean borderless centered 2-line captions directly on #000000:
     * words pop in smoothly one by one as narrated, spoken words stay crisp white,
     * and the active keyword glows subtly in electric ice-cyan.
     */
    private fun drawTikTokWordPopCaptions(
        canvas: Canvas,
        w: Float,
        centerY: Float,
        minDim: Float,
        text: String,
        accentColor: Int,
        p: Float,
    ) {
        val allWords = text.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (allWords.isEmpty()) return

        // Slice narration into short readable phrase windows (max 8 words per phrase)
        val phraseSize = 8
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
        val maxLineWidth = w * 0.86f
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = baseTextSize
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        val spaceW = paint.measureText(" ")

        // Wrap phrase words into clean balanced lines (max 2 lines)
        val lines = mutableListOf<List<Pair<Int, String>>>()
        var current = mutableListOf<Pair<Int, String>>()
        var currentW = 0f
        phraseWords.forEachIndexed { localIdx, word ->
            val wordW = paint.measureText(word)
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

        val lineHeight = baseTextSize * 1.38f
        val totalH = lines.size * lineHeight
        var baselineY = centerY - totalH * 0.5f + baseTextSize * 0.92f

        for (line in lines) {
            val lineW = line.sumOf { paint.measureText(it.second).toDouble() }.toFloat() +
                spaceW * (line.size - 1).coerceAtLeast(0)
            var cursorX = (w - lineW) * 0.5f

            for ((localIdx, word) in line) {
                val wordW = paint.measureText(word)
                when {
                    localIdx < activeLocalIdx -> {
                        // Already spoken: crisp pure white
                        paint.color = Color.WHITE
                        paint.textSize = baseTextSize
                        paint.clearShadowLayer()
                        canvas.drawText(word, cursorX, baselineY, paint)
                    }
                    localIdx == activeLocalIdx -> {
                        // Active word: smooth pop-in scale + electric ice-cyan glow
                        val pop = easeOutCubic((activeLocalFrac / 0.35f).coerceIn(0f, 1f))
                        val scale = 0.80f + 0.22f * pop
                        val alpha = (95 + (160 * pop).toInt()).coerceIn(0, 255)
                        paint.color = withAlpha(accentColor, alpha)
                        paint.textSize = baseTextSize
                        paint.setShadowLayer(
                            minDim * 0.016f * pop,
                            0f,
                            0f,
                            withAlpha(accentColor, (150 * pop).toInt()),
                        )
                        val cx = cursorX + wordW * 0.5f
                        val cy = baselineY - baseTextSize * 0.32f
                        canvas.save()
                        canvas.translate(cx, cy)
                        canvas.scale(scale, scale)
                        canvas.drawText(word, -wordW * 0.5f, baseTextSize * 0.32f, paint)
                        canvas.restore()
                        paint.clearShadowLayer()
                    }
                    else -> {
                        // Not spoken yet: keep hidden (matches crisp word-by-word reveal)
                    }
                }
                cursorX += wordW + spaceW
            }
            baselineY += lineHeight
        }
    }

    /**
     * Renders pure-black viral shorts/reels aesthetics:
     * - DARK_BOX_EDITION: Bold red uppercase title + small white Bengali subtitle + square distressed white-bordered frame
     * - DARK_VIRAL_FRAME: Bold white title with crimson red trailing number/word + rounded-corner dark-vignette window
     */
    private fun drawDarkFramedViralScene(
        canvas: Canvas,
        w: Float,
        h: Float,
        scene: SceneItem,
        visualStyle: VisualStyle,
        frames: List<Bitmap>,
        p: Float,
        sceneNumber: Int,
        headerTitle: String,
        headerSubtitle: String,
        showCaptions: Boolean,
    ) {
        val minDim = min(w, h)
        val isBoxStyle = visualStyle == VisualStyle.DARK_BOX_EDITION
        val isPower48 = visualStyle == VisualStyle.POWER_48_LAWS
        val crimson = visualStyle.primaryHex.toInt()
        val isPortrait = h >= w * 1.15f

        // 1. Pitch-black background, or deep black-to-navy cinematic gradient for 48 Laws of Power
        if (isPower48) {
            val navyBg = LinearGradient(
                0f, 0f, 0f, h,
                intArrayOf(Color.rgb(3, 6, 14), Color.rgb(9, 18, 36), Color.rgb(3, 5, 11)),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, 0f, w, h, Paint().apply { shader = navyBg })
        } else {
            canvas.drawColor(Color.BLACK)
        }

        // 2. Compute centered framed window geometry
        val frameW = if (isPortrait) w * 0.90f else w * 0.56f
        val frameH = if (isBoxStyle) {
            if (isPortrait) frameW * 0.96f else h * 0.64f
        } else {
            if (isPortrait) frameW * 0.66f else h * 0.60f
        }
        val frameTop = if (isPortrait) {
            (h - frameH) * 0.50f
        } else {
            (h - frameH) * 0.56f
        }
        val frameRect = RectF(
            (w - frameW) / 2f,
            frameTop,
            (w + frameW) / 2f,
            frameTop + frameH,
        )

        // 3. Draw framed visual with clipping + Ken Burns motion + dip-to-black cut fade
        val cornerRadius = if (isBoxStyle) 2f else minDim * 0.048f
        val clipPath = Path().apply {
            addRoundRect(frameRect, cornerRadius, cornerRadius, Path.Direction.CW)
        }

        // Energy-aware dip-to-black fade (punchier on hooks/climax, smoother on calm/outro beats)
        val energy = scene.energyLevel.coerceIn(1, 10)
        val fadeFraction = when {
            energy >= 8 || scene.beatRole == com.example.data.model.SceneBeatRole.HOOK -> 0.08f
            energy <= 4 -> 0.16f
            else -> 0.11f
        }
        val fadeIn = (p / fadeFraction).coerceIn(0f, 1f)
        val fadeOut = ((1f - p) / fadeFraction).coerceIn(0f, 1f)
        val cutVisibility = min(fadeIn, fadeOut)
        val blackVeilAlpha = ((1f - easeOutCubic(cutVisibility)) * 255f).toInt().coerceIn(0, 255)

        canvas.save()
        canvas.clipPath(clipPath)

        val psychAnim = PsychologyAnimations.resolveForScene(
            assigned = scene.psychologyAnimation,
            narrationText = scene.narrationText,
            headline = scene.motionHeadline,
        )

        if (frames.isNotEmpty()) {
            val frameIdx = if (frames.size > 1) {
                (p * frames.size).toInt().coerceIn(0, frames.size - 1)
            } else {
                0
            }
            drawKenBurnsInRect(
                canvas = canvas,
                rect = frameRect,
                bmp = frames[frameIdx],
                progress = if (frames.size > 1) p * 0.55f else p,
                sceneIndex = sceneNumber,
                energyLevel = energy,
                cameraMovement = scene.cameraMovement,
            )
            if (isPower48) {
                // Subtle deep-navy film color grading wash over visual frames
                canvas.drawRect(
                    frameRect,
                    Paint().apply { color = Color.argb(46, 6, 16, 40) },
                )
            }
            // Layer translucent psychological animation motif directly over AI Art / clips
            if (psychAnim != PsychologyAnimationType.NONE) {
                PsychologyAnimations.draw(
                    canvas = canvas,
                    rect = frameRect,
                    type = psychAnim,
                    progress = p,
                    accentColor = crimson,
                    overlayMode = true,
                )
            }
        } else if (psychAnim != PsychologyAnimationType.NONE) {
            // Full bold centerpiece psychological animation when clip-free
            PsychologyAnimations.draw(
                canvas = canvas,
                rect = frameRect,
                type = psychAnim,
                progress = p,
                accentColor = crimson,
                overlayMode = false,
            )
            val focal = animatedWords(scene.motionHeadline.trim(), p)
            if (focal.isNotBlank()) {
                val maxFocalW = (frameRect.width() * 0.86f).toInt().coerceAtLeast(80)
                val focalPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(245, 250, 250, 250)
                    textSize = minDim * 0.052f
                    typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
                    setShadowLayer(minDim * 0.022f, 0f, minDim * 0.004f, Color.argb(240, 0, 0, 0))
                }
                val focalLayout = StaticLayout.Builder.obtain(focal, 0, focal.length, focalPaint, maxFocalW)
                    .setAlignment(Layout.Alignment.ALIGN_CENTER)
                    .setLineSpacing(0f, 1.06f)
                    .setMaxLines(2)
                    .build()
                val bottomScrim = LinearGradient(
                    0f,
                    frameRect.bottom - focalLayout.height - minDim * 0.14f,
                    0f,
                    frameRect.bottom,
                    intArrayOf(Color.TRANSPARENT, Color.argb(190, 0, 0, 0)),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(
                    RectF(frameRect.left, frameRect.bottom - focalLayout.height - minDim * 0.14f, frameRect.right, frameRect.bottom),
                    Paint().apply { shader = bottomScrim },
                )
                canvas.save()
                canvas.translate(
                    frameRect.centerX() - maxFocalW / 2f,
                    frameRect.bottom - focalLayout.height - minDim * 0.045f,
                )
                focalLayout.draw(canvas)
                canvas.restore()
            }
        } else {
            // Rich clip-free animated dark cinema visual (pulsing glow + orbital lines + embers + key focus word)
            val pulse = 0.85f + 0.15f * sin((p * 2f + sceneNumber * 0.4f) * PI).toFloat()
            val glowX = frameRect.centerX() + frameRect.width() * 0.14f * sin((p * 1.4f + sceneNumber) * PI).toFloat()
            val glowY = frameRect.centerY() + frameRect.height() * 0.08f * cos((p * 1.2f + sceneNumber) * PI).toFloat()
            val beatAccent = if (scene.accentHex != 0L) scene.accentHex.toInt() else crimson
            val blendAccent = Color.rgb(
                (Color.red(crimson) * 0.65f + Color.red(beatAccent) * 0.35f).toInt().coerceIn(0, 255),
                (Color.green(crimson) * 0.65f + Color.green(beatAccent) * 0.35f).toInt().coerceIn(0, 255),
                (Color.blue(crimson) * 0.65f + Color.blue(beatAccent) * 0.35f).toInt().coerceIn(0, 255),
            )
            val radial = RadialGradient(
                glowX,
                glowY,
                maxOf(frameRect.width(), frameRect.height()) * 0.78f * pulse,
                intArrayOf(withAlpha(blendAccent, 205), Color.rgb(32, 6, 8), Color.rgb(6, 6, 10)),
                floatArrayOf(0f, 0.50f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(frameRect, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = radial })

            // Subtle cinematic rotating geometric arcs
            val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = maxOf(1.5f, minDim * 0.004f)
                color = withAlpha(Color.WHITE, 42)
            }
            val rBase = min(frameRect.width(), frameRect.height()) * (0.28f + 0.05f * p)
            canvas.drawCircle(frameRect.centerX(), frameRect.centerY(), rBase, ringPaint)
            ringPaint.color = withAlpha(blendAccent, 110)
            canvas.drawCircle(frameRect.centerX(), frameRect.centerY(), rBase * 1.42f, ringPaint)

            // Floating ember dust particles
            val emberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
            for (i in 0 until 14) {
                val ph = (p + i * 0.17f + sceneNumber * 0.09f) % 1f
                val ex = frameRect.left + frameRect.width() * (((i * 0.23f + 0.11f) % 0.88f) + 0.04f * sin(ph * 2f * PI).toFloat())
                val ey = frameRect.bottom - frameRect.height() * ph
                val er = maxOf(1.5f, minDim * (0.004f + (i % 3) * 0.0022f))
                emberPaint.color = if (i % 3 == 0) withAlpha(Color.WHITE, 125) else withAlpha(blendAccent, 150)
                canvas.drawCircle(ex, ey, er, emberPaint)
            }

            // Bold kinetic focal word inside frame when playing clip-free motion graphics
            val focal = animatedWords(scene.motionHeadline.trim(), p)
            if (focal.isNotBlank()) {
                val maxFocalW = (frameRect.width() * 0.82f).toInt().coerceAtLeast(80)
                val focalPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(242, 248, 248, 248)
                    textSize = minDim * 0.070f
                    typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
                    setShadowLayer(minDim * 0.018f, 0f, minDim * 0.004f, Color.argb(210, 0, 0, 0))
                }
                val focalLayout = StaticLayout.Builder.obtain(focal, 0, focal.length, focalPaint, maxFocalW)
                    .setAlignment(Layout.Alignment.ALIGN_CENTER)
                    .setLineSpacing(0f, 1.08f)
                    .setMaxLines(3)
                    .build()
                canvas.save()
                canvas.translate(
                    frameRect.centerX() - maxFocalW / 2f,
                    frameRect.centerY() - focalLayout.height / 2f,
                )
                focalLayout.draw(canvas)
                canvas.restore()
            }
        }

        // Inner dark edge vignette for film look
        val vignette = RadialGradient(
            frameRect.centerX(),
            frameRect.centerY(),
            maxOf(frameRect.width(), frameRect.height()) * 0.72f,
            intArrayOf(Color.TRANSPARENT, Color.argb(if (isBoxStyle) 48 else 95, 0, 0, 0), Color.argb(190, 0, 0, 0)),
            floatArrayOf(0.45f, 0.80f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(frameRect, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = vignette })

        // Subtle organic paper/film grain inside Dark Box style
        if (isBoxStyle) {
            drawSubtleFilmGrain(canvas, frameRect, p, sceneNumber)
        }

        // Dip-to-black overlay during cuts
        if (blackVeilAlpha > 0) {
            canvas.drawRect(frameRect, Paint().apply { color = Color.argb(blackVeilAlpha, 0, 0, 0) })
        }

        canvas.restore()

        // 4. Outer frame border for Dark Box or regal antique-gold hairline for 48 Laws
        if (isBoxStyle) {
            drawDistressedWhiteBorder(canvas, frameRect, minDim, sceneNumber)
        } else if (isPower48) {
            val goldFrame = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(175, 212, 175, 55)
                style = Paint.Style.STROKE
                strokeWidth = maxOf(1.8f, minDim * 0.0042f)
            }
            canvas.drawRoundRect(frameRect, cornerRadius, cornerRadius, goldFrame)
        }

        // 5. Persistent rock-steady top header text
        val effectiveTitle = headerTitle.trim().ifBlank { scene.motionHeadline.trim() }
        if (isBoxStyle) {
            drawDarkBoxHeader(
                canvas = canvas,
                w = w,
                frameTop = frameRect.top,
                minDim = minDim,
                title = effectiveTitle.uppercase(),
                subtitle = headerSubtitle.trim(),
                accentRed = crimson,
            )
        } else {
            drawViralFrameHeader(
                canvas = canvas,
                w = w,
                frameTop = frameRect.top,
                minDim = minDim,
                title = effectiveTitle,
                subtitle = headerSubtitle.trim(),
                accentRed = crimson,
            )
        }

        // 5b. Voice-synced thumbnail topic callout inside the lower visual edge (keeps top title rock-steady)
        if (frames.isNotEmpty() || psychAnim != PsychologyAnimationType.NONE) {
            ThumbnailTopicOverlay.drawThumbnailTopicBanner(
                canvas = canvas,
                w = w,
                h = h,
                centerY = frameRect.bottom - minDim * 0.115f,
                scene = scene,
                accentColor = if (isPower48) Color.rgb(212, 175, 55) else crimson,
                p = p,
                headerTitle = effectiveTitle,
                compactMode = true,
                showKicker = true,
            )
        }

        // 6. Optional minimal caption below the frame (OFF by default to stay clean like reference videos)
        if (showCaptions && scene.captionSubtitle.isNotBlank()) {
            val captionTop = frameRect.bottom + minDim * 0.055f
            if (captionTop + minDim * 0.08f < h) {
                drawMinimalDarkCaption(
                    canvas = canvas,
                    w = w,
                    topY = captionTop,
                    minDim = minDim,
                    subtitle = scene.captionSubtitle,
                    accent = crimson,
                    p = p,
                )
            }
        }
    }

    private fun drawKenBurnsInRect(
        canvas: Canvas,
        rect: RectF,
        bmp: Bitmap,
        progress: Float,
        sceneIndex: Int,
        energyLevel: Int = 5,
        cameraMovement: CameraMovement = CameraMovement.SLOW_ZOOM_IN,
    ) {
        val bw = bmp.width.toFloat().coerceAtLeast(1f)
        val bh = bmp.height.toFloat().coerceAtLeast(1f)
        val baseScale = maxOf(rect.width() / bw, rect.height() / bh)
        val eased = (0.5f - 0.5f * cos(progress.coerceIn(0f, 1f) * PI).toFloat())
        val zoomSpan = 0.06f + (energyLevel.coerceIn(1, 10) / 10f) * 0.11f
        val (zoom, panXFrac, panYFrac) = when (cameraMovement) {
            CameraMovement.SLOW_ZOOM_IN -> Triple(1.01f + zoomSpan * eased, 0f, 0f)
            CameraMovement.SLOW_ZOOM_OUT -> Triple((1.01f + zoomSpan) - zoomSpan * eased, 0f, 0f)
            CameraMovement.DOLLY_LEFT -> Triple(1.12f, 0.36f - 0.72f * eased, 0f)
            CameraMovement.DOLLY_RIGHT -> Triple(1.12f, -0.36f + 0.72f * eased, 0f)
            CameraMovement.PAN_UP -> Triple(1.13f, 0f, 0.32f - 0.64f * eased)
            CameraMovement.STATIC_HOLD -> Triple(1.0f, 0f, 0f)
        }
        val scale = baseScale * zoom
        val scaledW = bw * scale
        val scaledH = bh * scale
        val maxPanX = ((scaledW - rect.width()) * 0.5f).coerceAtLeast(0f)
        val maxPanY = ((scaledH - rect.height()) * 0.5f).coerceAtLeast(0f)
        val left = rect.centerX() - scaledW / 2f + maxPanX * panXFrac
        val top = rect.centerY() - scaledH / 2f + maxPanY * panYFrac
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        canvas.drawBitmap(bmp, null, RectF(left, top, left + scaledW, top + scaledH), paint)
    }

    private fun drawDarkBoxHeader(
        canvas: Canvas,
        w: Float,
        frameTop: Float,
        minDim: Float,
        title: String,
        subtitle: String,
        accentRed: Int,
    ) {
        if (title.isBlank()) return
        val maxW = (w * 0.88f).toInt().coerceAtLeast(100)
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentRed
            textSize = minDim * 0.088f
            typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
            letterSpacing = 0.02f
            setShadowLayer(minDim * 0.018f, 0f, minDim * 0.004f, Color.argb(140, 217, 43, 43))
        }
        val titleLayout = StaticLayout.Builder.obtain(title, 0, title.length, titlePaint, maxW)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(0f, 1.02f)
            .setMaxLines(2)
            .build()

        val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(240, 244, 244, 244)
            textSize = minDim * 0.036f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subLayout = if (subtitle.isNotBlank()) {
            StaticLayout.Builder.obtain(subtitle, 0, subtitle.length, subPaint, maxW)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setMaxLines(1)
                .build()
        } else {
            null
        }

        val gap = if (subLayout != null) minDim * 0.008f else 0f
        val totalHeaderH = titleLayout.height + gap + (subLayout?.height ?: 0)
        val startY = (frameTop - totalHeaderH - minDim * 0.055f).coerceAtLeast(minDim * 0.06f)

        canvas.save()
        canvas.translate((w - maxW) / 2f, startY)
        titleLayout.draw(canvas)
        if (subLayout != null) {
            canvas.translate(0f, titleLayout.height + gap)
            subLayout.draw(canvas)
        }
        canvas.restore()
    }

    private fun drawViralFrameHeader(
        canvas: Canvas,
        w: Float,
        frameTop: Float,
        minDim: Float,
        title: String,
        subtitle: String,
        accentRed: Int,
    ) {
        if (title.isBlank()) return
        val maxW = (w * 0.88f).toInt().coerceAtLeast(100)
        val spannable = android.text.SpannableStringBuilder(title)

        // Highlight trailing "/48" segment, trailing number, or last word in crimson red
        val slashIdx = title.lastIndexOf('/')
        val highlightStart = when {
            slashIdx in 0 until title.lastIndex -> slashIdx + 1
            else -> {
                val lastSpace = title.trimEnd().lastIndexOf(' ')
                if (lastSpace > 0) lastSpace + 1 else -1
            }
        }
        if (highlightStart in 0 until title.length) {
            spannable.setSpan(
                android.text.style.ForegroundColorSpan(accentRed),
                highlightStart,
                title.length,
                android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
            )
        }

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = minDim * 0.074f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setShadowLayer(minDim * 0.014f, 0f, minDim * 0.004f, Color.argb(180, 0, 0, 0))
        }
        val titleLayout = StaticLayout.Builder.obtain(spannable, 0, spannable.length, titlePaint, maxW)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(0f, 1.05f)
            .setMaxLines(2)
            .build()

        val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(200, 215, 218, 224)
            textSize = minDim * 0.032f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        val subLayout = if (subtitle.isNotBlank()) {
            StaticLayout.Builder.obtain(subtitle, 0, subtitle.length, subPaint, maxW)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setMaxLines(1)
                .build()
        } else {
            null
        }

        val gap = if (subLayout != null) minDim * 0.008f else 0f
        val totalHeaderH = titleLayout.height + gap + (subLayout?.height ?: 0)
        val startY = (frameTop - totalHeaderH - minDim * 0.072f).coerceAtLeast(minDim * 0.06f)

        canvas.save()
        canvas.translate((w - maxW) / 2f, startY)
        titleLayout.draw(canvas)
        if (subLayout != null) {
            canvas.translate(0f, titleLayout.height + gap)
            subLayout.draw(canvas)
        }
        canvas.restore()
    }

    private fun drawDistressedWhiteBorder(
        canvas: Canvas,
        rect: RectF,
        minDim: Float,
        seed: Int,
    ) {
        val strokeW = maxOf(2.5f, minDim * 0.0085f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(242, 236, 236, 236)
            style = Paint.Style.STROKE
            strokeWidth = strokeW
            strokeJoin = Paint.Join.MITER
            pathEffect = android.graphics.DashPathEffect(
                floatArrayOf(minDim * 0.055f, minDim * 0.006f, minDim * 0.024f, minDim * 0.004f),
                (seed * 7f) % 23f,
            )
        }
        val inset = strokeW * 0.5f
        val outer = RectF(rect.left - inset, rect.top - inset, rect.right + inset, rect.bottom + inset)
        canvas.drawRect(outer, paint)

        // Crisp continuous inner hairline so the white frame stays solid & textured
        val innerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(190, 245, 245, 245)
            style = Paint.Style.STROKE
            strokeWidth = maxOf(1.2f, strokeW * 0.42f)
        }
        canvas.drawRect(rect, innerPaint)
    }

    private fun drawSubtleFilmGrain(
        canvas: Canvas,
        rect: RectF,
        p: Float,
        seed: Int,
    ) {
        val tick = (p * 12f).toInt()
        val paint = Paint().apply { style = Paint.Style.FILL }
        var state = (seed + 1) * 73856093 xor (tick * 19349663)
        for (i in 0 until 45) {
            state = state * 1664525 + 1013904223
            val rx = ((state ushr 16) and 0xFFFF) / 65535f
            state = state * 1664525 + 1013904223
            val ry = ((state ushr 16) and 0xFFFF) / 65535f
            paint.color = if (i % 2 == 0) Color.argb(26, 255, 255, 255) else Color.argb(28, 0, 0, 0)
            canvas.drawRect(
                rect.left + rx * rect.width(),
                rect.top + ry * rect.height(),
                rect.left + rx * rect.width() + 2.2f,
                rect.top + ry * rect.height() + 2.2f,
                paint,
            )
        }
    }

    private fun drawMinimalDarkCaption(
        canvas: Canvas,
        w: Float,
        topY: Float,
        minDim: Float,
        subtitle: String,
        accent: Int,
        p: Float,
    ) {
        val clean = subtitle.trim()
        val words = clean.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty()) return
        val activeWordIdx = if (words.size > 1) {
            (p * words.size * 0.96f).toInt().coerceIn(0, words.lastIndex)
        } else 0
        val display = if (words.size > 14) {
            val start = (activeWordIdx - 6).coerceIn(0, (words.size - 12).coerceAtLeast(0))
            val slice = words.subList(start, (start + 12).coerceAtMost(words.size))
            buildHighlightedSpannable(slice, (activeWordIdx - start).coerceIn(0, slice.lastIndex), accent, 255)
        } else {
            buildHighlightedSpannable(words, activeWordIdx, accent, 255)
        }

        val maxTextW = (w * 0.86f).toInt().coerceAtLeast(80)
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = minDim * 0.040f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setShadowLayer(minDim * 0.008f, 0f, minDim * 0.002f, Color.BLACK)
        }
        val layout = StaticLayout.Builder.obtain(display, 0, display.length, textPaint, maxTextW)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(0f, 1.15f)
            .setMaxLines(2)
            .build()
        canvas.save()
        canvas.translate((w - maxTextW) / 2f, topY)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun applyEntryTransition(
        canvas: Canvas,
        w: Float,
        h: Float,
        progress: Float,
        transition: TransitionType,
    ) {
        val t = (progress / 0.16f).coerceIn(0f, 1f)
        val eased = 1f - (1f - t) * (1f - t) * (1f - t)
        when (transition) {
            TransitionType.SLIDE_LEFT -> {
                canvas.translate((1f - eased) * w * 0.22f, 0f)
            }
            TransitionType.ZOOM_PUSH -> {
                val scale = 1.12f - 0.12f * eased
                canvas.scale(scale, scale, w / 2f, h / 2f)
            }
            TransitionType.WIPE_UP -> {
                canvas.translate(0f, (1f - eased) * h * 0.10f)
            }
            TransitionType.CROSSFADE -> {
                val scale = 1.04f - 0.04f * eased
                canvas.scale(scale, scale, w / 2f, h / 2f)
            }
        }
    }

    private fun drawKenBurnsBitmap(
        canvas: Canvas,
        w: Float,
        h: Float,
        bmp: Bitmap,
        progress: Float,
        sceneIndex: Int,
        cameraMovement: CameraMovement = CameraMovement.SLOW_ZOOM_IN,
        energyLevel: Int = 5,
    ) {
        val bw = bmp.width.toFloat().coerceAtLeast(1f)
        val bh = bmp.height.toFloat().coerceAtLeast(1f)
        val baseScale = maxOf(w / bw, h / bh)
        val eased = (0.5f - 0.5f * cos(progress.coerceIn(0f, 1f) * PI).toFloat())
        val zoomSpan = 0.07f + (energyLevel.coerceIn(1, 10) / 10f) * 0.13f
        val (zoom, panXFrac, panYFrac) = when (cameraMovement) {
            CameraMovement.SLOW_ZOOM_IN -> Triple(1.01f + zoomSpan * eased, 0f, 0f)
            CameraMovement.SLOW_ZOOM_OUT -> Triple((1.01f + zoomSpan) - zoomSpan * eased, 0f, 0f)
            CameraMovement.DOLLY_LEFT -> Triple(1.13f, 0.36f - 0.72f * eased, 0f)
            CameraMovement.DOLLY_RIGHT -> Triple(1.13f, -0.36f + 0.72f * eased, 0f)
            CameraMovement.PAN_UP -> Triple(1.13f, 0f, 0.32f - 0.64f * eased)
            CameraMovement.STATIC_HOLD -> Triple(1.0f, 0f, 0f)
        }
        val scale = baseScale * zoom
        val scaledW = bw * scale
        val scaledH = bh * scale
        val maxPanX = ((scaledW - w) * 0.5f).coerceAtLeast(0f)
        val maxPanY = ((scaledH - h) * 0.5f).coerceAtLeast(0f)
        val left = (w - scaledW) / 2f + maxPanX * panXFrac
        val top = (h - scaledH) / 2f + maxPanY * panYFrac

        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        canvas.drawBitmap(bmp, null, RectF(left, top, left + scaledW, top + scaledH), paint)
    }

    private fun drawAtmosphericGradient(
        canvas: Canvas,
        w: Float,
        h: Float,
        accent: Int,
        secondary: Int,
        bg: Int,
        p: Float,
    ) {
        val cx = w * (0.25f + 0.5f * sin(p * PI).toFloat())
        val cy = h * (0.3f + 0.2f * cos(p * PI).toFloat())
        val radial = RadialGradient(
            cx,
            cy,
            maxOf(w, h) * 0.85f,
            intArrayOf(withAlpha(accent, 115), withAlpha(secondary, 65), bg),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP,
        )
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = radial }
        canvas.drawRect(0f, 0f, w, h, paint)
    }

    private fun drawContrastScrim(canvas: Canvas, w: Float, h: Float, bgColor: Int, lighter: Boolean = false) {
        val alphas = if (lighter) {
            intArrayOf(125, 22, 75, 195)
        } else {
            intArrayOf(175, 70, 145, 235)
        }
        val gradient = LinearGradient(
            0f,
            0f,
            0f,
            h,
            intArrayOf(
                withAlpha(bgColor, alphas[0]),
                withAlpha(bgColor, alphas[1]),
                withAlpha(bgColor, alphas[2]),
                withAlpha(bgColor, alphas[3]),
            ),
            floatArrayOf(0f, 0.35f, 0.68f, 1f),
            Shader.TileMode.CLAMP,
        )
        val paint = Paint().apply { shader = gradient }
        canvas.drawRect(0f, 0f, w, h, paint)
    }

    private fun drawKineticBackdrop(
        canvas: Canvas,
        w: Float,
        h: Float,
        accent: Int,
        secondary: Int,
        p: Float,
    ) {
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(Color.WHITE, 18)
            strokeWidth = maxOf(1f, min(w, h) * 0.002f)
            style = Paint.Style.STROKE
        }
        // Subtle kinetic orbital rings
        val ringRadius = min(w, h) * (0.36f + 0.05f * sin(p * 2f * PI).toFloat())
        canvas.drawCircle(w * 0.82f, h * 0.24f, ringRadius, linePaint)
        linePaint.color = withAlpha(accent, 48)
        canvas.drawCircle(w * 0.18f, h * 0.72f, ringRadius * 0.7f, linePaint)

        // Floating luminous particles
        val particlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        for (i in 0 until 10) {
            val phase = (p + i * 0.13f) % 1f
            val px = w * ((0.1f + (i * 0.19f) % 0.8f) + 0.04f * sin(phase * 2f * PI).toFloat())
            val py = h * (1f - phase)
            val radius = min(w, h) * (0.004f + (i % 3) * 0.0025f)
            particlePaint.color = if (i % 2 == 0) withAlpha(accent, 110) else withAlpha(secondary, 110)
            canvas.drawCircle(px, py, radius, particlePaint)
        }
    }

    private fun drawKineticTypographyTemplate(
        canvas: Canvas,
        w: Float,
        h: Float,
        scene: SceneItem,
        accent: Int,
        secondary: Int,
        p: Float,
    ) {
        val minDim = min(w, h)
        val padX = w * 0.09f
        val maxTextW = (w - padX * 2f).toInt().coerceAtLeast(100)

        // Animated reveal progress
        val reveal = (p / 0.35f).coerceIn(0f, 1f)
        val slideY = (1f - easeOutCubic(reveal)) * minDim * 0.06f

        // Accent pill tag
        drawTagBadge(canvas, padX, h * 0.33f + slideY, minDim, accent, "SCENE ${scene.sceneIndex + 1}")

        // Kinetic word-by-word headline
        val headlineText = animatedWords(scene.motionHeadline, p)
        val titleSize = minDim * 0.072f
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = titleSize
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setShadowLayer(minDim * 0.012f, 0f, minDim * 0.005f, Color.argb(160, 0, 0, 0))
        }
        val titleTop = h * 0.40f + slideY
        val titleHeight = drawWrappedText(canvas, headlineText, titlePaint, padX, titleTop, maxTextW)

        // Glowing kinetic underline bar
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                padX, 0f, padX + w * 0.5f, 0f,
                accent, secondary, Shader.TileMode.CLAMP
            )
        }
        val barW = (w * 0.38f) * easeOutCubic((p / 0.4f).coerceIn(0f, 1f))
        val barTop = titleTop + titleHeight + minDim * 0.024f
        canvas.drawRoundRect(
            RectF(padX, barTop, padX + barW, barTop + minDim * 0.010f),
            minDim * 0.005f,
            minDim * 0.005f,
            barPaint,
        )

        drawSubtitleDock(canvas, w, h, scene.captionSubtitle, accent, p)
    }

    private fun drawSplitLowerThirdTemplate(
        canvas: Canvas,
        w: Float,
        h: Float,
        scene: SceneItem,
        accent: Int,
        secondary: Int,
        p: Float,
    ) {
        val minDim = min(w, h)
        val padX = w * 0.08f
        val cardTop = h * 0.56f
        val cardBottom = h * 0.84f
        val slide = (1f - easeOutCubic((p / 0.25f).coerceIn(0f, 1f))) * w * 0.15f

        val cardRect = RectF(padX - slide, cardTop, w - padX - slide, cardBottom)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(190, 14, 19, 30)
        }
        canvas.drawRoundRect(cardRect, minDim * 0.032f, minDim * 0.032f, bgPaint)

        // Left vertical accent stripe
        val stripePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, cardTop, 0f, cardBottom, accent, secondary, Shader.TileMode.CLAMP)
        }
        canvas.drawRoundRect(
            RectF(cardRect.left, cardRect.top, cardRect.left + minDim * 0.016f, cardRect.bottom),
            minDim * 0.01f,
            minDim * 0.01f,
            stripePaint,
        )

        val innerX = cardRect.left + minDim * 0.045f
        val maxTextW = (cardRect.width() - minDim * 0.08f).toInt().coerceAtLeast(100)
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = minDim * 0.056f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val titleH = drawWrappedText(
            canvas,
            animatedWords(scene.motionHeadline, p),
            titlePaint,
            innerX,
            cardTop + minDim * 0.04f,
            maxTextW,
        )

        val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(220, 214, 224, 240)
            textSize = minDim * 0.034f
        }
        drawWrappedText(
            canvas,
            scene.captionSubtitle,
            subPaint,
            innerX,
            cardTop + minDim * 0.058f + titleH,
            maxTextW,
        )
    }

    private fun drawSpotlightCardTemplate(
        canvas: Canvas,
        w: Float,
        h: Float,
        scene: SceneItem,
        accent: Int,
        secondary: Int,
        p: Float,
    ) {
        val minDim = min(w, h)
        val cx = w / 2f
        val cy = h * 0.48f
        val scale = 0.90f + 0.10f * easeOutCubic((p / 0.25f).coerceIn(0f, 1f))

        canvas.save()
        canvas.scale(scale, scale, cx, cy)

        val cardW = w * 0.84f
        val cardH = h * 0.34f
        val rect = RectF(cx - cardW / 2f, cy - cardH / 2f, cx + cardW / 2f, cy + cardH / 2f)

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(175, 16, 22, 36)
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = minDim * 0.005f
            shader = LinearGradient(rect.left, rect.top, rect.right, rect.bottom, accent, secondary, Shader.TileMode.CLAMP)
        }
        val radius = minDim * 0.04f
        canvas.drawRoundRect(rect, radius, radius, fillPaint)
        canvas.drawRoundRect(rect, radius, radius, borderPaint)

        val textPad = minDim * 0.048f
        val maxW = (rect.width() - textPad * 2).toInt().coerceAtLeast(100)
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = minDim * 0.058f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        drawWrappedText(
            canvas,
            animatedWords(scene.motionHeadline, p),
            titlePaint,
            rect.left + textPad,
            rect.top + textPad * 1.2f,
            maxW,
            Layout.Alignment.ALIGN_CENTER,
        )

        canvas.restore()
        drawSubtitleDock(canvas, w, h, scene.captionSubtitle, accent, p)
    }

    private fun drawWaveformPulseTemplate(
        canvas: Canvas,
        w: Float,
        h: Float,
        scene: SceneItem,
        accent: Int,
        secondary: Int,
        p: Float,
    ) {
        val minDim = min(w, h)
        val padX = w * 0.09f
        val maxW = (w - padX * 2).toInt().coerceAtLeast(100)

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = minDim * 0.064f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        drawWrappedText(
            canvas,
            animatedWords(scene.motionHeadline, p),
            titlePaint,
            padX,
            h * 0.34f,
            maxW,
        )

        // Animated audio-reactive equalizer waveform bars
        val barCount = 24
        val totalBarAreaW = w * 0.78f
        val startX = (w - totalBarAreaW) / 2f
        val step = totalBarAreaW / barCount
        val barW = step * 0.56f
        val baseY = h * 0.65f
        val maxBarH = minDim * 0.14f

        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(startX, 0f, startX + totalBarAreaW, 0f, accent, secondary, Shader.TileMode.CLAMP)
        }
        for (i in 0 until barCount) {
            val wave = 0.25f + 0.75f * kotlin.math.abs(sin((p * 8f + i * 0.45f) * PI).toFloat())
            val bh = maxBarH * wave
            val left = startX + i * step
            canvas.drawRoundRect(
                RectF(left, baseY - bh / 2f, left + barW, baseY + bh / 2f),
                barW / 2f,
                barW / 2f,
                barPaint,
            )
        }

        drawSubtitleDock(canvas, w, h, scene.captionSubtitle, accent, p)
    }

    private fun drawCinemaFrameTemplate(
        canvas: Canvas,
        w: Float,
        h: Float,
        scene: SceneItem,
        accent: Int,
        secondary: Int,
        p: Float,
    ) {
        val minDim = min(w, h)
        // Subtle letterbox cinema bars
        val barH = h * 0.075f
        val letterPaint = Paint().apply { color = Color.argb(230, 6, 8, 12) }
        canvas.drawRect(0f, 0f, w, barH, letterPaint)
        canvas.drawRect(0f, h - barH, w, h, letterPaint)

        val padX = w * 0.09f
        val maxW = (w - padX * 2).toInt().coerceAtLeast(100)
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = minDim * 0.062f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        drawWrappedText(
            canvas,
            animatedWords(scene.motionHeadline, p),
            titlePaint,
            padX,
            h * 0.46f,
            maxW,
            Layout.Alignment.ALIGN_CENTER,
        )

        // Glowing corner viewfinders
        val bracketPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(secondary, 180)
            style = Paint.Style.STROKE
            strokeWidth = minDim * 0.006f
        }
        val m = minDim * 0.06f
        val len = minDim * 0.055f
        val path = Path().apply {
            moveTo(m, barH + m + len); lineTo(m, barH + m); lineTo(m + len, barH + m)
            moveTo(w - m - len, barH + m); lineTo(w - m, barH + m); lineTo(w - m, barH + m + len)
        }
        canvas.drawPath(path, bracketPaint)

        drawSubtitleDock(canvas, w, h, scene.captionSubtitle, accent, p)
    }

    private fun drawSubtitleDock(
        canvas: Canvas,
        w: Float,
        h: Float,
        subtitle: String,
        accent: Int,
        p: Float,
    ) {
        val clean = subtitle.trim()
        if (clean.isBlank()) return
        val minDim = min(w, h)
        val padX = w * 0.075f
        val boxTop = h * 0.74f
        val fadeIn = (p / 0.12f).coerceIn(0f, 1f)
        val alpha = (fadeIn * 224).toInt()

        val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(alpha, 10, 13, 22)
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(accent, (fadeIn * 145).toInt())
            style = Paint.Style.STROKE
            strokeWidth = maxOf(1.5f, minDim * 0.003f)
        }

        // Build CapCut-style progressive karaoke word highlight spannable
        val words = clean.split(Regex("\\s+")).filter { it.isNotBlank() }
        val activeWordIdx = if (words.size > 1) {
            (p * words.size * 0.96f).toInt().coerceIn(0, words.lastIndex)
        } else {
            0
        }
        val displayText = if (words.size > 18) {
            // Keep captions snappy & readable by showing a sliding 14-word documentary window
            val windowSize = 14
            val startIdx = (activeWordIdx - windowSize / 2).coerceIn(0, (words.size - windowSize).coerceAtLeast(0))
            val endIdx = (startIdx + windowSize).coerceAtMost(words.size)
            val slice = words.subList(startIdx, endIdx)
            val localActive = (activeWordIdx - startIdx).coerceIn(0, slice.lastIndex)
            buildHighlightedSpannable(slice, localActive, accent, alpha)
        } else {
            buildHighlightedSpannable(words, activeWordIdx, accent, alpha)
        }

        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(255, 244, 247, 252)
            textSize = minDim * 0.041f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setShadowLayer(minDim * 0.006f, 0f, minDim * 0.003f, Color.argb(180, 0, 0, 0))
        }

        val maxTextW = (w - padX * 2f - minDim * 0.07f).toInt().coerceAtLeast(80)
        val layout = StaticLayout.Builder.obtain(displayText, 0, displayText.length, textPaint, maxTextW)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(0f, 1.15f)
            .setMaxLines(3)
            .build()

        val boxH = layout.height + minDim * 0.046f
        val rect = RectF(padX, boxTop, w - padX, boxTop + boxH)
        canvas.drawRoundRect(rect, minDim * 0.026f, minDim * 0.026f, boxPaint)
        canvas.drawRoundRect(rect, minDim * 0.026f, minDim * 0.026f, borderPaint)

        canvas.save()
        canvas.translate(rect.left + minDim * 0.035f, rect.top + minDim * 0.023f)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun buildHighlightedSpannable(
        words: List<String>,
        activeIndex: Int,
        accent: Int,
        alpha: Int,
    ): android.text.SpannableStringBuilder {
        val builder = android.text.SpannableStringBuilder()
        val dimWhite = Color.argb((alpha * 0.72f).toInt().coerceIn(90, 210), 218, 226, 238)
        val brightWhite = Color.argb(255, 255, 255, 255)
        words.forEachIndexed { idx, word ->
            val start = builder.length
            builder.append(word)
            val end = builder.length
            val color = when {
                idx == activeIndex -> accent
                idx < activeIndex -> brightWhite
                else -> dimWhite
            }
            builder.setSpan(
                android.text.style.ForegroundColorSpan(color),
                start,
                end,
                android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
            )
            if (idx != words.lastIndex) {
                builder.append(" ")
            }
        }
        return builder
    }

    /**
     * Full-bleed AI Story visual with smooth Ken Burns camera motion and
     * prominent word-by-word karaoke lyrics synced to spoken narration.
     */
    private fun drawAiStoryLyricsScene(
        canvas: Canvas,
        w: Float,
        h: Float,
        scene: SceneItem,
        visualStyle: VisualStyle,
        frames: List<Bitmap>,
        p: Float,
        globalProgress: Float,
        sceneNumber: Int,
        totalScenes: Int,
        showLyrics: Boolean,
    ) {
        val minDim = min(w, h)
        val accent = if (scene.accentHex != 0L) scene.accentHex.toInt() else visualStyle.primaryHex.toInt()
        val secondary = visualStyle.secondaryHex.toInt()
        val bg = visualStyle.bgHex.toInt()

        canvas.drawColor(bg)
        canvas.save()
        applyEntryTransition(canvas, w, h, p, scene.transitionType)

        if (frames.isNotEmpty()) {
            val frameIdx = (p * frames.size).toInt().coerceIn(0, frames.lastIndex)
            drawKenBurnsBitmap(
                canvas = canvas,
                w = w,
                h = h,
                bmp = frames[frameIdx],
                progress = p,
                sceneIndex = sceneNumber,
                cameraMovement = scene.cameraMovement,
                energyLevel = scene.energyLevel,
            )
            // Subtle floating cinema dust/light motes so every photo scene feels alive & motion-rich
            val motePaint = Paint(Paint.ANTI_ALIAS_FLAG)
            for (i in 0 until 10) {
                val mx = w * (((i * 0.173f) + p * 0.04f * if (i % 2 == 0) 1f else -1f) % 1f).let { if (it < 0f) it + 1f else it }
                val my = h * (((i * 0.291f) - p * (0.08f + (i % 3) * 0.03f)) % 1f).let { if (it < 0f) it + 1f else it }
                val alpha = (28 + (i % 4) * 14)
                motePaint.color = Color.argb(alpha, Color.red(accent), Color.green(accent), Color.blue(accent))
                canvas.drawCircle(mx, my, minDim * (0.004f + (i % 3) * 0.002f), motePaint)
            }
        } else {
            drawAtmosphericGradient(canvas, w, h, accent, secondary, bg, p)
            drawKineticBackdrop(canvas, w, h, accent, secondary, p)
        }

        // Clean bottom gradient scrim so karaoke lyrics pop without covering the upper artwork
        val scrim = LinearGradient(
            0f,
            0f,
            0f,
            h,
            intArrayOf(
                Color.argb(120, 0, 0, 0),
                Color.TRANSPARENT,
                Color.argb(115, 4, 8, 16),
                Color.argb(232, 4, 8, 16),
            ),
            floatArrayOf(0f, 0.28f, 0.62f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, w, h, Paint().apply { shader = scrim })
        canvas.restore()

        // Top story progress bar & crisp scene badge
        drawStoryProgressHeader(canvas, w, h, accent, sceneNumber, totalScenes, p, globalProgress)
        drawDocumentaryCutBadge(canvas, w, h, accent, sceneNumber, totalScenes)

        // Voice-synced bold thumbnail-style topic headline replacing plain top title
        ThumbnailTopicOverlay.drawThumbnailTopicBanner(
            canvas = canvas,
            w = w,
            h = h,
            centerY = h * 0.175f,
            scene = scene,
            accentColor = accent,
            p = p,
            compactMode = false,
            showKicker = true,
        )

        // Karaoke live lyrics dock (always uses full spoken narrationText when available)
        if (showLyrics) {
            val lyricSource = scene.narrationText.trim().ifBlank { scene.captionSubtitle.trim() }
            if (lyricSource.isNotBlank()) {
                val words = lyricSource.split(Regex("\\s+")).filter { it.isNotBlank() }
                val activeWordIdx = if (words.size > 1) {
                    (p * words.size * 0.96f).toInt().coerceIn(0, words.lastIndex)
                } else 0
                val windowSize = 12
                val startIdx = if (words.size > windowSize) {
                    (activeWordIdx - windowSize / 2).coerceIn(0, words.size - windowSize)
                } else 0
                val endIdx = (startIdx + windowSize).coerceAtMost(words.size)
                val slice = words.subList(startIdx, endIdx)
                val localActive = (activeWordIdx - startIdx).coerceIn(0, slice.lastIndex)
                val spannable = buildHighlightedSpannable(slice, localActive, accent, 255)

                val padX = w * 0.065f
                val maxTextW = (w - padX * 2f - minDim * 0.08f).toInt().coerceAtLeast(80)
                val lyricPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = minDim * 0.048f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    setShadowLayer(minDim * 0.014f, 0f, minDim * 0.004f, Color.argb(225, 0, 0, 0))
                }
                val layout = StaticLayout.Builder.obtain(spannable, 0, spannable.length, lyricPaint, maxTextW)
                    .setAlignment(Layout.Alignment.ALIGN_CENTER)
                    .setLineSpacing(0f, 1.18f)
                    .setMaxLines(3)
                    .build()

                val dockH = layout.height + minDim * 0.068f
                val dockBottom = h * 0.91f
                val dockTop = (dockBottom - dockH).coerceAtLeast(h * 0.58f)
                val dockRect = RectF(padX, dockTop, w - padX, dockTop + dockH)

                canvas.drawRoundRect(
                    dockRect,
                    minDim * 0.036f,
                    minDim * 0.036f,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(205, 8, 12, 22) },
                )
                canvas.drawRoundRect(
                    dockRect,
                    minDim * 0.036f,
                    minDim * 0.036f,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = maxOf(1.6f, minDim * 0.0038f)
                        color = withAlpha(accent, 195)
                    },
                )

                // Subtle lyrics progress sweep along bottom edge of dock
                val barPad = minDim * 0.036f
                val barW = (dockRect.width() - barPad * 2f) * p
                val barY = dockRect.bottom - minDim * 0.016f
                canvas.drawRoundRect(
                    RectF(dockRect.left + barPad, barY, dockRect.right - barPad, barY + minDim * 0.006f),
                    minDim * 0.003f,
                    minDim * 0.003f,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(65, 255, 255, 255) },
                )
                canvas.drawRoundRect(
                    RectF(dockRect.left + barPad, barY, dockRect.left + barPad + barW, barY + minDim * 0.006f),
                    minDim * 0.003f,
                    minDim * 0.003f,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent },
                )

                canvas.save()
                canvas.translate(dockRect.left + minDim * 0.04f, dockRect.top + minDim * 0.025f)
                layout.draw(canvas)
                canvas.restore()
            }
        }
    }

    private fun drawDocumentaryCutBadge(
        canvas: Canvas,
        w: Float,
        h: Float,
        accent: Int,
        sceneNumber: Int,
        totalScenes: Int,
    ) {
        val minDim = min(w, h)
        val label = "CLIP ${String.format("%02d", sceneNumber + 1)}/${String.format("%02d", totalScenes)}"
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = minDim * 0.024f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val textW = textPaint.measureText(label)
        val padH = minDim * 0.020f
        val padV = minDim * 0.010f
        val x = w * 0.05f
        val y = h * 0.054f
        val dotR = minDim * 0.007f
        val rect = RectF(x, y, x + textW + padH * 2f + dotR * 3f, y + textPaint.textSize + padV * 2f)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(168, 10, 14, 24) }
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent }
        canvas.drawRoundRect(rect, rect.height() / 2f, rect.height() / 2f, bgPaint)
        canvas.drawCircle(x + padH + dotR, rect.centerY(), dotR, dotPaint)
        canvas.drawText(
            label,
            x + padH + dotR * 3f,
            y + padV + textPaint.textSize * 0.84f,
            textPaint,
        )
    }

    private fun drawTagBadge(
        canvas: Canvas,
        x: Float,
        y: Float,
        minDim: Float,
        accent: Int,
        label: String,
    ) {
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = minDim * 0.026f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val textW = textPaint.measureText(label)
        val padH = minDim * 0.024f
        val padV = minDim * 0.012f
        val rect = RectF(x, y, x + textW + padH * 2f, y + textPaint.textSize + padV * 2f)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent }
        canvas.drawRoundRect(rect, rect.height() / 2f, rect.height() / 2f, bgPaint)
        canvas.drawText(label, x + padH, y + padV + textPaint.textSize * 0.82f, textPaint)
    }

    private fun drawStoryProgressHeader(
        canvas: Canvas,
        w: Float,
        h: Float,
        accent: Int,
        sceneNumber: Int,
        totalScenes: Int,
        sceneProgress: Float,
        globalProgress: Float,
    ) {
        if (totalScenes <= 0) return
        val minDim = min(w, h)
        val padX = w * 0.05f
        val topY = h * 0.032f
        val gap = minDim * 0.012f
        val totalBarW = w - padX * 2f
        val segW = (totalBarW - gap * (totalScenes - 1)) / totalScenes
        val barH = minDim * 0.007f

        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(85, 255, 255, 255) }
        val activePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent }

        for (i in 0 until totalScenes) {
            val left = padX + i * (segW + gap)
            val rect = RectF(left, topY, left + segW, topY + barH)
            canvas.drawRoundRect(rect, barH / 2f, barH / 2f, trackPaint)
            val fillRatio = when {
                i < sceneNumber -> 1f
                i == sceneNumber -> sceneProgress.coerceIn(0f, 1f)
                else -> 0f
            }
            if (fillRatio > 0f) {
                canvas.drawRoundRect(
                    RectF(left, topY, left + segW * fillRatio, topY + barH),
                    barH / 2f,
                    barH / 2f,
                    activePaint,
                )
            }
        }
    }

    private fun drawWrappedText(
        canvas: Canvas,
        text: String,
        paint: TextPaint,
        x: Float,
        y: Float,
        maxWidth: Int,
        alignment: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL,
    ): Float {
        if (text.isBlank()) return 0f
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, maxWidth)
            .setAlignment(alignment)
            .setLineSpacing(0f, 1.08f)
            .build()
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
        return layout.height.toFloat()
    }

    private fun animatedWords(text: String, progress: Float): String {
        val words = text.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.size <= 1) return text
        val revealProgress = (progress / 0.38f).coerceIn(0f, 1f)
        val count = (1 + (words.size - 1) * revealProgress).toInt().coerceIn(1, words.size)
        return words.take(count).joinToString(" ")
    }

    private fun easeOutCubic(x: Float): Float {
        val inv = 1f - x.coerceIn(0f, 1f)
        return 1f - inv * inv * inv
    }

    private fun withAlpha(color: Int, alpha: Int): Int {
        return Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
    }
}
