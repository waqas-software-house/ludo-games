package com.example.games.casual2048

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
import kotlin.math.ln
import kotlin.math.sin
import kotlin.random.Random

data class Casual20483DRenderState(
    val grid: List<List<Int>> = emptyList(),
    val lastSpawnedCoord: Pair<Int, Int>? = null,
    val moveSeq: Long = 0L
)

private data class CellAnimState(
    var value: Int,
    var popScale: Float = 1f,
    var curX: Float = 0f,
    var curZ: Float = 0f
)

private data class TileMergeParticle(
    var x: Float,
    var y: Float,
    var z: Float,
    var vx: Float,
    var vy: Float,
    var vz: Float,
    var life: Float
)

/**
 * True OpenGL ES 3.0 3D scene for Casual 2048 featuring chamfered PBR tile blocks,
 * dynamic crisp Mipmapped numeric textures, height-tiered elevation, merge shockwave particles,
 * accent perimeter trim, and spring pop physics.
 */
class Casual20483DScene(
    val camera: Camera3DController = Camera3DController(
        initialPreset = CameraPreset.CINEMATIC_3D,
        baseDistance = 7.2f,
        targetY = 0f
    )
) : ArcadeSceneRenderer {

    private val shader = PbrShaderProgram()

    @Volatile
    var renderState: Casual20483DRenderState = Casual20483DRenderState()

    private var studioStageMesh: GpuMesh? = null
    private var frameMesh: GpuMesh? = null
    private var trimRailMesh: GpuMesh? = null
    private var floorMesh: GpuMesh? = null
    private var wellMesh: GpuMesh? = null
    private var tileBlockMesh: GpuMesh? = null
    private var shadowMesh: GpuMesh? = null
    private var sparkMesh: GpuMesh? = null

    private var shadowTexId = 0
    private var glowTexId = 0
    private val tileTextures = HashMap<Int, Int>()
    private val cellAnimations = HashMap<Pair<Int, Int>, CellAnimState>()
    private val particles = ArrayList<TileMergeParticle>(64)
    private var lastGridSize = 0
    private var lastMoveSeq = -1L
    private var animClock = 0f
    private val model = FloatArray(16)

    companion object {
        private const val BOARD_SPAN = 4.6f
    }

    override fun onSurfaceCreated(quality: GraphicsQuality, boardTheme: BoardTheme) {
        shader.compileIfNeeded()
        studioStageMesh = MeshFactory.createPlane(24f, 24f)
        frameMesh = MeshFactory.createChamferedBlock(BOARD_SPAN + 0.52f, 0.36f, BOARD_SPAN + 0.52f, 0.08f)
        trimRailMesh = MeshFactory.createBox(BOARD_SPAN + 0.14f, 0.024f, 0.055f)
        floorMesh = MeshFactory.createPlane(BOARD_SPAN, BOARD_SPAN)
        wellMesh = MeshFactory.createChamferedBlock(1f, 0.04f, 1f, 0.06f)
        tileBlockMesh = MeshFactory.createChamferedBlock(1f, 1f, 1f, 0.11f)
        shadowMesh = MeshFactory.createPlane(1.15f, 1.15f)
        sparkMesh = MeshFactory.createPlane(0.24f, 0.24f)
        shadowTexId = TextureFactory.createSoftShadowTexture()
        glowTexId = TextureFactory.createGlowParticleTexture()

        // Pre-warm common powers of 2
        listOf(2, 4, 8, 16, 32, 64, 128, 256, 512, 1024, 2048, 4096).forEach { v ->
            tileTextures[v] = TextureFactory.create2048TileTexture(v)
        }
    }

    override fun onSurfaceChanged(width: Int, height: Int) {
        camera.setViewport(width, height)
    }

    private fun textureForValue(value: Int): Int {
        return tileTextures.getOrPut(value) {
            TextureFactory.create2048TileTexture(value)
        }
    }

    override fun onDrawFrame(dtSeconds: Float, quality: GraphicsQuality, boardTheme: BoardTheme) {
        animClock += dtSeconds
        camera.stepAndUpdateMatrices(dtSeconds)

        val st = renderState
        val grid = st.grid
        val n = grid.size.coerceAtLeast(4)
        if (n != lastGridSize) {
            cellAnimations.clear()
            lastGridSize = n
        }

        val cellPitch = BOARD_SPAN / n
        val tileExtent = cellPitch * 0.84f

        if (st.moveSeq != lastMoveSeq) {
            lastMoveSeq = st.moveSeq
            for (r in 0 until n) {
                for (c in 0 until n) {
                    val v = grid[r][c]
                    val wx = -BOARD_SPAN * 0.5f + (c + 0.5f) * cellPitch
                    val wz = -BOARD_SPAN * 0.5f + (r + 0.5f) * cellPitch
                    val prev = cellAnimations[r to c]
                    if (v == 0) {
                        cellAnimations.remove(r to c)
                    } else if (prev == null || prev.value != v) {
                        val isSpawn = st.lastSpawnedCoord == (r to c)
                        val startPop = if (isSpawn) 0.35f else 1.24f
                        if (prev != null && v > prev.value && !isSpawn) {
                            repeat(6) {
                                particles.add(
                                    TileMergeParticle(
                                        x = wx,
                                        y = 0.25f,
                                        z = wz,
                                        vx = (Random.nextFloat() - 0.5f) * 2.2f,
                                        vy = Random.nextFloat() * 2.0f + 0.6f,
                                        vz = (Random.nextFloat() - 0.5f) * 2.2f,
                                        life = 0.38f
                                    )
                                )
                            }
                        }
                        cellAnimations[r to c] = CellAnimState(v, popScale = startPop, curX = wx, curZ = wz)
                    }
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

        // Outer beveled wooden/obsidian frame
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, 0f, -0.19f, 0f)
        frameMesh?.let {
            shader.drawMesh(it, model, vp, fr, fg, fb, metallic = 0.16f, roughness = 0.34f, clearcoat = 0.60f, patternType = 1)
        }

        // Accent metallic inlay perimeter rails
        val rimOffset = BOARD_SPAN * 0.5f + 0.055f
        listOf(-rimOffset, rimOffset).forEach { zOff ->
            Matrix.setIdentityM(model, 0)
            Matrix.translateM(model, 0, 0f, 0.014f, zOff)
            trimRailMesh?.let {
                shader.drawMesh(it, model, vp, ar, ag, ab, metallic = 0.82f, roughness = 0.20f, clearcoat = 0.78f)
            }
        }
        listOf(-rimOffset, rimOffset).forEach { xOff ->
            Matrix.setIdentityM(model, 0)
            Matrix.translateM(model, 0, xOff, 0.014f, 0f)
            Matrix.rotateM(model, 0, 90f, 0f, 1f, 0f)
            trimRailMesh?.let {
                shader.drawMesh(it, model, vp, ar, ag, ab, metallic = 0.82f, roughness = 0.20f, clearcoat = 0.78f)
            }
        }

        // Matte recessed board floor
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, 0f, 0.002f, 0f)
        floorMesh?.let {
            shader.drawMesh(it, model, vp, 0.11f, 0.14f, 0.24f, metallic = 0.08f, roughness = 0.45f, clearcoat = 0.30f)
        }

        // Grid wells + 3D chamfered tiles
        for (r in 0 until n) {
            for (c in 0 until n) {
                val wx = -BOARD_SPAN * 0.5f + (c + 0.5f) * cellPitch
                val wz = -BOARD_SPAN * 0.5f + (r + 0.5f) * cellPitch

                // Recessed slot pad
                Matrix.setIdentityM(model, 0)
                Matrix.translateM(model, 0, wx, 0.015f, wz)
                Matrix.scaleM(model, 0, tileExtent, 1f, tileExtent)
                wellMesh?.let {
                    shader.drawMesh(it, model, vp, 0.16f, 0.20f, 0.33f, metallic = 0.06f, roughness = 0.52f)
                }

                val value = grid[r][c]
                if (value <= 0) continue

                val anim = cellAnimations.getOrPut(r to c) { CellAnimState(value, 1f, wx, wz) }
                anim.popScale += (1f - anim.popScale) * (dtSeconds * 14f).coerceIn(0.15f, 0.85f)
                val sc = anim.popScale.coerceIn(0.30f, 1.30f)

                val tier = (ln(value.toDouble()) / ln(2.0)).toFloat().coerceIn(1f, 12f)
                val tileHeight = 0.20f + tier * 0.018f
                val texId = textureForValue(value)

                if (quality.enableShadows) {
                    GLES30.glEnable(GLES30.GL_BLEND)
                    GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
                    GLES30.glDepthMask(false)
                    Matrix.setIdentityM(model, 0)
                    Matrix.translateM(model, 0, wx + 0.03f, 0.038f, wz + 0.04f)
                    Matrix.scaleM(model, 0, tileExtent * sc, 1f, tileExtent * sc)
                    shadowMesh?.let {
                        shader.drawMesh(it, model, vp, 1f, 1f, 1f, alpha = 0.45f, textureId = shadowTexId, unlitSprite = true)
                    }
                    GLES30.glDepthMask(true)
                    GLES30.glDisable(GLES30.GL_BLEND)
                }

                val goldPulse = if (value >= 2048) (sin(animClock * 4f) * 0.5f + 0.5f) * 0.24f else 0f
                Matrix.setIdentityM(model, 0)
                Matrix.translateM(model, 0, wx, 0.038f + tileHeight * 0.5f * sc, wz)
                Matrix.scaleM(model, 0, tileExtent * sc, tileHeight * sc, tileExtent * sc)
                tileBlockMesh?.let {
                    shader.drawMesh(
                        it, model, vp,
                        1f, 1f, 1f,
                        metallic = if (value >= 128) 0.22f else 0.08f,
                        roughness = 0.20f,
                        clearcoat = 0.88f,
                        emissiveR = ar * goldPulse,
                        emissiveG = ag * goldPulse,
                        emissiveB = ab * goldPulse,
                        textureId = texId
                    )
                }
            }
        }

        // Merge shockwave particles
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
                p.y = (p.y + p.vy * dtSeconds).coerceAtLeast(0.08f)
                p.z += p.vz * dtSeconds
                p.vy -= 5.0f * dtSeconds

                Matrix.setIdentityM(model, 0)
                Matrix.translateM(model, 0, p.x, p.y, p.z)
                val sc = (p.life / 0.38f).coerceIn(0.2f, 1.2f)
                Matrix.scaleM(model, 0, sc, sc, sc)
                sparkMesh?.let {
                    shader.drawMesh(
                        it, model, vp,
                        ar, ag, ab,
                        alpha = sc, textureId = glowTexId, unlitSprite = true,
                        emissiveR = 0.9f, emissiveG = 0.72f, emissiveB = 0.22f
                    )
                }
            }
            GLES30.glDepthMask(true)
            GLES30.glDisable(GLES30.GL_BLEND)
        }
    }

    override fun onRelease() {
        studioStageMesh?.release()
        frameMesh?.release()
        trimRailMesh?.release()
        floorMesh?.release()
        wellMesh?.release()
        tileBlockMesh?.release()
        shadowMesh?.release()
        sparkMesh?.release()
        if (shadowTexId != 0) GLES30.glDeleteTextures(1, intArrayOf(shadowTexId), 0)
        if (glowTexId != 0) GLES30.glDeleteTextures(1, intArrayOf(glowTexId), 0)
        shadowTexId = 0
        glowTexId = 0
        if (tileTextures.isNotEmpty()) {
            val ids = tileTextures.values.toIntArray()
            GLES30.glDeleteTextures(ids.size, ids, 0)
            tileTextures.clear()
        }
        shader.release()
    }
}
