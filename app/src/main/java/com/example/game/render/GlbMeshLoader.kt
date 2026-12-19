package com.example.game.render

import android.content.Context
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

/**
 * Loaded glTF 2.0 binary (.glb) mesh ready for HouseRenderer VBO upload:
 * [vertices] uses the 11-float stride [x, y, z, nx, ny, nz, u, v, r, g, b],
 * and [baseColorImageBytes] holds the embedded base-color image (JPEG/PNG) if present.
 */
data class LoadedGlbMesh(
    val vertices: FloatArray,
    val baseColorImageBytes: ByteArray?
)

/**
 * Lightweight glTF 2.0 Binary (.glb) loader supporting scene/node transforms,
 * indexed/non-indexed triangle meshes, normals, TEXCOORD_0, baseColorFactor / COLOR_0,
 * and embedded PBR baseColorTexture extraction.
 */
object GlbMeshLoader {
    private const val TAG = "GlbMeshLoader"
    private const val GLB_MAGIC = 0x46546C67 // "glTF"
    private const val CHUNK_JSON = 0x4E4F534A // "JSON"
    private const val CHUNK_BIN = 0x004E4942  // "BIN\0"

    fun loadAsset(
        context: Context?,
        assetPath: String,
        targetMaxDim: Float? = null,
        tintR: Float = 1f,
        tintG: Float = 1f,
        tintB: Float = 1f
    ): LoadedGlbMesh? {
        if (context == null) return null
        return try {
            context.assets.open(assetPath).use { stream ->
                parseStream(stream, targetMaxDim, tintR, tintG, tintB)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to load GLB asset $assetPath: ${t.message}")
            null
        }
    }

    internal fun parseStream(
        stream: InputStream,
        targetMaxDim: Float? = null,
        tintR: Float = 1f,
        tintG: Float = 1f,
        tintB: Float = 1f
    ): LoadedGlbMesh? {
        val allBytes = stream.readBytes()
        if (allBytes.size < 20) return null
        val header = ByteBuffer.wrap(allBytes).order(ByteOrder.LITTLE_ENDIAN)
        val magic = header.int
        val version = header.int
        val totalLen = header.int
        if (magic != GLB_MAGIC || version != 2 || totalLen > allBytes.size) return null

        var jsonText: String? = null
        var binData: ByteArray? = null
        var offset = 12
        while (offset + 8 <= totalLen) {
            header.position(offset)
            val chunkLen = header.int
            val chunkType = header.int
            val dataStart = offset + 8
            if (chunkLen < 0 || dataStart > allBytes.size || chunkLen > allBytes.size - dataStart) break
            val dataEnd = dataStart + chunkLen
            if (chunkType == CHUNK_JSON) {
                jsonText = String(allBytes, dataStart, dataEnd - dataStart, Charsets.UTF_8)
            } else if (chunkType == CHUNK_BIN) {
                binData = allBytes.copyOfRange(dataStart, dataEnd)
            }
            offset = dataEnd
        }
        val gltf = jsonText?.let { JSONObject(it) } ?: return null
        val bin = binData ?: return null
        val binBuf = ByteBuffer.wrap(bin).order(ByteOrder.LITTLE_ENDIAN)

        val accessors = gltf.optJSONArray("accessors") ?: return null
        val bufferViews = gltf.optJSONArray("bufferViews") ?: return null
        val meshes = gltf.optJSONArray("meshes") ?: return null
        val materials = gltf.optJSONArray("materials")
        val textures = gltf.optJSONArray("textures")
        val images = gltf.optJSONArray("images")
        val nodes = gltf.optJSONArray("nodes")
        val scenes = gltf.optJSONArray("scenes")

        val out = FloatGrowableBuffer(16384)
        var embeddedBaseColorBytes: ByteArray? = null

        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var minZ = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var maxZ = Float.NEGATIVE_INFINITY

        fun recordBounds(x: Float, y: Float, z: Float) {
            if (x < minX) minX = x; if (x > maxX) maxX = x
            if (y < minY) minY = y; if (y > maxY) maxY = y
            if (z < minZ) minZ = z; if (z > maxZ) maxZ = z
        }

        fun extractImageBytes(imgIdx: Int): ByteArray? {
            val imgObj = images?.optJSONObject(imgIdx) ?: return null
            val bvIdx = imgObj.optInt("bufferView", -1)
            if (bvIdx < 0) return null
            val bv = bufferViews.optJSONObject(bvIdx) ?: return null
            val bvOff = bv.optInt("byteOffset", 0)
            val bvLen = bv.optInt("byteLength", 0)
            if (bvOff < 0 || bvLen <= 0 || bvOff + bvLen > bin.size) return null
            return bin.copyOfRange(bvOff, bvOff + bvLen)
        }

        fun emitMesh(meshIdx: Int, worldMat: FloatArray) {
            val meshObj = meshes.optJSONObject(meshIdx) ?: return
            val prims = meshObj.optJSONArray("primitives") ?: return
            for (p in 0 until prims.length()) {
                val prim = prims.optJSONObject(p) ?: continue
                val mode = prim.optInt("mode", 4) // 4 = TRIANGLES
                if (mode != 4) continue

                val attrs = prim.optJSONObject("attributes") ?: continue
                val posAccIdx = attrs.optInt("POSITION", -1)
                if (posAccIdx < 0) continue
                val nrmAccIdx = attrs.optInt("NORMAL", -1)
                val uvAccIdx = attrs.optInt("TEXCOORD_0", -1)
                val colAccIdx = attrs.optInt("COLOR_0", -1)
                val idxAccIdx = prim.optInt("indices", -1)

                var matR = tintR
                var matG = tintG
                var matB = tintB
                val matIdx = prim.optInt("material", -1)
                if (matIdx >= 0 && materials != null) {
                    val matObj = materials.optJSONObject(matIdx)
                    val pbr = matObj?.optJSONObject("pbrMetallicRoughness")
                    val factor = pbr?.optJSONArray("baseColorFactor")
                    if (factor != null && factor.length() >= 3) {
                        matR *= factor.optDouble(0, 1.0).toFloat()
                        matG *= factor.optDouble(1, 1.0).toFloat()
                        matB *= factor.optDouble(2, 1.0).toFloat()
                    }
                    if (embeddedBaseColorBytes == null) {
                        val texRef = pbr?.optJSONObject("baseColorTexture")
                        if (texRef != null && textures != null) {
                            val texIdx = texRef.optInt("index", -1)
                            val srcIdx = textures.optJSONObject(texIdx)?.optInt("source", -1) ?: -1
                            if (srcIdx >= 0) {
                                embeddedBaseColorBytes = extractImageBytes(srcIdx)
                            }
                        }
                    }
                }

                val posData = readVecArray(accessors, bufferViews, binBuf, posAccIdx, 3) ?: continue
                val vCount = posData.size / 3
                val nrmData = if (nrmAccIdx >= 0) readVecArray(accessors, bufferViews, binBuf, nrmAccIdx, 3) else null
                val uvData = if (uvAccIdx >= 0) readVecArray(accessors, bufferViews, binBuf, uvAccIdx, 2) else null
                val colData = if (colAccIdx >= 0) readColorArray(accessors, bufferViews, binBuf, colAccIdx) else null

                val indices = if (idxAccIdx >= 0) {
                    readIndices(accessors, bufferViews, binBuf, idxAccIdx)
                } else {
                    IntArray(vCount) { it }
                } ?: continue

                // Pre-transform positions & normals for this primitive
                val txPos = FloatArray(vCount * 3)
                val txNrm = if (nrmData != null) FloatArray(vCount * 3) else null
                for (vi in 0 until vCount) {
                    val x = posData[vi * 3]
                    val y = posData[vi * 3 + 1]
                    val z = posData[vi * 3 + 2]
                    val wx = worldMat[0] * x + worldMat[4] * y + worldMat[8] * z + worldMat[12]
                    val wy = worldMat[1] * x + worldMat[5] * y + worldMat[9] * z + worldMat[13]
                    val wz = worldMat[2] * x + worldMat[6] * y + worldMat[10] * z + worldMat[14]
                    txPos[vi * 3] = wx
                    txPos[vi * 3 + 1] = wy
                    txPos[vi * 3 + 2] = wz
                    recordBounds(wx, wy, wz)

                    if (nrmData != null && txNrm != null) {
                        val nx = nrmData[vi * 3]
                        val ny = nrmData[vi * 3 + 1]
                        val nz = nrmData[vi * 3 + 2]
                        var rnx = worldMat[0] * nx + worldMat[4] * ny + worldMat[8] * nz
                        var rny = worldMat[1] * nx + worldMat[5] * ny + worldMat[9] * nz
                        var rnz = worldMat[2] * nx + worldMat[6] * ny + worldMat[10] * nz
                        val len = sqrt(rnx * rnx + rny * rny + rnz * rnz).coerceAtLeast(1e-5f)
                        txNrm[vi * 3] = rnx / len
                        txNrm[vi * 3 + 1] = rny / len
                        txNrm[vi * 3 + 2] = rnz / len
                    }
                }

                var t = 0
                while (t + 2 < indices.size) {
                    val i0 = indices[t]
                    val i1 = indices[t + 1]
                    val i2 = indices[t + 2]
                    t += 3
                    if (i0 !in 0 until vCount || i1 !in 0 until vCount || i2 !in 0 until vCount) continue

                    // Face normal fallback
                    val ax = txPos[i0 * 3]; val ay = txPos[i0 * 3 + 1]; val az = txPos[i0 * 3 + 2]
                    val bx = txPos[i1 * 3]; val by = txPos[i1 * 3 + 1]; val bz = txPos[i1 * 3 + 2]
                    val cx = txPos[i2 * 3]; val cy = txPos[i2 * 3 + 1]; val cz = txPos[i2 * 3 + 2]
                    val e1x = bx - ax; val e1y = by - ay; val e1z = bz - az
                    val e2x = cx - ax; val e2y = cy - ay; val e2z = cz - az
                    var fnx = e1y * e2z - e1z * e2y
                    var fny = e1z * e2x - e1x * e2z
                    var fnz = e1x * e2y - e1y * e2x
                    val flen = sqrt(fnx * fnx + fny * fny + fnz * fnz).coerceAtLeast(1e-6f)
                    fnx /= flen; fny /= flen; fnz /= flen

                    fun emitVert(vi: Int) {
                        out.add(txPos[vi * 3])
                        out.add(txPos[vi * 3 + 1])
                        out.add(txPos[vi * 3 + 2])

                        if (txNrm != null) {
                            out.add(txNrm[vi * 3])
                            out.add(txNrm[vi * 3 + 1])
                            out.add(txNrm[vi * 3 + 2])
                        } else {
                            out.add(fnx); out.add(fny); out.add(fnz)
                        }

                        if (uvData != null) {
                            out.add(uvData[vi * 2])
                            out.add(uvData[vi * 2 + 1])
                        } else {
                            out.add((txPos[vi * 3] + txPos[vi * 3 + 2]) * 2.5f)
                            out.add(txPos[vi * 3 + 1] * 2.5f)
                        }

                        if (colData != null) {
                            out.add(colData[vi * 3] * matR)
                            out.add(colData[vi * 3 + 1] * matG)
                            out.add(colData[vi * 3 + 2] * matB)
                        } else {
                            out.add(matR)
                            out.add(matG)
                            out.add(matB)
                        }
                    }

                    emitVert(i0)
                    emitVert(i1)
                    emitVert(i2)
                }
            }
        }

        fun traverseNode(nodeIdx: Int, parentMat: FloatArray) {
            val node = nodes?.optJSONObject(nodeIdx) ?: return
            val localMat = buildNodeMatrix(node)
            val worldMat = multiplyMat4(parentMat, localMat)
            val meshIdx = node.optInt("mesh", -1)
            if (meshIdx >= 0) {
                emitMesh(meshIdx, worldMat)
            }
            val children = node.optJSONArray("children")
            if (children != null) {
                for (c in 0 until children.length()) {
                    traverseNode(children.optInt(c, -1), worldMat)
                }
            }
        }

        val identity = floatArrayOf(
            1f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f,
            0f, 0f, 1f, 0f,
            0f, 0f, 0f, 1f
        )

        if (scenes != null && scenes.length() > 0 && nodes != null) {
            val sceneIdx = gltf.optInt("scene", 0).coerceIn(0, scenes.length() - 1)
            val sceneNodes = scenes.optJSONObject(sceneIdx)?.optJSONArray("nodes")
            if (sceneNodes != null) {
                for (i in 0 until sceneNodes.length()) {
                    traverseNode(sceneNodes.optInt(i, -1), identity)
                }
            }
        }
        if (out.isEmpty()) {
            for (m in 0 until meshes.length()) {
                emitMesh(m, identity)
            }
        }

        if (out.isEmpty()) return null
        val arr = out.toFloatArray()

        if (maxX > minX || maxY > minY || maxZ > minZ) {
            val spanX = maxX - minX
            val spanY = maxY - minY
            val spanZ = maxZ - minZ
            val maxSpan = maxOf(spanX, maxOf(spanY, spanZ)).coerceAtLeast(1e-4f)
            val scale = if (targetMaxDim != null) targetMaxDim / maxSpan else 1f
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

        return LoadedGlbMesh(vertices = arr, baseColorImageBytes = embeddedBaseColorBytes)
    }

    private fun buildNodeMatrix(node: JSONObject): FloatArray {
        val mArr = node.optJSONArray("matrix")
        if (mArr != null && mArr.length() == 16) {
            return FloatArray(16) { idx -> mArr.optDouble(idx, if (idx % 5 == 0) 1.0 else 0.0).toFloat() }
        }
        val tArr = node.optJSONArray("translation")
        val tx = tArr?.optDouble(0, 0.0)?.toFloat() ?: 0f
        val ty = tArr?.optDouble(1, 0.0)?.toFloat() ?: 0f
        val tz = tArr?.optDouble(2, 0.0)?.toFloat() ?: 0f

        val sArr = node.optJSONArray("scale")
        val sx = sArr?.optDouble(0, 1.0)?.toFloat() ?: 1f
        val sy = sArr?.optDouble(1, 1.0)?.toFloat() ?: 1f
        val sz = sArr?.optDouble(2, 1.0)?.toFloat() ?: 1f

        val rArr = node.optJSONArray("rotation")
        val qx = rArr?.optDouble(0, 0.0)?.toFloat() ?: 0f
        val qy = rArr?.optDouble(1, 0.0)?.toFloat() ?: 0f
        val qz = rArr?.optDouble(2, 0.0)?.toFloat() ?: 0f
        val qw = rArr?.optDouble(3, 1.0)?.toFloat() ?: 1f

        val xx = qx * qx; val yy = qy * qy; val zz = qz * qz
        val xy = qx * qy; val xz = qx * qz; val yz = qy * qz
        val wx = qw * qx; val wy = qw * qy; val wz = qw * qz

        return floatArrayOf(
            (1f - 2f * (yy + zz)) * sx, (2f * (xy + wz)) * sx, (2f * (xz - wy)) * sx, 0f,
            (2f * (xy - wz)) * sy, (1f - 2f * (xx + zz)) * sy, (2f * (yz + wx)) * sy, 0f,
            (2f * (xz + wy)) * sz, (2f * (yz - wx)) * sz, (1f - 2f * (xx + yy)) * sz, 0f,
            tx, ty, tz, 1f
        )
    }

    private fun multiplyMat4(a: FloatArray, b: FloatArray): FloatArray {
        val r = FloatArray(16)
        for (col in 0 until 4) {
            for (row in 0 until 4) {
                r[col * 4 + row] =
                    a[0 * 4 + row] * b[col * 4 + 0] +
                    a[1 * 4 + row] * b[col * 4 + 1] +
                    a[2 * 4 + row] * b[col * 4 + 2] +
                    a[3 * 4 + row] * b[col * 4 + 3]
            }
        }
        return r
    }

    private fun componentByteSize(componentType: Int): Int = when (componentType) {
        5120, 5121 -> 1
        5122, 5123 -> 2
        5125, 5126 -> 4
        else -> 4
    }

    private fun typeComponentCount(type: String): Int = when (type) {
        "SCALAR" -> 1
        "VEC2" -> 2
        "VEC3" -> 3
        "VEC4" -> 4
        else -> 1
    }

    private fun readComponentAsFloat(buf: ByteBuffer, pos: Int, componentType: Int, normalized: Boolean): Float {
        return when (componentType) {
            5126 -> buf.getFloat(pos) // FLOAT
            5121 -> {
                val v = buf.get(pos).toInt() and 0xFF
                if (normalized) v / 255f else v.toFloat()
            }
            5120 -> {
                val v = buf.get(pos).toInt()
                if (normalized) maxOf(v / 127f, -1f) else v.toFloat()
            }
            5123 -> {
                val v = buf.getShort(pos).toInt() and 0xFFFF
                if (normalized) v / 65535f else v.toFloat()
            }
            5122 -> {
                val v = buf.getShort(pos).toInt()
                if (normalized) maxOf(v / 32767f, -1f) else v.toFloat()
            }
            5125 -> (buf.getInt(pos).toLong() and 0xFFFFFFFFL).toFloat()
            else -> 0f
        }
    }

    private fun readVecArray(
        accessors: JSONArray,
        bufferViews: JSONArray,
        buf: ByteBuffer,
        accessorIdx: Int,
        expectedComponents: Int
    ): FloatArray? {
        val acc = accessors.optJSONObject(accessorIdx) ?: return null
        val bvIdx = acc.optInt("bufferView", -1)
        if (bvIdx < 0) return null
        val bv = bufferViews.optJSONObject(bvIdx) ?: return null
        val count = acc.optInt("count", 0)
        val compType = acc.optInt("componentType", 5126)
        val normalized = acc.optBoolean("normalized", false)
        val compSize = componentByteSize(compType)
        val actualComps = typeComponentCount(acc.optString("type", "VEC3"))
        val stride = bv.optInt("byteStride", 0).let { if (it > 0) it else actualComps * compSize }
        val baseOff = bv.optInt("byteOffset", 0) + acc.optInt("byteOffset", 0)
        if (count < 0 || baseOff < 0 || stride <= 0) return null
        val copyComps = minOf(expectedComponents, actualComps)
        val lastEnd = baseOff.toLong() + (count - 1).coerceAtLeast(0).toLong() * stride.toLong() + copyComps.toLong() * compSize.toLong()
        if (count > 0 && lastEnd > buf.capacity().toLong()) return null
        val out = FloatArray(count * expectedComponents)
        for (i in 0 until count) {
            val elemOff = baseOff + i * stride
            for (c in 0 until copyComps) {
                out[i * expectedComponents + c] = readComponentAsFloat(buf, elemOff + c * compSize, compType, normalized)
            }
        }
        return out
    }

    private fun readColorArray(
        accessors: JSONArray,
        bufferViews: JSONArray,
        buf: ByteBuffer,
        accessorIdx: Int
    ): FloatArray? {
        val acc = accessors.optJSONObject(accessorIdx) ?: return null
        val bvIdx = acc.optInt("bufferView", -1)
        if (bvIdx < 0) return null
        val bv = bufferViews.optJSONObject(bvIdx) ?: return null
        val count = acc.optInt("count", 0)
        val compType = acc.optInt("componentType", 5126)
        val normalized = acc.optBoolean("normalized", compType != 5126)
        val compSize = componentByteSize(compType)
        val actualComps = typeComponentCount(acc.optString("type", "VEC3"))
        if (actualComps < 3) return null
        val stride = bv.optInt("byteStride", 0).let { if (it > 0) it else actualComps * compSize }
        val baseOff = bv.optInt("byteOffset", 0) + acc.optInt("byteOffset", 0)
        if (count < 0 || baseOff < 0 || stride <= 0) return null
        val lastEnd = baseOff.toLong() + (count - 1).coerceAtLeast(0).toLong() * stride.toLong() + 3L * compSize.toLong()
        if (count > 0 && lastEnd > buf.capacity().toLong()) return null
        val out = FloatArray(count * 3)
        for (i in 0 until count) {
            val elemOff = baseOff + i * stride
            out[i * 3] = readComponentAsFloat(buf, elemOff, compType, normalized)
            out[i * 3 + 1] = readComponentAsFloat(buf, elemOff + compSize, compType, normalized)
            out[i * 3 + 2] = readComponentAsFloat(buf, elemOff + 2 * compSize, compType, normalized)
        }
        return out
    }

    private fun readIndices(
        accessors: JSONArray,
        bufferViews: JSONArray,
        buf: ByteBuffer,
        accessorIdx: Int
    ): IntArray? {
        val acc = accessors.optJSONObject(accessorIdx) ?: return null
        val bvIdx = acc.optInt("bufferView", -1)
        if (bvIdx < 0) return null
        val bv = bufferViews.optJSONObject(bvIdx) ?: return null
        val count = acc.optInt("count", 0)
        val compType = acc.optInt("componentType", 5123)
        val compSize = componentByteSize(compType)
        val stride = bv.optInt("byteStride", 0).let { if (it > 0) it else compSize }
        val baseOff = bv.optInt("byteOffset", 0) + acc.optInt("byteOffset", 0)
        if (count < 0 || baseOff < 0 || stride <= 0) return null
        val lastEnd = baseOff.toLong() + (count - 1).coerceAtLeast(0).toLong() * stride.toLong() + compSize.toLong()
        if (count > 0 && lastEnd > buf.capacity().toLong()) return null
        val out = IntArray(count)
        for (i in 0 until count) {
            val off = baseOff + i * stride
            out[i] = when (compType) {
                5121 -> buf.get(off).toInt() and 0xFF
                5123 -> buf.getShort(off).toInt() and 0xFFFF
                5125 -> buf.getInt(off)
                else -> 0
            }
        }
        return out
    }

    private class FloatGrowableBuffer(initialCapacity: Int) {
        private var data = FloatArray(initialCapacity.coerceAtLeast(16))
        private var size = 0

        fun isEmpty(): Boolean = size == 0

        fun add(v: Float) {
            if (size == data.size) {
                data = data.copyOf(data.size + (data.size ushr 1).coerceAtLeast(16))
            }
            data[size++] = v
        }

        fun toFloatArray(): FloatArray = data.copyOf(size)
    }
}
