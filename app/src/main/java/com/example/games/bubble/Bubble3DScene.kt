package com.example.games.bubble

import android.opengl.GLES30
import android.opengl.Matrix
import com.example.data.BoardTheme
import com.example.data.GraphicsQuality
import com.example.engine3d.ArcadeSceneRenderer
import com.example.engine3d.Camera3DController
import com.example.engine3d.CameraPreset
import com.example.engine3d.GpuMesh
import com.example.engine3d.MeshFactory
import com.example.engine3d.PbrShaderProgram
import com.example.engine3d.TextureFactory
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

data class Bubble3DRenderState(
    val grid: Map<Pair<Int, Int>, BubbleColor> = emptyMap(),
    val currentBubble: BubbleColor = BubbleColor.CYAN,
    val nextBubble: BubbleColor = BubbleColor.ROSE,
    val aimAngleRad: Float = 0f,
    val activePowerUp: BubblePowerUp = BubblePowerUp.NONE,
    val flyingBubble: FlyingBubble? = null,
    val burstEvents: List<BubbleBurstEvent> = emptyList(),
    val gameOver: Boolean = false,
    val levelCleared: Boolean = false
)

private data class BubbleParticle(
    var x: Float,
    var y: Float,
    var z: Float,
    var vx: Float,
    var vy: Float,
    var vz: Float,
    var r: Float,
    var g: Float,
    var b: Float,
    var life: Float
)

/**
 * Real-time OpenGL ES 3.0 3D inclined crystal arcade arena for Bubble Shooter.
 * Maps arena coordinates (0..1000, 0..1320) onto a recessed 3D PBR stage at Y=0.
 */
class Bubble3DScene(
    val camera: Camera3DController = Camera3DController(
        initialPreset = CameraPreset.CINEMATIC_3D,
        baseDistance = 8.1f,
        targetY = 0f
    )
) : ArcadeSceneRenderer {

    private val shader = PbrShaderProgram()

    @Volatile
    var renderState: Bubble3DRenderState = Bubble3DRenderState()

    private var studioStageMesh: GpuMesh? = null
    private var floorMesh: GpuMesh? = null
    private var frameMesh: GpuMesh? = null
    private var sideRailMesh: GpuMesh? = null
    private var topRailMesh: GpuMesh? = null
    private var dangerBarMesh: GpuMesh? = null
    private var bubbleMesh: GpuMesh? = null
    private var shadowMesh: GpuMesh? = null
    private var cannonBaseMesh: GpuMesh? = null
    private var cannonBarrelMesh: GpuMesh? = null
    private var muzzleCollarMesh: GpuMesh? = null
    private var launcherRingMesh: GpuMesh? = null
    private var aimBeadMesh: GpuMesh? = null
    private var haloRingMesh: GpuMesh? = null
    private var sparkMesh: GpuMesh? = null

    private var shadowTexId = 0
    private var glowTexId = 0
    private var animClock = 0f
    private var lastBurstSeq = -1L
    private val particles = ArrayList<BubbleParticle>(96)
    private val model = FloatArray(16)

    companion object {
        private const val WORLD_W = 4.2f
        private const val WORLD_D = 5.54f
        private const val BUBBLE_WORLD_R = WORLD_W / (BubbleGeometry.COLS_EVEN * 2f) * 0.94f
    }

    override fun onSurfaceCreated(quality: GraphicsQuality, boardTheme: BoardTheme) {
        shader.compileIfNeeded()
        val segs = quality.sphereSegments
        studioStageMesh = MeshFactory.createPlane(24f, 24f)
        floorMesh = MeshFactory.createPlane(WORLD_W, WORLD_D)
        frameMesh = MeshFactory.createChamferedBlock(WORLD_W + 0.44f, 0.32f, WORLD_D + 0.44f, 0.08f)
        sideRailMesh = MeshFactory.createChamferedBlock(0.18f, 0.34f, WORLD_D + 0.36f, 0.04f)
        topRailMesh = MeshFactory.createChamferedBlock(WORLD_W + 0.36f, 0.34f, 0.18f, 0.04f)
        dangerBarMesh = MeshFactory.createBox(WORLD_W - 0.08f, 0.024f, 0.035f)
        bubbleMesh = MeshFactory.createSphere(BUBBLE_WORLD_R, (segs * 0.75f).toInt().coerceAtLeast(14), segs)
        shadowMesh = MeshFactory.createPlane(BUBBLE_WORLD_R * 2.5f, BUBBLE_WORLD_R * 2.5f)
        cannonBaseMesh = MeshFactory.createCylinder(0.32f, 0.38f, 0.22f, segs)
        cannonBarrelMesh = MeshFactory.createCylinder(0.12f, 0.14f, 0.56f, segs)
        muzzleCollarMesh = MeshFactory.createTorusRing(0.14f, 0.026f, segs, 10)
        launcherRingMesh = MeshFactory.createTorusRing(0.41f, 0.028f, segs, 10)
        aimBeadMesh = MeshFactory.createSphere(0.042f, 10, 14)
        haloRingMesh = MeshFactory.createTorusRing(BUBBLE_WORLD_R * 1.24f, 0.024f, segs, 10)
        sparkMesh = MeshFactory.createPlane(0.18f, 0.18f)

        shadowTexId = TextureFactory.createSoftShadowTexture()
        glowTexId = TextureFactory.createGlowParticleTexture()
    }

    override fun onSurfaceChanged(width: Int, height: Int) {
        camera.setViewport(width, height)
    }

    private fun arenaToWorld(ax: Float, ay: Float): Pair<Float, Float> {
        val wx = (ax / BubbleGeometry.ARENA_W - 0.5f) * WORLD_W
        val wz = (ay / BubbleGeometry.ARENA_H - 0.5f) * WORLD_D
        return wx to wz
    }

    fun screenToArena(sx: Float, sy: Float): Pair<Float, Float>? {
        val hit = camera.unprojectToHorizontalPlane(sx, sy, planeY = BUBBLE_WORLD_R) ?: return null
        val ax = ((hit.first / WORLD_W) + 0.5f) * BubbleGeometry.ARENA_W
        val ay = ((hit.second / WORLD_D) + 0.5f) * BubbleGeometry.ARENA_H
        return ax.coerceIn(0f, BubbleGeometry.ARENA_W) to ay.coerceIn(0f, BubbleGeometry.ARENA_H)
    }

    override fun onDrawFrame(dtSeconds: Float, quality: GraphicsQuality, boardTheme: BoardTheme) {
        animClock += dtSeconds
        camera.stepAndUpdateMatrices(dtSeconds)

        val st = renderState
        val maxId = st.burstEvents.maxOfOrNull { it.id } ?: -1L
        if (maxId > lastBurstSeq) {
            lastBurstSeq = maxId
            st.burstEvents.take(14).forEach { ev ->
                val (wx, wz) = arenaToWorld(ev.x, ev.y)
                val (r, g, b) = ev.color.rgb
                repeat(5) {
                    particles.add(
                        BubbleParticle(
                            x = wx,
                            y = BUBBLE_WORLD_R + 0.05f,
                            z = wz,
                            vx = (Random.nextFloat() - 0.5f) * 2.4f,
                            vy = Random.nextFloat() * 2.2f + 0.6f,
                            vz = (Random.nextFloat() - 0.5f) * 2.4f,
                            r = r, g = g, b = b,
                            life = 0.42f
                        )
                    )
                }
            }
        }

        val vp = camera.viewProjMatrix
        shader.use(camera.cameraPos, quality.enableReflections)

        val (fr, fg, fb) = boardTheme.frameColorRgb
        val (ar, ag, ab) = boardTheme.accentColorRgb

        // Expansive lit 3D studio tabletop stage beneath the arcade deck
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, 0f, -0.35f, 0f)
        studioStageMesh?.let {
            shader.drawMesh(
                it, model, vp,
                0.08f, 0.12f, 0.23f,
                metallic = 0.10f, roughness = 0.54f, clearcoat = 0.35f, patternType = 2
            )
        }

        // Beveled 3D outer cabinet chassis
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, 0f, -0.17f, 0f)
        frameMesh?.let {
            shader.drawMesh(it, model, vp, fr, fg, fb, metallic = 0.22f, roughness = 0.34f, clearcoat = 0.62f, patternType = 1)
        }

        // Cosmic velvet arcade deck floor
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, 0f, 0.002f, 0f)
        floorMesh?.let {
            val floorCol = when (boardTheme) {
                BoardTheme.EMERALD -> Triple(0.05f, 0.14f, 0.12f)
                BoardTheme.MARBLE -> Triple(0.11f, 0.13f, 0.20f)
                else -> Triple(0.04f, 0.07f, 0.14f)
            }
            shader.drawMesh(it, model, vp, floorCol.first, floorCol.second, floorCol.third, metallic = 0.08f, roughness = 0.32f, clearcoat = 0.55f)
        }

        // Left / Right / Ceiling metallic bumper rails
        val leftX = -(WORLD_W * 0.5f + 0.11f)
        val rightX = (WORLD_W * 0.5f + 0.11f)
        listOf(leftX, rightX).forEach { rx ->
            Matrix.setIdentityM(model, 0)
            Matrix.translateM(model, 0, rx, 0.15f, 0f)
            sideRailMesh?.let {
                shader.drawMesh(it, model, vp, ar, ag, ab, metallic = 0.75f, roughness = 0.20f, clearcoat = 0.74f)
            }
        }
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, 0f, 0.15f, -(WORLD_D * 0.5f + 0.11f))
        topRailMesh?.let {
            shader.drawMesh(it, model, vp, ar, ag, ab, metallic = 0.75f, roughness = 0.20f, clearcoat = 0.74f)
        }

        // Glowing crimson danger threshold line
        val (_, dangerZ) = arenaToWorld(BubbleGeometry.ARENA_W * 0.5f, BubbleGeometry.DANGER_ROW * BubbleGeometry.ROW_HEIGHT)
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, 0f, 0.015f, dangerZ)
        dangerBarMesh?.let {
            shader.drawMesh(it, model, vp, 0.94f, 0.25f, 0.36f, emissiveR = 0.55f, emissiveG = 0.06f, emissiveB = 0.12f)
        }

        // Projected 3D aiming guide beads with breathing scale
        if (st.flyingBubble == null && !st.gameOver && !st.levelCleared) {
            val isLaser = st.activePowerUp == BubblePowerUp.LASER
            val pathPts = BubbleGeometry.computeAimPath(st.aimAngleRad, st.grid, penetrate = isLaser)
            val beadCol = when (st.activePowerUp) {
                BubblePowerUp.BOMB -> Triple(1.0f, 0.65f, 0.15f)
                BubblePowerUp.LASER -> Triple(0.15f, 0.92f, 1.0f)
                BubblePowerUp.RAINBOW -> prismColor(animClock)
                BubblePowerUp.NONE -> st.currentBubble.rgb
            }
            for (i in 0 until pathPts.size - 1) {
                val (ax0, ay0) = pathPts[i]
                val (ax1, ay1) = pathPts[i + 1]
                val segDist = hypot(ax1 - ax0, ay1 - ay0)
                val dots = (segDist / 52f).toInt().coerceIn(2, 24)
                for (d in 1..dots) {
                    val t = d.toFloat() / dots
                    val (wx, wz) = arenaToWorld(ax0 + (ax1 - ax0) * t, ay0 + (ay1 - ay0) * t)
                    val pulse = 1.0f + sin(animClock * 7f - d * 0.6f) * 0.18f
                    val baseScale = if (isLaser) 1.35f * pulse else pulse
                    Matrix.setIdentityM(model, 0)
                    Matrix.translateM(model, 0, wx, BUBBLE_WORLD_R * 0.72f, wz)
                    Matrix.scaleM(model, 0, baseScale, baseScale, baseScale)
                    aimBeadMesh?.let {
                        shader.drawMesh(
                            it, model, vp,
                            beadCol.first, beadCol.second, beadCol.third,
                            emissiveR = beadCol.first * 0.85f,
                            emissiveG = beadCol.second * 0.85f,
                            emissiveB = beadCol.third * 0.85f
                        )
                    }
                }
            }
        }

        // Static grid spheres
        st.grid.forEach { (pos, col) ->
            val (ax, ay) = BubbleGeometry.cellCenter(pos.first, pos.second)
            val (wx, wz) = arenaToWorld(ax, ay)
            drawBubbleOrb(wx, BUBBLE_WORLD_R, wz, col.rgb, BubblePowerUp.NONE, vp, quality.enableShadows)
        }

        // Flying projectile orb
        st.flyingBubble?.let { fb ->
            val (wx, wz) = arenaToWorld(fb.x, fb.y)
            val orbRgb = if (fb.powerUp == BubblePowerUp.RAINBOW) prismColor(animClock * 2.4f) else fb.color.rgb
            drawBubbleOrb(wx, BUBBLE_WORLD_R + 0.04f, wz, orbRgb, fb.powerUp, vp, quality.enableShadows)
        }

        // Rotating 3D Cannon Pedestal + Glowing Ring + Barrel + Muzzle Collar + Chambered Orb
        val (lx, lz) = arenaToWorld(BubbleGeometry.LAUNCHER_X, BubbleGeometry.LAUNCHER_Y)
        val chamberCol = when (st.activePowerUp) {
            BubblePowerUp.BOMB -> Triple(0.16f, 0.14f, 0.16f)
            BubblePowerUp.RAINBOW -> prismColor(animClock * 2f)
            BubblePowerUp.LASER -> Triple(0.10f, 0.90f, 1.0f)
            BubblePowerUp.NONE -> st.currentBubble.rgb
        }

        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, lx, 0.11f, lz)
        cannonBaseMesh?.let {
            shader.drawMesh(it, model, vp, 0.22f, 0.28f, 0.40f, metallic = 0.78f, roughness = 0.22f, clearcoat = 0.70f)
        }

        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, lx, 0.025f, lz)
        launcherRingMesh?.let {
            shader.drawMesh(
                it, model, vp,
                chamberCol.first, chamberCol.second, chamberCol.third,
                metallic = 0.6f, roughness = 0.18f,
                emissiveR = chamberCol.first * 0.45f,
                emissiveG = chamberCol.second * 0.45f,
                emissiveB = chamberCol.third * 0.45f
            )
        }

        val aimDeg = -(st.aimAngleRad * 180f / PI.toFloat())
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, lx, 0.18f, lz)
        Matrix.rotateM(model, 0, aimDeg, 0f, 1f, 0f)
        Matrix.translateM(model, 0, 0f, 0f, -0.26f)
        Matrix.rotateM(model, 0, 90f, 1f, 0f, 0f)
        cannonBarrelMesh?.let {
            shader.drawMesh(it, model, vp, ar, ag, ab, metallic = 0.84f, roughness = 0.16f, clearcoat = 0.84f)
        }

        // Muzzle collar torus at tip of barrel
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, lx, 0.18f, lz)
        Matrix.rotateM(model, 0, aimDeg, 0f, 1f, 0f)
        Matrix.translateM(model, 0, 0f, 0f, -0.54f)
        Matrix.rotateM(model, 0, 90f, 1f, 0f, 0f)
        muzzleCollarMesh?.let {
            shader.drawMesh(
                it, model, vp,
                chamberCol.first, chamberCol.second, chamberCol.third,
                metallic = 0.65f, roughness = 0.16f, clearcoat = 0.85f,
                emissiveR = chamberCol.first * 0.35f,
                emissiveG = chamberCol.second * 0.35f,
                emissiveB = chamberCol.third * 0.35f
            )
        }

        drawBubbleOrb(lx, BUBBLE_WORLD_R + 0.12f, lz, chamberCol, st.activePowerUp, vp, quality.enableShadows)

        // Burst sparks
        if (particles.isNotEmpty()) {
            GLES30.glEnable(GLES30.GL_BLEND)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
            GLES30.glDepthMask(false)
            val iter = particles.iterator()
            while (iter.hasNext()) {
                val p = iter.next()
                p.life -= dtSeconds
                if (p.life <= 0f) {
                    iter.remove()
                    continue
                }
                p.x += p.vx * dtSeconds
                p.y = (p.y + p.vy * dtSeconds).coerceAtLeast(0.04f)
                p.z += p.vz * dtSeconds
                p.vy -= 5.2f * dtSeconds

                Matrix.setIdentityM(model, 0)
                Matrix.translateM(model, 0, p.x, p.y, p.z)
                val sc = (p.life / 0.42f).coerceIn(0.2f, 1.2f)
                Matrix.scaleM(model, 0, sc, sc, sc)
                sparkMesh?.let {
                    shader.drawMesh(
                        it, model, vp,
                        p.r, p.g, p.b,
                        alpha = sc, textureId = glowTexId, unlitSprite = true,
                        emissiveR = p.r, emissiveG = p.g, emissiveB = p.b
                    )
                }
            }
            GLES30.glDepthMask(true)
            GLES30.glDisable(GLES30.GL_BLEND)
        }
    }

    private fun drawBubbleOrb(
        wx: Float,
        wy: Float,
        wz: Float,
        rgb: Triple<Float, Float, Float>,
        powerUp: BubblePowerUp,
        vp: FloatArray,
        enableShadows: Boolean
    ) {
        if (enableShadows) {
            GLES30.glEnable(GLES30.GL_BLEND)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
            GLES30.glDepthMask(false)
            Matrix.setIdentityM(model, 0)
            Matrix.translateM(model, 0, wx + 0.02f, 0.008f, wz + 0.02f)
            shadowMesh?.let {
                shader.drawMesh(it, model, vp, 1f, 1f, 1f, alpha = 0.50f, textureId = shadowTexId, unlitSprite = true)
            }
            GLES30.glDepthMask(true)
            GLES30.glDisable(GLES30.GL_BLEND)
        }

        if (powerUp != BubblePowerUp.NONE) {
            Matrix.setIdentityM(model, 0)
            Matrix.translateM(model, 0, wx, wy, wz)
            Matrix.rotateM(model, 0, animClock * 180f, 0f, 1f, 0.35f)
            val ringCol = when (powerUp) {
                BubblePowerUp.BOMB -> Triple(1.0f, 0.55f, 0.12f)
                BubblePowerUp.LASER -> Triple(0.15f, 0.95f, 1.0f)
                else -> prismColor(animClock * 3f)
            }
            haloRingMesh?.let {
                shader.drawMesh(
                    it, model, vp,
                    ringCol.first, ringCol.second, ringCol.third,
                    emissiveR = ringCol.first * 0.7f,
                    emissiveG = ringCol.second * 0.7f,
                    emissiveB = ringCol.third * 0.7f
                )
            }
        }

        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, wx, wy, wz)
        bubbleMesh?.let {
            shader.drawMesh(
                it, model, vp,
                rgb.first, rgb.second, rgb.third,
                metallic = if (powerUp == BubblePowerUp.BOMB) 0.78f else 0.10f,
                roughness = 0.10f,
                clearcoat = 0.98f,
                emissiveR = rgb.first * 0.20f,
                emissiveG = rgb.second * 0.20f,
                emissiveB = rgb.third * 0.20f
            )
        }
    }

    private fun prismColor(t: Float): Triple<Float, Float, Float> {
        val r = (sin(t) * 0.5f + 0.5f).coerceIn(0.2f, 1f)
        val g = (sin(t + 2.1f) * 0.5f + 0.5f).coerceIn(0.2f, 1f)
        val b = (sin(t + 4.2f) * 0.5f + 0.5f).coerceIn(0.2f, 1f)
        return Triple(r, g, b)
    }

    override fun onRelease() {
        studioStageMesh?.release()
        floorMesh?.release()
        frameMesh?.release()
        sideRailMesh?.release()
        topRailMesh?.release()
        dangerBarMesh?.release()
        bubbleMesh?.release()
        shadowMesh?.release()
        cannonBaseMesh?.release()
        cannonBarrelMesh?.release()
        muzzleCollarMesh?.release()
        launcherRingMesh?.release()
        aimBeadMesh?.release()
        haloRingMesh?.release()
        sparkMesh?.release()
        if (shadowTexId != 0) GLES30.glDeleteTextures(1, intArrayOf(shadowTexId), 0)
        if (glowTexId != 0) GLES30.glDeleteTextures(1, intArrayOf(glowTexId), 0)
        shadowTexId = 0
        glowTexId = 0
        shader.release()
    }
}
