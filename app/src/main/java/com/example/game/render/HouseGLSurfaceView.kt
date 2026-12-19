package com.example.game.render

import android.app.Activity
import android.content.Context
import android.graphics.PixelFormat
import android.opengl.GLSurfaceView
import android.os.Build
import android.util.Log
import android.view.Display
import android.view.Surface
import android.view.SurfaceHolder
import com.example.game.model.TargetFps
import com.example.game.world.HouseEngine
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLDisplay
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Fallback-safe EGL ES 2.0 config chooser so GLSurfaceView never crashes with
 * "IllegalArgumentException: No config chosen" on GPUs or emulators that lack
 * an exact RGB565 or alpha=0 framebuffer config.
 */
internal class SafeEglConfigChooser(
    private val preferRgb565: Boolean
) : GLSurfaceView.EGLConfigChooser {

    override fun chooseConfig(egl: EGL10, display: EGLDisplay): EGLConfig {
        val candidates = ArrayList<IntArray>(4)
        if (preferRgb565) {
            candidates.add(
                intArrayOf(
                    EGL10.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT,
                    EGL10.EGL_SURFACE_TYPE, EGL10.EGL_WINDOW_BIT,
                    EGL10.EGL_RED_SIZE, 5,
                    EGL10.EGL_GREEN_SIZE, 6,
                    EGL10.EGL_BLUE_SIZE, 5,
                    EGL10.EGL_ALPHA_SIZE, 0,
                    EGL10.EGL_DEPTH_SIZE, 16,
                    EGL10.EGL_NONE
                )
            )
        }
        candidates.add(
            intArrayOf(
                EGL10.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT,
                EGL10.EGL_SURFACE_TYPE, EGL10.EGL_WINDOW_BIT,
                EGL10.EGL_RED_SIZE, 8,
                EGL10.EGL_GREEN_SIZE, 8,
                EGL10.EGL_BLUE_SIZE, 8,
                EGL10.EGL_ALPHA_SIZE, 0,
                EGL10.EGL_DEPTH_SIZE, 16,
                EGL10.EGL_NONE
            )
        )
        candidates.add(
            intArrayOf(
                EGL10.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT,
                EGL10.EGL_SURFACE_TYPE, EGL10.EGL_WINDOW_BIT,
                EGL10.EGL_RED_SIZE, 8,
                EGL10.EGL_GREEN_SIZE, 8,
                EGL10.EGL_BLUE_SIZE, 8,
                EGL10.EGL_DEPTH_SIZE, 16,
                EGL10.EGL_NONE
            )
        )
        candidates.add(
            intArrayOf(
                EGL10.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT,
                EGL10.EGL_SURFACE_TYPE, EGL10.EGL_WINDOW_BIT,
                EGL10.EGL_DEPTH_SIZE, 16,
                EGL10.EGL_NONE
            )
        )
        candidates.add(
            intArrayOf(
                EGL10.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT,
                EGL10.EGL_SURFACE_TYPE, EGL10.EGL_WINDOW_BIT,
                EGL10.EGL_NONE
            )
        )

        val numConfig = IntArray(1)
        for (spec in candidates) {
            if (egl.eglChooseConfig(display, spec, null, 0, numConfig) && numConfig[0] > 0) {
                val configs = arrayOfNulls<EGLConfig>(numConfig[0])
                if (egl.eglChooseConfig(display, spec, configs, numConfig[0], numConfig)) {
                    val chosen = configs.firstOrNull { it != null }
                    if (chosen != null) return chosen
                }
            }
        }
        throw IllegalArgumentException("No compatible OpenGL ES 2.0 EGLConfig found")
    }

    private companion object {
        const val EGL_OPENGL_ES2_BIT = 4
    }
}

/**
 * Direct hardware-backed GLSurfaceView for first-person 3D gameplay.
 * Eliminates the extra full-screen HWUI compositor copy of TextureView,
 * keeps HUD overlays crisp at full native resolution, and scales only the
 * 3D backing buffer smoothly based on device RAM tier and live frame timing.
 */
class HouseGLSurfaceView(
    context: Context,
    engine: HouseEngine,
    onTickFrame: (Float) -> Unit,
    onFirstFrameRendered: () -> Unit = {}
) : GLSurfaceView(context) {

    val qualityProfile: QualityProfile = DeviceQualityProfiler.detect(context)
    private var desiredFps: TargetFps = TargetFps.FPS_60
    private var nativeWidth = 0
    private var nativeHeight = 0
    private var appliedScale = -1f
    private var appliedFixedW = -1
    private var appliedFixedH = -1
    private var hasFixedSize = false
    private var surfaceReady = false
    private var pausedForOverlay = false
    private val renderer: HouseRenderer

    val adaptiveController = AdaptiveResolutionController(qualityProfile) { newScale ->
        post { applyBufferScale(newScale) }
    }

    init {
        setEGLContextClientVersion(2)
        setEGLConfigChooser(SafeEglConfigChooser(preferRgb565 = qualityProfile.useRgb565Framebuffer))
        runCatching { holder.setFormat(PixelFormat.OPAQUE) }
        setZOrderOnTop(false)
        setZOrderMediaOverlay(false)
        preserveEGLContextOnPause = true
        renderer = HouseRenderer(
            context = context,
            engine = engine,
            onTickFrame = onTickFrame,
            onFirstFrameRendered = onFirstFrameRendered,
            qualityProfile = qualityProfile,
            adaptiveController = adaptiveController
        )
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    fun applyTargetFps(targetFps: TargetFps) {
        desiredFps = targetFps
        adaptiveController.targetFpsHz = targetFps.hz
        applyRefreshRateToWindow(context as? Activity, targetFps)
        if (surfaceReady) {
            applySurfaceFrameRate(holder?.surface, targetFps)
        }
    }

    fun setPausedForOverlay(paused: Boolean) {
        if (pausedForOverlay == paused) return
        pausedForOverlay = paused
        renderMode = if (paused) RENDERMODE_WHEN_DIRTY else RENDERMODE_CONTINUOUSLY
        if (!paused) {
            adaptiveController.reset()
        } else {
            requestRender()
        }
    }

    fun requestSingleRefresh() {
        if (pausedForOverlay) {
            requestRender()
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0) {
            nativeWidth = w
            nativeHeight = h
            if (surfaceReady) {
                post { applyBufferScale(adaptiveController.currentScale) }
            }
        }
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        surfaceReady = true
        super.surfaceCreated(holder)
        applyRefreshRateToWindow(context as? Activity, desiredFps)
        applySurfaceFrameRate(holder.surface, desiredFps)
        post { applyBufferScale(adaptiveController.currentScale) }
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        surfaceReady = false
        super.surfaceDestroyed(holder)
    }

    private fun applyBufferScale(scale: Float) {
        if (!surfaceReady || !isAttachedToWindow || nativeWidth <= 0 || nativeHeight <= 0) return
        val clamped = scale.coerceIn(qualityProfile.minRenderScale, qualityProfile.maxRenderScale)
        if (abs(clamped - appliedScale) < 0.02f) return
        val targetW = (nativeWidth * clamped).roundToInt().coerceAtLeast(320)
        val targetH = (nativeHeight * clamped).roundToInt().coerceAtLeast(180)
        // Align to even pixel dimensions for hardware encoders/GPUs
        val alignedW = targetW and 1.inv()
        val alignedH = targetH and 1.inv()
        runCatching {
            if (clamped >= 0.985f) {
                if (hasFixedSize) {
                    holder.setSizeFromLayout()
                    hasFixedSize = false
                    appliedFixedW = -1
                    appliedFixedH = -1
                }
                appliedScale = clamped
            } else if (!hasFixedSize || abs(alignedW - appliedFixedW) >= 16 || abs(alignedH - appliedFixedH) >= 16) {
                holder.setFixedSize(alignedW, alignedH)
                hasFixedSize = true
                appliedFixedW = alignedW
                appliedFixedH = alignedH
                appliedScale = clamped
            }
        }.onFailure {
            Log.w("HouseGLSurfaceView", "Skipping fixed buffer scale: ${it.message}")
        }
    }

    companion object {
        @Suppress("DEPRECATION")
        private fun getActiveDisplay(activity: Activity?): Display? {
            if (activity == null) return null
            return runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    activity.display ?: activity.windowManager.defaultDisplay
                } else {
                    activity.windowManager.defaultDisplay
                }
            }.getOrNull()
        }

        fun detectMaxDisplayHz(activity: Activity?): Int {
            val display = getActiveDisplay(activity) ?: return 60
            return runCatching {
                val modes = display.supportedModes ?: return@runCatching display.refreshRate.roundToInt().coerceAtLeast(60)
                val curMode = display.mode ?: return@runCatching display.refreshRate.roundToInt().coerceAtLeast(60)
                val sameResModes = modes.filter {
                    it.physicalWidth == curMode.physicalWidth && it.physicalHeight == curMode.physicalHeight
                }.ifEmpty { modes.toList() }
                val maxHz = sameResModes.maxOfOrNull { it.refreshRate.roundToInt() } ?: 60
                maxHz.coerceAtLeast(60)
            }.getOrDefault(60)
        }

        fun applyRefreshRateToWindow(activity: Activity?, targetFps: TargetFps) {
            val act = activity ?: return
            if (act.isFinishing || act.isDestroyed) return
            val display = getActiveDisplay(act) ?: return
            runCatching {
                val modes = display.supportedModes ?: return
                val curMode = display.mode ?: return
                val sameResModes = modes.filter {
                    it.physicalWidth == curMode.physicalWidth && it.physicalHeight == curMode.physicalHeight
                }.ifEmpty { modes.toList() }

                val target = targetFps.hz.toFloat()
                val chosen = sameResModes
                    .filter { it.refreshRate <= target + 2.5f }
                    .minByOrNull { abs(it.refreshRate - target) }
                    ?: sameResModes.maxByOrNull { it.refreshRate }
                    ?: return

                val lp = act.window.attributes
                if (lp.preferredDisplayModeId != chosen.modeId) {
                    lp.preferredDisplayModeId = chosen.modeId
                    act.window.attributes = lp
                }
            }
        }

        fun applySurfaceFrameRate(surface: Surface?, targetFps: TargetFps) {
            if (surface == null || !surface.isValid) return
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    surface.setFrameRate(
                        targetFps.hz.toFloat(),
                        Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE,
                        Surface.CHANGE_FRAME_RATE_ALWAYS
                    )
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    surface.setFrameRate(
                        targetFps.hz.toFloat(),
                        Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE
                    )
                }
            }
        }
    }
}
