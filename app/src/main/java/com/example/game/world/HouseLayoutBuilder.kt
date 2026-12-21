package com.example.game.world

import com.example.game.model.Aabb
import com.example.game.model.BearTrapEntity
import com.example.game.model.DoorEntity
import com.example.game.model.DoorLockType
import com.example.game.model.DrawerEntity
import com.example.game.model.HideSpotEntity
import com.example.game.model.HideSpotType
import com.example.game.model.ItemType
import com.example.game.model.NoisePropEntity
import com.example.game.model.Vec3
import com.example.game.model.WaypointNode
import com.example.game.model.WellEntity
import com.example.game.model.WorldItem
import com.example.game.model.naturalSurfaceRestPose
import com.example.game.model.physicsSpec
import com.example.game.render.MultiMaterialMeshBuilder
import com.example.game.render.TextureAtlasBuilder
import kotlin.random.Random

enum class ContainerSize {
    DRAWER,
    WELL_BUCKET,
    SMALL_CUPBOARD,
    MEDIUM_CUPBOARD,
    LARGE_CUPBOARD,
    SAFE,
    TABLETOP
}

enum class FootstepSurface {
    WOOD,
    STONE,
    GRAVEL
}

data class StairRamp(
    val minX: Float,
    val maxX: Float,
    val zSouth: Float,
    val yAtSouth: Float,
    val zNorth: Float,
    val yAtNorth: Float,
    val containMinZ: Float = minOf(zSouth, zNorth),
    val containMaxZ: Float = maxOf(zSouth, zNorth)
) {
    fun containsXZ(x: Float, z: Float): Boolean =
        x in minX..maxX && z in containMinZ..containMaxZ

    fun heightAtZ(z: Float): Float {
        val t = ((z - zSouth) / (zNorth - zSouth)).coerceIn(0f, 1f)
        return yAtSouth + (yAtNorth - yAtSouth) * t
    }
}

data class FloorSupport(
    val minX: Float,
    val maxX: Float,
    val minZ: Float,
    val maxZ: Float,
    val surfaceY: Float
) {
    fun containsXZ(x: Float, z: Float): Boolean =
        x in minX..maxX && z in minZ..maxZ
}

data class StaticPropPlacement(
    val id: String,
    val pos: Vec3,
    val yawDeg: Float = 0f,
    val pitchDeg: Float = 0f,
    val rollDeg: Float = 0f,
    val scale: Float = 1f
)

data class BuiltHouseWorld(
    val staticVertices: FloatArray = FloatArray(0),
    val staticBatches: Map<Int, FloatArray> = emptyMap(),
    val blendBatches: Map<Int, FloatArray> = emptyMap(),
    val staticPropAnchors: List<StaticPropPlacement> = emptyList(),
    val wallAndPropColliders: List<Aabb>,
    val characterBarrierColliders: List<Aabb> = emptyList(),
    val losBlockingBoxes: List<Aabb>,
    val floorSupports: List<FloorSupport>,
    val rugTops: List<FloorSupport> = emptyList(),
    val stairRamps: List<StairRamp>,
    val waypoints: List<WaypointNode>,
    val doors: MutableList<DoorEntity>,
    val cabinets: MutableList<DoorEntity>,
    val drawers: MutableList<DrawerEntity>,
    val hideSpots: List<HideSpotEntity>,
    val items: MutableList<WorldItem>,
    val noiseProps: MutableList<NoisePropEntity>,
    val bearTraps: MutableList<BearTrapEntity>,
    val well: WellEntity,
    val breakerBoxBox: Aabb,
    val alarmWireBox: Aabb,
    val frontExitZone: Aabb,
    val backyardGateZone: Aabb,
    val breakerAnchor: Vec3,
    val keypadAnchor: Vec3,
    val alarmWireAnchor: Vec3,
    val wellBucketAnchor: Vec3,
    val backyardGateAnchor: Vec3,
    val spawnPos: Vec3,
    val spawnYawDeg: Float
)

/**
 * Large 3-story richly textured low-poly horror manor (X: -11.5..+11.5, Z: -9.0..+9.5)
 * + Outdoor Fenced Backyard (Z: -18.5..-9.0) with Tool Shed & Granny Wishing Well,
 * split-face room walls, ornate gold/walnut framed gallery paintings, recessed deep drawers,
 * directional tufted sofas, warm cream marble & slate washroom, and rich room-by-room props.
 */
object HouseLayoutBuilder {

    private val TINT_WHITE = Triple(1.0f, 1.0f, 1.0f)
    private val TINT_WALL = Triple(0.96f, 0.94f, 0.92f)
    private val TINT_WARM_WOOD = Triple(0.96f, 0.88f, 0.80f)
    private val TINT_OAK_WOOD = Triple(0.98f, 0.92f, 0.84f)
    private val TINT_SOFA_CRIMSON = Triple(0.68f, 0.22f, 0.22f)
    private val TINT_SOFA_EMERALD = Triple(0.24f, 0.36f, 0.28f)
    private val TINT_SOFA_VELVET_PLUM = Triple(0.44f, 0.24f, 0.30f)
    private val TINT_PILLOW = Triple(0.92f, 0.86f, 0.78f)
    private val TINT_DARK_WOOD = Triple(0.78f, 0.68f, 0.60f)
    private val TINT_PORCELAIN = Triple(0.96f, 0.93f, 0.88f)
    private val TINT_MARBLE_IVORY = Triple(0.98f, 0.95f, 0.90f)
    private val TINT_CHROME = Triple(0.86f, 0.88f, 0.90f)
    private val TINT_BRASS = Triple(0.92f, 0.74f, 0.28f)
    private val TINT_GOLD_FRAME = Triple(0.88f, 0.70f, 0.26f)
    private val TINT_TERRACOTTA = Triple(0.74f, 0.40f, 0.26f)
    private val TINT_GRASS = Triple(0.46f, 0.56f, 0.44f)
    private val TINT_PINE_NEEDLES = Triple(0.20f, 0.30f, 0.22f)
    private val TINT_NIGHT_TURF = Triple(0.18f, 0.24f, 0.19f)
    private val TINT_TOWEL_CREAM = Triple(0.90f, 0.86f, 0.78f)
    private val TINT_MAT_CRIMSON = Triple(0.62f, 0.20f, 0.20f)
    private val TINT_BED_LINEN = Triple(0.92f, 0.88f, 0.80f)
    private val TINT_IRON_FENCE = Triple(0.16f, 0.17f, 0.20f)
    private val TINT_MIST = Triple(0.55f, 0.64f, 0.76f)

    fun build(seed: Long = System.currentTimeMillis()): BuiltHouseWorld {
        val mesh = MultiMaterialMeshBuilder()
        val colliders = ArrayList<Aabb>(560)
        val characterBarriers = ArrayList<Aabb>(16)
        val losBlockers = ArrayList<Aabb>(220)
        val floors = ArrayList<FloorSupport>(44)
        val rugTops = ArrayList<FloorSupport>(10)
        val stairs = ArrayList<StairRamp>(4)
        val doors = ArrayList<DoorEntity>()
        val cabinets = ArrayList<DoorEntity>()
        val drawers = ArrayList<DrawerEntity>()
        val hideSpots = ArrayList<HideSpotEntity>()
        val items = ArrayList<WorldItem>()
        val noiseProps = ArrayList<NoisePropEntity>()
        val bearTraps = ArrayList<BearTrapEntity>()
        val staticPropAnchors = ArrayList<StaticPropPlacement>()

        fun addBox(
            minX: Float, minY: Float, minZ: Float,
            maxX: Float, maxY: Float, maxZ: Float,
            tile: Int,
            tint: Triple<Float, Float, Float> = TINT_WHITE,
            collide: Boolean = true,
            blocksLos: Boolean = false
        ) {
            mesh.addBox(minX, minY, minZ, maxX, maxY, maxZ, tint.first, tint.second, tint.third, tile)
            val box = Aabb(minX, minY, minZ, maxX, maxY, maxZ)
            if (collide) colliders.add(box)
            if (blocksLos) losBlockers.add(box)
        }

        fun addRug(
            minX: Float, floorY: Float, minZ: Float,
            maxX: Float, maxZ: Float,
            height: Float = 0.018f,
            tint: Triple<Float, Float, Float> = TINT_WHITE
        ) {
            mesh.addChamferedBox(
                minX, floorY + 0.002f, minZ,
                maxX, floorY + 0.002f + height, maxZ,
                bevel = 0.010f,
                r = tint.first, g = tint.second, b = tint.third,
                materialId = TextureAtlasBuilder.TILE_RUG_RED,
                faceShade = 0.03f
            )
            // Soft woven cream fringe feathered skirts on North & South rug ends
            val fringeBlend = mesh.blendBucket(TextureAtlasBuilder.MAT_BED_LINEN)
            val yFringe = floorY + 0.003f
            val fLen = 0.075f
            fringeBlend.addQuad(
                minX + 0.02f, yFringe, minZ - fLen, 0f, 1f, 0f, 0f, 0f, 0.88f, 0.84f, 0.74f, 0.0f,
                maxX - 0.02f, yFringe, minZ - fLen, 0f, 1f, 0f, 3f, 0f, 0.88f, 0.84f, 0.74f, 0.0f,
                maxX - 0.02f, yFringe, minZ + 0.004f, 0f, 1f, 0f, 3f, 1f, 0.88f, 0.84f, 0.74f, 0.82f,
                minX + 0.02f, yFringe, minZ + 0.004f, 0f, 1f, 0f, 0f, 1f, 0.88f, 0.84f, 0.74f, 0.82f
            )
            fringeBlend.addQuad(
                minX + 0.02f, yFringe, maxZ - 0.004f, 0f, 1f, 0f, 0f, 0f, 0.88f, 0.84f, 0.74f, 0.82f,
                maxX - 0.02f, yFringe, maxZ - 0.004f, 0f, 1f, 0f, 3f, 0f, 0.88f, 0.84f, 0.74f, 0.82f,
                maxX - 0.02f, yFringe, maxZ + fLen, 0f, 1f, 0f, 3f, 1f, 0.88f, 0.84f, 0.74f, 0.0f,
                minX + 0.02f, yFringe, maxZ + fLen, 0f, 1f, 0f, 0f, 1f, 0.88f, 0.84f, 0.74f, 0.0f
            )
            rugTops.add(FloorSupport(minX, maxX, minZ, maxZ, floorY + 0.002f + height))
        }

        fun addFloorSlab(
            minX: Float, maxX: Float, minZ: Float, maxZ: Float,
            topY: Float, thickness: Float,
            tile: Int,
            tint: Triple<Float, Float, Float> = TINT_WHITE
        ) {
            // Single continuous slab (no internal 1.6m sub-box seams or vertical skirts between tile rows)
            mesh.addBox(minX, topY - thickness, minZ, maxX, topY, maxZ, tint.first, tint.second, tint.third, tile)
            floors.add(FloorSupport(minX, maxX, minZ, maxZ, topY))
            if (topY > -2.5f && topY < 5.5f) {
                losBlockers.add(Aabb(minX, topY - thickness, minZ, maxX, topY, maxZ))
            }
        }

        fun addWainscotingX(minX: Float, maxX: Float, zFace: Float, bottomY: Float, outwardSignZ: Float, mat: Int = TextureAtlasBuilder.TILE_MAHOGANY, tint: Triple<Float, Float, Float> = TINT_DARK_WOOD) {
            val zA = if (outwardSignZ > 0f) zFace - 0.002f else zFace - 0.024f
            val zB = if (outwardSignZ > 0f) zFace + 0.024f else zFace + 0.002f
            addBox(minX, bottomY + 0.004f, zA, maxX, bottomY + 0.14f, zB, mat, tint, collide = false)
            addBox(minX, bottomY + 0.86f, zA, maxX, bottomY + 0.92f, zB, mat, tint, collide = false)
        }

        fun addWainscotingZ(xFace: Float, minZ: Float, maxZ: Float, bottomY: Float, outwardSignX: Float, mat: Int = TextureAtlasBuilder.TILE_MAHOGANY, tint: Triple<Float, Float, Float> = TINT_DARK_WOOD) {
            val xA = if (outwardSignX > 0f) xFace - 0.002f else xFace - 0.024f
            val xB = if (outwardSignX > 0f) xFace + 0.024f else xFace + 0.002f
            addBox(xA, bottomY + 0.004f, minZ, xB, bottomY + 0.14f, maxZ, mat, tint, collide = false)
            addBox(xA, bottomY + 0.86f, minZ, xB, bottomY + 0.92f, maxZ, mat, tint, collide = false)
        }

        fun addWallX(
            minX: Float, maxX: Float, zCenter: Float,
            bottomY: Float, topY: Float,
            tile: Int,
            tint: Triple<Float, Float, Float> = TINT_WALL,
            doorMinX: Float? = null, doorMaxX: Float? = null, doorTopY: Float = bottomY + 2.30f,
            northTile: Int = tile, northTint: Triple<Float, Float, Float> = tint,
            southTile: Int = tile, southTint: Triple<Float, Float, Float> = tint
        ) {
            val halfT = 0.12f
            val z1 = zCenter - halfT
            val z2 = zCenter + halfT

            fun emitSeg(sx0: Float, sy0: Float, sx1: Float, sy1: Float) {
                mesh.addSplitWallBoxX(
                    sx0, sy0, z1, sx1, sy1, z2,
                    northTile, northTint.first, northTint.second, northTint.third,
                    southTile, southTint.first, southTint.second, southTint.third
                )
                val box = Aabb(sx0, sy0, z1, sx1, sy1, z2)
                colliders.add(box)
                losBlockers.add(box)
            }

            if (doorMinX == null || doorMaxX == null) {
                emitSeg(minX, bottomY, maxX, topY)
                return
            }
            if (doorMinX > minX + 0.02f) {
                emitSeg(minX, bottomY, doorMinX, topY)
            }
            if (maxX > doorMaxX + 0.02f) {
                emitSeg(doorMaxX, bottomY, maxX, topY)
            }
            if (topY > doorTopY + 0.01f) {
                emitSeg(doorMinX, doorTopY + 0.016f, doorMaxX, topY)
            }
            // Non-overlapping recessed casing jambs & lintel header with zero coplanar z-fighting against walls, floor, or door leaves
            addBox(doorMinX - 0.072f, bottomY + 0.004f, z1 - 0.028f, doorMinX + 0.014f, doorTopY - 0.006f, z2 + 0.028f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false, blocksLos = true)
            addBox(doorMaxX - 0.014f, bottomY + 0.004f, z1 - 0.028f, doorMaxX + 0.072f, doorTopY - 0.006f, z2 + 0.028f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false, blocksLos = true)
            addBox(doorMinX - 0.086f, doorTopY - 0.010f, z1 - 0.034f, doorMaxX + 0.086f, doorTopY + 0.074f, z2 + 0.034f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false, blocksLos = true)
        }

        fun addWallZ(
            xCenter: Float, minZ: Float, maxZ: Float,
            bottomY: Float, topY: Float,
            tile: Int,
            tint: Triple<Float, Float, Float> = TINT_WALL,
            doorMinZ: Float? = null, doorMaxZ: Float? = null, doorTopY: Float = bottomY + 2.30f,
            westTile: Int = tile, westTint: Triple<Float, Float, Float> = tint,
            eastTile: Int = tile, eastTint: Triple<Float, Float, Float> = tint
        ) {
            val halfT = 0.12f
            val x1 = xCenter - halfT
            val x2 = xCenter + halfT
            val trimMinZ = minZ + 0.114f
            val trimMaxZ = maxZ - 0.114f

            fun emitSeg(sy0: Float, sz0: Float, sy1: Float, sz1: Float) {
                mesh.addSplitWallBoxZ(
                    x1, sy0, sz0, x2, sy1, sz1,
                    westTile, westTint.first, westTint.second, westTint.third,
                    eastTile, eastTint.first, eastTint.second, eastTint.third
                )
                val box = Aabb(x1, sy0, sz0, x2, sy1, sz1)
                colliders.add(box)
                losBlockers.add(box)
            }

            if (doorMinZ == null || doorMaxZ == null) {
                emitSeg(bottomY, trimMinZ, topY, trimMaxZ)
                return
            }
            if (doorMinZ > trimMinZ + 0.02f) {
                emitSeg(bottomY, trimMinZ, topY, doorMinZ)
            }
            if (trimMaxZ > doorMaxZ + 0.02f) {
                emitSeg(bottomY, doorMaxZ, topY, trimMaxZ)
            }
            if (topY > doorTopY + 0.01f) {
                emitSeg(doorTopY + 0.016f, doorMinZ, topY, doorMaxZ)
            }
            // Non-overlapping recessed casing jambs & lintel header with zero coplanar z-fighting against walls, floor, or door leaves
            addBox(x1 - 0.028f, bottomY + 0.004f, doorMinZ - 0.072f, x2 + 0.028f, doorTopY - 0.006f, doorMinZ + 0.014f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false, blocksLos = true)
            addBox(x1 - 0.028f, bottomY + 0.004f, doorMaxZ - 0.014f, x2 + 0.028f, doorTopY - 0.006f, doorMaxZ + 0.072f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false, blocksLos = true)
            addBox(x1 - 0.034f, doorTopY - 0.010f, doorMinZ - 0.086f, x2 + 0.034f, doorTopY + 0.074f, doorMaxZ + 0.086f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false, blocksLos = true)
        }

        /**
         * Builds an ornate dark walnut + antique gold multi-stepped picture frame flush against
         * an interior wall with the real bundled painting texture + small brass gallery plaque.
         * Non-interactive and non-colliding.
         */
        fun addFramedPainting(
            cx: Float, cy: Float, cz: Float,
            artWidth: Float, artHeight: Float,
            facing: String, // "EAST" (+X), "WEST" (-X), "SOUTH" (+Z), "NORTH" (-Z)
            paintingMatId: Int
        ) {
            val outerW = 0.085f
            val goldW = 0.028f
            val frameD = 0.048f
            val goldD = 0.056f
            val artDepth = 0.058f
            val wallOffset = 0.003f
            val hw = artWidth * 0.5f
            val hh = artHeight * 0.5f

            when (facing) {
                "EAST" -> {
                    val bx = cx + wallOffset
                    // Walnut outer frame strips
                    addBox(bx, cy + hh + goldW, cz - hw - goldW - outerW, bx + frameD, cy + hh + goldW + outerW, cz + hw + goldW + outerW, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
                    addBox(bx, cy - hh - goldW - outerW, cz - hw - goldW - outerW, bx + frameD, cy - hh - goldW, cz + hw + goldW + outerW, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
                    addBox(bx, cy - hh - goldW, cz - hw - goldW - outerW, bx + frameD, cy + hh + goldW, cz - hw - goldW, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
                    addBox(bx, cy - hh - goldW, cz + hw + goldW, bx + frameD, cy + hh + goldW, cz + hw + goldW + outerW, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
                    // Inner antique gold molding
                    addBox(bx, cy + hh, cz - hw - goldW, bx + goldD, cy + hh + goldW, cz + hw + goldW, TextureAtlasBuilder.TILE_METAL, TINT_GOLD_FRAME, collide = false)
                    addBox(bx, cy - hh - goldW, cz - hw - goldW, bx + goldD, cy - hh, cz + hw + goldW, TextureAtlasBuilder.TILE_METAL, TINT_GOLD_FRAME, collide = false)
                    addBox(bx, cy - hh, cz - hw - goldW, bx + goldD, cy + hh, cz - hw, TextureAtlasBuilder.TILE_METAL, TINT_GOLD_FRAME, collide = false)
                    addBox(bx, cy - hh, cz + hw, bx + goldD, cy + hh, cz + hw + goldW, TextureAtlasBuilder.TILE_METAL, TINT_GOLD_FRAME, collide = false)
                    // Dark canvas backing + exact UV painting face
                    addBox(bx, cy - hh, cz - hw, bx + artDepth - 0.008f, cy + hh, cz + hw, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
                    mesh.addPaintingCanvas(bx, cy - hh, cz - hw, bx + artDepth, cy + hh, cz + hw, "EAST", paintingMatId)
                    // Brass gallery plaque underneath
                    addBox(bx, cy - hh - goldW - outerW - 0.09f, cz - 0.14f, bx + 0.025f, cy - hh - goldW - outerW - 0.03f, cz + 0.14f, TextureAtlasBuilder.TILE_METAL, TINT_BRASS, collide = false)
                }
                "WEST" -> {
                    val bx = cx - wallOffset
                    addBox(bx - frameD, cy + hh + goldW, cz - hw - goldW - outerW, bx, cy + hh + goldW + outerW, cz + hw + goldW + outerW, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
                    addBox(bx - frameD, cy - hh - goldW - outerW, cz - hw - goldW - outerW, bx, cy - hh - goldW, cz + hw + goldW + outerW, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
                    addBox(bx - frameD, cy - hh - goldW, cz - hw - goldW - outerW, bx, cy + hh + goldW, cz - hw - goldW, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
                    addBox(bx - frameD, cy - hh - goldW, cz + hw + goldW, bx, cy + hh + goldW, cz + hw + goldW + outerW, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)

                    addBox(bx - goldD, cy + hh, cz - hw - goldW, bx, cy + hh + goldW, cz + hw + goldW, TextureAtlasBuilder.TILE_METAL, TINT_GOLD_FRAME, collide = false)
                    addBox(bx - goldD, cy - hh - goldW, cz - hw - goldW, bx, cy - hh, cz + hw + goldW, TextureAtlasBuilder.TILE_METAL, TINT_GOLD_FRAME, collide = false)
                    addBox(bx - goldD, cy - hh, cz - hw - goldW, bx, cy + hh, cz - hw, TextureAtlasBuilder.TILE_METAL, TINT_GOLD_FRAME, collide = false)
                    addBox(bx - goldD, cy - hh, cz + hw, bx, cy + hh, cz + hw + goldW, TextureAtlasBuilder.TILE_METAL, TINT_GOLD_FRAME, collide = false)

                    addBox(bx - artDepth + 0.008f, cy - hh, cz - hw, bx, cy + hh, cz + hw, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
                    mesh.addPaintingCanvas(bx - artDepth, cy - hh, cz - hw, bx, cy + hh, cz + hw, "WEST", paintingMatId)
                    addBox(bx - 0.025f, cy - hh - goldW - outerW - 0.09f, cz - 0.14f, bx, cy - hh - goldW - outerW - 0.03f, cz + 0.14f, TextureAtlasBuilder.TILE_METAL, TINT_BRASS, collide = false)
                }
                "SOUTH" -> {
                    val bz = cz + wallOffset
                    addBox(cx - hw - goldW - outerW, cy + hh + goldW, bz, cx + hw + goldW + outerW, cy + hh + goldW + outerW, bz + frameD, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
                    addBox(cx - hw - goldW - outerW, cy - hh - goldW - outerW, bz, cx + hw + goldW + outerW, cy - hh - goldW, bz + frameD, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
                    addBox(cx - hw - goldW - outerW, cy - hh - goldW, bz, cx - hw - goldW, cy + hh + goldW, bz + frameD, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
                    addBox(cx + hw + goldW, cy - hh - goldW, bz, cx + hw + goldW + outerW, cy + hh + goldW, bz + frameD, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)

                    addBox(cx - hw - goldW, cy + hh, bz, cx + hw + goldW, cy + hh + goldW, bz + goldD, TextureAtlasBuilder.TILE_METAL, TINT_GOLD_FRAME, collide = false)
                    addBox(cx - hw - goldW, cy - hh - goldW, bz, cx + hw + goldW, cy - hh, bz + goldD, TextureAtlasBuilder.TILE_METAL, TINT_GOLD_FRAME, collide = false)
                    addBox(cx - hw - goldW, cy - hh, bz, cx - hw, cy + hh, bz + goldD, TextureAtlasBuilder.TILE_METAL, TINT_GOLD_FRAME, collide = false)
                    addBox(cx + hw, cy - hh, bz, cx + hw + goldW, cy + hh, bz + goldD, TextureAtlasBuilder.TILE_METAL, TINT_GOLD_FRAME, collide = false)

                    addBox(cx - hw, cy - hh, bz, cx + hw, cy + hh, bz + artDepth - 0.008f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
                    mesh.addPaintingCanvas(cx - hw, cy - hh, bz, cx + hw, cy + hh, bz + artDepth, "SOUTH", paintingMatId)
                    addBox(cx - 0.14f, cy - hh - goldW - outerW - 0.09f, bz, cx + 0.14f, cy - hh - goldW - outerW - 0.03f, bz + 0.025f, TextureAtlasBuilder.TILE_METAL, TINT_BRASS, collide = false)
                }
                else -> { // "NORTH"
                    val bz = cz - wallOffset
                    addBox(cx - hw - goldW - outerW, cy + hh + goldW, bz - frameD, cx + hw + goldW + outerW, cy + hh + goldW + outerW, bz, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
                    addBox(cx - hw - goldW - outerW, cy - hh - goldW - outerW, bz - frameD, cx + hw + goldW + outerW, cy - hh - goldW, bz, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
                    addBox(cx - hw - goldW - outerW, cy - hh - goldW, bz - frameD, cx - hw - goldW, cy + hh + goldW, bz, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
                    addBox(cx + hw + goldW, cy - hh - goldW, bz - frameD, cx + hw + goldW + outerW, cy + hh + goldW, bz, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)

                    addBox(cx - hw - goldW, cy + hh, bz - goldD, cx + hw + goldW, cy + hh + goldW, bz, TextureAtlasBuilder.TILE_METAL, TINT_GOLD_FRAME, collide = false)
                    addBox(cx - hw - goldW, cy - hh - goldW, bz - goldD, cx + hw + goldW, cy - hh, bz, TextureAtlasBuilder.TILE_METAL, TINT_GOLD_FRAME, collide = false)
                    addBox(cx - hw - goldW, cy - hh, bz - goldD, cx - hw, cy + hh, bz, TextureAtlasBuilder.TILE_METAL, TINT_GOLD_FRAME, collide = false)
                    addBox(cx + hw, cy - hh, bz - goldD, cx + hw + goldW, cy + hh, bz, TextureAtlasBuilder.TILE_METAL, TINT_GOLD_FRAME, collide = false)

                    addBox(cx - hw, cy - hh, bz - artDepth + 0.008f, cx + hw, cy + hh, bz, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
                    mesh.addPaintingCanvas(cx - hw, cy - hh, bz - artDepth, cx + hw, cy + hh, bz, "NORTH", paintingMatId)
                    addBox(cx - 0.14f, cy - hh - goldW - outerW - 0.09f, bz - 0.025f, cx + 0.14f, cy - hh - goldW - outerW - 0.03f, bz, TextureAtlasBuilder.TILE_METAL, TINT_BRASS, collide = false)
                }
            }
        }

        fun addHollowCabinetUnit(
            minX: Float, minY: Float, minZ: Float,
            maxX: Float, maxY: Float, maxZ: Float,
            openFace: String,
            bodyTile: Int = TextureAtlasBuilder.TILE_MAHOGANY,
            bodyTint: Triple<Float, Float, Float> = TINT_WARM_WOOD,
            topTile: Int = bodyTile,
            topTint: Triple<Float, Float, Float> = bodyTint,
            wallT: Float = 0.055f,
            midShelfY: Float? = null
        ) {
            addBox(minX - 0.02f, maxY - 0.055f, minZ - 0.02f, maxX + 0.02f, maxY, maxZ + 0.02f, topTile, topTint, collide = false)
            addBox(minX, minY + 0.002f, minZ, maxX, minY + 0.05f, maxZ, bodyTile, bodyTint, collide = false)
            val wallBot = minY + 0.044f
            val wallTop = maxY - 0.049f

            when (openFace) {
                "WEST" -> {
                    addBox(maxX - wallT, wallBot, minZ + 0.003f, maxX - 0.003f, wallTop, maxZ - 0.003f, bodyTile, bodyTint, collide = false)
                    addBox(minX + 0.003f, wallBot, minZ + 0.003f, maxX - wallT - 0.002f, wallTop, minZ + wallT, bodyTile, bodyTint, collide = false)
                    addBox(minX + 0.003f, wallBot, maxZ - wallT, maxX - wallT - 0.002f, wallTop, maxZ - 0.003f, bodyTile, bodyTint, collide = false)
                }
                "EAST" -> {
                    addBox(minX + 0.003f, wallBot, minZ + 0.003f, minX + wallT, wallTop, maxZ - 0.003f, bodyTile, bodyTint, collide = false)
                    addBox(minX + wallT + 0.002f, wallBot, minZ + 0.003f, maxX - 0.003f, wallTop, minZ + wallT, bodyTile, bodyTint, collide = false)
                    addBox(minX + wallT + 0.002f, wallBot, maxZ - wallT, maxX - 0.003f, wallTop, maxZ - 0.003f, bodyTile, bodyTint, collide = false)
                }
                "SOUTH" -> {
                    addBox(minX + 0.003f, wallBot, minZ + 0.003f, maxX - 0.003f, wallTop, minZ + wallT, bodyTile, bodyTint, collide = false)
                    addBox(minX + 0.003f, wallBot, minZ + wallT + 0.002f, minX + wallT, wallTop, maxZ - 0.003f, bodyTile, bodyTint, collide = false)
                    addBox(maxX - wallT, wallBot, minZ + wallT + 0.002f, maxX - 0.003f, wallTop, maxZ - 0.003f, bodyTile, bodyTint, collide = false)
                }
                else -> { // "NORTH"
                    addBox(minX + 0.003f, wallBot, maxZ - wallT, maxX - 0.003f, wallTop, maxZ - 0.003f, bodyTile, bodyTint, collide = false)
                    addBox(minX + 0.003f, wallBot, minZ + 0.003f, minX + wallT, wallTop, maxZ - wallT - 0.002f, bodyTile, bodyTint, collide = false)
                    addBox(maxX - wallT, wallBot, minZ + 0.003f, maxX - 0.003f, wallTop, maxZ - wallT - 0.002f, bodyTile, bodyTint, collide = false)
                }
            }
            if (midShelfY != null) {
                addBox(minX + wallT + 0.003f, midShelfY - 0.02f, minZ + wallT + 0.003f, maxX - wallT - 0.003f, midShelfY + 0.02f, maxZ - wallT - 0.003f, bodyTile, TINT_DARK_WOOD, collide = false)
            }
            colliders.add(Aabb(minX, minY, minZ, maxX, maxY, maxZ))
        }

        /**
         * Builds realistic carpenter drawer-bay support around any [DrawerEntity]:
         * - Left/right vertical divider panels grounded from [cabMinY] plinth to [cabMaxY] top
         * - Solid horizontal apron/support rail directly beneath the drawer box
         * - Twin inner runner cleats supporting the drawer sides
         * - Upper valance rail framing the drawer opening with a crisp 3mm reveal
         */
        fun addDrawerBaySupport(
            drawer: DrawerEntity,
            cabMinX: Float,
            cabMinY: Float,
            cabMinZ: Float,
            cabMaxX: Float,
            cabMaxY: Float,
            cabMaxZ: Float,
            bodyTile: Int = TextureAtlasBuilder.TILE_MAHOGANY,
            bodyTint: Triple<Float, Float, Float> = TINT_DARK_WOOD,
            railTint: Triple<Float, Float, Float> = TINT_WARM_WOOD
        ) {
            val divT = 0.048f
            val sideClear = 0.014f
            val botClear = 0.005f
            val botRailH = 0.036f
            val runnerH = 0.022f
            val runnerT = 0.011f
            val plinthTopY = cabMinY + 0.046f
            val apronBotY = cabMaxY - 0.056f
            val dBot = drawer.basePos.y - drawer.height * 0.5f
            val dTop = drawer.basePos.y + drawer.height * 0.5f
            val railBot = (dBot - botClear - botRailH).coerceAtLeast(plinthTopY + 0.004f)
            val railTop = dBot - botClear
            val valanceBot = dTop + 0.010f
            val valanceTop = apronBotY - 0.002f

            if (kotlin.math.abs(drawer.slideDir.x) > 0.5f) {
                val xMin = cabMinX + 0.058f
                val xMax = cabMaxX - 0.004f
                val zHalf = drawer.depth * 0.5f + sideClear
                val zLeft1 = (drawer.basePos.z - zHalf).coerceAtLeast(cabMinZ + 0.058f + divT)
                val zLeft0 = (zLeft1 - divT).coerceAtLeast(cabMinZ + 0.058f)
                val zRight0 = (drawer.basePos.z + zHalf).coerceAtMost(cabMaxZ - 0.058f - divT)
                val zRight1 = (zRight0 + divT).coerceAtMost(cabMaxZ - 0.058f)

                if (zLeft1 - zLeft0 > 0.015f) {
                    addBox(xMin, plinthTopY + 0.002f, zLeft0, xMax, apronBotY, zLeft1, bodyTile, bodyTint, collide = false)
                }
                if (zRight1 - zRight0 > 0.015f) {
                    addBox(xMin, plinthTopY + 0.002f, zRight0, xMax, apronBotY, zRight1, bodyTile, bodyTint, collide = false)
                }
                val innerZ0 = zLeft1 + 0.002f
                val innerZ1 = zRight0 - 0.002f
                if (innerZ1 > innerZ0 + 0.04f && railTop > railBot + 0.006f) {
                    // Solid horizontal support rail under the drawer + back stretcher
                    addBox(xMin + 0.004f, railBot, innerZ0, xMax - 0.004f, railTop, innerZ1, bodyTile, railTint, collide = false)
                    // Twin metal/hardwood runner cleats flanking the lower drawer sides
                    addBox(xMin + 0.01f, railTop + 0.002f, innerZ0, xMax - 0.036f, railTop + runnerH, innerZ0 + runnerT, TextureAtlasBuilder.TILE_METAL, TINT_CHROME, collide = false)
                    addBox(xMin + 0.01f, railTop + 0.002f, innerZ1 - runnerT, xMax - 0.036f, railTop + runnerH, innerZ1, TextureAtlasBuilder.TILE_METAL, TINT_CHROME, collide = false)
                }
                if (valanceTop > valanceBot + 0.008f && innerZ1 > innerZ0 + 0.04f) {
                    val frontX = if (drawer.slideDir.x > 0f) xMax - 0.032f else xMin + 0.004f
                    addBox(frontX, valanceBot, innerZ0, frontX + 0.028f, valanceTop, innerZ1, bodyTile, bodyTint, collide = false)
                }
            } else {
                val zMin = cabMinZ + 0.058f
                val zMax = cabMaxZ - 0.004f
                val xHalf = drawer.width * 0.5f + sideClear
                val xLeft1 = (drawer.basePos.x - xHalf).coerceAtLeast(cabMinX + 0.058f + divT)
                val xLeft0 = (xLeft1 - divT).coerceAtLeast(cabMinX + 0.058f)
                val xRight0 = (drawer.basePos.x + xHalf).coerceAtMost(cabMaxX - 0.058f - divT)
                val xRight1 = (xRight0 + divT).coerceAtMost(cabMaxX - 0.058f)

                if (xLeft1 - xLeft0 > 0.015f) {
                    addBox(xLeft0, plinthTopY + 0.002f, zMin, xLeft1, apronBotY, zMax, bodyTile, bodyTint, collide = false)
                }
                if (xRight1 - xRight0 > 0.015f) {
                    addBox(xRight0, plinthTopY + 0.002f, zMin, xRight1, apronBotY, zMax, bodyTile, bodyTint, collide = false)
                }
                val innerX0 = xLeft1 + 0.002f
                val innerX1 = xRight0 - 0.002f
                if (innerX1 > innerX0 + 0.04f && railTop > railBot + 0.006f) {
                    addBox(innerX0, railBot, zMin + 0.004f, innerX1, railTop, zMax - 0.004f, bodyTile, railTint, collide = false)
                    addBox(innerX0, railTop + 0.002f, zMin + 0.01f, innerX0 + runnerT, railTop + runnerH, zMax - 0.036f, TextureAtlasBuilder.TILE_METAL, TINT_CHROME, collide = false)
                    addBox(innerX1 - runnerT, railTop + 0.002f, zMin + 0.01f, innerX1, railTop + runnerH, zMax - 0.036f, TextureAtlasBuilder.TILE_METAL, TINT_CHROME, collide = false)
                }
                if (valanceTop > valanceBot + 0.008f && innerX1 > innerX0 + 0.04f) {
                    val frontZ = if (drawer.slideDir.z > 0f) zMax - 0.032f else zMin + 0.004f
                    addBox(innerX0, valanceBot, frontZ, innerX1, valanceTop, frontZ + 0.028f, bodyTile, bodyTint, collide = false)
                }
            }
        }

        fun addRoundTable(cx: Float, floorY: Float, cz: Float, radius: Float) {
            val topY = floorY + 0.78f
            mesh.addTaperedCylinder(cx, floorY, cz, radius * 0.46f, radius * 0.22f, 0.08f, 12, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
            mesh.addCylinder(cx, floorY + 0.08f, cz, radius * 0.17f, 0.05f, 10, TINT_WARM_WOOD.first, TINT_WARM_WOOD.second, TINT_WARM_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
            mesh.addTaperedCylinder(cx, floorY + 0.13f, cz, radius * 0.13f, radius * 0.10f, 0.56f, 10, TINT_WARM_WOOD.first, TINT_WARM_WOOD.second, TINT_WARM_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
            mesh.addCylinder(cx, topY - 0.09f, cz, radius * 0.86f, 0.03f, 16, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
            mesh.addCylinder(cx, topY - 0.06f, cz, radius, 0.06f, 16, TINT_OAK_WOOD.first, TINT_OAK_WOOD.second, TINT_OAK_WOOD.third, TextureAtlasBuilder.MAT_OAK_FURNITURE)
            colliders.add(Aabb(cx - radius * 0.88f, floorY, cz - radius * 0.88f, cx + radius * 0.88f, topY + 0.05f, cz + radius * 0.88f))
        }

        fun addPottedPlant(cx: Float, floorY: Float, cz: Float, scale: Float = 1f) {
            mesh.addTaperedCylinder(cx, floorY, cz, 0.16f * scale, 0.22f * scale, 0.30f * scale, 10, TINT_TERRACOTTA.first, TINT_TERRACOTTA.second, TINT_TERRACOTTA.third, TextureAtlasBuilder.TILE_FIREPLACE_BRICK)
            mesh.addCylinder(cx, floorY + 0.29f * scale, cz, 0.23f * scale, 0.05f * scale, 10, TINT_TERRACOTTA.first * 0.9f, TINT_TERRACOTTA.second * 0.9f, TINT_TERRACOTTA.third * 0.9f, TextureAtlasBuilder.TILE_FIREPLACE_BRICK)
            mesh.addRoundedDome(cx, floorY + 0.30f * scale, cz, 0.28f * scale, 0.26f * scale, 0.28f * scale, 4, 10, 0.92f, 0.96f, 0.88f, TextureAtlasBuilder.TILE_FOLIAGE)
            mesh.addRoundedDome(cx, floorY + 0.44f * scale, cz, 0.18f * scale, 0.22f * scale, 0.18f * scale, 3, 8, 0.98f, 1.0f, 0.92f, TextureAtlasBuilder.TILE_FOLIAGE)
            colliders.add(Aabb(cx - 0.24f * scale, floorY, cz - 0.24f * scale, cx + 0.24f * scale, floorY + 0.72f * scale, cz + 0.24f * scale))
        }

        fun addChandelier(cx: Float, ceilingY: Float, cz: Float) {
            // Ceiling brass canopy embedded 2.5cm into ceiling slab so it sits flush with zero gap
            mesh.addTaperedCylinder(cx, ceilingY - 0.045f, cz, 0.055f, 0.135f, 0.070f, 12, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
            mesh.addCylinder(cx, ceilingY - 0.56f, cz, 0.032f, 0.585f, 8, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
            mesh.addTaperedCylinder(cx, ceilingY - 0.62f, cz, 0.18f, 0.08f, 0.12f, 10, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
            mesh.addTaperedCylinder(cx, ceilingY - 0.72f, cz, 0.015f, 0.075f, 0.10f, 8, TINT_BRASS.first * 0.9f, TINT_BRASS.second * 0.9f, TINT_BRASS.third * 0.9f, TextureAtlasBuilder.TILE_METAL)
            // 4 horizontal forged brass arms physically joining outer candle cups to the central hub
            addBox(cx - 0.46f, ceilingY - 0.575f, cz - 0.020f, cx + 0.46f, ceilingY - 0.535f, cz + 0.020f, TextureAtlasBuilder.TILE_METAL, TINT_BRASS, collide = false)
            addBox(cx - 0.020f, ceilingY - 0.575f, cz - 0.46f, cx + 0.020f, ceilingY - 0.535f, cz + 0.46f, TextureAtlasBuilder.TILE_METAL, TINT_BRASS, collide = false)
            val offsets = listOf(Pair(0.45f, 0f), Pair(-0.45f, 0f), Pair(0f, 0.45f), Pair(0f, -0.45f))
            for ((ox, oz) in offsets) {
                mesh.addCylinder(cx + ox, ceilingY - 0.55f, cz + oz, 0.074f, 0.025f, 8, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
                mesh.addCylinder(cx + ox, ceilingY - 0.53f, cz + oz, 0.036f, 0.045f, 8, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
                mesh.addCylinder(cx + ox, ceilingY - 0.485f, cz + oz, 0.024f, 0.055f, 8, 0.96f, 0.93f, 0.84f, TextureAtlasBuilder.TILE_WHITE_SOLID)
                mesh.addRoundedDome(cx + ox, ceilingY - 0.435f, cz + oz, 0.064f, 0.088f, 0.064f, 3, 8, 1f, 0.96f, 0.84f, TextureAtlasBuilder.TILE_LAMP_GLOW)
            }
        }

        fun addCeilingPendantLamp(cx: Float, ceilingY: Float, cz: Float) {
            // Canopy medallion embedded into ceiling + brass collar + rod + fluted shade + rim & glowing bulb
            mesh.addTaperedCylinder(cx, ceilingY - 0.042f, cz, 0.045f, 0.105f, 0.067f, 10, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
            mesh.addCylinder(cx, ceilingY - 0.37f, cz, 0.020f, 0.395f, 6, TINT_BRASS.first * 0.85f, TINT_BRASS.second * 0.85f, TINT_BRASS.third * 0.85f, TextureAtlasBuilder.TILE_METAL)
            mesh.addCylinder(cx, ceilingY - 0.34f, cz, 0.042f, 0.035f, 8, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
            mesh.addTaperedCylinder(cx, ceilingY - 0.44f, cz, 0.17f, 0.055f, 0.115f, 12, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
            mesh.addCylinder(cx, ceilingY - 0.448f, cz, 0.174f, 0.016f, 12, 0.28f, 0.22f, 0.16f, TextureAtlasBuilder.TILE_METAL)
            mesh.addRoundedDome(cx, ceilingY - 0.468f, cz, 0.088f, 0.102f, 0.088f, 3, 10, 1.0f, 0.94f, 0.78f, TextureAtlasBuilder.TILE_LAMP_GLOW)
        }

        fun addWallSconce(wx: Float, wy: Float, wz: Float, facing: String) {
            val dx = when (facing) {
                "EAST" -> 1f
                "WEST" -> -1f
                else -> 0f
            }
            val dz = when (facing) {
                "SOUTH" -> 1f
                "NORTH" -> -1f
                else -> 0f
            }
            // Stepped brass wall backplate embedded 1cm into wall face + scrolled bracket arm
            if (dx != 0f) {
                val x0 = minOf(wx - dx * 0.01f, wx + dx * 0.028f)
                val x1 = maxOf(wx - dx * 0.01f, wx + dx * 0.028f)
                addBox(x0, wy - 0.12f, wz - 0.075f, x1, wy + 0.12f, wz + 0.075f, TextureAtlasBuilder.TILE_METAL, TINT_BRASS, collide = false)
                val m0 = minOf(wx + dx * 0.024f, wx + dx * 0.042f)
                val m1 = maxOf(wx + dx * 0.024f, wx + dx * 0.042f)
                addBox(m0, wy - 0.075f, wz - 0.048f, m1, wy + 0.075f, wz + 0.048f, TextureAtlasBuilder.TILE_METAL, Triple(0.96f, 0.82f, 0.34f), collide = false)
                val armX0 = minOf(wx + dx * 0.036f, wx + dx * 0.145f)
                val armX1 = maxOf(wx + dx * 0.036f, wx + dx * 0.145f)
                addBox(armX0, wy - 0.016f, wz - 0.016f, armX1, wy + 0.016f, wz + 0.016f, TextureAtlasBuilder.TILE_METAL, TINT_BRASS, collide = false)
            } else {
                val z0 = minOf(wz - dz * 0.01f, wz + dz * 0.028f)
                val z1 = maxOf(wz - dz * 0.01f, wz + dz * 0.028f)
                addBox(wx - 0.075f, wy - 0.12f, z0, wx + 0.075f, wy + 0.12f, z1, TextureAtlasBuilder.TILE_METAL, TINT_BRASS, collide = false)
                val m0 = minOf(wz + dz * 0.024f, wz + dz * 0.042f)
                val m1 = maxOf(wz + dz * 0.024f, wz + dz * 0.042f)
                addBox(wx - 0.048f, wy - 0.075f, m0, wx + 0.048f, wy + 0.075f, m1, TextureAtlasBuilder.TILE_METAL, Triple(0.96f, 0.82f, 0.34f), collide = false)
                val armZ0 = minOf(wz + dz * 0.036f, wz + dz * 0.145f)
                val armZ1 = maxOf(wz + dz * 0.036f, wz + dz * 0.145f)
                addBox(wx - 0.016f, wy - 0.016f, armZ0, wx + 0.016f, wy + 0.016f, armZ1, TextureAtlasBuilder.TILE_METAL, TINT_BRASS, collide = false)
            }
            val bx = wx + dx * 0.14f
            val bz = wz + dz * 0.14f
            mesh.addTaperedCylinder(bx, wy - 0.03f, bz, 0.022f, 0.070f, 0.060f, 10, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
            mesh.addRoundedDome(bx, wy + 0.024f, bz, 0.076f, 0.102f, 0.076f, 3, 10, 1.0f, 0.94f, 0.78f, TextureAtlasBuilder.TILE_LAMP_GLOW)
        }

        fun addGrandfatherClock(cx: Float, floorY: Float, cz: Float, facing: String) {
            addBox(cx - 0.32f, floorY + 0.002f, cz - 0.28f, cx + 0.32f, floorY + 0.39f, cz + 0.28f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
            addBox(cx - 0.26f, floorY + 0.38f, cz - 0.24f, cx + 0.26f, floorY + 1.63f, cz + 0.24f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
            addBox(cx - 0.31f, floorY + 1.61f, cz - 0.27f, cx + 0.31f, floorY + 2.18f, cz + 0.27f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
            addBox(cx - 0.34f, floorY + 2.15f, cz - 0.30f, cx + 0.34f, floorY + 2.24f, cz + 0.30f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
            // Clock face + brass bezel + hands + brass pendulum rod & bob disc
            when (facing) {
                "EAST" -> {
                    addBox(cx + 0.255f, floorY + 0.72f, cz - 0.12f, cx + 0.28f, floorY + 1.46f, cz + 0.12f, TextureAtlasBuilder.TILE_WHITE_SOLID, Triple(0.18f, 0.15f, 0.12f), collide = false)
                    addBox(cx + 0.272f, floorY + 0.90f, cz - 0.014f, cx + 0.288f, floorY + 1.40f, cz + 0.014f, TextureAtlasBuilder.TILE_METAL, TINT_BRASS, collide = false)
                    addBox(cx + 0.274f, floorY + 0.80f, cz - 0.06f, cx + 0.302f, floorY + 0.92f, cz + 0.06f, TextureAtlasBuilder.TILE_METAL, TINT_BRASS, collide = false)
                    addBox(cx + 0.286f, floorY + 1.70f, cz - 0.18f, cx + 0.315f, floorY + 2.06f, cz + 0.18f, TextureAtlasBuilder.TILE_METAL, TINT_BRASS, collide = false)
                    addBox(cx + 0.296f, floorY + 1.73f, cz - 0.15f, cx + 0.324f, floorY + 2.03f, cz + 0.15f, TextureAtlasBuilder.TILE_WHITE_SOLID, TINT_PORCELAIN, collide = false)
                    addBox(cx + 0.320f, floorY + 1.87f, cz - 0.012f, cx + 0.334f, floorY + 1.98f, cz + 0.012f, TextureAtlasBuilder.TILE_METAL, Triple(0.12f, 0.12f, 0.14f), collide = false)
                    addBox(cx + 0.320f, floorY + 1.87f, cz, cx + 0.334f, floorY + 1.894f, cz + 0.09f, TextureAtlasBuilder.TILE_METAL, Triple(0.12f, 0.12f, 0.14f), collide = false)
                }
                "WEST" -> {
                    addBox(cx - 0.28f, floorY + 0.72f, cz - 0.12f, cx - 0.255f, floorY + 1.46f, cz + 0.12f, TextureAtlasBuilder.TILE_WHITE_SOLID, Triple(0.18f, 0.15f, 0.12f), collide = false)
                    addBox(cx - 0.288f, floorY + 0.90f, cz - 0.014f, cx - 0.272f, floorY + 1.40f, cz + 0.014f, TextureAtlasBuilder.TILE_METAL, TINT_BRASS, collide = false)
                    addBox(cx - 0.302f, floorY + 0.80f, cz - 0.06f, cx - 0.274f, floorY + 0.92f, cz + 0.06f, TextureAtlasBuilder.TILE_METAL, TINT_BRASS, collide = false)
                    addBox(cx - 0.315f, floorY + 1.70f, cz - 0.18f, cx - 0.286f, floorY + 2.06f, cz + 0.18f, TextureAtlasBuilder.TILE_METAL, TINT_BRASS, collide = false)
                    addBox(cx - 0.324f, floorY + 1.73f, cz - 0.15f, cx - 0.296f, floorY + 2.03f, cz + 0.15f, TextureAtlasBuilder.TILE_WHITE_SOLID, TINT_PORCELAIN, collide = false)
                    addBox(cx - 0.334f, floorY + 1.87f, cz - 0.012f, cx - 0.320f, floorY + 1.98f, cz + 0.012f, TextureAtlasBuilder.TILE_METAL, Triple(0.12f, 0.12f, 0.14f), collide = false)
                    addBox(cx - 0.334f, floorY + 1.87f, cz, cx - 0.320f, floorY + 1.894f, cz + 0.09f, TextureAtlasBuilder.TILE_METAL, Triple(0.12f, 0.12f, 0.14f), collide = false)
                }
                else -> {
                    addBox(cx - 0.12f, floorY + 0.72f, cz + 0.255f, cx + 0.12f, floorY + 1.46f, cz + 0.28f, TextureAtlasBuilder.TILE_WHITE_SOLID, Triple(0.18f, 0.15f, 0.12f), collide = false)
                    addBox(cx - 0.014f, floorY + 0.90f, cz + 0.272f, cx + 0.014f, floorY + 1.40f, cz + 0.288f, TextureAtlasBuilder.TILE_METAL, TINT_BRASS, collide = false)
                    addBox(cx - 0.06f, floorY + 0.80f, cz + 0.274f, cx + 0.06f, floorY + 0.92f, cz + 0.302f, TextureAtlasBuilder.TILE_METAL, TINT_BRASS, collide = false)
                    addBox(cx - 0.18f, floorY + 1.70f, cz + 0.286f, cx + 0.18f, floorY + 2.06f, cz + 0.315f, TextureAtlasBuilder.TILE_METAL, TINT_BRASS, collide = false)
                    addBox(cx - 0.15f, floorY + 1.73f, cz + 0.296f, cx + 0.15f, floorY + 2.03f, cz + 0.324f, TextureAtlasBuilder.TILE_WHITE_SOLID, TINT_PORCELAIN, collide = false)
                    addBox(cx - 0.012f, floorY + 1.87f, cz + 0.320f, cx + 0.012f, floorY + 1.98f, cz + 0.334f, TextureAtlasBuilder.TILE_METAL, Triple(0.12f, 0.12f, 0.14f), collide = false)
                    addBox(cx, floorY + 1.87f, cz + 0.320f, cx + 0.09f, floorY + 1.894f, cz + 0.334f, TextureAtlasBuilder.TILE_METAL, Triple(0.12f, 0.12f, 0.14f), collide = false)
                }
            }
            colliders.add(Aabb(cx - 0.34f, floorY, cz - 0.30f, cx + 0.34f, floorY + 2.24f, cz + 0.30f))
        }

        fun addTableWithChairs(cx: Float, floorY: Float, cz: Float, w: Float, d: Float, chairsCount: Int) {
            val topY = floorY + 0.76f
            mesh.addChamferedBox(cx - w * 0.5f, topY - 0.07f, cz - d * 0.5f, cx + w * 0.5f, topY, cz + d * 0.5f, bevel = 0.018f, r = TINT_OAK_WOOD.first, g = TINT_OAK_WOOD.second, b = TINT_OAK_WOOD.third, materialId = TextureAtlasBuilder.MAT_OAK_FURNITURE)
            colliders.add(Aabb(cx - w * 0.5f, topY - 0.07f, cz - d * 0.5f, cx + w * 0.5f, topY, cz + d * 0.5f))
            val lx = w * 0.5f - 0.10f
            val lz = d * 0.5f - 0.10f
            for (sx in listOf(-1f, 1f)) {
                for (sz in listOf(-1f, 1f)) {
                    mesh.addTaperedCylinder(cx + sx * lx, floorY, cz + sz * lz, 0.035f, 0.055f, 0.695f, 8, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
                }
            }

            if (chairsCount >= 2) {
                for (side in listOf(-1f, 1f)) {
                    val chX = cx + side * (w * 0.5f + 0.36f)
                    mesh.addChamferedBox(chX - 0.22f, floorY + 0.41f, cz - 0.22f, chX + 0.22f, floorY + 0.47f, cz + 0.22f, bevel = 0.014f, r = TINT_OAK_WOOD.first, g = TINT_OAK_WOOD.second, b = TINT_OAK_WOOD.third, materialId = TextureAtlasBuilder.MAT_OAK_FURNITURE)
                    mesh.addChamferedBox(chX - 0.18f, floorY + 0.464f, cz - 0.18f, chX + 0.18f, floorY + 0.506f, cz + 0.18f, bevel = 0.014f, r = TINT_SOFA_CRIMSON.first, g = TINT_SOFA_CRIMSON.second, b = TINT_SOFA_CRIMSON.third, materialId = TextureAtlasBuilder.TILE_FABRIC_SOFA)
                    for (fx in listOf(-0.16f, 0.16f)) {
                        for (fz in listOf(-0.16f, 0.16f)) {
                            mesh.addCylinder(chX + fx, floorY, cz + fz, 0.025f, 0.415f, 6, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
                        }
                    }
                    val backX = chX + side * 0.182f
                    addBox(backX - 0.035f, floorY + 0.464f, cz - 0.20f, backX + 0.035f, floorY + 0.98f, cz + 0.20f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_OAK_WOOD, collide = false)
                    colliders.add(Aabb(chX - 0.23f, floorY, cz - 0.23f, chX + 0.23f, floorY + 0.55f, cz + 0.23f))
                }
            }
            if (chairsCount >= 4) {
                for (side in listOf(-1f, 1f)) {
                    val chZ = cz + side * (d * 0.5f + 0.36f)
                    mesh.addChamferedBox(cx - 0.22f, floorY + 0.41f, chZ - 0.22f, cx + 0.22f, floorY + 0.47f, chZ + 0.22f, bevel = 0.014f, r = TINT_OAK_WOOD.first, g = TINT_OAK_WOOD.second, b = TINT_OAK_WOOD.third, materialId = TextureAtlasBuilder.MAT_OAK_FURNITURE)
                    mesh.addChamferedBox(cx - 0.18f, floorY + 0.464f, chZ - 0.18f, cx + 0.18f, floorY + 0.506f, chZ + 0.18f, bevel = 0.014f, r = TINT_SOFA_CRIMSON.first, g = TINT_SOFA_CRIMSON.second, b = TINT_SOFA_CRIMSON.third, materialId = TextureAtlasBuilder.TILE_FABRIC_SOFA)
                    for (fx in listOf(-0.16f, 0.16f)) {
                        for (fz in listOf(-0.16f, 0.16f)) {
                            mesh.addCylinder(cx + fx, floorY, chZ + fz, 0.025f, 0.415f, 6, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
                        }
                    }
                    val backZ = chZ + side * 0.182f
                    addBox(cx - 0.20f, floorY + 0.464f, backZ - 0.035f, cx + 0.20f, floorY + 0.98f, backZ + 0.035f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_OAK_WOOD, collide = false)
                    colliders.add(Aabb(cx - 0.23f, floorY, chZ - 0.23f, cx + 0.23f, floorY + 0.55f, chZ + 0.23f))
                }
            }
        }

        /**
         * Properly oriented multi-cushion Chesterfield Sofa with turned wood legs, oak/mahogany
         * base apron, separate seat cushions, rolled armrests, full backrest strictly opposite
         * [facing] ("NORTH", "SOUTH", "EAST", "WEST"), and throw pillows.
         */
        fun addSofa(
            cx: Float, floorY: Float, cz: Float,
            length: Float, depth: Float,
            facing: String,
            tint: Triple<Float, Float, Float>
        ) {
            val isEW = facing == "EAST" || facing == "WEST"
            val sx = if (isEW) depth else length
            val sz = if (isEW) length else depth
            val minX = cx - sx * 0.5f
            val maxX = cx + sx * 0.5f
            val minZ = cz - sz * 0.5f
            val maxZ = cz + sz * 0.5f

            // 4 turned mahogany bun feet + solid base frame apron
            for (lx in listOf(minX + 0.10f, maxX - 0.10f)) {
                for (lz in listOf(minZ + 0.10f, maxZ - 0.10f)) {
                    mesh.addTaperedCylinder(lx, floorY, lz, 0.035f, 0.052f, 0.11f, 8, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
                }
            }
            addBox(minX, floorY + 0.10f, minZ, maxX, floorY + 0.26f, maxZ, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
            addBox(minX + 0.02f, floorY + 0.256f, minZ + 0.02f, maxX - 0.02f, floorY + 0.40f, maxZ - 0.02f, TextureAtlasBuilder.TILE_FABRIC_SOFA, tint, collide = false)

            // Individual seat cushions + armrest bolsters + backrest on the back side ONLY
            val cushions = if (length >= 2.0f) 3 else if (length >= 1.35f) 2 else 1
            val armW = 0.18f
            val backT = 0.23f

            when (facing) {
                "WEST", "EAST" -> {
                    val backMinX = if (facing == "WEST") maxX - backT else minX
                    val backMaxX = if (facing == "WEST") maxX else minX + backT
                    val frontMinX = if (facing == "WEST") minX + 0.04f else minX + backT + 0.005f
                    val frontMaxX = if (facing == "WEST") maxX - backT - 0.005f else maxX - 0.04f
                    // Backrest + rounded top bolster (overlaps seat deck cleanly, inset 0.01f from ends)
                    addBox(backMinX, floorY + 0.39f, minZ + 0.01f, backMaxX, floorY + 0.90f, maxZ - 0.01f, TextureAtlasBuilder.TILE_FABRIC_SOFA, tint, collide = false)
                    mesh.addRoundedDome((backMinX + backMaxX) * 0.5f, floorY + 0.88f, cz, backT * 0.48f, 0.08f, sz * 0.48f, 3, 10, tint.first, tint.second, tint.third, TextureAtlasBuilder.TILE_FABRIC_SOFA)
                    // Left & Right rolled armrests (clear of backrest & recessed 4mm into deck)
                    val armStartX = if (facing == "WEST") minX else backMaxX + 0.004f
                    val armEndX = if (facing == "WEST") backMinX - 0.004f else maxX
                    addBox(armStartX, floorY + 0.264f, minZ, armEndX, floorY + 0.62f, minZ + armW, TextureAtlasBuilder.TILE_FABRIC_SOFA, tint, collide = false)
                    addBox(armStartX, floorY + 0.264f, maxZ - armW, armEndX, floorY + 0.62f, maxZ, TextureAtlasBuilder.TILE_FABRIC_SOFA, tint, collide = false)
                    mesh.addRoundedDome((armStartX + armEndX) * 0.5f, floorY + 0.60f, minZ + armW * 0.5f, (armEndX - armStartX) * 0.48f, 0.07f, armW * 0.5f, 3, 8, tint.first, tint.second, tint.third, TextureAtlasBuilder.TILE_FABRIC_SOFA)
                    mesh.addRoundedDome((armStartX + armEndX) * 0.5f, floorY + 0.60f, maxZ - armW * 0.5f, (armEndX - armStartX) * 0.48f, 0.07f, armW * 0.5f, 3, 8, tint.first, tint.second, tint.third, TextureAtlasBuilder.TILE_FABRIC_SOFA)
                    // Individual chamfered cushions
                    val usableZ = (sz - armW * 2f) / cushions
                    for (cIdx in 0 until cushions) {
                        val cz0 = minZ + armW + cIdx * usableZ + 0.015f
                        val cz1 = cz0 + usableZ - 0.03f
                        mesh.addChamferedBox(frontMinX, floorY + 0.395f, cz0, frontMaxX, floorY + 0.495f, cz1, bevel = 0.032f, r = tint.first, g = tint.second, b = tint.third, materialId = TextureAtlasBuilder.TILE_FABRIC_SOFA)
                    }
                    // Accent pillow
                    val px = if (facing == "WEST") backMinX - 0.14f else backMaxX + 0.14f
                    mesh.addRoundedDome(px, floorY + 0.48f, minZ + armW + 0.22f, 0.12f, 0.15f, 0.18f, 3, 10, TINT_PILLOW.first, TINT_PILLOW.second, TINT_PILLOW.third, TextureAtlasBuilder.TILE_FABRIC_SOFA)
                }
                else -> { // "NORTH" or "SOUTH"
                    val backMinZ = if (facing == "NORTH") maxZ - backT else minZ
                    val backMaxZ = if (facing == "NORTH") maxZ else minZ + backT
                    val frontMinZ = if (facing == "NORTH") minZ + 0.04f else minZ + backT + 0.005f
                    val frontMaxZ = if (facing == "NORTH") maxZ - backT - 0.005f else maxZ - 0.04f
                    // Backrest + rounded top bolster
                    addBox(minX + 0.01f, floorY + 0.39f, backMinZ, maxX - 0.01f, floorY + 0.90f, backMaxZ, TextureAtlasBuilder.TILE_FABRIC_SOFA, tint, collide = false)
                    mesh.addRoundedDome(cx, floorY + 0.88f, (backMinZ + backMaxZ) * 0.5f, sx * 0.48f, 0.08f, backT * 0.48f, 3, 10, tint.first, tint.second, tint.third, TextureAtlasBuilder.TILE_FABRIC_SOFA)
                    // Left & Right rolled armrests
                    val armStartZ = if (facing == "NORTH") minZ else backMaxZ + 0.004f
                    val armEndZ = if (facing == "NORTH") backMinZ - 0.004f else maxZ
                    addBox(minX, floorY + 0.264f, armStartZ, minX + armW, floorY + 0.62f, armEndZ, TextureAtlasBuilder.TILE_FABRIC_SOFA, tint, collide = false)
                    addBox(maxX - armW, floorY + 0.264f, armStartZ, maxX, floorY + 0.62f, armEndZ, TextureAtlasBuilder.TILE_FABRIC_SOFA, tint, collide = false)
                    mesh.addRoundedDome(minX + armW * 0.5f, floorY + 0.60f, (armStartZ + armEndZ) * 0.5f, armW * 0.5f, 0.07f, (armEndZ - armStartZ) * 0.48f, 3, 8, tint.first, tint.second, tint.third, TextureAtlasBuilder.TILE_FABRIC_SOFA)
                    mesh.addRoundedDome(maxX - armW * 0.5f, floorY + 0.60f, (armStartZ + armEndZ) * 0.5f, armW * 0.5f, 0.07f, (armEndZ - armStartZ) * 0.48f, 3, 8, tint.first, tint.second, tint.third, TextureAtlasBuilder.TILE_FABRIC_SOFA)
                    // Individual chamfered cushions
                    val usableX = (sx - armW * 2f) / cushions
                    for (cIdx in 0 until cushions) {
                        val cx0 = minX + armW + cIdx * usableX + 0.015f
                        val cx1 = cx0 + usableX - 0.03f
                        mesh.addChamferedBox(cx0, floorY + 0.395f, frontMinZ, cx1, floorY + 0.495f, frontMaxZ, bevel = 0.032f, r = tint.first, g = tint.second, b = tint.third, materialId = TextureAtlasBuilder.TILE_FABRIC_SOFA)
                    }
                    val pz = if (facing == "NORTH") backMinZ - 0.14f else backMaxZ + 0.14f
                    mesh.addRoundedDome(minX + armW + 0.22f, floorY + 0.48f, pz, 0.18f, 0.15f, 0.12f, 3, 10, TINT_PILLOW.first, TINT_PILLOW.second, TINT_PILLOW.third, TextureAtlasBuilder.TILE_FABRIC_SOFA)
                }
            }
            colliders.add(Aabb(minX, floorY, minZ, maxX, floorY + 0.92f, maxZ))
        }

        // =========================================================================
        // 1. FLOORS & ALIGNED STAIRWELL OPENINGS
        // =========================================================================
        // Basement (X -6..6, Z -9..2.2, Y = -3.0)
        addFloorSlab(-6.2f, 6.2f, -9.1f, 2.3f, -3.0f, 0.25f, TextureAtlasBuilder.TILE_BASEMENT_STONE)

        // Ground Floor (Y = 0.0) leaving Basement Stairwell at X 1.20..2.88, Z -6.05..-0.95
        addFloorSlab(-11.6f, 1.20f, -9.1f, 9.6f, 0.0f, 0.22f, TextureAtlasBuilder.TILE_OAK_FLOOR)
        addFloorSlab(2.88f, 11.6f, -9.1f, 1.2f, 0.0f, 0.22f, TextureAtlasBuilder.TILE_OAK_FLOOR)
        addFloorSlab(2.88f, 11.6f, 1.2f, 9.6f, 0.0f, 0.22f, TextureAtlasBuilder.TILE_KITCHEN)
        addFloorSlab(1.20f, 2.88f, -0.95f, 9.6f, 0.0f, 0.22f, TextureAtlasBuilder.TILE_OAK_FLOOR)
        addFloorSlab(1.20f, 2.88f, -9.1f, -6.05f, 0.0f, 0.22f, TextureAtlasBuilder.TILE_OAK_FLOOR)
        // Washroom Dark Warm Slate Floor Tile (Zero blue!)
        addBox(-11.37f, 0.002f, -8.87f, -3.325f, 0.014f, 1.075f, TextureAtlasBuilder.MAT_WASHROOM_SLATE, TINT_WHITE, collide = false)

        // Front Porch outside Front Door
        addFloorSlab(-4.2f, 4.2f, 9.622f, 13.8f, 0.0f, 0.22f, TextureAtlasBuilder.TILE_BASEMENT_STONE)

        // Second Floor (Y = 3.0) leaving Foyer Stairwell at X -2.84..-1.16, Z -1.60..3.00
        addFloorSlab(-11.6f, -2.84f, -9.1f, 9.6f, 3.0f, 0.22f, TextureAtlasBuilder.TILE_OAK_FLOOR)
        addFloorSlab(-1.16f, 11.6f, -9.1f, 9.6f, 3.0f, 0.22f, TextureAtlasBuilder.TILE_OAK_FLOOR)
        addFloorSlab(-2.84f, -1.16f, 3.00f, 9.6f, 3.0f, 0.22f, TextureAtlasBuilder.TILE_OAK_FLOOR)
        addFloorSlab(-2.84f, -1.16f, -9.1f, -1.60f, 3.0f, 0.22f, TextureAtlasBuilder.TILE_OAK_FLOOR)

        // Upper South Balcony above Front Porch (X -3.2..3.2, Z 9.62..12.6, Y = 3.0)
        addFloorSlab(-3.2f, 3.2f, 9.622f, 12.6f, 3.0f, 0.22f, TextureAtlasBuilder.TILE_BASEMENT_STONE)
        addBox(-3.2f, 3.92f, 12.42f, 3.2f, 4.04f, 12.60f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = true)
        for (bx in listOf(-3.0f, -2.0f, -1.0f, 0.0f, 1.0f, 2.0f, 3.0f)) {
            mesh.addCylinder(bx, 3.0f, 12.5f, 0.05f, 0.94f, 8, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
            colliders.add(Aabb(bx - 0.05f, 3.0f, 12.45f, bx + 0.05f, 3.92f, 12.55f))
        }
        // Continuous barrier blocks player/AI walking through balcony gaps while projectiles & LOS pass cleanly
        characterBarriers.add(Aabb(-3.2f, 3.0f, 12.40f, 3.2f, 4.05f, 12.62f))
        addBox(-3.2f, 3.002f, 9.625f, -3.02f, 4.02f, 12.416f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = true)
        addBox(3.02f, 3.002f, 9.625f, 3.2f, 4.02f, 12.416f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = true)

        // Ceiling (Y = 6.0)
        addFloorSlab(-11.6f, 11.6f, -9.1f, 9.6f, 6.25f, 0.22f, TextureAtlasBuilder.TILE_CEILING)

        // =========================================================================
        // 2. CLIMBABLE STAIRCASES & 3-SIDED OPEN BALUSTER GUARDRAILS
        // =========================================================================
        for (i in 0 until 15) {
            val z0 = 3.0f - (i.toFloat() / 15f) * 4.6f
            val z1 = 3.0f - ((i + 1).toFloat() / 15f) * 4.6f
            val yTop = ((i + 0.5f) / 15f) * 3.0f
            val yBottom = maxOf(0.0f, ((i - 1.2f) / 15f) * 3.0f)
            addBox(-2.82f, yBottom, z1, -1.18f, yTop - 0.04f, z0, TextureAtlasBuilder.TILE_WALLPAPER, TINT_WARM_WOOD, collide = false)
            mesh.addChamferedBox(-2.84f, yTop - 0.044f, z1 - 0.025f, -1.16f, yTop + 0.004f, z0 + 0.012f, bevel = 0.015f, r = TINT_DARK_WOOD.first, g = TINT_DARK_WOOD.second, b = TINT_DARK_WOOD.third, materialId = TextureAtlasBuilder.TILE_MAHOGANY)
        }
        stairs.add(
            StairRamp(
                minX = -2.88f, maxX = -1.12f,
                zSouth = 3.0f, yAtSouth = 0.0f,
                zNorth = -1.6f, yAtNorth = 3.0f,
                containMinZ = -1.85f, containMaxZ = 3.25f
            )
        )
        addBox(-2.98f, 0.002f, -1.62f, -2.842f, 2.775f, 2.96f, TextureAtlasBuilder.TILE_WALLPAPER, TINT_WALL, collide = true, blocksLos = true)
        addBox(-1.158f, 0.002f, -1.62f, -1.02f, 2.775f, 2.96f, TextureAtlasBuilder.TILE_WALLPAPER, TINT_WALL, collide = true, blocksLos = true)
        addBox(-2.838f, 0.002f, -1.62f, -1.162f, 1.82f, -1.38f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = true, blocksLos = true)

        // 2nd Floor Foyer stairwell top handrails (physical colliders) & individual baluster posts
        addBox(-1.18f, 3.88f, -1.62f, -1.04f, 3.98f, 2.976f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = true)
        addBox(-2.96f, 3.88f, -1.62f, -2.82f, 3.98f, 2.976f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = true)
        addBox(-2.96f, 3.88f, 2.98f, -1.04f, 3.98f, 3.12f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = true)
        for (bz in listOf(-1.5f, -0.4f, 0.7f, 1.8f, 3.0f)) {
            mesh.addCylinder(-1.11f, 3.0f, bz, 0.045f, 0.90f, 8, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
            colliders.add(Aabb(-1.155f, 3.0f, bz - 0.045f, -1.065f, 3.88f, bz + 0.045f))
            mesh.addCylinder(-2.89f, 3.0f, bz, 0.045f, 0.90f, 8, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
            colliders.add(Aabb(-2.935f, 3.0f, bz - 0.045f, -2.845f, 3.88f, bz + 0.045f))
        }
        mesh.addCylinder(-2.0f, 3.0f, 3.05f, 0.045f, 0.90f, 8, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        colliders.add(Aabb(-2.045f, 3.0f, 3.005f, -1.955f, 3.88f, 3.095f))
        // Character-only guardrail barriers: keeps players/AI from walking through gaps while allowing throws & sightlines
        characterBarriers.add(Aabb(-1.18f, 3.0f, -1.62f, -1.04f, 4.02f, 3.12f))
        characterBarriers.add(Aabb(-2.96f, 3.0f, -1.62f, -2.82f, 4.02f, 3.12f))
        characterBarriers.add(Aabb(-2.96f, 3.0f, 2.98f, -1.04f, 4.02f, 3.12f))

        for (i in 0 until 15) {
            val z0 = -0.95f - (i.toFloat() / 15f) * 5.1f
            val z1 = -0.95f - ((i + 1).toFloat() / 15f) * 5.1f
            val yTop = -((i + 0.5f) / 15f) * 3.0f
            val yBottom = maxOf(-3.0f, -((i + 2.4f) / 15f) * 3.0f)
            mesh.addChamferedBox(1.22f, yBottom, z1, 2.86f, yTop, z0, bevel = 0.014f, r = 0.88f, g = 0.88f, b = 0.90f, materialId = TextureAtlasBuilder.TILE_BASEMENT_STONE)
        }
        stairs.add(
            StairRamp(
                minX = 1.16f, maxX = 2.92f,
                zSouth = -0.95f, yAtSouth = 0.0f,
                zNorth = -6.05f, yAtNorth = -3.0f,
                containMinZ = -6.30f, containMaxZ = -0.72f
            )
        )
        // Ground Floor Basement stairwell open balustrade (top handrails + balusters; open gaps let throws & LOS pass)
        addBox(1.04f, 0.88f, -6.036f, 1.18f, 0.98f, -1.024f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = true)
        addBox(2.90f, 0.88f, -6.036f, 3.04f, 0.98f, -1.024f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = true)
        addBox(1.04f, 0.88f, -6.18f, 3.04f, 0.98f, -6.04f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = true)
        for (bz in listOf(-5.9f, -4.9f, -3.9f, -2.9f, -1.9f, -1.1f)) {
            mesh.addCylinder(1.11f, 0.002f, bz, 0.045f, 0.88f, 8, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
            colliders.add(Aabb(1.065f, 0.002f, bz - 0.045f, 1.155f, 0.88f, bz + 0.045f))
            mesh.addCylinder(2.97f, 0.002f, bz, 0.045f, 0.88f, 8, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
            colliders.add(Aabb(2.925f, 0.002f, bz - 0.045f, 3.015f, 0.88f, bz + 0.045f))
        }
        mesh.addCylinder(2.04f, 0.002f, -6.11f, 0.045f, 0.88f, 8, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        colliders.add(Aabb(1.995f, 0.002f, -6.155f, 2.085f, 0.88f, -6.065f))
        characterBarriers.add(Aabb(1.04f, 0.0f, -6.04f, 1.18f, 1.02f, -1.02f))
        characterBarriers.add(Aabb(2.90f, 0.0f, -6.04f, 3.04f, 1.02f, -1.02f))
        characterBarriers.add(Aabb(1.04f, 0.0f, -6.18f, 3.04f, 1.02f, -6.04f))
        addBox(1.06f, -2.998f, -6.02f, 1.198f, -0.225f, -1.024f, TextureAtlasBuilder.TILE_BASEMENT_STONE, TINT_WHITE, collide = true, blocksLos = true)
        addBox(2.882f, -2.998f, -6.02f, 3.02f, -0.225f, -1.024f, TextureAtlasBuilder.TILE_BASEMENT_STONE, TINT_WHITE, collide = true, blocksLos = true)

        // =========================================================================
        // 3. BASEMENT WALLS & CELLAR PROPS (Y = -3.0 .. -0.20)
        // =========================================================================
        addWallX(-6.12f, 6.12f, -9.0f, -3.0f, -0.20f, TextureAtlasBuilder.TILE_BASEMENT_STONE)
        addWallX(-6.12f, 6.12f, 2.0f, -3.0f, -0.20f, TextureAtlasBuilder.TILE_BASEMENT_STONE)
        // Crouch-only tunnel portal cut into Basement West wall (1.28m tall -> must crouch to pass!)
        addWallZ(-6.0f, -9.0f, 2.0f, -3.0f, -0.20f, TextureAtlasBuilder.TILE_BASEMENT_STONE, doorMinZ = -6.45f, doorMaxZ = -5.35f, doorTopY = -1.72f)
        addWallZ(6.0f, -9.0f, 2.0f, -3.0f, -0.20f, TextureAtlasBuilder.TILE_BASEMENT_STONE)

        // Cylindrical Boiler / Furnace + Overhead Copper Steam Pipes + Gauge
        mesh.addCylinder(-4.9f, -3.0f, -7.8f, 0.72f, 2.0f, 12, 0.28f, 0.30f, 0.34f, TextureAtlasBuilder.TILE_METAL)
        mesh.addCylinder(-4.9f, -1.0f, -7.8f, 0.18f, 0.78f, 10, 0.72f, 0.44f, 0.24f, TextureAtlasBuilder.TILE_METAL)
        mesh.addCylinder(-4.9f, -2.0f, -7.06f, 0.10f, 0.04f, 10, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
        addBox(-4.9f, -0.58f, -7.90f, 1.0f, -0.44f, -7.70f, TextureAtlasBuilder.TILE_METAL, Triple(0.68f, 0.42f, 0.24f), collide = false)
        val boilerBox = Aabb(-5.65f, -3.0f, -8.55f, -4.15f, -0.9f, -7.05f)
        colliders.add(boilerBox)
        losBlockers.add(boilerBox)

        // Basement Storage Rack (North Wall) + Barrels + Crates + Workbench + Deep Bench Drawer
        addBox(-3.6f, -2.996f, -8.85f, -0.8f, -2.92f, -8.15f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_DARK_WOOD, collide = false)
        addBox(-3.6f, -2.15f, -8.85f, -0.8f, -2.07f, -8.15f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_DARK_WOOD, collide = false)
        addBox(-3.6f, -1.35f, -8.85f, -0.8f, -1.27f, -8.15f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_DARK_WOOD, collide = false)
        for (px in listOf(-3.55f, -2.2f, -0.85f)) {
            addBox(px - 0.04f, -2.998f, -8.835f, px + 0.04f, -1.24f, -8.165f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        }
        addBox(-3.3f, -2.074f, -8.72f, -2.5f, -1.55f, -8.25f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_OAK_WOOD, collide = false)
        addBox(-1.9f, -1.274f, -8.70f, -1.1f, -0.78f, -8.28f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_WARM_WOOD, collide = false)
        colliders.add(Aabb(-3.65f, -3.0f, -8.90f, -0.75f, -1.20f, -8.10f))

        // Wine / Cider Barrels (North-East & West Cellar)
        mesh.addTaperedCylinder(5.20f, -3.0f, -7.85f, 0.42f, 0.38f, 1.05f, 12, 0.65f, 0.44f, 0.28f, TextureAtlasBuilder.MAT_OAK_FURNITURE)
        mesh.addCylinder(5.20f, -2.75f, -7.85f, 0.43f, 0.05f, 12, 0.22f, 0.24f, 0.28f, TextureAtlasBuilder.TILE_METAL)
        mesh.addCylinder(5.20f, -2.18f, -7.85f, 0.40f, 0.05f, 12, 0.22f, 0.24f, 0.28f, TextureAtlasBuilder.TILE_METAL)
        colliders.add(Aabb(4.72f, -3.0f, -8.35f, 5.68f, -1.9f, -7.35f))

        addBox(4.3f, -2.998f, -5.2f, 5.7f, -1.8f, -3.6f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_WARM_WOOD)
        addBox(4.5f, -2.998f, -2.6f, 5.7f, -2.1f, -1.4f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_OAK_WOOD)
        addBox(4.47f, -2.62f, -2.62f, 5.73f, -2.56f, -1.38f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        addHollowCabinetUnit(-5.7f, -3.0f, -4.2f, -4.5f, -2.12f, -1.6f, openFace = "EAST", bodyTile = TextureAtlasBuilder.MAT_OAK_FURNITURE, bodyTint = TINT_OAK_WOOD, midShelfY = -2.52f)
        // Recessed deep drawer (seated inside fitted cellar bench bay with dividers & runners!)
        val basementBenchDrawer = DrawerEntity("drawer_basement_bench", "Cellar Bench Drawer", Vec3(-4.82f, -2.38f, -2.9f), 0.64f, 0.20f, 0.96f, Vec3(1f, 0f, 0f), maxSlide = 0.40f)
        drawers.add(basementBenchDrawer)
        addDrawerBaySupport(basementBenchDrawer, -5.7f, -3.0f, -4.2f, -4.5f, -2.12f, -1.6f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_DARK_WOOD, TINT_OAK_WOOD)
        addCeilingPendantLamp(-1.50f, -0.22f, -2.50f)
        addCeilingPendantLamp(3.80f, -0.22f, -4.80f)
        addWallSconce(-2.50f, -0.82f, 1.88f, "NORTH")
        addWallSconce(2.882f, -0.58f, -4.10f, "WEST")

        val breakerBoxBox = Aabb(-3.08f, -2.12f, 1.56f, -1.92f, -1.06f, 1.94f)

        addBox(-5.85f, -2.998f, 0.2f, -4.85f, -0.95f, 1.65f, TextureAtlasBuilder.TILE_METAL, blocksLos = true)
        hideSpots.add(
            HideSpotEntity(
                id = "hide_basement_locker",
                label = "Hide in Cellar Locker",
                type = HideSpotType.WARDROBE,
                interactBox = Aabb(-5.9f, -3.0f, 0.15f, -4.75f, -0.9f, 1.7f),
                hideCameraPos = Vec3(-5.3f, -1.55f, 0.92f),
                hideLookYawDeg = 270f,
                exitPos = Vec3(-4.15f, -3.0f, 0.92f)
            )
        )

        // =========================================================================
        // 4. GROUND FLOOR WALLS (Y = 0.0 .. 2.88) — SPLIT-FACE EXTERIOR BRICK + INTERIOR WALLS
        // =========================================================================
        val tintExtBrick = Triple(0.76f, 0.72f, 0.70f)
        val tintExtShingle = Triple(0.62f, 0.58f, 0.60f)
        addWallX(
            -11.62f, 11.62f, -9.0f, 0.0f, 2.88f, TextureAtlasBuilder.TILE_WALLPAPER,
            doorMinX = -0.75f, doorMaxX = 0.75f,
            northTile = TextureAtlasBuilder.TILE_FIREPLACE_BRICK, northTint = tintExtBrick,
            southTile = TextureAtlasBuilder.TILE_WALLPAPER, southTint = TINT_WALL
        )
        addWallX(
            -11.62f, 11.62f, 9.5f, 0.0f, 2.88f, TextureAtlasBuilder.TILE_WALLPAPER,
            doorMinX = -0.75f, doorMaxX = 0.75f,
            northTile = TextureAtlasBuilder.TILE_WALLPAPER, northTint = TINT_WALL,
            southTile = TextureAtlasBuilder.TILE_FIREPLACE_BRICK, southTint = tintExtBrick
        )
        addWallZ(
            -11.5f, -9.0f, 9.5f, 0.0f, 2.88f, TextureAtlasBuilder.TILE_WALLPAPER,
            westTile = TextureAtlasBuilder.TILE_FIREPLACE_BRICK, westTint = tintExtBrick,
            eastTile = TextureAtlasBuilder.TILE_WALLPAPER, eastTint = TINT_WALL
        )
        addWallZ(
            11.5f, -9.0f, 9.5f, 0.0f, 2.88f, TextureAtlasBuilder.TILE_WALLPAPER,
            westTile = TextureAtlasBuilder.TILE_WALLPAPER, westTint = TINT_WALL,
            eastTile = TextureAtlasBuilder.TILE_FIREPLACE_BRICK, eastTint = tintExtBrick
        )

        // Living Room East wall
        addWallZ(-3.2f, 1.2f, 9.5f, 0.0f, 2.88f, TextureAtlasBuilder.TILE_WALLPAPER, doorMinZ = 4.6f, doorMaxZ = 6.1f)
        // Washroom East partition: West side (Washroom) = Warm Cream Marble; East side (Hallway) = Manor Wallpaper!
        addWallZ(
            xCenter = -3.2f, minZ = -9.0f, maxZ = 1.2f, bottomY = 0.0f, topY = 2.88f,
            tile = TextureAtlasBuilder.TILE_WALLPAPER, doorMinZ = -4.2f, doorMaxZ = -2.7f,
            westTile = TextureAtlasBuilder.TILE_BATHROOM, westTint = TINT_MARBLE_IVORY,
            eastTile = TextureAtlasBuilder.TILE_WALLPAPER, eastTint = TINT_WALL
        )
        // Washroom South partition: North side (Washroom) = Warm Cream Marble; South side (Living Room) = Manor Wallpaper!
        addWallX(
            minX = -11.379f, maxX = -3.08f, zCenter = 1.2f, bottomY = 0.0f, topY = 2.88f,
            tile = TextureAtlasBuilder.TILE_WALLPAPER,
            northTile = TextureAtlasBuilder.TILE_BATHROOM, northTint = TINT_MARBLE_IVORY,
            southTile = TextureAtlasBuilder.TILE_WALLPAPER, southTint = TINT_WALL
        )
        // Washroom interior West & North Cream Marble wall cladding (so ALL 4 bathroom walls are Cream Marble!)
        addBox(-11.378f, 0.008f, -8.875f, -11.335f, 2.86f, 1.078f, TextureAtlasBuilder.TILE_BATHROOM, TINT_MARBLE_IVORY, collide = false)
        addBox(-11.334f, 0.008f, -8.878f, -3.321f, 2.86f, -8.835f, TextureAtlasBuilder.TILE_BATHROOM, TINT_MARBLE_IVORY, collide = false)

        // Kitchen & Study partitions
        addWallZ(3.2f, 1.2f, 9.5f, 0.0f, 2.88f, TextureAtlasBuilder.TILE_WALLPAPER, doorMinZ = 4.6f, doorMaxZ = 6.1f)
        addWallZ(3.2f, -9.0f, 1.2f, 0.0f, 2.88f, TextureAtlasBuilder.TILE_WALLPAPER)
        addWallX(3.08f, 11.379f, 1.2f, 0.0f, 2.88f, TextureAtlasBuilder.TILE_WALLPAPER, doorMinX = 6.3f, doorMaxX = 7.8f)

        // Basement Doorway matches Staircase clear width (1.22..2.86)
        addWallX(1.04f, 3.079f, -0.9f, 0.0f, 2.88f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, doorMinX = 1.22f, doorMaxX = 2.86f)

        // Dark Walnut Wainscoting Trim around Ground Floor Foyer & Living Room
        addWainscotingZ(-3.08f, 6.2f, 9.38f, 0.0f, 1f)
        addWainscotingZ(3.08f, 6.2f, 9.38f, 0.0f, -1f)
        addWainscotingZ(-3.08f, -2.6f, 4.5f, 0.0f, 1f)

        // Chamfered floor transition thresholds across Ground Floor doorways (Oak <-> Stone / Tile / Slate / Gravel)
        mesh.addThreshold(-0.75f, 0.75f, 9.36f, 9.64f, 0.0f, materialId = TextureAtlasBuilder.TILE_BASEMENT_STONE, r = 0.86f, g = 0.85f, b = 0.82f)
        mesh.addThreshold(-0.75f, 0.75f, -9.14f, -8.86f, 0.0f, materialId = TextureAtlasBuilder.TILE_BASEMENT_STONE, r = 0.82f, g = 0.80f, b = 0.76f)
        mesh.addThreshold(-3.34f, -3.06f, 4.6f, 6.1f, 0.0f)
        mesh.addThreshold(3.06f, 3.34f, 4.6f, 6.1f, 0.0f)
        mesh.addThreshold(-3.34f, -3.06f, -4.2f, -2.7f, 0.0f)
        mesh.addThreshold(6.3f, 7.8f, 1.06f, 1.34f, 0.0f)
        mesh.addThreshold(1.22f, 2.86f, -1.04f, -0.76f, 0.0f)

        // =========================================================================
        // 5. GROUND FLOOR FURNISHINGS & GALLERY PAINTINGS
        // =========================================================================
        // --- MAIN FOYER ---
        addRug(-1.1f, 0.0f, 4.0f, 1.1f, 9.2f)
        addChandelier(0.0f, 2.78f, 5.7f)
        addCeilingPendantLamp(0.0f, 2.78f, -4.80f)
        addWallSconce(-1.158f, 2.40f, 0.70f, "WEST")
        addHollowCabinetUnit(1.8f, 0.0f, 7.6f, 2.9f, 0.82f, 9.1f, openFace = "WEST", midShelfY = 0.40f)
        cabinets.add(DoorEntity("cab_foyer_console", "Foyer Console Cabinet", Vec3(1.80f, 0.05f, 7.68f), 1.34f, 0.70f, 0.05f, -90f, -198f, woodColor = TINT_WARM_WOOD))
        addPottedPlant(2.55f, 0.0f, 6.85f, scale = 0.95f)
        // Coat & umbrella stand near Front Door West side
        mesh.addCylinder(-2.65f, 0.0f, 8.65f, 0.20f, 0.05f, 10, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addCylinder(-2.65f, 0.05f, 8.65f, 0.04f, 1.72f, 8, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        addBox(-2.82f, 1.66f, 8.62f, -2.48f, 1.72f, 8.68f, TextureAtlasBuilder.TILE_METAL, TINT_BRASS, collide = false)
        addBox(-2.68f, 1.664f, 8.48f, -2.62f, 1.716f, 8.82f, TextureAtlasBuilder.TILE_METAL, TINT_BRASS, collide = false)
        colliders.add(Aabb(-2.90f, 0.0f, 8.40f, -2.40f, 1.75f, 8.90f))
        // MONA LISA (363x550 -> 0.79m x 1.20m) mounted on Foyer East Wall facing West!
        addFramedPainting(3.08f, 1.68f, 2.95f, artWidth = 0.79f, artHeight = 1.20f, facing = "WEST", paintingMatId = TextureAtlasBuilder.MAT_PAINTING_MONA)

        // --- BIG LIVING ROOM (X -11.5..-3.2, Z 1.2..9.5) ---
        addRug(-9.8f, 0.0f, 3.6f, -5.8f, 7.2f)
        addCeilingPendantLamp(-7.20f, 2.78f, 5.10f)
        // Brick Fireplace + Stepped Oak Mantlepiece + Hearth Apron + Fire Irons + Logs & Embers
        addBox(-11.378f, 0.002f, 3.6f, -10.35f, 2.85f, 6.6f, TextureAtlasBuilder.TILE_FIREPLACE_BRICK)
        addBox(-10.348f, 0.003f, 3.55f, -9.96f, 0.092f, 6.65f, TextureAtlasBuilder.TILE_BASEMENT_STONE, TINT_WHITE, collide = false)
        addBox(-10.348f, 1.18f, 3.48f, -10.08f, 1.28f, 6.72f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        addBox(-10.348f, 1.10f, 3.55f, -10.22f, 1.184f, 6.65f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        addBox(-10.345f, 0.094f, 4.3f, -10.22f, 0.72f, 5.9f, TextureAtlasBuilder.TILE_LAMP_GLOW, Triple(1.0f, 0.45f, 0.12f), collide = false)
        mesh.addOrientedBox(-10.18f, 0.16f, 5.10f, 0.065f, 0.055f, 0.42f, pitchDeg = 14f, r = 0.30f, g = 0.18f, b = 0.12f, materialId = TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addOrientedBox(-10.16f, 0.20f, 5.16f, 0.055f, 0.050f, 0.38f, pitchDeg = -18f, r = 0.36f, g = 0.21f, b = 0.13f, materialId = TextureAtlasBuilder.TILE_MAHOGANY)
        addBox(-10.26f, 0.11f, 4.40f, -10.04f, 0.145f, 5.80f, TextureAtlasBuilder.TILE_METAL, Triple(0.16f, 0.17f, 0.20f), collide = false)
        for (gz in listOf(4.52f, 4.82f, 5.10f, 5.38f, 5.68f)) {
            addBox(-10.06f, 0.14f, gz - 0.015f, -10.02f, 0.28f, gz + 0.015f, TextureAtlasBuilder.TILE_METAL, Triple(0.16f, 0.17f, 0.20f), collide = false)
        }
        mesh.addCylinder(-10.08f, 0.09f, 3.74f, 0.07f, 0.03f, 8, 0.18f, 0.19f, 0.22f, TextureAtlasBuilder.TILE_METAL)
        mesh.addCylinder(-10.08f, 0.12f, 3.74f, 0.014f, 0.72f, 6, 0.18f, 0.19f, 0.22f, TextureAtlasBuilder.TILE_METAL)
        // CREATION OF ADAM (662x302 -> 2.08m x 0.95m) mounted above Fireplace Mantle facing East!
        addFramedPainting(-10.35f, 1.94f, 5.10f, artWidth = 2.08f, artHeight = 0.95f, facing = "EAST", paintingMatId = TextureAtlasBuilder.MAT_PAINTING_ADAM)

        // Properly oriented Chesterfield sofas & armchair facing the hearth & coffee table!
        addSofa(cx = -7.00f, floorY = 0.0f, cz = 5.10f, length = 2.55f, depth = 0.94f, facing = "WEST", tint = TINT_SOFA_CRIMSON)
        addSofa(cx = -8.65f, floorY = 0.0f, cz = 7.45f, length = 1.78f, depth = 0.90f, facing = "NORTH", tint = TINT_SOFA_CRIMSON)
        addSofa(cx = -6.85f, floorY = 0.0f, cz = 1.95f, length = 1.04f, depth = 0.88f, facing = "SOUTH", tint = TINT_SOFA_EMERALD)

        // Rectangular Oak Coffee Table with chamfered top + lower slatted apron + Carved Chessboard Tray
        mesh.addChamferedBox(-9.15f, 0.40f, 4.38f, -8.25f, 0.46f, 5.82f, bevel = 0.016f, r = TINT_OAK_WOOD.first, g = TINT_OAK_WOOD.second, b = TINT_OAK_WOOD.third, materialId = TextureAtlasBuilder.MAT_OAK_FURNITURE)
        addBox(-9.12f, 0.35f, 4.42f, -8.28f, 0.404f, 5.78f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        for (lx in listOf(-9.05f, -8.35f)) {
            for (lz in listOf(4.48f, 5.72f)) {
                mesh.addTaperedCylinder(lx, 0.0f, lz, 0.03f, 0.045f, 0.36f, 8, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
            }
        }
        colliders.add(Aabb(-9.15f, 0.0f, 4.38f, -8.25f, 0.48f, 5.82f))
        addBox(-8.94f, 0.456f, 4.62f, -8.48f, 0.495f, 5.08f, TextureAtlasBuilder.TILE_KITCHEN, TINT_OAK_WOOD, collide = false)

        // Living Room Media Credenza + Openable Paneled Doors + Sculpted Retro CRT TV & Rabbit-Ear Antennas
        addHollowCabinetUnit(-4.6f, 0.0f, 7.5f, -3.4f, 0.72f, 9.2f, openFace = "WEST", bodyTint = TINT_DARK_WOOD, midShelfY = 0.36f)
        cabinets.add(DoorEntity("cab_living_1", "Living Credenza Door L", Vec3(-4.60f, 0.05f, 7.56f), 0.78f, 0.62f, 0.045f, -90f, -195f, woodColor = TINT_DARK_WOOD))
        cabinets.add(DoorEntity("cab_living_2", "Living Credenza Door R", Vec3(-4.60f, 0.05f, 9.14f), 0.78f, 0.62f, 0.045f, 90f, 195f, woodColor = TINT_DARK_WOOD))
        // Retro TV cabinet with beveled walnut casing, recessed glass cathode tube, rotary dials, speaker grille & rabbit ears
        addBox(-4.35f, 0.722f, 8.05f, -3.62f, 1.335f, 8.95f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        addBox(-4.38f, 1.29f, 8.02f, -3.60f, 1.35f, 8.98f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_WARM_WOOD, collide = false)
        addBox(-4.37f, 0.77f, 8.10f, -4.345f, 1.25f, 8.70f, TextureAtlasBuilder.TILE_METAL, Triple(0.12f, 0.14f, 0.16f), collide = false)
        addBox(-4.365f, 0.80f, 8.73f, -4.345f, 0.98f, 8.91f, TextureAtlasBuilder.TILE_METAL, Triple(0.32f, 0.28f, 0.22f), collide = false)
        mesh.addCylinder(-4.375f, 1.07f, 8.82f, 0.042f, 0.025f, 10, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
        mesh.addCylinder(-4.375f, 1.18f, 8.82f, 0.036f, 0.025f, 10, TINT_CHROME.first, TINT_CHROME.second, TINT_CHROME.third, TextureAtlasBuilder.TILE_METAL)
        mesh.addCylinder(-3.98f, 1.34f, 8.50f, 0.07f, 0.03f, 8, 0.18f, 0.18f, 0.20f, TextureAtlasBuilder.TILE_METAL)
        mesh.addTaperedCylinder(-3.98f, 1.36f, 8.34f, 0.012f, 0.006f, 0.36f, 6, TINT_CHROME.first, TINT_CHROME.second, TINT_CHROME.third, TextureAtlasBuilder.TILE_METAL)
        mesh.addTaperedCylinder(-3.98f, 1.36f, 8.66f, 0.012f, 0.006f, 0.36f, 6, TINT_CHROME.first, TINT_CHROME.second, TINT_CHROME.third, TextureAtlasBuilder.TILE_METAL)
        addGrandfatherClock(-10.90f, 0.0f, 1.85f, facing = "EAST")
        addPottedPlant(-3.8f, 0.0f, 1.9f, scale = 0.95f)

        // Living Room Wardrobe (Hideable, blocks LOS)
        addBox(-11.3f, 0.002f, 7.4f, -10.2f, 2.15f, 9.1f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_WARM_WOOD, blocksLos = true)
        addBox(-11.34f, 2.12f, 7.36f, -10.16f, 2.24f, 9.14f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false, blocksLos = true)
        hideSpots.add(
            HideSpotEntity(
                id = "hide_living_wardrobe",
                label = "Hide in Living Room Wardrobe",
                type = HideSpotType.WARDROBE,
                interactBox = Aabb(-11.35f, 0.0f, 7.35f, -10.15f, 2.2f, 9.15f),
                hideCameraPos = Vec3(-10.75f, 1.5f, 8.25f),
                hideLookYawDeg = 270f,
                exitPos = Vec3(-9.45f, 0.0f, 8.25f)
            )
        )

        // --- BIG KITCHEN & DINING (X 3.2..11.5, Z 1.2..9.5) ---
        addHollowCabinetUnit(
            minX = 10.22f, minY = 0.0f, minZ = 2.2f,
            maxX = 11.38f, maxY = 0.98f, maxZ = 7.6f,
            openFace = "WEST",
            bodyTile = TextureAtlasBuilder.MAT_OAK_FURNITURE,
            bodyTint = TINT_OAK_WOOD,
            topTile = TextureAtlasBuilder.TILE_GRANITE,
            topTint = TINT_WHITE,
            midShelfY = 0.56f
        )
        addBox(10.24f, 0.045f, 3.45f, 11.315f, 0.93f, 3.51f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        addBox(10.24f, 0.045f, 4.72f, 11.315f, 0.93f, 4.78f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        addBox(10.24f, 0.045f, 5.82f, 11.315f, 0.93f, 5.88f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        addDrawerBaySupport(DrawerEntity("drawer_kitchen_1", "Kitchen Drawer 1", Vec3(10.54f, 0.74f, 2.85f), 0.64f, 0.20f, 1.02f, Vec3(-1f, 0f, 0f), maxSlide = 0.40f), 10.22f, 0.0f, 2.2f, 11.38f, 0.98f, 7.6f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_DARK_WOOD, TINT_OAK_WOOD)
        addDrawerBaySupport(DrawerEntity("drawer_kitchen_2", "Kitchen Drawer 2", Vec3(10.54f, 0.74f, 4.10f), 0.64f, 0.20f, 1.02f, Vec3(-1f, 0f, 0f), maxSlide = 0.40f), 10.22f, 0.0f, 2.2f, 11.38f, 0.98f, 7.6f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_DARK_WOOD, TINT_OAK_WOOD)
        // Tiled Kitchen Backsplash along East Counter Wall
        addBox(11.336f, 0.984f, 2.15f, 11.374f, 1.88f, 7.65f, TextureAtlasBuilder.TILE_BATHROOM, TINT_MARBLE_IVORY, collide = false)

        // Deep Recessed Kitchen Drawers (seated inside fitted counter bays!)
        drawers.add(DrawerEntity("drawer_kitchen_1", "Kitchen Drawer 1", Vec3(10.54f, 0.74f, 2.85f), 0.64f, 0.20f, 1.02f, Vec3(-1f, 0f, 0f), maxSlide = 0.40f))
        drawers.add(DrawerEntity("drawer_kitchen_2", "Kitchen Drawer 2", Vec3(10.54f, 0.74f, 4.10f), 0.64f, 0.20f, 1.02f, Vec3(-1f, 0f, 0f), maxSlide = 0.40f))
        cabinets.add(DoorEntity("cab_kitchen_1", "Kitchen Cabinet L", Vec3(10.22f, 0.05f, 2.30f), 1.08f, 0.50f, 0.045f, -90f, -198f, woodColor = TINT_WARM_WOOD))
        cabinets.add(DoorEntity("cab_kitchen_2", "Kitchen Cabinet M", Vec3(10.22f, 0.05f, 3.56f), 1.08f, 0.50f, 0.045f, -90f, -198f, woodColor = TINT_WARM_WOOD))
        cabinets.add(DoorEntity("cab_kitchen_sink", "Kitchen Under-Sink Cabinet", Vec3(10.22f, 0.05f, 5.95f), 1.48f, 0.84f, 0.045f, -90f, -198f, woodColor = TINT_WARM_WOOD))

        // Stove Burners + Grates + Control Knobs + Oven Window + Copper Pot + Hood + Sink + Dual-Door Fridge + Pantry Rack
        addBox(10.32f, 0.982f, 4.95f, 11.28f, 1.042f, 5.78f, TextureAtlasBuilder.TILE_METAL, Triple(0.22f, 0.23f, 0.26f), collide = false)
        mesh.addCylinder(10.65f, 1.046f, 5.22f, 0.125f, 0.018f, 10, 0.14f, 0.15f, 0.17f, TextureAtlasBuilder.TILE_METAL)
        mesh.addCylinder(10.95f, 1.046f, 5.52f, 0.125f, 0.018f, 10, 0.14f, 0.15f, 0.17f, TextureAtlasBuilder.TILE_METAL)
        addBox(10.50f, 1.064f, 5.20f, 10.80f, 1.078f, 5.24f, TextureAtlasBuilder.TILE_METAL, Triple(0.12f, 0.12f, 0.14f), collide = false)
        addBox(10.63f, 1.066f, 5.07f, 10.67f, 1.080f, 5.37f, TextureAtlasBuilder.TILE_METAL, Triple(0.12f, 0.12f, 0.14f), collide = false)
        mesh.addTaperedCylinder(10.65f, 1.080f, 5.22f, 0.11f, 0.125f, 0.14f, 10, 0.78f, 0.44f, 0.24f, TextureAtlasBuilder.TILE_METAL)
        // Solid oven chassis front panel sealing the hollow cabinet bay (z=4.78..5.82, y=0.045..0.93)
        addBox(10.20f, 0.045f, 4.78f, 10.26f, 0.93f, 5.82f, TextureAtlasBuilder.TILE_METAL, Triple(0.24f, 0.25f, 0.28f), collide = false)
        // Upper stainless control bezel + 4 west-facing horizontal stove knobs
        addBox(10.184f, 0.78f, 4.79f, 10.202f, 0.92f, 5.81f, TextureAtlasBuilder.TILE_METAL, Triple(0.38f, 0.40f, 0.44f), collide = false)
        for (kz in listOf(4.98f, 5.20f, 5.42f, 5.64f)) {
            addBox(10.172f, 0.832f, kz - 0.028f, 10.186f, 0.878f, kz + 0.028f, TextureAtlasBuilder.TILE_METAL, Triple(0.14f, 0.15f, 0.18f), collide = false)
            addBox(10.152f, 0.840f, kz - 0.018f, 10.174f, 0.870f, kz + 0.018f, TextureAtlasBuilder.TILE_METAL, TINT_CHROME, collide = false)
        }
        // Full recessed oven door frame + dark tempered viewing glass + chrome bar handle + lower warming drawer seam
        addBox(10.180f, 0.18f, 4.82f, 10.202f, 0.76f, 5.78f, TextureAtlasBuilder.TILE_METAL, Triple(0.30f, 0.32f, 0.36f), collide = false)
        addBox(10.172f, 0.27f, 4.96f, 10.184f, 0.60f, 5.64f, TextureAtlasBuilder.TILE_METAL, Triple(0.08f, 0.09f, 0.12f), collide = false)
        addBox(10.142f, 0.66f, 4.96f, 10.172f, 0.70f, 5.64f, TextureAtlasBuilder.TILE_METAL, TINT_CHROME, collide = false)
        addBox(10.182f, 0.055f, 4.82f, 10.202f, 0.155f, 5.78f, TextureAtlasBuilder.TILE_METAL, Triple(0.20f, 0.21f, 0.24f), collide = false)
        addBox(10.160f, 0.095f, 5.14f, 10.182f, 0.118f, 5.46f, TextureAtlasBuilder.TILE_METAL, TINT_CHROME, collide = false)
        // Tapered copper-hood range extractor + warm under-hood task light
        addBox(10.35f, 2.02f, 4.88f, 11.370f, 2.16f, 5.86f, TextureAtlasBuilder.TILE_METAL, Triple(0.42f, 0.44f, 0.48f), collide = false)
        addBox(10.65f, 2.164f, 5.10f, 11.370f, 2.85f, 5.64f, TextureAtlasBuilder.TILE_METAL, Triple(0.36f, 0.38f, 0.42f), collide = false)
        mesh.addRoundedDome(10.82f, 2.01f, 5.37f, 0.14f, 0.025f, 0.34f, 3, 8, 1.0f, 0.94f, 0.78f, TextureAtlasBuilder.TILE_LAMP_GLOW)
        // Recessed stainless sink + gooseneck spout + dual taps
        addBox(10.38f, 0.96f, 6.20f, 11.12f, 0.992f, 7.10f, TextureAtlasBuilder.TILE_METAL, Triple(0.32f, 0.34f, 0.38f), collide = false)
        mesh.addCylinder(11.16f, 0.984f, 6.65f, 0.032f, 0.25f, 8, TINT_CHROME.first, TINT_CHROME.second, TINT_CHROME.third, TextureAtlasBuilder.TILE_METAL)
        addBox(10.96f, 1.20f, 6.62f, 11.18f, 1.24f, 6.68f, TextureAtlasBuilder.TILE_METAL, TINT_CHROME, collide = false)
        mesh.addCylinder(11.14f, 0.984f, 6.46f, 0.022f, 0.06f, 6, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
        mesh.addCylinder(11.14f, 0.984f, 6.84f, 0.022f, 0.06f, 6, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
        // Dual-door vintage refrigerator with recessed door frames, chrome handles, toe-kick grille & top trim
        addBox(10.22f, 0.086f, 7.80f, 11.35f, 2.12f, 9.20f, TextureAtlasBuilder.TILE_WHITE_SOLID, TINT_PORCELAIN)
        addBox(10.25f, 0.002f, 7.84f, 11.34f, 0.082f, 9.16f, TextureAtlasBuilder.TILE_METAL, Triple(0.18f, 0.19f, 0.22f), collide = false)
        addBox(10.178f, 1.20f, 7.82f, 10.214f, 2.10f, 9.18f, TextureAtlasBuilder.TILE_WHITE_SOLID, TINT_PORCELAIN, collide = false)
        addBox(10.178f, 0.10f, 7.82f, 10.214f, 1.14f, 9.18f, TextureAtlasBuilder.TILE_WHITE_SOLID, TINT_PORCELAIN, collide = false)
        addBox(10.144f, 1.28f, 7.92f, 10.174f, 1.72f, 7.98f, TextureAtlasBuilder.TILE_METAL, TINT_CHROME, collide = false)
        addBox(10.144f, 0.72f, 7.92f, 10.174f, 1.08f, 7.98f, TextureAtlasBuilder.TILE_METAL, TINT_CHROME, collide = false)
        // Toaster & spice jars on counter South end
        addBox(10.42f, 0.984f, 7.22f, 10.76f, 1.16f, 7.50f, TextureAtlasBuilder.TILE_METAL, TINT_CHROME, collide = false)
        addHollowCabinetUnit(10.72f, 1.86f, 2.3f, 11.376f, 2.66f, 4.7f, openFace = "WEST", bodyTint = TINT_WARM_WOOD)
        cabinets.add(DoorEntity("cab_kitchen_upper_1", "Upper Kitchen Cabinet 1", Vec3(10.72f, 1.90f, 2.36f), 1.10f, 0.72f, 0.04f, -90f, -198f, woodColor = TINT_WARM_WOOD))
        cabinets.add(DoorEntity("cab_kitchen_upper_2", "Upper Kitchen Cabinet 2", Vec3(10.72f, 1.90f, 3.55f), 1.10f, 0.72f, 0.04f, -90f, -198f, woodColor = TINT_WARM_WOOD))
        // Shelved Corner Kitchen Pantry Rack with Ceramic Plates & Spice Jars
        addBox(3.45f, 0.002f, 8.75f, 4.35f, 0.07f, 9.35f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_OAK_WOOD, collide = false)
        addBox(3.45f, 0.62f, 8.75f, 4.35f, 0.68f, 9.35f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_OAK_WOOD, collide = false)
        addBox(3.45f, 1.24f, 8.75f, 4.35f, 1.30f, 9.35f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_OAK_WOOD, collide = false)
        addBox(3.45f, 1.82f, 8.75f, 4.35f, 1.88f, 9.35f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_OAK_WOOD, collide = false)
        for (sx in listOf(3.49f, 4.26f)) {
            for (sz in listOf(8.79f, 9.26f)) {
                addBox(sx, 0.004f, sz, sx + 0.05f, 1.90f, sz + 0.05f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
            }
        }
        mesh.addCylinder(3.85f, 0.68f, 9.05f, 0.14f, 0.06f, 10, TINT_PORCELAIN.first, TINT_PORCELAIN.second, TINT_PORCELAIN.third, TextureAtlasBuilder.TILE_WHITE_SOLID)
        mesh.addCylinder(3.75f, 1.30f, 9.05f, 0.08f, 0.18f, 8, TINT_TERRACOTTA.first, TINT_TERRACOTTA.second, TINT_TERRACOTTA.third, TextureAtlasBuilder.TILE_FIREPLACE_BRICK)
        colliders.add(Aabb(3.44f, 0.0f, 8.74f, 4.36f, 1.90f, 9.36f))
        addPottedPlant(3.75f, 0.0f, 1.75f, scale = 0.85f)

        addTableWithChairs(7.15f, 0.0f, 5.35f, 1.35f, 2.20f, chairsCount = 4)
        mesh.addChamferedBox(6.92f, 0.756f, 4.45f, 7.38f, 0.776f, 6.25f, bevel = 0.008f, r = 1f, g = 1f, b = 1f, materialId = TextureAtlasBuilder.TILE_RUG_RED)
        mesh.addCylinder(7.15f, 0.775f, 5.85f, 0.13f, 0.02f, 10, TINT_PORCELAIN.first, TINT_PORCELAIN.second, TINT_PORCELAIN.third, TextureAtlasBuilder.TILE_WHITE_SOLID)
        addChandelier(7.15f, 2.78f, 5.35f)

        // --- REDESIGNED WARM CREAM MARBLE & SLATE WASHROOM (X -11.5..-3.2, Z -9.0..1.2) ---
        addCeilingPendantLamp(-7.20f, 2.78f, -4.40f)
        // 1) Ivory Porcelain Alcove Bathtub + Cream Basin + Tarnished Brass Faucet & Shower + Crimson Bath Mat
        addBox(-11.216f, 0.002f, -8.716f, -9.444f, 0.138f, -5.984f, TextureAtlasBuilder.TILE_WHITE_SOLID, TINT_PORCELAIN, collide = false)
        addBox(-11.15f, 0.144f, -8.62f, -9.52f, 0.162f, -6.08f, TextureAtlasBuilder.TILE_BATHROOM, TINT_MARBLE_IVORY, collide = false)
        addBox(-11.36f, 0.002f, -8.86f, -11.22f, 0.58f, -5.84f, TextureAtlasBuilder.TILE_WHITE_SOLID, TINT_PORCELAIN, collide = false)
        addBox(-9.44f, 0.002f, -8.86f, -9.30f, 0.58f, -5.84f, TextureAtlasBuilder.TILE_WHITE_SOLID, TINT_PORCELAIN, collide = false)
        addBox(-11.216f, 0.002f, -8.86f, -9.444f, 0.58f, -8.72f, TextureAtlasBuilder.TILE_WHITE_SOLID, TINT_PORCELAIN, collide = false)
        addBox(-11.216f, 0.002f, -5.98f, -9.444f, 0.58f, -5.84f, TextureAtlasBuilder.TILE_WHITE_SOLID, TINT_PORCELAIN, collide = false)
        colliders.add(Aabb(-11.38f, 0.0f, -8.88f, -9.28f, 0.62f, -5.82f))
        mesh.addCylinder(-10.33f, 0.15f, -8.35f, 0.055f, 0.015f, 10, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
        mesh.addCylinder(-10.33f, 0.62f, -8.78f, 0.028f, 0.24f, 8, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
        addBox(-10.37f, 0.80f, -8.78f, -10.29f, 0.85f, -8.54f, TextureAtlasBuilder.TILE_METAL, TINT_BRASS, collide = false)
        mesh.addCylinder(-10.52f, 0.60f, -8.76f, 0.032f, 0.07f, 8, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
        mesh.addCylinder(-10.14f, 0.60f, -8.76f, 0.032f, 0.07f, 8, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
        mesh.addCylinder(-10.33f, 0.84f, -8.80f, 0.018f, 1.32f, 8, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
        mesh.addTaperedCylinder(-10.33f, 2.02f, -8.56f, 0.10f, 0.03f, 0.09f, 12, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
        addBox(-10.35f, 2.11f, -8.82f, -10.31f, 2.15f, -8.56f, TextureAtlasBuilder.TILE_METAL, TINT_BRASS, collide = false)
        // Woven Crimson Bath Mat beside tub
        mesh.addChamferedBox(-9.10f, 0.008f, -8.10f, -8.25f, 0.028f, -6.50f, bevel = 0.008f, r = TINT_MAT_CRIMSON.first, g = TINT_MAT_CRIMSON.second, b = TINT_MAT_CRIMSON.third, materialId = TextureAtlasBuilder.TILE_FABRIC_SOFA)

        // 2) Ivory Porcelain Toilet with Walnut Seat + Brass Flush Lever + Wall Paper Dispenser
        mesh.addTaperedCylinder(-10.72f, 0.0f, -3.55f, 0.19f, 0.14f, 0.18f, 12, TINT_PORCELAIN.first, TINT_PORCELAIN.second, TINT_PORCELAIN.third, TextureAtlasBuilder.TILE_WHITE_SOLID)
        mesh.addTaperedCylinder(-10.72f, 0.18f, -3.55f, 0.16f, 0.25f, 0.24f, 12, TINT_PORCELAIN.first, TINT_PORCELAIN.second, TINT_PORCELAIN.third, TextureAtlasBuilder.TILE_WHITE_SOLID)
        mesh.addCylinder(-10.72f, 0.42f, -3.55f, 0.255f, 0.038f, 12, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addCylinder(-10.72f, 0.450f, -3.55f, 0.175f, 0.012f, 10, 0.22f, 0.20f, 0.18f, TextureAtlasBuilder.TILE_WHITE_SOLID)
        addBox(-11.334f, 0.40f, -3.96f, -10.98f, 0.96f, -3.14f, TextureAtlasBuilder.TILE_WHITE_SOLID, TINT_PORCELAIN, collide = false)
        addBox(-11.34f, 0.956f, -3.99f, -10.95f, 1.01f, -3.11f, TextureAtlasBuilder.TILE_WHITE_SOLID, TINT_PORCELAIN, collide = false)
        addBox(-11.02f, 0.86f, -3.12f, -10.94f, 0.90f, -3.02f, TextureAtlasBuilder.TILE_METAL, TINT_BRASS, collide = false)
        colliders.add(Aabb(-11.36f, 0.0f, -4.00f, -10.42f, 1.02f, -3.10f))

        // 3) Warm Honey-Oak Vanity Cabinet + Cream Marble Top + Brass Faucet + Beveled Mirror & Warm Sconces
        addHollowCabinetUnit(
            minX = -11.334f, minY = 0.0f, minZ = -1.75f,
            maxX = -10.28f, maxY = 0.82f, maxZ = 0.65f,
            openFace = "EAST",
            bodyTile = TextureAtlasBuilder.MAT_OAK_FURNITURE,
            bodyTint = TINT_OAK_WOOD,
            topTile = TextureAtlasBuilder.TILE_BATHROOM,
            topTint = TINT_MARBLE_IVORY,
            midShelfY = 0.36f
        )
        mesh.addTaperedCylinder(-10.76f, 0.78f, -0.55f, 0.22f, 0.29f, 0.07f, 12, TINT_PORCELAIN.first, TINT_PORCELAIN.second, TINT_PORCELAIN.third, TextureAtlasBuilder.TILE_WHITE_SOLID)
        mesh.addCylinder(-10.76f, 0.842f, -0.55f, 0.20f, 0.015f, 12, 0.86f, 0.82f, 0.76f, TextureAtlasBuilder.TILE_WHITE_SOLID)
        mesh.addCylinder(-11.12f, 0.82f, -0.55f, 0.025f, 0.16f, 8, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
        addBox(-11.14f, 0.96f, -0.58f, -10.88f, 1.00f, -0.52f, TextureAtlasBuilder.TILE_METAL, TINT_BRASS, collide = false)
        addBox(-10.86f, 0.816f, 0.12f, -10.68f, 0.86f, 0.28f, TextureAtlasBuilder.TILE_WHITE_SOLID, TINT_PORCELAIN, collide = false)
        addBox(-11.334f, 1.08f, -1.42f, -11.27f, 2.02f, 0.32f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        addBox(-11.275f, 1.15f, -1.34f, -11.25f, 1.95f, 0.24f, TextureAtlasBuilder.TILE_METAL, Triple(0.76f, 0.74f, 0.70f), collide = false)
        addWallSconce(-11.34f, 2.06f, -1.00f, "EAST")
        addWallSconce(-11.34f, 2.06f, -0.10f, "EAST")
        // Brass Towel Rack + Hanging Cream Linen Towel + Oak Linen Shelf + Apothecary Bottles
        addBox(-8.2f, 1.25f, 0.96f, -6.9f, 1.30f, 1.04f, TextureAtlasBuilder.TILE_METAL, TINT_BRASS, collide = false)
        addBox(-7.95f, 0.65f, 0.935f, -7.15f, 1.26f, 1.01f, TextureAtlasBuilder.TILE_FABRIC_SOFA, TINT_TOWEL_CREAM, collide = false)
        addBox(-7.6f, 1.52f, -8.834f, -5.6f, 1.58f, -8.46f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_OAK_WOOD, collide = false)
        addBox(-7.3f, 1.576f, -8.78f, -6.7f, 1.72f, -8.52f, TextureAtlasBuilder.TILE_FABRIC_SOFA, TINT_TOWEL_CREAM, collide = false)
        addBox(-7.28f, 1.716f, -8.76f, -6.74f, 1.84f, -8.54f, TextureAtlasBuilder.TILE_FABRIC_SOFA, TINT_TOWEL_CREAM, collide = false)
        mesh.addCylinder(-6.1f, 1.58f, -8.65f, 0.055f, 0.16f, 8, 0.68f, 0.48f, 0.30f, TextureAtlasBuilder.TILE_LAMP_GLOW)
        mesh.addCylinder(-5.88f, 1.58f, -8.65f, 0.042f, 0.13f, 8, 0.24f, 0.48f, 0.36f, TextureAtlasBuilder.TILE_METAL)

        // Deep Recessed Vanity Drawer (inside fitted bay!) + Twin Oak Cabinet Doors
        val vanityDrawer = DrawerEntity("drawer_bath_vanity", "Vanity Drawer", Vec3(-10.59f, 0.66f, -0.55f), 0.62f, 0.19f, 0.95f, Vec3(1f, 0f, 0f), maxSlide = 0.38f, woodColor = TINT_OAK_WOOD)
        drawers.add(vanityDrawer)
        addDrawerBaySupport(vanityDrawer, -11.334f, 0.0f, -1.75f, -10.28f, 0.82f, 0.65f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_DARK_WOOD, TINT_OAK_WOOD)
        cabinets.add(DoorEntity("cab_bath_vanity_l", "Vanity Door L", Vec3(-10.28f, 0.05f, -1.66f), 1.06f, 0.48f, 0.045f, -90f, 20f, woodColor = TINT_OAK_WOOD))
        cabinets.add(DoorEntity("cab_bath_vanity_r", "Vanity Door R", Vec3(-10.28f, 0.05f, 0.56f), 1.06f, 0.48f, 0.045f, 90f, -20f, woodColor = TINT_OAK_WOOD))

        // --- BIG STUDY & SAFE ROOM (X 3.2..11.5, Z -9.0..1.2) ---
        addRug(5.2f, 0.0f, -6.5f, 9.6f, -2.2f)
        addCeilingPendantLamp(7.30f, 2.78f, -4.50f)
        addWallSconce(11.38f, 2.20f, -2.35f, "WEST")
        // Executive Mahogany Pedestal Desk (zero overlapping table!) with fitted West drawer bay, East legs, blotter & brass inkwell
        addHollowCabinetUnit(7.80f, 0.0f, -6.75f, 8.65f, 0.70f, -4.85f, openFace = "WEST", bodyTile = TextureAtlasBuilder.TILE_MAHOGANY, bodyTint = TINT_DARK_WOOD, midShelfY = 0.36f)
        val studyDeskDrawer = DrawerEntity("drawer_study_desk", "Study Desk Drawer", Vec3(8.12f, 0.56f, -5.8f), 0.60f, 0.20f, 0.85f, Vec3(-1f, 0f, 0f), maxSlide = 0.38f)
        drawers.add(studyDeskDrawer)
        addDrawerBaySupport(studyDeskDrawer, 7.80f, 0.0f, -6.75f, 8.65f, 0.70f, -4.85f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, TINT_WARM_WOOD)
        // Extended writing desktop surface flush above pedestal + East leg apron + knee-space modesty panel
        mesh.addChamferedBox(7.76f, 0.702f, -6.92f, 9.24f, 0.758f, -4.68f, bevel = 0.012f, r = TINT_DARK_WOOD.first, g = TINT_DARK_WOOD.second, b = TINT_DARK_WOOD.third, materialId = TextureAtlasBuilder.TILE_MAHOGANY)
        addBox(8.66f, 0.08f, -6.72f, 9.10f, 0.70f, -6.64f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        addBox(8.66f, 0.08f, -4.96f, 9.10f, 0.70f, -4.88f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        for (lx in listOf(9.08f)) {
            for (lz in listOf(-6.68f, -4.92f)) {
                mesh.addTaperedCylinder(lx, 0.0f, lz, 0.036f, 0.050f, 0.702f, 8, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
            }
        }
        colliders.add(Aabb(8.65f, 0.0f, -6.90f, 9.22f, 0.76f, -4.70f))
        // Two matching upholstered study chairs flanking East & West edges
        for (side in listOf(-1f, 1f)) {
            val chX = 8.50f + side * 1.06f
            mesh.addChamferedBox(chX - 0.22f, 0.41f, -6.02f, chX + 0.22f, 0.47f, -5.58f, bevel = 0.014f, r = TINT_OAK_WOOD.first, g = TINT_OAK_WOOD.second, b = TINT_OAK_WOOD.third, materialId = TextureAtlasBuilder.MAT_OAK_FURNITURE)
            mesh.addChamferedBox(chX - 0.18f, 0.468f, -5.98f, chX + 0.18f, 0.506f, -5.62f, bevel = 0.014f, r = TINT_SOFA_CRIMSON.first, g = TINT_SOFA_CRIMSON.second, b = TINT_SOFA_CRIMSON.third, materialId = TextureAtlasBuilder.TILE_FABRIC_SOFA)
            for (fx in listOf(-0.16f, 0.16f)) {
                for (fz in listOf(-0.16f, 0.16f)) {
                    mesh.addCylinder(chX + fx, 0.0f, -5.80f + fz, 0.025f, 0.415f, 6, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
                }
            }
            val backX = chX + side * 0.182f
            addBox(backX - 0.035f, 0.466f, -6.00f, backX + 0.035f, 0.98f, -5.60f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_OAK_WOOD, collide = false)
            colliders.add(Aabb(chX - 0.23f, 0.0f, -6.03f, chX + 0.23f, 0.55f, -5.57f))
        }
        addBox(8.05f, 0.762f, -6.12f, 8.55f, 0.780f, -5.42f, TextureAtlasBuilder.TILE_FABRIC_SOFA, TINT_SOFA_EMERALD, collide = false)
        mesh.addCylinder(8.20f, 0.782f, -5.98f, 0.045f, 0.055f, 8, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
        addBox(8.18f, 0.762f, -5.36f, 8.58f, 0.855f, -5.06f, TextureAtlasBuilder.TILE_RUG_RED, collide = false)

        // Tall Library Bookcase + Books + Crown Trim + Lower Paneled Cabinets
        addHollowCabinetUnit(3.45f, 0.0f, -8.85f, 6.20f, 2.30f, -8.15f, openFace = "SOUTH", bodyTint = TINT_DARK_WOOD, midShelfY = 0.90f)
        addBox(3.40f, 2.28f, -8.875f, 6.25f, 2.36f, -8.10f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        addBox(3.51f, 1.42f, -8.78f, 6.14f, 1.47f, -8.20f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        addBox(3.51f, 1.88f, -8.78f, 6.14f, 1.93f, -8.20f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        addBox(3.7f, 1.466f, -8.65f, 4.1f, 1.76f, -8.30f, TextureAtlasBuilder.TILE_RUG_RED, collide = false)
        addBox(4.12f, 1.466f, -8.65f, 4.45f, 1.72f, -8.30f, TextureAtlasBuilder.TILE_FABRIC_SOFA, TINT_SOFA_EMERALD, collide = false)
        addBox(5.1f, 0.916f, -8.65f, 5.65f, 1.22f, -8.30f, TextureAtlasBuilder.TILE_FABRIC_SOFA, TINT_SOFA_CRIMSON, collide = false)
        addBox(3.75f, 1.926f, -8.65f, 4.35f, 2.20f, -8.30f, TextureAtlasBuilder.TILE_FABRIC_SOFA, TINT_SOFA_VELVET_PLUM, collide = false)
        cabinets.add(DoorEntity("cab_study_bookcase_l", "Bookcase Cabinet L", Vec3(3.52f, 0.05f, -8.15f), 1.26f, 0.80f, 0.045f, 0f, -110f, woodColor = TINT_DARK_WOOD))
        cabinets.add(DoorEntity("cab_study_bookcase_r", "Bookcase Cabinet R", Vec3(6.13f, 0.05f, -8.15f), 1.26f, 0.80f, 0.045f, 180f, 290f, woodColor = TINT_DARK_WOOD))

        // Properly oriented Study Reading Loveseat facing East into Study + Side Table + Sculpted Filing Cabinet
        addSofa(cx = 4.10f, floorY = 0.0f, cz = -2.05f, length = 1.65f, depth = 0.88f, facing = "EAST", tint = TINT_SOFA_EMERALD)
        addRoundTable(4.05f, 0.0f, -3.55f, radius = 0.42f)
        addBox(10.35f, 0.002f, -8.75f, 11.30f, 1.55f, -7.75f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD)
        for (dy in listOf(0.26f, 0.64f, 1.02f, 1.38f)) {
            addBox(10.315f, dy - 0.14f, -8.66f, 10.354f, dy + 0.14f, -7.84f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_WARM_WOOD, collide = false)
            addBox(10.285f, dy - 0.02f, -8.32f, 10.318f, dy + 0.02f, -8.18f, TextureAtlasBuilder.TILE_METAL, TINT_BRASS, collide = false)
        }
        addPottedPlant(10.8f, 0.0f, -6.9f, scale = 0.95f)
        // THE STARRY NIGHT (738x387 -> 1.62m x 0.85m) mounted in Study facing South!
        addFramedPainting(8.35f, 1.68f, -8.87f, artWidth = 1.62f, artHeight = 0.85f, facing = "SOUTH", paintingMatId = TextureAtlasBuilder.MAT_PAINTING_STARRY)

        // Iron Safe Cabinet (hollow steel housing + corner molding)
        addBox(10.10f, 0.002f, -1.80f, 11.35f, 0.14f, -0.50f, TextureAtlasBuilder.TILE_METAL)
        addBox(10.10f, 1.26f, -1.80f, 11.35f, 1.40f, -0.50f, TextureAtlasBuilder.TILE_METAL)
        addBox(11.22f, 0.138f, -1.798f, 11.348f, 1.262f, -0.502f, TextureAtlasBuilder.TILE_METAL)
        addBox(10.102f, 0.138f, -1.80f, 11.222f, 1.262f, -1.68f, TextureAtlasBuilder.TILE_METAL)
        addBox(10.102f, 0.138f, -0.62f, 11.222f, 1.262f, -0.50f, TextureAtlasBuilder.TILE_METAL)
        addBox(10.08f, 1.36f, -1.84f, 11.37f, 1.44f, -0.46f, TextureAtlasBuilder.TILE_METAL, TINT_CHROME, collide = false)

        // =========================================================================
        // 6. SECOND FLOOR WALLS, WIDENED HALLWAY & FURNISHED BEDROOMS/NURSERY/ATTIC (Y = 3.0 .. 6.04)
        // =========================================================================
        addWallX(
            -11.62f, 11.62f, -9.0f, 3.0f, 6.04f, TextureAtlasBuilder.TILE_WALLPAPER,
            northTile = TextureAtlasBuilder.MAT_ROOF_SHINGLE, northTint = tintExtShingle,
            southTile = TextureAtlasBuilder.TILE_WALLPAPER, southTint = TINT_WALL
        )
        addWallX(
            -11.62f, 11.62f, 9.5f, 3.0f, 6.04f, TextureAtlasBuilder.TILE_WALLPAPER,
            doorMinX = -0.75f, doorMaxX = 0.75f,
            northTile = TextureAtlasBuilder.TILE_WALLPAPER, northTint = TINT_WALL,
            southTile = TextureAtlasBuilder.MAT_ROOF_SHINGLE, southTint = tintExtShingle
        )
        addWallZ(
            -11.5f, -9.0f, 9.5f, 3.0f, 6.04f, TextureAtlasBuilder.TILE_WALLPAPER,
            westTile = TextureAtlasBuilder.MAT_ROOF_SHINGLE, westTint = tintExtShingle,
            eastTile = TextureAtlasBuilder.TILE_WALLPAPER, eastTint = TINT_WALL
        )
        addWallZ(
            11.5f, -9.0f, 9.5f, 3.0f, 6.04f, TextureAtlasBuilder.TILE_WALLPAPER,
            westTile = TextureAtlasBuilder.TILE_WALLPAPER, westTint = TINT_WALL,
            eastTile = TextureAtlasBuilder.MAT_ROOF_SHINGLE, eastTint = tintExtShingle
        )

        addWallZ(-4.6f, -1.0f, 9.5f, 3.0f, 6.04f, TextureAtlasBuilder.TILE_WALLPAPER, doorMinZ = 4.6f, doorMaxZ = 6.1f)
        addWallX(-11.379f, -4.48f, -1.0f, 3.0f, 6.04f, TextureAtlasBuilder.TILE_WALLPAPER)
        addWallZ(-4.6f, -9.0f, -1.0f, 3.0f, 6.04f, TextureAtlasBuilder.TILE_WALLPAPER, doorMinZ = -4.6f, doorMaxZ = -3.1f)
        addWallZ(4.6f, -1.0f, 9.5f, 3.0f, 6.04f, TextureAtlasBuilder.TILE_WALLPAPER, doorMinZ = 4.6f, doorMaxZ = 6.1f)
        addWallX(4.48f, 11.379f, -1.0f, 3.0f, 6.04f, TextureAtlasBuilder.TILE_WALLPAPER)
        addWallZ(4.6f, -9.0f, -1.0f, 3.0f, 6.04f, TextureAtlasBuilder.TILE_WALLPAPER, doorMinZ = -4.6f, doorMaxZ = -3.1f)

        // 2nd Floor Doorway Thresholds
        mesh.addThreshold(-4.74f, -4.46f, 4.6f, 6.1f, 3.0f)
        mesh.addThreshold(4.46f, 4.74f, 4.6f, 6.1f, 3.0f)
        mesh.addThreshold(-4.74f, -4.46f, -4.6f, -3.1f, 3.0f)
        mesh.addThreshold(4.46f, 4.74f, -4.6f, -3.1f, 3.0f)
        mesh.addThreshold(-0.75f, 0.75f, 9.36f, 9.64f, 3.0f, materialId = TextureAtlasBuilder.TILE_BASEMENT_STONE, r = 0.84f, g = 0.84f, b = 0.82f)

        // --- WIDENED UPPER HALLWAY ---
        addRug(-1.6f, 3.0f, 4.4f, 1.6f, 7.6f)
        addRoundTable(0.0f, 3.0f, 6.0f, radius = 0.85f)
        addChandelier(0.0f, 6.03f, 6.0f)
        addCeilingPendantLamp(0.0f, 6.03f, -4.50f)
        addPottedPlant(-4.0f, 3.0f, 8.8f, scale = 0.9f)
        addPottedPlant(4.0f, 3.0f, 8.8f, scale = 0.9f)
        // Hallway Upholstered Bench along East South Wall
        addSofa(cx = 3.25f, floorY = 3.0f, cz = 8.45f, length = 1.45f, depth = 0.68f, facing = "NORTH", tint = TINT_SOFA_VELVET_PLUM)
        // GIRL WITH A PEARL EARRING (463x663 -> 0.82m x 1.18m) in ornate frame on Upper Hallway South Wall!
        addFramedPainting(-2.25f, 4.65f, 9.37f, artWidth = 0.82f, artHeight = 1.18f, facing = "NORTH", paintingMatId = TextureAtlasBuilder.MAT_PAINTING_PEARL)

        // --- MASTER BEDROOM (Spawn Room) — Layered Realistic Carved Four-Poster Canopy/Finial Bed ---
        addRug(-10.0f, 3.0f, 2.5f, -5.6f, 7.6f)
        addCeilingPendantLamp(-8.00f, 6.03f, 4.80f)
        // Side rail apron & slats keeping 0.42m open crawl gap under bed (3.00..3.42)
        addBox(-11.022f, 3.42f, 1.32f, -8.84f, 3.55f, 3.28f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD)
        // Paneled Headboard + stepped crown + turned finial posts
        addBox(-11.22f, 3.002f, 1.28f, -11.02f, 4.284f, 3.32f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD)
        addBox(-11.024f, 3.66f, 1.46f, -10.97f, 4.18f, 2.22f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_WARM_WOOD, collide = false)
        addBox(-11.024f, 3.66f, 2.38f, -10.97f, 4.18f, 3.14f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_WARM_WOOD, collide = false)
        mesh.addChamferedBox(-11.26f, 4.28f, 1.24f, -10.96f, 4.40f, 3.36f, bevel = 0.025f, r = TINT_DARK_WOOD.first, g = TINT_DARK_WOOD.second, b = TINT_DARK_WOOD.third, materialId = TextureAtlasBuilder.TILE_MAHOGANY)
        // Footboard rail + turned front corner posts with brass finials
        addBox(-8.96f, 3.44f, 1.38f, -8.842f, 3.74f, 3.22f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        for (bz in listOf(1.38f, 3.22f)) {
            mesh.addTaperedCylinder(-8.90f, 3.0f, bz, 0.065f, 0.052f, 0.88f, 10, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
            mesh.addRoundedDome(-8.90f, 3.88f, bz, 0.060f, 0.075f, 0.060f, 3, 10, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
            mesh.addRoundedDome(-11.12f, 4.40f, bz, 0.065f, 0.085f, 0.065f, 3, 10, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
        }
        colliders.add(Aabb(-8.98f, 3.0f, 1.28f, -8.80f, 3.92f, 1.48f))
        colliders.add(Aabb(-8.98f, 3.0f, 3.12f, -8.80f, 3.92f, 3.32f))
        // Soft chamfered linen mattress + folded crimson duvet + turned-back sheet + indented pillows
        mesh.addChamferedBox(-11.00f, 3.546f, 1.38f, -8.92f, 3.79f, 3.22f, bevel = 0.048f, r = TINT_BED_LINEN.first, g = TINT_BED_LINEN.second, b = TINT_BED_LINEN.third, materialId = TextureAtlasBuilder.MAT_BED_LINEN, bevelBottom = true)
        mesh.addChamferedBox(-10.42f, 3.746f, 1.34f, -8.90f, 3.88f, 3.26f, bevel = 0.042f, r = TINT_SOFA_CRIMSON.first, g = TINT_SOFA_CRIMSON.second, b = TINT_SOFA_CRIMSON.third, materialId = TextureAtlasBuilder.TILE_FABRIC_SOFA, bevelBottom = true)
        mesh.addChamferedBox(-10.56f, 3.766f, 1.36f, -10.36f, 3.89f, 3.24f, bevel = 0.025f, r = TINT_BED_LINEN.first, g = TINT_BED_LINEN.second, b = TINT_BED_LINEN.third, materialId = TextureAtlasBuilder.MAT_BED_LINEN, bevelBottom = true)
        mesh.addRoundedDome(-10.68f, 3.77f, 1.92f, 0.24f, 0.13f, 0.34f, 4, 12, TINT_PILLOW.first, TINT_PILLOW.second, TINT_PILLOW.third, TextureAtlasBuilder.MAT_BED_LINEN)
        mesh.addRoundedDome(-10.68f, 3.77f, 2.68f, 0.24f, 0.13f, 0.34f, 4, 12, TINT_PILLOW.first, TINT_PILLOW.second, TINT_PILLOW.third, TextureAtlasBuilder.MAT_BED_LINEN)
        colliders.add(Aabb(-11.18f, 3.50f, 1.30f, -8.82f, 3.92f, 3.30f))
        hideSpots.add(
            HideSpotEntity(
                id = "hide_master_bed",
                label = "Hide Under Master Bed",
                type = HideSpotType.BED,
                interactBox = Aabb(-11.25f, 3.0f, 1.25f, -8.75f, 4.0f, 3.35f),
                hideCameraPos = Vec3(-9.8f, 3.36f, 2.3f),
                hideLookYawDeg = 270f,
                exitPos = Vec3(-8.05f, 3.0f, 2.3f)
            )
        )
        // Hollow Master Nightstand with Deep Recessed Drawer + Cabinet Door (Lamp spawned as pickable WorldItem)
        addHollowCabinetUnit(-11.3f, 3.0f, 3.6f, -10.35f, 3.7f, 4.6f, openFace = "EAST", midShelfY = 3.34f)
        val masterNightstandDrawer = DrawerEntity("drawer_master_nightstand", "Nightstand Drawer", Vec3(-10.65f, 3.50f, 4.1f), 0.60f, 0.18f, 0.78f, Vec3(1f, 0f, 0f), maxSlide = 0.38f)
        drawers.add(masterNightstandDrawer)
        addDrawerBaySupport(masterNightstandDrawer, -11.3f, 3.0f, 3.6f, -10.35f, 3.7f, 4.6f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, TINT_WARM_WOOD)
        cabinets.add(DoorEntity("cab_master_nightstand", "Nightstand Cabinet", Vec3(-10.35f, 3.04f, 3.68f), 0.84f, 0.30f, 0.04f, -90f, 20f, woodColor = TINT_WARM_WOOD))

        // Properly oriented Bedroom Sofa + Writing Desk + Tall Armoire + Wall Portrait
        addSofa(cx = -10.55f, floorY = 3.0f, cz = 7.95f, length = 1.80f, depth = 0.90f, facing = "EAST", tint = TINT_SOFA_EMERALD)
        addTableWithChairs(-6.8f, 3.0f, 7.5f, 1.1f, 1.5f, chairsCount = 2)
        addBox(-5.85f, 3.002f, -0.82f, -4.82f, 5.05f, 0.75f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, blocksLos = true)
        addBox(-5.88f, 5.02f, -0.85f, -4.79f, 5.14f, 0.78f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false, blocksLos = true)
        addBox(-5.84f, 3.16f, 0.72f, -4.83f, 4.92f, 0.775f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_WARM_WOOD, collide = false)
        // THE NIGHT WATCH (496x403 -> 1.18m x 0.96m) mounted in Master Bedroom facing North!
        addFramedPainting(-7.6f, 4.65f, 9.37f, artWidth = 1.18f, artHeight = 0.96f, facing = "NORTH", paintingMatId = TextureAtlasBuilder.MAT_PAINTING_NIGHT_WATCH)

        // --- GUEST BEDROOM — Layered Carved Oak/Emerald Bed ---
        addRug(5.8f, 3.0f, 2.4f, 9.8f, 7.2f)
        addCeilingPendantLamp(8.00f, 6.03f, 4.80f)
        addBox(8.84f, 3.42f, 1.62f, 11.002f, 3.55f, 3.58f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD)
        addBox(11.00f, 3.002f, 1.58f, 11.22f, 4.244f, 3.62f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD)
        addBox(10.96f, 3.64f, 1.78f, 11.004f, 4.14f, 3.42f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_OAK_WOOD, collide = false)
        mesh.addChamferedBox(10.95f, 4.24f, 1.54f, 11.24f, 4.36f, 3.66f, bevel = 0.025f, r = TINT_DARK_WOOD.first, g = TINT_DARK_WOOD.second, b = TINT_DARK_WOOD.third, materialId = TextureAtlasBuilder.TILE_MAHOGANY)
        addBox(8.842f, 3.44f, 1.68f, 8.96f, 3.72f, 3.52f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        for (bz in listOf(1.68f, 3.52f)) {
            mesh.addTaperedCylinder(8.90f, 3.0f, bz, 0.065f, 0.052f, 0.84f, 10, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
            mesh.addRoundedDome(8.90f, 3.84f, bz, 0.058f, 0.07f, 0.058f, 3, 10, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
        }
        colliders.add(Aabb(8.8f, 3.0f, 1.58f, 8.98f, 3.88f, 1.78f))
        colliders.add(Aabb(8.8f, 3.0f, 3.42f, 8.98f, 3.88f, 3.62f))
        mesh.addChamferedBox(8.92f, 3.546f, 1.68f, 11.00f, 3.79f, 3.52f, bevel = 0.048f, r = TINT_BED_LINEN.first, g = TINT_BED_LINEN.second, b = TINT_BED_LINEN.third, materialId = TextureAtlasBuilder.MAT_BED_LINEN, bevelBottom = true)
        mesh.addChamferedBox(8.90f, 3.746f, 1.64f, 10.42f, 3.88f, 3.56f, bevel = 0.042f, r = TINT_SOFA_EMERALD.first, g = TINT_SOFA_EMERALD.second, b = TINT_SOFA_EMERALD.third, materialId = TextureAtlasBuilder.TILE_FABRIC_SOFA, bevelBottom = true)
        mesh.addChamferedBox(10.36f, 3.766f, 1.66f, 10.56f, 3.89f, 3.54f, bevel = 0.025f, r = TINT_BED_LINEN.first, g = TINT_BED_LINEN.second, b = TINT_BED_LINEN.third, materialId = TextureAtlasBuilder.MAT_BED_LINEN, bevelBottom = true)
        mesh.addRoundedDome(10.68f, 3.77f, 2.22f, 0.24f, 0.13f, 0.34f, 4, 12, TINT_PILLOW.first, TINT_PILLOW.second, TINT_PILLOW.third, TextureAtlasBuilder.MAT_BED_LINEN)
        mesh.addRoundedDome(10.68f, 3.77f, 2.98f, 0.24f, 0.13f, 0.34f, 4, 12, TINT_PILLOW.first, TINT_PILLOW.second, TINT_PILLOW.third, TextureAtlasBuilder.MAT_BED_LINEN)
        colliders.add(Aabb(8.82f, 3.50f, 1.60f, 11.18f, 3.92f, 3.60f))
        hideSpots.add(
            HideSpotEntity(
                id = "hide_guest_bed",
                label = "Hide Under Guest Bed",
                type = HideSpotType.BED,
                interactBox = Aabb(8.75f, 3.0f, 1.55f, 11.25f, 4.0f, 3.65f),
                hideCameraPos = Vec3(9.8f, 3.36f, 2.6f),
                hideLookYawDeg = 90f,
                exitPos = Vec3(8.05f, 3.0f, 2.6f)
            )
        )
        // Hollow Guest Dresser with Deep Recessed Drawer + Doors + Mirror + Strapped Luggage Trunk + Armchair
        addHollowCabinetUnit(5.8f, 3.0f, 8.4f, 8.2f, 3.95f, 9.35f, openFace = "NORTH", bodyTile = TextureAtlasBuilder.MAT_OAK_FURNITURE, bodyTint = TINT_OAK_WOOD, midShelfY = 3.46f)
        val guestDresserDrawer = DrawerEntity("drawer_guest_dresser", "Guest Dresser Drawer", Vec3(7.0f, 3.68f, 8.71f), 1.48f, 0.20f, 0.62f, Vec3(0f, 0f, -1f), maxSlide = 0.40f, woodColor = TINT_OAK_WOOD)
        drawers.add(guestDresserDrawer)
        addDrawerBaySupport(guestDresserDrawer, 5.8f, 3.0f, 8.4f, 8.2f, 3.95f, 9.35f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_DARK_WOOD, TINT_OAK_WOOD)
        cabinets.add(DoorEntity("cab_guest_dresser_l", "Guest Dresser Cabinet L", Vec3(5.88f, 3.04f, 8.40f), 1.08f, 0.42f, 0.045f, 0f, 108f, woodColor = TINT_OAK_WOOD))
        cabinets.add(DoorEntity("cab_guest_dresser_r", "Guest Dresser Cabinet R", Vec3(8.12f, 3.04f, 8.40f), 1.08f, 0.42f, 0.045f, 180f, 72f, woodColor = TINT_OAK_WOOD))
        addBox(6.35f, 4.15f, 9.30f, 7.65f, 5.15f, 9.375f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        addBox(6.45f, 4.25f, 9.28f, 7.55f, 5.05f, 9.305f, TextureAtlasBuilder.TILE_METAL, Triple(0.76f, 0.74f, 0.70f), collide = false)
        addRoundTable(7.0f, 3.0f, 5.2f, radius = 0.65f)
        // Steamer Trunk with brass corners, leather ribs & front clasps
        addBox(10.35f, 3.002f, 4.2f, 11.25f, 3.58f, 5.45f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_WARM_WOOD)
        addBox(10.34f, 3.38f, 4.19f, 11.26f, 3.43f, 5.46f, TextureAtlasBuilder.TILE_METAL, TINT_BRASS, collide = false)
        addBox(10.33f, 3.02f, 4.38f, 11.254f, 3.60f, 4.46f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        addBox(10.33f, 3.02f, 5.18f, 11.254f, 3.60f, 5.26f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        addBox(10.31f, 3.26f, 4.78f, 10.355f, 3.42f, 4.90f, TextureAtlasBuilder.TILE_METAL, TINT_BRASS, collide = false)
        addSofa(cx = 10.55f, floorY = 3.0f, cz = 7.9f, length = 1.05f, depth = 0.88f, facing = "WEST", tint = TINT_SOFA_VELVET_PLUM)

        // --- DARK NURSERY (X -11.5..-4.6, Z -9.0..-1.0, Y=3.0) ---
        addCeilingPendantLamp(-8.00f, 6.03f, -5.00f)
        // THE SCREAM (4th Gallery Painting) mounted in ornate frame on Dark Nursery East Wall facing West!
        addFramedPainting(-4.72f, 4.68f, -7.15f, artWidth = 0.98f, artHeight = 0.98f, facing = "WEST", paintingMatId = TextureAtlasBuilder.MAT_PAINTING_SCREAM)
        addBox(-11.3f, 3.002f, -8.5f, -10.2f, 5.1f, -6.9f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, blocksLos = true)
        addBox(-11.34f, 5.06f, -8.54f, -10.16f, 5.16f, -6.86f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false, blocksLos = true)
        hideSpots.add(
            HideSpotEntity(
                id = "hide_nursery_wardrobe",
                label = "Hide in Nursery Wardrobe",
                type = HideSpotType.WARDROBE,
                interactBox = Aabb(-11.35f, 3.0f, -8.55f, -10.15f, 5.15f, -6.85f),
                hideCameraPos = Vec3(-10.75f, 4.5f, -7.7f),
                hideLookYawDeg = 270f,
                exitPos = Vec3(-9.45f, 3.0f, -7.7f)
            )
        )
        addRug(-9.5f, 3.0f, -6.8f, -5.8f, -3.2f)
        addTableWithChairs(-7.6f, 3.0f, -2.5f, 1.2f, 1.0f, chairsCount = 0)
        // Layered Slatted Wooden Baby Crib with headboard, chamfered linen mattress, blanket & pillow
        addBox(-8.462f, 3.22f, -8.70f, -6.80f, 3.40f, -7.45f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_OAK_WOOD, collide = false)
        addBox(-8.62f, 3.002f, -8.72f, -8.46f, 4.12f, -7.43f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_OAK_WOOD, collide = false)
        mesh.addChamferedBox(-8.464f, 3.396f, -8.62f, -6.88f, 3.56f, -7.53f, bevel = 0.032f, r = TINT_BED_LINEN.first, g = TINT_BED_LINEN.second, b = TINT_BED_LINEN.third, materialId = TextureAtlasBuilder.MAT_BED_LINEN, bevelBottom = true)
        mesh.addChamferedBox(-7.85f, 3.526f, -8.60f, -6.90f, 3.62f, -7.55f, bevel = 0.025f, r = TINT_SOFA_VELVET_PLUM.first, g = TINT_SOFA_VELVET_PLUM.second, b = TINT_SOFA_VELVET_PLUM.third, materialId = TextureAtlasBuilder.TILE_FABRIC_SOFA, bevelBottom = true)
        mesh.addRoundedDome(-8.22f, 3.54f, -8.08f, 0.16f, 0.08f, 0.24f, 3, 10, TINT_PILLOW.first, TINT_PILLOW.second, TINT_PILLOW.third, TextureAtlasBuilder.MAT_BED_LINEN)
        for (cx in listOf(-8.55f, -8.15f, -7.75f, -7.35f, -6.85f)) {
            mesh.addCylinder(cx, 3.0f, -7.48f, 0.03f, 0.96f, 6, TINT_OAK_WOOD.first, TINT_OAK_WOOD.second, TINT_OAK_WOOD.third, TextureAtlasBuilder.MAT_OAK_FURNITURE)
            mesh.addCylinder(cx, 3.0f, -8.68f, 0.03f, 0.96f, 6, TINT_OAK_WOOD.first, TINT_OAK_WOOD.second, TINT_OAK_WOOD.third, TextureAtlasBuilder.MAT_OAK_FURNITURE)
        }
        addBox(-8.462f, 3.92f, -8.72f, -6.78f, 3.98f, -7.42f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_OAK_WOOD, collide = false)
        colliders.add(Aabb(-8.64f, 3.0f, -8.74f, -6.76f, 4.14f, -7.40f))
        // Wooden Toy Chest with brass clasp & beveled lid + Stacked Blocks + Nursery Armchair
        addBox(-11.20f, 3.002f, -5.40f, -10.15f, 3.52f, -4.15f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_OAK_WOOD)
        addBox(-11.23f, 3.51f, -5.43f, -10.12f, 3.58f, -4.12f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        addBox(-10.145f, 3.44f, -4.84f, -10.10f, 3.54f, -4.70f, TextureAtlasBuilder.TILE_METAL, TINT_BRASS, collide = false)
        addBox(-10.85f, 3.576f, -4.95f, -10.55f, 3.80f, -4.65f, TextureAtlasBuilder.TILE_RUG_RED, collide = false)
        addBox(-10.75f, 3.576f, -4.55f, -10.48f, 3.76f, -4.32f, TextureAtlasBuilder.TILE_FABRIC_SOFA, TINT_SOFA_EMERALD, collide = false)
        addSofa(cx = -10.55f, floorY = 3.0f, cz = -2.30f, length = 1.05f, depth = 0.88f, facing = "EAST", tint = TINT_SOFA_VELVET_PLUM)

        // --- ATTIC WORKSHOP (X 4.6..11.5, Z -9.0..-1.0, Y=3.0) ---
        addCeilingPendantLamp(8.00f, 6.03f, -5.00f)
        addHollowCabinetUnit(8.8f, 3.0f, -8.7f, 11.3f, 3.88f, -6.5f, openFace = "SOUTH", bodyTile = TextureAtlasBuilder.MAT_OAK_FURNITURE, bodyTint = TINT_OAK_WOOD, midShelfY = 3.44f)
        val atticBenchDrawer = DrawerEntity("drawer_attic_bench", "Workshop Drawer", Vec3(9.45f, 3.64f, -6.82f), 1.06f, 0.20f, 0.64f, Vec3(0f, 0f, 1f), maxSlide = 0.40f, woodColor = TINT_OAK_WOOD)
        drawers.add(atticBenchDrawer)
        addDrawerBaySupport(atticBenchDrawer, 8.8f, 3.0f, -8.7f, 11.3f, 3.88f, -6.5f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_DARK_WOOD, TINT_OAK_WOOD)
        cabinets.add(DoorEntity("cab_attic_bench", "Workshop Cabinet", Vec3(10.12f, 3.04f, -6.50f), 1.08f, 0.74f, 0.045f, 0f, -108f, woodColor = TINT_OAK_WOOD))
        // Workshop Vise + Iron Anvil + Pegboard Tool Wall + Storage Shelving + Barrels & Braced Crates
        addBox(10.4f, 3.876f, -6.65f, 10.68f, 4.08f, -6.48f, TextureAtlasBuilder.TILE_METAL, TINT_CHROME, collide = false)
        addBox(9.10f, 3.876f, -7.55f, 9.54f, 4.06f, -7.28f, TextureAtlasBuilder.TILE_METAL, Triple(0.24f, 0.26f, 0.30f), collide = false)
        addBox(8.9f, 4.25f, -8.86f, 11.2f, 5.25f, -8.78f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        addBox(9.35f, 4.42f, -8.784f, 9.42f, 5.02f, -8.74f, TextureAtlasBuilder.TILE_METAL, TINT_CHROME, collide = false)
        addBox(9.95f, 4.55f, -8.784f, 10.22f, 4.95f, -8.74f, TextureAtlasBuilder.TILE_METAL, TINT_CHROME, collide = false)
        addBox(5.2f, 3.004f, -8.78f, 7.6f, 3.08f, -8.08f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_OAK_WOOD, collide = false)
        addBox(5.2f, 3.88f, -8.78f, 7.6f, 3.96f, -8.08f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_OAK_WOOD, collide = false)
        addBox(5.2f, 4.72f, -8.78f, 7.6f, 4.80f, -8.08f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_OAK_WOOD, collide = false)
        for (px in listOf(5.25f, 6.40f, 7.55f)) {
            addBox(px - 0.04f, 3.002f, -8.765f, px + 0.04f, 4.84f, -8.095f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        }
        addBox(5.45f, 3.956f, -8.68f, 6.25f, 4.46f, -8.18f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_WARM_WOOD, collide = false)
        colliders.add(Aabb(5.18f, 3.0f, -8.80f, 7.62f, 4.85f, -8.05f))
        addBox(9.35f, 3.002f, -3.6f, 10.95f, 3.845f, -2.0f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_WARM_WOOD)
        addBox(9.32f, 3.84f, -3.63f, 10.98f, 3.92f, -1.97f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        mesh.addTaperedCylinder(9.65f, 3.92f, -2.55f, 0.28f, 0.24f, 0.62f, 10, 0.64f, 0.44f, 0.28f, TextureAtlasBuilder.MAT_OAK_FURNITURE)
        mesh.addCylinder(8.4f, 3.0f, -7.2f, 0.22f, 0.04f, 10, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addCylinder(8.4f, 3.0f, -7.2f, 0.04f, 0.52f, 8, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addCylinder(8.4f, 3.50f, -7.2f, 0.24f, 0.05f, 10, TINT_OAK_WOOD.first, TINT_OAK_WOOD.second, TINT_OAK_WOOD.third, TextureAtlasBuilder.MAT_OAK_FURNITURE)

        // Sculpted claw hammers lying flat on Attic & Shed workbenches
        staticPropAnchors.add(StaticPropPlacement("prop_hammer_attic", Vec3(10.05f, 3.882f, -7.45f), yawDeg = 32f, pitchDeg = 0f, rollDeg = 0f, scale = 1.0f))
        staticPropAnchors.add(StaticPropPlacement("prop_hammer_shed", Vec3(-9.75f, 0.842f, -16.25f), yawDeg = -48f, pitchDeg = 0f, rollDeg = 0f, scale = 1.0f))

        // =========================================================================
        // 6B. ORGANIC CONTOURED BACKYARD, RAZOR-WIRE WALLS, TOOL SHED & WISHING WELL
        // =========================================================================
        BackyardTerrain.emitBackyardTerrain(mesh, colliders)
        floors.add(FloorSupport(-11.6f, 11.6f, -18.6f, -9.0f, 0.0f))
        floors.add(FloorSupport(-2.4f, 2.4f, -22.2f, -18.6f, 0.0f))

        addBox(-11.65f, 0.002f, -18.65f, -11.35f, 2.45f, -8.98f, TextureAtlasBuilder.TILE_FIREPLACE_BRICK, TINT_WHITE, collide = true, blocksLos = true)
        addBox(11.35f, 0.002f, -18.65f, 11.65f, 2.45f, -8.98f, TextureAtlasBuilder.TILE_FIREPLACE_BRICK, TINT_WHITE, collide = true, blocksLos = true)
        addBox(-11.65f, 0.002f, -18.65f, -0.95f, 2.45f, -18.35f, TextureAtlasBuilder.TILE_FIREPLACE_BRICK, TINT_WHITE, collide = true, blocksLos = true)
        addBox(0.95f, 0.002f, -18.65f, 11.65f, 2.45f, -18.35f, TextureAtlasBuilder.TILE_FIREPLACE_BRICK, TINT_WHITE, collide = true, blocksLos = true)
        addBox(-1.36f, 2.25f, -18.70f, 1.36f, 2.55f, -18.16f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = true, blocksLos = true)
        for (px in listOf(-8.0f, -4.0f, -1.12f, 1.12f, 4.0f, 8.0f)) {
            mesh.addChamferedBox(px - 0.22f, 0.002f, -18.68f, px + 0.22f, 2.75f, -18.18f, bevel = 0.025f, r = 0.85f, g = 0.85f, b = 0.86f, materialId = TextureAtlasBuilder.TILE_BASEMENT_STONE)
        }
        mesh.addTaperedCylinder(0.0f, 2.21f, -18.28f, 0.145f, 0.09f, 0.08f, 10, 0.22f, 0.22f, 0.25f, TextureAtlasBuilder.TILE_METAL)
        mesh.addRoundedDome(0.0f, 2.18f, -18.28f, 0.12f, 0.10f, 0.12f, 3, 8, 1f, 0.94f, 0.80f, TextureAtlasBuilder.TILE_LAMP_GLOW)

        val lampGroundY = BackyardTerrain.heightAt(-2.05f, -11.8f)
        mesh.addTaperedCylinder(-2.05f, lampGroundY - 0.02f, -11.8f, 0.19f, 0.13f, 0.22f, 8, 0.18f, 0.20f, 0.22f, TextureAtlasBuilder.TILE_METAL)
        mesh.addCylinder(-2.05f, lampGroundY + 0.19f, -11.8f, 0.075f, 1.92f, 8, 0.22f, 0.24f, 0.26f, TextureAtlasBuilder.TILE_METAL)
        mesh.addCylinder(-2.05f, lampGroundY + 1.12f, -11.8f, 0.105f, 0.045f, 8, 0.28f, 0.30f, 0.34f, TextureAtlasBuilder.TILE_METAL)
        mesh.addTaperedCylinder(-2.05f, lampGroundY + 2.08f, -11.8f, 0.08f, 0.17f, 0.09f, 8, 0.22f, 0.24f, 0.26f, TextureAtlasBuilder.TILE_METAL)
        mesh.addTaperedCylinder(-2.05f, lampGroundY + 2.16f, -11.8f, 0.145f, 0.115f, 0.26f, 8, 1f, 0.94f, 0.78f, TextureAtlasBuilder.TILE_LAMP_GLOW)
        for (mx in listOf(-0.125f, 0.125f)) {
            for (mz in listOf(-0.125f, 0.125f)) {
                addBox(-2.05f + mx - 0.015f, lampGroundY + 2.15f, -11.8f + mz - 0.015f, -2.05f + mx + 0.015f, lampGroundY + 2.43f, -11.8f + mz + 0.015f, TextureAtlasBuilder.TILE_METAL, TINT_IRON_FENCE, collide = false)
            }
        }
        mesh.addTaperedCylinder(-2.05f, lampGroundY + 2.42f, -11.8f, 0.22f, 0.04f, 0.13f, 8, 0.20f, 0.22f, 0.24f, TextureAtlasBuilder.TILE_METAL)
        mesh.addTaperedCylinder(-2.05f, lampGroundY + 2.54f, -11.8f, 0.03f, 0.005f, 0.10f, 6, 0.78f, 0.64f, 0.26f, TextureAtlasBuilder.TILE_METAL)
        colliders.add(Aabb(-2.19f, 0.0f, -11.94f, -1.91f, 2.65f, -11.66f))

        // Backyard Tool Shed (extended South to -12.0f for the underground Basement-to-Shed cellar hatch bay!)
        addWallX(-10.52f, -6.08f, -17.4f, 0.0f, 2.55f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD)
        addWallX(-10.52f, -6.08f, -12.0f, 0.0f, 2.55f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD)
        addWallZ(-10.4f, -17.4f, -12.0f, 0.0f, 2.55f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD)
        addWallZ(-6.2f, -17.4f, -12.0f, 0.0f, 2.55f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, doorMinZ = -15.9f, doorMaxZ = -14.5f, doorTopY = 2.20f)
        mesh.addThreshold(-6.34f, -6.06f, -15.9f, -14.5f, 0.0f, materialId = TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addPitchedGableRoof(
            cx = -8.3f, eaveY = 2.55f, cz = -14.7f,
            halfW = 2.45f, halfD = 3.00f, ridgeHeight = 0.85f,
            roofMatId = TextureAtlasBuilder.MAT_ROOF_SHINGLE, gableMatId = TextureAtlasBuilder.TILE_MAHOGANY
        )
        addHollowCabinetUnit(-10.2f, 0.0f, -17.2f, -9.1f, 0.84f, -14.0f, openFace = "EAST", bodyTile = TextureAtlasBuilder.MAT_OAK_FURNITURE, bodyTint = TINT_OAK_WOOD, midShelfY = 0.42f)
        val shedToolboxDrawer = DrawerEntity("drawer_shed_toolbox", "Shed Toolbox Drawer", Vec3(-9.41f, 0.62f, -14.9f), 0.62f, 0.20f, 1.15f, Vec3(1f, 0f, 0f), maxSlide = 0.40f, woodColor = TINT_OAK_WOOD)
        drawers.add(shedToolboxDrawer)
        addDrawerBaySupport(shedToolboxDrawer, -10.2f, 0.0f, -17.2f, -9.1f, 0.84f, -14.0f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_DARK_WOOD, TINT_OAK_WOOD)
        cabinets.add(DoorEntity("cab_shed_bench", "Shed Storage Cabinet", Vec3(-9.10f, 0.05f, -17.0f), 1.18f, 0.72f, 0.045f, -90f, 20f, woodColor = TINT_OAK_WOOD))
        addBox(-10.28f, 2.48f, -15.54f, -6.32f, 2.60f, -15.26f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        addCeilingPendantLamp(-8.30f, 2.48f, -15.40f)

        // =========================================================================
        // 6B. BASEMENT → TOOL SHED NATURAL ROUNDED UNDERGROUND PASSAGE
        // =========================================================================
        // Organic arched earthen crawl tunnel leaving Basement West wall (x=-6.0, z=-6.45..-5.35, y=-3.0..-1.72),
        // curving smoothly North beneath backyard soil and climbing on a continuous gravel slope into the Tool Shed.
        val tunMinX = -8.24f
        val tunMaxX = -7.16f
        val tunMidX = (tunMinX + tunMaxX) * 0.5f // -7.70f
        val tunMinZFlat = -9.20f
        val tunBendMinZ = -6.45f
        val tunBendMaxZ = -5.35f
        val tunFloorY = -3.00f
        val tunCeilY = -1.72f // 1.28m crawl clearance (blocks standing 1.85m, fits crouching 1.05m)
        val rampMidZ = -12.05f
        val rampMidY = -1.62f
        val rampTopZ = -13.85f
        val hatchEdgeZ = -14.15f
        val rampTopY = 0.00f

        // Exact collision floor supports & continuous smooth StairRamps (NO stairs/steps anywhere!)
        floors.add(FloorSupport(tunMinX - 0.08f, -5.90f, tunBendMinZ - 0.06f, tunBendMaxZ + 0.06f, tunFloorY))
        floors.add(FloorSupport(tunMinX - 0.08f, tunMaxX + 0.08f, tunMinZFlat - 0.08f, tunBendMinZ + 0.08f, tunFloorY))
        stairs.add(
            StairRamp(
                minX = tunMinX - 0.06f, maxX = tunMaxX + 0.06f,
                zSouth = tunMinZFlat, yAtSouth = tunFloorY,
                zNorth = rampMidZ, yAtNorth = rampMidY,
                containMinZ = rampMidZ, containMaxZ = tunMinZFlat + 0.12f
            )
        )
        stairs.add(
            StairRamp(
                minX = tunMinX - 0.06f, maxX = tunMaxX + 0.06f,
                zSouth = rampMidZ, yAtSouth = rampMidY,
                zNorth = rampTopZ, yAtNorth = rampTopY,
                containMinZ = rampTopZ - 0.10f, containMaxZ = rampMidZ
            )
        )

        // Invisible collision walls & low crouch-only ceilings matching the full tunnel envelope
        colliders.add(Aabb(tunMinX - 0.16f, tunFloorY, tunMinZFlat, tunMinX, tunCeilY + 0.16f, tunBendMaxZ + 0.16f))
        losBlockers.add(Aabb(tunMinX - 0.16f, tunFloorY, tunMinZFlat, tunMinX, tunCeilY + 0.16f, tunBendMaxZ + 0.16f))
        colliders.add(Aabb(tunMinX, tunFloorY, tunBendMaxZ, -6.12f, tunCeilY + 0.16f, tunBendMaxZ + 0.16f))
        losBlockers.add(Aabb(tunMinX, tunFloorY, tunBendMaxZ, -6.12f, tunCeilY + 0.16f, tunBendMaxZ + 0.16f))
        colliders.add(Aabb(tunMaxX, tunFloorY, tunBendMinZ - 0.16f, -6.12f, tunCeilY + 0.16f, tunBendMinZ))
        losBlockers.add(Aabb(tunMaxX, tunFloorY, tunBendMinZ - 0.16f, -6.12f, tunCeilY + 0.16f, tunBendMinZ))
        colliders.add(Aabb(tunMaxX, tunFloorY, tunMinZFlat, tunMaxX + 0.16f, tunCeilY + 0.16f, tunBendMinZ - 0.16f))
        losBlockers.add(Aabb(tunMaxX, tunFloorY, tunMinZFlat, tunMaxX + 0.16f, tunCeilY + 0.16f, tunBendMinZ - 0.16f))
        // Flat crouch ceilings (y=-1.72.. -1.56)
        colliders.add(Aabb(tunMinX, tunCeilY, tunBendMinZ, -6.12f, tunCeilY + 0.16f, tunBendMaxZ))
        losBlockers.add(Aabb(tunMinX, tunCeilY, tunBendMinZ, -6.12f, tunCeilY + 0.16f, tunBendMaxZ))
        colliders.add(Aabb(tunMinX, tunCeilY, tunMinZFlat, tunMaxX, tunCeilY + 0.16f, tunBendMinZ))
        losBlockers.add(Aabb(tunMinX, tunCeilY, tunMinZFlat, tunMaxX, tunCeilY + 0.16f, tunBendMinZ))

        // Sloped tunnel collision envelope (pure invisible colliders/losBlockers so visual shell stays 100% organic!)
        val segBCollCount = 8
        for (i in 0 until segBCollCount) {
            val t0 = i.toFloat() / segBCollCount
            val t1 = (i + 1).toFloat() / segBCollCount
            val z0 = tunMinZFlat + (rampMidZ - tunMinZFlat) * t0
            val z1 = tunMinZFlat + (rampMidZ - tunMinZFlat) * t1
            val y1 = tunFloorY + (rampMidY - tunFloorY) * t1
            val ceilBot = y1 + 1.34f
            colliders.add(Aabb(tunMinX - 0.16f, y1 - 0.35f, z1, tunMinX, ceilBot + 0.16f, z0))
            colliders.add(Aabb(tunMaxX, y1 - 0.35f, z1, tunMaxX + 0.16f, ceilBot + 0.16f, z0))
            colliders.add(Aabb(tunMinX, ceilBot, z1, tunMaxX, ceilBot + 0.16f, z0))
            losBlockers.add(Aabb(tunMinX, ceilBot, z1, tunMaxX, ceilBot + 0.16f, z0))
        }
        val segCCollCount = 8
        for (i in 0 until segCCollCount) {
            val t0 = i.toFloat() / segCCollCount
            val t1 = (i + 1).toFloat() / segCCollCount
            val z0 = rampMidZ + (rampTopZ - rampMidZ) * t0
            val z1 = rampMidZ + (rampTopZ - rampMidZ) * t1
            val y1 = rampMidY + (rampTopY - rampMidY) * t1
            val ceilBot = (y1 + 1.38f).coerceAtMost(1.36f)
            colliders.add(Aabb(tunMinX - 0.16f, y1 - 0.35f, z1, tunMinX, 1.48f, z0))
            colliders.add(Aabb(tunMaxX, y1 - 0.35f, z1, tunMaxX + 0.16f, 1.48f, z0))
            colliders.add(Aabb(tunMinX, ceilBot, z1, tunMaxX, ceilBot + 0.16f, z0))
            losBlockers.add(Aabb(tunMinX, ceilBot, z1, tunMaxX, ceilBot + 0.16f, z0))
        }
        // Shed hatch entry mouth crouch-height lintel collider (z=-14.27..-13.85)
        colliders.add(Aabb(tunMinX - 0.16f, 0.00f, hatchEdgeZ - 0.12f, tunMinX, 1.48f, rampTopZ))
        colliders.add(Aabb(tunMaxX, 0.00f, hatchEdgeZ - 0.12f, tunMaxX + 0.16f, 1.48f, rampTopZ))
        colliders.add(Aabb(tunMinX - 0.16f, 1.35f, hatchEdgeZ - 0.12f, tunMaxX + 0.16f, 1.48f, rampTopZ))
        losBlockers.add(Aabb(tunMinX - 0.16f, 1.35f, hatchEdgeZ - 0.12f, tunMaxX + 0.16f, 1.48f, rampTopZ))

        // Build smooth continuous organic centerline stations from Basement West wall -> bend -> smooth slope -> Shed mouth
        class TunnelStation(
            val cx: Float, val cy: Float, val cz: Float,
            val tx: Float, val tz: Float,
            val arcS: Float,
            val portalFade: Float
        )
        val stations = ArrayList<TunnelStation>(48)
        var accS = 0f
        fun pushStation(cx: Float, cy: Float, cz: Float, tx: Float, tz: Float, portalFade: Float) {
            if (stations.isNotEmpty()) {
                val prev = stations.last()
                val dx = cx - prev.cx
                val dy = cy - prev.cy
                val dz = cz - prev.cz
                accS += kotlin.math.sqrt(dx * dx + dy * dy + dz * dz)
            }
            val tLen = kotlin.math.sqrt(tx * tx + tz * tz).coerceAtLeast(1e-4f)
            stations.add(TunnelStation(cx, cy, cz, tx / tLen, tz / tLen, accS, portalFade))
        }
        // 1) Basement West wall straight lead-in (-6.00 -> -6.62, z=-5.90, y=-3.00)
        for (i in 0..3) {
            val f = i / 3f
            pushStation(-6.00f + (-6.62f - (-6.00f)) * f, tunFloorY, -5.90f, -1f, 0f, f.coerceIn(0f, 1f))
        }
        // 2) Smooth quarter-circle earthen elbow curving West -> North (center -6.62, -6.98, radius 1.08m)
        val bendCx = -6.62f
        val bendCz = -6.98f
        val bendR = 1.08f
        val bendSteps = 10
        for (i in 1..bendSteps) {
            val a = (Math.PI * 0.5 * i / bendSteps).toFloat() // 0 -> PI/2
            val sx = bendCx - kotlin.math.sin(a) * bendR
            val sz = bendCz + kotlin.math.cos(a) * bendR
            val tx = -kotlin.math.cos(a)
            val tz = -kotlin.math.sin(a)
            pushStation(sx, tunFloorY, sz, tx, tz, 1f)
        }
        // 3) Flat North lead into the continuous slope (-6.98 -> -9.20, y=-3.00)
        for (i in 1..7) {
            val f = i / 7f
            pushStation(tunMidX, tunFloorY, bendCz + (tunMinZFlat - bendCz) * f, 0f, -1f, 1f)
        }
        // 4) Smooth continuous underground ramp Segment B (-9.20..-12.05, y=-3.00..-1.62)
        for (i in 1..10) {
            val f = i / 10f
            val cz = tunMinZFlat + (rampMidZ - tunMinZFlat) * f
            val cy = tunFloorY + (rampMidY - tunFloorY) * f
            pushStation(tunMidX, cy, cz, 0f, -1f, 1f)
        }
        // 5) Smooth continuous upper gravel slope Segment C (-12.05..-13.85, y=-1.62..0.00)
        for (i in 1..9) {
            val f = i / 9f
            val cz = rampMidZ + (rampTopZ - rampMidZ) * f
            val cy = rampMidY + (rampTopY - rampMidY) * f
            pushStation(tunMidX, cy, cz, 0f, -1f, 1f - (f * 0.35f).coerceIn(0f, 0.35f))
        }
        // 6) Shed hatch mouth level landing (-13.85..-14.18, y=0.00)
        for (i in 1..2) {
            val f = i / 2f
            pushStation(tunMidX, rampTopY, rampTopZ + (hatchEdgeZ - 0.03f - rampTopZ) * f, 0f, -1f, (1f - f) * 0.4f)
        }

        val earthBucket = mesh.bucket(TextureAtlasBuilder.MAT_MUD_SOIL)
        val gravelBucket = mesh.bucket(TextureAtlasBuilder.MAT_GRAVEL_PATH)
        val archHalfW = 0.62f
        val archWallH = 1.34f
        val archSegs = 14
        val floorCols = 5

        fun dirtBump(s: Float, ang: Float, fade: Float): Float {
            val b = kotlin.math.sin(s * 3.7f + ang * 3.0f) * 0.038f +
                kotlin.math.cos(s * 7.1f - ang * 5.0f) * 0.024f +
                kotlin.math.sin(s * 11.9f + ang * 2.0f) * 0.015f
            return b * fade
        }
        fun gravelFloorBump(x: Float, z: Float, endFade: Float): Float {
            val b = kotlin.math.sin(x * 7.8f + z * 5.2f) * 0.016f +
                kotlin.math.cos(x * 11.3f - z * 8.7f) * 0.011f +
                kotlin.math.sin(z * 14.1f + x * 3.4f) * 0.007f
            return b * endFade
        }

        val ringCount = stations.size
        val vxArch = FloatArray(ringCount * (archSegs + 1))
        val vyArch = FloatArray(ringCount * (archSegs + 1))
        val vzArch = FloatArray(ringCount * (archSegs + 1))
        val nxArch = FloatArray(ringCount * (archSegs + 1))
        val nyArch = FloatArray(ringCount * (archSegs + 1))
        val nzArch = FloatArray(ringCount * (archSegs + 1))
        val shadeArch = FloatArray(ringCount * (archSegs + 1))

        val vxFloor = FloatArray(ringCount * (floorCols + 1))
        val vyFloor = FloatArray(ringCount * (floorCols + 1))
        val vzFloor = FloatArray(ringCount * (floorCols + 1))
        val shadeFloor = FloatArray(ringCount * (floorCols + 1))

        for (i in 0 until ringCount) {
            val st = stations[i]
            // Right vector R = T x U = (-tz, 0, tx)
            val rx = -st.tz
            val rz = st.tx
            val rowOff = i * (archSegs + 1)
            for (j in 0..archSegs) {
                val u = j.toFloat() / archSegs
                val theta = (u * Math.PI).toFloat() // 0 = right wall base, PI/2 = apex, PI = left wall base
                val ct = kotlin.math.cos(theta)
                val sn = kotlin.math.sin(theta)
                // Taper organic bump near floor edges & portal mouths so floor meets arch walls watertightly
                val floorTaper = kotlin.math.sin(theta).coerceIn(0f, 1f)
                val bump = dirtBump(st.arcS, theta, st.portalFade * (0.35f + 0.65f * floorTaper))
                val hw = archHalfW + bump * 0.85f
                val hh = archWallH + bump * 0.72f
                // Slight natural horseshoe rounding (walls bow out modestly near waist height)
                val localX = ct * hw
                val localY = (if (sn > 0f) kotlin.math.sqrt(sn) * 0.35f + sn * 0.65f else 0f) * hh
                val px = st.cx + rx * localX
                val py = st.cy + localY - (if (j == 0 || j == archSegs) 0.03f else 0f)
                val pz = st.cz + rz * localX
                vxArch[rowOff + j] = px
                vyArch[rowOff + j] = py
                vzArch[rowOff + j] = pz
                // Inward radial normal with slight rocky variation
                val bumpN = kotlin.math.cos(st.arcS * 6.5f + theta * 5.0f) * 0.22f * st.portalFade
                val inX = -rx * ct + rx * bumpN * 0.3f
                val inY = -sn + bumpN * 0.25f
                val inZ = -rz * ct + rz * bumpN * 0.3f
                val invLen = 1f / kotlin.math.sqrt(inX * inX + inY * inY + inZ * inZ).coerceAtLeast(1e-4f)
                nxArch[rowOff + j] = inX * invLen
                nyArch[rowOff + j] = inY * invLen
                nzArch[rowOff + j] = inZ * invLen
                // Subtle AO darkening toward the floor corners and warm earthen variation
                val ao = 0.56f + 0.28f * sn + dirtBump(st.arcS * 1.4f, theta + 0.7f, 1f) * 2.2f
                shadeArch[rowOff + j] = ao.coerceIn(0.38f, 0.88f)
            }

            val fOff = i * (floorCols + 1)
            for (k in 0..floorCols) {
                val u = k.toFloat() / floorCols // 0 = left (-rx), 1 = right (+rx)
                val centered = (u * 2f - 1f)
                val xLocal = centered * (archHalfW + 0.04f)
                val px = st.cx + rx * xLocal
                val pz = st.cz + rz * xLocal
                val edgeCup = centered * centered * 0.018f
                val b = gravelFloorBump(px, pz, st.portalFade)
                vxFloor[fOff + k] = px
                vyFloor[fOff + k] = st.cy + b + edgeCup
                vzFloor[fOff + k] = pz
                shadeFloor[fOff + k] = (0.76f + b * 4.5f - edgeCup * 4.0f).coerceIn(0.55f, 0.94f)
            }
        }

        // Emit rounded bumpy earthen arch walls & ceiling (strictly inward-facing CCW winding)
        for (i in 0 until ringCount - 1) {
            val s0 = stations[i].arcS * 0.85f
            val s1 = stations[i + 1].arcS * 0.85f
            val r0 = i * (archSegs + 1)
            val r1 = (i + 1) * (archSegs + 1)
            for (j in 0 until archSegs) {
                val v0 = j.toFloat() / archSegs * 2.4f
                val v1 = (j + 1).toFloat() / archSegs * 2.4f
                val i00 = r0 + j
                val i01 = r0 + j + 1
                val i11 = r1 + j + 1
                val i10 = r1 + j
                val sh00 = shadeArch[i00]
                val sh01 = shadeArch[i01]
                val sh11 = shadeArch[i11]
                val sh10 = shadeArch[i10]
                earthBucket.addQuadWithNormals(
                    vxArch[i00], vyArch[i00], vzArch[i00], nxArch[i00], nyArch[i00], nzArch[i00], s0, v0, sh00 * 0.82f, sh00 * 0.68f, sh00 * 0.56f,
                    vxArch[i01], vyArch[i01], vzArch[i01], nxArch[i01], nyArch[i01], nzArch[i01], s0, v1, sh01 * 0.82f, sh01 * 0.68f, sh01 * 0.56f,
                    vxArch[i11], vyArch[i11], vzArch[i11], nxArch[i11], nyArch[i11], nzArch[i11], s1, v1, sh11 * 0.82f, sh11 * 0.68f, sh11 * 0.56f,
                    vxArch[i10], vyArch[i10], vzArch[i10], nxArch[i10], nyArch[i10], nzArch[i10], s1, v0, sh10 * 0.82f, sh10 * 0.68f, sh10 * 0.56f
                )
            }

            // Emit continuous sloped backyard gravel floor (strictly upward +Y CCW winding)
            val f0 = i * (floorCols + 1)
            val f1 = (i + 1) * (floorCols + 1)
            for (k in 0 until floorCols) {
                val u0 = k.toFloat() / floorCols * 1.15f
                val u1 = (k + 1).toFloat() / floorCols * 1.15f
                val k00 = f0 + k
                val k01 = f0 + k + 1
                val k11 = f1 + k + 1
                val k10 = f1 + k
                val g00 = shadeFloor[k00]
                val g01 = shadeFloor[k01]
                val g11 = shadeFloor[k11]
                val g10 = shadeFloor[k10]
                gravelBucket.addQuadWithNormals(
                    vxFloor[k00], vyFloor[k00], vzFloor[k00], 0f, 1f, 0f, u0, s0, g00 * 0.92f, g00 * 0.90f, g00 * 0.86f,
                    vxFloor[k01], vyFloor[k01], vzFloor[k01], 0f, 1f, 0f, u1, s0, g01 * 0.92f, g01 * 0.90f, g01 * 0.86f,
                    vxFloor[k11], vyFloor[k11], vzFloor[k11], 0f, 1f, 0f, u1, s1, g11 * 0.92f, g11 * 0.90f, g11 * 0.86f,
                    vxFloor[k10], vyFloor[k10], vzFloor[k10], 0f, 1f, 0f, u0, s1, g10 * 0.92f, g10 * 0.90f, g10 * 0.86f
                )
            }
        }

        // Seamless arched earthen portal collar framing the Basement West wall opening (faces +X into Basement)
        val bOff = 0
        val bOuterZ0 = -6.54f
        val bOuterZ1 = -5.26f
        val bOuterTopY = -1.62f
        val bX = -6.11f
        for (j in 0 until archSegs) {
            val i0 = bOff + j
            val i1 = bOff + j + 1
            val a0 = j.toFloat() / archSegs
            val a1 = (j + 1).toFloat() / archSegs
            val ox0 = bOuterZ1 + (bOuterZ0 - bOuterZ1) * a0
            val ox1 = bOuterZ1 + (bOuterZ0 - bOuterZ1) * a1
            val oy0 = if (a0 in 0.16f..0.84f) bOuterTopY else tunFloorY + (bOuterTopY - tunFloorY) * (if (a0 < 0.16f) a0 / 0.16f else (1f - a0) / 0.16f)
            val oy1 = if (a1 in 0.16f..0.84f) bOuterTopY else tunFloorY + (bOuterTopY - tunFloorY) * (if (a1 < 0.16f) a1 / 0.16f else (1f - a1) / 0.16f)
            earthBucket.addQuadWithNormals(
                bX, vyArch[i0], vzArch[i0], 1f, 0f, 0f, a0, 0f, 0.56f, 0.46f, 0.38f,
                bX, vyArch[i1], vzArch[i1], 1f, 0f, 0f, a1, 0f, 0.56f, 0.46f, 0.38f,
                bX, oy1, ox1, 1f, 0f, 0f, a1, 0.35f, 0.48f, 0.39f, 0.32f,
                bX, oy0, ox0, 1f, 0f, 0f, a0, 0.35f, 0.48f, 0.39f, 0.32f
            )
        }

        // Solid Shed-to-Tunnel earthen portal surround & enclosing mound (faces -Z into Shed + solid outer walls/roof so ZERO see-through!)
        val sOff = (ringCount - 1) * (archSegs + 1)
        val shedFaceZ = hatchEdgeZ - 0.03f
        val shedCollarMinX = tunMinX - 0.26f
        val shedCollarMaxX = tunMaxX + 0.26f
        val shedCollarTopY = 1.48f
        val shedBackZ = rampMidZ - 0.05f
        for (j in 0 until archSegs) {
            val i0 = sOff + j
            val i1 = sOff + j + 1
            val a0 = j.toFloat() / archSegs
            val a1 = (j + 1).toFloat() / archSegs
            val ox0 = shedCollarMaxX + (shedCollarMinX - shedCollarMaxX) * a0
            val ox1 = shedCollarMaxX + (shedCollarMinX - shedCollarMaxX) * a1
            val oy0 = if (a0 in 0.18f..0.82f) shedCollarTopY else (shedCollarTopY * (if (a0 < 0.18f) a0 / 0.18f else (1f - a0) / 0.18f))
            val oy1 = if (a1 in 0.18f..0.82f) shedCollarTopY else (shedCollarTopY * (if (a1 < 0.18f) a1 / 0.18f else (1f - a1) / 0.18f))
            // Front portal collar facing North (-Z) directly toward player inside Tool Shed
            earthBucket.addQuadWithNormals(
                vxArch[i0], vyArch[i0], shedFaceZ, 0f, 0f, -1f, a0, 0f, 0.56f, 0.46f, 0.38f,
                vxArch[i1], vyArch[i1], shedFaceZ, 0f, 0f, -1f, a1, 0f, 0.56f, 0.46f, 0.38f,
                ox1, oy1, shedFaceZ, 0f, 0f, -1f, a1, 0.4f, 0.46f, 0.37f, 0.30f,
                ox0, oy0, shedFaceZ, 0f, 0f, -1f, a0, 0.4f, 0.46f, 0.37f, 0.30f
            )
            // Back side of collar ring facing South (+Z) so zero backface peeking from the South wall
            earthBucket.addQuadWithNormals(
                ox0, oy0, shedFaceZ + 0.18f, 0f, 0f, 1f, a0, 0.4f, 0.42f, 0.34f, 0.28f,
                ox1, oy1, shedFaceZ + 0.18f, 0f, 0f, 1f, a1, 0.4f, 0.42f, 0.34f, 0.28f,
                vxArch[i1], vyArch[i1], shedFaceZ + 0.18f, 0f, 0f, 1f, a1, 0f, 0.50f, 0.40f, 0.33f,
                vxArch[i0], vyArch[i0], shedFaceZ + 0.18f, 0f, 0f, 1f, a0, 0f, 0.50f, 0.40f, 0.33f
            )
        }
        // Solid outer earthen casing walls, back endwall, and dirt cap placed strictly outside archHalfW (zero intrusion!)
        addBox(shedCollarMinX, -0.25f, shedFaceZ, tunMidX - archHalfW - 0.02f, shedCollarTopY, shedBackZ, TextureAtlasBuilder.MAT_MUD_SOIL, Triple(0.56f, 0.46f, 0.38f), collide = false)
        addBox(tunMidX + archHalfW + 0.02f, -0.25f, shedFaceZ, shedCollarMaxX, shedCollarTopY, shedBackZ, TextureAtlasBuilder.MAT_MUD_SOIL, Triple(0.56f, 0.46f, 0.38f), collide = false)
        addBox(shedCollarMinX, shedCollarTopY - 0.12f, shedFaceZ, shedCollarMaxX, shedCollarTopY, shedBackZ, TextureAtlasBuilder.MAT_MUD_SOIL, Triple(0.52f, 0.42f, 0.34f), collide = false)
        addBox(shedCollarMinX, -0.25f, shedBackZ - 0.14f, shedCollarMaxX, shedCollarTopY, shedBackZ + 0.02f, TextureAtlasBuilder.MAT_MUD_SOIL, Triple(0.48f, 0.39f, 0.32f), collide = false)
        // Flush low gravel threshold strip meeting shed dirt floor seamlessly at z=-14.22..-14.15
        gravelBucket.addQuadWithNormals(
            tunMinX - 0.06f, 0.004f, shedFaceZ - 0.08f, 0f, 1f, 0f, 0f, 0f, 0.78f, 0.76f, 0.72f,
            tunMaxX + 0.06f, 0.004f, shedFaceZ - 0.08f, 0f, 1f, 0f, 1.1f, 0f, 0.78f, 0.76f, 0.72f,
            tunMaxX + 0.06f, 0.002f, shedFaceZ + 0.06f, 0f, 1f, 0f, 1.1f, 0.25f, 0.76f, 0.74f, 0.70f,
            tunMinX - 0.06f, 0.002f, shedFaceZ + 0.06f, 0f, 1f, 0f, 0f, 0.25f, 0.76f, 0.74f, 0.70f
        )

        // Subtle glowing caged amber bulkhead bulbs tucked along the upper rounded ceiling
        mesh.addRoundedDome(-7.70f, tunCeilY - 0.04f, -5.90f, 0.065f, 0.045f, 0.065f, 3, 8, 1.0f, 0.90f, 0.72f, TextureAtlasBuilder.TILE_LAMP_GLOW)
        mesh.addRoundedDome(-7.70f, -1.00f, -10.65f, 0.065f, 0.045f, 0.065f, 3, 8, 1.0f, 0.90f, 0.72f, TextureAtlasBuilder.TILE_LAMP_GLOW)
        mesh.addRoundedDome(-7.70f, 1.28f, -13.55f, 0.062f, 0.042f, 0.062f, 3, 8, 1.0f, 0.88f, 0.68f, TextureAtlasBuilder.TILE_LAMP_GLOW)

        // Well (X: 5.5, Z: -14.5) — Seamless Watertight Cut-Stone Masonry Shaft (ZERO overlapping blocks / zero z-fighting!)
        val wellCx = 5.5f
        val wellCz = -14.5f
        val wellSegs = 16
        val stoneWellBucket = mesh.bucket(TextureAtlasBuilder.TILE_BASEMENT_STONE)

        fun emitWellRingWall(
            rBot: Float, yBot: Float,
            rTop: Float, yTop: Float,
            shadeBot: Float, shadeTop: Float,
            inward: Boolean,
            vBot: Float, vTop: Float
        ) {
            for (seg in 0 until wellSegs) {
                val a0 = (2.0 * Math.PI * seg / wellSegs).toFloat()
                val a1 = (2.0 * Math.PI * (seg + 1) / wellSegs).toFloat()
                val c0 = kotlin.math.cos(a0); val s0 = kotlin.math.sin(a0)
                val c1 = kotlin.math.cos(a1); val s1 = kotlin.math.sin(a1)
                val x0b = wellCx + c0 * rBot; val z0b = wellCz + s0 * rBot
                val x1b = wellCx + c1 * rBot; val z1b = wellCz + s1 * rBot
                val x0t = wellCx + c0 * rTop; val z0t = wellCz + s0 * rTop
                val x1t = wellCx + c1 * rTop; val z1t = wellCz + s1 * rTop
                val nx0 = if (inward) -c0 else c0; val nz0 = if (inward) -s0 else s0
                val nx1 = if (inward) -c1 else c1; val nz1 = if (inward) -s1 else s1
                val u0 = seg.toFloat() / wellSegs * 4f
                val u1 = (seg + 1).toFloat() / wellSegs * 4f
                if (inward) {
                    stoneWellBucket.addQuadWithNormals(
                        x0b, yBot, z0b, nx0, 0f, nz0, u0, vBot, shadeBot * 0.88f, shadeBot * 0.92f, shadeBot * 1.00f,
                        x1b, yBot, z1b, nx1, 0f, nz1, u1, vBot, shadeBot * 0.88f, shadeBot * 0.92f, shadeBot * 1.00f,
                        x1t, yTop, z1t, nx1, 0f, nz1, u1, vTop, shadeTop * 0.92f, shadeTop * 0.95f, shadeTop * 1.02f,
                        x0t, yTop, z0t, nx0, 0f, nz0, u0, vTop, shadeTop * 0.92f, shadeTop * 0.95f, shadeTop * 1.02f
                    )
                } else {
                    stoneWellBucket.addQuadWithNormals(
                        x0t, yTop, z0t, nx0, 0f, nz0, u0, vTop, shadeTop * 0.96f, shadeTop * 0.96f, shadeTop * 1.00f,
                        x1t, yTop, z1t, nx1, 0f, nz1, u1, vTop, shadeTop * 0.96f, shadeTop * 0.96f, shadeTop * 1.00f,
                        x1b, yBot, z1b, nx1, 0f, nz1, u1, vBot, shadeBot * 0.94f, shadeBot * 0.94f, shadeBot * 0.98f,
                        x0b, yBot, z0b, nx0, 0f, nz0, u0, vBot, shadeBot * 0.94f, shadeBot * 0.94f, shadeBot * 0.98f
                    )
                }
            }
        }

        fun emitWellAnnulus(rInner: Float, rOuter: Float, y: Float, shade: Float, upward: Boolean) {
            val ny = if (upward) 1f else -1f
            for (seg in 0 until wellSegs) {
                val a0 = (2.0 * Math.PI * seg / wellSegs).toFloat()
                val a1 = (2.0 * Math.PI * (seg + 1) / wellSegs).toFloat()
                val c0 = kotlin.math.cos(a0); val s0 = kotlin.math.sin(a0)
                val c1 = kotlin.math.cos(a1); val s1 = kotlin.math.sin(a1)
                val xi0 = wellCx + c0 * rInner; val zi0 = wellCz + s0 * rInner
                val xi1 = wellCx + c1 * rInner; val zi1 = wellCz + s1 * rInner
                val xo0 = wellCx + c0 * rOuter; val zo0 = wellCz + s0 * rOuter
                val xo1 = wellCx + c1 * rOuter; val zo1 = wellCz + s1 * rOuter
                val u0 = seg.toFloat() / wellSegs * 4f
                val u1 = (seg + 1).toFloat() / wellSegs * 4f
                if (upward) {
                    stoneWellBucket.addQuadWithNormals(
                        xi0, y, zi0, 0f, ny, 0f, u0, 0f, shade * 0.96f, shade * 0.96f, shade,
                        xi1, y, zi1, 0f, ny, 0f, u1, 0f, shade * 0.96f, shade * 0.96f, shade,
                        xo1, y, zo1, 0f, ny, 0f, u1, 0.45f, shade * 0.96f, shade * 0.96f, shade,
                        xo0, y, zo0, 0f, ny, 0f, u0, 0.45f, shade * 0.96f, shade * 0.96f, shade
                    )
                } else {
                    stoneWellBucket.addQuadWithNormals(
                        xi0, y, zi0, 0f, ny, 0f, u0, 0f, shade * 0.72f, shade * 0.72f, shade * 0.76f,
                        xo0, y, zo0, 0f, ny, 0f, u0, 0.45f, shade * 0.72f, shade * 0.72f, shade * 0.76f,
                        xo1, y, zo1, 0f, ny, 0f, u1, 0.45f, shade * 0.72f, shade * 0.72f, shade * 0.76f,
                        xi1, y, zi1, 0f, ny, 0f, u1, 0f, shade * 0.72f, shade * 0.72f, shade * 0.76f
                    )
                }
            }
        }

        // Inner shaft descending smoothly to -3.80m (3 clean stacked courses, shared seams, zero overlap)
        emitWellRingWall(0.65f, -3.80f, 0.65f, -2.20f, 0.12f, 0.24f, inward = true, vBot = 3.6f, vTop = 2.4f)
        emitWellRingWall(0.65f, -2.20f, 0.65f, -0.60f, 0.24f, 0.44f, inward = true, vBot = 2.4f, vTop = 1.2f)
        emitWellRingWall(0.65f, -0.60f, 0.65f, 0.99f, 0.44f, 0.68f, inward = true, vBot = 1.2f, vTop = 0.0f)
        // Outer plinth collar (-0.04..0.16), beveled main stone drum with recessed mortar groove (0.16..0.88), overhanging coping rim (0.88..0.99)
        emitWellRingWall(0.95f, -0.04f, 0.94f, 0.16f, 0.68f, 0.74f, inward = false, vBot = 0.0f, vTop = 0.35f)
        emitWellAnnulus(0.86f, 0.94f, 0.16f, 0.76f, upward = true)
        emitWellRingWall(0.86f, 0.16f, 0.86f, 0.50f, 0.78f, 0.83f, inward = false, vBot = 0.35f, vTop = 0.90f)
        emitWellRingWall(0.86f, 0.50f, 0.83f, 0.515f, 0.62f, 0.56f, inward = false, vBot = 0.90f, vTop = 0.95f)
        emitWellRingWall(0.83f, 0.515f, 0.83f, 0.535f, 0.54f, 0.54f, inward = false, vBot = 0.95f, vTop = 1.00f)
        emitWellRingWall(0.83f, 0.535f, 0.86f, 0.55f, 0.56f, 0.66f, inward = false, vBot = 1.00f, vTop = 1.05f)
        emitWellRingWall(0.86f, 0.55f, 0.86f, 0.88f, 0.84f, 0.88f, inward = false, vBot = 1.05f, vTop = 1.65f)
        emitWellAnnulus(0.86f, 0.94f, 0.88f, 0.74f, upward = false)
        emitWellRingWall(0.94f, 0.88f, 0.94f, 0.99f, 0.90f, 0.94f, inward = false, vBot = 0.0f, vTop = 0.25f)
        emitWellAnnulus(0.65f, 0.94f, 0.99f, 0.94f, upward = true)
        // Deep dark water disc strictly inside shaft radius (0.642 < 0.65)
        mesh.addCylinder(wellCx, -3.55f, wellCz, 0.642f, 0.06f, 16, 0.04f, 0.08f, 0.13f, TextureAtlasBuilder.TILE_WHITE_SOLID)

        // Chamfered upright oak posts seated cleanly on coping top (y=0.99f) + knee braces + iron windlass bearings + crossbeam + shingled gable roof
        mesh.addChamferedBox(4.68f, 0.992f, -14.57f, 4.82f, 2.18f, -14.43f, bevel = 0.014f, r = TINT_DARK_WOOD.first, g = TINT_DARK_WOOD.second, b = TINT_DARK_WOOD.third, materialId = TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addChamferedBox(6.18f, 0.992f, -14.57f, 6.32f, 2.18f, -14.43f, bevel = 0.014f, r = TINT_DARK_WOOD.first, g = TINT_DARK_WOOD.second, b = TINT_DARK_WOOD.third, materialId = TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addOrientedBox(4.97f, 2.00f, -14.50f, hx = 0.042f, hy = 0.25f, hz = 0.042f, rollDeg = -45f, r = TINT_OAK_WOOD.first, g = TINT_OAK_WOOD.second, b = TINT_OAK_WOOD.third, materialId = TextureAtlasBuilder.MAT_OAK_FURNITURE)
        mesh.addOrientedBox(6.03f, 2.00f, -14.50f, hx = 0.042f, hy = 0.25f, hz = 0.042f, rollDeg = 45f, r = TINT_OAK_WOOD.first, g = TINT_OAK_WOOD.second, b = TINT_OAK_WOOD.third, materialId = TextureAtlasBuilder.MAT_OAK_FURNITURE)
        addBox(4.822f, 1.92f, -14.55f, 4.864f, 2.04f, -14.45f, TextureAtlasBuilder.TILE_METAL, TINT_CHROME, collide = false)
        addBox(6.136f, 1.92f, -14.55f, 6.178f, 2.04f, -14.45f, TextureAtlasBuilder.TILE_METAL, TINT_CHROME, collide = false)
        addBox(4.62f, 2.182f, -14.59f, 6.38f, 2.276f, -14.41f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        mesh.addPitchedGableRoof(
            cx = wellCx, eaveY = 2.28f, cz = wellCz,
            halfW = 1.06f, halfD = 0.78f, ridgeHeight = 0.58f,
            roofMatId = TextureAtlasBuilder.MAT_ROOF_SHINGLE, gableMatId = TextureAtlasBuilder.TILE_MAHOGANY
        )
        // Ring collider capped at stone coping height (0.99f) so downward raycasts into the raised bucket never get occluded
        colliders.add(Aabb(4.56f, 0.0f, -15.44f, 6.44f, 0.99f, -13.56f))
        colliders.add(Aabb(4.66f, 0.99f, -14.60f, 4.85f, 2.30f, -14.40f))
        colliders.add(Aabb(6.15f, 0.99f, -14.60f, 6.34f, 2.30f, -14.40f))
        val well = WellEntity(
            interactBox = Aabb(4.52f, 0.0f, -15.48f, 6.48f, 2.35f, -13.52f),
            bucketItemSpot = Vec3(5.5f, 1.024f, -14.50f)
        )

        fun addBackyardTree(tx: Float, tz: Float, height: Float) {
            val baseY = BackyardTerrain.heightAt(tx, tz) - 0.025f
            mesh.addTaperedCylinder(tx, baseY, tz, 0.28f, 0.16f, height + 0.03f, 10, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.MAT_BARK_PINE)
            mesh.addTaperedCylinder(tx, baseY + height - 0.55f, tz, 1.38f, 0.42f, 1.25f, 10, 0.58f, 0.68f, 0.54f, TextureAtlasBuilder.TILE_FOLIAGE)
            mesh.addTaperedCylinder(tx, baseY + height + 0.35f, tz, 0.96f, 0.12f, 1.15f, 10, 0.64f, 0.74f, 0.58f, TextureAtlasBuilder.TILE_FOLIAGE)
            colliders.add(Aabb(tx - 0.32f, 0.0f, tz - 0.32f, tx + 0.32f, baseY + height, tz + 0.32f))
        }
        addBackyardTree(-3.6f, -16.4f, 2.6f)
        addBackyardTree(9.2f, -12.4f, 2.9f)
        addBackyardTree(-9.6f, -11.1f, 2.4f)
        val benchY = BackyardTerrain.heightAt(2.0f, -16.95f)
        mesh.addChamferedBox(1.10f, benchY, -17.30f, 2.90f, benchY + 0.45f, -16.60f, bevel = 0.02f, r = TINT_OAK_WOOD.first, g = TINT_OAK_WOOD.second, b = TINT_OAK_WOOD.third, materialId = TextureAtlasBuilder.MAT_OAK_FURNITURE)
        mesh.addChamferedBox(1.12f, benchY + 0.445f, -17.305f, 2.88f, benchY + 0.96f, -17.15f, bevel = 0.02f, r = TINT_OAK_WOOD.first, g = TINT_OAK_WOOD.second, b = TINT_OAK_WOOD.third, materialId = TextureAtlasBuilder.MAT_OAK_FURNITURE)
        colliders.add(Aabb(1.10f, benchY, -17.30f, 2.90f, benchY + 0.96f, -16.60f))

        // =========================================================================
        // 6C. SCARY NIGHT VIEW: HAUNTED MOONLIT PINE FOREST, FOG & OUTER IRON FENCE
        // =========================================================================
        // Outer dark forest floor extending beyond Front Porch (+Z), Backyard (-Z), and Manor sides
        addBox(-30.0f, -0.35f, 9.6f, 30.0f, -0.14f, 32.0f, TextureAtlasBuilder.TILE_FOLIAGE, TINT_NIGHT_TURF, collide = false)
        addBox(-30.0f, -0.35f, -33.0f, 30.0f, -0.14f, -18.6f, TextureAtlasBuilder.TILE_FOLIAGE, TINT_NIGHT_TURF, collide = false)
        addBox(-30.0f, -0.35f, -18.6f, -11.6f, -0.14f, 9.6f, TextureAtlasBuilder.TILE_FOLIAGE, TINT_NIGHT_TURF, collide = false)
        addBox(11.6f, -0.35f, -18.6f, 30.0f, -0.14f, 9.6f, TextureAtlasBuilder.TILE_FOLIAGE, TINT_NIGHT_TURF, collide = false)

        // Distant spiked wrought-iron perimeter fence with stone piers visible from Upper Balcony (+Z ~ 21)
        for (fx in listOf(-14.0f, -9.5f, -5.0f, -1.6f, 1.6f, 5.0f, 9.5f, 14.0f)) {
            addBox(fx - 0.24f, -0.138f, 20.8f, fx + 0.24f, 2.35f, 21.25f, TextureAtlasBuilder.TILE_BASEMENT_STONE, Triple(0.55f, 0.57f, 0.62f), collide = false)
            addBox(fx - 0.30f, 2.32f, 20.74f, fx + 0.30f, 2.48f, 21.31f, TextureAtlasBuilder.TILE_BASEMENT_STONE, Triple(0.62f, 0.64f, 0.70f), collide = false)
        }
        addBox(-14.2f, 0.35f, 20.96f, -1.6f, 0.44f, 21.04f, TextureAtlasBuilder.TILE_METAL, TINT_IRON_FENCE, collide = false)
        addBox(-14.2f, 1.75f, 20.96f, -1.6f, 1.84f, 21.04f, TextureAtlasBuilder.TILE_METAL, TINT_IRON_FENCE, collide = false)
        addBox(1.6f, 0.35f, 20.96f, 14.2f, 0.44f, 21.04f, TextureAtlasBuilder.TILE_METAL, TINT_IRON_FENCE, collide = false)
        addBox(1.6f, 1.75f, 20.96f, 14.2f, 1.84f, 21.04f, TextureAtlasBuilder.TILE_METAL, TINT_IRON_FENCE, collide = false)
        var picketX = -13.6f
        while (picketX <= 13.7f) {
            if (kotlin.math.abs(picketX) > 1.75f) {
                addBox(picketX - 0.035f, -0.138f, 20.97f, picketX + 0.035f, 2.18f, 21.03f, TextureAtlasBuilder.TILE_METAL, TINT_IRON_FENCE, collide = false)
            }
            picketX += 0.65f
        }

        // Layered tall haunted pine trees framing the moonlit horizon from Balcony & Backyard
        fun addHauntedPine(px: Float, pz: Float, scale: Float) {
            val trunkH = 3.2f * scale
            mesh.addTaperedCylinder(px, -0.15f, pz, 0.24f * scale, 0.10f * scale, trunkH, 7, 0.56f, 0.46f, 0.38f, TextureAtlasBuilder.MAT_BARK_PINE)
            mesh.addTaperedCylinder(px, 1.5f * scale, pz, 1.55f * scale, 0.45f * scale, 2.4f * scale, 8, TINT_PINE_NEEDLES.first, TINT_PINE_NEEDLES.second, TINT_PINE_NEEDLES.third, TextureAtlasBuilder.TILE_FOLIAGE)
            mesh.addTaperedCylinder(px, 3.1f * scale, pz, 1.25f * scale, 0.28f * scale, 2.2f * scale, 8, TINT_PINE_NEEDLES.first * 1.1f, TINT_PINE_NEEDLES.second * 1.1f, TINT_PINE_NEEDLES.third * 1.1f, TextureAtlasBuilder.TILE_FOLIAGE)
            mesh.addTaperedCylinder(px, 4.6f * scale, pz, 0.88f * scale, 0.04f * scale, 2.1f * scale, 8, TINT_PINE_NEEDLES.first * 1.2f, TINT_PINE_NEEDLES.second * 1.2f, TINT_PINE_NEEDLES.third * 1.2f, TextureAtlasBuilder.TILE_FOLIAGE)
        }
        val balconyPines = listOf(
            Triple(-16.0f, 15.8f, 1.2f), Triple(-12.5f, 17.5f, 1.35f), Triple(-9.2f, 16.0f, 1.1f),
            Triple(-6.8f, 19.2f, 1.4f), Triple(-4.2f, 23.0f, 1.55f), Triple(-10.8f, 23.5f, 1.45f),
            Triple(-1.5f, 25.2f, 1.25f), Triple(1.8f, 26.0f, 1.3f), Triple(5.2f, 23.2f, 1.55f),
            Triple(7.8f, 18.8f, 1.35f), Triple(10.6f, 16.2f, 1.15f), Triple(13.8f, 17.8f, 1.4f),
            Triple(17.2f, 15.5f, 1.25f), Triple(-14.5f, -21.8f, 1.35f), Triple(-9.8f, -23.5f, 1.45f),
            Triple(-5.4f, -24.2f, 1.3f), Triple(5.6f, -23.8f, 1.4f), Triple(10.4f, -22.5f, 1.3f),
            Triple(15.2f, -21.0f, 1.25f)
        )
        for ((px, pz, sc) in balconyPines) {
            addHauntedPine(px, pz, sc)
        }

        // Low drifting mist ribbons floating among the distant pines
        addBox(-19.0f, 0.14f, 15.8f, 19.0f, 0.18f, 19.8f, TextureAtlasBuilder.TILE_WHITE_SOLID, TINT_MIST, collide = false)
        addBox(-22.0f, 0.55f, 21.8f, 22.0f, 0.59f, 25.5f, TextureAtlasBuilder.TILE_WHITE_SOLID, TINT_MIST, collide = false)
        addBox(-18.0f, 0.18f, -25.5f, 18.0f, 0.22f, -21.5f, TextureAtlasBuilder.TILE_WHITE_SOLID, TINT_MIST, collide = false)

        // =========================================================================
        // 6C-2. VICTORIAN MANOR EXTERIOR ARCHITECTURE (ROOF, CHIMNEYS, COLUMNS, LIT WINDOWS)
        // =========================================================================
        val stoneTrimTint = Triple(0.58f, 0.59f, 0.62f)
        // Stone Foundation Skirt around entire manor (flush outside exterior walls, clear of doorways)
        addBox(-11.76f, -0.35f, -9.26f, -0.86f, 0.36f, -9.124f, TextureAtlasBuilder.TILE_BASEMENT_STONE, stoneTrimTint, collide = false)
        addBox(0.86f, -0.35f, -9.26f, 11.76f, 0.36f, -9.124f, TextureAtlasBuilder.TILE_BASEMENT_STONE, stoneTrimTint, collide = false)
        addBox(-11.76f, -0.35f, 9.624f, -0.86f, 0.36f, 9.76f, TextureAtlasBuilder.TILE_BASEMENT_STONE, stoneTrimTint, collide = false)
        addBox(0.86f, -0.35f, 9.624f, 11.76f, 0.36f, 9.76f, TextureAtlasBuilder.TILE_BASEMENT_STONE, stoneTrimTint, collide = false)
        addBox(-11.76f, -0.35f, -9.26f, -11.624f, 0.36f, 9.76f, TextureAtlasBuilder.TILE_BASEMENT_STONE, stoneTrimTint, collide = false)
        addBox(11.624f, -0.35f, -9.26f, 11.76f, 0.36f, 9.76f, TextureAtlasBuilder.TILE_BASEMENT_STONE, stoneTrimTint, collide = false)

        // Horizontal Stone & Timber Belt Cornice separating 1st & 2nd floor + Upper Roof Eaves (zero wall/doorway overlap)
        for (bandY in listOf(2.86f, 5.98f)) {
            addBox(-11.78f, bandY, -9.28f, 11.78f, bandY + 0.16f, -9.124f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
            if (bandY < 3.5f) {
                addBox(-11.78f, bandY, 9.624f, -0.86f, bandY + 0.16f, 9.78f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
                addBox(0.86f, bandY, 9.624f, 11.78f, bandY + 0.16f, 9.78f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
            } else {
                addBox(-11.78f, bandY, 9.624f, 11.78f, bandY + 0.16f, 9.78f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
            }
            addBox(-11.78f, bandY, -9.28f, -11.624f, bandY + 0.16f, 9.78f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
            addBox(11.624f, bandY, -9.28f, 11.78f, bandY + 0.16f, 9.78f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        }

        // 4 Corner Stone Quoin Pilasters
        for (cx in listOf(-11.54f, 11.54f)) {
            for (cz in listOf(-9.04f, 9.54f)) {
                addBox(cx - 0.24f, -0.35f, cz - 0.24f, cx + 0.24f, 6.18f, cz + 0.24f, TextureAtlasBuilder.TILE_BASEMENT_STONE, stoneTrimTint, collide = false)
            }
        }

        // Grand Victorian Pitched Gable Roof seated tightly onto the 2nd Floor wall cornice (zero side/front gaps)
        // Flush inner timber frieze sealing the top of the front (+Z), back (-Z), and side walls directly into the roof base
        addBox(-11.78f, 5.96f, 9.48f, 11.78f, 6.22f, 9.80f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        addBox(-11.78f, 5.96f, -9.30f, 11.78f, 6.22f, -8.98f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        addBox(-11.80f, 5.96f, -9.30f, -11.50f, 6.22f, 9.80f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        addBox(11.50f, 5.96f, -9.30f, 11.80f, 6.22f, 9.80f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        // Also seal the full overhang box between the cornice top and roof soffit (front/back eaves)
        addBox(-12.22f, 6.08f, 9.62f, 12.22f, 6.18f, 10.38f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        addBox(-12.22f, 6.08f, -9.88f, 12.22f, 6.18f, -9.12f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        mesh.addPitchedGableRoof(
            cx = 0.0f, eaveY = 6.14f, cz = 0.25f,
            halfW = 12.25f, halfD = 10.15f, ridgeHeight = 3.45f,
            roofMatId = TextureAtlasBuilder.MAT_ROOF_SHINGLE,
            gableMatId = TextureAtlasBuilder.TILE_MAHOGANY,
            roofTint = Triple(0.84f, 0.80f, 0.82f),
            gableTint = Triple(0.62f, 0.50f, 0.44f)
        )
        // Two Tall Masonry Chimneys with Stone Caps rising above the Manor Roofline (base above ceiling slab y=6.25f)
        addBox(-11.35f, 6.30f, 4.35f, -10.15f, 10.40f, 5.75f, TextureAtlasBuilder.TILE_FIREPLACE_BRICK, tintExtBrick, collide = false)
        addBox(-11.48f, 10.35f, 4.22f, -10.02f, 10.58f, 5.88f, TextureAtlasBuilder.TILE_BASEMENT_STONE, stoneTrimTint, collide = false)
        addBox(7.65f, 6.30f, -8.35f, 8.95f, 9.75f, -7.15f, TextureAtlasBuilder.TILE_FIREPLACE_BRICK, tintExtBrick, collide = false)
        addBox(7.52f, 9.70f, -8.48f, 9.08f, 9.92f, -7.02f, TextureAtlasBuilder.TILE_BASEMENT_STONE, stoneTrimTint, collide = false)

        // Front Porch Structural Columns Supporting the Upper Balcony + Peaked Balcony Canopy
        for (px in listOf(-3.12f, -1.65f, 1.65f, 3.12f)) {
            mesh.addTaperedCylinder(px, 0.0f, 12.42f, 0.16f, 0.12f, 2.80f, 10, stoneTrimTint.first, stoneTrimTint.second, stoneTrimTint.third, TextureAtlasBuilder.TILE_BASEMENT_STONE)
            addBox(px - 0.20f, 0.0f, 12.22f, px + 0.20f, 0.24f, 12.62f, TextureAtlasBuilder.TILE_BASEMENT_STONE, stoneTrimTint, collide = false)
            addBox(px - 0.20f, 2.74f, 12.22f, px + 0.20f, 2.90f, 12.62f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        }
        // Front Porch (ceiling-mounted under Balcony slab), Backyard Porch (wall bracket), & Upper Balcony (wall bracket) Lanterns
        mesh.addTaperedCylinder(0.0f, 2.74f, 9.95f, 0.045f, 0.10f, 0.07f, 10, 0.22f, 0.22f, 0.25f, TextureAtlasBuilder.TILE_METAL)
        mesh.addCylinder(0.0f, 2.46f, 9.95f, 0.025f, 0.34f, 6, 0.2f, 0.2f, 0.22f, TextureAtlasBuilder.TILE_METAL)
        mesh.addTaperedCylinder(0.0f, 2.44f, 9.95f, 0.15f, 0.055f, 0.09f, 10, 0.22f, 0.22f, 0.25f, TextureAtlasBuilder.TILE_METAL)
        mesh.addRoundedDome(0.0f, 2.38f, 9.95f, 0.13f, 0.14f, 0.13f, 3, 8, 1.0f, 0.88f, 0.62f, TextureAtlasBuilder.TILE_LAMP_GLOW)

        addBox(-0.08f, 2.54f, -9.16f, 0.08f, 2.78f, -9.08f, TextureAtlasBuilder.TILE_METAL, Triple(0.20f, 0.20f, 0.22f), collide = false)
        addBox(-0.03f, 2.66f, -9.38f, 0.03f, 2.72f, -9.11f, TextureAtlasBuilder.TILE_METAL, Triple(0.20f, 0.20f, 0.22f), collide = false)
        mesh.addCylinder(0.0f, 2.47f, -9.35f, 0.022f, 0.24f, 6, 0.2f, 0.2f, 0.22f, TextureAtlasBuilder.TILE_METAL)
        mesh.addTaperedCylinder(0.0f, 2.44f, -9.35f, 0.15f, 0.055f, 0.09f, 10, 0.22f, 0.22f, 0.25f, TextureAtlasBuilder.TILE_METAL)
        mesh.addRoundedDome(0.0f, 2.38f, -9.35f, 0.13f, 0.14f, 0.13f, 3, 8, 1.0f, 0.88f, 0.62f, TextureAtlasBuilder.TILE_LAMP_GLOW)

        addBox(-0.07f, 5.75f, 9.58f, 0.07f, 5.96f, 9.65f, TextureAtlasBuilder.TILE_METAL, Triple(0.20f, 0.20f, 0.22f), collide = false)
        addBox(-0.03f, 5.84f, 9.60f, 0.03f, 5.90f, 9.98f, TextureAtlasBuilder.TILE_METAL, Triple(0.20f, 0.20f, 0.22f), collide = false)
        mesh.addCylinder(0.0f, 5.71f, 9.95f, 0.022f, 0.18f, 6, 0.2f, 0.2f, 0.22f, TextureAtlasBuilder.TILE_METAL)
        mesh.addTaperedCylinder(0.0f, 5.69f, 9.95f, 0.14f, 0.05f, 0.08f, 10, 0.22f, 0.22f, 0.25f, TextureAtlasBuilder.TILE_METAL)
        mesh.addRoundedDome(0.0f, 5.65f, 9.95f, 0.12f, 0.13f, 0.12f, 3, 8, 1.0f, 0.88f, 0.62f, TextureAtlasBuilder.TILE_LAMP_GLOW)

        // Helper for Recessed Warm-Lit Mullioned Exterior Windows (never z-fighting against walls)
        fun addExteriorWindowZ(cx: Float, bottomY: Float, zWallOuter: Float, facingNorth: Boolean, w: Float = 1.38f, h: Float = 1.56f) {
            val dir = if (facingNorth) -1f else 1f
            val z0 = minOf(zWallOuter, zWallOuter + dir * 0.09f)
            val z1 = maxOf(zWallOuter, zWallOuter + dir * 0.09f)
            val hw = w * 0.5f
            // Walnut frame & protruding stone sill
            addBox(cx - hw - 0.10f, bottomY - 0.10f, z0, cx + hw + 0.10f, bottomY, z1 + dir * 0.04f, TextureAtlasBuilder.TILE_BASEMENT_STONE, stoneTrimTint, collide = false)
            addBox(cx - hw - 0.08f, bottomY + h, z0, cx + hw + 0.08f, bottomY + h + 0.12f, z1 + dir * 0.03f, TextureAtlasBuilder.TILE_BASEMENT_STONE, stoneTrimTint, collide = false)
            val paneZ = zWallOuter + dir * 0.045f
            val wb = mesh.bucket(TextureAtlasBuilder.MAT_EXT_WINDOW_GLOW)
            if (facingNorth) {
                wb.addQuad(
                    cx + hw, bottomY, paneZ, 0f, 1f,
                    cx - hw, bottomY, paneZ, 1f, 1f,
                    cx - hw, bottomY + h, paneZ, 1f, 0f,
                    cx + hw, bottomY + h, paneZ, 0f, 0f,
                    0f, 0f, -1f, 1f, 1f, 1f
                )
            } else {
                wb.addQuad(
                    cx - hw, bottomY, paneZ, 0f, 1f,
                    cx + hw, bottomY, paneZ, 1f, 1f,
                    cx + hw, bottomY + h, paneZ, 1f, 0f,
                    cx - hw, bottomY + h, paneZ, 0f, 0f,
                    0f, 0f, 1f, 1f, 1f, 1f
                )
            }
        }
        // Backyard-facing warm windows (North exterior wall, Z = -9.12)
        for (wx in listOf(-8.6f, -4.8f, 4.8f, 8.6f)) {
            addExteriorWindowZ(wx, 0.92f, -9.12f, facingNorth = true)
            addExteriorWindowZ(wx, 3.85f, -9.12f, facingNorth = true)
        }
        // Front-facing warm windows (South exterior wall, Z = 9.62)
        for (wx in listOf(-8.6f, -5.6f, 5.6f, 8.6f)) {
            addExteriorWindowZ(wx, 0.92f, 9.62f, facingNorth = false)
            addExteriorWindowZ(wx, 3.85f, 9.62f, facingNorth = false)
        }

        // =========================================================================
        // 6D. NATURAL 360-DEGREE INFINITE-LOOKING NIGHT SKY SPHERE
        // =========================================================================
        val skyBucket = mesh.bucket(TextureAtlasBuilder.MAT_NIGHT_SKY)
        val skyRadius = 110.0f
        val azSegs = 32
        val elRings = 12
        val minPhi = Math.toRadians(-18.0)
        val maxPhi = Math.toRadians(90.0)
        for (ring in 0 until elRings) {
            val phi0 = minPhi + (maxPhi - minPhi) * (ring.toDouble() / elRings)
            val phi1 = minPhi + (maxPhi - minPhi) * ((ring + 1).toDouble() / elRings)
            val y0 = (kotlin.math.sin(phi0) * skyRadius).toFloat()
            val y1 = (kotlin.math.sin(phi1) * skyRadius).toFloat()
            val r0 = (kotlin.math.cos(phi0) * skyRadius).toFloat()
            val r1 = (kotlin.math.cos(phi1) * skyRadius).toFloat()
            val v0 = 1.0f - (ring.toFloat() / elRings)
            val v1 = 1.0f - ((ring + 1).toFloat() / elRings)
            for (seg in 0 until azSegs) {
                val a0 = (2.0 * Math.PI * seg / azSegs).toFloat()
                val a1 = (2.0 * Math.PI * (seg + 1) / azSegs).toFloat()
                val u0 = seg.toFloat() / azSegs
                val u1 = (seg + 1).toFloat() / azSegs
                val x00 = kotlin.math.cos(a0) * r0; val z00 = kotlin.math.sin(a0) * r0
                val x10 = kotlin.math.cos(a1) * r0; val z10 = kotlin.math.sin(a1) * r0
                val x01 = kotlin.math.cos(a0) * r1; val z01 = kotlin.math.sin(a0) * r1
                val x11 = kotlin.math.cos(a1) * r1; val z11 = kotlin.math.sin(a1) * r1
                val midA = (a0 + a1) * 0.5f
                val nx = -kotlin.math.cos(midA)
                val nz = -kotlin.math.sin(midA)
                if (ring == elRings - 1) {
                    skyBucket.addTri(
                        x00, y0, z00, u0, v0,
                        x10, y0, z10, u1, v0,
                        0f, skyRadius, 0f, (u0 + u1) * 0.5f, 0f,
                        0f, -1f, 0f, 1f, 1f, 1f
                    )
                } else {
                    skyBucket.addQuad(
                        x00, y0, z00, u0, v0,
                        x10, y0, z10, u1, v0,
                        x11, y1, z11, u1, v1,
                        x01, y1, z01, u0, v1,
                        nx, -0.35f, nz, 1f, 1f, 1f
                    )
                }
            }
        }

        val alarmWireBox = Aabb(0.76f, 1.05f, 9.16f, 1.16f, 1.72f, 9.52f)

        // =========================================================================
        // 7. DOORS (Rendered in HouseRenderer with dedicated 6-Panel Wood & Iron Gate textures)
        // =========================================================================
        doors.add(DoorEntity("door_front_exit", "Front Exit Door", Vec3(-0.75f, 0.0f, 9.5f), 1.5f, 2.285f, 0.10f, 0f, -95f, lockType = DoorLockType.FRONT_EXIT, woodColor = Triple(0.74f, 0.48f, 0.38f)))
        doors.add(DoorEntity("door_backyard_gate", "Backyard Gate", Vec3(-0.95f, 0.0f, -18.50f), 1.90f, 2.235f, 0.10f, 0f, 95f, lockType = DoorLockType.BACKYARD_GATE, woodColor = Triple(0.56f, 0.60f, 0.65f)))
        doors.add(DoorEntity("door_backyard", "Backyard Door", Vec3(-0.75f, 0.0f, -9.0f), 1.5f, 2.285f, 0.08f, 0f, 95f, woodColor = TINT_DARK_WOOD))
        doors.add(DoorEntity("door_shed", "Tool Shed Door", Vec3(-6.2f, 0.0f, -15.9f), 1.4f, 2.185f, 0.08f, 90f, 185f, woodColor = TINT_WARM_WOOD))
        doors.add(DoorEntity("door_living", "Living Room Door", Vec3(-3.2f, 0.0f, 4.6f), 1.5f, 2.285f, 0.08f, -90f, -185f, woodColor = TINT_WARM_WOOD))
        doors.add(DoorEntity("door_kitchen", "Kitchen Door", Vec3(3.2f, 0.0f, 4.6f), 1.5f, 2.285f, 0.08f, -90f, 5f, woodColor = TINT_WARM_WOOD))
        doors.add(DoorEntity("door_bathroom", "Bathroom Door", Vec3(-3.2f, 0.0f, -4.2f), 1.5f, 2.285f, 0.08f, -90f, -185f, woodColor = TINT_OAK_WOOD))
        doors.add(DoorEntity("door_study", "Study Door", Vec3(6.3f, 0.0f, 1.2f), 1.5f, 2.285f, 0.08f, 0f, 95f, woodColor = TINT_DARK_WOOD))
        doors.add(DoorEntity("door_basement", "Basement Door", Vec3(1.22f, 0.0f, -0.9f), 1.64f, 2.285f, 0.08f, 0f, -95f, woodColor = TINT_DARK_WOOD))
        doors.add(DoorEntity("door_safe", "Iron Safe", Vec3(10.1f, 0.14f, -1.68f), 1.06f, 1.12f, 0.08f, -90f, -185f, lockType = DoorLockType.SAFE_DOOR, woodColor = Triple(0.55f, 0.58f, 0.62f)))
        doors.add(DoorEntity("door_master_bed", "Master Bedroom Door", Vec3(-4.6f, 3.0f, 4.6f), 1.5f, 2.285f, 0.08f, -90f, -185f, woodColor = TINT_WARM_WOOD))
        doors.add(DoorEntity("door_guest_bed", "Guest Bedroom Door", Vec3(4.6f, 3.0f, 4.6f), 1.5f, 2.285f, 0.08f, -90f, 5f, woodColor = TINT_WARM_WOOD))
        doors.add(DoorEntity("door_nursery", "Nursery Door", Vec3(-4.6f, 3.0f, -4.6f), 1.5f, 2.285f, 0.08f, -90f, -185f, woodColor = TINT_DARK_WOOD))
        doors.add(DoorEntity("door_attic", "Attic Workshop Door", Vec3(4.6f, 3.0f, -4.6f), 1.5f, 2.285f, 0.08f, -90f, 5f, woodColor = TINT_DARK_WOOD))
        doors.add(DoorEntity("door_balcony", "Upper Balcony Door", Vec3(-0.75f, 3.0f, 9.5f), 1.5f, 2.285f, 0.08f, 0f, -95f, woodColor = TINT_DARK_WOOD))

        // =========================================================================
        // 8. FULL-HOUSE SEEDED ITEMS (Escape Keys/Tools + Defense + Pickable Decor Props)
        // =========================================================================
        val rng = Random(seed)
        val drawerLongAxisX = drawers.associate { it.id to (it.width >= it.depth) }
        val drawerById = drawers.associateBy { it.id }

        data class SpawnSlot(
            val containerId: String?,
            val x: Float,
            val surfaceY: Float,
            val z: Float,
            val size: ContainerSize,
            val longAxisIsX: Boolean = false
        )

        fun drawerSlot(id: String): SpawnSlot {
            val dr = drawerById.getValue(id)
            // Center slightly toward the pull-out front half so opened drawers display items cleanly
            val frontBias = 0.04f
            return SpawnSlot(
                containerId = id,
                x = dr.basePos.x + dr.slideDir.x * frontBias,
                surfaceY = dr.basePos.y - dr.height * 0.5f + 0.035f,
                z = dr.basePos.z + dr.slideDir.z * frontBias,
                size = ContainerSize.DRAWER,
                longAxisIsX = drawerLongAxisX[id] ?: false
            )
        }

        fun canItemFit(type: ItemType, size: ContainerSize): Boolean = when (size) {
            ContainerSize.DRAWER -> type !in setOf(
                ItemType.CROWBAR, ItemType.WRENCH, ItemType.TABLE_LAMP,
                ItemType.VINTAGE_RADIO, ItemType.BRASS_CANDLESTICK, ItemType.METAL_KETTLE
            )
            ContainerSize.WELL_BUCKET -> type !in setOf(
                ItemType.CROWBAR, ItemType.WRENCH, ItemType.TABLE_LAMP,
                ItemType.VINTAGE_RADIO, ItemType.BRASS_CANDLESTICK, ItemType.METAL_KETTLE
            )
            ContainerSize.SMALL_CUPBOARD -> type !in setOf(
                ItemType.CROWBAR, ItemType.WRENCH, ItemType.TABLE_LAMP,
                ItemType.VINTAGE_RADIO, ItemType.BRASS_CANDLESTICK
            )
            ContainerSize.MEDIUM_CUPBOARD -> type !in setOf(
                ItemType.TABLE_LAMP, ItemType.VINTAGE_RADIO, ItemType.BRASS_CANDLESTICK
            )
            ContainerSize.LARGE_CUPBOARD, ContainerSize.SAFE, ContainerSize.TABLETOP -> true
        }

        fun createFlushItem(
            id: String,
            type: ItemType,
            slot: SpawnSlot,
            chargesRemaining: Int = type.maxCharges
        ): WorldItem {
            val isTight = slot.size == ContainerSize.DRAWER || slot.size == ContainerSize.WELL_BUCKET
            val spec = type.physicsSpec()
            val alignsLengthAlongX = slot.longAxisIsX
            // Crowbar & Shock Taser roll 90 deg around Z -> longest axis along local X (yaw=0 -> X, yaw=90 -> Z).
            // Pitch-90 items (Wrench, Pliers, Keys, Fuse) rotate local Y onto local Z -> yaw=90 -> X, yaw=0 -> Z.
            val baseYaw = when {
                type == ItemType.VINTAGE_RADIO -> if (alignsLengthAlongX) 0f else 90f
                type == ItemType.CROWBAR || type == ItemType.SHOCK_TASER -> if (alignsLengthAlongX) 0f else 90f
                spec.tippedPitchDeg > 1f -> if (alignsLengthAlongX) 90f else 0f
                else -> 0f
            }
            val jitter = when (slot.size) {
                ContainerSize.DRAWER, ContainerSize.WELL_BUCKET -> (rng.nextFloat() - 0.5f) * 14f
                ContainerSize.SMALL_CUPBOARD, ContainerSize.MEDIUM_CUPBOARD -> (rng.nextFloat() - 0.5f) * 18f
                else -> (rng.nextFloat() - 0.5f) * 32f
            }
            val yaw = ((baseYaw + jitter) % 360f + 360f) % 360f
            val rest = type.naturalSurfaceRestPose(
                surfaceY = slot.surfaceY,
                yawDeg = yaw,
                inTightContainer = isTight
            )
            return WorldItem(
                id = id,
                type = type,
                position = Vec3(slot.x, rest.offsetY, slot.z),
                containerId = slot.containerId,
                chargesRemaining = chargesRemaining,
                restYawDeg = rest.yawDeg,
                restPitchDeg = rest.pitchDeg,
                restRollDeg = rest.rollDeg
            )
        }

        val allKeyAndPropSlots = mutableListOf(
            // Drawers across every floor & shed (tight height ~0.13m: compact flat items only)
            drawerSlot("drawer_basement_bench"),
            drawerSlot("drawer_kitchen_1"),
            drawerSlot("drawer_kitchen_2"),
            drawerSlot("drawer_bath_vanity"),
            drawerSlot("drawer_study_desk"),
            drawerSlot("drawer_master_nightstand"),
            drawerSlot("drawer_guest_dresser"),
            drawerSlot("drawer_attic_bench"),
            drawerSlot("drawer_shed_toolbox"),
            // Cabinets across every floor & shed with true interior shelf Y, long axis & height class
            SpawnSlot("cab_foyer_console", 2.30f, 0.42f, 8.35f, ContainerSize.MEDIUM_CUPBOARD, longAxisIsX = false),
            SpawnSlot("cab_living_1", -4.00f, 0.38f, 7.95f, ContainerSize.SMALL_CUPBOARD, longAxisIsX = false),
            SpawnSlot("cab_living_2", -4.00f, 0.38f, 8.75f, ContainerSize.SMALL_CUPBOARD, longAxisIsX = false),
            SpawnSlot("cab_kitchen_1", 10.75f, 0.05f, 2.85f, ContainerSize.LARGE_CUPBOARD, longAxisIsX = false),
            SpawnSlot("cab_kitchen_sink", 10.75f, 0.05f, 6.65f, ContainerSize.LARGE_CUPBOARD, longAxisIsX = false),
            SpawnSlot("cab_kitchen_upper_1", 11.02f, 1.91f, 2.85f, ContainerSize.LARGE_CUPBOARD, longAxisIsX = false),
            SpawnSlot("cab_bath_vanity_l", -10.80f, 0.05f, -1.10f, ContainerSize.SMALL_CUPBOARD, longAxisIsX = false),
            SpawnSlot("cab_bath_vanity_r", -10.80f, 0.05f, 0.05f, ContainerSize.SMALL_CUPBOARD, longAxisIsX = false),
            SpawnSlot("cab_study_bookcase_l", 4.15f, 0.05f, -8.48f, ContainerSize.LARGE_CUPBOARD, longAxisIsX = true),
            SpawnSlot("cab_study_bookcase_r", 5.45f, 0.05f, -8.48f, ContainerSize.LARGE_CUPBOARD, longAxisIsX = true),
            SpawnSlot("cab_master_nightstand", -10.80f, 3.05f, 4.10f, ContainerSize.SMALL_CUPBOARD, longAxisIsX = false),
            SpawnSlot("cab_guest_dresser_l", 6.45f, 3.05f, 8.85f, ContainerSize.MEDIUM_CUPBOARD, longAxisIsX = true),
            SpawnSlot("cab_guest_dresser_r", 7.55f, 3.05f, 8.85f, ContainerSize.MEDIUM_CUPBOARD, longAxisIsX = true),
            SpawnSlot("cab_attic_bench", 10.65f, 3.05f, -7.25f, ContainerSize.MEDIUM_CUPBOARD, longAxisIsX = true),
            SpawnSlot("cab_shed_bench", -9.60f, 0.05f, -16.40f, ContainerSize.MEDIUM_CUPBOARD, longAxisIsX = false),
            // Iron Safe & Wishing Well Bucket
            SpawnSlot("door_safe", 10.70f, 0.14f, -1.15f, ContainerSize.SAFE, longAxisIsX = true),
            SpawnSlot("well_bucket", well.bucketItemSpot.x, well.bucketItemSpot.y, well.bucketItemSpot.z, ContainerSize.WELL_BUCKET, longAxisIsX = false),
            // Open furniture tabletops (true top surface Y)
            SpawnSlot(null, -8.70f, 0.46f, 5.45f, ContainerSize.TABLETOP, longAxisIsX = false),            // Living coffee table
            SpawnSlot(null, 7.15f, 0.76f, 5.20f, ContainerSize.TABLETOP, longAxisIsX = false),             // Kitchen dining table
            SpawnSlot(null, -7.60f, 3.76f, -2.50f, ContainerSize.TABLETOP, longAxisIsX = true),            // Nursery table
            SpawnSlot(null, 10.45f, 3.92f, -2.95f, ContainerSize.TABLETOP, longAxisIsX = false),           // Attic crate
            SpawnSlot(null, 5.10f, -2.10f, -2.00f, ContainerSize.TABLETOP, longAxisIsX = false),           // Cellar crate
            SpawnSlot(null, -6.80f, 3.76f, 7.50f, ContainerSize.TABLETOP, longAxisIsX = false),            // Master writing table
            SpawnSlot(null, 2.00f, benchY + 0.45f, -16.95f, ContainerSize.TABLETOP, longAxisIsX = true),   // Backyard bench
            SpawnSlot(null, -9.65f, 0.84f, -15.60f, ContainerSize.TABLETOP, longAxisIsX = false)           // Shed workbench top
        ).shuffled(rng)

        val usedIndices = HashSet<Int>(36)

        // Risk/Difficulty tiering for loot slots: Tier 3 (hardest/locked) > Tier 2 (upstairs/study/cellar/bath) > Tier 1 (easy ground floor)
        fun slotTier(slot: SpawnSlot): Int = when (slot.containerId) {
            "door_safe", "well_bucket", "drawer_basement_bench", "drawer_attic_bench",
            "cab_attic_bench", "cab_shed_bench", "drawer_shed_toolbox" -> 3

            "drawer_master_nightstand", "drawer_guest_dresser", "drawer_study_desk", "drawer_bath_vanity",
            "cab_master_nightstand", "cab_guest_dresser_l", "cab_guest_dresser_r",
            "cab_study_bookcase_l", "cab_study_bookcase_r", "cab_bath_vanity_l", "cab_bath_vanity_r" -> 2

            null -> when {
                slot.surfaceY < -1.0f || slot.x > 9.5f && slot.surfaceY > 3.0f -> 3
                slot.surfaceY > 2.5f || slot.z < -14.5f -> 2
                else -> 1
            }

            else -> 1
        }

        // Priority pools ordered so Iron Safe and Well ALWAYS hold real, high-value usable items (never empty, never mug/decor)
        val safeIdx = allKeyAndPropSlots.indexOfFirst { it.containerId == "door_safe" }
        val wellIdx = allKeyAndPropSlots.indexOfFirst { it.containerId == "well_bucket" }

        val remainingProgression = mutableListOf(
            "item_crowbar" to ItemType.CROWBAR,
            "item_wrench" to ItemType.WRENCH,
            "item_pliers" to ItemType.CUTTING_PLIERS,
            "item_padlock_key" to ItemType.PADLOCK_KEY,
            "item_fuse" to ItemType.FUSE,
            "item_gate_key" to ItemType.GATE_KEY,
            "item_taser" to ItemType.SHOCK_TASER,
            "item_pepper_spray" to ItemType.PEPPER_SPRAY
        ).shuffled(rng).toMutableList()

        // 1. Place SAFE_KEY strictly OUTSIDE both the Iron Safe and the Well across any fitting slot in the manor
        val safeKeyCandidates = allKeyAndPropSlots.indices.filter { idx ->
            idx != safeIdx && idx != wellIdx && canItemFit(ItemType.SAFE_KEY, allKeyAndPropSlots[idx].size)
        }
        val safeKeyIdx = safeKeyCandidates[rng.nextInt(safeKeyCandidates.size)]
        usedIndices.add(safeKeyIdx)
        items.add(createFlushItem("item_safe_key", ItemType.SAFE_KEY, allKeyAndPropSlots[safeKeyIdx]))

        // 2. Guarantee the IRON SAFE always contains a high-value usable escape or defense item
        if (safeIdx >= 0) {
            val safePickIdx = remainingProgression.indexOfFirst { (_, type) ->
                canItemFit(type, ContainerSize.SAFE) &&
                    type in setOf(
                        ItemType.CROWBAR, ItemType.WRENCH, ItemType.CUTTING_PLIERS,
                        ItemType.PADLOCK_KEY, ItemType.GATE_KEY, ItemType.FUSE, ItemType.SHOCK_TASER
                    )
            }
            if (safePickIdx >= 0) {
                val (itemId, itemType) = remainingProgression.removeAt(safePickIdx)
                usedIndices.add(safeIdx)
                items.add(createFlushItem(itemId, itemType, allKeyAndPropSlots[safeIdx]))
            }
        }

        // 3. Guarantee the WELL bucket always contains a real, usable compact escape/defense item (never porcelain mug/decor)
        if (wellIdx >= 0) {
            val wellPickIdx = remainingProgression.indexOfFirst { (_, type) ->
                canItemFit(type, ContainerSize.WELL_BUCKET) &&
                    type in setOf(
                        ItemType.PADLOCK_KEY, ItemType.GATE_KEY, ItemType.FUSE,
                        ItemType.CUTTING_PLIERS, ItemType.PEPPER_SPRAY
                    )
            }
            if (wellPickIdx >= 0) {
                val (itemId, itemType) = remainingProgression.removeAt(wellPickIdx)
                usedIndices.add(wellIdx)
                items.add(createFlushItem(itemId, itemType, allKeyAndPropSlots[wellIdx]))
            }
        }

        // 4. Randomize remaining usable escape/defense items broadly across ALL valid fitting slots in the house
        for ((itemId, itemType) in remainingProgression) {
            val fitting = allKeyAndPropSlots.indices.filter { idx ->
                idx !in usedIndices && canItemFit(itemType, allKeyAndPropSlots[idx].size)
            }
            if (fitting.isEmpty()) continue
            val slotIdx = fitting[rng.nextInt(fitting.size)]
            usedIndices.add(slotIdx)
            items.add(createFlushItem(itemId, itemType, allKeyAndPropSlots[slotIdx]))
        }

        // Always spawn pickable & throwable Table Lamps flush on bedside/hall/desk surfaces
        val lampSpots = listOf(
            "prop_lamp_foyer" to Vec3(2.35f, 0.822f, 8.35f),
            "prop_lamp_study_desk" to Vec3(8.50f, 0.762f, -6.40f),
            "prop_lamp_hallway" to Vec3(0.00f, 3.782f, 6.00f),
            "prop_lamp_master" to Vec3(-10.82f, 3.702f, 4.10f)
        )
        for ((lampId, lampPos) in lampSpots) {
            items.add(WorldItem(lampId, ItemType.TABLE_LAMP, lampPos, containerId = null))
        }

        // Sparingly populate decor props (~38% of open slots, capped kettles/mugs to reduce clutter)
        val allDecorPool = listOf(
            ItemType.VINTAGE_RADIO,
            ItemType.BRASS_CANDLESTICK,
            ItemType.METAL_KETTLE,
            ItemType.PORCELAIN_MUG
        )
        var kettleCount = 0
        var mugCount = 0
        var decorCounter = 0
        for (i in allKeyAndPropSlots.indices) {
            if (i in usedIndices) continue
            val slot = allKeyAndPropSlots[i]
            if (slot.size == ContainerSize.SAFE || slot.size == ContainerSize.WELL_BUCKET) continue
            if (rng.nextFloat() > 0.36f) continue
            val fittingPool = allDecorPool.filter { type ->
                canItemFit(type, slot.size) &&
                    !(type == ItemType.METAL_KETTLE && kettleCount >= 1) &&
                    !(type == ItemType.PORCELAIN_MUG && mugCount >= 2)
            }
            if (fittingPool.isEmpty()) continue
            val chosen = fittingPool[rng.nextInt(fittingPool.size)]
            if (chosen == ItemType.METAL_KETTLE) kettleCount++
            if (chosen == ItemType.PORCELAIN_MUG) mugCount++
            items.add(createFlushItem("prop_decor_${decorCounter++}", chosen, slot))
        }

        // Zero bear traps spawn at game start — Haseeb places them himself during patrol!

        // =========================================================================
        // 9. VERIFIED OBSTACLE-FREE HASEEB AI WAYPOINT NAVIGATION GRAPH (96 nodes)
        // =========================================================================
        val waypoints = listOf(
            WaypointNode(0, Vec3(0.0f, 0.0f, 6.2f), listOf(1, 2, 3, 37)),
            WaypointNode(1, Vec3(-2.0f, 0.0f, 5.3f), listOf(0, 3, 8, 43)),
            WaypointNode(2, Vec3(2.0f, 0.0f, 5.3f), listOf(0, 3, 35, 48)),
            WaypointNode(3, Vec3(0.1f, 0.0f, 1.5f), listOf(0, 1, 2, 6, 35)),
            WaypointNode(4, Vec3(-5.2f, 0.0f, 5.3f), listOf(24, 43, 44)),
            WaypointNode(5, Vec3(5.05f, 0.0f, 5.35f), listOf(30, 48, 52)),
            WaypointNode(6, Vec3(-0.2f, 0.0f, -3.4f), listOf(3, 39, 57)),
            WaypointNode(7, Vec3(2.04f, 0.0f, -0.45f), listOf(35, 36)),
            WaypointNode(8, Vec3(-2.0f, 0.0f, 3.25f), listOf(1, 34)),
            WaypointNode(9, Vec3(-2.0f, 3.0f, -2.0f), listOf(34, 72)),
            WaypointNode(10, Vec3(-2.5f, 3.0f, 5.4f), listOf(22, 23, 66, 70)),
            WaypointNode(11, Vec3(0.8f, 3.0f, -3.8f), listOf(23, 72, 74)),
            WaypointNode(12, Vec3(-7.0f, 3.0f, 5.3f), listOf(66, 67, 68)),
            WaypointNode(13, Vec3(5.7f, 3.0f, 5.35f), listOf(60, 61, 64)),
            WaypointNode(14, Vec3(-6.2f, 3.0f, -3.8f), listOf(65, 69)),
            WaypointNode(15, Vec3(-6.2f, 0.0f, -3.4f), listOf(57, 58, 59)),
            WaypointNode(16, Vec3(7.05f, 0.0f, -2.8f), listOf(54, 55, 56)),
            WaypointNode(17, Vec3(2.04f, -3.0f, -6.50f), listOf(31, 36)),
            WaypointNode(18, Vec3(-1.5f, -3.0f, -2.5f), listOf(32, 79, 82)),
            WaypointNode(19, Vec3(6.5f, 3.0f, -3.8f), listOf(75, 76)),
            WaypointNode(20, Vec3(7.05f, 0.0f, 2.2f), listOf(30, 49, 53)),
            WaypointNode(21, Vec3(2.5f, 3.0f, 5.4f), listOf(22, 23, 60)),
            WaypointNode(22, Vec3(0.0f, 3.0f, 8.2f), listOf(10, 21, 77)),
            WaypointNode(23, Vec3(1.8f, 3.0f, 3.6f), listOf(10, 11, 21, 74)),
            WaypointNode(24, Vec3(-5.8f, 0.0f, 6.8f), listOf(4, 47)),
            WaypointNode(25, Vec3(0.35f, 0.0f, -10.65f), listOf(26, 41, 85, 86)),
            WaypointNode(26, Vec3(0.0f, 0.0f, -14.8f), listOf(25, 27, 28, 33, 95)),
            WaypointNode(27, Vec3(3.5f, 0.0f, -14.5f), listOf(26, 41, 95)),
            WaypointNode(28, Vec3(-4.8f, 0.0f, -15.2f), listOf(26, 40, 86, 89, 90)),
            WaypointNode(29, Vec3(-6.75f, 0.0f, -15.2f), listOf(40)),
            WaypointNode(30, Vec3(4.5f, 0.0f, 2.2f), listOf(5, 20)),
            WaypointNode(31, Vec3(2.04f, -3.0f, -7.3f), listOf(17, 32, 80)),
            WaypointNode(32, Vec3(-1.5f, -3.0f, -7.3f), listOf(18, 31)),
            WaypointNode(33, Vec3(0.0f, 0.0f, -17.4f), listOf(26, 84, 88)),
            WaypointNode(34, Vec3(-2.0f, 1.5f, 0.70f), listOf(8, 9)),
            WaypointNode(35, Vec3(2.04f, 0.0f, 1.18f), listOf(2, 3, 7)),
            WaypointNode(36, Vec3(2.04f, -1.5f, -3.50f), listOf(7, 17)),
            WaypointNode(37, Vec3(0.0f, 0.0f, 8.6f), listOf(0, 38)),
            WaypointNode(38, Vec3(0.0f, 0.0f, 10.6f), listOf(37)),
            WaypointNode(39, Vec3(0.0f, 0.0f, -7.8f), listOf(6, 85)),
            WaypointNode(40, Vec3(-6.2f, 0.0f, -15.2f), listOf(28, 29)),
            WaypointNode(41, Vec3(4.5f, 0.0f, -11.5f), listOf(25, 27, 91)),
            WaypointNode(42, Vec3(7.3f, 0.0f, -15.5f), listOf(93, 94)),
            WaypointNode(43, Vec3(-3.2f, 0.0f, 5.35f), listOf(1, 4)),
            WaypointNode(44, Vec3(-5.6f, 0.0f, 3.15f), listOf(4, 45)),
            WaypointNode(45, Vec3(-8.8f, 0.0f, 3.10f), listOf(44, 46)),
            WaypointNode(46, Vec3(-9.7f, 0.0f, 2.85f), listOf(45)),
            WaypointNode(47, Vec3(-5.5f, 0.0f, 8.5f), listOf(24)),
            WaypointNode(48, Vec3(3.2f, 0.0f, 5.35f), listOf(2, 5)),
            WaypointNode(49, Vec3(9.25f, 0.0f, 2.4f), listOf(20, 50)),
            WaypointNode(50, Vec3(9.25f, 0.0f, 5.35f), listOf(49, 51)),
            WaypointNode(51, Vec3(9.25f, 0.0f, 8.0f), listOf(50, 52)),
            WaypointNode(52, Vec3(4.5f, 0.0f, 8.0f), listOf(5, 51)),
            WaypointNode(53, Vec3(7.05f, 0.0f, 1.2f), listOf(20, 54)),
            WaypointNode(54, Vec3(7.05f, 0.0f, 0.0f), listOf(16, 53)),
            WaypointNode(55, Vec3(5.8f, 0.0f, -5.8f), listOf(16)),
            WaypointNode(56, Vec3(8.9f, 0.0f, -2.6f), listOf(16)),
            WaypointNode(57, Vec3(-3.2f, 0.0f, -3.45f), listOf(6, 15)),
            WaypointNode(58, Vec3(-7.8f, 0.0f, -6.5f), listOf(15)),
            WaypointNode(59, Vec3(-8.2f, 0.0f, -0.8f), listOf(15)),
            WaypointNode(60, Vec3(4.6f, 3.0f, 5.35f), listOf(13, 21)),
            WaypointNode(61, Vec3(7.0f, 3.0f, 6.8f), listOf(13, 62)),
            WaypointNode(62, Vec3(8.6f, 3.0f, 5.35f), listOf(61, 63)),
            WaypointNode(63, Vec3(7.4f, 3.0f, 2.6f), listOf(62, 64)),
            WaypointNode(64, Vec3(5.8f, 3.0f, 3.5f), listOf(13, 63)),
            WaypointNode(65, Vec3(-4.6f, 3.0f, -3.85f), listOf(14, 71)),
            WaypointNode(66, Vec3(-4.6f, 3.0f, 5.35f), listOf(10, 12)),
            WaypointNode(67, Vec3(-8.8f, 3.0f, 5.3f), listOf(12, 68)),
            WaypointNode(68, Vec3(-7.4f, 3.0f, 2.3f), listOf(12, 67)),
            WaypointNode(69, Vec3(-8.8f, 3.0f, -6.5f), listOf(14)),
            WaypointNode(70, Vec3(-3.8f, 3.0f, 4.2f), listOf(10, 73)),
            WaypointNode(71, Vec3(-3.8f, 3.0f, -3.4f), listOf(65, 72, 73)),
            WaypointNode(72, Vec3(-2.0f, 3.0f, -3.6f), listOf(9, 11, 71)),
            WaypointNode(73, Vec3(-3.8f, 3.0f, 1.0f), listOf(70, 71)),
            WaypointNode(74, Vec3(3.2f, 3.0f, -3.85f), listOf(11, 23, 75)),
            WaypointNode(75, Vec3(4.6f, 3.0f, -3.85f), listOf(19, 74)),
            WaypointNode(76, Vec3(7.6f, 3.0f, -5.8f), listOf(19)),
            WaypointNode(77, Vec3(0.0f, 3.0f, 8.8f), listOf(22, 78)),
            WaypointNode(78, Vec3(0.0f, 3.0f, 10.6f), listOf(77)),
            WaypointNode(79, Vec3(-3.2f, -3.0f, 0.5f), listOf(18, 82)),
            WaypointNode(80, Vec3(3.65f, -3.0f, -6.2f), listOf(31, 81)),
            WaypointNode(81, Vec3(3.65f, -3.0f, -1.8f), listOf(80, 83)),
            WaypointNode(82, Vec3(0.4f, -3.0f, 0.6f), listOf(18, 79, 83)),
            WaypointNode(83, Vec3(3.6f, -3.0f, 0.6f), listOf(81, 82)),
            WaypointNode(84, Vec3(0.0f, 0.0f, -19.5f), listOf(33)),
            WaypointNode(85, Vec3(0.0f, 0.0f, -9.0f), listOf(39, 25)),
            // Backyard loop nodes around Well, Shed, Bench & Trees (preventing dead-ends & collisions)
            WaypointNode(86, Vec3(-4.2f, 0.0f, -11.2f), listOf(25, 28, 87, 90)),
            WaypointNode(87, Vec3(-8.0f, 0.0f, -11.1f), listOf(86, 90)),
            WaypointNode(88, Vec3(-2.2f, 0.0f, -17.6f), listOf(33, 89)),
            WaypointNode(89, Vec3(-5.2f, 0.0f, -17.8f), listOf(28, 88)),
            WaypointNode(90, Vec3(-5.2f, 0.0f, -12.4f), listOf(28, 86, 87)),
            WaypointNode(91, Vec3(5.5f, 0.0f, -12.3f), listOf(41, 92, 93)),
            WaypointNode(92, Vec3(8.2f, 0.0f, -11.2f), listOf(91, 93)),
            WaypointNode(93, Vec3(7.6f, 0.0f, -13.8f), listOf(42, 91, 92)),
            WaypointNode(94, Vec3(5.6f, 0.0f, -17.2f), listOf(42, 95)),
            WaypointNode(95, Vec3(3.5f, 0.0f, -16.0f), listOf(26, 27, 94))
        )

        val staticBatches = mesh.toBatchMap()
        bakeArchitecturalAmbientOcclusion(staticBatches, colliders)

        return BuiltHouseWorld(
            staticBatches = staticBatches,
            blendBatches = mesh.toBlendBatchMap(),
            staticPropAnchors = staticPropAnchors,
            wallAndPropColliders = colliders,
            characterBarrierColliders = characterBarriers,
            losBlockingBoxes = losBlockers,
            floorSupports = floors,
            rugTops = rugTops,
            stairRamps = stairs,
            waypoints = waypoints,
            doors = doors,
            cabinets = cabinets,
            drawers = drawers,
            hideSpots = hideSpots,
            items = items,
            noiseProps = noiseProps,
            bearTraps = bearTraps,
            well = well,
            breakerBoxBox = breakerBoxBox,
            alarmWireBox = alarmWireBox,
            frontExitZone = Aabb(-1.5f, -0.2f, 9.8f, 1.5f, 2.5f, 13.0f),
            backyardGateZone = Aabb(-1.8f, -0.2f, -21.8f, 1.8f, 2.5f, -18.75f),
            breakerAnchor = Vec3(-2.50f, -1.60f, 1.88f),
            keypadAnchor = Vec3(0.96f, 1.44f, 9.40f),
            alarmWireAnchor = Vec3(0.96f, 1.28f, 9.38f),
            wellBucketAnchor = Vec3(5.5f, 1.00f, -14.50f),
            backyardGateAnchor = Vec3(0.0f, 0.0f, -18.50f),
            spawnPos = Vec3(-8.25f, 3.0f, 2.30f),
            spawnYawDeg = 270f
        )
    }

    /**
     * Bakes smooth, seamless floor/ceiling contact shadows and inner-corner crease ambient occlusion
     * directly into existing vertex RGB colors (stride 11 preserved, zero GPU runtime cost).
     */
    private fun bakeArchitecturalAmbientOcclusion(
        batches: Map<Int, FloatArray>,
        colliders: List<Aabb>
    ) {
        val excluded = setOf(
            TextureAtlasBuilder.MAT_BACKYARD_TERRAIN,
            TextureAtlasBuilder.MAT_NIGHT_SKY,
            TextureAtlasBuilder.MAT_MOON_DISC,
            TextureAtlasBuilder.MAT_EXT_WINDOW_GLOW,
            TextureAtlasBuilder.TILE_LAMP_GLOW,
            TextureAtlasBuilder.MAT_PAINTING_ADAM,
            TextureAtlasBuilder.MAT_PAINTING_MONA,
            TextureAtlasBuilder.MAT_PAINTING_PEARL,
            TextureAtlasBuilder.MAT_PAINTING_SCREAM,
            TextureAtlasBuilder.MAT_PAINTING_STARRY,
            TextureAtlasBuilder.MAT_PAINTING_NIGHT_WATCH,
            TextureAtlasBuilder.TILE_PAINTING,
            TextureAtlasBuilder.TILE_RUG_RED,
            TextureAtlasBuilder.TILE_FOLIAGE,
            TextureAtlasBuilder.MAT_MUD_SOIL,
            TextureAtlasBuilder.MAT_GRAVEL_PATH
        )

        // Filter to meaningful vertical/solid occluders (skip paper-thin slabs & giant outer bounds)
        val occluders = ArrayList<Aabb>(colliders.size)
        for (box in colliders) {
            val sx = box.maxX - box.minX
            val sy = box.maxY - box.minY
            val sz = box.maxZ - box.minZ
            if (sy < 0.16f) continue
            if (sx < 0.12f && sz < 0.12f) continue
            if (sx > 24f && sz > 24f) continue
            occluders.add(box)
        }

        fun smooth01(edge0: Float, edge1: Float, x: Float): Float {
            val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
            return t * t * (3f - 2f * t)
        }

        for ((matId, verts) in batches) {
            if (matId in excluded) continue
            var i = 0
            while (i + 10 < verts.size) {
                val x = verts[i]
                val y = verts[i + 1]
                val z = verts[i + 2]
                val nx = verts[i + 3]
                val ny = verts[i + 4]
                val nz = verts[i + 5]

                var ao = 1.0f
                val inHouse = x in -11.50f..11.50f && z in -9.05f..9.55f && y in -3.10f..6.15f
                val absNy = kotlin.math.abs(ny)

                if (inHouse && absNy < 0.45f) {
                    val floorY = when {
                        y < -0.25f -> -3.00f
                        y < 2.85f -> 0.00f
                        else -> 3.00f
                    }
                    val ceilY = when {
                        y < -0.25f -> -0.35f
                        y < 2.85f -> 2.70f
                        else -> 5.70f
                    }
                    val dFloor = (y - floorY).coerceAtLeast(0f)
                    val dCeil = (ceilY - y).coerceAtLeast(0f)
                    ao *= 0.80f + 0.20f * smooth01(0f, 0.42f, dFloor)
                    ao *= 0.87f + 0.13f * smooth01(0f, 0.32f, dCeil)
                }

                // Offset probe slightly along normal so surfaces never self-occlude
                val px = x + nx * 0.07f
                val py = y + ny * 0.07f
                val pz = z + nz * 0.07f

                val checkRadius = when {
                    ny > 0.72f -> 0.52f   // Floors & tops: soft wall/furniture contact shadow
                    ny < -0.72f -> 0.42f  // Ceilings: gentle room-corner shadow
                    else -> 0.44f         // Vertical walls: perpendicular inner-corner crease
                }
                val rSq = checkRadius * checkRadius
                var minDistSq = rSq

                for (j in 0 until occluders.size) {
                    val b = occluders[j]
                    if (ny > 0.72f) {
                        if (b.maxY < y + 0.16f || b.minY > y + 0.10f) continue
                    } else if (ny < -0.72f) {
                        if (b.maxY < y - 0.12f || b.minY > y - 0.04f) continue
                    } else {
                        if (py < b.minY - 0.05f || py > b.maxY + 0.05f) continue
                        // Skip this vertex's own parallel wall/prop box so open flat walls never self-darken
                        val backX = x - nx * 0.04f
                        val backZ = z - nz * 0.04f
                        val fwdX = x + nx * 0.14f
                        val fwdZ = z + nz * 0.14f
                        val backInside = backX in b.minX..b.maxX && backZ in b.minZ..b.maxZ
                        val fwdInside = fwdX in b.minX..b.maxX && fwdZ in b.minZ..b.maxZ
                        if (backInside && !fwdInside) continue
                    }

                    val dx = when {
                        px < b.minX -> b.minX - px
                        px > b.maxX -> px - b.maxX
                        else -> 0f
                    }
                    if (dx * dx >= minDistSq) continue
                    val dz = when {
                        pz < b.minZ -> b.minZ - pz
                        pz > b.maxZ -> pz - b.maxZ
                        else -> 0f
                    }
                    val dSq = dx * dx + dz * dz
                    if (dSq < minDistSq) {
                        minDistSq = dSq
                    }
                }

                if (minDistSq < rSq) {
                    val d = kotlin.math.sqrt(minDistSq)
                    val s = smooth01(0f, checkRadius, d)
                    val minFactor = when {
                        ny > 0.72f -> 0.78f
                        ny < -0.72f -> 0.87f
                        else -> 0.78f
                    }
                    ao *= minFactor + (1f - minFactor) * s
                }

                val finalAo = ao.coerceIn(0.72f, 1.0f)
                if (finalAo < 0.999f) {
                    verts[i + 8] *= finalAo
                    verts[i + 9] *= finalAo
                    verts[i + 10] *= finalAo
                }
                i += 11
            }
        }
    }

    fun getRoomAndFloorName(pos: Vec3): Pair<String, String> {
        if (pos.x in -8.35f..-7.05f && pos.z in -14.25f..-5.20f && pos.y < -0.10f) {
            return "Basement Tunnel" to "Underground"
        }
        if (pos.y < -1.1f) return "Dark Cellar" to "Basement"
        if (pos.z > 9.6f && pos.y >= 2.3f) return "Upper Balcony" to "2nd Floor"
        if (pos.z > 9.6f) return "Front Porch" to "Outside"
        if (pos.z < -9.05f && pos.x < -6.2f && pos.z < -12.0f) return "Tool Shed" to "Backyard"
        if (pos.z < -9.05f) return "Backyard" to "Outside"
        if (pos.y >= 2.3f) {
            val room = when {
                pos.x < -4.6f && pos.z >= -1.0f -> "Master Bedroom"
                pos.x < -4.6f && pos.z < -1.0f -> "Dark Nursery"
                pos.x > 4.6f && pos.z >= -1.0f -> "Guest Bedroom"
                pos.x > 4.6f && pos.z < -1.0f -> "Attic Workshop"
                else -> "Upper Hallway"
            }
            return room to "2nd Floor"
        }
        val room = when {
            pos.x < -3.2f && pos.z >= 1.2f -> "Living Room"
            pos.x < -3.2f && pos.z < 1.2f -> "Bathroom"
            pos.x > 3.2f && pos.z >= 1.2f -> "Kitchen & Dining"
            pos.x > 3.2f && pos.z < 1.2f -> "Study"
            pos.z >= 1.2f -> "Main Foyer"
            else -> "North Hallway"
        }
        return room to "Ground Floor"
    }

    fun getFootstepSurface(pos: Vec3): FootstepSurface {
        // Entire underground tunnel (L-bend, flat run, continuous ramp, and shed landing) uses gravel footsteps
        if (pos.x in -8.35f..-7.05f && pos.z in -14.25f..-5.20f && pos.y < 0.35f) return FootstepSurface.GRAVEL
        if (pos.x in -8.35f..-5.95f && pos.z in -6.55f..-5.20f && pos.y < -1.1f) return FootstepSurface.GRAVEL
        if (pos.y < -1.1f) return FootstepSurface.STONE
        if (pos.z > 9.6f) return FootstepSurface.STONE
        if (pos.z < -9.05f && pos.y < 2.3f) return FootstepSurface.GRAVEL
        if (pos.y < 2.3f) {
            if (pos.x < -3.2f && pos.z < 1.2f) return FootstepSurface.STONE // Washroom slate
            if (pos.x > 3.2f && pos.z >= 1.2f) return FootstepSurface.STONE // Kitchen tile
        }
        return FootstepSurface.WOOD
    }
}
