package com.example.game.render

import android.content.Context
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Live 3D OpenGL ES main-menu stage rendering Haseeb standing menacingly
 * in the dark manor hallway right in the center of the Title screen (Granny-style).
 */
import android.os.Handler
import android.os.Looper
import java.util.concurrent.atomic.AtomicBoolean

class MenuHaseebGLSurfaceView(
    context: Context,
    onFirstFrameRendered: () -> Unit = {}
) : GLSurfaceView(context) {

    private val renderer: MenuHaseebRenderer

    init {
        setEGLContextClientVersion(2)
        setEGLConfigChooser(8, 8, 8, 8, 16, 0)
        preserveEGLContextOnPause = true
        renderer = MenuHaseebRenderer(context, onFirstFrameRendered)
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    fun triggerHeadTwitch() {
        renderer.twitchBoost = 1.0f
    }

    fun setGraphicsToggles(stormEnabled: Boolean, volumetricEnabled: Boolean) {
        renderer.stormWeatherEnabled = stormEnabled
        renderer.volumetricFxEnabled = volumetricEnabled
    }
}

private class MenuHaseebRenderer(
    private val context: Context,
    private val onFirstFrameRendered: () -> Unit
) : GLSurfaceView.Renderer {

    private val firstFrameReported = AtomicBoolean(false)
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    var twitchBoost: Float = 0f

    @Volatile
    var stormWeatherEnabled: Boolean = true

    @Volatile
    var volumetricFxEnabled: Boolean = true

    private lateinit var shader: HouseShader

    private var houseTextureId = 0
    private var haseebTextureId = 0
    private var whiteTextureId = 0
    private var backdropVbo = 0 to 0
    private var particleOctaVbo = 0 to 0
    private var lanternConeVbo = 0 to 0

    private var haseebHeadVbo = 0 to 0
    private var haseebTorsoVbo = 0 to 0
    private var haseebLeftArmVbo = 0 to 0
    private var haseebRightArmVbo = 0 to 0
    private var haseebLeftLegVbo = 0 to 0
    private var haseebRightLegVbo = 0 to 0
    private var haseebBatVbo = 0 to 0

    private val allocatedVboIds = ArrayList<Int>(16)
    private val allocatedTextureIds = ArrayList<Int>(4)

    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val subMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    // Pre-allocated deterministic rain & dust state (zero per-frame GC)
    private val rainX = FloatArray(30) { i -> ((i * 37 % 100) / 100f - 0.5f) * 6.4f }
    private val rainZ = FloatArray(30) { i -> 0.2f + ((i * 53 % 100) / 100f) * 2.1f }
    private val rainPhase = FloatArray(30) { i -> (i * 0.173f) % 1f }
    private val rainSpeed = FloatArray(30) { i -> 1.8f + (i % 5) * 0.28f }

    private val dustX = FloatArray(24) { i -> ((i * 41 % 100) / 100f - 0.5f) * 2.2f }
    private val dustY = FloatArray(24) { i -> 0.35f + ((i * 67 % 100) / 100f) * 1.95f }
    private val dustZ = FloatArray(24) { i -> 4.35f + ((i * 29 % 100) / 100f) * 1.75f }
    private val dustPhase = FloatArray(24) { i -> i * 0.61f }

    private var lastTimeNs = System.nanoTime()
    private var animTimeSec = 0f
    private var nextLightningAt = 3.2f
    private var lightningFlash = 0f
    private var stormDoublePulseLeft = 0

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        releaseGlResources()

        GLES20.glClearColor(0.038f, 0.032f, 0.038f, 1.0f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glCullFace(GLES20.GL_BACK)

        shader = HouseShader()
        houseTextureId = TextureAtlasBuilder.uploadHouseAtlasTexture(context).also {
            if (it != 0) allocatedTextureIds.add(it)
        }
        haseebTextureId = TextureAtlasBuilder.uploadHaseebTexture(context).also {
            if (it != 0) allocatedTextureIds.add(it)
        }
        whiteTextureId = createWhiteTexture().also {
            if (it != 0) allocatedTextureIds.add(it)
        }

        uploadBackdropHallway()
        uploadFxMeshes()
        uploadHaseebMeshes()
        lastTimeNs = System.nanoTime()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        val aspect = width.toFloat() / maxOf(1, height).toFloat()
        Matrix.perspectiveM(projMatrix, 0, 44f, aspect, 0.1f, 46f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = ((now - lastTimeNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
        lastTimeNs = now
        animTimeSec = (animTimeSec + dt) % 3600f
        if (twitchBoost > 0f) {
            twitchBoost = (twitchBoost - dt * 1.4f).coerceAtLeast(0f)
        }

        if (stormWeatherEnabled) {
            if (stormDoublePulseLeft > 0 && lightningFlash < 0.22f) {
                lightningFlash = 0.72f
                stormDoublePulseLeft--
            } else {
                lightningFlash = (lightningFlash - dt * 2.9f).coerceAtLeast(0f)
            }
            nextLightningAt -= dt
            if (nextLightningAt <= 0f) {
                lightningFlash = 0.94f
                stormDoublePulseLeft = 1
                nextLightningAt = 5.5f + ((sin(animTimeSec * 3.1f) + 1f) * 2.5f)
            }
        } else {
            lightningFlash = 0f
            stormDoublePulseLeft = 0
        }

        GLES20.glClearColor(
            0.032f + lightningFlash * 0.06f,
            0.028f + lightningFlash * 0.07f,
            0.038f + lightningFlash * 0.11f,
            1.0f
        )
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        GLES20.glUseProgram(shader.programId)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glUniform1i(shader.uTextureLoc, 0)

        // Subtle handheld breathing camera pointed squarely at Haseeb in the center hallway
        val camSwayX = sin(animTimeSec * 0.45f) * 0.035f
        val camSwayY = sin(animTimeSec * 0.90f) * 0.015f
        val eyeX = camSwayX
        val eyeY = 1.24f + camSwayY
        val eyeZ = 7.75f
        val lookX = 0f
        val lookY = 1.08f
        val lookZ = 4.80f

        Matrix.setLookAtM(viewMatrix, 0, eyeX, eyeY, eyeZ, lookX, lookY, lookZ, 0f, 1f, 0f)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        val dirLen = kotlin.math.sqrt(
            (lookX - eyeX) * (lookX - eyeX) +
                (lookY - eyeY) * (lookY - eyeY) +
                (lookZ - eyeZ) * (lookZ - eyeZ)
        ).coerceAtLeast(0.001f)

        GLES20.glUniform3f(shader.uCameraPosLoc, eyeX, eyeY, eyeZ)
        GLES20.glUniform3f(
            shader.uFlashDirLoc,
            (lookX - eyeX) / dirLen,
            (lookY - eyeY) / dirLen,
            (lookZ - eyeZ) / dirLen
        )
        GLES20.glUniform1f(shader.uFlashOnLoc, 1.0f)
        GLES20.glUniform1f(shader.uDarkModeLoc, 1.0f)
        GLES20.glUniform1f(shader.uTimeLoc, animTimeSec)
        GLES20.glUniform1f(shader.uLightningFlashLoc, lightningFlash)
        GLES20.glUniform4f(shader.uZoneLights0Loc, 1f, 1f, 1f, 1f)
        GLES20.glUniform4f(shader.uZoneLights1Loc, 1f, 1f, 1f, 1f)
        GLES20.glUniform1f(shader.uEmissiveFxLoc, 0f)

        // 1. Dark manor corridor & storm-lit doorway/windows behind Haseeb
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, houseTextureId)
        Matrix.setIdentityM(modelMatrix, 0)
        GLES20.glUniform3f(shader.uTintLoc, 0.88f, 0.84f, 0.86f)
        drawVbo(backdropVbo.first, backdropVbo.second, modelMatrix)

        // 2. Creepy 3D Haseeb NPC centered in the doorway facing the player
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, haseebTextureId)
        val flashRim = 1.0f + lightningFlash * 0.14f
        GLES20.glUniform3f(shader.uTintLoc, 1.12f * flashRim, 1.06f * flashRim, 1.04f * (1f + lightningFlash * 0.22f))

        val breath = sin(animTimeSec * 1.85f)
        val idleBob = abs(breath) * 0.014f
        val periodicCycle = animTimeSec % 4.6f
        val autoTwitch = if (periodicCycle > 3.9f) {
            sin((periodicCycle - 3.9f) * 24f) * 14f
        } else 0f
        val tapTwitch = if (twitchBoost > 0.01f) {
            sin(animTimeSec * 38f) * 20f * twitchBoost
        } else 0f

        val creepyHunch = 9.0f + breath * 2.2f
        val headYaw = sin(animTimeSec * 0.62f) * 7.5f + autoTwitch * 0.45f + tapTwitch * 0.5f
        val headTiltRoll = 7.0f + sin(animTimeSec * 0.78f) * 5.0f + autoTwitch + tapTwitch

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0f, idleBob, 4.85f)
        Matrix.rotateM(modelMatrix, 0, sin(animTimeSec * 0.4f) * 4.5f, 0f, 1f, 0f)

        // Torso
        System.arraycopy(modelMatrix, 0, subMatrix, 0, 16)
        Matrix.translateM(subMatrix, 0, 0f, 0.78f, 0f)
        Matrix.rotateM(subMatrix, 0, creepyHunch, 1f, 0f, 0f)
        drawVbo(haseebTorsoVbo.first, haseebTorsoVbo.second, subMatrix)

        // Head (tilted ominously + periodic horror snap)
        val headOffsetZ = 0.05f + creepyHunch * 0.008f
        System.arraycopy(modelMatrix, 0, subMatrix, 0, 16)
        Matrix.translateM(subMatrix, 0, 0f, 1.44f, headOffsetZ)
        Matrix.rotateM(subMatrix, 0, headYaw, 0f, 1f, 0f)
        Matrix.rotateM(subMatrix, 0, headTiltRoll, 0f, 0f, 1f)
        Matrix.rotateM(subMatrix, 0, 6f, 1f, 0f, 0f)
        drawVbo(haseebHeadVbo.first, haseebHeadVbo.second, subMatrix)

        // Left Arm (bent slightly forward, menacing idle)
        System.arraycopy(modelMatrix, 0, subMatrix, 0, 16)
        Matrix.translateM(subMatrix, 0, -0.25f, 1.38f, headOffsetZ)
        Matrix.rotateM(subMatrix, 0, -24f + breath * 3.5f, 1f, 0f, 0f)
        Matrix.rotateM(subMatrix, 0, -5f, 0f, 0f, 1f)
        drawVbo(haseebLeftArmVbo.first, haseebLeftArmVbo.second, subMatrix)

        // Right Arm + Granny-style Baseball Bat gripped in hand
        System.arraycopy(modelMatrix, 0, subMatrix, 0, 16)
        Matrix.translateM(subMatrix, 0, 0.25f, 1.38f, headOffsetZ)
        Matrix.rotateM(subMatrix, 0, -32f - breath * 3.5f, 1f, 0f, 0f)
        Matrix.rotateM(subMatrix, 0, 6f, 0f, 0f, 1f)
        drawVbo(haseebRightArmVbo.first, haseebRightArmVbo.second, subMatrix)

        Matrix.translateM(subMatrix, 0, 0f, -0.58f, 0.018f)
        Matrix.rotateM(subMatrix, 0, 74f, 1f, 0f, 0f)
        Matrix.rotateM(subMatrix, 0, 10f, 0f, 0f, 1f)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, houseTextureId)
        GLES20.glUniform3f(shader.uTintLoc, 1.04f, 0.98f, 0.94f)
        drawVbo(haseebBatVbo.first, haseebBatVbo.second, subMatrix)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, haseebTextureId)
        GLES20.glUniform3f(shader.uTintLoc, 1.12f * flashRim, 1.06f * flashRim, 1.04f * (1f + lightningFlash * 0.22f))

        // Legs
        System.arraycopy(modelMatrix, 0, subMatrix, 0, 16)
        Matrix.translateM(subMatrix, 0, -0.10f, 0.78f, 0f)
        Matrix.rotateM(subMatrix, 0, -2f, 0f, 0f, 1f)
        drawVbo(haseebLeftLegVbo.first, haseebLeftLegVbo.second, subMatrix)

        System.arraycopy(modelMatrix, 0, subMatrix, 0, 16)
        Matrix.translateM(subMatrix, 0, 0.10f, 0.78f, 0f)
        Matrix.rotateM(subMatrix, 0, 2f, 0f, 0f, 1f)
        drawVbo(haseebRightLegVbo.first, haseebRightLegVbo.second, subMatrix)

        // 3. Storm Rain Streaks outside transom/doorway & Volumetric Overhead Lantern Cone + Dust Motes
        if ((stormWeatherEnabled || volumetricFxEnabled) && whiteTextureId != 0) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, whiteTextureId)
            GLES20.glEnable(GLES20.GL_BLEND)
            GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE)
            GLES20.glDepthMask(false)
            GLES20.glDisable(GLES20.GL_CULL_FACE)
            GLES20.glUniform1f(shader.uEmissiveFxLoc, 1.0f)

            if (stormWeatherEnabled && particleOctaVbo.first != 0) {
                val rainAlpha = 0.26f + lightningFlash * 0.35f
                GLES20.glUniform3f(shader.uTintLoc, 0.68f, 0.80f, 0.96f)
                GLES20.glVertexAttrib1f(shader.aAlphaLoc, rainAlpha)
                for (i in rainX.indices) {
                    val phase = (rainPhase[i] + animTimeSec * rainSpeed[i]) % 1f
                    val ry = 2.85f - phase * 3.1f
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, rainX[i], ry, rainZ[i])
                    Matrix.scaleM(modelMatrix, 0, 0.012f, 0.28f, 0.012f)
                    drawVbo(particleOctaVbo.first, particleOctaVbo.second, modelMatrix)
                }
            }

            if (volumetricFxEnabled) {
                if (lanternConeVbo.first != 0) {
                    val lanternPulse = 0.075f + 0.012f * sin(animTimeSec * 4.2f)
                    GLES20.glUniform3f(shader.uTintLoc, 1.0f, 0.88f, 0.60f)
                    GLES20.glVertexAttrib1f(shader.aAlphaLoc, lanternPulse)
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, 0f, 2.30f, 5.2f)
                    drawVbo(lanternConeVbo.first, lanternConeVbo.second, modelMatrix)
                }

                if (particleOctaVbo.first != 0) {
                    GLES20.glUniform3f(shader.uTintLoc, 1.0f, 0.90f, 0.68f)
                    for (i in dustX.indices) {
                        val t = animTimeSec * 0.35f + dustPhase[i]
                        val dx = dustX[i] + sin(t * 1.1f) * 0.16f
                        val dy = dustY[i] + cos(t * 0.8f) * 0.11f
                        val dz = dustZ[i] + sin(t * 0.6f) * 0.14f
                        val alpha = (0.12f + 0.14f * (0.5f + 0.5f * sin(t * 1.9f)))
                        GLES20.glVertexAttrib1f(shader.aAlphaLoc, alpha)
                        Matrix.setIdentityM(modelMatrix, 0)
                        Matrix.translateM(modelMatrix, 0, dx, dy, dz)
                        Matrix.scaleM(modelMatrix, 0, 0.016f, 0.016f, 0.016f)
                        drawVbo(particleOctaVbo.first, particleOctaVbo.second, modelMatrix)
                    }
                }
            }

            GLES20.glEnable(GLES20.GL_CULL_FACE)
            GLES20.glDepthMask(true)
            GLES20.glDisable(GLES20.GL_BLEND)
            GLES20.glVertexAttrib1f(shader.aAlphaLoc, 1.0f)
            GLES20.glUniform1f(shader.uEmissiveFxLoc, 0f)
        }

        if (firstFrameReported.compareAndSet(false, true)) {
            mainHandler.post { onFirstFrameRendered() }
        }
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
    }

    private fun uploadBackdropHallway() {
        val b = LowPolyMeshBuilder()
        // Distant storm sky sheet beyond z = -30 so lightning illuminates storm clouds cleanly
        b.addBox(-18f, -2f, -30.6f, 18f, 12f, -30.2f, 0.12f, 0.16f, 0.24f, TextureAtlasBuilder.TILE_WHITE_SOLID)
        // Aged oak floorboards beneath Haseeb
        b.addBox(-4.2f, -0.10f, 2.4f, 4.2f, 0.0f, 8.2f, 0.90f, 0.85f, 0.82f, TextureAtlasBuilder.TILE_OAK_FLOOR)
        // Crimson runner carpet leading toward Haseeb
        b.addBox(-0.62f, 0.002f, 3.6f, 0.62f, 0.015f, 8.0f, 0.88f, 0.72f, 0.72f, TextureAtlasBuilder.TILE_RUG_RED)
        // Rear hallway wall with open doorway + flanking storm-lit manor windows
        b.addBox(-4.2f, 0.0f, 2.6f, -2.55f, 3.1f, 2.85f, 0.82f, 0.78f, 0.74f, TextureAtlasBuilder.TILE_WALLPAPER)
        b.addBox(-2.55f, 0.0f, 2.6f, -1.25f, 0.82f, 2.85f, 0.82f, 0.78f, 0.74f, TextureAtlasBuilder.TILE_WALLPAPER)
        b.addBox(-2.55f, 2.32f, 2.6f, -1.25f, 3.1f, 2.85f, 0.82f, 0.78f, 0.74f, TextureAtlasBuilder.TILE_WALLPAPER)
        b.addBox(-1.25f, 0.0f, 2.6f, -0.78f, 3.1f, 2.85f, 0.82f, 0.78f, 0.74f, TextureAtlasBuilder.TILE_WALLPAPER)

        b.addBox(0.78f, 0.0f, 2.6f, 1.25f, 3.1f, 2.85f, 0.82f, 0.78f, 0.74f, TextureAtlasBuilder.TILE_WALLPAPER)
        b.addBox(1.25f, 0.0f, 2.6f, 2.55f, 0.82f, 2.85f, 0.82f, 0.78f, 0.74f, TextureAtlasBuilder.TILE_WALLPAPER)
        b.addBox(1.25f, 2.32f, 2.6f, 2.55f, 3.1f, 2.85f, 0.82f, 0.78f, 0.74f, TextureAtlasBuilder.TILE_WALLPAPER)
        b.addBox(2.55f, 0.0f, 2.6f, 4.2f, 3.1f, 2.85f, 0.82f, 0.78f, 0.74f, TextureAtlasBuilder.TILE_WALLPAPER)
        b.addBox(-0.78f, 2.26f, 2.6f, 0.78f, 3.1f, 2.85f, 0.82f, 0.78f, 0.74f, TextureAtlasBuilder.TILE_WALLPAPER)

        // Window sills, frames & storm-window mullions
        for (sign in floatArrayOf(-1f, 1f)) {
            val wxMin = if (sign < 0f) -2.55f else 1.25f
            val wxMax = if (sign < 0f) -1.25f else 2.55f
            val wxMid = (wxMin + wxMax) * 0.5f
            b.addBox(wxMin - 0.05f, 0.78f, 2.56f, wxMax + 0.05f, 0.86f, 2.92f, 0.76f, 0.62f, 0.50f, TextureAtlasBuilder.TILE_MAHOGANY)
            b.addBox(wxMin - 0.05f, 2.28f, 2.56f, wxMax + 0.05f, 2.36f, 2.92f, 0.76f, 0.62f, 0.50f, TextureAtlasBuilder.TILE_MAHOGANY)
            b.addBox(wxMid - 0.025f, 0.86f, 2.68f, wxMid + 0.025f, 2.28f, 2.76f, 0.68f, 0.54f, 0.44f, TextureAtlasBuilder.TILE_MAHOGANY)
            b.addBox(wxMin, 1.54f, 2.68f, wxMax, 1.59f, 2.76f, 0.68f, 0.54f, 0.44f, TextureAtlasBuilder.TILE_MAHOGANY)
        }

        // Mahogany doorway casing + baseboard pillars
        b.addBox(-0.84f, 0.0f, 2.75f, -0.72f, 2.30f, 2.94f, 0.88f, 0.74f, 0.62f, TextureAtlasBuilder.TILE_MAHOGANY)
        b.addBox(0.72f, 0.0f, 2.75f, 0.84f, 2.30f, 2.94f, 0.88f, 0.74f, 0.62f, TextureAtlasBuilder.TILE_MAHOGANY)
        b.addBox(-0.86f, 2.24f, 2.75f, 0.86f, 2.36f, 2.96f, 0.88f, 0.74f, 0.62f, TextureAtlasBuilder.TILE_MAHOGANY)
        // Side hallway walls & ceiling
        b.addBox(-4.2f, 0.0f, 2.8f, -3.9f, 3.1f, 8.2f, 0.76f, 0.72f, 0.68f, TextureAtlasBuilder.TILE_WALLPAPER)
        b.addBox(3.9f, 0.0f, 2.8f, 4.2f, 3.1f, 8.2f, 0.76f, 0.72f, 0.68f, TextureAtlasBuilder.TILE_WALLPAPER)
        b.addBox(-4.2f, 2.85f, 2.4f, 4.2f, 3.1f, 8.2f, 0.72f, 0.70f, 0.68f, TextureAtlasBuilder.TILE_CEILING)
        // Warm overhead lantern bulb above Haseeb
        b.addCylinder(0f, 2.38f, 5.2f, 0.015f, 0.50f, 6, 0.40f, 0.36f, 0.32f, TextureAtlasBuilder.TILE_METAL)
        b.addRoundedDome(0f, 2.32f, 5.2f, 0.11f, 0.11f, 0.11f, 2, 8, 1.0f, 0.88f, 0.62f, TextureAtlasBuilder.TILE_LAMP_GLOW)

        val arr = b.toFloatArray()
        backdropVbo = createVbo(arr) to (arr.size / 11)
    }

    private fun uploadFxMeshes() {
        val octa = LowPolyMeshBuilder(fullTextureUvMode = true).apply {
            val h = 0.5f
            fun tri(x1: Float, y1: Float, z1: Float, x2: Float, y2: Float, z2: Float, x3: Float, y3: Float, z3: Float) {
                addTri(x1, y1, z1, 0f, 0f, x2, y2, z2, 1f, 0f, x3, y3, z3, 0.5f, 1f, 0f, 1f, 0f, 1f, 1f, 1f)
            }
            tri(0f, h, 0f, -h, 0f, h, h, 0f, h)
            tri(0f, h, 0f, h, 0f, h, h, 0f, -h)
            tri(0f, h, 0f, h, 0f, -h, -h, 0f, -h)
            tri(0f, h, 0f, -h, 0f, -h, -h, 0f, h)
            tri(0f, -h, 0f, h, 0f, h, -h, 0f, h)
            tri(0f, -h, 0f, h, 0f, -h, h, 0f, h)
            tri(0f, -h, 0f, -h, 0f, -h, h, 0f, -h)
            tri(0f, -h, 0f, -h, 0f, h, -h, 0f, -h)
        }
        particleOctaVbo = createVbo(octa.toFloatArray()) to octa.vertexCount

        // Volumetric downward beam cone from ceiling lantern
        val cone = LowPolyMeshBuilder(fullTextureUvMode = true).apply {
            fun addDownCone(yTop: Float, yBot: Float, rTop: Float, rBot: Float, bright: Float) {
                val segs = 16
                for (i in 0 until segs) {
                    val a0 = (2.0 * Math.PI * i / segs).toFloat()
                    val a1 = (2.0 * Math.PI * (i + 1) / segs).toFloat()
                    val c0 = cos(a0); val s0 = sin(a0)
                    val c1 = cos(a1); val s1 = sin(a1)
                    addQuad(
                        c0 * rTop, yTop, s0 * rTop, 0f, 0f,
                        c1 * rTop, yTop, s1 * rTop, 1f, 0f,
                        c1 * rBot, yBot, s1 * rBot, 1f, 1f,
                        c0 * rBot, yBot, s0 * rBot, 0f, 1f,
                        c0, 0.25f, s0, bright, bright, bright
                    )
                }
            }
            addDownCone(0.0f, -2.28f, 0.08f, 1.32f, 0.65f)
            addDownCone(0.0f, -2.18f, 0.04f, 0.72f, 0.95f)
        }
        lanternConeVbo = createVbo(cone.toFloatArray()) to cone.vertexCount
    }

    private fun uploadHaseebMeshes() {
        val parts = HaseebCharacterMesh.buildAllParts()
        haseebHeadVbo = createVbo(parts.head) to (parts.head.size / 11)
        haseebTorsoVbo = createVbo(parts.torso) to (parts.torso.size / 11)
        haseebLeftArmVbo = createVbo(parts.leftArm) to (parts.leftArm.size / 11)
        haseebRightArmVbo = createVbo(parts.rightArm) to (parts.rightArm.size / 11)
        haseebLeftLegVbo = createVbo(parts.leftLeg) to (parts.leftLeg.size / 11)
        haseebRightLegVbo = createVbo(parts.rightLeg) to (parts.rightLeg.size / 11)
        val batVerts = HaseebCharacterMesh.buildGrannyBat()
        haseebBatVbo = createVbo(batVerts) to (batVerts.size / 11)
    }

    private fun drawVbo(vboId: Int, vertexCount: Int, model: FloatArray) {
        if (vboId == 0 || vertexCount == 0) return
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, model, 0)
        GLES20.glUniformMatrix4fv(shader.uModelLoc, 1, false, model, 0)
        GLES20.glUniformMatrix4fv(shader.uMvpLoc, 1, false, mvpMatrix, 0)

        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboId)
        val stride = 11 * 4
        GLES20.glEnableVertexAttribArray(shader.aPosLoc)
        GLES20.glVertexAttribPointer(shader.aPosLoc, 3, GLES20.GL_FLOAT, false, stride, 0)
        GLES20.glEnableVertexAttribArray(shader.aNormalLoc)
        GLES20.glVertexAttribPointer(shader.aNormalLoc, 3, GLES20.GL_FLOAT, false, stride, 12)
        GLES20.glEnableVertexAttribArray(shader.aUvLoc)
        GLES20.glVertexAttribPointer(shader.aUvLoc, 2, GLES20.GL_FLOAT, false, stride, 24)
        GLES20.glEnableVertexAttribArray(shader.aColorLoc)
        GLES20.glVertexAttribPointer(shader.aColorLoc, 3, GLES20.GL_FLOAT, false, stride, 32)
        GLES20.glDisableVertexAttribArray(shader.aAlphaLoc)
        GLES20.glVertexAttrib1f(shader.aAlphaLoc, 1.0f)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, vertexCount)
    }

    private fun createWhiteTexture(): Int {
        val texIds = IntArray(1)
        GLES20.glGenTextures(1, texIds, 0)
        if (texIds[0] == 0) return 0
        val buf = ByteBuffer.allocateDirect(4).put(byteArrayOf(-1, -1, -1, -1))
        buf.position(0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texIds[0])
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST)
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, 1, 1, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buf)
        return texIds[0]
    }

    private fun createVbo(data: FloatArray): Int {
        val buf = ByteBuffer.allocateDirect(data.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .put(data)
        buf.position(0)
        val ids = IntArray(1)
        GLES20.glGenBuffers(1, ids, 0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, ids[0])
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, data.size * 4, buf, GLES20.GL_STATIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        if (ids[0] != 0) allocatedVboIds.add(ids[0])
        return ids[0]
    }

    private fun releaseGlResources() {
        if (allocatedVboIds.isNotEmpty()) {
            GLES20.glDeleteBuffers(allocatedVboIds.size, allocatedVboIds.toIntArray(), 0)
            allocatedVboIds.clear()
        }
        if (allocatedTextureIds.isNotEmpty()) {
            GLES20.glDeleteTextures(allocatedTextureIds.size, allocatedTextureIds.toIntArray(), 0)
            allocatedTextureIds.clear()
        }
        if (::shader.isInitialized && shader.programId != 0) {
            GLES20.glDeleteProgram(shader.programId)
        }
        houseTextureId = 0
        haseebTextureId = 0
        whiteTextureId = 0
        backdropVbo = 0 to 0
        particleOctaVbo = 0 to 0
        lanternConeVbo = 0 to 0
    }
}
