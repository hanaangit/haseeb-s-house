package com.example.game.render

import android.content.Context
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.game.hooks.HaseebAiState
import com.example.game.hooks.HaseebSnapshot
import com.example.game.model.DoorEntity
import com.example.game.model.ItemType
import com.example.game.model.PlayerMode
import com.example.game.model.Vec3
import com.example.game.world.HouseEngine
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.sin

class HouseRenderer(
    private val context: Context,
    private val engine: HouseEngine,
    private val onTickFrame: (Float) -> Unit
) : GLSurfaceView.Renderer {

    private lateinit var shader: HouseShader

    private var houseTextureId = 0
    private var haseebTextureId = 0

    private var staticVboId = 0
    private var staticVertexCount = 0

    private var mahoganyBoxVboId = 0
    private var solidBoxVboId = 0
    private var unitBoxVertexCount = 0

    // Rounded non-blocky prop & hardware VBOs
    private var unitKnobVbo = 0 to 0
    private var drawerTrayVbo = 0 to 0
    private var vaseVbo = 0 to 0
    private var kettleVbo = 0 to 0
    private var radioVbo = 0 to 0
    private var padlockVbo = 0 to 0
    private var bearTrapOpenVbo = 0 to 0
    private var bearTrapClosedVbo = 0 to 0
    private var wellBucketVbo = 0 to 0
    private var breakerBodyVbo = 0 to 0
    private var breakerSwitchVbo = 0 to 0
    private var statusBulbVbo = 0 to 0
    private var keypadUnitVbo = 0 to 0
    private var wireIntactVbo = 0 to 0
    private var wireCutVbo = 0 to 0

    private val itemVbos = HashMap<ItemType, Pair<Int, Int>>()

    // Haseeb articulated part VBOs
    private var haseebHeadVbo = 0 to 0
    private var haseebTorsoVbo = 0 to 0
    private var haseebLeftArmVbo = 0 to 0
    private var haseebRightArmVbo = 0 to 0
    private var haseebLeftLegVbo = 0 to 0
    private var haseebRightLegVbo = 0 to 0

    // Pre-allocated scratch matrices to eliminate per-frame GC churn (zero lag!)
    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val subMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    private var lastTimeNs = System.nanoTime()
    private var animTimeSec = 0f
    private var builtWorldRef: Any? = null

    private val allocatedVboIds = ArrayList<Int>(48)
    private val allocatedTextureIds = ArrayList<Int>(4)

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        releaseGlResources()

        GLES20.glClearColor(0.035f, 0.03f, 0.04f, 1.0f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glCullFace(GLES20.GL_BACK)

        shader = HouseShader()
        houseTextureId = TextureAtlasBuilder.uploadHouseAtlasTexture().also {
            if (it != 0) allocatedTextureIds.add(it)
        }
        haseebTextureId = TextureAtlasBuilder.uploadHaseebTexture(context).also {
            if (it != 0) allocatedTextureIds.add(it)
        }

        uploadStaticHouseMesh()
        uploadUnitBoxMeshes()
        uploadRoundedPropMeshes()
        uploadItemMeshes()
        uploadHaseebMeshes()
        lastTimeNs = System.nanoTime()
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
        staticVboId = 0
        mahoganyBoxVboId = 0
        solidBoxVboId = 0
        houseTextureId = 0
        haseebTextureId = 0
        itemVbos.clear()
        builtWorldRef = null
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        val aspect = width.toFloat() / maxOf(1, height).toFloat()
        Matrix.perspectiveM(projMatrix, 0, 68f, aspect, 0.08f, 48f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = ((now - lastTimeNs) / 1_000_000_000.0f).coerceIn(0.001f, 0.05f)
        lastTimeNs = now
        animTimeSec = (animTimeSec + dt) % 3600f

        onTickFrame(dt)

        if (builtWorldRef !== engine.world) {
            uploadStaticHouseMesh()
        }

        val eye: Vec3
        val lookDir: Vec3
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

        synchronized(engine.lock) {
            eye = engine.getEyePosition()
            lookDir = engine.getLookDirection()
            isDarkMode = engine.darkMode
            flashOn = isDarkMode && engine.isFlashlightOn && engine.playerMode != PlayerMode.HIDING && !engine.isBalconyCutscene
            heldItem = engine.heldItem
            doorsCopy = engine.world.doors
            cabinetsCopy = engine.world.cabinets
            rollDeg = engine.cameraRollDeg
            haseebSnap = engine.haseebSnapshot
            hideViewmodel = engine.playerMode == PlayerMode.HIDING || engine.isCollapsing || engine.isBalconyCutscene || engine.isWakingUp
        }

        if (isDarkMode) {
            GLES20.glClearColor(0.035f, 0.03f, 0.04f, 1.0f)
        } else {
            GLES20.glClearColor(0.15f, 0.16f, 0.19f, 1.0f)
        }
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        GLES20.glUseProgram(shader.programId)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glUniform1i(shader.uTextureLoc, 0)

        // Apply camera roll during wake-up / collapse / balcony throw animations
        val rollRad = Math.toRadians(rollDeg.toDouble())
        val upX = sin(rollRad).toFloat()
        val upY = cos(rollRad).toFloat()
        Matrix.setLookAtM(
            viewMatrix, 0,
            eye.x, eye.y, eye.z,
            eye.x + lookDir.x, eye.y + lookDir.y, eye.z + lookDir.z,
            upX, upY, 0f
        )
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        GLES20.glUniform3f(shader.uCameraPosLoc, eye.x, eye.y, eye.z)
        GLES20.glUniform3f(shader.uFlashDirLoc, lookDir.x, lookDir.y, lookDir.z)
        GLES20.glUniform1f(shader.uFlashOnLoc, if (flashOn) 1f else 0f)
        GLES20.glUniform1f(shader.uDarkModeLoc, if (isDarkMode) 1f else 0f)
        GLES20.glUniform1f(shader.uTimeLoc, animTimeSec)

        // 1. Bind House Texture Atlas
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, houseTextureId)

        Matrix.setIdentityM(modelMatrix, 0)
        GLES20.glUniform3f(shader.uTintLoc, 1f, 1f, 1f)
        drawVbo(staticVboId, staticVertexCount, modelMatrix)

        synchronized(engine.lock) {
            // Doors + Rounded Brass Knobs
            for (door in doorsCopy) {
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, door.hingePos.x, door.hingePos.y, door.hingePos.z)
                Matrix.rotateM(modelMatrix, 0, door.currentYawDeg, 0f, 1f, 0f)

                System.arraycopy(modelMatrix, 0, subMatrix, 0, 16)
                Matrix.translateM(subMatrix, 0, 0f, 0f, -door.thickness * 0.5f)
                Matrix.scaleM(subMatrix, 0, door.width, door.height, door.thickness)
                GLES20.glUniform3f(shader.uTintLoc, door.woodColor.first, door.woodColor.second, door.woodColor.third)
                drawVbo(mahoganyBoxVboId, unitBoxVertexCount, subMatrix)

                // Front brass sphere-like knob
                System.arraycopy(modelMatrix, 0, subMatrix, 0, 16)
                Matrix.translateM(subMatrix, 0, door.width * 0.86f, door.height * 0.46f, door.thickness * 0.5f)
                Matrix.rotateM(subMatrix, 0, 90f, 1f, 0f, 0f)
                GLES20.glUniform3f(shader.uTintLoc, 0.92f, 0.76f, 0.28f)
                drawVbo(unitKnobVbo.first, unitKnobVbo.second, subMatrix)

                // Back brass knob
                System.arraycopy(modelMatrix, 0, subMatrix, 0, 16)
                Matrix.translateM(subMatrix, 0, door.width * 0.86f, door.height * 0.46f, -door.thickness * 0.5f)
                Matrix.rotateM(subMatrix, 0, -90f, 1f, 0f, 0f)
                drawVbo(unitKnobVbo.first, unitKnobVbo.second, subMatrix)
            }

            // Openable Hinged Cabinets + Brass Knobs
            for (cab in cabinetsCopy) {
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, cab.hingePos.x, cab.hingePos.y, cab.hingePos.z)
                Matrix.rotateM(modelMatrix, 0, cab.currentYawDeg, 0f, 1f, 0f)

                System.arraycopy(modelMatrix, 0, subMatrix, 0, 16)
                Matrix.translateM(subMatrix, 0, 0f, 0f, -cab.thickness * 0.5f)
                Matrix.scaleM(subMatrix, 0, cab.width, cab.height, cab.thickness)
                GLES20.glUniform3f(shader.uTintLoc, cab.woodColor.first, cab.woodColor.second, cab.woodColor.third)
                drawVbo(mahoganyBoxVboId, unitBoxVertexCount, subMatrix)

                // Front brass knob
                System.arraycopy(modelMatrix, 0, subMatrix, 0, 16)
                Matrix.translateM(subMatrix, 0, cab.width * 0.84f, cab.height * 0.52f, cab.thickness * 0.5f)
                Matrix.rotateM(subMatrix, 0, 90f, 1f, 0f, 0f)
                Matrix.scaleM(subMatrix, 0, 0.76f, 0.76f, 0.76f)
                GLES20.glUniform3f(shader.uTintLoc, 0.92f, 0.76f, 0.28f)
                drawVbo(unitKnobVbo.first, unitKnobVbo.second, subMatrix)

                // Back brass knob
                System.arraycopy(modelMatrix, 0, subMatrix, 0, 16)
                Matrix.translateM(subMatrix, 0, cab.width * 0.84f, cab.height * 0.52f, -cab.thickness * 0.5f)
                Matrix.rotateM(subMatrix, 0, -90f, 1f, 0f, 0f)
                Matrix.scaleM(subMatrix, 0, 0.76f, 0.76f, 0.76f)
                drawVbo(unitKnobVbo.first, unitKnobVbo.second, subMatrix)
            }

            // Front Exit Locks at Z = 9.5
            if (!frontLocks.plankRemoved) {
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, -0.88f, 1.15f, 9.32f)
                Matrix.rotateM(modelMatrix, 0, -5f, 0f, 0f, 1f)
                Matrix.scaleM(modelMatrix, 0, 1.76f, 0.22f, 0.07f)
                GLES20.glUniform3f(shader.uTintLoc, 0.78f, 0.58f, 0.40f)
                drawVbo(mahoganyBoxVboId, unitBoxVertexCount, modelMatrix)
            }
            if (!frontLocks.padlockUnlocked) {
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, 0.52f, 0.92f, 9.28f)
                GLES20.glUniform3f(shader.uTintLoc, 1.0f, 1.0f, 1.0f)
                drawVbo(padlockVbo.first, padlockVbo.second, modelMatrix)
            }

            // Sculpted Front Door Keypad Housing + Tactile Buttons + Status LED (driven by world anchor)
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

            // Coiled Security Alarm Wire (driven by world anchor)
            val wirePos = engine.world.alarmWireAnchor
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, wirePos.x, wirePos.y, wirePos.z)
            GLES20.glUniform3f(shader.uTintLoc, 1f, 1f, 1f)
            if (!frontLocks.alarmWireCut) {
                drawVbo(wireIntactVbo.first, wireIntactVbo.second, modelMatrix)
            } else {
                drawVbo(wireCutVbo.first, wireCutVbo.second, modelMatrix)
            }

            // Detailed Basement Breaker Box (driven by world anchor)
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
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, gateAnchor.x - 0.58f, gateAnchor.y + 1.16f, gateAnchor.z + 0.08f)
                Matrix.scaleM(modelMatrix, 0, 1.16f, 0.10f, 0.06f)
                GLES20.glUniform3f(shader.uTintLoc, 0.68f, 0.72f, 0.78f)
                drawVbo(solidBoxVboId, unitBoxVertexCount, modelMatrix)
            }
            if (!backyardLocks.gateKeyUnlocked) {
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, gateAnchor.x + 0.68f, gateAnchor.y + 0.96f, gateAnchor.z + 0.12f)
                GLES20.glUniform3f(shader.uTintLoc, 0.96f, 0.78f, 0.30f)
                drawVbo(padlockVbo.first, padlockVbo.second, modelMatrix)
            }

            // Backyard Wishing Well raised bucket when cranked (driven by world anchor)
            if (engine.world.well.isCranked) {
                val bucketPos = engine.world.wellBucketAnchor
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, bucketPos.x, bucketPos.y, bucketPos.z)
                GLES20.glUniform3f(shader.uTintLoc, 0.88f, 0.78f, 0.66f)
                drawVbo(wellBucketVbo.first, wellBucketVbo.second, modelMatrix)
            }

            // Armed / Snapped Bear Traps
            for (trap in engine.world.bearTraps) {
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, trap.pos.x, trap.pos.y + 0.015f, trap.pos.z)
                GLES20.glUniform3f(shader.uTintLoc, 0.72f, 0.75f, 0.80f)
                val (tVbo, tCount) = if (trap.isTriggered) bearTrapClosedVbo else bearTrapOpenVbo
                drawVbo(tVbo, tCount, modelMatrix)
            }

            // Hollow 5-sided Drawers + brass handle knobs
            for (drawer in engine.world.drawers) {
                val offset = drawer.slideDir * drawer.currentSlide
                val cx = drawer.basePos.x + offset.x
                val cy = drawer.basePos.y + offset.y
                val cz = drawer.basePos.z + offset.z

                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, cx, cy, cz)
                Matrix.scaleM(modelMatrix, 0, drawer.width, drawer.height, drawer.depth)
                GLES20.glUniform3f(shader.uTintLoc, drawer.woodColor.first, drawer.woodColor.second, drawer.woodColor.third)
                drawVbo(drawerTrayVbo.first, drawerTrayVbo.second, modelMatrix)

                // Brass pull knob oriented along drawer.slideDir
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(
                    modelMatrix, 0,
                    cx + drawer.slideDir.x * drawer.width * 0.5f,
                    cy,
                    cz + drawer.slideDir.z * drawer.depth * 0.5f
                )
                when {
                    drawer.slideDir.x > 0.5f -> Matrix.rotateM(modelMatrix, 0, -90f, 0f, 0f, 1f)
                    drawer.slideDir.x < -0.5f -> Matrix.rotateM(modelMatrix, 0, 90f, 0f, 0f, 1f)
                    drawer.slideDir.z > 0.5f -> Matrix.rotateM(modelMatrix, 0, 90f, 1f, 0f, 0f)
                    drawer.slideDir.z < -0.5f -> Matrix.rotateM(modelMatrix, 0, -90f, 1f, 0f, 0f)
                }
                Matrix.scaleM(modelMatrix, 0, 0.72f, 0.72f, 0.72f)
                GLES20.glUniform3f(shader.uTintLoc, 0.92f, 0.76f, 0.28f)
                drawVbo(unitKnobVbo.first, unitKnobVbo.second, modelMatrix)
            }

            // Sculpted Rounded Noise Props (Ceramic Vase, Steel Kettle, Vintage Radio)
            for (prop in engine.world.noiseProps) {
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, prop.pos.x, prop.pos.y, prop.pos.z)
                if (prop.tiltAngle > 0.1f) {
                    Matrix.rotateM(modelMatrix, 0, prop.tiltAngle, 1f, 0f, 0.4f)
                }
                GLES20.glUniform3f(shader.uTintLoc, prop.color.first, prop.color.second, prop.color.third)
                val (pVbo, pCount) = when {
                    prop.label.contains("Vase", ignoreCase = true) -> vaseVbo
                    prop.label.contains("Kettle", ignoreCase = true) -> kettleVbo
                    else -> radioVbo
                }
                drawVbo(pVbo, pCount, modelMatrix)
            }

            // Collectible Items (hidden cleanly until parent container is opened)
            for (item in engine.world.items) {
                if (item.isCollected) continue
                val cid = item.containerId
                if (cid != null) {
                    if (cid == "well_bucket" && !engine.world.well.isCranked) continue
                    val drawerSlide = engine.world.drawers.find { it.id == cid }?.currentSlide
                    if (drawerSlide != null && drawerSlide < 0.04f) continue
                    val doorDelta = engine.world.doors.find { it.id == cid }?.let {
                        kotlin.math.abs(it.currentYawDeg - it.closedYawDeg)
                    }
                    if (doorDelta != null && doorDelta < 6f) continue
                    val cabDelta = engine.world.cabinets.find { it.id == cid }?.let {
                        kotlin.math.abs(it.currentYawDeg - it.closedYawDeg)
                    }
                    if (cabDelta != null && cabDelta < 6f) continue
                }
                val (vbo, vCount) = itemVbos[item.type] ?: continue
                Matrix.setIdentityM(modelMatrix, 0)
                val bobY = sin(item.bobPhase) * 0.03f
                Matrix.translateM(modelMatrix, 0, item.position.x, item.position.y + bobY, item.position.z)
                Matrix.rotateM(modelMatrix, 0, item.bobPhase * 32f, 0f, 1f, 0f)
                GLES20.glUniform3f(shader.uTintLoc, 1f, 1f, 1f)
                drawVbo(vbo, vCount, modelMatrix)
            }

            // Active Thrown Projectile Items
            for (thrown in engine.thrownItems) {
                val (vbo, vCount) = itemVbos[thrown.type] ?: continue
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, thrown.pos.x, thrown.pos.y, thrown.pos.z)
                Matrix.rotateM(modelMatrix, 0, thrown.spinDeg, 1f, 0.7f, 0.3f)
                GLES20.glUniform3f(shader.uTintLoc, 1.08f, 1.08f, 1.08f)
                drawVbo(vbo, vCount, modelMatrix)
            }
        }

        // 2. Render Articulated Anatomical Haseeb Character with his Photo Atlas
        if (haseebSnap.isActive) {
            drawHaseebCharacter(haseebSnap)
        }

        // 3. Render Held Item Viewmodel
        if (heldItem != null && !hideViewmodel) {
            val (vbo, vCount) = itemVbos[heldItem] ?: return
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, houseTextureId)
            GLES20.glClear(GLES20.GL_DEPTH_BUFFER_BIT)
            Matrix.setIdentityM(viewMatrix, 0)
            Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

            GLES20.glUniform3f(shader.uCameraPosLoc, 0f, 0f, 0f)
            GLES20.glUniform3f(shader.uFlashDirLoc, 0f, 0f, -1f)
            GLES20.glUniform1f(shader.uFlashOnLoc, 1f)

            Matrix.setIdentityM(modelMatrix, 0)
            val swayX = cos(engine.walkBobPhase * 0.5f) * 0.014f
            val swayY = sin(engine.walkBobPhase) * 0.012f
            Matrix.translateM(modelMatrix, 0, 0.25f + swayX, -0.22f + swayY, -0.52f)
            Matrix.rotateM(modelMatrix, 0, -28f, 0f, 1f, 0f)
            Matrix.rotateM(modelMatrix, 0, 18f, 1f, 0f, 0f)
            Matrix.scaleM(modelMatrix, 0, 0.72f, 0.72f, 0.72f)
            GLES20.glUniform3f(shader.uTintLoc, 1.1f, 1.1f, 1.1f)
            drawVbo(vbo, vCount, modelMatrix)
        }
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
        val legSwing = if (isMoving) sin(snap.walkCycle) * 34f else 0f
        val armSwing = if (isMoving) sin(snap.walkCycle) * 28f else 0f
        val bodyBob = if (isMoving) kotlin.math.abs(sin(snap.walkCycle)) * 0.036f else 0f
        val creepyHunch = if (snap.aiState == HaseebAiState.STUNNED) 26f else snap.bodyLeanDeg
        val strikeTwist = if (snap.aiState == HaseebAiState.KNOCKING_OUT_PLAYER) snap.knockoutSwingDeg * 0.28f else 0f

        // Base character transform at floor position
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, snap.position.x, snap.position.y + bodyBob, snap.position.z)
        Matrix.rotateM(modelMatrix, 0, snap.yawDeg + strikeTwist, 0f, 1f, 0f)

        // Torso with creepy forward hunch / knockout lunge / hide-peering bend / stunned slump
        System.arraycopy(modelMatrix, 0, subMatrix, 0, 16)
        Matrix.translateM(subMatrix, 0, 0f, 0.78f, 0f)
        Matrix.rotateM(subMatrix, 0, creepyHunch, 1f, 0f, 0f)
        drawVbo(haseebTorsoVbo.first, haseebTorsoVbo.second, subMatrix)

        // Head (mounted slightly forward with neck hunch + eerie look / peering tilt)
        val headOffsetZ = 0.05f + creepyHunch * 0.008f
        System.arraycopy(modelMatrix, 0, subMatrix, 0, 16)
        Matrix.translateM(subMatrix, 0, 0f, 1.44f, headOffsetZ)
        Matrix.rotateM(subMatrix, 0, snap.headShakeDeg, 0f, 1f, 0f)
        when (snap.aiState) {
            HaseebAiState.WAITING_AT_HIDE -> Matrix.rotateM(subMatrix, 0, 16f, 1f, 0f, 0f)
            HaseebAiState.STUNNED -> Matrix.rotateM(subMatrix, 0, 28f, 1f, 0f, 0f)
            else -> Matrix.rotateM(subMatrix, 0, 4f, 0f, 0f, 1f)
        }
        drawVbo(haseebHeadVbo.first, haseebHeadVbo.second, subMatrix)

        // Left Arm (shoulder at x = -0.25, y = 1.38)
        System.arraycopy(modelMatrix, 0, subMatrix, 0, 16)
        Matrix.translateM(subMatrix, 0, -0.25f, 1.38f, headOffsetZ)
        when (snap.aiState) {
            HaseebAiState.BALCONY_THROW -> Matrix.rotateM(subMatrix, 0, snap.armThrowDeg, 1f, 0f, 0f)
            HaseebAiState.STUNNED -> {
                Matrix.rotateM(subMatrix, 0, 18f, 1f, 0f, 0f)
                Matrix.rotateM(subMatrix, 0, -16f, 0f, 0f, 1f)
            }
            HaseebAiState.WAITING_AT_HIDE -> {
                Matrix.rotateM(subMatrix, 0, -48f, 1f, 0f, 0f)
                Matrix.rotateM(subMatrix, 0, -14f, 0f, 1f, 0f)
            }
            HaseebAiState.KNOCKING_OUT_PLAYER -> {
                Matrix.rotateM(subMatrix, 0, -68f, 1f, 0f, 0f)
                Matrix.rotateM(subMatrix, 0, -24f, 0f, 1f, 0f)
            }
            HaseebAiState.CHASING -> Matrix.rotateM(subMatrix, 0, -76f, 1f, 0f, 0f)
            else -> Matrix.rotateM(subMatrix, 0, armSwing, 1f, 0f, 0f)
        }
        drawVbo(haseebLeftArmVbo.first, haseebLeftArmVbo.second, subMatrix)

        // Right Arm (shoulder at x = +0.25, y = 1.38)
        System.arraycopy(modelMatrix, 0, subMatrix, 0, 16)
        Matrix.translateM(subMatrix, 0, 0.25f, 1.38f, headOffsetZ)
        when (snap.aiState) {
            HaseebAiState.BALCONY_THROW -> Matrix.rotateM(subMatrix, 0, snap.armThrowDeg, 1f, 0f, 0f)
            HaseebAiState.STUNNED -> {
                Matrix.rotateM(subMatrix, 0, 16f, 1f, 0f, 0f)
                Matrix.rotateM(subMatrix, 0, 18f, 0f, 0f, 1f)
            }
            HaseebAiState.WAITING_AT_HIDE -> {
                Matrix.rotateM(subMatrix, 0, -66f, 1f, 0f, 0f)
                Matrix.rotateM(subMatrix, 0, 18f, 0f, 1f, 0f)
            }
            HaseebAiState.KNOCKING_OUT_PLAYER -> {
                Matrix.rotateM(subMatrix, 0, -96f, 1f, 0f, 0f)
                Matrix.rotateM(subMatrix, 0, snap.knockoutSwingDeg, 0f, 1f, 0f)
            }
            HaseebAiState.CHASING -> Matrix.rotateM(subMatrix, 0, -76f - armSwing * 0.35f, 1f, 0f, 0f)
            else -> Matrix.rotateM(subMatrix, 0, -armSwing, 1f, 0f, 0f)
        }
        drawVbo(haseebRightArmVbo.first, haseebRightArmVbo.second, subMatrix)

        // Left Leg (hip at x = -0.10, y = 0.78)
        System.arraycopy(modelMatrix, 0, subMatrix, 0, 16)
        Matrix.translateM(subMatrix, 0, -0.10f, 0.78f, 0f)
        Matrix.rotateM(subMatrix, 0, legSwing, 1f, 0f, 0f)
        drawVbo(haseebLeftLegVbo.first, haseebLeftLegVbo.second, subMatrix)

        // Right Leg (hip at x = +0.10, y = 0.78)
        System.arraycopy(modelMatrix, 0, subMatrix, 0, 16)
        Matrix.translateM(subMatrix, 0, 0.10f, 0.78f, 0f)
        Matrix.rotateM(subMatrix, 0, -legSwing, 1f, 0f, 0f)
        drawVbo(haseebRightLegVbo.first, haseebRightLegVbo.second, subMatrix)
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
        GLES20.glVertexAttribPointer(shader.aNormalLoc, 3, GLES20.GL_FLOAT, false, stride, 3 * 4)

        GLES20.glEnableVertexAttribArray(shader.aUvLoc)
        GLES20.glVertexAttribPointer(shader.aUvLoc, 2, GLES20.GL_FLOAT, false, stride, 6 * 4)

        GLES20.glEnableVertexAttribArray(shader.aColorLoc)
        GLES20.glVertexAttribPointer(shader.aColorLoc, 3, GLES20.GL_FLOAT, false, stride, 8 * 4)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, vertexCount)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
    }

    private fun uploadStaticHouseMesh() {
        val currentWorld = engine.world
        builtWorldRef = currentWorld
        if (staticVboId != 0) GLES20.glDeleteBuffers(1, intArrayOf(staticVboId), 0)
        val verts = currentWorld.staticVertices
        staticVertexCount = verts.size / 11
        staticVboId = createVbo(verts)
    }

    private fun uploadUnitBoxMeshes() {
        val mahog = LowPolyMeshBuilder().apply {
            addBox(0f, 0f, 0f, 1f, 1f, 1f, 1f, 1f, 1f, TextureAtlasBuilder.TILE_MAHOGANY, 0.08f)
        }
        unitBoxVertexCount = mahog.vertexCount
        mahoganyBoxVboId = createVbo(mahog.toFloatArray())

        val solid = LowPolyMeshBuilder().apply {
            addBox(0f, 0f, 0f, 1f, 1f, 1f, 1f, 1f, 1f, TextureAtlasBuilder.TILE_WHITE_SOLID, 0.08f)
        }
        solidBoxVboId = createVbo(solid.toFloatArray())

        // Hollow 5-sided open-top unit drawer tray (-0.5..0.5 in X/Y/Z) so items inside are visibly cradled
        val tray = LowPolyMeshBuilder().apply {
            addBox(-0.50f, -0.50f, -0.50f, 0.50f, -0.32f, 0.50f, 0.84f, 0.80f, 0.76f, TextureAtlasBuilder.TILE_OAK_FLOOR, 0.06f)
            addBox(-0.41f, -0.32f, -0.41f, 0.41f, -0.29f, 0.41f, 0.48f, 0.40f, 0.34f, TextureAtlasBuilder.TILE_OAK_FLOOR, 0.02f)
            addBox(-0.50f, -0.32f, -0.50f, -0.42f, 0.50f, 0.50f, 0.96f, 0.94f, 0.92f, TextureAtlasBuilder.TILE_MAHOGANY, 0.08f)
            addBox(0.42f, -0.32f, -0.50f, 0.50f, 0.50f, 0.50f, 0.96f, 0.94f, 0.92f, TextureAtlasBuilder.TILE_MAHOGANY, 0.08f)
            addBox(-0.42f, -0.32f, -0.50f, 0.42f, 0.50f, -0.42f, 1.0f, 1.0f, 1.0f, TextureAtlasBuilder.TILE_MAHOGANY, 0.08f)
            addBox(-0.42f, -0.32f, 0.42f, 0.42f, 0.50f, 0.50f, 1.0f, 1.0f, 1.0f, TextureAtlasBuilder.TILE_MAHOGANY, 0.08f)
        }
        drawerTrayVbo = createVbo(tray.toFloatArray()) to tray.vertexCount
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
            // Outer flanged steel cabinet back & recessed inner chassis
            addBox(-0.46f, -0.46f, -0.14f, 0.46f, 0.46f, 0.02f, 0.30f, 0.33f, 0.37f, TextureAtlasBuilder.TILE_METAL)
            addBox(-0.40f, -0.40f, -0.16f, 0.40f, 0.40f, -0.14f, 0.16f, 0.18f, 0.21f, TextureAtlasBuilder.TILE_METAL)
            // Outer bezel trim strips
            addBox(-0.48f, 0.41f, -0.17f, 0.48f, 0.48f, -0.13f, 0.42f, 0.45f, 0.50f, TextureAtlasBuilder.TILE_METAL)
            addBox(-0.48f, -0.48f, -0.17f, 0.48f, -0.41f, -0.13f, 0.42f, 0.45f, 0.50f, TextureAtlasBuilder.TILE_METAL)
            addBox(-0.48f, -0.41f, -0.17f, -0.41f, 0.41f, -0.13f, 0.42f, 0.45f, 0.50f, TextureAtlasBuilder.TILE_METAL)
            addBox(0.41f, -0.41f, -0.17f, 0.48f, 0.41f, -0.13f, 0.42f, 0.45f, 0.50f, TextureAtlasBuilder.TILE_METAL)
            // Swung-open steel cabinet door on left hinge + yellow high-voltage badge
            addBox(-0.48f, -0.43f, -0.42f, -0.44f, 0.43f, -0.15f, 0.38f, 0.42f, 0.46f, TextureAtlasBuilder.TILE_METAL)
            addBox(-0.438f, 0.04f, -0.35f, -0.432f, 0.25f, -0.20f, 0.94f, 0.76f, 0.14f, TextureAtlasBuilder.TILE_LAMP_GLOW)
            // Steel ceiling conduit riser + junction bushing
            addCylinder(-0.14f, 0.46f, -0.06f, 0.035f, 0.95f, 8, 0.48f, 0.52f, 0.56f, TextureAtlasBuilder.TILE_METAL)
            addCylinder(0.14f, 0.46f, -0.06f, 0.030f, 0.95f, 8, 0.48f, 0.52f, 0.56f, TextureAtlasBuilder.TILE_METAL)
            // Porcelain fuse socket cradle + copper spring jaws (left bay)
            addBox(-0.26f, -0.16f, -0.20f, 0.02f, 0.18f, -0.15f, 0.90f, 0.89f, 0.84f, TextureAtlasBuilder.TILE_BATHROOM)
            addBox(-0.19f, 0.09f, -0.26f, -0.05f, 0.14f, -0.20f, 0.88f, 0.56f, 0.24f, TextureAtlasBuilder.TILE_METAL)
            addBox(-0.19f, -0.13f, -0.26f, -0.05f, -0.08f, -0.20f, 0.88f, 0.56f, 0.24f, TextureAtlasBuilder.TILE_METAL)
            // Analog voltage dial & busbar plate (right bay)
            addBox(0.08f, 0.06f, -0.17f, 0.28f, 0.24f, -0.15f, 0.88f, 0.86f, 0.76f, TextureAtlasBuilder.TILE_BATHROOM)
            addBox(0.10f, -0.24f, -0.19f, 0.26f, -0.02f, -0.15f, 0.22f, 0.24f, 0.28f, TextureAtlasBuilder.TILE_METAL)
        }
        breakerBodyVbo = createVbo(breaker.toFloatArray()) to breaker.vertexCount

        // Breaker Knife-Switch Lever Handle (pivots at origin)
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
            // 3x3 raised buttons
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

        // Sculpted Ceramic Vase
        val vase = LowPolyMeshBuilder().apply {
            addTaperedCylinder(0f, 0.0f, 0f, 0.09f, 0.16f, 0.20f, 12, 0.95f, 0.95f, 0.95f, TextureAtlasBuilder.TILE_BATHROOM)
            addTaperedCylinder(0f, 0.20f, 0f, 0.16f, 0.07f, 0.18f, 12, 0.90f, 0.92f, 0.96f, TextureAtlasBuilder.TILE_BATHROOM)
            addTaperedCylinder(0f, 0.38f, 0f, 0.07f, 0.095f, 0.10f, 12, 0.96f, 0.96f, 0.98f, TextureAtlasBuilder.TILE_BATHROOM)
        }
        vaseVbo = createVbo(vase.toFloatArray()) to vase.vertexCount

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

        // Bear Trap Open (jaws spread flat with serrated metal ring & pan trigger)
        val trapOpen = LowPolyMeshBuilder().apply {
            addCylinder(0f, 0f, 0f, 0.28f, 0.024f, 12, 0.34f, 0.36f, 0.40f, TextureAtlasBuilder.TILE_METAL)
            addCylinder(0f, 0.024f, 0f, 0.10f, 0.015f, 10, 0.65f, 0.22f, 0.20f, TextureAtlasBuilder.TILE_METAL)
            addBox(-0.28f, 0.02f, -0.26f, 0.28f, 0.06f, -0.20f, 0.62f, 0.65f, 0.70f, TextureAtlasBuilder.TILE_METAL)
            addBox(-0.28f, 0.02f, 0.20f, 0.28f, 0.06f, 0.26f, 0.62f, 0.65f, 0.70f, TextureAtlasBuilder.TILE_METAL)
        }
        bearTrapOpenVbo = createVbo(trapOpen.toFloatArray()) to trapOpen.vertexCount

        // Bear Trap Snapped Shut (jaws clamped up at center)
        val trapClosed = LowPolyMeshBuilder().apply {
            addCylinder(0f, 0f, 0f, 0.24f, 0.024f, 12, 0.30f, 0.32f, 0.35f, TextureAtlasBuilder.TILE_METAL)
            addBox(-0.24f, 0.024f, -0.06f, 0.24f, 0.14f, 0.06f, 0.72f, 0.28f, 0.26f, TextureAtlasBuilder.TILE_METAL)
        }
        bearTrapClosedVbo = createVbo(trapClosed.toFloatArray()) to trapClosed.vertexCount

        // Wishing Well Bucket + Rope
        val bucket = LowPolyMeshBuilder().apply {
            addTaperedCylinder(0f, -0.22f, 0f, 0.15f, 0.20f, 0.26f, 10, 0.56f, 0.40f, 0.28f, TextureAtlasBuilder.TILE_MAHOGANY)
            addCylinder(0f, 0.04f, 0f, 0.015f, 1.25f, 6, 0.72f, 0.64f, 0.46f, TextureAtlasBuilder.TILE_OAK_FLOOR)
        }
        wellBucketVbo = createVbo(bucket.toFloatArray()) to bucket.vertexCount
    }

    private fun uploadItemMeshes() {
        for (type in ItemType.entries) {
            val b = LowPolyMeshBuilder()
            val (r, g, bl) = type.colorRgb
            when (type) {
                ItemType.PADLOCK_KEY, ItemType.SAFE_KEY, ItemType.GATE_KEY -> {
                    // Ornate key bow ring, fluted stem, collar, and 3-tooth bitted blade
                    b.addEllipticalTapered(0f, 0.0f, 0f, 0.062f, 0.018f, 0.062f, 0.018f, 0.045f, 12, r, g, bl, TextureAtlasBuilder.TILE_METAL)
                    b.addCylinder(0f, 0.045f, 0f, 0.024f, 0.022f, 10, r * 0.9f, g * 0.9f, bl * 0.9f, TextureAtlasBuilder.TILE_METAL)
                    b.addCylinder(0f, 0.067f, 0f, 0.014f, 0.22f, 8, r, g, bl, TextureAtlasBuilder.TILE_METAL)
                    b.addBox(0.014f, 0.20f, -0.010f, 0.056f, 0.225f, 0.010f, r, g, bl, TextureAtlasBuilder.TILE_METAL)
                    b.addBox(0.014f, 0.238f, -0.010f, 0.046f, 0.258f, 0.010f, r, g, bl, TextureAtlasBuilder.TILE_METAL)
                    b.addBox(0.014f, 0.268f, -0.010f, 0.066f, 0.288f, 0.010f, r, g, bl, TextureAtlasBuilder.TILE_METAL)
                }
                ItemType.CROWBAR -> {
                    // Hexagonal steel shaft + tapered pry wedge + 3-segment curved gooseneck claw
                    b.addCylinder(0f, 0.0f, 0f, 0.020f, 0.40f, 6, r, g, bl, TextureAtlasBuilder.TILE_METAL)
                    b.addBox(-0.022f, -0.03f, -0.016f, 0.022f, 0.01f, 0.016f, 0.72f, 0.74f, 0.78f, TextureAtlasBuilder.TILE_METAL)
                    b.addTaperedCylinder(0f, 0.40f, -0.02f, 0.020f, 0.018f, 0.065f, 6, r, g, bl, TextureAtlasBuilder.TILE_METAL)
                    b.addBox(-0.019f, 0.445f, -0.075f, 0.019f, 0.478f, -0.012f, 0.72f, 0.74f, 0.78f, TextureAtlasBuilder.TILE_METAL)
                    b.addBox(-0.018f, 0.395f, -0.105f, 0.018f, 0.455f, -0.068f, 0.76f, 0.78f, 0.82f, TextureAtlasBuilder.TILE_METAL)
                }
                ItemType.WRENCH -> {
                    // Heavy chrome-steel open-end wrench with knurled handle and U-shaped jaw
                    b.addBox(-0.022f, 0.0f, -0.010f, 0.022f, 0.28f, 0.010f, r, g, bl, TextureAtlasBuilder.TILE_METAL)
                    b.addBox(-0.014f, 0.04f, -0.013f, 0.014f, 0.22f, 0.013f, 0.46f, 0.50f, 0.56f, TextureAtlasBuilder.TILE_METAL)
                    b.addCylinder(0f, 0.29f, -0.012f, 0.052f, 0.024f, 10, r, g, bl, TextureAtlasBuilder.TILE_METAL)
                    b.addBox(-0.056f, 0.29f, -0.014f, -0.022f, 0.375f, 0.014f, r, g, bl, TextureAtlasBuilder.TILE_METAL)
                    b.addBox(0.022f, 0.29f, -0.014f, 0.056f, 0.375f, 0.014f, r, g, bl, TextureAtlasBuilder.TILE_METAL)
                }
                ItemType.FUSE -> {
                    // Brass end caps + ceramic insulator collars + glowing glass cylinder + inner copper filament
                    b.addCylinder(0f, 0.00f, 0f, 0.056f, 0.048f, 12, 0.90f, 0.74f, 0.28f, TextureAtlasBuilder.TILE_METAL)
                    b.addCylinder(0f, 0.048f, 0f, 0.050f, 0.016f, 12, 0.92f, 0.90f, 0.86f, TextureAtlasBuilder.TILE_BATHROOM)
                    b.addCylinder(0f, 0.064f, 0f, 0.042f, 0.115f, 12, r, g, bl, TextureAtlasBuilder.TILE_LAMP_GLOW)
                    b.addCylinder(0f, 0.064f, 0f, 0.011f, 0.115f, 6, 0.98f, 0.70f, 0.24f, TextureAtlasBuilder.TILE_METAL)
                    b.addCylinder(0f, 0.179f, 0f, 0.050f, 0.016f, 12, 0.92f, 0.90f, 0.86f, TextureAtlasBuilder.TILE_BATHROOM)
                    b.addCylinder(0f, 0.195f, 0f, 0.056f, 0.048f, 12, 0.90f, 0.74f, 0.28f, TextureAtlasBuilder.TILE_METAL)
                }
                ItemType.CUTTING_PLIERS -> {
                    // Flared cushioned handles + heavy steel pivot hub + sharp bevel jaws
                    b.addTaperedCylinder(-0.042f, 0.0f, 0f, 0.016f, 0.018f, 0.16f, 8, r, g, bl, TextureAtlasBuilder.TILE_METAL)
                    b.addTaperedCylinder(0.042f, 0.0f, 0f, 0.016f, 0.018f, 0.16f, 8, r, g, bl, TextureAtlasBuilder.TILE_METAL)
                    b.addBox(-0.045f, 0.15f, -0.014f, -0.012f, 0.19f, 0.014f, 0.65f, 0.68f, 0.74f, TextureAtlasBuilder.TILE_METAL)
                    b.addBox(0.012f, 0.15f, -0.014f, 0.045f, 0.19f, 0.014f, 0.65f, 0.68f, 0.74f, TextureAtlasBuilder.TILE_METAL)
                    b.addCylinder(0f, 0.185f, -0.018f, 0.034f, 0.036f, 10, 0.76f, 0.78f, 0.84f, TextureAtlasBuilder.TILE_METAL)
                    b.addBox(-0.026f, 0.215f, -0.012f, -0.004f, 0.305f, 0.012f, 0.82f, 0.84f, 0.90f, TextureAtlasBuilder.TILE_METAL)
                    b.addBox(0.004f, 0.215f, -0.012f, 0.026f, 0.305f, 0.012f, 0.82f, 0.84f, 0.90f, TextureAtlasBuilder.TILE_METAL)
                }
                ItemType.PEPPER_SPRAY -> {
                    // Pressurized tactical canister + crimson label band + flip-top nozzle actuator
                    b.addCylinder(0f, 0.0f, 0f, 0.044f, 0.18f, 12, r, g, bl, TextureAtlasBuilder.TILE_METAL)
                    b.addCylinder(0f, 0.04f, 0f, 0.0455f, 0.09f, 12, 0.16f, 0.16f, 0.18f, TextureAtlasBuilder.TILE_METAL)
                    b.addTaperedCylinder(0f, 0.18f, 0f, 0.044f, 0.032f, 0.035f, 10, 0.20f, 0.20f, 0.22f, TextureAtlasBuilder.TILE_METAL)
                    b.addBox(-0.022f, 0.215f, -0.022f, 0.022f, 0.25f, 0.032f, 0.94f, 0.34f, 0.14f, TextureAtlasBuilder.TILE_METAL)
                }
                ItemType.SHOCK_TASER -> {
                    // Stun gun body + ergonomic grip + twin steel prongs + glowing arc tip
                    b.addBox(-0.030f, 0.0f, -0.038f, 0.030f, 0.13f, 0.024f, 0.18f, 0.20f, 0.26f, TextureAtlasBuilder.TILE_METAL)
                    b.addBox(-0.034f, 0.11f, -0.14f, 0.034f, 0.185f, 0.042f, r, g, bl, TextureAtlasBuilder.TILE_METAL)
                    b.addCylinder(-0.018f, 0.148f, -0.185f, 0.008f, 0.05f, 6, 0.84f, 0.88f, 0.92f, TextureAtlasBuilder.TILE_METAL)
                    b.addCylinder(0.018f, 0.148f, -0.185f, 0.008f, 0.05f, 6, 0.84f, 0.88f, 0.92f, TextureAtlasBuilder.TILE_METAL)
                    b.addRoundedDome(0f, 0.15f, -0.185f, 0.018f, 0.014f, 0.014f, 2, 8, 0.45f, 0.95f, 1.0f, TextureAtlasBuilder.TILE_LAMP_GLOW)
                }
            }
            itemVbos[type] = createVbo(b.toFloatArray()) to b.vertexCount
        }
    }

    private fun uploadHaseebMeshes() {
        val parts = HaseebCharacterMesh.buildAllParts()
        haseebHeadVbo = createVbo(parts.head) to (parts.head.size / 11)
        haseebTorsoVbo = createVbo(parts.torso) to (parts.torso.size / 11)
        haseebLeftArmVbo = createVbo(parts.leftArm) to (parts.leftArm.size / 11)
        haseebRightArmVbo = createVbo(parts.rightArm) to (parts.rightArm.size / 11)
        haseebLeftLegVbo = createVbo(parts.leftLeg) to (parts.leftLeg.size / 11)
        haseebRightLegVbo = createVbo(parts.rightLeg) to (parts.rightLeg.size / 11)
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
