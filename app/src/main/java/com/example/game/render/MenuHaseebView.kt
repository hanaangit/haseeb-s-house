package com.example.game.render

import android.content.Context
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
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Ultra-fast dedicated ES 2.0 shader for the live 3D main menu.
 * Replaces the full multi-light HouseShader to hold a locked 60 fps on every device
 * while keeping the cold-teal haunted corridor, flashlight cone, lamp flicker, and fog mood.
 */
private class MenuFastShader {
    val programId: Int
    val aPosLoc: Int
    val aNormalLoc: Int
    val aUvLoc: Int
    val aColorLoc: Int
    val uMvpLoc: Int
    val uModelLoc: Int
    val uTextureLoc: Int
    val uTintLoc: Int
    val uEmissiveLoc: Int
    val uCameraPosLoc: Int
    val uFlashDirLoc: Int
    val uFogColorLoc: Int
    val uLampPosLoc: Int
    val uLampIntensityLoc: Int

    init {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER)
        programId = GLES20.glCreateProgram().also { prog ->
            GLES20.glAttachShader(prog, vs)
            GLES20.glAttachShader(prog, fs)
            GLES20.glLinkProgram(prog)
            GLES20.glDeleteShader(vs)
            GLES20.glDeleteShader(fs)
        }
        aPosLoc = GLES20.glGetAttribLocation(programId, "aPos")
        aNormalLoc = GLES20.glGetAttribLocation(programId, "aNormal")
        aUvLoc = GLES20.glGetAttribLocation(programId, "aUv")
        aColorLoc = GLES20.glGetAttribLocation(programId, "aColor")
        uMvpLoc = GLES20.glGetUniformLocation(programId, "uMvp")
        uModelLoc = GLES20.glGetUniformLocation(programId, "uModel")
        uTextureLoc = GLES20.glGetUniformLocation(programId, "uTexture")
        uTintLoc = GLES20.glGetUniformLocation(programId, "uTint")
        uEmissiveLoc = GLES20.glGetUniformLocation(programId, "uEmissive")
        uCameraPosLoc = GLES20.glGetUniformLocation(programId, "uCameraPos")
        uFlashDirLoc = GLES20.glGetUniformLocation(programId, "uFlashDir")
        uFogColorLoc = GLES20.glGetUniformLocation(programId, "uFogColor")
        uLampPosLoc = GLES20.glGetUniformLocation(programId, "uLampPos")
        uLampIntensityLoc = GLES20.glGetUniformLocation(programId, "uLampIntensity")
    }

    private fun compileShader(type: Int, src: String): Int {
        val id = GLES20.glCreateShader(type)
        GLES20.glShaderSource(id, src)
        GLES20.glCompileShader(id)
        return id
    }

    private companion object {
        const val VERTEX_SHADER = """
            attribute vec3 aPos;
            attribute vec3 aNormal;
            attribute vec2 aUv;
            attribute vec3 aColor;

            uniform mat4 uMvp;
            uniform mat4 uModel;

            varying vec3 vWorldPos;
            varying vec3 vNormal;
            varying vec2 vUv;
            varying vec3 vColor;

            void main() {
                vec4 worldPos = uModel * vec4(aPos, 1.0);
                vWorldPos = worldPos.xyz;
                vNormal = mat3(uModel) * aNormal;
                vUv = aUv;
                vColor = aColor;
                gl_Position = uMvp * vec4(aPos, 1.0);
            }
        """

        const val FRAGMENT_SHADER = """
            precision mediump float;

            uniform sampler2D uTexture;
            uniform vec3 uTint;
            uniform float uEmissive;
            uniform vec3 uCameraPos;
            uniform vec3 uFlashDir;
            uniform vec3 uFogColor;
            uniform vec3 uLampPos;
            uniform float uLampIntensity;

            varying vec3 vWorldPos;
            varying vec3 vNormal;
            varying vec2 vUv;
            varying vec3 vColor;

            void main() {
                vec3 tex = texture2D(uTexture, vUv).rgb;
                vec3 albedo = tex * vColor * uTint;

                vec3 n = normalize(vNormal);

                // Overhead swinging cold-teal corridor lamp
                vec3 toLamp = uLampPos - vWorldPos;
                float lampDistSq = dot(toLamp, toLamp);
                float lampDist = sqrt(lampDistSq + 0.001);
                vec3 lDir = toLamp / lampDist;
                float lampNdotL = max(dot(n, lDir), 0.14);
                float lampAtten = uLampIntensity / (1.0 + lampDistSq * 0.22);

                // Soft camera-mounted flashlight key on Haseeb and doorframe
                vec3 toCam = uCameraPos - vWorldPos;
                float camDistSq = dot(toCam, toCam);
                float camDist = sqrt(camDistSq + 0.001);
                vec3 cDir = toCam / camDist;
                float coneDot = dot(-cDir, uFlashDir);
                float spot = clamp((coneDot - 0.72) * 3.8, 0.0, 1.0);
                float camNdotL = max(dot(n, cDir), 0.0);
                float camAtten = spot * camNdotL / (1.0 + camDistSq * 0.085);

                vec3 lighting = vec3(0.08, 0.14, 0.15)
                    + vec3(0.56, 0.90, 0.86) * (lampNdotL * lampAtten * 0.95)
                    + vec3(0.86, 0.96, 0.94) * (camAtten * 1.15);

                vec3 lit = albedo * lighting + albedo * uEmissive;

                // Cheap linear depth fog matching the cold-teal void backdrop
                float fog = clamp((camDist - 2.4) * 0.135, 0.0, 0.88);
                gl_FragColor = vec4(mix(lit, uFogColor, fog), 1.0);
            }
        """
    }
}

/**
 * Live 3D OpenGL ES main-menu stage rendering Haseeb standing menacingly
 * in a cold teal-lit, flickering haunted manor hallway with multi-stage horror idle
 * animations, bat taps, lunges, head snaps, swinging ceiling lamp, and dangling wires.
 */
class MenuHaseebGLSurfaceView(
    context: Context,
    onFirstFrameRendered: () -> Unit = {}
) : GLTextureView(context) {

    private val renderer: MenuHaseebRenderer

    init {
        setEGLContextClientVersion(2)
        // Opaque RGBX config avoids unnecessary alpha-buffer bandwidth & blending cost
        setEGLConfigChooser(8, 8, 8, 0, 16, 0)
        preserveEGLContextOnPause = true
        renderer = MenuHaseebRenderer(context, onFirstFrameRendered)
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    fun triggerHeadTwitch() {
        renderer.triggerScareReaction()
    }
}

private class MenuHaseebRenderer(
    private val context: Context,
    private val onFirstFrameRendered: () -> Unit
) : GLSurfaceView.Renderer {

    private val firstFrameReported = AtomicBoolean(false)
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var scareBoost: Float = 0f

    @Volatile
    private var scareSeed: Float = 0f

    fun triggerScareReaction() {
        scareBoost = 1.0f
        scareSeed = (animTimeSec * 13.7f) % 100f
    }

    private lateinit var shader: MenuFastShader

    private var houseTextureId = 0
    private var haseebTextureId = 0
    private var backdropVbo = 0 to 0
    private var lampFixtureVbo = 0 to 0
    private var lampBulbVbo = 0 to 0
    private var grimeDetailVbo = 0 to 0

    private var haseebHeadVbo = 0 to 0
    private var haseebTorsoVbo = 0 to 0
    private var haseebLeftArmVbo = 0 to 0
    private var haseebRightArmVbo = 0 to 0
    private var haseebLeftLegVbo = 0 to 0
    private var haseebRightLegVbo = 0 to 0
    private var haseebBatVbo = 0 to 0

    private val allocatedVboIds = ArrayList<Int>(20)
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

        GLES20.glClearColor(0.012f, 0.026f, 0.028f, 1.0f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glCullFace(GLES20.GL_BACK)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glDisable(GLES20.GL_DITHER)

        shader = MenuFastShader()
        houseTextureId = TextureAtlasBuilder.uploadHouseAtlasTexture(context).also {
            if (it != 0) allocatedTextureIds.add(it)
        }
        haseebTextureId = TextureAtlasBuilder.uploadHaseebTexture(context).also {
            if (it != 0) allocatedTextureIds.add(it)
        }

        uploadBackdropHallway()
        uploadLampAndGrimeDetails()
        uploadHaseebMeshes()
        lastTimeNs = System.nanoTime()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        val aspect = width.toFloat() / maxOf(1, height).toFloat()
        Matrix.perspectiveM(projMatrix, 0, 44f, aspect, 0.1f, 30f)
    }

    private fun smoothPulse(phase: Float, start: Float, peak: Float, end: Float): Float {
        if (phase <= start || phase >= end) return 0f
        return if (phase < peak) {
            val t = (phase - start) / (peak - start).coerceAtLeast(0.001f)
            t * t * (3f - 2f * t)
        } else {
            val t = (end - phase) / (end - peak).coerceAtLeast(0.001f)
            t * t * (3f - 2f * t)
        }
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = ((now - lastTimeNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
        lastTimeNs = now
        animTimeSec = (animTimeSec + dt) % 3600f
        if (scareBoost > 0f) {
            scareBoost = (scareBoost - dt * 0.92f).coerceAtLeast(0f)
        }

        val t = animTimeSec

        // Realistic haunted fluorescent/lantern flicker with occasional sudden brownout dips
        val outagePhase = t % 7.4f
        val brownout = when {
            outagePhase in 6.55f..6.63f -> 0.24f
            outagePhase in 6.69f..6.79f -> 0.16f
            outagePhase in 6.84f..6.89f -> 0.42f
            outagePhase in 2.80f..2.86f -> 0.58f
            else -> 1.0f
        }
        val scareStrobe = if (scareBoost > 0.25f) {
            0.55f + 0.45f * sin(t * 48f + scareSeed)
        } else 1.0f
        val lampFlicker = (0.88f + 0.12f * sin(t * 5.2f) * cos(t * 2.3f)) * brownout * scareStrobe

        val fogR = 0.012f * lampFlicker
        val fogG = 0.028f * lampFlicker
        val fogB = 0.030f * lampFlicker
        GLES20.glClearColor(fogR, fogG, fogB, 1.0f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        GLES20.glUseProgram(shader.programId)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glUniform1i(shader.uTextureLoc, 0)

        // Enable vertex attrib arrays once per frame instead of toggling per draw call
        GLES20.glEnableVertexAttribArray(shader.aPosLoc)
        GLES20.glEnableVertexAttribArray(shader.aNormalLoc)
        GLES20.glEnableVertexAttribArray(shader.aUvLoc)
        GLES20.glEnableVertexAttribArray(shader.aColorLoc)

        // Subtle uneasy handheld camera sway + micro-jolt on scare lunge & lamp brownout
        val scareShake = scareBoost * scareBoost * 0.038f
        val camSwayX = sin(t * 0.39f) * 0.048f + sin(t * 37f) * scareShake
        val camSwayY = sin(t * 0.82f) * 0.019f + cos(t * 29f) * scareShake * 0.65f
        val camPushZ = 7.72f - 0.14f * (0.5f + 0.5f * sin(t * 0.23f)) - scareBoost * 0.18f
        val eyeX = camSwayX
        val eyeY = 1.24f + camSwayY
        val eyeZ = camPushZ

        // Spotlight drifts slightly with the swinging overhead fixture
        val lampSwingDeg = sin(t * 1.15f) * 6.5f + sin(t * 2.35f) * 1.8f + scareBoost * sin(t * 11f) * 5.0f
        val lampSwingRad = Math.toRadians(lampSwingDeg.toDouble())
        val lampPosX = (sin(lampSwingRad) * 0.60).toFloat()
        val lampPosY = (2.86 - cos(lampSwingRad) * 0.60).toFloat()

        val lookX = sin(t * 0.68f) * 0.07f + lampSwingDeg * 0.015f
        val lookY = 1.10f + sin(t * 0.51f) * 0.035f
        val lookZ = 4.80f

        Matrix.setLookAtM(viewMatrix, 0, eyeX, eyeY, eyeZ, lookX, lookY, lookZ, 0f, 1f, 0f)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        val dx = lookX - eyeX
        val dy = lookY - eyeY
        val dz = lookZ - eyeZ
        val dirLen = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.001f)

        GLES20.glUniform3f(shader.uCameraPosLoc, eyeX, eyeY, eyeZ)
        GLES20.glUniform3f(shader.uFlashDirLoc, dx / dirLen, dy / dirLen, dz / dirLen)
        GLES20.glUniform3f(shader.uFogColorLoc, fogR, fogG, fogB)
        GLES20.glUniform3f(shader.uLampPosLoc, lampPosX, lampPosY, 5.20f)
        GLES20.glUniform1f(shader.uLampIntensityLoc, 1.45f * lampFlicker)
        GLES20.glUniform1f(shader.uEmissiveLoc, 0.0f)

        // 1. Grungy cold teal-tinted dark manor corridor & doorway behind Haseeb
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, houseTextureId)
        Matrix.setIdentityM(modelMatrix, 0)
        GLES20.glUniform3f(
            shader.uTintLoc,
            0.52f * lampFlicker + 0.08f,
            0.80f * lampFlicker + 0.12f,
            0.78f * lampFlicker + 0.13f
        )
        drawVbo(backdropVbo.first, backdropVbo.second, modelMatrix)

        // Extra hanging wires, broken timber trim, baseboards & weathered crate silhouettes
        GLES20.glUniform3f(
            shader.uTintLoc,
            0.38f * lampFlicker + 0.06f,
            0.58f * lampFlicker + 0.09f,
            0.58f * lampFlicker + 0.09f
        )
        drawVbo(grimeDetailVbo.first, grimeDetailVbo.second, modelMatrix)

        // Swinging ceiling lamp cord & metal shade
        Matrix.setIdentityM(subMatrix, 0)
        Matrix.translateM(subMatrix, 0, 0f, 2.86f, 5.20f)
        Matrix.rotateM(subMatrix, 0, lampSwingDeg, 0f, 0f, 1f)
        Matrix.translateM(subMatrix, 0, 0f, -2.86f, -5.20f)
        GLES20.glUniform3f(shader.uTintLoc, 0.60f * lampFlicker, 0.74f * lampFlicker, 0.72f * lampFlicker)
        drawVbo(lampFixtureVbo.first, lampFixtureVbo.second, subMatrix)

        // Glowing emissive bulb swaying in the ceiling shade (cold sickly green-cyan halogen glow)
        GLES20.glUniform1f(shader.uEmissiveLoc, 0.95f * lampFlicker)
        GLES20.glUniform3f(shader.uTintLoc, 0.74f, 0.96f, 0.90f)
        drawVbo(lampBulbVbo.first, lampBulbVbo.second, subMatrix)
        GLES20.glUniform1f(shader.uEmissiveLoc, 0.0f)

        // 2. Heavily animated creepy 3D Haseeb NPC centered in the doorway
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, haseebTextureId)
        val redFlush = scareBoost * 0.24f
        GLES20.glUniform3f(
            shader.uTintLoc,
            (0.95f + redFlush) * (0.48f + 0.52f * lampFlicker),
            (0.98f - redFlush * 0.5f) * (0.50f + 0.50f * lampFlicker),
            (0.95f - redFlush * 0.5f) * (0.50f + 0.50f * lampFlicker)
        )

        // Heavy asymmetric stalker breathing (deep inhale, eerie pause, sharp exhale)
        val rawBreath = sin(t * 1.95f)
        val breath = rawBreath + 0.25f * sin(t * 3.90f - 0.7f)
        val idleBob = abs(rawBreath) * 0.018f

        // Multi-phase stalker choreography loop (16s seamless cycle)
        val cycle = t % 16.0f
        val stalkForward = smoothPulse(cycle, 3.2f, 6.4f, 10.6f) * 0.42f
        val headLockWindow = smoothPulse(cycle, 4.0f, 5.2f, 8.2f)
        val batHeftWindow = smoothPulse(cycle, 8.6f, 10.6f, 13.6f)
        val beckonWindow = smoothPulse(cycle, 11.4f, 12.8f, 15.0f)
        val snapWindow = smoothPulse(cycle, 2.0f, 2.25f, 2.95f) + smoothPulse(cycle, 13.5f, 13.72f, 14.3f)

        // Periodic sudden horror neck spasm + instant tap lunge
        val twitchCycle = t % 4.3f
        val autoTwitch = if (twitchCycle > 3.75f) {
            sin((twitchCycle - 3.75f) * 32f) * 16f
        } else 0f
        val tapTwitch = if (scareBoost > 0.01f) {
            sin(t * 44f + scareSeed) * 24f * scareBoost
        } else 0f

        // Weight shift left-right across both legs so his stance breathes organically
        val weightShift = sin(t * 0.62f)
        val bodyShiftX = weightShift * 0.085f
        val bodyZ = 4.85f + stalkForward + scareBoost * 0.38f
        val bodyYaw = sin(t * 0.44f) * 8.5f + weightShift * 4.5f - headLockWindow * 6.0f + scareBoost * sin(t * 14f) * 6f

        val creepyHunch = 10.0f + breath * 3.2f + stalkForward * 18.0f + scareBoost * 11.0f
        val torsoRoll = -weightShift * 3.6f + autoTwitch * 0.14f + tapTwitch * 0.16f

        val baseHeadScan = sin(t * 0.58f) * 16.0f * (1f - headLockWindow * 0.85f)
        val headYaw = baseHeadScan + autoTwitch * 0.48f + tapTwitch * 0.58f - bodyYaw * 0.45f * headLockWindow
        val headTiltRoll = 9.0f + sin(t * 0.72f) * 6.0f + snapWindow * 16.0f + autoTwitch + tapTwitch * 0.95f
        val headPitch = 7.0f + sin(t * 1.1f) * 3.5f - stalkForward * 14.0f - scareBoost * 8.0f

        // Root transform
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, bodyShiftX, idleBob, bodyZ)
        Matrix.rotateM(modelMatrix, 0, bodyYaw, 0f, 1f, 0f)

        // Torso
        System.arraycopy(modelMatrix, 0, subMatrix, 0, 16)
        Matrix.translateM(subMatrix, 0, 0f, 0.78f, 0f)
        Matrix.rotateM(subMatrix, 0, creepyHunch, 1f, 0f, 0f)
        Matrix.rotateM(subMatrix, 0, torsoRoll, 0f, 0f, 1f)
        drawVbo(haseebTorsoVbo.first, haseebTorsoVbo.second, subMatrix)

        // Head
        val headOffsetZ = 0.055f + creepyHunch * 0.0085f
        val headOffsetX = -torsoRoll * 0.006f
        System.arraycopy(modelMatrix, 0, subMatrix, 0, 16)
        Matrix.translateM(subMatrix, 0, headOffsetX, 1.44f + breath * 0.012f, headOffsetZ)
        Matrix.rotateM(subMatrix, 0, headYaw, 0f, 1f, 0f)
        Matrix.rotateM(subMatrix, 0, headTiltRoll, 0f, 0f, 1f)
        Matrix.rotateM(subMatrix, 0, headPitch, 1f, 0f, 0f)
        drawVbo(haseebHeadVbo.first, haseebHeadVbo.second, subMatrix)

        // Left Arm
        System.arraycopy(modelMatrix, 0, subMatrix, 0, 16)
        Matrix.translateM(subMatrix, 0, -0.25f, 1.38f + breath * 0.010f, headOffsetZ)
        val leftPitch = -22f + breath * 5.0f - beckonWindow * 38f - scareBoost * 34f
        val leftRoll = -6f - beckonWindow * 12f + autoTwitch * 0.25f + tapTwitch * 0.35f
        Matrix.rotateM(subMatrix, 0, leftPitch, 1f, 0f, 0f)
        Matrix.rotateM(subMatrix, 0, leftRoll, 0f, 0f, 1f)
        drawVbo(haseebLeftArmVbo.first, haseebLeftArmVbo.second, subMatrix)

        // Right Arm + Baseball Bat
        val batTapOsc = abs(sin(t * 2.8f)) * 9.0f * (1f - batHeftWindow)
        val rightPitch = -30f - breath * 4.5f - batTapOsc - batHeftWindow * 52f - scareBoost * 68f
        val rightRoll = 7f + batHeftWindow * 14f + sin(t * 1.4f) * 3.0f + tapTwitch * 0.30f
        System.arraycopy(modelMatrix, 0, subMatrix, 0, 16)
        Matrix.translateM(subMatrix, 0, 0.25f, 1.38f + breath * 0.010f, headOffsetZ)
        Matrix.rotateM(subMatrix, 0, rightPitch, 1f, 0f, 0f)
        Matrix.rotateM(subMatrix, 0, rightRoll, 0f, 0f, 1f)
        drawVbo(haseebRightArmVbo.first, haseebRightArmVbo.second, subMatrix)

        // Baseball Bat
        Matrix.translateM(subMatrix, 0, 0f, -0.58f, 0.018f)
        Matrix.rotateM(subMatrix, 0, 72f + batTapOsc * 1.4f + batHeftWindow * 22f + scareBoost * 20f, 1f, 0f, 0f)
        Matrix.rotateM(subMatrix, 0, 10f - batHeftWindow * 14f, 0f, 0f, 1f)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, houseTextureId)
        GLES20.glUniform3f(
            shader.uTintLoc,
            0.84f * (0.48f + 0.52f * lampFlicker),
            0.88f * (0.48f + 0.52f * lampFlicker),
            0.82f * (0.48f + 0.52f * lampFlicker)
        )
        drawVbo(haseebBatVbo.first, haseebBatVbo.second, subMatrix)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, haseebTextureId)

        // Articulated legs
        val leftLegPitch = -stalkForward * 16f - weightShift * 5.0f - scareBoost * 10f
        val rightLegPitch = stalkForward * 10f + weightShift * 5.0f + scareBoost * 8f

        System.arraycopy(modelMatrix, 0, subMatrix, 0, 16)
        Matrix.translateM(subMatrix, 0, -0.105f, 0.78f, stalkForward * 0.14f)
        Matrix.rotateM(subMatrix, 0, leftLegPitch, 1f, 0f, 0f)
        Matrix.rotateM(subMatrix, 0, -2.5f - weightShift * 1.6f, 0f, 0f, 1f)
        drawVbo(haseebLeftLegVbo.first, haseebLeftLegVbo.second, subMatrix)

        System.arraycopy(modelMatrix, 0, subMatrix, 0, 16)
        Matrix.translateM(subMatrix, 0, 0.105f, 0.78f, -stalkForward * 0.10f)
        Matrix.rotateM(subMatrix, 0, rightLegPitch, 1f, 0f, 0f)
        Matrix.rotateM(subMatrix, 0, 2.5f - weightShift * 1.6f, 0f, 0f, 1f)
        drawVbo(haseebRightLegVbo.first, haseebRightLegVbo.second, subMatrix)

        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)

        if (firstFrameReported.compareAndSet(false, true)) {
            mainHandler.post { onFirstFrameRendered() }
        }
    }

    private fun uploadBackdropHallway() {
        val b = LowPolyMeshBuilder()
        b.addBox(-4.4f, -0.10f, 2.2f, 4.4f, 0.0f, 8.4f, 0.88f, 0.88f, 0.86f, TextureAtlasBuilder.TILE_OAK_FLOOR)
        b.addBox(-0.62f, 0.002f, 3.6f, 0.62f, 0.015f, 8.0f, 0.52f, 0.42f, 0.42f, TextureAtlasBuilder.TILE_RUG_RED)
        b.addBox(-4.4f, 0.0f, 2.6f, -0.78f, 3.1f, 2.85f, 0.82f, 0.82f, 0.80f, TextureAtlasBuilder.TILE_WALLPAPER)
        b.addBox(0.78f, 0.0f, 2.6f, 4.4f, 3.1f, 2.85f, 0.82f, 0.82f, 0.80f, TextureAtlasBuilder.TILE_WALLPAPER)
        b.addBox(-0.78f, 2.26f, 2.6f, 0.78f, 3.1f, 2.85f, 0.82f, 0.82f, 0.80f, TextureAtlasBuilder.TILE_WALLPAPER)
        b.addBox(-0.78f, 0.0f, 2.1f, 0.78f, 2.28f, 2.35f, 0.24f, 0.28f, 0.28f, TextureAtlasBuilder.TILE_BASEMENT_STONE)
        b.addBox(-0.85f, 0.0f, 2.74f, -0.72f, 2.30f, 2.95f, 0.78f, 0.72f, 0.66f, TextureAtlasBuilder.TILE_MAHOGANY)
        b.addBox(0.72f, 0.0f, 2.74f, 0.85f, 2.30f, 2.95f, 0.78f, 0.72f, 0.66f, TextureAtlasBuilder.TILE_MAHOGANY)
        b.addBox(-0.88f, 2.24f, 2.74f, 0.88f, 2.37f, 2.98f, 0.78f, 0.72f, 0.66f, TextureAtlasBuilder.TILE_MAHOGANY)
        b.addBox(-4.4f, 0.0f, 2.8f, -3.9f, 3.1f, 8.4f, 0.72f, 0.74f, 0.72f, TextureAtlasBuilder.TILE_WALLPAPER)
        b.addBox(3.9f, 0.0f, 2.8f, 4.4f, 3.1f, 8.4f, 0.72f, 0.74f, 0.72f, TextureAtlasBuilder.TILE_WALLPAPER)
        b.addBox(-4.4f, 2.85f, 2.2f, 4.4f, 3.1f, 8.4f, 0.72f, 0.76f, 0.74f, TextureAtlasBuilder.TILE_CEILING)

        val arr = b.toFloatArray()
        backdropVbo = createVbo(arr) to (arr.size / 11)
    }

    private fun uploadLampAndGrimeDetails() {
        val fixture = LowPolyMeshBuilder()
        fixture.addCylinder(0f, 2.38f, 5.20f, 0.014f, 0.50f, 6, 0.34f, 0.34f, 0.36f, TextureAtlasBuilder.TILE_METAL)
        fixture.addTaperedCylinder(0f, 2.33f, 5.20f, 0.22f, 0.06f, 0.13f, 10, 0.30f, 0.32f, 0.32f, TextureAtlasBuilder.TILE_METAL)
        val fArr = fixture.toFloatArray()
        lampFixtureVbo = createVbo(fArr) to (fArr.size / 11)

        val bulb = LowPolyMeshBuilder()
        bulb.addRoundedDome(0f, 2.26f, 5.20f, 0.088f, 0.095f, 0.088f, 2, 8, 1.0f, 1.0f, 1.0f, TextureAtlasBuilder.TILE_LAMP_GLOW)
        val bArr = bulb.toFloatArray()
        lampBulbVbo = createVbo(bArr) to (bArr.size / 11)

        val grime = LowPolyMeshBuilder()
        val hangingWires = listOf(
            Triple(-1.55f, 2.32f, 4.10f),
            Triple(-1.12f, 2.48f, 4.45f),
            Triple(-0.68f, 2.52f, 3.60f),
            Triple(0.76f, 2.44f, 3.85f),
            Triple(1.25f, 2.28f, 4.55f),
            Triple(1.62f, 2.40f, 4.05f),
            Triple(-0.34f, 2.56f, 5.55f),
            Triple(0.42f, 2.50f, 5.45f)
        )
        for ((wx, bottomY, wz) in hangingWires) {
            grime.addCylinder(wx, bottomY, wz, 0.008f, 2.86f - bottomY, 4, 0.32f, 0.34f, 0.34f, TextureAtlasBuilder.TILE_METAL)
        }
        grime.addBox(-3.9f, 2.74f, 3.05f, 3.9f, 2.81f, 3.13f, 0.38f, 0.42f, 0.42f, TextureAtlasBuilder.TILE_METAL)
        grime.addBox(-3.9f, 2.66f, 3.22f, 3.9f, 2.71f, 3.28f, 0.30f, 0.34f, 0.34f, TextureAtlasBuilder.TILE_METAL)
        for (i in 0..7) {
            val rx = 1.48f + i * 0.11f
            grime.addBox(rx, 0.08f, 2.86f, rx + 0.055f, 1.02f, 3.04f, 0.42f, 0.46f, 0.46f, TextureAtlasBuilder.TILE_METAL)
        }
        grime.addBox(1.44f, 0.16f, 2.89f, 2.34f, 0.23f, 3.00f, 0.32f, 0.36f, 0.36f, TextureAtlasBuilder.TILE_METAL)
        grime.addBox(1.44f, 0.88f, 2.89f, 2.34f, 0.95f, 3.00f, 0.32f, 0.36f, 0.36f, TextureAtlasBuilder.TILE_METAL)
        grime.addBox(-4.2f, 0.0f, 2.85f, -0.84f, 0.14f, 2.91f, 0.36f, 0.32f, 0.30f, TextureAtlasBuilder.TILE_MAHOGANY)
        grime.addBox(0.84f, 0.0f, 2.85f, 4.2f, 0.14f, 2.91f, 0.36f, 0.32f, 0.30f, TextureAtlasBuilder.TILE_MAHOGANY)
        grime.addBox(-2.85f, 0.0f, 2.88f, -1.65f, 0.92f, 3.55f, 0.38f, 0.34f, 0.30f, TextureAtlasBuilder.TILE_MAHOGANY)
        grime.addBox(-2.88f, 0.91f, 2.86f, -1.62f, 0.98f, 3.59f, 0.44f, 0.38f, 0.34f, TextureAtlasBuilder.TILE_MAHOGANY)
        for (wx in listOf(-2.05f, 1.85f)) {
            grime.addBox(wx - 0.56f, 1.56f, 2.84f, wx + 0.56f, 2.24f, 2.92f, 0.14f, 0.22f, 0.24f, TextureAtlasBuilder.TILE_BASEMENT_STONE)
            grime.addBox(wx - 0.58f, 1.54f, 2.90f, wx + 0.58f, 1.60f, 2.96f, 0.34f, 0.36f, 0.36f, TextureAtlasBuilder.TILE_METAL)
            grime.addBox(wx - 0.58f, 2.18f, 2.90f, wx + 0.58f, 2.24f, 2.96f, 0.34f, 0.36f, 0.36f, TextureAtlasBuilder.TILE_METAL)
            grime.addBox(wx - 0.02f, 1.56f, 2.91f, wx + 0.02f, 2.22f, 2.95f, 0.32f, 0.34f, 0.34f, TextureAtlasBuilder.TILE_METAL)
            grime.addBox(wx - 0.56f, 1.88f, 2.91f, wx + 0.56f, 1.92f, 2.95f, 0.32f, 0.34f, 0.34f, TextureAtlasBuilder.TILE_METAL)
        }

        val gArr = grime.toFloatArray()
        grimeDetailVbo = createVbo(gArr) to (gArr.size / 11)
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
        val stride = 44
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
        lampFixtureVbo = 0 to 0
        lampBulbVbo = 0 to 0
        grimeDetailVbo = 0 to 0
    }
}
