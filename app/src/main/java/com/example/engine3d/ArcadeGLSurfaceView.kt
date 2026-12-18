package com.example.engine3d

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.ArcadeSettings
import com.example.data.BoardTheme
import com.example.data.GraphicsQuality
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.hypot

interface ArcadeSceneRenderer {
    fun onSurfaceCreated(quality: GraphicsQuality, boardTheme: BoardTheme)
    fun onSurfaceChanged(width: Int, height: Int)
    fun onDrawFrame(dtSeconds: Float, quality: GraphicsQuality, boardTheme: BoardTheme)
    fun onRelease()
}

class PacedGLRenderer(
    private val scene: ArcadeSceneRenderer,
    private val settingsProvider: () -> ArcadeSettings
) : GLSurfaceView.Renderer {

    @Volatile
    private var lastFrameNs: Long = 0L
    private var currentQuality: GraphicsQuality = GraphicsQuality.HIGH
    private var currentTheme: BoardTheme = BoardTheme.MAHOGANY

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        val settings = settingsProvider()
        currentQuality = settings.effectiveQuality
        currentTheme = settings.boardTheme
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)
        GLES30.glClearColor(0f, 0f, 0f, 0f)
        scene.onSurfaceCreated(currentQuality, currentTheme)
        lastFrameNs = System.nanoTime()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES30.glViewport(0, 0, width, height)
        scene.onSurfaceChanged(width, height)
    }

    override fun onDrawFrame(gl: GL10?) {
        val settings = settingsProvider()
        val targetFps = settings.effectiveFps
        val targetFrameNs = 1_000_000_000L / targetFps
        val now = System.nanoTime()
        val elapsedNs = now - lastFrameNs
        if (elapsedNs in 0 until targetFrameNs) {
            val sleepMs = (targetFrameNs - elapsedNs) / 1_000_000L
            if (sleepMs > 1L) {
                try {
                    Thread.sleep(sleepMs)
                } catch (_: InterruptedException) {
                }
            }
        }
        val frameNow = System.nanoTime()
        val dt = ((frameNow - lastFrameNs) / 1_000_000_000f).coerceIn(0.004f, 0.05f)
        lastFrameNs = frameNow

        currentQuality = settings.effectiveQuality
        currentTheme = settings.boardTheme

        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        scene.onDrawFrame(dt, currentQuality, currentTheme)
    }
}

@SuppressLint("ClickableViewAccessibility")
@Composable
fun ArcadeGLSurfaceView(
    scene: ArcadeSceneRenderer,
    cameraController: Camera3DController,
    settings: ArcadeSettings,
    orbitEnabled: Boolean = false,
    modifier: Modifier = Modifier,
    onTap: ((x: Float, y: Float) -> Unit)? = null,
    onDragStart: ((x: Float, y: Float) -> Unit)? = null,
    onDragMove: ((x: Float, y: Float) -> Unit)? = null,
    onDragEnd: ((x: Float, y: Float) -> Unit)? = null
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestSettings = remember { arrayOf(settings) }
    latestSettings[0] = settings

    val latestCallbacks = remember {
        object {
            var orbit = orbitEnabled
            var tap = onTap
            var dStart = onDragStart
            var dMove = onDragMove
            var dEnd = onDragEnd
        }
    }
    latestCallbacks.orbit = orbitEnabled
    latestCallbacks.tap = onTap
    latestCallbacks.dStart = onDragStart
    latestCallbacks.dMove = onDragMove
    latestCallbacks.dEnd = onDragEnd

    var glViewRef: GLSurfaceView? = remember { null }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> glViewRef?.onResume()
                Lifecycle.Event.ON_PAUSE -> glViewRef?.onPause()
                Lifecycle.Event.ON_DESTROY -> glViewRef?.queueEvent { scene.onRelease() }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            glViewRef?.queueEvent { scene.onRelease() }
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx: Context ->
            val view = GLSurfaceView(ctx).apply {
                setEGLContextClientVersion(3)
                setZOrderOnTop(false)
                setEGLConfigChooser(8, 8, 8, 8, 24, 0)
                holder.setFormat(PixelFormat.TRANSLUCENT)
                setRenderer(PacedGLRenderer(scene) { latestSettings[0] })
                renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
            }
            glViewRef = view

            var downX = 0f
            var downY = 0f
            var lastX = 0f
            var lastY = 0f
            var moved = false
            var isPinching = false

            val scaleDetector = ScaleGestureDetector(ctx, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                    isPinching = true
                    return true
                }

                override fun onScale(detector: ScaleGestureDetector): Boolean {
                    cameraController.zoomBy(detector.scaleFactor)
                    return true
                }

                override fun onScaleEnd(detector: ScaleGestureDetector) {
                    isPinching = false
                }
            })

            view.setOnTouchListener { _, event ->
                scaleDetector.onTouchEvent(event)
                if (event.pointerCount >= 2 || isPinching) {
                    // 2-finger drag orbits camera smoothly even during play!
                    if (event.actionMasked == MotionEvent.ACTION_MOVE && event.pointerCount >= 2) {
                        val dx = event.x - lastX
                        val dy = event.y - lastY
                        cameraController.orbitBy(-dx * 0.18f, dy * 0.18f)
                    }
                    lastX = event.x
                    lastY = event.y
                    return@setOnTouchListener true
                }

                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downX = event.x
                        downY = event.y
                        lastX = event.x
                        lastY = event.y
                        moved = false
                        if (!latestCallbacks.orbit) {
                            latestCallbacks.dStart?.invoke(event.x, event.y)
                        }
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = event.x - lastX
                        val dy = event.y - lastY
                        if (hypot(event.x - downX, event.y - downY) > 12f) {
                            moved = true
                        }
                        if (latestCallbacks.orbit) {
                            cameraController.orbitBy(-dx * 0.28f, dy * 0.24f)
                        } else {
                            latestCallbacks.dMove?.invoke(event.x, event.y)
                        }
                        lastX = event.x
                        lastY = event.y
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        if (!moved && !latestCallbacks.orbit) {
                            latestCallbacks.tap?.invoke(event.x, event.y)
                        }
                        if (!latestCallbacks.orbit) {
                            latestCallbacks.dEnd?.invoke(event.x, event.y)
                        }
                        true
                    }
                    else -> false
                }
            }
            view
        }
    )
}
