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

    val vertexCount: Int get() = data.size / 11

    fun toFloatArray(): FloatArray = data.toFloatArray()

    fun addTri(
        x1: Float, y1: Float, z1: Float, u1: Float, v1: Float,
        x2: Float, y2: Float, z2: Float, u2: Float, v2: Float,
        x3: Float, y3: Float, z3: Float, u3: Float, v3: Float,
        nx: Float, ny: Float, nz: Float,
        r: Float, g: Float, b: Float
    ) {
        data.add(x1); data.add(y1); data.add(z1); data.add(nx); data.add(ny); data.add(nz); data.add(u1); data.add(v1); data.add(r); data.add(g); data.add(b)
        data.add(x2); data.add(y2); data.add(z2); data.add(nx); data.add(ny); data.add(nz); data.add(u2); data.add(v2); data.add(r); data.add(g); data.add(b)
        data.add(x3); data.add(y3); data.add(z3); data.add(nx); data.add(ny); data.add(nz); data.add(u3); data.add(v3); data.add(r); data.add(g); data.add(b)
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
        val wx = (maxX - minX) * inv
        val wy = (maxY - minY) * inv
        val wz = (maxZ - minZ) * inv
        val uvTop = floatArrayOf(minX * inv, minZ * inv, maxX * inv, maxZ * inv)
        val uvFront = floatArrayOf(0f, 0f, wx, wy)
        val uvSide = floatArrayOf(0f, 0f, wz, wy)
        addUvBox(
            minX, minY, minZ, maxX, maxY, maxZ,
            r, g, b, faceShade,
            uvFront = uvFront, uvBack = uvFront,
            uvLeft = uvSide, uvRight = uvSide,
            uvTop = uvTop, uvBottom = uvTop
        )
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
 * Multi-material world builder that accumulates triangles into per-texture VBO buckets
 * with world-scaled GL_REPEAT UVs for architectural surfaces and exact [0..1] UVs for
 * rugs, doors, and gallery paintings.
 */
class MultiMaterialMeshBuilder {
    private val buckets = HashMap<Int, LowPolyMeshBuilder>(24)

    fun bucket(materialId: Int): LowPolyMeshBuilder =
        buckets.getOrPut(materialId) { LowPolyMeshBuilder(fullTextureUvMode = true) }

    fun toBatchMap(): Map<Int, FloatArray> {
        val out = LinkedHashMap<Int, FloatArray>(buckets.size)
        for ((matId, b) in buckets) {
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
        TextureAtlasBuilder.MAT_DOOR_WOOD,
        TextureAtlasBuilder.MAT_DOOR_GATE,
        TextureAtlasBuilder.MAT_NIGHT_SKY,
        TextureAtlasBuilder.MAT_MOON_DISC -> true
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

        // Gable triangular ends (North -Z & South +Z)
        val gb = bucket(gableMatId)
        val (gr, gg, gbl) = gableTint
        gb.addTri(
            maxX - 0.03f, eaveY, minZ + 0.03f, 1f, 1f,
            minX + 0.03f, eaveY, minZ + 0.03f, 0f, 1f,
            cx, ridgeY - 0.02f, minZ + 0.03f, 0.5f, 0f,
            0f, 0f, -1f, gr, gg, gbl
        )
        gb.addTri(
            minX + 0.03f, eaveY, maxZ - 0.03f, 0f, 1f,
            maxX - 0.03f, eaveY, maxZ - 0.03f, 1f, 1f,
            cx, ridgeY - 0.02f, maxZ - 0.03f, 0.5f, 0f,
            0f, 0f, 1f, gr, gg, gbl
        )
    }
}
