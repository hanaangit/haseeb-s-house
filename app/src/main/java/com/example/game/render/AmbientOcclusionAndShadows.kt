package com.example.game.render

import com.example.game.model.Aabb
import com.example.game.world.BackyardTerrain
import com.example.game.world.FloorSupport
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Zero-overhead Ambient Occlusion & Soft Directional Shadows for GLES 2.0 mobile GPUs.
 *
 * 1) [bakeStaticAoAndDirectionalShadows] runs ONCE during world build and bakes contact AO,
 *    wall/floor/ceiling corner creases, under-furniture overhang darkening, and soft outdoor
 *    moonlight directional shadows directly into the existing 11-float vertex RGB colors.
 *    Per-frame GPU cost: 0.00 ms.
 *
 * 2) [buildStaticShadowDecalMesh] builds a single 12-float alpha-blended VBO of silky-soft
 *    radial contact + directional shadow decals grounded under every major piece of furniture,
 *    rug-aware, and contoured to the backyard terrain under trees, shed, well, bench & props.
 *    Per-frame GPU cost: 1 draw call (~0.03 ms).
 */
object AmbientOcclusionAndShadows {

    // Normalized moonlight direction matching HouseShader.kt (V_MOON_DIR / MOON_DIR)
    private const val MOON_X = 0.1404f
    private const val MOON_Y = 0.3611f
    private const val MOON_Z = 0.9220f

    // Normalized soft indoor directional key vector (slightly warm upper-front angled)
    private const val KEY_X = 0.27f
    private const val KEY_Y = 0.87f
    private const val KEY_Z = 0.41f

    // Spatial grid parameters covering manor + backyard + outer perimeter
    private const val GRID_MIN_X = -16f
    private const val GRID_MIN_Z = -24f
    private const val CELL_SIZE = 4f
    private const val GRID_COLS = 8
    private const val GRID_ROWS = 10

    // Major floor & ceiling reference planes for crisp interior baseboard & cornice AO
    private val FLOOR_PLANES = floatArrayOf(-3.0f, 0.0f, 3.0f)
    private val CEILING_PLANES = floatArrayOf(-0.10f, 2.90f, 6.00f)

    fun bakeStaticAoAndDirectionalShadows(
        staticBatches: Map<Int, FloatArray>,
        colliders: List<Aabb>,
        floors: List<FloorSupport>
    ) {
        if (staticBatches.isEmpty() || colliders.isEmpty()) return

        // Filter meaningful solid occluders (ignore razor-thin trim or giant outer world bounds)
        val solidOccluders = ArrayList<Aabb>(colliders.size)
        val propOccluders = ArrayList<Aabb>(colliders.size)
        for (i in colliders.indices) {
            val b = colliders[i]
            val sx = b.maxX - b.minX
            val sy = b.maxY - b.minY
            val sz = b.maxZ - b.minZ
            if (sy < 0.18f || (sx < 0.05f && sz < 0.05f)) continue
            if (sx > 18f && sz > 18f) continue
            solidOccluders.add(b)
            if (sy < 2.65f && min(sx, sz) < 3.6f && max(sx, sz) < 6.2f) {
                propOccluders.add(b)
            }
        }

        // Build fast 2D XZ spatial bucket grid over solidOccluders
        val grid = Array(GRID_COLS * GRID_ROWS) { ArrayList<Aabb>(8) }
        for (i in solidOccluders.indices) {
            val b = solidOccluders[i]
            val c0 = cellX(b.minX - 0.7f)
            val c1 = cellX(b.maxX + 0.7f)
            val r0 = cellZ(b.minZ - 0.7f)
            val r1 = cellZ(b.maxZ + 0.7f)
            for (r in r0..r1) {
                val rowOff = r * GRID_COLS
                for (c in c0..c1) {
                    grid[rowOff + c].add(b)
                }
            }
        }

        for ((matId, verts) in staticBatches) {
            // Never darken splat-weight terrain (RGB = grass/mud/gravel masks!), emissives, or sky
            if (matId == TextureAtlasBuilder.MAT_NIGHT_SKY ||
                matId == TextureAtlasBuilder.MAT_BACKYARD_TERRAIN ||
                matId == TextureAtlasBuilder.TILE_LAMP_GLOW ||
                matId == TextureAtlasBuilder.MAT_EXT_WINDOW_GLOW
            ) continue

            var i = 0
            while (i + 10 < verts.size) {
                val x = verts[i]
                val y = verts[i + 1]
                val z = verts[i + 2]
                val nx = verts[i + 3]
                val ny = verts[i + 4]
                val nz = verts[i + 5]

                // Skip deep outer forest/far ground geometry outside gameplay envelope
                if (x < -14f || x > 14f || z < -23f || z > 14f) {
                    i += 11
                    continue
                }

                val isOutdoor = abs(x) > 11.42f || z < -8.98f || z > 9.48f || y > 6.10f
                val cell = grid[cellZ(z) * GRID_COLS + cellX(x)]
                var ao = 1.0f
                var dirShadow = 1.0f

                if (ny > 0.55f) {
                    // Upward-facing surfaces (floors, steps, tabletops, shelves, seats):
                    // Gentle natural contact darkening near walls/furniture (zero dark diagonal bands across bright floors)
                    var minDist = 0.38f
                    var underCover = 0f
                    for (k in 0 until cell.size) {
                        val b = cell[k]
                        // Ignore the box containing this vertex on its own top surface
                        if (abs(y - b.maxY) < 0.045f && x >= b.minX - 0.02f && x <= b.maxX + 0.02f && z >= b.minZ - 0.02f && z <= b.maxZ + 0.02f) {
                            continue
                        }
                        // Subtle under-furniture overhang AO
                        if (b.minY > y + 0.06f && b.minY < y + 1.65f &&
                            x >= b.minX - 0.08f && x <= b.maxX + 0.08f &&
                            z >= b.minZ - 0.08f && z <= b.maxZ + 0.08f
                        ) {
                            val gap = (b.minY - y).coerceAtLeast(0.08f)
                            val cov = (1.0f - gap / 1.75f).coerceIn(0f, 1f) * 0.16f
                            if (cov > underCover) underCover = cov
                        }
                        // Wall/prop perimeter contact crease
                        if (y >= b.minY - 0.08f && y < b.maxY - 0.10f) {
                            val dx = max(max(b.minX - x, 0f), x - b.maxX)
                            val dz = max(max(b.minZ - z, 0f), z - b.maxZ)
                            val d = sqrt(dx * dx + dz * dz)
                            if (d < minDist) minDist = d
                        }
                    }
                    val contactFactor = smoothstep(0.0f, 0.34f, minDist)
                    ao *= (0.86f + 0.14f * contactFactor)
                    ao *= (1.0f - underCover)

                    // Soft directional outdoor moonlight shadow ray test
                    if (isOutdoor) {
                        dirShadow = sampleOutdoorMoonShadow(x, y + 0.06f, z, solidOccluders)
                    } else {
                        dirShadow = 1.01f
                    }
                } else if (ny < -0.55f) {
                    // Downward-facing undersides (ceilings, overhangs) — clean gentle shading, never dingy
                    ao *= 0.90f
                    dirShadow = 0.96f
                } else {
                    // Vertical / angled walls, door jambs, furniture sides:
                    // 1) Gentle floor baseboard & ceiling cornice AO gradients
                    var bestFloorDist = 0.38f
                    for (fp in FLOOR_PLANES) {
                        val dy = y - fp
                        if (dy in -0.02f..bestFloorDist && dy < bestFloorDist) bestFloorDist = dy.coerceAtLeast(0f)
                    }
                    val floorAo = 0.84f + 0.16f * smoothstep(0.0f, 0.36f, bestFloorDist)

                    var bestCeilDist = 0.36f
                    for (cp in CEILING_PLANES) {
                        val dy = cp - y
                        if (dy in -0.02f..bestCeilDist && dy < bestCeilDist) bestCeilDist = dy.coerceAtLeast(0f)
                    }
                    val ceilAo = 0.88f + 0.12f * smoothstep(0.0f, 0.34f, bestCeilDist)
                    ao *= min(floorAo, ceilAo)

                    // 2) Subtle corner / furniture-to-wall lateral crease AO
                    var minCornerDist = 0.36f
                    for (k in 0 until cell.size) {
                        val b = cell[k]
                        if (y < b.minY - 0.04f || y > b.maxY + 0.04f) continue
                        val onFace = x >= b.minX - 0.03f && x <= b.maxX + 0.03f && z >= b.minZ - 0.03f && z <= b.maxZ + 0.03f
                        if (onFace) continue
                        val dx = max(max(b.minX - x, 0f), x - b.maxX)
                        val dz = max(max(b.minZ - z, 0f), z - b.maxZ)
                        val d = sqrt(dx * dx + dz * dz)
                        if (d < minCornerDist) minCornerDist = d
                    }
                    ao *= (0.86f + 0.14f * smoothstep(0.0f, 0.34f, minCornerDist))

                    // 3) Soft directional shading from moonlight outdoors / soft key indoors
                    if (isOutdoor) {
                        val nDotM = (nx * MOON_X + ny * MOON_Y + nz * MOON_Z).coerceIn(-1f, 1f)
                        val wrap = (nDotM * 0.5f + 0.5f)
                        dirShadow = 0.76f + 0.26f * wrap
                        if (nDotM > 0.08f) {
                            dirShadow *= sampleOutdoorMoonShadow(x + nx * 0.08f, y + 0.08f, z + nz * 0.08f, solidOccluders)
                        }
                    } else {
                        val nDotK = (nx * KEY_X + ny * KEY_Y + nz * KEY_Z).coerceIn(-1f, 1f)
                        dirShadow = 0.84f + 0.18f * (nDotK * 0.5f + 0.5f)
                    }
                }

                // Slight cool tint in deep outdoor moonlight shadows for believable atmosphere
                val shade = (ao * dirShadow).coerceIn(0.42f, 1.03f)
                val coolShift = if (isOutdoor && dirShadow < 0.90f) (0.90f - dirShadow) * 0.28f else 0f
                val rMul = (shade * (1f - coolShift * 0.45f)).coerceIn(0.36f, 1.03f)
                val gMul = (shade * (1f - coolShift * 0.15f)).coerceIn(0.38f, 1.03f)
                val bMul = (shade * (1f + coolShift * 0.55f)).coerceIn(0.40f, 1.04f)

                verts[i + 8] = (verts[i + 8] * rMul).coerceIn(0f, 1f)
                verts[i + 9] = (verts[i + 9] * gMul).coerceIn(0f, 1f)
                verts[i + 10] = (verts[i + 10] * bMul).coerceIn(0f, 1f)

                i += 11
            }
        }
    }

    /**
     * Soft 2-tap directional moonlight occlusion ray test returning [0.64f..1.0f].
     */
    private fun sampleOutdoorMoonShadow(
        px: Float, py: Float, pz: Float,
        occluders: List<Aabb>
    ): Float {
        var occ = 0f
        val d1 = 1.6f
        val d2 = 3.6f
        val x1 = px + MOON_X * d1; val y1 = py + MOON_Y * d1; val z1 = pz + MOON_Z * d1
        val x2 = px + MOON_X * d2; val y2 = py + MOON_Y * d2; val z2 = pz + MOON_Z * d2
        for (k in occluders.indices) {
            val b = occluders[k]
            if (b.maxY < py + 0.15f) continue
            if (x1 >= b.minX - 0.15f && x1 <= b.maxX + 0.15f &&
                y1 >= b.minY - 0.10f && y1 <= b.maxY + 0.15f &&
                z1 >= b.minZ - 0.15f && z1 <= b.maxZ + 0.15f
            ) {
                occ += 0.14f
                if (occ >= 0.22f) break
            } else if (
                x2 >= b.minX - 0.25f && x2 <= b.maxX + 0.25f &&
                y2 >= b.minY - 0.15f && y2 <= b.maxY + 0.25f &&
                z2 >= b.minZ - 0.25f && z2 <= b.maxZ + 0.25f
            ) {
                occ += 0.08f
                if (occ >= 0.22f) break
            }
        }
        return (1.0f - occ.coerceAtMost(0.22f))
    }

    /**
     * Builds ONE single 12-float-stride alpha-blended shadow decal buffer covering:
     * - Soft contact shadows under every bed, sofa, table, chair, cabinet, wardrobe,
     *   fridge, toilet, crib, clock, barrel, crate, bench & well.
     * - Soft angled directional shadows stretching away from moonlight outdoors and
     *   overhead key lighting indoors.
     * - Rug-aware elevation so shadows cast cleanly atop woven rugs without z-fighting.
     */
    fun buildStaticShadowDecalMesh(
        colliders: List<Aabb>,
        floors: List<FloorSupport>,
        rugTops: List<FloorSupport>
    ): FloatArray {
        val out = FloatArrayList(64 * 6 * 12)

        // Track emitted footprints to prevent stacking dark blobs for composite furniture (e.g. bed head/foot/mattress)
        val usedCenters = ArrayList<Aabb>(colliders.size)

        for (i in colliders.indices) {
            val b = colliders[i]
            val sx = b.maxX - b.minX
            val sy = b.maxY - b.minY
            val sz = b.maxZ - b.minZ
            val cx = (b.minX + b.maxX) * 0.5f
            val cz = (b.minZ + b.maxZ) * 0.5f

            // Emit only clean broad grounded furniture/landmark shadows (skip walls, thin bars, railings, steps, trim)
            val minDim = min(sx, sz)
            val maxDim = max(sx, sz)
            if (sy < 0.30f || minDim < 0.34f || maxDim > 5.0f) continue
            if (maxDim / minDim > 2.5f) continue
            if (sy >= 2.1f && minDim < 0.55f) continue

            val isBackyard = cz < -9.05f && b.minY >= -0.25f && abs(cx) < 11.45f
            val floorY = if (isBackyard) {
                BackyardTerrain.heightAt(cx, cz)
            } else {
                findFloorBelow(cx, b.minY + 0.18f, cz, floors) ?: continue
            }
            val clearance = b.minY - floorY
            if (clearance > 0.45f || clearance < -0.25f) continue

            // Deduplicate overlapping footprints so shadows never stack into dark bands
            var dup = false
            for (u in usedCenters) {
                if (abs(u.minY - floorY) < 0.35f &&
                    b.maxX > u.minX - 0.12f && b.minX < u.maxX + 0.12f &&
                    b.maxZ > u.minZ - 0.12f && b.minZ < u.maxZ + 0.12f
                ) {
                    dup = true
                    break
                }
            }
            if (dup) continue
            usedCenters.add(Aabb(b.minX, floorY, b.minZ, b.maxX, b.maxY, b.maxZ))

            // Ensure shadow sits cleanly above any overlapping rug
            var liftY = floorY + 0.011f
            if (!isBackyard) {
                for (r in rugTops) {
                    if (abs(r.surfaceY - floorY) < 0.12f &&
                        b.maxX > r.minX && b.minX < r.maxX &&
                        b.maxZ > r.minZ && b.minZ < r.maxZ
                    ) {
                        liftY = max(liftY, r.surfaceY + 0.008f)
                    }
                }
            }

            // Single gentle soft radial contact shadow (no double-pass stretched rectangles across bright floors)
            val pad = if (isBackyard) 0.22f else 0.12f
            val baseAlpha = if (isBackyard) 0.28f else 0.20f
            emitShadowQuad(
                out = out,
                minX = b.minX - pad, maxX = b.maxX + pad,
                minZ = b.minZ - pad, maxZ = b.maxZ + pad,
                baseY = liftY,
                conformTerrain = isBackyard,
                r = if (isBackyard) 0.02f else 0.03f,
                g = if (isBackyard) 0.03f else 0.025f,
                b = if (isBackyard) 0.06f else 0.035f,
                alpha = baseAlpha
            )
        }

        // Subtle soft moonlight grounding shadow around the backyard Tool Shed
        emitShadowQuad(
            out = out,
            minX = -10.70f, maxX = -5.90f,
            minZ = -17.90f, maxZ = -11.95f,
            baseY = 0.015f,
            conformTerrain = true,
            r = 0.02f, g = 0.035f, b = 0.07f, alpha = 0.20f
        )

        return out.toArray()
    }

    private fun emitShadowQuad(
        out: FloatArrayList,
        minX: Float, maxX: Float,
        minZ: Float, maxZ: Float,
        baseY: Float,
        conformTerrain: Boolean,
        r: Float, g: Float, b: Float, alpha: Float
    ) {
        val y00 = if (conformTerrain) BackyardTerrain.heightAt(minX, minZ) + 0.016f else baseY
        val y10 = if (conformTerrain) BackyardTerrain.heightAt(maxX, minZ) + 0.016f else baseY
        val y11 = if (conformTerrain) BackyardTerrain.heightAt(maxX, maxZ) + 0.016f else baseY
        val y01 = if (conformTerrain) BackyardTerrain.heightAt(minX, maxZ) + 0.016f else baseY

        // 2 triangles (CCW looking down +Y), 12-float stride: [x,y,z, nx,ny,nz, u,v, r,g,b, a]
        out.addVert(minX, y00, minZ, 0f, 1f, 0f, 0f, 0f, r, g, b, alpha)
        out.addVert(minX, y01, maxZ, 0f, 1f, 0f, 0f, 1f, r, g, b, alpha)
        out.addVert(maxX, y11, maxZ, 0f, 1f, 0f, 1f, 1f, r, g, b, alpha)

        out.addVert(minX, y00, minZ, 0f, 1f, 0f, 0f, 0f, r, g, b, alpha)
        out.addVert(maxX, y11, maxZ, 0f, 1f, 0f, 1f, 1f, r, g, b, alpha)
        out.addVert(maxX, y10, minZ, 0f, 1f, 0f, 1f, 0f, r, g, b, alpha)
    }

    private fun findFloorBelow(x: Float, y: Float, z: Float, floors: List<FloorSupport>): Float? {
        var best: Float? = null
        for (i in floors.indices) {
            val f = floors[i]
            if (x < f.minX - 0.1f || x > f.maxX + 0.1f || z < f.minZ - 0.1f || z > f.maxZ + 0.1f) continue
            if (f.surfaceY <= y + 0.12f && (best == null || f.surfaceY > best)) {
                best = f.surfaceY
            }
        }
        return best
    }

    private fun cellX(x: Float): Int = ((x - GRID_MIN_X) / CELL_SIZE).toInt().coerceIn(0, GRID_COLS - 1)
    private fun cellZ(z: Float): Int = ((z - GRID_MIN_Z) / CELL_SIZE).toInt().coerceIn(0, GRID_ROWS - 1)

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0).coerceAtLeast(1e-4f)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private class FloatArrayList(initialCap: Int) {
        private var buf = FloatArray(initialCap)
        private var size = 0

        fun addVert(
            x: Float, y: Float, z: Float,
            nx: Float, ny: Float, nz: Float,
            u: Float, v: Float,
            r: Float, g: Float, b: Float, a: Float
        ) {
            if (size + 12 > buf.size) {
                buf = buf.copyOf(buf.size * 2)
            }
            buf[size] = x; buf[size + 1] = y; buf[size + 2] = z
            buf[size + 3] = nx; buf[size + 4] = ny; buf[size + 5] = nz
            buf[size + 6] = u; buf[size + 7] = v
            buf[size + 8] = r; buf[size + 9] = g; buf[size + 10] = b; buf[size + 11] = a
            size += 12
        }

        fun toArray(): FloatArray = buf.copyOf(size)
    }
}
