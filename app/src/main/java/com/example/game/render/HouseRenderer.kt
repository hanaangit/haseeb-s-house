package com.example.game.render

import android.content.Context
import android.graphics.BitmapFactory
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.opengl.Matrix
import com.example.game.hooks.HaseebAiState
import com.example.game.hooks.HaseebSnapshot
import com.example.game.model.DoorEntity
import com.example.game.model.DoorLockType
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
import kotlin.math.sqrt

import android.os.Handler
import android.os.Looper
import java.util.concurrent.atomic.AtomicBoolean

class HouseRenderer(
    private val context: Context,
    private val engine: HouseEngine,
    private val onTickFrame: (Float) -> Unit,
    private val onFirstFrameRendered: () -> Unit = {},
    private val qualityProfile: QualityProfile = QualityProfile.BALANCED,
    private val adaptiveController: AdaptiveResolutionController? = null
) : GLSurfaceView.Renderer {

    private val firstFrameReported = AtomicBoolean(false)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var maxGlTextureSize = 1024
    private var surfaceReady = false

    private data class StaticBatchVbo(
        val materialId: Int,
        val vboId: Int,
        val vertexCount: Int,
        val minX: Float,
        val minY: Float,
        val minZ: Float,
        val maxX: Float,
        val maxY: Float,
        val maxZ: Float,
        val permanent: Boolean = false
    )

    private data class DrawerBatchVbo(
        val woodVboId: Int,
        val woodVertCount: Int,
        val metalVboId: Int,
        val metalVertCount: Int,
        val useOakTex: Boolean
    )

    private data class ManorLightDef(
        val x: Float,
        val y: Float,
        val z: Float,
        val radius: Float,
        val r: Float,
        val g: Float,
        val b: Float,
        val spec: Float,
        val isOutdoor: Boolean,
        val flickerSpeed: Float,
        val flickerAmp: Float,
        val minX: Float,
        val minY: Float,
        val minZ: Float,
        val maxX: Float,
        val maxY: Float,
        val maxZ: Float,
        val permanent: Boolean = false
    )

    private class DoorSnap {
        var hx = 0f
        var hy = 0f
        var hz = 0f
        var yaw = 0f
        var closedYaw = 0f
        var width = 0.9f
        var height = 2.1f
        var thickness = 0.06f
        var lockType = DoorLockType.NONE
        var r = 1f
        var g = 1f
        var b = 1f
    }

    private class DrawerSnap {
        var bx = 0f
        var by = 0f
        var bz = 0f
        var sx = 0f
        var sy = 0f
        var sz = 0f
        var slide = 0f
        var width = 0.6f
        var height = 0.25f
        var depth = 0.5f
        var woodVbo = 0
        var woodVerts = 0
        var metalVbo = 0
        var metalVerts = 0
        var useOak = false
    }

    private class TrapSnap {
        var x = 0f
        var y = 0f
        var z = 0f
        var triggered = false
        var visible = false
    }

    private class NoisePropSnap {
        var x = 0f
        var y = 0f
        var z = 0f
        var tilt = 0f
        var knockYaw = 0f
        var r = 1f
        var g = 1f
        var b = 1f
        var kind = 0 // 0=vase, 1=kettle, 2=radio
    }

    private class ItemSnap {
        var type = ItemType.PADLOCK_KEY
        var x = 0f
        var y = 0f
        var z = 0f
        var yaw = 0f
        var pitch = 0f
        var roll = 0f
        var spin = 0f
        var centerLocalY = 0f
        var visible = false
    }

    private class ThrownSnap {
        var type = ItemType.PADLOCK_KEY
        var x = 0f
        var y = 0f
        var z = 0f
        var yaw = 0f
        var pitch = 0f
        var roll = 0f
        var barrelSpin = 0f
        var centerLocalY = 0f
    }

    private lateinit var shader: HouseShader

    private var houseAtlasTextureId = 0
    private var haseebTextureId = 0
    private var hammerTextureId = 0
    private var hammerUsesFlatGlb = false
    private var materialTextures: Map<Int, Int> = emptyMap()
    private var mudTexId = 0
    private var gravelTexId = 0

    private val staticBatchVbos = ArrayList<StaticBatchVbo>(24)
    private val blendBatchVbos = ArrayList<StaticBatchVbo>(8)
    private val drawerBatchVbos = ArrayList<DrawerBatchVbo>(32)

    // 0..1 cornered box meshes (for plank / bolt bar / sculpted doors)
    private var unitBoxVertexCount = 0
    private var doorPanelBoxVboId = 0
    private var mahoganyBoxVboId = 0
    private var solidBoxVboId = 0
    private var sculptedWoodDoorVbo = 0 to 0
    private var sculptedFrontExitDoorVbo = 0 to 0
    private var sculptedIronGateVbo = 0 to 0
    private var sculptedSafeDoorVbo = 0 to 0
    private var leverHandleVbo = 0 to 0
    private var frontPlankVbo = 0 to 0
    private var gateLatchBarVbo = 0 to 0

    // -0.5..0.5 centered unit box mesh (fallback)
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
    private var wellRopeVbo = 0 to 0
    private var wellWindlassVbo = 0 to 0
    private var breakerBodyVbo = 0 to 0
    private var breakerSwitchVbo = 0 to 0
    private var statusBulbVbo = 0 to 0
    private var keypadUnitVbo = 0 to 0
    private var wireIntactVbo = 0 to 0
    private var wireCutVbo = 0 to 0

    private val itemVbos = HashMap<ItemType, Pair<Int, Int>>()
    private val itemOutlineVbos = HashMap<ItemType, Pair<Int, Int>>()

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

    // Pre-allocated scratch matrices & frustum planes to eliminate per-frame GC churn
    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val invViewMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val subMatrix = FloatArray(16)
    private val jointMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val frustumPlanes = FloatArray(24)

    // Pre-allocated 8-light uniform buffers + room bounds
    private val lightPosRadBuf = FloatArray(HouseShader.MAX_ACTIVE_LIGHTS * 4)
    private val lightColorBuf = FloatArray(HouseShader.MAX_ACTIVE_LIGHTS * 4)
    private val lightBoundsMinBuf = FloatArray(HouseShader.MAX_ACTIVE_LIGHTS * 4)
    private val lightBoundsMaxBuf = FloatArray(HouseShader.MAX_ACTIVE_LIGHTS * 4)
    private val selectedLightIndices = IntArray(HouseShader.MAX_ACTIVE_LIGHTS)
    private val selectedLightScores = FloatArray(HouseShader.MAX_ACTIVE_LIGHTS)

    // Pre-indexed world container maps & zero-alloc snapshot pools
    private val drawerById = HashMap<String, com.example.game.model.DrawerEntity>(32)
    private val doorById = HashMap<String, DoorEntity>(32)
    private val cabinetById = HashMap<String, DoorEntity>(32)
    private val doorSnaps = ArrayList<DoorSnap>(32)
    private val cabinetSnaps = ArrayList<DoorSnap>(32)
    private val drawerSnaps = ArrayList<DrawerSnap>(32)
    private val trapSnaps = ArrayList<TrapSnap>(12)
    private val noisePropSnaps = ArrayList<NoisePropSnap>(16)
    private val itemSnaps = ArrayList<ItemSnap>(32)
    private val thrownSnapPool = ArrayList<ThrownSnap>(8)
    private var activeThrownCount = 0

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
    private var lastIsTerrain = -1f
    private var lastIsSky = -1f
    private var lastEmissive = -1f
    private var lastIsWater = -1f
    private var lastUseBakedLight = -1f
    private var lastPickupGlow = -1f
    private var lastOutlineExtrude = -1f
    private var lastBoundVbo = -1
    private var lightFadeWeights = FloatArray(0)
    private val lightCandidateOrder = IntArray(HouseShader.MAX_ACTIVE_LIGHTS)
    private val lightCandidateScores = FloatArray(HouseShader.MAX_ACTIVE_LIGHTS)

    private val allocatedVboIds = ArrayList<Int>(96)
    private val allocatedTextureIds = ArrayList<Int>(40)
    private var cachedVaseVerts36: FloatArray? = null

    private val manorLights = arrayOf(
        // Ground Floor — each light originates from a real fixture and stays bounded to its room
        ManorLightDef(0.0f, 2.34f, 5.70f, 7.8f, 1.06f, 0.84f, 0.54f, 0.20f, false, 3.1f, 0.025f, -3.20f, -0.11f, -9.00f, 3.20f, 2.89f, 9.50f),          // 1. Foyer chandelier
        ManorLightDef(0.0f, 2.34f, -4.80f, 7.6f, 1.00f, 0.80f, 0.50f, 0.18f, false, 4.1f, 0.03f, -3.20f, -0.11f, -9.00f, 3.20f, 2.89f, 9.50f),          // 2. North hallway pendant
        ManorLightDef(-1.30f, 2.43f, 0.70f, 7.8f, 1.06f, 0.84f, 0.52f, 0.16f, false, 0.0f, 0.0f, -3.20f, -0.15f, -2.20f, -1.02f, 5.40f, 4.20f, permanent = true),       // 3. Foyer stairwell wall sconce (permanent)
        ManorLightDef(-7.20f, 2.34f, 5.10f, 7.4f, 1.06f, 0.84f, 0.52f, 0.20f, false, 2.2f, 0.025f, -11.50f, -0.11f, 1.20f, -3.20f, 2.89f, 9.50f),       // 4. Living room pendant
        ManorLightDef(-9.95f, 0.46f, 5.10f, 5.2f, 1.14f, 0.58f, 0.22f, 0.14f, false, 7.2f, 0.08f, -11.50f, -0.11f, 1.20f, -3.20f, 2.89f, 9.50f),        // 5. Fireplace hearth embers
        ManorLightDef(6.60f, 2.34f, 5.20f, 7.4f, 1.06f, 0.86f, 0.56f, 0.20f, false, 3.4f, 0.025f, 3.20f, -0.11f, 1.20f, 11.50f, 2.89f, 9.50f),          // 6. Kitchen chandelier
        ManorLightDef(10.82f, 2.00f, 5.37f, 4.6f, 1.08f, 0.90f, 0.62f, 0.16f, false, 2.1f, 0.02f, 3.20f, -0.11f, 1.20f, 11.50f, 2.89f, 9.50f),          // 7. Kitchen range hood light
        ManorLightDef(-7.20f, 2.34f, -4.40f, 7.2f, 1.00f, 0.92f, 0.78f, 0.18f, false, 2.6f, 0.02f, -11.50f, -0.11f, -9.00f, -3.20f, 2.89f, 1.20f),      // 8. Bathroom ceiling pendant
        ManorLightDef(-11.15f, 2.06f, -0.55f, 5.8f, 0.98f, 0.92f, 0.78f, 0.16f, false, 1.9f, 0.02f, -11.50f, -0.11f, -9.00f, -3.20f, 2.89f, 1.20f),     // 9. Bathroom vanity sconces
        ManorLightDef(7.30f, 2.34f, -4.50f, 7.4f, 1.04f, 0.82f, 0.52f, 0.18f, false, 2.8f, 0.025f, 3.20f, -0.11f, -9.00f, 11.50f, 2.89f, 1.20f),         // 10. Study ceiling pendant
        ManorLightDef(11.24f, 2.23f, -2.35f, 5.6f, 1.04f, 0.82f, 0.50f, 0.15f, false, 3.0f, 0.025f, 3.20f, -0.11f, -9.00f, 11.50f, 2.89f, 1.20f),        // 11. Study East sconce
        // Second Floor
        ManorLightDef(0.0f, 5.58f, 6.00f, 8.2f, 1.04f, 0.84f, 0.54f, 0.18f, false, 3.6f, 0.025f, -4.60f, 2.89f, -9.00f, 4.60f, 6.14f, 9.50f),           // 12. Upper hall chandelier
        ManorLightDef(0.0f, 5.58f, -4.50f, 8.2f, 1.02f, 0.82f, 0.52f, 0.18f, false, 3.2f, 0.025f, -4.60f, 2.89f, -9.00f, 4.60f, 6.14f, 9.50f),          // 13. Upper north hallway pendant
        ManorLightDef(-8.00f, 5.58f, 4.80f, 7.4f, 1.04f, 0.82f, 0.52f, 0.18f, false, 2.7f, 0.025f, -11.50f, 2.89f, -1.00f, -4.60f, 6.14f, 9.50f),       // 14. Master bedroom pendant
        ManorLightDef(8.00f, 5.58f, 4.80f, 7.4f, 1.02f, 0.82f, 0.52f, 0.18f, false, 2.4f, 0.025f, 4.60f, 2.89f, -1.00f, 11.50f, 6.14f, 9.50f),          // 15. Guest bedroom pendant
        ManorLightDef(-8.00f, 5.58f, -5.00f, 7.4f, 1.00f, 0.80f, 0.50f, 0.18f, false, 4.5f, 0.03f, -11.50f, 2.89f, -9.00f, -4.60f, 6.14f, -1.00f),      // 16. Nursery pendant
        ManorLightDef(8.00f, 5.58f, -5.00f, 7.4f, 1.04f, 0.84f, 0.54f, 0.18f, false, 3.9f, 0.03f, 4.60f, 2.89f, -9.00f, 11.50f, 6.14f, -1.00f),         // 17. Attic workshop pendant
        // Basement Cellar
        ManorLightDef(-1.50f, -0.68f, -2.50f, 7.6f, 0.96f, 0.80f, 0.56f, 0.18f, false, 5.8f, 0.045f, -6.00f, -3.11f, -9.00f, 6.00f, -0.11f, 2.00f),     // 18. Cellar west pendant
        ManorLightDef(3.80f, -0.68f, -4.80f, 7.6f, 0.96f, 0.78f, 0.54f, 0.18f, false, 4.9f, 0.045f, -6.00f, -3.11f, -9.00f, 6.00f, -0.11f, 2.00f),      // 19. Cellar east pendant
        ManorLightDef(-2.50f, -0.79f, 1.74f, 5.4f, 1.02f, 0.82f, 0.52f, 0.16f, false, 3.5f, 0.03f, -6.00f, -3.11f, -9.00f, 6.00f, -0.11f, 2.00f),       // 20. Cellar breaker sconce
        ManorLightDef(2.74f, -0.55f, -4.10f, 7.8f, 1.06f, 0.84f, 0.52f, 0.16f, false, 0.0f, 0.0f, 1.12f, -3.15f, -6.40f, 2.98f, 2.20f, -0.60f, permanent = true), // 21. Basement stairwell sconce (permanent)
        // Outdoor Porches, Balcony & Backyard Fixtures
        ManorLightDef(0.0f, 2.38f, 9.95f, 8.8f, 1.22f, 0.84f, 0.42f, 0.34f, true, 4.4f, 0.04f, -9.00f, -0.50f, 9.50f, 9.00f, 3.10f, 18.00f),            // 21. Front porch lantern
        ManorLightDef(0.0f, 5.65f, 9.95f, 7.8f, 1.18f, 0.84f, 0.44f, 0.30f, true, 3.8f, 0.035f, -6.00f, 2.89f, 9.50f, 6.00f, 6.50f, 16.00f),            // 22. Upper balcony hanging lantern
        ManorLightDef(0.0f, 2.38f, -9.35f, 8.8f, 1.20f, 0.82f, 0.40f, 0.34f, true, 4.8f, 0.04f, -11.80f, -0.50f, -19.00f, 11.80f, 4.00f, -9.00f),       // 23. Back porch lantern
        ManorLightDef(
            -2.05f,
            com.example.game.world.BackyardTerrain.heightAt(-2.05f, -11.8f) + 2.28f,
            -11.80f,
            9.8f, 1.16f, 0.80f, 0.42f, 0.32f, true, 5.2f, 0.05f, -11.80f, -0.50f, -20.00f, 11.80f, 6.00f, -9.00f
        ),                                                                                                                                              // 24. Backyard lamppost
        ManorLightDef(0.0f, 2.18f, -18.28f, 8.2f, 1.14f, 0.78f, 0.40f, 0.30f, true, 3.3f, 0.035f, -11.80f, -0.50f, -25.00f, 11.80f, 5.50f, -9.00f),     // 25. Gate arch lantern
        ManorLightDef(-8.30f, 2.04f, -15.40f, 5.2f, 1.06f, 0.84f, 0.52f, 0.18f, false, 4.0f, 0.035f, -10.40f, -0.10f, -17.40f, -6.20f, 2.80f, -13.40f)  // 26. Tool shed ceiling pendant
    )

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        surfaceReady = false
        releaseGlResources()

        maxGlTextureSize = TextureAtlasBuilder.queryMaxTextureSize()
        GLES20.glClearColor(0.022f, 0.026f, 0.044f, 1.0f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glCullFace(GLES20.GL_BACK)

        shader = HouseShader()
        if (lightFadeWeights.size != manorLights.size) {
            lightFadeWeights = FloatArray(manorLights.size)
        }
        houseAtlasTextureId = TextureAtlasBuilder.uploadHouseAtlasTexture(context, qualityProfile).also {
            if (it != 0) allocatedTextureIds.add(it)
        }
        materialTextures = TextureAtlasBuilder.uploadMaterialTextures(context, qualityProfile).also { map ->
            for (texId in map.values.distinct()) {
                if (texId != 0) allocatedTextureIds.add(texId)
            }
        }
        mudTexId = materialTextures[TextureAtlasBuilder.MAT_MUD_SOIL] ?: houseAtlasTextureId
        gravelTexId = materialTextures[TextureAtlasBuilder.MAT_GRAVEL_PATH] ?: houseAtlasTextureId
        haseebTextureId = TextureAtlasBuilder.uploadHaseebTexture(context, qualityProfile).also {
            if (it != 0) allocatedTextureIds.add(it)
        }

        uploadStaticHouseMesh()
        uploadUnitBoxMeshes()
        uploadRoundedPropMeshes()
        uploadItemMeshes()
        uploadHaseebMeshes()
        lastTimeNs = System.nanoTime()
        smoothedDt = 0f
        renderCamInit = false
        surfaceReady = shader.programId != 0 && shader.aPosLoc >= 0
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
        drawerBatchVbos.clear()
        drawerById.clear()
        doorById.clear()
        cabinetById.clear()
        doorSnaps.clear()
        cabinetSnaps.clear()
        drawerSnaps.clear()
        trapSnaps.clear()
        noisePropSnaps.clear()
        itemSnaps.clear()
        thrownSnapPool.clear()
        activeThrownCount = 0
        doorPanelBoxVboId = 0
        mahoganyBoxVboId = 0
        solidBoxVboId = 0
        sculptedWoodDoorVbo = 0 to 0
        sculptedFrontExitDoorVbo = 0 to 0
        sculptedIronGateVbo = 0 to 0
        sculptedSafeDoorVbo = 0 to 0
        leverHandleVbo = 0 to 0
        frontPlankVbo = 0 to 0
        gateLatchBarVbo = 0 to 0
        hammerPropVbo = 0 to 0
        centeredBoxVboId = 0
        houseAtlasTextureId = 0
        haseebTextureId = 0
        hammerTextureId = 0
        hammerUsesFlatGlb = false
        mudTexId = 0
        gravelTexId = 0
        materialTextures = emptyMap()
        itemVbos.clear()
        itemOutlineVbos.clear()
        cachedVaseVerts36 = null
        builtWorldRef = null
        renderCamInit = false
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        val aspect = width.toFloat() / maxOf(1, height).toFloat()
        Matrix.perspectiveM(projMatrix, 0, 68f, aspect, 0.10f, 180f)
    }

    private fun setTint(r: Float, g: Float, b: Float) {
        if (r != lastTintR || g != lastTintG || b != lastTintB) {
            lastTintR = r
            lastTintG = g
            lastTintB = b
            GLES20.glUniform3f(shader.uTintLoc, r, g, b)
        }
    }

    private fun setMaterialFlags(isTerrain: Float, isSky: Float, emissive: Float, isWater: Float = 0f) {
        if (isTerrain != lastIsTerrain) {
            lastIsTerrain = isTerrain
            GLES20.glUniform1f(shader.uIsTerrainLoc, isTerrain)
        }
        if (isSky != lastIsSky) {
            lastIsSky = isSky
            GLES20.glUniform1f(shader.uIsSkyLoc, isSky)
        }
        if (emissive != lastEmissive) {
            lastEmissive = emissive
            GLES20.glUniform1f(shader.uEmissiveLoc, emissive)
        }
        if (isWater != lastIsWater) {
            lastIsWater = isWater
            GLES20.glUniform1f(shader.uIsWaterLoc, isWater)
        }
    }

    private fun setPickupGlow(enabled: Float) {
        if (enabled != lastPickupGlow) {
            lastPickupGlow = enabled
            GLES20.glUniform1f(shader.uPickupGlowLoc, enabled)
        }
    }

    private fun setOutlineExtrude(amount: Float) {
        if (amount != lastOutlineExtrude) {
            lastOutlineExtrude = amount
            GLES20.glUniform1f(shader.uOutlineExtrudeLoc, amount)
        }
    }

    private fun setUseBakedLight(enabled: Float) {
        if (enabled != lastUseBakedLight) {
            lastUseBakedLight = enabled
            GLES20.glUniform1f(shader.uUseBakedLightLoc, enabled)
        }
    }

    private fun uploadDynamicManorLights(
        isDarkMode: Boolean,
        eye: Vec3,
        lookX: Float,
        lookY: Float,
        lookZ: Float,
        dt: Float
    ) {
        if (isDarkMode) {
            GLES20.glUniform1i(shader.uActiveLightCountLoc, 0)
            return
        }
        if (lightFadeWeights.size != manorLights.size) {
            lightFadeWeights = FloatArray(manorLights.size)
        }
        val limit = qualityProfile.dynamicLightLimit.coerceIn(1, HouseShader.MAX_ACTIVE_LIGHTS)
        val focusX = eye.x + lookX * 2.0f
        val focusY = eye.y + lookY * 1.0f
        val focusZ = eye.z + lookZ * 2.0f

        var picked = 0
        // Score nearby lights strictly by soft proximity so dynamic entities cross-fade smoothly with ZERO popping
        for (k in manorLights.indices) {
            val l = manorLights[k]
            val dx = l.x - focusX
            val dy = (l.y - focusY) * 1.35f
            val dz = l.z - focusZ
            val distSq = dx * dx + dy * dy + dz * dz
            val maxDist = l.radius + 7.5f
            if (distSq > maxDist * maxDist && lightFadeWeights[k] <= 0.005f) continue
            val inRoom = eye.x in l.minX..l.maxX && eye.y in l.minY..l.maxY && eye.z in l.minZ..l.maxZ
            val score = when {
                inRoom -> distSq * 0.25f
                l.permanent -> distSq * 0.55f
                else -> distSq
            }
            if (picked < limit) {
                var pos = picked
                while (pos > 0 && lightCandidateScores[pos - 1] > score) {
                    lightCandidateScores[pos] = lightCandidateScores[pos - 1]
                    lightCandidateOrder[pos] = lightCandidateOrder[pos - 1]
                    pos--
                }
                lightCandidateScores[pos] = score
                lightCandidateOrder[pos] = k
                picked++
            } else if (score < lightCandidateScores[limit - 1]) {
                var pos = limit - 1
                while (pos > 0 && lightCandidateScores[pos - 1] > score) {
                    lightCandidateScores[pos] = lightCandidateScores[pos - 1]
                    lightCandidateOrder[pos] = lightCandidateOrder[pos - 1]
                    pos--
                }
                lightCandidateScores[pos] = score
                lightCandidateOrder[pos] = k
            }
        }

        // Smoothly cross-fade weights over ~0.35s so lights never pop on or off for moving entities
        val fadeStep = (dt * 3.8f).coerceIn(0.02f, 0.35f)
        for (k in manorLights.indices) {
            var isTarget = false
            for (j in 0 until picked) {
                if (lightCandidateOrder[j] == k) {
                    isTarget = true
                    break
                }
            }
            val cur = lightFadeWeights[k]
            lightFadeWeights[k] = if (isTarget) {
                (cur + fadeStep).coerceAtMost(1f)
            } else {
                (cur - fadeStep).coerceAtLeast(0f)
            }
        }

        var selectedCount = 0
        // Always prioritize strongest active weights up to dynamicLightLimit
        for (j in 0 until picked) {
            val k = lightCandidateOrder[j]
            val w = lightFadeWeights[k]
            if (w <= 0.01f) continue
            val l = manorLights[k]
            val flicker = 1.0f + sin(animTimeSec * l.flickerSpeed + k * 1.7f) * l.flickerAmp
            val modeScale = if (l.isOutdoor) 1.08f else 1.0f
            val gain = flicker * modeScale * w
            val base = selectedCount * 4
            lightPosRadBuf[base] = l.x
            lightPosRadBuf[base + 1] = l.y
            lightPosRadBuf[base + 2] = l.z
            lightPosRadBuf[base + 3] = l.radius * l.radius
            lightColorBuf[base] = l.r * gain
            lightColorBuf[base + 1] = l.g * gain
            lightColorBuf[base + 2] = l.b * gain
            lightColorBuf[base + 3] = l.spec * modeScale * w
            lightBoundsMinBuf[base] = l.minX
            lightBoundsMinBuf[base + 1] = l.minY
            lightBoundsMinBuf[base + 2] = l.minZ
            lightBoundsMinBuf[base + 3] = 1.0f / l.radius
            lightBoundsMaxBuf[base] = l.maxX
            lightBoundsMaxBuf[base + 1] = l.maxY
            lightBoundsMaxBuf[base + 2] = l.maxZ
            lightBoundsMaxBuf[base + 3] = 0f
            selectedCount++
            if (selectedCount >= limit) break
        }
        GLES20.glUniform1i(shader.uActiveLightCountLoc, selectedCount)
        if (selectedCount > 0) {
            GLES20.glUniform4fv(shader.uLightPosRadLoc, selectedCount, lightPosRadBuf, 0)
            GLES20.glUniform4fv(shader.uLightColorLoc, selectedCount, lightColorBuf, 0)
            GLES20.glUniform4fv(shader.uLightBoundsMinLoc, selectedCount, lightBoundsMinBuf, 0)
            GLES20.glUniform4fv(shader.uLightBoundsMaxLoc, selectedCount, lightBoundsMaxBuf, 0)
        }
    }

    private fun extractFrustumPlanes() {
        // Gribb-Hartmann extraction from column-major vpMatrix
        fun setPlane(idx: Int, a: Float, b: Float, c: Float, d: Float) {
            val invLen = 1f / sqrt(a * a + b * b + c * c).coerceAtLeast(1e-6f)
            val off = idx * 4
            frustumPlanes[off] = a * invLen
            frustumPlanes[off + 1] = b * invLen
            frustumPlanes[off + 2] = c * invLen
            frustumPlanes[off + 3] = d * invLen
        }
        val m = vpMatrix
        setPlane(0, m[3] + m[0], m[7] + m[4], m[11] + m[8], m[15] + m[12])   // Left
        setPlane(1, m[3] - m[0], m[7] - m[4], m[11] - m[8], m[15] - m[12])   // Right
        setPlane(2, m[3] + m[1], m[7] + m[5], m[11] + m[9], m[15] + m[13])   // Bottom
        setPlane(3, m[3] - m[1], m[7] - m[5], m[11] - m[9], m[15] - m[13])   // Top
        setPlane(4, m[3] + m[2], m[7] + m[6], m[11] + m[10], m[15] + m[14])  // Near
        setPlane(5, m[3] - m[2], m[7] - m[6], m[11] - m[10], m[15] - m[14])  // Far
    }

    private fun isSphereInFrustum(cx: Float, cy: Float, cz: Float, radius: Float): Boolean {
        for (p in 0 until 6) {
            val off = p * 4
            val dist = frustumPlanes[off] * cx +
                frustumPlanes[off + 1] * cy +
                frustumPlanes[off + 2] * cz +
                frustumPlanes[off + 3]
            if (dist < -radius) return false
        }
        return true
    }

    private fun isBoxInFrustum(
        minX: Float,
        minY: Float,
        minZ: Float,
        maxX: Float,
        maxY: Float,
        maxZ: Float
    ): Boolean {
        for (p in 0 until 6) {
            val off = p * 4
            val nx = frustumPlanes[off]
            val ny = frustumPlanes[off + 1]
            val nz = frustumPlanes[off + 2]
            val d = frustumPlanes[off + 3]
            val px = if (nx >= 0f) maxX else minX
            val py = if (ny >= 0f) maxY else minY
            val pz = if (nz >= 0f) maxZ else minZ
            if (nx * px + ny * py + nz * pz + d < 0f) return false
        }
        return true
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val rawDt = ((now - lastTimeNs) / 1_000_000_000.0f).coerceIn(0.001f, 0.2f)
        lastTimeNs = now
        adaptiveController?.recordFrame(rawDt)
        val clampedDt = rawDt.coerceAtMost(0.05f)
        smoothedDt = if (smoothedDt <= 0f) clampedDt else (smoothedDt * 0.55f + clampedDt * 0.45f)
        val dt = smoothedDt.coerceIn(0.001f, 0.05f)
        animTimeSec = (animTimeSec + dt) % 628.3185f

        if (!surfaceReady || !::shader.isInitialized || shader.programId == 0 || shader.aPosLoc < 0) {
            if (firstFrameReported.compareAndSet(false, true)) {
                mainHandler.post { onFirstFrameRendered() }
            }
            return
        }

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
        val rollDeg: Float
        val walkBobPhaseCopy: Float
        val plankRemoved: Boolean
        val padlockUnlocked: Boolean
        val powerRestored: Boolean
        val alarmWireCut: Boolean
        val wrenchUnbolted: Boolean
        val gateKeyUnlocked: Boolean
        val keypadPos: Vec3
        val wirePos: Vec3
        val breakerPos: Vec3
        val gateAnchor: Vec3
        val wellCrankP: Float
        val bucketPos: Vec3
        val staticPropAnchorsRef: List<com.example.game.world.StaticPropPlacement>
        val haseebSnap: HaseebSnapshot
        val hideViewmodel: Boolean

        synchronized(engine.lock) {
            eye = engine.getEyePosition()
            targetYawDeg = engine.yawDeg
            targetPitchDeg = engine.pitchDeg
            instantCam = engine.isWakingUp || engine.isCollapsing || engine.isBalconyCutscene
            isDarkMode = engine.darkMode && !engine.modFullbright
            flashOn = isDarkMode && engine.isFlashlightOn && engine.playerMode != PlayerMode.HIDING && !engine.isBalconyCutscene
            heldItem = engine.heldItem
            rollDeg = engine.cameraRollDeg
            walkBobPhaseCopy = engine.walkBobPhase
            haseebSnap = engine.haseebSnapshot
            hideViewmodel = engine.playerMode == PlayerMode.HIDING || engine.isCollapsing || engine.isBalconyCutscene || engine.isWakingUp

            val fl = engine.frontLocks
            val bl = engine.backyardLocks
            plankRemoved = fl.plankRemoved
            padlockUnlocked = fl.padlockUnlocked
            powerRestored = fl.powerRestored
            alarmWireCut = fl.alarmWireCut
            wrenchUnbolted = bl.wrenchUnbolted
            gateKeyUnlocked = bl.gateKeyUnlocked

            val w = engine.world
            keypadPos = w.keypadAnchor
            wirePos = w.alarmWireAnchor
            breakerPos = w.breakerAnchor
            gateAnchor = w.backyardGateAnchor
            wellCrankP = w.well.crankProgress.coerceIn(0f, 1f)
            val wellCranked = w.well.isCranked
            bucketPos = w.wellBucketAnchor
            staticPropAnchorsRef = w.staticPropAnchors

            val worldDoors = w.doors
            for (i in 0 until doorSnaps.size) {
                if (i >= worldDoors.size) break
                val d = worldDoors[i]
                val s = doorSnaps[i]
                s.hx = d.hingePos.x
                s.hy = d.hingePos.y
                s.hz = d.hingePos.z
                s.yaw = d.currentYawDeg
                s.closedYaw = d.closedYawDeg
                s.width = d.width
                s.height = d.height
                s.thickness = d.thickness
                s.lockType = d.lockType
                s.r = d.woodColor.first
                s.g = d.woodColor.second
                s.b = d.woodColor.third
            }

            val worldCabs = w.cabinets
            for (i in 0 until cabinetSnaps.size) {
                if (i >= worldCabs.size) break
                val c = worldCabs[i]
                val s = cabinetSnaps[i]
                s.hx = c.hingePos.x
                s.hy = c.hingePos.y
                s.hz = c.hingePos.z
                s.yaw = c.currentYawDeg
                s.closedYaw = c.closedYawDeg
                s.width = c.width
                s.height = c.height
                s.thickness = c.thickness
                s.r = c.woodColor.first
                s.g = c.woodColor.second
                s.b = c.woodColor.third
            }

            val worldDrawers = w.drawers
            for (i in 0 until drawerSnaps.size) {
                if (i >= worldDrawers.size) break
                val dr = worldDrawers[i]
                val s = drawerSnaps[i]
                s.bx = dr.basePos.x
                s.by = dr.basePos.y
                s.bz = dr.basePos.z
                s.sx = dr.slideDir.x
                s.sy = dr.slideDir.y
                s.sz = dr.slideDir.z
                s.slide = dr.currentSlide
                s.width = dr.width
                s.height = dr.height
                s.depth = dr.depth
            }

            val worldTraps = w.bearTraps
            while (trapSnaps.size < worldTraps.size) {
                trapSnaps.add(TrapSnap())
            }
            for (i in 0 until trapSnaps.size) {
                val s = trapSnaps[i]
                if (i >= worldTraps.size) {
                    s.visible = false
                    continue
                }
                val tr = worldTraps[i]
                s.visible = true
                s.x = tr.pos.x
                s.y = tr.pos.y
                s.z = tr.pos.z
                s.triggered = tr.isTriggered
            }

            val worldNoise = w.noiseProps
            for (i in 0 until noisePropSnaps.size) {
                if (i >= worldNoise.size) break
                val np = worldNoise[i]
                val s = noisePropSnaps[i]
                s.x = np.pos.x
                s.y = np.pos.y
                s.z = np.pos.z
                s.tilt = np.tiltAngle
                s.knockYaw = np.knockYawDeg
                s.r = np.color.first
                s.g = np.color.second
                s.b = np.color.third
                s.kind = when {
                    np.label.contains("Vase", ignoreCase = true) -> 0
                    np.label.contains("Kettle", ignoreCase = true) -> 1
                    else -> 2
                }
            }

            val worldItems = w.items
            while (itemSnaps.size < worldItems.size) {
                itemSnaps.add(ItemSnap())
            }
            for (i in 0 until itemSnaps.size) {
                val s = itemSnaps[i]
                if (i >= worldItems.size) {
                    s.visible = false
                    continue
                }
                val it = worldItems[i]
                if (it.isCollected) {
                    s.visible = false
                    continue
                }
                val cid = it.containerId
                var hiddenInContainer = false
                if (cid != null) {
                    if (cid == "well_bucket" && (!wellCranked || wellCrankP < 0.35f)) hiddenInContainer = true
                    val drawer = drawerById[cid]
                    if (drawer != null && drawer.currentSlide < 0.04f) hiddenInContainer = true
                    val door = doorById[cid]
                    if (door != null && abs(door.currentYawDeg - door.closedYawDeg) < 6f) hiddenInContainer = true
                    val cab = cabinetById[cid]
                    if (cab != null && abs(cab.currentYawDeg - cab.closedYawDeg) < 6f) hiddenInContainer = true
                }
                if (hiddenInContainer) {
                    s.visible = false
                    continue
                }
                s.visible = true
                s.type = it.type
                s.x = it.position.x
                s.y = if (cid == "well_bucket" && wellCrankP < 1f) {
                    val curBucketY = 0.34f + wellCrankP * (bucketPos.y - 0.34f)
                    curBucketY + (it.position.y - bucketPos.y)
                } else {
                    it.position.y
                }
                s.z = it.position.z
                s.yaw = it.restYawDeg
                s.pitch = it.restPitchDeg
                s.roll = it.restRollDeg
                s.spin = it.restSpinDeg
                s.centerLocalY = it.type.physicsSpec().centerLocalY
            }

            val thrownList = engine.thrownItems
            activeThrownCount = thrownList.size
            while (thrownSnapPool.size < activeThrownCount) {
                thrownSnapPool.add(ThrownSnap())
            }
            for (i in 0 until activeThrownCount) {
                val th = thrownList[i]
                val s = thrownSnapPool[i]
                s.type = th.type
                s.x = th.pos.x
                s.y = th.pos.y
                s.z = th.pos.z
                s.yaw = th.yawDeg
                s.pitch = th.pitchDeg
                s.roll = th.rollDeg
                s.barrelSpin = th.barrelSpinDeg
                s.centerLocalY = th.type.physicsSpec().centerLocalY
            }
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

        val yawRad = Math.toRadians(renderYawDeg.toDouble())
        val pitchRad = Math.toRadians(renderPitchDeg.toDouble())
        val cosP = cos(pitchRad)
        val lookX = (-sin(yawRad) * cosP).toFloat()
        val lookY = sin(pitchRad).toFloat()
        val lookZ = (-cos(yawRad) * cosP).toFloat()

        if (isDarkMode) {
            GLES20.glClearColor(0.007f, 0.009f, 0.014f, 1.0f)
        } else {
            GLES20.glClearColor(0.045f, 0.058f, 0.095f, 1.0f)
        }
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        GLES20.glUseProgram(shader.programId)

        // Bind secondary terrain splat textures on GL_TEXTURE1 & GL_TEXTURE2
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, mudTexId)
        GLES20.glUniform1i(shader.uTexMudLoc, 1)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE2)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, gravelTexId)
        GLES20.glUniform1i(shader.uTexGravelLoc, 2)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glUniform1i(shader.uTextureLoc, 0)

        GLES20.glEnableVertexAttribArray(shader.aPosLoc)
        if (shader.aNormalLoc >= 0) GLES20.glEnableVertexAttribArray(shader.aNormalLoc)
        if (shader.aUvLoc >= 0) GLES20.glEnableVertexAttribArray(shader.aUvLoc)
        if (shader.aColorLoc >= 0) GLES20.glEnableVertexAttribArray(shader.aColorLoc)
        if (shader.aAlphaLoc >= 0) {
            GLES20.glDisableVertexAttribArray(shader.aAlphaLoc)
            GLES20.glVertexAttrib1f(shader.aAlphaLoc, 1.0f)
        }
        if (shader.aBakedLightLoc >= 0) {
            GLES20.glDisableVertexAttribArray(shader.aBakedLightLoc)
            GLES20.glVertexAttrib3f(shader.aBakedLightLoc, 0f, 0f, 0f)
        }
        lastTintR = -1f
        lastIsTerrain = -1f
        lastIsSky = -1f
        lastEmissive = -1f
        lastIsWater = -1f
        lastUseBakedLight = -1f
        lastPickupGlow = -1f
        lastOutlineExtrude = -1f
        lastBoundVbo = -1
        setMaterialFlags(0f, 0f, 0f, 0f)
        setUseBakedLight(0f)
        setPickupGlow(0f)
        setOutlineExtrude(0f)
        GLES20.glUniform1f(shader.uHighWaterLoc, if (qualityProfile.highDetailWater) 1f else 0f)

        // Apply camera roll during wake-up / collapse / balcony throw animations
        val rollRad = Math.toRadians(rollDeg.toDouble())
        val upX = sin(rollRad).toFloat()
        val upY = cos(rollRad).toFloat()
        Matrix.setLookAtM(
            viewMatrix, 0,
            eye.x, eye.y, eye.z,
            eye.x + lookX, eye.y + lookY, eye.z + lookZ,
            upX, upY, 0f
        )
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)
        extractFrustumPlanes()

        GLES20.glUniform3f(shader.uCameraPosLoc, eye.x, eye.y, eye.z)
        GLES20.glUniform3f(shader.uFlashDirLoc, lookX, lookY, lookZ)
        GLES20.glUniform1f(shader.uFlashOnLoc, if (flashOn) 1f else 0f)
        GLES20.glUniform1f(shader.uDarkModeLoc, if (isDarkMode) 1f else 0f)
        GLES20.glUniform1f(shader.uTimeLoc, animTimeSec)
        uploadDynamicManorLights(isDarkMode, eye, lookX, lookY, lookZ, dt)

        // 1. Render Multi-Material Static Manor Architecture with zero-cost baked lightmap (all 26 lights always lit!)
        // Defer Night Sky until after all opaque world geometry so Early-Z skips occluded sky pixels
        Matrix.setIdentityM(modelMatrix, 0)
        setTint(1f, 1f, 1f)
        setUseBakedLight(1f)
        if (shader.aBakedLightLoc >= 0) {
            GLES20.glEnableVertexAttribArray(shader.aBakedLightLoc)
        }
        var boundTexId = -1
        var skyBatch: StaticBatchVbo? = null
        for (i in 0 until staticBatchVbos.size) {
            val batch = staticBatchVbos[i]
            if (batch.materialId == TextureAtlasBuilder.MAT_NIGHT_SKY) {
                skyBatch = batch
                continue
            }
            if (!isBoxInFrustum(batch.minX, batch.minY, batch.minZ, batch.maxX, batch.maxY, batch.maxZ)) continue
            val texId = when (batch.materialId) {
                TextureAtlasBuilder.MAT_BACKYARD_TERRAIN ->
                    materialTextures[TextureAtlasBuilder.TILE_FOLIAGE] ?: houseAtlasTextureId
                else -> materialTextures[batch.materialId] ?: houseAtlasTextureId
            }
            if (texId != boundTexId) {
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
                boundTexId = texId
            }
            val isTerrain = if (batch.materialId == TextureAtlasBuilder.MAT_BACKYARD_TERRAIN) 1f else 0f
            val isWater = if (batch.materialId == TextureAtlasBuilder.MAT_WATER) 1f else 0f
            val emissive = if (isDarkMode) {
                0f
            } else {
                when (batch.materialId) {
                    TextureAtlasBuilder.TILE_LAMP_GLOW -> 0.78f
                    TextureAtlasBuilder.MAT_EXT_WINDOW_GLOW -> 0.62f
                    else -> 0f
                }
            }
            setMaterialFlags(isTerrain, 0f, emissive, isWater)
            drawBakedVbo(batch.vboId, batch.vertexCount, modelMatrix)
        }

        if (shader.aBakedLightLoc >= 0) {
            GLES20.glDisableVertexAttribArray(shader.aBakedLightLoc)
            GLES20.glVertexAttrib3f(shader.aBakedLightLoc, 0f, 0f, 0f)
        }
        setUseBakedLight(0f)
        setMaterialFlags(0f, 0f, 0f, 0f)
        lastBoundVbo = -1

        val doorWoodTex = materialTextures[TextureAtlasBuilder.MAT_DOOR_WOOD] ?: houseAtlasTextureId
        val doorGateTex = materialTextures[TextureAtlasBuilder.MAT_DOOR_GATE] ?: houseAtlasTextureId
        val metalTex = materialTextures[TextureAtlasBuilder.TILE_METAL] ?: houseAtlasTextureId
        val oakTex = materialTextures[TextureAtlasBuilder.MAT_OAK_FURNITURE] ?: houseAtlasTextureId
        val walnutTex = materialTextures[TextureAtlasBuilder.TILE_MAHOGANY] ?: houseAtlasTextureId
        val whiteTex = materialTextures[TextureAtlasBuilder.TILE_WHITE_SOLID] ?: houseAtlasTextureId

        // 2. Sculpted Doors, Open-Bar Courtyard Gate & Vault Safe Door (Frustum culled)
        for (i in 0 until doorSnaps.size) {
            val door = doorSnaps[i]
            if (!isSphereInFrustum(door.hx, door.hy + door.height * 0.5f, door.hz, door.width + 0.65f)) continue
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, door.hx, door.hy, door.hz)
            Matrix.rotateM(modelMatrix, 0, door.yaw, 0f, 1f, 0f)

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
                DoorLockType.FRONT_EXIT -> {
                    setTint(door.r * 1.02f, door.g * 0.98f, door.b * 0.95f)
                    sculptedFrontExitDoorVbo
                }
                DoorLockType.BACKYARD_GATE -> {
                    setTint(0.96f, 0.97f, 1.0f)
                    sculptedIronGateVbo
                }
                DoorLockType.SAFE_DOOR -> {
                    setTint(0.94f, 0.96f, 0.99f)
                    sculptedSafeDoorVbo
                }
                else -> {
                    setTint(door.r, door.g, door.b)
                    sculptedWoodDoorVbo
                }
            }
            drawVbo(leafVbo.first, leafVbo.second, modelMatrix)
        }

        if (metalTex != boundTexId) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, metalTex)
            boundTexId = metalTex
        }
        for (i in 0 until doorSnaps.size) {
            val door = doorSnaps[i]
            if (door.lockType == DoorLockType.SAFE_DOOR) continue
            if (!isSphereInFrustum(door.hx, door.hy + door.height * 0.5f, door.hz, door.width + 0.65f)) continue
            if (door.lockType == DoorLockType.BACKYARD_GATE) {
                setTint(0.76f, 0.66f, 0.34f)
            } else {
                setTint(0.95f, 0.80f, 0.34f)
            }
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, door.hx, door.hy, door.hz)
            Matrix.rotateM(modelMatrix, 0, door.yaw, 0f, 1f, 0f)

            System.arraycopy(modelMatrix, 0, subMatrix, 0, 16)
            Matrix.translateM(subMatrix, 0, door.width * 0.86f, door.height * 0.45f, door.thickness * 0.5f)
            drawVbo(leverHandleVbo.first, leverHandleVbo.second, subMatrix)

            System.arraycopy(modelMatrix, 0, subMatrix, 0, 16)
            Matrix.translateM(subMatrix, 0, door.width * 0.86f, door.height * 0.45f, -door.thickness * 0.5f)
            Matrix.rotateM(subMatrix, 0, 180f, 1f, 0f, 0f)
            drawVbo(leverHandleVbo.first, leverHandleVbo.second, subMatrix)
        }

        // 3. Openable Hinged Cabinets (Frustum culled)
        for (i in 0 until cabinetSnaps.size) {
            val cab = cabinetSnaps[i]
            if (!isSphereInFrustum(cab.hx, cab.hy + cab.height * 0.5f, cab.hz, cab.width + 0.45f)) continue
            val cabTex = if (cab.r > 0.84f && cab.g > 0.66f) oakTex else walnutTex
            if (cabTex != boundTexId) {
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, cabTex)
                boundTexId = cabTex
            }
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, cab.hx, cab.hy, cab.hz)
            Matrix.rotateM(modelMatrix, 0, cab.yaw, 0f, 1f, 0f)
            Matrix.translateM(modelMatrix, 0, 0f, 0f, -cab.thickness * 0.5f)
            Matrix.scaleM(modelMatrix, 0, cab.width, cab.height, cab.thickness)
            setTint(cab.r, cab.g, cab.b)
            drawVbo(doorPanelBoxVboId, unitBoxVertexCount, modelMatrix)
        }

        if (houseAtlasTextureId != boundTexId) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, houseAtlasTextureId)
            boundTexId = houseAtlasTextureId
        }
        setTint(0.92f, 0.76f, 0.28f)
        for (i in 0 until cabinetSnaps.size) {
            val cab = cabinetSnaps[i]
            if (!isSphereInFrustum(cab.hx, cab.hy + cab.height * 0.5f, cab.hz, cab.width + 0.45f)) continue
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, cab.hx, cab.hy, cab.hz)
            Matrix.rotateM(modelMatrix, 0, cab.yaw, 0f, 1f, 0f)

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

        // 4. Pre-Batched Sculpted 5-Part Carpenter Drawers (1 wood draw + 1 metal draw per visible drawer)
        setTint(1f, 1f, 1f)
        for (i in 0 until drawerSnaps.size) {
            val dr = drawerSnaps[i]
            val cx = dr.bx + dr.sx * dr.slide
            val cy = dr.by + dr.sy * dr.slide
            val cz = dr.bz + dr.sz * dr.slide
            if (!isSphereInFrustum(cx, cy, cz, 0.75f)) continue
            val drawerTex = if (dr.useOak) oakTex else walnutTex
            if (drawerTex != boundTexId) {
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, drawerTex)
                boundTexId = drawerTex
            }
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, cx, cy, cz)
            drawVbo(dr.woodVbo, dr.woodVerts, modelMatrix)
        }
        if (houseAtlasTextureId != boundTexId) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, houseAtlasTextureId)
            boundTexId = houseAtlasTextureId
        }
        for (i in 0 until drawerSnaps.size) {
            val dr = drawerSnaps[i]
            val cx = dr.bx + dr.sx * dr.slide
            val cy = dr.by + dr.sy * dr.slide
            val cz = dr.bz + dr.sz * dr.slide
            if (!isSphereInFrustum(cx, cy, cz, 0.75f)) continue
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, cx, cy, cz)
            drawVbo(dr.metalVbo, dr.metalVerts, modelMatrix)
        }

        // 5. Front Exit Locks & Interactive Hardware
        if (!plankRemoved) {
            if (oakTex != boundTexId) {
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, oakTex)
                boundTexId = oakTex
            }
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, 0.0f, 1.18f, 9.355f)
            Matrix.rotateM(modelMatrix, 0, -5f, 0f, 0f, 1f)
            setTint(1.0f, 1.0f, 1.0f)
            drawVbo(frontPlankVbo.first, frontPlankVbo.second, modelMatrix)
        }

        if (houseAtlasTextureId != boundTexId) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, houseAtlasTextureId)
            boundTexId = houseAtlasTextureId
        }

        if (!padlockUnlocked) {
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, 0.52f, 0.92f, 9.28f)
            setTint(1.0f, 1.0f, 1.0f)
            drawVbo(padlockVbo.first, padlockVbo.second, modelMatrix)
        }

        // Sculpted Front Door Keypad Housing + Tactile Buttons + Status LED
        if (isSphereInFrustum(keypadPos.x, keypadPos.y, keypadPos.z, 0.5f)) {
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, keypadPos.x, keypadPos.y, keypadPos.z)
            setTint(1f, 1f, 1f)
            drawVbo(keypadUnitVbo.first, keypadUnitVbo.second, modelMatrix)

            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, keypadPos.x, keypadPos.y + 0.12f, keypadPos.z - 0.062f)
            Matrix.rotateM(modelMatrix, 0, -90f, 1f, 0f, 0f)
            setMaterialFlags(0f, 0f, if (isDarkMode) 0f else 0.85f)
            if (powerRestored && alarmWireCut) {
                setTint(0.20f, 1.0f, 0.44f)
            } else if (powerRestored || alarmWireCut) {
                setTint(0.96f, 0.74f, 0.16f)
            } else {
                setTint(1.0f, 0.18f, 0.16f)
            }
            drawVbo(statusBulbVbo.first, statusBulbVbo.second, modelMatrix)
            setMaterialFlags(0f, 0f, 0f)
        }

        // Coiled Security Alarm Wire
        if (isSphereInFrustum(wirePos.x, wirePos.y, wirePos.z, 0.5f)) {
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, wirePos.x, wirePos.y, wirePos.z)
            setTint(1f, 1f, 1f)
            if (!alarmWireCut) {
                drawVbo(wireIntactVbo.first, wireIntactVbo.second, modelMatrix)
            } else {
                drawVbo(wireCutVbo.first, wireCutVbo.second, modelMatrix)
            }
        }

        // Detailed Basement Breaker Box
        if (isSphereInFrustum(breakerPos.x, breakerPos.y, breakerPos.z, 1.2f)) {
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, breakerPos.x, breakerPos.y, breakerPos.z)
            setTint(1f, 1f, 1f)
            drawVbo(breakerBodyVbo.first, breakerBodyVbo.second, modelMatrix)

            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, breakerPos.x + 0.18f, breakerPos.y - 0.06f, breakerPos.z - 0.16f)
            Matrix.rotateM(modelMatrix, 0, if (powerRestored) 42f else -42f, 1f, 0f, 0f)
            setTint(1f, 1f, 1f)
            drawVbo(breakerSwitchVbo.first, breakerSwitchVbo.second, modelMatrix)

            setMaterialFlags(0f, 0f, if (isDarkMode) 0f else 0.85f)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, breakerPos.x + 0.12f, breakerPos.y + 0.31f, breakerPos.z - 0.15f)
            Matrix.rotateM(modelMatrix, 0, -90f, 1f, 0f, 0f)
            setTint(if (powerRestored) 0.25f else 1.0f, if (powerRestored) 0.14f else 0.18f, 0.14f)
            drawVbo(statusBulbVbo.first, statusBulbVbo.second, modelMatrix)

            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, breakerPos.x + 0.24f, breakerPos.y + 0.31f, breakerPos.z - 0.15f)
            Matrix.rotateM(modelMatrix, 0, -90f, 1f, 0f, 0f)
            setTint(0.14f, if (powerRestored) 1.0f else 0.24f, if (powerRestored) 0.40f else 0.16f)
            drawVbo(statusBulbVbo.first, statusBulbVbo.second, modelMatrix)
            setMaterialFlags(0f, 0f, 0f)

            if (powerRestored) {
                itemVbos[ItemType.FUSE]?.let { (fVbo, fCount) ->
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, breakerPos.x - 0.12f, breakerPos.y - 0.11f, breakerPos.z - 0.22f)
                    setTint(1.05f, 1.05f, 1.1f)
                    drawVbo(fVbo, fCount, modelMatrix)
                }
            }
        }

        // Backyard Gate Lock Visuals
        if (!wrenchUnbolted && isSphereInFrustum(gateAnchor.x, gateAnchor.y + 1.1f, gateAnchor.z, 1.4f)) {
            if (metalTex != boundTexId) {
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, metalTex)
                boundTexId = metalTex
            }
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, gateAnchor.x, gateAnchor.y + 1.21f, gateAnchor.z + 0.11f)
            setTint(1.0f, 1.0f, 1.0f)
            drawVbo(gateLatchBarVbo.first, gateLatchBarVbo.second, modelMatrix)

            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, houseAtlasTextureId)
            boundTexId = houseAtlasTextureId
        }
        if (!gateKeyUnlocked && isSphereInFrustum(gateAnchor.x + 0.68f, gateAnchor.y + 0.96f, gateAnchor.z, 0.8f)) {
            if (houseAtlasTextureId != boundTexId) {
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, houseAtlasTextureId)
                boundTexId = houseAtlasTextureId
            }
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, gateAnchor.x + 0.68f, gateAnchor.y + 0.96f, gateAnchor.z + 0.12f)
            setTint(0.96f, 0.78f, 0.30f)
            drawVbo(padlockVbo.first, padlockVbo.second, modelMatrix)
        }

        // Backyard Wishing Well rotating windlass + vertical taut rope + hollow stave bucket
        if (isSphereInFrustum(5.5f, 1.4f, -14.5f, 2.2f)) {
            if (houseAtlasTextureId != boundTexId) {
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, houseAtlasTextureId)
                boundTexId = houseAtlasTextureId
            }
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, 5.5f, 1.98f, -14.5f)
            Matrix.rotateM(modelMatrix, 0, wellCrankP * 720f, 1f, 0f, 0f)
            setTint(0.92f, 0.86f, 0.78f)
            drawVbo(wellWindlassVbo.first, wellWindlassVbo.second, modelMatrix)

            val by = 0.34f + wellCrankP * (bucketPos.y - 0.34f)
            val bailTopY = by + 0.36f
            val ropeLen = (1.98f - bailTopY).coerceAtLeast(0.05f)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, 5.5f, bailTopY, -14.5f)
            Matrix.scaleM(modelMatrix, 0, 1f, ropeLen, 1f)
            setTint(0.86f, 0.76f, 0.58f)
            drawVbo(wellRopeVbo.first, wellRopeVbo.second, modelMatrix)

            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, 5.5f, by, -14.5f)
            setTint(0.94f, 0.86f, 0.76f)
            drawVbo(wellBucketVbo.first, wellBucketVbo.second, modelMatrix)
        }

        // Armed / Snapped Detailed Bear Traps (Frustum culled)
        if (trapSnaps.isNotEmpty()) {
            if (metalTex != boundTexId) {
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, metalTex)
                boundTexId = metalTex
            }
            setTint(0.96f, 0.96f, 0.98f)
            for (i in 0 until trapSnaps.size) {
                val trap = trapSnaps[i]
                if (!trap.visible) continue
                if (!isSphereInFrustum(trap.x, trap.y + 0.08f, trap.z, 0.60f)) continue
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, trap.x, trap.y + 0.004f, trap.z)
                val (tVbo, tCount) = if (trap.triggered) bearTrapClosedVbo else bearTrapOpenVbo
                drawVbo(tVbo, tCount, modelMatrix)
            }
        }

        // Sculpted Rounded & Bundled .obj Noise Props (Frustum culled)
        for (i in 0 until noisePropSnaps.size) {
            val prop = noisePropSnaps[i]
            if (!isSphereInFrustum(prop.x, prop.y + 0.2f, prop.z, 0.55f)) continue
            val targetTex = if (prop.kind == 0) whiteTex else houseAtlasTextureId
            if (targetTex != boundTexId) {
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, targetTex)
                boundTexId = targetTex
            }
            val tiltFrac = (prop.tilt / 82f).coerceIn(0f, 1f)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, prop.x, prop.y + tiltFrac * 0.105f, prop.z)
            if (prop.tilt > 0.1f) {
                Matrix.rotateM(modelMatrix, 0, prop.knockYaw, 0f, 1f, 0f)
                Matrix.rotateM(modelMatrix, 0, prop.tilt, 1f, 0f, 0.22f)
                Matrix.translateM(modelMatrix, 0, 0f, -tiltFrac * 0.15f, 0f)
            }
            setTint(prop.r, prop.g, prop.b)
            val (pVbo, pCount) = when (prop.kind) {
                0 -> vaseVbo
                1 -> kettleVbo
                else -> radioVbo
            }
            drawVbo(pVbo, pCount, modelMatrix)
        }

        // Static Workbench Claw Hammers (GLB with embedded baseColor texture, frustum culled)
        if (staticPropAnchorsRef.isNotEmpty()) {
            val hammerTex = if (hammerTextureId != 0) hammerTextureId else whiteTex
            if (hammerTex != boundTexId) {
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, hammerTex)
                boundTexId = hammerTex
            }
            setTint(1f, 1f, 1f)
            for (i in 0 until staticPropAnchorsRef.size) {
                val anchor = staticPropAnchorsRef[i]
                if (!isSphereInFrustum(anchor.pos.x, anchor.pos.y, anchor.pos.z, 0.5f)) continue
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, anchor.pos.x, anchor.pos.y, anchor.pos.z)
                if (anchor.yawDeg != 0f) Matrix.rotateM(modelMatrix, 0, anchor.yawDeg, 0f, 1f, 0f)
                if (anchor.pitchDeg != 0f) Matrix.rotateM(modelMatrix, 0, anchor.pitchDeg, 1f, 0f, 0f)
                if (anchor.rollDeg != 0f) Matrix.rotateM(modelMatrix, 0, anchor.rollDeg, 0f, 0f, 1f)
                if (!hammerUsesFlatGlb) Matrix.rotateM(modelMatrix, 0, 90f, 1f, 0f, 0f)
                if (anchor.scale != 1f) Matrix.scaleM(modelMatrix, 0, anchor.scale, anchor.scale, anchor.scale)
                drawVbo(hammerPropVbo.first, hammerPropVbo.second, modelMatrix)
            }
        }

        // Collectible Items (Pass 1: clean detailed meshes, Pass 2: crisp silhouette-only inverted-hull outline)
        if (whiteTex != boundTexId) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, whiteTex)
            boundTexId = whiteTex
        }
        setTint(1f, 1f, 1f)
        setPickupGlow(0f)
        setOutlineExtrude(0f)
        for (i in 0 until itemSnaps.size) {
            val item = itemSnaps[i]
            if (!item.visible) continue
            if (!isSphereInFrustum(item.x, item.y + 0.1f, item.z, 0.55f)) continue
            val (vbo, vCount) = itemVbos[item.type] ?: continue
            val isTipped = abs(item.pitch) > 1f || abs(item.roll) > 1f
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, item.x, item.y, item.z)
            if (item.yaw != 0f) Matrix.rotateM(modelMatrix, 0, item.yaw, 0f, 1f, 0f)
            if (item.pitch != 0f) Matrix.rotateM(modelMatrix, 0, item.pitch, 1f, 0f, 0f)
            if (item.roll != 0f) Matrix.rotateM(modelMatrix, 0, item.roll, 0f, 0f, 1f)
            if (isTipped && item.spin != 0f) {
                Matrix.rotateM(modelMatrix, 0, item.spin, 0f, 1f, 0f)
            }
            if (isTipped) {
                Matrix.translateM(modelMatrix, 0, 0f, -item.centerLocalY, 0f)
            }
            drawVbo(vbo, vCount, modelMatrix)
        }

        // Pass 2: Thin glowing outline ONLY around the outer silhouette edge (never on object interior faces)
        GLES20.glCullFace(GLES20.GL_FRONT)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glDepthMask(false)
        setPickupGlow(1f)
        for (i in 0 until itemSnaps.size) {
            val item = itemSnaps[i]
            if (!item.visible) continue
            val dx = item.x - eye.x
            val dy = item.y - eye.y
            val dz = item.z - eye.z
            val distSq = dx * dx + dy * dy + dz * dz
            if (distSq > qualityProfile.outlineMaxDistSq) continue // Distance-scaled by RAM tier
            if (!isSphereInFrustum(item.x, item.y + 0.1f, item.z, 0.55f)) continue
            val (oVbo, oCount) = itemOutlineVbos[item.type] ?: continue
            val dist = sqrt(distSq)
            setOutlineExtrude((0.0042f + dist * 0.00055f).coerceIn(0.0042f, 0.0095f))
            val isTipped = abs(item.pitch) > 1f || abs(item.roll) > 1f
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, item.x, item.y, item.z)
            if (item.yaw != 0f) Matrix.rotateM(modelMatrix, 0, item.yaw, 0f, 1f, 0f)
            if (item.pitch != 0f) Matrix.rotateM(modelMatrix, 0, item.pitch, 1f, 0f, 0f)
            if (item.roll != 0f) Matrix.rotateM(modelMatrix, 0, item.roll, 0f, 0f, 1f)
            if (isTipped && item.spin != 0f) {
                Matrix.rotateM(modelMatrix, 0, item.spin, 0f, 1f, 0f)
            }
            if (isTipped) {
                Matrix.translateM(modelMatrix, 0, 0f, -item.centerLocalY, 0f)
            }
            drawVbo(oVbo, oCount, modelMatrix)
        }
        setOutlineExtrude(0f)
        setPickupGlow(0f)
        GLES20.glDepthMask(true)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glCullFace(GLES20.GL_BACK)

        // Active Thrown Projectile Items
        setTint(1f, 1f, 1f)
        for (i in 0 until activeThrownCount) {
            val thrown = thrownSnapPool[i]
            val (vbo, vCount) = itemVbos[thrown.type] ?: continue
            val isTipped = abs(thrown.pitch) > 1f || abs(thrown.roll) > 1f
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, thrown.x, thrown.y, thrown.z)
            Matrix.rotateM(modelMatrix, 0, thrown.yaw, 0f, 1f, 0f)
            Matrix.rotateM(modelMatrix, 0, thrown.pitch, 1f, 0f, 0f)
            Matrix.rotateM(modelMatrix, 0, thrown.roll, 0f, 0f, 1f)
            if (isTipped && thrown.barrelSpin != 0f) {
                Matrix.rotateM(modelMatrix, 0, thrown.barrelSpin, 0f, 1f, 0f)
            }
            if (isTipped) {
                Matrix.translateM(modelMatrix, 0, 0f, -thrown.centerLocalY, 0f)
            }
            drawVbo(vbo, vCount, modelMatrix)
        }

        // 6. Render Articulated Anatomical Haseeb Character (Frustum culled)
        if (haseebSnap.isActive && isSphereInFrustum(haseebSnap.position.x, haseebSnap.position.y + 0.95f, haseebSnap.position.z, 1.35f)) {
            drawHaseebCharacter(haseebSnap)
        }

        // 6B. Render Night Sky Dome AFTER all opaque world geometry for Early-Z rejection
        if (skyBatch != null) {
            val skyTexId = materialTextures[skyBatch.materialId] ?: houseAtlasTextureId
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, skyTexId)
            boundTexId = skyTexId
            Matrix.setIdentityM(modelMatrix, 0)
            setTint(1f, 1f, 1f)
            setMaterialFlags(0f, 1f, 0f)
            drawVbo(skyBatch.vboId, skyBatch.vertexCount, modelMatrix)
            setMaterialFlags(0f, 0f, 0f)
        }

        // 6C. Render Alpha-Feathered Woven Rug Fringes
        if (blendBatchVbos.isNotEmpty()) {
            Matrix.setIdentityM(modelMatrix, 0)
            setTint(1f, 1f, 1f)
            GLES20.glEnable(GLES20.GL_BLEND)
            GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
            GLES20.glDepthMask(false)
            GLES20.glEnable(GLES20.GL_POLYGON_OFFSET_FILL)
            GLES20.glPolygonOffset(-1.0f, -1.0f)
            if (shader.aAlphaLoc >= 0) {
                GLES20.glEnableVertexAttribArray(shader.aAlphaLoc)
            }
            for (i in 0 until blendBatchVbos.size) {
                val batch = blendBatchVbos[i]
                if (!isBoxInFrustum(batch.minX, batch.minY, batch.minZ, batch.maxX, batch.maxY, batch.maxZ)) continue
                val texId = materialTextures[batch.materialId] ?: houseAtlasTextureId
                if (texId != boundTexId) {
                    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
                    boundTexId = texId
                }
                setMaterialFlags(0f, 0f, 0f)
                drawBlendVbo(batch.vboId, batch.vertexCount, modelMatrix)
            }
            if (shader.aAlphaLoc >= 0) {
                GLES20.glDisableVertexAttribArray(shader.aAlphaLoc)
                GLES20.glVertexAttrib1f(shader.aAlphaLoc, 1.0f)
            }
            GLES20.glDisable(GLES20.GL_POLYGON_OFFSET_FILL)
            GLES20.glDepthMask(true)
            GLES20.glDisable(GLES20.GL_BLEND)
        }

        // 7. Render Held Item Viewmodel using depth-range slice [0..0.08] instead of mid-frame glClear(DEPTH)
        // Eliminates the expensive tile-based GPU framebuffer flush/reload on every frame!
        if (heldItem != null && !hideViewmodel) {
            itemVbos[heldItem]?.let { (vbo, vCount) ->
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, whiteTex)
                GLES20.glDepthRangef(0.0f, 0.08f)

                Matrix.invertM(invViewMatrix, 0, viewMatrix, 0)
                Matrix.setIdentityM(subMatrix, 0)
                val swayX = cos(walkBobPhaseCopy * 0.5f) * 0.014f
                val swayY = sin(walkBobPhaseCopy) * 0.012f
                Matrix.translateM(subMatrix, 0, 0.24f + swayX, -0.22f + swayY, -0.50f)
                when (heldItem) {
                    ItemType.SHOCK_TASER -> {
                        Matrix.rotateM(subMatrix, 0, 162f, 0f, 1f, 0f)
                        Matrix.rotateM(subMatrix, 0, -8f, 1f, 0f, 0f)
                    }
                    ItemType.VINTAGE_RADIO -> {
                        Matrix.rotateM(subMatrix, 0, -32f, 0f, 1f, 0f)
                        Matrix.rotateM(subMatrix, 0, 16f, 1f, 0f, 0f)
                    }
                    else -> {
                        Matrix.rotateM(subMatrix, 0, -24f, 0f, 1f, 0f)
                        Matrix.rotateM(subMatrix, 0, -14f, 1f, 0f, 0f)
                    }
                }
                Matrix.scaleM(subMatrix, 0, 0.74f, 0.74f, 0.74f)
                Matrix.multiplyMM(modelMatrix, 0, invViewMatrix, 0, subMatrix, 0)
                setTint(1f, 1f, 1f)
                drawVbo(vbo, vCount, modelMatrix)

                GLES20.glDepthRangef(0.0f, 1.0f)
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
            setTint(0.82f * pulse, 1.05f * pulse, 1.18f)
        } else {
            setTint(1.02f, 0.99f, 0.98f)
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
        // Normalize knockoutSwingDeg (-118 -> +90) into a clean 0..1 strike progress
        val koProgress = if (snap.aiState == HaseebAiState.KNOCKING_OUT_PLAYER) {
            ((snap.knockoutSwingDeg + 118f) / 208f).coerceIn(0f, 1f)
        } else 0f
        val strikeTwist = if (snap.aiState == HaseebAiState.KNOCKING_OUT_PLAYER) {
            // Windup twists torso right (-26 deg), strike snaps forward across (+22 deg)
            -26f + koProgress * 48f
        } else 0f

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
                Matrix.rotateM(subMatrix, 0, -42f, 1f, 0f, 0f)
                Matrix.rotateM(subMatrix, 0, -18f, 0f, 1f, 0f)
                lElbow = -38f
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

        // Articulated Right Arm (Upper Arm + Elbow Joint + Forearm, plus bat strike)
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
                // World-Y horizontal sweep FIRST so arm swings across instead of twisting like a corkscrew,
                // followed by overhead-to-forward diagonal X chop so the nailed barrel impacts head-on.
                val armYaw = -58f + koProgress * 84f
                val armPitch = -114f + koProgress * 62f
                Matrix.rotateM(subMatrix, 0, armYaw, 0f, 1f, 0f)
                Matrix.rotateM(subMatrix, 0, armPitch, 1f, 0f, 0f)
                Matrix.rotateM(subMatrix, 0, -16f, 0f, 0f, 1f)
                rElbow = -44f + koProgress * 28f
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

        // Granny-style Nailed Baseball Bat gripped in Haseeb's right hand (barrel extends forward from grip)
        Matrix.translateM(jointMatrix, 0, 0f, -0.32f, 0.020f)
        if (snap.aiState == HaseebAiState.KNOCKING_OUT_PLAYER) {
            // Cock wrist forward (~148 deg from forearm -Y) so the heavy nailed barrel leads the arc right into camera
            Matrix.rotateM(jointMatrix, 0, 148f, 1f, 0f, 0f)
            Matrix.rotateM(jointMatrix, 0, -10f, 0f, 0f, 1f)
        } else {
            Matrix.rotateM(jointMatrix, 0, 96f, 1f, 0f, 0f)
            Matrix.rotateM(jointMatrix, 0, 8f, 0f, 0f, 1f)
        }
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

    private fun drawBakedVbo(vboId: Int, vertexCount: Int, model: FloatArray) {
        if (vboId == 0 || vertexCount == 0) return
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, model, 0)
        GLES20.glUniformMatrix4fv(shader.uModelLoc, 1, false, model, 0)
        GLES20.glUniformMatrix4fv(shader.uMvpLoc, 1, false, mvpMatrix, 0)

        if (lastBoundVbo != vboId) {
            lastBoundVbo = vboId
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboId)
            val stride = 14 * 4
            GLES20.glVertexAttribPointer(shader.aPosLoc, 3, GLES20.GL_FLOAT, false, stride, 0)
            if (shader.aNormalLoc >= 0) GLES20.glVertexAttribPointer(shader.aNormalLoc, 3, GLES20.GL_FLOAT, false, stride, 3 * 4)
            if (shader.aUvLoc >= 0) GLES20.glVertexAttribPointer(shader.aUvLoc, 2, GLES20.GL_FLOAT, false, stride, 6 * 4)
            if (shader.aColorLoc >= 0) GLES20.glVertexAttribPointer(shader.aColorLoc, 3, GLES20.GL_FLOAT, false, stride, 8 * 4)
            if (shader.aBakedLightLoc >= 0) {
                GLES20.glVertexAttribPointer(shader.aBakedLightLoc, 3, GLES20.GL_FLOAT, false, stride, 11 * 4)
            }
        }

        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, vertexCount)
    }

    private fun drawVbo(vboId: Int, vertexCount: Int, model: FloatArray) {
        if (vboId == 0 || vertexCount == 0) return
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, model, 0)
        GLES20.glUniformMatrix4fv(shader.uModelLoc, 1, false, model, 0)
        GLES20.glUniformMatrix4fv(shader.uMvpLoc, 1, false, mvpMatrix, 0)

        if (lastBoundVbo != vboId) {
            lastBoundVbo = vboId
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboId)
            val stride = 11 * 4
            GLES20.glVertexAttribPointer(shader.aPosLoc, 3, GLES20.GL_FLOAT, false, stride, 0)
            if (shader.aNormalLoc >= 0) GLES20.glVertexAttribPointer(shader.aNormalLoc, 3, GLES20.GL_FLOAT, false, stride, 3 * 4)
            if (shader.aUvLoc >= 0) GLES20.glVertexAttribPointer(shader.aUvLoc, 2, GLES20.GL_FLOAT, false, stride, 6 * 4)
            if (shader.aColorLoc >= 0) GLES20.glVertexAttribPointer(shader.aColorLoc, 3, GLES20.GL_FLOAT, false, stride, 8 * 4)
        }

        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, vertexCount)
    }

    private fun drawBlendVbo(vboId: Int, vertexCount: Int, model: FloatArray) {
        if (vboId == 0 || vertexCount == 0) return
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, model, 0)
        GLES20.glUniformMatrix4fv(shader.uModelLoc, 1, false, model, 0)
        GLES20.glUniformMatrix4fv(shader.uMvpLoc, 1, false, mvpMatrix, 0)

        lastBoundVbo = -1
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboId)
        val stride = 12 * 4
        GLES20.glVertexAttribPointer(shader.aPosLoc, 3, GLES20.GL_FLOAT, false, stride, 0)
        if (shader.aNormalLoc >= 0) GLES20.glVertexAttribPointer(shader.aNormalLoc, 3, GLES20.GL_FLOAT, false, stride, 3 * 4)
        if (shader.aUvLoc >= 0) GLES20.glVertexAttribPointer(shader.aUvLoc, 2, GLES20.GL_FLOAT, false, stride, 6 * 4)
        if (shader.aColorLoc >= 0) GLES20.glVertexAttribPointer(shader.aColorLoc, 3, GLES20.GL_FLOAT, false, stride, 8 * 4)
        if (shader.aAlphaLoc >= 0) {
            GLES20.glVertexAttribPointer(shader.aAlphaLoc, 1, GLES20.GL_FLOAT, false, stride, 11 * 4)
        }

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
        if (drawerBatchVbos.isNotEmpty()) {
            val oldDrawerIds = IntArray(drawerBatchVbos.size * 2)
            for (i in 0 until drawerBatchVbos.size) {
                oldDrawerIds[i * 2] = drawerBatchVbos[i].woodVboId
                oldDrawerIds[i * 2 + 1] = drawerBatchVbos[i].metalVboId
            }
            GLES20.glDeleteBuffers(oldDrawerIds.size, oldDrawerIds, 0)
            for (id in oldDrawerIds) allocatedVboIds.remove(id)
            drawerBatchVbos.clear()
        }

        fun buildBatchVbo(matId: Int, verts: FloatArray, strideFloats: Int): StaticBatchVbo {
            var minX = Float.POSITIVE_INFINITY
            var minY = Float.POSITIVE_INFINITY
            var minZ = Float.POSITIVE_INFINITY
            var maxX = Float.NEGATIVE_INFINITY
            var maxY = Float.NEGATIVE_INFINITY
            var maxZ = Float.NEGATIVE_INFINITY
            var i = 0
            while (i + 2 < verts.size) {
                val x = verts[i]
                val y = verts[i + 1]
                val z = verts[i + 2]
                if (x < minX) minX = x
                if (y < minY) minY = y
                if (z < minZ) minZ = z
                if (x > maxX) maxX = x
                if (y > maxY) maxY = y
                if (z > maxZ) maxZ = z
                i += strideFloats
            }
            val vboId = createVbo(verts)
            if (!minX.isFinite() || !maxX.isFinite()) {
                return StaticBatchVbo(matId, 0, 0, 0f, 0f, 0f, 0f, 0f, 0f)
            }
            return StaticBatchVbo(matId, vboId, verts.size / strideFloats, minX, minY, minZ, maxX, maxY, maxZ)
        }

        fun bakeStaticManorLighting(src: FloatArray): FloatArray {
            val vertCount = src.size / 11
            if (vertCount == 0) return FloatArray(0)
            val out = FloatArray(vertCount * 14)
            val moonDirX = 0.1404f
            val moonDirY = 0.3611f
            val moonDirZ = 0.9220f
            for (v in 0 until vertCount) {
                val sBase = v * 11
                val dBase = v * 14
                val px = src[sBase]
                val py = src[sBase + 1]
                val pz = src[sBase + 2]
                val rawNx = src[sBase + 3]
                val rawNy = src[sBase + 4]
                val rawNz = src[sBase + 5]
                val nLen = sqrt(rawNx * rawNx + rawNy * rawNy + rawNz * rawNz).coerceAtLeast(0.0001f)
                val nx = rawNx / nLen
                val ny = rawNy / nLen
                val nz = rawNz / nLen

                // Copy original 11 floats verbatim (preserves Dark Mode colors completely!)
                out[dBase] = px; out[dBase + 1] = py; out[dBase + 2] = pz
                out[dBase + 3] = rawNx; out[dBase + 4] = rawNy; out[dBase + 5] = rawNz
                out[dBase + 6] = src[sBase + 6]; out[dBase + 7] = src[sBase + 7]
                out[dBase + 8] = src[sBase + 8]; out[dBase + 9] = src[sBase + 9]; out[dBase + 10] = src[sBase + 10]

                // Base hemisphere ambient matching Light Mode atmosphere
                val upMix = ny * 0.5f + 0.5f
                var lr = 0.22f + (0.37f - 0.22f) * upMix
                var lg = 0.23f + (0.36f - 0.23f) * upMix
                var lb = 0.26f + (0.40f - 0.26f) * upMix

                // Outdoor moonlight fill
                val outSideX = ((abs(px) - 11.42f) * 5.0f).coerceIn(0f, 1f)
                val outFrontZ = ((pz - 9.44f) * 5.0f).coerceIn(0f, 1f)
                val outBackZ = ((-8.94f - pz) * 5.0f).coerceIn(0f, 1f)
                val outRoofY = ((py - 6.08f) * 5.55f).coerceIn(0f, 1f)
                val isOutdoor = maxOf(maxOf(outSideX, outFrontZ), maxOf(outBackZ, outRoofY))
                if (isOutdoor > 0.001f) {
                    val moonDiff = (nx * moonDirX + ny * moonDirY + nz * moonDirZ).coerceAtLeast(0f)
                    lr += (0.11f + 0.30f * moonDiff) * isOutdoor
                    lg += (0.15f + 0.39f * moonDiff) * isOutdoor
                    lb += (0.24f + 0.58f * moonDiff) * isOutdoor
                }

                // Bake ALL 26 static manor lights cleanly with room-bound containment -> ZERO pop-in at any range!
                for (k in manorLights.indices) {
                    val l = manorLights[k]
                    val dx = l.x - px
                    val dy = l.y - py
                    val dz = l.z - pz
                    val distSq = dx * dx + dy * dy + dz * dz
                    val radSq = l.radius * l.radius
                    if (distSq >= radSq) continue

                    val eLoX = ((px - l.minX + 0.14f) * 3.8f).coerceIn(0f, 1f)
                    val eLoY = ((py - l.minY + 0.14f) * 3.8f).coerceIn(0f, 1f)
                    val eLoZ = ((pz - l.minZ + 0.14f) * 3.8f).coerceIn(0f, 1f)
                    val eHiX = ((l.maxX - px + 0.14f) * 3.8f).coerceIn(0f, 1f)
                    val eHiY = ((l.maxY - py + 0.14f) * 3.8f).coerceIn(0f, 1f)
                    val eHiZ = ((l.maxZ - pz + 0.14f) * 3.8f).coerceIn(0f, 1f)
                    val roomMask = eLoX * eLoY * eLoZ * eHiX * eHiY * eHiZ
                    if (roomMask <= 0.002f) continue

                    val d = sqrt(distSq.coerceAtLeast(0.0001f))
                    val invD = 1f / d
                    val nDotL = nx * (dx * invD) + ny * (dy * invD) + nz * (dz * invD)
                    val directDiff = nDotL.coerceAtLeast(0f)
                    val wrapBounce = (nDotL * 0.35f + 0.35f).coerceIn(0f, 0.45f) * 0.30f
                    val diff = directDiff * 0.90f + wrapBounce

                    val att0 = (1f - d / l.radius).coerceIn(0f, 1f)
                    val att = att0 * att0 * (0.42f + 0.58f * att0)
                    val scale = diff * att * roomMask * if (l.isOutdoor) 1.08f else 1.0f
                    lr += l.r * scale
                    lg += l.g * scale
                    lb += l.b * scale
                }

                // Soft knee clamp avoids harsh blown-out white hotspots while keeping rich warm glow
                out[dBase + 11] = minOf(lr, 1.45f)
                out[dBase + 12] = minOf(lg, 1.45f)
                out[dBase + 13] = minOf(lb, 1.45f)
            }
            return out
        }

        val sortedIds = currentWorld.staticBatches.keys.sorted()
        for (matId in sortedIds) {
            val verts = currentWorld.staticBatches[matId] ?: continue
            if (verts.isEmpty()) continue
            if (matId == TextureAtlasBuilder.MAT_NIGHT_SKY) {
                staticBatchVbos.add(buildBatchVbo(matId, verts, 11))
            } else {
                val baked = bakeStaticManorLighting(verts)
                staticBatchVbos.add(buildBatchVbo(matId, baked, 14))
            }
        }

        val sortedBlendIds = currentWorld.blendBatches.keys.sorted()
        for (matId in sortedBlendIds) {
            val verts = currentWorld.blendBatches[matId] ?: continue
            if (verts.isEmpty()) continue
            blendBatchVbos.add(buildBatchVbo(matId, verts, 12))
        }

        // Rebuild pooled snap lists matching currentWorld sizes
        doorSnaps.clear()
        repeat(currentWorld.doors.size) { doorSnaps.add(DoorSnap()) }
        cabinetSnaps.clear()
        repeat(currentWorld.cabinets.size) { cabinetSnaps.add(DoorSnap()) }
        trapSnaps.clear()
        repeat(currentWorld.bearTraps.size) { trapSnaps.add(TrapSnap()) }
        noisePropSnaps.clear()
        repeat(currentWorld.noiseProps.size) { noisePropSnaps.add(NoisePropSnap()) }
        itemSnaps.clear()
        repeat(currentWorld.items.size) { itemSnaps.add(ItemSnap()) }

        // Pre-build 1 wood VBO + 1 brass metal/knob VBO per drawer (cuts ~12 draw calls/drawer down to 2)
        drawerSnaps.clear()
        for (drawer in currentWorld.drawers) {
            val w = drawer.width
            val h = drawer.height
            val d = drawer.depth
            val wallT = 0.024f
            val botT = 0.028f
            val sideH = (h - botT).coerceAtLeast(0.06f)
            val sideCenterY = botT * 0.5f - 0.002f
            val cr = drawer.woodColor.first
            val cg = drawer.woodColor.second
            val cb = drawer.woodColor.third
            val trimR = cr * 0.58f
            val trimG = cg * 0.52f
            val trimB = cb * 0.46f
            val frontThick = 0.032f
            val vertTrimH = (h * 0.72f - 0.016f).coerceAtLeast(0.02f)

            val woodMesh = LowPolyMeshBuilder(fullTextureUvMode = true).apply {
                fun boxC(bx: Float, by: Float, bz: Float, sx: Float, sy: Float, sz: Float, r: Float, g: Float, b: Float) {
                    addBox(bx - sx * 0.5f, by - sy * 0.5f, bz - sz * 0.5f, bx + sx * 0.5f, by + sy * 0.5f, bz + sz * 0.5f, r, g, b, TextureAtlasBuilder.MAT_OAK_FURNITURE, 0.06f)
                }
                boxC(0f, -h * 0.5f + botT * 0.5f, 0f, w - 0.008f, botT, d - 0.008f, cr * 0.88f, cg * 0.86f, cb * 0.84f)
                boxC(0f, -h * 0.5f + botT + 0.002f, 0f, w - wallT * 2.15f, 0.010f, d - wallT * 2.15f, cr * 0.42f, cg * 0.36f, cb * 0.32f)
                boxC(-w * 0.5f + wallT * 0.5f, sideCenterY, 0f, wallT, sideH + 0.004f, d, cr * 0.94f, cg * 0.92f, cb * 0.90f)
                boxC(w * 0.5f - wallT * 0.5f, sideCenterY, 0f, wallT, sideH + 0.004f, d, cr * 0.94f, cg * 0.92f, cb * 0.90f)
                boxC(0f, sideCenterY, -d * 0.5f + wallT * 0.5f, w - wallT * 2.04f, sideH + 0.004f, wallT, cr, cg, cb)
                boxC(0f, sideCenterY, d * 0.5f - wallT * 0.5f, w - wallT * 2.04f, sideH + 0.004f, wallT, cr, cg, cb)
                when {
                    drawer.slideDir.x > 0.5f -> {
                        val fx = w * 0.5f - 0.006f
                        boxC(fx, 0f, 0f, frontThick, h + 0.018f, d + 0.022f, minOf(1f, cr * 1.06f), minOf(1f, cg * 1.05f), minOf(1f, cb * 1.04f))
                        boxC(fx + 0.015f, h * 0.36f, 0f, 0.006f, 0.014f, d - 0.056f, trimR, trimG, trimB)
                        boxC(fx + 0.015f, -h * 0.36f, 0f, 0.006f, 0.014f, d - 0.056f, trimR, trimG, trimB)
                        boxC(fx + 0.015f, 0f, d * 0.40f, 0.006f, vertTrimH, 0.014f, trimR, trimG, trimB)
                        boxC(fx + 0.015f, 0f, -d * 0.40f, 0.006f, vertTrimH, 0.014f, trimR, trimG, trimB)
                    }
                    drawer.slideDir.x < -0.5f -> {
                        val fx = -w * 0.5f + 0.006f
                        boxC(fx, 0f, 0f, frontThick, h + 0.018f, d + 0.022f, minOf(1f, cr * 1.06f), minOf(1f, cg * 1.05f), minOf(1f, cb * 1.04f))
                        boxC(fx - 0.015f, h * 0.36f, 0f, 0.006f, 0.014f, d - 0.056f, trimR, trimG, trimB)
                        boxC(fx - 0.015f, -h * 0.36f, 0f, 0.006f, 0.014f, d - 0.056f, trimR, trimG, trimB)
                        boxC(fx - 0.015f, 0f, d * 0.40f, 0.006f, vertTrimH, 0.014f, trimR, trimG, trimB)
                        boxC(fx - 0.015f, 0f, -d * 0.40f, 0.006f, vertTrimH, 0.014f, trimR, trimG, trimB)
                    }
                    drawer.slideDir.z > 0.5f -> {
                        val fz = d * 0.5f - 0.006f
                        boxC(0f, 0f, fz, w + 0.022f, h + 0.018f, frontThick, minOf(1f, cr * 1.06f), minOf(1f, cg * 1.05f), minOf(1f, cb * 1.04f))
                        boxC(0f, h * 0.36f, fz + 0.015f, w - 0.056f, 0.014f, 0.006f, trimR, trimG, trimB)
                        boxC(0f, -h * 0.36f, fz + 0.015f, w - 0.056f, 0.014f, 0.006f, trimR, trimG, trimB)
                        boxC(w * 0.40f, 0f, fz + 0.015f, 0.014f, vertTrimH, 0.006f, trimR, trimG, trimB)
                        boxC(-w * 0.40f, 0f, fz + 0.015f, 0.014f, vertTrimH, 0.006f, trimR, trimG, trimB)
                    }
                    else -> {
                        val fz = -d * 0.5f + 0.006f
                        boxC(0f, 0f, fz, w + 0.022f, h + 0.018f, frontThick, minOf(1f, cr * 1.06f), minOf(1f, cg * 1.05f), minOf(1f, cb * 1.04f))
                        boxC(0f, h * 0.36f, fz - 0.015f, w - 0.056f, 0.014f, 0.006f, trimR, trimG, trimB)
                        boxC(0f, -h * 0.36f, fz - 0.015f, w - 0.056f, 0.014f, 0.006f, trimR, trimG, trimB)
                        boxC(w * 0.40f, 0f, fz - 0.015f, 0.014f, vertTrimH, 0.006f, trimR, trimG, trimB)
                        boxC(-w * 0.40f, 0f, fz - 0.015f, 0.014f, vertTrimH, 0.006f, trimR, trimG, trimB)
                    }
                }
            }

            val metalMesh = LowPolyMeshBuilder().apply {
                val px = drawer.slideDir.x * (w * 0.5f + 0.015f)
                val pz = drawer.slideDir.z * (d * 0.5f + 0.015f)
                if (abs(drawer.slideDir.x) > 0.5f) {
                    addBox(px - 0.003f, -0.022f, -0.07f, px + 0.003f, 0.022f, 0.07f, 0.78f, 0.62f, 0.24f, TextureAtlasBuilder.TILE_METAL)
                } else {
                    addBox(-0.07f, -0.022f, pz - 0.003f, 0.07f, 0.022f, pz + 0.003f, 0.78f, 0.62f, 0.24f, TextureAtlasBuilder.TILE_METAL)
                }
                val kx = drawer.slideDir.x * (w * 0.5f + 0.016f)
                val kz = drawer.slideDir.z * (d * 0.5f + 0.016f)
                val outX = drawer.slideDir.x
                val outZ = drawer.slideDir.z
                // Stem + brass knob dome projecting outward along slideDir
                if (abs(outX) > 0.5f) {
                    addBox(kx, -0.012f, -0.012f, kx + outX * 0.032f, 0.012f, 0.012f, 0.85f, 0.72f, 0.30f, TextureAtlasBuilder.TILE_METAL)
                    addRoundedDome(kx + outX * 0.032f, 0f, 0f, 0.024f, 0.026f, 0.026f, 3, 8, 0.94f, 0.78f, 0.30f, TextureAtlasBuilder.TILE_METAL)
                } else {
                    addBox(-0.012f, -0.012f, kz, 0.012f, 0.012f, kz + outZ * 0.032f, 0.85f, 0.72f, 0.30f, TextureAtlasBuilder.TILE_METAL)
                    addRoundedDome(0f, 0f, kz + outZ * 0.032f, 0.026f, 0.026f, 0.024f, 3, 8, 0.94f, 0.78f, 0.30f, TextureAtlasBuilder.TILE_METAL)
                }
            }

            val woodVboId = createVbo(woodMesh.toFloatArray())
            val metalVboId = createVbo(metalMesh.toFloatArray())
            val useOak = cr > 0.84f && cg > 0.66f
            drawerBatchVbos.add(DrawerBatchVbo(woodVboId, woodMesh.vertexCount, metalVboId, metalMesh.vertexCount, useOak))
            drawerSnaps.add(
                DrawerSnap().apply {
                    bx = drawer.basePos.x
                    by = drawer.basePos.y
                    bz = drawer.basePos.z
                    sx = drawer.slideDir.x
                    sy = drawer.slideDir.y
                    sz = drawer.slideDir.z
                    slide = drawer.currentSlide
                    width = w
                    height = h
                    depth = d
                    woodVbo = woodVboId
                    woodVerts = woodMesh.vertexCount
                    metalVbo = metalVboId
                    metalVerts = metalMesh.vertexCount
                    this.useOak = useOak
                }
            )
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

        // Sculpted 3D Doors, Reinforced Front Exit Door, Wrought-Iron Escape Gate, Vault Safe Door & Brass Lever Handle
        val woodDoorVerts = MeshShapes.buildSculptedWoodDoorLeaf()
        sculptedWoodDoorVbo = createVbo(woodDoorVerts) to (woodDoorVerts.size / 11)
        val frontExitVerts = MeshShapes.buildSculptedFrontExitDoorLeaf()
        sculptedFrontExitDoorVbo = createVbo(frontExitVerts) to (frontExitVerts.size / 11)
        val ironGateVerts = MeshShapes.buildSculptedIronGateLeaf()
        sculptedIronGateVbo = createVbo(ironGateVerts) to (ironGateVerts.size / 11)
        val safeDoorVerts = MeshShapes.buildSculptedSafeDoorLeaf()
        sculptedSafeDoorVbo = createVbo(safeDoorVerts) to (safeDoorVerts.size / 11)
        val leverVerts = MeshShapes.buildDoorLeverHandle()
        leverHandleVbo = createVbo(leverVerts) to (leverVerts.size / 11)

        // Detailed Wooden Barricade Plank for Front Exit Door (centered, 1.76 x 0.22 x 0.07)
        val plankMesh = LowPolyMeshBuilder(fullTextureUvMode = true).apply {
            addChamferedBox(-0.88f, -0.11f, -0.035f, 0.88f, 0.11f, 0.035f, bevel = 0.012f, r = 0.86f, g = 0.68f, b = 0.44f, tileIndex = TextureAtlasBuilder.MAT_OAK_FURNITURE, bevelBottom = true)
            // Twin steel mounting brackets & forged hex lag-bolts at both ends
            for (bx in listOf(-0.68f, 0.68f)) {
                addChamferedBox(bx - 0.06f, -0.116f, -0.044f, bx + 0.06f, 0.116f, 0.044f, bevel = 0.008f, r = 0.28f, g = 0.30f, b = 0.34f, tileIndex = TextureAtlasBuilder.TILE_METAL)
                for (by in listOf(-0.06f, 0.06f)) {
                    addCylinder(bx, by - 0.008f, -0.048f, radius = 0.016f, height = 0.016f, segments = 6, r = 0.56f, g = 0.58f, b = 0.62f, tileIndex = TextureAtlasBuilder.TILE_METAL)
                    addOrientedBox(bx, by, -0.052f, 0.016f, 0.016f, 0.016f, r = 0.58f, g = 0.60f, b = 0.64f, tileIndex = TextureAtlasBuilder.TILE_METAL)
                }
            }
            // Diagonal weathered center reinforcement cleat
            addChamferedBox(-0.08f, -0.114f, -0.040f, 0.08f, 0.114f, 0.040f, bevel = 0.006f, r = 0.72f, g = 0.54f, b = 0.34f, tileIndex = TextureAtlasBuilder.MAT_OAK_FURNITURE)
        }
        frontPlankVbo = createVbo(plankMesh.toFloatArray()) to plankMesh.vertexCount

        // Detailed Steel Sliding Latch Bar for Backyard Escape Gate (centered, 1.16 x 0.10 x 0.06)
        val latchMesh = LowPolyMeshBuilder(fullTextureUvMode = true).apply {
            addChamferedBox(-0.58f, -0.05f, -0.03f, 0.58f, 0.05f, 0.03f, bevel = 0.008f, r = 0.62f, g = 0.66f, b = 0.72f, tileIndex = TextureAtlasBuilder.TILE_METAL, bevelBottom = true)
            // Guide U-brackets clamping latch bar
            for (gx in listOf(-0.42f, 0.42f)) {
                addChamferedBox(gx - 0.045f, -0.068f, -0.042f, gx + 0.045f, 0.068f, 0.042f, bevel = 0.006f, r = 0.24f, g = 0.26f, b = 0.30f, tileIndex = TextureAtlasBuilder.TILE_METAL)
                addOrientedBox(gx, 0f, 0.046f, 0.016f, 0.016f, 0.018f, r = 0.76f, g = 0.78f, b = 0.82f, tileIndex = TextureAtlasBuilder.TILE_METAL)
            }
            // Rusted heavy hex bolts locking both ends + vertical drop-pin handle
            for (bx in listOf(-0.52f, 0.52f)) {
                addOrientedBox(bx, 0f, 0.038f, 0.022f, 0.022f, 0.022f, rollDeg = 30f, r = 0.56f, g = 0.38f, b = 0.26f, tileIndex = TextureAtlasBuilder.TILE_METAL)
            }
            addCylinder(0.18f, -0.14f, 0.048f, radius = 0.014f, height = 0.19f, segments = 8, r = 0.38f, g = 0.40f, b = 0.44f, tileIndex = TextureAtlasBuilder.TILE_METAL)
            addRoundedDome(0.18f, 0.05f, 0.048f, 0.022f, 0.022f, 0.022f, 2, 8, 0.88f, 0.72f, 0.30f, TextureAtlasBuilder.TILE_METAL)
        }
        gateLatchBarVbo = createVbo(latchMesh.toFloatArray()) to latchMesh.vertexCount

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

        // Highly detailed laminated brass Padlock with bottom keyhole plug, shackle collars & arched steel shackle
        val lockMesh = LowPolyMeshBuilder().apply {
            val brassR = 0.94f; val brassG = 0.76f; val brassB = 0.26f
            val steelR = 0.82f; val steelG = 0.85f; val steelB = 0.88f
            val darkR = 0.18f; val darkG = 0.18f; val darkB = 0.22f

            addChamferedBox(-0.064f, -0.096f, -0.025f, 0.064f, 0.068f, 0.025f, bevel = 0.011f, r = brassR, g = brassG, b = brassB, tileIndex = TextureAtlasBuilder.TILE_METAL, bevelBottom = true)
            for (py in listOf(-0.066f, -0.026f, 0.014f, 0.052f)) {
                addOrientedBox(0f, py, 0.0255f, 0.061f, 0.003f, 0.0018f, r = brassR * 0.76f, g = brassG * 0.76f, b = brassB * 0.76f, tileIndex = TextureAtlasBuilder.TILE_METAL)
                addOrientedBox(0f, py, -0.0255f, 0.061f, 0.003f, 0.0018f, r = brassR * 0.76f, g = brassG * 0.76f, b = brassB * 0.76f, tileIndex = TextureAtlasBuilder.TILE_METAL)
            }
            // Recessed keyhole cylinder plug + teardrop slot (visible from front too!)
            addCylinder(0f, -0.098f, 0f, 0.018f, 0.005f, 12, darkR, darkG, darkB, TextureAtlasBuilder.TILE_METAL)
            addBox(-0.004f, -0.032f, -0.028f, 0.004f, -0.004f, -0.024f, 0.06f, 0.06f, 0.08f, TextureAtlasBuilder.TILE_METAL)
            addCylinder(0f, -0.008f, -0.026f, 0.010f, 0.008f, 8, 0.06f, 0.06f, 0.08f, TextureAtlasBuilder.TILE_METAL)
            addBox(-0.004f, -0.032f, 0.024f, 0.004f, -0.004f, 0.028f, 0.06f, 0.06f, 0.08f, TextureAtlasBuilder.TILE_METAL)
            addCylinder(0f, -0.008f, 0.026f, 0.010f, 0.008f, 8, 0.06f, 0.06f, 0.08f, TextureAtlasBuilder.TILE_METAL)

            // Steel shackle collars + 5-segment arched hardened steel shackle
            addCylinder(-0.040f, 0.068f, 0f, 0.018f, 0.012f, 10, steelR * 0.85f, steelG * 0.85f, steelB * 0.85f, TextureAtlasBuilder.TILE_METAL)
            addCylinder(0.040f, 0.068f, 0f, 0.018f, 0.012f, 10, steelR * 0.85f, steelG * 0.85f, steelB * 0.85f, TextureAtlasBuilder.TILE_METAL)
            addCylinder(-0.040f, 0.078f, 0f, 0.012f, 0.056f, 8, steelR, steelG, steelB, TextureAtlasBuilder.TILE_METAL)
            addCylinder(0.040f, 0.078f, 0f, 0.012f, 0.056f, 8, steelR, steelG, steelB, TextureAtlasBuilder.TILE_METAL)
            addOrientedBox(-0.028f, 0.143f, 0f, 0.018f, 0.011f, 0.011f, rollDeg = 36f, r = steelR, g = steelG, b = steelB, tileIndex = TextureAtlasBuilder.TILE_METAL)
            addOrientedBox(0.028f, 0.143f, 0f, 0.018f, 0.011f, 0.011f, rollDeg = -36f, r = steelR, g = steelG, b = steelB, tileIndex = TextureAtlasBuilder.TILE_METAL)
            addOrientedBox(0f, 0.156f, 0f, 0.024f, 0.011f, 0.011f, r = steelR * 1.05f, g = steelG * 1.05f, b = steelB * 1.05f, tileIndex = TextureAtlasBuilder.TILE_METAL)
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

        // Sculpted Front Door Keypad Housing + Conduit + LCD + 3x4 raised tactile buttons
        val keypad = LowPolyMeshBuilder().apply {
            addChamferedBox(-0.118f, -0.172f, -0.050f, 0.118f, 0.168f, 0.022f, bevel = 0.008f, r = 0.22f, g = 0.25f, b = 0.30f, tileIndex = TextureAtlasBuilder.TILE_METAL)
            addChamferedBox(-0.096f, -0.148f, -0.058f, 0.096f, 0.142f, -0.048f, bevel = 0.005f, r = 0.36f, g = 0.40f, b = 0.45f, tileIndex = TextureAtlasBuilder.TILE_METAL)
            addCylinder(0f, 0.165f, -0.012f, radius = 0.016f, height = 0.32f, segments = 8, r = 0.42f, g = 0.46f, b = 0.50f, tileIndex = TextureAtlasBuilder.TILE_METAL)
            addBox(-0.074f, 0.052f, -0.064f, 0.074f, 0.112f, -0.055f, 0.06f, 0.20f, 0.18f, TextureAtlasBuilder.TILE_LAMP_GLOW)
            for (row in 0 until 4) {
                for (col in 0 until 3) {
                    val bx = (col - 1) * 0.048f
                    val by = 0.014f - row * 0.040f
                    addBox(bx - 0.016f, by - 0.013f, -0.070f, bx + 0.016f, by + 0.013f, -0.056f, 0.84f, 0.86f, 0.90f, TextureAtlasBuilder.TILE_METAL)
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
        cachedVaseVerts36 = vaseVerts
        vaseVbo = createVbo(vaseVerts) to (vaseVerts.size / 11)

        val hammerGlb = GlbMeshLoader.loadAsset(context, "models/claw-hammer.glb", targetMaxDim = 0.34f)
        val hammerVerts = if (hammerGlb != null) {
            hammerUsesFlatGlb = true
            hammerTextureId = uploadEmbeddedTexture(hammerGlb.baseColorImageBytes)
            hammerGlb.vertices
        } else {
            hammerUsesFlatGlb = false
            hammerTextureId = 0
            MeshShapes.buildCrossPeinHammerFallback()
        }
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

        // Wishing Well Hollow Stave Oak Bucket + Iron Hoops & Bail Handle (interior floor top = y +0.025)
        val bucket = LowPolyMeshBuilder().apply {
            addCylinder(0f, 0f, 0f, 0.175f, 0.025f, 14, 0.46f, 0.32f, 0.20f, TextureAtlasBuilder.TILE_MAHOGANY)
            val segs = 12
            for (s in 0 until segs) {
                val aDeg = 360f * s / segs
                val aRad = Math.toRadians(aDeg.toDouble()).toFloat()
                val cosA = kotlin.math.cos(aRad)
                val sinA = kotlin.math.sin(aRad)
                val rMid = 0.194f
                val shade = if (s % 2 == 0) 1.0f else 0.90f
                addOrientedBox(
                    cx = cosA * rMid, cy = 0.126f, cz = sinA * rMid,
                    hx = 0.053f, hy = 0.122f, hz = 0.014f,
                    yawDeg = 90f - aDeg, pitchDeg = 11f,
                    r = 0.58f * shade, g = 0.41f * shade, b = 0.27f * shade,
                    tileIndex = TextureAtlasBuilder.TILE_MAHOGANY
                )
                // Lower & upper forged iron barrel hoops
                addOrientedBox(
                    cx = cosA * 0.197f, cy = 0.068f, cz = sinA * 0.197f,
                    hx = 0.057f, hy = 0.014f, hz = 0.008f,
                    yawDeg = 90f - aDeg, pitchDeg = 11f,
                    r = 0.24f, g = 0.26f, b = 0.30f,
                    tileIndex = TextureAtlasBuilder.TILE_METAL
                )
                addOrientedBox(
                    cx = cosA * 0.222f, cy = 0.204f, cz = sinA * 0.222f,
                    hx = 0.062f, hy = 0.014f, hz = 0.008f,
                    yawDeg = 90f - aDeg, pitchDeg = 11f,
                    r = 0.24f, g = 0.26f, b = 0.30f,
                    tileIndex = TextureAtlasBuilder.TILE_METAL
                )
            }
            // Forged iron bail ears + crossbar
            addBox(-0.232f, 0.18f, -0.013f, -0.210f, 0.365f, 0.013f, 0.28f, 0.30f, 0.34f, TextureAtlasBuilder.TILE_METAL)
            addBox(0.210f, 0.18f, -0.013f, 0.232f, 0.365f, 0.013f, 0.28f, 0.30f, 0.34f, TextureAtlasBuilder.TILE_METAL)
            addBox(-0.232f, 0.352f, -0.013f, 0.232f, 0.376f, 0.013f, 0.28f, 0.30f, 0.34f, TextureAtlasBuilder.TILE_METAL)
        }
        wellBucketVbo = createVbo(bucket.toFloatArray()) to bucket.vertexCount

        // Unit-height braided rope cylinder scaled dynamically from bucket bail to windlass axle
        val rope = LowPolyMeshBuilder().apply {
            addCylinder(0f, 0f, 0f, 0.016f, 1.0f, 8, 0.78f, 0.68f, 0.48f, TextureAtlasBuilder.TILE_OAK_FLOOR)
        }
        wellRopeVbo = createVbo(rope.toFloatArray()) to rope.vertexCount

        // Wishing Well Wooden Windlass Drum + Coiled Rope Wrap + Iron Axle & Crank Handle
        val windlass = LowPolyMeshBuilder().apply {
            addBox(-0.62f, -0.075f, -0.075f, 0.62f, 0.075f, 0.075f, 0.60f, 0.42f, 0.26f, TextureAtlasBuilder.TILE_MAHOGANY)
            for (cIdx in 0 until 5) {
                val x0 = -0.095f + cIdx * 0.038f
                addBox(x0, -0.098f, -0.098f, x0 + 0.032f, 0.098f, 0.098f, 0.76f, 0.65f, 0.45f, TextureAtlasBuilder.TILE_OAK_FLOOR)
            }
            addBox(-0.76f, -0.026f, -0.026f, 0.90f, 0.026f, 0.026f, 0.46f, 0.50f, 0.56f, TextureAtlasBuilder.TILE_METAL)
            addBox(0.84f, -0.026f, -0.026f, 0.90f, 0.28f, 0.026f, 0.46f, 0.50f, 0.56f, TextureAtlasBuilder.TILE_METAL)
            addBox(0.84f, 0.23f, -0.026f, 1.05f, 0.29f, 0.026f, 0.68f, 0.48f, 0.26f, TextureAtlasBuilder.TILE_OAK_FLOOR)
        }
        wellWindlassVbo = createVbo(windlass.toFloatArray()) to windlass.vertexCount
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
                ItemType.CERAMIC_VASE -> {
                    val baseVase = cachedVaseVerts36
                    if (baseVase != null) {
                        val s = 0.322f / 0.36f
                        FloatArray(baseVase.size) { idx ->
                            val rem = idx % 11
                            if (rem < 3) baseVase[idx] * s else baseVase[idx]
                        }
                    } else {
                        ObjMeshLoader.loadAsset(context, "models/ceramic_vase.obj", targetHeight = 0.322f)
                            ?: MeshShapes.buildCeramicVaseFallback()
                    }
                }
                ItemType.METAL_KETTLE -> MeshShapes.buildMetalKettle()
                ItemType.VINTAGE_RADIO -> MeshShapes.buildVintageRadio()
                ItemType.BRASS_CANDLESTICK -> MeshShapes.buildBrassCandlestick()
                ItemType.PORCELAIN_MUG -> MeshShapes.buildPorcelainMug()
            }
            itemVbos[type] = createVbo(verts) to (verts.size / 11)
            val outlineVerts = buildSmoothedOutlineVerts(verts)
            itemOutlineVbos[type] = createVbo(outlineVerts) to (outlineVerts.size / 11)
        }
        cachedVaseVerts36 = null
    }

    /**
     * Averages normals of coincident vertices so inverted-hull silhouette outlines
     * extrude seamlessly around hard-edged boxes, tools, and keys with zero corner gaps.
     */
    private fun buildSmoothedOutlineVerts(src: FloatArray): FloatArray {
        val out = src.copyOf()
        val vertCount = out.size / 11
        val accum = HashMap<Long, FloatArray>(vertCount)

        fun posKey(x: Float, y: Float, z: Float): Long {
            val ix = (Math.round(x * 1000f).toLong() and 0x1FFFFFL)
            val iy = (Math.round(y * 1000f).toLong() and 0x1FFFFFL)
            val iz = (Math.round(z * 1000f).toLong() and 0x1FFFFFL)
            return (ix shl 42) or (iy shl 21) or iz
        }

        for (i in 0 until vertCount) {
            val o = i * 11
            val key = posKey(out[o], out[o + 1], out[o + 2])
            val acc = accum.getOrPut(key) { FloatArray(3) }
            acc[0] += out[o + 3]
            acc[1] += out[o + 4]
            acc[2] += out[o + 5]
        }

        for (i in 0 until vertCount) {
            val o = i * 11
            val acc = accum[posKey(out[o], out[o + 1], out[o + 2])] ?: continue
            val len = sqrt(acc[0] * acc[0] + acc[1] * acc[1] + acc[2] * acc[2])
            if (len > 1e-4f) {
                val inv = 1f / len
                out[o + 3] = acc[0] * inv
                out[o + 4] = acc[1] * inv
                out[o + 5] = acc[2] * inv
            }
        }
        return out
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
        if (data.isEmpty()) return 0
        return try {
            val buf: FloatBuffer = ByteBuffer.allocateDirect(data.size * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
                .put(data)
            buf.position(0)
            val ids = IntArray(1)
            GLES20.glGenBuffers(1, ids, 0)
            if (ids[0] == 0) return 0
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, ids[0])
            GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, data.size * 4, buf, GLES20.GL_STATIC_DRAW)
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
            allocatedVboIds.add(ids[0])
            ids[0]
        } catch (t: Throwable) {
            android.util.Log.e("HouseRenderer", "VBO creation failed (${data.size} floats)", t)
            0
        }
    }

    private fun uploadEmbeddedTexture(imageBytes: ByteArray?): Int {
        if (imageBytes == null || imageBytes.isEmpty()) return 0
        val maxDim = minOf(qualityProfile.maxTextureSize, maxGlTextureSize).coerceAtLeast(128)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size, bounds) }
        var sampleSize = TextureAtlasBuilder.computeSampleSize(bounds.outWidth, bounds.outHeight, maxDim)
        var bitmap: android.graphics.Bitmap? = null
        repeat(3) {
            if (bitmap != null) return@repeat
            try {
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = if (qualityProfile.useRgb565) {
                        android.graphics.Bitmap.Config.RGB_565
                    } else {
                        android.graphics.Bitmap.Config.ARGB_8888
                    }
                }
                bitmap = BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size, opts)
            } catch (_: OutOfMemoryError) {
                sampleSize = sampleSize shl 1
            } catch (_: Throwable) {
                return 0
            }
        }
        val bmp = bitmap ?: return 0
        if (bmp.isRecycled || bmp.width <= 0 || bmp.height <= 0) return 0
        val isPot = TextureAtlasBuilder.isPowerOfTwo(bmp.width) && TextureAtlasBuilder.isPowerOfTwo(bmp.height)
        return try {
            val ids = IntArray(1)
            GLES20.glGenTextures(1, ids, 0)
            val texId = ids[0]
            if (texId != 0) {
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
                GLES20.glTexParameteri(
                    GLES20.GL_TEXTURE_2D,
                    GLES20.GL_TEXTURE_MIN_FILTER,
                    if (isPot) GLES20.GL_LINEAR_MIPMAP_NEAREST else GLES20.GL_LINEAR
                )
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
                val wrap = if (isPot) GLES20.GL_REPEAT else GLES20.GL_CLAMP_TO_EDGE
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, wrap)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, wrap)
                GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0)
                if (isPot) {
                    GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
                    if (GLES20.glGetError() != GLES20.GL_NO_ERROR) {
                        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
                    }
                }
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
                allocatedTextureIds.add(texId)
            }
            bmp.recycle()
            texId
        } catch (_: Throwable) {
            runCatching { bmp.recycle() }
            0
        }
    }
}
