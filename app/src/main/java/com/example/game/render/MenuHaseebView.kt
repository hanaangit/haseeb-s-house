package com.example.game.render

import android.content.Context
import android.graphics.PixelFormat
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.os.Handler
import android.os.Looper
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Live 3D OpenGL ES main-menu stage rendering Haseeb standing menacingly
 * in the dark manor hallway right in the center of the Title screen.
 * Uses direct hardware GLSurfaceView (no TextureView compositor blit) and
 * throttles cleanly to RENDERMODE_WHEN_DIRTY while covered by modal dialogs.
 */
class MenuHaseebGLSurfaceView(
    context: Context,
    onFirstFrameRendered: () -> Unit = {}
) : GLSurfaceView(context) {

    private val qualityProfile = DeviceQualityProfiler.detect(context)
    private val renderer: MenuHaseebRenderer
    private var pausedByModal = false
    private var surfaceReady = false
    private var nativeW = 0
    private var nativeH = 0
    private var appliedScale = -1f

    init {
        setEGLContextClientVersion(2)
        setEGLConfigChooser(SafeEglConfigChooser(preferRgb565 = qualityProfile.useRgb565Framebuffer))
        runCatching { holder.setFormat(PixelFormat.OPAQUE) }
        setZOrderOnTop(false)
        setZOrderMediaOverlay(false)
        preserveEGLContextOnPause = true
        renderer = MenuHaseebRenderer(context, qualityProfile, onFirstFrameRendered)
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    override fun surfaceCreated(holder: android.view.SurfaceHolder) {
        surfaceReady = true
        super.surfaceCreated(holder)
        post { applyScaleIfReady() }
    }

    override fun surfaceDestroyed(holder: android.view.SurfaceHolder) {
        surfaceReady = false
        super.surfaceDestroyed(holder)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0) {
            nativeW = w
            nativeH = h
            if (surfaceReady) {
                post { applyScaleIfReady() }
            }
        }
    }

    private fun applyScaleIfReady() {
        if (!surfaceReady || !isAttachedToWindow || nativeW <= 0 || nativeH <= 0) return
        val scale = qualityProfile.initialRenderScale.coerceIn(0.60f, 1.0f)
        if (abs(scale - appliedScale) <= 0.02f) return
        runCatching {
            if (scale >= 0.985f) {
                holder.setSizeFromLayout()
            } else {
                val tw = ((nativeW * scale).roundToInt().coerceAtLeast(320)) and 1.inv()
                val th = ((nativeH * scale).roundToInt().coerceAtLeast(180)) and 1.inv()
                holder.setFixedSize(tw, th)
            }
            appliedScale = scale
        }
    }

    fun setRenderPaused(paused: Boolean) {
        if (pausedByModal == paused) return
        pausedByModal = paused
        renderMode = if (paused) RENDERMODE_WHEN_DIRTY else RENDERMODE_CONTINUOUSLY
        if (paused) requestRender()
    }

    fun triggerHeadTwitch() {
        renderer.twitchBoost = 1.0f
        if (pausedByModal) requestRender()
    }
}

private class MenuHaseebRenderer(
    private val context: Context,
    private val qualityProfile: QualityProfile,
    private val onFirstFrameRendered: () -> Unit
) : GLSurfaceView.Renderer {

    private val firstFrameReported = AtomicBoolean(false)
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    var twitchBoost: Float = 0f

    private lateinit var shader: HouseShader

    private var houseTextureId = 0
    private var haseebTextureId = 0
    private var backdropVbo = 0 to 0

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

    private var lastTimeNs = System.nanoTime()
    private var animTimeSec = 0f

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        releaseGlResources()

        GLES20.glClearColor(0.038f, 0.032f, 0.038f, 1.0f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glCullFace(GLES20.GL_BACK)

        shader = HouseShader()
        houseTextureId = TextureAtlasBuilder.uploadHouseAtlasTexture(context, qualityProfile).also {
            if (it != 0) allocatedTextureIds.add(it)
        }
        haseebTextureId = TextureAtlasBuilder.uploadHaseebTexture(context, qualityProfile).also {
            if (it != 0) allocatedTextureIds.add(it)
        }

        uploadBackdropHallway()
        uploadHaseebMeshes()
        lastTimeNs = System.nanoTime()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        val aspect = width.toFloat() / maxOf(1, height).toFloat()
        Matrix.perspectiveM(projMatrix, 0, 44f, aspect, 0.1f, 30f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = ((now - lastTimeNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
        lastTimeNs = now
        animTimeSec = (animTimeSec + dt) % 3600f
        if (twitchBoost > 0f) {
            twitchBoost = (twitchBoost - dt * 1.4f).coerceAtLeast(0f)
        }

        GLES20.glClearColor(0.038f, 0.032f, 0.038f, 1.0f)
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
        GLES20.glUniform1f(shader.uUseBakedLightLoc, 0.0f)
        GLES20.glUniform1f(shader.uTimeLoc, animTimeSec)
        GLES20.glUniform1f(shader.uIsTerrainLoc, 0.0f)
        GLES20.glUniform1f(shader.uIsSkyLoc, 0.0f)
        GLES20.glUniform1f(shader.uEmissiveLoc, 0.0f)
        GLES20.glUniform1f(shader.uPickupGlowLoc, 0.0f)
        GLES20.glUniform1f(shader.uOutlineExtrudeLoc, 0.0f)
        GLES20.glUniform1f(shader.uIsWaterLoc, 0.0f)
        GLES20.glUniform1f(shader.uHighWaterLoc, 0.0f)
        GLES20.glUniform1i(shader.uActiveLightCountLoc, 0)

        GLES20.glEnableVertexAttribArray(shader.aPosLoc)
        GLES20.glEnableVertexAttribArray(shader.aNormalLoc)
        GLES20.glEnableVertexAttribArray(shader.aUvLoc)
        GLES20.glEnableVertexAttribArray(shader.aColorLoc)
        GLES20.glDisableVertexAttribArray(shader.aAlphaLoc)
        GLES20.glVertexAttrib1f(shader.aAlphaLoc, 1.0f)
        if (shader.aBakedLightLoc >= 0) {
            GLES20.glDisableVertexAttribArray(shader.aBakedLightLoc)
            GLES20.glVertexAttrib3f(shader.aBakedLightLoc, 0f, 0f, 0f)
        }

        // 1. Dark manor corridor & doorway behind Haseeb
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, houseTextureId)
        Matrix.setIdentityM(modelMatrix, 0)
        GLES20.glUniform3f(shader.uTintLoc, 0.88f, 0.84f, 0.86f)
        drawVbo(backdropVbo.first, backdropVbo.second, modelMatrix)

        // 2. Creepy 3D Haseeb NPC centered in the doorway facing the player
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, haseebTextureId)
        GLES20.glUniform3f(shader.uTintLoc, 1.12f, 1.06f, 1.04f)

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
        GLES20.glUniform3f(shader.uTintLoc, 1.12f, 1.06f, 1.04f)

        // Legs
        System.arraycopy(modelMatrix, 0, subMatrix, 0, 16)
        Matrix.translateM(subMatrix, 0, -0.10f, 0.78f, 0f)
        Matrix.rotateM(subMatrix, 0, -2f, 0f, 0f, 1f)
        drawVbo(haseebLeftLegVbo.first, haseebLeftLegVbo.second, subMatrix)

        System.arraycopy(modelMatrix, 0, subMatrix, 0, 16)
        Matrix.translateM(subMatrix, 0, 0.10f, 0.78f, 0f)
        Matrix.rotateM(subMatrix, 0, 2f, 0f, 0f, 1f)
        drawVbo(haseebRightLegVbo.first, haseebRightLegVbo.second, subMatrix)

        if (firstFrameReported.compareAndSet(false, true)) {
            mainHandler.post { onFirstFrameRendered() }
        }
    }

    private fun uploadBackdropHallway() {
        val b = LowPolyMeshBuilder()
        // Aged oak floorboards beneath Haseeb
        b.addBox(-4.2f, -0.10f, 2.4f, 4.2f, 0.0f, 8.2f, 0.90f, 0.85f, 0.82f, TextureAtlasBuilder.TILE_OAK_FLOOR)
        // Crimson runner carpet leading toward Haseeb
        b.addBox(-0.62f, 0.002f, 3.6f, 0.62f, 0.015f, 8.0f, 0.88f, 0.72f, 0.72f, TextureAtlasBuilder.TILE_RUG_RED)
        // Rear hallway wall & doorway surround behind Haseeb
        b.addBox(-4.2f, 0.0f, 2.6f, -0.78f, 3.1f, 2.85f, 0.82f, 0.78f, 0.74f, TextureAtlasBuilder.TILE_WALLPAPER)
        b.addBox(0.78f, 0.0f, 2.6f, 4.2f, 3.1f, 2.85f, 0.82f, 0.78f, 0.74f, TextureAtlasBuilder.TILE_WALLPAPER)
        b.addBox(-0.78f, 2.26f, 2.6f, 0.78f, 3.1f, 2.85f, 0.82f, 0.78f, 0.74f, TextureAtlasBuilder.TILE_WALLPAPER)
        b.addBox(-0.78f, 0.0f, 2.2f, 0.78f, 2.28f, 2.4f, 0.35f, 0.32f, 0.35f, TextureAtlasBuilder.TILE_BASEMENT_STONE)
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
        GLES20.glVertexAttribPointer(shader.aPosLoc, 3, GLES20.GL_FLOAT, false, stride, 0)
        GLES20.glVertexAttribPointer(shader.aNormalLoc, 3, GLES20.GL_FLOAT, false, stride, 12)
        GLES20.glVertexAttribPointer(shader.aUvLoc, 2, GLES20.GL_FLOAT, false, stride, 24)
        GLES20.glVertexAttribPointer(shader.aColorLoc, 3, GLES20.GL_FLOAT, false, stride, 32)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, vertexCount)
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
        backdropVbo = 0 to 0
    }
}
