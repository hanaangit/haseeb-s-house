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
import com.example.game.render.LowPolyMeshBuilder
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
    val staticVertices: FloatArray,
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
 * unobstructed enclosed staircases, hollowed furniture with interactable drawers & cabinets,
 * sculpted bathroom fixtures, Bear Traps, and 4 Front Exit seals.
 */
object HouseLayoutBuilder {

    private val TINT_WHITE = Triple(1.0f, 1.0f, 1.0f)
    private val TINT_WARM_WOOD = Triple(0.95f, 0.85f, 0.78f)
    private val TINT_SOFA_CRIMSON = Triple(0.68f, 0.24f, 0.24f)
    private val TINT_SOFA_TEAL = Triple(0.24f, 0.44f, 0.47f)
    private val TINT_PILLOW = Triple(0.92f, 0.88f, 0.82f)
    private val TINT_DARK_WOOD = Triple(0.75f, 0.65f, 0.58f)
    private val TINT_PORCELAIN = Triple(0.94f, 0.95f, 0.97f)
    private val TINT_CHROME = Triple(0.84f, 0.88f, 0.92f)
    private val TINT_BRASS = Triple(0.92f, 0.75f, 0.28f)
    private val TINT_TERRACOTTA = Triple(0.72f, 0.38f, 0.26f)
    private val TINT_GRASS = Triple(0.32f, 0.46f, 0.28f)

    fun build(seed: Long = System.currentTimeMillis()): BuiltHouseWorld {
        val mesh = LowPolyMeshBuilder()
        val colliders = ArrayList<Aabb>(480)
        val losBlockers = ArrayList<Aabb>(210)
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

        fun addWallX(
            minX: Float, maxX: Float, zCenter: Float,
            bottomY: Float, topY: Float,
            tile: Int,
            tint: Triple<Float, Float, Float> = TINT_WHITE,
            doorMinX: Float? = null, doorMaxX: Float? = null, doorTopY: Float = bottomY + 2.30f
        ) {
            val halfT = 0.12f
            val z1 = zCenter - halfT
            val z2 = zCenter + halfT
            if (doorMinX == null || doorMaxX == null) {
                addBox(minX, bottomY, z1, maxX, topY, z2, tile, tint, collide = true, blocksLos = true)
                return
            }
            if (doorMinX > minX + 0.02f) {
                addBox(minX, bottomY, z1, doorMinX, topY, z2, tile, tint, collide = true, blocksLos = true)
            }
            if (maxX > doorMaxX + 0.02f) {
                addBox(doorMaxX, bottomY, z1, maxX, topY, z2, tile, tint, collide = true, blocksLos = true)
            }
            if (topY > doorTopY + 0.02f) {
                addBox(doorMinX, doorTopY, z1, doorMaxX, topY, z2, tile, tint, collide = true, blocksLos = true)
            }
            addBox(doorMinX - 0.05f, bottomY, z1 - 0.03f, doorMinX + 0.03f, doorTopY, z2 + 0.03f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
            addBox(doorMaxX - 0.03f, bottomY, z1 - 0.03f, doorMaxX + 0.05f, doorTopY, z2 + 0.03f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
            addBox(doorMinX - 0.05f, doorTopY, z1 - 0.03f, doorMaxX + 0.05f, doorTopY + 0.07f, z2 + 0.03f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        }

        fun addWallZ(
            xCenter: Float, minZ: Float, maxZ: Float,
            bottomY: Float, topY: Float,
            tile: Int,
            tint: Triple<Float, Float, Float> = TINT_WHITE,
            doorMinZ: Float? = null, doorMaxZ: Float? = null, doorTopY: Float = bottomY + 2.30f
        ) {
            val halfT = 0.12f
            val x1 = xCenter - halfT
            val x2 = xCenter + halfT
            if (doorMinZ == null || doorMaxZ == null) {
                addBox(x1, bottomY, minZ, x2, topY, maxZ, tile, tint, collide = true, blocksLos = true)
                return
            }
            if (doorMinZ > minZ + 0.02f) {
                addBox(x1, bottomY, minZ, x2, topY, doorMinZ, tile, tint, collide = true, blocksLos = true)
            }
            if (maxZ > doorMaxZ + 0.02f) {
                addBox(x1, bottomY, doorMaxZ, x2, topY, maxZ, tile, tint, collide = true, blocksLos = true)
            }
            if (topY > doorTopY + 0.02f) {
                addBox(x1, doorTopY, doorMinZ, x2, topY, doorMaxZ, tile, tint, collide = true, blocksLos = true)
            }
            addBox(x1 - 0.03f, bottomY, doorMinZ - 0.05f, x2 + 0.03f, doorTopY, doorMinZ + 0.03f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
            addBox(x1 - 0.03f, bottomY, doorMaxZ - 0.03f, x2 + 0.03f, doorTopY, doorMaxZ + 0.05f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
            addBox(x1 - 0.03f, doorTopY, doorMinZ - 0.05f, x2 + 0.03f, doorTopY + 0.07f, doorMaxZ + 0.05f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        }

        /**
         * Builds a true hollow cabinet shell (base, countertop/top, left wall, right wall, back wall,
         * optional mid-shelf) so drawers and hinged cabinet doors open into a real visible interior cavity!
         */
        fun addHollowCabinetUnit(
            minX: Float, minY: Float, minZ: Float,
            maxX: Float, maxY: Float, maxZ: Float,
            openFace: String, // "WEST" (-X), "EAST" (+X), "SOUTH" (+Z), "NORTH" (-Z)
            bodyTile: Int = TextureAtlasBuilder.TILE_MAHOGANY,
            bodyTint: Triple<Float, Float, Float> = TINT_WARM_WOOD,
            topTile: Int = bodyTile,
            topTint: Triple<Float, Float, Float> = bodyTint,
            wallT: Float = 0.055f,
            midShelfY: Float? = null
        ) {
            // Top & Bottom caps
            addBox(minX - 0.02f, maxY - 0.055f, minZ - 0.02f, maxX + 0.02f, maxY, maxZ + 0.02f, topTile, topTint, collide = false)
            addBox(minX, minY, minZ, maxX, minY + 0.05f, maxZ, bodyTile, bodyTint, collide = false)

            // Back + left/right side panels depending on which face is open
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
            // Single clean collision footprint for movement & Haseeb avoidance
            colliders.add(Aabb(minX, minY, minZ, maxX, maxY, maxZ))
        }

        fun addTableLamp(cx: Float, baseY: Float, cz: Float, scale: Float = 1f) {
            mesh.addTaperedCylinder(cx, baseY, cz, 0.11f * scale, 0.06f * scale, 0.05f * scale, 10, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
            mesh.addCylinder(cx, baseY + 0.05f * scale, cz, 0.03f * scale, 0.24f * scale, 8, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
            mesh.addTaperedCylinder(cx, baseY + 0.25f * scale, cz, 0.19f * scale, 0.10f * scale, 0.20f * scale, 12, 1f, 0.96f, 0.88f, TextureAtlasBuilder.TILE_LAMP_GLOW)
        }

        fun addPottedPlant(cx: Float, floorY: Float, cz: Float, scale: Float = 1f) {
            mesh.addTaperedCylinder(cx, floorY, cz, 0.16f * scale, 0.22f * scale, 0.32f * scale, 10, TINT_TERRACOTTA.first, TINT_TERRACOTTA.second, TINT_TERRACOTTA.third, TextureAtlasBuilder.TILE_FIREPLACE_BRICK)
            mesh.addRoundedDome(cx, floorY + 0.28f * scale, cz, 0.28f * scale, 0.26f * scale, 0.28f * scale, 4, 10, 0.88f, 0.95f, 0.85f, TextureAtlasBuilder.TILE_FOLIAGE)
            mesh.addRoundedDome(cx, floorY + 0.42f * scale, cz, 0.18f * scale, 0.22f * scale, 0.18f * scale, 3, 8, 0.96f, 1.0f, 0.90f, TextureAtlasBuilder.TILE_FOLIAGE)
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

        fun addTableWithChairs(cx: Float, floorY: Float, cz: Float, w: Float, d: Float, chairsCount: Int) {
            val topY = floorY + 0.76f
            addBox(cx - w * 0.5f, topY - 0.07f, cz - d * 0.5f, cx + w * 0.5f, topY, cz + d * 0.5f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_WARM_WOOD)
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
                    mesh.addCylinder(chX, floorY + 0.42f, cz, 0.24f, 0.06f, 10, TINT_WARM_WOOD.first, TINT_WARM_WOOD.second, TINT_WARM_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
                    mesh.addCylinder(chX - 0.14f, floorY, cz - 0.14f, 0.025f, 0.42f, 6, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
                    mesh.addCylinder(chX + 0.14f, floorY, cz + 0.14f, 0.025f, 0.42f, 6, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
                    mesh.addCylinder(chX - 0.14f, floorY, cz + 0.14f, 0.025f, 0.42f, 6, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
                    mesh.addCylinder(chX + 0.14f, floorY, cz - 0.14f, 0.025f, 0.42f, 6, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
                    val backX = chX + side * 0.18f
                    addBox(backX - 0.035f, floorY + 0.48f, cz - 0.20f, backX + 0.035f, floorY + 0.96f, cz + 0.20f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_WARM_WOOD, collide = false)
                    colliders.add(Aabb(chX - 0.22f, floorY, cz - 0.22f, chX + 0.22f, floorY + 0.5f, cz + 0.22f))
                }
            }
            if (chairsCount >= 4) {
                for (side in listOf(-1f, 1f)) {
                    val chZ = cz + side * (d * 0.5f + 0.36f)
                    mesh.addCylinder(cx, floorY + 0.42f, chZ, 0.24f, 0.06f, 10, TINT_WARM_WOOD.first, TINT_WARM_WOOD.second, TINT_WARM_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
                    val backZ = chZ + side * 0.18f
                    addBox(cx - 0.20f, floorY + 0.48f, backZ - 0.035f, cx + 0.20f, floorY + 0.96f, backZ + 0.035f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_WARM_WOOD, collide = false)
                    colliders.add(Aabb(cx - 0.22f, floorY, chZ - 0.22f, cx + 0.22f, floorY + 0.5f, chZ + 0.22f))
                }
            }
        }

        fun addSofa(minX: Float, floorY: Float, minZ: Float, maxX: Float, maxZ: Float, backOnWest: Boolean, tint: Triple<Float, Float, Float>) {
            for (lx in listOf(minX + 0.12f, maxX - 0.12f)) {
                for (lz in listOf(minZ + 0.12f, maxZ - 0.12f)) {
                    mesh.addTaperedCylinder(lx, floorY, lz, 0.03f, 0.045f, 0.12f, 8, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
                }
            }
            addBox(minX, floorY + 0.10f, minZ, maxX, floorY + 0.42f, maxZ, TextureAtlasBuilder.TILE_FABRIC_SOFA, tint)
            val cx = (minX + maxX) * 0.5f
            val cz = (minZ + maxZ) * 0.5f
            mesh.addRoundedDome(cx, floorY + 0.40f, cz, (maxX - minX) * 0.46f, 0.08f, (maxZ - minZ) * 0.46f, 3, 12, tint.first, tint.second, tint.third, TextureAtlasBuilder.TILE_FABRIC_SOFA)

            if (backOnWest) {
                addBox(minX, floorY + 0.42f, minZ, minX + 0.24f, floorY + 0.92f, maxZ, TextureAtlasBuilder.TILE_FABRIC_SOFA, tint)
                mesh.addRoundedDome(minX + 0.12f, floorY + 0.90f, cz, 0.12f, 0.08f, (maxZ - minZ) * 0.48f, 3, 10, tint.first, tint.second, tint.third, TextureAtlasBuilder.TILE_FABRIC_SOFA)
                addBox(minX, floorY + 0.42f, minZ, maxX, floorY + 0.64f, minZ + 0.18f, TextureAtlasBuilder.TILE_FABRIC_SOFA, tint, collide = false)
                addBox(minX, floorY + 0.42f, maxZ - 0.18f, maxX, floorY + 0.64f, maxZ, TextureAtlasBuilder.TILE_FABRIC_SOFA, tint, collide = false)
                mesh.addRoundedDome(minX + 0.34f, floorY + 0.46f, minZ + 0.42f, 0.14f, 0.14f, 0.22f, 3, 10, TINT_PILLOW.first, TINT_PILLOW.second, TINT_PILLOW.third, TextureAtlasBuilder.TILE_FABRIC_SOFA)
            } else {
                addBox(minX, floorY + 0.42f, maxZ - 0.24f, maxX, floorY + 0.92f, maxZ, TextureAtlasBuilder.TILE_FABRIC_SOFA, tint)
                mesh.addRoundedDome(cx, floorY + 0.90f, maxZ - 0.12f, (maxX - minX) * 0.48f, 0.08f, 0.12f, 3, 10, tint.first, tint.second, tint.third, TextureAtlasBuilder.TILE_FABRIC_SOFA)
                mesh.addRoundedDome(cx - 0.35f, floorY + 0.46f, maxZ - 0.34f, 0.20f, 0.14f, 0.14f, 3, 10, TINT_PILLOW.first, TINT_PILLOW.second, TINT_PILLOW.third, TextureAtlasBuilder.TILE_FABRIC_SOFA)
            }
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
        // Bathroom glossy tile overlay
        addBox(-11.4f, -0.02f, -8.9f, -3.2f, 0.015f, 1.1f, TextureAtlasBuilder.TILE_BATHROOM, TINT_WHITE, collide = false)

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
        // 2. FIXED SMOOTH CLIMBABLE STAIRCASES & 3-SIDED BALUSTER GUARDRAILS
        // =========================================================================
        // Foyer -> 2nd Floor Staircase (X: -2.84..-1.16, Z: 3.0 -> -1.6, Y: 0.0 -> 3.0)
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
        // Side cheek walls on Ground Floor (strictly outside -2.84..-1.16)
        addBox(-2.98f, 0.0f, -1.62f, -2.84f, 2.98f, 2.96f, TextureAtlasBuilder.TILE_WALLPAPER, TINT_WARM_WOOD, collide = true, blocksLos = true)
        addBox(-1.16f, 0.0f, -1.62f, -1.02f, 2.98f, 2.96f, TextureAtlasBuilder.TILE_WALLPAPER, TINT_WARM_WOOD, collide = true, blocksLos = true)
        // North under-stair bulkhead kept strictly <= 1.85m and Z <= -1.38 so stair climbers (rampY >= 2.64) NEVER clip!
        addBox(-2.84f, 0.0f, -1.62f, -1.16f, 1.82f, -1.38f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = true, blocksLos = true)

        // 2nd Floor 3-Sided Baluster Guardrail around Foyer Stairwell opening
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

        // Ground -> Basement Stairs (X: 1.22..2.86, Z: -0.95 -> -6.05, Y: 0.0 -> -3.0)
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
        // Guardrails around Basement stairwell opening on Ground Floor (strictly outside 1.20..2.88)
        addBox(1.04f, 0.0f, -6.14f, 1.18f, 0.98f, -0.90f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = true)
        addBox(2.90f, 0.0f, -6.14f, 3.04f, 0.98f, -0.90f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = true)
        addBox(1.04f, 0.0f, -6.18f, 3.04f, 0.98f, -6.04f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = true)
        // Side cheek walls inside Basement strictly outside 1.20..2.88
        addBox(1.06f, -3.0f, -6.02f, 1.20f, -0.22f, -0.95f, TextureAtlasBuilder.TILE_BASEMENT_STONE, TINT_WHITE, collide = true, blocksLos = true)
        addBox(2.88f, -3.0f, -6.02f, 3.02f, -0.22f, -0.95f, TextureAtlasBuilder.TILE_BASEMENT_STONE, TINT_WHITE, collide = true, blocksLos = true)

        // =========================================================================
        // 3. BASEMENT WALLS & OBJECTS (Y = -3.0 .. -0.22)
        // =========================================================================
        addWallX(-6.0f, 6.0f, -9.0f, -3.0f, -0.22f, TextureAtlasBuilder.TILE_BASEMENT_STONE)
        addWallX(-6.0f, 6.0f, 2.0f, -3.0f, -0.22f, TextureAtlasBuilder.TILE_BASEMENT_STONE)
        addWallZ(-6.0f, -9.0f, 2.0f, -3.0f, -0.22f, TextureAtlasBuilder.TILE_BASEMENT_STONE)
        addWallZ(6.0f, -9.0f, 2.0f, -3.0f, -0.22f, TextureAtlasBuilder.TILE_BASEMENT_STONE)

        // Cylindrical Boiler / Furnace + Pipes
        mesh.addCylinder(-4.9f, -3.0f, -7.8f, 0.72f, 2.0f, 12, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_METAL)
        mesh.addCylinder(-4.9f, -1.0f, -7.8f, 0.18f, 0.78f, 10, 0.7f, 0.7f, 0.75f, TextureAtlasBuilder.TILE_METAL)
        colliders.add(Aabb(-5.65f, -3.0f, -8.55f, -4.15f, -0.9f, -7.05f))

        // Basement Crates, Workbench Table & Hanging Bulb
        addBox(4.3f, -3.0f, -5.2f, 5.7f, -1.8f, -3.6f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_WARM_WOOD)
        addBox(4.5f, -3.0f, -2.6f, 5.7f, -2.1f, -1.4f, TextureAtlasBuilder.TILE_OAK_FLOOR, TINT_WARM_WOOD)
        addHollowCabinetUnit(-5.7f, -3.0f, -4.2f, -4.5f, -2.12f, -1.6f, openFace = "EAST")
        drawers.add(DrawerEntity("drawer_basement_bench", "Cellar Bench Drawer", Vec3(-4.48f, -2.38f, -2.9f), 0.12f, 0.22f, 0.96f, Vec3(1f, 0f, 0f)))
        mesh.addCylinder(-1.5f, -0.68f, -2.5f, 0.02f, 0.45f, 6, 0.3f, 0.3f, 0.3f, TextureAtlasBuilder.TILE_METAL)
        mesh.addRoundedDome(-1.5f, -0.78f, -2.5f, 0.10f, 0.12f, 0.10f, 3, 8, 1f, 0.96f, 0.85f, TextureAtlasBuilder.TILE_LAMP_GLOW)

        // Detailed Breaker Box interact zone on Basement South Wall (rendered with sculpted Breaker VBO in HouseRenderer)
        val breakerBoxBox = Aabb(-3.08f, -2.12f, 1.56f, -1.92f, -1.06f, 1.94f)

        // Cellar Hiding Locker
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
        // 4. GROUND FLOOR WALLS (Y = 0.0 .. 2.88) + ALIGNED BASEMENT DOORWAY
        // =========================================================================
        addWallX(-11.5f, 11.5f, -9.0f, 0.0f, 2.88f, TextureAtlasBuilder.TILE_WALLPAPER, doorMinX = -0.75f, doorMaxX = 0.75f)
        addWallX(-11.5f, 11.5f, 9.5f, 0.0f, 2.88f, TextureAtlasBuilder.TILE_WALLPAPER, doorMinX = -0.75f, doorMaxX = 0.75f)
        addWallZ(-11.5f, -9.0f, 9.5f, 0.0f, 2.88f, TextureAtlasBuilder.TILE_WALLPAPER)
        addWallZ(11.5f, -9.0f, 9.5f, 0.0f, 2.88f, TextureAtlasBuilder.TILE_WALLPAPER)

        addWallZ(-3.2f, 1.2f, 9.5f, 0.0f, 2.88f, TextureAtlasBuilder.TILE_WALLPAPER, doorMinZ = 4.6f, doorMaxZ = 6.1f)
        addWallZ(-3.2f, -9.0f, 1.2f, 0.0f, 2.88f, TextureAtlasBuilder.TILE_BATHROOM, doorMinZ = -4.2f, doorMaxZ = -2.7f)
        addWallX(-11.5f, -3.2f, 1.2f, 0.0f, 2.88f, TextureAtlasBuilder.TILE_WALLPAPER)

        addWallZ(3.2f, 1.2f, 9.5f, 0.0f, 2.88f, TextureAtlasBuilder.TILE_WALLPAPER, doorMinZ = 4.6f, doorMaxZ = 6.1f)
        addWallZ(3.2f, -9.0f, 1.2f, 0.0f, 2.88f, TextureAtlasBuilder.TILE_WALLPAPER)
        addWallX(3.2f, 11.5f, 1.2f, 0.0f, 2.88f, TextureAtlasBuilder.TILE_WALLPAPER, doorMinX = 6.3f, doorMaxX = 7.8f)

        // Basement Doorway matches Staircase clear width (1.22..2.86) cleanly!
        addWallX(1.04f, 3.2f, -0.9f, 0.0f, 2.88f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, doorMinX = 1.22f, doorMaxX = 2.86f)

        // =========================================================================
        // 5. GROUND FLOOR RICH FURNISHINGS (Hollow Cabinets, Drawers & Fixed Bathroom)
        // =========================================================================
        // --- MAIN FOYER ---
        addBox(-1.1f, 0.01f, 4.0f, 1.1f, 0.025f, 9.2f, TextureAtlasBuilder.TILE_RUG_RED, collide = false)
        addChandelier(0.0f, 2.80f, 5.7f)
        addHollowCabinetUnit(1.8f, 0.0f, 7.6f, 2.9f, 0.82f, 9.1f, openFace = "WEST", midShelfY = 0.40f)
        cabinets.add(DoorEntity("cab_foyer_console", "Foyer Console Cabinet", Vec3(1.80f, 0.05f, 7.68f), 1.34f, 0.70f, 0.05f, -90f, -198f, woodColor = TINT_WARM_WOOD))
        addTableLamp(2.35f, 0.82f, 8.35f, scale = 0.9f)
        addPottedPlant(2.55f, 0.0f, 6.85f, scale = 0.95f)
        addBox(2.98f, 1.2f, 2.4f, 3.06f, 2.1f, 3.6f, TextureAtlasBuilder.TILE_PAINTING, collide = false)

        // --- BIG LIVING ROOM (X -11.5..-3.2, Z 1.2..9.5) ---
        addBox(-9.5f, 0.01f, 3.0f, -4.8f, 0.025f, 7.8f, TextureAtlasBuilder.TILE_RUG_RED, collide = false)
        addBox(-11.38f, 0.0f, 3.6f, -10.35f, 2.85f, 6.6f, TextureAtlasBuilder.TILE_FIREPLACE_BRICK)
        addBox(-10.35f, 0.08f, 4.3f, -10.22f, 0.72f, 5.9f, TextureAtlasBuilder.TILE_LAMP_GLOW, Triple(1.0f, 0.45f, 0.12f), collide = false)
        addSofa(-8.2f, 0.0f, 3.6f, -7.1f, 6.8f, backOnWest = false, tint = TINT_SOFA_CRIMSON)
        addSofa(-10.1f, 0.0f, 7.4f, -6.6f, 8.6f, backOnWest = false, tint = TINT_SOFA_CRIMSON)
        addSofa(-7.8f, 0.0f, 1.6f, -5.8f, 2.65f, backOnWest = false, tint = TINT_SOFA_TEAL)
        addRoundTable(-9.0f, 0.0f, 5.2f, radius = 0.68f, addLamp = false)
        noiseProps.add(NoisePropEntity("prop_living_vase", "Ceramic Vase", Vec3(-9.0f, 0.78f, 5.45f), color = Triple(0.82f, 0.56f, 0.40f)))

        // Hollow Living Media Credenza + Openable Doors + TV
        addHollowCabinetUnit(-4.6f, 0.0f, 7.5f, -3.4f, 0.72f, 9.2f, openFace = "WEST", bodyTint = TINT_DARK_WOOD, midShelfY = 0.36f)
        cabinets.add(DoorEntity("cab_living_1", "Living Credenza Door L", Vec3(-4.60f, 0.05f, 7.56f), 0.78f, 0.62f, 0.045f, -90f, -195f, woodColor = TINT_DARK_WOOD))
        cabinets.add(DoorEntity("cab_living_2", "Living Credenza Door R", Vec3(-4.60f, 0.05f, 9.14f), 0.78f, 0.62f, 0.045f, 90f, 195f, woodColor = TINT_DARK_WOOD))
        addBox(-4.35f, 0.72f, 8.05f, -3.65f, 1.32f, 8.85f, TextureAtlasBuilder.TILE_METAL, TINT_DARK_WOOD, collide = false)
        addBox(-11.2f, 0.0f, 1.5f, -10.5f, 2.2f, 2.3f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD)
        mesh.addCylinder(-10.48f, 1.72f, 1.9f, 0.24f, 0.04f, 12, 0.94f, 0.88f, 0.72f, TextureAtlasBuilder.TILE_WHITE_SOLID)
        addPottedPlant(-3.8f, 0.0f, 1.9f, scale = 0.95f)

        // Living Room Wardrobe (Hideable)
        addBox(-11.3f, 0.0f, 7.4f, -10.2f, 2.15f, 9.1f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_WARM_WOOD)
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
        // Hollow Countertop Unit (X: 10.22..11.38, Z: 2.2..7.6) with open interior bays + partitions!
        addHollowCabinetUnit(
            minX = 10.22f, minY = 0.0f, minZ = 2.2f,
            maxX = 11.38f, maxY = 0.98f, maxZ = 7.6f,
            openFace = "WEST",
            bodyTile = TextureAtlasBuilder.TILE_MAHOGANY,
            bodyTint = TINT_WARM_WOOD,
            topTile = TextureAtlasBuilder.TILE_GRANITE,
            topTint = TINT_WHITE,
            midShelfY = 0.56f
        )
        // Divider partitions inside kitchen base
        addBox(10.24f, 0.05f, 3.45f, 11.32f, 0.92f, 3.51f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        addBox(10.24f, 0.05f, 4.72f, 11.32f, 0.92f, 4.78f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        addBox(10.24f, 0.05f, 5.82f, 11.32f, 0.92f, 5.88f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)

        // Drawers & Hinged Cabinets along Kitchen Counter
        drawers.add(DrawerEntity("drawer_kitchen_1", "Kitchen Drawer 1", Vec3(10.22f, 0.72f, 2.85f), 0.12f, 0.22f, 1.02f, Vec3(-1f, 0f, 0f)))
        drawers.add(DrawerEntity("drawer_kitchen_2", "Kitchen Drawer 2", Vec3(10.22f, 0.72f, 4.10f), 0.12f, 0.22f, 1.02f, Vec3(-1f, 0f, 0f)))
        cabinets.add(DoorEntity("cab_kitchen_1", "Kitchen Cabinet L", Vec3(10.22f, 0.05f, 2.30f), 1.08f, 0.50f, 0.045f, -90f, -198f, woodColor = TINT_WARM_WOOD))
        cabinets.add(DoorEntity("cab_kitchen_2", "Kitchen Cabinet M", Vec3(10.22f, 0.05f, 3.56f), 1.08f, 0.50f, 0.045f, -90f, -198f, woodColor = TINT_WARM_WOOD))
        cabinets.add(DoorEntity("cab_kitchen_sink", "Kitchen Under-Sink Cabinet", Vec3(10.22f, 0.05f, 5.95f), 1.48f, 0.84f, 0.045f, -90f, -198f, woodColor = TINT_WARM_WOOD))

        // Stove Burners & Hood + Refrigerator
        addBox(10.35f, 0.98f, 5.00f, 11.25f, 1.04f, 5.75f, TextureAtlasBuilder.TILE_METAL, TINT_DARK_WOOD, collide = false)
        mesh.addCylinder(10.65f, 1.045f, 5.25f, 0.12f, 0.015f, 10, 0.15f, 0.16f, 0.18f, TextureAtlasBuilder.TILE_METAL)
        mesh.addCylinder(10.95f, 1.045f, 5.52f, 0.12f, 0.015f, 10, 0.15f, 0.16f, 0.18f, TextureAtlasBuilder.TILE_METAL)
        addBox(10.35f, 2.0f, 4.9f, 11.38f, 2.85f, 5.85f, TextureAtlasBuilder.TILE_METAL, collide = false)
        // Kitchen Sink Basin & Faucet
        addBox(10.38f, 0.96f, 6.20f, 11.12f, 0.99f, 7.10f, TextureAtlasBuilder.TILE_METAL, Triple(0.28f, 0.30f, 0.34f), collide = false)
        mesh.addCylinder(11.16f, 0.98f, 6.65f, 0.03f, 0.22f, 8, TINT_CHROME.first, TINT_CHROME.second, TINT_CHROME.third, TextureAtlasBuilder.TILE_METAL)
        // Fridge + Upper Wall Cabinets
        addBox(10.2f, 0.0f, 7.8f, 11.35f, 2.15f, 9.2f, TextureAtlasBuilder.TILE_METAL, TINT_PORCELAIN)
        addBox(10.20f, 1.15f, 7.85f, 10.22f, 1.18f, 9.15f, TextureAtlasBuilder.TILE_METAL, TINT_DARK_WOOD, collide = false)
        addHollowCabinetUnit(10.72f, 1.86f, 2.3f, 11.38f, 2.66f, 4.7f, openFace = "WEST", bodyTint = TINT_WARM_WOOD)
        cabinets.add(DoorEntity("cab_kitchen_upper_1", "Upper Kitchen Cabinet 1", Vec3(10.72f, 1.90f, 2.36f), 1.10f, 0.72f, 0.04f, -90f, -198f, woodColor = TINT_WARM_WOOD))
        cabinets.add(DoorEntity("cab_kitchen_upper_2", "Upper Kitchen Cabinet 2", Vec3(10.72f, 1.90f, 3.55f), 1.10f, 0.72f, 0.04f, -90f, -198f, woodColor = TINT_WARM_WOOD))

        addTableWithChairs(6.6f, 0.0f, 5.2f, 1.5f, 2.4f, chairsCount = 4)
        addChandelier(6.6f, 2.80f, 5.2f)
        noiseProps.add(NoisePropEntity("prop_kitchen_kettle", "Metal Kettle", Vec3(6.6f, 0.76f, 5.0f), color = Triple(0.82f, 0.85f, 0.90f)))

        // --- FIXED DETAILED BATHROOM (X -11.5..-3.2, Z -9.0..1.2) ---
        // 1) Hollowed Porcelain Bathtub (4 rim walls + inner tub bottom + drain + chrome faucet/knobs + overhead shower head)
        // Tub inner basin bottom
        addBox(-11.24f, 0.0f, -8.74f, -9.42f, 0.14f, -5.96f, TextureAtlasBuilder.TILE_WHITE_SOLID, TINT_PORCELAIN, collide = false)
        addBox(-11.15f, 0.14f, -8.62f, -9.52f, 0.155f, -6.08f, TextureAtlasBuilder.TILE_BATHROOM, Triple(0.72f, 0.88f, 0.94f), collide = false)
        // 4 Tub Rim Walls
        addBox(-11.36f, 0.0f, -8.86f, -11.22f, 0.58f, -5.84f, TextureAtlasBuilder.TILE_WHITE_SOLID, TINT_PORCELAIN, collide = false) // West
        addBox(-9.44f, 0.0f, -8.86f, -9.30f, 0.58f, -5.84f, TextureAtlasBuilder.TILE_WHITE_SOLID, TINT_PORCELAIN, collide = false)   // East
        addBox(-11.36f, 0.0f, -8.86f, -9.30f, 0.58f, -8.72f, TextureAtlasBuilder.TILE_WHITE_SOLID, TINT_PORCELAIN, collide = false)  // North
        addBox(-11.36f, 0.0f, -5.98f, -9.30f, 0.58f, -5.84f, TextureAtlasBuilder.TILE_WHITE_SOLID, TINT_PORCELAIN, collide = false)  // South
        colliders.add(Aabb(-11.38f, 0.0f, -8.88f, -9.28f, 0.62f, -5.82f))
        // Chrome drain, Tub Faucet Spout, Hot/Cold Valves & Vertical Shower Pipe + Showerhead
        mesh.addCylinder(-10.33f, 0.15f, -8.35f, 0.055f, 0.015f, 10, TINT_CHROME.first, TINT_CHROME.second, TINT_CHROME.third, TextureAtlasBuilder.TILE_METAL)
        mesh.addCylinder(-10.33f, 0.62f, -8.78f, 0.028f, 0.24f, 8, TINT_CHROME.first, TINT_CHROME.second, TINT_CHROME.third, TextureAtlasBuilder.TILE_METAL)
        addBox(-10.37f, 0.80f, -8.78f, -10.29f, 0.85f, -8.54f, TextureAtlasBuilder.TILE_METAL, TINT_CHROME, collide = false)
        mesh.addCylinder(-10.52f, 0.60f, -8.76f, 0.032f, 0.07f, 8, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
        mesh.addCylinder(-10.14f, 0.60f, -8.76f, 0.032f, 0.07f, 8, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
        mesh.addCylinder(-10.33f, 0.84f, -8.80f, 0.018f, 1.32f, 8, TINT_CHROME.first, TINT_CHROME.second, TINT_CHROME.third, TextureAtlasBuilder.TILE_METAL)
        mesh.addTaperedCylinder(-10.33f, 2.02f, -8.56f, 0.10f, 0.03f, 0.09f, 12, TINT_CHROME.first, TINT_CHROME.second, TINT_CHROME.third, TextureAtlasBuilder.TILE_METAL)
        addBox(-10.35f, 2.11f, -8.82f, -10.31f, 2.15f, -8.56f, TextureAtlasBuilder.TILE_METAL, TINT_CHROME, collide = false)
        // Woven Bath Mat beside tub
        addBox(-9.10f, 0.015f, -8.10f, -8.25f, 0.03f, -6.50f, TextureAtlasBuilder.TILE_FABRIC_SOFA, TINT_SOFA_TEAL, collide = false)

        // 2) Sculpted Toilet (pedestal foot + tapered bowl + recessed dark rim + cistern tank + lid + flush handle)
        mesh.addTaperedCylinder(-10.72f, 0.0f, -3.55f, 0.19f, 0.14f, 0.18f, 12, TINT_PORCELAIN.first, TINT_PORCELAIN.second, TINT_PORCELAIN.third, TextureAtlasBuilder.TILE_WHITE_SOLID)
        mesh.addTaperedCylinder(-10.72f, 0.18f, -3.55f, 0.16f, 0.25f, 0.24f, 12, TINT_PORCELAIN.first, TINT_PORCELAIN.second, TINT_PORCELAIN.third, TextureAtlasBuilder.TILE_WHITE_SOLID)
        mesh.addCylinder(-10.72f, 0.42f, -3.55f, 0.255f, 0.035f, 12, TINT_PORCELAIN.first, TINT_PORCELAIN.second, TINT_PORCELAIN.third, TextureAtlasBuilder.TILE_WHITE_SOLID)
        mesh.addCylinder(-10.72f, 0.448f, -3.55f, 0.175f, 0.012f, 10, 0.48f, 0.64f, 0.72f, TextureAtlasBuilder.TILE_BATHROOM)
        addBox(-11.35f, 0.40f, -3.96f, -10.98f, 0.96f, -3.14f, TextureAtlasBuilder.TILE_WHITE_SOLID, TINT_PORCELAIN, collide = false)
        addBox(-11.37f, 0.96f, -3.99f, -10.95f, 1.01f, -3.11f, TextureAtlasBuilder.TILE_WHITE_SOLID, TINT_PORCELAIN, collide = false)
        addBox(-11.02f, 0.86f, -3.12f, -10.94f, 0.90f, -3.02f, TextureAtlasBuilder.TILE_METAL, TINT_CHROME, collide = false)
        colliders.add(Aabb(-11.36f, 0.0f, -4.00f, -10.42f, 1.02f, -3.10f))

        // 3) Hollowed Bathroom Vanity Cabinet (drawers + twin hinged doors + recessed sink + chrome faucet + mirror & sconces)
        addHollowCabinetUnit(
            minX = -11.35f, minY = 0.0f, minZ = -1.75f,
            maxX = -10.28f, maxY = 0.82f, maxZ = 0.65f,
            openFace = "EAST",
            bodyTile = TextureAtlasBuilder.TILE_MAHOGANY,
            bodyTint = TINT_WARM_WOOD,
            topTile = TextureAtlasBuilder.TILE_WHITE_SOLID,
            topTint = TINT_PORCELAIN,
            midShelfY = 0.36f
        )
        // Recessed sink basin & chrome faucet on vanity counter
        mesh.addTaperedCylinder(-10.76f, 0.78f, -0.55f, 0.22f, 0.29f, 0.07f, 12, TINT_PORCELAIN.first, TINT_PORCELAIN.second, TINT_PORCELAIN.third, TextureAtlasBuilder.TILE_WHITE_SOLID)
        mesh.addCylinder(-10.76f, 0.842f, -0.55f, 0.20f, 0.015f, 12, 0.56f, 0.68f, 0.74f, TextureAtlasBuilder.TILE_BATHROOM)
        mesh.addCylinder(-11.12f, 0.82f, -0.55f, 0.025f, 0.16f, 8, TINT_CHROME.first, TINT_CHROME.second, TINT_CHROME.third, TextureAtlasBuilder.TILE_METAL)
        addBox(-11.14f, 0.96f, -0.58f, -10.88f, 1.00f, -0.52f, TextureAtlasBuilder.TILE_METAL, TINT_CHROME, collide = false)
        // Framed Beveled Mirror + Twin Vanity Sconces above sink
        addBox(-11.36f, 1.08f, -1.42f, -11.28f, 2.02f, 0.32f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        addBox(-11.32f, 1.15f, -1.34f, -11.26f, 1.95f, 0.24f, TextureAtlasBuilder.TILE_METAL, Triple(0.84f, 0.90f, 0.96f), collide = false)
        mesh.addRoundedDome(-11.24f, 2.06f, -1.00f, 0.07f, 0.08f, 0.07f, 3, 8, 1f, 0.95f, 0.82f, TextureAtlasBuilder.TILE_LAMP_GLOW)
        mesh.addRoundedDome(-11.24f, 2.06f, -0.10f, 0.07f, 0.08f, 0.07f, 3, 8, 1f, 0.95f, 0.82f, TextureAtlasBuilder.TILE_LAMP_GLOW)
        // Towel Rack & Hanging Towel on Bathroom East/South wall
        addBox(-8.2f, 1.25f, 0.98f, -6.9f, 1.30f, 1.04f, TextureAtlasBuilder.TILE_METAL, TINT_CHROME, collide = false)
        addBox(-7.95f, 0.65f, 0.95f, -7.15f, 1.28f, 1.02f, TextureAtlasBuilder.TILE_FABRIC_SOFA, TINT_SOFA_TEAL, collide = false)

        // Interactable Vanity Drawer & Double Vanity Doors
        drawers.add(DrawerEntity("drawer_bath_vanity", "Vanity Drawer", Vec3(-10.28f, 0.66f, -0.55f), 0.12f, 0.20f, 0.95f, Vec3(1f, 0f, 0f)))
        cabinets.add(DoorEntity("cab_bath_vanity_l", "Vanity Door L", Vec3(-10.28f, 0.05f, -1.66f), 1.06f, 0.48f, 0.045f, -90f, 20f, woodColor = TINT_WARM_WOOD))
        cabinets.add(DoorEntity("cab_bath_vanity_r", "Vanity Door R", Vec3(-10.28f, 0.05f, 0.56f), 1.06f, 0.48f, 0.045f, 90f, -20f, woodColor = TINT_WARM_WOOD))

        // --- BIG STUDY & SAFE ROOM (X 3.2..11.5, Z -9.0..1.2) ---
        addBox(5.2f, 0.01f, -6.5f, 9.6f, 0.025f, -2.2f, TextureAtlasBuilder.TILE_RUG_RED, collide = false)
        addTableWithChairs(8.5f, 0.0f, -5.8f, 1.4f, 2.2f, chairsCount = 2)
        addTableLamp(8.5f, 0.76f, -6.4f, scale = 0.88f)
        drawers.add(DrawerEntity("drawer_study_desk", "Study Desk Drawer", Vec3(7.77f, 0.54f, -5.8f), 0.12f, 0.24f, 0.85f, Vec3(-1f, 0f, 0f)))

        // Hollow Study Bookcase with upper open bookshelves & lower hinged cabinets!
        addHollowCabinetUnit(3.45f, 0.0f, -8.85f, 6.20f, 2.30f, -8.15f, openFace = "SOUTH", bodyTint = TINT_DARK_WOOD, midShelfY = 0.90f)
        addBox(3.52f, 1.42f, -8.78f, 6.13f, 1.47f, -8.20f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        addBox(3.52f, 1.88f, -8.78f, 6.13f, 1.93f, -8.20f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = false)
        // Books sitting on shelf
        addBox(3.7f, 1.47f, -8.65f, 4.1f, 1.76f, -8.30f, TextureAtlasBuilder.TILE_RUG_RED, collide = false)
        addBox(4.12f, 1.47f, -8.65f, 4.45f, 1.72f, -8.30f, TextureAtlasBuilder.TILE_FABRIC_SOFA, TINT_SOFA_TEAL, collide = false)
        addBox(5.1f, 0.92f, -8.65f, 5.65f, 1.22f, -8.30f, TextureAtlasBuilder.TILE_PAINTING, collide = false)
        cabinets.add(DoorEntity("cab_study_bookcase_l", "Bookcase Cabinet L", Vec3(3.52f, 0.05f, -8.15f), 1.26f, 0.80f, 0.045f, 0f, -110f, woodColor = TINT_DARK_WOOD))
        cabinets.add(DoorEntity("cab_study_bookcase_r", "Bookcase Cabinet R", Vec3(6.13f, 0.05f, -8.15f), 1.26f, 0.80f, 0.045f, 180f, 290f, woodColor = TINT_DARK_WOOD))

        addSofa(3.6f, 0.0f, -2.8f, 4.9f, -1.3f, backOnWest = true, tint = TINT_SOFA_TEAL)
        addPottedPlant(10.8f, 0.0f, -8.3f, scale = 1.0f)

        // Iron Safe Cabinet (hollow walls)
        addBox(10.1f, 0.0f, -1.8f, 11.35f, 1.4f, -1.68f, TextureAtlasBuilder.TILE_METAL)
        addBox(10.1f, 0.0f, -0.62f, 11.35f, 1.4f, -0.5f, TextureAtlasBuilder.TILE_METAL)
        addBox(11.22f, 0.0f, -1.8f, 11.35f, 1.4f, -0.5f, TextureAtlasBuilder.TILE_METAL)
        addBox(10.1f, 1.26f, -1.8f, 11.35f, 1.4f, -0.5f, TextureAtlasBuilder.TILE_METAL)
        addBox(10.1f, 0.0f, -1.8f, 11.35f, 0.14f, -0.5f, TextureAtlasBuilder.TILE_METAL)

        // =========================================================================
        // 6. SECOND FLOOR WALLS, WIDENED HALLWAY + CENTER TABLE, & BIG BEDROOMS (Y = 3.0 .. 6.0)
        // =========================================================================
        addWallX(-11.5f, 11.5f, -9.0f, 3.0f, 6.0f, TextureAtlasBuilder.TILE_WALLPAPER)
        addWallX(-11.5f, 11.5f, 9.5f, 3.0f, 6.0f, TextureAtlasBuilder.TILE_WALLPAPER, doorMinX = -0.75f, doorMaxX = 0.75f)
        addWallZ(-11.5f, -9.0f, 9.5f, 3.0f, 6.0f, TextureAtlasBuilder.TILE_WALLPAPER)
        addWallZ(11.5f, -9.0f, 9.5f, 3.0f, 6.0f, TextureAtlasBuilder.TILE_WALLPAPER)

        // Widened Hallway Walls at X = -4.6 and X = +4.6
        addWallZ(-4.6f, -1.0f, 9.5f, 3.0f, 6.0f, TextureAtlasBuilder.TILE_WALLPAPER, doorMinZ = 4.6f, doorMaxZ = 6.1f)
        addWallX(-11.5f, -4.6f, -1.0f, 3.0f, 6.0f, TextureAtlasBuilder.TILE_WALLPAPER)
        addWallZ(-4.6f, -9.0f, -1.0f, 3.0f, 6.0f, TextureAtlasBuilder.TILE_WALLPAPER, doorMinZ = -4.6f, doorMaxZ = -3.1f)
        addWallZ(4.6f, -1.0f, 9.5f, 3.0f, 6.0f, TextureAtlasBuilder.TILE_WALLPAPER, doorMinZ = 4.6f, doorMaxZ = 6.1f)
        addWallX(4.6f, 11.5f, -1.0f, 3.0f, 6.0f, TextureAtlasBuilder.TILE_WALLPAPER)
        addWallZ(4.6f, -9.0f, -1.0f, 3.0f, 6.0f, TextureAtlasBuilder.TILE_WALLPAPER, doorMinZ = -4.6f, doorMaxZ = -3.1f)

        // --- WIDENED UPPER HALLWAY CENTERPIECE ---
        addBox(-1.6f, 3.01f, 4.4f, 1.6f, 3.025f, 7.6f, TextureAtlasBuilder.TILE_RUG_RED, collide = false)
        addRoundTable(0.0f, 3.0f, 6.0f, radius = 0.85f, addLamp = true)
        addChandelier(0.0f, 5.90f, 6.0f)
        addPottedPlant(-4.0f, 3.0f, 8.8f, scale = 0.9f)
        addPottedPlant(4.0f, 3.0f, 8.8f, scale = 0.9f)
        addBox(-3.0f, 4.2f, 9.32f, -1.6f, 5.1f, 9.38f, TextureAtlasBuilder.TILE_PAINTING, collide = false)
        addBox(1.6f, 4.2f, 9.32f, 3.0f, 5.1f, 9.38f, TextureAtlasBuilder.TILE_PAINTING, collide = false)

        // --- MASTER BEDROOM (Spawn Room) ---
        addBox(-10.0f, 3.01f, 2.5f, -5.6f, 3.025f, 7.6f, TextureAtlasBuilder.TILE_RUG_RED, collide = false)
        addBox(-11.2f, 3.52f, 1.3f, -8.8f, 3.84f, 3.3f, TextureAtlasBuilder.TILE_FABRIC_SOFA, TINT_SOFA_CRIMSON)
        addBox(-11.2f, 3.0f, 1.3f, -11.0f, 4.2f, 3.3f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD)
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
        // Hollow Master Nightstand with drawer + lower cabinet door!
        addHollowCabinetUnit(-11.3f, 3.0f, 3.6f, -10.35f, 3.7f, 4.6f, openFace = "EAST", midShelfY = 3.34f)
        addTableLamp(-10.82f, 3.7f, 4.1f, scale = 0.85f)
        drawers.add(DrawerEntity("drawer_master_nightstand", "Nightstand Drawer", Vec3(-10.35f, 3.50f, 4.1f), 0.12f, 0.18f, 0.78f, Vec3(1f, 0f, 0f)))
        cabinets.add(DoorEntity("cab_master_nightstand", "Nightstand Cabinet", Vec3(-10.35f, 3.04f, 3.68f), 0.84f, 0.30f, 0.04f, -90f, 20f, woodColor = TINT_WARM_WOOD))

        addSofa(-11.1f, 3.0f, 7.2f, -9.8f, 8.9f, backOnWest = true, tint = TINT_SOFA_TEAL)
        addTableWithChairs(-6.8f, 3.0f, 7.5f, 1.1f, 1.5f, chairsCount = 2)
        addBox(-8.2f, 4.2f, 9.32f, -6.6f, 5.1f, 9.38f, TextureAtlasBuilder.TILE_PAINTING, collide = false)

        // --- GUEST BEDROOM ---
        addBox(5.8f, 3.01f, 2.4f, 9.8f, 3.025f, 7.2f, TextureAtlasBuilder.TILE_RUG_RED, collide = false)
        addBox(8.8f, 3.52f, 1.6f, 11.2f, 3.84f, 3.6f, TextureAtlasBuilder.TILE_FABRIC_SOFA, TINT_SOFA_TEAL)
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
        // Hollow Guest Dresser with drawers + cabinet doors
        addHollowCabinetUnit(5.8f, 3.0f, 8.4f, 8.2f, 3.95f, 9.35f, openFace = "NORTH", midShelfY = 3.46f)
        drawers.add(DrawerEntity("drawer_guest_dresser", "Guest Dresser Drawer", Vec3(7.0f, 3.66f, 8.40f), 1.48f, 0.22f, 0.12f, Vec3(0f, 0f, -1f)))
        cabinets.add(DoorEntity("cab_guest_dresser_l", "Guest Dresser Cabinet L", Vec3(5.88f, 3.04f, 8.40f), 1.08f, 0.42f, 0.045f, 0f, 108f, woodColor = TINT_WARM_WOOD))
        cabinets.add(DoorEntity("cab_guest_dresser_r", "Guest Dresser Cabinet R", Vec3(8.12f, 3.04f, 8.40f), 1.08f, 0.42f, 0.045f, 180f, 72f, woodColor = TINT_WARM_WOOD))
        addRoundTable(7.0f, 3.0f, 5.2f, radius = 0.65f, addLamp = true)

        // --- DARK NURSERY ---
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
        addBox(-9.5f, 3.01f, -6.8f, -5.8f, 3.025f, -3.2f, TextureAtlasBuilder.TILE_RUG_RED, collide = false)
        addTableWithChairs(-7.6f, 3.0f, -2.5f, 1.2f, 1.0f, chairsCount = 0)
        noiseProps.add(NoisePropEntity("prop_nursery_radio", "Dusty Radio", Vec3(-7.6f, 3.76f, -2.5f), color = Triple(0.48f, 0.30f, 0.18f)))

        // --- ATTIC WORKSHOP ---
        addHollowCabinetUnit(8.8f, 3.0f, -8.7f, 11.3f, 3.88f, -6.5f, openFace = "SOUTH", midShelfY = 3.44f)
        drawers.add(DrawerEntity("drawer_attic_bench", "Workshop Drawer", Vec3(9.45f, 3.64f, -6.50f), 1.06f, 0.22f, 0.12f, Vec3(0f, 0f, 1f)))
        cabinets.add(DoorEntity("cab_attic_bench", "Workshop Cabinet", Vec3(10.12f, 3.04f, -6.50f), 1.08f, 0.74f, 0.045f, 0f, -108f, woodColor = TINT_WARM_WOOD))
        addBox(9.2f, 3.0f, -3.6f, 10.8f, 3.92f, -2.0f, TextureAtlasBuilder.TILE_OAK_FLOOR, TINT_WARM_WOOD)

        // =========================================================================
        // 6B. OUTDOOR FENCED BACKYARD, TOOL SHED, WISHING WELL & BACKYARD GATE (Z: -18.5 .. -9.0)
        // =========================================================================
        addFloorSlab(-11.6f, 11.6f, -18.6f, -9.0f, 0.0f, 0.24f, TextureAtlasBuilder.TILE_FOLIAGE, TINT_GRASS)
        // Escape landing stone patio beyond Backyard Gate
        addFloorSlab(-2.4f, 2.4f, -22.2f, -18.6f, 0.0f, 0.24f, TextureAtlasBuilder.TILE_BASEMENT_STONE, TINT_WHITE)
        addBox(-2.2f, 0.005f, -14.8f, 2.2f, 0.03f, -9.0f, TextureAtlasBuilder.TILE_BASEMENT_STONE, TINT_WHITE, collide = false)
        addBox(-1.35f, 0.005f, -18.55f, 1.35f, 0.03f, -14.8f, TextureAtlasBuilder.TILE_BASEMENT_STONE, TINT_WHITE, collide = false)
        addBox(-6.3f, 0.005f, -15.9f, -2.2f, 0.03f, -14.5f, TextureAtlasBuilder.TILE_BASEMENT_STONE, TINT_WHITE, collide = false)
        addBox(2.2f, 0.005f, -15.2f, 5.2f, 0.03f, -13.8f, TextureAtlasBuilder.TILE_BASEMENT_STONE, TINT_WHITE, collide = false)

        // Backyard Perimeter Fence & Brick Pillars (with 1.90m Backyard Gate opening at X: -0.95..+0.95, Z = -18.50)
        addBox(-11.65f, 0.0f, -18.65f, -11.35f, 2.45f, -9.0f, TextureAtlasBuilder.TILE_FIREPLACE_BRICK, TINT_DARK_WOOD, collide = true, blocksLos = true)
        addBox(11.35f, 0.0f, -18.65f, 11.65f, 2.45f, -9.0f, TextureAtlasBuilder.TILE_FIREPLACE_BRICK, TINT_DARK_WOOD, collide = true, blocksLos = true)
        addBox(-11.65f, 0.0f, -18.65f, -0.95f, 2.45f, -18.35f, TextureAtlasBuilder.TILE_FIREPLACE_BRICK, TINT_DARK_WOOD, collide = true, blocksLos = true)
        addBox(0.95f, 0.0f, -18.65f, 11.65f, 2.45f, -18.35f, TextureAtlasBuilder.TILE_FIREPLACE_BRICK, TINT_DARK_WOOD, collide = true, blocksLos = true)
        addBox(-1.25f, 2.25f, -18.68f, 1.25f, 2.55f, -18.32f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, collide = true, blocksLos = true)
        for (px in listOf(-8.0f, -4.0f, -1.12f, 1.12f, 4.0f, 8.0f)) {
            addBox(px - 0.22f, 0.0f, -18.42f, px + 0.22f, 2.75f, -18.18f, TextureAtlasBuilder.TILE_BASEMENT_STONE, collide = false)
        }
        // Overhead lantern sconce on Backyard Gate lintel
        mesh.addRoundedDome(0.0f, 2.18f, -18.28f, 0.12f, 0.10f, 0.12f, 3, 8, 1f, 0.94f, 0.80f, TextureAtlasBuilder.TILE_LAMP_GLOW)

        // Backyard Lantern Post offset to side of stone path (-2.05, -11.8) so center walkway stays 100% open
        mesh.addCylinder(-2.05f, 0.0f, -11.8f, 0.08f, 2.15f, 8, 0.22f, 0.24f, 0.26f, TextureAtlasBuilder.TILE_METAL)
        mesh.addTaperedCylinder(-2.05f, 2.15f, -11.8f, 0.18f, 0.12f, 0.26f, 8, 1f, 0.96f, 0.85f, TextureAtlasBuilder.TILE_LAMP_GLOW)
        colliders.add(Aabb(-2.19f, 0.0f, -11.94f, -1.91f, 2.4f, -11.66f))

        // Backyard Wooden Tool Shed (X: -10.4..-6.2, Z: -17.4..-13.4, Doorway on East wall Z: -15.9..-14.5)
        addWallX(-10.4f, -6.2f, -17.4f, 0.0f, 2.55f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD)
        addWallX(-10.4f, -6.2f, -13.4f, 0.0f, 2.55f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD)
        addWallZ(-10.4f, -17.4f, -13.4f, 0.0f, 2.55f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD)
        addWallZ(-6.2f, -17.4f, -13.4f, 0.0f, 2.55f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DARK_WOOD, doorMinZ = -15.9f, doorMaxZ = -14.5f, doorTopY = 2.20f)
        // Shed Roof & Hollowed Workbench + Toolbox Drawer + Shed Cabinet
        addBox(-10.7f, 2.52f, -17.7f, -5.9f, 2.74f, -13.1f, TextureAtlasBuilder.TILE_BASEMENT_STONE, TINT_DARK_WOOD, collide = false)
        addHollowCabinetUnit(-10.2f, 0.0f, -17.2f, -9.1f, 0.84f, -14.0f, openFace = "EAST", midShelfY = 0.42f)
        drawers.add(DrawerEntity("drawer_shed_toolbox", "Shed Toolbox Drawer", Vec3(-9.10f, 0.62f, -14.9f), 0.12f, 0.22f, 1.15f, Vec3(1f, 0f, 0f)))
        cabinets.add(DoorEntity("cab_shed_bench", "Shed Storage Cabinet", Vec3(-9.10f, 0.05f, -17.0f), 1.18f, 0.72f, 0.045f, -90f, 20f, woodColor = TINT_WARM_WOOD))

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

        // Backyard Trees & Bench
        fun addBackyardTree(tx: Float, tz: Float, height: Float) {
            mesh.addTaperedCylinder(tx, 0.0f, tz, 0.28f, 0.16f, height, 10, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
            mesh.addRoundedDome(tx, height - 0.35f, tz, 1.35f, 1.15f, 1.35f, 4, 10, 0.65f, 0.78f, 0.62f, TextureAtlasBuilder.TILE_FOLIAGE)
            mesh.addRoundedDome(tx + 0.3f, height + 0.35f, tz - 0.2f, 0.95f, 0.85f, 0.95f, 3, 8, 0.72f, 0.84f, 0.68f, TextureAtlasBuilder.TILE_FOLIAGE)
            colliders.add(Aabb(tx - 0.32f, 0.0f, tz - 0.32f, tx + 0.32f, height, tz + 0.32f))
        }
        addBackyardTree(-3.6f, -16.4f, 2.6f)
        addBackyardTree(9.2f, -12.4f, 2.9f)
        addBackyardTree(-9.6f, -11.1f, 2.4f)
        addBox(1.1f, 0.0f, -17.3f, 2.9f, 0.45f, -16.6f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_WARM_WOOD)
        addBox(1.1f, 0.45f, -17.3f, 2.9f, 0.96f, -17.15f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_WARM_WOOD)

        // Front Exit Security Alarm Wire & Keypad Interact Box (rendered via sculpted VBO in HouseRenderer)
        val alarmWireBox = Aabb(0.76f, 1.05f, 9.16f, 1.16f, 1.72f, 9.52f)

        // =========================================================================
        // 7. DOORS
        // =========================================================================
        doors.add(DoorEntity("door_front_exit", "Front Exit Door", Vec3(-0.75f, 0.0f, 9.5f), 1.5f, 2.30f, 0.10f, 0f, -95f, lockType = DoorLockType.FRONT_EXIT, woodColor = Triple(0.68f, 0.44f, 0.36f)))
        doors.add(DoorEntity("door_backyard_gate", "Backyard Gate", Vec3(-0.95f, 0.0f, -18.50f), 1.90f, 2.25f, 0.10f, 0f, 95f, lockType = DoorLockType.BACKYARD_GATE, woodColor = Triple(0.30f, 0.34f, 0.39f)))
        doors.add(DoorEntity("door_backyard", "Backyard Door", Vec3(-0.75f, 0.0f, -9.0f), 1.5f, 2.30f, 0.08f, 0f, 95f, woodColor = TINT_DARK_WOOD))
        doors.add(DoorEntity("door_shed", "Tool Shed Door", Vec3(-6.2f, 0.0f, -15.9f), 1.4f, 2.20f, 0.08f, 90f, 185f, woodColor = TINT_WARM_WOOD))
        doors.add(DoorEntity("door_living", "Living Room Door", Vec3(-3.2f, 0.0f, 4.6f), 1.5f, 2.30f, 0.08f, -90f, -185f))
        doors.add(DoorEntity("door_kitchen", "Kitchen Door", Vec3(3.2f, 0.0f, 4.6f), 1.5f, 2.30f, 0.08f, -90f, 5f))
        doors.add(DoorEntity("door_bathroom", "Bathroom Door", Vec3(-3.2f, 0.0f, -4.2f), 1.5f, 2.30f, 0.08f, -90f, -185f))
        doors.add(DoorEntity("door_study", "Study Door", Vec3(6.3f, 0.0f, 1.2f), 1.5f, 2.30f, 0.08f, 0f, 95f))
        doors.add(DoorEntity("door_basement", "Basement Door", Vec3(1.22f, 0.0f, -0.9f), 1.64f, 2.30f, 0.08f, 0f, -95f, woodColor = TINT_DARK_WOOD))
        doors.add(DoorEntity("door_safe", "Iron Safe", Vec3(10.1f, 0.14f, -1.68f), 1.06f, 1.12f, 0.08f, -90f, -185f, lockType = DoorLockType.SAFE_DOOR, woodColor = Triple(0.45f, 0.48f, 0.52f)))
        doors.add(DoorEntity("door_master_bed", "Master Bedroom Door", Vec3(-4.6f, 3.0f, 4.6f), 1.5f, 2.30f, 0.08f, -90f, -185f))
        doors.add(DoorEntity("door_guest_bed", "Guest Bedroom Door", Vec3(4.6f, 3.0f, 4.6f), 1.5f, 2.30f, 0.08f, -90f, 5f))
        doors.add(DoorEntity("door_nursery", "Nursery Door", Vec3(-4.6f, 3.0f, -4.6f), 1.5f, 2.30f, 0.08f, -90f, -185f))
        doors.add(DoorEntity("door_attic", "Attic Workshop Door", Vec3(4.6f, 3.0f, -4.6f), 1.5f, 2.30f, 0.08f, -90f, 5f))
        doors.add(DoorEntity("door_balcony", "Upper Balcony Door", Vec3(-0.75f, 3.0f, 9.5f), 1.5f, 2.30f, 0.08f, 0f, -95f, woodColor = TINT_DARK_WOOD))

        // =========================================================================
        // 8. SEEDED ITEMS (inside Drawers, Cabinets, Tables, Safe & Backyard Well/Shed)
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
            "drawer_kitchen_1" to Vec3(10.58f, 0.68f, 2.85f),
            "cab_kitchen_sink" to Vec3(10.68f, 0.16f, 6.65f),
            "drawer_guest_dresser" to Vec3(7.0f, 3.62f, 8.75f),
            "cab_study_bookcase_l" to Vec3(4.15f, 0.16f, -8.45f)
        )
        val (fuseContainer, fusePos) = fuseSpots[rng.nextInt(fuseSpots.size)]
        items.add(WorldItem("item_fuse", ItemType.FUSE, fusePos, containerId = fuseContainer))

        val crowbarSpots = listOf(
            "cab_foyer_console" to Vec3(2.25f, 0.18f, 8.35f),
            null to Vec3(10.0f, 3.96f, -2.8f),
            null to Vec3(-9.0f, 0.80f, 5.2f)
        )
        val (crowbarContainer, crowbarPos) = crowbarSpots[rng.nextInt(crowbarSpots.size)]
        items.add(WorldItem("item_crowbar", ItemType.CROWBAR, crowbarPos, containerId = crowbarContainer))
        items.add(WorldItem("item_padlock_key", ItemType.PADLOCK_KEY, Vec3(10.7f, 0.35f, -1.15f), containerId = "door_safe"))

        // Cutting Pliers in Backyard Wishing Well bucket OR Shed Cabinet/Drawer
        when (rng.nextInt(3)) {
            0 -> items.add(WorldItem("item_pliers", ItemType.CUTTING_PLIERS, well.bucketItemSpot, containerId = "well_bucket"))
            1 -> items.add(WorldItem("item_pliers", ItemType.CUTTING_PLIERS, Vec3(-9.50f, 0.58f, -14.9f), containerId = "drawer_shed_toolbox"))
            else -> items.add(WorldItem("item_pliers", ItemType.CUTTING_PLIERS, Vec3(-9.55f, 0.16f, -16.4f), containerId = "cab_shed_bench"))
        }

        // Backyard Gate Key (randomized in non-overlapping containers)
        val gateKeySpots = listOf(
            "cab_bath_vanity_r" to Vec3(-10.75f, 0.14f, -0.05f),
            "cab_guest_dresser_r" to Vec3(7.55f, 3.18f, 8.75f),
            "drawer_attic_bench" to Vec3(9.45f, 3.60f, -6.50f)
        )
        val (gateKeyContainer, gateKeyPos) = gateKeySpots[rng.nextInt(gateKeySpots.size)]
        items.add(WorldItem("item_gate_key", ItemType.GATE_KEY, gateKeyPos, containerId = gateKeyContainer))

        // Heavy Wrench for Backyard Gate steel bolt (randomized in Basement / Living)
        val wrenchSpots = listOf(
            "drawer_basement_bench" to Vec3(-4.85f, -2.42f, -2.9f),
            "cab_living_1" to Vec3(-4.05f, 0.16f, 7.95f),
            null to Vec3(5.10f, -2.06f, -2.0f)
        )
        val (wrenchContainer, wrenchPos) = wrenchSpots[rng.nextInt(wrenchSpots.size)]
        items.add(WorldItem("item_wrench", ItemType.WRENCH, wrenchPos, containerId = wrenchContainer))

        // Defense tools: Pepper Spray (3 charges) & Shock Taser (rechargeable 12s cooldown)
        val pepperSpots = listOf(
            "cab_kitchen_1" to Vec3(10.68f, 0.16f, 2.85f),
            "cab_master_nightstand" to Vec3(-10.80f, 3.12f, 4.10f),
            "drawer_study_desk" to Vec3(8.15f, 0.50f, -5.8f)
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

        // Initial Bear Traps (classic Granny hazard)
        bearTraps.add(BearTrapEntity("trap_study", Vec3(5.6f, 0.0f, -3.5f)))
        bearTraps.add(BearTrapEntity("trap_backyard", Vec3(1.2f, 0.0f, -13.6f)))

        // =========================================================================
        // 9. VERIFIED OBSTACLE-FREE HASEEB AI WAYPOINT NAVIGATION GRAPH
        // Every connected pair (a, b) is guaranteed unobstructed by walls/guardrails/tables!
        // =========================================================================
        val waypoints = listOf(
            WaypointNode(0, Vec3(0.0f, 0.0f, 6.2f), listOf(1, 2, 3)),             // 0: Foyer South
            WaypointNode(1, Vec3(-2.0f, 0.0f, 5.3f), listOf(0, 3, 4, 8)),         // 1: Foyer West / Living Door
            WaypointNode(2, Vec3(2.0f, 0.0f, 5.3f), listOf(0, 3, 5)),             // 2: Foyer East / Kitchen Door
            WaypointNode(3, Vec3(0.1f, 0.0f, 1.5f), listOf(0, 1, 2, 6, 7)),       // 3: Center Archway (South of Basement door)
            WaypointNode(4, Vec3(-5.2f, 0.0f, 5.3f), listOf(1, 24)),              // 4: Living Room East
            WaypointNode(5, Vec3(4.3f, 0.0f, 5.3f), listOf(2, 30)),               // 5: Kitchen West Aisle
            WaypointNode(6, Vec3(-0.2f, 0.0f, -3.4f), listOf(3, 15, 25)),         // 6: North Hallway (NO direct cross to 7!)
            WaypointNode(7, Vec3(2.04f, 0.0f, 0.2f), listOf(3, 17)),              // 7: Basement Door Top (aligned with stair centerline)
            WaypointNode(8, Vec3(-2.0f, 0.0f, 3.6f), listOf(1, 9)),               // 8: Foyer Stairs Bottom
            WaypointNode(9, Vec3(-2.0f, 3.0f, -2.2f), listOf(8, 11)),             // 9: Foyer Stairs Top
            WaypointNode(10, Vec3(-2.5f, 3.0f, 5.4f), listOf(12, 22, 23)),        // 10: Upper Hallway West
            WaypointNode(11, Vec3(0.8f, 3.0f, -3.8f), listOf(9, 14, 19, 23)),     // 11: Upper Landing North
            WaypointNode(12, Vec3(-7.0f, 3.0f, 5.3f), listOf(10)),                // 12: Master Bedroom
            WaypointNode(13, Vec3(6.0f, 3.0f, 5.3f), listOf(21)),                 // 13: Guest Bedroom
            WaypointNode(14, Vec3(-6.2f, 3.0f, -3.8f), listOf(11)),               // 14: Dark Nursery
            WaypointNode(15, Vec3(-6.2f, 0.0f, -3.4f), listOf(6)),                // 15: Bathroom
            WaypointNode(16, Vec3(7.05f, 0.0f, -2.8f), listOf(20)),               // 16: Study
            WaypointNode(17, Vec3(2.04f, -3.0f, -6.5f), listOf(7, 31)),           // 17: Basement Stairs Bottom
            WaypointNode(18, Vec3(-1.5f, -3.0f, -2.5f), listOf(32)),              // 18: Basement Cellar Center
            WaypointNode(19, Vec3(6.5f, 3.0f, -3.8f), listOf(11)),                // 19: Attic Workshop
            WaypointNode(20, Vec3(7.05f, 0.0f, 2.2f), listOf(30, 16)),            // 20: Kitchen-to-Study Doorway
            WaypointNode(21, Vec3(2.5f, 3.0f, 5.4f), listOf(13, 22, 23)),         // 21: Upper Hallway East
            WaypointNode(22, Vec3(0.0f, 3.0f, 8.2f), listOf(10, 21)),             // 22: Upper Hallway South
            WaypointNode(23, Vec3(1.8f, 3.0f, 3.6f), listOf(10, 11, 21)),         // 23: Upper Hallway North
            WaypointNode(24, Vec3(-6.0f, 0.0f, 6.2f), listOf(4)),                 // 24: Living Room Hearth
            WaypointNode(25, Vec3(0.0f, 0.0f, -10.5f), listOf(6, 26)),            // 25: Backyard Door Patio
            WaypointNode(26, Vec3(0.0f, 0.0f, -14.8f), listOf(25, 27, 28, 33)),   // 26: Backyard Center Path (lantern cleared!)
            WaypointNode(27, Vec3(3.6f, 0.0f, -14.5f), listOf(26)),               // 27: Backyard Wishing Well
            WaypointNode(28, Vec3(-4.8f, 0.0f, -15.2f), listOf(26, 29)),          // 28: Backyard Shed Approach
            WaypointNode(29, Vec3(-7.6f, 0.0f, -15.2f), listOf(28)),              // 29: Tool Shed Interior
            WaypointNode(30, Vec3(4.5f, 0.0f, 2.2f), listOf(5, 20)),              // 30: Kitchen NW Corner (clears dining table)
            WaypointNode(31, Vec3(2.04f, -3.0f, -7.3f), listOf(17, 32)),          // 31: Basement North-East Turn
            WaypointNode(32, Vec3(-1.5f, -3.0f, -7.3f), listOf(31, 18)),          // 32: Basement North-West Turn (clears cheek wall)
            WaypointNode(33, Vec3(0.0f, 0.0f, -17.4f), listOf(26))                // 33: Backyard Gate Approach
        )

        return BuiltHouseWorld(
            staticVertices = mesh.toFloatArray(),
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
