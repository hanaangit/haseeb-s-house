package com.example.game.world

import com.example.game.render.LowPolyMeshBuilder
import com.example.game.render.MultiMaterialMeshBuilder
import com.example.game.render.TextureAtlasBuilder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Procedural organic backyard terrain, feathered gravel/mud/grass transitions ("melted" with
 * undulating height), and 3D military concertina razor wire atop the backyard brick perimeter walls.
 */
object BackyardTerrain {

    const val BACKYARD_MIN_X = -11.6f
    const val BACKYARD_MAX_X = 11.6f
    const val BACKYARD_MIN_Z = -18.6f
    const val BACKYARD_MAX_Z = -9.0f

    private const val SHED_MIN_X = -10.55f
    private const val SHED_MAX_X = -6.05f
    private const val SHED_MIN_Z = -17.55f
    private const val SHED_MAX_Z = -13.25f

    private val treeLocations = listOf(
        -3.6f to -16.4f,
        9.2f to -12.4f,
        -9.6f to -11.1f
    )

    fun isInsideBackyardWalkArea(x: Float, z: Float): Boolean =
        x in BACKYARD_MIN_X..BACKYARD_MAX_X && z in BACKYARD_MIN_Z..BACKYARD_MAX_Z

    fun isInsideShed(x: Float, z: Float): Boolean =
        x in (SHED_MIN_X + 0.1f)..(SHED_MAX_X - 0.1f) && z in (SHED_MIN_Z + 0.1f)..(SHED_MAX_Z - 0.1f)

    /**
     * Signed-like organic distance to the gravel garden path network (main spine + shed & well spurs),
     * modulated by gentle low-frequency noise so borders meander naturally rather than cutting straight.
     */
    private fun gravelSignedOffset(x: Float, z: Float): Float {
        val organicNoise = sin(x * 1.45f + z * 0.85f) * 0.20f +
            cos(x * 2.65f - z * 1.95f) * 0.09f

        // 1. Main path from Back Manor Door (0, -9.0) to Backyard Gate (0, -18.5)
        val mainHalfW = when {
            z > -11.4f -> 1.48f
            z < -16.8f -> 1.32f
            else -> 1.18f
        }
        val dMain = abs(x) - mainHalfW + (if (z > -9.2f || z < -18.2f) 0f else organicNoise)

        // 2. West spur to Tool Shed door (-6.2, -15.2)
        val shedClampedX = x.coerceIn(-6.25f, 0.0f)
        val shedDist = dist2D(x, z, shedClampedX, -15.15f) - 0.82f + organicNoise * 0.85f

        // 3. East spur to Wishing Well (4.5, -14.5)
        val wellClampedX = x.coerceIn(0.0f, 4.45f)
        val wellDist = dist2D(x, z, wellClampedX, -14.55f) - 0.72f + organicNoise * 0.85f

        return minOf(dMain, shedDist, wellDist)
    }

    /**
     * 0..1 weight flattening terrain cleanly under architectural foundations (Door sill, Gate, Shed, Well, Bench).
     */
    private fun foundationFlattenFactor(x: Float, z: Float): Float {
        // Back manor door apron & step
        val dDoor = smoothstep(0.0f, 0.75f, maxOf(abs(x) - 1.45f, (-9.0f - z) - 0.55f).coerceAtLeast(0f))
        // Backyard gate apron
        val dGate = smoothstep(0.0f, 0.75f, maxOf(abs(x) - 1.50f, (z + 18.5f) - 0.65f).coerceAtLeast(0f))
        // Tool shed footprint + entrance threshold
        val dxShed = when {
            x < SHED_MIN_X -> SHED_MIN_X - x
            x > SHED_MAX_X -> x - SHED_MAX_X
            else -> 0f
        }
        val dzShed = when {
            z < SHED_MIN_Z -> SHED_MIN_Z - z
            z > SHED_MAX_Z -> z - SHED_MAX_Z
            else -> 0f
        }
        val dShed = smoothstep(0.0f, 0.65f, sqrt(dxShed * dxShed + dzShed * dzShed))
        // Wishing well stone plinth
        val dWell = smoothstep(0.95f, 1.55f, dist2D(x, z, 5.5f, -14.5f))
        // Wooden bench footprint
        val dxBench = maxOf(1.05f - x, x - 2.95f, 0f)
        val dzBench = maxOf(-17.40f - z, z + 16.50f, 0f)
        val dBench = smoothstep(0.0f, 0.55f, sqrt(dxBench * dxBench + dzBench * dzBench))

        return dDoor * dGate * dShed * dWell * dBench
    }

    /**
     * Smooth contoured elevation of the backyard ground surface in meters.
     * Gravel paths form a slightly compacted crown, bordered by a shallow damp mud dip that
     * rises gently into rolling grassy mounds and tree-root collars.
     */
    fun heightAt(x: Float, z: Float): Float {
        if (!isInsideBackyardWalkArea(x, z)) return 0f
        val flatten = foundationFlattenFactor(x, z)
        if (flatten <= 0.001f) return 0f

        val gOff = gravelSignedOffset(x, z)
        // Smooth elevation curve: +0.022m crowned gravel -> -0.012m soil transition dip -> +0.036m lawn
        val gravelToGrass = smoothstep(-0.32f, 0.55f, gOff)
        val vergeDip = -0.022f * exp(-((gOff - 0.08f) * (gOff - 0.08f)) / 0.10f)

        val undulation = (sin(x * 0.42f + 0.6f) * cos(z * 0.48f - 0.4f) * 0.034f +
            sin(x * 0.95f - z * 0.72f) * 0.014f + 0.034f) * gravelToGrass

        var treeMounds = 0f
        for ((tx, tz) in treeLocations) {
            val d = dist2D(x, z, tx, tz)
            if (d < 2.2f) {
                treeMounds += 0.075f * exp(-(d * d) / 1.15f)
            }
        }

        // Gentle damp embankment rise near perimeter brick walls (away from gate)
        val wallDistX = minOf(abs(x - (-11.35f)), abs(11.35f - x))
        val wallDistZ = abs(z - (-18.35f))
        val wallDist = minOf(wallDistX, wallDistZ)
        val bank = if (wallDist < 1.3f && abs(x) > 1.75f) {
            0.045f * (1f - smoothstep(0.0f, 1.3f, wallDist))
        } else 0f

        val raw = 0.020f * (1f - gravelToGrass) + vergeDip + undulation + treeMounds + bank
        return (raw * flatten).coerceIn(-0.025f, 0.145f)
    }

    private fun normalAt(x: Float, z: Float): Triple<Float, Float, Float> {
        val eps = 0.18f
        val hL = heightAt(x - eps, z)
        val hR = heightAt(x + eps, z)
        val hD = heightAt(x, z - eps)
        val hU = heightAt(x, z + eps)
        val nx = hL - hR
        val ny = 2f * eps
        val nz = hD - hU
        val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-4f)
        return Triple(nx / len, ny / len, nz / len)
    }

    /**
     * Returns (gravelAlpha, mudAlpha, grassShade) at world (x, z) so gravel, damp earth,
     * and backyard grass melt organically into each other without any hard seam.
     */
    private fun surfaceWeights(x: Float, z: Float): Triple<Float, Float, Float> {
        val gOff = gravelSignedOffset(x, z)
        val gravelAlpha = (1f - smoothstep(-0.34f, 0.30f, gOff)).coerceIn(0f, 1f)

        // Damp soil belt along the gravel-to-grass border + around tree roots + around well + along walls
        val borderMud = exp(-((gOff - 0.16f) * (gOff - 0.16f)) / 0.18f) * 0.92f
        val dWell = dist2D(x, z, 5.5f, -14.5f)
        val wellMud = (1f - smoothstep(0.95f, 2.05f, dWell)) * 0.88f

        var treeMud = 0f
        for ((tx, tz) in treeLocations) {
            val d = dist2D(x, z, tx, tz)
            treeMud = maxOf(treeMud, (1f - smoothstep(0.35f, 1.85f, d)) * 0.85f)
        }

        val wallDist = minOf(abs(x + 11.35f), abs(11.35f - x), abs(z + 18.35f))
        val wallMud = (1f - smoothstep(0.05f, 0.95f, wallDist)) * 0.78f

        val shedFloorMud = if (x in (SHED_MIN_X + 0.15f)..(SHED_MAX_X - 0.15f) &&
            z in (SHED_MIN_Z + 0.15f)..(SHED_MAX_Z - 0.15f)
        ) 0.95f else 0f

        val mudAlpha = maxOf(borderMud, wellMud, treeMud, wallMud, shedFloorMud).coerceIn(0f, 0.96f)
        val patchNoise = 0.90f + 0.10f * sin(x * 0.85f + z * 0.65f)
        return Triple(gravelAlpha, mudAlpha, patchNoise)
    }

    /**
     * Emits the contoured backyard earth mesh, feathered gravel/mud/grass alpha layers,
     * scattered pebbles & grass tufts, AND military concertina razor wire along wall tops.
     */
    fun emitBackyardTerrain(mesh: MultiMaterialMeshBuilder, colliders: MutableList<com.example.game.model.Aabb>) {
        // 1. Structural solid ground collision slab underneath contoured terrain
        colliders.add(com.example.game.model.Aabb(-11.6f, -0.24f, -18.6f, 11.6f, 0.0f, -9.0f))

        // Exterior walkway beyond Backyard Gate (Z: -22.2..-18.6) rendered smoothly in gravel
        mesh.addBox(-2.4f, -0.24f, -22.2f, 2.4f, 0.0f, -18.58f, 0.92f, 0.90f, 0.88f, TextureAtlasBuilder.MAT_GRAVEL_PATH)

        // Subdivided backyard terrain grid (0.42m resolution -> zero hard lines!)
        val stepX = 0.42f
        val stepZ = 0.40f
        val cols = ((BACKYARD_MAX_X - BACKYARD_MIN_X) / stepX).toInt()
        val rows = ((BACKYARD_MAX_Z - BACKYARD_MIN_Z) / stepZ).toInt()
        val dx = (BACKYARD_MAX_X - BACKYARD_MIN_X) / cols
        val dz = (BACKYARD_MAX_Z - BACKYARD_MIN_Z) / rows

        val grassBuilder = mesh.bucket(TextureAtlasBuilder.TILE_FOLIAGE)
        val mudBlend = mesh.blendBucket(TextureAtlasBuilder.MAT_MUD_SOIL)
        val gravelBlend = mesh.blendBucket(TextureAtlasBuilder.MAT_GRAVEL_PATH)

        val grassInv = 1f / mesh.defaultTileScaleMeters(TextureAtlasBuilder.TILE_FOLIAGE)
        val mudInv = 1f / mesh.defaultTileScaleMeters(TextureAtlasBuilder.MAT_MUD_SOIL)
        val gravelInv = 1f / mesh.defaultTileScaleMeters(TextureAtlasBuilder.MAT_GRAVEL_PATH)

        val gridX = FloatArray((rows + 1) * (cols + 1))
        val gridY = FloatArray((rows + 1) * (cols + 1))
        val gridZ = FloatArray((rows + 1) * (cols + 1))
        val gridNx = FloatArray((rows + 1) * (cols + 1))
        val gridNy = FloatArray((rows + 1) * (cols + 1))
        val gridNz = FloatArray((rows + 1) * (cols + 1))
        val gridGravelA = FloatArray((rows + 1) * (cols + 1))
        val gridMudA = FloatArray((rows + 1) * (cols + 1))
        val gridShade = FloatArray((rows + 1) * (cols + 1))

        val stride = cols + 1
        for (r in 0..rows) {
            val vz = BACKYARD_MIN_Z + r * dz
            for (c in 0..cols) {
                val vx = BACKYARD_MIN_X + c * dx
                val idx = r * stride + c
                gridX[idx] = vx
                gridY[idx] = heightAt(vx, vz)
                gridZ[idx] = vz
                val n = normalAt(vx, vz)
                gridNx[idx] = n.first
                gridNy[idx] = n.second
                gridNz[idx] = n.third
                val w = surfaceWeights(vx, vz)
                gridGravelA[idx] = w.first
                gridMudA[idx] = w.second
                gridShade[idx] = w.third
            }
        }

        for (r in 0 until rows) {
            for (c in 0 until cols) {
                // CCW winding for +Y upward normal: (x0,z1), (x1,z1), (x1,z0), (x0,z0)
                val i0 = (r + 1) * stride + c
                val i1 = (r + 1) * stride + (c + 1)
                val i2 = r * stride + (c + 1)
                val i3 = r * stride + c

                // Base grass tint subtly warms/darkens near damp soil & shade
                fun grassTint(idx: Int): Triple<Float, Float, Float> {
                    val damp = gridMudA[idx] * 0.20f
                    val s = gridShade[idx]
                    val cr = (0.48f * s * (1f - damp * 0.35f)).coerceIn(0.24f, 0.72f)
                    val cg = (0.58f * s * (1f - damp * 0.45f)).coerceIn(0.28f, 0.78f)
                    val cb = (0.44f * s * (1f - damp * 0.45f)).coerceIn(0.22f, 0.68f)
                    return Triple(cr, cg, cb)
                }

                val c0 = grassTint(i0); val c1 = grassTint(i1); val c2 = grassTint(i2); val c3 = grassTint(i3)
                grassBuilder.addQuadWithNormals(
                    gridX[i0], gridY[i0], gridZ[i0], gridNx[i0], gridNy[i0], gridNz[i0], gridX[i0] * grassInv, gridZ[i0] * grassInv, c0.first, c0.second, c0.third,
                    gridX[i1], gridY[i1], gridZ[i1], gridNx[i1], gridNy[i1], gridNz[i1], gridX[i1] * grassInv, gridZ[i1] * grassInv, c1.first, c1.second, c1.third,
                    gridX[i2], gridY[i2], gridZ[i2], gridNx[i2], gridNy[i2], gridNz[i2], gridX[i2] * grassInv, gridZ[i2] * grassInv, c2.first, c2.second, c2.third,
                    gridX[i3], gridY[i3], gridZ[i3], gridNx[i3], gridNy[i3], gridNz[i3], gridX[i3] * grassInv, gridZ[i3] * grassInv, c3.first, c3.second, c3.third
                )

                val maxMud = maxOf(gridMudA[i0], gridMudA[i1], gridMudA[i2], gridMudA[i3])
                if (maxMud > 0.015f) {
                    val yOff = 0.002f
                    mudBlend.addQuad(
                        gridX[i0], gridY[i0] + yOff, gridZ[i0], gridNx[i0], gridNy[i0], gridNz[i0], gridX[i0] * mudInv, gridZ[i0] * mudInv, 0.76f, 0.68f, 0.60f, gridMudA[i0],
                        gridX[i1], gridY[i1] + yOff, gridZ[i1], gridNx[i1], gridNy[i1], gridNz[i1], gridX[i1] * mudInv, gridZ[i1] * mudInv, 0.76f, 0.68f, 0.60f, gridMudA[i1],
                        gridX[i2], gridY[i2] + yOff, gridZ[i2], gridNx[i2], gridNy[i2], gridNz[i2], gridX[i2] * mudInv, gridZ[i2] * mudInv, 0.76f, 0.68f, 0.60f, gridMudA[i2],
                        gridX[i3], gridY[i3] + yOff, gridZ[i3], gridNx[i3], gridNy[i3], gridNz[i3], gridX[i3] * mudInv, gridZ[i3] * mudInv, 0.76f, 0.68f, 0.60f, gridMudA[i3]
                    )
                }

                val maxGravel = maxOf(gridGravelA[i0], gridGravelA[i1], gridGravelA[i2], gridGravelA[i3])
                if (maxGravel > 0.015f) {
                    val yOff = 0.004f
                    gravelBlend.addQuad(
                        gridX[i0], gridY[i0] + yOff, gridZ[i0], gridNx[i0], gridNy[i0], gridNz[i0], gridX[i0] * gravelInv, gridZ[i0] * gravelInv, 0.88f, 0.86f, 0.84f, gridGravelA[i0],
                        gridX[i1], gridY[i1] + yOff, gridZ[i1], gridNx[i1], gridNy[i1], gridNz[i1], gridX[i1] * gravelInv, gridZ[i1] * gravelInv, 0.88f, 0.86f, 0.84f, gridGravelA[i1],
                        gridX[i2], gridY[i2] + yOff, gridZ[i2], gridNx[i2], gridNy[i2], gridNz[i2], gridX[i2] * gravelInv, gridZ[i2] * gravelInv, 0.88f, 0.86f, 0.84f, gridGravelA[i2],
                        gridX[i3], gridY[i3] + yOff, gridZ[i3], gridNx[i3], gridNy[i3], gridNz[i3], gridX[i3] * gravelInv, gridZ[i3] * gravelInv, 0.88f, 0.86f, 0.84f, gridGravelA[i3]
                    )
                }
            }
        }

        // Organic scattered stepping pebbles & grass clumps along the melted borders
        emitScatterDetails(mesh)

        // Military concertina / barbed razor wire mounted cleanly atop West, East, and North walls
        emitBackyardRazorWire(mesh)
    }

    private fun emitScatterDetails(mesh: MultiMaterialMeshBuilder) {
        val stoneBuilder = mesh.bucket(TextureAtlasBuilder.TILE_BASEMENT_STONE)
        val grassTuft = mesh.bucket(TextureAtlasBuilder.TILE_FOLIAGE)

        // Deterministic organic scatter of river pebbles near the gravel-to-mud fringe
        for (i in 0 until 44) {
            val t = i * 1.618034f
            val px = ((sin(t * 7.3f) * 0.5f + 0.5f) * 16.0f - 8.0f)
            val pz = -17.8f + (cos(t * 4.9f) * 0.5f + 0.5f) * 8.1f
            if (isInsideShed(px, pz) || dist2D(px, pz, 5.5f, -14.5f) < 1.1f) continue
            val gOff = gravelSignedOffset(px, pz)
            if (gOff in -0.25f..0.48f) {
                val py = heightAt(px, pz) - 0.005f
                val rad = 0.032f + (i % 4) * 0.011f
                stoneBuilder.addRoundedDome(
                    px, py, pz,
                    rad * 1.2f, rad * 0.55f, rad,
                    rings = 2, segments = 6,
                    r = 0.62f + (i % 3) * 0.06f, g = 0.60f + (i % 3) * 0.05f, b = 0.58f,
                    tileIndex = TextureAtlasBuilder.TILE_BASEMENT_STONE
                )
            }
        }

        // Soft grass tufts sprouting along the mud-to-grass fringe & wall corners
        for (i in 0 until 60) {
            val t = i * 2.17f + 0.4f
            val gx = sin(t * 5.7f) * 10.8f
            val gz = -18.0f + (cos(t * 3.1f) * 0.5f + 0.5f) * 8.4f
            if (isInsideShed(gx, gz) || dist2D(gx, gz, 5.5f, -14.5f) < 1.1f) continue
            val gOff = gravelSignedOffset(gx, gz)
            if (gOff > 0.14f) {
                val gy = heightAt(gx, gz) - 0.01f
                val bladeH = 0.11f + (i % 3) * 0.035f
                val angle = (i * 0.72f)
                val dx = cos(angle) * 0.06f
                val dz = sin(angle) * 0.06f
                grassTuft.addRibbonSegment(
                    gx, gy, gz,
                    gx + dx * 0.4f, gy + bladeH, gz + dz * 0.4f,
                    halfWidth = 0.035f, offX = -dz, offY = 0f, offZ = dx,
                    r = 0.34f, g = 0.46f, b = 0.30f,
                    tileIndex = TextureAtlasBuilder.TILE_FOLIAGE
                )
                grassTuft.addRibbonSegment(
                    gx, gy, gz,
                    gx - dx * 0.4f, gy + bladeH * 0.85f, gz - dz * 0.4f,
                    halfWidth = 0.032f, offX = dz, offY = 0f, offZ = -dx,
                    r = 0.40f, g = 0.52f, b = 0.34f,
                    tileIndex = TextureAtlasBuilder.TILE_FOLIAGE
                )
            }
        }
    }

    /**
     * Mounts weathered stone coping, galvanized angled steel Y-outrigger posts, longitudinal
     * tension wires, and coiled 3D concertina razor wire blades with sharp barbs along the
     * tops of the West (x=-11.5), East (x=+11.5), and North (z=-18.5) brick backyard walls.
     */
    private fun emitBackyardRazorWire(mesh: MultiMaterialMeshBuilder) {
        val wallTopY = 2.45f
        val stoneMat = TextureAtlasBuilder.TILE_BASEMENT_STONE
        val metalMat = TextureAtlasBuilder.TILE_METAL

        // Weathered coping caps along wall tops so brick tops look finished
        mesh.addChamferedBox(-11.70f, wallTopY - 0.01f, -18.40f, -11.30f, wallTopY + 0.08f, -9.12f, 0.02f, 0.68f, 0.66f, 0.64f, stoneMat)
        mesh.addChamferedBox(11.30f, wallTopY - 0.01f, -18.40f, 11.70f, wallTopY + 0.08f, -9.12f, 0.02f, 0.68f, 0.66f, 0.64f, stoneMat)
        mesh.addChamferedBox(-11.70f, wallTopY - 0.01f, -18.70f, -1.28f, wallTopY + 0.08f, -18.30f, 0.02f, 0.68f, 0.66f, 0.64f, stoneMat)
        mesh.addChamferedBox(1.28f, wallTopY - 0.01f, -18.70f, 11.70f, wallTopY + 0.08f, -18.30f, 0.02f, 0.68f, 0.66f, 0.64f, stoneMat)

        val metalBuilder = mesh.bucket(metalMat)
        val wireBaseY = wallTopY + 0.07f

        // Helper emitting a complete razor-wire span along either Z (alongX = false) or X (alongX = true)
        fun emitWireSpan(
            alongX: Boolean,
            fixedCoord: Float,
            startCoord: Float,
            endCoord: Float,
            inwardSign: Float // points inward into yard (+1 for West/North, -1 for East)
        ) {
            val len = endCoord - startCoord
            if (len <= 0.4f) return
            val postCount = maxOf(2, (len / 2.25f).toInt() + 1)

            // Galvanized steel angled Y-outrigger support posts
            for (p in 0 until postCount) {
                val c = startCoord + (endCoord - startCoord) * (p.toFloat() / (postCount - 1).coerceAtLeast(1))
                val px = if (alongX) c else fixedCoord
                val pz = if (alongX) fixedCoord else c

                // Base plate + vertical stanchion
                metalBuilder.addBox(px - 0.055f, wireBaseY, pz - 0.055f, px + 0.055f, wireBaseY + 0.025f, pz + 0.055f, 0.48f, 0.50f, 0.54f)
                metalBuilder.addBox(px - 0.024f, wireBaseY + 0.02f, pz - 0.024f, px + 0.024f, wireBaseY + 0.34f, pz + 0.024f, 0.55f, 0.58f, 0.62f)
                // Inward 45-degree angled outrigger arm (military fence overhang)
                if (alongX) {
                    metalBuilder.addOrientedBox(
                        px, wireBaseY + 0.42f, pz + inwardSign * 0.13f,
                        hx = 0.022f, hy = 0.18f, hz = 0.022f,
                        pitchDeg = inwardSign * 38f, r = 0.58f, g = 0.61f, b = 0.65f
                    )
                } else {
                    metalBuilder.addOrientedBox(
                        px + inwardSign * 0.13f, wireBaseY + 0.42f, pz,
                        hx = 0.022f, hy = 0.18f, hz = 0.022f,
                        rollDeg = -inwardSign * 38f, r = 0.58f, g = 0.61f, b = 0.65f
                    )
                }
            }

            // 3 taut longitudinal galvanized tension strands
            val strandOffsets = listOf(
                0.24f to 0.0f,
                0.40f to 0.12f * inwardSign,
                0.52f to 0.22f * inwardSign
            )
            for ((dy, dIn) in strandOffsets) {
                if (alongX) {
                    metalBuilder.addBox(
                        startCoord, wireBaseY + dy - 0.009f, fixedCoord + dIn - 0.009f,
                        endCoord, wireBaseY + dy + 0.009f, fixedCoord + dIn + 0.009f,
                        0.66f, 0.69f, 0.73f
                    )
                } else {
                    metalBuilder.addBox(
                        fixedCoord + dIn - 0.009f, wireBaseY + dy - 0.009f, startCoord,
                        fixedCoord + dIn + 0.009f, wireBaseY + dy + 0.009f, endCoord,
                        0.66f, 0.69f, 0.73f
                    )
                }
            }

            // Continuous helical concertina razor coils with radial metallic barbs
            val coilPitch = 0.36f
            val totalLoops = len / coilPitch
            val stepsPerLoop = 10
            val totalSteps = maxOf(12, (totalLoops * stepsPerLoop).toInt())
            val coilRadiusY = 0.22f
            val coilRadiusIn = 0.20f
            val coilCenterY = wireBaseY + 0.31f
            val coilCenterIn = fixedCoord + inwardSign * 0.09f

            var prevX = 0f; var prevY = 0f; var prevZ = 0f
            for (s in 0..totalSteps) {
                val frac = s.toFloat() / totalSteps
                val axisPos = startCoord + len * frac
                val theta = (frac * totalLoops * 2.0 * PI).toFloat()
                val offIn = cos(theta) * coilRadiusIn
                val offY = sin(theta) * coilRadiusY

                val cx = if (alongX) axisPos else coilCenterIn + offIn
                val cy = coilCenterY + offY
                val cz = if (alongX) coilCenterIn + offIn else axisPos

                if (s > 0) {
                    metalBuilder.addRibbonSegment(
                        prevX, prevY, prevZ,
                        cx, cy, cz,
                        halfWidth = 0.017f,
                        offX = if (alongX) 0f else cos(theta + 0.4f),
                        offY = sin(theta + 0.4f),
                        offZ = if (alongX) cos(theta + 0.4f) else 0f,
                        r = 0.76f, g = 0.79f, b = 0.84f
                    )
                    // Razor barbs every 3rd segment sticking sharply outward
                    if (s % 3 == 0) {
                        val bOutX = if (alongX) 0.0f else cos(theta) * 0.055f
                        val bOutY = sin(theta) * 0.055f
                        val bOutZ = if (alongX) cos(theta) * 0.055f else 0.0f
                        metalBuilder.addPyramidTooth(
                            bx = cx, by = cy, bz = cz,
                            halfW = 0.012f, halfD = 0.012f,
                            tipX = cx + bOutX, tipY = cy + bOutY, tipZ = cz + bOutZ,
                            r = 0.86f, g = 0.89f, b = 0.94f
                        )
                    }
                }
                prevX = cx; prevY = cy; prevZ = cz
            }
        }

        // West brick wall (x = -11.50, z = -18.25..-9.30, leans inward +X)
        emitWireSpan(alongX = false, fixedCoord = -11.50f, startCoord = -18.25f, endCoord = -9.30f, inwardSign = +1f)
        // East brick wall (x = +11.50, z = -18.25..-9.30, leans inward -X)
        emitWireSpan(alongX = false, fixedCoord = 11.50f, startCoord = -18.25f, endCoord = -9.30f, inwardSign = -1f)
        // North-West brick wall (z = -18.50, x = -11.30..-1.36, leans inward +Z)
        emitWireSpan(alongX = true, fixedCoord = -18.50f, startCoord = -11.30f, endCoord = -1.36f, inwardSign = +1f)
        // North-East brick wall (z = -18.50, x = 1.36..11.30, leans inward +Z)
        emitWireSpan(alongX = true, fixedCoord = -18.50f, startCoord = 1.36f, endCoord = 11.30f, inwardSign = +1f)
    }

    private fun dist2D(x1: Float, z1: Float, x2: Float, z2: Float): Float {
        val dx = x1 - x2
        val dz = z1 - z2
        return sqrt(dx * dx + dz * dz)
    }

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0).coerceAtLeast(1e-4f)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}
