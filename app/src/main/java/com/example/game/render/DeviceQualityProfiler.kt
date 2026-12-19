package com.example.game.render

import android.app.ActivityManager
import android.content.Context
import android.os.Build

enum class QualityTier {
    LOW,
    BALANCED,
    HIGH
}

data class QualityProfile(
    val tier: QualityTier,
    val maxTextureSize: Int,
    val atlasTileSize: Int,
    val useRgb565: Boolean,
    val useRgb565Framebuffer: Boolean,
    val dynamicLightLimit: Int,
    val initialRenderScale: Float,
    val minRenderScale: Float,
    val maxRenderScale: Float,
    val outlineMaxDistSq: Float,
    val highDetailWater: Boolean
) {
    companion object {
        val LOW = QualityProfile(
            tier = QualityTier.LOW,
            maxTextureSize = 256,
            atlasTileSize = 128,
            useRgb565 = true,
            useRgb565Framebuffer = true,
            dynamicLightLimit = 2,
            initialRenderScale = 0.72f,
            minRenderScale = 0.56f,
            maxRenderScale = 0.85f,
            outlineMaxDistSq = 100f, // 10 m
            highDetailWater = false
        )
        val BALANCED = QualityProfile(
            tier = QualityTier.BALANCED,
            maxTextureSize = 512,
            atlasTileSize = 128,
            useRgb565 = true,
            useRgb565Framebuffer = false,
            dynamicLightLimit = 4,
            initialRenderScale = 0.85f,
            minRenderScale = 0.62f,
            maxRenderScale = 1.0f,
            outlineMaxDistSq = 169f, // 13 m
            highDetailWater = true
        )
        val HIGH = QualityProfile(
            tier = QualityTier.HIGH,
            maxTextureSize = 512,
            atlasTileSize = 256,
            useRgb565 = true,
            useRgb565Framebuffer = false,
            dynamicLightLimit = 4,
            initialRenderScale = 0.94f,
            minRenderScale = 0.68f,
            maxRenderScale = 1.0f,
            outlineMaxDistSq = 225f, // 15 m
            highDetailWater = true
        )
    }
}

object DeviceQualityProfiler {

    @Volatile
    private var cachedProfile: QualityProfile? = null

    fun detect(context: Context): QualityProfile {
        cachedProfile?.let { return it }
        synchronized(this) {
            cachedProfile?.let { return it }
            val am = context.applicationContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val memInfo = ActivityManager.MemoryInfo()
            var totalBytes = 4_000L * 1024L * 1024L
            var isLowRam = false
            if (am != null) {
                am.getMemoryInfo(memInfo)
                totalBytes = memInfo.totalMem
                isLowRam = am.isLowRamDevice
            }
            val totalMb = totalBytes / (1024L * 1024L)
            val cpuCores = Runtime.getRuntime().availableProcessors()
            val isWeakSoC = Build.VERSION.SDK_INT < Build.VERSION_CODES.O || cpuCores <= 4

            val profile = when {
                isLowRam || totalMb <= 3_400L || (totalMb <= 4_200L && isWeakSoC) -> QualityProfile.LOW
                totalMb <= 6_200L -> QualityProfile.BALANCED
                else -> QualityProfile.HIGH
            }
            cachedProfile = profile
            return profile
        }
    }
}

/**
 * Rolling frame-time monitor with hysteresis that steps the 3D backbuffer scale
 * smoothly down when frames miss target budget and gently back up when headroom exists.
 */
class AdaptiveResolutionController(
    private val profile: QualityProfile,
    private val onScaleChanged: (Float) -> Unit
) {
    @Volatile
    var currentScale: Float = profile.initialRenderScale
        private set

    @Volatile
    var targetFpsHz: Int = 60

    private var frameCount = 0
    private var totalFrameMs = 0f
    private var windowElapsedSec = 0f
    private var cooldownSec = 1.6f
    private var goodWindowsStreak = 0

    fun reset() {
        frameCount = 0
        totalFrameMs = 0f
        windowElapsedSec = 0f
        cooldownSec = 1.6f
        goodWindowsStreak = 0
    }

    fun recordFrame(rawDtSec: Float) {
        if (cooldownSec > 0f) {
            cooldownSec -= rawDtSec
        }
        val frameMs = rawDtSec * 1000f
        // Ignore long pause/background hitches
        if (frameMs <= 0.5f || frameMs > 120f) return

        totalFrameMs += frameMs
        frameCount++
        windowElapsedSec += rawDtSec

        if (windowElapsedSec < 0.70f || frameCount < 10) return

        val avgMs = totalFrameMs / frameCount
        totalFrameMs = 0f
        frameCount = 0
        windowElapsedSec = 0f

        if (cooldownSec > 0f) return

        val targetMs = (1000f / targetFpsHz.coerceAtLeast(30)).coerceIn(8.0f, 34.0f)
        when {
            avgMs > targetMs * 1.24f && currentScale > profile.minRenderScale + 0.01f -> {
                goodWindowsStreak = 0
                val next = (currentScale - 0.08f).coerceAtLeast(profile.minRenderScale)
                if (kotlin.math.abs(next - currentScale) >= 0.03f) {
                    currentScale = next
                    cooldownSec = 1.4f
                    onScaleChanged(next)
                }
            }
            avgMs < targetMs * 0.80f && currentScale < profile.maxRenderScale - 0.01f -> {
                goodWindowsStreak++
                if (goodWindowsStreak >= 4) {
                    goodWindowsStreak = 0
                    val next = (currentScale + 0.06f).coerceAtMost(profile.maxRenderScale)
                    if (kotlin.math.abs(next - currentScale) >= 0.03f) {
                        currentScale = next
                        cooldownSec = 2.6f
                        onScaleChanged(next)
                    }
                }
            }
            else -> {
                goodWindowsStreak = 0
            }
        }
    }
}
