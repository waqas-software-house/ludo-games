package com.example.engine3d

import android.opengl.GLES30
import android.opengl.Matrix
import com.example.data.BoardTheme
import com.example.data.GraphicsQuality
import kotlin.math.sin

data class ShowcasePlayerItem(
    val label: String,
    val rgb: Triple<Float, Float, Float>,
    val isHuman: Boolean,
    val isCarromStriker: Boolean = false
)

/**
 * Interactive 3D turntable preview used inside the Custom Player Selection Studios
 * for Ludo Royal and Carrom Board. Renders PBR pawns or strikers on illuminated pedestals.
 */
class PlayerShowcase3DScene(
    val camera: Camera3DController = Camera3DController(
        initialPreset = CameraPreset.LOW_ANGLE,
        baseDistance = 5.4f,
        targetY = 0.28f
    )
) : ArcadeSceneRenderer {

    private val shader = PbrShaderProgram()

    @Volatile
    var players: List<ShowcasePlayerItem> = emptyList()

    private var stageMesh: GpuMesh? = null
    private var pedestalMesh: GpuMesh? = null
    private var haloMesh: GpuMesh? = null
    private var pawnMesh: GpuMesh? = null
    private var strikerMesh: GpuMesh? = null
    private var coinMesh: GpuMesh? = null
    private var shadowMesh: GpuMesh? = null

    private var shadowTexId = 0
    private var clock = 0f
    private val model = FloatArray(16)

    override fun onSurfaceCreated(quality: GraphicsQuality, boardTheme: BoardTheme) {
        shader.compileIfNeeded()
        val segs = quality.sphereSegments
        stageMesh = MeshFactory.createChamferedBlock(4.8f, 0.22f, 2.2f, 0.08f)
        pedestalMesh = MeshFactory.createCylinder(0.42f, 0.46f, 0.14f, segs)
        haloMesh = MeshFactory.createTorusRing(0.45f, 0.025f, segs, 10)
        pawnMesh = MeshFactory.createLudoPawn(segs)
        strikerMesh = MeshFactory.createCylinder(0.28f, 0.28f, 0.12f, segs)
        coinMesh = MeshFactory.createCylinder(0.18f, 0.18f, 0.09f, segs)
        shadowMesh = MeshFactory.createPlane(0.95f, 0.95f)
        shadowTexId = TextureFactory.createSoftShadowTexture()
    }

    override fun onSurfaceChanged(width: Int, height: Int) {
        camera.setViewport(width, height)
    }

    override fun onDrawFrame(dtSeconds: Float, quality: GraphicsQuality, boardTheme: BoardTheme) {
        clock += dtSeconds
        camera.stepAndUpdateMatrices(dtSeconds)

        val vp = camera.viewProjMatrix
        shader.use(camera.cameraPos, quality.enableReflections)

        val (fr, fg, fb) = boardTheme.frameColorRgb
        val (ar, ag, ab) = boardTheme.accentColorRgb

        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, 0f, -0.11f, 0f)
        stageMesh?.let {
            shader.drawMesh(
                it, model, vp,
                fr, fg, fb,
                metallic = 0.18f, roughness = 0.30f, clearcoat = 0.65f, patternType = 1
            )
        }

        val active = players.take(4)
        if (active.isEmpty()) return

        val spacing = when (active.size) {
            1 -> 0f
            2 -> 1.55f
            3 -> 1.25f
            else -> 1.02f
        }
        val startX = -((active.size - 1) * spacing) * 0.5f

        active.forEachIndexed { idx, item ->
            val px = startX + idx * spacing
            val pz = 0f
            val (r, g, b) = item.rgb

            // Pedestal disc
            Matrix.setIdentityM(model, 0)
            Matrix.translateM(model, 0, px, 0.07f, pz)
            pedestalMesh?.let {
                shader.drawMesh(
                    it, model, vp,
                    0.14f, 0.18f, 0.28f,
                    metallic = 0.62f, roughness = 0.24f, clearcoat = 0.72f
                )
            }

            // Illuminated ring (gold shimmer for Human, cool accent for AI)
            Matrix.setIdentityM(model, 0)
            Matrix.translateM(model, 0, px, 0.145f, pz)
            haloMesh?.let {
                shader.drawMesh(
                    it, model, vp,
                    if (item.isHuman) ar else r,
                    if (item.isHuman) ag else g,
                    if (item.isHuman) ab else b,
                    metallic = 0.75f, roughness = 0.18f,
                    emissiveR = r * (if (item.isHuman) 0.45f else 0.18f),
                    emissiveG = g * (if (item.isHuman) 0.45f else 0.18f),
                    emissiveB = b * (if (item.isHuman) 0.45f else 0.18f)
                )
            }

            if (quality.enableShadows) {
                GLES30.glEnable(GLES30.GL_BLEND)
                GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
                GLES30.glDepthMask(false)
                Matrix.setIdentityM(model, 0)
                Matrix.translateM(model, 0, px, 0.142f, pz)
                shadowMesh?.let {
                    shader.drawMesh(it, model, vp, 1f, 1f, 1f, alpha = 0.48f, textureId = shadowTexId, unlitSprite = true)
                }
                GLES30.glDepthMask(true)
                GLES30.glDisable(GLES30.GL_BLEND)
            }

            val bob = sin(clock * 2.6f + idx * 1.1f) * 0.045f
            val spin = clock * 42f + idx * 35f

            if (item.isCarromStriker) {
                Matrix.setIdentityM(model, 0)
                Matrix.translateM(model, 0, px, 0.22f + bob, pz)
                Matrix.rotateM(model, 0, 22f, 1f, 0f, 0f)
                Matrix.rotateM(model, 0, spin, 0f, 1f, 0f)
                strikerMesh?.let {
                    shader.drawMesh(
                        it, model, vp,
                        r, g, b,
                        metallic = 0.35f, roughness = 0.16f, clearcoat = 0.94f,
                        emissiveR = r * 0.15f, emissiveG = g * 0.15f, emissiveB = b * 0.15f
                    )
                }
                Matrix.setIdentityM(model, 0)
                Matrix.translateM(model, 0, px, 0.32f + bob, pz)
                Matrix.rotateM(model, 0, 22f, 1f, 0f, 0f)
                Matrix.rotateM(model, 0, spin, 0f, 1f, 0f)
                coinMesh?.let {
                    shader.drawMesh(
                        it, model, vp,
                        0.98f, 0.85f, 0.42f,
                        metallic = 0.72f, roughness = 0.18f, clearcoat = 0.85f
                    )
                }
            } else {
                Matrix.setIdentityM(model, 0)
                Matrix.translateM(model, 0, px, 0.14f + bob, pz)
                Matrix.rotateM(model, 0, spin, 0f, 1f, 0f)
                Matrix.scaleM(model, 0, 0.72f, 0.72f, 0.72f)
                pawnMesh?.let {
                    shader.drawMesh(
                        it, model, vp,
                        r, g, b,
                        metallic = 0.18f, roughness = 0.16f, clearcoat = 0.94f,
                        emissiveR = r * 0.18f, emissiveG = g * 0.18f, emissiveB = b * 0.18f
                    )
                }
            }
        }
    }

    override fun onRelease() {
        stageMesh?.release()
        pedestalMesh?.release()
        haloMesh?.release()
        pawnMesh?.release()
        strikerMesh?.release()
        coinMesh?.release()
        shadowMesh?.release()
        if (shadowTexId != 0) GLES30.glDeleteTextures(1, intArrayOf(shadowTexId), 0)
        shadowTexId = 0
        shader.release()
    }
}
