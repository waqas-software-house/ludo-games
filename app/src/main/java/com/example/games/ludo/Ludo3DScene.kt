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
import kotlin.math.hypot
import kotlin.math.sin

data class Ludo3DRenderState(
    val tokens: List<LudoToken> = emptyList(),
    val currentTurnColor: LudoColor = LudoColor.RED,
    val legalTokenIndices: Set<Int> = emptySet(),
    val isCurrentHuman: Boolean = true,
    val hasRolled: Boolean = false,
    val isRolling: Boolean = false,
    val diceValue: Int = 6,
    val movingTokenKey: Pair<LudoColor, Int>? = null
)

private data class SmoothPawnPos(
    var wx: Float,
    var wz: Float,
    var hopPhase: Float = 0f
)

class Ludo3DScene(
    val camera: Camera3DController = Camera3DController(
        initialPreset = CameraPreset.CINEMATIC_3D,
        baseDistance = 8.4f,
        targetY = 0f
    )
) : ArcadeSceneRenderer {

    private val shader = PbrShaderProgram()

    @Volatile
    var renderState: Ludo3DRenderState = Ludo3DRenderState()

    private var boardPlaneMesh: GpuMesh? = null
    private var frameBoxMesh: GpuMesh? = null
    private var trimCornerMesh: GpuMesh? = null
    private var pawnMesh: GpuMesh? = null
    private var shadowMesh: GpuMesh? = null
    private var haloRingMesh: GpuMesh? = null
    private var dieMesh: GpuMesh? = null

    private var boardTextureId: Int = 0
    private var activeTheme: BoardTheme? = null
    private var shadowTexId: Int = 0
    private var diceTextures: IntArray = IntArray(6)

    private val smoothPositions = HashMap<Pair<LudoColor, Int>, SmoothPawnPos>()
    private var animClock = 0f
    private var diceSpinAngle = 0f
    private val model = FloatArray(16)

    override fun onSurfaceCreated(quality: GraphicsQuality, boardTheme: BoardTheme) {
        shader.compileIfNeeded()
        val segs = quality.sphereSegments
        boardPlaneMesh = MeshFactory.createPlane(4.8f, 4.8f)
        frameBoxMesh = MeshFactory.createChamferedBlock(5.36f, 0.36f, 5.36f, 0.08f)
        trimCornerMesh = MeshFactory.createChamferedBlock(0.38f, 0.42f, 0.38f, 0.05f)
        pawnMesh = MeshFactory.createLudoPawn(segs)
        shadowMesh = MeshFactory.createPlane(0.54f, 0.54f)
        haloRingMesh = MeshFactory.createCylinder(0.22f, 0.22f, 0.025f, segs)
        dieMesh = MeshFactory.createChamferedBlock(0.54f, 0.54f, 0.54f, 0.07f)

        shadowTexId = TextureFactory.createSoftShadowTexture()
        for (i in 0 until 6) {
            diceTextures[i] = TextureFactory.createDiceFaceTexture(i + 1)
        }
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
            diceSpinAngle += dtSeconds * 620f
        } else {
            diceSpinAngle *= (1f - (dtSeconds * 8f).coerceAtMost(0.8f))
        }
        camera.stepAndUpdateMatrices(dtSeconds)

        val vp = camera.viewProjMatrix
        shader.use(camera.cameraPos)

        val (fr, fg, fb) = boardTheme.frameColorRgb
        val (ar, ag, ab) = boardTheme.accentColorRgb

        // Outer beveled wooden/obsidian frame
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, 0f, -0.19f, 0f)
        frameBoxMesh?.let {
            shader.drawMesh(
                it, model, vp,
                fr, fg, fb,
                metallic = 0.14f, roughness = 0.36f, clearcoat = 0.50f, patternType = 1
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
                    metallic = 0.78f, roughness = 0.24f, clearcoat = 0.65f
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
                metallic = 0.04f, roughness = 0.34f, clearcoat = 0.45f,
                textureId = boardTextureId
            )
        }

        // Group pawns sharing a cell to offset slightly
        val st = renderState
        val grouped = st.tokens.groupBy { LudoBoardGeometry.boardCoordFor(it) }

        for ((coord, group) in grouped) {
            val (baseX, baseZ) = cellToWorld(coord.first, coord.second)
            group.forEachIndexed { slot, tok ->
                val spread = if (group.size == 1) 0f to 0f else {
                    val angle = slot * (2f * PI.toFloat() / group.size)
                    kotlin.math.cos(angle) * 0.075f to kotlin.math.sin(angle) * 0.075f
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
                val arcHop = if (distMoved > 0.03f) sin(sp.hopPhase * PI.toFloat()) * 0.30f else 0f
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
                    Matrix.translateM(model, 0, sp.wx, 0.015f, sp.wz)
                    val pulseScale = 1f + sin(animClock * 7f) * 0.14f
                    Matrix.scaleM(model, 0, pulseScale, 1f, pulseScale)
                    val (pr, pg, pb) = tok.color.rgb
                    haloRingMesh?.let {
                        shader.drawMesh(
                            it, model, vp,
                            1f, 0.92f, 0.45f,
                            metallic = 0.3f, roughness = 0.2f,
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
                        metallic = 0.14f, roughness = 0.18f, clearcoat = 0.92f,
                        emissiveR = if (isSelectable) pr * 0.25f else 0f,
                        emissiveG = if (isSelectable) pg * 0.25f else 0f,
                        emissiveB = if (isSelectable) pb * 0.25f else 0f
                    )
                }
            }
        }

        // 3D Animated Dice floating on foreground corner of frame
        val (dr, dg, db) = st.currentTurnColor.rgb
        val diceIdx = (st.diceValue - 1).coerceIn(0, 5)
        Matrix.setIdentityM(model, 0)
        val diceBounce = if (st.isRolling) abs(sin(animClock * 16f)) * 0.48f else 0f
        Matrix.translateM(model, 0, 2.25f, 0.30f + diceBounce, 2.25f)
        if (st.isRolling || diceSpinAngle > 1f) {
            Matrix.rotateM(model, 0, diceSpinAngle, 1f, 0.8f, 0.4f)
        } else {
            Matrix.rotateM(model, 0, sin(animClock * 1.4f) * 8f, 0f, 1f, 0f)
        }
        dieMesh?.let {
            shader.drawMesh(
                it, model, vp,
                1f, 1f, 1f,
                metallic = 0.06f, roughness = 0.18f, clearcoat = 0.85f,
                emissiveR = dr * 0.08f, emissiveG = dg * 0.08f, emissiveB = db * 0.08f,
                textureId = diceTextures[diceIdx]
            )
        }
    }

    override fun onRelease() {
        boardPlaneMesh?.release()
        frameBoxMesh?.release()
        trimCornerMesh?.release()
        pawnMesh?.release()
        shadowMesh?.release()
        haloRingMesh?.release()
        dieMesh?.release()
        if (boardTextureId != 0) GLES30.glDeleteTextures(1, intArrayOf(boardTextureId), 0)
        if (shadowTexId != 0) GLES30.glDeleteTextures(1, intArrayOf(shadowTexId), 0)
        if (diceTextures.any { it != 0 }) GLES30.glDeleteTextures(diceTextures.size, diceTextures, 0)
        boardTextureId = 0
        shadowTexId = 0
        diceTextures = IntArray(6)
        shader.release()
    }
}
