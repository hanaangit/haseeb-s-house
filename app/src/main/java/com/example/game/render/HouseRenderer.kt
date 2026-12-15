package com.example.game.render

import android.content.Context
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.game.hooks.HaseebAiState
import com.example.game.hooks.HaseebSnapshot
import com.example.game.model.DoorEntity
import com.example.game.model.DoorLockType
import com.example.game.model.FxParticleKind
import com.example.game.model.ItemType
import com.example.game.model.PlayerMode
import com.example.game.model.Vec3
import com.example.game.model.physicsSpec
import com.example.game.world.HouseEngine
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

import android.os.Handler
import android.os.Looper
import java.util.concurrent.atomic.AtomicBoolean

class HouseRenderer(
    private val context: Context,
    private val engine: HouseEngine,
    private val onTickFrame: (Float) -> Unit,
    private val onFirstFrameRendered: () -> Unit = {}
) : GLSurfaceView.Renderer {

    private val firstFrameReported = AtomicBoolean(false)
    private val mainHandler = Handler(Looper.getMainLooper())

    private data class StaticBatchVbo(
        val materialId: Int,
        val vboId: Int,
        val vertexCount: Int
    )

    private lateinit var shader: HouseShader

    private var houseAtlasTextureId = 0
    private var haseebTextureId = 0
    private var materialTextures: Map<Int, Int> = emptyMap()

    private val staticBatchVbos = ArrayList<StaticBatchVbo>(24)
    private val blendBatchVbos = ArrayList<StaticBatchVbo>(8)

    // 0..1 cornered box meshes (for plank / bolt bar / sculpted doors)
    private var unitBoxVertexCount = 0
    private var doorPanelBoxVboId = 0
    private var mahoganyBoxVboId = 0
    private var solidBoxVboId = 0
    private var sculptedWoodDoorVbo = 0 to 0
    private var sculptedIronGateVbo = 0 to 0
    private var sculptedSafeDoorVbo = 0 to 0
    private var leverHandleVbo = 0 to 0

    // -0.5..0.5 centered unit box mesh (for multi-part sculpted drawers)
    private var centeredBoxVboId = 0
    private var centeredBoxVertexCount = 0

    // Rounded non-blocky prop & hardware VBOs
    private var unitKnobVbo = 0 to 0
    private var vaseVbo = 0 to 0
    private var kettleVbo = 0 to 0
    private var radioVbo = 0 to 0
    private var hammerPropVbo = 0 to 0
    private var padlockVbo = 0 to 0
    private var bearTrapOpenVbo = 0 to 0
    private var bearTrapClosedVbo = 0 to 0
    private var wellBucketVbo = 0 to 0
    private var wellWindlassVbo = 0 to 0
    private var breakerBodyVbo = 0 to 0
    private var breakerSwitchVbo = 0 to 0
    private var statusBulbVbo = 0 to 0
    private var keypadUnitVbo = 0 to 0
    private var wireIntactVbo = 0 to 0
    private var wireCutVbo = 0 to 0
    private var switchPlateVbo = 0 to 0
    private var switchRockerVbo = 0 to 0
    private var footprintQuadVbo = 0 to 0
    private var particleOctaVbo = 0 to 0
    private var volumetricConeVbo = 0 to 0

    private val itemVbos = HashMap<ItemType, Pair<Int, Int>>()

    // Haseeb articulated part VBOs (upper arms + forearms + thighs + shins)
    private var haseebHeadVbo = 0 to 0
    private var haseebTorsoVbo = 0 to 0
    private var haseebLeftUpperArmVbo = 0 to 0
    private var haseebLeftForearmVbo = 0 to 0
    private var haseebRightUpperArmVbo = 0 to 0
    private var haseebRightForearmVbo = 0 to 0
    private var haseebLeftThighVbo = 0 to 0
    private var haseebLeftShinVbo = 0 to 0
    private var haseebRightThighVbo = 0 to 0
    private var haseebRightShinVbo = 0 to 0
    private var haseebBatVbo = 0 to 0

    // Pre-allocated scratch matrices & FX buffers to eliminate per-frame GC churn
    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val subMatrix = FloatArray(16)
    private val jointMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val shakeScratch = FloatArray(5)
    private val zoneFactorsScratch = FloatArray(8) { 1f }

    // Pre-indexed world container maps for O(1) zero-alloc item visibility checks
    private val drawerById = HashMap<String, com.example.game.model.DrawerEntity>(32)
    private val doorById = HashMap<String, DoorEntity>(32)
    private val cabinetById = HashMap<String, DoorEntity>(32)

    private var lastTimeNs = System.nanoTime()
    private var smoothedDt = 0f
    private var animTimeSec = 0f
    private var builtWorldRef: Any? = null
    private var renderCamInit = false
    private var renderYawDeg = 0f
    private var renderPitchDeg = 0f

    private var lastTintR = -1f
    private var lastTintG = -1f
    private var lastTintB = -1f

    private val allocatedVboIds = ArrayList<Int>(64)
    private val allocatedTextureIds = ArrayList<Int>(32)

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        releaseGlResources()

        GLES20.glClearColor(0.022f, 0.026f, 0.044f, 1.0f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glCullFace(GLES20.GL_BACK)

        shader = HouseShader()
        houseAtlasTextureId = TextureAtlasBuilder.uploadHouseAtlasTexture(context).also {
            if (it != 0) allocatedTextureIds.add(it)
        }
        materialTextures = TextureAtlasBuilder.uploadMaterialTextures(context).also { map ->
            for (texId in map.values.distinct()) {
                if (texId != 0) allocatedTextureIds.add(texId)
            }
        }
        haseebTextureId = TextureAtlasBuilder.uploadHaseebTexture(context).also {
            if (it != 0) allocatedTextureIds.add(it)
        }

        uploadStaticHouseMesh()
        uploadUnitBoxMeshes()
        uploadRoundedPropMeshes()
        uploadFxAndSwitchMeshes()
        uploadItemMeshes()
        uploadHaseebMeshes()
        lastTimeNs = System.nanoTime()
        smoothedDt = 0f
        renderCamInit = false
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
        staticBatchVbos.clear()
        blendBatchVbos.clear()
        drawerById.clear()
        doorById.clear()
        cabinetById.clear()
        doorPanelBoxVboId = 0
        mahoganyBoxVboId = 0
        solidBoxVboId = 0
        sculptedWoodDoorVbo = 0 to 0
        sculptedIronGateVbo = 0 to 0
        sculptedSafeDoorVbo = 0 to 0
        leverHandleVbo = 0 to 0
        hammerPropVbo = 0 to 0
        switchPlateVbo = 0 to 0
        switchRockerVbo = 0 to 0
        footprintQuadVbo = 0 to 0
        particleOctaVbo = 0 to 0
        volumetricConeVbo = 0 to 0
        centeredBoxVboId = 0
        houseAtlasTextureId = 0
        haseebTextureId = 0
        materialTextures = emptyMap()
        itemVbos.clear()
        builtWorldRef = null
        renderCamInit = false
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        val aspect = width.toFloat() / maxOf(1, height).toFloat()
        Matrix.perspectiveM(projMatrix, 0, 68f, aspect, 0.10f, 48f)
    }

    private fun setTint(r: Float, g: Float, b: Float) {
        if (r != lastTintR || g != lastTintG || b != lastTintB) {
            lastTintR = r
            lastTintG = g
            lastTintB = b
            GLES20.glUniform3f(shader.uTintLoc, r, g, b)
        }
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val rawDt = ((now - lastTimeNs) / 1_000_000_000.0f).coerceIn(0.001f, 0.05f)
        lastTimeNs = now
        smoothedDt = if (smoothedDt <= 0f) rawDt else (smoothedDt * 0.55f + rawDt * 0.45f)
        val dt = smoothedDt.coerceIn(0.001f, 0.05f)
        animTimeSec = (animTimeSec + dt) % 3600f

        onTickFrame(dt)

        if (builtWorldRef !== engine.world) {
            uploadStaticHouseMesh()
        }

        val eye: Vec3
        val targetYawDeg: Float
        val targetPitchDeg: Float
        val instantCam: Boolean
        val isDarkMode: Boolean
        val flashOn: Boolean
        val heldItem: ItemType?
        val doorsCopy: List<DoorEntity>
        val cabinetsCopy: List<DoorEntity>
        val rollDeg: Float
        val frontLocks = engine.frontLocks
        val backyardLocks = engine.backyardLocks
        val haseebSnap: HaseebSnapshot
        val hideViewmodel: Boolean
        val lightningAlpha: Float
        val volumetricEnabled: Boolean

        synchronized(engine.lock) {
            eye = engine.getEyePosition()
            targetYawDeg = engine.yawDeg
            targetPitchDeg = engine.pitchDeg
            instantCam = engine.isWakingUp || engine.isCollapsing || engine.isBalconyCutscene
            isDarkMode = engine.darkMode
            flashOn = isDarkMode && engine.isFlashlightOn && engine.playerMode != PlayerMode.HIDING && !engine.isBalconyCutscene
            heldItem = engine.heldItem
            doorsCopy = engine.world.doors
            cabinetsCopy = engine.world.cabinets
            rollDeg = engine.cameraRollDeg
            haseebSnap = engine.haseebSnapshot
            hideViewmodel = engine.playerMode == PlayerMode.HIDING || engine.isCollapsing || engine.isBalconyCutscene || engine.isWakingUp
            lightningAlpha = engine.lightningFlashAlpha
            volumetricEnabled = engine.volumetricFxEnabled
            engine.getCameraShakeOffsets(shakeScratch)
            System.arraycopy(engine.zoneLightFactors, 0, zoneFactorsScratch, 0, zoneFactorsScratch.size)
        }

        // Smooth camera orientation interpolation eliminates touch-sampling quantization jitter
        var yawDiff = targetYawDeg - renderYawDeg
        while (yawDiff > 180f) yawDiff -= 360f
        while (yawDiff < -180f) yawDiff += 360f
        val pitchDiff = targetPitchDeg - renderPitchDeg
        if (!renderCamInit || instantCam || abs(yawDiff) > 28f || abs(pitchDiff) > 22f) {
            renderYawDeg = targetYawDeg
            renderPitchDeg = targetPitchDeg
            renderCamInit = true
        } else {
            val camAlpha = (dt * 38f).coerceAtMost(1f)
            renderYawDeg = ((renderYawDeg + yawDiff * camAlpha) % 360f + 360f) % 360f
            renderPitchDeg += pitchDiff * camAlpha
        }

        val effectiveYaw = renderYawDeg + shakeScratch[0]
        val effectivePitch = (renderPitchDeg + shakeScratch[1]).coerceIn(-82f, 82f)
        val effectiveRoll = rollDeg + shakeScratch[2]
        val camEyeX = eye.x + shakeScratch[3]
        val camEyeY = eye.y + shakeScratch[4]
        val camEyeZ = eye.z

        val yawRad = Math.toRadians(effectiveYaw.toDouble())
        val pitchRad = Math.toRadians(effectivePitch.toDouble())
        val cosP = cos(pitchRad)
        val lookX = (-sin(yawRad) * cosP).toFloat()
        val lookY = sin(pitchRad).toFloat()
        val lookZ = (-cos(yawRad) * cosP).toFloat()

        val skyFlash = lightningAlpha * 0.14f
        if (isDarkMode) {
            GLES20.glClearColor(0.022f + skyFlash * 0.7f, 0.026f + skyFlash * 0.85f, 0.044f + skyFlash * 1.15f, 1.0f)
        } else {
            GLES20.glClearColor(0.065f + skyFlash * 0.6f, 0.080f + skyFlash * 0.75f, 0.125f + skyFlash, 1.0f)
        }
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        GLES20.glUseProgram(shader.programId)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glUniform1i(shader.uTextureLoc, 0)
        GLES20.glEnableVertexAttribArray(shader.aPosLoc)
        GLES20.glEnableVertexAttribArray(shader.aNormalLoc)
        GLES20.glEnableVertexAttribArray(shader.aUvLoc)
        GLES20.glEnableVertexAttribArray(shader.aColorLoc)
        GLES20.glDisableVertexAttribArray(shader.aAlphaLoc)
        GLES20.glVertexAttrib1f(shader.aAlphaLoc, 1.0f)
        lastTintR = -1f

        // Apply camera roll + trauma shake during gameplay / wake-up / collapse / balcony animations
        val rollRad = Math.toRadians(effectiveRoll.toDouble())
        val upX = sin(rollRad).toFloat()
        val upY = cos(rollRad).toFloat()
        Matrix.setLookAtM(
            viewMatrix, 0,
            camEyeX, camEyeY, camEyeZ,
            camEyeX + lookX, camEyeY + lookY, camEyeZ + lookZ,
            upX, upY, 0f
        )
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        GLES20.glUniform3f(shader.uCameraPosLoc, camEyeX, camEyeY, camEyeZ)
        GLES20.glUniform3f(shader.uFlashDirLoc, lookX, lookY, lookZ)
        GLES20.glUniform1f(shader.uFlashOnLoc, if (flashOn) 1f else 0f)
        GLES20.glUniform1f(shader.uDarkModeLoc, if (isDarkMode) 1f else 0f)
        GLES20.glUniform1f(shader.uTimeLoc, animTimeSec)
        GLES20.glUniform1f(shader.uLightningFlashLoc, lightningAlpha)
        GLES20.glUniform4f(
            shader.uZoneLights0Loc,
            zoneFactorsScratch[0], zoneFactorsScratch[1], zoneFactorsScratch[2], zoneFactorsScratch[3]
        )
        GLES20.glUniform4f(
            shader.uZoneLights1Loc,
            zoneFactorsScratch[4], zoneFactorsScratch[5], zoneFactorsScratch[6], zoneFactorsScratch[7]
        )
        GLES20.glUniform1f(shader.uEmissiveFxLoc, 0f)

        // 1. Render Multi-Material Static Manor Architecture, Contoured Terrain, Razor Wire & Paintings
        Matrix.setIdentityM(modelMatrix, 0)
        setTint(1f, 1f, 1f)
        var boundTexId = -1
        for (i in 0 until staticBatchVbos.size) {
            val batch = staticBatchVbos[i]
            val texId = materialTextures[batch.materialId] ?: houseAtlasTextureId
            if (texId != boundTexId) {
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
                boundTexId = texId
            }
            drawVbo(batch.vboId, batch.vertexCount, modelMatrix)
        }

        // 1B. Render Alpha-Feathered Organic Terrain Melts (Mud & Gravel) and Woven Rug Fringes
        if (blendBatchVbos.isNotEmpty()) {
            GLES20.glEnable(GLES20.GL_BLEND)
            GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
            GLES20.glDepthMask(false)
            GLES20.glEnable(GLES20.GL_POLYGON_OFFSET_FILL)
            GLES20.glPolygonOffset(-1.0f, -1.0f)
            GLES20.glEnableVertexAttribArray(shader.aAlphaLoc)
            for (i in 0 until blendBatchVbos.size) {
                val batch = blendBatchVbos[i]
                val texId = materialTextures[batch.materialId] ?: houseAtlasTextureId
                if (texId != boundTexId) {
                    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
                    boundTexId = texId
                }
                drawBlendVbo(batch.vboId, batch.vertexCount, modelMatrix)
            }
            GLES20.glDisableVertexAttribArray(shader.aAlphaLoc)
            GLES20.glVertexAttrib1f(shader.aAlphaLoc, 1.0f)
            GLES20.glDisable(GLES20.GL_POLYGON_OFFSET_FILL)
            GLES20.glDepthMask(true)
            GLES20.glDisable(GLES20.GL_BLEND)
        }

        val doorWoodTex = materialTextures[TextureAtlasBuilder.MAT_DOOR_WOOD] ?: houseAtlasTextureId
        val doorGateTex = materialTextures[TextureAtlasBuilder.MAT_DOOR_GATE] ?: houseAtlasTextureId
        val metalTex = materialTextures[TextureAtlasBuilder.TILE_METAL] ?: houseAtlasTextureId
        val oakTex = materialTextures[TextureAtlasBuilder.MAT_OAK_FURNITURE] ?: houseAtlasTextureId
        val walnutTex = materialTextures[TextureAtlasBuilder.TILE_MAHOGANY] ?: houseAtlasTextureId
        val whiteTex = materialTextures[TextureAtlasBuilder.TILE_WHITE_SOLID] ?: houseAtlasTextureId

        synchronized(engine.lock) {
            // 2. Sculpted Doors, Open-Bar Courtyard Gate & Vault Safe Door (Pass A: panels, Pass B: lever handles)
            for (i in 0 until doorsCopy.size) {
                val door = doorsCopy[i]
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, door.hingePos.x, door.hingePos.y, door.hingePos.z)
                Matrix.rotateM(modelMatrix, 0, door.currentYawDeg, 0f, 1f, 0f)

                val doorTex = when (door.lockType) {
                    DoorLockType.BACKYARD_GATE -> doorGateTex
                    DoorLockType.SAFE_DOOR -> metalTex
                    else -> doorWoodTex
                }
                if (doorTex != boundTexId) {
                    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, doorTex)
                    boundTexId = doorTex
                }
                val revealX = if (door.lockType == DoorLockType.SAFE_DOOR) 0.006f else 0.022f
                val revealBottom = if (door.lockType == DoorLockType.SAFE_DOOR) 0.004f else 0.008f
                val revealTop = if (door.lockType == DoorLockType.SAFE_DOOR) 0.008f else 0.022f
                Matrix.translateM(modelMatrix, 0, revealX, revealBottom, -door.thickness * 0.5f)
                Matrix.scaleM(
                    modelMatrix, 0,
                    (door.width - revealX * 2f).coerceAtLeast(0.1f),
                    (door.height - revealBottom - revealTop).coerceAtLeast(0.1f),
                    door.thickness
                )
                val leafVbo = when (door.lockType) {
                    DoorLockType.BACKYARD_GATE -> {
                        setTint(0.96f, 0.97f, 1.0f)
                        sculptedIronGateVbo
                    }
                    DoorLockType.SAFE_DOOR -> {
                        setTint(0.94f, 0.96f, 0.99f)
                        sculptedSafeDoorVbo
                    }
                    else -> {
                        setTint(door.woodColor.first, door.woodColor.second, door.woodColor.third)
                        sculptedWoodDoorVbo
                    }
                }
                drawVbo(leafVbo.first, leafVbo.second, modelMatrix)
            }

            if (metalTex != boundTexId) {
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, metalTex)
                boundTexId = metalTex
            }
            for (i in 0 until doorsCopy.size) {
                val door = doorsCopy[i]
                if (door.lockType == DoorLockType.SAFE_DOOR) continue
                if (door.lockType == DoorLockType.BACKYARD_GATE) {
                    setTint(0.76f, 0.66f, 0.34f)
                } else {
                    setTint(0.95f, 0.80f, 0.34f)
                }
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, door.hingePos.x, door.hingePos.y, door.hingePos.z)
                Matrix.rotateM(modelMatrix, 0, door.currentYawDeg, 0f, 1f, 0f)

                System.arraycopy(modelMatrix, 0, subMatrix, 0, 16)
                Matrix.translateM(subMatrix, 0, door.width * 0.86f, door.height * 0.45f, door.thickness * 0.5f)
                drawVbo(leverHandleVbo.first, leverHandleVbo.second, subMatrix)

                System.arraycopy(modelMatrix, 0, subMatrix, 0, 16)
                Matrix.translateM(subMatrix, 0, door.width * 0.86f, door.height * 0.45f, -door.thickness * 0.5f)
                Matrix.rotateM(subMatrix, 0, 180f, 1f, 0f, 0f)
                drawVbo(leverHandleVbo.first, leverHandleVbo.second, subMatrix)
            }

            // 3. Openable Hinged Cabinets (Pass A: oak/walnut wood panels, Pass B: batched brass knobs)
            for (i in 0 until cabinetsCopy.size) {
                val cab = cabinetsCopy[i]
                val cabTex = if (cab.woodColor.first > 0.84f && cab.woodColor.second > 0.66f) oakTex else walnutTex
                if (cabTex != boundTexId) {
                    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, cabTex)
                    boundTexId = cabTex
                }
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, cab.hingePos.x, cab.hingePos.y, cab.hingePos.z)
                Matrix.rotateM(modelMatrix, 0, cab.currentYawDeg, 0f, 1f, 0f)
                Matrix.translateM(modelMatrix, 0, 0f, 0f, -cab.thickness * 0.5f)
                Matrix.scaleM(modelMatrix, 0, cab.width, cab.height, cab.thickness)
                setTint(cab.woodColor.first, cab.woodColor.second, cab.woodColor.third)
                drawVbo(doorPanelBoxVboId, unitBoxVertexCount, modelMatrix)
            }

            if (houseAtlasTextureId != boundTexId) {
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, houseAtlasTextureId)
                boundTexId = houseAtlasTextureId
            }
            setTint(0.92f, 0.76f, 0.28f)
            for (i in 0 until cabinetsCopy.size) {
                val cab = cabinetsCopy[i]
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, cab.hingePos.x, cab.hingePos.y, cab.hingePos.z)
                Matrix.rotateM(modelMatrix, 0, cab.currentYawDeg, 0f, 1f, 0f)

                System.arraycopy(modelMatrix, 0, subMatrix, 0, 16)
                Matrix.translateM(subMatrix, 0, cab.width * 0.84f, cab.height * 0.52f, cab.thickness * 0.5f)
                Matrix.rotateM(subMatrix, 0, 90f, 1f, 0f, 0f)
                Matrix.scaleM(subMatrix, 0, 0.76f, 0.76f, 0.76f)
                drawVbo(unitKnobVbo.first, unitKnobVbo.second, subMatrix)

                System.arraycopy(modelMatrix, 0, subMatrix, 0, 16)
                Matrix.translateM(subMatrix, 0, cab.width * 0.84f, cab.height * 0.52f, -cab.thickness * 0.5f)
                Matrix.rotateM(subMatrix, 0, -90f, 1f, 0f, 0f)
                Matrix.scaleM(subMatrix, 0, 0.76f, 0.76f, 0.76f)
                drawVbo(unitKnobVbo.first, unitKnobVbo.second, subMatrix)
            }

            // 4. Sculpted Deep 5-Part Carpenter Drawers (Pass A: wooden boxes, Pass B: brass plates, Pass C: brass knobs)
            val drawersList = engine.world.drawers
            for (i in 0 until drawersList.size) {
                val drawer = drawersList[i]
                val offset = drawer.slideDir * drawer.currentSlide
                val cx = drawer.basePos.x + offset.x
                val cy = drawer.basePos.y + offset.y
                val cz = drawer.basePos.z + offset.z
                val w = drawer.width
                val h = drawer.height
                val d = drawer.depth
                val wallT = 0.024f
                val botT = 0.028f
                val sideH = (h - botT).coerceAtLeast(0.06f)
                val sideCenterY = cy + botT * 0.5f - 0.002f
                val cr = drawer.woodColor.first
                val cg = drawer.woodColor.second
                val cb = drawer.woodColor.third

                val drawerTex = if (cr > 0.84f && cg > 0.66f) oakTex else walnutTex
                if (drawerTex != boundTexId) {
                    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, drawerTex)
                    boundTexId = drawerTex
                }

                // Bottom plank
                drawCenteredBox(cx, cy - h * 0.5f + botT * 0.5f, cz, w - 0.008f, botT, d - 0.008f, cr * 0.88f, cg * 0.86f, cb * 0.84f)
                // Dark recessed interior floor bed
                drawCenteredBox(cx, cy - h * 0.5f + botT + 0.002f, cz, w - wallT * 2.15f, 0.010f, d - wallT * 2.15f, cr * 0.42f, cg * 0.36f, cb * 0.32f)
                // Perimeter side walls
                drawCenteredBox(cx - w * 0.5f + wallT * 0.5f, sideCenterY, cz, wallT, sideH + 0.004f, d, cr * 0.94f, cg * 0.92f, cb * 0.90f)
                drawCenteredBox(cx + w * 0.5f - wallT * 0.5f, sideCenterY, cz, wallT, sideH + 0.004f, d, cr * 0.94f, cg * 0.92f, cb * 0.90f)
                drawCenteredBox(cx, sideCenterY, cz - d * 0.5f + wallT * 0.5f, w - wallT * 2.04f, sideH + 0.004f, wallT, cr, cg, cb)
                drawCenteredBox(cx, sideCenterY, cz + d * 0.5f - wallT * 0.5f, w - wallT * 2.04f, sideH + 0.004f, wallT, cr, cg, cb)

                val frontThick = 0.032f
                val trimR = cr * 0.58f
                val trimG = cg * 0.52f
                val trimB = cb * 0.46f
                val vertTrimH = (h * 0.72f - 0.016f).coerceAtLeast(0.02f)
                when {
                    drawer.slideDir.x > 0.5f -> {
                        val fx = cx + w * 0.5f - 0.006f
                        drawCenteredBox(fx, cy, cz, frontThick, h + 0.018f, d + 0.022f, minOf(1f, cr * 1.06f), minOf(1f, cg * 1.05f), minOf(1f, cb * 1.04f))
                        drawCenteredBox(fx + 0.015f, cy + h * 0.36f, cz, 0.006f, 0.014f, d - 0.056f, trimR, trimG, trimB)
                        drawCenteredBox(fx + 0.015f, cy - h * 0.36f, cz, 0.006f, 0.014f, d - 0.056f, trimR, trimG, trimB)
                        drawCenteredBox(fx + 0.015f, cy, cz + d * 0.40f, 0.006f, vertTrimH, 0.014f, trimR, trimG, trimB)
                        drawCenteredBox(fx + 0.015f, cy, cz - d * 0.40f, 0.006f, vertTrimH, 0.014f, trimR, trimG, trimB)
                    }
                    drawer.slideDir.x < -0.5f -> {
                        val fx = cx - w * 0.5f + 0.006f
                        drawCenteredBox(fx, cy, cz, frontThick, h + 0.018f, d + 0.022f, minOf(1f, cr * 1.06f), minOf(1f, cg * 1.05f), minOf(1f, cb * 1.04f))
                        drawCenteredBox(fx - 0.015f, cy + h * 0.36f, cz, 0.006f, 0.014f, d - 0.056f, trimR, trimG, trimB)
                        drawCenteredBox(fx - 0.015f, cy - h * 0.36f, cz, 0.006f, 0.014f, d - 0.056f, trimR, trimG, trimB)
                        drawCenteredBox(fx - 0.015f, cy, cz + d * 0.40f, 0.006f, vertTrimH, 0.014f, trimR, trimG, trimB)
                        drawCenteredBox(fx - 0.015f, cy, cz - d * 0.40f, 0.006f, vertTrimH, 0.014f, trimR, trimG, trimB)
                    }
                    drawer.slideDir.z > 0.5f -> {
                        val fz = cz + d * 0.5f - 0.006f
                        drawCenteredBox(cx, cy, fz, w + 0.022f, h + 0.018f, frontThick, minOf(1f, cr * 1.06f), minOf(1f, cg * 1.05f), minOf(1f, cb * 1.04f))
                        drawCenteredBox(cx, cy + h * 0.36f, fz + 0.015f, w - 0.056f, 0.014f, 0.006f, trimR, trimG, trimB)
                        drawCenteredBox(cx, cy - h * 0.36f, fz + 0.015f, w - 0.056f, 0.014f, 0.006f, trimR, trimG, trimB)
                        drawCenteredBox(cx + w * 0.40f, cy, fz + 0.015f, 0.014f, vertTrimH, 0.006f, trimR, trimG, trimB)
                        drawCenteredBox(cx - w * 0.40f, cy, fz + 0.015f, 0.014f, vertTrimH, 0.006f, trimR, trimG, trimB)
                    }
                    else -> {
                        val fz = cz - d * 0.5f + 0.006f
                        drawCenteredBox(cx, cy, fz, w + 0.022f, h + 0.018f, frontThick, minOf(1f, cr * 1.06f), minOf(1f, cg * 1.05f), minOf(1f, cb * 1.04f))
                        drawCenteredBox(cx, cy + h * 0.36f, fz - 0.015f, w - 0.056f, 0.014f, 0.006f, trimR, trimG, trimB)
                        drawCenteredBox(cx, cy - h * 0.36f, fz - 0.015f, w - 0.056f, 0.014f, 0.006f, trimR, trimG, trimB)
                        drawCenteredBox(cx + w * 0.40f, cy, fz - 0.015f, 0.014f, vertTrimH, 0.006f, trimR, trimG, trimB)
                        drawCenteredBox(cx - w * 0.40f, cy, fz - 0.015f, 0.014f, vertTrimH, 0.006f, trimR, trimG, trimB)
                    }
                }
            }

            if (metalTex != boundTexId) {
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, metalTex)
                boundTexId = metalTex
            }
            for (i in 0 until drawersList.size) {
                val drawer = drawersList[i]
                val offset = drawer.slideDir * drawer.currentSlide
                val cx = drawer.basePos.x + offset.x
                val cy = drawer.basePos.y + offset.y
                val cz = drawer.basePos.z + offset.z
                when {
                    abs(drawer.slideDir.x) > 0.5f ->
                        drawCenteredBox(cx + drawer.slideDir.x * (drawer.width * 0.5f + 0.015f), cy, cz, 0.006f, 0.044f, 0.14f, 0.78f, 0.62f, 0.24f)
                    else ->
                        drawCenteredBox(cx, cy, cz + drawer.slideDir.z * (drawer.depth * 0.5f + 0.015f), 0.14f, 0.044f, 0.006f, 0.78f, 0.62f, 0.24f)
                }
            }

            if (houseAtlasTextureId != boundTexId) {
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, houseAtlasTextureId)
                boundTexId = houseAtlasTextureId
            }
            setTint(0.94f, 0.78f, 0.30f)
            for (i in 0 until drawersList.size) {
                val drawer = drawersList[i]
                val offset = drawer.slideDir * drawer.currentSlide
                val cx = drawer.basePos.x + offset.x
                val cy = drawer.basePos.y + offset.y
                val cz = drawer.basePos.z + offset.z
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(
                    modelMatrix, 0,
                    cx + drawer.slideDir.x * (drawer.width * 0.5f + 0.016f),
                    cy,
                    cz + drawer.slideDir.z * (drawer.depth * 0.5f + 0.016f)
                )
                when {
                    drawer.slideDir.x > 0.5f -> Matrix.rotateM(modelMatrix, 0, -90f, 0f, 0f, 1f)
                    drawer.slideDir.x < -0.5f -> Matrix.rotateM(modelMatrix, 0, 90f, 0f, 0f, 1f)
                    drawer.slideDir.z > 0.5f -> Matrix.rotateM(modelMatrix, 0, 90f, 1f, 0f, 0f)
                    drawer.slideDir.z < -0.5f -> Matrix.rotateM(modelMatrix, 0, -90f, 1f, 0f, 0f)
                }
                Matrix.scaleM(modelMatrix, 0, 0.72f, 0.72f, 0.72f)
                drawVbo(unitKnobVbo.first, unitKnobVbo.second, modelMatrix)
            }

            // 5. Front Exit Locks & Interactive Hardware
            if (!frontLocks.plankRemoved) {
                if (oakTex != boundTexId) {
                    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, oakTex)
                    boundTexId = oakTex
                }
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, -0.88f, 1.15f, 9.32f)
                Matrix.rotateM(modelMatrix, 0, -5f, 0f, 0f, 1f)
                Matrix.scaleM(modelMatrix, 0, 1.76f, 0.22f, 0.07f)
                GLES20.glUniform3f(shader.uTintLoc, 0.88f, 0.70f, 0.48f)
                drawVbo(mahoganyBoxVboId, unitBoxVertexCount, modelMatrix)
            }

            if (houseAtlasTextureId != boundTexId) {
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, houseAtlasTextureId)
                boundTexId = houseAtlasTextureId
            }

            if (!frontLocks.padlockUnlocked) {
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, 0.52f, 0.92f, 9.28f)
                GLES20.glUniform3f(shader.uTintLoc, 1.0f, 1.0f, 1.0f)
                drawVbo(padlockVbo.first, padlockVbo.second, modelMatrix)
            }

            // Sculpted Front Door Keypad Housing + Tactile Buttons + Status LED
            val keypadPos = engine.world.keypadAnchor
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, keypadPos.x, keypadPos.y, keypadPos.z)
            GLES20.glUniform3f(shader.uTintLoc, 1f, 1f, 1f)
            drawVbo(keypadUnitVbo.first, keypadUnitVbo.second, modelMatrix)

            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, keypadPos.x, keypadPos.y + 0.12f, keypadPos.z - 0.062f)
            Matrix.rotateM(modelMatrix, 0, -90f, 1f, 0f, 0f)
            if (frontLocks.powerRestored && frontLocks.alarmWireCut) {
                GLES20.glUniform3f(shader.uTintLoc, 0.20f, 1.0f, 0.44f)
            } else if (frontLocks.powerRestored || frontLocks.alarmWireCut) {
                GLES20.glUniform3f(shader.uTintLoc, 0.96f, 0.74f, 0.16f)
            } else {
                GLES20.glUniform3f(shader.uTintLoc, 1.0f, 0.18f, 0.16f)
            }
            drawVbo(statusBulbVbo.first, statusBulbVbo.second, modelMatrix)

            // Coiled Security Alarm Wire
            val wirePos = engine.world.alarmWireAnchor
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, wirePos.x, wirePos.y, wirePos.z)
            GLES20.glUniform3f(shader.uTintLoc, 1f, 1f, 1f)
            if (!frontLocks.alarmWireCut) {
                drawVbo(wireIntactVbo.first, wireIntactVbo.second, modelMatrix)
            } else {
                drawVbo(wireCutVbo.first, wireCutVbo.second, modelMatrix)
            }

            // Detailed Basement Breaker Box
            val breakerPos = engine.world.breakerAnchor
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, breakerPos.x, breakerPos.y, breakerPos.z)
            GLES20.glUniform3f(shader.uTintLoc, 1f, 1f, 1f)
            drawVbo(breakerBodyVbo.first, breakerBodyVbo.second, modelMatrix)

            // Breaker throw lever (UP = energized, DOWN = disconnected)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, breakerPos.x + 0.18f, breakerPos.y - 0.06f, breakerPos.z - 0.16f)
            Matrix.rotateM(modelMatrix, 0, if (frontLocks.powerRestored) 42f else -42f, 1f, 0f, 0f)
            GLES20.glUniform3f(shader.uTintLoc, 1f, 1f, 1f)
            drawVbo(breakerSwitchVbo.first, breakerSwitchVbo.second, modelMatrix)

            // Breaker status bulbs (Red off / Green on)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, breakerPos.x + 0.12f, breakerPos.y + 0.31f, breakerPos.z - 0.15f)
            Matrix.rotateM(modelMatrix, 0, -90f, 1f, 0f, 0f)
            GLES20.glUniform3f(shader.uTintLoc, if (frontLocks.powerRestored) 0.25f else 1.0f, if (frontLocks.powerRestored) 0.14f else 0.18f, 0.14f)
            drawVbo(statusBulbVbo.first, statusBulbVbo.second, modelMatrix)

            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, breakerPos.x + 0.24f, breakerPos.y + 0.31f, breakerPos.z - 0.15f)
            Matrix.rotateM(modelMatrix, 0, -90f, 1f, 0f, 0f)
            GLES20.glUniform3f(shader.uTintLoc, 0.14f, if (frontLocks.powerRestored) 1.0f else 0.24f, if (frontLocks.powerRestored) 0.40f else 0.16f)
            drawVbo(statusBulbVbo.first, statusBulbVbo.second, modelMatrix)

            // Seated glowing Fuse inside Breaker porcelain cradle once restored
            if (frontLocks.powerRestored) {
                itemVbos[ItemType.FUSE]?.let { (fVbo, fCount) ->
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, breakerPos.x - 0.12f, breakerPos.y - 0.11f, breakerPos.z - 0.22f)
                    GLES20.glUniform3f(shader.uTintLoc, 1.05f, 1.05f, 1.1f)
                    drawVbo(fVbo, fCount, modelMatrix)
                }
            }

            // Backyard Gate Lock Visuals (steel bolt bar + brass gate padlock)
            val gateAnchor = engine.world.backyardGateAnchor
            if (!backyardLocks.wrenchUnbolted) {
                if (metalTex != boundTexId) {
                    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, metalTex)
                    boundTexId = metalTex
                }
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, gateAnchor.x - 0.58f, gateAnchor.y + 1.16f, gateAnchor.z + 0.08f)
                Matrix.scaleM(modelMatrix, 0, 1.16f, 0.10f, 0.06f)
                GLES20.glUniform3f(shader.uTintLoc, 0.68f, 0.72f, 0.78f)
                drawVbo(solidBoxVboId, unitBoxVertexCount, modelMatrix)

                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, houseAtlasTextureId)
                boundTexId = houseAtlasTextureId
            }
            if (!backyardLocks.gateKeyUnlocked) {
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, gateAnchor.x + 0.68f, gateAnchor.y + 0.96f, gateAnchor.z + 0.12f)
                GLES20.glUniform3f(shader.uTintLoc, 0.96f, 0.78f, 0.30f)
                drawVbo(padlockVbo.first, padlockVbo.second, modelMatrix)
            }

            // Backyard Wishing Well rotating windlass + bucket rising smoothly out of the shaft
            run {
                val crankP = engine.world.well.crankProgress.coerceIn(0f, 1f)
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, 5.5f, 1.98f, -14.5f)
                Matrix.rotateM(modelMatrix, 0, crankP * 720f, 1f, 0f, 0f)
                GLES20.glUniform3f(shader.uTintLoc, 0.88f, 0.82f, 0.74f)
                drawVbo(wellWindlassVbo.first, wellWindlassVbo.second, modelMatrix)

                val bucketPos = engine.world.wellBucketAnchor
                val bx = 5.5f
                val by = 0.45f + crankP * (bucketPos.y - 0.45f)
                val bz = -14.50f + crankP * (bucketPos.z + 14.50f)
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, bx, by, bz)
                GLES20.glUniform3f(shader.uTintLoc, 0.88f, 0.78f, 0.66f)
                drawVbo(wellBucketVbo.first, wellBucketVbo.second, modelMatrix)
            }

            // Armed / Snapped Detailed Bear Traps (using 512x512 brushed weathered metal texture)
            if (engine.world.bearTraps.isNotEmpty()) {
                if (metalTex != boundTexId) {
                    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, metalTex)
                    boundTexId = metalTex
                }
                setTint(0.96f, 0.96f, 0.98f)
                for (trap in engine.world.bearTraps) {
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, trap.pos.x, trap.pos.y + 0.004f, trap.pos.z)
                    val (tVbo, tCount) = if (trap.isTriggered) bearTrapClosedVbo else bearTrapOpenVbo
                    drawVbo(tVbo, tCount, modelMatrix)
                }
                if (houseAtlasTextureId != boundTexId) {
                    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, houseAtlasTextureId)
                    boundTexId = houseAtlasTextureId
                }
            }

            // Sculpted Rounded & Bundled .obj Noise Props (Ceramic Vase, Steel Kettle, Vintage Radio)
            for (prop in engine.world.noiseProps) {
                val isVase = prop.label.contains("Vase", ignoreCase = true)
                val targetTex = if (isVase) whiteTex else houseAtlasTextureId
                if (targetTex != boundTexId) {
                    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, targetTex)
                    boundTexId = targetTex
                }
                val tiltFrac = (prop.tiltAngle / 82f).coerceIn(0f, 1f)
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(
                    modelMatrix, 0,
                    prop.pos.x,
                    prop.pos.y + tiltFrac * 0.105f,
                    prop.pos.z
                )
                if (prop.tiltAngle > 0.1f) {
                    Matrix.rotateM(modelMatrix, 0, prop.knockYawDeg, 0f, 1f, 0f)
                    Matrix.rotateM(modelMatrix, 0, prop.tiltAngle, 1f, 0f, 0.22f)
                    Matrix.translateM(modelMatrix, 0, 0f, -tiltFrac * 0.15f, 0f)
                }
                setTint(prop.color.first, prop.color.second, prop.color.third)
                val (pVbo, pCount) = when {
                    isVase -> vaseVbo
                    prop.label.contains("Kettle", ignoreCase = true) -> kettleVbo
                    else -> radioVbo
                }
                drawVbo(pVbo, pCount, modelMatrix)
            }

            // Static Workbench Cross-Pein Hammers (.obj assets)
            if (engine.world.staticPropAnchors.isNotEmpty()) {
                if (whiteTex != boundTexId) {
                    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, whiteTex)
                    boundTexId = whiteTex
                }
                setTint(1f, 1f, 1f)
                for (anchor in engine.world.staticPropAnchors) {
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, anchor.pos.x, anchor.pos.y, anchor.pos.z)
                    if (anchor.yawDeg != 0f) Matrix.rotateM(modelMatrix, 0, anchor.yawDeg, 0f, 1f, 0f)
                    if (anchor.pitchDeg != 0f) Matrix.rotateM(modelMatrix, 0, anchor.pitchDeg, 1f, 0f, 0f)
                    if (anchor.rollDeg != 0f) Matrix.rotateM(modelMatrix, 0, anchor.rollDeg, 0f, 0f, 1f)
                    if (anchor.scale != 1f) Matrix.scaleM(modelMatrix, 0, anchor.scale, anchor.scale, anchor.scale)
                    drawVbo(hammerPropVbo.first, hammerPropVbo.second, modelMatrix)
                }
            }

            // Collectible Items (hidden cleanly until parent container is opened, O(1) lookup)
            if (whiteTex != boundTexId) {
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, whiteTex)
                boundTexId = whiteTex
            }
            setTint(1f, 1f, 1f)
            val itemsList = engine.world.items
            for (i in 0 until itemsList.size) {
                val item = itemsList[i]
                if (item.isCollected) continue
                val cid = item.containerId
                if (cid != null) {
                    if (cid == "well_bucket" && !engine.world.well.isCranked) continue
                    val drawer = drawerById[cid]
                    if (drawer != null && drawer.currentSlide < 0.04f) continue
                    val door = doorById[cid]
                    if (door != null && abs(door.currentYawDeg - door.closedYawDeg) < 6f) continue
                    val cab = cabinetById[cid]
                    if (cab != null && abs(cab.currentYawDeg - cab.closedYawDeg) < 6f) continue
                }
                val (vbo, vCount) = itemVbos[item.type] ?: continue
                val spec = item.type.physicsSpec()
                val isTipped = abs(item.restPitchDeg) > 1f || abs(item.restRollDeg) > 1f
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, item.position.x, item.position.y, item.position.z)
                if (item.restYawDeg != 0f) Matrix.rotateM(modelMatrix, 0, item.restYawDeg, 0f, 1f, 0f)
                if (item.restPitchDeg != 0f) Matrix.rotateM(modelMatrix, 0, item.restPitchDeg, 1f, 0f, 0f)
                if (item.restRollDeg != 0f) Matrix.rotateM(modelMatrix, 0, item.restRollDeg, 0f, 0f, 1f)
                if (isTipped) {
                    Matrix.translateM(modelMatrix, 0, 0f, -spec.centerLocalY, 0f)
                }
                drawVbo(vbo, vCount, modelMatrix)
            }

            // Active Thrown Projectile Items (center-of-mass pivot + tumble/roll)
            for (thrown in engine.thrownItems) {
                val (vbo, vCount) = itemVbos[thrown.type] ?: continue
                val spec = thrown.type.physicsSpec()
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, thrown.pos.x, thrown.pos.y, thrown.pos.z)
                Matrix.rotateM(modelMatrix, 0, thrown.yawDeg, 0f, 1f, 0f)
                Matrix.rotateM(modelMatrix, 0, thrown.pitchDeg, 1f, 0f, 0f)
                Matrix.rotateM(modelMatrix, 0, thrown.rollDeg, 0f, 0f, 1f)
                if (thrown.barrelSpinDeg != 0f) {
                    Matrix.rotateM(modelMatrix, 0, thrown.barrelSpinDeg, 0f, 1f, 0f)
                }
                Matrix.translateM(modelMatrix, 0, 0f, -spec.centerLocalY, 0f)
                setTint(1.08f, 1.08f, 1.08f)
                drawVbo(vbo, vCount, modelMatrix)
            }

            // 5B. Interactive Wall Light Switches (8 zones) + Glowing Status Indicator
            val switchesList = engine.world.lightSwitches
            if (switchesList.isNotEmpty()) {
                if (houseAtlasTextureId != boundTexId) {
                    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, houseAtlasTextureId)
                    boundTexId = houseAtlasTextureId
                }
                for (i in 0 until switchesList.size) {
                    val sw = switchesList[i]
                    val rotY = when {
                        sw.facingSignX > 0.5f -> 90f
                        sw.facingSignX < -0.5f -> -90f
                        sw.facingSignZ < -0.5f -> 180f
                        else -> 0f
                    }
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, sw.pos.x, sw.pos.y, sw.pos.z)
                    if (rotY != 0f) Matrix.rotateM(modelMatrix, 0, rotY, 0f, 1f, 0f)
                    setTint(0.95f, 0.92f, 0.86f)
                    drawVbo(switchPlateVbo.first, switchPlateVbo.second, modelMatrix)

                    System.arraycopy(modelMatrix, 0, subMatrix, 0, 16)
                    Matrix.translateM(subMatrix, 0, 0f, 0f, 0.015f)
                    Matrix.rotateM(subMatrix, 0, if (sw.isOn) -20f else 20f, 1f, 0f, 0f)
                    setTint(0.92f, 0.88f, 0.78f)
                    drawVbo(switchRockerVbo.first, switchRockerVbo.second, subMatrix)

                    // Tiny glowing status LED dot so switches can be spotted during blackouts
                    GLES20.glUniform1f(shader.uEmissiveFxLoc, 1f)
                    System.arraycopy(modelMatrix, 0, subMatrix, 0, 16)
                    Matrix.translateM(subMatrix, 0, 0f, 0.046f, 0.015f)
                    Matrix.rotateM(subMatrix, 0, 90f, 1f, 0f, 0f)
                    Matrix.scaleM(subMatrix, 0, 0.38f, 0.38f, 0.38f)
                    if (sw.isOn) {
                        setTint(0.28f, 0.98f, 0.48f)
                    } else {
                        setTint(0.96f, 0.20f, 0.16f)
                    }
                    drawVbo(statusBulbVbo.first, statusBulbVbo.second, subMatrix)
                    GLES20.glUniform1f(shader.uEmissiveFxLoc, 0f)
                }
            }
        }

        // 6. Render Articulated Anatomical Haseeb Character with his Photo Atlas
        if (haseebSnap.isActive) {
            drawHaseebCharacter(haseebSnap)
        }

        // 6B. Haseeb Footprint Decals, Pooled 3D Particles & Volumetric Flashlight Beam Cone
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, whiteTex)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glDepthMask(false)
        synchronized(engine.lock) {
            // Footprints (respect room lighting so footprints look grounded on floor)
            GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
            GLES20.glEnable(GLES20.GL_POLYGON_OFFSET_FILL)
            GLES20.glPolygonOffset(-1.0f, -1.0f)
            GLES20.glUniform1f(shader.uEmissiveFxLoc, 0f)
            val fps = engine.footprints
            for (i in 0 until fps.size) {
                val fp = fps[i]
                if (!fp.active) continue
                val fade = (1f - (fp.life / fp.maxLife)).coerceIn(0f, 1f)
                GLES20.glVertexAttrib1f(shader.aAlphaLoc, fade * 0.62f)
                setTint(fp.r, fp.g, fp.b)
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, fp.x, fp.y, fp.z)
                Matrix.rotateM(modelMatrix, 0, fp.yawDeg, 0f, 1f, 0f)
                if (!fp.isLeft) Matrix.scaleM(modelMatrix, 0, -1f, 1f, 1f)
                drawVbo(footprintQuadVbo.first, footprintQuadVbo.second, modelMatrix)
            }
            GLES20.glDisable(GLES20.GL_POLYGON_OFFSET_FILL)

            // Particles (emissive / unlit FX pass)
            GLES20.glUniform1f(shader.uEmissiveFxLoc, 1f)
            GLES20.glDisable(GLES20.GL_CULL_FACE)
            val parts = engine.particles
            // Pass 1: Alpha-blended particles (ceramic shards, pepper mist, wood dust)
            GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
            for (i in 0 until parts.size) {
                val p = parts[i]
                if (!p.active) continue
                if (p.kind != FxParticleKind.CERAMIC_SHARD &&
                    p.kind != FxParticleKind.PEPPER_MIST &&
                    p.kind != FxParticleKind.WOOD_DUST
                ) continue
                val t = (p.life / p.maxLife).coerceIn(0f, 1f)
                val alpha = p.alpha * (1f - t)
                if (alpha <= 0.01f) continue
                GLES20.glVertexAttrib1f(shader.aAlphaLoc, alpha)
                setTint(p.r, p.g, p.b)
                val grow = if (p.kind == FxParticleKind.PEPPER_MIST) (1f + t * 2.1f) else (1f - t * 0.35f)
                val s = p.size * grow
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, p.x, p.y, p.z)
                Matrix.scaleM(modelMatrix, 0, s, s, s)
                drawVbo(particleOctaVbo.first, particleOctaVbo.second, modelMatrix)
            }

            // Pass 2: Additive particles (electric sparks, floating dust motes, storm rain streaks)
            GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE)
            for (i in 0 until parts.size) {
                val p = parts[i]
                if (!p.active) continue
                if (p.kind != FxParticleKind.ELECTRIC_SPARK &&
                    p.kind != FxParticleKind.DUST_MOTE &&
                    p.kind != FxParticleKind.RAIN_STREAK
                ) continue
                val t = (p.life / p.maxLife).coerceIn(0f, 1f)
                val env = if (p.kind == FxParticleKind.DUST_MOTE) sin(t * Math.PI).toFloat() else (1f - t)
                val alpha = p.alpha * env
                if (alpha <= 0.01f) continue
                GLES20.glVertexAttrib1f(shader.aAlphaLoc, alpha)
                setTint(p.r, p.g, p.b)
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, p.x, p.y, p.z)
                if (p.kind == FxParticleKind.RAIN_STREAK) {
                    Matrix.scaleM(modelMatrix, 0, p.size * 0.65f, p.size * 18f, p.size * 0.65f)
                } else {
                    Matrix.scaleM(modelMatrix, 0, p.size, p.size, p.size)
                }
                drawVbo(particleOctaVbo.first, particleOctaVbo.second, modelMatrix)
            }
        }

        // Volumetric Flashlight Beam Cone
        if (flashOn && volumetricEnabled && volumetricConeVbo.first != 0) {
            GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE)
            GLES20.glUniform1f(shader.uEmissiveFxLoc, 1f)
            GLES20.glVertexAttrib1f(shader.aAlphaLoc, if (isDarkMode) 0.085f else 0.042f)
            setTint(1.0f, 0.94f, 0.78f)
            val rightX = cos(yawRad).toFloat()
            val rightZ = (-sin(yawRad)).toFloat()
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(
                modelMatrix, 0,
                camEyeX + rightX * 0.13f,
                camEyeY - 0.11f,
                camEyeZ + rightZ * 0.13f
            )
            Matrix.rotateM(modelMatrix, 0, effectiveYaw, 0f, 1f, 0f)
            Matrix.rotateM(modelMatrix, 0, effectivePitch, 1f, 0f, 0f)
            drawVbo(volumetricConeVbo.first, volumetricConeVbo.second, modelMatrix)
        }

        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glDepthMask(true)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glVertexAttrib1f(shader.aAlphaLoc, 1.0f)
        GLES20.glUniform1f(shader.uEmissiveFxLoc, 0f)

        // 7. Render Held Item Viewmodel
        if (heldItem != null && !hideViewmodel) {
            itemVbos[heldItem]?.let { (vbo, vCount) ->
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, whiteTex)
                GLES20.glClear(GLES20.GL_DEPTH_BUFFER_BIT)
                Matrix.setIdentityM(viewMatrix, 0)
                Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

                GLES20.glUniform3f(shader.uCameraPosLoc, 0f, 0f, 0f)
                GLES20.glUniform3f(shader.uFlashDirLoc, 0f, 0f, -1f)
                GLES20.glUniform1f(shader.uFlashOnLoc, 1f)
                GLES20.glUniform4f(shader.uZoneLights0Loc, 1f, 1f, 1f, 1f)
                GLES20.glUniform4f(shader.uZoneLights1Loc, 1f, 1f, 1f, 1f)
                GLES20.glUniform1f(shader.uLightningFlashLoc, 0f)
                GLES20.glUniform1f(shader.uEmissiveFxLoc, 0f)

                Matrix.setIdentityM(modelMatrix, 0)
                val swayX = cos(engine.walkBobPhase * 0.5f) * 0.014f
                val swayY = sin(engine.walkBobPhase) * 0.012f
                Matrix.translateM(modelMatrix, 0, 0.24f + swayX, -0.22f + swayY, -0.50f)
                when (heldItem) {
                    ItemType.SHOCK_TASER -> {
                        Matrix.rotateM(modelMatrix, 0, 162f, 0f, 1f, 0f)
                        Matrix.rotateM(modelMatrix, 0, -8f, 1f, 0f, 0f)
                    }
                    ItemType.VINTAGE_RADIO,
                    ItemType.ALARM_CLOCK,
                    ItemType.HARDCOVER_BOOK -> {
                        Matrix.rotateM(modelMatrix, 0, -32f, 0f, 1f, 0f)
                        Matrix.rotateM(modelMatrix, 0, 16f, 1f, 0f, 0f)
                    }
                    else -> {
                        Matrix.rotateM(modelMatrix, 0, -24f, 0f, 1f, 0f)
                        Matrix.rotateM(modelMatrix, 0, -14f, 1f, 0f, 0f)
                    }
                }
                Matrix.scaleM(modelMatrix, 0, 0.74f, 0.74f, 0.74f)
                setTint(1.08f, 1.08f, 1.08f)
                drawVbo(vbo, vCount, modelMatrix)
            }
        }

        if (firstFrameReported.compareAndSet(false, true)) {
            mainHandler.post { onFirstFrameRendered() }
        }
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
    }

    private fun drawCenteredBox(
        cx: Float,
        cy: Float,
        cz: Float,
        sx: Float,
        sy: Float,
        sz: Float,
        r: Float,
        g: Float,
        b: Float
    ) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, cx, cy, cz)
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
        setTint(r, g, b)
        drawVbo(centeredBoxVboId, centeredBoxVertexCount, modelMatrix)
    }

    private fun drawHaseebCharacter(snap: HaseebSnapshot) {
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, haseebTextureId)
        if (snap.aiState == HaseebAiState.STUNNED) {
            val pulse = 0.85f + 0.15f * sin(animTimeSec * 16f)
            GLES20.glUniform3f(shader.uTintLoc, 0.82f * pulse, 1.05f * pulse, 1.18f)
        } else {
            GLES20.glUniform3f(shader.uTintLoc, 1.02f, 0.99f, 0.98f)
        }

        val isMoving = snap.aiState != HaseebAiState.DISAPPOINTED_SEARCH &&
            snap.aiState != HaseebAiState.WAITING_AT_HIDE &&
            snap.aiState != HaseebAiState.KNOCKING_OUT_PLAYER &&
            snap.aiState != HaseebAiState.BALCONY_THROW &&
            snap.aiState != HaseebAiState.STUNNED
        val peer = snap.crouchPeerBlend.coerceIn(0f, 1f)
        val push = snap.doorPushBlend.coerceIn(0f, 1f)
        val lunge = snap.lungeBlend.coerceIn(0f, 1f)

        val legSwing = if (isMoving) sin(snap.walkCycle) * 34f else 0f
        val armSwing = if (isMoving) sin(snap.walkCycle) * 28f else 0f
        val leftKneeBend = if (isMoving) maxOf(0f, -cos(snap.walkCycle)) * 26f else 0f
        val rightKneeBend = if (isMoving) maxOf(0f, cos(snap.walkCycle)) * 26f else 0f
        val bodyBob = (if (isMoving) abs(sin(snap.walkCycle)) * 0.036f else 0f) - peer * 0.24f

        val creepyHunch = (if (snap.aiState == HaseebAiState.STUNNED) 26f else snap.bodyLeanDeg) + lunge * 14f + peer * 10f
        val strikeTwist = if (snap.aiState == HaseebAiState.KNOCKING_OUT_PLAYER) snap.knockoutSwingDeg * 0.28f else 0f

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, snap.position.x, snap.position.y + bodyBob, snap.position.z)
        Matrix.rotateM(modelMatrix, 0, snap.yawDeg + strikeTwist, 0f, 1f, 0f)

        // Torso
        System.arraycopy(modelMatrix, 0, subMatrix, 0, 16)
        Matrix.translateM(subMatrix, 0, 0f, 0.78f, 0f)
        Matrix.rotateM(subMatrix, 0, creepyHunch, 1f, 0f, 0f)
        drawVbo(haseebTorsoVbo.first, haseebTorsoVbo.second, subMatrix)

        // Head (with erratic horror head-twitch roll + yaw during idle/search)
        val headOffsetZ = 0.05f + creepyHunch * 0.008f
        System.arraycopy(modelMatrix, 0, subMatrix, 0, 16)
        Matrix.translateM(subMatrix, 0, 0f, 1.44f, headOffsetZ)
        Matrix.rotateM(subMatrix, 0, snap.headShakeDeg + snap.headTwitchDeg, 0f, 1f, 0f)
        when (snap.aiState) {
            HaseebAiState.WAITING_AT_HIDE -> Matrix.rotateM(subMatrix, 0, 16f + peer * 8f, 1f, 0f, 0f)
            HaseebAiState.STUNNED -> Matrix.rotateM(subMatrix, 0, 28f, 1f, 0f, 0f)
            else -> Matrix.rotateM(subMatrix, 0, 4f + snap.headTwitchDeg * 0.55f, 0f, 0f, 1f)
        }
        drawVbo(haseebHeadVbo.first, haseebHeadVbo.second, subMatrix)

        // Articulated Left Arm (Upper Arm + Elbow Joint + Forearm)
        System.arraycopy(modelMatrix, 0, subMatrix, 0, 16)
        Matrix.translateM(subMatrix, 0, -0.25f, 1.38f, headOffsetZ)
        var lElbow = -14f
        when (snap.aiState) {
            HaseebAiState.BALCONY_THROW -> {
                Matrix.rotateM(subMatrix, 0, snap.armThrowDeg, 1f, 0f, 0f)
                lElbow = -24f
            }
            HaseebAiState.STUNNED -> {
                Matrix.rotateM(subMatrix, 0, 18f, 1f, 0f, 0f)
                Matrix.rotateM(subMatrix, 0, -16f, 0f, 0f, 1f)
                lElbow = -28f
            }
            HaseebAiState.WAITING_AT_HIDE -> {
                Matrix.rotateM(subMatrix, 0, -48f - peer * 14f, 1f, 0f, 0f)
                Matrix.rotateM(subMatrix, 0, -14f, 0f, 1f, 0f)
                lElbow = -32f
            }
            HaseebAiState.KNOCKING_OUT_PLAYER -> {
                Matrix.rotateM(subMatrix, 0, -68f, 1f, 0f, 0f)
                Matrix.rotateM(subMatrix, 0, -24f, 0f, 1f, 0f)
                lElbow = -36f
            }
            HaseebAiState.CHASING -> {
                Matrix.rotateM(subMatrix, 0, -62f - lunge * 24f + armSwing * 0.28f, 1f, 0f, 0f)
                lElbow = -26f
            }
            else -> {
                Matrix.rotateM(subMatrix, 0, armSwing - lunge * 20f, 1f, 0f, 0f)
                lElbow = -16f - maxOf(0f, -armSwing) * 0.45f
            }
        }
        drawVbo(haseebLeftUpperArmVbo.first, haseebLeftUpperArmVbo.second, subMatrix)
        System.arraycopy(subMatrix, 0, jointMatrix, 0, 16)
        Matrix.translateM(jointMatrix, 0, 0f, -0.29f, 0f)
        Matrix.rotateM(jointMatrix, 0, lElbow, 1f, 0f, 0f)
        drawVbo(haseebLeftForearmVbo.first, haseebLeftForearmVbo.second, jointMatrix)

        // Articulated Right Arm (Upper Arm + Elbow Joint + Forearm, plus door-push extension)
        System.arraycopy(modelMatrix, 0, subMatrix, 0, 16)
        Matrix.translateM(subMatrix, 0, 0.25f, 1.38f, headOffsetZ)
        var rElbow = -14f
        when (snap.aiState) {
            HaseebAiState.BALCONY_THROW -> {
                Matrix.rotateM(subMatrix, 0, snap.armThrowDeg, 1f, 0f, 0f)
                rElbow = -24f
            }
            HaseebAiState.STUNNED -> {
                Matrix.rotateM(subMatrix, 0, 16f, 1f, 0f, 0f)
                Matrix.rotateM(subMatrix, 0, 18f, 0f, 0f, 1f)
                rElbow = -28f
            }
            HaseebAiState.WAITING_AT_HIDE -> {
                Matrix.rotateM(subMatrix, 0, -66f - peer * 14f, 1f, 0f, 0f)
                Matrix.rotateM(subMatrix, 0, 18f, 0f, 1f, 0f)
                rElbow = -28f
            }
            HaseebAiState.KNOCKING_OUT_PLAYER -> {
                Matrix.rotateM(subMatrix, 0, -96f, 1f, 0f, 0f)
                Matrix.rotateM(subMatrix, 0, snap.knockoutSwingDeg, 0f, 1f, 0f)
                rElbow = -20f
            }
            HaseebAiState.CHASING -> {
                val pushPitch = push * -22f
                Matrix.rotateM(subMatrix, 0, -64f - lunge * 24f + pushPitch - armSwing * 0.35f, 1f, 0f, 0f)
                rElbow = -24f + push * 14f
            }
            else -> {
                val pushPitch = push * -68f
                Matrix.rotateM(subMatrix, 0, (-armSwing * 0.45f - 14f) * (1f - push) + pushPitch, 1f, 0f, 0f)
                rElbow = -28f - maxOf(0f, armSwing) * 0.35f - push * 8f
            }
        }
        drawVbo(haseebRightUpperArmVbo.first, haseebRightUpperArmVbo.second, subMatrix)
        System.arraycopy(subMatrix, 0, jointMatrix, 0, 16)
        Matrix.translateM(jointMatrix, 0, 0f, -0.29f, 0f)
        Matrix.rotateM(jointMatrix, 0, rElbow, 1f, 0f, 0f)
        drawVbo(haseebRightForearmVbo.first, haseebRightForearmVbo.second, jointMatrix)

        // Granny-style Weathered Baseball Bat gripped in Haseeb's right hand
        Matrix.translateM(jointMatrix, 0, 0f, -0.33f, 0.018f)
        Matrix.rotateM(jointMatrix, 0, 78f, 1f, 0f, 0f)
        Matrix.rotateM(jointMatrix, 0, 8f, 0f, 0f, 1f)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, houseAtlasTextureId)
        setTint(1.0f, 0.98f, 0.96f)
        drawVbo(haseebBatVbo.first, haseebBatVbo.second, jointMatrix)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, haseebTextureId)
        lastTintR = -1f
        if (snap.aiState == HaseebAiState.STUNNED) {
            val pulse = 0.85f + 0.15f * sin(animTimeSec * 16f)
            setTint(0.82f * pulse, 1.05f * pulse, 1.18f)
        } else {
            setTint(1.02f, 0.99f, 0.98f)
        }

        // Articulated Left Leg (Thigh + Knee Joint + Shin/Foot)
        System.arraycopy(modelMatrix, 0, subMatrix, 0, 16)
        Matrix.translateM(subMatrix, 0, -0.10f, 0.78f, 0f)
        Matrix.rotateM(subMatrix, 0, legSwing - peer * 34f, 1f, 0f, 0f)
        drawVbo(haseebLeftThighVbo.first, haseebLeftThighVbo.second, subMatrix)
        System.arraycopy(subMatrix, 0, jointMatrix, 0, 16)
        Matrix.translateM(jointMatrix, 0, 0f, -0.40f, 0f)
        Matrix.rotateM(jointMatrix, 0, leftKneeBend + peer * 54f, 1f, 0f, 0f)
        drawVbo(haseebLeftShinVbo.first, haseebLeftShinVbo.second, jointMatrix)

        // Articulated Right Leg (Thigh + Knee Joint + Shin/Foot)
        System.arraycopy(modelMatrix, 0, subMatrix, 0, 16)
        Matrix.translateM(subMatrix, 0, 0.10f, 0.78f, 0f)
        Matrix.rotateM(subMatrix, 0, -legSwing - peer * 34f, 1f, 0f, 0f)
        drawVbo(haseebRightThighVbo.first, haseebRightThighVbo.second, subMatrix)
        System.arraycopy(subMatrix, 0, jointMatrix, 0, 16)
        Matrix.translateM(jointMatrix, 0, 0f, -0.40f, 0f)
        Matrix.rotateM(jointMatrix, 0, rightKneeBend + peer * 54f, 1f, 0f, 0f)
        drawVbo(haseebRightShinVbo.first, haseebRightShinVbo.second, jointMatrix)
    }

    private fun drawVbo(vboId: Int, vertexCount: Int, model: FloatArray) {
        if (vboId == 0 || vertexCount == 0) return
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, model, 0)
        GLES20.glUniformMatrix4fv(shader.uModelLoc, 1, false, model, 0)
        GLES20.glUniformMatrix4fv(shader.uMvpLoc, 1, false, mvpMatrix, 0)

        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboId)
        val stride = 11 * 4
        GLES20.glVertexAttribPointer(shader.aPosLoc, 3, GLES20.GL_FLOAT, false, stride, 0)
        GLES20.glVertexAttribPointer(shader.aNormalLoc, 3, GLES20.GL_FLOAT, false, stride, 3 * 4)
        GLES20.glVertexAttribPointer(shader.aUvLoc, 2, GLES20.GL_FLOAT, false, stride, 6 * 4)
        GLES20.glVertexAttribPointer(shader.aColorLoc, 3, GLES20.GL_FLOAT, false, stride, 8 * 4)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, vertexCount)
    }

    private fun drawBlendVbo(vboId: Int, vertexCount: Int, model: FloatArray) {
        if (vboId == 0 || vertexCount == 0) return
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, model, 0)
        GLES20.glUniformMatrix4fv(shader.uModelLoc, 1, false, model, 0)
        GLES20.glUniformMatrix4fv(shader.uMvpLoc, 1, false, mvpMatrix, 0)

        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboId)
        val stride = 12 * 4
        GLES20.glVertexAttribPointer(shader.aPosLoc, 3, GLES20.GL_FLOAT, false, stride, 0)
        GLES20.glVertexAttribPointer(shader.aNormalLoc, 3, GLES20.GL_FLOAT, false, stride, 3 * 4)
        GLES20.glVertexAttribPointer(shader.aUvLoc, 2, GLES20.GL_FLOAT, false, stride, 6 * 4)
        GLES20.glVertexAttribPointer(shader.aColorLoc, 3, GLES20.GL_FLOAT, false, stride, 8 * 4)
        GLES20.glVertexAttribPointer(shader.aAlphaLoc, 1, GLES20.GL_FLOAT, false, stride, 11 * 4)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, vertexCount)
    }

    private fun uploadStaticHouseMesh() {
        val currentWorld = engine.world
        builtWorldRef = currentWorld

        drawerById.clear()
        for (d in currentWorld.drawers) drawerById[d.id] = d
        doorById.clear()
        for (d in currentWorld.doors) doorById[d.id] = d
        cabinetById.clear()
        for (c in currentWorld.cabinets) cabinetById[c.id] = c

        if (staticBatchVbos.isNotEmpty()) {
            val oldIds = IntArray(staticBatchVbos.size) { staticBatchVbos[it].vboId }
            GLES20.glDeleteBuffers(oldIds.size, oldIds, 0)
            for (id in oldIds) allocatedVboIds.remove(id)
            staticBatchVbos.clear()
        }
        if (blendBatchVbos.isNotEmpty()) {
            val oldBlendIds = IntArray(blendBatchVbos.size) { blendBatchVbos[it].vboId }
            GLES20.glDeleteBuffers(oldBlendIds.size, oldBlendIds, 0)
            for (id in oldBlendIds) allocatedVboIds.remove(id)
            blendBatchVbos.clear()
        }

        val sortedIds = currentWorld.staticBatches.keys.sorted()
        for (matId in sortedIds) {
            val verts = currentWorld.staticBatches[matId] ?: continue
            if (verts.isEmpty()) continue
            val vboId = createVbo(verts)
            staticBatchVbos.add(StaticBatchVbo(matId, vboId, verts.size / 11))
        }

        val sortedBlendIds = currentWorld.blendBatches.keys.sorted()
        for (matId in sortedBlendIds) {
            val verts = currentWorld.blendBatches[matId] ?: continue
            if (verts.isEmpty()) continue
            val vboId = createVbo(verts)
            blendBatchVbos.add(StaticBatchVbo(matId, vboId, verts.size / 12))
        }
    }

    private fun uploadUnitBoxMeshes() {
        // Dedicated 0..1 carved door / cabinet leaf box: full [0..1] front/back panel UVs, solid stile UVs on thin sides
        val doorPanel = LowPolyMeshBuilder(fullTextureUvMode = true).apply {
            val uvFace = floatArrayOf(0f, 0f, 1f, 1f)
            val uvEdge = floatArrayOf(0.02f, 0.04f, 0.14f, 0.96f)
            addUvBox(
                0f, 0f, 0f, 1f, 1f, 1f,
                1f, 1f, 1f, 0.06f,
                uvFront = uvFace, uvBack = uvFace,
                uvLeft = uvEdge, uvRight = uvEdge,
                uvTop = uvEdge, uvBottom = uvEdge
            )
        }
        doorPanelBoxVboId = createVbo(doorPanel.toFloatArray())

        // Sculpted 3D Doors, Wrought-Iron Courtyard Gate, Vault Safe Door & Brass Lever Handle
        val woodDoorVerts = MeshShapes.buildSculptedWoodDoorLeaf()
        sculptedWoodDoorVbo = createVbo(woodDoorVerts) to (woodDoorVerts.size / 11)
        val ironGateVerts = MeshShapes.buildSculptedIronGateLeaf()
        sculptedIronGateVbo = createVbo(ironGateVerts) to (ironGateVerts.size / 11)
        val safeDoorVerts = MeshShapes.buildSculptedSafeDoorLeaf()
        sculptedSafeDoorVbo = createVbo(safeDoorVerts) to (safeDoorVerts.size / 11)
        val leverVerts = MeshShapes.buildDoorLeverHandle()
        leverHandleVbo = createVbo(leverVerts) to (leverVerts.size / 11)

        // 0..1 cornered unit boxes for plank / bolt bar (uses dedicated single texture [0..1] UVs)
        val mahog = LowPolyMeshBuilder(fullTextureUvMode = true).apply {
            addBox(0f, 0f, 0f, 1f, 1f, 1f, 1f, 1f, 1f, TextureAtlasBuilder.TILE_MAHOGANY, 0.08f)
        }
        unitBoxVertexCount = mahog.vertexCount
        mahoganyBoxVboId = createVbo(mahog.toFloatArray())

        val solid = LowPolyMeshBuilder(fullTextureUvMode = true).apply {
            addBox(0f, 0f, 0f, 1f, 1f, 1f, 1f, 1f, 1f, TextureAtlasBuilder.TILE_WHITE_SOLID, 0.08f)
        }
        solidBoxVboId = createVbo(solid.toFloatArray())

        // -0.5..0.5 centered unit box for deep sculpted 5-part drawers
        val centered = LowPolyMeshBuilder(fullTextureUvMode = true).apply {
            addBox(-0.5f, -0.5f, -0.5f, 0.5f, 0.5f, 0.5f, 1f, 1f, 1f, TextureAtlasBuilder.MAT_OAK_FURNITURE, 0.06f)
        }
        centeredBoxVertexCount = centered.vertexCount
        centeredBoxVboId = createVbo(centered.toFloatArray())
    }

    private fun uploadRoundedPropMeshes() {
        // Turned brass door / drawer / cabinet knob
        val knob = LowPolyMeshBuilder().apply {
            addCylinder(0f, 0f, 0f, 0.022f, 0.045f, 8, 0.85f, 0.72f, 0.30f, TextureAtlasBuilder.TILE_METAL)
            addRoundedDome(0f, 0.045f, 0f, 0.036f, 0.030f, 0.036f, 3, 10, 0.96f, 0.82f, 0.34f, TextureAtlasBuilder.TILE_METAL)
        }
        unitKnobVbo = createVbo(knob.toFloatArray()) to knob.vertexCount

        // Small glowing domed status indicator bulb
        val bulb = LowPolyMeshBuilder().apply {
            addRoundedDome(0f, 0f, 0f, 0.026f, 0.026f, 0.026f, 3, 10, 1f, 1f, 1f, TextureAtlasBuilder.TILE_LAMP_GLOW)
        }
        statusBulbVbo = createVbo(bulb.toFloatArray()) to bulb.vertexCount

        // Rounded Padlock body + shackle
        val lockMesh = LowPolyMeshBuilder().apply {
            addCylinder(0f, -0.09f, 0f, 0.085f, 0.16f, 10, 0.95f, 0.76f, 0.22f, TextureAtlasBuilder.TILE_METAL)
            addCylinder(-0.045f, 0.07f, 0f, 0.015f, 0.075f, 6, 0.80f, 0.82f, 0.86f, TextureAtlasBuilder.TILE_METAL)
            addCylinder(0.045f, 0.07f, 0f, 0.015f, 0.075f, 6, 0.80f, 0.82f, 0.86f, TextureAtlasBuilder.TILE_METAL)
            addBox(-0.055f, 0.135f, -0.016f, 0.055f, 0.165f, 0.016f, 0.80f, 0.82f, 0.86f, TextureAtlasBuilder.TILE_METAL)
        }
        padlockVbo = createVbo(lockMesh.toFloatArray()) to lockMesh.vertexCount

        // Detailed Basement Electrical Breaker Box (mounted on South wall facing -Z into Cellar)
        val breaker = LowPolyMeshBuilder().apply {
            addBox(-0.46f, -0.46f, -0.14f, 0.46f, 0.46f, 0.02f, 0.30f, 0.33f, 0.37f, TextureAtlasBuilder.TILE_METAL)
            addBox(-0.40f, -0.40f, -0.16f, 0.40f, 0.40f, -0.14f, 0.16f, 0.18f, 0.21f, TextureAtlasBuilder.TILE_METAL)
            addBox(-0.48f, 0.41f, -0.17f, 0.48f, 0.48f, -0.13f, 0.42f, 0.45f, 0.50f, TextureAtlasBuilder.TILE_METAL)
            addBox(-0.48f, -0.48f, -0.17f, 0.48f, -0.41f, -0.13f, 0.42f, 0.45f, 0.50f, TextureAtlasBuilder.TILE_METAL)
            addBox(-0.48f, -0.41f, -0.17f, -0.41f, 0.41f, -0.13f, 0.42f, 0.45f, 0.50f, TextureAtlasBuilder.TILE_METAL)
            addBox(0.41f, -0.41f, -0.17f, 0.48f, 0.41f, -0.13f, 0.42f, 0.45f, 0.50f, TextureAtlasBuilder.TILE_METAL)
            addBox(-0.48f, -0.43f, -0.42f, -0.44f, 0.43f, -0.15f, 0.38f, 0.42f, 0.46f, TextureAtlasBuilder.TILE_METAL)
            addBox(-0.438f, 0.04f, -0.35f, -0.432f, 0.25f, -0.20f, 0.94f, 0.76f, 0.14f, TextureAtlasBuilder.TILE_LAMP_GLOW)
            addCylinder(-0.14f, 0.46f, -0.06f, 0.035f, 0.95f, 8, 0.48f, 0.52f, 0.56f, TextureAtlasBuilder.TILE_METAL)
            addCylinder(0.14f, 0.46f, -0.06f, 0.030f, 0.95f, 8, 0.48f, 0.52f, 0.56f, TextureAtlasBuilder.TILE_METAL)
            addBox(-0.26f, -0.16f, -0.20f, 0.02f, 0.18f, -0.15f, 0.90f, 0.89f, 0.84f, TextureAtlasBuilder.TILE_WHITE_SOLID)
            addBox(-0.19f, 0.09f, -0.26f, -0.05f, 0.14f, -0.20f, 0.88f, 0.56f, 0.24f, TextureAtlasBuilder.TILE_METAL)
            addBox(-0.19f, -0.13f, -0.26f, -0.05f, -0.08f, -0.20f, 0.88f, 0.56f, 0.24f, TextureAtlasBuilder.TILE_METAL)
            addBox(0.08f, 0.06f, -0.17f, 0.28f, 0.24f, -0.15f, 0.88f, 0.86f, 0.76f, TextureAtlasBuilder.TILE_WHITE_SOLID)
            addBox(0.10f, -0.24f, -0.19f, 0.26f, -0.02f, -0.15f, 0.22f, 0.24f, 0.28f, TextureAtlasBuilder.TILE_METAL)
        }
        breakerBodyVbo = createVbo(breaker.toFloatArray()) to breaker.vertexCount

        // Breaker Knife-Switch Lever Handle
        val breakerLever = LowPolyMeshBuilder().apply {
            addCylinder(-0.07f, 0f, 0f, 0.014f, 0.16f, 6, 0.72f, 0.76f, 0.80f, TextureAtlasBuilder.TILE_METAL)
            addCylinder(0.07f, 0f, 0f, 0.014f, 0.16f, 6, 0.72f, 0.76f, 0.80f, TextureAtlasBuilder.TILE_METAL)
            addBox(-0.09f, 0.15f, -0.026f, 0.09f, 0.22f, 0.026f, 0.84f, 0.16f, 0.14f, TextureAtlasBuilder.TILE_METAL)
        }
        breakerSwitchVbo = createVbo(breakerLever.toFloatArray()) to breakerLever.vertexCount

        // Sculpted Front Door Keypad Unit + LCD + 3x3 raised tactile buttons
        val keypad = LowPolyMeshBuilder().apply {
            addBox(-0.115f, -0.16f, -0.048f, 0.115f, 0.16f, 0.02f, 0.24f, 0.27f, 0.32f, TextureAtlasBuilder.TILE_METAL)
            addBox(-0.092f, -0.135f, -0.056f, 0.092f, 0.135f, -0.048f, 0.38f, 0.41f, 0.46f, TextureAtlasBuilder.TILE_METAL)
            addBox(-0.072f, 0.048f, -0.062f, 0.072f, 0.108f, -0.054f, 0.08f, 0.22f, 0.18f, TextureAtlasBuilder.TILE_LAMP_GLOW)
            for (row in 0 until 3) {
                for (col in 0 until 3) {
                    val bx = (col - 1) * 0.048f
                    val by = -0.008f - row * 0.044f
                    addBox(bx - 0.016f, by - 0.014f, -0.068f, bx + 0.016f, by + 0.014f, -0.055f, 0.84f, 0.86f, 0.90f, TextureAtlasBuilder.TILE_METAL)
                }
            }
        }
        keypadUnitVbo = createVbo(keypad.toFloatArray()) to keypad.vertexCount

        // Intact Coiled Red Security Wire & Lower Junction Clamp
        val wIntact = LowPolyMeshBuilder().apply {
            addBox(-0.045f, -0.22f, -0.03f, 0.045f, -0.15f, 0.02f, 0.28f, 0.30f, 0.34f, TextureAtlasBuilder.TILE_METAL)
            addCylinder(-0.018f, -0.16f, -0.018f, 0.014f, 0.17f, 8, 0.94f, 0.16f, 0.14f, TextureAtlasBuilder.TILE_METAL)
            addCylinder(0.018f, -0.16f, -0.018f, 0.014f, 0.17f, 8, 0.22f, 0.24f, 0.28f, TextureAtlasBuilder.TILE_METAL)
            addBox(-0.028f, -0.09f, -0.035f, 0.028f, -0.05f, 0.00f, 0.86f, 0.72f, 0.22f, TextureAtlasBuilder.TILE_METAL)
        }
        wireIntactVbo = createVbo(wIntact.toFloatArray()) to wIntact.vertexCount

        // Severed Wire Stubs after using Cutting Pliers
        val wCut = LowPolyMeshBuilder().apply {
            addBox(-0.045f, -0.22f, -0.03f, 0.045f, -0.15f, 0.02f, 0.28f, 0.30f, 0.34f, TextureAtlasBuilder.TILE_METAL)
            addCylinder(-0.022f, -0.16f, -0.020f, 0.013f, 0.055f, 8, 0.90f, 0.16f, 0.14f, TextureAtlasBuilder.TILE_METAL)
            addCylinder(-0.022f, -0.105f, -0.020f, 0.009f, 0.018f, 6, 0.92f, 0.62f, 0.24f, TextureAtlasBuilder.TILE_METAL)
            addCylinder(0.018f, -0.04f, -0.022f, 0.013f, 0.055f, 8, 0.90f, 0.16f, 0.14f, TextureAtlasBuilder.TILE_METAL)
            addCylinder(0.018f, -0.058f, -0.022f, 0.009f, 0.018f, 6, 0.92f, 0.62f, 0.24f, TextureAtlasBuilder.TILE_METAL)
        }
        wireCutVbo = createVbo(wCut.toFloatArray()) to wCut.vertexCount

        // Real Bundled Poly Haven CC0 Ceramic Vase & Cross-Pein Hammer Props
        val vaseVerts = ObjMeshLoader.loadAsset(context, "models/ceramic_vase.obj", targetHeight = 0.36f)
            ?: MeshShapes.buildCeramicVaseFallback()
        vaseVbo = createVbo(vaseVerts) to (vaseVerts.size / 11)

        val hammerVerts = ObjMeshLoader.loadAsset(context, "models/cross_pein_hammer.obj", targetHeight = 0.34f)
            ?: MeshShapes.buildCrossPeinHammerFallback()
        hammerPropVbo = createVbo(hammerVerts) to (hammerVerts.size / 11)

        // Rounded Kitchen Kettle
        val kettle = LowPolyMeshBuilder().apply {
            addTaperedCylinder(0f, 0.0f, 0f, 0.14f, 0.10f, 0.22f, 12, 0.88f, 0.90f, 0.92f, TextureAtlasBuilder.TILE_METAL)
            addRoundedDome(0f, 0.22f, 0f, 0.10f, 0.06f, 0.10f, 3, 10, 0.92f, 0.94f, 0.96f, TextureAtlasBuilder.TILE_METAL)
            addCylinder(0f, 0.28f, 0f, 0.025f, 0.03f, 8, 0.20f, 0.20f, 0.22f)
            addTaperedCylinder(0.11f, 0.14f, 0f, 0.025f, 0.015f, 0.09f, 6, 0.85f, 0.87f, 0.90f, TextureAtlasBuilder.TILE_METAL)
        }
        kettleVbo = createVbo(kettle.toFloatArray()) to kettle.vertexCount

        // Rounded Retro Radio (mahogany casing + speaker dial)
        val radio = LowPolyMeshBuilder().apply {
            addBox(-0.16f, 0f, -0.09f, 0.16f, 0.22f, 0.09f, 0.90f, 0.86f, 0.82f, TextureAtlasBuilder.TILE_MAHOGANY)
            addCylinder(-0.07f, 0.11f, 0.09f, 0.055f, 0.016f, 10, 0.86f, 0.78f, 0.56f, TextureAtlasBuilder.TILE_LAMP_GLOW)
            addCylinder(0.08f, 0.08f, 0.092f, 0.024f, 0.018f, 8, 0.22f, 0.20f, 0.20f, TextureAtlasBuilder.TILE_METAL)
            addCylinder(0.11f, 0.22f, -0.05f, 0.008f, 0.20f, 6, 0.75f, 0.78f, 0.82f, TextureAtlasBuilder.TILE_METAL)
        }
        radioVbo = createVbo(radio.toFloatArray()) to radio.vertexCount

        // Detailed Bear Traps (Forged iron frame, hinge lugs, dual leaf springs, chain, pan & serrated blood-tipped teeth)
        fun buildDetailedBearTrap(snapped: Boolean): LowPolyMeshBuilder = LowPolyMeshBuilder(fullTextureUvMode = true).apply {
            // Forged iron octagonal outer frame ring
            val frameSegs = 10
            val ringR = 0.255f
            for (i in 0 until frameSegs) {
                val a0 = (2.0 * Math.PI * i / frameSegs).toFloat()
                val a1 = (2.0 * Math.PI * (i + 1) / frameSegs).toFloat()
                val midA = (a0 + a1) * 0.5f
                val cx = cos(midA) * ringR
                val cz = sin(midA) * ringR
                val segLen = (2.0 * Math.PI * ringR / frameSegs).toFloat() * 0.56f
                addOrientedBox(
                    cx = cx, cy = 0.011f, cz = cz,
                    hx = 0.017f, hy = 0.011f, hz = segLen,
                    yawDeg = -Math.toDegrees(midA.toDouble()).toFloat(),
                    r = 0.28f, g = 0.30f, b = 0.33f
                )
            }
            // Central cross-spine base beam + hinge lugs & brass pivot pins
            addBox(-0.34f, 0.0f, -0.026f, 0.34f, 0.022f, 0.026f, 0.25f, 0.27f, 0.30f)
            for (side in floatArrayOf(-1f, 1f)) {
                val hx = side * 0.265f
                addBox(hx - 0.024f, 0.018f, -0.036f, hx + 0.024f, 0.056f, 0.036f, 0.34f, 0.36f, 0.40f)
                addCylinder(hx, 0.038f, -0.044f, 0.011f, 0.088f, 8, 0.72f, 0.62f, 0.32f)
                // Curved dual leaf-springs extending outward + spring tension eye rings
                addOrientedBox(
                    cx = side * 0.335f, cy = 0.036f, cz = 0f,
                    hx = 0.075f, hy = 0.009f, hz = 0.028f,
                    rollDeg = side * 14f,
                    r = 0.42f, g = 0.44f, b = 0.48f
                )
                addOrientedBox(
                    cx = side * 0.335f, cy = 0.018f, cz = 0f,
                    hx = 0.075f, hy = 0.008f, hz = 0.028f,
                    rollDeg = -side * 10f,
                    r = 0.34f, g = 0.36f, b = 0.40f
                )
                addCylinder(side * 0.415f, 0.012f, 0f, 0.036f, 0.034f, 10, 0.44f, 0.46f, 0.50f)
            }

            // Heavy rusted anchor chain trailing off left spring eye
            for (link in 0 until 5) {
                val lx = -0.455f - link * 0.046f
                val lz = sin(link * 0.65f) * 0.036f + link * 0.018f
                val tilt = if (link % 2 == 0) 22f else -68f
                addOrientedBox(
                    cx = lx, cy = 0.014f, cz = lz,
                    hx = 0.028f, hy = 0.010f, hz = 0.015f,
                    yawDeg = -18f + link * 6f, rollDeg = tilt,
                    r = 0.44f - link * 0.02f, g = 0.35f, b = 0.31f
                )
            }

            // Central circular pressure pan + trigger dog latch + rim bolts
            val panY = if (snapped) 0.020f else 0.030f
            addCylinder(0f, panY, 0f, 0.092f, 0.012f, 14, 0.54f, 0.22f, 0.20f)
            addCylinder(0f, 0.014f, 0f, 0.024f, panY, 8, 0.36f, 0.38f, 0.42f)
            addBox(-0.016f, 0.018f, 0.085f, 0.016f, panY + 0.014f, 0.145f, 0.66f, 0.68f, 0.72f)
            for (bIdx in 0 until 4) {
                val ang = (Math.PI * 0.5 * bIdx + 0.4).toFloat()
                addCylinder(cos(ang) * 0.068f, panY + 0.011f, sin(ang) * 0.068f, 0.008f, 0.006f, 6, 0.76f, 0.78f, 0.82f)
            }

            // Arched curved steel jaws (-Z & +Z) + sharp serrated triangular teeth with blood-stained tips
            val jawLiftDeg = if (snapped) 74f else 12f
            val liftRad = Math.toRadians(jawLiftDeg.toDouble())
            val cosL = cos(liftRad).toFloat()
            val sinL = sin(liftRad).toFloat()
            val jawPivotY = 0.038f
            val jawSpanX = 0.258f
            val jawReachZ = 0.238f
            val jawSegments = 7

            for (jawSide in floatArrayOf(-1f, 1f)) {
                for (s in 0 until jawSegments) {
                    val t0 = s.toFloat() / jawSegments
                    val t1 = (s + 1).toFloat() / jawSegments
                    val a0 = (t0 * Math.PI).toFloat()
                    val a1 = (t1 * Math.PI).toFloat()
                    val x0 = -cos(a0) * jawSpanX
                    val x1 = -cos(a1) * jawSpanX
                    val r0 = sin(a0) * jawReachZ
                    val r1 = sin(a1) * jawReachZ

                    val xm = (x0 + x1) * 0.5f
                    val rm = (r0 + r1) * 0.5f
                    val wy = jawPivotY + rm * sinL
                    val wz = jawSide * (0.012f + rm * cosL)

                    val dx = x1 - x0
                    val dz = jawSide * (r1 - r0) * cosL
                    val dy = (r1 - r0) * sinL
                    val segLen = kotlin.math.sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.01f)
                    val yaw = -Math.toDegrees(kotlin.math.atan2(dz.toDouble(), dx.toDouble())).toFloat()
                    val pitch = Math.toDegrees(kotlin.math.atan2(dy.toDouble(), kotlin.math.sqrt((dx * dx + dz * dz).toDouble()))).toFloat()

                    val jR = if (snapped) 0.56f else 0.58f
                    val jG = if (snapped) 0.36f else 0.60f
                    val jB = if (snapped) 0.36f else 0.65f
                    addOrientedBox(
                        cx = xm, cy = wy, cz = wz,
                        hx = segLen * 0.55f, hy = 0.014f, hz = 0.016f,
                        yawDeg = yaw, pitchDeg = 0f, rollDeg = pitch,
                        r = jR, g = jG, b = jB
                    )

                    // Triangular serrated steel teeth on middle 5 segments (interlocked when snapped!)
                    if (s in 1..5) {
                        val toothOffset = if (snapped && jawSide > 0f) 0.016f else 0f
                        val bx = xm + toothOffset
                        val by = wy + 0.010f
                        val bz = wz - jawSide * 0.008f
                        val tipInwardZ = -jawSide * (if (snapped) 0.036f else 0.022f)
                        val tipUpY = if (snapped) 0.032f else 0.052f
                        val toothR = if (snapped) 0.72f else 0.78f
                        val toothG = if (snapped) 0.24f else 0.56f
                        val toothB = if (snapped) 0.24f else 0.58f
                        addPyramidTooth(
                            bx = bx, by = by, bz = bz,
                            halfW = 0.015f, halfD = 0.010f,
                            tipX = bx, tipY = by + tipUpY, tipZ = bz + tipInwardZ,
                            r = toothR, g = toothG, b = toothB
                        )
                    }
                }
            }
        }

        val trapOpen = buildDetailedBearTrap(snapped = false)
        bearTrapOpenVbo = createVbo(trapOpen.toFloatArray()) to trapOpen.vertexCount

        val trapClosed = buildDetailedBearTrap(snapped = true)
        bearTrapClosedVbo = createVbo(trapClosed.toFloatArray()) to trapClosed.vertexCount

        // Wishing Well Bucket + Rope
        val bucket = LowPolyMeshBuilder().apply {
            addTaperedCylinder(0f, -0.22f, 0f, 0.15f, 0.20f, 0.26f, 10, 0.56f, 0.40f, 0.28f, TextureAtlasBuilder.TILE_MAHOGANY)
            addCylinder(0f, 0.04f, 0f, 0.015f, 1.45f, 6, 0.72f, 0.64f, 0.46f, TextureAtlasBuilder.TILE_OAK_FLOOR)
        }
        wellBucketVbo = createVbo(bucket.toFloatArray()) to bucket.vertexCount

        // Wishing Well Wooden Windlass Axle + Iron Crank Handle (centered at axle origin)
        val windlass = LowPolyMeshBuilder().apply {
            addBox(-0.68f, -0.075f, -0.075f, 0.68f, 0.075f, 0.075f, 0.64f, 0.45f, 0.28f, TextureAtlasBuilder.TILE_MAHOGANY)
            addBox(0.68f, -0.028f, -0.028f, 0.88f, 0.028f, 0.028f, 0.48f, 0.52f, 0.58f, TextureAtlasBuilder.TILE_METAL)
            addBox(0.84f, -0.03f, -0.03f, 0.90f, 0.30f, 0.03f, 0.48f, 0.52f, 0.58f, TextureAtlasBuilder.TILE_METAL)
            addBox(0.84f, 0.24f, -0.03f, 1.04f, 0.30f, 0.03f, 0.68f, 0.48f, 0.26f, TextureAtlasBuilder.TILE_OAK_FLOOR)
        }
        wellWindlassVbo = createVbo(windlass.toFloatArray()) to windlass.vertexCount
    }

    private fun uploadFxAndSwitchMeshes() {
        // Wall Light Switch Faceplate (+Z face outward)
        val plate = LowPolyMeshBuilder().apply {
            addChamferedBox(
                -0.046f, -0.072f, -0.008f,
                0.046f, 0.072f, 0.012f,
                bevel = 0.008f,
                r = 0.90f, g = 0.87f, b = 0.80f,
                tileIndex = TextureAtlasBuilder.TILE_WALL_PLASTER
            )
            addBox(
                -0.024f, -0.038f, 0.010f,
                0.024f, 0.038f, 0.016f,
                r = 0.72f, g = 0.68f, b = 0.60f,
                tileIndex = TextureAtlasBuilder.TILE_METAL
            )
        }
        switchPlateVbo = createVbo(plate.toFloatArray()) to plate.vertexCount

        // Rocker Switch Paddle (tilts +-20 deg on X axis)
        val rocker = LowPolyMeshBuilder().apply {
            addChamferedBox(
                -0.014f, -0.028f, -0.008f,
                0.014f, 0.028f, 0.014f,
                bevel = 0.004f,
                r = 0.94f, g = 0.91f, b = 0.84f,
                tileIndex = TextureAtlasBuilder.TILE_WALL_PLASTER
            )
        }
        switchRockerVbo = createVbo(rocker.toFloatArray()) to rocker.vertexCount

        // Tapered Boot-Sole Footprint Decal on XZ plane (pointing -Z)
        val fpMesh = LowPolyMeshBuilder(fullTextureUvMode = true).apply {
            // Heel block + main forefoot sole
            addQuad(
                -0.038f, 0f, 0.115f, 0f, 1f,
                0.038f, 0f, 0.115f, 1f, 1f,
                0.044f, 0f, 0.025f, 1f, 0.5f,
                -0.044f, 0f, 0.025f, 0f, 0.5f,
                0f, 1f, 0f, 0.9f, 0.9f, 0.9f
            )
            addQuad(
                -0.050f, 0f, -0.005f, 0f, 0.4f,
                0.050f, 0f, -0.005f, 1f, 0.4f,
                0.040f, 0f, -0.125f, 0.85f, 0f,
                -0.040f, 0f, -0.125f, 0.15f, 0f,
                0f, 1f, 0f, 1f, 1f, 1f
            )
        }
        footprintQuadVbo = createVbo(fpMesh.toFloatArray()) to fpMesh.vertexCount

        // Lightweight 8-triangle Octahedron for 3D sparks, shards, mist, dust & rain streaks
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

        // Volumetric Flashlight Beam Cone along -Z with two nested soft concentric cones
        val cone = LowPolyMeshBuilder(fullTextureUvMode = true).apply {
            fun addConeShell(zStart: Float, zEnd: Float, rStart: Float, rEnd: Float, brightness: Float) {
                val segs = 14
                for (i in 0 until segs) {
                    val a0 = (2.0 * Math.PI * i / segs).toFloat()
                    val a1 = (2.0 * Math.PI * (i + 1) / segs).toFloat()
                    val c0 = cos(a0); val s0 = sin(a0)
                    val c1 = cos(a1); val s1 = sin(a1)
                    addQuad(
                        c0 * rStart, s0 * rStart, zStart, 0f, 0f,
                        c1 * rStart, s1 * rStart, zStart, 1f, 0f,
                        c1 * rEnd, s1 * rEnd, zEnd, 1f, 1f,
                        c0 * rEnd, s0 * rEnd, zEnd, 0f, 1f,
                        c0, s0, 0f, brightness, brightness, brightness
                    )
                }
            }
            addConeShell(-0.16f, -4.8f, 0.042f, 0.88f, 0.72f)
            addConeShell(-0.18f, -3.4f, 0.028f, 0.46f, 0.96f)
        }
        volumetricConeVbo = createVbo(cone.toFloatArray()) to cone.vertexCount
    }

    private fun uploadItemMeshes() {
        for (type in ItemType.entries) {
            val (r, g, bl) = type.colorRgb
            val verts: FloatArray = when (type) {
                ItemType.PADLOCK_KEY,
                ItemType.SAFE_KEY,
                ItemType.GATE_KEY -> MeshShapes.buildKeyMesh(r, g, bl)
                ItemType.CROWBAR ->
                    ObjMeshLoader.loadAsset(context, "models/crowbar.obj", targetHeight = 0.45f)
                        ?: MeshShapes.buildCrowbarFallback()
                ItemType.WRENCH ->
                    ObjMeshLoader.loadAsset(context, "models/adjustable_wrench.obj", targetHeight = 0.375f)
                        ?: MeshShapes.buildWrenchFallback()
                ItemType.FUSE -> MeshShapes.buildFuse()
                ItemType.CUTTING_PLIERS -> MeshShapes.buildCuttingPliers()
                ItemType.PEPPER_SPRAY -> MeshShapes.buildPepperSpray()
                ItemType.SHOCK_TASER -> MeshShapes.buildShockTaser()
                ItemType.TABLE_LAMP -> MeshShapes.buildTableLamp()
                ItemType.CERAMIC_VASE ->
                    ObjMeshLoader.loadAsset(context, "models/ceramic_vase.obj", targetHeight = 0.322f)
                        ?: MeshShapes.buildCeramicVaseFallback()
                ItemType.METAL_KETTLE -> MeshShapes.buildMetalKettle()
                ItemType.VINTAGE_RADIO -> MeshShapes.buildVintageRadio()
                ItemType.HARDCOVER_BOOK -> MeshShapes.buildHardcoverBook()
                ItemType.BRASS_CANDLESTICK -> MeshShapes.buildBrassCandlestick()
                ItemType.ALARM_CLOCK -> MeshShapes.buildAlarmClock()
                ItemType.PORCELAIN_MUG -> MeshShapes.buildPorcelainMug()
            }
            itemVbos[type] = createVbo(verts) to (verts.size / 11)
        }
    }

    private fun uploadHaseebMeshes() {
        val parts = HaseebCharacterMesh.buildAllParts()
        haseebHeadVbo = createVbo(parts.head) to (parts.head.size / 11)
        haseebTorsoVbo = createVbo(parts.torso) to (parts.torso.size / 11)
        haseebLeftUpperArmVbo = createVbo(parts.leftUpperArm) to (parts.leftUpperArm.size / 11)
        haseebLeftForearmVbo = createVbo(parts.leftForearm) to (parts.leftForearm.size / 11)
        haseebRightUpperArmVbo = createVbo(parts.rightUpperArm) to (parts.rightUpperArm.size / 11)
        haseebRightForearmVbo = createVbo(parts.rightForearm) to (parts.rightForearm.size / 11)
        haseebLeftThighVbo = createVbo(parts.leftThigh) to (parts.leftThigh.size / 11)
        haseebLeftShinVbo = createVbo(parts.leftShin) to (parts.leftShin.size / 11)
        haseebRightThighVbo = createVbo(parts.rightThigh) to (parts.rightThigh.size / 11)
        haseebRightShinVbo = createVbo(parts.rightShin) to (parts.rightShin.size / 11)
        val batVerts = HaseebCharacterMesh.buildGrannyBat()
        haseebBatVbo = createVbo(batVerts) to (batVerts.size / 11)
    }

    private fun createVbo(data: FloatArray): Int {
        val buf: FloatBuffer = ByteBuffer.allocateDirect(data.size * 4)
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
}
