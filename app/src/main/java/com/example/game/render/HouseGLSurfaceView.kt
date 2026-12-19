package com.example.game.render

import android.app.Activity
import android.content.Context
import android.os.Build
import android.view.Display
import android.view.Surface
import com.example.game.model.TargetFps
import com.example.game.world.HouseEngine
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Hardware-accelerated OpenGL ES 2.0 TextureView for first-person 3D gameplay.
 * Avoids GLSurfaceView global-lock deadlocks, holder.setFixedSize surface churn,
 * and Compose SurfaceView hole-punch crashes across Android OEM GPUs & emulators.
 */
class HouseGLSurfaceView(
    context: Context,
    engine: HouseEngine,
    onTickFrame: (Float) -> Unit,
    onFirstFrameRendered: () -> Unit = {}
) : GLTextureView(context) {

    val qualityProfile: QualityProfile = DeviceQualityProfiler.detect(context)
    private var pausedForOverlay = false
    private val renderer: HouseRenderer

    val adaptiveController = AdaptiveResolutionController(qualityProfile) { _ ->
        // No dynamic surface buffer resizing (setFixedSize causes crashes/ANRs on several GPUs).
        // Quality tier scaling (textures, dynamic lights, water shader detail) remains active.
    }

    init {
        setEGLContextClientVersion(2)
        if (qualityProfile.useRgb565Framebuffer) {
            setEGLConfigChooser(5, 6, 5, 0, 16, 0)
        } else {
            setEGLConfigChooser(8, 8, 8, 0, 16, 0)
        }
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
        adaptiveController.targetFpsHz = targetFps.hz
        applyRefreshRateToWindow(context as? Activity, targetFps)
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

        @Suppress("unused")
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
