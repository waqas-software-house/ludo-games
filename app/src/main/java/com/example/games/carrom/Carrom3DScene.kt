package com.example.games.carrom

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
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

data class Carrom3DRenderState(
    val pieces: List<CarromPiece> = emptyList(),
    val strikerX: Float = 500f,
    val strikerY: Float = CarromPhysics.BASELINE_BOTTOM_Y,
    val activeSide: CarromBaselineSide = CarromBaselineSide.BOTTOM,
    val strikerRgb: Triple<Float, Float, Float> = Triple(0.18f, 0.76f, 0.98f),
    val isHumanTurn: Boolean = true,
    val isShooting: Boolean = false,
    val dragPullWorld: Pair<Float, Float>? = null, // (x, y) in 0..1000 board space
    val shotPowerPct: Float = 0.72f,
    val sparkEvents: List<Pair<Float, Float>> = emptyList()
)

private data class SparkParticle(
    var x: Float,
    var y: Float,
    var z: Float,
    var vx: Float,
    var vy: Float,
    var vz: Float,
    var life: Float
)

class Carrom3DScene(
    val camera: Camera3DController = Camera3DController(
        initialPreset = CameraPreset.CINEMATIC_3D,
        baseDistance = 7.4f,
        targetY = -0.02f
    )
) : ArcadeSceneRenderer {

    private val shader = PbrShaderProgram()

    @Volatile
    var renderState: Carrom3DRenderState = Carrom3DRenderState()

    private var studioStageMesh: GpuMesh? = null
    private var boardPlaneMesh: GpuMesh? = null
    private var frameMesh: GpuMesh? = null
    private var coinMesh: GpuMesh? = null
    private var strikerMesh: GpuMesh? = null
    private var strikerRingMesh: GpuMesh? = null
    private var pocketBezelMesh: GpuMesh? = null
    private var baselineGlowMesh: GpuMesh? = null
    private var shadowMesh: GpuMesh? = null
    private var aimBarMesh: GpuMesh? = null
    private var sparkMesh: GpuMesh? = null

    private var boardTexId = 0
    private var activeTheme: BoardTheme? = null
    private var shadowTexId = 0
    private var glowTexId = 0

    private val particles = ArrayList<SparkParticle>(64)
    private var lastSparkRef: List<Pair<Float, Float>> = emptyList()
    private var animClock = 0f
    private val model = FloatArray(16)

    override fun onSurfaceCreated(quality: GraphicsQuality, boardTheme: BoardTheme) {
        shader.compileIfNeeded()
        val segs = quality.sphereSegments
        studioStageMesh = MeshFactory.createPlane(24f, 24f)
        boardPlaneMesh = MeshFactory.createPlane(4.8f, 4.8f)
        frameMesh = MeshFactory.createChamferedBlock(5.36f, 0.36f, 5.36f, 0.08f)
        coinMesh = MeshFactory.createCylinder(0.095f, 0.095f, 0.055f, segs)
        strikerMesh = MeshFactory.createCylinder(0.128f, 0.128f, 0.068f, segs)
        strikerRingMesh = MeshFactory.createTorusRing(0.082f, 0.015f, segs, 10)
        pocketBezelMesh = MeshFactory.createTorusRing(0.22f, 0.025f, segs, 10)
        baselineGlowMesh = MeshFactory.createBox(1.0f, 0.012f, 0.035f)
        shadowMesh = MeshFactory.createPlane(0.32f, 0.32f)
        aimBarMesh = MeshFactory.createBox(0.045f, 0.02f, 1.0f)
        sparkMesh = MeshFactory.createPlane(0.18f, 0.18f)

        shadowTexId = TextureFactory.createSoftShadowTexture()
        glowTexId = TextureFactory.createGlowParticleTexture()
        rebuildBoardTexture(boardTheme)
    }

    private fun rebuildBoardTexture(theme: BoardTheme) {
        if (activeTheme == theme && boardTexId != 0) return
        if (boardTexId != 0) GLES30.glDeleteTextures(1, intArrayOf(boardTexId), 0)
        boardTexId = TextureFactory.createCarromBoardTexture(theme)
        activeTheme = theme
    }

    override fun onSurfaceChanged(width: Int, height: Int) {
        camera.setViewport(width, height)
    }

    /** Maps Carrom board coords [WALL_MIN..WALL_MAX] -> world [-2.4..+2.4]. */
    fun boardToWorld(bx: Float, by: Float): Pair<Float, Float> {
        val span = CarromPhysics.WALL_MAX - CarromPhysics.WALL_MIN
        val nx = (bx - CarromPhysics.WALL_MIN) / span
        val nz = (by - CarromPhysics.WALL_MIN) / span
        return (-2.4f + nx * 4.8f) to (-2.4f + nz * 4.8f)
    }

    fun screenToBoard(sx: Float, sy: Float): Pair<Float, Float>? {
        val hit = camera.unprojectToHorizontalPlane(sx, sy, planeY = 0.05f) ?: return null
        val nx = (hit.first + 2.4f) / 4.8f
        val nz = (hit.second + 2.4f) / 4.8f
        val span = CarromPhysics.WALL_MAX - CarromPhysics.WALL_MIN
        return (CarromPhysics.WALL_MIN + nx * span) to (CarromPhysics.WALL_MIN + nz * span)
    }

    override fun onDrawFrame(dtSeconds: Float, quality: GraphicsQuality, boardTheme: BoardTheme) {
        rebuildBoardTexture(boardTheme)
        animClock += dtSeconds
        camera.stepAndUpdateMatrices(dtSeconds)

        val st = renderState
        if (st.sparkEvents !== lastSparkRef && st.sparkEvents.isNotEmpty()) {
            lastSparkRef = st.sparkEvents
            st.sparkEvents.take(3).forEach { (cx, cy) ->
                val (wx, wz) = boardToWorld(cx, cy)
                repeat(6) {
                    particles.add(
                        SparkParticle(
                            x = wx,
                            y = 0.08f,
                            z = wz,
                            vx = (Random.nextFloat() - 0.5f) * 2.2f,
                            vy = Random.nextFloat() * 1.8f + 0.5f,
                            vz = (Random.nextFloat() - 0.5f) * 2.2f,
                            life = 0.35f
                        )
                    )
                }
            }
        }

        val vp = camera.viewProjMatrix
        shader.use(camera.cameraPos, quality.enableReflections)

        val (fr, fg, fb) = boardTheme.frameColorRgb
        val (ar, ag, ab) = boardTheme.accentColorRgb

        // Expansive lit 3D studio tabletop stage beneath the board
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, 0f, -0.38f, 0f)
        studioStageMesh?.let {
            shader.drawMesh(
                it, model, vp,
                0.09f, 0.13f, 0.24f,
                metallic = 0.10f, roughness = 0.54f, clearcoat = 0.35f, patternType = 2
            )
        }

        // Solid hardwood/obsidian frame beneath board
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, 0f, -0.19f, 0f)
        frameMesh?.let {
            shader.drawMesh(
                it, model, vp,
                fr, fg, fb,
                metallic = 0.14f, roughness = 0.33f, clearcoat = 0.60f, patternType = 1
            )
        }

        // Textured playing board
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, 0f, 0.002f, 0f)
        boardPlaneMesh?.let {
            shader.drawMesh(
                it, model, vp,
                1f, 1f, 1f,
                metallic = 0.05f, roughness = 0.24f, clearcoat = 0.68f,
                textureId = boardTexId
            )
        }

        // 4 Metallic recessed pocket rim bezels
        val pocketCoords = listOf(94f to 94f, 906f to 94f, 94f to 906f, 906f to 906f)
        for ((pkX, pkY) in pocketCoords) {
            val (px, pz) = boardToWorld(pkX, pkY)
            Matrix.setIdentityM(model, 0)
            Matrix.translateM(model, 0, px, 0.012f, pz)
            pocketBezelMesh?.let {
                shader.drawMesh(
                    it, model, vp,
                    ar, ag, ab,
                    metallic = 0.85f, roughness = 0.20f, clearcoat = 0.78f
                )
            }
        }

        // Active seat baseline indicator strip
        val (sr, sg, sb) = st.strikerRgb
        val pulse = 0.30f + (sin(animClock * 4.5f) * 0.5f + 0.5f) * 0.35f
        val (bx0, bz0) = when (st.activeSide) {
            CarromBaselineSide.BOTTOM -> boardToWorld(500f, CarromPhysics.BASELINE_BOTTOM_Y)
            CarromBaselineSide.TOP -> boardToWorld(500f, CarromPhysics.BASELINE_TOP_Y)
            CarromBaselineSide.LEFT -> boardToWorld(CarromPhysics.BASELINE_LEFT_X, 500f)
            CarromBaselineSide.RIGHT -> boardToWorld(CarromPhysics.BASELINE_RIGHT_X, 500f)
        }
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, bx0, 0.010f, bz0)
        if (st.activeSide == CarromBaselineSide.LEFT || st.activeSide == CarromBaselineSide.RIGHT) {
            Matrix.rotateM(model, 0, 90f, 0f, 1f, 0f)
        }
        Matrix.scaleM(model, 0, 3.0f, 1f, 1f)
        baselineGlowMesh?.let {
            shader.drawMesh(
                it, model, vp,
                sr, sg, sb,
                emissiveR = sr * pulse, emissiveG = sg * pulse, emissiveB = sb * pulse
            )
        }

        // Pieces & shadows
        for (p in st.pieces) {
            if (p.pocketed) continue
            val (wx, wz) = boardToWorld(p.x, p.y)

            if (quality.enableShadows) {
                GLES30.glEnable(GLES30.GL_BLEND)
                GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
                GLES30.glDepthMask(false)
                Matrix.setIdentityM(model, 0)
                Matrix.translateM(model, 0, wx + 0.02f, 0.005f, wz + 0.025f)
                val sc = if (p.type == CoinType.STRIKER) 1.25f else 0.96f
                Matrix.scaleM(model, 0, sc, 1f, sc)
                shadowMesh?.let {
                    shader.drawMesh(it, model, vp, 1f, 1f, 1f, alpha = 0.52f, textureId = shadowTexId, unlitSprite = true)
                }
                GLES30.glDepthMask(true)
                GLES30.glDisable(GLES30.GL_BLEND)
            }

            Matrix.setIdentityM(model, 0)
            val halfH = if (p.type == CoinType.STRIKER) 0.036f else 0.028f
            Matrix.translateM(model, 0, wx, halfH, wz)

            when (p.type) {
                CoinType.WHITE -> coinMesh?.let {
                    shader.drawMesh(it, model, vp, 0.97f, 0.94f, 0.88f, metallic = 0.06f, roughness = 0.24f, clearcoat = 0.72f)
                }
                CoinType.BLACK -> coinMesh?.let {
                    shader.drawMesh(it, model, vp, 0.16f, 0.17f, 0.21f, metallic = 0.14f, roughness = 0.26f, clearcoat = 0.68f)
                }
                CoinType.QUEEN -> coinMesh?.let {
                    shader.drawMesh(it, model, vp, 0.90f, 0.11f, 0.30f, metallic = 0.22f, roughness = 0.18f, clearcoat = 0.88f, emissiveR = 0.16f)
                }
                CoinType.STRIKER -> {
                    strikerMesh?.let {
                        shader.drawMesh(
                            it, model, vp,
                            sr, sg, sb,
                            metallic = 0.32f, roughness = 0.15f, clearcoat = 0.95f,
                            emissiveR = sr * 0.12f, emissiveG = sg * 0.12f, emissiveB = sb * 0.12f
                        )
                    }
                    Matrix.setIdentityM(model, 0)
                    Matrix.translateM(model, 0, wx, 0.066f, wz)
                    strikerRingMesh?.let {
                        shader.drawMesh(
                            it, model, vp,
                            0.98f, 0.92f, 0.72f,
                            metallic = 0.85f, roughness = 0.16f, clearcoat = 0.88f
                        )
                    }
                }
            }
        }

        // Aiming laser guide while human is dragging pullback
        val pull = st.dragPullWorld
        if (pull != null && st.isHumanTurn && !st.isShooting) {
            val dx = st.strikerX - pull.first
            val dy = st.strikerY - pull.second
            val pullLen = hypot(dx, dy)
            if (pullLen > 12f) {
                val (sx, sz) = boardToWorld(st.strikerX, st.strikerY)
                val (tx, tz) = boardToWorld(st.strikerX + dx * 2.2f, st.strikerY + dy * 2.2f)
                val worldLen = hypot(tx - sx, tz - sz).coerceIn(0.25f, 3.0f)
                val angleDeg = (atan2((tx - sx).toDouble(), (tz - sz).toDouble()) * 180.0 / PI).toFloat()

                Matrix.setIdentityM(model, 0)
                Matrix.translateM(model, 0, sx + (tx - sx) * 0.4f, 0.045f, sz + (tz - sz) * 0.4f)
                Matrix.rotateM(model, 0, angleDeg, 0f, 1f, 0f)
                Matrix.scaleM(model, 0, 1f, 1f, worldLen * 0.8f)
                val powerFrac = (pullLen / 220f).coerceIn(0f, 1f)
                aimBarMesh?.let {
                    shader.drawMesh(
                        it, model, vp,
                        powerFrac, 1f - powerFrac * 0.55f, 0.25f,
                        emissiveR = powerFrac * 0.8f, emissiveG = 0.65f, emissiveB = 0.25f
                    )
                }
            }
        }

        // Update and draw 3D spark particles
        if (particles.isNotEmpty()) {
            GLES30.glEnable(GLES30.GL_BLEND)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
            GLES30.glDepthMask(false)
            val iter = particles.iterator()
            while (iter.hasNext()) {
                val pt = iter.next()
                pt.life -= dtSeconds
                if (pt.life <= 0f) {
                    iter.remove()
                    continue
                }
                pt.x += pt.vx * dtSeconds
                pt.y = (pt.y + pt.vy * dtSeconds).coerceAtLeast(0.02f)
                pt.z += pt.vz * dtSeconds
                pt.vy -= 4.5f * dtSeconds

                Matrix.setIdentityM(model, 0)
                Matrix.translateM(model, 0, pt.x, pt.y, pt.z)
                val s = (pt.life / 0.35f).coerceIn(0.2f, 1f)
                Matrix.scaleM(model, 0, s, s, s)
                sparkMesh?.let {
                    shader.drawMesh(
                        it, model, vp,
                        1f, 0.82f, 0.35f,
                        alpha = s, textureId = glowTexId, unlitSprite = true,
                        emissiveR = 0.8f, emissiveG = 0.6f, emissiveB = 0.1f
                    )
                }
            }
            GLES30.glDepthMask(true)
            GLES30.glDisable(GLES30.GL_BLEND)
        }
    }

    override fun onRelease() {
        studioStageMesh?.release()
        boardPlaneMesh?.release()
        frameMesh?.release()
        coinMesh?.release()
        strikerMesh?.release()
        strikerRingMesh?.release()
        pocketBezelMesh?.release()
        baselineGlowMesh?.release()
        shadowMesh?.release()
        aimBarMesh?.release()
        sparkMesh?.release()
        if (boardTexId != 0) GLES30.glDeleteTextures(1, intArrayOf(boardTexId), 0)
        if (shadowTexId != 0) GLES30.glDeleteTextures(1, intArrayOf(shadowTexId), 0)
        if (glowTexId != 0) GLES30.glDeleteTextures(1, intArrayOf(glowTexId), 0)
        boardTexId = 0
        shadowTexId = 0
        glowTexId = 0
        shader.release()
    }
}
