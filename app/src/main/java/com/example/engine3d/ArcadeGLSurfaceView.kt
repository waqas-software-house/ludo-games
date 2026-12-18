package com.example.engine3d

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES30
import android.util.Log
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.TextureView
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
import kotlin.math.hypot

interface ArcadeSceneRenderer {
    fun onSurfaceCreated(quality: GraphicsQuality, boardTheme: BoardTheme)
    fun onSurfaceChanged(width: Int, height: Int)
    fun onDrawFrame(dtSeconds: Float, quality: GraphicsQuality, boardTheme: BoardTheme)
    fun onRelease()
}

/**
 * Hardware-accelerated OpenGL ES 3.0 TextureView renderer.
 * Uses TextureView + EGL14 instead of SurfaceView/GLSurfaceView so Compose LazyColumn,
 * rounded clipping, dialogs, and Window relayouts never hit SurfaceSyncGroup 1000ms timeouts.
 */
@SuppressLint("ViewConstructor")
class ArcadeGLTextureView(
    context: Context,
    private val scene: ArcadeSceneRenderer,
    private val settingsProvider: () -> ArcadeSettings
) : TextureView(context), TextureView.SurfaceTextureListener {

    private val lock = Object()
    private var renderThread: RenderThread? = null
    private var pendingSurface: SurfaceTexture? = null
    private var surfaceWidth: Int = 0
    private var surfaceHeight: Int = 0
    private var sizeChanged: Boolean = false
    private var paused: Boolean = false
    private var shouldExit: Boolean = false
    private var exited: Boolean = false

    init {
        isOpaque = true
        surfaceTextureListener = this
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        synchronized(lock) {
            pendingSurface = surface
            surfaceWidth = width.coerceAtLeast(1)
            surfaceHeight = height.coerceAtLeast(1)
            sizeChanged = true
            shouldExit = false
            exited = false
            if (renderThread == null || renderThread?.isAlive == false) {
                renderThread = RenderThread().apply { start() }
            }
            lock.notifyAll()
        }
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        synchronized(lock) {
            surfaceWidth = width.coerceAtLeast(1)
            surfaceHeight = height.coerceAtLeast(1)
            sizeChanged = true
            lock.notifyAll()
        }
    }

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        requestShutdownAndWait(maxWaitMs = 600L)
        return true
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit

    fun onPause() {
        synchronized(lock) {
            paused = true
            lock.notifyAll()
        }
    }

    fun onResume() {
        synchronized(lock) {
            paused = false
            lock.notifyAll()
        }
    }

    fun requestShutdownAndWait(maxWaitMs: Long = 600L) {
        val threadToJoin: RenderThread?
        synchronized(lock) {
            shouldExit = true
            pendingSurface = null
            threadToJoin = renderThread
            lock.notifyAll()
        }
        if (threadToJoin != null && Thread.currentThread() != threadToJoin) {
            val deadline = System.currentTimeMillis() + maxWaitMs
            synchronized(lock) {
                while (!exited && System.currentTimeMillis() < deadline) {
                    val rem = (deadline - System.currentTimeMillis()).coerceAtLeast(1L)
                    try {
                        lock.wait(rem)
                    } catch (_: InterruptedException) {
                        break
                    }
                }
            }
        }
        synchronized(lock) {
            if (exited) {
                renderThread = null
            }
        }
    }

    private fun applyStudioClearColor(settings: ArcadeSettings) {
        if (!settings.darkTheme) {
            GLES30.glClearColor(0.89f, 0.87f, 0.82f, 1.0f)
        } else {
            when (settings.boardTheme) {
                BoardTheme.EMERALD -> GLES30.glClearColor(0.035f, 0.088f, 0.095f, 1.0f)
                BoardTheme.OBSIDIAN -> GLES30.glClearColor(0.045f, 0.068f, 0.145f, 1.0f)
                BoardTheme.MARBLE -> GLES30.glClearColor(0.065f, 0.078f, 0.135f, 1.0f)
                BoardTheme.MAHOGANY -> GLES30.glClearColor(0.055f, 0.072f, 0.148f, 1.0f)
            }
        }
    }

    private inner class RenderThread : Thread("ArcadeGL3DThread") {
        private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
        private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
        private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE
        private var sceneInitialized = false

        override fun run() {
            var currentQuality = GraphicsQuality.HIGH
            var currentTheme = BoardTheme.MAHOGANY
            var lastFrameNs = System.nanoTime()

            try {
                while (true) {
                    var targetSurface: SurfaceTexture?
                    var w: Int
                    var h: Int
                    var needResize: Boolean

                    synchronized(lock) {
                        while (!shouldExit && (paused || pendingSurface == null || surfaceWidth <= 0 || surfaceHeight <= 0)) {
                            try {
                                lock.wait()
                            } catch (_: InterruptedException) {
                                return
                            }
                            lastFrameNs = System.nanoTime()
                        }
                        if (shouldExit) break
                        targetSurface = pendingSurface
                        w = surfaceWidth
                        h = surfaceHeight
                        needResize = sizeChanged
                        sizeChanged = false
                    }

                    val st = targetSurface ?: continue
                    if (eglDisplay === EGL14.EGL_NO_DISPLAY) {
                        if (!initEgl(st)) {
                            break
                        }
                        val initialSettings = settingsProvider()
                        currentQuality = initialSettings.effectiveQuality
                        currentTheme = initialSettings.boardTheme
                        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
                        GLES30.glEnable(GLES30.GL_CULL_FACE)
                        GLES30.glCullFace(GLES30.GL_BACK)
                        applyStudioClearColor(initialSettings)
                        scene.onSurfaceCreated(currentQuality, currentTheme)
                        sceneInitialized = true
                        GLES30.glViewport(0, 0, w, h)
                        scene.onSurfaceChanged(w, h)
                        needResize = false
                        lastFrameNs = System.nanoTime()
                    }

                    if (needResize) {
                        GLES30.glViewport(0, 0, w, h)
                        scene.onSurfaceChanged(w, h)
                    }

                    val frameStartNs = System.nanoTime()
                    val dt = ((frameStartNs - lastFrameNs) / 1_000_000_000f).coerceIn(0.004f, 0.05f)
                    lastFrameNs = frameStartNs

                    val settings = settingsProvider()
                    val desiredQuality = settings.effectiveQuality
                    currentTheme = settings.boardTheme
                    if (desiredQuality != currentQuality) {
                        currentQuality = desiredQuality
                        scene.onRelease()
                        scene.onSurfaceCreated(currentQuality, currentTheme)
                        scene.onSurfaceChanged(w, h)
                    }

                    applyStudioClearColor(settings)
                    GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
                    scene.onDrawFrame(dt, currentQuality, currentTheme)

                    if (!EGL14.eglSwapBuffers(eglDisplay, eglSurface)) {
                        val err = EGL14.eglGetError()
                        if (err == EGL14.EGL_CONTEXT_LOST) {
                            releaseEgl()
                            sceneInitialized = false
                            continue
                        }
                    }

                    val targetFrameNs = 1_000_000_000L / settings.effectiveFps
                    val renderDurationNs = System.nanoTime() - frameStartNs
                    val sleepMs = (targetFrameNs - renderDurationNs) / 1_000_000L
                    if (sleepMs > 1L) {
                        synchronized(lock) {
                            if (!shouldExit && !paused && !sizeChanged) {
                                try {
                                    lock.wait(sleepMs)
                                } catch (_: InterruptedException) {
                                    break
                                }
                            }
                        }
                    }
                }
            } catch (t: Throwable) {
                Log.w("ArcadeGLTextureView", "GL render loop stopped", t)
            } finally {
                if (sceneInitialized && eglDisplay !== EGL14.EGL_NO_DISPLAY && eglContext !== EGL14.EGL_NO_CONTEXT) {
                    runCatching {
                        EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)
                        scene.onRelease()
                    }
                }
                releaseEgl()
                synchronized(lock) {
                    exited = true
                    if (renderThread === this@RenderThread) {
                        renderThread = null
                    }
                    lock.notifyAll()
                }
            }
        }

        private fun initEgl(surface: SurfaceTexture): Boolean {
            eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            if (eglDisplay === EGL14.EGL_NO_DISPLAY) return false
            val version = IntArray(2)
            if (!EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) {
                eglDisplay = EGL14.EGL_NO_DISPLAY
                return false
            }

            val config = chooseBestConfig(eglDisplay) ?: return false
            val ctxAttrs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE)
            eglContext = EGL14.eglCreateContext(eglDisplay, config, EGL14.EGL_NO_CONTEXT, ctxAttrs, 0)
            if (eglContext === EGL14.EGL_NO_CONTEXT) {
                val fallbackAttrs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
                eglContext = EGL14.eglCreateContext(eglDisplay, config, EGL14.EGL_NO_CONTEXT, fallbackAttrs, 0)
            }
            if (eglContext === EGL14.EGL_NO_CONTEXT) return false

            val surfaceAttrs = intArrayOf(EGL14.EGL_NONE)
            eglSurface = EGL14.eglCreateWindowSurface(eglDisplay, config, surface, surfaceAttrs, 0)
            if (eglSurface === EGL14.EGL_NO_SURFACE) return false

            return EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)
        }

        private fun chooseBestConfig(display: EGLDisplay): EGLConfig? {
            val candidates = listOf(
                intArrayOf(
                    EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                    EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
                    EGL14.EGL_RED_SIZE, 8,
                    EGL14.EGL_GREEN_SIZE, 8,
                    EGL14.EGL_BLUE_SIZE, 8,
                    EGL14.EGL_ALPHA_SIZE, 8,
                    EGL14.EGL_DEPTH_SIZE, 24,
                    EGL14.EGL_NONE
                ),
                intArrayOf(
                    EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                    EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
                    EGL14.EGL_RED_SIZE, 8,
                    EGL14.EGL_GREEN_SIZE, 8,
                    EGL14.EGL_BLUE_SIZE, 8,
                    EGL14.EGL_ALPHA_SIZE, 8,
                    EGL14.EGL_DEPTH_SIZE, 16,
                    EGL14.EGL_NONE
                ),
                intArrayOf(
                    EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                    EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
                    EGL14.EGL_DEPTH_SIZE, 16,
                    EGL14.EGL_NONE
                )
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfigs = IntArray(1)
            for (attribs in candidates) {
                if (EGL14.eglChooseConfig(display, attribs, 0, configs, 0, 1, numConfigs, 0) &&
                    numConfigs[0] > 0 && configs[0] != null
                ) {
                    return configs[0]
                }
            }
            return null
        }

        private fun releaseEgl() {
            if (eglDisplay !== EGL14.EGL_NO_DISPLAY) {
                EGL14.eglMakeCurrent(
                    eglDisplay,
                    EGL14.EGL_NO_SURFACE,
                    EGL14.EGL_NO_SURFACE,
                    EGL14.EGL_NO_CONTEXT
                )
                if (eglSurface !== EGL14.EGL_NO_SURFACE) {
                    EGL14.eglDestroySurface(eglDisplay, eglSurface)
                    eglSurface = EGL14.EGL_NO_SURFACE
                }
                if (eglContext !== EGL14.EGL_NO_CONTEXT) {
                    EGL14.eglDestroyContext(eglDisplay, eglContext)
                    eglContext = EGL14.EGL_NO_CONTEXT
                }
                EGL14.eglTerminate(eglDisplay)
                eglDisplay = EGL14.EGL_NO_DISPLAY
            }
        }
    }
}

private class GLTextureViewRef {
    var view: ArcadeGLTextureView? = null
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

    val glViewRef = remember { GLTextureViewRef() }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> glViewRef.view?.onResume()
                Lifecycle.Event.ON_PAUSE -> glViewRef.view?.onPause()
                Lifecycle.Event.ON_DESTROY -> glViewRef.view?.requestShutdownAndWait()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            glViewRef.view?.onPause()
            glViewRef.view?.requestShutdownAndWait()
            glViewRef.view = null
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx: Context ->
            val view = ArcadeGLTextureView(ctx, scene) { latestSettings[0] }
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                view.onResume()
            } else {
                view.onPause()
            }
            glViewRef.view = view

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
