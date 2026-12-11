package com.example.game.render

import com.example.game.model.Aabb
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Builds outward-CCW UV-textured low-poly triangle vertex arrays:
 * Stride = 11 floats per vertex: [x, y, z, nx, ny, nz, u, v, r, g, b]
 */
class LowPolyMeshBuilder {
    private val data = ArrayList<Float>(32768)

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

            // Outward CCW winding: (a1, bot) -> (a0, bot) -> (a0, top) -> (a1, top)
            addQuad(
                x1b, bottomY, z1b, u1, uv[3],
                x0b, bottomY, z0b, u0, uv[3],
                x0t, topY, z0t, u0, uv[1],
                x1t, topY, z1t, u1, uv[1],
                nx, nyTilt, nz, r, g, b
            )

            // Bottom cap (outward -Y)
            if (rxBot > 0.004f && rzBot > 0.004f) {
                addTri(
                    cx, bottomY, cz, (uv[0] + uv[2]) * 0.5f, (uv[1] + uv[3]) * 0.5f,
                    x0b, bottomY, z0b, u0, uv[3],
                    x1b, bottomY, z1b, u1, uv[3],
                    0f, -1f, 0f,
                    (r * 0.85f), (g * 0.85f), (b * 0.85f)
                )
            }

            // Top cap (outward +Y)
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
}
