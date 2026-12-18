package com.example.engine3d

import android.opengl.GLES30
import android.opengl.Matrix
import com.example.data.BoardTheme
import com.example.data.GameKey
import com.example.data.GraphicsQuality
import kotlin.math.sin

class LobbyShowcase3DScene : ArcadeSceneRenderer {
    private val shader = PbrShaderProgram()
    val camera = Camera3DController(
        initialPreset = CameraPreset.CINEMATIC_3D,
        baseDistance = 4.6f,
        targetY = 0.1f
    )

    @Volatile
    var focusGame: GameKey = GameKey.LUDO

    private var studioStageMesh: GpuMesh? = null
    private var pedestalMesh: GpuMesh? = null
    private var pawnMesh: GpuMesh? = null
    private var coinMesh: GpuMesh? = null
    private var sphereMesh: GpuMesh? = null
    private var dieMesh: GpuMesh? = null
    private var tubeMesh: GpuMesh? = null
    private var diceTextures: IntArray = IntArray(6)
    private var angle = 0f

    private val model = FloatArray(16)

    override fun onSurfaceCreated(quality: GraphicsQuality, boardTheme: BoardTheme) {
        shader.compileIfNeeded()
        val segs = quality.sphereSegments
        studioStageMesh = MeshFactory.createPlane(16f, 16f)
        pedestalMesh = MeshFactory.createCylinder(1.65f, 1.78f, 0.22f, segs)
        pawnMesh = MeshFactory.createLudoPawn(segs)
        coinMesh = MeshFactory.createCylinder(0.32f, 0.32f, 0.11f, segs)
        sphereMesh = MeshFactory.createSphere(0.28f, segs / 2 + 4, segs)
        dieMesh = MeshFactory.createChamferedBlock(0.42f, 0.42f, 0.42f, 0.06f)
        tubeMesh = MeshFactory.createGlassTube(0.34f, 0.29f, 1.15f, segs)
        for (i in 0 until 6) {
            diceTextures[i] = TextureFactory.createDiceFaceTexture(i + 1)
        }
    }

    override fun onSurfaceChanged(width: Int, height: Int) {
        camera.setViewport(width, height)
    }

    override fun onDrawFrame(dtSeconds: Float, quality: GraphicsQuality, boardTheme: BoardTheme) {
        angle += dtSeconds * 28f
        camera.orbitBy(0f, 0f)
        camera.stepAndUpdateMatrices(dtSeconds)

        val vp = camera.viewProjMatrix
        shader.use(camera.cameraPos, quality.enableReflections)

        val (fr, fg, fb) = boardTheme.frameColorRgb
        val (sr, sg, sb) = boardTheme.surfaceColorRgb
        val (ar, ag, ab) = boardTheme.accentColorRgb

        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, 0f, -0.46f, 0f)
        studioStageMesh?.let {
            shader.drawMesh(
                it, model, vp,
                0.08f, 0.12f, 0.23f,
                metallic = 0.10f, roughness = 0.55f, clearcoat = 0.35f, patternType = 2
            )
        }

        // Pedestal disc
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, 0f, -0.22f, 0f)
        Matrix.rotateM(model, 0, angle * 0.4f, 0f, 1f, 0f)
        pedestalMesh?.let {
            shader.drawMesh(
                it, model, vp,
                sr, sg, sb,
                metallic = 0.12f, roughness = 0.32f, clearcoat = 0.55f, patternType = 1
            )
        }

        // Rim trim ring
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, 0f, -0.34f, 0f)
        pedestalMesh?.let {
            shader.drawMesh(
                it, model, vp,
                fr, fg, fb,
                metallic = 0.25f, roughness = 0.38f, clearcoat = 0.4f
            )
        }

        // Orbiting 3D props around centerpiece
        val bounce = sin(angle * 0.05f) * 0.08f
        // Center Ludo Royal Pawn (Gold)
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, -0.42f, -0.10f + bounce.coerceAtLeast(0f), 0.12f)
        Matrix.rotateM(model, 0, angle, 0f, 1f, 0f)
        Matrix.scaleM(model, 0, 0.85f, 0.85f, 0.85f)
        pawnMesh?.let {
            shader.drawMesh(
                it, model, vp,
                ar, ag, ab,
                metallic = 0.38f, roughness = 0.22f, clearcoat = 0.75f
            )
        }

        // Rotating 3D Dice
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, 0.52f, 0.16f - bounce * 0.5f, 0.34f)
        Matrix.rotateM(model, 0, angle * 1.4f, 1f, 1f, 0f)
        dieMesh?.let {
            shader.drawMesh(
                it, model, vp,
                1f, 1f, 1f,
                metallic = 0.05f, roughness = 0.20f, clearcoat = 0.85f,
                textureId = diceTextures[5]
            )
        }

        // Carrom Queen Coin + Striker stack
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, 0.15f, -0.04f, -0.58f)
        coinMesh?.let {
            shader.drawMesh(
                it, model, vp,
                0.90f, 0.12f, 0.32f,
                metallic = 0.18f, roughness = 0.26f, clearcoat = 0.6f
            )
        }

        // Floating PBR Orb (Bubble Shooter / Ball Sort marble)
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, -0.82f, 0.34f + bounce, -0.35f)
        sphereMesh?.let {
            shader.drawMesh(
                it, model, vp,
                0.08f, 0.72f, 0.92f,
                metallic = 0.15f, roughness = 0.12f, clearcoat = 0.95f
            )
        }

        // Transparent Glass Vial on side
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDepthMask(false)
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, 0.88f, -0.10f, -0.35f)
        tubeMesh?.let {
            shader.drawMesh(
                it, model, vp,
                0.76f, 0.88f, 1.0f,
                metallic = 0.1f, roughness = 0.08f, clearcoat = 1.0f,
                alpha = 0.28f, glassMode = true
            )
        }
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    override fun onRelease() {
        studioStageMesh?.release()
        pedestalMesh?.release()
        pawnMesh?.release()
        coinMesh?.release()
        sphereMesh?.release()
        dieMesh?.release()
        tubeMesh?.release()
        if (diceTextures.any { it != 0 }) {
            GLES30.glDeleteTextures(diceTextures.size, diceTextures, 0)
            diceTextures = IntArray(6)
        }
        shader.release()
    }
}
