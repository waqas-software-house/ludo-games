package com.example.games.ludo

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
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

data class Ludo3DRenderState(
    val tokens: List<LudoToken> = emptyList(),
    val currentTurnColor: LudoColor = LudoColor.RED,
    val legalTokenIndices: Set<Int> = emptySet(),
    val isCurrentHuman: Boolean = true,
    val hasRolled: Boolean = false,
    val isRolling: Boolean = false,
    val diceValue: Int = 6,
    val movingTokenKey: Pair<LudoColor, Int>? = null,
    val burstEvents: List<LudoBurstEvent> = emptyList()
)

private data class SmoothPawnPos(
    var wx: Float,
    var wz: Float,
    var hopPhase: Float = 0f
)

private data class LudoSparkParticle(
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

class Ludo3DScene(
    val camera: Camera3DController = Camera3DController(
        initialPreset = CameraPreset.CINEMATIC_3D,
        baseDistance = 7.4f,
        targetY = -0.02f
    )
) : ArcadeSceneRenderer {

    private val shader = PbrShaderProgram()

    @Volatile
    var renderState: Ludo3DRenderState = Ludo3DRenderState()

    private var studioStageMesh: GpuMesh? = null
    private var boardPlaneMesh: GpuMesh? = null
    private var frameBoxMesh: GpuMesh? = null
    private var trimCornerMesh: GpuMesh? = null
    private var pawnMesh: GpuMesh? = null
    private var shadowMesh: GpuMesh? = null
    private var haloRingMesh: GpuMesh? = null
    private var dieMesh: GpuMesh? = null
    private var crownTorusMesh: GpuMesh? = null
    private var crownGemMesh: GpuMesh? = null
    private var sparkMesh: GpuMesh? = null

    private var boardTextureId: Int = 0
    private var activeTheme: BoardTheme? = null
    private var shadowTexId: Int = 0
    private var diceAtlasTexId: Int = 0
    private var glowTexId: Int = 0

    private val smoothPositions = HashMap<Pair<LudoColor, Int>, SmoothPawnPos>()
    private val particles = ArrayList<LudoSparkParticle>(64)
    private var lastBurstSeq = 0L
    private var animClock = 0f
    private var diceSpinAngle = 0f
    private val model = FloatArray(16)

    override fun onSurfaceCreated(quality: GraphicsQuality, boardTheme: BoardTheme) {
        shader.compileIfNeeded()
        val segs = quality.sphereSegments
        studioStageMesh = MeshFactory.createPlane(24f, 24f)
        boardPlaneMesh = MeshFactory.createPlane(4.8f, 4.8f)
        frameBoxMesh = MeshFactory.createChamferedBlock(5.36f, 0.36f, 5.36f, 0.08f)
        trimCornerMesh = MeshFactory.createChamferedBlock(0.38f, 0.42f, 0.38f, 0.05f)
        pawnMesh = MeshFactory.createLudoPawn(segs)
        shadowMesh = MeshFactory.createPlane(0.56f, 0.56f)
        haloRingMesh = MeshFactory.createTorusRing(0.22f, 0.022f, segs, 10)
        dieMesh = MeshFactory.createDiceCube(0.56f, 0.068f)
        crownTorusMesh = MeshFactory.createTorusRing(0.26f, 0.028f, segs, 10)
        crownGemMesh = MeshFactory.createSphere(0.082f, 12, segs)
        sparkMesh = MeshFactory.createPlane(0.20f, 0.20f)

        shadowTexId = TextureFactory.createSoftShadowTexture()
        diceAtlasTexId = TextureFactory.createDiceAtlasTexture()
        glowTexId = TextureFactory.createGlowParticleTexture()
        rebuildBoardTexture(boardTheme)
    }

    private fun rebuildBoardTexture(theme: BoardTheme) {
        if (activeTheme == theme && boardTextureId != 0) return
        if (boardTextureId != 0) {
            GLES30.glDeleteTextures(1, intArrayOf(boardTextureId), 0)
        }
        boardTextureId = TextureFactory.createLudoBoardTexture(theme)
        activeTheme = theme
    }

    override fun onSurfaceChanged(width: Int, height: Int) {
        camera.setViewport(width, height)
    }

    /** Maps Ludo (row, col) on 15x15 grid into world (wx, wz) over [-2.4 .. +2.4]. */
    private fun cellToWorld(row: Float, col: Float): Pair<Float, Float> {
        val boardSpan = 4.8f
        val cell = boardSpan / 15f
        val wx = -boardSpan * 0.5f + (col + 0.5f) * cell
        val wz = -boardSpan * 0.5f + (row + 0.5f) * cell
        return wx to wz
    }

    fun pickTokenAtScreen(sx: Float, sy: Float): Int? {
        val st = renderState
        if (!st.isCurrentHuman || !st.hasRolled || st.legalTokenIndices.isEmpty()) return null
        val hit = camera.unprojectToHorizontalPlane(sx, sy, planeY = 0.22f) ?: return null
        val (hx, hz) = hit

        var bestIdx: Int? = null
        var bestDist = 0.48f
        for (tok in st.tokens) {
            if (tok.color != st.currentTurnColor || tok.index !in st.legalTokenIndices) continue
            val smooth = smoothPositions[tok.color to tok.index]
            val (tx, tz) = if (smooth != null) {
                smooth.wx to smooth.wz
            } else {
                val (r, c) = LudoBoardGeometry.boardCoordFor(tok)
                cellToWorld(r, c)
            }
            val d = hypot(hx - tx, hz - tz)
            if (d < bestDist) {
                bestDist = d
                bestIdx = tok.index
            }
        }
        return bestIdx
    }

    override fun onDrawFrame(dtSeconds: Float, quality: GraphicsQuality, boardTheme: BoardTheme) {
        rebuildBoardTexture(boardTheme)
        animClock += dtSeconds
        if (renderState.isRolling) {
            diceSpinAngle += dtSeconds * 640f
        } else {
            diceSpinAngle *= (1f - (dtSeconds * 9f).coerceAtMost(0.85f))
        }
        camera.stepAndUpdateMatrices(dtSeconds)

        val st = renderState
        val maxBurst = st.burstEvents.maxOfOrNull { it.id } ?: 0L
        if (maxBurst > lastBurstSeq) {
            lastBurstSeq = maxBurst
            st.burstEvents.take(4).forEach { ev ->
                val (wx, wz) = cellToWorld(ev.row, ev.col)
                val (r, g, b) = ev.color.rgb
                repeat(10) {
                    particles.add(
                        LudoSparkParticle(
                            x = wx,
                            y = 0.14f,
                            z = wz,
                            vx = (Random.nextFloat() - 0.5f) * 2.5f,
                            vy = Random.nextFloat() * 2.4f + 0.7f,
                            vz = (Random.nextFloat() - 0.5f) * 2.5f,
                            r = r, g = g, b = b,
                            life = 0.50f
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

        // Outer beveled wooden/obsidian frame
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, 0f, -0.19f, 0f)
        frameBoxMesh?.let {
            shader.drawMesh(
                it, model, vp,
                fr, fg, fb,
                metallic = 0.14f, roughness = 0.34f, clearcoat = 0.56f, patternType = 1
            )
        }

        // 4 Metallic Royal corner trim blocks
        val corners = listOf(-2.54f to -2.54f, 2.54f to -2.54f, -2.54f to 2.54f, 2.54f to 2.54f)
        for ((cx, cz) in corners) {
            Matrix.setIdentityM(model, 0)
            Matrix.translateM(model, 0, cx, -0.18f, cz)
            trimCornerMesh?.let {
                shader.drawMesh(
                    it, model, vp,
                    ar, ag, ab,
                    metallic = 0.80f, roughness = 0.22f, clearcoat = 0.72f
                )
            }
        }

        // Crisp 15x15 textured tabletop plane
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, 0f, 0.002f, 0f)
        boardPlaneMesh?.let {
            shader.drawMesh(
                it, model, vp,
                1f, 1f, 1f,
                metallic = 0.04f, roughness = 0.32f, clearcoat = 0.50f,
                textureId = boardTextureId
            )
        }

        // Center Royal Crown Spire Pedestal
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, 0f, 0.025f, 0f)
        crownTorusMesh?.let {
            shader.drawMesh(
                it, model, vp,
                ar, ag, ab,
                metallic = 0.85f, roughness = 0.20f, clearcoat = 0.80f,
                emissiveR = ar * 0.12f, emissiveG = ag * 0.12f, emissiveB = ab * 0.12f
            )
        }
        val (cr, cg, cb) = st.currentTurnColor.rgb
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, 0f, 0.09f + sin(animClock * 2.5f) * 0.015f, 0f)
        crownGemMesh?.let {
            shader.drawMesh(
                it, model, vp,
                cr, cg, cb,
                metallic = 0.22f, roughness = 0.12f, clearcoat = 0.96f,
                emissiveR = cr * 0.30f, emissiveG = cg * 0.30f, emissiveB = cb * 0.30f
            )
        }

        // Group pawns sharing a cell to offset slightly
        val grouped = st.tokens.groupBy { LudoBoardGeometry.boardCoordFor(it) }

        for ((coord, group) in grouped) {
            val (baseX, baseZ) = cellToWorld(coord.first, coord.second)
            group.forEachIndexed { slot, tok ->
                val spread = if (group.size == 1) 0f to 0f else {
                    val angle = slot * (2f * PI.toFloat() / group.size)
                    cos(angle) * 0.075f to sin(angle) * 0.075f
                }
                val targetX = baseX + spread.first
                val targetZ = baseZ + spread.second
                val key = tok.color to tok.index
                val sp = smoothPositions.getOrPut(key) { SmoothPawnPos(targetX, targetZ) }
                val distMoved = hypot(targetX - sp.wx, targetZ - sp.wz)
                if (distMoved > 0.02f) {
                    sp.hopPhase = (sp.hopPhase + dtSeconds * 6f).coerceAtMost(1f)
                } else {
                    sp.hopPhase = 0f
                }
                val lerp = (dtSeconds * 16f).coerceIn(0.15f, 0.85f)
                sp.wx += (targetX - sp.wx) * lerp
                sp.wz += (targetZ - sp.wz) * lerp

                val isSelectable = st.isCurrentHuman && st.hasRolled &&
                    tok.color == st.currentTurnColor && tok.index in st.legalTokenIndices
                val bob = if (isSelectable) (sin(animClock * 6f) * 0.5f + 0.5f) * 0.10f else 0f
                val arcHop = if (distMoved > 0.03f) sin(sp.hopPhase * PI.toFloat()) * 0.32f else 0f
                val height = 0.004f + bob + arcHop
                val pawnScale = if (group.size > 1) 0.42f else 0.48f

                // Soft contact shadow
                if (quality.enableShadows) {
                    GLES30.glEnable(GLES30.GL_BLEND)
                    GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
                    GLES30.glDepthMask(false)
                    Matrix.setIdentityM(model, 0)
                    Matrix.translateM(model, 0, sp.wx + 0.03f, 0.006f, sp.wz + 0.04f)
                    val sScale = (1.0f - height * 0.7f).coerceIn(0.5f, 1.0f)
                    Matrix.scaleM(model, 0, sScale, 1f, sScale)
                    shadowMesh?.let {
                        shader.drawMesh(
                            it, model, vp,
                            1f, 1f, 1f,
                            alpha = 0.58f, textureId = shadowTexId, unlitSprite = true
                        )
                    }
                    GLES30.glDepthMask(true)
                    GLES30.glDisable(GLES30.GL_BLEND)
                }

                // Glowing base ring for legal tokens
                if (isSelectable) {
                    Matrix.setIdentityM(model, 0)
                    Matrix.translateM(model, 0, sp.wx, 0.025f, sp.wz)
                    val pulseScale = 1f + sin(animClock * 7f) * 0.14f
                    Matrix.scaleM(model, 0, pulseScale, 1f, pulseScale)
                    val (pr, pg, pb) = tok.color.rgb
                    haloRingMesh?.let {
                        shader.drawMesh(
                            it, model, vp,
                            1f, 0.92f, 0.45f,
                            metallic = 0.4f, roughness = 0.18f,
                            emissiveR = pr * 0.45f + 0.35f,
                            emissiveG = pg * 0.45f + 0.30f,
                            emissiveB = pb * 0.45f + 0.10f
                        )
                    }
                }

                // Lathe-turned 3D Pawn mesh
                val (pr, pg, pb) = tok.color.rgb
                Matrix.setIdentityM(model, 0)
                Matrix.translateM(model, 0, sp.wx, height, sp.wz)
                Matrix.scaleM(model, 0, pawnScale, pawnScale, pawnScale)
                pawnMesh?.let {
                    shader.drawMesh(
                        it, model, vp,
                        pr, pg, pb,
                        metallic = 0.14f, roughness = 0.16f, clearcoat = 0.94f,
                        emissiveR = if (isSelectable) pr * 0.28f else 0f,
                        emissiveG = if (isSelectable) pg * 0.28f else 0f,
                        emissiveB = if (isSelectable) pb * 0.28f else 0f
                    )
                }
            }
        }

        // 3D Animated 6-Faced Dice floating on foreground corner of frame + contact shadow
        val (dr, dg, db) = st.currentTurnColor.rgb
        val diceBounce = if (st.isRolling) abs(sin(animClock * 16f)) * 0.50f else 0f
        if (quality.enableShadows) {
            GLES30.glEnable(GLES30.GL_BLEND)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
            GLES30.glDepthMask(false)
            Matrix.setIdentityM(model, 0)
            Matrix.translateM(model, 0, 2.27f, 0.014f, 2.28f)
            val dShadowScale = (1.35f - diceBounce * 0.6f).coerceIn(0.6f, 1.35f)
            Matrix.scaleM(model, 0, dShadowScale, 1f, dShadowScale)
            shadowMesh?.let {
                shader.drawMesh(it, model, vp, 1f, 1f, 1f, alpha = 0.52f, textureId = shadowTexId, unlitSprite = true)
            }
            GLES30.glDepthMask(true)
            GLES30.glDisable(GLES30.GL_BLEND)
        }

        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, 2.25f, 0.31f + diceBounce, 2.25f)
        if (st.isRolling || diceSpinAngle > 1.5f) {
            Matrix.rotateM(model, 0, diceSpinAngle, 1f, 0.8f, 0.4f)
        } else {
            Matrix.rotateM(model, 0, sin(animClock * 1.4f) * 8f, 0f, 1f, 0f)
            when (st.diceValue) {
                2 -> Matrix.rotateM(model, 0, -90f, 1f, 0f, 0f)
                3 -> Matrix.rotateM(model, 0, 90f, 0f, 0f, 1f)
                4 -> Matrix.rotateM(model, 0, -90f, 0f, 0f, 1f)
                5 -> Matrix.rotateM(model, 0, 90f, 1f, 0f, 0f)
                6 -> Matrix.rotateM(model, 0, 180f, 1f, 0f, 0f)
            }
        }
        dieMesh?.let {
            shader.drawMesh(
                it, model, vp,
                1f, 1f, 1f,
                metallic = 0.06f, roughness = 0.16f, clearcoat = 0.90f,
                emissiveR = dr * 0.09f, emissiveG = dg * 0.09f, emissiveB = db * 0.09f,
                textureId = diceAtlasTexId
            )
        }

        // Capture / Home celebration 3D spark particles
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
                p.y = (p.y + p.vy * dtSeconds).coerceAtLeast(0.03f)
                p.z += p.vz * dtSeconds
                p.vy -= 5.2f * dtSeconds

                Matrix.setIdentityM(model, 0)
                Matrix.translateM(model, 0, p.x, p.y, p.z)
                val sc = (p.life / 0.50f).coerceIn(0.2f, 1.3f)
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

    override fun onRelease() {
        studioStageMesh?.release()
        boardPlaneMesh?.release()
        frameBoxMesh?.release()
        trimCornerMesh?.release()
        pawnMesh?.release()
        shadowMesh?.release()
        haloRingMesh?.release()
        dieMesh?.release()
        crownTorusMesh?.release()
        crownGemMesh?.release()
        sparkMesh?.release()
        if (boardTextureId != 0) GLES30.glDeleteTextures(1, intArrayOf(boardTextureId), 0)
        if (shadowTexId != 0) GLES30.glDeleteTextures(1, intArrayOf(shadowTexId), 0)
        if (diceAtlasTexId != 0) GLES30.glDeleteTextures(1, intArrayOf(diceAtlasTexId), 0)
        if (glowTexId != 0) GLES30.glDeleteTextures(1, intArrayOf(glowTexId), 0)
        boardTextureId = 0
        shadowTexId = 0
        diceAtlasTexId = 0
        glowTexId = 0
        shader.release()
    }
}
