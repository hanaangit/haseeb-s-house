package com.example.game.render

import android.app.Activity
import android.content.Context
import android.graphics.PixelFormat
import android.opengl.GLSurfaceView
import android.os.Build
import android.view.Display
import android.view.Surface
import android.view.SurfaceHolder
import com.example.game.model.TargetFps
import com.example.game.world.HouseEngine
import kotlin.math.abs
import kotlin.math.roundToInt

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
    private var pausedForOverlay = false
    private val renderer: HouseRenderer

    val adaptiveController = AdaptiveResolutionController(qualityProfile) { newScale ->
        post { applyBufferScale(newScale) }
    }

    init {
        setEGLContextClientVersion(2)
        if (qualityProfile.useRgb565Framebuffer) {
            setEGLConfigChooser(5, 6, 5, 0, 16, 0)
            holder.setFormat(PixelFormat.RGB_565)
        } else {
            setEGLConfigChooser(8, 8, 8, 0, 16, 0)
            holder.setFormat(PixelFormat.RGBX_8888)
        }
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
        applySurfaceFrameRate(holder?.surface, targetFps)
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
            applyBufferScale(adaptiveController.currentScale)
        }
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        super.surfaceCreated(holder)
        applyRefreshRateToWindow(context as? Activity, desiredFps)
        applySurfaceFrameRate(holder.surface, desiredFps)
    }

    private fun applyBufferScale(scale: Float) {
        if (nativeWidth <= 0 || nativeHeight <= 0) return
        val clamped = scale.coerceIn(qualityProfile.minRenderScale, qualityProfile.maxRenderScale)
        if (abs(clamped - appliedScale) < 0.02f) return
        appliedScale = clamped
        val targetW = (nativeWidth * clamped).roundToInt().coerceAtLeast(320)
        val targetH = (nativeHeight * clamped).roundToInt().coerceAtLeast(180)
        // Align to even pixel dimensions for hardware encoders/GPUs
        val alignedW = targetW and 1.inv()
        val alignedH = targetH and 1.inv()
        if (clamped >= 0.985f) {
            holder.setSizeFromLayout()
        } else {
            holder.setFixedSize(alignedW, alignedH)
        }
    }

    companion object {
        @Suppress("DEPRECATION")
        private fun getActiveDisplay(activity: Activity?): Display? {
            if (activity == null) return null
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                activity.display ?: activity.windowManager.defaultDisplay
            } else {
                activity.windowManager.defaultDisplay
            }
        }

        fun detectMaxDisplayHz(activity: Activity?): Int {
            val display = getActiveDisplay(activity) ?: return 60
            val modes = display.supportedModes ?: return display.refreshRate.roundToInt().coerceAtLeast(60)
            val curMode = display.mode
            val sameResModes = modes.filter {
                it.physicalWidth == curMode.physicalWidth && it.physicalHeight == curMode.physicalHeight
            }.ifEmpty { modes.toList() }
            val maxHz = sameResModes.maxOfOrNull { it.refreshRate.roundToInt() } ?: 60
            return maxHz.coerceAtLeast(60)
        }

        fun applyRefreshRateToWindow(activity: Activity?, targetFps: TargetFps) {
            val act = activity ?: return
            val display = getActiveDisplay(act) ?: return
            val modes = display.supportedModes ?: return
            val curMode = display.mode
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

        fun applySurfaceFrameRate(surface: Surface?, targetFps: TargetFps) {
            if (surface == null || !surface.isValid) return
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
