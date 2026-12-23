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
import kotlin.math.sqrt

/**
 * Real-time procedural 3D Canvas rendering engine.
 * Uses true 3D rotation matrices (Rx/Ry/Rz), perspective projection, painter's depth sorting,
 * surface normal directional lighting, and atmospheric perspective fog — compatible with both
 * live Jetpack Compose Canvas previews and exported MP4 videos with zero external dependencies.
 */
object Studio3DEngine {

    private data class Vec3(val x: Float, val y: Float, val z: Float)
    private data class ProjectedPoint(val x: Float, val y: Float, val z: Float, val scale: Float)

    fun is3DTemplate(template: MotionTemplate): Boolean = template in listOf(
        MotionTemplate.CUBE_CAROUSEL_3D,
        MotionTemplate.HOLO_SPHERE_3D,
        MotionTemplate.FLOATING_CARDS_3D,
        MotionTemplate.TUNNEL_PORTAL_3D,
    )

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
            MotionTemplate.CUBE_CAROUSEL_3D ->
                draw3DCubeStage(canvas, w, h, scene, accent, secondary, p, sceneNumber, totalScenes, drawSubtitle)

            MotionTemplate.HOLO_SPHERE_3D ->
                draw3DHoloSphere(canvas, w, h, scene, accent, secondary, p, sceneNumber, drawSubtitle)

            MotionTemplate.FLOATING_CARDS_3D ->
                draw3DFloatingCards(canvas, w, h, scene, accent, secondary, p, sceneNumber, totalScenes, drawSubtitle)

            MotionTemplate.TUNNEL_PORTAL_3D ->
                draw3DHyperTunnel(canvas, w, h, scene, accent, secondary, p, sceneNumber, drawSubtitle)

            else -> Unit
        }
    }

    // ── Shared 3D Math Helpers ──

    private fun rotateXYZ(v: Vec3, ax: Float, ay: Float, az: Float): Vec3 {
        // Rotate around X
        val cx = cos(ax)
        val sx = sin(ax)
        val y1 = v.y * cx - v.z * sx
        val z1 = v.y * sx + v.z * cx
        val x1 = v.x

        // Rotate around Y
        val cy = cos(ay)
        val sy = sin(ay)
        val x2 = x1 * cy + z1 * sy
        val z2 = -x1 * sy + z1 * cy
        val y2 = y1

        // Rotate around Z
        val cz = cos(az)
        val sz = sin(az)
        val x3 = x2 * cz - y2 * sz
        val y3 = x2 * sz + y2 * cz
        return Vec3(x3, y3, z2)
    }

    private fun project(v: Vec3, cx: Float, cy: Float, fov: Float, camDist: Float): ProjectedPoint {
        val dz = (v.z + camDist).coerceAtLeast(0.45f)
        val scale = fov / dz
        return ProjectedPoint(
            x = cx + v.x * scale,
            y = cy + v.y * scale,
            z = dz,
            scale = scale,
        )
    }

    private fun computeNormal(a: Vec3, b: Vec3, c: Vec3): Vec3 {
        val ux = b.x - a.x
        val uy = b.y - a.y
        val uz = b.z - a.z
        val vx = c.x - a.x
        val vy = c.y - a.y
        val vz = c.z - a.z
        val nx = uy * vz - uz * vy
        val ny = uz * vx - ux * vz
        val nz = ux * vy - uy * vx
        val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(0.0001f)
        return Vec3(nx / len, ny / len, nz / len)
    }

    private fun dot(a: Vec3, b: Vec3): Float = a.x * b.x + a.y * b.y + a.z * b.z

    private fun drawPerspectiveFloor(
        canvas: Canvas,
        w: Float,
        h: Float,
        horizonY: Float,
        accent: Int,
        secondary: Int,
        p: Float,
    ) {
        val minDim = min(w, h)
        // Horizon atmospheric glow
        val glow = RadialGradient(
            w * 0.5f,
            horizonY,
            minDim * 0.72f,
            intArrayOf(withAlpha(accent, 95), withAlpha(secondary, 36), Color.TRANSPARENT),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, horizonY - minDim * 0.45f, w, h, Paint().apply { shader = glow })

        // Perspective receding horizontal lines
        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeWidth = maxOf(1f, minDim * 0.0022f)
        }
        val rows = 10
        val scroll = (p * 2.5f) % 1f
        for (i in 0..rows) {
            val t = ((i + scroll) / rows).coerceIn(0f, 1f)
            val depth = t * t // perspective compression near horizon
            val y = horizonY + (h - horizonY) * depth
            gridPaint.color = withAlpha(secondary, (18 + 85 * depth).toInt())
            canvas.drawLine(0f, y, w, y, gridPaint)
        }

        // Converging vertical rails toward vanishing point
        val cols = 12
        val vanishX = w * 0.5f
        for (i in -cols / 2..cols / 2) {
            val bottomX = vanishX + i * (w / 5.5f)
            gridPaint.color = withAlpha(accent, (72 - abs(i) * 8).coerceAtLeast(14))
            canvas.drawLine(vanishX, horizonY, bottomX, h, gridPaint)
        }

        // Glowing horizon hairline
        canvas.drawLine(
            0f,
            horizonY,
            w,
            horizonY,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, horizonY, w, horizonY,
                    intArrayOf(Color.TRANSPARENT, withAlpha(accent, 185), withAlpha(secondary, 185), Color.TRANSPARENT),
                    floatArrayOf(0f, 0.35f, 0.65f, 1f),
                    Shader.TileMode.CLAMP,
                )
                strokeWidth = maxOf(1.5f, minDim * 0.0038f)
            },
        )
    }

    // ── 1. 3D Shaded Cube Stage with Orbiting Rings ──
    private fun draw3DCubeStage(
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
        val cx = w * 0.5f
        val cy = h * 0.43f
        val horizonY = h * 0.61f

        drawPerspectiveFloor(canvas, w, h, horizonY, accent, secondary, p)

        // Headline above cube
        drawCenteredText(
            canvas = canvas,
            text = scene.motionHeadline.trim().ifBlank { "SCENE ${sceneNumber + 1}" },
            w = w,
            y = h * 0.115f,
            textSize = minDim * 0.062f,
            color = Color.WHITE,
            bold = true,
            maxLines = 2,
        )

        // Floating shadow ellipse on 3D floor
        val floatOffset = sin(p * 2f * PI).toFloat() * minDim * 0.025f
        val shadowScale = 1f - (floatOffset / (minDim * 0.18f))
        canvas.drawOval(
            RectF(
                cx - minDim * 0.19f * shadowScale,
                horizonY + minDim * 0.025f,
                cx + minDim * 0.19f * shadowScale,
                horizonY + minDim * 0.068f,
            ),
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    cx, horizonY + minDim * 0.046f, minDim * 0.20f,
                    intArrayOf(withAlpha(accent, 90), Color.TRANSPARENT),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP,
                )
            },
        )

        val fov = minDim * 0.88f
        val camDist = 4.2f
        val ay = (sceneNumber * 0.7f + p * 2f * PI).toFloat()
        val ax = 0.42f + 0.28f * sin(p * 2f * PI).toFloat()
        val az = 0.16f * cos(p * 2f * PI).toFloat()

        // Orbiting 3D equatorial halo ring (back half drawn before cube)
        draw3DOrbitRing(
            canvas = canvas,
            cx = cx,
            cy = cy + floatOffset,
            radius = 1.72f,
            ax = 1.24f,
            ay = ay * 0.6f,
            az = -0.26f,
            fov = fov,
            camDist = camDist,
            color = secondary,
            frontHalfOnly = false,
            minDim = minDim,
        )

        // Build solid cube geometry
        val s = 0.92f * (0.86f + 0.14f * easeOutCubic((p / 0.3f).coerceIn(0f, 1f)))
        val baseVerts = listOf(
            Vec3(-s, -s, -s), Vec3(s, -s, -s), Vec3(s, s, -s), Vec3(-s, s, -s),
            Vec3(-s, -s, s), Vec3(s, -s, s), Vec3(s, s, s), Vec3(-s, s, s),
        )
        val rotVerts = baseVerts.map { rotateXYZ(it, ax, ay, az) }
        val projVerts = rotVerts.map { project(it, cx, cy + floatOffset, fov, camDist) }

        val faces = listOf(
            listOf(0, 1, 2, 3), // back
            listOf(4, 5, 6, 7), // front
            listOf(0, 4, 7, 3), // left
            listOf(1, 5, 6, 2), // right
            listOf(3, 2, 6, 7), // bottom
            listOf(0, 1, 5, 4), // top
        )
        val lightDir = Vec3(0.45f, -0.62f, -0.64f)

        data class FaceDraw(val indices: List<Int>, val depth: Float, val light: Float, val rim: Float)
        val sortedFaces = faces.mapIndexed { idx, indices ->
            val avgZ = indices.map { rotVerts[it].z }.average().toFloat()
            val n = computeNormal(rotVerts[indices[0]], rotVerts[indices[1]], rotVerts[indices[2]])
            val diffuse = abs(dot(n, lightDir)).coerceIn(0.18f, 1f)
            val rim = (1f - abs(n.z)).coerceIn(0f, 1f)
            FaceDraw(indices, avgZ, diffuse, rim)
        }.sortedByDescending { it.depth }

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = maxOf(2f, minDim * 0.0052f)
            strokeJoin = Paint.Join.ROUND
        }

        sortedFaces.forEachIndexed { order, face ->
            val path = Path().apply {
                val p0 = projVerts[face.indices[0]]
                moveTo(p0.x, p0.y)
                for (k in 1 until face.indices.size) {
                    val pk = projVerts[face.indices[k]]
                    lineTo(pk.x, pk.y)
                }
                close()
            }
            val baseTone = if (order % 2 == 0) accent else secondary
            val shade = 0.25f + 0.65f * face.light
            val r = (Color.red(baseTone) * shade + 24f * face.rim).toInt().coerceIn(0, 255)
            val g = (Color.green(baseTone) * shade + 24f * face.rim).toInt().coerceIn(0, 255)
            val b = (Color.blue(baseTone) * shade + 34f * face.rim).toInt().coerceIn(0, 255)
            fillPaint.color = Color.argb(178, r, g, b)
            canvas.drawPath(path, fillPaint)

            edgePaint.color = withAlpha(Color.WHITE, (110 + 130 * face.light).toInt())
            canvas.drawPath(path, edgePaint)
        }

        // Front half of orbiting halo ring wraps cleanly in front of cube!
        draw3DOrbitRing(
            canvas = canvas,
            cx = cx,
            cy = cy + floatOffset,
            radius = 1.72f,
            ax = 1.24f,
            ay = ay * 0.6f,
            az = -0.26f,
            fov = fov,
            camDist = camDist,
            color = accent,
            frontHalfOnly = true,
            minDim = minDim,
        )

        // Subtle scene index badge near floor
        draw3DBadge(canvas, cx, horizonY - minDim * 0.015f, "3D STAGE • ${sceneNumber + 1}/$totalScenes", accent, minDim)

        drawSubtitle(scene.captionSubtitle)
    }

    // ── 2. 3D Holographic Rotating Wireframe Globe ──
    private fun draw3DHoloSphere(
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
        val cx = w * 0.5f
        val cy = h * 0.43f

        // Deep cosmic glow behind globe
        canvas.drawCircle(
            cx,
            cy,
            minDim * 0.36f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    cx, cy, minDim * 0.36f,
                    intArrayOf(withAlpha(accent, 95), withAlpha(secondary, 42), Color.TRANSPARENT),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP,
                )
            },
        )

        drawCenteredText(
            canvas = canvas,
            text = scene.motionHeadline.trim().ifBlank { "GLOBAL IMPACT" },
            w = w,
            y = h * 0.115f,
            textSize = minDim * 0.060f,
            color = Color.WHITE,
            bold = true,
            maxLines = 2,
        )

        val fov = minDim * 0.90f
        val camDist = 3.6f
        val radius = 1.18f
        val ay = (p * 2f * PI + sceneNumber * 0.5f).toFloat()
        val ax = 0.28f + 0.14f * sin(p * 2f * PI).toFloat()

        // Generate latitude/longitude wireframe nodes
        val latCount = 10
        val lonCount = 18
        data class NodeDraw(val x: Float, val y: Float, val z: Float, val size: Float, val isLatBright: Boolean)
        val nodes = mutableListOf<NodeDraw>()

        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeWidth = maxOf(1f, minDim * 0.0024f)
        }

        // Latitude rings
        for (i in 1 until latCount) {
            val phi = (i.toFloat() / latCount - 0.5f) * PI.toFloat()
            val ringR = cos(phi) * radius
            val ringY = sin(phi) * radius
            var prev: ProjectedPoint? = null
            for (j in 0..lonCount) {
                val theta = (j.toFloat() / lonCount) * 2f * PI.toFloat()
                val pt = rotateXYZ(Vec3(cos(theta) * ringR, ringY, sin(theta) * ringR), ax, ay, 0f)
                val proj = project(pt, cx, cy, fov, camDist)
                prev?.let {
                    val depthAlpha = ((1f - (pt.z / (radius * 1.15f)) * 0.5f) * 145f).toInt().coerceIn(22, 165)
                    linePaint.color = withAlpha(if (i == latCount / 2) accent else secondary, depthAlpha)
                    canvas.drawLine(it.x, it.y, proj.x, proj.y, linePaint)
                }
                if (j < lonCount) {
                    val dotSize = (minDim * (0.0045f + (1f - pt.z / radius) * 0.0038f)).coerceAtLeast(1.8f)
                    nodes.add(NodeDraw(proj.x, proj.y, pt.z, dotSize, i == latCount / 2 || j % 3 == 0))
                }
                prev = proj
            }
        }

        // Longitude meridians
        for (j in 0 until lonCount step 2) {
            val theta = (j.toFloat() / lonCount) * 2f * PI.toFloat()
            var prev: ProjectedPoint? = null
            for (i in 0..latCount) {
                val phi = (i.toFloat() / latCount - 0.5f) * PI.toFloat()
                val pt = rotateXYZ(Vec3(cos(phi) * cos(theta) * radius, sin(phi) * radius, cos(phi) * sin(theta) * radius), ax, ay, 0f)
                val proj = project(pt, cx, cy, fov, camDist)
                prev?.let {
                    val depthAlpha = ((1f - (pt.z / (radius * 1.15f)) * 0.5f) * 120f).toInt().coerceIn(18, 130)
                    linePaint.color = withAlpha(accent, depthAlpha)
                    canvas.drawLine(it.x, it.y, proj.x, proj.y, linePaint)
                }
                prev = proj
            }
        }

        // Depth-sorted glowing surface vertices
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        nodes.sortedByDescending { it.z }.forEach { n ->
            val depthFrac = (1f - (n.z + radius) / (2f * radius)).coerceIn(0f, 1f)
            val alpha = (55 + 200 * depthFrac).toInt()
            dotPaint.color = if (n.isLatBright && depthFrac > 0.55f) {
                withAlpha(Color.WHITE, alpha)
            } else {
                withAlpha(accent, alpha)
            }
            canvas.drawCircle(n.x, n.y, n.size, dotPaint)
        }

        // Two tilted orbiting satellite rings with glowing beacons
        draw3DOrbitRing(canvas, cx, cy, 1.56f, 1.15f, ay * 0.8f, 0.42f, fov, camDist, accent, true, minDim)
        draw3DOrbitRing(canvas, cx, cy, 1.72f, 1.38f, -ay * 0.6f, -0.52f, fov, camDist, secondary, true, minDim)

        draw3DBadge(canvas, cx, h * 0.69f, "3D HOLO GLOBE", secondary, minDim)
        drawSubtitle(scene.captionSubtitle)
    }

    // ── 3. 3D Floating Depth Cards (Parallax Z-Space Carousel) ──
    private fun draw3DFloatingCards(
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
        val cx = w * 0.5f
        val cy = h * 0.43f
        drawPerspectiveFloor(canvas, w, h, h * 0.66f, accent, secondary, p)

        // 3D depth dust particles flying toward camera
        val particlePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        for (i in 0 until 20) {
            val zProgress = ((p * 1.4f + i * 0.08f) % 1f)
            val spreadX = ((i * 37 % 100) / 50f - 1f) * w * 0.52f
            val spreadY = ((i * 53 % 100) / 50f - 1f) * h * 0.34f
            val scale = 0.25f + zProgress * 1.9f
            val px = cx + spreadX * scale * 0.55f
            val py = cy + spreadY * scale * 0.55f
            particlePaint.color = withAlpha(if (i % 2 == 0) accent else secondary, (45 + 160 * zProgress).toInt())
            canvas.drawCircle(px, py, maxOf(1.5f, minDim * 0.0042f * scale), particlePaint)
        }

        val sentences = scene.narrationText.trim()
            .split(Regex("[,.;।!?]+"))
            .map { it.trim() }
            .filter { it.length > 2 }
        val cardTexts = listOf(
            sentences.getOrNull(1) ?: "DEPTH • PERSPECTIVE",
            sentences.getOrNull(2) ?: "SCENE ${sceneNumber + 1} / $totalScenes",
            scene.motionHeadline.trim().ifBlank { sentences.getOrNull(0) ?: "3D STORY" },
        )

        val fov = minDim * 0.96f
        val camDist = 3.2f
        val cardW = 1.46f
        val cardH = 0.94f

        data class CardDraw(val text: String, val centerZ: Float, val color: Int, val isFront: Boolean, val proj: List<ProjectedPoint>)

        val cards = listOf(0, 1, 2).map { idx ->
            val isFront = idx == 2
            val zDepth = when (idx) {
                0 -> 1.35f - p * 0.55f
                1 -> 0.72f - p * 0.40f
                else -> 0.15f - sin(p * PI).toFloat() * 0.20f
            }
            val shiftX = when (idx) {
                0 -> -0.82f + p * 0.30f
                1 -> 0.80f - p * 0.28f
                else -> 0f
            }
            val shiftY = when (idx) {
                0 -> -0.35f
                1 -> 0.18f
                else -> -0.05f
            }
            val yaw = when (idx) {
                0 -> 0.46f - p * 0.22f
                1 -> -0.44f + p * 0.22f
                else -> 0.14f * sin(p * 2f * PI).toFloat()
            }
            val pitch = -0.08f * cos(p * 2f * PI).toFloat()
            val corners = listOf(
                Vec3(-cardW / 2f, -cardH / 2f, 0f),
                Vec3(cardW / 2f, -cardH / 2f, 0f),
                Vec3(cardW / 2f, cardH / 2f, 0f),
                Vec3(-cardW / 2f, cardH / 2f, 0f),
            ).map { c ->
                val r = rotateXYZ(c, pitch, yaw, 0f)
                Vec3(r.x + shiftX, r.y + shiftY, r.z + zDepth)
            }
            val proj = corners.map { project(it, cx, cy, fov, camDist) }
            CardDraw(
                text = cardTexts[idx],
                centerZ = zDepth,
                color = if (idx % 2 == 0) accent else secondary,
                isFront = isFront,
                proj = proj,
            )
        }.sortedByDescending { it.centerZ }

        cards.forEach { card ->
            val path = Path().apply {
                moveTo(card.proj[0].x, card.proj[0].y)
                lineTo(card.proj[1].x, card.proj[1].y)
                lineTo(card.proj[2].x, card.proj[2].y)
                lineTo(card.proj[3].x, card.proj[3].y)
                close()
            }
            val fillAlpha = if (card.isFront) 225 else 155
            canvas.drawPath(
                path,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (card.isFront) Color.argb(fillAlpha, 12, 20, 38) else Color.argb(fillAlpha, 10, 14, 26)
                },
            )
            // Specular glossy sweep across front card
            if (card.isFront) {
                val sheenX = card.proj[0].x + (card.proj[1].x - card.proj[0].x) * p
                canvas.save()
                canvas.clipPath(path)
                canvas.drawRect(
                    RectF(sheenX - minDim * 0.14f, 0f, sheenX + minDim * 0.08f, h),
                    Paint().apply {
                        shader = LinearGradient(
                            sheenX - minDim * 0.14f, 0f, sheenX + minDim * 0.08f, 0f,
                            intArrayOf(Color.TRANSPARENT, withAlpha(Color.WHITE, 42), Color.TRANSPARENT),
                            floatArrayOf(0f, 0.5f, 1f),
                            Shader.TileMode.CLAMP,
                        )
                    },
                )
                canvas.restore()
            }
            canvas.drawPath(
                path,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = maxOf(1.8f, minDim * if (card.isFront) 0.006f else 0.0032f)
                    color = withAlpha(card.color, if (card.isFront) 240 else 150)
                },
            )

            // Draw perspective-centered text inside each card
            val midX = card.proj.map { it.x }.average().toFloat()
            val midY = card.proj.map { it.y }.average().toFloat()
            val estWidth = (abs(card.proj[1].x - card.proj[0].x) * 0.80f).toInt().coerceAtLeast(60)
            val txtPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = withAlpha(Color.WHITE, if (card.isFront) 252 else 175)
                textSize = minDim * (if (card.isFront) 0.048f else 0.025f)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val layout = StaticLayout.Builder.obtain(card.text.take(64), 0, card.text.take(64).length, txtPaint, estWidth)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setMaxLines(if (card.isFront) 3 else 2)
                .build()
            canvas.save()
            canvas.translate(midX - estWidth / 2f, midY - layout.height / 2f)
            layout.draw(canvas)
            canvas.restore()
        }

        drawSubtitle(scene.captionSubtitle)
    }

    // ── 4. 3D Hyper Tunnel / Flying Perspective Portal ──
    private fun draw3DHyperTunnel(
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
        val cx = w * 0.5f + sin(p * 2f * PI).toFloat() * w * 0.045f
        val cy = h * 0.45f + cos(p * 2f * PI).toFloat() * h * 0.028f

        // Vanishing core vortex glow
        canvas.drawCircle(
            cx,
            cy,
            minDim * 0.34f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    cx, cy, minDim * 0.34f,
                    intArrayOf(withAlpha(Color.WHITE, 125), withAlpha(accent, 115), Color.TRANSPARENT),
                    floatArrayOf(0f, 0.38f, 1f),
                    Shader.TileMode.CLAMP,
                )
            },
        )

        val sides = 6 // sleek hexagonal sci-fi 3D tunnel gates
        val ringCount = 9
        val fov = minDim * 0.90f
        val maxZ = 9.0f
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
        }

        val prevRingPoints = mutableListOf<List<ProjectedPoint>>()
        for (i in ringCount - 1 downTo 0) {
            val zNorm = ((i.toFloat() - (p * 3.0f) % 1f) / ringCount).coerceIn(0.05f, 1f)
            val z = zNorm * maxZ + 0.5f
            val roll = z * 0.14f + p * 1.2f + sceneNumber * 0.4f
            val r = 1.65f
            val pts = (0 until sides).map { s ->
                val theta = roll + s * (2f * PI.toFloat() / sides)
                project(Vec3(cos(theta) * r, sin(theta) * r, z), cx, cy, fov, 0.25f)
            }
            val depthFrac = (1f - zNorm).coerceIn(0f, 1f)
            val path = Path().apply {
                moveTo(pts[0].x, pts[0].y)
                for (k in 1 until pts.size) lineTo(pts[k].x, pts[k].y)
                close()
            }
            ringPaint.color = withAlpha(if (i % 2 == 0) accent else secondary, (40 + 210 * depthFrac).toInt())
            ringPaint.strokeWidth = maxOf(1.5f, minDim * (0.002f + 0.009f * depthFrac))
            canvas.drawPath(path, ringPaint)

            // Connect corner rails between adjacent rings for genuine 3D corridor feel
            prevRingPoints.lastOrNull()?.let { backPts ->
                ringPaint.strokeWidth = maxOf(1f, minDim * (0.0015f + 0.004f * depthFrac))
                ringPaint.color = withAlpha(Color.WHITE, (22 + 95 * depthFrac).toInt())
                for (s in 0 until sides) {
                    canvas.drawLine(backPts[s].x, backPts[s].y, pts[s].x, pts[s].y, ringPaint)
                }
            }
            prevRingPoints.add(pts)
        }

        // High-speed 3D warp starlight streaks
        val streakPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
        for (i in 0 until 18) {
            val angle = i * (2f * PI.toFloat() / 18f) + p * 0.5f
            val phase = (p * 2.2f + i * 0.13f) % 1f
            val r0 = minDim * (0.06f + phase * 0.58f)
            val r1 = r0 + minDim * (0.03f + phase * 0.09f)
            streakPaint.color = withAlpha(if (i % 3 == 0) Color.WHITE else accent, (195 * phase).toInt())
            streakPaint.strokeWidth = maxOf(1.4f, minDim * 0.004f * phase)
            canvas.drawLine(
                cx + cos(angle) * r0,
                cy + sin(angle) * r0,
                cx + cos(angle) * r1,
                cy + sin(angle) * r1,
                streakPaint,
            )
        }

        // Headline zooms dramatically out of the 3D tunnel toward viewer!
        val zoomEase = easeOutCubic((p / 0.55f).coerceIn(0f, 1f))
        val textScale = 0.55f + 0.48f * zoomEase
        canvas.save()
        canvas.scale(textScale, textScale, cx, cy)
        drawCenteredText(
            canvas = canvas,
            text = scene.motionHeadline.trim().ifBlank { "NEXT LEVEL" },
            w = w,
            y = cy - minDim * 0.055f,
            textSize = minDim * 0.070f,
            color = Color.WHITE,
            bold = true,
            maxLines = 2,
        )
        canvas.restore()

        draw3DBadge(canvas, cx, h * 0.69f, "3D HYPER TUNNEL", accent, minDim)
        drawSubtitle(scene.captionSubtitle)
    }

    private fun draw3DOrbitRing(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        ax: Float,
        ay: Float,
        az: Float,
        fov: Float,
        camDist: Float,
        color: Int,
        frontHalfOnly: Boolean,
        minDim: Float,
    ) {
        val steps = 40
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = maxOf(1.6f, minDim * 0.0048f)
            strokeCap = Paint.Cap.ROUND
        }
        var prev: ProjectedPoint? = null
        var prevZ = 0f
        for (i in 0..steps) {
            val theta = (i.toFloat() / steps) * 2f * PI.toFloat()
            val v = rotateXYZ(Vec3(cos(theta) * radius, 0f, sin(theta) * radius), ax, ay, az)
            val proj = project(v, cx, cy, fov, camDist)
            val isFront = v.z <= 0f
            if (prev != null && (if (frontHalfOnly) isFront else !isFront)) {
                val alpha = if (frontHalfOnly) 225 else 85
                paint.color = withAlpha(color, alpha)
                canvas.drawLine(prev.x, prev.y, proj.x, proj.y, paint)
            }
            if (i == steps / 4 && frontHalfOnly && isFront) {
                canvas.drawCircle(proj.x, proj.y, minDim * 0.014f, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = Color.WHITE })
            }
            prev = proj
            prevZ = v.z
        }
        @Suppress("UNUSED_EXPRESSION") prevZ
    }

    private fun draw3DBadge(canvas: Canvas, cx: Float, y: Float, text: String, accent: Int, minDim: Float) {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = minDim * 0.023f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val tw = paint.measureText(text)
        val padH = minDim * 0.028f
        val padV = minDim * 0.012f
        val rect = RectF(cx - tw / 2f - padH, y - padV, cx + tw / 2f + padH, y + paint.textSize + padV * 0.4f)
        canvas.drawRoundRect(rect, rect.height() / 2f, rect.height() / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(185, 8, 14, 28) })
        canvas.drawRoundRect(
            rect,
            rect.height() / 2f,
            rect.height() / 2f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = maxOf(1.2f, minDim * 0.0028f)
                color = withAlpha(accent, 210)
            },
        )
        canvas.drawText(text, cx, y + paint.textSize * 0.85f, paint)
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
            setShadowLayer(textSize * 0.18f, 0f, textSize * 0.06f, Color.argb(190, 0, 0, 0))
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

    private fun easeOutCubic(x: Float): Float {
        val inv = 1f - x.coerceIn(0f, 1f)
        return 1f - inv * inv * inv
    }

    private fun withAlpha(color: Int, alpha: Int): Int {
        return Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
    }
}
