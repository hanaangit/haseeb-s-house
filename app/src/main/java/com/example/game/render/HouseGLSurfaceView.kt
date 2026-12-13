package com.example.game.render

import android.app.Activity
import android.content.Context
import android.opengl.GLSurfaceView
import android.os.Build
import android.view.Display
import android.view.Surface
import android.view.SurfaceHolder
import com.example.game.model.TargetFps
import com.example.game.world.HouseEngine
import kotlin.math.abs
import kotlin.math.roundToInt

class HouseGLSurfaceView(
    context: Context,
    engine: HouseEngine,
    onTickFrame: (Float) -> Unit,
    onFirstFrameRendered: () -> Unit = {}
) : GLSurfaceView(context) {

    private var desiredFps: TargetFps = TargetFps.FPS_60

    init {
        setEGLContextClientVersion(2)
        setEGLConfigChooser(8, 8, 8, 8, 16, 0)
        preserveEGLContextOnPause = true
        setRenderer(HouseRenderer(context, engine, onTickFrame, onFirstFrameRendered))
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    fun applyTargetFps(targetFps: TargetFps) {
        desiredFps = targetFps
        applyRefreshRateToWindow(context as? Activity, targetFps)
        applySurfaceFrameRate(holder.surface, targetFps)
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        super.surfaceCreated(holder)
        applyRefreshRateToWindow(context as? Activity, desiredFps)
        applySurfaceFrameRate(holder.surface, desiredFps)
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, w: Int, h: Int) {
        super.surfaceChanged(holder, format, w, h)
        applySurfaceFrameRate(holder.surface, desiredFps)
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

