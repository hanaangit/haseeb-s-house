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
import com.example.game.render.MultiMaterialMeshBuilder
import com.example.game.render.TextureAtlasBuilder
import kotlin.random.Random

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

data class BuiltHouseWorld(
    val staticVertices: FloatArray = FloatArray(0),
    val staticBatches: Map<Int, FloatArray> = emptyMap(),
    val wallAndPropColliders: List<Aabb>,
    val losBlockingBoxes: List<Aabb>,
    val floorSupports: List<FloorSupport>,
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
    private val TINT_GRASS = Triple(0.68f, 0.76f, 0.62f)
    private val TINT_TOWEL_CREAM = Triple(0.90f, 0.86f, 0.78f)
    private val TINT_MAT_CRIMSON = Triple(0.62f, 0.20f, 0.20f)

    fun build(seed: Long = System.currentTimeMillis()): BuiltHouseWorld {
        val mesh = MultiMaterialMeshBuilder()
        val colliders = ArrayList<Aabb>(540)
        val losBlockers = ArrayList<Aabb>(220)
        val floors = ArrayList<FloorSupport>(44)
        val stairs = ArrayList<StairRamp>(4)
        val doors = ArrayList<DoorEntity>()
        val cabinets = ArrayList<DoorEntity>()
        val drawers = ArrayList<DrawerEntity>()
        val hideSpots = ArrayList<HideSpotEntity>()
        val items = ArrayList<WorldItem>()
        val noiseProps = ArrayList<NoisePropEntity>()
        val bearTraps = ArrayList<BearTrapEntity>()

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

        fun addFloorSlab(
            minX: Float, maxX: Float, minZ: Float, maxZ: Float,
            topY: Float, thickness: Float,
            tile: Int,
            tint: Triple<Float, Float, Float> = TINT_WHITE
        ) {
            val step = 3.0f
            var x = minX
            while (x < maxX - 0.01f) {
                val nx = minOf(maxX, x + step)
                var z = minZ
                while (z < maxZ - 0.01f) {
                    val nz = minOf(maxZ, z + step)
                    mesh.addBox(x, topY - thickness, z, nx, topY, nz, tint.first, tint.second, tint.third, tile)
                    z = nz
                }
                x = nx
            }
            floors.add(FloorSupport(minX, maxX, minZ, maxZ, topY))
            if (topY > -2.5f && topY < 5.5f) {
                losBlockers.add(Aabb(minX, topY - thickness, minZ, maxX, topY, maxZ))
            }
        }

        fun addWainscotingX(minX: Float, maxX: Float, zFace: Float, bottomY: Float, outwardSignZ: Float, mat: Int = TextureAtlasBuilder.TILE_MAHOGANY, tint: Triple<Float, Float, Float> = TINT_DARK_WOOD) {
            val zA = if (outwardSignZ > 0f) zFace else zFace - 0.024f
            val zB = if (outwardSignZ > 0f) zFace + 0.024f else zFace
            addBox(minX, bottomY, zA, maxX, bottomY + 0.14f, zB, mat, tint, collide = false)
            addBox(minX, bottomY + 0.86f, zA, maxX, bottomY + 0.92f, zB, mat, tint, collide = false)
        }

        fun addWainscotingZ(xFace: Float, minZ: Float, maxZ: Float, bottomY: Float, outwardSignX: Float, mat: Int = TextureAtlasBuilder.TILE_MAHOGANY, tint: Triple<Float, Float, Float> = TINT_DARK_WOOD) {
            val xA = if (outwardSignX > 0f) xFace else xFace - 0.024f
            val xB = if (outwardSignX > 0f) xFace + 0.024f else xFace
            addBox(xA, bottomY, minZ, xB, bottomY + 0.14f, maxZ, mat, tint, collide = false)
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
            if (topY > doorTopY + 0.02f) {
                emitSeg(doorMinX, doorTopY, doorMaxX, topY)
            }
            addBox(doorMinX - 0.05f, bottomY, z1 - 0.03f, doorMinX + 0.03f, doorTopY, z2 + 0.03f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
            addBox(doorMaxX - 0.03f, bottomY, z1 - 0.03f, doorMaxX + 0.05f, doorTopY, z2 + 0.03f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
            addBox(doorMinX - 0.05f, doorTopY, z1 - 0.03f, doorMaxX + 0.05f, doorTopY + 0.07f, z2 + 0.03f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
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
                emitSeg(bottomY, minZ, topY, maxZ)
                return
            }
            if (doorMinZ > minZ + 0.02f) {
                emitSeg(bottomY, minZ, topY, doorMinZ)
            }
            if (maxZ > doorMaxZ + 0.02f) {
                emitSeg(bottomY, doorMaxZ, topY, maxZ)
            }
            if (topY > doorTopY + 0.02f) {
                emitSeg(doorTopY, doorMinZ, topY, doorMaxZ)
            }
            addBox(x1 - 0.03f, bottomY, doorMinZ - 0.05f, x2 + 0.03f, doorTopY, doorMinZ + 0.03f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
            addBox(x1 - 0.03f, bottomY, doorMaxZ - 0.03f, x2 + 0.03f, doorTopY, doorMaxZ + 0.05f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
            addBox(x1 - 0.03f, doorTopY, doorMinZ - 0.05f, x2 + 0.03f, doorTopY + 0.07f, doorMaxZ + 0.05f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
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
            val hw = artWidth * 0.5f
            val hh = artHeight * 0.5f

            when (facing) {
                "EAST" -> {
                    // Walnut outer frame strips
                    addBox(cx, cy + hh + goldW, cz - hw - goldW - outerW, cx + frameD, cy + hh + goldW + outerW, cz + hw + goldW + outerW, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
                    addBox(cx, cy - hh - goldW - outerW, cz - hw - goldW - outerW, cx + frameD, cy - hh - goldW, cz + hw + goldW + outerW, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
                    addBox(cx, cy - hh - goldW, cz - hw - goldW - outerW, cx + frameD, cy + hh + goldW, cz - hw - goldW, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
                    addBox(cx, cy - hh - goldW, cz + hw + goldW, cx + frameD, cy + hh + goldW, cz + hw + goldW + outerW, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
                    // Inner antique gold molding
                    addBox(cx, cy + hh, cz - hw - goldW, cx + goldD, cy + hh + goldW, cz + hw + goldW, TextureAtlasBuilder.TILE_METAL, TINT_GOLD_FRAME, collide = false)
                    addBox(cx, cy - hh - goldW, cz - hw - goldW, cx + goldD, cy - hh, cz + hw + goldW, TextureAtlasBuilder.TILE_METAL, TINT_GOLD_FRAME, collide = false)
                    addBox(cx, cy - hh, cz - hw - goldW, cx + goldD, cy + hh, cz - hw, TextureAtlasBuilder.TILE_METAL, TINT_GOLD_FRAME, collide = false)
                    addBox(cx, cy - hh, cz + hw, cx + goldD, cy + hh, cz + hw + goldW, TextureAtlasBuilder.TILE_METAL, TINT_GOLD_FRAME, collide = false)
                    // Dark canvas backing + exact UV painting face
                    addBox(cx, cy - hh, cz - hw, cx + artDepth - 0.008f, cy + hh, cz + hw, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
                    mesh.addPaintingCanvas(cx, cy - hh, cz - hw, cx + artDepth, cy + hh, cz + hw, "EAST", paintingMatId)
                    // Brass gallery plaque underneath
                    addBox(cx, cy - hh - goldW - outerW - 0.09f, cz - 0.14f, cx + 0.025f, cy - hh - goldW - outerW - 0.03f, cz + 0.14f, TextureAtlasBuilder.TILE_METAL, TINT_BRASS, collide = false)
                }
                "WEST" -> {
                    addBox(cx - frameD, cy + hh + goldW, cz - hw - goldW - outerW, cx, cy + hh + goldW + outerW, cz + hw + goldW + outerW, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
                    addBox(cx - frameD, cy - hh - goldW - outerW, cz - hw - goldW - outerW, cx, cy - hh - goldW, cz + hw + goldW + outerW, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
                    addBox(cx - frameD, cy - hh - goldW, cz - hw - goldW - outerW, cx, cy + hh + goldW, cz - hw - goldW, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
                    addBox(cx - frameD, cy - hh - goldW, cz + hw + goldW, cx, cy + hh + goldW, cz + hw + goldW + outerW, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)

                    addBox(cx - goldD, cy + hh, cz - hw - goldW, cx, cy + hh + goldW, cz + hw + goldW, TextureAtlasBuilder.TILE_METAL, TINT_GOLD_FRAME, collide = false)
                    addBox(cx - goldD, cy - hh - goldW, cz - hw - goldW, cx, cy - hh, cz + hw + goldW, TextureAtlasBuilder.TILE_METAL, TINT_GOLD_FRAME, collide = false)
                    addBox(cx - goldD, cy - hh, cz - hw - goldW, cx, cy + hh, cz - hw, TextureAtlasBuilder.TILE_METAL, TINT_GOLD_FRAME, collide = false)
                    addBox(cx - goldD, cy - hh, cz + hw, cx, cy + hh, cz + hw + goldW, TextureAtlasBuilder.TILE_METAL, TINT_GOLD_FRAME, collide = false)

                    addBox(cx - artDepth + 0.008f, cy - hh, cz - hw, cx, cy + hh, cz + hw, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
                    mesh.addPaintingCanvas(cx - artDepth, cy - hh, cz - hw, cx, cy + hh, cz + hw, "WEST", paintingMatId)
                    addBox(cx - 0.025f, cy - hh - goldW - outerW - 0.09f, cz - 0.14f, cx, cy - hh - goldW - outerW - 0.03f, cz + 0.14f, TextureAtlasBuilder.TILE_METAL, TINT_BRASS, collide = false)
                }
                "SOUTH" -> {
                    addBox(cx - hw - goldW - outerW, cy + hh + goldW, cz, cx + hw + goldW + outerW, cy + hh + goldW + outerW, cz + frameD, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
                    addBox(cx - hw - goldW - outerW, cy - hh - goldW - outerW, cz, cx + hw + goldW + outerW, cy - hh - goldW, cz + frameD, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
                    addBox(cx - hw - goldW - outerW, cy - hh - goldW, cz, cx - hw - goldW, cy + hh + goldW, cz + frameD, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
                    addBox(cx + hw + goldW, cy - hh - goldW, cz, cx + hw + goldW + outerW, cy + hh + goldW, cz + frameD, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)

                    addBox(cx - hw - goldW, cy + hh, cz, cx + hw + goldW, cy + hh + goldW, cz + goldD, TextureAtlasBuilder.TILE_METAL, TINT_GOLD_FRAME, collide = false)
                    addBox(cx - hw - goldW, cy - hh - goldW, cz, cx + hw + goldW, cy - hh, cz + goldD, TextureAtlasBuilder.TILE_METAL, TINT_GOLD_FRAME, collide = false)
                    addBox(cx - hw - goldW, cy - hh, cz, cx - hw, cy + hh, cz + goldD, TextureAtlasBuilder.TILE_METAL, TINT_GOLD_FRAME, collide = false)
                    addBox(cx + hw, cy - hh, cz, cx + hw + goldW, cy + hh, cz + goldD, TextureAtlasBuilder.TILE_METAL, TINT_GOLD_FRAME, collide = false)

                    addBox(cx - hw, cy - hh, cz, cx + hw, cy + hh, cz + artDepth - 0.008f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
                    mesh.addPaintingCanvas(cx - hw, cy - hh, cz, cx + hw, cy + hh, cz + artDepth, "SOUTH", paintingMatId)
                    addBox(cx - 0.14f, cy - hh - goldW - outerW - 0.09f, cz, cx + 0.14f, cy - hh - goldW - outerW - 0.03f, cz + 0.025f, TextureAtlasBuilder.TILE_METAL, TINT_BRASS, collide = false)
                }
                else -> { // "NORTH"
                    addBox(cx - hw - goldW - outerW, cy + hh + goldW, cz - frameD, cx + hw + goldW + outerW, cy + hh + goldW + outerW, cz, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
                    addBox(cx - hw - goldW - outerW, cy - hh - goldW - outerW, cz - frameD, cx + hw + goldW + outerW, cy - hh - goldW, cz, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
                    addBox(cx - hw - goldW - outerW, cy - hh - goldW, cz - frameD, cx - hw - goldW, cy + hh + goldW, cz, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
                    addBox(cx + hw + goldW, cy - hh - goldW, cz - frameD, cx + hw + goldW + outerW, cy + hh + goldW, cz, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)

                    addBox(cx - hw - goldW, cy + hh, cz - goldD, cx + hw + goldW, cy + hh + goldW, cz, TextureAtlasBuilder.TILE_METAL, TINT_GOLD_FRAME, collide = false)
                    addBox(cx - hw - goldW, cy - hh - goldW, cz - goldD, cx + hw + goldW, cy - hh, cz, TextureAtlasBuilder.TILE_METAL, TINT_GOLD_FRAME, collide = false)
                    addBox(cx - hw - goldW, cy - hh, cz - goldD, cx - hw, cy + hh, cz, TextureAtlasBuilder.TILE_METAL, TINT_GOLD_FRAME, collide = false)
                    addBox(cx + hw, cy - hh, cz - goldD, cx + hw + goldW, cy + hh, cz, TextureAtlasBuilder.TILE_METAL, TINT_GOLD_FRAME, collide = false)

                    addBox(cx - hw, cy - hh, cz - artDepth + 0.008f, cx + hw, cy + hh, cz, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
                    mesh.addPaintingCanvas(cx - hw, cy - hh, cz - artDepth, cx + hw, cy + hh, cz, "NORTH", paintingMatId)
                    addBox(cx - 0.14f, cy - hh - goldW - outerW - 0.09f, cz - 0.025f, cx + 0.14f, cy - hh - goldW - outerW - 0.03f, cz, TextureAtlasBuilder.TILE_METAL, TINT_BRASS, collide = false)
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
            addBox(minX, minY, minZ, maxX, minY + 0.05f, maxZ, bodyTile, bodyTint, collide = false)

            when (openFace) {
                "WEST" -> {
                    addBox(maxX - wallT, minY + 0.05f, minZ, maxX, maxY - 0.055f, maxZ, bodyTile, bodyTint, collide = false)
                    addBox(minX, minY + 0.05f, minZ, maxX - wallT, maxY - 0.055f, minZ + wallT, bodyTile, bodyTint, collide = false)
                    addBox(minX, minY + 0.05f, maxZ - wallT, maxX - wallT, maxY - 0.055f, maxZ, bodyTile, bodyTint, collide = false)
                }
                "EAST" -> {
                    addBox(minX, minY + 0.05f, minZ, minX + wallT, maxY - 0.055f, maxZ, bodyTile, bodyTint, collide = false)
                    addBox(minX + wallT, minY + 0.05f, minZ, maxX, maxY - 0.055f, minZ + wallT, bodyTile, bodyTint, collide = false)
                    addBox(minX + wallT, minY + 0.05f, maxZ - wallT, maxX, maxY - 0.055f, maxZ, bodyTile, bodyTint, collide = false)
                }
                "SOUTH" -> {
                    addBox(minX, minY + 0.05f, minZ, maxX, maxY - 0.055f, minZ + wallT, bodyTile, bodyTint, collide = false)
                    addBox(minX, minY + 0.05f, minZ + wallT, minX + wallT, maxY - 0.055f, maxZ, bodyTile, bodyTint, collide = false)
                    addBox(maxX - wallT, minY + 0.05f, minZ + wallT, maxX, maxY - 0.055f, maxZ, bodyTile, bodyTint, collide = false)
                }
                else -> { // "NORTH"
                    addBox(minX, minY + 0.05f, maxZ - wallT, maxX, maxY - 0.055f, maxZ, bodyTile, bodyTint, collide = false)
                    addBox(minX, minY + 0.05f, minZ, minX + wallT, maxY - 0.055f, maxZ - wallT, bodyTile, bodyTint, collide = false)
                    addBox(maxX - wallT, minY + 0.05f, minZ, maxX, maxY - 0.055f, maxZ - wallT, bodyTile, bodyTint, collide = false)
                }
            }
            if (midShelfY != null) {
                addBox(minX + 0.04f, midShelfY - 0.02f, minZ + 0.04f, maxX - 0.04f, midShelfY + 0.02f, maxZ - 0.04f, bodyTile, TINT_DARK_WOOD, collide = false)
            }
            colliders.add(Aabb(minX, minY, minZ, maxX, maxY, maxZ))
        }

        fun addTableLamp(cx: Float, baseY: Float, cz: Float, scale: Float = 1f) {
            mesh.addTaperedCylinder(cx, baseY, cz, 0.11f * scale, 0.06f * scale, 0.05f * scale, 10, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
            mesh.addCylinder(cx, baseY + 0.05f * scale, cz, 0.03f * scale, 0.24f * scale, 8, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
            mesh.addTaperedCylinder(cx, baseY + 0.25f * scale, cz, 0.19f * scale, 0.10f * scale, 0.20f * scale, 12, 1f, 0.96f, 0.88f, TextureAtlasBuilder.TILE_LAMP_GLOW)
        }

        fun addPottedPlant(cx: Float, floorY: Float, cz: Float, scale: Float = 1f) {
            mesh.addTaperedCylinder(cx, floorY, cz, 0.16f * scale, 0.22f * scale, 0.32f * scale, 10, TINT_TERRACOTTA.first, TINT_TERRACOTTA.second, TINT_TERRACOTTA.third, TextureAtlasBuilder.TILE_FIREPLACE_BRICK)
            mesh.addRoundedDome(cx, floorY + 0.28f * scale, cz, 0.28f * scale, 0.26f * scale, 0.28f * scale, 4, 10, 0.92f, 0.96f, 0.88f, TextureAtlasBuilder.TILE_FOLIAGE)
            mesh.addRoundedDome(cx, floorY + 0.42f * scale, cz, 0.18f * scale, 0.22f * scale, 0.18f * scale, 3, 8, 0.98f, 1.0f, 0.92f, TextureAtlasBuilder.TILE_FOLIAGE)
            colliders.add(Aabb(cx - 0.24f * scale, floorY, cz - 0.24f * scale, cx + 0.24f * scale, floorY + 0.72f * scale, cz + 0.24f * scale))
        }

        fun addRoundTable(cx: Float, floorY: Float, cz: Float, radius: Float, addLamp: Boolean = false) {
            val topY = floorY + 0.78f
            mesh.addTaperedCylinder(cx, floorY, cz, radius * 0.46f, radius * 0.22f, 0.08f, 12, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
            mesh.addTaperedCylinder(cx, floorY + 0.08f, cz, radius * 0.14f, radius * 0.11f, 0.63f, 10, TINT_WARM_WOOD.first, TINT_WARM_WOOD.second, TINT_WARM_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
            mesh.addCylinder(cx, topY - 0.07f, cz, radius, 0.07f, 16, TINT_WARM_WOOD.first, TINT_WARM_WOOD.second, TINT_WARM_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
            colliders.add(Aabb(cx - radius * 0.88f, floorY, cz - radius * 0.88f, cx + radius * 0.88f, topY + 0.05f, cz + radius * 0.88f))
            if (addLamp) {
                addTableLamp(cx, topY, cz, scale = 1.05f)
            }
        }

        fun addChandelier(cx: Float, ceilingY: Float, cz: Float) {
            mesh.addCylinder(cx, ceilingY - 0.55f, cz, 0.03f, 0.55f, 8, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
            mesh.addTaperedCylinder(cx, ceilingY - 0.62f, cz, 0.18f, 0.08f, 0.12f, 10, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
            val offsets = listOf(Pair(0.45f, 0f), Pair(-0.45f, 0f), Pair(0f, 0.45f), Pair(0f, -0.45f))
            for ((ox, oz) in offsets) {
                mesh.addCylinder(cx + ox, ceilingY - 0.56f, cz + oz, 0.035f, 0.10f, 8, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
                mesh.addRoundedDome(cx + ox, ceilingY - 0.46f, cz + oz, 0.07f, 0.09f, 0.07f, 3, 8, 1f, 0.96f, 0.84f, TextureAtlasBuilder.TILE_LAMP_GLOW)
            }
        }

        fun addGrandfatherClock(cx: Float, floorY: Float, cz: Float, facing: String) {
            addBox(cx - 0.32f, floorY, cz - 0.28f, cx + 0.32f, floorY + 0.38f, cz + 0.28f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
            addBox(cx - 0.26f, floorY + 0.38f, cz - 0.24f, cx + 0.26f, floorY + 1.62f, cz + 0.24f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
            addBox(cx - 0.31f, floorY + 1.62f, cz - 0.27f, cx + 0.31f, floorY + 2.18f, cz + 0.27f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
            addBox(cx - 0.34f, floorY + 2.16f, cz - 0.30f, cx + 0.34f, floorY + 2.24f, cz + 0.30f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
            // Clock face + brass pendulum window
            when (facing) {
                "EAST" -> {
                    addBox(cx + 0.26f, floorY + 0.72f, cz - 0.12f, cx + 0.28f, floorY + 1.46f, cz + 0.12f, TextureAtlasBuilder.TILE_WHITE_SOLID, Triple(0.18f, 0.15f, 0.12f), collide = false)
                    addBox(cx + 0.27f, floorY + 0.82f, cz - 0.04f, cx + 0.29f, floorY + 1.38f, cz + 0.04f, TextureAtlasBuilder.TILE_METAL, TINT_BRASS, collide = false)
                    addBox(cx + 0.29f, floorY + 1.72f, cz - 0.16f, cx + 0.32f, floorY + 2.04f, cz + 0.16f, TextureAtlasBuilder.TILE_WHITE_SOLID, TINT_PORCELAIN, collide = false)
                }
                "WEST" -> {
                    addBox(cx - 0.28f, floorY + 0.72f, cz - 0.12f, cx - 0.26f, floorY + 1.46f, cz + 0.12f, TextureAtlasBuilder.TILE_WHITE_SOLID, Triple(0.18f, 0.15f, 0.12f), collide = false)
                    addBox(cx - 0.29f, floorY + 0.82f, cz - 0.04f, cx - 0.27f, floorY + 1.38f, cz + 0.04f, TextureAtlasBuilder.TILE_METAL, TINT_BRASS, collide = false)
                    addBox(cx - 0.32f, floorY + 1.72f, cz - 0.16f, cx - 0.29f, floorY + 2.04f, cz + 0.16f, TextureAtlasBuilder.TILE_WHITE_SOLID, TINT_PORCELAIN, collide = false)
                }
                else -> {
                    addBox(cx - 0.12f, floorY + 0.72f, cz + 0.26f, cx + 0.12f, floorY + 1.46f, cz + 0.28f, TextureAtlasBuilder.TILE_WHITE_SOLID, Triple(0.18f, 0.15f, 0.12f), collide = false)
                    addBox(cx - 0.04f, floorY + 0.82f, cz + 0.27f, cx + 0.04f, floorY + 1.38f, cz + 0.29f, TextureAtlasBuilder.TILE_METAL, TINT_BRASS, collide = false)
                    addBox(cx - 0.16f, floorY + 1.72f, cz + 0.29f, cx + 0.16f, floorY + 2.04f, cz + 0.32f, TextureAtlasBuilder.TILE_WHITE_SOLID, TINT_PORCELAIN, collide = false)
                }
            }
            colliders.add(Aabb(cx - 0.34f, floorY, cz - 0.30f, cx + 0.34f, floorY + 2.24f, cz + 0.30f))
        }

        fun addTableWithChairs(cx: Float, floorY: Float, cz: Float, w: Float, d: Float, chairsCount: Int) {
            val topY = floorY + 0.76f
            addBox(cx - w * 0.5f, topY - 0.07f, cz - d * 0.5f, cx + w * 0.5f, topY, cz + d * 0.5f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_OAK_WOOD)
            val lx = w * 0.5f - 0.10f
            val lz = d * 0.5f - 0.10f
            for (sx in listOf(-1f, 1f)) {
                for (sz in listOf(-1f, 1f)) {
                    mesh.addTaperedCylinder(cx + sx * lx, floorY, cz + sz * lz, 0.035f, 0.055f, 0.69f, 8, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
                }
            }

            if (chairsCount >= 2) {
                for (side in listOf(-1f, 1f)) {
                    val chX = cx + side * (w * 0.5f + 0.36f)
                    addBox(chX - 0.22f, floorY + 0.41f, cz - 0.22f, chX + 0.22f, floorY + 0.47f, cz + 0.22f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_OAK_WOOD, collide = false)
                    addBox(chX - 0.18f, floorY + 0.47f, cz - 0.18f, chX + 0.18f, floorY + 0.50f, cz + 0.18f, TextureAtlasBuilder.TILE_FABRIC_SOFA, TINT_SOFA_CRIMSON, collide = false)
                    for (fx in listOf(-0.16f, 0.16f)) {
                        for (fz in listOf(-0.16f, 0.16f)) {
                            mesh.addCylinder(chX + fx, floorY, cz + fz, 0.025f, 0.41f, 6, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
                        }
                    }
                    val backX = chX + side * 0.18f
                    addBox(backX - 0.035f, floorY + 0.47f, cz - 0.20f, backX + 0.035f, floorY + 0.98f, cz + 0.20f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_OAK_WOOD, collide = false)
                    colliders.add(Aabb(chX - 0.23f, floorY, cz - 0.23f, chX + 0.23f, floorY + 0.55f, cz + 0.23f))
                }
            }
            if (chairsCount >= 4) {
                for (side in listOf(-1f, 1f)) {
                    val chZ = cz + side * (d * 0.5f + 0.36f)
                    addBox(cx - 0.22f, floorY + 0.41f, chZ - 0.22f, cx + 0.22f, floorY + 0.47f, chZ + 0.22f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_OAK_WOOD, collide = false)
                    addBox(cx - 0.18f, floorY + 0.47f, chZ - 0.18f, cx + 0.18f, floorY + 0.50f, chZ + 0.18f, TextureAtlasBuilder.TILE_FABRIC_SOFA, TINT_SOFA_CRIMSON, collide = false)
                    for (fx in listOf(-0.16f, 0.16f)) {
                        for (fz in listOf(-0.16f, 0.16f)) {
                            mesh.addCylinder(cx + fx, floorY, chZ + fz, 0.025f, 0.41f, 6, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
                        }
                    }
                    val backZ = chZ + side * 0.18f
                    addBox(cx - 0.20f, floorY + 0.47f, backZ - 0.035f, cx + 0.20f, floorY + 0.98f, backZ + 0.035f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_OAK_WOOD, collide = false)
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
            addBox(minX + 0.02f, floorY + 0.26f, minZ + 0.02f, maxX - 0.02f, floorY + 0.40f, maxZ - 0.02f, TextureAtlasBuilder.TILE_FABRIC_SOFA, tint, collide = false)

            // Individual seat cushions + armrest bolsters + backrest on the back side ONLY
            val cushions = if (length >= 2.0f) 3 else if (length >= 1.35f) 2 else 1
            val armW = 0.18f
            val backT = 0.23f

            when (facing) {
                "WEST", "EAST" -> {
                    val backMinX = if (facing == "WEST") maxX - backT else minX
                    val backMaxX = if (facing == "WEST") maxX else minX + backT
                    val frontMinX = if (facing == "WEST") minX + 0.04f else minX + backT
                    val frontMaxX = if (facing == "WEST") maxX - backT else maxX - 0.04f
                    // Backrest + rounded top bolster
                    addBox(backMinX, floorY + 0.40f, minZ, backMaxX, floorY + 0.90f, maxZ, TextureAtlasBuilder.TILE_FABRIC_SOFA, tint, collide = false)
                    mesh.addRoundedDome((backMinX + backMaxX) * 0.5f, floorY + 0.88f, cz, backT * 0.48f, 0.08f, sz * 0.48f, 3, 10, tint.first, tint.second, tint.third, TextureAtlasBuilder.TILE_FABRIC_SOFA)
                    // Left & Right rolled armrests
                    addBox(minX, floorY + 0.26f, minZ, maxX, floorY + 0.62f, minZ + armW, TextureAtlasBuilder.TILE_FABRIC_SOFA, tint, collide = false)
                    addBox(minX, floorY + 0.26f, maxZ - armW, maxX, floorY + 0.62f, maxZ, TextureAtlasBuilder.TILE_FABRIC_SOFA, tint, collide = false)
                    mesh.addRoundedDome(cx, floorY + 0.60f, minZ + armW * 0.5f, sx * 0.48f, 0.07f, armW * 0.5f, 3, 8, tint.first, tint.second, tint.third, TextureAtlasBuilder.TILE_FABRIC_SOFA)
                    mesh.addRoundedDome(cx, floorY + 0.60f, maxZ - armW * 0.5f, sx * 0.48f, 0.07f, armW * 0.5f, 3, 8, tint.first, tint.second, tint.third, TextureAtlasBuilder.TILE_FABRIC_SOFA)
                    // Individual cushions
                    val usableZ = (sz - armW * 2f) / cushions
                    for (cIdx in 0 until cushions) {
                        val cz0 = minZ + armW + cIdx * usableZ + 0.015f
                        val cz1 = cz0 + usableZ - 0.03f
                        addBox(frontMinX, floorY + 0.40f, cz0, frontMaxX, floorY + 0.48f, cz1, TextureAtlasBuilder.TILE_FABRIC_SOFA, tint, collide = false)
                    }
                    // Accent pillow
                    val px = if (facing == "WEST") backMinX - 0.14f else backMaxX + 0.14f
                    mesh.addRoundedDome(px, floorY + 0.48f, minZ + armW + 0.22f, 0.12f, 0.15f, 0.18f, 3, 10, TINT_PILLOW.first, TINT_PILLOW.second, TINT_PILLOW.third, TextureAtlasBuilder.TILE_FABRIC_SOFA)
                }
                else -> { // "NORTH" or "SOUTH"
                    val backMinZ = if (facing == "NORTH") maxZ - backT else minZ
                    val backMaxZ = if (facing == "NORTH") maxZ else minZ + backT
                    val frontMinZ = if (facing == "NORTH") minZ + 0.04f else minZ + backT
                    val frontMaxZ = if (facing == "NORTH") maxZ - backT else maxZ - 0.04f
                    // Backrest + rounded top bolster
                    addBox(minX, floorY + 0.40f, backMinZ, maxX, floorY + 0.90f, backMaxZ, TextureAtlasBuilder.TILE_FABRIC_SOFA, tint, collide = false)
                    mesh.addRoundedDome(cx, floorY + 0.88f, (backMinZ + backMaxZ) * 0.5f, sx * 0.48f, 0.08f, backT * 0.48f, 3, 10, tint.first, tint.second, tint.third, TextureAtlasBuilder.TILE_FABRIC_SOFA)
                    // Left & Right rolled armrests
                    addBox(minX, floorY + 0.26f, minZ, minX + armW, floorY + 0.62f, maxZ, TextureAtlasBuilder.TILE_FABRIC_SOFA, tint, collide = false)
                    addBox(maxX - armW, floorY + 0.26f, minZ, maxX, floorY + 0.62f, maxZ, TextureAtlasBuilder.TILE_FABRIC_SOFA, tint, collide = false)
                    mesh.addRoundedDome(minX + armW * 0.5f, floorY + 0.60f, cz, armW * 0.5f, 0.07f, sz * 0.48f, 3, 8, tint.first, tint.second, tint.third, TextureAtlasBuilder.TILE_FABRIC_SOFA)
                    mesh.addRoundedDome(maxX - armW * 0.5f, floorY + 0.60f, cz, armW * 0.5f, 0.07f, sz * 0.48f, 3, 8, tint.first, tint.second, tint.third, TextureAtlasBuilder.TILE_FABRIC_SOFA)
                    // Individual cushions
                    val usableX = (sx - armW * 2f) / cushions
                    for (cIdx in 0 until cushions) {
                        val cx0 = minX + armW + cIdx * usableX + 0.015f
                        val cx1 = cx0 + usableX - 0.03f
                        addBox(cx0, floorY + 0.40f, frontMinZ, cx1, floorY + 0.48f, frontMaxZ, TextureAtlasBuilder.TILE_FABRIC_SOFA, tint, collide = false)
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
        addFloorSlab(1.15f, 2.95f, -0.96f, 9.6f, 0.0f, 0.22f, TextureAtlasBuilder.TILE_OAK_FLOOR)
        addFloorSlab(1.15f, 2.95f, -9.1f, -6.04f, 0.0f, 0.22f, TextureAtlasBuilder.TILE_OAK_FLOOR)
        // Washroom Dark Warm Slate Floor Tile (Zero blue!)
        addBox(-11.4f, -0.01f, -8.9f, -3.2f, 0.014f, 1.1f, TextureAtlasBuilder.MAT_WASHROOM_SLATE, TINT_WHITE, collide = false)

        // Front Porch outside Front Door
        addFloorSlab(-4.2f, 4.2f, 9.6f, 13.8f, 0.0f, 0.22f, TextureAtlasBuilder.TILE_BASEMENT_STONE)

        // Second Floor (Y = 3.0) leaving Foyer Stairwell at X -2.84..-1.16, Z -1.60..3.00
        addFloorSlab(-11.6f, -2.84f, -9.1f, 9.6f, 3.0f, 0.22f, TextureAtlasBuilder.TILE_OAK_FLOOR)
        addFloorSlab(-1.16f, 11.6f, -9.1f, 9.6f, 3.0f, 0.22f, TextureAtlasBuilder.TILE_OAK_FLOOR)
        addFloorSlab(-2.90f, -1.10f, 2.98f, 9.6f, 3.0f, 0.22f, TextureAtlasBuilder.TILE_OAK_FLOOR)
        addFloorSlab(-2.90f, -1.10f, -9.1f, -1.58f, 3.0f, 0.22f, TextureAtlasBuilder.TILE_OAK_FLOOR)

        // Upper South Balcony above Front Porch (X -3.2..3.2, Z 9.6..12.6, Y = 3.0)
        addFloorSlab(-3.2f, 3.2f, 9.6f, 12.6f, 3.0f, 0.22f, TextureAtlasBuilder.TILE_BASEMENT_STONE)
        addBox(-3.2f, 3.92f, 12.42f, 3.2f, 4.04f, 12.60f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = true)
        for (bx in listOf(-3.0f, -2.0f, -1.0f, 0.0f, 1.0f, 2.0f, 3.0f)) {
            mesh.addCylinder(bx, 3.0f, 12.5f, 0.05f, 0.94f, 8, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        }
        colliders.add(Aabb(-3.2f, 3.0f, 12.40f, 3.2f, 4.05f, 12.62f))
        addBox(-3.2f, 3.0f, 9.55f, -3.02f, 4.02f, 12.60f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = true)
        addBox(3.02f, 3.0f, 9.55f, 3.2f, 4.02f, 12.60f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = true)

        // Ceiling (Y = 6.0)
        addFloorSlab(-11.6f, 11.6f, -9.1f, 9.6f, 6.25f, 0.22f, TextureAtlasBuilder.TILE_CEILING)

        // =========================================================================
        // 2. CLIMBABLE STAIRCASES & 3-SIDED BALUSTER GUARDRAILS
        // =========================================================================
        for (i in 0 until 15) {
            val z0 = 3.0f - (i.toFloat() / 15f) * 4.6f
            val z1 = 3.0f - ((i + 1).toFloat() / 15f) * 4.6f
            val yTop = ((i + 0.5f) / 15f) * 3.0f
            val yBottom = maxOf(0.0f, ((i - 1.2f) / 15f) * 3.0f)
            addBox(-2.82f, yBottom, z1, -1.18f, yTop - 0.04f, z0, TextureAtlasBuilder.TILE_WALLPAPER, TINT_WARM_WOOD, collide = false)
            addBox(-2.84f, yTop - 0.04f, z1 - 0.02f, -1.16f, yTop, z0 + 0.01f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        }
        stairs.add(
            StairRamp(
                minX = -2.88f, maxX = -1.12f,
                zSouth = 3.0f, yAtSouth = 0.0f,
                zNorth = -1.6f, yAtNorth = 3.0f,
                containMinZ = -1.85f, containMaxZ = 3.25f
            )
        )
        addBox(-2.98f, 0.0f, -1.62f, -2.84f, 2.98f, 2.96f, TextureAtlasBuilder.TILE_WALLPAPER, TINT_WALL, collide = true, blocksLos = true)
        addBox(-1.16f, 0.0f, -1.62f, -1.02f, 2.98f, 2.96f, TextureAtlasBuilder.TILE_WALLPAPER, TINT_WALL, collide = true, blocksLos = true)
        addBox(-2.84f, 0.0f, -1.62f, -1.16f, 1.82f, -1.38f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = true, blocksLos = true)

        addBox(-1.18f, 3.88f, -1.62f, -1.04f, 3.98f, 3.10f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        addBox(-2.96f, 3.88f, -1.62f, -2.82f, 3.98f, 3.10f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        addBox(-2.96f, 3.88f, 2.98f, -1.04f, 3.98f, 3.12f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        for (bz in listOf(-1.5f, -0.4f, 0.7f, 1.8f, 3.0f)) {
            mesh.addCylinder(-1.11f, 3.0f, bz, 0.045f, 0.90f, 8, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
            mesh.addCylinder(-2.89f, 3.0f, bz, 0.045f, 0.90f, 8, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        }
        mesh.addCylinder(-2.0f, 3.0f, 3.05f, 0.045f, 0.90f, 8, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        colliders.add(Aabb(-1.18f, 3.0f, -1.62f, -1.04f, 4.02f, 3.12f))
        colliders.add(Aabb(-2.96f, 3.0f, -1.62f, -2.82f, 4.02f, 3.12f))
        colliders.add(Aabb(-2.96f, 3.0f, 2.98f, -1.04f, 4.02f, 3.12f))

        for (i in 0 until 15) {
            val z0 = -0.95f - (i.toFloat() / 15f) * 5.1f
            val z1 = -0.95f - ((i + 1).toFloat() / 15f) * 5.1f
            val yTop = -((i + 0.5f) / 15f) * 3.0f
            val yBottom = maxOf(-3.0f, -((i + 2.4f) / 15f) * 3.0f)
            addBox(1.22f, yBottom, z1, 2.86f, yTop, z0, TextureAtlasBuilder.TILE_BASEMENT_STONE, collide = false)
        }
        stairs.add(
            StairRamp(
                minX = 1.16f, maxX = 2.92f,
                zSouth = -0.95f, yAtSouth = 0.0f,
                zNorth = -6.05f, yAtNorth = -3.0f,
                containMinZ = -6.30f, containMaxZ = -0.72f
            )
        )
        addBox(1.04f, 0.0f, -6.14f, 1.18f, 0.98f, -0.90f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = true)
        addBox(2.90f, 0.0f, -6.14f, 3.04f, 0.98f, -0.90f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = true)
        addBox(1.04f, 0.0f, -6.18f, 3.04f, 0.98f, -6.04f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = true)
        addBox(1.06f, -3.0f, -6.02f, 1.20f, -0.22f, -0.95f, TextureAtlasBuilder.TILE_BASEMENT_STONE, TINT_WHITE, collide = true, blocksLos = true)
        addBox(2.88f, -3.0f, -6.02f, 3.02f, -0.22f, -0.95f, TextureAtlasBuilder.TILE_BASEMENT_STONE, TINT_WHITE, collide = true, blocksLos = true)

        // =========================================================================
        // 3. BASEMENT WALLS & CELLAR PROPS (Y = -3.0 .. -0.22)
        // =========================================================================
        addWallX(-6.0f, 6.0f, -9.0f, -3.0f, -0.22f, TextureAtlasBuilder.TILE_BASEMENT_STONE)
        addWallX(-6.0f, 6.0f, 2.0f, -3.0f, -0.22f, TextureAtlasBuilder.TILE_BASEMENT_STONE)
        addWallZ(-6.0f, -9.0f, 2.0f, -3.0f, -0.22f, TextureAtlasBuilder.TILE_BASEMENT_STONE)
        addWallZ(6.0f, -9.0f, 2.0f, -3.0f, -0.22f, TextureAtlasBuilder.TILE_BASEMENT_STONE)

        // Cylindrical Boiler / Furnace + Overhead Copper Steam Pipes + Gauge
        mesh.addCylinder(-4.9f, -3.0f, -7.8f, 0.72f, 2.0f, 12, 0.28f, 0.30f, 0.34f, TextureAtlasBuilder.TILE_METAL)
        mesh.addCylinder(-4.9f, -1.0f, -7.8f, 0.18f, 0.78f, 10, 0.72f, 0.44f, 0.24f, TextureAtlasBuilder.TILE_METAL)
        mesh.addCylinder(-4.9f, -2.0f, -7.06f, 0.10f, 0.04f, 10, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
        addBox(-4.9f, -0.58f, -7.90f, 1.0f, -0.44f, -7.70f, TextureAtlasBuilder.TILE_METAL, Triple(0.68f, 0.42f, 0.24f), collide = false)
        colliders.add(Aabb(-5.65f, -3.0f, -8.55f, -4.15f, -0.9f, -7.05f))

        // Basement Storage Rack (North Wall) + Barrels + Crates + Workbench + Deep Bench Drawer
        addBox(-3.6f, -3.0f, -8.85f, -0.8f, -2.92f, -8.15f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_DARK_WOOD, collide = false)
        addBox(-3.6f, -2.15f, -8.85f, -0.8f, -2.07f, -8.15f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_DARK_WOOD, collide = false)
        addBox(-3.6f, -1.35f, -8.85f, -0.8f, -1.27f, -8.15f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_DARK_WOOD, collide = false)
        for (px in listOf(-3.55f, -2.2f, -0.85f)) {
            addBox(px - 0.04f, -3.0f, -8.85f, px + 0.04f, -1.25f, -8.15f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        }
        addBox(-3.3f, -2.07f, -8.72f, -2.5f, -1.55f, -8.25f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_OAK_WOOD, collide = false)
        addBox(-1.9f, -1.27f, -8.70f, -1.1f, -0.78f, -8.28f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_WARM_WOOD, collide = false)
        colliders.add(Aabb(-3.65f, -3.0f, -8.90f, -0.75f, -1.20f, -8.10f))

        // Wine / Cider Barrels (North-East & West Cellar)
        mesh.addTaperedCylinder(5.20f, -3.0f, -7.85f, 0.42f, 0.38f, 1.05f, 12, 0.65f, 0.44f, 0.28f, TextureAtlasBuilder.MAT_OAK_FURNITURE)
        mesh.addCylinder(5.20f, -2.75f, -7.85f, 0.43f, 0.05f, 12, 0.22f, 0.24f, 0.28f, TextureAtlasBuilder.TILE_METAL)
        mesh.addCylinder(5.20f, -2.18f, -7.85f, 0.40f, 0.05f, 12, 0.22f, 0.24f, 0.28f, TextureAtlasBuilder.TILE_METAL)
        colliders.add(Aabb(4.72f, -3.0f, -8.35f, 5.68f, -1.9f, -7.35f))

        addBox(4.3f, -3.0f, -5.2f, 5.7f, -1.8f, -3.6f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_WARM_WOOD)
        addBox(4.5f, -3.0f, -2.6f, 5.7f, -2.1f, -1.4f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_OAK_WOOD)
        addHollowCabinetUnit(-5.7f, -3.0f, -4.2f, -4.5f, -2.12f, -1.6f, openFace = "EAST", bodyTile = TextureAtlasBuilder.MAT_OAK_FURNITURE, bodyTint = TINT_OAK_WOOD)
        // Recessed deep drawer (seated 0.64m deep inside the cellar bench bay!)
        drawers.add(DrawerEntity("drawer_basement_bench", "Cellar Bench Drawer", Vec3(-4.82f, -2.38f, -2.9f), 0.64f, 0.20f, 0.96f, Vec3(1f, 0f, 0f), maxSlide = 0.40f))
        mesh.addCylinder(-1.5f, -0.68f, -2.5f, 0.02f, 0.45f, 6, 0.3f, 0.3f, 0.3f, TextureAtlasBuilder.TILE_METAL)
        mesh.addRoundedDome(-1.5f, -0.78f, -2.5f, 0.10f, 0.12f, 0.10f, 3, 8, 1f, 0.96f, 0.85f, TextureAtlasBuilder.TILE_LAMP_GLOW)

        val breakerBoxBox = Aabb(-3.08f, -2.12f, 1.56f, -1.92f, -1.06f, 1.94f)

        addBox(-5.85f, -3.0f, 0.2f, -4.85f, -0.95f, 1.65f, TextureAtlasBuilder.TILE_METAL)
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
        // 4. GROUND FLOOR WALLS (Y = 0.0 .. 2.88) — SPLIT-FACE SO WASHROOM NEVER BLEEDS!
        // =========================================================================
        addWallX(-11.5f, 11.5f, -9.0f, 0.0f, 2.88f, TextureAtlasBuilder.TILE_WALLPAPER, doorMinX = -0.75f, doorMaxX = 0.75f)
        addWallX(-11.5f, 11.5f, 9.5f, 0.0f, 2.88f, TextureAtlasBuilder.TILE_WALLPAPER, doorMinX = -0.75f, doorMaxX = 0.75f)
        addWallZ(-11.5f, -9.0f, 9.5f, 0.0f, 2.88f, TextureAtlasBuilder.TILE_WALLPAPER)
        addWallZ(11.5f, -9.0f, 9.5f, 0.0f, 2.88f, TextureAtlasBuilder.TILE_WALLPAPER)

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
            minX = -11.5f, maxX = -3.2f, zCenter = 1.2f, bottomY = 0.0f, topY = 2.88f,
            tile = TextureAtlasBuilder.TILE_WALLPAPER,
            northTile = TextureAtlasBuilder.TILE_BATHROOM, northTint = TINT_MARBLE_IVORY,
            southTile = TextureAtlasBuilder.TILE_WALLPAPER, southTint = TINT_WALL
        )
        // Washroom interior West & North Cream Marble wall cladding (so ALL 4 bathroom walls are Cream Marble!)
        addBox(-11.38f, 0.0f, -8.88f, -11.34f, 2.86f, 1.08f, TextureAtlasBuilder.TILE_BATHROOM, TINT_MARBLE_IVORY, collide = false)
        addBox(-11.38f, 0.0f, -8.88f, -3.32f, 2.86f, -8.84f, TextureAtlasBuilder.TILE_BATHROOM, TINT_MARBLE_IVORY, collide = false)

        // Kitchen & Study partitions
        addWallZ(3.2f, 1.2f, 9.5f, 0.0f, 2.88f, TextureAtlasBuilder.TILE_WALLPAPER, doorMinZ = 4.6f, doorMaxZ = 6.1f)
        addWallZ(3.2f, -9.0f, 1.2f, 0.0f, 2.88f, TextureAtlasBuilder.TILE_WALLPAPER)
        addWallX(3.2f, 11.5f, 1.2f, 0.0f, 2.88f, TextureAtlasBuilder.TILE_WALLPAPER, doorMinX = 6.3f, doorMaxX = 7.8f)

        // Basement Doorway matches Staircase clear width (1.22..2.86)
        addWallX(1.04f, 3.2f, -0.9f, 0.0f, 2.88f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, doorMinX = 1.22f, doorMaxX = 2.86f)

        // Dark Walnut Wainscoting Trim around Ground Floor Foyer & Living Room
        addWainscotingZ(-3.08f, 6.2f, 9.38f, 0.0f, 1f)
        addWainscotingZ(3.08f, 6.2f, 9.38f, 0.0f, -1f)
        addWainscotingZ(-3.08f, -2.6f, 4.5f, 0.0f, 1f)

        // =========================================================================
        // 5. GROUND FLOOR FURNISHINGS & GALLERY PAINTINGS
        // =========================================================================
        // --- MAIN FOYER ---
        addBox(-1.1f, 0.012f, 4.0f, 1.1f, 0.028f, 9.2f, TextureAtlasBuilder.TILE_RUG_RED, collide = false)
        addChandelier(0.0f, 2.80f, 5.7f)
        addHollowCabinetUnit(1.8f, 0.0f, 7.6f, 2.9f, 0.82f, 9.1f, openFace = "WEST", midShelfY = 0.40f)
        cabinets.add(DoorEntity("cab_foyer_console", "Foyer Console Cabinet", Vec3(1.80f, 0.05f, 7.68f), 1.34f, 0.70f, 0.05f, -90f, -198f, woodColor = TINT_WARM_WOOD))
        addTableLamp(2.35f, 0.82f, 8.35f, scale = 0.9f)
        addPottedPlant(2.55f, 0.0f, 6.85f, scale = 0.95f)
        // Coat & umbrella stand near Front Door West side
        mesh.addCylinder(-2.65f, 0.0f, 8.65f, 0.20f, 0.05f, 10, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addCylinder(-2.65f, 0.05f, 8.65f, 0.04f, 1.72f, 8, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        addBox(-2.82f, 1.66f, 8.62f, -2.48f, 1.72f, 8.68f, TextureAtlasBuilder.TILE_METAL, TINT_BRASS, collide = false)
        addBox(-2.68f, 1.66f, 8.48f, -2.62f, 1.72f, 8.82f, TextureAtlasBuilder.TILE_METAL, TINT_BRASS, collide = false)
        colliders.add(Aabb(-2.90f, 0.0f, 8.40f, -2.40f, 1.75f, 8.90f))
        // MONA LISA (363x550 -> 0.79m x 1.20m) mounted on Foyer East Wall facing West!
        addFramedPainting(3.08f, 1.68f, 2.95f, artWidth = 0.79f, artHeight = 1.20f, facing = "WEST", paintingMatId = TextureAtlasBuilder.MAT_PAINTING_MONA)

        // --- BIG LIVING ROOM (X -11.5..-3.2, Z 1.2..9.5) ---
        addBox(-9.8f, 0.012f, 3.6f, -5.8f, 0.028f, 7.2f, TextureAtlasBuilder.TILE_RUG_RED, collide = false)
        // Brick Fireplace + Oak Mantlepiece + Logs & Embers
        addBox(-11.38f, 0.0f, 3.6f, -10.35f, 2.85f, 6.6f, TextureAtlasBuilder.TILE_FIREPLACE_BRICK)
        addBox(-10.38f, 1.18f, 3.48f, -10.10f, 1.28f, 6.72f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        addBox(-10.35f, 0.08f, 4.3f, -10.22f, 0.72f, 5.9f, TextureAtlasBuilder.TILE_LAMP_GLOW, Triple(1.0f, 0.45f, 0.12f), collide = false)
        mesh.addCylinder(-10.26f, 0.14f, 4.7f, 0.07f, 0.85f, 8, 0.25f, 0.16f, 0.10f, TextureAtlasBuilder.TILE_MAHOGANY)
        // CREATION OF ADAM (662x302 -> 2.08m x 0.95m) mounted above Fireplace Mantle facing East!
        addFramedPainting(-10.35f, 1.94f, 5.10f, artWidth = 2.08f, artHeight = 0.95f, facing = "EAST", paintingMatId = TextureAtlasBuilder.MAT_PAINTING_ADAM)

        // Properly oriented Chesterfield sofas & armchair facing the hearth & coffee table!
        addSofa(cx = -7.00f, floorY = 0.0f, cz = 5.10f, length = 2.55f, depth = 0.94f, facing = "WEST", tint = TINT_SOFA_CRIMSON)
        addSofa(cx = -8.65f, floorY = 0.0f, cz = 7.45f, length = 1.78f, depth = 0.90f, facing = "NORTH", tint = TINT_SOFA_CRIMSON)
        addSofa(cx = -6.85f, floorY = 0.0f, cz = 1.95f, length = 1.04f, depth = 0.88f, facing = "SOUTH", tint = TINT_SOFA_EMERALD)

        // Rectangular Oak Coffee Table in front of the main sofa
        addBox(-9.15f, 0.40f, 4.38f, -8.25f, 0.46f, 5.82f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_OAK_WOOD, collide = false)
        for (lx in listOf(-9.05f, -8.35f)) {
            for (lz in listOf(4.48f, 5.72f)) {
                mesh.addTaperedCylinder(lx, 0.0f, lz, 0.03f, 0.045f, 0.40f, 8, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
            }
        }
        colliders.add(Aabb(-9.15f, 0.0f, 4.38f, -8.25f, 0.48f, 5.82f))
        noiseProps.add(NoisePropEntity("prop_living_vase", "Ceramic Vase", Vec3(-8.70f, 0.46f, 5.45f), color = Triple(0.84f, 0.58f, 0.42f)))
        addBox(-8.92f, 0.46f, 4.72f, -8.52f, 0.51f, 5.08f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)

        // Living Room Media Credenza + Openable Paneled Doors + Retro TV + Side Lamp
        addHollowCabinetUnit(-4.6f, 0.0f, 7.5f, -3.4f, 0.72f, 9.2f, openFace = "WEST", bodyTint = TINT_DARK_WOOD, midShelfY = 0.36f)
        cabinets.add(DoorEntity("cab_living_1", "Living Credenza Door L", Vec3(-4.60f, 0.05f, 7.56f), 0.78f, 0.62f, 0.045f, -90f, -195f, woodColor = TINT_DARK_WOOD))
        cabinets.add(DoorEntity("cab_living_2", "Living Credenza Door R", Vec3(-4.60f, 0.05f, 9.14f), 0.78f, 0.62f, 0.045f, 90f, 195f, woodColor = TINT_DARK_WOOD))
        addBox(-4.35f, 0.72f, 8.05f, -3.65f, 1.32f, 8.85f, TextureAtlasBuilder.TILE_METAL, TINT_DARK_WOOD, collide = false)
        addBox(-4.37f, 0.78f, 8.12f, -4.34f, 1.24f, 8.70f, TextureAtlasBuilder.TILE_METAL, Triple(0.14f, 0.16f, 0.18f), collide = false)
        addGrandfatherClock(-10.90f, 0.0f, 1.85f, facing = "EAST")
        addPottedPlant(-3.8f, 0.0f, 1.9f, scale = 0.95f)

        // Living Room Wardrobe (Hideable)
        addBox(-11.3f, 0.0f, 7.4f, -10.2f, 2.15f, 9.1f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_WARM_WOOD)
        addBox(-11.34f, 2.12f, 7.36f, -10.16f, 2.24f, 9.14f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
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
        addBox(10.24f, 0.05f, 3.45f, 11.32f, 0.92f, 3.51f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        addBox(10.24f, 0.05f, 4.72f, 11.32f, 0.92f, 4.78f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        addBox(10.24f, 0.05f, 5.82f, 11.32f, 0.92f, 5.88f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        // Tiled Kitchen Backsplash along East Counter Wall
        addBox(11.34f, 0.98f, 2.15f, 11.38f, 1.88f, 7.65f, TextureAtlasBuilder.TILE_BATHROOM, TINT_MARBLE_IVORY, collide = false)

        // Deep Recessed Kitchen Drawers (seated inside counter bays!)
        drawers.add(DrawerEntity("drawer_kitchen_1", "Kitchen Drawer 1", Vec3(10.54f, 0.74f, 2.85f), 0.64f, 0.20f, 1.02f, Vec3(-1f, 0f, 0f), maxSlide = 0.40f))
        drawers.add(DrawerEntity("drawer_kitchen_2", "Kitchen Drawer 2", Vec3(10.54f, 0.74f, 4.10f), 0.64f, 0.20f, 1.02f, Vec3(-1f, 0f, 0f), maxSlide = 0.40f))
        cabinets.add(DoorEntity("cab_kitchen_1", "Kitchen Cabinet L", Vec3(10.22f, 0.05f, 2.30f), 1.08f, 0.50f, 0.045f, -90f, -198f, woodColor = TINT_WARM_WOOD))
        cabinets.add(DoorEntity("cab_kitchen_2", "Kitchen Cabinet M", Vec3(10.22f, 0.05f, 3.56f), 1.08f, 0.50f, 0.045f, -90f, -198f, woodColor = TINT_WARM_WOOD))
        cabinets.add(DoorEntity("cab_kitchen_sink", "Kitchen Under-Sink Cabinet", Vec3(10.22f, 0.05f, 5.95f), 1.48f, 0.84f, 0.045f, -90f, -198f, woodColor = TINT_WARM_WOOD))

        // Stove Burners + Copper Pot + Hood + Sink + Dual-Door Fridge + Pantry Rack
        addBox(10.35f, 0.98f, 5.00f, 11.25f, 1.04f, 5.75f, TextureAtlasBuilder.TILE_METAL, TINT_DARK_WOOD, collide = false)
        mesh.addCylinder(10.65f, 1.045f, 5.25f, 0.12f, 0.015f, 10, 0.15f, 0.16f, 0.18f, TextureAtlasBuilder.TILE_METAL)
        mesh.addCylinder(10.95f, 1.045f, 5.52f, 0.12f, 0.015f, 10, 0.15f, 0.16f, 0.18f, TextureAtlasBuilder.TILE_METAL)
        mesh.addTaperedCylinder(10.65f, 1.06f, 5.25f, 0.11f, 0.12f, 0.14f, 10, 0.78f, 0.44f, 0.24f, TextureAtlasBuilder.TILE_METAL)
        addBox(10.35f, 2.0f, 4.9f, 11.38f, 2.85f, 5.85f, TextureAtlasBuilder.TILE_METAL, collide = false)
        addBox(10.38f, 0.96f, 6.20f, 11.12f, 0.99f, 7.10f, TextureAtlasBuilder.TILE_METAL, Triple(0.28f, 0.30f, 0.34f), collide = false)
        mesh.addCylinder(11.16f, 0.98f, 6.65f, 0.03f, 0.22f, 8, TINT_CHROME.first, TINT_CHROME.second, TINT_CHROME.third, TextureAtlasBuilder.TILE_METAL)
        addBox(10.2f, 0.0f, 7.8f, 11.35f, 2.15f, 9.2f, TextureAtlasBuilder.TILE_METAL, TINT_PORCELAIN)
        addBox(10.17f, 1.24f, 7.92f, 10.20f, 1.72f, 7.98f, TextureAtlasBuilder.TILE_METAL, TINT_CHROME, collide = false)
        addBox(10.17f, 0.72f, 7.92f, 10.20f, 1.12f, 7.98f, TextureAtlasBuilder.TILE_METAL, TINT_CHROME, collide = false)
        addBox(10.20f, 1.15f, 7.85f, 10.22f, 1.18f, 9.15f, TextureAtlasBuilder.TILE_METAL, TINT_DARK_WOOD, collide = false)
        addHollowCabinetUnit(10.72f, 1.86f, 2.3f, 11.38f, 2.66f, 4.7f, openFace = "WEST", bodyTint = TINT_WARM_WOOD)
        cabinets.add(DoorEntity("cab_kitchen_upper_1", "Upper Kitchen Cabinet 1", Vec3(10.72f, 1.90f, 2.36f), 1.10f, 0.72f, 0.04f, -90f, -198f, woodColor = TINT_WARM_WOOD))
        cabinets.add(DoorEntity("cab_kitchen_upper_2", "Upper Kitchen Cabinet 2", Vec3(10.72f, 1.90f, 3.55f), 1.10f, 0.72f, 0.04f, -90f, -198f, woodColor = TINT_WARM_WOOD))
        // Corner Kitchen Pantry Rack (South-West corner, keeping waypoints clear)
        addBox(3.45f, 0.0f, 8.75f, 4.35f, 1.85f, 9.35f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_OAK_WOOD)
        addPottedPlant(3.75f, 0.0f, 1.75f, scale = 0.85f)

        addTableWithChairs(6.6f, 0.0f, 5.2f, 1.5f, 2.4f, chairsCount = 4)
        addBox(6.35f, 0.76f, 4.25f, 6.85f, 0.775f, 6.15f, TextureAtlasBuilder.TILE_RUG_RED, collide = false)
        addChandelier(6.6f, 2.80f, 5.2f)
        noiseProps.add(NoisePropEntity("prop_kitchen_kettle", "Metal Kettle", Vec3(6.6f, 0.775f, 5.0f), color = Triple(0.84f, 0.86f, 0.90f)))

        // --- REDESIGNED WARM CREAM MARBLE & SLATE WASHROOM (X -11.5..-3.2, Z -9.0..1.2) ---
        // 1) Ivory Porcelain Alcove Bathtub + Cream Basin + Tarnished Brass Faucet & Shower + Crimson Bath Mat
        addBox(-11.24f, 0.0f, -8.74f, -9.42f, 0.14f, -5.96f, TextureAtlasBuilder.TILE_WHITE_SOLID, TINT_PORCELAIN, collide = false)
        addBox(-11.15f, 0.14f, -8.62f, -9.52f, 0.155f, -6.08f, TextureAtlasBuilder.TILE_BATHROOM, TINT_MARBLE_IVORY, collide = false)
        addBox(-11.36f, 0.0f, -8.86f, -11.22f, 0.58f, -5.84f, TextureAtlasBuilder.TILE_WHITE_SOLID, TINT_PORCELAIN, collide = false)
        addBox(-9.44f, 0.0f, -8.86f, -9.30f, 0.58f, -5.84f, TextureAtlasBuilder.TILE_WHITE_SOLID, TINT_PORCELAIN, collide = false)
        addBox(-11.36f, 0.0f, -8.86f, -9.30f, 0.58f, -8.72f, TextureAtlasBuilder.TILE_WHITE_SOLID, TINT_PORCELAIN, collide = false)
        addBox(-11.36f, 0.0f, -5.98f, -9.30f, 0.58f, -5.84f, TextureAtlasBuilder.TILE_WHITE_SOLID, TINT_PORCELAIN, collide = false)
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
        addBox(-9.10f, 0.015f, -8.10f, -8.25f, 0.032f, -6.50f, TextureAtlasBuilder.TILE_FABRIC_SOFA, TINT_MAT_CRIMSON, collide = false)

        // 2) Ivory Porcelain Toilet with Walnut Seat + Brass Flush Lever + Wall Paper Dispenser
        mesh.addTaperedCylinder(-10.72f, 0.0f, -3.55f, 0.19f, 0.14f, 0.18f, 12, TINT_PORCELAIN.first, TINT_PORCELAIN.second, TINT_PORCELAIN.third, TextureAtlasBuilder.TILE_WHITE_SOLID)
        mesh.addTaperedCylinder(-10.72f, 0.18f, -3.55f, 0.16f, 0.25f, 0.24f, 12, TINT_PORCELAIN.first, TINT_PORCELAIN.second, TINT_PORCELAIN.third, TextureAtlasBuilder.TILE_WHITE_SOLID)
        mesh.addCylinder(-10.72f, 0.42f, -3.55f, 0.255f, 0.038f, 12, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addCylinder(-10.72f, 0.450f, -3.55f, 0.175f, 0.012f, 10, 0.22f, 0.20f, 0.18f, TextureAtlasBuilder.TILE_WHITE_SOLID)
        addBox(-11.35f, 0.40f, -3.96f, -10.98f, 0.96f, -3.14f, TextureAtlasBuilder.TILE_WHITE_SOLID, TINT_PORCELAIN, collide = false)
        addBox(-11.37f, 0.96f, -3.99f, -10.95f, 1.01f, -3.11f, TextureAtlasBuilder.TILE_WHITE_SOLID, TINT_PORCELAIN, collide = false)
        addBox(-11.02f, 0.86f, -3.12f, -10.94f, 0.90f, -3.02f, TextureAtlasBuilder.TILE_METAL, TINT_BRASS, collide = false)
        colliders.add(Aabb(-11.36f, 0.0f, -4.00f, -10.42f, 1.02f, -3.10f))

        // 3) Warm Honey-Oak Vanity Cabinet + Cream Marble Top + Brass Faucet + Beveled Mirror & Warm Sconces
        addHollowCabinetUnit(
            minX = -11.35f, minY = 0.0f, minZ = -1.75f,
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
        addBox(-11.34f, 1.08f, -1.42f, -11.27f, 2.02f, 0.32f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        addBox(-11.30f, 1.15f, -1.34f, -11.25f, 1.95f, 0.24f, TextureAtlasBuilder.TILE_METAL, Triple(0.76f, 0.74f, 0.70f), collide = false)
        mesh.addRoundedDome(-11.22f, 2.06f, -1.00f, 0.07f, 0.08f, 0.07f, 3, 8, 1f, 0.92f, 0.74f, TextureAtlasBuilder.TILE_LAMP_GLOW)
        mesh.addRoundedDome(-11.22f, 2.06f, -0.10f, 0.07f, 0.08f, 0.07f, 3, 8, 1f, 0.92f, 0.74f, TextureAtlasBuilder.TILE_LAMP_GLOW)
        // Brass Towel Rack + Hanging Cream Linen Towel + Oak Linen Shelf on North Wall
        addBox(-8.2f, 1.25f, 0.96f, -6.9f, 1.30f, 1.04f, TextureAtlasBuilder.TILE_METAL, TINT_BRASS, collide = false)
        addBox(-7.95f, 0.65f, 0.93f, -7.15f, 1.28f, 1.00f, TextureAtlasBuilder.TILE_FABRIC_SOFA, TINT_TOWEL_CREAM, collide = false)
        addBox(-7.6f, 1.52f, -8.84f, -5.6f, 1.58f, -8.46f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_OAK_WOOD, collide = false)
        addBox(-7.3f, 1.58f, -8.78f, -6.7f, 1.72f, -8.52f, TextureAtlasBuilder.TILE_FABRIC_SOFA, TINT_TOWEL_CREAM, collide = false)
        mesh.addCylinder(-6.1f, 1.58f, -8.65f, 0.055f, 0.16f, 8, 0.68f, 0.48f, 0.30f, TextureAtlasBuilder.TILE_LAMP_GLOW)

        // Deep Recessed Vanity Drawer + Twin Oak Cabinet Doors
        drawers.add(DrawerEntity("drawer_bath_vanity", "Vanity Drawer", Vec3(-10.59f, 0.66f, -0.55f), 0.62f, 0.19f, 0.95f, Vec3(1f, 0f, 0f), maxSlide = 0.38f, woodColor = TINT_OAK_WOOD))
        cabinets.add(DoorEntity("cab_bath_vanity_l", "Vanity Door L", Vec3(-10.28f, 0.05f, -1.66f), 1.06f, 0.48f, 0.045f, -90f, 20f, woodColor = TINT_OAK_WOOD))
        cabinets.add(DoorEntity("cab_bath_vanity_r", "Vanity Door R", Vec3(-10.28f, 0.05f, 0.56f), 1.06f, 0.48f, 0.045f, 90f, -20f, woodColor = TINT_OAK_WOOD))

        // --- BIG STUDY & SAFE ROOM (X 3.2..11.5, Z -9.0..1.2) ---
        addBox(5.2f, 0.012f, -6.5f, 9.6f, 0.028f, -2.2f, TextureAtlasBuilder.TILE_RUG_RED, collide = false)
        // Executive Desk with real hollowed pedestal chest so Study Drawer seats solidly inside!
        addHollowCabinetUnit(7.80f, 0.0f, -6.75f, 8.65f, 0.70f, -4.85f, openFace = "WEST", bodyTint = TINT_DARK_WOOD, midShelfY = 0.36f)
        addTableWithChairs(8.5f, 0.0f, -5.8f, 1.4f, 2.2f, chairsCount = 2)
        addTableLamp(8.5f, 0.76f, -6.4f, scale = 0.88f)
        addBox(8.2f, 0.76f, -5.4f, 8.6f, 0.86f, -5.1f, TextureAtlasBuilder.TILE_RUG_RED, collide = false)
        drawers.add(DrawerEntity("drawer_study_desk", "Study Desk Drawer", Vec3(8.12f, 0.56f, -5.8f), 0.60f, 0.20f, 0.85f, Vec3(-1f, 0f, 0f), maxSlide = 0.38f))

        // Tall Library Bookcase + Books + Lower Paneled Cabinets
        addHollowCabinetUnit(3.45f, 0.0f, -8.85f, 6.20f, 2.30f, -8.15f, openFace = "SOUTH", bodyTint = TINT_DARK_WOOD, midShelfY = 0.90f)
        addBox(3.52f, 1.42f, -8.78f, 6.13f, 1.47f, -8.20f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        addBox(3.52f, 1.88f, -8.78f, 6.13f, 1.93f, -8.20f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        addBox(3.7f, 1.47f, -8.65f, 4.1f, 1.76f, -8.30f, TextureAtlasBuilder.TILE_RUG_RED, collide = false)
        addBox(4.12f, 1.47f, -8.65f, 4.45f, 1.72f, -8.30f, TextureAtlasBuilder.TILE_FABRIC_SOFA, TINT_SOFA_EMERALD, collide = false)
        addBox(5.1f, 0.92f, -8.65f, 5.65f, 1.22f, -8.30f, TextureAtlasBuilder.TILE_FABRIC_SOFA, TINT_SOFA_CRIMSON, collide = false)
        addBox(3.75f, 1.93f, -8.65f, 4.35f, 2.20f, -8.30f, TextureAtlasBuilder.TILE_FABRIC_SOFA, TINT_SOFA_VELVET_PLUM, collide = false)
        cabinets.add(DoorEntity("cab_study_bookcase_l", "Bookcase Cabinet L", Vec3(3.52f, 0.05f, -8.15f), 1.26f, 0.80f, 0.045f, 0f, -110f, woodColor = TINT_DARK_WOOD))
        cabinets.add(DoorEntity("cab_study_bookcase_r", "Bookcase Cabinet R", Vec3(6.13f, 0.05f, -8.15f), 1.26f, 0.80f, 0.045f, 180f, 290f, woodColor = TINT_DARK_WOOD))

        // Properly oriented Study Reading Loveseat facing East into Study + Side Table + Filing Cabinet
        addSofa(cx = 4.10f, floorY = 0.0f, cz = -2.05f, length = 1.65f, depth = 0.88f, facing = "EAST", tint = TINT_SOFA_EMERALD)
        addRoundTable(4.05f, 0.0f, -3.55f, radius = 0.42f, addLamp = true)
        addBox(10.35f, 0.0f, -8.75f, 11.30f, 1.55f, -7.75f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD)
        addPottedPlant(10.8f, 0.0f, -6.9f, scale = 0.95f)
        addFramedPainting(8.35f, 1.68f, -8.87f, artWidth = 1.20f, artHeight = 0.88f, facing = "SOUTH", paintingMatId = TextureAtlasBuilder.TILE_PAINTING)

        // Iron Safe Cabinet (hollow steel housing)
        addBox(10.1f, 0.0f, -1.8f, 11.35f, 1.4f, -1.68f, TextureAtlasBuilder.TILE_METAL)
        addBox(10.1f, 0.0f, -0.62f, 11.35f, 1.4f, -0.5f, TextureAtlasBuilder.TILE_METAL)
        addBox(11.22f, 0.0f, -1.8f, 11.35f, 1.4f, -0.5f, TextureAtlasBuilder.TILE_METAL)
        addBox(10.1f, 1.26f, -1.8f, 11.35f, 1.4f, -0.5f, TextureAtlasBuilder.TILE_METAL)
        addBox(10.1f, 0.0f, -1.8f, 11.35f, 0.14f, -0.5f, TextureAtlasBuilder.TILE_METAL)

        // =========================================================================
        // 6. SECOND FLOOR WALLS, WIDENED HALLWAY & FURNISHED BEDROOMS/NURSERY/ATTIC (Y = 3.0 .. 6.0)
        // =========================================================================
        addWallX(-11.5f, 11.5f, -9.0f, 3.0f, 6.0f, TextureAtlasBuilder.TILE_WALLPAPER)
        addWallX(-11.5f, 11.5f, 9.5f, 3.0f, 6.0f, TextureAtlasBuilder.TILE_WALLPAPER, doorMinX = -0.75f, doorMaxX = 0.75f)
        addWallZ(-11.5f, -9.0f, 9.5f, 3.0f, 6.0f, TextureAtlasBuilder.TILE_WALLPAPER)
        addWallZ(11.5f, -9.0f, 9.5f, 3.0f, 6.0f, TextureAtlasBuilder.TILE_WALLPAPER)

        addWallZ(-4.6f, -1.0f, 9.5f, 3.0f, 6.0f, TextureAtlasBuilder.TILE_WALLPAPER, doorMinZ = 4.6f, doorMaxZ = 6.1f)
        addWallX(-11.5f, -4.6f, -1.0f, 3.0f, 6.0f, TextureAtlasBuilder.TILE_WALLPAPER)
        addWallZ(-4.6f, -9.0f, -1.0f, 3.0f, 6.0f, TextureAtlasBuilder.TILE_WALLPAPER, doorMinZ = -4.6f, doorMaxZ = -3.1f)
        addWallZ(4.6f, -1.0f, 9.5f, 3.0f, 6.0f, TextureAtlasBuilder.TILE_WALLPAPER, doorMinZ = 4.6f, doorMaxZ = 6.1f)
        addWallX(4.6f, 11.5f, -1.0f, 3.0f, 6.0f, TextureAtlasBuilder.TILE_WALLPAPER)
        addWallZ(4.6f, -9.0f, -1.0f, 3.0f, 6.0f, TextureAtlasBuilder.TILE_WALLPAPER, doorMinZ = -4.6f, doorMaxZ = -3.1f)

        // --- WIDENED UPPER HALLWAY ---
        addBox(-1.6f, 3.012f, 4.4f, 1.6f, 3.028f, 7.6f, TextureAtlasBuilder.TILE_RUG_RED, collide = false)
        addRoundTable(0.0f, 3.0f, 6.0f, radius = 0.85f, addLamp = true)
        addChandelier(0.0f, 5.90f, 6.0f)
        addPottedPlant(-4.0f, 3.0f, 8.8f, scale = 0.9f)
        addPottedPlant(4.0f, 3.0f, 8.8f, scale = 0.9f)
        // Hallway Upholstered Bench along East South Wall
        addSofa(cx = 3.25f, floorY = 3.0f, cz = 8.45f, length = 1.45f, depth = 0.68f, facing = "NORTH", tint = TINT_SOFA_VELVET_PLUM)
        // GIRL WITH A PEARL EARRING (463x663 -> 0.82m x 1.18m) in ornate frame on Upper Hallway South Wall!
        addFramedPainting(-2.25f, 4.65f, 9.37f, artWidth = 0.82f, artHeight = 1.18f, facing = "NORTH", paintingMatId = TextureAtlasBuilder.MAT_PAINTING_PEARL)
        addFramedPainting(2.25f, 4.65f, 9.37f, artWidth = 0.86f, artHeight = 1.12f, facing = "NORTH", paintingMatId = TextureAtlasBuilder.TILE_PAINTING)

        // --- MASTER BEDROOM (Spawn Room) ---
        addBox(-10.0f, 3.012f, 2.5f, -5.6f, 3.028f, 7.6f, TextureAtlasBuilder.TILE_RUG_RED, collide = false)
        addBox(-11.2f, 3.52f, 1.3f, -8.8f, 3.84f, 3.3f, TextureAtlasBuilder.TILE_FABRIC_SOFA, TINT_SOFA_CRIMSON)
        addBox(-11.2f, 3.0f, 1.3f, -11.0f, 4.25f, 3.3f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD)
        addBox(-11.24f, 4.20f, 1.24f, -10.96f, 4.34f, 3.36f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        mesh.addCylinder(-8.89f, 3.0f, 1.39f, 0.07f, 0.55f, 8, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addCylinder(-8.89f, 3.0f, 3.21f, 0.07f, 0.55f, 8, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        colliders.add(Aabb(-8.98f, 3.0f, 1.3f, -8.8f, 3.55f, 1.48f))
        colliders.add(Aabb(-8.98f, 3.0f, 3.12f, -8.8f, 3.55f, 3.3f))
        mesh.addRoundedDome(-10.55f, 3.84f, 1.95f, 0.28f, 0.14f, 0.34f, 3, 10, TINT_PILLOW.first, TINT_PILLOW.second, TINT_PILLOW.third, TextureAtlasBuilder.TILE_FABRIC_SOFA)
        mesh.addRoundedDome(-10.55f, 3.84f, 2.65f, 0.28f, 0.14f, 0.34f, 3, 10, TINT_PILLOW.first, TINT_PILLOW.second, TINT_PILLOW.third, TextureAtlasBuilder.TILE_FABRIC_SOFA)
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
        // Hollow Master Nightstand with Deep Recessed Drawer + Cabinet Door + Lamp
        addHollowCabinetUnit(-11.3f, 3.0f, 3.6f, -10.35f, 3.7f, 4.6f, openFace = "EAST", midShelfY = 3.34f)
        addTableLamp(-10.82f, 3.7f, 4.1f, scale = 0.85f)
        drawers.add(DrawerEntity("drawer_master_nightstand", "Nightstand Drawer", Vec3(-10.65f, 3.50f, 4.1f), 0.60f, 0.18f, 0.78f, Vec3(1f, 0f, 0f), maxSlide = 0.38f))
        cabinets.add(DoorEntity("cab_master_nightstand", "Nightstand Cabinet", Vec3(-10.35f, 3.04f, 3.68f), 0.84f, 0.30f, 0.04f, -90f, 20f, woodColor = TINT_WARM_WOOD))

        // Properly oriented Bedroom Sofa + Writing Desk + Tall Armoire + Wall Portrait
        addSofa(cx = -10.55f, floorY = 3.0f, cz = 7.95f, length = 1.80f, depth = 0.90f, facing = "EAST", tint = TINT_SOFA_EMERALD)
        addTableWithChairs(-6.8f, 3.0f, 7.5f, 1.1f, 1.5f, chairsCount = 2)
        addBox(-5.85f, 3.0f, -0.82f, -4.82f, 5.05f, 0.75f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD)
        addFramedPainting(-7.6f, 4.65f, 9.37f, artWidth = 1.15f, artHeight = 0.85f, facing = "NORTH", paintingMatId = TextureAtlasBuilder.TILE_PAINTING)

        // --- GUEST BEDROOM ---
        addBox(5.8f, 3.012f, 2.4f, 9.8f, 3.028f, 7.2f, TextureAtlasBuilder.TILE_RUG_RED, collide = false)
        addBox(8.8f, 3.52f, 1.6f, 11.2f, 3.84f, 3.6f, TextureAtlasBuilder.TILE_FABRIC_SOFA, TINT_SOFA_EMERALD)
        addBox(11.0f, 3.0f, 1.6f, 11.2f, 4.2f, 3.6f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD)
        mesh.addCylinder(8.89f, 3.0f, 1.69f, 0.07f, 0.55f, 8, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addCylinder(8.89f, 3.0f, 3.51f, 0.07f, 0.55f, 8, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        colliders.add(Aabb(8.8f, 3.0f, 1.6f, 8.98f, 3.55f, 1.78f))
        colliders.add(Aabb(8.8f, 3.0f, 3.42f, 8.98f, 3.55f, 3.6f))
        mesh.addRoundedDome(10.55f, 3.84f, 2.6f, 0.28f, 0.14f, 0.45f, 3, 10, TINT_PILLOW.first, TINT_PILLOW.second, TINT_PILLOW.third, TextureAtlasBuilder.TILE_FABRIC_SOFA)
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
        // Hollow Guest Dresser with Deep Recessed Drawer + Doors + Mirror + Luggage Trunk + Armchair
        addHollowCabinetUnit(5.8f, 3.0f, 8.4f, 8.2f, 3.95f, 9.35f, openFace = "NORTH", bodyTile = TextureAtlasBuilder.MAT_OAK_FURNITURE, bodyTint = TINT_OAK_WOOD, midShelfY = 3.46f)
        drawers.add(DrawerEntity("drawer_guest_dresser", "Guest Dresser Drawer", Vec3(7.0f, 3.68f, 8.71f), 1.48f, 0.20f, 0.62f, Vec3(0f, 0f, -1f), maxSlide = 0.40f, woodColor = TINT_OAK_WOOD))
        cabinets.add(DoorEntity("cab_guest_dresser_l", "Guest Dresser Cabinet L", Vec3(5.88f, 3.04f, 8.40f), 1.08f, 0.42f, 0.045f, 0f, 108f, woodColor = TINT_OAK_WOOD))
        cabinets.add(DoorEntity("cab_guest_dresser_r", "Guest Dresser Cabinet R", Vec3(8.12f, 3.04f, 8.40f), 1.08f, 0.42f, 0.045f, 180f, 72f, woodColor = TINT_OAK_WOOD))
        addBox(6.35f, 4.15f, 9.30f, 7.65f, 5.15f, 9.37f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        addBox(6.45f, 4.25f, 9.28f, 7.55f, 5.05f, 9.32f, TextureAtlasBuilder.TILE_METAL, Triple(0.76f, 0.74f, 0.70f), collide = false)
        addRoundTable(7.0f, 3.0f, 5.2f, radius = 0.65f, addLamp = true)
        addBox(10.35f, 3.0f, 4.2f, 11.25f, 3.58f, 5.45f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_WARM_WOOD)
        addBox(10.33f, 3.30f, 4.22f, 10.37f, 3.36f, 5.43f, TextureAtlasBuilder.TILE_METAL, TINT_BRASS, collide = false)
        addSofa(cx = 10.55f, floorY = 3.0f, cz = 7.9f, length = 1.05f, depth = 0.88f, facing = "WEST", tint = TINT_SOFA_VELVET_PLUM)

        // --- DARK NURSERY (X -11.5..-4.6, Z -9.0..-1.0, Y=3.0) ---
        addBox(-11.3f, 3.0f, -8.5f, -10.2f, 5.1f, -6.9f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD)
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
        addBox(-9.5f, 3.012f, -6.8f, -5.8f, 3.028f, -3.2f, TextureAtlasBuilder.TILE_RUG_RED, collide = false)
        addTableWithChairs(-7.6f, 3.0f, -2.5f, 1.2f, 1.0f, chairsCount = 0)
        noiseProps.add(NoisePropEntity("prop_nursery_radio", "Dusty Radio", Vec3(-7.6f, 3.76f, -2.5f), color = Triple(0.48f, 0.30f, 0.18f)))
        // Slatted Wooden Baby Crib (North wall, clear of waypoints 14 & 69)
        addBox(-8.60f, 3.22f, -8.70f, -6.80f, 3.42f, -7.45f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_OAK_WOOD, collide = false)
        addBox(-8.52f, 3.42f, -8.62f, -6.88f, 3.56f, -7.53f, TextureAtlasBuilder.TILE_WHITE_SOLID, TINT_PORCELAIN, collide = false)
        for (cx in listOf(-8.55f, -8.15f, -7.75f, -7.35f, -6.85f)) {
            mesh.addCylinder(cx, 3.0f, -7.48f, 0.03f, 0.96f, 6, TINT_OAK_WOOD.first, TINT_OAK_WOOD.second, TINT_OAK_WOOD.third, TextureAtlasBuilder.MAT_OAK_FURNITURE)
            mesh.addCylinder(cx, 3.0f, -8.68f, 0.03f, 0.96f, 6, TINT_OAK_WOOD.first, TINT_OAK_WOOD.second, TINT_OAK_WOOD.third, TextureAtlasBuilder.MAT_OAK_FURNITURE)
        }
        addBox(-8.62f, 3.92f, -8.72f, -6.78f, 3.98f, -7.42f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_OAK_WOOD, collide = false)
        colliders.add(Aabb(-8.64f, 3.0f, -8.74f, -6.76f, 4.02f, -7.40f))
        // Wooden Toy Chest + Stacked Blocks + Nursery Armchair
        addBox(-11.20f, 3.0f, -5.40f, -10.15f, 3.56f, -4.15f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_OAK_WOOD)
        addBox(-10.85f, 3.56f, -4.95f, -10.55f, 3.78f, -4.65f, TextureAtlasBuilder.TILE_RUG_RED, collide = false)
        addBox(-10.75f, 3.56f, -4.55f, -10.48f, 3.74f, -4.32f, TextureAtlasBuilder.TILE_FABRIC_SOFA, TINT_SOFA_EMERALD, collide = false)
        addSofa(cx = -10.55f, floorY = 3.0f, cz = -2.30f, length = 1.05f, depth = 0.88f, facing = "EAST", tint = TINT_SOFA_VELVET_PLUM)

        // --- ATTIC WORKSHOP (X 4.6..11.5, Z -9.0..-1.0, Y=3.0) ---
        addHollowCabinetUnit(8.8f, 3.0f, -8.7f, 11.3f, 3.88f, -6.5f, openFace = "SOUTH", bodyTile = TextureAtlasBuilder.MAT_OAK_FURNITURE, bodyTint = TINT_OAK_WOOD, midShelfY = 3.44f)
        drawers.add(DrawerEntity("drawer_attic_bench", "Workshop Drawer", Vec3(9.45f, 3.64f, -6.82f), 1.06f, 0.20f, 0.64f, Vec3(0f, 0f, 1f), maxSlide = 0.40f, woodColor = TINT_OAK_WOOD))
        cabinets.add(DoorEntity("cab_attic_bench", "Workshop Cabinet", Vec3(10.12f, 3.04f, -6.50f), 1.08f, 0.74f, 0.045f, 0f, -108f, woodColor = TINT_OAK_WOOD))
        // Workshop Vise + Pegboard Tool Wall + Storage Shelving + Barrels & Crates
        addBox(10.4f, 3.88f, -6.65f, 10.68f, 4.08f, -6.48f, TextureAtlasBuilder.TILE_METAL, TINT_CHROME, collide = false)
        addBox(8.9f, 4.25f, -8.85f, 11.2f, 5.25f, -8.78f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        addBox(5.2f, 3.0f, -8.78f, 7.6f, 3.08f, -8.08f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_OAK_WOOD, collide = false)
        addBox(5.2f, 3.88f, -8.78f, 7.6f, 3.96f, -8.08f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_OAK_WOOD, collide = false)
        addBox(5.2f, 4.72f, -8.78f, 7.6f, 4.80f, -8.08f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_OAK_WOOD, collide = false)
        for (px in listOf(5.25f, 6.40f, 7.55f)) {
            addBox(px - 0.04f, 3.0f, -8.78f, px + 0.04f, 4.84f, -8.08f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        }
        addBox(5.45f, 3.96f, -8.68f, 6.25f, 4.46f, -8.18f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_WARM_WOOD, collide = false)
        colliders.add(Aabb(5.18f, 3.0f, -8.80f, 7.62f, 4.85f, -8.05f))
        addBox(9.35f, 3.0f, -3.6f, 10.95f, 3.92f, -2.0f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_WARM_WOOD)
        mesh.addTaperedCylinder(9.65f, 3.92f, -2.55f, 0.28f, 0.24f, 0.62f, 10, 0.64f, 0.44f, 0.28f, TextureAtlasBuilder.MAT_OAK_FURNITURE)
        mesh.addCylinder(8.4f, 3.0f, -7.2f, 0.22f, 0.04f, 10, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addCylinder(8.4f, 3.0f, -7.2f, 0.04f, 0.52f, 8, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addCylinder(8.4f, 3.50f, -7.2f, 0.24f, 0.05f, 10, TINT_OAK_WOOD.first, TINT_OAK_WOOD.second, TINT_OAK_WOOD.third, TextureAtlasBuilder.MAT_OAK_FURNITURE)

        // =========================================================================
        // 6B. OUTDOOR FENCED BACKYARD, TOOL SHED, WISHING WELL & BACKYARD GATE
        // =========================================================================
        addFloorSlab(-11.6f, 11.6f, -18.6f, -9.0f, 0.0f, 0.24f, TextureAtlasBuilder.TILE_FOLIAGE, TINT_GRASS)
        addFloorSlab(-2.4f, 2.4f, -22.2f, -18.6f, 0.0f, 0.24f, TextureAtlasBuilder.TILE_BASEMENT_STONE, TINT_WHITE)
        addBox(-2.2f, 0.005f, -14.8f, 2.2f, 0.03f, -9.0f, TextureAtlasBuilder.TILE_BASEMENT_STONE, TINT_WHITE, collide = false)
        addBox(-1.35f, 0.005f, -18.55f, 1.35f, 0.03f, -14.8f, TextureAtlasBuilder.TILE_BASEMENT_STONE, TINT_WHITE, collide = false)
        addBox(-6.3f, 0.005f, -15.9f, -2.2f, 0.03f, -14.5f, TextureAtlasBuilder.TILE_BASEMENT_STONE, TINT_WHITE, collide = false)
        addBox(2.2f, 0.005f, -15.2f, 5.2f, 0.03f, -13.8f, TextureAtlasBuilder.TILE_BASEMENT_STONE, TINT_WHITE, collide = false)

        addBox(-11.65f, 0.0f, -18.65f, -11.35f, 2.45f, -9.0f, TextureAtlasBuilder.TILE_FIREPLACE_BRICK, TINT_WHITE, collide = true, blocksLos = true)
        addBox(11.35f, 0.0f, -18.65f, 11.65f, 2.45f, -9.0f, TextureAtlasBuilder.TILE_FIREPLACE_BRICK, TINT_WHITE, collide = true, blocksLos = true)
        addBox(-11.65f, 0.0f, -18.65f, -0.95f, 2.45f, -18.35f, TextureAtlasBuilder.TILE_FIREPLACE_BRICK, TINT_WHITE, collide = true, blocksLos = true)
        addBox(0.95f, 0.0f, -18.65f, 11.65f, 2.45f, -18.35f, TextureAtlasBuilder.TILE_FIREPLACE_BRICK, TINT_WHITE, collide = true, blocksLos = true)
        addBox(-1.25f, 2.25f, -18.68f, 1.25f, 2.55f, -18.32f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = true, blocksLos = true)
        for (px in listOf(-8.0f, -4.0f, -1.12f, 1.12f, 4.0f, 8.0f)) {
            addBox(px - 0.22f, 0.0f, -18.42f, px + 0.22f, 2.75f, -18.18f, TextureAtlasBuilder.TILE_BASEMENT_STONE, collide = false)
        }
        mesh.addRoundedDome(0.0f, 2.18f, -18.28f, 0.12f, 0.10f, 0.12f, 3, 8, 1f, 0.94f, 0.80f, TextureAtlasBuilder.TILE_LAMP_GLOW)

        mesh.addCylinder(-2.05f, 0.0f, -11.8f, 0.08f, 2.15f, 8, 0.22f, 0.24f, 0.26f, TextureAtlasBuilder.TILE_METAL)
        mesh.addTaperedCylinder(-2.05f, 2.15f, -11.8f, 0.18f, 0.12f, 0.26f, 8, 1f, 0.96f, 0.85f, TextureAtlasBuilder.TILE_LAMP_GLOW)
        colliders.add(Aabb(-2.19f, 0.0f, -11.94f, -1.91f, 2.4f, -11.66f))

        // Backyard Tool Shed (with Deep Toolbox Drawer & Workbench + Barrel)
        addWallX(-10.4f, -6.2f, -17.4f, 0.0f, 2.55f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD)
        addWallX(-10.4f, -6.2f, -13.4f, 0.0f, 2.55f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD)
        addWallZ(-10.4f, -17.4f, -13.4f, 0.0f, 2.55f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD)
        addWallZ(-6.2f, -17.4f, -13.4f, 0.0f, 2.55f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, doorMinZ = -15.9f, doorMaxZ = -14.5f, doorTopY = 2.20f)
        addBox(-10.7f, 2.52f, -17.7f, -5.9f, 2.74f, -13.1f, TextureAtlasBuilder.TILE_BASEMENT_STONE, TINT_DARK_WOOD, collide = false)
        addHollowCabinetUnit(-10.2f, 0.0f, -17.2f, -9.1f, 0.84f, -14.0f, openFace = "EAST", bodyTile = TextureAtlasBuilder.MAT_OAK_FURNITURE, bodyTint = TINT_OAK_WOOD, midShelfY = 0.42f)
        drawers.add(DrawerEntity("drawer_shed_toolbox", "Shed Toolbox Drawer", Vec3(-9.41f, 0.62f, -14.9f), 0.62f, 0.20f, 1.15f, Vec3(1f, 0f, 0f), maxSlide = 0.40f, woodColor = TINT_OAK_WOOD))
        cabinets.add(DoorEntity("cab_shed_bench", "Shed Storage Cabinet", Vec3(-9.10f, 0.05f, -17.0f), 1.18f, 0.72f, 0.045f, -90f, 20f, woodColor = TINT_OAK_WOOD))

        // Backyard Granny Wishing Well (X: 5.5, Z: -14.5)
        mesh.addCylinder(5.5f, 0.0f, -14.5f, 0.88f, 0.92f, 14, 0.86f, 0.88f, 0.90f, TextureAtlasBuilder.TILE_BASEMENT_STONE)
        mesh.addCylinder(5.5f, 0.82f, -14.5f, 0.72f, 0.11f, 12, 0.12f, 0.14f, 0.18f, TextureAtlasBuilder.TILE_WHITE_SOLID)
        mesh.addCylinder(4.76f, 0.90f, -14.5f, 0.07f, 1.35f, 8, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addCylinder(6.24f, 0.90f, -14.5f, 0.07f, 1.35f, 8, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        addBox(4.55f, 2.20f, -15.15f, 6.45f, 2.38f, -13.85f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        colliders.add(Aabb(4.62f, 0.0f, -15.38f, 6.38f, 2.2f, -13.62f))
        val well = WellEntity(
            interactBox = Aabb(4.55f, 0.0f, -15.48f, 6.45f, 2.25f, -13.52f),
            bucketItemSpot = Vec3(5.5f, 0.96f, -13.95f)
        )

        fun addBackyardTree(tx: Float, tz: Float, height: Float) {
            mesh.addTaperedCylinder(tx, 0.0f, tz, 0.28f, 0.16f, height, 10, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
            mesh.addRoundedDome(tx, height - 0.35f, tz, 1.35f, 1.15f, 1.35f, 4, 10, 0.74f, 0.84f, 0.68f, TextureAtlasBuilder.TILE_FOLIAGE)
            mesh.addRoundedDome(tx + 0.3f, height + 0.35f, tz - 0.2f, 0.95f, 0.85f, 0.95f, 3, 8, 0.80f, 0.90f, 0.72f, TextureAtlasBuilder.TILE_FOLIAGE)
            colliders.add(Aabb(tx - 0.32f, 0.0f, tz - 0.32f, tx + 0.32f, height, tz + 0.32f))
        }
        addBackyardTree(-3.6f, -16.4f, 2.6f)
        addBackyardTree(9.2f, -12.4f, 2.9f)
        addBackyardTree(-9.6f, -11.1f, 2.4f)
        addBox(1.1f, 0.0f, -17.3f, 2.9f, 0.45f, -16.6f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_OAK_WOOD)
        addBox(1.1f, 0.45f, -17.3f, 2.9f, 0.96f, -17.15f, TextureAtlasBuilder.MAT_OAK_FURNITURE, TINT_OAK_WOOD)

        val alarmWireBox = Aabb(0.76f, 1.05f, 9.16f, 1.16f, 1.72f, 9.52f)

        // =========================================================================
        // 7. DOORS (Rendered in HouseRenderer with dedicated 6-Panel Wood & Iron Gate textures)
        // =========================================================================
        doors.add(DoorEntity("door_front_exit", "Front Exit Door", Vec3(-0.75f, 0.0f, 9.5f), 1.5f, 2.30f, 0.10f, 0f, -95f, lockType = DoorLockType.FRONT_EXIT, woodColor = Triple(0.74f, 0.48f, 0.38f)))
        doors.add(DoorEntity("door_backyard_gate", "Backyard Gate", Vec3(-0.95f, 0.0f, -18.50f), 1.90f, 2.25f, 0.10f, 0f, 95f, lockType = DoorLockType.BACKYARD_GATE, woodColor = Triple(0.56f, 0.60f, 0.65f)))
        doors.add(DoorEntity("door_backyard", "Backyard Door", Vec3(-0.75f, 0.0f, -9.0f), 1.5f, 2.30f, 0.08f, 0f, 95f, woodColor = TINT_DARK_WOOD))
        doors.add(DoorEntity("door_shed", "Tool Shed Door", Vec3(-6.2f, 0.0f, -15.9f), 1.4f, 2.20f, 0.08f, 90f, 185f, woodColor = TINT_WARM_WOOD))
        doors.add(DoorEntity("door_living", "Living Room Door", Vec3(-3.2f, 0.0f, 4.6f), 1.5f, 2.30f, 0.08f, -90f, -185f, woodColor = TINT_WARM_WOOD))
        doors.add(DoorEntity("door_kitchen", "Kitchen Door", Vec3(3.2f, 0.0f, 4.6f), 1.5f, 2.30f, 0.08f, -90f, 5f, woodColor = TINT_WARM_WOOD))
        doors.add(DoorEntity("door_bathroom", "Bathroom Door", Vec3(-3.2f, 0.0f, -4.2f), 1.5f, 2.30f, 0.08f, -90f, -185f, woodColor = TINT_OAK_WOOD))
        doors.add(DoorEntity("door_study", "Study Door", Vec3(6.3f, 0.0f, 1.2f), 1.5f, 2.30f, 0.08f, 0f, 95f, woodColor = TINT_DARK_WOOD))
        doors.add(DoorEntity("door_basement", "Basement Door", Vec3(1.22f, 0.0f, -0.9f), 1.64f, 2.30f, 0.08f, 0f, -95f, woodColor = TINT_DARK_WOOD))
        doors.add(DoorEntity("door_safe", "Iron Safe", Vec3(10.1f, 0.14f, -1.68f), 1.06f, 1.12f, 0.08f, -90f, -185f, lockType = DoorLockType.SAFE_DOOR, woodColor = Triple(0.55f, 0.58f, 0.62f)))
        doors.add(DoorEntity("door_master_bed", "Master Bedroom Door", Vec3(-4.6f, 3.0f, 4.6f), 1.5f, 2.30f, 0.08f, -90f, -185f, woodColor = TINT_WARM_WOOD))
        doors.add(DoorEntity("door_guest_bed", "Guest Bedroom Door", Vec3(4.6f, 3.0f, 4.6f), 1.5f, 2.30f, 0.08f, -90f, 5f, woodColor = TINT_WARM_WOOD))
        doors.add(DoorEntity("door_nursery", "Nursery Door", Vec3(-4.6f, 3.0f, -4.6f), 1.5f, 2.30f, 0.08f, -90f, -185f, woodColor = TINT_DARK_WOOD))
        doors.add(DoorEntity("door_attic", "Attic Workshop Door", Vec3(4.6f, 3.0f, -4.6f), 1.5f, 2.30f, 0.08f, -90f, 5f, woodColor = TINT_DARK_WOOD))
        doors.add(DoorEntity("door_balcony", "Upper Balcony Door", Vec3(-0.75f, 3.0f, 9.5f), 1.5f, 2.30f, 0.08f, 0f, -95f, woodColor = TINT_DARK_WOOD))

        // =========================================================================
        // 8. SEEDED ITEMS (inside Deep Drawers, Cabinets, Tables, Safe & Well/Shed)
        // =========================================================================
        val rng = Random(seed)
        val safeKeySpots = listOf(
            "drawer_master_nightstand" to Vec3(-10.65f, 3.46f, 4.1f),
            "cab_bath_vanity_l" to Vec3(-10.75f, 0.14f, -1.10f),
            "cab_attic_bench" to Vec3(10.65f, 3.22f, -7.25f)
        )
        val (safeContainer, safePos) = safeKeySpots[rng.nextInt(safeKeySpots.size)]
        items.add(WorldItem("item_safe_key", ItemType.SAFE_KEY, safePos, containerId = safeContainer))

        val fuseSpots = listOf(
            "drawer_kitchen_1" to Vec3(10.54f, 0.70f, 2.85f),
            "cab_kitchen_sink" to Vec3(10.68f, 0.16f, 6.65f),
            "drawer_guest_dresser" to Vec3(7.0f, 3.64f, 8.71f),
            "cab_study_bookcase_l" to Vec3(4.15f, 0.16f, -8.45f)
        )
        val (fuseContainer, fusePos) = fuseSpots[rng.nextInt(fuseSpots.size)]
        items.add(WorldItem("item_fuse", ItemType.FUSE, fusePos, containerId = fuseContainer))

        val crowbarSpots = listOf(
            "cab_foyer_console" to Vec3(2.25f, 0.18f, 8.35f),
            null to Vec3(10.0f, 3.96f, -2.8f),
            null to Vec3(-8.70f, 0.48f, 5.10f)
        )
        val (crowbarContainer, crowbarPos) = crowbarSpots[rng.nextInt(crowbarSpots.size)]
        items.add(WorldItem("item_crowbar", ItemType.CROWBAR, crowbarPos, containerId = crowbarContainer))
        items.add(WorldItem("item_padlock_key", ItemType.PADLOCK_KEY, Vec3(10.7f, 0.35f, -1.15f), containerId = "door_safe"))

        when (rng.nextInt(3)) {
            0 -> items.add(WorldItem("item_pliers", ItemType.CUTTING_PLIERS, well.bucketItemSpot, containerId = "well_bucket"))
            1 -> items.add(WorldItem("item_pliers", ItemType.CUTTING_PLIERS, Vec3(-9.41f, 0.58f, -14.9f), containerId = "drawer_shed_toolbox"))
            else -> items.add(WorldItem("item_pliers", ItemType.CUTTING_PLIERS, Vec3(-9.55f, 0.16f, -16.4f), containerId = "cab_shed_bench"))
        }

        val gateKeySpots = listOf(
            "cab_bath_vanity_r" to Vec3(-10.75f, 0.14f, -0.05f),
            "cab_guest_dresser_r" to Vec3(7.55f, 3.18f, 8.75f),
            "drawer_attic_bench" to Vec3(9.45f, 3.60f, -6.82f)
        )
        val (gateKeyContainer, gateKeyPos) = gateKeySpots[rng.nextInt(gateKeySpots.size)]
        items.add(WorldItem("item_gate_key", ItemType.GATE_KEY, gateKeyPos, containerId = gateKeyContainer))

        val wrenchSpots = listOf(
            "drawer_basement_bench" to Vec3(-4.82f, -2.42f, -2.9f),
            "cab_living_1" to Vec3(-4.05f, 0.16f, 7.95f),
            null to Vec3(5.10f, -2.06f, -2.0f)
        )
        val (wrenchContainer, wrenchPos) = wrenchSpots[rng.nextInt(wrenchSpots.size)]
        items.add(WorldItem("item_wrench", ItemType.WRENCH, wrenchPos, containerId = wrenchContainer))

        val pepperSpots = listOf(
            "cab_kitchen_1" to Vec3(10.68f, 0.16f, 2.85f),
            "cab_master_nightstand" to Vec3(-10.80f, 3.12f, 4.10f),
            "drawer_study_desk" to Vec3(8.12f, 0.52f, -5.8f)
        )
        val (pepperContainer, pepperPos) = pepperSpots[rng.nextInt(pepperSpots.size)]
        items.add(
            WorldItem(
                id = "item_pepper_spray",
                type = ItemType.PEPPER_SPRAY,
                position = pepperPos,
                containerId = pepperContainer,
                chargesRemaining = ItemType.PEPPER_SPRAY.maxCharges
            )
        )

        val taserSpots = listOf(
            "cab_study_bookcase_r" to Vec3(5.45f, 0.16f, -8.45f),
            "cab_living_2" to Vec3(-4.05f, 0.16f, 8.75f),
            null to Vec3(-7.6f, 3.80f, -2.2f)
        )
        val (taserContainer, taserPos) = taserSpots[rng.nextInt(taserSpots.size)]
        items.add(
            WorldItem(
                id = "item_shock_taser",
                type = ItemType.SHOCK_TASER,
                position = taserPos,
                containerId = taserContainer,
                chargesRemaining = ItemType.SHOCK_TASER.maxCharges
            )
        )

        bearTraps.add(BearTrapEntity("trap_study", Vec3(5.6f, 0.0f, -3.5f)))
        bearTraps.add(BearTrapEntity("trap_backyard", Vec3(1.2f, 0.0f, -13.6f)))

        // =========================================================================
        // 9. VERIFIED OBSTACLE-FREE HASEEB AI WAYPOINT NAVIGATION GRAPH (85 nodes)
        // =========================================================================
        val waypoints = listOf(
            WaypointNode(0, Vec3(0.0f, 0.0f, 6.2f), listOf(1, 2, 3, 37)),
            WaypointNode(1, Vec3(-2.0f, 0.0f, 5.3f), listOf(0, 3, 8, 43)),
            WaypointNode(2, Vec3(2.0f, 0.0f, 5.3f), listOf(0, 3, 35, 48)),
            WaypointNode(3, Vec3(0.1f, 0.0f, 1.5f), listOf(0, 1, 2, 6, 35)),
            WaypointNode(4, Vec3(-5.2f, 0.0f, 5.3f), listOf(24, 43, 44)),
            WaypointNode(5, Vec3(4.3f, 0.0f, 5.3f), listOf(30, 48, 52)),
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
            WaypointNode(25, Vec3(0.0f, 0.0f, -10.0f), listOf(26, 39)),
            WaypointNode(26, Vec3(0.0f, 0.0f, -14.8f), listOf(25, 27, 28, 33)),
            WaypointNode(27, Vec3(3.5f, 0.0f, -14.5f), listOf(26, 41)),
            WaypointNode(28, Vec3(-4.8f, 0.0f, -15.2f), listOf(26, 40)),
            WaypointNode(29, Vec3(-7.6f, 0.0f, -15.2f), listOf(40)),
            WaypointNode(30, Vec3(4.5f, 0.0f, 2.2f), listOf(5, 20)),
            WaypointNode(31, Vec3(2.04f, -3.0f, -7.3f), listOf(17, 32, 80)),
            WaypointNode(32, Vec3(-1.5f, -3.0f, -7.3f), listOf(18, 31)),
            WaypointNode(33, Vec3(0.0f, 0.0f, -17.4f), listOf(26, 84)),
            WaypointNode(34, Vec3(-2.0f, 1.5f, 0.70f), listOf(8, 9)),
            WaypointNode(35, Vec3(2.04f, 0.0f, 0.90f), listOf(2, 3, 7)),
            WaypointNode(36, Vec3(2.04f, -1.5f, -3.50f), listOf(7, 17)),
            WaypointNode(37, Vec3(0.0f, 0.0f, 8.6f), listOf(0, 38)),
            WaypointNode(38, Vec3(0.0f, 0.0f, 10.6f), listOf(37)),
            WaypointNode(39, Vec3(0.0f, 0.0f, -7.8f), listOf(6, 25)),
            WaypointNode(40, Vec3(-6.2f, 0.0f, -15.2f), listOf(28, 29)),
            WaypointNode(41, Vec3(4.5f, 0.0f, -11.5f), listOf(27, 42)),
            WaypointNode(42, Vec3(7.3f, 0.0f, -15.5f), listOf(41)),
            WaypointNode(43, Vec3(-3.2f, 0.0f, 5.35f), listOf(1, 4)),
            WaypointNode(44, Vec3(-5.6f, 0.0f, 3.15f), listOf(4, 45)),
            WaypointNode(45, Vec3(-8.8f, 0.0f, 3.10f), listOf(44, 46)),
            WaypointNode(46, Vec3(-9.7f, 0.0f, 2.85f), listOf(45)),
            WaypointNode(47, Vec3(-5.5f, 0.0f, 8.5f), listOf(24)),
            WaypointNode(48, Vec3(3.2f, 0.0f, 5.35f), listOf(2, 5)),
            WaypointNode(49, Vec3(9.0f, 0.0f, 2.4f), listOf(20, 50)),
            WaypointNode(50, Vec3(9.0f, 0.0f, 5.3f), listOf(49, 51)),
            WaypointNode(51, Vec3(9.0f, 0.0f, 8.0f), listOf(50, 52)),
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
            WaypointNode(84, Vec3(0.0f, 0.0f, -19.5f), listOf(33))
        )

        return BuiltHouseWorld(
            staticBatches = mesh.toBatchMap(),
            wallAndPropColliders = colliders,
            losBlockingBoxes = losBlockers,
            floorSupports = floors,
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
            wellBucketAnchor = Vec3(5.5f, 0.92f, -13.95f),
            backyardGateAnchor = Vec3(0.0f, 0.0f, -18.50f),
            spawnPos = Vec3(-7.4f, 3.0f, 5.2f),
            spawnYawDeg = 270f
        )
    }

    fun getRoomAndFloorName(pos: Vec3): Pair<String, String> {
        if (pos.y < -1.1f) return "Dark Cellar" to "Basement"
        if (pos.z > 9.6f && pos.y >= 2.3f) return "Upper Balcony" to "2nd Floor"
        if (pos.z > 9.6f) return "Front Porch" to "Outside"
        if (pos.z < -9.05f && pos.x < -6.2f && pos.z < -13.4f) return "Tool Shed" to "Backyard"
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
}
