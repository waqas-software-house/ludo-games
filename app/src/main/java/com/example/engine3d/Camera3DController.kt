package com.example.engine3d

import android.opengl.Matrix
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class CameraPreset(val label: String, val pitchDeg: Float, val yawDeg: Float, val zoom: Float) {
    CINEMATIC_3D("3D View", 44f, 0f, 1.04f),
    TOP_DOWN("Top View", 87f, 0f, 1.00f),
    LOW_ANGLE("Hero Angle", 28f, -18f, 1.06f)
}

class Camera3DController(
    initialPreset: CameraPreset = CameraPreset.CINEMATIC_3D,
    private val baseDistance: Float = 7.6f,
    private val targetY: Float = 0f
) {
    @Volatile
    var preset: CameraPreset = initialPreset
        private set

    var yawDeg: Float = initialPreset.yawDeg
    var pitchDeg: Float = initialPreset.pitchDeg
    var zoom: Float = initialPreset.zoom

    private var targetYawDeg: Float = initialPreset.yawDeg
    private var targetPitchDeg: Float = initialPreset.pitchDeg
    private var targetZoom: Float = initialPreset.zoom

    val viewMatrix = FloatArray(16)
    val projMatrix = FloatArray(16)
    val viewProjMatrix = FloatArray(16)
    private val invViewProj = FloatArray(16)
    val cameraPos = FloatArray(3)

    private var viewportW = 1
    private var viewportH = 1

    fun setViewport(width: Int, height: Int) {
        viewportW = width.coerceAtLeast(1)
        viewportH = height.coerceAtLeast(1)
        val aspect = viewportW.toFloat() / viewportH.toFloat()
        Matrix.perspectiveM(projMatrix, 0, 44f, aspect, 0.3f, 70f)
    }

    fun applyPreset(newPreset: CameraPreset) {
        preset = newPreset
        val normalizedCur = ((yawDeg % 360f) + 360f) % 360f
        val normalizedTarget = ((newPreset.yawDeg % 360f) + 360f) % 360f
        var delta = normalizedTarget - normalizedCur
        if (delta > 180f) delta -= 360f
        if (delta < -180f) delta += 360f
        targetYawDeg = yawDeg + delta
        targetPitchDeg = newPreset.pitchDeg
        targetZoom = newPreset.zoom
    }

    fun orbitBy(deltaYawDeg: Float, deltaPitchDeg: Float) {
        targetYawDeg += deltaYawDeg
        targetPitchDeg = (targetPitchDeg + deltaPitchDeg).coerceIn(16f, 88f)
    }

    fun zoomBy(scaleFactor: Float) {
        targetZoom = (targetZoom * scaleFactor).coerceIn(0.60f, 1.85f)
    }

    fun reset() {
        applyPreset(preset)
    }

    fun stepAndUpdateMatrices(dt: Float = 0.016f) {
        val k = (dt * 10f).coerceIn(0.08f, 0.5f)
        yawDeg += (targetYawDeg - yawDeg) * k
        pitchDeg += (targetPitchDeg - pitchDeg) * k
        zoom += (targetZoom - zoom) * k

        // Compensate distance cleanly on narrow portrait screens so the board never clips horizontally
        // and pull slightly closer on wider square/tablet viewports to eliminate dead vertical voids.
        val aspect = (viewportW.toFloat() / viewportH.coerceAtLeast(1).toFloat()).coerceIn(0.50f, 2.20f)
        val aspectScale = if (aspect < 1.0f) {
            (1.00f / aspect).coerceIn(1.0f, 1.42f)
        } else {
            (1.00f / aspect.coerceAtMost(1.18f)).coerceAtLeast(0.85f)
        }
        val dist = (baseDistance * aspectScale) / zoom.coerceAtLeast(0.4f)
        val pitchRad = (pitchDeg * PI / 180.0)
        val yawRad = (yawDeg * PI / 180.0)

        val horiz = dist * cos(pitchRad).toFloat()
        val camY = targetY + dist * sin(pitchRad).toFloat()
        val camX = horiz * sin(yawRad).toFloat()
        val camZ = horiz * cos(yawRad).toFloat()

        cameraPos[0] = camX
        cameraPos[1] = camY
        cameraPos[2] = camZ

        Matrix.setLookAtM(
            viewMatrix, 0,
            camX, camY, camZ,
            0f, targetY, 0f,
            0f, 1f, 0f
        )
        Matrix.multiplyMM(viewProjMatrix, 0, projMatrix, 0, viewMatrix, 0)
        Matrix.invertM(invViewProj, 0, viewProjMatrix, 0)
    }

    /**
     * Exact 3D raycast from screen pixels (sx, sy) onto horizontal plane y = planeY.
     * Returns (worldX, worldZ) or null if ray does not hit plane.
     */
    fun unprojectToHorizontalPlane(sx: Float, sy: Float, planeY: Float = 0f): Pair<Float, Float>? {
        val w = viewportW.toFloat().coerceAtLeast(1f)
        val h = viewportH.toFloat().coerceAtLeast(1f)
        val ndcX = (2f * sx) / w - 1f
        val ndcY = 1f - (2f * sy) / h

        val nearWorld = FloatArray(4)
        val farWorld = FloatArray(4)
        Matrix.multiplyMV(nearWorld, 0, invViewProj, 0, floatArrayOf(ndcX, ndcY, -1f, 1f), 0)
        Matrix.multiplyMV(farWorld, 0, invViewProj, 0, floatArrayOf(ndcX, ndcY, 1f, 1f), 0)

        if (nearWorld[3] == 0f || farWorld[3] == 0f) return null
        val nx = nearWorld[0] / nearWorld[3]
        val ny = nearWorld[1] / nearWorld[3]
        val nz = nearWorld[2] / nearWorld[3]

        val fx = farWorld[0] / farWorld[3]
        val fy = farWorld[1] / farWorld[3]
        val fz = farWorld[2] / farWorld[3]

        val dy = fy - ny
        if (kotlin.math.abs(dy) < 1e-5f) return null
        val t = (planeY - ny) / dy
        if (t < 0f) return null
        return (nx + (fx - nx) * t) to (nz + (fz - nz) * t)
    }

    /**
     * Exact 3D raycast from screen pixels (sx, sy) onto vertical plane z = planeZ (used by Bubble Shooter & Ball Sort).
     */
    fun unprojectToVerticalPlane(sx: Float, sy: Float, planeZ: Float = 0f): Pair<Float, Float>? {
        val w = viewportW.toFloat().coerceAtLeast(1f)
        val h = viewportH.toFloat().coerceAtLeast(1f)
        val ndcX = (2f * sx) / w - 1f
        val ndcY = 1f - (2f * sy) / h

        val nearWorld = FloatArray(4)
        val farWorld = FloatArray(4)
        Matrix.multiplyMV(nearWorld, 0, invViewProj, 0, floatArrayOf(ndcX, ndcY, -1f, 1f), 0)
        Matrix.multiplyMV(farWorld, 0, invViewProj, 0, floatArrayOf(ndcX, ndcY, 1f, 1f), 0)

        if (nearWorld[3] == 0f || farWorld[3] == 0f) return null
        val nx = nearWorld[0] / nearWorld[3]
        val ny = nearWorld[1] / nearWorld[3]
        val nz = nearWorld[2] / nearWorld[3]

        val fx = farWorld[0] / farWorld[3]
        val fy = farWorld[1] / farWorld[3]
        val fz = farWorld[2] / farWorld[3]

        val dz = fz - nz
        if (kotlin.math.abs(dz) < 1e-5f) return null
        val t = (planeZ - nz) / dz
        if (t < 0f) return null
        return (nx + (fx - nx) * t) to (ny + (fy - ny) * t)
    }
}
