package com.example.game.render

import android.content.Context
import android.util.Log
import java.io.BufferedReader
import java.io.InputStreamReader
import kotlin.math.sqrt

/**
 * Lightweight Wavefront .obj parser producing interleaved 11-float arrays:
 * [x, y, z, nx, ny, nz, u, v, r, g, b] matching HouseShader & LowPolyMeshBuilder.
 * Supports vertex-colored .obj exports (`v x y z r g b`), `vt u v`, `vn nx ny nz`,
 * and arbitrary polygon faces (fan-triangulated).
 */
object ObjMeshLoader {
    private const val TAG = "ObjMeshLoader"
    private val WHITESPACE_REGEX = Regex("\\s+")

    fun loadAsset(
        context: Context?,
        assetPath: String,
        targetHeight: Float? = null,
        tintR: Float = 1f,
        tintG: Float = 1f,
        tintB: Float = 1f
    ): FloatArray? {
        if (context == null) return null
        return try {
            context.assets.open(assetPath).use { stream ->
                parseStream(stream, targetHeight, tintR, tintG, tintB)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to load asset $assetPath: ${t.message}")
            null
        }
    }

    internal fun parseStream(
        stream: java.io.InputStream,
        targetHeight: Float? = null,
        tintR: Float = 1f,
        tintG: Float = 1f,
        tintB: Float = 1f
    ): FloatArray? {
        val positions = ArrayList<Float>(1024) // x,y,z
        val colors = ArrayList<Float>(1024)    // r,g,b
        val texCoords = ArrayList<Float>(512)  // u,v
        val normals = ArrayList<Float>(1024)   // nx,ny,nz
        val out = ArrayList<Float>(4096)

        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var minZ = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var maxZ = Float.NEGATIVE_INFINITY

        val reader = BufferedReader(InputStreamReader(stream))
        while (true) {
            val rawLine = reader.readLine() ?: break
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith('#')) continue
            val parts = line.split(WHITESPACE_REGEX)
            when (parts[0]) {
                "v" -> if (parts.size >= 4) {
                    val x = parts[1].toFloatOrNull() ?: 0f
                    val y = parts[2].toFloatOrNull() ?: 0f
                    val z = parts[3].toFloatOrNull() ?: 0f
                    val r = if (parts.size >= 7) parts[4].toFloatOrNull() ?: 0.85f else 0.85f
                    val g = if (parts.size >= 7) parts[5].toFloatOrNull() ?: 0.85f else 0.85f
                    val b = if (parts.size >= 7) parts[6].toFloatOrNull() ?: 0.85f else 0.85f
                    positions.add(x); positions.add(y); positions.add(z)
                    colors.add(r * tintR); colors.add(g * tintG); colors.add(b * tintB)
                    if (x < minX) minX = x; if (x > maxX) maxX = x
                    if (y < minY) minY = y; if (y > maxY) maxY = y
                    if (z < minZ) minZ = z; if (z > maxZ) maxZ = z
                }
                "vt" -> if (parts.size >= 3) {
                    texCoords.add(parts[1].toFloatOrNull() ?: 0f)
                    texCoords.add(parts[2].toFloatOrNull() ?: 0f)
                }
                "vn" -> if (parts.size >= 4) {
                    normals.add(parts[1].toFloatOrNull() ?: 0f)
                    normals.add(parts[2].toFloatOrNull() ?: 1f)
                    normals.add(parts[3].toFloatOrNull() ?: 0f)
                }
                "f" -> if (parts.size >= 4) {
                    val vCount = positions.size / 3
                    val vtCount = texCoords.size / 2
                    val vnCount = normals.size / 3
                    val faceVerts = ArrayList<Triple<Int, Int, Int>>(parts.size - 1)
                    for (i in 1 until parts.size) {
                        val sub = parts[i].split('/')
                        val vi = resolveIndex(sub.getOrNull(0)?.toIntOrNull() ?: 0, vCount)
                        val vti = resolveIndex(sub.getOrNull(1)?.toIntOrNull() ?: 0, vtCount)
                        val vni = resolveIndex(sub.getOrNull(2)?.toIntOrNull() ?: 0, vnCount)
                        if (vi >= 0) faceVerts.add(Triple(vi, vti, vni))
                    }
                    for (i in 1 until faceVerts.size - 1) {
                        emitTri(
                            out, positions, colors, texCoords, normals,
                            faceVerts[0], faceVerts[i], faceVerts[i + 1]
                        )
                    }
                }
            }
        }

        if (out.isEmpty()) return null
        val arr = out.toFloatArray()
        if (targetHeight != null && maxY > minY + 1e-4f) {
            val scale = targetHeight / (maxY - minY)
            val cx = 0.5f * (minX + maxX)
            val cz = 0.5f * (minZ + maxZ)
            var idx = 0
            while (idx < arr.size) {
                arr[idx] = (arr[idx] - cx) * scale
                arr[idx + 1] = (arr[idx + 1] - minY) * scale
                arr[idx + 2] = (arr[idx + 2] - cz) * scale
                idx += LowPolyMeshBuilder.FLOATS_PER_VERTEX
            }
        }
        return arr
    }

    private fun resolveIndex(raw: Int, count: Int): Int {
        if (raw == 0 || count == 0) return -1
        return if (raw > 0) (raw - 1).coerceIn(0, count - 1)
        else (count + raw).coerceIn(0, count - 1)
    }

    private fun emitTri(
        out: ArrayList<Float>,
        pos: ArrayList<Float>,
        col: ArrayList<Float>,
        tex: ArrayList<Float>,
        nrm: ArrayList<Float>,
        a: Triple<Int, Int, Int>,
        b: Triple<Int, Int, Int>,
        c: Triple<Int, Int, Int>
    ) {
        val ax = pos[a.first * 3]; val ay = pos[a.first * 3 + 1]; val az = pos[a.first * 3 + 2]
        val bx = pos[b.first * 3]; val by = pos[b.first * 3 + 1]; val bz = pos[b.first * 3 + 2]
        val cx = pos[c.first * 3]; val cy = pos[c.first * 3 + 1]; val cz = pos[c.first * 3 + 2]

        // Fallback face normal when vertex normals are absent
        val e1x = bx - ax; val e1y = by - ay; val e1z = bz - az
        val e2x = cx - ax; val e2y = cy - ay; val e2z = cz - az
        var fnx = e1y * e2z - e1z * e2y
        var fny = e1z * e2x - e1x * e2z
        var fnz = e1x * e2y - e1y * e2x
        val flen = sqrt(fnx * fnx + fny * fny + fnz * fnz).coerceAtLeast(1e-6f)
        fnx /= flen; fny /= flen; fnz /= flen

        emitVert(out, pos, col, tex, nrm, a, fnx, fny, fnz)
        emitVert(out, pos, col, tex, nrm, b, fnx, fny, fnz)
        emitVert(out, pos, col, tex, nrm, c, fnx, fny, fnz)
    }

    private fun emitVert(
        out: ArrayList<Float>,
        pos: ArrayList<Float>,
        col: ArrayList<Float>,
        tex: ArrayList<Float>,
        nrm: ArrayList<Float>,
        idx: Triple<Int, Int, Int>,
        fnx: Float,
        fny: Float,
        fnz: Float
    ) {
        val vi = idx.first * 3
        val x = pos[vi]; val y = pos[vi + 1]; val z = pos[vi + 2]
        out.add(x); out.add(y); out.add(z)

        if (idx.third >= 0) {
            val ni = idx.third * 3
            var nx = nrm[ni]; var ny = nrm[ni + 1]; var nz = nrm[ni + 2]
            val nl = sqrt(nx * nx + ny * ny + nz * nz)
            if (nl > 1e-4f) {
                nx /= nl; ny /= nl; nz /= nl
                out.add(nx); out.add(ny); out.add(nz)
            } else {
                out.add(fnx); out.add(fny); out.add(fnz)
            }
        } else {
            out.add(fnx); out.add(fny); out.add(fnz)
        }

        if (idx.second >= 0) {
            val ti = idx.second * 2
            out.add(tex[ti]); out.add(tex[ti + 1])
        } else {
            // Simple planar fallback UV so textured shaders never sample NaN
            out.add((x + z) * 2.5f); out.add(y * 2.5f)
        }

        out.add(col[vi]); out.add(col[vi + 1]); out.add(col[vi + 2])
    }
}
