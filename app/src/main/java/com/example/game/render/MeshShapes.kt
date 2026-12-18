package com.example.game.render

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Procedural sculpted 3D mesh builders for doors, gates, safe vaults, handles, and interactive items.
 * All meshes use the 11-float interleaved stride: [x, y, z, nx, ny, nz, u, v, r, g, b].
 */
object MeshShapes {

    /**
     * Normalized [0..1] x [0..1] x [0..1] sculpted 6-panel beveled wooden manor door leaf.
     * Hinge edge is x = 0, latch edge is x = 1, bottom is y = 0, top is y = 1.
     */
    fun buildSculptedWoodDoorLeaf(): FloatArray {
        val b = LowPolyMeshBuilder(fullTextureUvMode = true)
        val stileW = 0.14f
        val lockRailBot = 0.42f
        val lockRailTop = 0.56f
        val topRailBot = 0.87f
        val botRailTop = 0.12f

        // Core recessed central panel slab (thinner than outer stiles/rails for 3D depth)
        b.addChamferedBox(
            stileW - 0.01f, botRailTop - 0.01f, 0.24f,
            1f - stileW + 0.01f, topRailBot + 0.01f, 0.76f,
            bevel = 0.018f, r = 0.88f, g = 0.85f, b = 0.82f, faceShade = 0.04f
        )

        // Outer vertical stiles (hinge + latch)
        b.addChamferedBox(0f, 0f, 0f, stileW, 1f, 1f, bevel = 0.022f, r = 0.96f, g = 0.94f, b = 0.92f)
        b.addChamferedBox(1f - stileW, 0f, 0f, 1f, 1f, 1f, bevel = 0.022f, r = 0.96f, g = 0.94f, b = 0.92f)
        // Center mullion stile
        b.addChamferedBox(0.455f, botRailTop, 0.04f, 0.545f, topRailBot, 0.96f, bevel = 0.02f, r = 0.95f, g = 0.93f, b = 0.91f)

        // Horizontal rails (bottom kick, mid lock rail, top rail)
        b.addChamferedBox(stileW - 0.005f, 0f, 0f, 1f - stileW + 0.005f, botRailTop, 1f, bevel = 0.022f, r = 0.94f, g = 0.92f, b = 0.90f)
        b.addChamferedBox(stileW - 0.005f, lockRailBot, 0.02f, 1f - stileW + 0.005f, lockRailTop, 0.98f, bevel = 0.02f, r = 0.95f, g = 0.93f, b = 0.91f)
        b.addChamferedBox(stileW - 0.005f, topRailBot, 0f, 1f - stileW + 0.005f, 1f, 1f, bevel = 0.022f, r = 0.95f, g = 0.93f, b = 0.91f)

        // 4 raised beveled relief panels (2 upper, 2 lower) on both faces
        val panelCols = listOf(0.18f to 0.415f, 0.585f to 0.82f)
        val panelRows = listOf((botRailTop + 0.035f) to (lockRailBot - 0.035f), (lockRailTop + 0.035f) to (topRailBot - 0.035f))
        for ((px0, px1) in panelCols) {
            for ((py0, py1) in panelRows) {
                b.addChamferedBox(
                    px0, py0, 0.08f,
                    px1, py1, 0.92f,
                    bevel = 0.035f, r = 1.0f, g = 0.97f, b = 0.94f,
                    faceShade = 0.05f, bevelBottom = true
                )
            }
        }

        // Forged iron strap hinge plates on hinge stile (x = 0)
        for (hy in listOf(0.18f, 0.78f)) {
            b.addChamferedBox(-0.012f, hy - 0.035f, -0.06f, 0.13f, hy + 0.035f, 1.06f, bevel = 0.01f, r = 0.28f, g = 0.27f, b = 0.28f)
        }
        // Brass escutcheon backplate around lockset
        b.addChamferedBox(0.83f, 0.405f, -0.045f, 0.92f, 0.515f, 1.045f, bevel = 0.012f, r = 0.92f, g = 0.75f, b = 0.30f)

        return b.toFloatArray()
    }

    /**
     * Normalized [0..1] x [0..1] x [0..1] open wrought-iron manor courtyard gate.
     * Features true open-gap forged vertical iron pickets and arched spearhead finials.
     */
    fun buildSculptedIronGateLeaf(): FloatArray {
        val b = LowPolyMeshBuilder(fullTextureUvMode = true)
        val frameR = 0.22f; val frameG = 0.24f; val frameB = 0.28f
        val goldR = 0.72f; val goldG = 0.60f; val goldB = 0.30f

        // Heavy side stiles
        b.addChamferedBox(0f, 0f, 0.05f, 0.055f, 0.94f, 0.95f, bevel = 0.012f, r = frameR, g = frameG, b = frameB)
        b.addChamferedBox(0.945f, 0f, 0.05f, 1.0f, 0.94f, 0.95f, bevel = 0.012f, r = frameR, g = frameG, b = frameB)

        // Bottom solid kick plate + mid rail + top rail
        b.addChamferedBox(0.05f, 0.01f, 0.08f, 0.95f, 0.11f, 0.92f, bevel = 0.015f, r = frameR * 0.92f, g = frameG * 0.92f, b = frameB * 0.92f)
        b.addChamferedBox(0.05f, 0.43f, 0.14f, 0.95f, 0.49f, 0.86f, bevel = 0.012f, r = frameR, g = frameG, b = frameB)
        b.addChamferedBox(0.05f, 0.86f, 0.12f, 0.95f, 0.92f, 0.88f, bevel = 0.012f, r = frameR, g = frameG, b = frameB)

        // 8 open-gap vertical forged wrought-iron pickets with arched top height & spear finials
        val count = 8
        for (i in 0 until count) {
            val t = (i + 0.5f) / count
            val px = 0.09f + t * 0.82f
            val archBoost = sin(t * PI).toFloat() * 0.045f
            val spearBaseY = 0.93f + archBoost
            // Vertical iron bar
            b.addCylinder(px, 0.105f, 0.50f, radius = 0.018f, height = spearBaseY - 0.105f, segments = 8, r = 0.25f, g = 0.27f, b = 0.31f)
            // Ornamental collar ring
            b.addCylinder(px, 0.49f, 0.50f, radius = 0.028f, height = 0.025f, segments = 8, r = goldR, g = goldG, b = goldB)
            // Spearhead finial
            b.addPyramidTooth(
                bx = px, by = spearBaseY, bz = 0.50f,
                halfW = 0.022f, halfD = 0.22f,
                tipX = px, tipY = (spearBaseY + 0.068f).coerceAtMost(1.0f), tipZ = 0.50f,
                r = goldR, g = goldG, b = goldB
            )
        }

        // Riveted iron lockbox plate near latch side
        b.addChamferedBox(0.79f, 0.39f, 0.02f, 0.95f, 0.53f, 0.98f, bevel = 0.012f, r = 0.18f, g = 0.19f, b = 0.22f)
        return b.toFloatArray()
    }

    /**
     * Normalized [0..1] x [0..1] x [0..1] heavy armored steel Safe Vault Door
     * with recessed plate, combination dial, 4-spoke chrome wheel, and protruding locking bolts.
     */
    fun buildSculptedSafeDoorLeaf(): FloatArray {
        val b = LowPolyMeshBuilder(fullTextureUvMode = true)
        val steelR = 0.44f; val steelG = 0.47f; val steelB = 0.52f
        val chromeR = 0.82f; val chromeG = 0.85f; val chromeB = 0.88f

        // Heavy beveled main vault slab
        b.addChamferedBox(0f, 0f, 0.05f, 1.0f, 1.0f, 0.92f, bevel = 0.032f, r = steelR, g = steelG, b = steelB, bevelBottom = true)
        // Raised inner reinforcement plate on front (+Z)
        b.addChamferedBox(0.10f, 0.10f, 0.82f, 0.90f, 0.90f, 1.0f, bevel = 0.024f, r = 0.36f, g = 0.39f, b = 0.44f)

        // Combination dial housing (upper center)
        b.addOrientedBox(0.50f, 0.72f, 1.04f, 0.085f, 0.085f, 0.055f, r = 0.22f, g = 0.24f, b = 0.28f)
        b.addOrientedBox(0.50f, 0.72f, 1.09f, 0.055f, 0.055f, 0.035f, r = chromeR, g = chromeG, b = chromeB)

        // 4-spoke vault handwheel on front (+Z)
        b.addOrientedBox(0.50f, 0.44f, 1.08f, 0.055f, 0.055f, 0.10f, r = chromeR, g = chromeG, b = chromeB)
        for (aDeg in listOf(0f, 90f, 45f, -45f)) {
            b.addOrientedBox(0.50f, 0.44f, 1.15f, 0.17f, 0.024f, 0.032f, rollDeg = aDeg, r = chromeR, g = chromeG, b = chromeB)
        }
        // Brass keyhole plate + hinge barrels
        b.addChamferedBox(0.70f, 0.41f, 0.96f, 0.79f, 0.50f, 1.03f, bevel = 0.008f, r = 0.88f, g = 0.72f, b = 0.26f)
        for (hy in listOf(0.20f, 0.80f)) {
            b.addCylinder(0.02f, hy - 0.06f, 0.96f, radius = 0.032f, height = 0.12f, segments = 8, r = 0.28f, g = 0.30f, b = 0.34f)
        }
        // Protruding chrome locking bolts on latch edge
        for (by in listOf(0.22f, 0.50f, 0.78f)) {
            b.addChamferedBox(0.96f, by - 0.035f, 0.36f, 1.07f, by + 0.035f, 0.64f, bevel = 0.012f, r = chromeR, g = chromeG, b = chromeB)
        }
        return b.toFloatArray()
    }

    /**
     * Ergonomic brass door lever handle centered at mount origin; lever points toward -X (hinge side)
     * and protrudes toward +Z.
     */
    fun buildDoorLeverHandle(): FloatArray {
        val b = LowPolyMeshBuilder()
        // Chamfered rosette backplate
        b.addChamferedBox(-0.026f, -0.028f, 0f, 0.026f, 0.028f, 0.012f, bevel = 0.006f, r = 0.92f, g = 0.75f, b = 0.30f)
        // Neck shank extending +Z
        b.addChamferedBox(-0.010f, -0.010f, 0.010f, 0.010f, 0.010f, 0.044f, bevel = 0.004f, r = 0.95f, g = 0.80f, b = 0.36f)
        // Ergonomic curved lever grip extending -X
        b.addChamferedBox(-0.105f, -0.011f, 0.036f, 0.012f, 0.011f, 0.056f, bevel = 0.005f, r = 0.96f, g = 0.82f, b = 0.38f, bevelBottom = true)
        b.addOrientedBox(-0.108f, -0.004f, 0.042f, 0.016f, 0.009f, 0.010f, yawDeg = 18f, r = 0.90f, g = 0.74f, b = 0.32f)
        return b.toFloatArray()
    }

    /**
     * Smooth curved ceramic manor vase using 22-ring rotational lathe (height = 0.34m).
     */
    fun buildCeramicVaseFallback(): FloatArray {
        val b = LowPolyMeshBuilder()
        val profile = listOf(
            0.055f to 0.000f,
            0.068f to 0.016f,
            0.058f to 0.034f,
            0.088f to 0.080f,
            0.120f to 0.140f,
            0.128f to 0.185f,
            0.114f to 0.228f,
            0.072f to 0.268f,
            0.058f to 0.298f,
            0.066f to 0.322f,
            0.076f to 0.338f,
            0.060f to 0.340f
        )
        b.addLatheProfile(
            cx = 0f, bottomY = 0f, cz = 0f,
            profile = profile, segments = 20,
            r = 0.78f, g = 0.44f, b = 0.28f,
            capBottom = true, capTop = false
        ) { _, yNorm ->
            when {
                yNorm < 0.22f -> Triple(0.68f, 0.34f, 0.22f)
                yNorm < 0.62f -> Triple(0.84f, 0.46f, 0.28f)
                yNorm < 0.78f -> Triple(0.92f, 0.84f, 0.72f)
                else -> Triple(0.76f, 0.56f, 0.34f)
            }
        }
        return b.toFloatArray()
    }

    fun buildShockTaser(): FloatArray {
        val b = LowPolyMeshBuilder()
        // Angled ergonomic rubberized pistol grip
        b.addOrientedBox(0f, 0.045f, -0.025f, 0.018f, 0.052f, 0.022f, pitchDeg = -18f, r = 0.16f, g = 0.17f, b = 0.20f)
        // Main upper polymer receiver with chamfered edges
        b.addChamferedBox(-0.024f, 0.078f, -0.055f, 0.024f, 0.126f, 0.095f, bevel = 0.008f, r = 0.20f, g = 0.24f, b = 0.32f, bevelBottom = true)
        // Yellow tactical high-voltage stripe
        b.addChamferedBox(-0.026f, 0.092f, -0.032f, 0.026f, 0.112f, 0.068f, bevel = 0.004f, r = 0.94f, g = 0.76f, b = 0.14f)
        // Trigger guard + safety switch
        b.addOrientedBox(0f, 0.058f, 0.018f, 0.008f, 0.018f, 0.008f, pitchDeg = 12f, r = 0.85f, g = 0.22f, b = 0.18f)
        // Twin stainless steel discharge prongs & arc electrodes
        b.addCylinder(-0.011f, 0.096f, 0.105f, 0.0045f, 0.036f, 8, 0.86f, 0.90f, 0.96f)
        b.addOrientedBox(-0.011f, 0.103f, 0.112f, 0.0045f, 0.0045f, 0.022f, r = 0.88f, g = 0.94f, b = 1.0f)
        b.addOrientedBox(0.011f, 0.103f, 0.112f, 0.0045f, 0.0045f, 0.022f, r = 0.88f, g = 0.94f, b = 1.0f)
        return b.toFloatArray()
    }

    fun buildPepperSpray(): FloatArray {
        val b = LowPolyMeshBuilder()
        // Anodized crimson pressurized canister
        b.addLatheProfile(
            cx = 0f, bottomY = 0f, cz = 0f,
            profile = listOf(
                0.024f to 0f,
                0.028f to 0.008f,
                0.028f to 0.108f,
                0.022f to 0.122f,
                0.022f to 0.144f,
                0.014f to 0.148f
            ),
            segments = 16, r = 0.78f, g = 0.16f, b = 0.16f, capBottom = true, capTop = true
        ) { _, yNorm ->
            when {
                yNorm < 0.74f -> Triple(0.80f, 0.18f, 0.16f)
                yNorm < 0.84f -> Triple(0.18f, 0.18f, 0.20f)
                else -> Triple(0.92f, 0.30f, 0.18f)
            }
        }
        // Flip-top thumb guard + side brass nozzle
        b.addChamferedBox(-0.014f, 0.142f, -0.018f, 0.014f, 0.162f, 0.012f, bevel = 0.003f, r = 0.16f, g = 0.16f, b = 0.18f)
        b.addOrientedBox(0f, 0.136f, 0.020f, 0.007f, 0.006f, 0.014f, r = 0.92f, g = 0.76f, b = 0.26f)
        return b.toFloatArray()
    }

    fun buildCuttingPliers(): FloatArray {
        val b = LowPolyMeshBuilder()
        val gripR = 0.82f; val gripG = 0.14f; val gripB = 0.14f
        val steelR = 0.78f; val steelG = 0.82f; val steelB = 0.86f
        val darkR = 0.22f; val darkG = 0.24f; val darkB = 0.28f

        // Curved ergonomic rubber-dipped crimson handles with palm flare
        b.addOrientedBox(-0.026f, 0.055f, 0f, 0.011f, 0.065f, 0.010f, rollDeg = -14f, r = gripR, g = gripG, b = gripB)
        b.addOrientedBox(0.026f, 0.055f, 0f, 0.011f, 0.065f, 0.010f, rollDeg = 14f, r = gripR, g = gripG, b = gripB)
        b.addOrientedBox(-0.016f, 0.125f, 0f, 0.010f, 0.055f, 0.009f, rollDeg = -6f, r = gripR * 0.9f, g = gripG * 0.9f, b = gripB * 0.9f)
        b.addOrientedBox(0.016f, 0.125f, 0f, 0.010f, 0.055f, 0.009f, rollDeg = 6f, r = gripR * 0.9f, g = gripG * 0.9f, b = gripB * 0.9f)

        // Textured tactile grip ridges along handles
        for (gy in listOf(0.03f, 0.06f, 0.09f, 0.12f)) {
            b.addOrientedBox(-0.024f + (0.12f - gy) * 0.10f, gy, 0f, 0.0125f, 0.004f, 0.0115f, r = darkR, g = darkG, b = darkB)
            b.addOrientedBox(0.024f - (0.12f - gy) * 0.10f, gy, 0f, 0.0125f, 0.004f, 0.0115f, r = darkR, g = darkG, b = darkB)
        }

        // Heavy central cylindrical pivot joint with hex fastener bolt
        b.addCylinder(0f, 0.180f, 0f, 0.026f, 0.024f, 14, steelR, steelG, steelB)
        b.addCylinder(0f, 0.180f, 0.012f, 0.012f, 0.006f, 6, darkR, darkG, darkB)
        b.addCylinder(0f, 0.180f, -0.018f, 0.012f, 0.006f, 6, darkR, darkG, darkB)

        // Precision forged steel cutter jaws with ground shear bevels & wire stripper notch
        b.addOrientedBox(-0.010f, 0.228f, 0f, 0.009f, 0.038f, 0.011f, rollDeg = 11f, r = steelR, g = steelG, b = steelB)
        b.addOrientedBox(0.010f, 0.228f, 0f, 0.009f, 0.038f, 0.011f, rollDeg = -11f, r = steelR, g = steelG, b = steelB)
        b.addOrientedBox(-0.006f, 0.252f, 0f, 0.0055f, 0.022f, 0.008f, rollDeg = 16f, r = steelR * 1.08f, g = steelG * 1.08f, b = steelB * 1.08f)
        b.addOrientedBox(0.006f, 0.252f, 0f, 0.0055f, 0.022f, 0.008f, rollDeg = -16f, r = steelR * 1.08f, g = steelG * 1.08f, b = steelB * 1.08f)
        return b.toFloatArray()
    }

    fun buildFuse(): FloatArray {
        val b = LowPolyMeshBuilder()
        val brassR = 0.94f; val brassG = 0.78f; val brassB = 0.28f
        val copperR = 0.98f; val copperG = 0.58f; val copperB = 0.24f

        // Bottom stamped brass ferrule with rim flange & terminal rivet
        b.addCylinder(0f, 0f, 0f, 0.022f, 0.020f, 14, brassR, brassG, brassB)
        b.addCylinder(0f, 0.018f, 0f, 0.024f, 0.004f, 14, brassR * 0.9f, brassG * 0.9f, brassB * 0.9f)
        b.addCylinder(0f, -0.004f, 0f, 0.008f, 0.005f, 8, 0.82f, 0.85f, 0.88f)

        // Clear transparent high-voltage cylindrical glass cartridge body
        b.addCylinder(0f, 0.022f, 0f, 0.0185f, 0.060f, 14, 0.80f, 0.92f, 0.98f)

        // Fine visible coiled copper/tungsten fuse link filament inside
        b.addCylinder(0f, 0.024f, 0f, 0.0045f, 0.056f, 8, copperR, copperG, copperB)
        for (i in 0 until 5) {
            val fy = 0.030f + i * 0.009f
            b.addCylinder(0f, fy, 0f, 0.0085f, 0.003f, 8, copperR * 1.05f, copperG * 1.05f, copperB * 1.05f)
        }

        // Top stamped brass ferrule with rim flange & terminal rivet
        b.addCylinder(0f, 0.082f, 0f, 0.024f, 0.004f, 14, brassR * 0.9f, brassG * 0.9f, brassB * 0.9f)
        b.addCylinder(0f, 0.086f, 0f, 0.022f, 0.020f, 14, brassR, brassG, brassB)
        b.addCylinder(0f, 0.106f, 0f, 0.008f, 0.005f, 8, 0.82f, 0.85f, 0.88f)
        return b.toFloatArray()
    }

    fun buildKeyMesh(r: Float, g: Float, bCol: Float): FloatArray {
        val b = LowPolyMeshBuilder()
        // Ornate Victorian cloverleaf pierced key bow (outer frame + central open cutouts)
        b.addChamferedBox(-0.028f, 0f, -0.008f, 0.028f, 0.052f, 0.008f, bevel = 0.007f, r = r, g = g, b = bCol, bevelBottom = true)
        // Pierced cutouts in bow (simulated via dark contrast apertures)
        b.addOrientedBox(-0.012f, 0.018f, 0f, 0.006f, 0.006f, 0.010f, r = r * 0.45f, g = g * 0.45f, b = bCol * 0.45f)
        b.addOrientedBox(0.012f, 0.018f, 0f, 0.006f, 0.006f, 0.010f, r = r * 0.45f, g = g * 0.45f, b = bCol * 0.45f)
        b.addOrientedBox(-0.012f, 0.034f, 0f, 0.006f, 0.006f, 0.010f, r = r * 0.45f, g = g * 0.45f, b = bCol * 0.45f)
        b.addOrientedBox(0.012f, 0.034f, 0f, 0.006f, 0.006f, 0.010f, r = r * 0.45f, g = g * 0.45f, b = bCol * 0.45f)
        b.addCylinder(0f, 0.026f, 0f, 0.005f, 0.018f, 8, r * 1.1f, g * 1.1f, bCol * 1.1f)

        // Molded collar ring & stepped shoulder stop
        b.addCylinder(0f, 0.052f, 0f, 0.015f, 0.008f, 12, r * 1.05f, g * 1.05f, bCol * 1.05f)
        b.addCylinder(0f, 0.060f, 0f, 0.011f, 0.006f, 10, r * 0.95f, g * 0.95f, bCol * 0.95f)

        // Fluted hexagonal key shaft with longitudinal ward grooves
        b.addCylinder(0f, 0.066f, 0f, 0.008f, 0.108f, 8, r, g, bCol)
        b.addOrientedBox(0f, 0.120f, -0.0085f, 0.0025f, 0.050f, 0.002f, r = r * 0.65f, g = g * 0.65f, b = bCol * 0.65f)

        // 5-step precision bitting teeth flag with ward cutouts
        val teethH = listOf(0.014f, 0.022f, 0.017f, 0.026f, 0.020f)
        for (i in teethH.indices) {
            val ty = 0.128f + i * 0.008f
            val w = teethH[i]
            b.addChamferedBox(0.006f, ty, -0.006f, 0.006f + w, ty + 0.007f, 0.006f, bevel = 0.0018f, r = r * 0.94f, g = g * 0.94f, b = bCol * 0.94f)
        }
        return b.toFloatArray()
    }

    fun buildTableLamp(): FloatArray {
        val b = LowPolyMeshBuilder()
        // Stepped turned brass lamp base with bead moulding
        val profile = listOf(
            0.082f to 0.000f,
            0.078f to 0.015f,
            0.064f to 0.026f,
            0.038f to 0.048f,
            0.024f to 0.085f,
            0.034f to 0.115f,
            0.046f to 0.145f,
            0.028f to 0.175f,
            0.022f to 0.198f,
            0.138f to 0.208f,
            0.112f to 0.315f,
            0.078f to 0.355f,
            0.018f to 0.368f
        )
        b.addLatheProfile(0f, 0f, 0f, profile, segments = 18, r = 0.88f, g = 0.74f, b = 0.38f, capBottom = true, capTop = true) { _, yNorm ->
            when {
                yNorm < 0.52f -> Triple(0.88f, 0.72f, 0.32f) // Polished brass column
                yNorm < 0.58f -> Triple(0.96f, 0.92f, 0.82f) // Kerosene glass burner gallery
                yNorm < 0.95f -> Triple(0.95f, 0.89f, 0.74f) // Pleated vintage silk lampshade
                else -> Triple(0.92f, 0.78f, 0.30f)          // Top brass finial cap
            }
        }
        // Lateral turn-key wick adjuster knob
        b.addCylinder(0.038f, 0.185f, 0f, 0.007f, 0.018f, 8, 0.90f, 0.75f, 0.30f)
        return b.toFloatArray()
    }

    fun buildBrassCandlestick(): FloatArray {
        val b = LowPolyMeshBuilder()
        // Wide saucer drip pan + turned baluster column + candle with dripping wax
        val profile = listOf(
            0.068f to 0.000f,
            0.062f to 0.014f,
            0.052f to 0.022f,
            0.022f to 0.042f,
            0.016f to 0.078f,
            0.026f to 0.115f,
            0.016f to 0.148f,
            0.038f to 0.168f,
            0.019f to 0.176f,
            0.018f to 0.272f,
            0.003f to 0.292f
        )
        b.addLatheProfile(0f, 0f, 0f, profile, segments = 16, r = 0.92f, g = 0.76f, b = 0.30f, capBottom = true, capTop = true) { _, yNorm ->
            when {
                yNorm < 0.58f -> Triple(0.92f, 0.76f, 0.28f) // Antique turned brass column
                yNorm < 0.92f -> Triple(0.96f, 0.93f, 0.86f) // Cream beeswax taper candle
                else -> Triple(0.18f, 0.16f, 0.14f)          // Charred blackened candle wick
            }
        }
        // Scrolled brass finger ring handle
        b.addOrientedBox(0.062f, 0.042f, 0f, 0.006f, 0.024f, 0.006f, rollDeg = 35f, r = 0.90f, g = 0.74f, b = 0.28f)
        b.addOrientedBox(0.082f, 0.062f, 0f, 0.006f, 0.018f, 0.006f, rollDeg = -25f, r = 0.90f, g = 0.74f, b = 0.28f)
        return b.toFloatArray()
    }

    fun buildMetalKettle(): FloatArray {
        val b = LowPolyMeshBuilder()
        val profile = listOf(
            0.098f to 0.000f,
            0.126f to 0.038f,
            0.122f to 0.085f,
            0.104f to 0.126f,
            0.075f to 0.154f,
            0.068f to 0.168f,
            0.022f to 0.192f
        )
        b.addLatheProfile(0f, 0f, 0f, profile, segments = 18, r = 0.72f, g = 0.75f, b = 0.80f, capBottom = true, capTop = true)
        // Multi-segment curved swan-neck pouring spout with steam whistle tip
        b.addOrientedBox(0.118f, 0.082f, 0f, 0.018f, 0.038f, 0.018f, rollDeg = -38f, r = 0.70f, g = 0.73f, b = 0.78f)
        b.addOrientedBox(0.144f, 0.128f, 0f, 0.014f, 0.032f, 0.014f, rollDeg = -18f, r = 0.74f, g = 0.77f, b = 0.82f)
        b.addOrientedBox(0.158f, 0.154f, 0f, 0.011f, 0.016f, 0.011f, rollDeg = 15f, r = 0.88f, g = 0.74f, b = 0.28f) // Brass whistle

        // Heavy arched steel bail handle with turned dark walnut insulator grip
        b.addOrientedBox(-0.112f, 0.112f, 0f, 0.010f, 0.068f, 0.010f, rollDeg = 16f, r = 0.24f, g = 0.26f, b = 0.30f)
        b.addOrientedBox(0f, 0.188f, 0f, 0.105f, 0.009f, 0.009f, r = 0.24f, g = 0.26f, b = 0.30f)
        b.addCylinder(0f, 0.188f, 0f, 0.018f, 0.065f, 10, 0.44f, 0.28f, 0.18f) // Walnut grip
        return b.toFloatArray()
    }

    fun buildVintageRadio(): FloatArray {
        val b = LowPolyMeshBuilder()
        // Art-deco waterfall curved walnut cabinet with bevels
        b.addChamferedBox(-0.135f, 0f, -0.068f, 0.135f, 0.160f, 0.068f, bevel = 0.016f, r = 0.44f, g = 0.28f, b = 0.18f, bevelBottom = true)
        // Louvered horizontal speaker cloth grille with routed slats
        b.addChamferedBox(-0.108f, 0.035f, 0.064f, 0.018f, 0.132f, 0.072f, bevel = 0.004f, r = 0.74f, g = 0.64f, b = 0.46f)
        for (sy in listOf(0.052f, 0.072f, 0.092f, 0.112f)) {
            b.addOrientedBox(-0.045f, sy, 0.073f, 0.058f, 0.004f, 0.002f, r = 0.28f, g = 0.18f, b = 0.12f)
        }

        // Backlit amber circular frequency tuning dial with needle
        b.addCylinder(0.070f, 0.105f, 0.068f, 0.032f, 0.006f, 14, 0.96f, 0.86f, 0.50f)
        b.addOrientedBox(0.070f, 0.105f, 0.073f, 0.0025f, 0.024f, 0.003f, rollDeg = 24f, r = 0.88f, g = 0.18f, b = 0.14f)

        // Twin fluted bakelite volume and tuning control knobs
        b.addCylinder(0.048f, 0.042f, 0.072f, 0.015f, 0.016f, 10, 0.20f, 0.18f, 0.16f)
        b.addCylinder(0.095f, 0.042f, 0.072f, 0.015f, 0.016f, 10, 0.20f, 0.18f, 0.16f)

        // Chrome multi-stage telescoping whip antenna
        b.addCylinder(-0.105f, 0.155f, -0.025f, 0.006f, 0.085f, 8, 0.86f, 0.88f, 0.92f)
        b.addCylinder(-0.105f, 0.238f, -0.025f, 0.004f, 0.095f, 6, 0.92f, 0.94f, 0.98f)
        return b.toFloatArray()
    }

    fun buildPorcelainMug(): FloatArray {
        val b = LowPolyMeshBuilder()
        val profile = listOf(
            0.042f to 0.0f,
            0.048f to 0.016f,
            0.046f to 0.098f,
            0.049f to 0.112f,
            0.041f to 0.112f,
            0.038f to 0.020f,
            0.002f to 0.015f
        )
        b.addLatheProfile(0f, 0f, 0f, profile, segments = 16, r = 0.95f, g = 0.92f, b = 0.86f, capBottom = true, capTop = false)
        // Ergonomic D-shaped handle with thumb rest
        b.addChamferedBox(0.042f, 0.024f, -0.009f, 0.072f, 0.088f, 0.009f, bevel = 0.005f, r = 0.93f, g = 0.90f, b = 0.84f)
        b.addOrientedBox(0.068f, 0.086f, 0f, 0.008f, 0.005f, 0.007f, r = 0.93f, g = 0.90f, b = 0.84f)
        return b.toFloatArray()
    }

    fun buildCrossPeinHammerFallback(): FloatArray {
        val b = LowPolyMeshBuilder()
        // Turned hickory handle with grip taper & swell
        b.addCylinder(0f, 0f, 0f, 0.017f, 0.335f, 12, 0.62f, 0.44f, 0.28f)
        b.addCylinder(0f, 0.02f, 0f, 0.020f, 0.075f, 12, 0.52f, 0.36f, 0.22f) // Grip swell
        // Hardened forged steel hammer head with cylindrical poll and tapered cross pein
        b.addCylinder(0f, 0.30f, 0.022f, 0.024f, 0.048f, 10, 0.74f, 0.78f, 0.82f)
        b.addChamferedBox(-0.019f, 0.284f, -0.072f, 0.019f, 0.316f, 0.018f, bevel = 0.006f, r = 0.68f, g = 0.72f, b = 0.76f)
        b.addOrientedBox(0f, 0.30f, -0.074f, 0.015f, 0.004f, 0.012f, r = 0.82f, g = 0.86f, b = 0.90f)
        return b.toFloatArray()
    }

    fun buildCrowbarFallback(): FloatArray {
        val b = LowPolyMeshBuilder()
        val coatR = 0.82f; val coatG = 0.15f; val coatB = 0.15f
        val steelR = 0.78f; val steelG = 0.82f; val steelB = 0.86f

        // Octagonal faceted forged steel shaft with industrial crimson enamel coat
        b.addCylinder(0f, 0.045f, 0f, 0.016f, 0.355f, 8, coatR, coatG, coatB)

        // Lower straight pry chisel end with beveled ground edge
        b.addChamferedBox(-0.016f, 0.002f, -0.008f, 0.016f, 0.048f, 0.008f, bevel = 0.003f, r = steelR, g = steelG, b = steelB)
        b.addOrientedBox(0f, 0.004f, 0f, 0.018f, 0.005f, 0.003f, r = steelR * 1.1f, g = steelG * 1.1f, b = steelB * 1.1f)

        // Upper swan-neck gooseneck high-leverage curve
        b.addOrientedBox(0f, 0.408f, 0.022f, 0.015f, 0.022f, 0.038f, pitchDeg = 28f, r = coatR * 0.9f, g = coatG * 0.9f, b = coatB * 0.9f)
        b.addOrientedBox(0f, 0.435f, 0.058f, 0.015f, 0.020f, 0.034f, pitchDeg = 55f, r = steelR, g = steelG, b = steelB)

        // Forged split claw with beveled nail puller V-notch
        b.addChamferedBox(-0.022f, 0.438f, 0.068f, -0.003f, 0.468f, 0.098f, bevel = 0.003f, r = steelR, g = steelG, b = steelB)
        b.addChamferedBox(0.003f, 0.438f, 0.068f, 0.022f, 0.468f, 0.098f, bevel = 0.003f, r = steelR, g = steelG, b = steelB)
        return b.toFloatArray()
    }

    fun buildWrenchFallback(): FloatArray {
        val b = LowPolyMeshBuilder()
        val steelR = 0.74f; val steelG = 0.78f; val steelB = 0.82f
        val brassR = 0.92f; val brassG = 0.76f; val brassB = 0.28f

        // Drop-forged I-beam ergonomic handle with central recessed webbing
        b.addChamferedBox(-0.018f, 0.035f, -0.009f, 0.018f, 0.275f, 0.009f, bevel = 0.003f, r = steelR, g = steelG, b = steelB, bevelBottom = true)
        b.addChamferedBox(-0.012f, 0.045f, -0.0105f, 0.012f, 0.265f, 0.0105f, bevel = 0.002f, r = steelR * 0.82f, g = steelG * 0.82f, b = steelB * 0.82f)

        // Base hanging teardrop eyelet hole
        b.addCylinder(0f, 0.022f, 0f, 0.018f, 0.016f, 10, steelR, steelG, steelB)
        b.addCylinder(0f, 0.022f, 0f, 0.008f, 0.020f, 8, 0.22f, 0.24f, 0.28f)

        // Wrench head with fixed jaw and calibrated millimeter gauge rack
        b.addChamferedBox(-0.038f, 0.270f, -0.013f, 0.038f, 0.355f, 0.013f, bevel = 0.005f, r = steelR, g = steelG, b = steelB)
        b.addChamferedBox(-0.042f, 0.330f, -0.012f, -0.012f, 0.378f, 0.012f, bevel = 0.004f, r = steelR * 1.05f, g = steelG * 1.05f, b = steelB * 1.05f)

        // Knurled brass worm gear thumb adjuster wheel
        b.addCylinder(0.012f, 0.292f, 0f, 0.014f, 0.022f, 12, brassR, brassG, brassB)

        // Moveable adjustable jaw with precision milled gripping teeth
        b.addChamferedBox(0.008f, 0.328f, -0.012f, 0.038f, 0.375f, 0.012f, bevel = 0.004f, r = steelR * 1.05f, g = steelG * 1.05f, b = steelB * 1.05f)
        return b.toFloatArray()
    }
}
