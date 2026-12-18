package com.example.games.ballsort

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
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

data class BallSort3DRenderState(
    val vials: List<List<BallColor>> = emptyList(),
    val selectedVialIndex: Int? = null,
    val hintMove: Pair<Int, Int>? = null,
    val activeTransfer: BallTransferAnim? = null
)

private data class VialLayoutPos(
    val index: Int,
    val wx: Float,
    val wz: Float
)

private data class BallSortSpark(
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
 * True OpenGL ES 3.0 3D scene for Ball Sort featuring transparent glass test tubes
 * (`glassMode = true` sorted back-to-front after opaque 3D PBR spheres inside),
 * torus borosilicate rims, celebratory vial-complete particles, and smooth parabolic arc transfers.
 */
class BallSort3DScene(
    val camera: Camera3DController = Camera3DController(
        initialPreset = CameraPreset.LOW_ANGLE,
        baseDistance = 8.3f,
        targetY = 0.62f
    )
) : ArcadeSceneRenderer {

    private val shader = PbrShaderProgram()

    @Volatile
    var renderState: BallSort3DRenderState = BallSort3DRenderState()

    private var studioStageMesh: GpuMesh? = null
    private var rackMesh: GpuMesh? = null
    private var socketRingMesh: GpuMesh? = null
    private var ballMesh: GpuMesh? = null
    private var glassTubeMesh: GpuMesh? = null
    private var shadowMesh: GpuMesh? = null
    private var rimCollarMesh: GpuMesh? = null
    private var sparkMesh: GpuMesh? = null

    private var shadowTexId = 0
    private var glowTexId = 0
    private var animClock = 0f
    private var lastVialCount = -1
    private val previouslyCompleteVials = HashSet<Int>()
    private val particles = ArrayList<BallSortSpark>(48)
    private val model = FloatArray(16)

    companion object {
        private const val BALL_RADIUS = 0.21f
        private const val TUBE_OUTER_R = 0.275f
        private const val TUBE_INNER_R = 0.245f
        private const val TUBE_HEIGHT = 1.98f
    }

    override fun onSurfaceCreated(quality: GraphicsQuality, boardTheme: BoardTheme) {
        shader.compileIfNeeded()
        val segs = quality.sphereSegments
        studioStageMesh = MeshFactory.createPlane(24f, 24f)
        rackMesh = MeshFactory.createChamferedBlock(6.2f, 0.26f, 3.6f, 0.08f)
        socketRingMesh = MeshFactory.createCylinder(0.32f, 0.34f, 0.06f, segs)
        ballMesh = MeshFactory.createSphere(BALL_RADIUS, (segs * 0.8f).toInt().coerceAtLeast(14), segs)
        glassTubeMesh = MeshFactory.createGlassTube(TUBE_OUTER_R, TUBE_INNER_R, TUBE_HEIGHT, segs)
        shadowMesh = MeshFactory.createPlane(0.75f, 0.75f)
        rimCollarMesh = MeshFactory.createTorusRing(0.262f, 0.025f, segs, 10)
        sparkMesh = MeshFactory.createPlane(0.20f, 0.20f)
        shadowTexId = TextureFactory.createSoftShadowTexture()
        glowTexId = TextureFactory.createGlowParticleTexture()
    }

    override fun onSurfaceChanged(width: Int, height: Int) {
        camera.setViewport(width, height)
    }

    private fun computeLayout(count: Int): List<VialLayoutPos> {
        if (count <= 0) return emptyList()
        if (count <= 5) {
            val spacing = if (count <= 4) 1.05f else 0.92f
            val startX = -((count - 1) * spacing) * 0.5f
            return (0 until count).map { idx ->
                VialLayoutPos(idx, startX + idx * spacing, 0f)
            }
        }
        val topRowCount = (count + 1) / 2
        val spacing = 0.92f
        val list = ArrayList<VialLayoutPos>(count)
        val topStart = -((topRowCount - 1) * spacing) * 0.5f
        for (i in 0 until topRowCount) {
            list.add(VialLayoutPos(i, topStart + i * spacing, -0.78f))
        }
        val botRowCount = count - topRowCount
        val botStart = -((botRowCount - 1) * spacing) * 0.5f
        for (i in 0 until botRowCount) {
            list.add(VialLayoutPos(topRowCount + i, botStart + i * spacing, 0.78f))
        }
        return list
    }

    private fun slotCenterY(slotIndex: Int): Float {
        return 0.30f + slotIndex * (BALL_RADIUS * 2.02f)
    }

    /** Exact 3D ray-to-cylinder distance hit testing for vials from any camera angle. */
    fun pickVialAtScreen(sx: Float, sy: Float): Int? {
        val st = renderState
        val layout = computeLayout(st.vials.size)
        if (layout.isEmpty()) return null

        val hitMid = camera.unprojectToHorizontalPlane(sx, sy, planeY = 0.88f)
        val hitBase = camera.unprojectToHorizontalPlane(sx, sy, planeY = 0.12f)
        val candidates = listOfNotNull(hitMid, hitBase)
        if (candidates.isEmpty()) return null

        var bestIdx: Int? = null
        var bestDist = 0.52f
        for (pos in layout) {
            for ((hx, hz) in candidates) {
                val d = hypot(hx - pos.wx, hz - pos.wz)
                if (d < bestDist) {
                    bestDist = d
                    bestIdx = pos.index
                }
            }
        }
        return bestIdx
    }

    override fun onDrawFrame(dtSeconds: Float, quality: GraphicsQuality, boardTheme: BoardTheme) {
        animClock += dtSeconds
        camera.stepAndUpdateMatrices(dtSeconds)

        val st = renderState
        val layout = computeLayout(st.vials.size)
        if (st.vials.size != lastVialCount) {
            lastVialCount = st.vials.size
            previouslyCompleteVials.clear()
        }

        // Emit sparkle fountain when a vial newly completes
        layout.forEach { pos ->
            val vial = st.vials[pos.index]
            if (BallSortGenerator.isVialComplete(vial)) {
                if (previouslyCompleteVials.add(pos.index)) {
                    val (r, g, b) = vial.first().rgb
                    repeat(12) {
                        particles.add(
                            BallSortSpark(
                                x = pos.wx,
                                y = TUBE_HEIGHT + 0.08f,
                                z = pos.wz,
                                vx = (Random.nextFloat() - 0.5f) * 2.2f,
                                vy = Random.nextFloat() * 2.5f + 0.8f,
                                vz = (Random.nextFloat() - 0.5f) * 2.2f,
                                r = r, g = g, b = b,
                                life = 0.58f
                            )
                        )
                    }
                }
            } else {
                previouslyCompleteVials.remove(pos.index)
            }
        }

        val vp = camera.viewProjMatrix
        shader.use(camera.cameraPos, quality.enableReflections)

        val (fr, fg, fb) = boardTheme.frameColorRgb
        val (ar, ag, ab) = boardTheme.accentColorRgb

        // 0. Expansive lit 3D studio tabletop stage beneath the rack
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, 0f, -0.28f, 0f)
        studioStageMesh?.let {
            shader.drawMesh(
                it, model, vp,
                0.09f, 0.13f, 0.24f,
                metallic = 0.10f, roughness = 0.54f, clearcoat = 0.35f, patternType = 2
            )
        }

        // 1. Opaque Laboratory Rack Pedestal
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, 0f, -0.14f, 0f)
        rackMesh?.let {
            shader.drawMesh(
                it, model, vp,
                fr, fg, fb,
                metallic = 0.16f, roughness = 0.34f, clearcoat = 0.62f, patternType = 1
            )
        }

        // 2. Opaque Vial Socket Rings & Soft Contact Shadows
        layout.forEach { pos ->
            val vial = st.vials[pos.index]
            val isSelected = st.selectedVialIndex == pos.index
            val isComplete = BallSortGenerator.isVialComplete(vial)
            val isHintFrom = st.hintMove?.first == pos.index
            val isHintTo = st.hintMove?.second == pos.index

            val (sr, sg, sb) = when {
                isComplete -> Triple(0.10f, 0.85f, 0.52f)
                isSelected || isHintFrom -> Triple(0.98f, 0.78f, 0.22f)
                isHintTo -> Triple(0.18f, 0.88f, 0.96f)
                else -> Triple(ar, ag, ab)
            }
            val glow = if (isSelected || isComplete || isHintFrom || isHintTo) 0.40f else 0f

            Matrix.setIdentityM(model, 0)
            Matrix.translateM(model, 0, pos.wx, 0.02f, pos.wz)
            socketRingMesh?.let {
                shader.drawMesh(
                    it, model, vp,
                    sr, sg, sb,
                    metallic = 0.75f, roughness = 0.22f, clearcoat = 0.70f,
                    emissiveR = sr * glow, emissiveG = sg * glow, emissiveB = sb * glow
                )
            }

            if (quality.enableShadows) {
                GLES30.glEnable(GLES30.GL_BLEND)
                GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
                GLES30.glDepthMask(false)
                Matrix.setIdentityM(model, 0)
                Matrix.translateM(model, 0, pos.wx + 0.03f, 0.008f, pos.wz + 0.04f)
                shadowMesh?.let {
                    shader.drawMesh(it, model, vp, 1f, 1f, 1f, alpha = 0.48f, textureId = shadowTexId, unlitSprite = true)
                }
                GLES30.glDepthMask(true)
                GLES30.glDisable(GLES30.GL_BLEND)
            }
        }

        // 3. Draw ALL Opaque 3D Balls Inside Tubes (plus hovered selected ball)
        layout.forEach { pos ->
            val vial = st.vials[pos.index]
            val isSelected = st.selectedVialIndex == pos.index
            vial.forEachIndexed { slotIdx, color ->
                val isTopSelected = isSelected && slotIdx == vial.lastIndex
                val y = if (isTopSelected) {
                    TUBE_HEIGHT + 0.34f + sin(animClock * 5f) * 0.06f
                } else {
                    slotCenterY(slotIdx)
                }
                drawBall(pos.wx, y, pos.wz, color.rgb, highlight = isTopSelected, spinDeg = 0f, vp = vp)
            }
        }

        // 3b. Draw Smooth Parabolic Flying Transfer Ball(s)
        st.activeTransfer?.let { anim ->
            val fromPos = layout.getOrNull(anim.fromIndex)
            val toPos = layout.getOrNull(anim.toIndex)
            if (fromPos != null && toPos != null) {
                val t = anim.progress.coerceIn(0f, 1f)
                val arcPeak = TUBE_HEIGHT + 0.56f
                val startY = TUBE_HEIGHT + 0.32f
                val endY = slotCenterY(anim.destSlotIndex)
                val bx = fromPos.wx + (toPos.wx - fromPos.wx) * t
                val bz = fromPos.wz + (toPos.wz - fromPos.wz) * t
                val linearY = startY + (endY - startY) * t
                val arcLift = sin(t * PI.toFloat()) * (arcPeak - startY * 0.5f)
                val by = (linearY + arcLift * 0.55f).coerceAtLeast(endY)
                drawBall(bx, by, bz, anim.color.rgb, highlight = true, spinDeg = t * 360f, vp = vp)
            }
        }

        // 4. Transparent Double-Walled Crystal Glass Tubes (Sorted Back-to-Front!)
        val cam = camera.cameraPos
        val sortedVials = layout.sortedByDescending { pos ->
            val dx = cam[0] - pos.wx
            val dz = cam[2] - pos.wz
            dx * dx + dz * dz
        }

        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDepthMask(false)
        GLES30.glDisable(GLES30.GL_CULL_FACE)

        sortedVials.forEach { pos ->
            val vial = st.vials[pos.index]
            val isSelected = st.selectedVialIndex == pos.index
            val isComplete = BallSortGenerator.isVialComplete(vial)
            val isHintFrom = st.hintMove?.first == pos.index
            val isHintTo = st.hintMove?.second == pos.index

            val (gr, gg, gb) = when {
                isComplete -> Triple(0.45f, 1.0f, 0.78f)
                isSelected || isHintFrom -> Triple(1.0f, 0.90f, 0.50f)
                isHintTo -> Triple(0.45f, 0.94f, 1.0f)
                else -> Triple(0.84f, 0.93f, 1.0f)
            }

            Matrix.setIdentityM(model, 0)
            Matrix.translateM(model, 0, pos.wx, 0.04f, pos.wz)
            glassTubeMesh?.let {
                shader.drawMesh(
                    it, model, vp,
                    gr, gg, gb,
                    metallic = 0.06f, roughness = 0.08f, clearcoat = 1.0f,
                    alpha = if (isSelected || isHintTo) 0.24f else 0.16f,
                    glassMode = true
                )
            }

            // Frosted torus rim lip highlight at mouth
            Matrix.setIdentityM(model, 0)
            Matrix.translateM(model, 0, pos.wx, TUBE_HEIGHT + 0.03f, pos.wz)
            rimCollarMesh?.let {
                shader.drawMesh(
                    it, model, vp,
                    gr, gg, gb,
                    metallic = 0.55f, roughness = 0.16f, clearcoat = 0.92f,
                    alpha = 0.62f, glassMode = true
                )
            }
        }

        // 5. Vial-complete sparkle fountain
        if (particles.isNotEmpty()) {
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
            val iter = particles.iterator()
            while (iter.hasNext()) {
                val p = iter.next()
                p.life -= dtSeconds
                if (p.life <= 0f) {
                    iter.remove()
                    continue
                }
                p.x += p.vx * dtSeconds
                p.y = (p.y + p.vy * dtSeconds).coerceAtLeast(0.05f)
                p.z += p.vz * dtSeconds
                p.vy -= 4.8f * dtSeconds

                Matrix.setIdentityM(model, 0)
                Matrix.translateM(model, 0, p.x, p.y, p.z)
                val sc = (p.life / 0.58f).coerceIn(0.2f, 1.2f)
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
        }

        GLES30.glDepthMask(true)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    private fun drawBall(
        wx: Float,
        wy: Float,
        wz: Float,
        rgb: Triple<Float, Float, Float>,
        highlight: Boolean,
        spinDeg: Float,
        vp: FloatArray
    ) {
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, wx, wy, wz)
        if (spinDeg != 0f) Matrix.rotateM(model, 0, spinDeg, 0.3f, 1f, 0.2f)
        if (highlight) Matrix.scaleM(model, 0, 1.08f, 1.08f, 1.08f)
        ballMesh?.let {
            shader.drawMesh(
                it, model, vp,
                rgb.first, rgb.second, rgb.third,
                metallic = 0.12f,
                roughness = 0.13f,
                clearcoat = 0.96f,
                emissiveR = if (highlight) rgb.first * 0.28f else rgb.first * 0.08f,
                emissiveG = if (highlight) rgb.second * 0.28f else rgb.second * 0.08f,
                emissiveB = if (highlight) rgb.third * 0.28f else rgb.third * 0.08f
            )
        }
    }

    override fun onRelease() {
        studioStageMesh?.release()
        rackMesh?.release()
        socketRingMesh?.release()
        ballMesh?.release()
        glassTubeMesh?.release()
        shadowMesh?.release()
        rimCollarMesh?.release()
        sparkMesh?.release()
        if (shadowTexId != 0) GLES30.glDeleteTextures(1, intArrayOf(shadowTexId), 0)
        if (glowTexId != 0) GLES30.glDeleteTextures(1, intArrayOf(glowTexId), 0)
        shadowTexId = 0
        glowTexId = 0
        shader.release()
    }
}
