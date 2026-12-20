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

        // Core recessed central panel slab (deepened for natural panel-pocket AO around stiles & rails)
        b.addChamferedBox(
            stileW - 0.01f, botRailTop - 0.01f, 0.24f,
            1f - stileW + 0.01f, topRailBot + 0.01f, 0.76f,
            bevel = 0.018f, r = 0.72f, g = 0.69f, b = 0.66f, faceShade = 0.04f, edgeWear = 0.04f
        )

        // Outer vertical stiles (hinge + latch)
        b.addChamferedBox(0f, 0f, 0f, stileW, 1f, 1f, bevel = 0.022f, r = 0.96f, g = 0.94f, b = 0.92f, edgeWear = 0.08f)
        b.addChamferedBox(1f - stileW, 0f, 0f, 1f, 1f, 1f, bevel = 0.022f, r = 0.96f, g = 0.94f, b = 0.92f, edgeWear = 0.08f)
        // Center mullion stile
        b.addChamferedBox(0.455f, botRailTop, 0.04f, 0.545f, topRailBot, 0.96f, bevel = 0.02f, r = 0.95f, g = 0.93f, b = 0.91f, edgeWear = 0.075f)

        // Horizontal rails (bottom kick slightly weathered, mid lock rail, top rail)
        b.addChamferedBox(stileW - 0.005f, 0f, 0f, 1f - stileW + 0.005f, botRailTop, 1f, bevel = 0.022f, r = 0.86f, g = 0.83f, b = 0.80f, edgeWear = 0.08f)
        b.addChamferedBox(stileW - 0.005f, lockRailBot, 0.02f, 1f - stileW + 0.005f, lockRailTop, 0.98f, bevel = 0.02f, r = 0.95f, g = 0.93f, b = 0.91f, edgeWear = 0.08f)
        b.addChamferedBox(stileW - 0.005f, topRailBot, 0f, 1f - stileW + 0.005f, 1f, 1f, bevel = 0.022f, r = 0.94f, g = 0.92f, b = 0.90f, edgeWear = 0.075f)

        // 4 raised beveled relief panels (2 upper, 2 lower) on both faces with worn ridge highlights
        val panelCols = listOf(0.18f to 0.415f, 0.585f to 0.82f)
        val panelRows = listOf((botRailTop + 0.035f) to (lockRailBot - 0.035f), (lockRailTop + 0.035f) to (topRailBot - 0.035f))
        for ((px0, px1) in panelCols) {
            for ((py0, py1) in panelRows) {
                b.addChamferedBox(
                    px0, py0, 0.08f,
                    px1, py1, 0.92f,
                    bevel = 0.035f, r = 1.0f, g = 0.97f, b = 0.94f,
                    faceShade = 0.05f, bevelBottom = true, edgeWear = 0.085f
                )
            }
        }

        // Forged iron strap hinge plates on hinge stile (x = 0)
        for (hy in listOf(0.18f, 0.78f)) {
            b.addChamferedBox(-0.012f, hy - 0.035f, -0.06f, 0.13f, hy + 0.035f, 1.06f, bevel = 0.01f, r = 0.25f, g = 0.24f, b = 0.26f, edgeWear = 0.09f)
        }
        // Brass escutcheon backplate around lockset
        b.addChamferedBox(0.83f, 0.405f, -0.045f, 0.92f, 0.515f, 1.045f, bevel = 0.012f, r = 0.92f, g = 0.75f, b = 0.30f, edgeWear = 0.085f)

        return b.toFloatArray()
    }

    /**
     * Normalized [0..1] x [0..1] x [0..1] open wrought-iron manor courtyard gate.
     * Features true open-gap forged vertical iron pickets and arched spearhead finials.
     */
    fun buildSculptedIronGateLeaf(): FloatArray {
        val b = LowPolyMeshBuilder(fullTextureUvMode = true)
        val frameR = 0.22f; val frameG = 0.24f; val frameB = 0.28f
        val goldR = 0.80f; val goldG = 0.67f; val goldB = 0.34f

        // Heavy side stiles with worn bare-iron rim edge wear
        b.addChamferedBox(0f, 0f, 0.05f, 0.055f, 0.94f, 0.95f, bevel = 0.012f, r = frameR, g = frameG, b = frameB, edgeWear = 0.085f)
        b.addChamferedBox(0.945f, 0f, 0.05f, 1.0f, 0.94f, 0.95f, bevel = 0.012f, r = frameR, g = frameG, b = frameB, edgeWear = 0.085f)

        // Bottom solid kick plate + mid rail + top rail
        b.addChamferedBox(0.05f, 0.01f, 0.08f, 0.95f, 0.11f, 0.92f, bevel = 0.015f, r = frameR * 0.82f, g = frameG * 0.82f, b = frameB * 0.84f, edgeWear = 0.08f)
        b.addChamferedBox(0.05f, 0.43f, 0.14f, 0.95f, 0.49f, 0.86f, bevel = 0.012f, r = frameR, g = frameG, b = frameB, edgeWear = 0.08f)
        b.addChamferedBox(0.05f, 0.86f, 0.12f, 0.95f, 0.92f, 0.88f, bevel = 0.012f, r = frameR, g = frameG, b = frameB, edgeWear = 0.08f)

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
        b.addChamferedBox(0.79f, 0.39f, 0.02f, 0.95f, 0.53f, 0.98f, bevel = 0.012f, r = 0.16f, g = 0.17f, b = 0.20f, edgeWear = 0.085f)
        return b.toFloatArray()
    }

    /**
     * Normalized [0..1] x [0..1] x [0..1] heavy armored steel Safe Vault Door
     * with recessed plate, combination dial, 4-spoke chrome wheel, and protruding locking bolts.
     */
    fun buildSculptedSafeDoorLeaf(): FloatArray {
        val b = LowPolyMeshBuilder(fullTextureUvMode = true)
        val steelR = 0.42f; val steelG = 0.45f; val steelB = 0.50f
        val chromeR = 0.84f; val chromeG = 0.87f; val chromeB = 0.90f

        // Heavy beveled main vault slab with worn steel edge sheen
        b.addChamferedBox(0f, 0f, 0.05f, 1.0f, 1.0f, 0.92f, bevel = 0.032f, r = steelR, g = steelG, b = steelB, bevelBottom = true, edgeWear = 0.095f)
        // Recessed inner reinforcement plate on front (+Z) darkened slightly for crevice AO
        b.addChamferedBox(0.10f, 0.10f, 0.82f, 0.90f, 0.90f, 1.0f, bevel = 0.024f, r = 0.29f, g = 0.32f, b = 0.37f, edgeWear = 0.085f)

        // Combination dial housing (upper center)
        b.addOrientedBox(0.50f, 0.72f, 1.04f, 0.085f, 0.085f, 0.055f, r = 0.18f, g = 0.20f, b = 0.24f)
        b.addOrientedBox(0.50f, 0.72f, 1.09f, 0.055f, 0.055f, 0.035f, r = chromeR, g = chromeG, b = chromeB)

        // 4-spoke vault handwheel on front (+Z)
        b.addOrientedBox(0.50f, 0.44f, 1.08f, 0.055f, 0.055f, 0.10f, r = chromeR, g = chromeG, b = chromeB)
        for (aDeg in listOf(0f, 90f, 45f, -45f)) {
            b.addOrientedBox(0.50f, 0.44f, 1.15f, 0.17f, 0.024f, 0.032f, rollDeg = aDeg, r = chromeR, g = chromeG, b = chromeB)
        }
        // Brass keyhole plate + hinge barrels
        b.addChamferedBox(0.70f, 0.41f, 0.96f, 0.79f, 0.50f, 1.03f, bevel = 0.008f, r = 0.88f, g = 0.72f, b = 0.26f, edgeWear = 0.085f)
        for (hy in listOf(0.20f, 0.80f)) {
            b.addCylinder(0.02f, hy - 0.06f, 0.96f, radius = 0.032f, height = 0.12f, segments = 8, r = 0.24f, g = 0.26f, b = 0.30f)
        }
        // Protruding chrome locking bolts on latch edge
        for (by in listOf(0.22f, 0.50f, 0.78f)) {
            b.addChamferedBox(0.96f, by - 0.035f, 0.36f, 1.07f, by + 0.035f, 0.64f, bevel = 0.012f, r = chromeR, g = chromeG, b = chromeB, edgeWear = 0.095f)
        }
        return b.toFloatArray()
    }

    /**
     * Ergonomic Georgian brass door lever handle centered at mount origin; lever points toward -X (hinge side)
     * and protrudes toward +Z, featuring a chamfered backplate, keyhole escutcheon, screw heads, and contoured grip.
     */
    fun buildDoorLeverHandle(): FloatArray {
        val b = LowPolyMeshBuilder()
        // Long Georgian chamfered backplate with subtle patina darkening + worn rim
        b.addChamferedBox(-0.025f, -0.078f, 0f, 0.025f, 0.056f, 0.011f, bevel = 0.005f, r = 0.80f, g = 0.63f, b = 0.23f, edgeWear = 0.085f)
        // Top & bottom brass mounting screws
        b.addCylinder(0f, 0.042f, 0.008f, 0.0045f, 0.006f, 6, 0.58f, 0.44f, 0.16f)
        b.addCylinder(0f, -0.064f, 0.008f, 0.0045f, 0.006f, 6, 0.58f, 0.44f, 0.16f)
        // Dark recessed keyhole escutcheon below handle
        b.addChamferedBox(-0.007f, -0.052f, 0.008f, 0.007f, -0.024f, 0.013f, bevel = 0.002f, r = 0.11f, g = 0.10f, b = 0.09f)
        // Turned circular rosette & stepped neck shank (crevice shadow between collar & plate)
        b.addOrientedBox(0f, 0f, 0.015f, 0.019f, 0.019f, 0.006f, r = 0.86f, g = 0.70f, b = 0.28f)
        b.addChamferedBox(-0.010f, -0.010f, 0.018f, 0.010f, 0.010f, 0.046f, bevel = 0.004f, r = 0.92f, g = 0.77f, b = 0.34f, edgeWear = 0.08f)
        // Ergonomic stepped lever grip (brighter worn grip edge) + curved safety return tip
        b.addChamferedBox(-0.098f, -0.011f, 0.038f, 0.012f, 0.011f, 0.057f, bevel = 0.005f, r = 0.96f, g = 0.82f, b = 0.38f, bevelBottom = true, edgeWear = 0.09f)
        b.addChamferedBox(-0.072f, -0.013f, 0.040f, -0.024f, 0.013f, 0.059f, bevel = 0.004f, r = 0.98f, g = 0.85f, b = 0.44f, bevelBottom = true, edgeWear = 0.09f)
        b.addOrientedBox(-0.103f, -0.002f, 0.037f, 0.014f, 0.009f, 0.011f, yawDeg = 28f, r = 0.88f, g = 0.72f, b = 0.30f)
        return b.toFloatArray()
    }

    /**
     * Smooth curved ceramic manor vase using rotational lathe with recessed interior mouth and gilt neck collar (height = 0.32m).
     */
    fun buildCeramicVaseFallback(): FloatArray {
        val b = LowPolyMeshBuilder()
        val profile = listOf(
            0.038f to 0.000f,
            0.046f to 0.015f,
            0.040f to 0.032f,
            0.062f to 0.076f,
            0.077f to 0.132f,
            0.081f to 0.174f,
            0.073f to 0.214f,
            0.048f to 0.252f,
            0.040f to 0.280f,
            0.046f to 0.302f,
            0.052f to 0.318f,
            0.042f to 0.320f
        )
        b.addLatheProfile(
            cx = 0f, bottomY = 0f, cz = 0f,
            profile = profile, segments = 20,
            r = 0.78f, g = 0.44f, b = 0.28f,
            capBottom = true, capTop = false
        ) { _, yNorm ->
            when {
                yNorm < 0.14f -> Triple(0.56f, 0.28f, 0.18f)
                yNorm < 0.24f -> Triple(0.76f, 0.58f, 0.30f)
                yNorm < 0.62f -> Triple(0.84f, 0.46f, 0.28f)
                yNorm < 0.78f -> Triple(0.92f, 0.84f, 0.72f)
                else -> Triple(0.80f, 0.60f, 0.30f)
            }
        }
        // Inner dark throat recess so top opening never looks flat
        b.addLatheProfile(
            cx = 0f, bottomY = 0f, cz = 0f,
            profile = listOf(0.042f to 0.320f, 0.032f to 0.278f, 0.002f to 0.245f),
            segments = 14, r = 0.16f, g = 0.10f, b = 0.08f,
            capBottom = false, capTop = false
        )
        return b.toFloatArray()
    }

    fun buildShockTaser(): FloatArray {
        val b = LowPolyMeshBuilder()
        // Textured rubber grip + flared heel magazine cap
        b.addChamferedBox(-0.019f, 0f, -0.056f, 0.019f, 0.012f, -0.006f, bevel = 0.003f, r = 0.12f, g = 0.13f, b = 0.16f, bevelBottom = true)
        b.addOrientedBox(0f, 0.046f, -0.028f, 0.017f, 0.044f, 0.021f, pitchDeg = -18f, r = 0.17f, g = 0.18f, b = 0.22f)
        b.addOrientedBox(0f, 0.044f, -0.028f, 0.019f, 0.024f, 0.016f, pitchDeg = -18f, r = 0.12f, g = 0.13f, b = 0.15f)
        // Open trigger guard frame + red trigger blade
        b.addChamferedBox(-0.007f, 0.040f, -0.006f, 0.007f, 0.047f, 0.036f, bevel = 0.002f, r = 0.15f, g = 0.16f, b = 0.19f)
        b.addChamferedBox(-0.007f, 0.040f, 0.030f, 0.007f, 0.078f, 0.038f, bevel = 0.002f, r = 0.15f, g = 0.16f, b = 0.19f)
        b.addOrientedBox(0f, 0.062f, 0.012f, 0.0055f, 0.016f, 0.006f, pitchDeg = 16f, r = 0.88f, g = 0.20f, b = 0.16f)
        // Upper polymer receiver + front replaceable cartridge seam
        b.addChamferedBox(-0.024f, 0.076f, -0.066f, 0.024f, 0.124f, 0.062f, bevel = 0.007f, r = 0.20f, g = 0.24f, b = 0.32f, bevelBottom = true)
        b.addChamferedBox(-0.023f, 0.077f, 0.064f, 0.023f, 0.122f, 0.096f, bevel = 0.006f, r = 0.16f, g = 0.18f, b = 0.22f, bevelBottom = true)
        // Yellow tactical high-voltage chevron band + side vents
        b.addChamferedBox(-0.0255f, 0.090f, -0.038f, 0.0255f, 0.110f, 0.044f, bevel = 0.003f, r = 0.94f, g = 0.76f, b = 0.14f)
        for (vz in listOf(-0.022f, -0.002f, 0.018f)) {
            b.addBox(-0.026f, 0.095f, vz - 0.004f, 0.026f, 0.105f, vz + 0.004f, 0.12f, 0.14f, 0.18f)
        }
        // Top iron sights + glowing cyan LED status jewel
        b.addBox(-0.006f, 0.122f, -0.056f, 0.006f, 0.129f, -0.038f, 0.18f, 0.92f, 1.0f)
        b.addBox(-0.008f, 0.122f, 0.074f, 0.008f, 0.129f, 0.088f, 0.34f, 0.38f, 0.44f)
        // Ceramic probe collars + twin steel discharge prongs & central arc tips
        for (sx in floatArrayOf(-0.011f, 0.011f)) {
            b.addOrientedBox(sx, 0.100f, 0.098f, 0.006f, 0.006f, 0.006f, r = 0.82f, g = 0.84f, b = 0.88f)
            b.addOrientedBox(sx, 0.100f, 0.112f, 0.0038f, 0.0038f, 0.013f, r = 0.88f, g = 0.95f, b = 1.0f)
        }
        b.addOrientedBox(0f, 0.100f, 0.106f, 0.0028f, 0.0028f, 0.008f, r = 0.42f, g = 0.92f, b = 1.0f)
        return b.toFloatArray()
    }

    fun buildPepperSpray(): FloatArray {
        val b = LowPolyMeshBuilder()
        // Anodized crimson pressurized canister with warning wrap & ribbed polymer collar
        b.addLatheProfile(
            cx = 0f, bottomY = 0f, cz = 0f,
            profile = listOf(
                0.022f to 0f,
                0.027f to 0.006f,
                0.027f to 0.108f,
                0.023f to 0.118f,
                0.024f to 0.124f,
                0.022f to 0.144f,
                0.014f to 0.148f
            ),
            segments = 18, r = 0.78f, g = 0.16f, b = 0.16f, capBottom = true, capTop = true
        ) { _, yNorm ->
            when {
                yNorm < 0.25f -> Triple(0.76f, 0.16f, 0.14f)
                yNorm < 0.34f -> Triple(0.92f, 0.62f, 0.14f)
                yNorm < 0.66f -> Triple(0.14f, 0.14f, 0.16f)
                yNorm < 0.76f -> Triple(0.84f, 0.18f, 0.16f)
                else -> Triple(0.20f, 0.20f, 0.22f)
            }
        }
        // Flip-top thumb safety shroud, red recessed actuator trigger, brass spray nozzle & back keyring
        b.addChamferedBox(-0.015f, 0.142f, -0.018f, 0.015f, 0.161f, 0.012f, bevel = 0.003f, r = 0.16f, g = 0.16f, b = 0.18f)
        b.addChamferedBox(-0.008f, 0.140f, -0.005f, 0.008f, 0.152f, 0.014f, bevel = 0.002f, r = 0.90f, g = 0.20f, b = 0.16f)
        b.addOrientedBox(0f, 0.136f, 0.020f, 0.006f, 0.0055f, 0.007f, r = 0.92f, g = 0.76f, b = 0.26f)
        b.addOrientedBox(0f, 0.136f, 0.026f, 0.003f, 0.003f, 0.002f, r = 0.10f, g = 0.10f, b = 0.12f)
        b.addOrientedBox(0f, 0.134f, -0.023f, 0.008f, 0.008f, 0.003f, r = 0.78f, g = 0.80f, b = 0.84f)
        return b.toFloatArray()
    }

    fun buildCuttingPliers(): FloatArray {
        val b = LowPolyMeshBuilder()
        // Curved multi-segment ergonomic crimson rubber grips + black knuckle guards + inner leaf spring
        for (side in floatArrayOf(-1f, 1f)) {
            b.addOrientedBox(side * 0.032f, 0.044f, 0f, 0.0095f, 0.044f, 0.0095f, rollDeg = side * 6f, r = 0.78f, g = 0.15f, b = 0.15f)
            b.addOrientedBox(side * 0.021f, 0.118f, 0f, 0.0105f, 0.040f, 0.010f, rollDeg = side * 14f, r = 0.84f, g = 0.18f, b = 0.16f)
            // Flared rubber knuckle guard
            b.addOrientedBox(side * 0.019f, 0.152f, 0f, 0.015f, 0.007f, 0.012f, rollDeg = side * 12f, r = 0.14f, g = 0.15f, b = 0.18f)
            // Inner curved steel handle tang
            b.addOrientedBox(side * 0.012f, 0.164f, 0f, 0.007f, 0.018f, 0.008f, rollDeg = side * 10f, r = 0.64f, g = 0.68f, b = 0.74f)
        }
        // Subtle steel return spring strip between handles
        b.addOrientedBox(-0.008f, 0.125f, 0f, 0.002f, 0.024f, 0.003f, rollDeg = -22f, r = 0.78f, g = 0.80f, b = 0.84f)
        b.addOrientedBox(0.008f, 0.125f, 0f, 0.002f, 0.024f, 0.003f, rollDeg = 22f, r = 0.78f, g = 0.80f, b = 0.84f)
        // Machined box-joint pivot hub & protruding brass pivot pins
        b.addOrientedBox(0f, 0.182f, 0f, 0.022f, 0.018f, 0.011f, r = 0.68f, g = 0.72f, b = 0.76f)
        b.addOrientedBox(0f, 0.182f, 0f, 0.009f, 0.009f, 0.014f, r = 0.90f, g = 0.74f, b = 0.28f)
        // Twin beveled tapering steel cutting jaws meeting cleanly at tip
        for (side in floatArrayOf(-1f, 1f)) {
            b.addOrientedBox(side * 0.0085f, 0.232f, 0f, 0.0085f, 0.044f, 0.010f, rollDeg = -side * 10f, r = 0.76f, g = 0.80f, b = 0.85f)
            b.addOrientedBox(side * 0.0035f, 0.236f, 0f, 0.003f, 0.041f, 0.005f, rollDeg = -side * 9f, r = 0.92f, g = 0.94f, b = 0.98f)
        }
        return b.toFloatArray()
    }

    fun buildFuse(): FloatArray {
        val b = LowPolyMeshBuilder()
        // Stepped ribbed copper caps, solder ferrules, faceted glass body, rating band & diagonal filament
        val profile = listOf(
            0.017f to 0.000f,
            0.0195f to 0.004f,
            0.0195f to 0.014f,
            0.0175f to 0.016f,
            0.0195f to 0.018f,
            0.0195f to 0.021f,
            0.0155f to 0.022f,
            0.0155f to 0.078f,
            0.0195f to 0.079f,
            0.0195f to 0.082f,
            0.0175f to 0.084f,
            0.0195f to 0.086f,
            0.0195f to 0.096f,
            0.017f to 0.100f
        )
        b.addLatheProfile(
            cx = 0f, bottomY = 0f, cz = 0f,
            profile = profile, segments = 14,
            r = 0.92f, g = 0.74f, b = 0.26f,
            capBottom = true, capTop = true
        ) { _, yNorm ->
            when {
                yNorm < 0.215f || yNorm > 0.785f -> Triple(0.92f, 0.72f, 0.26f)
                yNorm in 0.45f..0.55f -> Triple(0.86f, 0.24f, 0.20f)
                else -> Triple(0.68f, 0.90f, 0.96f)
            }
        }
        // Inner ceramic end plugs + glowing diagonal zig-zag filament
        b.addCylinder(0f, 0.020f, 0f, 0.008f, 0.014f, 8, 0.90f, 0.88f, 0.80f)
        b.addCylinder(0f, 0.066f, 0f, 0.008f, 0.014f, 8, 0.90f, 0.88f, 0.80f)
        b.addOrientedBox(0f, 0.041f, 0f, 0.003f, 0.012f, 0.003f, rollDeg = 22f, r = 1.0f, g = 0.68f, b = 0.22f)
        b.addOrientedBox(0f, 0.059f, 0f, 0.003f, 0.012f, 0.003f, rollDeg = -22f, r = 1.0f, g = 0.68f, b = 0.22f)
        return b.toFloatArray()
    }

    fun buildKeyMesh(r: Float, g: Float, bCol: Float): FloatArray =
        buildKeyMesh(r, g, bCol, variant = 0)

    /**
     * Sculpted antique key with a true pierced hollow oval bow ring, 3-ring turned collar,
     * fluted shaft, and distinct warded bit teeth per key variant (0=Padlock, 1=Safe, 2=Gate).
     */
    fun buildKeyMesh(r: Float, g: Float, bCol: Float, variant: Int): FloatArray {
        val b = LowPolyMeshBuilder()
        val hiR = (r * 1.12f).coerceAtMost(1f)
        val hiG = (g * 1.12f).coerceAtMost(1f)
        val hiB = (bCol * 1.12f).coerceAtMost(1f)

        // True pierced hollow oval bow ring (10 segments around (0, 0.025, 0))
        val bowSegs = 10
        val bowCy = 0.025f
        val rx = 0.022f
        val ry = 0.019f
        for (i in 0 until bowSegs) {
            val a0 = (2.0 * PI * i / bowSegs).toFloat()
            val a1 = (2.0 * PI * (i + 1) / bowSegs).toFloat()
            val x0 = cos(a0) * rx; val y0 = bowCy + sin(a0) * ry
            val x1 = cos(a1) * rx; val y1 = bowCy + sin(a1) * ry
            val dx = x1 - x0; val dy = y1 - y0
            val len = kotlin.math.sqrt(dx * dx + dy * dy).coerceAtLeast(0.004f)
            val roll = Math.toDegrees(kotlin.math.atan2(dy.toDouble(), dx.toDouble())).toFloat()
            b.addOrientedBox(
                cx = (x0 + x1) * 0.5f, cy = (y0 + y1) * 0.5f, cz = 0f,
                hx = len * 0.58f, hy = 0.0050f, hz = 0.0052f,
                rollDeg = roll, r = r, g = g, b = bCol
            )
        }
        // Decorative bow bridge & collar rings (crevice recess darkened in center ring for real metallic depth)
        b.addChamferedBox(-0.008f, 0.043f, -0.0055f, 0.008f, 0.050f, 0.0055f, bevel = 0.002f, r = hiR, g = hiG, b = hiB, edgeWear = 0.085f)
        b.addCylinder(0f, 0.049f, 0f, 0.013f, 0.0045f, 10, hiR, hiG, hiB)
        b.addCylinder(0f, 0.054f, 0f, 0.009f, 0.0045f, 10, r * 0.72f, g * 0.72f, bCol * 0.72f)
        b.addCylinder(0f, 0.059f, 0f, 0.012f, 0.0045f, 10, hiR, hiG, hiB)

        // Tapered shaft & rounded tip
        b.addCylinder(0f, 0.063f, 0f, 0.0068f, 0.086f, 10, r, g, bCol)
        b.addTaperedCylinder(0f, 0.148f, 0f, 0.0068f, 0.0022f, 0.007f, 8, hiR, hiG, hiB)

        // Warded key bit distinct to each lock key
        when (variant) {
            1 -> {
                // SAFE_KEY: precision double-bitted vault blade
                b.addChamferedBox(0.005f, 0.108f, -0.005f, 0.017f, 0.148f, 0.005f, bevel = 0.0015f, r = hiR, g = hiG, b = hiB, edgeWear = 0.085f)
                for (ty in listOf(0.111f, 0.123f, 0.135f, 0.144f)) {
                    b.addBox(0.016f, ty - 0.003f, -0.0045f, 0.030f, ty + 0.003f, 0.0045f, r * 0.92f, g * 0.92f, bCol * 0.92f)
                }
                b.addBox(-0.021f, 0.122f, -0.004f, -0.005f, 0.136f, 0.004f, r * 0.90f, g * 0.90f, bCol * 0.90f)
            }
            2 -> {
                // GATE_KEY: antique skeleton L-bit with hollow ward slot
                b.addBox(0.005f, 0.114f, -0.005f, 0.029f, 0.122f, 0.005f, r, g, bCol)
                b.addBox(0.005f, 0.140f, -0.005f, 0.029f, 0.148f, 0.005f, hiR, hiG, hiB)
                b.addBox(0.021f, 0.120f, -0.005f, 0.030f, 0.142f, 0.005f, r * 0.92f, g * 0.92f, bCol * 0.92f)
                b.addBox(0.012f, 0.126f, -0.004f, 0.019f, 0.136f, 0.004f, hiR, hiG, hiB)
            }
            else -> {
                // PADLOCK_KEY: heavy brass 3-tooth stepped ward bit
                b.addChamferedBox(0.005f, 0.114f, -0.005f, 0.018f, 0.148f, 0.005f, bevel = 0.0015f, r = r, g = g, b = bCol, edgeWear = 0.08f)
                b.addBox(0.017f, 0.114f, -0.0045f, 0.030f, 0.122f, 0.0045f, hiR, hiG, hiB)
                b.addBox(0.017f, 0.126f, -0.0045f, 0.026f, 0.134f, 0.0045f, hiR, hiG, hiB)
                b.addBox(0.017f, 0.138f, -0.0045f, 0.030f, 0.147f, 0.0045f, hiR, hiG, hiB)
            }
        }
        return b.toFloatArray()
    }

    fun buildTableLamp(): FloatArray {
        val b = LowPolyMeshBuilder()
        // Turned brass pedestal + urn column + bronze socket cup with under-lip AO darkening
        val stemProfile = listOf(
            0.072f to 0.000f,
            0.072f to 0.012f,
            0.062f to 0.022f,
            0.066f to 0.032f,
            0.034f to 0.044f,
            0.020f to 0.066f,
            0.036f to 0.104f,
            0.034f to 0.126f,
            0.018f to 0.156f,
            0.024f to 0.168f,
            0.017f to 0.184f,
            0.026f to 0.194f,
            0.024f to 0.214f
        )
        b.addLatheProfile(0f, 0f, 0f, stemProfile, segments = 16, r = 0.86f, g = 0.68f, b = 0.30f, capBottom = true, capTop = true) { ring, yNorm ->
            when {
                ring == 0 -> Triple(0.64f, 0.48f, 0.20f)
                ring == 4 || ring == 5 || ring == 8 -> Triple(0.68f, 0.52f, 0.22f)
                yNorm < 0.12f -> Triple(0.76f, 0.58f, 0.24f)
                yNorm > 0.84f -> Triple(0.42f, 0.30f, 0.16f)
                else -> Triple(0.92f, 0.74f, 0.34f)
            }
        }
        // Brass pull-chain switch key + glowing frosted bulb + harp struts + top finial spire
        b.addOrientedBox(0.028f, 0.200f, 0f, 0.010f, 0.003f, 0.003f, r = 0.94f, g = 0.78f, b = 0.32f)
        b.addRoundedDome(0f, 0.214f, 0f, 0.032f, 0.048f, 0.032f, 3, 10, 1.0f, 0.94f, 0.72f)
        b.addOrientedBox(-0.048f, 0.258f, 0f, 0.003f, 0.064f, 0.003f, rollDeg = 8f, r = 0.76f, g = 0.60f, b = 0.26f)
        b.addOrientedBox(0.048f, 0.258f, 0f, 0.003f, 0.064f, 0.003f, rollDeg = -8f, r = 0.76f, g = 0.60f, b = 0.26f)
        b.addTaperedCylinder(0f, 0.322f, 0f, 0.012f, 0.003f, 0.022f, 8, 0.92f, 0.76f, 0.30f)

        // Hollow double-sided pleated lampshade (outer linen + inner liner + dark bronze trim rings)
        val outerShade = listOf(
            0.123f to 0.194f,
            0.121f to 0.202f,
            0.082f to 0.316f,
            0.080f to 0.324f
        )
        b.addLatheProfile(0f, 0f, 0f, outerShade, segments = 16, r = 0.94f, g = 0.86f, b = 0.68f, capBottom = false, capTop = false) { ring, _ ->
            if (ring == 0 || ring == 3) Triple(0.32f, 0.24f, 0.15f) else Triple(0.96f, 0.88f, 0.68f)
        }
        val innerShade = listOf(
            0.076f to 0.324f,
            0.118f to 0.194f
        )
        b.addLatheProfile(0f, 0f, 0f, innerShade, segments = 16, r = 0.98f, g = 0.90f, b = 0.70f, capBottom = false, capTop = false) { ring, _ ->
            if (ring == 0) Triple(0.84f, 0.76f, 0.58f) else Triple(1.0f, 0.92f, 0.72f)
        }
        return b.toFloatArray()
    }

    fun buildBrassCandlestick(): FloatArray {
        val b = LowPolyMeshBuilder()
        // Chamberstick dished saucer + baroque baluster stem + drip bobeche + beeswax taper + wick
        val profile = listOf(
            0.052f to 0.000f,
            0.055f to 0.014f,
            0.044f to 0.018f,
            0.028f to 0.024f,
            0.016f to 0.048f,
            0.025f to 0.088f,
            0.014f to 0.126f,
            0.022f to 0.146f,
            0.016f to 0.158f,
            0.038f to 0.168f,
            0.022f to 0.174f,
            0.017f to 0.258f,
            0.014f to 0.264f,
            0.003f to 0.281f
        )
        b.addLatheProfile(0f, 0f, 0f, profile, segments = 16, r = 0.90f, g = 0.74f, b = 0.30f, capBottom = true, capTop = true) { ring, yNorm ->
            when {
                ring == 0 || ring == 4 || ring == 6 || ring == 8 -> Triple(0.68f, 0.54f, 0.20f)
                ring == 9 -> Triple(0.95f, 0.80f, 0.36f)
                yNorm < 0.615f -> Triple(0.90f, 0.73f, 0.28f)
                yNorm < 0.935f -> Triple(0.96f, 0.92f, 0.82f)
                else -> Triple(0.18f, 0.14f, 0.12f)
            }
        }
        // Curved brass finger carry ring handle on saucer edge
        b.addOrientedBox(-0.046f, 0.026f, 0f, 0.008f, 0.004f, 0.005f, rollDeg = -25f, r = 0.88f, g = 0.70f, b = 0.26f)
        b.addOrientedBox(-0.052f, 0.040f, 0f, 0.0035f, 0.012f, 0.005f, rollDeg = 8f, r = 0.94f, g = 0.78f, b = 0.32f)
        b.addOrientedBox(-0.040f, 0.052f, 0f, 0.012f, 0.0035f, 0.005f, rollDeg = 18f, r = 0.88f, g = 0.70f, b = 0.26f)
        // Sculpted melted wax drips down the taper shaft
        b.addCylinder(0.015f, 0.214f, 0.004f, 0.0045f, 0.042f, 6, 0.94f, 0.88f, 0.74f)
        b.addCylinder(-0.012f, 0.228f, -0.010f, 0.004f, 0.030f, 6, 0.94f, 0.88f, 0.74f)
        b.addCylinder(0.004f, 0.198f, -0.015f, 0.0042f, 0.052f, 6, 0.92f, 0.86f, 0.72f)
        return b.toFloatArray()
    }

    fun buildMetalKettle(): FloatArray {
        val b = LowPolyMeshBuilder()
        // Copper & brushed-steel hearth kettle (height <= 0.182f including overhead bail handle)
        val profile = listOf(
            0.092f to 0.000f,
            0.106f to 0.032f,
            0.102f to 0.072f,
            0.074f to 0.114f,
            0.064f to 0.120f,
            0.052f to 0.132f,
            0.018f to 0.136f,
            0.018f to 0.148f
        )
        b.addLatheProfile(0f, 0f, 0f, profile, segments = 16, r = 0.76f, g = 0.46f, b = 0.28f, capBottom = true, capTop = true) { ring, yNorm ->
            when {
                ring == 0 -> Triple(0.46f, 0.26f, 0.16f)
                ring == 4 -> Triple(0.58f, 0.44f, 0.22f)
                yNorm < 0.24f -> Triple(0.64f, 0.36f, 0.22f)
                yNorm < 0.56f -> Triple(0.86f, 0.54f, 0.32f)
                yNorm < 0.82f -> Triple(0.90f, 0.74f, 0.34f)
                else -> Triple(0.18f, 0.18f, 0.20f)
            }
        }
        // Multi-segment curved gooseneck spout + brass whistle cap on +X
        b.addOrientedBox(0.094f, 0.054f, 0f, 0.014f, 0.022f, 0.014f, rollDeg = -52f, r = 0.76f, g = 0.46f, b = 0.26f)
        b.addOrientedBox(0.112f, 0.088f, 0f, 0.011f, 0.024f, 0.011f, rollDeg = -22f, r = 0.86f, g = 0.56f, b = 0.32f)
        b.addOrientedBox(0.121f, 0.118f, 0f, 0.012f, 0.009f, 0.012f, rollDeg = -10f, r = 0.92f, g = 0.76f, b = 0.30f)
        // Riveted brass side ears + 5-segment arched overhead carrying bail handle with dark Bakelite grip
        for (sz in floatArrayOf(-0.072f, 0.072f)) {
            b.addBox(-0.012f, 0.106f, sz - 0.008f, 0.012f, 0.122f, sz + 0.008f, 0.86f, 0.70f, 0.26f)
            val sSign = if (sz > 0f) 1f else -1f
            b.addOrientedBox(0f, 0.142f, sz * 1.06f, 0.007f, 0.024f, 0.007f, pitchDeg = -sSign * 16f, r = 0.34f, g = 0.36f, b = 0.40f)
            b.addOrientedBox(0f, 0.168f, sz * 0.64f, 0.007f, 0.007f, 0.030f, pitchDeg = sSign * 26f, r = 0.34f, g = 0.36f, b = 0.40f)
        }
        b.addChamferedBox(-0.012f, 0.168f, -0.044f, 0.012f, 0.181f, 0.044f, bevel = 0.004f, r = 0.16f, g = 0.15f, b = 0.16f, bevelBottom = true, edgeWear = 0.07f)
        return b.toFloatArray()
    }

    fun buildVintageRadio(): FloatArray {
        val b = LowPolyMeshBuilder()
        // 4 turned brass cabinet feet
        for (fx in floatArrayOf(-0.108f, 0.108f)) {
            for (fz in floatArrayOf(-0.046f, 0.046f)) {
                b.addCylinder(fx, 0f, fz, 0.011f, 0.010f, 8, 0.82f, 0.66f, 0.24f)
            }
        }
        // Walnut cabinet with worn varnish corners + recessed dark front baffle frame
        b.addChamferedBox(-0.128f, 0.009f, -0.062f, 0.128f, 0.156f, 0.062f, bevel = 0.012f, r = 0.44f, g = 0.28f, b = 0.18f, bevelBottom = true, edgeWear = 0.085f)
        b.addBox(-0.114f, 0.022f, 0.059f, 0.114f, 0.142f, 0.063f, 0.18f, 0.12f, 0.09f)
        // Acoustic speaker cloth + 5 horizontal louvered brass-trimmed slats
        b.addBox(-0.104f, 0.032f, 0.062f, 0.002f, 0.132f, 0.065f, 0.16f, 0.13f, 0.10f)
        for (s in 0 until 5) {
            val sy = 0.038f + s * 0.020f
            b.addChamferedBox(-0.102f, sy, 0.063f, 0.000f, sy + 0.009f, 0.068f, bevel = 0.002f, r = 0.72f, g = 0.56f, b = 0.34f, edgeWear = 0.075f)
        }
        // Warm-lit frequency dial window + crimson tuning needle + brass bezel
        b.addBox(0.016f, 0.082f, 0.061f, 0.108f, 0.132f, 0.066f, 0.78f, 0.64f, 0.26f)
        b.addBox(0.022f, 0.088f, 0.064f, 0.102f, 0.126f, 0.068f, 0.96f, 0.86f, 0.52f)
        b.addBox(0.062f, 0.089f, 0.067f, 0.066f, 0.125f, 0.070f, 0.86f, 0.16f, 0.14f)
        // 3 rotary tuning/volume knobs + chrome power toggle
        for (kx in floatArrayOf(0.026f, 0.058f, 0.090f)) {
            b.addOrientedBox(kx, 0.048f, 0.065f, 0.011f, 0.011f, 0.006f, r = 0.20f, g = 0.18f, b = 0.16f)
            b.addOrientedBox(kx, 0.048f, 0.069f, 0.006f, 0.006f, 0.003f, r = 0.90f, g = 0.74f, b = 0.28f)
        }
        // Top leather carry handle + 2-stage telescoping chrome antenna with ball tip
        b.addChamferedBox(-0.056f, 0.155f, -0.010f, 0.056f, 0.168f, 0.010f, bevel = 0.003f, r = 0.24f, g = 0.14f, b = 0.10f, edgeWear = 0.07f)
        b.addCylinder(-0.095f, 0.154f, -0.028f, 0.008f, 0.018f, 8, 0.72f, 0.75f, 0.80f)
        b.addCylinder(-0.095f, 0.172f, -0.028f, 0.0048f, 0.065f, 6, 0.84f, 0.86f, 0.90f)
        b.addCylinder(-0.095f, 0.236f, -0.028f, 0.0032f, 0.056f, 6, 0.90f, 0.92f, 0.96f)
        b.addRoundedDome(-0.095f, 0.290f, -0.028f, 0.006f, 0.006f, 0.006f, 2, 6, 0.92f, 0.94f, 0.98f)
        return b.toFloatArray()
    }

    fun buildPorcelainMug(): FloatArray {
        val b = LowPolyMeshBuilder()
        val profile = listOf(
            0.036f to 0.000f,
            0.043f to 0.008f,
            0.045f to 0.018f,
            0.044f to 0.096f,
            0.0465f to 0.106f,
            0.043f to 0.108f,
            0.038f to 0.107f,
            0.036f to 0.020f,
            0.002f to 0.016f
        )
        b.addLatheProfile(0f, 0f, 0f, profile, segments = 16, r = 0.94f, g = 0.91f, b = 0.85f, capBottom = true, capTop = false) { ring, _ ->
            when (ring) {
                0 -> Triple(0.68f, 0.64f, 0.56f)
                4, 5 -> Triple(0.24f, 0.36f, 0.62f)
                7, 8 -> Triple(0.54f, 0.48f, 0.42f)
                else -> Triple(0.95f, 0.92f, 0.86f)
            }
        }
        // Dark coffee meniscus inside mug
        b.addCylinder(0f, 0.084f, 0f, 0.036f, 0.004f, 12, 0.16f, 0.10f, 0.06f)
        // Curved 5-segment C-loop porcelain handle (x <= 0.067 <= halfX 0.068)
        b.addOrientedBox(0.052f, 0.084f, 0f, 0.011f, 0.005f, 0.006f, rollDeg = -14f, r = 0.94f, g = 0.91f, b = 0.85f)
        b.addOrientedBox(0.061f, 0.070f, 0f, 0.005f, 0.013f, 0.006f, rollDeg = 18f, r = 0.96f, g = 0.93f, b = 0.87f)
        b.addOrientedBox(0.062f, 0.050f, 0f, 0.005f, 0.012f, 0.006f, rollDeg = 0f, r = 0.92f, g = 0.89f, b = 0.83f)
        b.addOrientedBox(0.057f, 0.032f, 0f, 0.005f, 0.011f, 0.006f, rollDeg = -28f, r = 0.88f, g = 0.85f, b = 0.79f)
        b.addOrientedBox(0.049f, 0.024f, 0f, 0.008f, 0.005f, 0.006f, rollDeg = 16f, r = 0.86f, g = 0.83f, b = 0.77f)
        return b.toFloatArray()
    }

    fun buildCrossPeinHammerFallback(): FloatArray {
        val b = LowPolyMeshBuilder()
        b.addCylinder(0f, 0f, 0f, 0.015f, 0.34f, 10, 0.56f, 0.38f, 0.22f)
        b.addChamferedBox(-0.022f, 0.285f, -0.065f, 0.022f, 0.335f, 0.065f, bevel = 0.008f, r = 0.32f, g = 0.34f, b = 0.38f, bevelBottom = true)
        return b.toFloatArray()
    }

    fun buildCrowbarFallback(): FloatArray {
        val b = LowPolyMeshBuilder()
        b.addCylinder(0f, 0.03f, 0f, 0.014f, 0.37f, 8, 0.78f, 0.18f, 0.16f)
        b.addOrientedBox(0f, 0.018f, -0.012f, 0.014f, 0.022f, 0.012f, pitchDeg = -32f, r = 0.72f, g = 0.74f, b = 0.78f)
        b.addOrientedBox(0f, 0.415f, 0.024f, 0.015f, 0.022f, 0.028f, pitchDeg = 38f, r = 0.72f, g = 0.74f, b = 0.78f)
        b.addOrientedBox(-0.008f, 0.435f, 0.044f, 0.005f, 0.006f, 0.016f, pitchDeg = 60f, r = 0.80f, g = 0.82f, b = 0.86f)
        b.addOrientedBox(0.008f, 0.435f, 0.044f, 0.005f, 0.006f, 0.016f, pitchDeg = 60f, r = 0.80f, g = 0.82f, b = 0.86f)
        return b.toFloatArray()
    }

    fun buildWrenchFallback(): FloatArray {
        val b = LowPolyMeshBuilder()
        b.addChamferedBox(-0.014f, 0f, -0.007f, 0.014f, 0.28f, 0.007f, bevel = 0.003f, r = 0.68f, g = 0.70f, b = 0.76f, bevelBottom = true)
        b.addChamferedBox(-0.036f, 0.27f, -0.012f, 0.036f, 0.365f, 0.012f, bevel = 0.005f, r = 0.74f, g = 0.76f, b = 0.80f, bevelBottom = true)
        b.addCylinder(0f, 0.285f, 0f, 0.012f, 0.022f, 8, 0.32f, 0.34f, 0.38f)
        return b.toFloatArray()
    }
}
