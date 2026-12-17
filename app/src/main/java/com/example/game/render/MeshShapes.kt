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
        // Crossed ergonomic rubber-dipped crimson handles
        b.addOrientedBox(-0.024f, 0.09f, 0f, 0.012f, 0.095f, 0.010f, rollDeg = -11f, r = 0.78f, g = 0.16f, b = 0.16f)
        b.addOrientedBox(0.024f, 0.09f, 0f, 0.012f, 0.095f, 0.010f, rollDeg = 11f, r = 0.78f, g = 0.16f, b = 0.16f)
        // Central pivot joint & brass rivet
        b.addCylinder(0f, 0.175f, 0f, 0.024f, 0.024f, 12, 0.68f, 0.72f, 0.76f)
        // Twin forged steel jaws tapering to tip
        b.addOrientedBox(-0.009f, 0.235f, 0f, 0.009f, 0.042f, 0.011f, rollDeg = 9f, r = 0.80f, g = 0.84f, b = 0.88f)
        b.addOrientedBox(0.009f, 0.235f, 0f, 0.009f, 0.042f, 0.011f, rollDeg = -9f, r = 0.80f, g = 0.84f, b = 0.88f)
        return b.toFloatArray()
    }

    fun buildFuse(): FloatArray {
        val b = LowPolyMeshBuilder()
        b.addCylinder(0f, 0f, 0f, 0.020f, 0.018f, 12, 0.92f, 0.75f, 0.26f)
        b.addCylinder(0f, 0.018f, 0f, 0.017f, 0.064f, 12, 0.74f, 0.90f, 0.96f)
        b.addCylinder(0f, 0.024f, 0f, 0.004f, 0.052f, 6, 0.98f, 0.62f, 0.22f)
        b.addCylinder(0f, 0.082f, 0f, 0.020f, 0.018f, 12, 0.92f, 0.75f, 0.26f)
        return b.toFloatArray()
    }

    fun buildKeyMesh(r: Float, g: Float, bCol: Float): FloatArray {
        val b = LowPolyMeshBuilder()
        // Ornate pierced bow ring + collar + shaft + bit teeth
        b.addChamferedBox(-0.026f, 0f, -0.007f, 0.026f, 0.048f, 0.007f, bevel = 0.006f, r = r, g = g, b = bCol, bevelBottom = true)
        b.addCylinder(0f, 0.048f, 0f, 0.014f, 0.012f, 10, r, g, bCol)
        b.addCylinder(0f, 0.060f, 0f, 0.0075f, 0.095f, 8, r, g, bCol)
        b.addChamferedBox(0.004f, 0.120f, -0.006f, 0.032f, 0.150f, 0.006f, bevel = 0.003f, r = r * 0.95f, g = g * 0.95f, b = bCol * 0.95f)
        return b.toFloatArray()
    }

    fun buildTableLamp(): FloatArray {
        val b = LowPolyMeshBuilder()
        val profile = listOf(
            0.072f to 0.000f,
            0.068f to 0.022f,
            0.038f to 0.045f,
            0.022f to 0.090f,
            0.030f to 0.128f,
            0.018f to 0.185f,
            0.125f to 0.195f,
            0.098f to 0.315f,
            0.075f to 0.345f
        )
        b.addLatheProfile(0f, 0f, 0f, profile, segments = 16, r = 0.85f, g = 0.72f, b = 0.42f, capBottom = true, capTop = true) { _, yNorm ->
            when {
                yNorm < 0.54f -> Triple(0.84f, 0.66f, 0.28f)
                else -> Triple(0.96f, 0.88f, 0.68f)
            }
        }
        return b.toFloatArray()
    }

    fun buildBrassCandlestick(): FloatArray {
        val b = LowPolyMeshBuilder()
        val profile = listOf(
            0.056f to 0.000f,
            0.046f to 0.018f,
            0.016f to 0.048f,
            0.024f to 0.095f,
            0.015f to 0.145f,
            0.036f to 0.165f,
            0.018f to 0.172f,
            0.017f to 0.265f,
            0.004f to 0.282f
        )
        b.addLatheProfile(0f, 0f, 0f, profile, segments = 14, r = 0.90f, g = 0.74f, b = 0.30f, capBottom = true, capTop = true) { _, yNorm ->
            when {
                yNorm < 0.60f -> Triple(0.90f, 0.74f, 0.28f)
                yNorm < 0.94f -> Triple(0.96f, 0.93f, 0.84f)
                else -> Triple(0.22f, 0.18f, 0.16f)
            }
        }
        return b.toFloatArray()
    }

    fun buildMetalKettle(): FloatArray {
        val b = LowPolyMeshBuilder()
        val profile = listOf(
            0.095f to 0.000f,
            0.115f to 0.042f,
            0.106f to 0.105f,
            0.072f to 0.148f,
            0.068f to 0.158f,
            0.020f to 0.182f
        )
        b.addLatheProfile(0f, 0f, 0f, profile, segments = 16, r = 0.68f, g = 0.72f, b = 0.78f, capBottom = true, capTop = true)
        // Curved spout + arched handle
        b.addOrientedBox(0.115f, 0.095f, 0f, 0.016f, 0.052f, 0.016f, rollDeg = -34f, r = 0.64f, g = 0.68f, b = 0.74f)
        b.addOrientedBox(-0.108f, 0.105f, 0f, 0.012f, 0.060f, 0.014f, rollDeg = 14f, r = 0.18f, g = 0.16f, b = 0.16f)
        return b.toFloatArray()
    }

    fun buildVintageRadio(): FloatArray {
        val b = LowPolyMeshBuilder()
        b.addChamferedBox(-0.13f, 0f, -0.065f, 0.13f, 0.155f, 0.065f, bevel = 0.014f, r = 0.44f, g = 0.28f, b = 0.18f, bevelBottom = true)
        b.addChamferedBox(-0.10f, 0.03f, 0.062f, 0.02f, 0.125f, 0.070f, bevel = 0.004f, r = 0.72f, g = 0.62f, b = 0.44f)
        b.addChamferedBox(0.035f, 0.08f, 0.062f, 0.105f, 0.125f, 0.070f, bevel = 0.003f, r = 0.96f, g = 0.84f, b = 0.48f)
        b.addCylinder(0.055f, 0.042f, 0.068f, 0.014f, 0.014f, 8, 0.88f, 0.72f, 0.28f)
        b.addCylinder(0.095f, 0.042f, 0.068f, 0.014f, 0.014f, 8, 0.88f, 0.72f, 0.28f)
        b.addCylinder(-0.095f, 0.150f, -0.025f, 0.005f, 0.15f, 6, 0.84f, 0.86f, 0.90f)
        return b.toFloatArray()
    }

    fun buildHardcoverBook(): FloatArray {
        val b = LowPolyMeshBuilder()
        b.addChamferedBox(-0.095f, 0f, -0.125f, 0.095f, 0.044f, 0.125f, bevel = 0.006f, r = 0.48f, g = 0.16f, b = 0.16f, bevelBottom = true)
        b.addBox(-0.080f, 0.006f, -0.116f, 0.086f, 0.038f, 0.116f, r = 0.92f, g = 0.87f, b = 0.76f)
        b.addBox(-0.096f, 0.008f, -0.092f, -0.088f, 0.036f, 0.092f, r = 0.88f, g = 0.72f, b = 0.26f)
        return b.toFloatArray()
    }

    fun buildAlarmClock(): FloatArray {
        val b = LowPolyMeshBuilder()
        b.addCylinder(0f, 0.012f, 0f, 0.058f, 0.095f, 14, 0.30f, 0.44f, 0.38f)
        b.addCylinder(0f, 0.020f, 0.048f, 0.046f, 0.018f, 14, 0.96f, 0.93f, 0.84f)
        b.addCylinder(-0.042f, 0.105f, 0f, 0.020f, 0.024f, 10, 0.90f, 0.74f, 0.28f)
        b.addCylinder(0.042f, 0.105f, 0f, 0.020f, 0.024f, 10, 0.90f, 0.74f, 0.28f)
        return b.toFloatArray()
    }

    fun buildPorcelainMug(): FloatArray {
        val b = LowPolyMeshBuilder()
        val profile = listOf(
            0.040f to 0.0f,
            0.045f to 0.015f,
            0.044f to 0.095f,
            0.047f to 0.108f,
            0.039f to 0.108f,
            0.036f to 0.018f,
            0.002f to 0.014f
        )
        b.addLatheProfile(0f, 0f, 0f, profile, segments = 14, r = 0.94f, g = 0.91f, b = 0.85f, capBottom = true, capTop = false)
        b.addChamferedBox(0.040f, 0.028f, -0.008f, 0.068f, 0.082f, 0.008f, bevel = 0.004f, r = 0.92f, g = 0.89f, b = 0.83f)
        return b.toFloatArray()
    }

    fun buildCrossPeinHammerFallback(): FloatArray {
        val b = LowPolyMeshBuilder()
        b.addCylinder(0f, 0f, 0f, 0.016f, 0.34f, 10, 0.56f, 0.38f, 0.22f)
        b.addChamferedBox(-0.022f, 0.285f, -0.065f, 0.022f, 0.335f, 0.065f, bevel = 0.008f, r = 0.32f, g = 0.34f, b = 0.38f, bevelBottom = true)
        return b.toFloatArray()
    }

    fun buildCrowbarFallback(): FloatArray {
        val b = LowPolyMeshBuilder()
        b.addCylinder(0f, 0f, 0f, 0.015f, 0.42f, 8, 0.76f, 0.18f, 0.16f)
        b.addOrientedBox(0f, 0.43f, 0.035f, 0.016f, 0.022f, 0.048f, pitchDeg = 32f, r = 0.68f, g = 0.70f, b = 0.74f)
        return b.toFloatArray()
    }

    fun buildWrenchFallback(): FloatArray {
        val b = LowPolyMeshBuilder()
        b.addChamferedBox(-0.014f, 0f, -0.007f, 0.014f, 0.30f, 0.007f, bevel = 0.003f, r = 0.72f, g = 0.74f, b = 0.78f, bevelBottom = true)
        b.addChamferedBox(-0.036f, 0.28f, -0.012f, 0.036f, 0.36f, 0.012f, bevel = 0.005f, r = 0.74f, g = 0.76f, b = 0.80f, bevelBottom = true)
        return b.toFloatArray()
    }
}
