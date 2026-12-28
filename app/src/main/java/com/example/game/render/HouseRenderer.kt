package com.example.game.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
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
import com.example.game.model.TvPlaybackState
import com.example.game.model.Vec3
import com.example.game.model.physicsSpec
import com.example.game.world.DetailedFurnitureBuilder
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
    private val onFirstFrameRendered: () -> Unit = {}
) : GLSurfaceView.Renderer {

    private val firstFrameReported = AtomicBoolean(false)
    private val mainHandler = Handler(Looper.getMainLooper())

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
        val zoneId: Int = 6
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
        var alpha = 1f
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
    private var haseebClosedEyesTextureId = 0
    private var bloodPoolTextureId = 0
    private var softShadowTextureId = 0
    private var bloodPoolQuadVbo = 0 to 0
    private var tvScreenQuadVbo = 0 to 0
    private val tvStaticTexIds = IntArray(4)
    private var tvCrackedTexId = 0
    private var hammerTextureId = 0
    private var hammerUsesFlatGlb = false
    private var materialTextures: Map<Int, Int> = emptyMap()
    private var mudTexId = 0
    private var gravelTexId = 0

    private val staticBatchVbos = ArrayList<StaticBatchVbo>(24)
    private val blendBatchVbos = ArrayList<StaticBatchVbo>(8)
    private var staticShadowVbo: StaticBatchVbo? = null
    private val drawerBatchVbos = ArrayList<DrawerBatchVbo>(32)

    // 0..1 cornered box meshes (for plank / bolt bar / sculpted doors)
    private var unitBoxVertexCount = 0
    private var doorPanelBoxVboId = 0
    private var mahoganyBoxVboId = 0
    private var solidBoxVboId = 0
    private var sculptedWoodDoorVbo = 0 to 0
    private var sculptedIronGateVbo = 0 to 0
    private var sculptedSafeDoorVbo = 0 to 0
    private var leverHandleVbo = 0 to 0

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
    private var plankBarricadeVbo = 0 to 0
    private var gateBoltVbo = 0 to 0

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

    // Pre-allocated permanent-light frame arrays & O(1) zone-indexed uniform cache (all 27 lights permanent, zero culling!)
    private val frameLightPosRad = FloatArray(32 * 4)
    private val frameLightColor = FloatArray(32 * 4)
    private val frameLightBoundsMin = FloatArray(32 * 4)
    private val frameLightBoundsMax = FloatArray(32 * 4)
    private val lightPosRadBuf = FloatArray(HouseShader.MAX_ACTIVE_LIGHTS * 4)
    private val lightColorBuf = FloatArray(HouseShader.MAX_ACTIVE_LIGHTS * 4)
    private val lightBoundsMinBuf = FloatArray(HouseShader.MAX_ACTIVE_LIGHTS * 4)
    private val lightBoundsMaxBuf = FloatArray(HouseShader.MAX_ACTIVE_LIGHTS * 4)
    private var lastUploadedZoneId = -1
    private val zoneLightIndices: Array<IntArray> = arrayOf(
        // 0: Basement (4 lights)
        intArrayOf(17, 18, 19, 20),
        // 1: Backyard & Tool Shed (4 lights)
        intArrayOf(23, 24, 25, 26),
        // 2: Ground Floor West + Foyer + Stairwell + Front Porch (8 lights)
        intArrayOf(0, 1, 2, 3, 4, 7, 8, 21),
        // 3: Ground Floor East + Foyer + Basement Stairwell + Front Porch (8 lights)
        intArrayOf(0, 1, 5, 6, 9, 10, 20, 21),
        // 4: Upper Floor West + Hall + Stairwell + Balcony (6 lights)
        intArrayOf(2, 11, 12, 13, 15, 22),
        // 5: Upper Floor East + Hall + Balcony (5 lights)
        intArrayOf(11, 12, 14, 16, 22),
        // 6: Unsplit small global fallback (main hallway, stairwells & porches)
        intArrayOf(0, 1, 2, 11, 12, 20, 21, 24)
    )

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
    private var lastPickupGlow = -1f

    private val allocatedVboIds = ArrayList<Int>(96)
    private val allocatedTextureIds = ArrayList<Int>(40)

    private val manorLights = arrayOf(
        // Ground Floor — inner wall faces (±0.12m inside wall centerlines), floor 0.00m, maxY 2.89m (covers buried 2.88m wall tops, 0.11m below 2nd floor 3.00m)
        ManorLightDef(0.0f, 2.34f, 5.70f, 8.2f, 1.06f, 0.84f, 0.54f, 0.22f, false, 3.1f, 0.025f, -3.08f, 0.00f, -8.88f, 3.08f, 2.89f, 9.38f),          // 1. Foyer chandelier
        ManorLightDef(0.0f, 2.34f, -4.80f, 8.0f, 1.00f, 0.80f, 0.50f, 0.20f, false, 4.1f, 0.03f, -3.08f, 0.00f, -8.88f, 3.08f, 2.89f, 9.38f),          // 2. North hallway pendant
        ManorLightDef(-1.30f, 2.43f, 0.70f, 7.8f, 1.06f, 0.84f, 0.52f, 0.18f, false, 0.0f, 0.0f, -2.842f, 0.00f, -1.54f, -1.158f, 2.72f, 2.96f, permanent = true),    // 3. Foyer stairwell wall sconce (isolated inside shaft below 2.78m ceiling)
        ManorLightDef(-7.20f, 2.34f, 5.10f, 7.8f, 1.06f, 0.84f, 0.52f, 0.22f, false, 2.2f, 0.025f, -11.38f, 0.00f, 1.32f, -3.32f, 2.89f, 9.38f),       // 4. Living room pendant
        ManorLightDef(-9.95f, 0.46f, 5.10f, 5.6f, 1.14f, 0.58f, 0.22f, 0.16f, false, 7.2f, 0.08f, -11.38f, 0.00f, 1.32f, -3.32f, 2.89f, 9.38f),        // 5. Fireplace hearth embers
        ManorLightDef(6.60f, 2.34f, 5.20f, 7.8f, 1.06f, 0.86f, 0.56f, 0.22f, false, 3.4f, 0.025f, 3.32f, 0.00f, 1.32f, 11.38f, 2.89f, 9.38f),          // 6. Kitchen chandelier
        ManorLightDef(10.82f, 2.00f, 5.37f, 5.0f, 1.08f, 0.90f, 0.62f, 0.18f, false, 2.1f, 0.02f, 3.32f, 0.00f, 1.32f, 11.38f, 2.89f, 9.38f),          // 7. Kitchen range hood light
        ManorLightDef(-7.20f, 2.34f, -4.40f, 7.6f, 1.00f, 0.92f, 0.78f, 0.20f, false, 2.6f, 0.02f, -11.38f, 0.00f, -8.88f, -3.32f, 2.89f, 1.08f),      // 8. Bathroom ceiling pendant
        ManorLightDef(-11.15f, 2.06f, -0.55f, 6.2f, 0.98f, 0.92f, 0.78f, 0.18f, false, 1.9f, 0.02f, -11.38f, 0.00f, -8.88f, -3.32f, 2.89f, 1.08f),     // 9. Bathroom vanity sconces
        ManorLightDef(7.30f, 2.34f, -4.50f, 7.8f, 1.04f, 0.82f, 0.52f, 0.20f, false, 2.8f, 0.025f, 3.32f, 0.00f, -8.88f, 11.38f, 2.89f, 1.08f),         // 10. Study ceiling pendant
        ManorLightDef(11.24f, 2.23f, -2.35f, 6.0f, 1.04f, 0.82f, 0.50f, 0.17f, false, 3.0f, 0.025f, 3.32f, 0.00f, -8.88f, 11.38f, 2.89f, 1.08f),        // 11. Study East sconce
        // Second Floor — floor 3.00m, maxY 6.12m (covers buried 6.04m wall tops, 0.13m below roof 6.25m)
        ManorLightDef(0.0f, 5.58f, 6.00f, 8.6f, 1.04f, 0.84f, 0.54f, 0.20f, false, 3.6f, 0.025f, -4.48f, 3.00f, -8.88f, 4.48f, 6.12f, 9.38f),           // 12. Upper hall chandelier
        ManorLightDef(0.0f, 5.58f, -4.50f, 8.6f, 1.02f, 0.82f, 0.52f, 0.20f, false, 3.2f, 0.025f, -4.48f, 3.00f, -8.88f, 4.48f, 6.12f, 9.38f),          // 13. Upper north hallway pendant
        ManorLightDef(-8.00f, 5.58f, 4.80f, 7.8f, 1.04f, 0.82f, 0.52f, 0.20f, false, 2.7f, 0.025f, -11.38f, 3.00f, -0.88f, -4.72f, 6.12f, 9.38f),       // 14. Master bedroom pendant
        ManorLightDef(8.00f, 5.58f, 4.80f, 7.8f, 1.02f, 0.82f, 0.52f, 0.20f, false, 2.4f, 0.025f, 4.72f, 3.00f, -0.88f, 11.38f, 6.12f, 9.38f),          // 15. Guest bedroom pendant
        ManorLightDef(-8.00f, 5.58f, -5.00f, 7.8f, 1.00f, 0.80f, 0.50f, 0.20f, false, 4.5f, 0.03f, -11.38f, 3.00f, -8.88f, -4.72f, 6.12f, -1.12f),      // 16. Nursery pendant
        ManorLightDef(8.00f, 5.58f, -5.00f, 7.8f, 1.04f, 0.84f, 0.54f, 0.20f, false, 3.9f, 0.03f, 4.72f, 3.00f, -8.88f, 11.38f, 6.12f, -1.12f),         // 17. Attic workshop pendant
        // Basement Cellar — floor -3.00m, maxY -0.10m (covers buried -0.20m wall tops, 0.10m below ground floor 0.00m)
        ManorLightDef(-1.50f, -0.68f, -2.50f, 8.0f, 0.96f, 0.80f, 0.56f, 0.20f, false, 5.8f, 0.045f, -5.88f, -3.00f, -8.88f, 5.88f, -0.10f, 1.88f),     // 18. Cellar west pendant
        ManorLightDef(3.80f, -0.68f, -4.80f, 8.0f, 0.96f, 0.78f, 0.54f, 0.20f, false, 4.9f, 0.045f, -5.88f, -3.00f, -8.88f, 5.88f, -0.10f, 1.88f),      // 19. Cellar east pendant
        ManorLightDef(-2.50f, -0.79f, 1.74f, 5.8f, 1.02f, 0.82f, 0.52f, 0.18f, false, 3.5f, 0.03f, -5.88f, -3.00f, -8.88f, 5.88f, -0.10f, 1.88f),       // 20. Cellar breaker sconce
        ManorLightDef(2.74f, -0.55f, -4.10f, 7.8f, 1.06f, 0.84f, 0.52f, 0.18f, false, 0.0f, 0.0f, 1.198f, -3.00f, -6.02f, 2.882f, -0.26f, -1.04f, permanent = true), // 21. Basement stairwell sconce (isolated inside shaft below -0.22m ceiling)
        // Outdoor Porches, Balcony & Backyard Fixtures
        ManorLightDef(0.0f, 2.38f, 9.95f, 9.6f, 1.22f, 0.84f, 0.42f, 0.36f, true, 4.4f, 0.04f, -9.00f, -0.50f, 9.62f, 9.00f, 2.78f, 18.00f),            // 22. Front porch lantern
        ManorLightDef(0.0f, 5.65f, 9.95f, 8.6f, 1.18f, 0.84f, 0.44f, 0.32f, true, 3.8f, 0.035f, -6.00f, 3.00f, 9.62f, 6.00f, 6.40f, 16.00f),            // 23. Upper balcony hanging lantern
        ManorLightDef(0.0f, 2.38f, -9.35f, 9.6f, 1.20f, 0.82f, 0.40f, 0.36f, true, 4.8f, 0.04f, -11.80f, -0.50f, -19.00f, 11.80f, 3.80f, -9.12f),       // 24. Back porch lantern
        ManorLightDef(
            -2.05f,
            com.example.game.world.BackyardTerrain.heightAt(-2.05f, -11.8f) + 2.28f,
            -11.80f,
            10.6f, 1.16f, 0.80f, 0.42f, 0.34f, true, 5.2f, 0.05f, -11.80f, -0.50f, -20.00f, 11.80f, 5.80f, -9.12f
        ),                                                                                                                                              // 25. Backyard lamppost
        ManorLightDef(0.0f, 2.18f, -18.28f, 9.0f, 1.14f, 0.78f, 0.40f, 0.32f, true, 3.3f, 0.035f, -11.80f, -0.50f, -25.00f, 11.80f, 5.40f, -9.12f),     // 26. Gate arch lantern
        ManorLightDef(-8.30f, 2.04f, -15.40f, 7.2f, 1.06f, 0.84f, 0.52f, 0.22f, true, 4.0f, 0.035f, -10.28f, 0.00f, -17.28f, -6.32f, 2.55f, -12.12f)    // 27. Tool shed ceiling pendant
    )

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
        mudTexId = materialTextures[TextureAtlasBuilder.MAT_MUD_SOIL] ?: houseAtlasTextureId
        gravelTexId = materialTextures[TextureAtlasBuilder.MAT_GRAVEL_PATH] ?: houseAtlasTextureId
        haseebTextureId = TextureAtlasBuilder.uploadHaseebTexture(context).also {
            if (it != 0) allocatedTextureIds.add(it)
        }
        haseebClosedEyesTextureId = TextureAtlasBuilder.uploadHaseebClosedEyesTexture(context).also {
            if (it != 0) allocatedTextureIds.add(it)
        }
        bloodPoolTextureId = TextureAtlasBuilder.uploadBloodPoolTexture().also {
            if (it != 0) allocatedTextureIds.add(it)
        }
        softShadowTextureId = TextureAtlasBuilder.uploadSoftShadowTexture().also {
            if (it != 0) allocatedTextureIds.add(it)
        }
        uploadBloodPoolQuad()
        uploadTvScreenResources()

        uploadStaticHouseMesh()
        uploadUnitBoxMeshes()
        uploadRoundedPropMeshes()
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
        staticShadowVbo = null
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
        sculptedIronGateVbo = 0 to 0
        sculptedSafeDoorVbo = 0 to 0
        leverHandleVbo = 0 to 0
        hammerPropVbo = 0 to 0
        centeredBoxVboId = 0
        houseAtlasTextureId = 0
        haseebTextureId = 0
        haseebClosedEyesTextureId = 0
        bloodPoolTextureId = 0
        softShadowTextureId = 0
        bloodPoolQuadVbo = 0 to 0
        tvScreenQuadVbo = 0 to 0
        tvStaticTexIds.fill(0)
        tvCrackedTexId = 0
        hammerTextureId = 0
        hammerUsesFlatGlb = false
        mudTexId = 0
        gravelTexId = 0
        materialTextures = emptyMap()
        itemVbos.clear()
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

    private fun setMaterialFlags(isTerrain: Float, isSky: Float, emissive: Float) {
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
    }

    private fun setPickupGlow(enabled: Float) {
        if (enabled != lastPickupGlow) {
            lastPickupGlow = enabled
            GLES20.glUniform1f(shader.uPickupGlowLoc, enabled)
        }
    }

    private fun preparePermanentFrameLights(isDarkMode: Boolean) {
        lastUploadedZoneId = -1
        if (isDarkMode) {
            GLES20.glUniform1i(shader.uActiveLightCountLoc, 0)
            lastUploadedZoneId = -2
            return
        }
        val t = animTimeSec
        for (k in manorLights.indices) {
            val l = manorLights[k]
            val flicker = 1.0f + sin(t * l.flickerSpeed + k * 1.7f) * l.flickerAmp
            val modeScale = if (l.isOutdoor) 1.66f else 1.56f
            val effRadius = l.radius * 1.12f
            val gain = flicker * modeScale
            val base = k * 4
            frameLightPosRad[base] = l.x
            frameLightPosRad[base + 1] = l.y
            frameLightPosRad[base + 2] = l.z
            frameLightPosRad[base + 3] = effRadius * effRadius
            frameLightColor[base] = l.r * gain
            frameLightColor[base + 1] = l.g * gain
            frameLightColor[base + 2] = l.b * gain
            frameLightColor[base + 3] = l.spec * modeScale
            frameLightBoundsMin[base] = l.minX
            frameLightBoundsMin[base + 1] = l.minY
            frameLightBoundsMin[base + 2] = l.minZ
            frameLightBoundsMin[base + 3] = 1.0f / effRadius
            frameLightBoundsMax[base] = l.maxX
            frameLightBoundsMax[base + 1] = l.maxY
            frameLightBoundsMax[base + 2] = l.maxZ
            frameLightBoundsMax[base + 3] = 0f
        }
    }

    private fun zoneForPoint(x: Float, y: Float, z: Float): Int = when {
        y < -0.15f -> 0
        z < -9.05f -> 1
        y < 2.95f -> if (x < 0f) 2 else 3
        else -> if (x < 0f) 4 else 5
    }

    /**
     * O(1) permanent zone light binder — zero sorting, zero frustum/floor/distance culling!
     * All 27 lights remain permanently on across the 6 spatial zones (4–8 lights per vertex).
     */
    private fun bindZoneLights(isDarkMode: Boolean, zoneId: Int) {
        if (isDarkMode || zoneId == lastUploadedZoneId) return
        lastUploadedZoneId = zoneId
        val list = zoneLightIndices[zoneId.coerceIn(0, zoneLightIndices.lastIndex)]
        val count = list.size
        for (i in 0 until count) {
            val src = list[i] * 4
            val dst = i * 4
            lightPosRadBuf[dst] = frameLightPosRad[src]
            lightPosRadBuf[dst + 1] = frameLightPosRad[src + 1]
            lightPosRadBuf[dst + 2] = frameLightPosRad[src + 2]
            lightPosRadBuf[dst + 3] = frameLightPosRad[src + 3]
            lightColorBuf[dst] = frameLightColor[src]
            lightColorBuf[dst + 1] = frameLightColor[src + 1]
            lightColorBuf[dst + 2] = frameLightColor[src + 2]
            lightColorBuf[dst + 3] = frameLightColor[src + 3]
            lightBoundsMinBuf[dst] = frameLightBoundsMin[src]
            lightBoundsMinBuf[dst + 1] = frameLightBoundsMin[src + 1]
            lightBoundsMinBuf[dst + 2] = frameLightBoundsMin[src + 2]
            lightBoundsMinBuf[dst + 3] = frameLightBoundsMin[src + 3]
            lightBoundsMaxBuf[dst] = frameLightBoundsMax[src]
            lightBoundsMaxBuf[dst + 1] = frameLightBoundsMax[src + 1]
            lightBoundsMaxBuf[dst + 2] = frameLightBoundsMax[src + 2]
            lightBoundsMaxBuf[dst + 3] = frameLightBoundsMax[src + 3]
        }
        GLES20.glUniform1i(shader.uActiveLightCountLoc, count)
        GLES20.glUniform4fv(shader.uLightPosRadLoc, count, lightPosRadBuf, 0)
        GLES20.glUniform4fv(shader.uLightColorLoc, count, lightColorBuf, 0)
        GLES20.glUniform4fv(shader.uLightBoundsMinLoc, count, lightBoundsMinBuf, 0)
        GLES20.glUniform4fv(shader.uLightBoundsMaxLoc, count, lightBoundsMaxBuf, 0)
    }

    private fun bindPermanentLightsForPoint(isDarkMode: Boolean, px: Float, py: Float, pz: Float, pad: Float = 0.45f) {
        if (isDarkMode) return
        bindZoneLights(false, zoneForPoint(px, py, pz))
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
        val rawDt = ((now - lastTimeNs) / 1_000_000_000.0f).coerceIn(0.001f, 0.05f)
        lastTimeNs = now
        smoothedDt = if (smoothedDt <= 0f) rawDt else (smoothedDt * 0.55f + rawDt * 0.45f)
        val dt = smoothedDt.coerceIn(0.001f, 0.05f)
        animTimeSec = (animTimeSec + dt) % 628.3185f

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
        val balconyBloodP: Float
        val balconyBloodCenterCopy: Vec3
        val masterTvGeo: DetailedFurnitureBuilder.MasterTvGeometry
        val tvStateCopy: TvPlaybackState
        val tvBlastP: Float
        val tvDestroyedCopy: Boolean
        val shakeYawDeg: Float
        val shakePitchDeg: Float
        val shakeRollDeg: Float

        synchronized(engine.lock) {
            eye = engine.getEyePosition()
            targetYawDeg = engine.yawDeg
            targetPitchDeg = engine.pitchDeg
            instantCam = engine.isWakingUp || engine.isCollapsing || engine.isBalconyCutscene
            isDarkMode = engine.darkMode && !engine.modFullbright && !engine.isBalconyCutscene
            flashOn = isDarkMode && engine.isFlashlightOn && engine.playerMode != PlayerMode.HIDING && !engine.isBalconyCutscene
            heldItem = engine.heldItem
            rollDeg = engine.cameraRollDeg
            walkBobPhaseCopy = engine.walkBobPhase
            haseebSnap = engine.haseebSnapshot
            hideViewmodel = engine.playerMode == PlayerMode.HIDING || engine.isCollapsing || engine.isBalconyCutscene || engine.isWakingUp
            balconyBloodP = engine.balconyBloodProgress
            balconyBloodCenterCopy = engine.balconyBloodCenter
            tvStateCopy = engine.tvPlaybackState
            tvBlastP = engine.tvBlastProgress
            tvDestroyedCopy = engine.tvDestroyed
            shakeYawDeg = engine.cameraShakeYawDeg
            shakePitchDeg = engine.cameraShakePitchDeg
            shakeRollDeg = engine.cameraShakeRollDeg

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
            masterTvGeo = w.masterTv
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
                s.alpha = if (tr.fadeOutTimer >= 0f) {
                    (tr.fadeOutTimer / com.example.game.model.BearTrapEntity.FADE_OUT_DURATION_SEC).coerceIn(0f, 1f)
                } else {
                    1f
                }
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

        val yawRad = Math.toRadians((renderYawDeg + shakeYawDeg).toDouble())
        val pitchRad = Math.toRadians((renderPitchDeg + shakePitchDeg).coerceIn(-82f, 82f).toDouble())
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
        GLES20.glEnableVertexAttribArray(shader.aNormalLoc)
        GLES20.glEnableVertexAttribArray(shader.aUvLoc)
        GLES20.glEnableVertexAttribArray(shader.aColorLoc)
        GLES20.glDisableVertexAttribArray(shader.aAlphaLoc)
        GLES20.glVertexAttrib1f(shader.aAlphaLoc, 1.0f)
        lastTintR = -1f
        lastIsTerrain = -1f
        lastIsSky = -1f
        lastEmissive = -1f
        lastPickupGlow = -1f
        setPickupGlow(0f)

        // Apply camera roll during wake-up / collapse / balcony throw animations + transient blast shake
        val rollRad = Math.toRadians((rollDeg + shakeRollDeg).toDouble())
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
        preparePermanentFrameLights(isDarkMode)

        // 1. Render Multi-Material Static Manor Architecture, 1-Pass Splat Terrain & Exterior Windows
        // Sorted by (zoneId, materialId) so consecutive draws share the exact same permanent light bitmask & texture
        // Defer Night Sky until after all opaque world geometry so Early-Z skips occluded sky pixels
        Matrix.setIdentityM(modelMatrix, 0)
        setTint(1f, 1f, 1f)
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
            val emissive = if (isDarkMode) {
                0f
            } else {
                when (batch.materialId) {
                    TextureAtlasBuilder.TILE_LAMP_GLOW -> 0.96f
                    TextureAtlasBuilder.MAT_EXT_WINDOW_GLOW -> 0.62f
                    else -> 0f
                }
            }
            setMaterialFlags(isTerrain, 0f, emissive)
            if (emissive < 0.90f) {
                bindZoneLights(isDarkMode, batch.zoneId)
            }
            drawVbo(batch.vboId, batch.vertexCount, modelMatrix)
        }

        setMaterialFlags(0f, 0f, 0f)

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
            bindPermanentLightsForPoint(isDarkMode, door.hx, door.hy + door.height * 0.5f, door.hz, 0.75f)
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
            bindPermanentLightsForPoint(isDarkMode, cab.hx, cab.hy + cab.height * 0.5f, cab.hz, 0.55f)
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
            bindPermanentLightsForPoint(isDarkMode, cx, cy, cz, 0.55f)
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
            bindPermanentLightsForPoint(isDarkMode, cx, cy, cz, 0.55f)
            drawVbo(dr.metalVbo, dr.metalVerts, modelMatrix)
        }

        // 5. Front Exit Locks & Interactive Hardware
        if (!plankRemoved) {
            if (oakTex != boundTexId) {
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, oakTex)
                boundTexId = oakTex
            }
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, -0.88f, 1.15f, 9.32f)
            Matrix.rotateM(modelMatrix, 0, -5f, 0f, 0f, 1f)
            Matrix.scaleM(modelMatrix, 0, 1.76f, 0.22f, 0.07f)
            setTint(0.88f, 0.70f, 0.48f)
            bindPermanentLightsForPoint(isDarkMode, 0f, 1.15f, 9.32f, 0.8f)
            drawVbo(plankBarricadeVbo.first, plankBarricadeVbo.second, modelMatrix)
        }

        if (houseAtlasTextureId != boundTexId) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, houseAtlasTextureId)
            boundTexId = houseAtlasTextureId
        }

        if (!padlockUnlocked) {
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, 0.52f, 0.92f, 9.28f)
            setTint(1.0f, 1.0f, 1.0f)
            bindPermanentLightsForPoint(isDarkMode, 0.52f, 0.92f, 9.28f, 0.6f)
            drawVbo(padlockVbo.first, padlockVbo.second, modelMatrix)
        }

        // Sculpted Front Door Keypad Housing + Tactile Buttons + Status LED
        if (isSphereInFrustum(keypadPos.x, keypadPos.y, keypadPos.z, 0.5f)) {
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, keypadPos.x, keypadPos.y, keypadPos.z)
            setTint(1f, 1f, 1f)
            bindPermanentLightsForPoint(isDarkMode, keypadPos.x, keypadPos.y, keypadPos.z, 0.5f)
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
            bindPermanentLightsForPoint(isDarkMode, wirePos.x, wirePos.y, wirePos.z, 0.5f)
            if (!alarmWireCut) {
                drawVbo(wireIntactVbo.first, wireIntactVbo.second, modelMatrix)
            } else {
                drawVbo(wireCutVbo.first, wireCutVbo.second, modelMatrix)
            }
        }

        // Detailed Basement Breaker Box
        if (isSphereInFrustum(breakerPos.x, breakerPos.y, breakerPos.z, 1.2f)) {
            bindPermanentLightsForPoint(isDarkMode, breakerPos.x, breakerPos.y, breakerPos.z, 0.6f)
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
                    // Full-size fuse seated snugly across both top (+0.115m) & bottom (-0.105m) brass clips
                    setMaterialFlags(0f, 0f, if (isDarkMode) 0f else 0.14f)
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, breakerPos.x - 0.12f, breakerPos.y - 0.125f, breakerPos.z - 0.23f)
                    Matrix.scaleM(modelMatrix, 0, 1.90f, 2.55f, 1.90f)
                    setTint(1.08f, 1.08f, 1.12f)
                    drawVbo(fVbo, fCount, modelMatrix)
                    setMaterialFlags(0f, 0f, 0f)
                }
            }
        }

        // Master Bedroom CRT TV dynamic glass screen, standby LED, VCR flash & blast FX
        if (tvScreenQuadVbo.first != 0 &&
            isSphereInFrustum(masterTvGeo.anchor.x, masterTvGeo.anchor.y, masterTvGeo.anchor.z, 1.8f)
        ) {
            bindPermanentLightsForPoint(isDarkMode, masterTvGeo.anchor.x, masterTvGeo.anchor.y, masterTvGeo.anchor.z, 0.9f)
            val isOverheatingStatic = tvStateCopy == TvPlaybackState.STATIC_NOISE ||
                tvStateCopy == TvPlaybackState.FADING_TO_VIDEO ||
                tvStateCopy == TvPlaybackState.FADING_FROM_VIDEO
            val isBlasting = tvStateCopy == TvPlaybackState.BLASTING
            // First BLAST erupts on an intact flashing tube, THEN it cracks & destroys at tvBlastP >= 0.20f
            val isCrackedNow = tvDestroyedCopy ||
                tvStateCopy == TvPlaybackState.DESTROYED ||
                (isBlasting && tvBlastP >= 0.20f)

            // 1. Dynamic CRT Glass Mesh facing EAST (+X)
            val screenTex = when {
                isCrackedNow -> tvCrackedTexId.takeIf { it != 0 } ?: whiteTex
                isOverheatingStatic || isBlasting -> {
                    val idx = ((animTimeSec * 28f).toInt() and 3)
                    tvStaticTexIds[idx].takeIf { it != 0 } ?: whiteTex
                }
                else -> whiteTex
            }
            if (screenTex != boundTexId) {
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, screenTex)
                boundTexId = screenTex
            }
            when {
                isBlasting && tvBlastP < 0.20f -> {
                    // Intact CRT flaring violently orange-white right at detonation before shattering
                    val surge = 0.65f + (tvBlastP / 0.20f) * 0.35f
                    setMaterialFlags(0f, 0f, 2.0f * surge)
                    setTint(1.0f, 0.78f, 0.42f)
                }
                isBlasting && tvBlastP < 0.42f -> {
                    // Freshly shattered glass glowing briefly from internal fireball
                    val f = 1f - ((tvBlastP - 0.20f) / 0.22f)
                    setMaterialFlags(0f, 0f, 1.15f * f)
                    setTint(1.0f, 0.56f, 0.24f)
                }
                isCrackedNow -> {
                    setMaterialFlags(0f, 0f, 0f)
                    setTint(0.68f, 0.64f, 0.62f)
                }
                isOverheatingStatic -> {
                    val flicker = if (tvStateCopy == TvPlaybackState.FADING_FROM_VIDEO) {
                        0.85f + 0.30f * sin(animTimeSec * 73f)
                    } else {
                        0.92f + 0.14f * sin(animTimeSec * 57f)
                    }
                    setMaterialFlags(0f, 0f, 1.25f * flicker)
                    setTint(0.88f, 0.95f, 1.0f)
                }
                else -> {
                    setMaterialFlags(0f, 0f, if (isDarkMode) 0.02f else 0.04f)
                    setTint(0.055f, 0.072f, 0.082f)
                }
            }
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, masterTvGeo.screenCenter.x, masterTvGeo.screenCenter.y, masterTvGeo.screenCenter.z)
            Matrix.scaleM(modelMatrix, 0, 1f, masterTvGeo.screenHalfHeight, masterTvGeo.screenHalfWidth)
            drawVbo(tvScreenQuadVbo.first, tvScreenQuadVbo.second, modelMatrix)

            // 2. Standby LED dot on right control panel
            if (whiteTex != boundTexId) {
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, whiteTex)
                boundTexId = whiteTex
            }
            when {
                isCrackedNow -> {
                    setMaterialFlags(0f, 0f, 0f)
                    setTint(0.08f, 0.06f, 0.06f)
                }
                isOverheatingStatic || isBlasting -> {
                    val blink = if (sin(animTimeSec * 22f) > 0f) 1f else 0.35f
                    setMaterialFlags(0f, 0f, 1.15f * blink)
                    if (tvStateCopy == TvPlaybackState.FADING_FROM_VIDEO || isBlasting) {
                        setTint(1.0f, 0.38f, 0.14f)
                    } else {
                        setTint(0.24f, 1.0f, 0.52f)
                    }
                }
                else -> {
                    setMaterialFlags(0f, 0f, 0.85f)
                    setTint(0.95f, 0.14f, 0.12f)
                }
            }
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, masterTvGeo.ledPos.x, masterTvGeo.ledPos.y, masterTvGeo.ledPos.z)
            Matrix.scaleM(modelMatrix, 0, 0.012f, 0.016f, 0.016f)
            drawVbo(centeredBoxVboId, centeredBoxVertexCount, modelMatrix)

            // 3. Play/Insert Button faint glowing indicator seated cleanly proud of red button cap (zero clipping!)
            if (!isCrackedNow) {
                setMaterialFlags(0f, 0f, if (isOverheatingStatic) 0.55f else 0.30f)
                setTint(if (isOverheatingStatic) 0.98f else 0.92f, if (isOverheatingStatic) 0.72f else 0.16f, 0.14f)
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, masterTvGeo.playButtonPos.x, masterTvGeo.playButtonPos.y, masterTvGeo.playButtonPos.z)
                Matrix.scaleM(modelMatrix, 0, 0.003f, 0.017f, 0.044f)
                drawVbo(centeredBoxVboId, centeredBoxVertexCount, modelMatrix)
            }
            setMaterialFlags(0f, 0f, 0f)

            // 4. Detailed multi-stage VCR/CRT blast FX (zero per-frame allocations, reuses unit box VBO!)
            if (isBlasting && tvBlastP < 0.995f) {
                val sc = masterTvGeo.vcrSlotCenter
                val scr = masterTvGeo.screenCenter
                val tSec = tvBlastP * 1.65f
                val fade = (1f - tvBlastP).coerceIn(0f, 1f)
                val emberPulse = 0.72f + 0.28f * sin(animTimeSec * 29f)

                // Stage A: Blinding electric arc flash + warm orange CRT fireball core
                if (tvBlastP < 0.28f) {
                    val fT = tvBlastP / 0.28f
                    val fInv = 1f - fT
                    val arcA = fInv * fInv * fInv
                    // Blue-white high-voltage capacitor discharge right at slot
                    setMaterialFlags(0f, 0f, 2.6f * arcA)
                    setTint(0.84f, 0.92f, 1.0f)
                    val arcS = 0.06f + fT * 0.26f
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, sc.x + 0.04f + fT * 0.07f, sc.y + 0.02f, sc.z)
                    Matrix.rotateM(modelMatrix, 0, tvBlastP * 320f, 1f, 0.4f, 0.2f)
                    Matrix.scaleM(modelMatrix, 0, arcS * 0.8f, arcS * 1.15f, arcS * 1.6f)
                    drawVbo(centeredBoxVboId, centeredBoxVertexCount, modelMatrix)

                    // Outer orange-gold fireball plume expanding outward
                    val fireS = 0.09f + fT * 0.44f
                    setMaterialFlags(0f, 0f, 2.0f * fInv * fInv)
                    setTint(1.0f, (0.72f - fT * 0.44f).coerceAtLeast(0.18f), 0.14f * fInv)
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, sc.x + 0.08f + fT * 0.18f, sc.y + 0.10f + fT * 0.12f, sc.z)
                    Matrix.rotateM(modelMatrix, 0, -tvBlastP * 190f, 0.2f, 1f, 0.4f)
                    Matrix.scaleM(modelMatrix, 0, fireS * 0.72f, fireS * 0.95f, fireS * 1.32f)
                    drawVbo(centeredBoxVboId, centeredBoxVertexCount, modelMatrix)

                    // Secondary electric pop illuminating the shattered CRT glass center
                    if (tvBlastP < 0.18f) {
                        val sInv = 1f - tvBlastP / 0.18f
                        setMaterialFlags(0f, 0f, 2.1f * sInv * sInv)
                        setTint(1.0f, 0.86f, 0.56f)
                        Matrix.setIdentityM(modelMatrix, 0)
                        Matrix.translateM(modelMatrix, 0, scr.x + 0.05f, scr.y - 0.04f, scr.z)
                        val ss = 0.08f + (1f - sInv) * 0.22f
                        Matrix.scaleM(modelMatrix, 0, 0.04f, ss, ss * 1.25f)
                        drawVbo(centeredBoxVboId, centeredBoxVertexCount, modelMatrix)
                    }
                }

                // Stage B: Fast expanding radial shockwave ring blasting outward from the TV front
                if (tvBlastP in 0.02f..0.52f) {
                    val rT = (tvBlastP - 0.02f) / 0.50f
                    val rEase = 1f - (1f - rT) * (1f - rT)
                    val ringRadius = 0.12f + rEase * 1.18f
                    val ringAlpha = (1f - rT) * (1f - rT) * 0.55f
                    GLES20.glEnable(GLES20.GL_BLEND)
                    GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
                    GLES20.glDepthMask(false)
                    setMaterialFlags(0f, 0f, 1.15f * ringAlpha)
                    setTint(1.0f, 0.78f - rT * 0.35f, 0.42f)
                    GLES20.glVertexAttrib1f(shader.aAlphaLoc, ringAlpha)
                    for (seg in 0 until 14) {
                        val ang = seg * (360f / 14f)
                        val rad = Math.toRadians(ang.toDouble())
                        val ry = sc.y + 0.18f + (sin(rad) * ringRadius * 0.78f).toFloat()
                        val rz = sc.z + (cos(rad) * ringRadius).toFloat()
                        val rx = sc.x + 0.10f + rEase * 0.46f
                        Matrix.setIdentityM(modelMatrix, 0)
                        Matrix.translateM(modelMatrix, 0, rx, ry, rz)
                        Matrix.rotateM(modelMatrix, 0, ang, 1f, 0f, 0f)
                        Matrix.scaleM(modelMatrix, 0, 0.022f, 0.024f, ringRadius * 0.24f)
                        drawVbo(centeredBoxVboId, centeredBoxVertexCount, modelMatrix)
                    }
                    GLES20.glVertexAttrib1f(shader.aAlphaLoc, 1.0f)
                    GLES20.glDepthMask(true)
                    GLES20.glDisable(GLES20.GL_BLEND)
                }

                // Stage C: 22 elongated fiery ballistic sparks streaking out with gravity curve
                setMaterialFlags(0f, 0f, 1.65f * fade)
                for (i in 0 until 22) {
                    val seed = i * 2.39996f
                    val speedX = 0.75f + ((i * 37) % 11) * 0.17f
                    val speedZ = sin(seed * 1.1f) * 1.28f
                    val speedY = 0.48f + cos(seed * 1.7f) * 0.65f + 0.30f
                    val px = sc.x + 0.03f + speedX * tSec
                    var py = sc.y + speedY * tSec - 1.65f * tSec * tSec
                    // Simple floor bounce off Master Bedroom floor (Y = 3.02f)
                    if (py < 3.03f) {
                        py = 3.03f + (3.03f - py) * 0.35f
                    }
                    val pz = sc.z + speedZ * tSec
                    val streak = (0.048f + (i % 4) * 0.012f) * (0.45f + 0.55f * fade)
                    val hot = (fade * (0.85f + 0.15f * (i % 3))).coerceIn(0f, 1f)
                    setTint(1.0f, 0.36f + hot * 0.54f, 0.10f + hot * 0.22f)
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, px, py, pz)
                    Matrix.rotateM(modelMatrix, 0, i * 31f + tSec * 190f, 0.4f, 1f, 0.3f)
                    Matrix.scaleM(modelMatrix, 0, streak * 1.9f, 0.011f, 0.011f)
                    drawVbo(centeredBoxVboId, centeredBoxVertexCount, modelMatrix)
                }

                // Stage C2: 10 tumbling dark ABS/shattered CRT glass debris shards with gravity & bounce
                setMaterialFlags(0f, 0f, 0f)
                for (i in 0 until 10) {
                    val seed = i * 1.87f + 0.4f
                    val vx = 0.68f + ((i * 23) % 7) * 0.18f
                    val vz = sin(seed) * 0.92f
                    val vy = 0.55f + (i % 4) * 0.24f
                    val px = sc.x + 0.04f + vx * tSec
                    var py = sc.y + 0.12f + vy * tSec - 2.15f * tSec * tSec
                    if (py < 3.025f) {
                        py = 3.025f + (3.025f - py) * 0.28f
                    }
                    val pz = sc.z + vz * tSec
                    val isGlass = (i % 2 == 0)
                    if (isGlass) {
                        setTint(0.58f, 0.66f, 0.72f)
                    } else {
                        setTint(0.11f, 0.11f, 0.13f)
                    }
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, px, py, pz)
                    Matrix.rotateM(modelMatrix, 0, tSec * (260f + i * 38f), 1f, 0.6f, 0.4f)
                    if (isGlass) {
                        Matrix.scaleM(modelMatrix, 0, 0.036f, 0.008f, 0.028f)
                    } else {
                        Matrix.scaleM(modelMatrix, 0, 0.044f, 0.018f, 0.032f)
                    }
                    drawVbo(centeredBoxVboId, centeredBoxVertexCount, modelMatrix)
                }

                // Stage C3: 4 dark curled magnetic VHS tape ribbon strips ejecting wildly from the slot
                for (i in 0 until 4) {
                    val eject = (tvBlastP * 1.35f).coerceIn(0f, 1f)
                    val rx = sc.x + 0.05f + eject * (0.28f + i * 0.11f)
                    val ry = sc.y - eject * (0.14f + i * 0.06f) + sin(tSec * 9f + i * 1.6f) * 0.05f
                    val rz = sc.z + (i - 1.5f) * (0.06f + eject * 0.14f)
                    setTint(0.09f, 0.07f, 0.07f)
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, rx, ry.coerceAtLeast(3.04f), rz)
                    Matrix.rotateM(modelMatrix, 0, i * 48f + tSec * 140f, 0.3f, 1f, 0.8f)
                    Matrix.scaleM(modelMatrix, 0, 0.11f, 0.005f, 0.016f)
                    drawVbo(centeredBoxVboId, centeredBoxVertexCount, modelMatrix)
                }

                // Stage D: 10 layered dark volumetric smoke puffs rising & curling toward the ceiling
                GLES20.glEnable(GLES20.GL_BLEND)
                GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
                GLES20.glDepthMask(false)
                for (i in 0 until 10) {
                    val stagger = ((tvBlastP - i * 0.045f) / 0.88f).coerceIn(0f, 1f)
                    if (stagger <= 0.01f) continue
                    val puffAlpha = (1f - stagger) * (1f - stagger * 0.45f) * 0.56f
                    val puffSize = 0.068f + stagger * (0.28f + (i % 3) * 0.06f)
                    val sx = sc.x + 0.08f + stagger * (0.34f + (i % 3) * 0.10f)
                    val sy = sc.y + 0.08f + stagger * (0.98f + (i % 2) * 0.24f)
                    val sz = sc.z + sin(i * 1.9f + stagger * 2.2f) * (0.08f + stagger * 0.26f)
                    // Charcoal soot near the slot fading to wispy ash gray as it climbs
                    val soot = 0.09f + stagger * 0.19f
                    GLES20.glVertexAttrib1f(shader.aAlphaLoc, puffAlpha)
                    setTint(soot, soot * 0.96f, soot * 0.95f)
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, sx, sy, sz)
                    Matrix.rotateM(modelMatrix, 0, i * 33f + stagger * 82f, 0.4f, 1f, 0.7f)
                    Matrix.scaleM(modelMatrix, 0, puffSize, puffSize * 0.86f, puffSize * 1.05f)
                    drawVbo(centeredBoxVboId, centeredBoxVertexCount, modelMatrix)
                }
                GLES20.glVertexAttrib1f(shader.aAlphaLoc, 1.0f)
                GLES20.glDepthMask(true)
                GLES20.glDisable(GLES20.GL_BLEND)

                // Stage E: Dying flickering orange embers glowing inside the scorched VCR slot
                if (tvBlastP > 0.12f) {
                    val emberLife = (1f - (tvBlastP - 0.12f) / 0.88f).coerceIn(0f, 1f)
                    setMaterialFlags(0f, 0f, 1.15f * emberLife * emberPulse)
                    setTint(1.0f, 0.32f, 0.06f)
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, sc.x + 0.015f, sc.y, sc.z)
                    Matrix.scaleM(modelMatrix, 0, 0.012f, 0.022f, 0.16f)
                    drawVbo(centeredBoxVboId, centeredBoxVertexCount, modelMatrix)
                }
            }
            setMaterialFlags(0f, 0f, 0f)
            setTint(1f, 1f, 1f)
        }

        // Backyard Gate Lock Visuals
        if (!wrenchUnbolted && isSphereInFrustum(gateAnchor.x, gateAnchor.y + 1.1f, gateAnchor.z, 1.4f)) {
            if (metalTex != boundTexId) {
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, metalTex)
                boundTexId = metalTex
            }
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, gateAnchor.x - 0.58f, gateAnchor.y + 1.16f, gateAnchor.z + 0.08f)
            Matrix.scaleM(modelMatrix, 0, 1.16f, 0.10f, 0.06f)
            setTint(0.68f, 0.72f, 0.78f)
            bindPermanentLightsForPoint(isDarkMode, gateAnchor.x, gateAnchor.y + 1.1f, gateAnchor.z, 0.8f)
            drawVbo(gateBoltVbo.first, gateBoltVbo.second, modelMatrix)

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
            bindPermanentLightsForPoint(isDarkMode, gateAnchor.x + 0.68f, gateAnchor.y + 0.96f, gateAnchor.z, 0.6f)
            drawVbo(padlockVbo.first, padlockVbo.second, modelMatrix)
        }

        // Backyard Well rotating windlass + vertical taut rope + hollow stave bucket rising from deep shaft
        if (isSphereInFrustum(5.5f, 1.4f, -14.5f, 3.2f)) {
            if (houseAtlasTextureId != boundTexId) {
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, houseAtlasTextureId)
                boundTexId = houseAtlasTextureId
            }
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, 5.5f, 1.98f, -14.5f)
            Matrix.rotateM(modelMatrix, 0, wellCrankP * 2880f, 1f, 0f, 0f)
            setTint(0.92f, 0.86f, 0.78f)
            bindPermanentLightsForPoint(isDarkMode, 5.5f, 1.4f, -14.5f, 1.2f)
            drawVbo(wellWindlassVbo.first, wellWindlassVbo.second, modelMatrix)

            val by = -3.10f + wellCrankP * (bucketPos.y - (-3.10f))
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

        // Armed / Snapped / Fading Detailed Bear Traps (Frustum culled)
        if (trapSnaps.isNotEmpty()) {
            if (metalTex != boundTexId) {
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, metalTex)
                boundTexId = metalTex
            }
            setTint(0.96f, 0.96f, 0.98f)
            var blendActive = false
            for (i in 0 until trapSnaps.size) {
                val trap = trapSnaps[i]
                if (!trap.visible || trap.alpha <= 0.01f) continue
                if (!isSphereInFrustum(trap.x, trap.y + 0.08f, trap.z, 0.60f)) continue
                val needsBlend = trap.alpha < 0.999f
                if (needsBlend && !blendActive) {
                    GLES20.glEnable(GLES20.GL_BLEND)
                    GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
                    GLES20.glDepthMask(false)
                    blendActive = true
                } else if (!needsBlend && blendActive) {
                    GLES20.glVertexAttrib1f(shader.aAlphaLoc, 1.0f)
                    GLES20.glDepthMask(true)
                    GLES20.glDisable(GLES20.GL_BLEND)
                    blendActive = false
                }
                if (needsBlend) {
                    GLES20.glVertexAttrib1f(shader.aAlphaLoc, trap.alpha)
                }
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, trap.x, trap.y + 0.004f, trap.z)
                val (tVbo, tCount) = if (trap.triggered) bearTrapClosedVbo else bearTrapOpenVbo
                bindPermanentLightsForPoint(isDarkMode, trap.x, trap.y + 0.08f, trap.z, 0.45f)
                drawVbo(tVbo, tCount, modelMatrix)
            }
            if (blendActive) {
                GLES20.glVertexAttrib1f(shader.aAlphaLoc, 1.0f)
                GLES20.glDepthMask(true)
                GLES20.glDisable(GLES20.GL_BLEND)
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
            bindPermanentLightsForPoint(isDarkMode, prop.x, prop.y + 0.15f, prop.z, 0.45f)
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
                bindPermanentLightsForPoint(isDarkMode, anchor.pos.x, anchor.pos.y, anchor.pos.z, 0.45f)
                drawVbo(hammerPropVbo.first, hammerPropVbo.second, modelMatrix)
            }
        }

        // Collectible Items (Frustum culled, subtle pickup silhouette glow)
        if (whiteTex != boundTexId) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, whiteTex)
            boundTexId = whiteTex
        }
        setTint(1f, 1f, 1f)
        setPickupGlow(1f)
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
            bindPermanentLightsForPoint(isDarkMode, item.x, item.y + 0.1f, item.z, 0.45f)
            drawVbo(vbo, vCount, modelMatrix)
        }
        setPickupGlow(0f)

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
            bindPermanentLightsForPoint(isDarkMode, thrown.x, thrown.y, thrown.z, 0.45f)
            drawVbo(vbo, vCount, modelMatrix)
        }

        // 6. Render Articulated Anatomical Haseeb Character (Frustum culled + ragdoll fade-out)
        if (haseebSnap.isActive &&
            haseebSnap.bodyAlpha > 0.01f &&
            isSphereInFrustum(haseebSnap.position.x, haseebSnap.position.y + 0.95f, haseebSnap.position.z, 1.55f)
        ) {
            val haseebFade = haseebSnap.bodyAlpha < 0.999f
            if (haseebFade) {
                GLES20.glEnable(GLES20.GL_BLEND)
                GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
                GLES20.glDepthMask(false)
                GLES20.glVertexAttrib1f(shader.aAlphaLoc, haseebSnap.bodyAlpha.coerceIn(0f, 1f))
            }
            bindPermanentLightsForPoint(isDarkMode, haseebSnap.position.x, haseebSnap.position.y + 0.95f, haseebSnap.position.z, 0.85f)
            drawHaseebCharacter(haseebSnap)
            if (haseebFade) {
                GLES20.glVertexAttrib1f(shader.aAlphaLoc, 1.0f)
                GLES20.glDepthMask(true)
                GLES20.glDisable(GLES20.GL_BLEND)
            }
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

        // 6B2. Zero-overhead Soft Contact & Directional Shadows (static batch + dynamic Haseeb & items)
        if (softShadowTextureId != 0 && bloodPoolQuadVbo.first != 0) {
            GLES20.glEnable(GLES20.GL_BLEND)
            GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
            GLES20.glDepthMask(false)
            GLES20.glEnable(GLES20.GL_POLYGON_OFFSET_FILL)
            GLES20.glPolygonOffset(-1.5f, -1.5f)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, softShadowTextureId)
            boundTexId = softShadowTextureId
            setMaterialFlags(0f, 0f, 0f)
            setTint(1f, 1f, 1f)

            val shadowBatch = staticShadowVbo
            if (shadowBatch != null && shadowBatch.vertexCount > 0) {
                Matrix.setIdentityM(modelMatrix, 0)
                GLES20.glEnableVertexAttribArray(shader.aAlphaLoc)
                drawBlendVbo(shadowBatch.vboId, shadowBatch.vertexCount, modelMatrix)
                GLES20.glDisableVertexAttribArray(shader.aAlphaLoc)
            }

            // Dynamic soft directional shadow under Haseeb
            val haseebShadowScale = haseebSnap.bodyAlpha.coerceIn(0f, 1f)
            if (haseebSnap.isActive && haseebShadowScale > 0.05f &&
                isSphereInFrustum(haseebSnap.position.x, haseebSnap.position.y + 0.1f, haseebSnap.position.z, 1.4f)
            ) {
                val hx = haseebSnap.position.x
                val hz = haseebSnap.position.z
                val hOutdoors = hz < -9.05f && haseebSnap.position.y >= -0.35f && abs(hx) < 11.45f
                val hy = if (hOutdoors) {
                    com.example.game.world.BackyardTerrain.heightAt(hx, hz) + 0.018f
                } else {
                    haseebSnap.position.y + 0.014f
                }
                val hAlpha = haseebShadowScale * (if (isDarkMode && !flashOn) 0.30f else if (hOutdoors) 0.62f else 0.56f)
                val sxOff = if (hOutdoors) -0.14f else -0.07f
                val szOff = if (hOutdoors) -0.46f else -0.11f
                GLES20.glVertexAttrib1f(shader.aAlphaLoc, hAlpha)
                setTint(0.02f, 0.025f, if (hOutdoors) 0.05f else 0.03f)
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, hx + sxOff, hy, hz + szOff)
                Matrix.scaleM(modelMatrix, 0, 0.62f, 1f, if (hOutdoors) 1.05f else 0.66f)
                drawVbo(bloodPoolQuadVbo.first, bloodPoolQuadVbo.second, modelMatrix)
            }

            // Dynamic soft contact shadows under visible pickup items
            if (!isDarkMode || flashOn) {
                GLES20.glVertexAttrib1f(shader.aAlphaLoc, if (isDarkMode) 0.34f else 0.44f)
                setTint(0.025f, 0.025f, 0.035f)
                for (i in 0 until itemSnaps.size) {
                    val item = itemSnaps[i]
                    if (!item.visible) continue
                    if (!isSphereInFrustum(item.x, item.y + 0.05f, item.z, 0.45f)) continue
                    val iy = if (item.z < -9.05f && item.y >= -0.2f && item.y < 0.8f && abs(item.x) < 11.45f) {
                        maxOf(item.y - 0.01f, com.example.game.world.BackyardTerrain.heightAt(item.x, item.z) + 0.014f)
                    } else {
                        item.y + 0.008f
                    }
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, item.x, iy, item.z)
                    Matrix.scaleM(modelMatrix, 0, 0.24f, 1f, 0.24f)
                    drawVbo(bloodPoolQuadVbo.first, bloodPoolQuadVbo.second, modelMatrix)
                }
            }

            GLES20.glVertexAttrib1f(shader.aAlphaLoc, 1.0f)
            setTint(1f, 1f, 1f)
            GLES20.glDisable(GLES20.GL_POLYGON_OFFSET_FILL)
            GLES20.glDepthMask(true)
            GLES20.glDisable(GLES20.GL_BLEND)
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
            GLES20.glEnableVertexAttribArray(shader.aAlphaLoc)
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
            GLES20.glDisableVertexAttribArray(shader.aAlphaLoc)
            GLES20.glVertexAttrib1f(shader.aAlphaLoc, 1.0f)
            GLES20.glDisable(GLES20.GL_POLYGON_OFFSET_FILL)
            GLES20.glDepthMask(true)
            GLES20.glDisable(GLES20.GL_BLEND)
        }

        // 6D. Spreading Realistic Blood Pool directly underneath the player during Day 5 Balcony Throw Cutscene
        if (balconyBloodP > 0.005f && bloodPoolTextureId != 0 && bloodPoolQuadVbo.first != 0) {
            val scale = 0.22f + 1.18f * balconyBloodP
            val poolAlpha = (0.44f + 0.54f * (balconyBloodP / 0.30f).coerceIn(0f, 1f)).coerceIn(0f, 0.96f)
            GLES20.glEnable(GLES20.GL_BLEND)
            GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
            GLES20.glDepthMask(false)
            GLES20.glEnable(GLES20.GL_POLYGON_OFFSET_FILL)
            GLES20.glPolygonOffset(-2.0f, -2.0f)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, bloodPoolTextureId)
            boundTexId = bloodPoolTextureId
            GLES20.glVertexAttrib1f(shader.aAlphaLoc, poolAlpha)
            setTint(0.98f, 0.86f, 0.86f)
            setMaterialFlags(0f, 0f, 0.26f)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, balconyBloodCenterCopy.x, balconyBloodCenterCopy.y, balconyBloodCenterCopy.z)
            Matrix.rotateM(modelMatrix, 0, 22f, 0f, 1f, 0f)
            Matrix.scaleM(modelMatrix, 0, scale * 1.18f, 1f, scale * 0.96f)
            drawVbo(bloodPoolQuadVbo.first, bloodPoolQuadVbo.second, modelMatrix)
            setMaterialFlags(0f, 0f, 0f)
            GLES20.glVertexAttrib1f(shader.aAlphaLoc, 1.0f)
            GLES20.glDisable(GLES20.GL_POLYGON_OFFSET_FILL)
            GLES20.glDepthMask(true)
            GLES20.glDisable(GLES20.GL_BLEND)
        }

        // 7. Render Held Item Viewmodel with real world room, dark-mode, and flashlight lighting
        if (heldItem != null && !hideViewmodel) {
            itemVbos[heldItem]?.let { (vbo, vCount) ->
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, whiteTex)
                GLES20.glClear(GLES20.GL_DEPTH_BUFFER_BIT)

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
                    ItemType.VHS_TAPE -> {
                        // Tilted toward the player so the twin white reels & red archival label are clearly readable
                        Matrix.rotateM(subMatrix, 0, 18f, 0f, 1f, 0f)
                        Matrix.rotateM(subMatrix, 0, 56f, 1f, 0f, 0f)
                        Matrix.rotateM(subMatrix, 0, -10f, 0f, 0f, 1f)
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
        val isStunned = snap.aiState == HaseebAiState.STUNNED
        val isTaserStun = isStunned && snap.stunIsTaser
        val isPepperStun = isStunned && !snap.stunIsTaser
        val isRagdoll = snap.aiState == HaseebAiState.DEAD_GONE || snap.isRagdollDead
        val rag = if (isRagdoll) snap.ragdollBlend.coerceIn(0f, 1f) else 0f
        val taseFast = if (isTaserStun) sin(animTimeSec * 42f) else 0f
        val taseMid = if (isTaserStun) cos(animTimeSec * 37f) else 0f
        val taseCross = if (isTaserStun) sin(animTimeSec * 29f + 1.1f) else 0f
        val taseSpike = if (isTaserStun && sin(animTimeSec * 53f) > 0.35f) 1f else 0f
        val sprayBob = if (isPepperStun) sin(animTimeSec * 6.5f) else 0f

        val eyesClosed = (isPepperStun || snap.blindRemainingSec > 0f) && haseebClosedEyesTextureId != 0
        val activeHaseebTex = if (eyesClosed) haseebClosedEyesTextureId else haseebTextureId
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, activeHaseebTex)
        when {
            isTaserStun -> {
                val pulse = 0.80f + 0.16f * sin(animTimeSec * 34f) + 0.18f * taseSpike
                setTint(0.76f * pulse, 1.06f * pulse, 1.24f + 0.16f * taseSpike)
            }
            isPepperStun -> setTint(1.08f, 0.88f, 0.84f)
            isRagdoll -> {
                val dim = 1.0f - 0.18f * rag
                setTint(0.96f * dim, 0.94f * dim, 0.94f * dim)
            }
            else -> setTint(1.02f, 0.99f, 0.98f)
        }

        val isBalconyWalking = snap.aiState == HaseebAiState.BALCONY_THROW && snap.balconyPoseMode == 3
        val isMoving = isBalconyWalking || (
            snap.aiState != HaseebAiState.DISAPPOINTED_SEARCH &&
                snap.aiState != HaseebAiState.WAITING_AT_HIDE &&
                snap.aiState != HaseebAiState.KNOCKING_OUT_PLAYER &&
                snap.aiState != HaseebAiState.BALCONY_THROW &&
                !isStunned &&
                !isRagdoll &&
                snap.aiState != HaseebAiState.PLACING_TRAP
            )
        val activeWalkCycle = if (isBalconyWalking) snap.balconyWalkCycle else snap.walkCycle
        val peer = snap.crouchPeerBlend.coerceIn(0f, 1f)
        val place = snap.trapPlaceBlend.coerceIn(0f, 1f)
        val push = snap.doorPushBlend.coerceIn(0f, 1f)
        val lunge = snap.lungeBlend.coerceIn(0f, 1f)
        val stareHold = snap.aiState == HaseebAiState.KNOCKING_OUT_PLAYER && snap.stareHold
        val grab = if (stareHold) snap.grabBlend.coerceIn(0f, 1f) else 0f
        val grabTremor = if (stareHold) sin(animTimeSec * 4.2f) * 2.2f * grab else 0f

        val legSwing = if (isMoving) sin(activeWalkCycle) * 34f else 0f
        val armSwing = if (isMoving) sin(activeWalkCycle) * 28f else 0f
        val leftKneeBend = when {
            isMoving -> maxOf(0f, -cos(activeWalkCycle)) * 26f
            isTaserStun -> 18f + abs(taseFast) * 14f
            isPepperStun -> 12f + abs(sprayBob) * 6f
            isRagdoll -> 16f * rag
            else -> 0f
        }
        val rightKneeBend = when {
            isMoving -> maxOf(0f, cos(activeWalkCycle)) * 26f
            isTaserStun -> 14f + abs(taseMid) * 14f
            isPepperStun -> 10f
            isRagdoll -> 24f * rag
            else -> 0f
        }
        val bodyBob = (if (isMoving) abs(sin(activeWalkCycle)) * 0.036f else 0f) -
            peer * 0.24f - place * 0.36f -
            (if (isTaserStun) 0.06f + abs(taseCross) * 0.028f else 0f) -
            (if (isPepperStun) 0.04f + abs(sprayBob) * 0.02f else 0f) +
            rag * 0.14f

        val creepyHunch = when {
            isTaserStun -> 18f + taseMid * 9f
            isPepperStun -> 22f + sprayBob * 5f
            isRagdoll -> -4f * rag
            else -> snap.bodyLeanDeg + lunge * 14f + peer * 10f + place * 42f
        }
        val stunTwist = if (isTaserStun) taseFast * 11f else if (isPepperStun) sprayBob * 6f else 0f
        val stunRoll = if (isTaserStun) taseCross * 6.5f else if (isPepperStun) sprayBob * 3.5f else 0f
        // Normalize knockoutSwingDeg (-118 -> +90) into a clean 0..1 strike progress
        val koProgress = if (snap.aiState == HaseebAiState.KNOCKING_OUT_PLAYER && !stareHold) {
            ((snap.knockoutSwingDeg + 118f) / 208f).coerceIn(0f, 1f)
        } else 0f
        val strikeTwist = if (snap.aiState == HaseebAiState.KNOCKING_OUT_PLAYER && !stareHold) {
            // Windup twists torso right (-26 deg), strike snaps forward across (+22 deg)
            -26f + koProgress * 48f
        } else 0f

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(
            modelMatrix,
            0,
            snap.position.x + if (isTaserStun) taseMid * 0.022f else 0f,
            snap.position.y + bodyBob,
            snap.position.z + if (isTaserStun) taseFast * 0.018f else 0f
        )
        Matrix.rotateM(modelMatrix, 0, snap.yawDeg + strikeTwist + stunTwist, 0f, 1f, 0f)
        if (isRagdoll) {
            // Collapse backward limp onto the floor with a slight sideways twist
            Matrix.rotateM(modelMatrix, 0, -88f * rag, 1f, 0f, 0f)
            Matrix.rotateM(modelMatrix, 0, 14f * rag, 0f, 0f, 1f)
        } else if (isStunned) {
            Matrix.rotateM(modelMatrix, 0, stunRoll, 0f, 0f, 1f)
        }

        // Torso
        System.arraycopy(modelMatrix, 0, subMatrix, 0, 16)
        Matrix.translateM(subMatrix, 0, 0f, 0.78f, 0f)
        Matrix.rotateM(subMatrix, 0, creepyHunch, 1f, 0f, 0f)
        if (isTaserStun) {
            Matrix.rotateM(subMatrix, 0, taseCross * 7f, 0f, 1f, 0f)
        }
        drawVbo(haseebTorsoVbo.first, haseebTorsoVbo.second, subMatrix)

        // Head (with erratic horror head-twitch roll + yaw during idle/search, looking down while setting trap)
        val headOffsetZ = 0.05f + creepyHunch * 0.008f
        val headOffsetY = 1.44f - place * 0.14f
        System.arraycopy(modelMatrix, 0, subMatrix, 0, 16)
        Matrix.translateM(subMatrix, 0, 0f, headOffsetY, headOffsetZ)
        val headYaw = when {
            isTaserStun -> snap.headShakeDeg * 0.45f + taseFast * 18f
            isPepperStun -> snap.headShakeDeg * 0.8f
            isRagdoll -> -24f * rag
            else -> snap.headShakeDeg + snap.headTwitchDeg
        }
        Matrix.rotateM(subMatrix, 0, headYaw, 0f, 1f, 0f)
        when (snap.aiState) {
            HaseebAiState.WAITING_AT_HIDE -> Matrix.rotateM(subMatrix, 0, 16f + peer * 8f, 1f, 0f, 0f)
            HaseebAiState.BALCONY_THROW -> Matrix.rotateM(subMatrix, 0, snap.balconyHeadPitchDeg, 1f, 0f, 0f)
            HaseebAiState.STUNNED -> {
                if (isTaserStun) {
                    Matrix.rotateM(subMatrix, 0, -10f + taseMid * 22f, 1f, 0f, 0f)
                    Matrix.rotateM(subMatrix, 0, taseCross * 16f, 0f, 0f, 1f)
                } else {
                    Matrix.rotateM(subMatrix, 0, 18f + sprayBob * 6f, 1f, 0f, 0f)
                    Matrix.rotateM(subMatrix, 0, sprayBob * 10f, 0f, 0f, 1f)
                }
            }
            HaseebAiState.DEAD_GONE -> {
                Matrix.rotateM(subMatrix, 0, 10f * rag, 1f, 0f, 0f)
                Matrix.rotateM(subMatrix, 0, 16f * rag, 0f, 0f, 1f)
            }
            HaseebAiState.PLACING_TRAP -> Matrix.rotateM(subMatrix, 0, 26f * place, 1f, 0f, 0f)
            else -> Matrix.rotateM(subMatrix, 0, 4f + snap.headTwitchDeg * 0.55f, 0f, 0f, 1f)
        }
        drawVbo(haseebHeadVbo.first, haseebHeadVbo.second, subMatrix)

        // Articulated Left Arm (Upper Arm + Elbow Joint + Forearm)
        val shoulderY = 1.38f - place * 0.14f
        System.arraycopy(modelMatrix, 0, subMatrix, 0, 16)
        Matrix.translateM(subMatrix, 0, -0.25f, shoulderY, headOffsetZ)
        var lElbow = -14f
        when (snap.aiState) {
            HaseebAiState.BALCONY_THROW -> {
                when (snap.balconyPoseMode) {
                    0 -> {
                        Matrix.rotateM(subMatrix, 0, snap.armThrowDeg, 1f, 0f, 0f)
                        Matrix.rotateM(subMatrix, 0, 16f, 0f, 1f, 0f)
                        lElbow = -18f
                    }
                    1 -> {
                        Matrix.rotateM(subMatrix, 0, snap.armThrowDeg, 1f, 0f, 0f)
                        lElbow = -8f
                    }
                    2 -> {
                        Matrix.rotateM(subMatrix, 0, -64f, 1f, 0f, 0f)
                        Matrix.rotateM(subMatrix, 0, -14f, 0f, 0f, 1f)
                        lElbow = -28f
                    }
                    else -> {
                        Matrix.rotateM(subMatrix, 0, armSwing, 1f, 0f, 0f)
                        lElbow = -16f - maxOf(0f, -armSwing) * 0.45f
                    }
                }
            }
            HaseebAiState.STUNNED -> {
                if (isTaserStun) {
                    // Stiffened elbows locked outward and trembling violently under electric spasm
                    Matrix.rotateM(subMatrix, 0, -42f + taseFast * 18f, 1f, 0f, 0f)
                    Matrix.rotateM(subMatrix, 0, -44f - taseCross * 14f, 0f, 0f, 1f)
                    lElbow = -78f + taseMid * 18f
                } else {
                    // Pepper spray recoil: raise forearm to shield burning eyes
                    Matrix.rotateM(subMatrix, 0, -96f + sprayBob * 6f, 1f, 0f, 0f)
                    Matrix.rotateM(subMatrix, 0, 26f, 0f, 1f, 0f)
                    lElbow = -82f
                }
            }
            HaseebAiState.DEAD_GONE -> {
                // Limp splayed arm resting on the floor
                Matrix.rotateM(subMatrix, 0, -18f * rag, 1f, 0f, 0f)
                Matrix.rotateM(subMatrix, 0, -58f * rag, 0f, 0f, 1f)
                lElbow = -14f - 14f * rag
            }
            HaseebAiState.WAITING_AT_HIDE -> {
                Matrix.rotateM(subMatrix, 0, -48f - peer * 14f, 1f, 0f, 0f)
                Matrix.rotateM(subMatrix, 0, -14f, 0f, 1f, 0f)
                lElbow = -32f
            }
            HaseebAiState.KNOCKING_OUT_PLAYER -> {
                if (stareHold) {
                    // Smoothly reach forward and grip player's collar/shoulder during Day 1 plea
                    Matrix.rotateM(subMatrix, 0, -18f - grab * 62f + grabTremor, 1f, 0f, 0f)
                    Matrix.rotateM(subMatrix, 0, -8f + grab * 22f, 0f, 1f, 0f)
                    lElbow = -20f - grab * 10f
                } else {
                    Matrix.rotateM(subMatrix, 0, -42f, 1f, 0f, 0f)
                    Matrix.rotateM(subMatrix, 0, -18f, 0f, 1f, 0f)
                    lElbow = -38f
                }
            }
            HaseebAiState.PLACING_TRAP -> {
                Matrix.rotateM(subMatrix, 0, -56f * place, 1f, 0f, 0f)
                Matrix.rotateM(subMatrix, 0, 18f * place, 0f, 0f, 1f)
                lElbow = -14f - 18f * place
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
        Matrix.translateM(subMatrix, 0, 0.25f, shoulderY, headOffsetZ)
        var rElbow = -14f
        when (snap.aiState) {
            HaseebAiState.BALCONY_THROW -> {
                when (snap.balconyPoseMode) {
                    0 -> {
                        Matrix.rotateM(subMatrix, 0, snap.armThrowDeg, 1f, 0f, 0f)
                        Matrix.rotateM(subMatrix, 0, -16f, 0f, 1f, 0f)
                        rElbow = -18f
                    }
                    1 -> {
                        Matrix.rotateM(subMatrix, 0, snap.armThrowDeg, 1f, 0f, 0f)
                        rElbow = -8f
                    }
                    2 -> {
                        Matrix.rotateM(subMatrix, 0, -64f, 1f, 0f, 0f)
                        Matrix.rotateM(subMatrix, 0, 14f, 0f, 0f, 1f)
                        rElbow = -28f
                    }
                    else -> {
                        Matrix.rotateM(subMatrix, 0, -armSwing * 0.45f - 14f, 1f, 0f, 0f)
                        rElbow = -26f
                    }
                }
            }
            HaseebAiState.STUNNED -> {
                if (isTaserStun) {
                    // Opposite arm pulled tight & shuddering with high-frequency jitter
                    Matrix.rotateM(subMatrix, 0, -36f - taseMid * 20f, 1f, 0f, 0f)
                    Matrix.rotateM(subMatrix, 0, 42f + taseFast * 15f, 0f, 0f, 1f)
                    rElbow = -74f - taseCross * 20f
                } else {
                    // Right arm drops slightly back while rubbing/shielding eyes
                    Matrix.rotateM(subMatrix, 0, -34f - sprayBob * 6f, 1f, 0f, 0f)
                    Matrix.rotateM(subMatrix, 0, 18f, 0f, 0f, 1f)
                    rElbow = -44f
                }
            }
            HaseebAiState.DEAD_GONE -> {
                // Limp splayed right arm resting beside body
                Matrix.rotateM(subMatrix, 0, -10f * rag, 1f, 0f, 0f)
                Matrix.rotateM(subMatrix, 0, 62f * rag, 0f, 0f, 1f)
                rElbow = -14f - 10f * rag
            }
            HaseebAiState.WAITING_AT_HIDE -> {
                Matrix.rotateM(subMatrix, 0, -66f - peer * 14f, 1f, 0f, 0f)
                Matrix.rotateM(subMatrix, 0, 18f, 0f, 1f, 0f)
                rElbow = -28f
            }
            HaseebAiState.KNOCKING_OUT_PLAYER -> {
                if (stareHold) {
                    // Smoothly lower bat arm at his side so Haseeb's face is completely clear during Day 1 plea
                    Matrix.rotateM(subMatrix, 0, -24f + grab * 12f, 1f, 0f, 0f)
                    Matrix.rotateM(subMatrix, 0, 8f + grab * 6f, 0f, 0f, 1f)
                    rElbow = -24f + grab * 8f
                } else {
                    // World-Y horizontal sweep FIRST so arm swings across instead of twisting like a corkscrew,
                    // followed by overhead-to-forward diagonal X chop so the nailed barrel impacts head-on.
                    val armYaw = -58f + koProgress * 84f
                    val armPitch = -114f + koProgress * 62f
                    Matrix.rotateM(subMatrix, 0, armYaw, 0f, 1f, 0f)
                    Matrix.rotateM(subMatrix, 0, armPitch, 1f, 0f, 0f)
                    Matrix.rotateM(subMatrix, 0, -16f, 0f, 0f, 1f)
                    rElbow = -44f + koProgress * 28f
                }
            }
            HaseebAiState.PLACING_TRAP -> {
                Matrix.rotateM(subMatrix, 0, -52f * place, 1f, 0f, 0f)
                Matrix.rotateM(subMatrix, 0, -16f * place, 0f, 0f, 1f)
                rElbow = -14f - 16f * place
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
        if (snap.aiState == HaseebAiState.KNOCKING_OUT_PLAYER && !stareHold) {
            // Cock wrist forward (~148 deg from forearm -Y) so the heavy nailed barrel leads the arc right into camera
            Matrix.rotateM(jointMatrix, 0, 148f, 1f, 0f, 0f)
            Matrix.rotateM(jointMatrix, 0, -10f, 0f, 0f, 1f)
        } else if (stareHold) {
            Matrix.rotateM(jointMatrix, 0, 88f, 1f, 0f, 0f)
            Matrix.rotateM(jointMatrix, 0, 14f, 0f, 0f, 1f)
        } else if (isRagdoll) {
            // Bat lies flat alongside collapsed hand
            Matrix.rotateM(jointMatrix, 0, 96f - rag * 76f, 1f, 0f, 0f)
            Matrix.rotateM(jointMatrix, 0, 8f + rag * 24f, 0f, 0f, 1f)
        } else if (snap.aiState == HaseebAiState.BALCONY_THROW && snap.balconyPoseMode < 3) {
            // Keep bat lowered out of Haseeb's face during balcony struggle/throw/peer
            Matrix.rotateM(jointMatrix, 0, 72f, 1f, 0f, 0f)
            Matrix.rotateM(jointMatrix, 0, 32f, 0f, 0f, 1f)
        } else {
            // Tuck bat up/sideways while kneeling so it never clips into the floor
            Matrix.rotateM(jointMatrix, 0, 96f + place * 42f, 1f, 0f, 0f)
            Matrix.rotateM(jointMatrix, 0, 8f - place * 26f, 0f, 0f, 1f)
        }
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, houseAtlasTextureId)
        setTint(1.0f, 0.98f, 0.96f)
        drawVbo(haseebBatVbo.first, haseebBatVbo.second, jointMatrix)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, activeHaseebTex)
        lastTintR = -1f
        when {
            isTaserStun -> {
                val pulse = 0.80f + 0.16f * sin(animTimeSec * 34f) + 0.18f * taseSpike
                setTint(0.76f * pulse, 1.06f * pulse, 1.24f + 0.16f * taseSpike)
            }
            isPepperStun -> setTint(1.08f, 0.88f, 0.84f)
            isRagdoll -> {
                val dim = 1.0f - 0.18f * rag
                setTint(0.96f * dim, 0.94f * dim, 0.94f * dim)
            }
            else -> setTint(1.02f, 0.99f, 0.98f)
        }

        // Articulated Left Leg (Thigh + Knee Joint + Shin/Foot — steps forward into kneel when placing trap)
        System.arraycopy(modelMatrix, 0, subMatrix, 0, 16)
        Matrix.translateM(subMatrix, 0, -0.10f, 0.78f, 0f)
        val stunThighL = if (isTaserStun) -12f + taseMid * 7f else if (isPepperStun) -8f else 0f
        Matrix.rotateM(subMatrix, 0, legSwing - peer * 34f - place * 66f + stunThighL, 1f, 0f, 0f)
        if (isRagdoll) {
            Matrix.rotateM(subMatrix, 0, -14f * rag, 0f, 0f, 1f)
        }
        drawVbo(haseebLeftThighVbo.first, haseebLeftThighVbo.second, subMatrix)
        System.arraycopy(subMatrix, 0, jointMatrix, 0, 16)
        Matrix.translateM(jointMatrix, 0, 0f, -0.40f, 0f)
        Matrix.rotateM(jointMatrix, 0, leftKneeBend + peer * 54f + place * 96f, 1f, 0f, 0f)
        drawVbo(haseebLeftShinVbo.first, haseebLeftShinVbo.second, jointMatrix)

        // Articulated Right Leg (Thigh + Knee Joint + Shin/Foot — drops back knee down when placing trap)
        System.arraycopy(modelMatrix, 0, subMatrix, 0, 16)
        Matrix.translateM(subMatrix, 0, 0.10f, 0.78f, 0f)
        val stunThighR = if (isTaserStun) -8f - taseFast * 7f else if (isPepperStun) -6f else 0f
        Matrix.rotateM(subMatrix, 0, -legSwing - peer * 34f + place * 14f + stunThighR, 1f, 0f, 0f)
        if (isRagdoll) {
            Matrix.rotateM(subMatrix, 0, 18f * rag, 0f, 0f, 1f)
        }
        drawVbo(haseebRightThighVbo.first, haseebRightThighVbo.second, subMatrix)
        System.arraycopy(subMatrix, 0, jointMatrix, 0, 16)
        Matrix.translateM(jointMatrix, 0, 0f, -0.40f, 0f)
        Matrix.rotateM(jointMatrix, 0, rightKneeBend + peer * 54f + place * 88f, 1f, 0f, 0f)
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

        fun buildBatchVbo(matId: Int, verts: FloatArray, strideFloats: Int, zoneId: Int = 6): StaticBatchVbo {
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
            return StaticBatchVbo(matId, vboId, verts.size / strideFloats, minX, minY, minZ, maxX, maxY, maxZ, zoneId)
        }

        val sortedIds = currentWorld.staticBatches.keys.sorted()
        val zoneCount = 6
        val triFloats = 33 // 3 verts * 11 floats
        for (matId in sortedIds) {
            val verts = currentWorld.staticBatches[matId] ?: continue
            if (verts.isEmpty()) continue
            val vertCount = verts.size / 11
            if (matId == TextureAtlasBuilder.MAT_NIGHT_SKY || vertCount <= 600) {
                staticBatchVbos.add(buildBatchVbo(matId, verts, 11, zoneId = 6))
                continue
            }
            val triTotal = verts.size / triFloats
            val zoneTriCounts = IntArray(zoneCount)
            val triZones = IntArray(triTotal)
            var t = 0
            while (t < triTotal) {
                val base = t * triFloats
                val cx = (verts[base] + verts[base + 11] + verts[base + 22]) * (1f / 3f)
                val cy = (verts[base + 1] + verts[base + 12] + verts[base + 23]) * (1f / 3f)
                val cz = (verts[base + 2] + verts[base + 13] + verts[base + 24]) * (1f / 3f)
                val z = when {
                    cy < -0.15f -> 0 // Basement & lower tunnel
                    cz < -9.05f -> 1 // Backyard & Tool Shed
                    cy < 2.95f -> if (cx < 0f) 2 else 3 // Ground Floor W / E
                    else -> if (cx < 0f) 4 else 5       // Upper Floor W / E
                }
                triZones[t] = z
                zoneTriCounts[z]++
                t++
            }
            val zoneArrays = Array<FloatArray?>(zoneCount) { z ->
                if (zoneTriCounts[z] > 0) FloatArray(zoneTriCounts[z] * triFloats) else null
            }
            val zoneCursors = IntArray(zoneCount)
            t = 0
            while (t < triTotal) {
                val z = triZones[t]
                val dst = zoneArrays[z]!!
                val dstOff = zoneCursors[z]
                System.arraycopy(verts, t * triFloats, dst, dstOff, triFloats)
                zoneCursors[z] = dstOff + triFloats
                t++
            }
            for (z in 0 until zoneCount) {
                val dst = zoneArrays[z] ?: continue
                staticBatchVbos.add(buildBatchVbo(matId, dst, 11, zoneId = z))
            }
        }
        // Sort by (zoneId, materialId) to maximize light-mask & texture cache hit rates
        staticBatchVbos.sortWith(compareBy({ it.zoneId }, { it.materialId }))

        val sortedBlendIds = currentWorld.blendBatches.keys.sorted()
        for (matId in sortedBlendIds) {
            val verts = currentWorld.blendBatches[matId] ?: continue
            if (verts.isEmpty()) continue
            blendBatchVbos.add(buildBatchVbo(matId, verts, 12))
        }

        // Single-batch static AO & directional shadow decal VBO (12-float stride, 1 draw call total)
        staticShadowVbo?.let { oldShadow ->
            if (oldShadow.vboId != 0) {
                GLES20.glDeleteBuffers(1, intArrayOf(oldShadow.vboId), 0)
                allocatedVboIds.remove(oldShadow.vboId)
            }
            staticShadowVbo = null
        }
        val shadowVerts = AmbientOcclusionAndShadows.buildStaticShadowDecalMesh(
            currentWorld.wallAndPropColliders,
            currentWorld.floorSupports,
            currentWorld.rugTops
        )
        if (shadowVerts.isNotEmpty()) {
            staticShadowVbo = buildBatchVbo(-1, shadowVerts, 12)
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
                        boxC(fx + 0.019f, h * 0.36f, 0f, 0.008f, 0.014f, d - 0.056f, trimR, trimG, trimB)
                        boxC(fx + 0.019f, -h * 0.36f, 0f, 0.008f, 0.014f, d - 0.056f, trimR, trimG, trimB)
                        boxC(fx + 0.019f, 0f, d * 0.40f, 0.008f, vertTrimH, 0.014f, trimR, trimG, trimB)
                        boxC(fx + 0.019f, 0f, -d * 0.40f, 0.008f, vertTrimH, 0.014f, trimR, trimG, trimB)
                    }
                    drawer.slideDir.x < -0.5f -> {
                        val fx = -w * 0.5f + 0.006f
                        boxC(fx, 0f, 0f, frontThick, h + 0.018f, d + 0.022f, minOf(1f, cr * 1.06f), minOf(1f, cg * 1.05f), minOf(1f, cb * 1.04f))
                        boxC(fx - 0.019f, h * 0.36f, 0f, 0.008f, 0.014f, d - 0.056f, trimR, trimG, trimB)
                        boxC(fx - 0.019f, -h * 0.36f, 0f, 0.008f, 0.014f, d - 0.056f, trimR, trimG, trimB)
                        boxC(fx - 0.019f, 0f, d * 0.40f, 0.008f, vertTrimH, 0.014f, trimR, trimG, trimB)
                        boxC(fx - 0.019f, 0f, -d * 0.40f, 0.008f, vertTrimH, 0.014f, trimR, trimG, trimB)
                    }
                    drawer.slideDir.z > 0.5f -> {
                        val fz = d * 0.5f - 0.006f
                        boxC(0f, 0f, fz, w + 0.022f, h + 0.018f, frontThick, minOf(1f, cr * 1.06f), minOf(1f, cg * 1.05f), minOf(1f, cb * 1.04f))
                        boxC(0f, h * 0.36f, fz + 0.019f, w - 0.056f, 0.014f, 0.008f, trimR, trimG, trimB)
                        boxC(0f, -h * 0.36f, fz + 0.019f, w - 0.056f, 0.014f, 0.008f, trimR, trimG, trimB)
                        boxC(w * 0.40f, 0f, fz + 0.019f, 0.014f, vertTrimH, 0.008f, trimR, trimG, trimB)
                        boxC(-w * 0.40f, 0f, fz + 0.019f, 0.014f, vertTrimH, 0.008f, trimR, trimG, trimB)
                    }
                    else -> {
                        val fz = -d * 0.5f + 0.006f
                        boxC(0f, 0f, fz, w + 0.022f, h + 0.018f, frontThick, minOf(1f, cr * 1.06f), minOf(1f, cg * 1.05f), minOf(1f, cb * 1.04f))
                        boxC(0f, h * 0.36f, fz - 0.019f, w - 0.056f, 0.014f, 0.008f, trimR, trimG, trimB)
                        boxC(0f, -h * 0.36f, fz - 0.019f, w - 0.056f, 0.014f, 0.008f, trimR, trimG, trimB)
                        boxC(w * 0.40f, 0f, fz - 0.019f, 0.014f, vertTrimH, 0.008f, trimR, trimG, trimB)
                        boxC(-w * 0.40f, 0f, fz - 0.019f, 0.014f, vertTrimH, 0.008f, trimR, trimG, trimB)
                    }
                }
            }

            val metalMesh = LowPolyMeshBuilder().apply {
                val px = drawer.slideDir.x * (w * 0.5f + 0.020f)
                val pz = drawer.slideDir.z * (d * 0.5f + 0.020f)
                if (abs(drawer.slideDir.x) > 0.5f) {
                    addBox(px - 0.005f, -0.022f, -0.07f, px + 0.005f, 0.022f, 0.07f, 0.78f, 0.62f, 0.24f, TextureAtlasBuilder.TILE_METAL)
                } else {
                    addBox(-0.07f, -0.022f, pz - 0.005f, 0.07f, 0.022f, pz + 0.005f, 0.78f, 0.62f, 0.24f, TextureAtlasBuilder.TILE_METAL)
                }
                val kx = drawer.slideDir.x * (w * 0.5f + 0.021f)
                val kz = drawer.slideDir.z * (d * 0.5f + 0.021f)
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
        // Turned brass door / drawer / cabinet knob with rosette backplate & collared neck
        val knob = LowPolyMeshBuilder().apply {
            addCylinder(0f, 0f, 0f, 0.032f, 0.008f, 10, 0.80f, 0.64f, 0.24f, TextureAtlasBuilder.TILE_METAL)
            addCylinder(0f, 0.008f, 0f, 0.014f, 0.038f, 8, 0.88f, 0.72f, 0.28f, TextureAtlasBuilder.TILE_METAL)
            addCylinder(0f, 0.030f, 0f, 0.019f, 0.006f, 8, 0.94f, 0.80f, 0.34f, TextureAtlasBuilder.TILE_METAL)
            addRoundedDome(0f, 0.044f, 0f, 0.035f, 0.028f, 0.035f, 3, 10, 0.96f, 0.82f, 0.34f, TextureAtlasBuilder.TILE_METAL)
        }
        unitKnobVbo = createVbo(knob.toFloatArray()) to knob.vertexCount

        // Small glowing domed status indicator bulb
        val bulb = LowPolyMeshBuilder().apply {
            addRoundedDome(0f, 0f, 0f, 0.026f, 0.026f, 0.026f, 3, 10, 1f, 1f, 1f, TextureAtlasBuilder.TILE_LAMP_GLOW)
        }
        statusBulbVbo = createVbo(bulb.toFloatArray()) to bulb.vertexCount

        // Sculpted heavy brass Padlock with chamfered body, keyhole escutcheon, riveted plate & 7-segment curved U-shackle
        val lockMesh = LowPolyMeshBuilder().apply {
            addChamferedBox(-0.088f, -0.095f, -0.034f, 0.088f, 0.068f, 0.034f, bevel = 0.014f, r = 0.92f, g = 0.72f, b = 0.22f, tileIndex = TextureAtlasBuilder.TILE_METAL, bevelBottom = true)
            addChamferedBox(-0.072f, -0.078f, -0.039f, 0.072f, 0.052f, 0.039f, bevel = 0.006f, r = 0.84f, g = 0.64f, b = 0.18f, tileIndex = TextureAtlasBuilder.TILE_METAL)
            // Dark recessed keyhole slot on front & back
            addBox(-0.010f, -0.046f, -0.042f, 0.010f, 0.002f, 0.042f, 0.14f, 0.12f, 0.10f, TextureAtlasBuilder.TILE_METAL)
            // Twin brass shackle collars + curved steel U-shackle arch
            addCylinder(-0.046f, 0.064f, 0f, 0.022f, 0.016f, 8, 0.96f, 0.78f, 0.28f, TextureAtlasBuilder.TILE_METAL)
            addCylinder(0.046f, 0.064f, 0f, 0.022f, 0.016f, 8, 0.96f, 0.78f, 0.28f, TextureAtlasBuilder.TILE_METAL)
            addCylinder(-0.046f, 0.078f, 0f, 0.015f, 0.058f, 8, 0.80f, 0.83f, 0.88f, TextureAtlasBuilder.TILE_METAL)
            addCylinder(0.046f, 0.078f, 0f, 0.015f, 0.058f, 8, 0.80f, 0.83f, 0.88f, TextureAtlasBuilder.TILE_METAL)
            val shackleSegs = 6
            val arcR = 0.046f
            val arcCy = 0.134f
            for (s in 0 until shackleSegs) {
                val a0 = (Math.PI * s / shackleSegs).toFloat()
                val a1 = (Math.PI * (s + 1) / shackleSegs).toFloat()
                val x0 = -cos(a0) * arcR; val y0 = arcCy + sin(a0) * arcR
                val x1 = -cos(a1) * arcR; val y1 = arcCy + sin(a1) * arcR
                val dx = x1 - x0; val dy = y1 - y0
                val len = sqrt(dx * dx + dy * dy).coerceAtLeast(0.008f)
                val roll = Math.toDegrees(kotlin.math.atan2(dy.toDouble(), dx.toDouble())).toFloat()
                addOrientedBox(
                    cx = (x0 + x1) * 0.5f, cy = (y0 + y1) * 0.5f, cz = 0f,
                    hx = len * 0.58f, hy = 0.014f, hz = 0.015f,
                    rollDeg = roll,
                    r = 0.82f, g = 0.85f, b = 0.90f,
                    tileIndex = TextureAtlasBuilder.TILE_METAL
                )
            }
        }
        padlockVbo = createVbo(lockMesh.toFloatArray()) to lockMesh.vertexCount

        // Normalized [0..1] beveled weathered oak Front Exit plank barricade with iron end brackets & nail heads
        val plankMesh = LowPolyMeshBuilder(fullTextureUvMode = true).apply {
            addChamferedBox(0f, 0f, 0f, 1f, 1f, 1f, bevel = 0.03f, r = 0.96f, g = 0.94f, b = 0.90f, tileIndex = TextureAtlasBuilder.TILE_OAK_FLOOR, bevelBottom = true)
            for (bx in listOf(0.055f, 0.915f)) {
                addBox(bx, -0.04f, -0.08f, bx + 0.030f, 1.04f, 1.08f, 0.24f, 0.25f, 0.28f, TextureAtlasBuilder.TILE_OAK_FLOOR)
                for (ny in listOf(0.24f, 0.76f)) {
                    addBox(bx + 0.008f, ny - 0.07f, -0.18f, bx + 0.022f, ny + 0.07f, 1.18f, 0.16f, 0.17f, 0.20f, TextureAtlasBuilder.TILE_OAK_FLOOR)
                }
            }
        }
        plankBarricadeVbo = createVbo(plankMesh.toFloatArray()) to plankMesh.vertexCount

        // Normalized [0..1] forged steel Backyard Gate heavy slide bolt with keeper brackets, lock eye & handle lever
        val boltMesh = LowPolyMeshBuilder(fullTextureUvMode = true).apply {
            addChamferedBox(0.02f, 0.24f, 0.20f, 0.98f, 0.76f, 0.80f, bevel = 0.06f, r = 0.72f, g = 0.76f, b = 0.82f, tileIndex = TextureAtlasBuilder.TILE_METAL, bevelBottom = true)
            for (kx in listOf(0.18f, 0.78f)) {
                addBox(kx, 0f, 0f, kx + 0.05f, 1f, 1f, 0.34f, 0.36f, 0.40f, TextureAtlasBuilder.TILE_METAL)
            }
            addBox(0.46f, -0.18f, 0.30f, 0.54f, 0.35f, 0.95f, 0.30f, 0.32f, 0.36f, TextureAtlasBuilder.TILE_METAL)
            addBox(0.84f, -0.45f, 0.34f, 0.90f, 0.40f, 0.92f, 0.84f, 0.86f, 0.90f, TextureAtlasBuilder.TILE_METAL)
        }
        gateBoltVbo = createVbo(boltMesh.toFloatArray()) to boltMesh.vertexCount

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

        // Intact Curved Looped Red Security Wire, Ground Wire & Crimped Ferrules
        val wIntact = LowPolyMeshBuilder().apply {
            addChamferedBox(-0.048f, -0.22f, -0.032f, 0.048f, -0.15f, 0.022f, bevel = 0.005f, r = 0.28f, g = 0.30f, b = 0.34f, tileIndex = TextureAtlasBuilder.TILE_METAL)
            addChamferedBox(-0.044f, 0.00f, -0.032f, 0.044f, 0.048f, 0.022f, bevel = 0.005f, r = 0.28f, g = 0.30f, b = 0.34f, tileIndex = TextureAtlasBuilder.TILE_METAL)
            // Curved multi-segment red live loop
            addOrientedBox(-0.024f, -0.13f, -0.022f, 0.011f, 0.032f, 0.011f, rollDeg = 14f, r = 0.94f, g = 0.16f, b = 0.14f, tileIndex = TextureAtlasBuilder.TILE_METAL)
            addOrientedBox(-0.034f, -0.075f, -0.028f, 0.011f, 0.034f, 0.011f, rollDeg = -6f, r = 0.98f, g = 0.20f, b = 0.16f, tileIndex = TextureAtlasBuilder.TILE_METAL)
            addOrientedBox(-0.022f, -0.022f, -0.022f, 0.011f, 0.030f, 0.011f, rollDeg = -22f, r = 0.94f, g = 0.16f, b = 0.14f, tileIndex = TextureAtlasBuilder.TILE_METAL)
            // Black ground wire + brass zip tie / ferrule collar
            addCylinder(0.018f, -0.16f, -0.016f, 0.011f, 0.17f, 8, 0.20f, 0.22f, 0.26f, TextureAtlasBuilder.TILE_METAL)
            addBox(-0.042f, -0.095f, -0.042f, 0.032f, -0.062f, 0.002f, 0.88f, 0.72f, 0.24f, TextureAtlasBuilder.TILE_METAL)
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

        // Watertight procedural lathe Ceramic Vase & Cross-Pein Hammer Props
        val vaseVerts = MeshShapes.buildCeramicVaseFallback()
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

        // Detailed Copper & Steel Kitchen Kettle with curved gooseneck spout & arched overhead bail handle
        val kettle = LowPolyMeshBuilder().apply {
            addTaperedCylinder(0f, 0.0f, 0f, 0.14f, 0.105f, 0.18f, 14, 0.80f, 0.50f, 0.30f, TextureAtlasBuilder.TILE_METAL)
            addCylinder(0f, 0.16f, 0f, 0.108f, 0.016f, 14, 0.90f, 0.74f, 0.28f, TextureAtlasBuilder.TILE_METAL)
            addRoundedDome(0f, 0.18f, 0f, 0.102f, 0.055f, 0.102f, 3, 12, 0.86f, 0.88f, 0.92f, TextureAtlasBuilder.TILE_METAL)
            addCylinder(0f, 0.232f, 0f, 0.024f, 0.028f, 8, 0.20f, 0.20f, 0.22f, TextureAtlasBuilder.TILE_METAL)
            addOrientedBox(0.125f, 0.095f, 0f, 0.016f, 0.036f, 0.016f, rollDeg = -46f, r = 0.82f, g = 0.52f, b = 0.32f, tileIndex = TextureAtlasBuilder.TILE_METAL)
            addOrientedBox(0.155f, 0.145f, 0f, 0.013f, 0.032f, 0.013f, rollDeg = -18f, r = 0.86f, g = 0.56f, b = 0.34f, tileIndex = TextureAtlasBuilder.TILE_METAL)
            addOrientedBox(0.166f, 0.182f, 0f, 0.015f, 0.010f, 0.015f, rollDeg = -8f, r = 0.90f, g = 0.74f, b = 0.28f, tileIndex = TextureAtlasBuilder.TILE_METAL)
            for (sz in floatArrayOf(-0.098f, 0.098f)) {
                val sSign = if (sz > 0f) 1f else -1f
                addBox(-0.014f, 0.15f, sz - 0.010f, 0.014f, 0.175f, sz + 0.010f, 0.90f, 0.74f, 0.28f, TextureAtlasBuilder.TILE_METAL)
                addOrientedBox(0f, 0.215f, sz * 1.04f, 0.009f, 0.042f, 0.009f, pitchDeg = -sSign * 14f, r = 0.34f, g = 0.36f, b = 0.40f, tileIndex = TextureAtlasBuilder.TILE_METAL)
                addOrientedBox(0f, 0.262f, sz * 0.58f, 0.009f, 0.009f, 0.046f, pitchDeg = sSign * 22f, r = 0.34f, g = 0.36f, b = 0.40f, tileIndex = TextureAtlasBuilder.TILE_METAL)
            }
            addChamferedBox(-0.016f, 0.268f, -0.056f, 0.016f, 0.288f, 0.056f, bevel = 0.005f, r = 0.18f, g = 0.16f, b = 0.16f, tileIndex = TextureAtlasBuilder.TILE_METAL, bevelBottom = true)
        }
        kettleVbo = createVbo(kettle.toFloatArray()) to kettle.vertexCount

        // Detailed Vintage Radio (cabinet feet + louvered speaker slats + warm lit frequency dial + 3 knobs + antenna)
        val radio = LowPolyMeshBuilder().apply {
            for (fx in floatArrayOf(-0.132f, 0.132f)) {
                for (fz in floatArrayOf(-0.068f, 0.068f)) {
                    addCylinder(fx, 0f, fz, 0.014f, 0.014f, 8, 0.86f, 0.70f, 0.28f, TextureAtlasBuilder.TILE_METAL)
                }
            }
            addChamferedBox(-0.16f, 0.012f, -0.09f, 0.16f, 0.22f, 0.09f, bevel = 0.014f, r = 0.90f, g = 0.86f, b = 0.82f, tileIndex = TextureAtlasBuilder.TILE_MAHOGANY, bevelBottom = true)
            addBox(-0.14f, 0.032f, 0.086f, 0.004f, 0.19f, 0.092f, 0.20f, 0.16f, 0.12f, TextureAtlasBuilder.TILE_MAHOGANY)
            for (s in 0 until 5) {
                val sy = 0.044f + s * 0.030f
                addBox(-0.136f, sy, 0.090f, 0.000f, sy + 0.012f, 0.096f, 0.74f, 0.58f, 0.36f, TextureAtlasBuilder.TILE_MAHOGANY)
            }
            addBox(0.020f, 0.118f, 0.088f, 0.142f, 0.192f, 0.098f, 0.96f, 0.84f, 0.48f, TextureAtlasBuilder.TILE_LAMP_GLOW)
            addBox(0.078f, 0.122f, 0.096f, 0.084f, 0.188f, 0.101f, 0.88f, 0.18f, 0.14f, TextureAtlasBuilder.TILE_METAL)
            for (kx in floatArrayOf(0.036f, 0.080f, 0.124f)) {
                addCylinder(kx, 0.068f, 0.094f, 0.016f, 0.016f, 8, 0.84f, 0.70f, 0.28f, TextureAtlasBuilder.TILE_METAL)
            }
            addCylinder(0.11f, 0.22f, -0.05f, 0.007f, 0.20f, 6, 0.78f, 0.80f, 0.86f, TextureAtlasBuilder.TILE_METAL)
            addRoundedDome(0.11f, 0.42f, -0.05f, 0.010f, 0.010f, 0.010f, 2, 6, 0.90f, 0.92f, 0.96f, TextureAtlasBuilder.TILE_METAL)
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
                ItemType.PADLOCK_KEY -> MeshShapes.buildKeyMesh(r, g, bl, variant = 0)
                ItemType.SAFE_KEY -> MeshShapes.buildKeyMesh(r, g, bl, variant = 1)
                ItemType.GATE_KEY -> MeshShapes.buildKeyMesh(r, g, bl, variant = 2)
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
                ItemType.METAL_KETTLE -> MeshShapes.buildMetalKettle()
                ItemType.VINTAGE_RADIO -> MeshShapes.buildVintageRadio()
                ItemType.BRASS_CANDLESTICK -> MeshShapes.buildBrassCandlestick()
                ItemType.PORCELAIN_MUG -> MeshShapes.buildPorcelainMug()
                ItemType.VHS_TAPE -> MeshShapes.buildVhsTape()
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

    private fun uploadBloodPoolQuad() {
        // Horizontal ground quad (-1..1 on X/Z, normal +Y) using 11-float vertex stride
        val verts = floatArrayOf(
            -1f, 0f, -1f,  0f, 1f, 0f,  0f, 0f,  1f, 1f, 1f,
            -1f, 0f,  1f,  0f, 1f, 0f,  0f, 1f,  1f, 1f, 1f,
             1f, 0f,  1f,  0f, 1f, 0f,  1f, 1f,  1f, 1f, 1f,
            -1f, 0f, -1f,  0f, 1f, 0f,  0f, 0f,  1f, 1f, 1f,
             1f, 0f,  1f,  0f, 1f, 0f,  1f, 1f,  1f, 1f, 1f,
             1f, 0f, -1f,  0f, 1f, 0f,  1f, 0f,  1f, 1f, 1f
        )
        bloodPoolQuadVbo = createVbo(verts) to 6
    }

    private fun uploadTvScreenResources() {
        // Gently curved 4x4 convex CRT glass faceplate facing EAST (+X), spanning -1..1 on Y and Z
        // Center bulges slightly forward (+0.028f) like a real 1990s curved picture tube with zero flat-box look!
        val seg = 4
        val vertsList = ArrayList<Float>(seg * seg * 6 * 11)
        fun bulge(u: Float, v: Float): Float {
            val dy = v * 2f - 1f
            val dz = u * 2f - 1f
            return ((1f - dy * dy * 0.72f) * (1f - dz * dz * 0.72f)).coerceAtLeast(0f) * 0.026f
        }
        fun pushVert(u: Float, v: Float) {
            val z = u * 2f - 1f
            val y = (1f - v) * 2f - 1f
            val x = bulge(u, v)
            val ny = -(y * 0.14f)
            val nz = -(z * 0.14f)
            val nLen = kotlin.math.sqrt((1f + ny * ny + nz * nz).toDouble()).toFloat()
            vertsList.add(x); vertsList.add(y); vertsList.add(z)
            vertsList.add(1f / nLen); vertsList.add(ny / nLen); vertsList.add(nz / nLen)
            vertsList.add(u); vertsList.add(v)
            vertsList.add(1f); vertsList.add(1f); vertsList.add(1f)
        }
        for (iy in 0 until seg) {
            val v0 = iy.toFloat() / seg
            val v1 = (iy + 1).toFloat() / seg
            for (iz in 0 until seg) {
                val u0 = iz.toFloat() / seg
                val u1 = (iz + 1).toFloat() / seg
                pushVert(u0, v1); pushVert(u0, v0); pushVert(u1, v0)
                pushVert(u0, v1); pushVert(u1, v0); pushVert(u1, v1)
            }
        }
        val screenVerts = vertsList.toFloatArray()
        tvScreenQuadVbo = createVbo(screenVerts) to (screenVerts.size / 11)

        // 4 pre-built 96x96 analog VHS static noise textures with faint CRT scanlines (cycled at 24 fps, zero GC!)
        val w = 96
        val h = 96
        val pixels = IntArray(w * h)
        for (frame in 0 until 4) {
            val rng = kotlin.random.Random(1987 + frame * 7919)
            val rollBandY = (frame * 27 + 14) % h
            for (y in 0 until h) {
                val scanMul = if ((y and 1) == 0) 0.78f else 1.0f
                val bandBoost = if (abs(y - rollBandY) < 4) 1.25f else 1.0f
                for (x in 0 until w) {
                    val v = ((rng.nextInt(256) * scanMul * bandBoost).toInt()).coerceIn(0, 255)
                    // Slight cold phosphor cyan-white tint
                    val r = (v * 0.90f).toInt().coerceIn(0, 255)
                    val g = (v * 0.97f).toInt().coerceIn(0, 255)
                    pixels[y * w + x] = Color.argb(255, r, g, v)
                }
            }
            val bmp = Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
            val ids = IntArray(1)
            GLES20.glGenTextures(1, ids, 0)
            val texId = ids[0]
            if (texId != 0) {
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
                GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0)
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
                allocatedTextureIds.add(texId)
            }
            bmp.recycle()
            tvStaticTexIds[frame] = texId
        }

        // Scorched spiderweb cracked CRT glass texture shown permanently after the tape blasts
        val cbmp = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(cbmp)
        canvas.drawColor(Color.rgb(10, 11, 13))
        // Layered soot scorch bloom radiating from bottom-center above the VCR deck
        val sootOuter = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(135, 3, 3, 4) }
        val sootMid = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(185, 6, 4, 4) }
        val burnAmber = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(72, 66, 30, 14) }
        canvas.drawCircle(96f, 106f, 78f, sootOuter)
        canvas.drawCircle(96f, 106f, 52f, sootMid)
        canvas.drawCircle(96f, 108f, 22f, burnAmber)
        // Sharp radial impact cracks + secondary spiderweb stress rings
        val crackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(232, 185, 198, 208)
            strokeWidth = 2.0f
            style = Paint.Style.STROKE
        }
        val finePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(150, 128, 140, 150)
            strokeWidth = 1.0f
            style = Paint.Style.STROKE
        }
        val angles = floatArrayOf(0.15f, 0.72f, 1.24f, 1.78f, 2.36f, 2.88f, 3.45f, 4.02f, 4.62f, 5.18f, 5.75f)
        for (idx in angles.indices) {
            val a = angles[idx]
            val len = 54f + (sin(a * 3.1f) * 24f) + (idx % 2) * 14f
            val p1x = 96f + cos(a) * len * 0.36f
            val p1y = 108f + sin(a) * len * 0.36f
            val p2x = 96f + cos(a + 0.11f) * len * 0.70f
            val p2y = 108f + sin(a + 0.11f) * len * 0.70f
            val ex = 96f + cos(a - 0.06f) * len
            val ey = 108f + sin(a - 0.06f) * len
            canvas.drawLine(96f, 108f, p1x, p1y, crackPaint)
            canvas.drawLine(p1x, p1y, p2x, p2y, crackPaint)
            canvas.drawLine(p2x, p2y, ex, ey, finePaint)
            // Tiny branching fork
            val fx = p2x + cos(a + 0.45f) * 20f
            val fy = p2y + sin(a + 0.45f) * 20f
            canvas.drawLine(p2x, p2y, fx, fy, finePaint)
        }
        canvas.drawCircle(96f, 108f, 17f, crackPaint)
        canvas.drawCircle(96f, 108f, 34f, finePaint)
        canvas.drawCircle(96f, 108f, 54f, finePaint)
        // Bright impact puncture hole in center
        val holePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(2, 2, 3) }
        canvas.drawCircle(96f, 108f, 9f, holePaint)
        val cids = IntArray(1)
        GLES20.glGenTextures(1, cids, 0)
        val cTex = cids[0]
        if (cTex != 0) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, cTex)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, cbmp, 0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
            allocatedTextureIds.add(cTex)
        }
        cbmp.recycle()
        tvCrackedTexId = cTex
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

    private fun uploadEmbeddedTexture(imageBytes: ByteArray?): Int {
        if (imageBytes == null || imageBytes.isEmpty()) return 0
        val bitmap = BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size) ?: return 0
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        val texId = ids[0]
        if (texId != 0) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR_MIPMAP_NEAREST)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_REPEAT)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_REPEAT)
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
            GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
            allocatedTextureIds.add(texId)
        }
        bitmap.recycle()
        return texId
    }
}
