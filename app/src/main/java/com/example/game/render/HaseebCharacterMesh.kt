package com.example.game.render

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Builds non-blocky, outward-CCW tapered anatomical human body parts for Haseeb
 * using multi-ring elliptical cross-sections UV-mapped onto tex_haseeb_atlas.jpg.
 */
object HaseebCharacterMesh {

    private val UV_TORSO_FRONT = floatArrayOf(0.02f, 0.03f, 0.23f, 0.46f)
    private val UV_TORSO_BACK = floatArrayOf(0.27f, 0.03f, 0.48f, 0.46f)
    private val UV_PANTS_FRONT = floatArrayOf(0.55f, 0.03f, 0.70f, 0.39f)
    private val UV_SLEEVE = floatArrayOf(0.77f, 0.04f, 0.98f, 0.46f)

    // Tightly cropped face region so hoodie collar never bleeds onto the jawline
    private val UV_FACE_FRONT = floatArrayOf(0.02f, 0.505f, 0.23f, 0.685f)
    private val UV_FACE_SIDE = floatArrayOf(0.27f, 0.51f, 0.48f, 0.72f)
    private val UV_FACE_BACK = floatArrayOf(0.52f, 0.51f, 0.73f, 0.72f)
    private val UV_SKIN = floatArrayOf(0.78f, 0.54f, 0.96f, 0.72f)

    private val UV_HOODIE_DARK = floatArrayOf(0.04f, 0.78f, 0.46f, 0.96f)
    private val UV_PANTS_DARK = floatArrayOf(0.54f, 0.78f, 0.96f, 0.96f)

    data class CharacterPartVerts(
        val head: FloatArray,
        val torso: FloatArray,
        val leftArm: FloatArray,
        val rightArm: FloatArray,
        val leftLeg: FloatArray,
        val rightLeg: FloatArray,
        val leftUpperArm: FloatArray,
        val leftForearm: FloatArray,
        val rightUpperArm: FloatArray,
        val rightForearm: FloatArray,
        val leftThigh: FloatArray,
        val leftShin: FloatArray,
        val rightThigh: FloatArray,
        val rightShin: FloatArray
    )

    private data class Ring(
        val y: Float,
        val rx: Float,
        val rz: Float,
        val zOffset: Float = 0f,
        val nosePinch: Float = 0f
    )

    /**
     * Builds a smoothly tapered organic anatomical mesh from stacked elliptical rings.
     * Strictly uses outward CCW triangle winding so front (+Z) faces are rendered outward.
     */
    private fun LowPolyMeshBuilder.addOrganicRings(
        rings: List<Ring>,
        segments: Int,
        uvFront: FloatArray,
        uvBack: FloatArray,
        uvSide: FloatArray,
        tintR: Float = 1f,
        tintG: Float = 1f,
        tintB: Float = 1f
    ) {
        val nRings = rings.size
        fun vertexPoint(r: Ring, angle: Float): Triple<Float, Float, Float> {
            val sa = sin(angle)
            val ca = cos(angle)
            // Smooth non-blocky anatomical nose bridge protrusion strictly on +Z center
            val noseExtra = if (r.nosePinch > 0f && sa > 0.75f) {
                val t = (sa - 0.75f) / 0.25f
                r.nosePinch * t * t
            } else {
                0f
            }
            return Triple(ca * r.rx, r.y, sa * r.rz + r.zOffset + noseExtra)
        }

        for (rIdx in 0 until nRings - 1) {
            val r0 = rings[rIdx]
            val r1 = rings[rIdx + 1]
            val vT0 = rIdx.toFloat() / (nRings - 1)
            val vT1 = (rIdx + 1).toFloat() / (nRings - 1)

            for (s in 0 until segments) {
                val a0 = (2.0 * PI * s / segments).toFloat()
                val a1 = (2.0 * PI * (s + 1) / segments).toFloat()
                val midA = (a0 + a1) * 0.5f

                val (x00, y00, z00) = vertexPoint(r0, a0)
                val (x10, y10, z10) = vertexPoint(r0, a1)
                val (x01, y01, z01) = vertexPoint(r1, a0)
                val (x11, y11, z11) = vertexPoint(r1, a1)

                val nx = cos(midA)
                val nz = sin(midA)

                val uv = when {
                    nz > 0.35f -> uvFront
                    nz < -0.35f -> uvBack
                    else -> uvSide
                }

                val proj0 = when {
                    nz > 0.35f -> (cos(a0) + 1f) * 0.5f
                    nz < -0.35f -> (-cos(a0) + 1f) * 0.5f
                    else -> (sin(a0) + 1f) * 0.5f
                }
                val proj1 = when {
                    nz > 0.35f -> (cos(a1) + 1f) * 0.5f
                    nz < -0.35f -> (-cos(a1) + 1f) * 0.5f
                    else -> (sin(a1) + 1f) * 0.5f
                }

                val fu0 = uv[0] + proj0.coerceIn(0f, 1f) * (uv[2] - uv[0])
                val fu1 = uv[0] + proj1.coerceIn(0f, 1f) * (uv[2] - uv[0])
                val fv0 = uv[3] - vT0 * (uv[3] - uv[1])
                val fv1 = uv[3] - vT1 * (uv[3] - uv[1])

                // Outward CCW winding: (a1, bottom) -> (a0, bottom) -> (a0, top) -> (a1, top)
                addQuad(
                    x10, y10, z10, fu1, fv0,
                    x00, y00, z00, fu0, fv0,
                    x01, y01, z01, fu0, fv1,
                    x11, y11, z11, fu1, fv1,
                    nx, 0.08f, nz,
                    tintR, tintG, tintB
                )
            }
        }

        // Bottom cap (outward -Y normal)
        val bot = rings.first()
        for (s in 0 until segments) {
            val a0 = (2.0 * PI * s / segments).toFloat()
            val a1 = (2.0 * PI * (s + 1) / segments).toFloat()
            val (x0, _, z0) = vertexPoint(bot, a0)
            val (x1, _, z1) = vertexPoint(bot, a1)
            addTri(
                0f, bot.y, bot.zOffset, uvSide[0], uvSide[1],
                x0, bot.y, z0, uvSide[2], uvSide[1],
                x1, bot.y, z1, uvSide[0], uvSide[3],
                0f, -1f, 0f, tintR * 0.85f, tintG * 0.85f, tintB * 0.85f
            )
        }
        // Top cap (outward +Y normal)
        val top = rings.last()
        for (s in 0 until segments) {
            val a0 = (2.0 * PI * s / segments).toFloat()
            val a1 = (2.0 * PI * (s + 1) / segments).toFloat()
            val (x0, _, z0) = vertexPoint(top, a0)
            val (x1, _, z1) = vertexPoint(top, a1)
            addTri(
                0f, top.y, top.zOffset, uvBack[0], uvBack[1],
                x1, top.y, z1, uvBack[2], uvBack[1],
                x0, top.y, z0, uvBack[0], uvBack[3],
                0f, 1f, 0f, tintR, tintG, tintB
            )
        }
    }

    fun buildAllParts(): CharacterPartVerts {
        // 1. Creepy Anatomical Human Head (face strictly on +Z, organic sculpted brow/nose ridge, hair on -Z)
        val head = LowPolyMeshBuilder().apply {
            addOrganicRings(
                rings = listOf(
                    Ring(y = -0.06f, rx = 0.052f, rz = 0.052f, zOffset = -0.01f),                      // neck base
                    Ring(y = 0.01f, rx = 0.064f, rz = 0.072f, zOffset = 0.012f),                       // chin / jawline
                    Ring(y = 0.08f, rx = 0.096f, rz = 0.112f, zOffset = 0.018f, nosePinch = 0.014f),   // lips / nose tip
                    Ring(y = 0.15f, rx = 0.114f, rz = 0.122f, zOffset = 0.014f, nosePinch = 0.022f),   // cheekbones / nose bridge
                    Ring(y = 0.22f, rx = 0.112f, rz = 0.120f, zOffset = 0.008f, nosePinch = 0.010f),   // brow / forehead
                    Ring(y = 0.28f, rx = 0.094f, rz = 0.105f, zOffset = -0.005f),                      // upper skull
                    Ring(y = 0.32f, rx = 0.048f, rz = 0.055f, zOffset = -0.010f)                       // crown
                ),
                segments = 14,
                uvFront = UV_FACE_FRONT,
                uvBack = UV_FACE_BACK,
                uvSide = UV_FACE_SIDE
            )
        }.toFloatArray()

        // 2. Creepy Slender Humanoid Torso
        val torso = LowPolyMeshBuilder().apply {
            addOrganicRings(
                rings = listOf(
                    Ring(y = 0.00f, rx = 0.175f, rz = 0.110f, zOffset = 0.00f),
                    Ring(y = 0.18f, rx = 0.158f, rz = 0.104f, zOffset = 0.01f),
                    Ring(y = 0.42f, rx = 0.214f, rz = 0.132f, zOffset = 0.03f),
                    Ring(y = 0.58f, rx = 0.234f, rz = 0.122f, zOffset = 0.04f),
                    Ring(y = 0.66f, rx = 0.105f, rz = 0.085f, zOffset = 0.03f)
                ),
                segments = 12,
                uvFront = UV_TORSO_FRONT,
                uvBack = UV_TORSO_BACK,
                uvSide = UV_HOODIE_DARK
            )
        }.toFloatArray()

        // 3. Slender Tapered Human Arms + Creepy Elongated Hands
        fun buildArm(): FloatArray = LowPolyMeshBuilder().apply {
            addOrganicRings(
                rings = listOf(
                    Ring(y = -0.50f, rx = 0.042f, rz = 0.042f),
                    Ring(y = -0.28f, rx = 0.056f, rz = 0.058f),
                    Ring(y = -0.06f, rx = 0.068f, rz = 0.068f),
                    Ring(y = 0.04f, rx = 0.072f, rz = 0.070f)
                ),
                segments = 10,
                uvFront = UV_SLEEVE,
                uvBack = UV_HOODIE_DARK,
                uvSide = UV_SLEEVE
            )
            addOrganicRings(
                rings = listOf(
                    Ring(y = -0.66f, rx = 0.020f, rz = 0.038f, zOffset = 0.02f),
                    Ring(y = -0.58f, rx = 0.032f, rz = 0.052f, zOffset = 0.01f),
                    Ring(y = -0.50f, rx = 0.038f, rz = 0.042f, zOffset = 0.0f)
                ),
                segments = 8,
                uvFront = UV_SKIN,
                uvBack = UV_SKIN,
                uvSide = UV_SKIN
            )
        }.toFloatArray()

        // 4. Tapered Human Legs + Feet
        fun buildLeg(): FloatArray = LowPolyMeshBuilder().apply {
            addOrganicRings(
                rings = listOf(
                    Ring(y = -0.72f, rx = 0.055f, rz = 0.058f),
                    Ring(y = -0.45f, rx = 0.074f, rz = 0.078f),
                    Ring(y = -0.18f, rx = 0.092f, rz = 0.096f),
                    Ring(y = 0.02f, rx = 0.102f, rz = 0.104f)
                ),
                segments = 10,
                uvFront = UV_PANTS_FRONT,
                uvBack = UV_PANTS_DARK,
                uvSide = UV_PANTS_FRONT
            )
            addOrganicRings(
                rings = listOf(
                    Ring(y = -0.79f, rx = 0.056f, rz = 0.105f, zOffset = 0.045f),
                    Ring(y = -0.72f, rx = 0.052f, rz = 0.068f, zOffset = 0.015f)
                ),
                segments = 8,
                uvFront = UV_PANTS_DARK,
                uvBack = UV_PANTS_DARK,
                uvSide = UV_PANTS_DARK,
                tintR = 0.85f, tintG = 0.85f, tintB = 0.85f
            )
        }.toFloatArray()

        fun buildUpperArm(): FloatArray = LowPolyMeshBuilder().apply {
            addOrganicRings(
                rings = listOf(
                    Ring(y = -0.29f, rx = 0.056f, rz = 0.058f),
                    Ring(y = -0.15f, rx = 0.064f, rz = 0.065f),
                    Ring(y = -0.02f, rx = 0.070f, rz = 0.070f),
                    Ring(y = 0.04f, rx = 0.072f, rz = 0.070f)
                ),
                segments = 10,
                uvFront = UV_SLEEVE,
                uvBack = UV_HOODIE_DARK,
                uvSide = UV_SLEEVE
            )
        }.toFloatArray()

        fun buildForearm(): FloatArray = LowPolyMeshBuilder().apply {
            addOrganicRings(
                rings = listOf(
                    Ring(y = -0.24f, rx = 0.040f, rz = 0.040f),
                    Ring(y = -0.11f, rx = 0.049f, rz = 0.050f),
                    Ring(y = 0.02f, rx = 0.056f, rz = 0.056f)
                ),
                segments = 10,
                uvFront = UV_SLEEVE,
                uvBack = UV_HOODIE_DARK,
                uvSide = UV_SLEEVE
            )
            addOrganicRings(
                rings = listOf(
                    Ring(y = -0.40f, rx = 0.020f, rz = 0.038f, zOffset = 0.020f),
                    Ring(y = -0.32f, rx = 0.032f, rz = 0.052f, zOffset = 0.010f),
                    Ring(y = -0.24f, rx = 0.038f, rz = 0.042f, zOffset = 0.0f)
                ),
                segments = 8,
                uvFront = UV_SKIN,
                uvBack = UV_SKIN,
                uvSide = UV_SKIN
            )
        }.toFloatArray()

        fun buildThigh(): FloatArray = LowPolyMeshBuilder().apply {
            addOrganicRings(
                rings = listOf(
                    Ring(y = -0.41f, rx = 0.076f, rz = 0.080f),
                    Ring(y = -0.22f, rx = 0.091f, rz = 0.095f),
                    Ring(y = 0.02f, rx = 0.102f, rz = 0.104f)
                ),
                segments = 10,
                uvFront = UV_PANTS_FRONT,
                uvBack = UV_PANTS_DARK,
                uvSide = UV_PANTS_FRONT
            )
        }.toFloatArray()

        fun buildShin(): FloatArray = LowPolyMeshBuilder().apply {
            addOrganicRings(
                rings = listOf(
                    Ring(y = -0.33f, rx = 0.054f, rz = 0.058f),
                    Ring(y = -0.16f, rx = 0.068f, rz = 0.072f),
                    Ring(y = 0.02f, rx = 0.076f, rz = 0.078f)
                ),
                segments = 10,
                uvFront = UV_PANTS_FRONT,
                uvBack = UV_PANTS_DARK,
                uvSide = UV_PANTS_FRONT
            )
            addOrganicRings(
                rings = listOf(
                    Ring(y = -0.40f, rx = 0.056f, rz = 0.106f, zOffset = 0.045f),
                    Ring(y = -0.33f, rx = 0.052f, rz = 0.068f, zOffset = 0.015f)
                ),
                segments = 8,
                uvFront = UV_PANTS_DARK,
                uvBack = UV_PANTS_DARK,
                uvSide = UV_PANTS_DARK,
                tintR = 0.85f, tintG = 0.85f, tintB = 0.85f
            )
        }.toFloatArray()

        val lArm = buildArm()
        val rArm = buildArm()
        val lLeg = buildLeg()
        val rLeg = buildLeg()

        return CharacterPartVerts(
            head = head,
            torso = torso,
            leftArm = lArm,
            rightArm = rArm,
            leftLeg = lLeg,
            rightLeg = rLeg,
            leftUpperArm = buildUpperArm(),
            leftForearm = buildForearm(),
            rightUpperArm = buildUpperArm(),
            rightForearm = buildForearm(),
            leftThigh = buildThigh(),
            leftShin = buildShin(),
            rightThigh = buildThigh(),
            rightShin = buildShin()
        )
    }

    /**
     * Granny-style weathered wooden baseball bat gripped at y = 0f,
     * with dark cloth handle tape, tapered oak/mahogany barrel, dried bloodstains,
     * rusted steel ferrule band, and protruding nails near the striking head.
     */
    fun buildGrannyBat(): FloatArray = LowPolyMeshBuilder().apply {
        // Pommel knob at base of handle
        addTaperedCylinder(0f, -0.105f, 0f, 0.032f, 0.020f, 0.032f, 12, 0.42f, 0.28f, 0.18f, TextureAtlasBuilder.TILE_MAHOGANY)
        // Dark cloth-taped grip section (hand holds around y = 0)
        addTaperedCylinder(0f, -0.073f, 0f, 0.019f, 0.022f, 0.233f, 12, 0.18f, 0.15f, 0.14f, TextureAtlasBuilder.TILE_FABRIC_SOFA)
        // Rusted grip-to-wood collar ring
        addCylinder(0f, 0.155f, 0f, 0.0235f, 0.014f, 12, 0.38f, 0.34f, 0.32f, TextureAtlasBuilder.TILE_METAL)
        // Smoothly tapered hardwood shaft -> barrel
        addTaperedCylinder(0f, 0.169f, 0f, 0.022f, 0.036f, 0.220f, 12, 0.68f, 0.46f, 0.26f, TextureAtlasBuilder.TILE_OAK_FLOOR)
        addTaperedCylinder(0f, 0.389f, 0f, 0.036f, 0.047f, 0.175f, 12, 0.62f, 0.40f, 0.22f, TextureAtlasBuilder.TILE_MAHOGANY)
        // Bloodstained upper striking barrel + iron reinforcement band
        addTaperedCylinder(0f, 0.564f, 0f, 0.047f, 0.049f, 0.165f, 12, 0.48f, 0.18f, 0.14f, TextureAtlasBuilder.TILE_MAHOGANY)
        addCylinder(0f, 0.640f, 0f, 0.0505f, 0.024f, 12, 0.34f, 0.32f, 0.34f, TextureAtlasBuilder.TILE_METAL)
        addRoundedDome(0f, 0.729f, 0f, 0.049f, 0.026f, 0.049f, 3, 12, 0.44f, 0.16f, 0.13f, TextureAtlasBuilder.TILE_MAHOGANY)

        // Grim rusted nails protruding from the upper barrel
        val nailAngles = floatArrayOf(22f, 118f, 210f, 305f)
        val nailHeights = floatArrayOf(0.58f, 0.67f, 0.61f, 0.70f)
        for (i in nailAngles.indices) {
            val rad = Math.toRadians(nailAngles[i].toDouble())
            val dx = cos(rad).toFloat()
            val dz = sin(rad).toFloat()
            val ny = nailHeights[i]
            val bx = dx * 0.044f
            val bz = dz * 0.044f
            addPyramidTooth(
                bx = bx, by = ny, bz = bz,
                halfW = 0.0055f, halfD = 0.0055f,
                tipX = dx * 0.088f, tipY = ny + 0.010f, tipZ = dz * 0.088f,
                r = 0.62f, g = 0.58f, b = 0.56f,
                tileIndex = TextureAtlasBuilder.TILE_METAL
            )
        }
    }.toFloatArray()
}
