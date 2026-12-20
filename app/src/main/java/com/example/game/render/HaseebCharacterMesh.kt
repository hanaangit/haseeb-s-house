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
    private val UV_TORSO_HEM_FRONT = floatArrayOf(0.03f, 0.40f, 0.22f, 0.46f)
    private val UV_TORSO_HEM_BACK = floatArrayOf(0.28f, 0.40f, 0.47f, 0.46f)
    private val UV_HOODIE_SIDE = floatArrayOf(0.29f, 0.16f, 0.46f, 0.42f)
    // Single left pant leg cleanly cropped inside col 2 (no crotch gap, rug sliver, or side logo)
    private val UV_PANTS_THIGH = floatArrayOf(0.510f, 0.055f, 0.588f, 0.245f)
    private val UV_PANTS_PLAIN = floatArrayOf(0.510f, 0.020f, 0.588f, 0.108f)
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
        val nosePinch: Float = 0f,
        val shade: Float = 1f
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
            val s0 = r0.shade
            val s1 = r1.shade
            val c0r = (tintR * s0).coerceIn(0f, 1f)
            val c0g = (tintG * s0).coerceIn(0f, 1f)
            val c0b = (tintB * s0).coerceIn(0f, 1f)
            val c1r = (tintR * s1).coerceIn(0f, 1f)
            val c1g = (tintG * s1).coerceIn(0f, 1f)
            val c1b = (tintB * s1).coerceIn(0f, 1f)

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

                // Outward CCW winding with smooth ring-to-ring crevice AO shade interpolation
                addQuadWithNormals(
                    x10, y10, z10, nx, 0.08f, nz, fu1, fv0, c0r, c0g, c0b,
                    x00, y00, z00, nx, 0.08f, nz, fu0, fv0, c0r, c0g, c0b,
                    x01, y01, z01, nx, 0.08f, nz, fu0, fv1, c1r, c1g, c1b,
                    x11, y11, z11, nx, 0.08f, nz, fu1, fv1, c1r, c1g, c1b
                )
            }
        }

        // Bottom cap (outward -Y normal)
        val bot = rings.first()
        val bs = bot.shade * 0.84f
        for (s in 0 until segments) {
            val a0 = (2.0 * PI * s / segments).toFloat()
            val a1 = (2.0 * PI * (s + 1) / segments).toFloat()
            val (x0, _, z0) = vertexPoint(bot, a0)
            val (x1, _, z1) = vertexPoint(bot, a1)
            addTri(
                0f, bot.y, bot.zOffset, uvSide[0], uvSide[1],
                x0, bot.y, z0, uvSide[2], uvSide[1],
                x1, bot.y, z1, uvSide[0], uvSide[3],
                0f, -1f, 0f, tintR * bs, tintG * bs, tintB * bs
            )
        }
        // Top cap (outward +Y normal)
        val top = rings.last()
        val ts = top.shade
        for (s in 0 until segments) {
            val a0 = (2.0 * PI * s / segments).toFloat()
            val a1 = (2.0 * PI * (s + 1) / segments).toFloat()
            val (x0, _, z0) = vertexPoint(top, a0)
            val (x1, _, z1) = vertexPoint(top, a1)
            addTri(
                0f, top.y, top.zOffset, uvBack[0], uvBack[1],
                x1, top.y, z1, uvBack[2], uvBack[1],
                x0, top.y, z0, uvBack[0], uvBack[3],
                0f, 1f, 0f, tintR * ts, tintG * ts, tintB * ts
            )
        }
    }

    fun buildAllParts(): CharacterPartVerts {
        // 1. Gaunt Horror Human Head (sculpted jawline, cheekbones, brow overhang, nose ridge, ears)
        val head = LowPolyMeshBuilder().apply {
            addOrganicRings(
                rings = listOf(
                    Ring(y = -0.07f, rx = 0.056f, rz = 0.058f, zOffset = -0.010f, shade = 0.76f),                    // sinewy neck base (crevice AO)
                    Ring(y = -0.01f, rx = 0.060f, rz = 0.070f, zOffset = 0.010f, shade = 0.86f),                     // narrow chin / jaw under-shadow
                    Ring(y = 0.075f, rx = 0.095f, rz = 0.114f, zOffset = 0.018f, nosePinch = 0.016f, shade = 1.0f),  // gaunt cheeks / nose tip
                    Ring(y = 0.148f, rx = 0.112f, rz = 0.122f, zOffset = 0.014f, nosePinch = 0.025f, shade = 1.0f),  // cheekbones / nose bridge
                    Ring(y = 0.215f, rx = 0.115f, rz = 0.128f, zOffset = 0.012f, nosePinch = 0.014f, shade = 0.98f), // overhanging brow ridge
                    Ring(y = 0.278f, rx = 0.096f, rz = 0.108f, zOffset = -0.004f, shade = 0.95f),                    // upper skull
                    Ring(y = 0.328f, rx = 0.048f, rz = 0.056f, zOffset = -0.010f, shade = 0.92f)                     // crown
                ),
                segments = 16,
                uvFront = UV_FACE_FRONT,
                uvBack = UV_FACE_BACK,
                uvSide = UV_FACE_SIDE
            )
            // Sculpted ears positioned cleanly on left and right sides of skull
            for (side in floatArrayOf(-1f, 1f)) {
                addRoundedDome(
                    side * 0.108f, 0.155f, -0.002f,
                    0.022f, 0.044f, 0.026f,
                    3, 8,
                    0.88f, 0.80f, 0.78f,
                    TextureAtlasBuilder.TILE_WHITE_SOLID
                )
            }
        }.toFloatArray()

        // 2. Slender Menacing Torso + Fitted Hoodie Waistband & Sweatpant Pelvis Bridge
        val torso = LowPolyMeshBuilder().apply {
            // Fitted sweatpant pelvis/hip bridge matching thigh fabric (no black rectangle over crotch)
            addOrganicRings(
                rings = listOf(
                    Ring(y = -0.075f, rx = 0.162f, rz = 0.098f, zOffset = 0.000f, shade = 0.88f),
                    Ring(y = -0.015f, rx = 0.170f, rz = 0.106f, zOffset = 0.000f, shade = 0.78f)
                ),
                segments = 14,
                uvFront = UV_PANTS_PLAIN,
                uvBack = UV_PANTS_PLAIN,
                uvSide = UV_PANTS_PLAIN
            )
            // Subtle fitted hoodie bottom hem band matching belly/back charcoal shade
            addOrganicRings(
                rings = listOf(
                    Ring(y = -0.022f, rx = 0.174f, rz = 0.110f, zOffset = 0.000f, shade = 0.84f),
                    Ring(y = 0.018f, rx = 0.176f, rz = 0.112f, zOffset = 0.001f, shade = 0.94f)
                ),
                segments = 14,
                uvFront = UV_TORSO_HEM_FRONT,
                uvBack = UV_TORSO_HEM_BACK,
                uvSide = UV_HOODIE_SIDE
            )
            // Broad shouldered coat torso
            addOrganicRings(
                rings = listOf(
                    Ring(y = 0.00f, rx = 0.174f, rz = 0.110f, zOffset = 0.00f, shade = 0.88f),
                    Ring(y = 0.16f, rx = 0.156f, rz = 0.105f, zOffset = 0.012f, shade = 0.96f),
                    Ring(y = 0.38f, rx = 0.212f, rz = 0.134f, zOffset = 0.028f, shade = 1.00f),
                    Ring(y = 0.56f, rx = 0.244f, rz = 0.128f, zOffset = 0.038f, shade = 1.00f),
                    Ring(y = 0.65f, rx = 0.118f, rz = 0.092f, zOffset = 0.030f, shade = 0.82f)
                ),
                segments = 14,
                uvFront = UV_TORSO_FRONT,
                uvBack = UV_TORSO_BACK,
                uvSide = UV_HOODIE_SIDE
            )
        }.toFloatArray()

        // 3. Slender Tapered Human Arms + Layered Cuffs & Gaunt Hands
        fun buildArm(): FloatArray = LowPolyMeshBuilder().apply {
            addOrganicRings(
                rings = listOf(
                    Ring(y = -0.50f, rx = 0.044f, rz = 0.044f),
                    Ring(y = -0.28f, rx = 0.056f, rz = 0.058f),
                    Ring(y = -0.06f, rx = 0.069f, rz = 0.069f),
                    Ring(y = 0.04f, rx = 0.074f, rz = 0.072f)
                ),
                segments = 10,
                uvFront = UV_SLEEVE,
                uvBack = UV_HOODIE_SIDE,
                uvSide = UV_SLEEVE
            )
            addOrganicRings(
                rings = listOf(
                    Ring(y = -0.66f, rx = 0.018f, rz = 0.038f, zOffset = 0.022f),
                    Ring(y = -0.58f, rx = 0.032f, rz = 0.052f, zOffset = 0.010f),
                    Ring(y = -0.50f, rx = 0.038f, rz = 0.042f, zOffset = 0.0f)
                ),
                segments = 8,
                uvFront = UV_SKIN,
                uvBack = UV_SKIN,
                uvSide = UV_SKIN
            )
        }.toFloatArray()

        // 4. Tapered Human Legs + Heavy Work Boots (clean single-leg stripes on thigh, plain cloth shin)
        fun buildLeg(): FloatArray = LowPolyMeshBuilder().apply {
            // Lower shin (plain dark charcoal sweatpant cloth matching thigh fabric)
            addOrganicRings(
                rings = listOf(
                    Ring(y = -0.71f, rx = 0.058f, rz = 0.062f),
                    Ring(y = -0.52f, rx = 0.069f, rz = 0.073f),
                    Ring(y = -0.35f, rx = 0.080f, rz = 0.084f)
                ),
                segments = 12,
                uvFront = UV_PANTS_PLAIN,
                uvBack = UV_PANTS_PLAIN,
                uvSide = UV_PANTS_PLAIN
            )
            // Upper thigh (clean single leg with twin teal stripes wrapping 360°)
            addOrganicRings(
                rings = listOf(
                    Ring(y = -0.36f, rx = 0.080f, rz = 0.084f),
                    Ring(y = -0.18f, rx = 0.092f, rz = 0.095f),
                    Ring(y = 0.02f, rx = 0.098f, rz = 0.100f)
                ),
                segments = 12,
                uvFront = UV_PANTS_THIGH,
                uvBack = UV_PANTS_THIGH,
                uvSide = UV_PANTS_THIGH
            )
            addOrganicRings(
                rings = listOf(
                    Ring(y = -0.80f, rx = 0.062f, rz = 0.118f, zOffset = 0.048f),
                    Ring(y = -0.75f, rx = 0.058f, rz = 0.112f, zOffset = 0.042f),
                    Ring(y = -0.68f, rx = 0.056f, rz = 0.072f, zOffset = 0.012f)
                ),
                segments = 10,
                uvFront = UV_PANTS_DARK,
                uvBack = UV_PANTS_DARK,
                uvSide = UV_PANTS_DARK,
                tintR = 0.72f, tintG = 0.70f, tintB = 0.70f
            )
        }.toFloatArray()

        fun buildUpperArm(): FloatArray = LowPolyMeshBuilder().apply {
            addOrganicRings(
                rings = listOf(
                    Ring(y = -0.29f, rx = 0.056f, rz = 0.058f, shade = 0.88f),
                    Ring(y = -0.15f, rx = 0.065f, rz = 0.066f, shade = 0.98f),
                    Ring(y = -0.02f, rx = 0.072f, rz = 0.072f, shade = 1.00f),
                    Ring(y = 0.05f, rx = 0.078f, rz = 0.074f, shade = 0.84f)
                ),
                segments = 12,
                uvFront = UV_SLEEVE,
                uvBack = UV_HOODIE_SIDE,
                uvSide = UV_SLEEVE
            )
        }.toFloatArray()

        fun buildForearm(): FloatArray = LowPolyMeshBuilder().apply {
            // Forearm sleeve
            addOrganicRings(
                rings = listOf(
                    Ring(y = -0.23f, rx = 0.042f, rz = 0.042f, shade = 0.86f),
                    Ring(y = -0.11f, rx = 0.049f, rz = 0.050f, shade = 0.98f),
                    Ring(y = 0.02f, rx = 0.056f, rz = 0.056f, shade = 0.86f)
                ),
                segments = 10,
                uvFront = UV_SLEEVE,
                uvBack = UV_HOODIE_SIDE,
                uvSide = UV_SLEEVE
            )
            // Rolled wrist cuff band (deeper crease shadow under forearm fold)
            addOrganicRings(
                rings = listOf(
                    Ring(y = -0.255f, rx = 0.046f, rz = 0.046f, shade = 0.86f),
                    Ring(y = -0.220f, rx = 0.047f, rz = 0.047f, shade = 0.78f)
                ),
                segments = 10,
                uvFront = UV_HOODIE_DARK,
                uvBack = UV_HOODIE_DARK,
                uvSide = UV_HOODIE_DARK,
                tintR = 0.80f, tintG = 0.78f, tintB = 0.80f
            )
            // Bony palm + tapered clutching fingers
            addOrganicRings(
                rings = listOf(
                    Ring(y = -0.41f, rx = 0.018f, rz = 0.036f, zOffset = 0.024f, shade = 0.94f),
                    Ring(y = -0.34f, rx = 0.030f, rz = 0.054f, zOffset = 0.014f, shade = 1.00f),
                    Ring(y = -0.25f, rx = 0.038f, rz = 0.042f, zOffset = 0.0f, shade = 0.82f)
                ),
                segments = 10,
                uvFront = UV_SKIN,
                uvBack = UV_SKIN,
                uvSide = UV_SKIN
            )
        }.toFloatArray()

        fun buildThigh(): FloatArray = LowPolyMeshBuilder().apply {
            addOrganicRings(
                rings = listOf(
                    Ring(y = -0.41f, rx = 0.076f, rz = 0.080f, shade = 0.90f),
                    Ring(y = -0.22f, rx = 0.090f, rz = 0.094f, shade = 1.00f),
                    Ring(y = 0.02f, rx = 0.098f, rz = 0.100f, shade = 0.80f)
                ),
                segments = 12,
                uvFront = UV_PANTS_THIGH,
                uvBack = UV_PANTS_THIGH,
                uvSide = UV_PANTS_THIGH
            )
        }.toFloatArray()

        fun buildShin(): FloatArray = LowPolyMeshBuilder().apply {
            // Trouser shin + cuff flare (clean matching dark sweatpant cloth, no duplicate stripes)
            addOrganicRings(
                rings = listOf(
                    Ring(y = -0.31f, rx = 0.060f, rz = 0.064f, shade = 0.82f),
                    Ring(y = -0.16f, rx = 0.069f, rz = 0.073f, shade = 0.98f),
                    Ring(y = 0.02f, rx = 0.076f, rz = 0.078f, shade = 0.90f)
                ),
                segments = 12,
                uvFront = UV_PANTS_PLAIN,
                uvBack = UV_PANTS_PLAIN,
                uvSide = UV_PANTS_PLAIN
            )
            // Heavy boot shaft, ankle & rounded toe box (floor contact AO near sole)
            addOrganicRings(
                rings = listOf(
                    Ring(y = -0.405f, rx = 0.060f, rz = 0.118f, zOffset = 0.048f, shade = 0.74f),
                    Ring(y = -0.355f, rx = 0.057f, rz = 0.110f, zOffset = 0.042f, shade = 0.96f),
                    Ring(y = -0.295f, rx = 0.054f, rz = 0.068f, zOffset = 0.012f, shade = 0.84f)
                ),
                segments = 10,
                uvFront = UV_PANTS_DARK,
                uvBack = UV_PANTS_DARK,
                uvSide = UV_PANTS_DARK,
                tintR = 0.72f, tintG = 0.70f, tintB = 0.70f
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
     * twin rusted steel reinforcement bands, and 6 jagged protruding nails near the striking head.
     */
    fun buildGrannyBat(): FloatArray = LowPolyMeshBuilder().apply {
        // Pommel knob at base of handle
        addTaperedCylinder(0f, -0.105f, 0f, 0.034f, 0.020f, 0.034f, 12, 0.42f, 0.28f, 0.18f, TextureAtlasBuilder.TILE_MAHOGANY)
        // Dark cloth-taped grip section (hand holds around y = 0)
        addTaperedCylinder(0f, -0.072f, 0f, 0.020f, 0.023f, 0.232f, 12, 0.16f, 0.14f, 0.13f, TextureAtlasBuilder.TILE_FABRIC_SOFA)
        // Rusted grip-to-wood collar ring
        addCylinder(0f, 0.155f, 0f, 0.0245f, 0.016f, 12, 0.40f, 0.36f, 0.34f, TextureAtlasBuilder.TILE_METAL)
        // Smoothly tapered hardwood shaft -> barrel
        addTaperedCylinder(0f, 0.171f, 0f, 0.023f, 0.038f, 0.220f, 12, 0.68f, 0.46f, 0.26f, TextureAtlasBuilder.TILE_OAK_FLOOR)
        addTaperedCylinder(0f, 0.391f, 0f, 0.038f, 0.050f, 0.175f, 12, 0.60f, 0.38f, 0.21f, TextureAtlasBuilder.TILE_MAHOGANY)
        // Bloodstained upper striking barrel + dual iron reinforcement bands
        addTaperedCylinder(0f, 0.566f, 0f, 0.050f, 0.053f, 0.170f, 12, 0.46f, 0.16f, 0.13f, TextureAtlasBuilder.TILE_MAHOGANY)
        addCylinder(0f, 0.545f, 0f, 0.0535f, 0.018f, 12, 0.36f, 0.34f, 0.36f, TextureAtlasBuilder.TILE_METAL)
        addCylinder(0f, 0.665f, 0f, 0.0545f, 0.022f, 12, 0.34f, 0.32f, 0.34f, TextureAtlasBuilder.TILE_METAL)
        addRoundedDome(0f, 0.736f, 0f, 0.053f, 0.028f, 0.053f, 3, 12, 0.44f, 0.15f, 0.12f, TextureAtlasBuilder.TILE_MAHOGANY)

        // 6 jagged rusted nails protruding cleanly around the striking barrel
        val nailAngles = floatArrayOf(15f, 75f, 138f, 202f, 268f, 325f)
        val nailHeights = floatArrayOf(0.57f, 0.64f, 0.60f, 0.69f, 0.59f, 0.66f)
        for (i in nailAngles.indices) {
            val rad = Math.toRadians(nailAngles[i].toDouble())
            val dx = cos(rad).toFloat()
            val dz = sin(rad).toFloat()
            val ny = nailHeights[i]
            val bx = dx * 0.048f
            val bz = dz * 0.048f
            addPyramidTooth(
                bx = bx, by = ny, bz = bz,
                halfW = 0.0065f, halfD = 0.0065f,
                tipX = dx * 0.102f, tipY = ny + 0.014f, tipZ = dz * 0.102f,
                r = 0.68f, g = 0.62f, b = 0.60f,
                tileIndex = TextureAtlasBuilder.TILE_METAL
            )
        }
    }.toFloatArray()
}
