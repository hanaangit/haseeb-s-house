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
     * Ergonomic Georgian brass door lever handle centered at mount origin; lever points toward -X (hinge side)
     * and protrudes toward +Z, featuring a chamfered backplate, keyhole escutcheon, screw heads, and contoured grip.
     */
    fun buildDoorLeverHandle(): FloatArray {
        val b = LowPolyMeshBuilder()
        // Long Georgian chamfered backplate
        b.addChamferedBox(-0.025f, -0.078f, 0f, 0.025f, 0.056f, 0.011f, bevel = 0.005f, r = 0.88f, g = 0.70f, b = 0.26f)
        // Top & bottom brass mounting screws
        b.addCylinder(0f, 0.042f, 0.008f, 0.0045f, 0.006f, 6, 0.65f, 0.50f, 0.18f)
        b.addCylinder(0f, -0.064f, 0.008f, 0.0045f, 0.006f, 6, 0.65f, 0.50f, 0.18f)
        // Dark recessed keyhole escutcheon below handle
        b.addChamferedBox(-0.007f, -0.052f, 0.008f, 0.007f, -0.024f, 0.013f, bevel = 0.002f, r = 0.14f, g = 0.12f, b = 0.10f)
        // Turned circular rosette & stepped neck shank
        b.addOrientedBox(0f, 0f, 0.015f, 0.019f, 0.019f, 0.006f, r = 0.94f, g = 0.78f, b = 0.34f)
        b.addChamferedBox(-0.010f, -0.010f, 0.018f, 0.010f, 0.010f, 0.046f, bevel = 0.004f, r = 0.95f, g = 0.80f, b = 0.36f)
        // Ergonomic stepped lever grip + curved safety return tip
        b.addChamferedBox(-0.098f, -0.011f, 0.038f, 0.012f, 0.011f, 0.057f, bevel = 0.005f, r = 0.96f, g = 0.82f, b = 0.38f, bevelBottom = true)
        b.addChamferedBox(-0.072f, -0.013f, 0.040f, -0.024f, 0.013f, 0.059f, bevel = 0.004f, r = 0.98f, g = 0.84f, b = 0.42f, bevelBottom = true)
        b.addOrientedBox(-0.103f, -0.002f, 0.037f, 0.014f, 0.009f, 0.011f, yawDeg = 28f, r = 0.90f, g = 0.74f, b = 0.32f)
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
        // Decorative bow bridge & collar rings
        b.addChamferedBox(-0.008f, 0.043f, -0.0055f, 0.008f, 0.050f, 0.0055f, bevel = 0.002f, r = hiR, g = hiG, b = hiB)
        b.addCylinder(0f, 0.049f, 0f, 0.013f, 0.0045f, 10, hiR, hiG, hiB)
        b.addCylinder(0f, 0.054f, 0f, 0.009f, 0.0045f, 10, r * 0.85f, g * 0.85f, bCol * 0.85f)
        b.addCylinder(0f, 0.059f, 0f, 0.012f, 0.0045f, 10, hiR, hiG, hiB)

        // Tapered shaft & rounded tip
        b.addCylinder(0f, 0.063f, 0f, 0.0068f, 0.086f, 10, r, g, bCol)
        b.addTaperedCylinder(0f, 0.148f, 0f, 0.0068f, 0.0022f, 0.007f, 8, hiR, hiG, hiB)

        // Warded key bit distinct to each lock key
        when (variant) {
            1 -> {
                // SAFE_KEY: precision double-bitted vault blade
                b.addChamferedBox(0.005f, 0.108f, -0.005f, 0.017f, 0.148f, 0.005f, bevel = 0.0015f, r = hiR, g = hiG, b = hiB)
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
                b.addChamferedBox(0.005f, 0.114f, -0.005f, 0.018f, 0.148f, 0.005f, bevel = 0.0015f, r = r, g = g, b = bCol)
                b.addBox(0.017f, 0.114f, -0.0045f, 0.030f, 0.122f, 0.0045f, hiR, hiG, hiB)
                b.addBox(0.017f, 0.126f, -0.0045f, 0.026f, 0.134f, 0.0045f, hiR, hiG, hiB)
                b.addBox(0.017f, 0.138f, -0.0045f, 0.030f, 0.147f, 0.0045f, hiR, hiG, hiB)
            }
        }
        return b.toFloatArray()
    }

    fun buildTableLamp(): FloatArray {
        val b = LowPolyMeshBuilder()
        // Turned brass pedestal + urn column + bronze socket cup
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
        b.addLatheProfile(0f, 0f, 0f, stemProfile, segments = 16, r = 0.86f, g = 0.68f, b = 0.30f, capBottom = true, capTop = true) { _, yNorm ->
            when {
                yNorm < 0.12f -> Triple(0.76f, 0.58f, 0.24f)
                yNorm > 0.84f -> Triple(0.46f, 0.34f, 0.18f)
                else -> Triple(0.90f, 0.72f, 0.32f)
            }
        }
        // Brass pull-chain switch key + glowing frosted bulb + harp struts + top finial spire
        b.addOrientedBox(0.028f, 0.200f, 0f, 0.010f, 0.003f, 0.003f, r = 0.94f, g = 0.78f, b = 0.32f)
        b.addRoundedDome(0f, 0.214f, 0f, 0.032f, 0.048f, 0.032f, 3, 10, 1.0f, 0.94f, 0.72f)
        b.addOrientedBox(-0.048f, 0.258f, 0f, 0.003f, 0.064f, 0.003f, rollDeg = 8f, r = 0.76f, g = 0.60f, b = 0.26f)
        b.addOrientedBox(0.048f, 0.258f, 0f, 0.003f, 0.064f, 0.003f, rollDeg = -8f, r = 0.76f, g = 0.60f, b = 0.26f)
        b.addTaperedCylinder(0f, 0.322f, 0f, 0.012f, 0.003f, 0.022f, 8, 0.92f, 0.76f, 0.30f)

        // Hollow double-sided pleated lampshade (outer linen + inner glowing liner + bronze trim rings)
        val outerShade = listOf(
            0.123f to 0.194f,
            0.121f to 0.202f,
            0.082f to 0.316f,
            0.080f to 0.324f
        )
        b.addLatheProfile(0f, 0f, 0f, outerShade, segments = 16, r = 0.94f, g = 0.86f, b = 0.68f, capBottom = false, capTop = false) { ring, _ ->
            if (ring == 0 || ring == 3) Triple(0.38f, 0.28f, 0.18f) else Triple(0.96f, 0.88f, 0.68f)
        }
        val innerShade = listOf(
            0.076f to 0.324f,
            0.118f to 0.194f
        )
        b.addLatheProfile(0f, 0f, 0f, innerShade, segments = 16, r = 1.0f, g = 0.92f, b = 0.72f, capBottom = false, capTop = false)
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
        b.addLatheProfile(0f, 0f, 0f, profile, segments = 16, r = 0.90f, g = 0.74f, b = 0.30f, capBottom = true, capTop = true) { _, yNorm ->
            when {
                yNorm < 0.615f -> Triple(0.90f, 0.73f, 0.28f)
                yNorm < 0.935f -> Triple(0.96f, 0.92f, 0.82f)
                else -> Triple(0.20f, 0.16f, 0.14f)
            }
        }
        // Curved brass finger carry ring handle on saucer edge
        b.addOrientedBox(-0.046f, 0.026f, 0f, 0.008f, 0.004f, 0.005f, rollDeg = -25f, r = 0.88f, g = 0.70f, b = 0.26f)
        b.addOrientedBox(-0.052f, 0.040f, 0f, 0.0035f, 0.012f, 0.005f, rollDeg = 8f, r = 0.92f, g = 0.76f, b = 0.30f)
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
        b.addLatheProfile(0f, 0f, 0f, profile, segments = 16, r = 0.76f, g = 0.46f, b = 0.28f, capBottom = true, capTop = true) { _, yNorm ->
            when {
                yNorm < 0.24f -> Triple(0.64f, 0.36f, 0.22f)
                yNorm < 0.56f -> Triple(0.84f, 0.52f, 0.30f)
                yNorm < 0.82f -> Triple(0.88f, 0.72f, 0.32f)
                else -> Triple(0.20f, 0.20f, 0.22f)
            }
        }
        // Multi-segment curved gooseneck spout + brass whistle cap on +X
        b.addOrientedBox(0.094f, 0.054f, 0f, 0.014f, 0.022f, 0.014f, rollDeg = -52f, r = 0.78f, g = 0.48f, b = 0.28f)
        b.addOrientedBox(0.112f, 0.088f, 0f, 0.011f, 0.024f, 0.011f, rollDeg = -22f, r = 0.84f, g = 0.54f, b = 0.32f)
        b.addOrientedBox(0.121f, 0.118f, 0f, 0.012f, 0.009f, 0.012f, rollDeg = -10f, r = 0.90f, g = 0.74f, b = 0.28f)
        // Riveted brass side ears + 5-segment arched overhead carrying bail handle with dark Bakelite grip
        for (sz in floatArrayOf(-0.072f, 0.072f)) {
            b.addBox(-0.012f, 0.106f, sz - 0.008f, 0.012f, 0.122f, sz + 0.008f, 0.88f, 0.72f, 0.28f)
            val sSign = if (sz > 0f) 1f else -1f
            b.addOrientedBox(0f, 0.142f, sz * 1.06f, 0.007f, 0.024f, 0.007f, pitchDeg = -sSign * 16f, r = 0.32f, g = 0.34f, b = 0.38f)
            b.addOrientedBox(0f, 0.168f, sz * 0.64f, 0.007f, 0.007f, 0.030f, pitchDeg = sSign * 26f, r = 0.32f, g = 0.34f, b = 0.38f)
        }
        b.addChamferedBox(-0.012f, 0.168f, -0.044f, 0.012f, 0.181f, 0.044f, bevel = 0.004f, r = 0.16f, g = 0.15f, b = 0.16f, bevelBottom = true)
        return b.toFloatArray()
    }

    fun buildVintageRadio(): FloatArray {
        val b = LowPolyMeshBuilder()
        // 4 turned brass cabinet feet
        for (fx in floatArrayOf(-0.108f, 0.108f)) {
            for (fz in floatArrayOf(-0.046f, 0.046f)) {
                b.addCylinder(fx, 0f, fz, 0.011f, 0.010f, 8, 0.84f, 0.68f, 0.26f)
            }
        }
        // Walnut cabinet + recessed dark front baffle frame
        b.addChamferedBox(-0.128f, 0.009f, -0.062f, 0.128f, 0.156f, 0.062f, bevel = 0.012f, r = 0.44f, g = 0.28f, b = 0.18f, bevelBottom = true)
        b.addBox(-0.114f, 0.022f, 0.059f, 0.114f, 0.142f, 0.063f, 0.22f, 0.15f, 0.11f)
        // Acoustic speaker cloth + 5 horizontal louvered brass-trimmed slats
        b.addBox(-0.104f, 0.032f, 0.062f, 0.002f, 0.132f, 0.065f, 0.20f, 0.16f, 0.12f)
        for (s in 0 until 5) {
            val sy = 0.038f + s * 0.020f
            b.addChamferedBox(-0.102f, sy, 0.063f, 0.000f, sy + 0.009f, 0.068f, bevel = 0.002f, r = 0.72f, g = 0.56f, b = 0.34f)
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
        b.addChamferedBox(-0.056f, 0.155f, -0.010f, 0.056f, 0.168f, 0.010f, bevel = 0.003f, r = 0.24f, g = 0.14f, b = 0.10f)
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
                0 -> Triple(0.82f, 0.78f, 0.70f)
                4, 5 -> Triple(0.24f, 0.36f, 0.62f)
                else -> Triple(0.95f, 0.92f, 0.86f)
            }
        }
        // Dark coffee meniscus inside mug
        b.addCylinder(0f, 0.084f, 0f, 0.036f, 0.004f, 12, 0.18f, 0.11f, 0.07f)
        // Curved 5-segment C-loop porcelain handle (x <= 0.067 <= halfX 0.068)
        b.addOrientedBox(0.052f, 0.084f, 0f, 0.011f, 0.005f, 0.006f, rollDeg = -14f, r = 0.94f, g = 0.91f, b = 0.85f)
        b.addOrientedBox(0.061f, 0.070f, 0f, 0.005f, 0.013f, 0.006f, rollDeg = 18f, r = 0.94f, g = 0.91f, b = 0.85f)
        b.addOrientedBox(0.062f, 0.050f, 0f, 0.005f, 0.012f, 0.006f, rollDeg = 0f, r = 0.92f, g = 0.89f, b = 0.83f)
        b.addOrientedBox(0.057f, 0.032f, 0f, 0.005f, 0.011f, 0.006f, rollDeg = -28f, r = 0.92f, g = 0.89f, b = 0.83f)
        b.addOrientedBox(0.049f, 0.024f, 0f, 0.008f, 0.005f, 0.006f, rollDeg = 16f, r = 0.92f, g = 0.89f, b = 0.83f)
        return b.toFloatArray()
    }

    /**
     * Realistic detailed VHS cassette (TAPE"haseeb's background") built with clean non-overlapping
     * vertical/Z separation so there is zero z-fighting or texture clipping even on 16-bit depth buffers.
     * Half-extents: X = 0.120m, Y = 0..0.045m, Z = 0.068m.
     */
    fun buildVhsTape(): FloatArray {
        val b = LowPolyMeshBuilder()

        // 1. Main beveled matte-black ABS bottom & mid shell (ends strictly at Z = +0.054m before dust flap)
        b.addChamferedBox(
            -0.114f, 0.000f, -0.063f,
             0.114f, 0.030f,  0.054f,
            bevel = 0.0032f, r = 0.105f, g = 0.108f, b = 0.122f, bevelBottom = true
        )

        // Subtle molded side finger-grip ridges strictly outside X = ±0.114m
        for (sx in floatArrayOf(-1f, 1f)) {
            val baseX = sx * 0.1145f
            val outerX = sx * 0.1180f
            val loX = minOf(baseX, outerX)
            val hiX = maxOf(baseX, outerX)
            for (g in 0..4) {
                val gz = -0.048f + g * 0.014f
                b.addBox(loX, 0.006f, gz, hiX, 0.025f, gz + 0.007f, 0.16f, 0.165f, 0.185f)
            }
        }

        // Red break-off write-protect tab seated cleanly in rear-left notch
        b.addBox(-0.1185f, 0.007f, 0.022f, -0.1142f, 0.022f, 0.038f, 0.80f, 0.15f, 0.14f)

        // Tiny recessed brass bottom assembly screws visible on corners
        for (sx in floatArrayOf(-0.098f, 0.098f)) {
            for (sz in floatArrayOf(-0.050f, 0.040f)) {
                b.addBox(sx - 0.004f, -0.001f, sz - 0.004f, sx + 0.004f, 0.0005f, sz + 0.004f, 0.56f, 0.48f, 0.34f)
            }
        }

        // 2. Stepped top face deck divided cleanly so NO box overlaps the label or spool windows
        // Perimeter outer deck strips raised to y = 0.030..0.034f
        b.addBox(-0.109f, 0.030f, -0.059f,  0.109f, 0.0335f, -0.055f, 0.14f, 0.145f, 0.165f) // Rear rim
        b.addBox(-0.109f, 0.030f,  0.034f,  0.109f, 0.0335f,  0.051f, 0.14f, 0.145f, 0.165f) // Front rim
        b.addBox(-0.109f, 0.030f, -0.055f, -0.092f, 0.0335f,  0.034f, 0.14f, 0.145f, 0.165f) // Left rim
        b.addBox( 0.092f, 0.030f, -0.055f,  0.109f, 0.0335f,  0.034f, 0.14f, 0.145f, 0.165f) // Right rim
        // Raised dividing molding bar strictly between label zone (Z < -0.029) and spool zone (Z > -0.026)
        b.addBox(-0.092f, 0.030f, -0.0295f, 0.092f, 0.0340f, -0.0245f, 0.16f, 0.165f, 0.185f)
        // Center bridge between the twin spool wells (X = -0.024..0.024, Z = -0.024..0.034)
        b.addBox(-0.024f, 0.030f, -0.0245f, 0.024f, 0.0335f,  0.034f, 0.125f, 0.130f, 0.145f)
        // Molded tiny directional arrow badge on center bridge (pointing toward VCR slot +Z)
        b.addBox(-0.008f, 0.0336f, -0.006f, 0.008f, 0.0365f, 0.012f, 0.24f, 0.245f, 0.27f)
        b.addBox(-0.014f, 0.0336f,  0.012f, 0.014f, 0.0365f, 0.020f, 0.28f, 0.285f, 0.31f)

        // 3. Hinged front dust cover flap strictly ahead of shell (Z = 0.0548..0.0685m)
        b.addChamferedBox(
            -0.116f, 0.002f, 0.0548f,
             0.116f, 0.0345f, 0.0685f,
            bevel = 0.0024f, r = 0.088f, g = 0.092f, b = 0.106f, bevelBottom = true
        )
        // Raised thumb-grip ribs sitting strictly on top of the flap (y = 0.0346..0.0380)
        for (i in -3..3) {
            val gx = i * 0.026f
            b.addBox(gx - 0.0065f, 0.0346f, 0.0575f, gx + 0.0065f, 0.0380f, 0.0658f, 0.19f, 0.195f, 0.22f)
        }
        // Subtle glossy magnetic oxide ribbon strip recessed behind a clean proud outer seam
        b.addBox(-0.096f, 0.003f, 0.0686f, 0.096f, 0.0125f, 0.0706f, 0.26f, 0.15f, 0.12f)
        // Chrome side hinge pins seated cleanly outside X = ±0.116f
        for (sx in floatArrayOf(-1f, 1f)) {
            val lo = minOf(sx * 0.1162f, sx * 0.1205f)
            val hi = maxOf(sx * 0.1162f, sx * 0.1205f)
            b.addBox(lo, 0.013f, 0.0575f, hi, 0.023f, 0.0645f, 0.78f, 0.80f, 0.84f)
        }

        // 4. Twin circular smoked viewing wells with wide vertical stepping (zero z-fighting!)
        for (wx in floatArrayOf(-0.058f, 0.058f)) {
            val wz = 0.0045f
            // Outer molded bezel ring (y = 0.0300..0.0332)
            b.addCylinder(wx, 0.0300f, wz, 0.0305f, 0.0032f, 18, 0.20f, 0.208f, 0.232f)
            // Wound dark brown/black magnetic tape pancake (asymmetric radii for realism!)
            val pancakeR = if (wx < 0f) 0.0265f else 0.0205f
            b.addCylinder(wx, 0.0332f, wz, pancakeR, 0.0030f, 18, 0.22f, 0.115f, 0.09f)
            // Crisp ivory/white VHS hub flange sitting strictly above pancake (y = 0.0362..0.0392)
            b.addCylinder(wx, 0.0362f, wz, 0.0148f, 0.0030f, 16, 0.90f, 0.87f, 0.82f)
            // Dark toothed center drive shaft cavity (y = 0.0392..0.0422)
            b.addCylinder(wx, 0.0392f, wz, 0.0068f, 0.0030f, 12, 0.10f, 0.105f, 0.125f)
            // 6 molded sprocket teeth sitting strictly above flange top (y = 0.0393..0.0420)
            for (tooth in 0 until 6) {
                val angle = tooth * 60f
                val rad = Math.toRadians(angle.toDouble())
                val tx = wx + (kotlin.math.cos(rad) * 0.0108).toFloat()
                val tz = wz + (kotlin.math.sin(rad) * 0.0108).toFloat()
                b.addOrientedBox(tx, 0.0406f, tz, 0.0017f, 0.0013f, 0.0029f, yawDeg = -angle, r = 0.62f, g = 0.60f, b = 0.56f)
            }
            // Angled faint glossy acrylic reflection bar cleanly perched on opposite edge of bezel
            b.addOrientedBox(wx + 0.011f, 0.0426f, wz - 0.008f, 0.009f, 0.0008f, 0.0018f, yawDeg = 38f, r = 0.72f, g = 0.78f, b = 0.84f)
        }

        // 5. Archival top cream sticker label strictly inside label well (Z = -0.0545..-0.0305, y = 0.0301..0.0338)
        b.addBox(-0.088f, 0.0301f, -0.0542f, 0.088f, 0.0338f, -0.0308f, 0.90f, 0.86f, 0.77f)
        // Blood-red top header stripe cleanly proud of sticker (y = 0.0338..0.0368)
        b.addBox(-0.087f, 0.0338f, -0.0535f, 0.087f, 0.0368f, -0.0472f, 0.76f, 0.09f, 0.10f)
        // Small black "TAPE" stamp strip + dark handwritten title dashes (y = 0.0338..0.0368)
        b.addBox(-0.080f, 0.0338f, -0.0442f, -0.056f, 0.0368f, -0.0398f, 0.14f, 0.13f, 0.13f)
        b.addBox(-0.050f, 0.0338f, -0.0440f,  0.038f, 0.0368f, -0.0402f, 0.18f, 0.14f, 0.14f)
        b.addBox(-0.072f, 0.0338f, -0.0372f,  0.044f, 0.0368f, -0.0342f, 0.34f, 0.24f, 0.21f)
        // Bright red VHS corner badge tab on right side
        b.addBox( 0.056f, 0.0338f, -0.0448f,  0.082f, 0.0368f, -0.0335f, 0.82f, 0.13f, 0.13f)

        // 6. Back spine archival sticker strictly proud of rear face Z = -0.063m (zero z-fighting!)
        b.addBox(-0.092f, 0.0055f, -0.0665f, 0.092f, 0.0255f, -0.0631f, 0.88f, 0.84f, 0.76f)
        b.addBox(-0.091f, 0.0195f, -0.0695f, 0.091f, 0.0245f, -0.0666f, 0.76f, 0.09f, 0.10f)
        b.addBox(-0.074f, 0.0095f, -0.0695f, 0.052f, 0.0145f, -0.0666f, 0.16f, 0.14f, 0.14f)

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
