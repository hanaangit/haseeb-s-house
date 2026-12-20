package com.example.game.render

import com.example.game.model.Aabb
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Builds outward-CCW UV-textured low-poly triangle vertex arrays:
 * Stride = 11 floats per vertex: [x, y, z, nx, ny, nz, u, v, r, g, b]
 * Supports both legacy 4x4 atlas UVs (for MenuHaseebView) and standalone [0..1]/world-repeat UVs.
 */
class LowPolyMeshBuilder(
    private val fullTextureUvMode: Boolean = false
) {
    private val data = ArrayList<Float>(16384)

    val vertexCount: Int get() = data.size / FLOATS_PER_VERTEX

    internal fun rawData(): ArrayList<Float> = data

    fun toFloatArray(): FloatArray = data.toFloatArray()

    fun addVertex(
        x: Float, y: Float, z: Float,
        nx: Float, ny: Float, nz: Float,
        u: Float, v: Float,
        r: Float, g: Float, b: Float
    ) {
        data.add(x); data.add(y); data.add(z)
        data.add(nx); data.add(ny); data.add(nz)
        data.add(u); data.add(v)
        data.add(r); data.add(g); data.add(b)
    }

    fun addTri(
        x1: Float, y1: Float, z1: Float, u1: Float, v1: Float,
        x2: Float, y2: Float, z2: Float, u2: Float, v2: Float,
        x3: Float, y3: Float, z3: Float, u3: Float, v3: Float,
        nx: Float, ny: Float, nz: Float,
        r: Float, g: Float, b: Float
    ) {
        addVertex(x1, y1, z1, nx, ny, nz, u1, v1, r, g, b)
        addVertex(x2, y2, z2, nx, ny, nz, u2, v2, r, g, b)
        addVertex(x3, y3, z3, nx, ny, nz, u3, v3, r, g, b)
    }

    fun addQuad(
        x1: Float, y1: Float, z1: Float, u1: Float, v1: Float,
        x2: Float, y2: Float, z2: Float, u2: Float, v2: Float,
        x3: Float, y3: Float, z3: Float, u3: Float, v3: Float,
        x4: Float, y4: Float, z4: Float, u4: Float, v4: Float,
        nx: Float, ny: Float, nz: Float,
        r: Float, g: Float, b: Float
    ) {
        addTri(x1, y1, z1, u1, v1, x2, y2, z2, u2, v2, x3, y3, z3, u3, v3, nx, ny, nz, r, g, b)
        addTri(x1, y1, z1, u1, v1, x3, y3, z3, u3, v3, x4, y4, z4, u4, v4, nx, ny, nz, r, g, b)
    }

    fun addQuadWithNormals(
        x1: Float, y1: Float, z1: Float, nx1: Float, ny1: Float, nz1: Float, u1: Float, v1: Float, r1: Float, g1: Float, b1: Float,
        x2: Float, y2: Float, z2: Float, nx2: Float, ny2: Float, nz2: Float, u2: Float, v2: Float, r2: Float, g2: Float, b2: Float,
        x3: Float, y3: Float, z3: Float, nx3: Float, ny3: Float, nz3: Float, u3: Float, v3: Float, r3: Float, g3: Float, b3: Float,
        x4: Float, y4: Float, z4: Float, nx4: Float, ny4: Float, nz4: Float, u4: Float, v4: Float, r4: Float, g4: Float, b4: Float
    ) {
        addVertex(x1, y1, z1, nx1, ny1, nz1, u1, v1, r1, g1, b1)
        addVertex(x2, y2, z2, nx2, ny2, nz2, u2, v2, r2, g2, b2)
        addVertex(x3, y3, z3, nx3, ny3, nz3, u3, v3, r3, g3, b3)
        addVertex(x1, y1, z1, nx1, ny1, nz1, u1, v1, r1, g1, b1)
        addVertex(x3, y3, z3, nx3, ny3, nz3, u3, v3, r3, g3, b3)
        addVertex(x4, y4, z4, nx4, ny4, nz4, u4, v4, r4, g4, b4)
    }

    fun tileUvRect(tileIndex: Int): FloatArray {
        if (fullTextureUvMode) {
            return floatArrayOf(0f, 0f, 1f, 1f)
        }
        val col = tileIndex % 4
        val row = tileIndex / 4
        val pad = 0.008f
        val u0 = col * 0.25f + pad
        val u1 = (col + 1) * 0.25f - pad
        val v0 = row * 0.25f + pad
        val v1 = (row + 1) * 0.25f - pad
        return floatArrayOf(u0, v0, u1, v1)
    }

    fun addBox(
        box: Aabb,
        r: Float = 1f, g: Float = 1f, b: Float = 1f,
        tileIndex: Int = TextureAtlasBuilder.TILE_WHITE_SOLID,
        faceShade: Float = 0.05f
    ) {
        addBox(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ, r, g, b, tileIndex, faceShade)
    }

    fun addBox(
        minX: Float, minY: Float, minZ: Float,
        maxX: Float, maxY: Float, maxZ: Float,
        r: Float = 1f, g: Float = 1f, b: Float = 1f,
        tileIndex: Int = TextureAtlasBuilder.TILE_WHITE_SOLID,
        faceShade: Float = 0.05f
    ) {
        val uv = tileUvRect(tileIndex)
        addUvBox(
            minX, minY, minZ, maxX, maxY, maxZ,
            r, g, b, faceShade,
            uvFront = uv, uvBack = uv, uvLeft = uv, uvRight = uv, uvTop = uv, uvBottom = uv
        )
    }

    fun addBoxWorldUv(
        minX: Float, minY: Float, minZ: Float,
        maxX: Float, maxY: Float, maxZ: Float,
        r: Float, g: Float, b: Float,
        tileScaleMeters: Float,
        faceShade: Float = 0.05f
    ) {
        val inv = 1f / maxOf(0.25f, tileScaleMeters)
        val sx = maxX - minX
        val sy = maxY - minY
        val sz = maxZ - minZ
        val wx = sx * inv
        val wy = sy * inv
        val wz = sz * inv
        val uvTop = floatArrayOf(minX * inv, minZ * inv, maxX * inv, maxZ * inv)
        val uvFront = floatArrayOf(0f, 0f, wx, wy)
        val uvSide = floatArrayOf(0f, 0f, wz, wy)

        // Subdivide large architectural surfaces for smooth vertex lighting and corner ambient occlusion
        val subX = if (sx > 1.7f) (sx / 1.35f).toInt().coerceIn(2, 10) else 1
        val subY = if (sy > 1.7f) (sy / 1.05f).toInt().coerceIn(3, 6) else 1
        val subZ = if (sz > 1.7f) (sz / 1.35f).toInt().coerceIn(2, 10) else 1

        if (subX == 1 && subY == 1 && subZ == 1) {
            addUvBox(
                minX, minY, minZ, maxX, maxY, maxZ,
                r, g, b, faceShade,
                uvFront = uvFront, uvBack = uvFront,
                uvLeft = uvSide, uvRight = uvSide,
                uvTop = uvTop, uvBottom = uvTop
            )
            return
        }

        val topR = (r + faceShade).coerceIn(0f, 1f)
        val topG = (g + faceShade).coerceIn(0f, 1f)
        val topB = (b + faceShade).coerceIn(0f, 1f)
        val sideR = (r - faceShade * 0.5f).coerceIn(0f, 1f)
        val sideG = (g - faceShade * 0.5f).coerceIn(0f, 1f)
        val sideB = (b - faceShade * 0.5f).coerceIn(0f, 1f)
        val botR = (r - faceShade * 1.2f).coerceIn(0f, 1f)
        val botG = (g - faceShade * 1.2f).coerceIn(0f, 1f)
        val botB = (b - faceShade * 1.2f).coerceIn(0f, 1f)

        // +Y & -Y subdivided grid (X x Z)
        for (ix in 0 until subX) {
            val fx0 = ix.toFloat() / subX
            val fx1 = (ix + 1).toFloat() / subX
            val x0 = minX + sx * fx0
            val x1 = minX + sx * fx1
            val ut0 = uvTop[0] + (uvTop[2] - uvTop[0]) * fx0
            val ut1 = uvTop[0] + (uvTop[2] - uvTop[0]) * fx1
            for (iz in 0 until subZ) {
                val fz0 = iz.toFloat() / subZ
                val fz1 = (iz + 1).toFloat() / subZ
                val z0 = minZ + sz * fz0
                val z1 = minZ + sz * fz1
                val vt0 = uvTop[1] + (uvTop[3] - uvTop[1]) * fz0
                val vt1 = uvTop[1] + (uvTop[3] - uvTop[1]) * fz1
                addQuad(x0, maxY, z1, ut0, vt1, x1, maxY, z1, ut1, vt1, x1, maxY, z0, ut1, vt0, x0, maxY, z0, ut0, vt0, 0f, 1f, 0f, topR, topG, topB)
                addQuad(x0, minY, z0, ut0, vt0, x1, minY, z0, ut1, vt0, x1, minY, z1, ut1, vt1, x0, minY, z1, ut0, vt1, 0f, -1f, 0f, botR, botG, botB)
            }
        }
        // +Z & -Z subdivided grid (X x Y)
        for (ix in 0 until subX) {
            val fx0 = ix.toFloat() / subX
            val fx1 = (ix + 1).toFloat() / subX
            val x0 = minX + sx * fx0
            val x1 = minX + sx * fx1
            val uf0 = uvFront[0] + (uvFront[2] - uvFront[0]) * fx0
            val uf1 = uvFront[0] + (uvFront[2] - uvFront[0]) * fx1
            for (iy in 0 until subY) {
                val fy0 = iy.toFloat() / subY
                val fy1 = (iy + 1).toFloat() / subY
                val y0 = minY + sy * fy0
                val y1 = minY + sy * fy1
                val vfBot = uvFront[3] - (uvFront[3] - uvFront[1]) * fy0
                val vfTop = uvFront[3] - (uvFront[3] - uvFront[1]) * fy1
                addQuad(x0, y0, maxZ, uf0, vfBot, x1, y0, maxZ, uf1, vfBot, x1, y1, maxZ, uf1, vfTop, x0, y1, maxZ, uf0, vfTop, 0f, 0f, 1f, r, g, b)
                addQuad(x1, y0, minZ, uf0, vfBot, x0, y0, minZ, uf1, vfBot, x0, y1, minZ, uf1, vfTop, x1, y1, minZ, uf0, vfTop, 0f, 0f, -1f, r, g, b)
            }
        }
        // +X & -X subdivided grid (Z x Y)
        for (iz in 0 until subZ) {
            val fz0 = iz.toFloat() / subZ
            val fz1 = (iz + 1).toFloat() / subZ
            val z0 = minZ + sz * fz0
            val z1 = minZ + sz * fz1
            val us0 = uvSide[0] + (uvSide[2] - uvSide[0]) * fz0
            val us1 = uvSide[0] + (uvSide[2] - uvSide[0]) * fz1
            for (iy in 0 until subY) {
                val fy0 = iy.toFloat() / subY
                val fy1 = (iy + 1).toFloat() / subY
                val y0 = minY + sy * fy0
                val y1 = minY + sy * fy1
                val vsBot = uvSide[3] - (uvSide[3] - uvSide[1]) * fy0
                val vsTop = uvSide[3] - (uvSide[3] - uvSide[1]) * fy1
                addQuad(maxX, y0, z1, us0, vsBot, maxX, y0, z0, us1, vsBot, maxX, y1, z0, us1, vsTop, maxX, y1, z1, us0, vsTop, 1f, 0f, 0f, sideR, sideG, sideB)
                addQuad(minX, y0, z0, us0, vsBot, minX, y0, z1, us1, vsBot, minX, y1, z1, us1, vsTop, minX, y1, z0, us0, vsTop, -1f, 0f, 0f, sideR, sideG, sideB)
            }
        }
    }

    fun addUvBox(
        minX: Float, minY: Float, minZ: Float,
        maxX: Float, maxY: Float, maxZ: Float,
        r: Float, g: Float, b: Float,
        faceShade: Float,
        uvFront: FloatArray,
        uvBack: FloatArray,
        uvLeft: FloatArray,
        uvRight: FloatArray,
        uvTop: FloatArray,
        uvBottom: FloatArray
    ) {
        val topR = (r + faceShade).coerceIn(0f, 1f)
        val topG = (g + faceShade).coerceIn(0f, 1f)
        val topB = (b + faceShade).coerceIn(0f, 1f)

        val sideR = (r - faceShade * 0.5f).coerceIn(0f, 1f)
        val sideG = (g - faceShade * 0.5f).coerceIn(0f, 1f)
        val sideB = (b - faceShade * 0.5f).coerceIn(0f, 1f)

        val botR = (r - faceShade * 1.2f).coerceIn(0f, 1f)
        val botG = (g - faceShade * 1.2f).coerceIn(0f, 1f)
        val botB = (b - faceShade * 1.2f).coerceIn(0f, 1f)

        // +Y (top)
        addQuad(
            minX, maxY, maxZ, uvTop[0], uvTop[3],
            maxX, maxY, maxZ, uvTop[2], uvTop[3],
            maxX, maxY, minZ, uvTop[2], uvTop[1],
            minX, maxY, minZ, uvTop[0], uvTop[1],
            0f, 1f, 0f, topR, topG, topB
        )
        // -Y (bottom)
        addQuad(
            minX, minY, minZ, uvBottom[0], uvBottom[1],
            maxX, minY, minZ, uvBottom[2], uvBottom[1],
            maxX, minY, maxZ, uvBottom[2], uvBottom[3],
            minX, minY, maxZ, uvBottom[0], uvBottom[3],
            0f, -1f, 0f, botR, botG, botB
        )
        // +Z (front)
        addQuad(
            minX, minY, maxZ, uvFront[0], uvFront[3],
            maxX, minY, maxZ, uvFront[2], uvFront[3],
            maxX, maxY, maxZ, uvFront[2], uvFront[1],
            minX, maxY, maxZ, uvFront[0], uvFront[1],
            0f, 0f, 1f, r, g, b
        )
        // -Z (back)
        addQuad(
            maxX, minY, minZ, uvBack[0], uvBack[3],
            minX, minY, minZ, uvBack[2], uvBack[3],
            minX, maxY, minZ, uvBack[2], uvBack[1],
            maxX, maxY, minZ, uvBack[0], uvBack[1],
            0f, 0f, -1f, r, g, b
        )
        // +X (right)
        addQuad(
            maxX, minY, maxZ, uvRight[0], uvRight[3],
            maxX, minY, minZ, uvRight[2], uvRight[3],
            maxX, maxY, minZ, uvRight[2], uvRight[1],
            maxX, maxY, maxZ, uvRight[0], uvRight[1],
            1f, 0f, 0f, sideR, sideG, sideB
        )
        // -X (left)
        addQuad(
            minX, minY, minZ, uvLeft[0], uvLeft[3],
            minX, minY, maxZ, uvLeft[2], uvLeft[3],
            minX, maxY, maxZ, uvLeft[2], uvLeft[1],
            minX, maxY, minZ, uvLeft[0], uvLeft[1],
            -1f, 0f, 0f, sideR, sideG, sideB
        )
    }

    /**
     * Builds a smooth beveled/chamfered 3D rectangular solid without harsh Minecraft-like 90-degree edges.
     * Bevels top + four vertical edges (plus optional bottom edge) cleanly with outward normals.
     */
    fun addChamferedBox(
        minX: Float, minY: Float, minZ: Float,
        maxX: Float, maxY: Float, maxZ: Float,
        bevel: Float,
        r: Float = 1f, g: Float = 1f, b: Float = 1f,
        tileIndex: Int = TextureAtlasBuilder.TILE_WHITE_SOLID,
        tileScaleMeters: Float = 0f,
        faceShade: Float = 0.04f,
        bevelBottom: Boolean = false,
        edgeWear: Float = 0.065f
    ) {
        val sx = maxX - minX
        val sy = maxY - minY
        val sz = maxZ - minZ
        val bv = bevel.coerceAtMost(minOf(sx, sz) * 0.34f).coerceAtMost(sy * 0.42f)
        if (bv <= 0.002f) {
            if (tileScaleMeters > 0f) addBoxWorldUv(minX, minY, minZ, maxX, maxY, maxZ, r, g, b, tileScaleMeters, faceShade)
            else addBox(minX, minY, minZ, maxX, maxY, maxZ, r, g, b, tileIndex, faceShade)
            return
        }

        val inv = if (tileScaleMeters > 0f) 1f / maxOf(0.25f, tileScaleMeters) else 1f
        val uv = tileUvRect(tileIndex)
        fun uFor(px: Float, pz: Float, sideX: Boolean): Float {
            return if (tileScaleMeters > 0f) (if (sideX) pz * inv else px * inv)
            else uv[0] + ((px - minX) / sx.coerceAtLeast(1e-4f)) * (uv[2] - uv[0])
        }
        fun vFor(py: Float, pz: Float, top: Boolean): Float {
            return if (tileScaleMeters > 0f) (if (top) pz * inv else (maxY - py) * inv)
            else if (top) uv[1] + ((pz - minZ) / sz.coerceAtLeast(1e-4f)) * (uv[3] - uv[1])
            else uv[1] + ((maxY - py) / sy.coerceAtLeast(1e-4f)) * (uv[3] - uv[1])
        }

        val ix0 = minX + bv
        val ix1 = maxX - bv
        val iz0 = minZ + bv
        val iz1 = maxZ - bv
        val topBevelY = maxY - bv
        val botBevelY = if (bevelBottom) minY + bv else minY

        val topR = (r + faceShade).coerceIn(0f, 1f)
        val topG = (g + faceShade).coerceIn(0f, 1f)
        val topB = (b + faceShade).coerceIn(0f, 1f)
        val bevelR = (r + faceShade * 0.4f + edgeWear).coerceIn(0f, 1f)
        val bevelG = (g + faceShade * 0.4f + edgeWear * 0.92f).coerceIn(0f, 1f)
        val bevelB = (b + faceShade * 0.4f + edgeWear * 0.80f).coerceIn(0f, 1f)
        val sideR = (r - faceShade * 0.4f).coerceIn(0f, 1f)
        val sideG = (g - faceShade * 0.4f).coerceIn(0f, 1f)
        val sideB = (b - faceShade * 0.4f).coerceIn(0f, 1f)
        val botR = (r - faceShade * 1.1f).coerceIn(0f, 1f)
        val botG = (g - faceShade * 1.1f).coerceIn(0f, 1f)
        val botB = (b - faceShade * 1.1f).coerceIn(0f, 1f)

        val d = 0.70710677f
        val c3 = 0.57735026f

        // 1. Top flat inset face
        addQuad(
            ix0, maxY, iz1, uFor(ix0, iz1, false), vFor(maxY, iz1, true),
            ix1, maxY, iz1, uFor(ix1, iz1, false), vFor(maxY, iz1, true),
            ix1, maxY, iz0, uFor(ix1, iz0, false), vFor(maxY, iz0, true),
            ix0, maxY, iz0, uFor(ix0, iz0, false), vFor(maxY, iz0, true),
            0f, 1f, 0f, topR, topG, topB
        )
        // 2. Bottom face (inset if bevelBottom else full)
        val bx0 = if (bevelBottom) ix0 else minX
        val bx1 = if (bevelBottom) ix1 else maxX
        val bz0 = if (bevelBottom) iz0 else minZ
        val bz1 = if (bevelBottom) iz1 else maxZ
        addQuad(
            bx0, minY, bz0, uFor(bx0, bz0, false), vFor(minY, bz0, true),
            bx1, minY, bz0, uFor(bx1, bz0, false), vFor(minY, bz0, true),
            bx1, minY, bz1, uFor(bx1, bz1, false), vFor(minY, bz1, true),
            bx0, minY, bz1, uFor(bx0, bz1, false), vFor(minY, bz1, true),
            0f, -1f, 0f, botR, botG, botB
        )

        // 3. Four vertical flat faces (from botBevelY to topBevelY)
        // +Z front
        addQuad(
            ix0, botBevelY, maxZ, uFor(ix0, maxZ, false), vFor(botBevelY, maxZ, false),
            ix1, botBevelY, maxZ, uFor(ix1, maxZ, false), vFor(botBevelY, maxZ, false),
            ix1, topBevelY, maxZ, uFor(ix1, maxZ, false), vFor(topBevelY, maxZ, false),
            ix0, topBevelY, maxZ, uFor(ix0, maxZ, false), vFor(topBevelY, maxZ, false),
            0f, 0f, 1f, r, g, b
        )
        // -Z back
        addQuad(
            ix1, botBevelY, minZ, uFor(ix1, minZ, false), vFor(botBevelY, minZ, false),
            ix0, botBevelY, minZ, uFor(ix0, minZ, false), vFor(botBevelY, minZ, false),
            ix0, topBevelY, minZ, uFor(ix0, minZ, false), vFor(topBevelY, minZ, false),
            ix1, topBevelY, minZ, uFor(ix1, minZ, false), vFor(topBevelY, minZ, false),
            0f, 0f, -1f, r, g, b
        )
        // +X right
        addQuad(
            maxX, botBevelY, iz1, uFor(maxX, iz1, true), vFor(botBevelY, iz1, false),
            maxX, botBevelY, iz0, uFor(maxX, iz0, true), vFor(botBevelY, iz0, false),
            maxX, topBevelY, iz0, uFor(maxX, iz0, true), vFor(topBevelY, iz0, false),
            maxX, topBevelY, iz1, uFor(maxX, iz1, true), vFor(topBevelY, iz1, false),
            1f, 0f, 0f, sideR, sideG, sideB
        )
        // -X left
        addQuad(
            minX, botBevelY, iz0, uFor(minX, iz0, true), vFor(botBevelY, iz0, false),
            minX, botBevelY, iz1, uFor(minX, iz1, true), vFor(botBevelY, iz1, false),
            minX, topBevelY, iz1, uFor(minX, iz1, true), vFor(topBevelY, iz1, false),
            minX, topBevelY, iz0, uFor(minX, iz0, true), vFor(topBevelY, iz0, false),
            -1f, 0f, 0f, sideR, sideG, sideB
        )

        // 4. Four vertical corner bevel strips (from botBevelY to topBevelY)
        // (+X, +Z)
        addQuad(
            ix1, botBevelY, maxZ, uFor(ix1, maxZ, false), vFor(botBevelY, maxZ, false),
            maxX, botBevelY, iz1, uFor(maxX, iz1, false), vFor(botBevelY, iz1, false),
            maxX, topBevelY, iz1, uFor(maxX, iz1, false), vFor(topBevelY, iz1, false),
            ix1, topBevelY, maxZ, uFor(ix1, maxZ, false), vFor(topBevelY, maxZ, false),
            d, 0f, d, bevelR, bevelG, bevelB
        )
        // (+X, -Z)
        addQuad(
            maxX, botBevelY, iz0, uFor(maxX, iz0, false), vFor(botBevelY, iz0, false),
            ix1, botBevelY, minZ, uFor(ix1, minZ, false), vFor(botBevelY, minZ, false),
            ix1, topBevelY, minZ, uFor(ix1, minZ, false), vFor(topBevelY, minZ, false),
            maxX, topBevelY, iz0, uFor(maxX, iz0, false), vFor(topBevelY, iz0, false),
            d, 0f, -d, bevelR, bevelG, bevelB
        )
        // (-X, -Z)
        addQuad(
            ix0, botBevelY, minZ, uFor(ix0, minZ, false), vFor(botBevelY, minZ, false),
            minX, botBevelY, iz0, uFor(minX, iz0, false), vFor(botBevelY, iz0, false),
            minX, topBevelY, iz0, uFor(minX, iz0, false), vFor(topBevelY, iz0, false),
            ix0, topBevelY, minZ, uFor(ix0, minZ, false), vFor(topBevelY, minZ, false),
            -d, 0f, -d, bevelR, bevelG, bevelB
        )
        // (-X, +Z)
        addQuad(
            minX, botBevelY, iz1, uFor(minX, iz1, false), vFor(botBevelY, iz1, false),
            ix0, botBevelY, maxZ, uFor(ix0, maxZ, false), vFor(botBevelY, maxZ, false),
            ix0, topBevelY, maxZ, uFor(ix0, maxZ, false), vFor(topBevelY, maxZ, false),
            minX, topBevelY, iz1, uFor(minX, iz1, false), vFor(topBevelY, iz1, false),
            -d, 0f, d, bevelR, bevelG, bevelB
        )

        // 5. Four top sloped edge chamfers
        // +Z top edge
        addQuad(
            ix0, topBevelY, maxZ, uFor(ix0, maxZ, false), vFor(topBevelY, maxZ, false),
            ix1, topBevelY, maxZ, uFor(ix1, maxZ, false), vFor(topBevelY, maxZ, false),
            ix1, maxY, iz1, uFor(ix1, iz1, false), vFor(maxY, iz1, true),
            ix0, maxY, iz1, uFor(ix0, iz1, false), vFor(maxY, iz1, true),
            0f, d, d, bevelR, bevelG, bevelB
        )
        // -Z top edge
        addQuad(
            ix1, topBevelY, minZ, uFor(ix1, minZ, false), vFor(topBevelY, minZ, false),
            ix0, topBevelY, minZ, uFor(ix0, minZ, false), vFor(topBevelY, minZ, false),
            ix0, maxY, iz0, uFor(ix0, iz0, false), vFor(maxY, iz0, true),
            ix1, maxY, iz0, uFor(ix1, iz0, false), vFor(maxY, iz0, true),
            0f, d, -d, bevelR, bevelG, bevelB
        )
        // +X top edge
        addQuad(
            maxX, topBevelY, iz1, uFor(maxX, iz1, true), vFor(topBevelY, iz1, false),
            maxX, topBevelY, iz0, uFor(maxX, iz0, true), vFor(topBevelY, iz0, false),
            ix1, maxY, iz0, uFor(ix1, iz0, true), vFor(maxY, iz0, true),
            ix1, maxY, iz1, uFor(ix1, iz1, true), vFor(maxY, iz1, true),
            d, d, 0f, bevelR, bevelG, bevelB
        )
        // -X top edge
        addQuad(
            minX, topBevelY, iz0, uFor(minX, iz0, true), vFor(topBevelY, iz0, false),
            minX, topBevelY, iz1, uFor(minX, iz1, true), vFor(topBevelY, iz1, false),
            ix0, maxY, iz1, uFor(ix0, iz1, true), vFor(maxY, iz1, true),
            ix0, maxY, iz0, uFor(ix0, iz0, true), vFor(maxY, iz0, true),
            -d, d, 0f, bevelR, bevelG, bevelB
        )

        // 6. Four top corner chamfer triangles (carry worn bevel highlight)
        addTri(
            ix1, topBevelY, maxZ, uFor(ix1, maxZ, false), vFor(topBevelY, maxZ, false),
            maxX, topBevelY, iz1, uFor(maxX, iz1, false), vFor(topBevelY, iz1, false),
            ix1, maxY, iz1, uFor(ix1, iz1, false), vFor(maxY, iz1, true),
            c3, c3, c3, bevelR, bevelG, bevelB
        )
        addTri(
            maxX, topBevelY, iz0, uFor(maxX, iz0, false), vFor(topBevelY, iz0, false),
            ix1, topBevelY, minZ, uFor(ix1, minZ, false), vFor(topBevelY, minZ, false),
            ix1, maxY, iz0, uFor(ix1, iz0, false), vFor(maxY, iz0, true),
            c3, c3, -c3, bevelR, bevelG, bevelB
        )
        addTri(
            ix0, topBevelY, minZ, uFor(ix0, minZ, false), vFor(topBevelY, minZ, false),
            minX, topBevelY, iz0, uFor(minX, iz0, false), vFor(topBevelY, iz0, false),
            ix0, maxY, iz0, uFor(ix0, iz0, false), vFor(maxY, iz0, true),
            -c3, c3, -c3, bevelR, bevelG, bevelB
        )
        addTri(
            minX, topBevelY, iz1, uFor(minX, iz1, false), vFor(topBevelY, iz1, false),
            ix0, topBevelY, maxZ, uFor(ix0, maxZ, false), vFor(topBevelY, maxZ, false),
            ix0, maxY, iz1, uFor(ix0, iz1, false), vFor(maxY, iz1, true),
            -c3, c3, c3, bevelR, bevelG, bevelB
        )

        // 7. Optional bottom bevel edges & corner triangles
        if (bevelBottom) {
            addQuad(
                ix1, botBevelY, maxZ, uFor(ix1, maxZ, false), vFor(botBevelY, maxZ, false),
                ix0, botBevelY, maxZ, uFor(ix0, maxZ, false), vFor(botBevelY, maxZ, false),
                ix0, minY, iz1, uFor(ix0, iz1, false), vFor(minY, iz1, true),
                ix1, minY, iz1, uFor(ix1, iz1, false), vFor(minY, iz1, true),
                0f, -d, d, botR, botG, botB
            )
            addQuad(
                ix0, botBevelY, minZ, uFor(ix0, minZ, false), vFor(botBevelY, minZ, false),
                ix1, botBevelY, minZ, uFor(ix1, minZ, false), vFor(botBevelY, minZ, false),
                ix1, minY, iz0, uFor(ix1, iz0, false), vFor(minY, iz0, true),
                ix0, minY, iz0, uFor(ix0, iz0, false), vFor(minY, iz0, true),
                0f, -d, -d, botR, botG, botB
            )
            addQuad(
                maxX, botBevelY, iz0, uFor(maxX, iz0, true), vFor(botBevelY, iz0, false),
                maxX, botBevelY, iz1, uFor(maxX, iz1, true), vFor(botBevelY, iz1, false),
                ix1, minY, iz1, uFor(ix1, iz1, true), vFor(minY, iz1, true),
                ix1, minY, iz0, uFor(ix1, iz0, true), vFor(minY, iz0, true),
                d, -d, 0f, botR, botG, botB
            )
            addQuad(
                minX, botBevelY, iz1, uFor(minX, iz1, true), vFor(botBevelY, iz1, false),
                minX, botBevelY, iz0, uFor(minX, iz0, true), vFor(botBevelY, iz0, false),
                ix0, minY, iz0, uFor(ix0, iz0, true), vFor(minY, iz0, true),
                ix0, minY, iz1, uFor(ix0, iz1, true), vFor(minY, iz1, true),
                -d, -d, 0f, botR, botG, botB
            )
            addTri(
                maxX, botBevelY, iz1, 0f, 0f,
                ix1, botBevelY, maxZ, 1f, 0f,
                ix1, minY, iz1, 0.5f, 1f,
                c3, -c3, c3, botR, botG, botB
            )
            addTri(
                ix1, botBevelY, minZ, 0f, 0f,
                maxX, botBevelY, iz0, 1f, 0f,
                ix1, minY, iz0, 0.5f, 1f,
                c3, -c3, -c3, botR, botG, botB
            )
            addTri(
                minX, botBevelY, iz0, 0f, 0f,
                ix0, botBevelY, minZ, 1f, 0f,
                ix0, minY, iz0, 0.5f, 1f,
                -c3, -c3, -c3, botR, botG, botB
            )
            addTri(
                ix0, botBevelY, maxZ, 0f, 0f,
                minX, botBevelY, iz1, 1f, 0f,
                ix0, minY, iz1, 0.5f, 1f,
                -c3, -c3, c3, botR, botG, botB
            )
        }
    }

    /**
     * Builds a smooth rotational lathe surface around Y from a list of (radius, y) profile points,
     * with smooth radial + vertical slope normals.
     */
    fun addLatheProfile(
        cx: Float, bottomY: Float, cz: Float,
        profile: List<Pair<Float, Float>>,
        segments: Int = 18,
        r: Float, g: Float, b: Float,
        tileIndex: Int = TextureAtlasBuilder.TILE_WHITE_SOLID,
        capBottom: Boolean = true,
        capTop: Boolean = false,
        colorAt: ((ringIdx: Int, yNorm: Float) -> Triple<Float, Float, Float>)? = null
    ) {
        if (profile.size < 2) return
        val uv = tileUvRect(tileIndex)
        val totalY = (profile.last().second - profile.first().second).coerceAtLeast(1e-4f)
        val slopeNormals = Array(profile.size) { idx ->
            val pPrev = profile[(idx - 1).coerceAtLeast(0)]
            val pNext = profile[(idx + 1).coerceAtMost(profile.lastIndex)]
            val dr = pNext.first - pPrev.first
            val dy = pNext.second - pPrev.second
            val len = sqrt(dr * dr + dy * dy).coerceAtLeast(1e-4f)
            // Radial outward is +dy, vertical component is -dr
            (dy / len) to (-dr / len)
        }

        for (ring in 0 until profile.size - 1) {
            val (r0, y0Rel) = profile[ring]
            val (r1, y1Rel) = profile[ring + 1]
            val y0 = bottomY + y0Rel
            val y1 = bottomY + y1Rel
            val v0 = uv[3] - ((y0Rel - profile.first().second) / totalY) * (uv[3] - uv[1])
            val v1 = uv[3] - ((y1Rel - profile.first().second) / totalY) * (uv[3] - uv[1])
            val (nr0, ny0) = slopeNormals[ring]
            val (nr1, ny1) = slopeNormals[ring + 1]
            val c0 = colorAt?.invoke(ring, (y0Rel - profile.first().second) / totalY) ?: Triple(r, g, b)
            val c1 = colorAt?.invoke(ring + 1, (y1Rel - profile.first().second) / totalY) ?: Triple(r, g, b)

            for (s in 0 until segments) {
                val a0 = (2.0 * PI * s / segments).toFloat()
                val a1 = (2.0 * PI * (s + 1) / segments).toFloat()
                val ca0 = cos(a0); val sa0 = sin(a0)
                val ca1 = cos(a1); val sa1 = sin(a1)
                val u0 = uv[0] + (s.toFloat() / segments) * (uv[2] - uv[0])
                val u1 = uv[0] + ((s + 1).toFloat() / segments) * (uv[2] - uv[0])

                addQuadWithNormals(
                    cx + ca1 * r0, y0, cz + sa1 * r0, ca1 * nr0, ny0, sa1 * nr0, u1, v0, c0.first, c0.second, c0.third,
                    cx + ca0 * r0, y0, cz + sa0 * r0, ca0 * nr0, ny0, sa0 * nr0, u0, v0, c0.first, c0.second, c0.third,
                    cx + ca0 * r1, y1, cz + sa0 * r1, ca0 * nr1, ny1, sa0 * nr1, u0, v1, c1.first, c1.second, c1.third,
                    cx + ca1 * r1, y1, cz + sa1 * r1, ca1 * nr1, ny1, sa1 * nr1, u1, v1, c1.first, c1.second, c1.third
                )
            }
        }

        if (capBottom && profile.first().first > 0.002f) {
            val (rb, ybRel) = profile.first()
            val yb = bottomY + ybRel
            val cb = colorAt?.invoke(0, 0f) ?: Triple(r * 0.85f, g * 0.85f, b * 0.85f)
            for (s in 0 until segments) {
                val a0 = (2.0 * PI * s / segments).toFloat()
                val a1 = (2.0 * PI * (s + 1) / segments).toFloat()
                addTri(
                    cx, yb, cz, 0.5f, 0.5f,
                    cx + cos(a0) * rb, yb, cz + sin(a0) * rb, 0f, 1f,
                    cx + cos(a1) * rb, yb, cz + sin(a1) * rb, 1f, 1f,
                    0f, -1f, 0f, cb.first * 0.85f, cb.second * 0.85f, cb.third * 0.85f
                )
            }
        }
        if (capTop && profile.last().first > 0.002f) {
            val (rt, ytRel) = profile.last()
            val yt = bottomY + ytRel
            val ct = colorAt?.invoke(profile.lastIndex, 1f) ?: Triple(r, g, b)
            for (s in 0 until segments) {
                val a0 = (2.0 * PI * s / segments).toFloat()
                val a1 = (2.0 * PI * (s + 1) / segments).toFloat()
                addTri(
                    cx, yt, cz, 0.5f, 0.5f,
                    cx + cos(a1) * rt, yt, cz + sin(a1) * rt, 1f, 0f,
                    cx + cos(a0) * rt, yt, cz + sin(a0) * rt, 0f, 0f,
                    0f, 1f, 0f, ct.first, ct.second, ct.third
                )
            }
        }
    }

    /**
     * Emits a double-sided thin structural ribbon/blade segment between p0 and p1 with width along `sideAxis`.
     */
    fun addRibbonSegment(
        x0: Float, y0: Float, z0: Float,
        x1: Float, y1: Float, z1: Float,
        halfWidth: Float,
        offX: Float, offY: Float, offZ: Float,
        r: Float, g: Float, b: Float,
        tileIndex: Int = TextureAtlasBuilder.TILE_METAL
    ) {
        val uv = tileUvRect(tileIndex)
        val oLen = sqrt(offX * offX + offY * offY + offZ * offZ).coerceAtLeast(1e-4f)
        val ox = (offX / oLen) * halfWidth
        val oy = (offY / oLen) * halfWidth
        val oz = (offZ / oLen) * halfWidth

        val dx = x1 - x0; val dy = y1 - y0; val dz = z1 - z0
        var nx = dy * oz - dz * oy
        var ny = dz * ox - dx * oz
        var nz = dx * oy - dy * ox
        val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-4f)
        nx /= nLen; ny /= nLen; nz /= nLen

        // Front & back so razor coils stay visible from both sides of the fence
        addQuad(
            x0 - ox, y0 - oy, z0 - oz, uv[0], uv[3],
            x1 - ox, y1 - oy, z1 - oz, uv[2], uv[3],
            x1 + ox, y1 + oy, z1 + oz, uv[2], uv[1],
            x0 + ox, y0 + oy, z0 + oz, uv[0], uv[1],
            nx, ny, nz, r, g, b
        )
        addQuad(
            x0 + ox, y0 + oy, z0 + oz, uv[0], uv[1],
            x1 + ox, y1 + oy, z1 + oz, uv[2], uv[1],
            x1 - ox, y1 - oy, z1 - oz, uv[2], uv[3],
            x0 - ox, y0 - oy, z0 - oz, uv[0], uv[3],
            -nx, -ny, -nz, r * 0.90f, g * 0.90f, b * 0.90f
        )
    }

    companion object {
        const val FLOATS_PER_VERTEX = 11
    }

    fun addCylinder(
        cx: Float, bottomY: Float, cz: Float,
        radius: Float, height: Float,
        segments: Int = 10,
        r: Float, g: Float, b: Float,
        tileIndex: Int = TextureAtlasBuilder.TILE_WHITE_SOLID
    ) {
        addEllipticalTapered(
            cx = cx, bottomY = bottomY, cz = cz,
            rxBot = radius, rzBot = radius,
            rxTop = radius, rzTop = radius,
            height = height, segments = segments,
            r = r, g = g, b = b, tileIndex = tileIndex
        )
    }

    fun addTaperedCylinder(
        cx: Float, bottomY: Float, cz: Float,
        radiusBottom: Float, radiusTop: Float, height: Float,
        segments: Int = 10,
        r: Float, g: Float, b: Float,
        tileIndex: Int = TextureAtlasBuilder.TILE_WHITE_SOLID
    ) {
        addEllipticalTapered(
            cx = cx, bottomY = bottomY, cz = cz,
            rxBot = radiusBottom, rzBot = radiusBottom,
            rxTop = radiusTop, rzTop = radiusTop,
            height = height, segments = segments,
            r = r, g = g, b = b, tileIndex = tileIndex
        )
    }

    fun addEllipticalTapered(
        cx: Float, bottomY: Float, cz: Float,
        rxBot: Float, rzBot: Float,
        rxTop: Float, rzTop: Float,
        height: Float,
        segments: Int = 12,
        r: Float, g: Float, b: Float,
        tileIndex: Int = TextureAtlasBuilder.TILE_WHITE_SOLID
    ) {
        val uv = tileUvRect(tileIndex)
        val topY = bottomY + height
        val dr = (rxBot + rzBot - rxTop - rzTop) * 0.5f
        val lenN = sqrt(height * height + dr * dr).coerceAtLeast(1e-4f)
        val nyTilt = dr / lenN
        val nHoriz = height / lenN

        for (i in 0 until segments) {
            val a0 = (2.0 * PI * i / segments).toFloat()
            val a1 = (2.0 * PI * (i + 1) / segments).toFloat()
            val midA = (a0 + a1) * 0.5f

            val x0b = cx + cos(a0) * rxBot
            val z0b = cz + sin(a0) * rzBot
            val x1b = cx + cos(a1) * rxBot
            val z1b = cz + sin(a1) * rzBot

            val x0t = cx + cos(a0) * rxTop
            val z0t = cz + sin(a0) * rzTop
            val x1t = cx + cos(a1) * rxTop
            val z1t = cz + sin(a1) * rzTop

            val nx = cos(midA) * nHoriz
            val nz = sin(midA) * nHoriz

            val u0 = uv[0] + (i.toFloat() / segments) * (uv[2] - uv[0])
            val u1 = uv[0] + ((i + 1).toFloat() / segments) * (uv[2] - uv[0])

            addQuad(
                x1b, bottomY, z1b, u1, uv[3],
                x0b, bottomY, z0b, u0, uv[3],
                x0t, topY, z0t, u0, uv[1],
                x1t, topY, z1t, u1, uv[1],
                nx, nyTilt, nz, r, g, b
            )

            if (rxBot > 0.004f && rzBot > 0.004f) {
                addTri(
                    cx, bottomY, cz, (uv[0] + uv[2]) * 0.5f, (uv[1] + uv[3]) * 0.5f,
                    x0b, bottomY, z0b, u0, uv[3],
                    x1b, bottomY, z1b, u1, uv[3],
                    0f, -1f, 0f,
                    (r * 0.85f), (g * 0.85f), (b * 0.85f)
                )
            }

            if (rxTop > 0.004f && rzTop > 0.004f) {
                addTri(
                    cx, topY, cz, (uv[0] + uv[2]) * 0.5f, (uv[1] + uv[3]) * 0.5f,
                    x1t, topY, z1t, u1, uv[1],
                    x0t, topY, z0t, u0, uv[1],
                    0f, 1f, 0f,
                    (r * 1.06f).coerceAtMost(1f),
                    (g * 1.06f).coerceAtMost(1f),
                    (b * 1.06f).coerceAtMost(1f)
                )
            }
        }
    }

    fun addRoundedDome(
        cx: Float, bottomY: Float, cz: Float,
        rx: Float, ry: Float, rz: Float,
        rings: Int = 4,
        segments: Int = 10,
        r: Float, g: Float, b: Float,
        tileIndex: Int = TextureAtlasBuilder.TILE_WHITE_SOLID
    ) {
        val uv = tileUvRect(tileIndex)
        for (ring in 0 until rings) {
            val phi0 = (0.5 * PI * ring / rings).toFloat()
            val phi1 = (0.5 * PI * (ring + 1) / rings).toFloat()
            val r0Scale = cos(phi0)
            val r1Scale = cos(phi1)
            val y0 = bottomY + sin(phi0) * ry
            val y1 = bottomY + sin(phi1) * ry
            val midPhi = (phi0 + phi1) * 0.5f

            for (s in 0 until segments) {
                val a0 = (2.0 * PI * s / segments).toFloat()
                val a1 = (2.0 * PI * (s + 1) / segments).toFloat()
                val midA = (a0 + a1) * 0.5f

                val x00 = cx + cos(a0) * rx * r0Scale
                val z00 = cz + sin(a0) * rz * r0Scale
                val x10 = cx + cos(a1) * rx * r0Scale
                val z10 = cz + sin(a1) * rz * r0Scale

                val x01 = cx + cos(a0) * rx * r1Scale
                val z01 = cz + sin(a0) * rz * r1Scale
                val x11 = cx + cos(a1) * rx * r1Scale
                val z11 = cz + sin(a1) * rz * r1Scale

                val nx = cos(midA) * cos(midPhi)
                val ny = sin(midPhi)
                val nz = sin(midA) * cos(midPhi)

                addQuad(
                    x10, y0, z10, uv[2], uv[3],
                    x00, y0, z00, uv[0], uv[3],
                    x01, y1, z01, uv[0], uv[1],
                    x11, y1, z11, uv[2], uv[1],
                    nx, ny, nz, r, g, b
                )
            }
        }
    }

    fun addOrientedBox(
        cx: Float, cy: Float, cz: Float,
        hx: Float, hy: Float, hz: Float,
        yawDeg: Float = 0f,
        pitchDeg: Float = 0f,
        rollDeg: Float = 0f,
        r: Float, g: Float, b: Float,
        tileIndex: Int = TextureAtlasBuilder.TILE_WHITE_SOLID
    ) {
        val uv = tileUvRect(tileIndex)
        val cyaw = cos(Math.toRadians(yawDeg.toDouble())).toFloat()
        val syaw = sin(Math.toRadians(yawDeg.toDouble())).toFloat()
        val cp = cos(Math.toRadians(pitchDeg.toDouble())).toFloat()
        val sp = sin(Math.toRadians(pitchDeg.toDouble())).toFloat()
        val cr = cos(Math.toRadians(rollDeg.toDouble())).toFloat()
        val sr = sin(Math.toRadians(rollDeg.toDouble())).toFloat()

        fun xform(lx: Float, ly: Float, lz: Float): Triple<Float, Float, Float> {
            // Roll (Z) -> Pitch (X) -> Yaw (Y)
            val rx = lx * cr - ly * sr
            val ry = lx * sr + ly * cr
            val py = ry * cp - lz * sp
            val pz = ry * sp + lz * cp
            val wx = rx * cyaw + pz * syaw
            val wz = -rx * syaw + pz * cyaw
            return Triple(cx + wx, cy + py, cz + wz)
        }

        fun xformN(nx: Float, ny: Float, nz: Float): Triple<Float, Float, Float> {
            val rx = nx * cr - ny * sr
            val ry = nx * sr + ny * cr
            val py = ry * cp - nz * sp
            val pz = ry * sp + nz * cp
            val wx = rx * cyaw + pz * syaw
            val wz = -rx * syaw + pz * cyaw
            return Triple(wx, py, wz)
        }

        fun emitFace(
            p0: Triple<Float, Float, Float>,
            p1: Triple<Float, Float, Float>,
            p2: Triple<Float, Float, Float>,
            p3: Triple<Float, Float, Float>,
            n: Triple<Float, Float, Float>,
            shade: Float
        ) {
            val crf = (r * shade).coerceIn(0f, 1f)
            val cgf = (g * shade).coerceIn(0f, 1f)
            val cbf = (b * shade).coerceIn(0f, 1f)
            addQuad(
                p0.first, p0.second, p0.third, uv[0], uv[3],
                p1.first, p1.second, p1.third, uv[2], uv[3],
                p2.first, p2.second, p2.third, uv[2], uv[1],
                p3.first, p3.second, p3.third, uv[0], uv[1],
                n.first, n.second, n.third, crf, cgf, cbf
            )
        }

        val c000 = xform(-hx, -hy, -hz)
        val c100 = xform(hx, -hy, -hz)
        val c110 = xform(hx, hy, -hz)
        val c010 = xform(-hx, hy, -hz)
        val c001 = xform(-hx, -hy, hz)
        val c101 = xform(hx, -hy, hz)
        val c111 = xform(hx, hy, hz)
        val c011 = xform(-hx, hy, hz)

        emitFace(c011, c111, c110, c010, xformN(0f, 1f, 0f), 1.05f)   // +Y
        emitFace(c000, c100, c101, c001, xformN(0f, -1f, 0f), 0.80f)  // -Y
        emitFace(c001, c101, c111, c011, xformN(0f, 0f, 1f), 1.0f)    // +Z
        emitFace(c100, c000, c010, c110, xformN(0f, 0f, -1f), 0.96f)  // -Z
        emitFace(c101, c100, c110, c111, xformN(1f, 0f, 0f), 0.92f)   // +X
        emitFace(c000, c001, c011, c010, xformN(-1f, 0f, 0f), 0.92f)  // -X
    }

    fun addPyramidTooth(
        bx: Float, by: Float, bz: Float,
        halfW: Float, halfD: Float,
        tipX: Float, tipY: Float, tipZ: Float,
        r: Float, g: Float, b: Float,
        tileIndex: Int = TextureAtlasBuilder.TILE_METAL
    ) {
        val uv = tileUvRect(tileIndex)
        val uMid = (uv[0] + uv[2]) * 0.5f
        val vTop = uv[1]
        val vBot = uv[3]

        val p0 = Triple(bx - halfW, by, bz + halfD)
        val p1 = Triple(bx + halfW, by, bz + halfD)
        val p2 = Triple(bx + halfW, by, bz - halfD)
        val p3 = Triple(bx - halfW, by, bz - halfD)

        fun triNorm(a: Triple<Float, Float, Float>, c: Triple<Float, Float, Float>): Triple<Float, Float, Float> {
            val ux = c.first - a.first
            val uy = c.second - a.second
            val uz = c.third - a.third
            val vx = tipX - a.first
            val vy = tipY - a.second
            val vz = tipZ - a.third
            val nx = uy * vz - uz * vy
            val ny = uz * vx - ux * vz
            val nz = ux * vy - uy * vx
            val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-4f)
            return Triple(nx / len, ny / len, nz / len)
        }

        fun emitSide(a: Triple<Float, Float, Float>, c: Triple<Float, Float, Float>, shade: Float) {
            val n = triNorm(a, c)
            addTri(
                a.first, a.second, a.third, uv[0], vBot,
                c.first, c.second, c.third, uv[2], vBot,
                tipX, tipY, tipZ, uMid, vTop,
                n.first, n.second, n.third,
                (r * shade).coerceIn(0f, 1f),
                (g * shade).coerceIn(0f, 1f),
                (b * shade).coerceIn(0f, 1f)
            )
        }

        emitSide(p0, p1, 1.0f)
        emitSide(p1, p2, 0.92f)
        emitSide(p2, p3, 0.88f)
        emitSide(p3, p0, 0.94f)
    }
}

/**
 * Transparent/feathered triangle builder using 12 floats per vertex:
 * [x, y, z, nx, ny, nz, u, v, r, g, b, alpha]
 * Used for smooth terrain material transitions (gravel/mud/grass) and woven rug fringes.
 */
class BlendMeshBuilder {
    private val data = ArrayList<Float>(4096)

    val vertexCount: Int get() = data.size / FLOATS_PER_VERTEX

    fun toFloatArray(): FloatArray = data.toFloatArray()

    fun addVertex(
        x: Float, y: Float, z: Float,
        nx: Float, ny: Float, nz: Float,
        u: Float, v: Float,
        r: Float, g: Float, b: Float,
        alpha: Float
    ) {
        data.add(x); data.add(y); data.add(z)
        data.add(nx); data.add(ny); data.add(nz)
        data.add(u); data.add(v)
        data.add(r); data.add(g); data.add(b)
        data.add(alpha)
    }

    fun addTri(
        x1: Float, y1: Float, z1: Float, nx1: Float, ny1: Float, nz1: Float, u1: Float, v1: Float, r1: Float, g1: Float, b1: Float, a1: Float,
        x2: Float, y2: Float, z2: Float, nx2: Float, ny2: Float, nz2: Float, u2: Float, v2: Float, r2: Float, g2: Float, b2: Float, a2: Float,
        x3: Float, y3: Float, z3: Float, nx3: Float, ny3: Float, nz3: Float, u3: Float, v3: Float, r3: Float, g3: Float, b3: Float, a3: Float
    ) {
        addVertex(x1, y1, z1, nx1, ny1, nz1, u1, v1, r1, g1, b1, a1)
        addVertex(x2, y2, z2, nx2, ny2, nz2, u2, v2, r2, g2, b2, a2)
        addVertex(x3, y3, z3, nx3, ny3, nz3, u3, v3, r3, g3, b3, a3)
    }

    fun addQuad(
        x1: Float, y1: Float, z1: Float, nx1: Float, ny1: Float, nz1: Float, u1: Float, v1: Float, r1: Float, g1: Float, b1: Float, a1: Float,
        x2: Float, y2: Float, z2: Float, nx2: Float, ny2: Float, nz2: Float, u2: Float, v2: Float, r2: Float, g2: Float, b2: Float, a2: Float,
        x3: Float, y3: Float, z3: Float, nx3: Float, ny3: Float, nz3: Float, u3: Float, v3: Float, r3: Float, g3: Float, b3: Float, a3: Float,
        x4: Float, y4: Float, z4: Float, nx4: Float, ny4: Float, nz4: Float, u4: Float, v4: Float, r4: Float, g4: Float, b4: Float, a4: Float
    ) {
        addTri(
            x1, y1, z1, nx1, ny1, nz1, u1, v1, r1, g1, b1, a1,
            x2, y2, z2, nx2, ny2, nz2, u2, v2, r2, g2, b2, a2,
            x3, y3, z3, nx3, ny3, nz3, u3, v3, r3, g3, b3, a3
        )
        addTri(
            x1, y1, z1, nx1, ny1, nz1, u1, v1, r1, g1, b1, a1,
            x3, y3, z3, nx3, ny3, nz3, u3, v3, r3, g3, b3, a3,
            x4, y4, z4, nx4, ny4, nz4, u4, v4, r4, g4, b4, a4
        )
    }

    companion object {
        const val FLOATS_PER_VERTEX = 12
    }
}

/**
 * Multi-material world builder that accumulates triangles into per-texture VBO buckets
 * with world-scaled GL_REPEAT UVs for architectural surfaces and exact [0..1] UVs for
 * rugs and gallery paintings, plus feathered alpha-blend buckets for organic transitions.
 */
class MultiMaterialMeshBuilder {
    private val buckets = HashMap<Int, LowPolyMeshBuilder>(24)
    private val blendBuckets = HashMap<Int, BlendMeshBuilder>(8)

    fun bucket(materialId: Int): LowPolyMeshBuilder =
        buckets.getOrPut(materialId) { LowPolyMeshBuilder(fullTextureUvMode = true) }

    fun blendBucket(materialId: Int): BlendMeshBuilder =
        blendBuckets.getOrPut(materialId) { BlendMeshBuilder() }

    fun toBatchMap(): Map<Int, FloatArray> {
        val out = LinkedHashMap<Int, FloatArray>(buckets.size)
        for ((matId, b) in buckets) {
            if (b.vertexCount > 0) {
                out[matId] = b.toFloatArray()
            }
        }
        return out
    }

    fun toBlendBatchMap(): Map<Int, FloatArray> {
        val out = LinkedHashMap<Int, FloatArray>(blendBuckets.size)
        for ((matId, b) in blendBuckets) {
            if (b.vertexCount > 0) {
                out[matId] = b.toFloatArray()
            }
        }
        return out
    }

    fun defaultTileScaleMeters(matId: Int): Float = when (matId) {
        TextureAtlasBuilder.TILE_OAK_FLOOR -> 1.85f
        TextureAtlasBuilder.TILE_WALLPAPER -> 1.70f
        TextureAtlasBuilder.TILE_KITCHEN -> 1.60f
        TextureAtlasBuilder.TILE_BATHROOM -> 1.45f
        TextureAtlasBuilder.MAT_WASHROOM_SLATE -> 1.35f
        TextureAtlasBuilder.TILE_BASEMENT_STONE -> 1.75f
        TextureAtlasBuilder.TILE_MAHOGANY -> 1.10f
        TextureAtlasBuilder.MAT_OAK_FURNITURE -> 1.05f
        TextureAtlasBuilder.TILE_FABRIC_SOFA -> 0.85f
        TextureAtlasBuilder.TILE_FIREPLACE_BRICK -> 1.50f
        TextureAtlasBuilder.TILE_CEILING -> 2.20f
        TextureAtlasBuilder.TILE_METAL -> 0.85f
        TextureAtlasBuilder.TILE_GRANITE -> 1.00f
        TextureAtlasBuilder.TILE_FOLIAGE -> 1.90f
        TextureAtlasBuilder.MAT_BED_LINEN -> 0.95f
        TextureAtlasBuilder.MAT_ROOF_SHINGLE -> 1.15f
        TextureAtlasBuilder.MAT_BARK_PINE -> 1.10f
        TextureAtlasBuilder.MAT_GRAVEL_PATH -> 1.15f
        TextureAtlasBuilder.MAT_MUD_SOIL -> 1.45f
        TextureAtlasBuilder.MAT_BACKYARD_TERRAIN -> 1.65f
        TextureAtlasBuilder.MAT_DOOR_WOOD -> 1.10f
        TextureAtlasBuilder.MAT_DOOR_GATE -> 0.85f
        else -> 1.0f
    }

    private fun isClampedTexture(matId: Int): Boolean = when (matId) {
        TextureAtlasBuilder.TILE_RUG_RED,
        TextureAtlasBuilder.TILE_LAMP_GLOW,
        TextureAtlasBuilder.TILE_PAINTING,
        TextureAtlasBuilder.MAT_PAINTING_ADAM,
        TextureAtlasBuilder.MAT_PAINTING_MONA,
        TextureAtlasBuilder.MAT_PAINTING_PEARL,
        TextureAtlasBuilder.MAT_PAINTING_SCREAM,
        TextureAtlasBuilder.MAT_PAINTING_STARRY,
        TextureAtlasBuilder.MAT_PAINTING_NIGHT_WATCH,
        TextureAtlasBuilder.MAT_NIGHT_SKY,
        TextureAtlasBuilder.MAT_MOON_DISC,
        TextureAtlasBuilder.MAT_EXT_WINDOW_GLOW -> true
        else -> false
    }

    fun addBox(
        minX: Float, minY: Float, minZ: Float,
        maxX: Float, maxY: Float, maxZ: Float,
        r: Float, g: Float, b: Float,
        materialId: Int,
        faceShade: Float = 0.05f
    ) {
        val builder = bucket(materialId)
        if (isClampedTexture(materialId)) {
            builder.addBox(minX, minY, minZ, maxX, maxY, maxZ, r, g, b, materialId, faceShade)
        } else {
            builder.addBoxWorldUv(
                minX, minY, minZ, maxX, maxY, maxZ,
                r, g, b, defaultTileScaleMeters(materialId), faceShade
            )
        }
    }

    fun addChamferedBox(
        minX: Float, minY: Float, minZ: Float,
        maxX: Float, maxY: Float, maxZ: Float,
        bevel: Float,
        r: Float, g: Float, b: Float,
        materialId: Int,
        faceShade: Float = 0.04f,
        bevelBottom: Boolean = false,
        edgeWear: Float = 0.065f
    ) {
        val builder = bucket(materialId)
        val scale = if (isClampedTexture(materialId)) 0f else defaultTileScaleMeters(materialId)
        builder.addChamferedBox(minX, minY, minZ, maxX, maxY, maxZ, bevel, r, g, b, materialId, scale, faceShade, bevelBottom, edgeWear)
    }

    fun addThreshold(
        minX: Float, maxX: Float,
        minZ: Float, maxZ: Float,
        floorY: Float,
        height: Float = 0.014f,
        materialId: Int = TextureAtlasBuilder.TILE_MAHOGANY,
        r: Float = 0.72f, g: Float = 0.58f, b: Float = 0.48f
    ) {
        addChamferedBox(
            minX, floorY, minZ,
            maxX, floorY + height, maxZ,
            bevel = (height * 0.65f).coerceAtMost(0.012f),
            r = r, g = g, b = b,
            materialId = materialId,
            faceShade = 0.04f
        )
    }

    /**
     * Emits an X-aligned wall box whose -Z (North) and +Z (South) faces can have distinct
     * room materials (preventing Washroom or Study tiles from bleeding onto outside hallways).
     */
    fun addSplitWallBoxX(
        minX: Float, minY: Float, minZ: Float,
        maxX: Float, maxY: Float, maxZ: Float,
        northMatId: Int, northR: Float, northG: Float, northB: Float,
        southMatId: Int, southR: Float, southG: Float, southB: Float,
        trimMatId: Int = northMatId
    ) {
        if (northMatId == southMatId && northR == southR && northG == southG && northB == southB) {
            addBox(minX, minY, minZ, maxX, maxY, maxZ, northR, northG, northB, northMatId)
            return
        }
        val midZ = (minZ + maxZ) * 0.5f
        addBox(minX, minY, minZ, maxX, maxY, midZ, northR, northG, northB, northMatId)
        addBox(minX, minY, midZ, maxX, maxY, maxZ, southR, southG, southB, southMatId)
        if (trimMatId != northMatId && trimMatId != southMatId) {
            addBox(minX, minY, minZ, minX + 0.004f, maxY, maxZ, 0.8f, 0.72f, 0.65f, trimMatId)
        }
    }

    /**
     * Emits a Z-aligned wall box whose -X (West) and +X (East) faces can have distinct
     * room materials (e.g. Washroom West face in Warm Cream Marble, Foyer East face in Wallpaper).
     */
    fun addSplitWallBoxZ(
        minX: Float, minY: Float, minZ: Float,
        maxX: Float, maxY: Float, maxZ: Float,
        westMatId: Int, westR: Float, westG: Float, westB: Float,
        eastMatId: Int, eastR: Float, eastG: Float, eastB: Float
    ) {
        if (westMatId == eastMatId && westR == eastR && westG == eastG && westB == eastB) {
            addBox(minX, minY, minZ, maxX, maxY, maxZ, westR, westG, westB, westMatId)
            return
        }
        val midX = (minX + maxX) * 0.5f
        addBox(minX, minY, minZ, midX, maxY, maxZ, westR, westG, westB, westMatId)
        addBox(midX, minY, minZ, maxX, maxY, maxZ, eastR, eastG, eastB, eastMatId)
    }

    /**
     * Renders a single-sided UV-exact canvas plane facing outward along [facing]
     * ("EAST", "WEST", "NORTH", "SOUTH") so framed paintings never crop, flip, or Z-fight.
     */
    fun addPaintingCanvas(
        x0: Float, y0: Float, z0: Float,
        x1: Float, y1: Float, z1: Float,
        facing: String,
        materialId: Int
    ) {
        val b = bucket(materialId)
        when (facing) {
            "SOUTH" -> b.addQuad(
                x0, y0, z1, 0f, 1f,
                x1, y0, z1, 1f, 1f,
                x1, y1, z1, 1f, 0f,
                x0, y1, z1, 0f, 0f,
                0f, 0f, 1f, 1f, 1f, 1f
            )
            "NORTH" -> b.addQuad(
                x1, y0, z0, 0f, 1f,
                x0, y0, z0, 1f, 1f,
                x0, y1, z0, 1f, 0f,
                x1, y1, z0, 0f, 0f,
                0f, 0f, -1f, 1f, 1f, 1f
            )
            "EAST" -> b.addQuad(
                x1, y0, z1, 0f, 1f,
                x1, y0, z0, 1f, 1f,
                x1, y1, z0, 1f, 0f,
                x1, y1, z1, 0f, 0f,
                1f, 0f, 0f, 1f, 1f, 1f
            )
            else -> b.addQuad( // "WEST"
                x0, y0, z0, 0f, 1f,
                x0, y0, z1, 1f, 1f,
                x0, y1, z1, 1f, 0f,
                x0, y1, z0, 0f, 0f,
                -1f, 0f, 0f, 1f, 1f, 1f
            )
        }
    }

    fun addCylinder(
        cx: Float, bottomY: Float, cz: Float,
        radius: Float, height: Float,
        segments: Int = 10,
        r: Float, g: Float, b: Float,
        materialId: Int
    ) {
        bucket(materialId).addCylinder(cx, bottomY, cz, radius, height, segments, r, g, b, materialId)
    }

    fun addTaperedCylinder(
        cx: Float, bottomY: Float, cz: Float,
        radiusBottom: Float, radiusTop: Float, height: Float,
        segments: Int = 10,
        r: Float, g: Float, b: Float,
        materialId: Int
    ) {
        bucket(materialId).addTaperedCylinder(cx, bottomY, cz, radiusBottom, radiusTop, height, segments, r, g, b, materialId)
    }

    fun addRoundedDome(
        cx: Float, bottomY: Float, cz: Float,
        rx: Float, ry: Float, rz: Float,
        rings: Int = 4,
        segments: Int = 10,
        r: Float, g: Float, b: Float,
        materialId: Int
    ) {
        bucket(materialId).addRoundedDome(cx, bottomY, cz, rx, ry, rz, rings, segments, r, g, b, materialId)
    }

    fun addOrientedBox(
        cx: Float, cy: Float, cz: Float,
        hx: Float, hy: Float, hz: Float,
        yawDeg: Float = 0f,
        pitchDeg: Float = 0f,
        rollDeg: Float = 0f,
        r: Float, g: Float, b: Float,
        materialId: Int
    ) {
        bucket(materialId).addOrientedBox(cx, cy, cz, hx, hy, hz, yawDeg, pitchDeg, rollDeg, r, g, b, materialId)
    }

    /**
     * Builds an A-frame shingled pitched gable roof centered at (cx, eaveY, cz)
     * with ridge running along Z (left/right slopes along -X/+X) and enclosed timber gable ends.
     */
    fun addPitchedGableRoof(
        cx: Float,
        eaveY: Float,
        cz: Float,
        halfW: Float,
        halfD: Float,
        ridgeHeight: Float,
        roofMatId: Int,
        gableMatId: Int,
        roofTint: Triple<Float, Float, Float> = Triple(0.88f, 0.84f, 0.82f),
        gableTint: Triple<Float, Float, Float> = Triple(0.76f, 0.62f, 0.50f)
    ) {
        val ridgeY = eaveY + ridgeHeight
        val minX = cx - halfW
        val maxX = cx + halfW
        val minZ = cz - halfD
        val maxZ = cz + halfD
        val slopeLen = sqrt(halfW * halfW + ridgeHeight * ridgeHeight).coerceAtLeast(0.1f)
        val nxSlope = ridgeHeight / slopeLen
        val nySlope = halfW / slopeLen
        val uSpan = (halfD * 2f) / defaultTileScaleMeters(roofMatId)
        val vSpan = slopeLen / defaultTileScaleMeters(roofMatId)

        val rb = bucket(roofMatId)
        val (rr, rg, rbl) = roofTint
        // West (-X) outward slope & underside
        rb.addQuad(
            minX, eaveY, minZ, 0f, vSpan,
            minX, eaveY, maxZ, uSpan, vSpan,
            cx, ridgeY, maxZ, uSpan, 0f,
            cx, ridgeY, minZ, 0f, 0f,
            -nxSlope, nySlope, 0f, rr, rg, rbl
        )
        rb.addQuad(
            cx, ridgeY, minZ, 0f, 0f,
            cx, ridgeY, maxZ, uSpan, 0f,
            minX, eaveY, maxZ, uSpan, vSpan,
            minX, eaveY, minZ, 0f, vSpan,
            nxSlope, -nySlope, 0f, rr * 0.72f, rg * 0.72f, rbl * 0.72f
        )
        // East (+X) outward slope & underside
        rb.addQuad(
            maxX, eaveY, maxZ, 0f, vSpan,
            maxX, eaveY, minZ, uSpan, vSpan,
            cx, ridgeY, minZ, uSpan, 0f,
            cx, ridgeY, maxZ, 0f, 0f,
            nxSlope, nySlope, 0f, rr * 0.94f, rg * 0.94f, rbl * 0.94f
        )
        rb.addQuad(
            cx, ridgeY, maxZ, 0f, 0f,
            cx, ridgeY, minZ, uSpan, 0f,
            maxX, eaveY, minZ, uSpan, vSpan,
            maxX, eaveY, maxZ, 0f, vSpan,
            -nxSlope, -nySlope, 0f, rr * 0.72f, rg * 0.72f, rbl * 0.72f
        )

        // Closed horizontal underside soffit sealing all eave overhangs to the wall tops
        val gb = bucket(gableMatId)
        val (gr, gg, gbl) = gableTint
        val soffitY = eaveY - 0.01f
        val baseY = eaveY - 0.06f
        val uSoff = (halfW * 2f) / defaultTileScaleMeters(gableMatId)
        val vSoff = (halfD * 2f) / defaultTileScaleMeters(gableMatId)
        gb.addQuad(
            minX, soffitY, maxZ, 0f, vSoff,
            minX, soffitY, minZ, 0f, 0f,
            maxX, soffitY, minZ, uSoff, 0f,
            maxX, soffitY, maxZ, uSoff, vSoff,
            0f, -1f, 0f, gr * 0.78f, gg * 0.78f, gbl * 0.78f
        )

        // Small overhanging fascia skirt along West/East eaves and North/South gable bases
        addBox(minX, baseY, minZ, minX + 0.09f, eaveY + 0.04f, maxZ, gr * 0.80f, gg * 0.80f, gbl * 0.80f, gableMatId)
        addBox(maxX - 0.09f, baseY, minZ, maxX, eaveY + 0.04f, maxZ, gr * 0.80f, gg * 0.80f, gbl * 0.80f, gableMatId)
        addBox(minX, baseY, minZ, maxX, eaveY + 0.04f, minZ + 0.09f, gr * 0.82f, gg * 0.82f, gbl * 0.82f, gableMatId)
        addBox(minX, baseY, maxZ - 0.09f, maxX, eaveY + 0.04f, maxZ, gr * 0.82f, gg * 0.82f, gbl * 0.82f, gableMatId)

        // Double-sided gable triangular ends (North -Z & South +Z) slightly overlapping below eaveY
        val gBaseY = eaveY - 0.04f
        val zN = minZ + 0.03f
        val zS = maxZ - 0.03f
        // North (-Z) outward + inward
        gb.addTri(
            maxX - 0.03f, gBaseY, zN, 1f, 1f,
            minX + 0.03f, gBaseY, zN, 0f, 1f,
            cx, ridgeY - 0.02f, zN, 0.5f, 0f,
            0f, 0f, -1f, gr, gg, gbl
        )
        gb.addTri(
            minX + 0.03f, gBaseY, zN, 0f, 1f,
            maxX - 0.03f, gBaseY, zN, 1f, 1f,
            cx, ridgeY - 0.02f, zN, 0.5f, 0f,
            0f, 0f, 1f, gr * 0.72f, gg * 0.72f, gbl * 0.72f
        )
        // South (+Z) outward + inward
        gb.addTri(
            minX + 0.03f, gBaseY, zS, 0f, 1f,
            maxX - 0.03f, gBaseY, zS, 1f, 1f,
            cx, ridgeY - 0.02f, zS, 0.5f, 0f,
            0f, 0f, 1f, gr, gg, gbl
        )
        gb.addTri(
            maxX - 0.03f, gBaseY, zS, 1f, 1f,
            minX + 0.03f, gBaseY, zS, 0f, 1f,
            cx, ridgeY - 0.02f, zS, 0.5f, 0f,
            0f, 0f, -1f, gr * 0.72f, gg * 0.72f, gbl * 0.72f
        )
    }

    /**
     * Bakes physically grounded static corner, crevice, and under-furniture Ambient Occlusion
     * into architectural and prop vertex colors once at level build time (0.00 ms GPU cost per frame).
     */
    fun bakeWorldAmbientOcclusion(
        occluders: List<Aabb>,
        skipMaterialIds: Set<Int> = DEFAULT_AO_SKIP_MATERIALS
    ) {
        if (occluders.isEmpty()) return

        val gridMinX = -15f
        val gridMaxX = 15f
        val gridMinZ = -22f
        val gridMaxZ = 14f
        val cellCols = 30
        val cellRows = 36
        val grid = arrayOfNulls<IntArray>(cellCols * cellRows)
        val cellLists = HashMap<Int, ArrayList<Int>>(256)

        val validIndices = ArrayList<Int>(occluders.size)
        for (i in occluders.indices) {
            val b = occluders[i]
            // Ignore ultra-thin micro slabs and sky/horizon boxes
            if ((b.maxY - b.minY) < 0.03f && (b.maxX - b.minX) < 0.05f && (b.maxZ - b.minZ) < 0.05f) continue
            validIndices.add(i)
            val c0 = ((b.minX - 0.50f - gridMinX)).toInt().coerceIn(0, cellCols - 1)
            val c1 = ((b.maxX + 0.50f - gridMinX)).toInt().coerceIn(0, cellCols - 1)
            val r0 = ((b.minZ - 0.50f - gridMinZ)).toInt().coerceIn(0, cellRows - 1)
            val r1 = ((b.maxZ + 0.50f - gridMinZ)).toInt().coerceIn(0, cellRows - 1)
            for (r in r0..r1) {
                val rowOff = r * cellCols
                for (c in c0..c1) {
                    cellLists.getOrPut(rowOff + c) { ArrayList(8) }.add(i)
                }
            }
        }
        for ((cellIdx, list) in cellLists) {
            grid[cellIdx] = list.toIntArray()
        }
        if (validIndices.isEmpty()) return

        val visitedStamp = IntArray(occluders.size)
        var stamp = 0
        val radius = 0.48f
        val radiusSq = radius * radius

        for ((matId, builder) in buckets) {
            if (matId in skipMaterialIds) continue
            val data = builder.rawData()
            val count = data.size
            var idx = 0
            while (idx + 10 < count) {
                val vx = data[idx]
                val vy = data[idx + 1]
                val vz = data[idx + 2]
                val nx = data[idx + 3]
                val ny = data[idx + 4]
                val nz = data[idx + 5]

                // Outside main manor + backyard grid skips spatial AO
                if (vx < gridMinX || vx > gridMaxX || vz < gridMinZ || vz > gridMaxZ) {
                    idx += LowPolyMeshBuilder.FLOATS_PER_VERTEX
                    continue
                }

                val c = (vx - gridMinX).toInt().coerceIn(0, cellCols - 1)
                val r = (vz - gridMinZ).toInt().coerceIn(0, cellRows - 1)
                val candidates = grid[r * cellCols + c]
                if (candidates != null && candidates.isNotEmpty()) {
                    stamp++
                    if (stamp == Int.MAX_VALUE) {
                        visitedStamp.fill(0)
                        stamp = 1
                    }

                    val px = vx + nx * 0.075f
                    val py = vy + ny * 0.075f
                    val pz = vz + nz * 0.075f
                    var cornerOcc = 0f
                    var underOcc = 0f

                    for (k in candidates.indices) {
                        val bIdx = candidates[k]
                        if (visitedStamp[bIdx] == stamp) continue
                        visitedStamp[bIdx] = stamp

                        val b = occluders[bIdx]
                        if (vy < b.minY - 0.65f || vy > b.maxY + 0.48f) continue

                        // Anti-self-occlusion check: box must extend strictly in front of vertex tangent plane
                        val ex = if (nx >= 0f) b.maxX else b.minX
                        val ey = if (ny >= 0f) b.maxY else b.minY
                        val ez = if (nz >= 0f) b.maxZ else b.minZ
                        val maxProj = (ex - vx) * nx + (ey - vy) * ny + (ez - vz) * nz
                        if (maxProj <= 0.045f) continue

                        // Under-furniture / overhang vertical contact shadow onto upward surfaces
                        if (ny > 0.55f &&
                            vx >= b.minX - 0.14f && vx <= b.maxX + 0.14f &&
                            vz >= b.minZ - 0.14f && vz <= b.maxZ + 0.14f
                        ) {
                            val gap = b.minY - vy
                            if (gap in 0.06f..0.85f && (b.maxY - b.minY) > 0.04f) {
                                val wVert = 1f - ((gap - 0.06f) / 0.79f)
                                underOcc = maxOf(underOcc, 0.34f * wVert)
                            }
                        }

                        // Corner & wall-seam crevice proximity around lifted probe p
                        val cx = px.coerceIn(b.minX, b.maxX)
                        val cy = py.coerceIn(b.minY, b.maxY)
                        val cz = pz.coerceIn(b.minZ, b.maxZ)
                        val dx = cx - px
                        val dy = cy - py
                        val dz = cz - pz
                        val dSq = dx * dx + dy * dy + dz * dz
                        if (dSq < radiusSq) {
                            val inFront = (cx - vx) * nx + (cy - vy) * ny + (cz - vz) * nz
                            if (inFront >= -0.025f) {
                                val occWeight = if (dSq < 1e-5f) {
                                    0.72f
                                } else {
                                    val d = sqrt(dSq)
                                    val wDist = 1f - (d / radius)
                                    val nDot = ((dx * nx + dy * ny + dz * nz) / d).coerceIn(0f, 1f)
                                    wDist * wDist * (0.45f + 0.55f * nDot)
                                }
                                cornerOcc = minOf(0.40f, cornerOcc + occWeight * 0.24f)
                            }
                        }
                    }

                    val totalOcc = minOf(0.46f, cornerOcc + underOcc)
                    if (totalOcc > 0.002f) {
                        val ao = (1f - totalOcc).coerceIn(0.54f, 1f)
                        val aoR = ao * (1f - 0.04f * totalOcc)
                        val aoG = ao * (1f - 0.02f * totalOcc)
                        val aoB = ao
                        data[idx + 8] = (data[idx + 8] * aoR).coerceIn(0f, 1f)
                        data[idx + 9] = (data[idx + 9] * aoG).coerceIn(0f, 1f)
                        data[idx + 10] = (data[idx + 10] * aoB).coerceIn(0f, 1f)
                    }
                }
                idx += LowPolyMeshBuilder.FLOATS_PER_VERTEX
            }
        }
    }

    companion object {
        val DEFAULT_AO_SKIP_MATERIALS: Set<Int> = setOf(
            TextureAtlasBuilder.TILE_LAMP_GLOW,
            TextureAtlasBuilder.MAT_EXT_WINDOW_GLOW,
            TextureAtlasBuilder.MAT_NIGHT_SKY,
            TextureAtlasBuilder.MAT_MOON_DISC,
            TextureAtlasBuilder.MAT_BACKYARD_TERRAIN,
            TextureAtlasBuilder.TILE_PAINTING,
            TextureAtlasBuilder.MAT_PAINTING_ADAM,
            TextureAtlasBuilder.MAT_PAINTING_MONA,
            TextureAtlasBuilder.MAT_PAINTING_PEARL,
            TextureAtlasBuilder.MAT_PAINTING_SCREAM,
            TextureAtlasBuilder.MAT_PAINTING_STARRY,
            TextureAtlasBuilder.MAT_PAINTING_NIGHT_WATCH
        )
    }
}
