package com.example.game.render

import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.GLSurfaceView
import android.util.Log
import android.view.TextureView
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGL11
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLContext
import javax.microedition.khronos.egl.EGLDisplay
import javax.microedition.khronos.egl.EGLSurface
import javax.microedition.khronos.opengles.GL10

/**
 * OpenGL ES 2.0 TextureView replacement for GLSurfaceView.
 * Renders directly into Compose/HWUI without fragile SurfaceView hole-punching,
 * preventing black viewports when overlaid with Compose animations or graphicsLayers.
 */
open class GLTextureView(context: Context) : TextureView(context), TextureView.SurfaceTextureListener {

    private var renderer: GLSurfaceView.Renderer? = null
    private var glThread: GLThread? = null

    private var eglContextClientVersion = 2
    private var redSize = 8
    private var greenSize = 8
    private var blueSize = 8
    private var alphaSize = 8
    private var depthSize = 16
    private var stencilSize = 0

    var preserveEGLContextOnPause: Boolean = true
    var renderMode: Int = RENDERMODE_CONTINUOUSLY
        set(value) {
            field = value
            glThread?.setRenderMode(value)
        }

    init {
        isOpaque = true
        surfaceTextureListener = this
    }

    fun setEGLContextClientVersion(version: Int) {
        eglContextClientVersion = version
    }

    fun setEGLConfigChooser(
        redSize: Int,
        greenSize: Int,
        blueSize: Int,
        alphaSize: Int,
        depthSize: Int,
        stencilSize: Int
    ) {
        this.redSize = redSize
        this.greenSize = greenSize
        this.blueSize = blueSize
        this.alphaSize = alphaSize
        this.depthSize = depthSize
        this.stencilSize = stencilSize
    }

    fun setRenderer(renderer: GLSurfaceView.Renderer) {
        check(this.renderer == null) { "setRenderer has already been called for this view." }
        this.renderer = renderer
        startGlThreadIfNeeded()
    }

    fun requestRender() {
        glThread?.requestRender()
    }

    open fun onPause() {
        glThread?.onPause()
    }

    open fun onResume() {
        startGlThreadIfNeeded()
        glThread?.onResume()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        startGlThreadIfNeeded()
        val st = surfaceTexture
        if (isAvailable && st != null && width > 0 && height > 0) {
            glThread?.surfaceCreated(st, width, height)
        }
    }

    override fun onDetachedFromWindow() {
        glThread?.requestExitAndWait()
        glThread = null
        super.onDetachedFromWindow()
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        startGlThreadIfNeeded()
        glThread?.surfaceCreated(surface, width, height)
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        glThread?.onWindowResize(width, height)
    }

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        val thread = glThread
        return if (thread != null) {
            // Return false so Android never frees the SurfaceTexture while GLThread may still swap/draw.
            // GLThread destroys its EGLSurface first and then releases this SurfaceTexture safely.
            thread.scheduleSurfaceRelease(surface)
            false
        } else {
            runCatching { surface.release() }
            true
        }
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit

    private fun startGlThreadIfNeeded() {
        val r = renderer ?: return
        val existing = glThread
        if (existing == null || existing.hasExited()) {
            val thread = GLThread(r).apply {
                setRenderModeValue(renderMode)
                start()
            }
            glThread = thread
            val st = surfaceTexture
            if (isAvailable && st != null && width > 0 && height > 0) {
                thread.surfaceCreated(st, width, height)
            }
        }
    }

    private inner class GLThread(
        private val renderer: GLSurfaceView.Renderer
    ) : Thread("GLTextureThread") {

        private val lock = Object()

        private var shouldExit = false
        private var exited = false
        private var paused = false
        private var hasSurface = false
        private var surfaceTexture: SurfaceTexture? = null
        private val pendingReleaseSurfaces = ArrayList<SurfaceTexture>(2)
        private var width = 0
        private var height = 0
        private var sizeChanged = true
        private var requestRender = true
        private var mode = RENDERMODE_CONTINUOUSLY
        private var consecutiveDrawErrors = 0

        private var haveEglContext = false
        private var haveEglSurface = false
        private var notifySurfaceCreated = false

        private var egl: EGL10? = null
        private var eglDisplay: EGLDisplay = EGL10.EGL_NO_DISPLAY
        private var eglConfig: EGLConfig? = null
        private var eglContext: EGLContext = EGL10.EGL_NO_CONTEXT
        private var eglSurface: EGLSurface = EGL10.EGL_NO_SURFACE
        private var gl10: GL10? = null

        fun hasExited(): Boolean = synchronized(lock) { exited }

        fun setRenderModeValue(newMode: Int) {
            mode = newMode
        }

        fun setRenderMode(newMode: Int) {
            synchronized(lock) {
                mode = newMode
                lock.notifyAll()
            }
        }

        fun requestRender() {
            synchronized(lock) {
                requestRender = true
                lock.notifyAll()
            }
        }

        fun onPause() {
            synchronized(lock) {
                paused = true
                lock.notifyAll()
            }
        }

        fun onResume() {
            synchronized(lock) {
                paused = false
                requestRender = true
                lock.notifyAll()
            }
        }

        fun surfaceCreated(st: SurfaceTexture, w: Int, h: Int) {
            synchronized(lock) {
                surfaceTexture = st
                hasSurface = true
                width = w
                height = h
                sizeChanged = true
                requestRender = true
                lock.notifyAll()
            }
        }

        fun onWindowResize(w: Int, h: Int) {
            synchronized(lock) {
                width = w
                height = h
                sizeChanged = true
                requestRender = true
                lock.notifyAll()
            }
        }

        fun scheduleSurfaceRelease(st: SurfaceTexture) {
            synchronized(lock) {
                if (surfaceTexture === st) {
                    surfaceTexture = null
                    hasSurface = false
                }
                if (pendingReleaseSurfaces.none { it === st }) {
                    pendingReleaseSurfaces.add(st)
                }
                lock.notifyAll()
            }
        }

        fun requestExitAndWait() {
            synchronized(lock) {
                shouldExit = true
                hasSurface = false
                surfaceTexture?.let { st ->
                    if (pendingReleaseSurfaces.none { it === st }) {
                        pendingReleaseSurfaces.add(st)
                    }
                    surfaceTexture = null
                }
                lock.notifyAll()
                val deadline = System.currentTimeMillis() + 180L
                while (!exited) {
                    val remaining = deadline - System.currentTimeMillis()
                    if (remaining <= 0L) {
                        Log.w(TAG, "GLTextureThread continuing async teardown to avoid ANR")
                        break
                    }
                    try {
                        lock.wait(remaining)
                    } catch (_: InterruptedException) {
                        currentThread().interrupt()
                        break
                    }
                }
            }
        }

        private fun drainPendingSurfaceReleases() {
            val toRelease: List<SurfaceTexture> = synchronized(lock) {
                if (pendingReleaseSurfaces.isEmpty()) return
                ArrayList(pendingReleaseSurfaces).also { pendingReleaseSurfaces.clear() }
            }
            for (st in toRelease) {
                runCatching { st.release() }
            }
        }

        override fun run() {
            try {
                guardedRun()
            } catch (t: Throwable) {
                Log.e(TAG, "GLTextureView render thread error", t)
                com.example.ui.CrashReportHelper.recordDiagnosticError(context, "GLTextureThread", t)
            } finally {
                destroyEglSurface()
                destroyEglContext()
                drainPendingSurfaceReleases()
                synchronized(lock) {
                    exited = true
                    lock.notifyAll()
                }
            }
        }

        private fun guardedRun() {
            while (true) {
                var doCreateCallback = false
                var doSizeCallback = false
                var drawW = 0
                var drawH = 0

                synchronized(lock) {
                    while (true) {
                        if (shouldExit) return

                        if (!hasSurface && haveEglSurface) {
                            destroyEglSurface()
                            lock.notifyAll()
                        }

                        if (!haveEglSurface && pendingReleaseSurfaces.isNotEmpty()) {
                            break
                        }

                        if (paused && haveEglSurface) {
                            destroyEglSurface()
                            lock.notifyAll()
                        }

                        if (paused && haveEglContext && !preserveEGLContextOnPause) {
                            destroyEglContext()
                        }

                        val readyToRender = !paused &&
                            hasSurface &&
                            surfaceTexture != null &&
                            width > 0 &&
                            height > 0 &&
                            (requestRender || mode == RENDERMODE_CONTINUOUSLY)

                        if (readyToRender) {
                            if (!haveEglContext) {
                                if (!initEglContext()) {
                                    // Retry briefly if EGL temporarily unavailable
                                    lock.wait(24)
                                    continue
                                }
                                notifySurfaceCreated = true
                            }
                            if (!haveEglSurface) {
                                val st = surfaceTexture
                                if (st == null || !initEglSurface(st)) {
                                    lock.wait(24)
                                    continue
                                }
                                sizeChanged = true
                            }
                            if (haveEglContext && haveEglSurface) {
                                doCreateCallback = notifySurfaceCreated
                                notifySurfaceCreated = false
                                doSizeCallback = sizeChanged
                                sizeChanged = false
                                drawW = width
                                drawH = height
                                requestRender = false
                                break
                            }
                        }

                        lock.wait()
                    }
                }

                // Safely release any SurfaceTextures that are no longer bound to an EGLSurface
                if (!haveEglSurface) {
                    drainPendingSurfaceReleases()
                    continue
                }

                if (doCreateCallback) {
                    runCatching { renderer.onSurfaceCreated(gl10, eglConfig) }
                        .onFailure {
                            Log.e(TAG, "onSurfaceCreated error", it)
                            com.example.ui.CrashReportHelper.recordDiagnosticError(context, "onSurfaceCreated", it)
                        }
                }
                if (doSizeCallback) {
                    runCatching { renderer.onSurfaceChanged(gl10, drawW, drawH) }
                        .onFailure {
                            Log.e(TAG, "onSurfaceChanged error", it)
                            com.example.ui.CrashReportHelper.recordDiagnosticError(context, "onSurfaceChanged", it)
                        }
                }
                val drawResult = runCatching { renderer.onDrawFrame(gl10) }
                if (drawResult.isFailure) {
                    val err = drawResult.exceptionOrNull()
                    if (err != null) {
                        consecutiveDrawErrors++
                        Log.e(TAG, "onDrawFrame error", err)
                        if (consecutiveDrawErrors == 1) {
                            com.example.ui.CrashReportHelper.recordDiagnosticError(context, "onDrawFrame", err)
                        }
                    }
                    try {
                        sleep(32L)
                    } catch (_: InterruptedException) {
                        currentThread().interrupt()
                        return
                    }
                } else {
                    consecutiveDrawErrors = 0
                }

                val currentEgl = egl
                if (currentEgl != null && eglDisplay != EGL10.EGL_NO_DISPLAY && eglSurface != EGL10.EGL_NO_SURFACE) {
                    val swapOk = try {
                        currentEgl.eglSwapBuffers(eglDisplay, eglSurface)
                    } catch (t: Throwable) {
                        Log.e(TAG, "eglSwapBuffers failed", t)
                        false
                    }
                    if (!swapOk) {
                        val err = runCatching { currentEgl.eglGetError() }.getOrDefault(EGL10.EGL_BAD_SURFACE)
                        destroyEglSurface()
                        if (err == EGL11.EGL_CONTEXT_LOST) {
                            destroyEglContext()
                        }
                        drainPendingSurfaceReleases()
                    }
                }
            }
        }

        private fun initEglContext(): Boolean {
            val eglInst = (EGLContext.getEGL() as? EGL10) ?: return false
            val dpy = eglInst.eglGetDisplay(EGL10.EGL_DEFAULT_DISPLAY)
            if (dpy == EGL10.EGL_NO_DISPLAY) return false
            val version = IntArray(2)
            if (!eglInst.eglInitialize(dpy, version)) return false

            val config = chooseEglConfig(eglInst, dpy) ?: return false
            val attribList = intArrayOf(EGL_CONTEXT_CLIENT_VERSION, eglContextClientVersion, EGL10.EGL_NONE)
            val ctx = eglInst.eglCreateContext(dpy, config, EGL10.EGL_NO_CONTEXT, attribList)
            if (ctx == null || ctx == EGL10.EGL_NO_CONTEXT) return false

            egl = eglInst
            eglDisplay = dpy
            eglConfig = config
            eglContext = ctx
            gl10 = ctx.gl as? GL10
            haveEglContext = true
            return true
        }

        private fun initEglSurface(surface: SurfaceTexture): Boolean {
            val eglInst = egl ?: return false
            val cfg = eglConfig ?: return false
            if (eglDisplay == EGL10.EGL_NO_DISPLAY || eglContext == EGL10.EGL_NO_CONTEXT) return false

            destroyEglSurface()
            val surf = try {
                eglInst.eglCreateWindowSurface(eglDisplay, cfg, surface, null)
            } catch (t: Throwable) {
                Log.e(TAG, "eglCreateWindowSurface failed", t)
                EGL10.EGL_NO_SURFACE
            }
            if (surf == null || surf == EGL10.EGL_NO_SURFACE) return false

            if (!eglInst.eglMakeCurrent(eglDisplay, surf, surf, eglContext)) {
                val err = eglInst.eglGetError()
                eglInst.eglDestroySurface(eglDisplay, surf)
                if (err == EGL11.EGL_CONTEXT_LOST) {
                    destroyEglContext()
                }
                return false
            }
            runCatching {
                android.opengl.EGL14.eglSwapInterval(android.opengl.EGL14.eglGetCurrentDisplay(), 1)
            }
            eglSurface = surf
            haveEglSurface = true
            return true
        }

        private fun destroyEglSurface() {
            val eglInst = egl
            if (eglInst != null && eglDisplay != EGL10.EGL_NO_DISPLAY && eglSurface != EGL10.EGL_NO_SURFACE) {
                runCatching {
                    eglInst.eglMakeCurrent(eglDisplay, EGL10.EGL_NO_SURFACE, EGL10.EGL_NO_SURFACE, EGL10.EGL_NO_CONTEXT)
                    eglInst.eglDestroySurface(eglDisplay, eglSurface)
                }
            }
            eglSurface = EGL10.EGL_NO_SURFACE
            haveEglSurface = false
        }

        private fun destroyEglContext() {
            val eglInst = egl
            if (eglInst != null && eglDisplay != EGL10.EGL_NO_DISPLAY) {
                runCatching {
                    if (eglContext != EGL10.EGL_NO_CONTEXT) {
                        eglInst.eglDestroyContext(eglDisplay, eglContext)
                    }
                    eglInst.eglTerminate(eglDisplay)
                }
            }
            eglContext = EGL10.EGL_NO_CONTEXT
            eglDisplay = EGL10.EGL_NO_DISPLAY
            eglConfig = null
            gl10 = null
            haveEglContext = false
        }

        private fun chooseEglConfig(eglInst: EGL10, dpy: EGLDisplay): EGLConfig? {
            val candidates = listOf(
                intArrayOf(
                    EGL10.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT,
                    EGL10.EGL_SURFACE_TYPE, EGL10.EGL_WINDOW_BIT,
                    EGL10.EGL_RED_SIZE, redSize,
                    EGL10.EGL_GREEN_SIZE, greenSize,
                    EGL10.EGL_BLUE_SIZE, blueSize,
                    EGL10.EGL_ALPHA_SIZE, alphaSize,
                    EGL10.EGL_DEPTH_SIZE, depthSize,
                    EGL10.EGL_STENCIL_SIZE, stencilSize,
                    EGL10.EGL_NONE
                ),
                intArrayOf(
                    EGL10.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT,
                    EGL10.EGL_SURFACE_TYPE, EGL10.EGL_WINDOW_BIT,
                    EGL10.EGL_RED_SIZE, 8,
                    EGL10.EGL_GREEN_SIZE, 8,
                    EGL10.EGL_BLUE_SIZE, 8,
                    EGL10.EGL_DEPTH_SIZE, 16,
                    EGL10.EGL_NONE
                ),
                intArrayOf(
                    EGL10.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT,
                    EGL10.EGL_SURFACE_TYPE, EGL10.EGL_WINDOW_BIT,
                    EGL10.EGL_DEPTH_SIZE, 16,
                    EGL10.EGL_NONE
                ),
                intArrayOf(
                    EGL10.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT,
                    EGL10.EGL_SURFACE_TYPE, EGL10.EGL_WINDOW_BIT,
                    EGL10.EGL_NONE
                )
            )

            val numConfig = IntArray(1)
            for (spec in candidates) {
                if (eglInst.eglChooseConfig(dpy, spec, null, 0, numConfig) && numConfig[0] > 0) {
                    val configs = arrayOfNulls<EGLConfig>(numConfig[0])
                    if (eglInst.eglChooseConfig(dpy, spec, configs, numConfig[0], numConfig)) {
                        val first = configs.firstOrNull { it != null }
                        if (first != null) return first
                    }
                }
            }
            return null
        }
    }

    companion object {
        private const val TAG = "GLTextureView"
        private const val EGL_CONTEXT_CLIENT_VERSION = 0x3098
        private const val EGL_OPENGL_ES2_BIT = 4
        const val RENDERMODE_WHEN_DIRTY = 0
        const val RENDERMODE_CONTINUOUSLY = 1
    }
}
