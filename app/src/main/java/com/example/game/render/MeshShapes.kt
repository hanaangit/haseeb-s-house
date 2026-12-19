package com.example.game.render

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Procedural sculpted 3D mesh builders for doors, escape gates, safe vaults, handles, and interactive items.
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

        // Core recessed central panel slab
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

        // 4 raised beveled relief panels (2 upper, 2 lower) with inner bolection molding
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
                b.addChamferedBox(
                    px0 + 0.032f, py0 + 0.032f, 0.04f,
                    px1 - 0.032f, py1 - 0.032f, 0.96f,
                    bevel = 0.022f, r = 0.93f, g = 0.89f, b = 0.85f,
                    faceShade = 0.04f, bevelBottom = true
                )
            }
        }

        // Forged iron strap hinge plates with barrel pins & rivets
        for (hy in listOf(0.18f, 0.50f, 0.78f)) {
            b.addChamferedBox(-0.012f, hy - 0.028f, -0.06f, 0.13f, hy + 0.028f, 1.06f, bevel = 0.008f, r = 0.28f, g = 0.27f, b = 0.28f)
            b.addCylinder(-0.008f, hy - 0.036f, 0.0f, radius = 0.018f, height = 0.072f, segments = 8, r = 0.22f, g = 0.22f, b = 0.24f)
            b.addCylinder(-0.008f, hy - 0.036f, 1.0f, radius = 0.018f, height = 0.072f, segments = 8, r = 0.22f, g = 0.22f, b = 0.24f)
        }
        // Brass escutcheon backplate around lockset
        b.addChamferedBox(0.83f, 0.405f, -0.045f, 0.92f, 0.515f, 1.045f, bevel = 0.012f, r = 0.92f, g = 0.75f, b = 0.30f)

        return b.toFloatArray()
    }

    /**
     * Normalized [0..1] x [0..1] x [0..1] heavy reinforced Front Exit Escape Door.
     * Features thick timber framing, deep molded panels, iron reinforcement straps with forged bolts,
     * brass kickplate, heavy knocker ring, peephole bezel, deadbolt escutcheon, and triple barrel hinges.
     */
    fun buildSculptedFrontExitDoorLeaf(): FloatArray {
        val b = LowPolyMeshBuilder(fullTextureUvMode = true)
        val stileW = 0.155f
        val lockRailBot = 0.40f
        val lockRailTop = 0.57f
        val topRailBot = 0.855f
        val botRailTop = 0.145f

        val ironR = 0.22f; val ironG = 0.23f; val ironB = 0.26f
        val rivetR = 0.46f; val rivetG = 0.48f; val rivetB = 0.52f
        val brassR = 0.92f; val brassG = 0.74f; val brassB = 0.28f

        // Heavy recessed core oak slab
        b.addChamferedBox(
            stileW - 0.012f, botRailTop - 0.012f, 0.20f,
            1f - stileW + 0.012f, topRailBot + 0.012f, 0.80f,
            bevel = 0.02f, r = 0.84f, g = 0.78f, b = 0.72f, faceShade = 0.04f
        )

        // Heavy outer vertical stiles + wide central mullion
        b.addChamferedBox(0f, 0f, 0f, stileW, 1f, 1f, bevel = 0.024f, r = 0.94f, g = 0.90f, b = 0.86f)
        b.addChamferedBox(1f - stileW, 0f, 0f, 1f, 1f, 1f, bevel = 0.024f, r = 0.94f, g = 0.90f, b = 0.86f)
        b.addChamferedBox(0.448f, botRailTop, 0.02f, 0.552f, topRailBot, 0.98f, bevel = 0.022f, r = 0.92f, g = 0.88f, b = 0.84f)

        // Wide horizontal structural rails
        b.addChamferedBox(stileW - 0.008f, 0f, 0f, 1f - stileW + 0.008f, botRailTop, 1f, bevel = 0.024f, r = 0.90f, g = 0.86f, b = 0.82f)
        b.addChamferedBox(stileW - 0.008f, lockRailBot, 0.01f, 1f - stileW + 0.008f, lockRailTop, 0.99f, bevel = 0.022f, r = 0.93f, g = 0.89f, b = 0.85f)
        b.addChamferedBox(stileW - 0.008f, topRailBot, 0f, 1f - stileW + 0.008f, 1f, 1f, bevel = 0.024f, r = 0.92f, g = 0.88f, b = 0.84f)

        // 4 deeply carved double-tiered relief panels (both sides)
        val panelCols = listOf(0.19f to 0.41f, 0.59f to 0.81f)
        val panelRows = listOf((botRailTop + 0.032f) to (lockRailBot - 0.032f), (lockRailTop + 0.032f) to (topRailBot - 0.032f))
        for ((px0, px1) in panelCols) {
            for ((py0, py1) in panelRows) {
                // Outer raised panel frame
                b.addChamferedBox(px0, py0, 0.07f, px1, py1, 0.93f, bevel = 0.032f, r = 0.98f, g = 0.93f, b = 0.88f, faceShade = 0.06f, bevelBottom = true)
                // Inner recessed molding step
                b.addChamferedBox(px0 + 0.028f, py0 + 0.028f, 0.02f, px1 - 0.028f, py1 - 0.028f, 0.98f, bevel = 0.020f, r = 0.88f, g = 0.82f, b = 0.76f, faceShade = 0.05f, bevelBottom = true)
            }
        }

        // Brushed brass kickplate along bottom rail (interior + exterior)
        b.addChamferedBox(0.05f, 0.015f, -0.048f, 0.95f, 0.115f, 1.048f, bevel = 0.008f, r = brassR * 0.92f, g = brassG * 0.90f, b = brassB * 0.88f)
        for (rx in listOf(0.10f, 0.30f, 0.50f, 0.70f, 0.90f)) {
            b.addOrientedBox(rx, 0.032f, -0.056f, 0.009f, 0.009f, 0.010f, r = brassR, g = brassG, b = brassB)
            b.addOrientedBox(rx, 0.098f, -0.056f, 0.009f, 0.009f, 0.010f, r = brassR, g = brassG, b = brassB)
            b.addOrientedBox(rx, 0.032f, 1.056f, 0.009f, 0.009f, 0.010f, r = brassR, g = brassG, b = brassB)
            b.addOrientedBox(rx, 0.098f, 1.056f, 0.009f, 0.009f, 0.010f, r = brassR, g = brassG, b = brassB)
        }

        // Heavy forged iron horizontal armor straps across door with bolt studs
        for (sy in listOf(0.17f, 0.82f)) {
            b.addChamferedBox(0.005f, sy - 0.022f, -0.07f, 0.995f, sy + 0.022f, 1.07f, bevel = 0.006f, r = ironR, g = ironG, b = ironB)
            for (bx in listOf(0.06f, 0.26f, 0.50f, 0.74f, 0.94f)) {
                b.addOrientedBox(bx, sy, -0.088f, 0.012f, 0.012f, 0.020f, r = rivetR, g = rivetG, b = rivetB)
                b.addOrientedBox(bx, sy, 1.088f, 0.012f, 0.012f, 0.020f, r = rivetR, g = rivetG, b = rivetB)
            }
        }

        // 3 heavy forged iron strap hinges with cylinder pins & rivets on hinge edge
        for (hy in listOf(0.17f, 0.50f, 0.82f)) {
            b.addChamferedBox(-0.016f, hy - 0.032f, -0.09f, 0.20f, hy + 0.032f, 1.09f, bevel = 0.008f, r = ironR, g = ironG, b = ironB)
            b.addCylinder(-0.014f, hy - 0.042f, -0.02f, radius = 0.022f, height = 0.084f, segments = 10, r = ironR * 1.15f, g = ironG * 1.15f, b = ironB * 1.15f)
            b.addCylinder(-0.014f, hy - 0.042f, 1.02f, radius = 0.022f, height = 0.084f, segments = 10, r = ironR * 1.15f, g = ironG * 1.15f, b = ironB * 1.15f)
        }

        // Brass Victorian door peephole bezel (upper center mullion)
        b.addOrientedBox(0.50f, 0.72f, -0.052f, 0.022f, 0.022f, 0.030f, r = brassR, g = brassG, b = brassB)
        b.addOrientedBox(0.50f, 0.72f, -0.072f, 0.011f, 0.011f, 0.014f, r = 0.08f, g = 0.10f, b = 0.14f)
        b.addOrientedBox(0.50f, 0.72f, 1.052f, 0.022f, 0.022f, 0.030f, r = brassR, g = brassG, b = brassB)

        // Heavy brass ring door knocker on exterior (+Z) & interior brass deadbolt escutcheon (-Z)
        b.addChamferedBox(0.46f, 0.60f, 0.99f, 0.54f, 0.66f, 1.09f, bevel = 0.010f, r = brassR, g = brassG, b = brassB)
        b.addOrientedBox(0.50f, 0.56f, 1.10f, 0.042f, 0.008f, 0.014f, r = brassR * 0.95f, g = brassG * 0.95f, b = brassB * 0.95f)
        b.addOrientedBox(0.462f, 0.59f, 1.10f, 0.008f, 0.032f, 0.014f, rollDeg = -10f, r = brassR * 0.95f, g = brassG * 0.95f, b = brassB * 0.95f)
        b.addOrientedBox(0.538f, 0.59f, 1.10f, 0.008f, 0.032f, 0.014f, rollDeg = 10f, r = brassR * 0.95f, g = brassG * 0.95f, b = brassB * 0.95f)

        // Reinforced brass lockset & upper deadbolt plate on latch edge (interior + exterior)
        b.addChamferedBox(0.82f, 0.37f, -0.07f, 0.935f, 0.56f, 1.07f, bevel = 0.012f, r = brassR, g = brassG, b = brassB)
        b.addOrientedBox(0.878f, 0.525f, -0.095f, 0.024f, 0.018f, 0.026f, r = ironR * 1.4f, g = ironG * 1.4f, b = ironB * 1.4f)
        b.addOrientedBox(0.878f, 0.525f, 1.095f, 0.024f, 0.018f, 0.026f, r = ironR * 1.4f, g = ironG * 1.4f, b = ironB * 1.4f)

        // Heavy wrought-iron padlock hasp staple on latch edge (interior facing -Z)
        b.addChamferedBox(0.79f, 0.39f, -0.10f, 0.90f, 0.44f, 0.02f, bevel = 0.006f, r = ironR, g = ironG, b = ironB)

        return b.toFloatArray()
    }

    /**
     * Normalized [0..1] x [0..1] x [0..1] open wrought-iron manor escape courtyard gate.
     * Features double horizontal lock rails, forged vertical pickets, ornamental diamond latticework,
     * C-scroll corner brackets, crested arch bar, gilded collars & spear finials, and riveted lockbox.
     */
    fun buildSculptedIronGateLeaf(): FloatArray {
        val b = LowPolyMeshBuilder(fullTextureUvMode = true)
        val frameR = 0.20f; val frameG = 0.22f; val frameB = 0.26f
        val darkR = 0.14f; val darkG = 0.15f; val darkB = 0.18f
        val goldR = 0.78f; val goldG = 0.64f; val goldB = 0.30f

        // Heavy side stiles with chamfered edges and hinge pintles
        b.addChamferedBox(0f, 0f, 0.04f, 0.062f, 0.94f, 0.96f, bevel = 0.012f, r = frameR, g = frameG, b = frameB)
        b.addChamferedBox(0.938f, 0f, 0.04f, 1.0f, 0.94f, 0.96f, bevel = 0.012f, r = frameR, g = frameG, b = frameB)
        for (hy in listOf(0.18f, 0.50f, 0.80f)) {
            b.addCylinder(-0.008f, hy - 0.032f, 0.50f, radius = 0.022f, height = 0.064f, segments = 8, r = darkR, g = darkG, b = darkB)
        }

        // Bottom solid riveted kick plate + double mid rails + top & crest rails
        b.addChamferedBox(0.055f, 0.01f, 0.08f, 0.945f, 0.115f, 0.92f, bevel = 0.015f, r = frameR * 0.90f, g = frameG * 0.90f, b = frameB * 0.90f)
        b.addChamferedBox(0.055f, 0.18f, 0.16f, 0.945f, 0.215f, 0.84f, bevel = 0.008f, r = frameR, g = frameG, b = frameB)
        b.addChamferedBox(0.055f, 0.42f, 0.14f, 0.945f, 0.46f, 0.86f, bevel = 0.010f, r = frameR, g = frameG, b = frameB)
        b.addChamferedBox(0.055f, 0.52f, 0.14f, 0.945f, 0.56f, 0.86f, bevel = 0.010f, r = frameR, g = frameG, b = frameB)
        b.addChamferedBox(0.055f, 0.83f, 0.12f, 0.945f, 0.87f, 0.88f, bevel = 0.010f, r = frameR, g = frameG, b = frameB)
        b.addChamferedBox(0.055f, 0.905f, 0.12f, 0.945f, 0.935f, 0.88f, bevel = 0.009f, r = frameR, g = frameG, b = frameB)

        // Rivets across bottom kick plate
        for (i in 0 until 6) {
            val rx = 0.14f + i * 0.145f
            b.addOrientedBox(rx, 0.062f, 0.055f, 0.010f, 0.010f, 0.025f, r = goldR * 0.78f, g = goldG * 0.78f, b = goldB * 0.78f)
            b.addOrientedBox(rx, 0.062f, 0.945f, 0.010f, 0.010f, 0.025f, r = goldR * 0.78f, g = goldG * 0.78f, b = goldB * 0.78f)
        }

        // 9 open-gap forged vertical wrought-iron pickets with arched top profile, ornamental rings & spear finials
        val count = 9
        for (i in 0 until count) {
            val t = (i + 0.5f) / count
            val px = 0.088f + t * 0.824f
            val archBoost = sin(t * PI).toFloat() * 0.052f
            val spearBaseY = 0.925f + archBoost
            // Vertical iron bar
            b.addCylinder(px, 0.11f, 0.50f, radius = 0.016f, height = spearBaseY - 0.11f, segments = 8, r = 0.25f, g = 0.27f, b = 0.31f)
            // Ornamental brass collars at lower & lock rails
            b.addCylinder(px, 0.482f, 0.50f, radius = 0.027f, height = 0.022f, segments = 8, r = goldR, g = goldG, b = goldB)
            b.addCylinder(px, 0.872f, 0.50f, radius = 0.025f, height = 0.022f, segments = 8, r = goldR, g = goldG, b = goldB)
            // Spearhead finial
            b.addPyramidTooth(
                bx = px, by = spearBaseY, bz = 0.50f,
                halfW = 0.020f, halfD = 0.22f,
                tipX = px, tipY = (spearBaseY + 0.068f).coerceAtMost(1.0f), tipZ = 0.50f,
                r = goldR, g = goldG, b = goldB
            )
            // Ornamental diamond filigree between adjacent pickets in mid band
            if (i < count - 1) {
                val mx = px + (0.824f / count) * 0.5f
                b.addOrientedBox(mx, 0.49f, 0.50f, 0.022f, 0.022f, 0.18f, rollDeg = 45f, r = goldR * 0.82f, g = goldG * 0.82f, b = goldB * 0.82f)
                // Upper scroll arch link
                b.addOrientedBox(mx, 0.888f, 0.50f, 0.018f, 0.018f, 0.16f, rollDeg = 45f, r = frameR * 1.15f, g = frameG * 1.15f, b = frameB * 1.15f)
            }
        }

        // Forged diagonal brace struts for heavy estate-gate feel
        b.addOrientedBox(0.28f, 0.295f, 0.50f, 0.22f, 0.014f, 0.18f, rollDeg = 22f, r = frameR, g = frameG, b = frameB)
        b.addOrientedBox(0.72f, 0.70f, 0.50f, 0.22f, 0.014f, 0.18f, rollDeg = 28f, r = frameR, g = frameG, b = frameB)

        // Central wrought-iron gilded crest medallion ring
        b.addCylinder(0.50f, 0.67f, 0.50f, radius = 0.068f, height = 0.018f, segments = 12, r = darkR, g = darkG, b = darkB)
        b.addOrientedBox(0.50f, 0.68f, 0.50f, 0.056f, 0.056f, 0.20f, rollDeg = 45f, r = goldR, g = goldG, b = goldB)

        // Riveted heavy steel lockbox plate near latch edge + keyhole slot
        b.addChamferedBox(0.78f, 0.37f, 0.02f, 0.945f, 0.55f, 0.98f, bevel = 0.012f, r = darkR, g = darkG, b = darkB)
        b.addChamferedBox(0.84f, 0.43f, 0.0f, 0.90f, 0.49f, 1.02f, bevel = 0.008f, r = goldR * 0.92f, g = goldG * 0.92f, b = goldB * 0.92f)
        b.addOrientedBox(0.87f, 0.455f, 1.025f, 0.006f, 0.016f, 0.015f, r = 0.04f, g = 0.04f, b = 0.05f)
        return b.toFloatArray()
    }

    /**
     * Normalized [0..1] x [0..1] x [0..1] heavy armored steel Safe Vault Door
     * with perimeter rivets, recessed plate, knurled combination dial, 4-spoke chrome wheel, and locking bolts.
     */
    fun buildSculptedSafeDoorLeaf(): FloatArray {
        val b = LowPolyMeshBuilder(fullTextureUvMode = true)
        val steelR = 0.44f; val steelG = 0.47f; val steelB = 0.52f
        val chromeR = 0.84f; val chromeG = 0.87f; val chromeB = 0.90f
        val brassR = 0.90f; val brassG = 0.74f; val brassB = 0.28f

        // Heavy beveled main vault slab
        b.addChamferedBox(0f, 0f, 0.05f, 1.0f, 1.0f, 0.92f, bevel = 0.032f, r = steelR, g = steelG, b = steelB, bevelBottom = true)
        // Raised inner reinforcement plate on front (+Z)
        b.addChamferedBox(0.09f, 0.09f, 0.82f, 0.91f, 0.91f, 1.0f, bevel = 0.024f, r = 0.34f, g = 0.37f, b = 0.42f)

        // Perimeter armored steel rivets along reinforcement plate
        for (t in listOf(0.16f, 0.38f, 0.62f, 0.84f)) {
            b.addOrientedBox(t, 0.14f, 1.015f, 0.014f, 0.014f, 0.018f, r = chromeR * 0.85f, g = chromeG * 0.85f, b = chromeB * 0.85f)
            b.addOrientedBox(t, 0.86f, 1.015f, 0.014f, 0.014f, 0.018f, r = chromeR * 0.85f, g = chromeG * 0.85f, b = chromeB * 0.85f)
            b.addOrientedBox(0.14f, t, 1.015f, 0.014f, 0.014f, 0.018f, r = chromeR * 0.85f, g = chromeG * 0.85f, b = chromeB * 0.85f)
            b.addOrientedBox(0.86f, t, 1.015f, 0.014f, 0.014f, 0.018f, r = chromeR * 0.85f, g = chromeG * 0.85f, b = chromeB * 0.85f)
        }

        // Knurled combination dial housing (upper center)
        b.addOrientedBox(0.50f, 0.72f, 1.03f, 0.092f, 0.092f, 0.048f, r = 0.20f, g = 0.22f, b = 0.26f)
        b.addOrientedBox(0.50f, 0.72f, 1.075f, 0.068f, 0.068f, 0.032f, rollDeg = 45f, r = 0.26f, g = 0.28f, b = 0.32f)
        b.addOrientedBox(0.50f, 0.72f, 1.105f, 0.052f, 0.052f, 0.030f, r = chromeR, g = chromeG, b = chromeB)
        b.addOrientedBox(0.50f, 0.79f, 1.11f, 0.008f, 0.022f, 0.018f, r = 0.90f, g = 0.22f, b = 0.18f)

        // 4-spoke vault handwheel on front (+Z) with rim handle caps
        b.addOrientedBox(0.50f, 0.44f, 1.08f, 0.056f, 0.056f, 0.095f, r = brassR, g = brassG, b = brassB)
        for (aDeg in listOf(0f, 90f, 45f, -45f)) {
            b.addOrientedBox(0.50f, 0.44f, 1.15f, 0.178f, 0.022f, 0.028f, rollDeg = aDeg, r = chromeR, g = chromeG, b = chromeB)
        }
        // Brass keyhole plate + hinge barrels
        b.addChamferedBox(0.70f, 0.40f, 0.96f, 0.80f, 0.50f, 1.035f, bevel = 0.008f, r = brassR, g = brassG, b = brassB)
        b.addOrientedBox(0.75f, 0.45f, 1.042f, 0.008f, 0.022f, 0.012f, r = 0.08f, g = 0.08f, b = 0.10f)
        for (hy in listOf(0.20f, 0.80f)) {
            b.addCylinder(0.02f, hy - 0.065f, 0.96f, radius = 0.036f, height = 0.13f, segments = 10, r = 0.26f, g = 0.28f, b = 0.32f)
            b.addCylinder(0.02f, hy + 0.065f, 0.96f, radius = 0.022f, height = 0.025f, segments = 8, r = brassR, g = brassG, b = brassB)
        }
        // Protruding chrome locking bolts on latch edge
        for (by in listOf(0.22f, 0.50f, 0.78f)) {
            b.addChamferedBox(0.96f, by - 0.036f, 0.36f, 1.08f, by + 0.036f, 0.64f, bevel = 0.012f, r = chromeR, g = chromeG, b = chromeB)
        }
        return b.toFloatArray()
    }

    /**
     * Ergonomic brass door lever handle centered at mount origin; lever points toward -X (hinge side)
     * and protrudes toward +Z.
     */
    fun buildDoorLeverHandle(): FloatArray {
        val b = LowPolyMeshBuilder()
        b.addChamferedBox(-0.028f, -0.032f, 0f, 0.028f, 0.032f, 0.012f, bevel = 0.006f, r = 0.92f, g = 0.75f, b = 0.30f)
        b.addCylinder(0f, 0f, 0.006f, radius = 0.012f, height = 0.036f, segments = 10, r = 0.95f, g = 0.80f, b = 0.36f)
        b.addChamferedBox(-0.011f, -0.011f, 0.010f, 0.011f, 0.011f, 0.044f, bevel = 0.004f, r = 0.95f, g = 0.80f, b = 0.36f)
        b.addChamferedBox(-0.108f, -0.012f, 0.036f, 0.012f, 0.012f, 0.056f, bevel = 0.005f, r = 0.96f, g = 0.82f, b = 0.38f, bevelBottom = true)
        b.addOrientedBox(-0.112f, -0.004f, 0.042f, 0.016f, 0.009f, 0.010f, yawDeg = 18f, r = 0.90f, g = 0.74f, b = 0.32f)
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
        // Angled ergonomic rubberized pistol grip with molded finger ridges
        b.addOrientedBox(0f, 0.044f, -0.026f, 0.019f, 0.054f, 0.022f, pitchDeg = -18f, r = 0.15f, g = 0.16f, b = 0.19f)
        for (i in 0 until 3) {
            b.addOrientedBox(0f, 0.022f + i * 0.018f, -0.008f - i * 0.005f, 0.020f, 0.005f, 0.008f, pitchDeg = -18f, r = 0.11f, g = 0.12f, b = 0.14f)
        }
        // Main upper polymer receiver with chamfered tactical silhouette
        b.addChamferedBox(-0.026f, 0.078f, -0.060f, 0.026f, 0.128f, 0.098f, bevel = 0.008f, r = 0.18f, g = 0.22f, b = 0.30f, bevelBottom = true)
        // High-visibility yellow voltage side panels + rear charge status strip
        b.addChamferedBox(-0.028f, 0.090f, -0.036f, 0.028f, 0.114f, 0.072f, bevel = 0.004f, r = 0.96f, g = 0.78f, b = 0.12f)
        b.addChamferedBox(-0.014f, 0.106f, -0.064f, 0.014f, 0.118f, -0.056f, bevel = 0.002f, r = 0.22f, g = 0.92f, b = 0.96f)
        // Upper tactical iron sight ridge
        b.addChamferedBox(-0.008f, 0.126f, -0.048f, 0.008f, 0.136f, 0.088f, bevel = 0.002f, r = 0.28f, g = 0.32f, b = 0.38f)
        // Trigger guard loop + red safety trigger
        b.addOrientedBox(0f, 0.056f, 0.020f, 0.008f, 0.020f, 0.007f, pitchDeg = 12f, r = 0.88f, g = 0.20f, b = 0.18f)
        b.addOrientedBox(0f, 0.042f, 0.010f, 0.010f, 0.005f, 0.026f, r = 0.16f, g = 0.17f, b = 0.20f)
        // Twin steel discharge cartridge shroud + electrodes + brass contacts
        b.addChamferedBox(-0.022f, 0.084f, 0.088f, 0.022f, 0.122f, 0.108f, bevel = 0.004f, r = 0.14f, g = 0.15f, b = 0.18f)
        b.addOrientedBox(-0.012f, 0.103f, 0.122f, 0.0042f, 0.0042f, 0.022f, r = 0.90f, g = 0.95f, b = 1.0f)
        b.addOrientedBox(0.012f, 0.103f, 0.122f, 0.0042f, 0.0042f, 0.022f, r = 0.90f, g = 0.95f, b = 1.0f)
        b.addOrientedBox(-0.012f, 0.103f, 0.144f, 0.0055f, 0.0055f, 0.0055f, r = 0.65f, g = 0.92f, b = 1.0f)
        b.addOrientedBox(0.012f, 0.103f, 0.144f, 0.0055f, 0.0055f, 0.0055f, r = 0.65f, g = 0.92f, b = 1.0f)
        return b.toFloatArray()
    }

    fun buildPepperSpray(): FloatArray {
        val b = LowPolyMeshBuilder()
        // Anodized crimson pressurized canister with stepped crimp rings & warning band
        b.addLatheProfile(
            cx = 0f, bottomY = 0f, cz = 0f,
            profile = listOf(
                0.025f to 0.000f,
                0.029f to 0.008f,
                0.029f to 0.022f,
                0.028f to 0.028f,
                0.028f to 0.096f,
                0.029f to 0.102f,
                0.029f to 0.112f,
                0.022f to 0.124f,
                0.023f to 0.146f,
                0.015f to 0.152f
            ),
            segments = 16, r = 0.78f, g = 0.16f, b = 0.16f, capBottom = true, capTop = true
        ) { _, yNorm ->
            when {
                yNorm < 0.16f -> Triple(0.68f, 0.70f, 0.74f) // Aluminum bottom crimp
                yNorm < 0.42f -> Triple(0.82f, 0.16f, 0.16f) // Crimson body
                yNorm < 0.62f -> Triple(0.95f, 0.76f, 0.18f) // Warning label band
                yNorm < 0.76f -> Triple(0.76f, 0.14f, 0.14f)
                yNorm < 0.85f -> Triple(0.16f, 0.16f, 0.18f) // Collar ring
                else -> Triple(0.92f, 0.28f, 0.16f)          // Actuator cap
            }
        }
        // Flip-top thumb safety hood + brass recessed nozzle barrel
        b.addChamferedBox(-0.016f, 0.146f, -0.020f, 0.016f, 0.168f, 0.012f, bevel = 0.003f, r = 0.14f, g = 0.15f, b = 0.18f)
        b.addOrientedBox(0f, 0.140f, 0.022f, 0.007f, 0.006f, 0.016f, r = 0.92f, g = 0.76f, b = 0.26f)
        b.addOrientedBox(0f, 0.140f, 0.036f, 0.0035f, 0.0035f, 0.004f, r = 0.10f, g = 0.10f, b = 0.12f)
        return b.toFloatArray()
    }

    fun buildCuttingPliers(): FloatArray {
        val b = LowPolyMeshBuilder()
        // Curved ergonomic rubber-dipped crimson handles with textured grip collars
        b.addOrientedBox(-0.026f, 0.060f, 0f, 0.011f, 0.068f, 0.010f, rollDeg = -8f, r = 0.78f, g = 0.16f, b = 0.15f)
        b.addOrientedBox(0.026f, 0.060f, 0f, 0.011f, 0.068f, 0.010f, rollDeg = 8f, r = 0.78f, g = 0.16f, b = 0.15f)
        b.addOrientedBox(-0.018f, 0.132f, 0f, 0.012f, 0.036f, 0.011f, rollDeg = -18f, r = 0.72f, g = 0.14f, b = 0.13f)
        b.addOrientedBox(0.018f, 0.132f, 0f, 0.012f, 0.036f, 0.011f, rollDeg = 18f, r = 0.72f, g = 0.14f, b = 0.13f)
        // Finger-stop guard ridges
        for (yOff in listOf(0.045f, 0.075f, 0.105f)) {
            b.addOrientedBox(-0.026f, yOff, 0f, 0.013f, 0.004f, 0.012f, rollDeg = -8f, r = 0.18f, g = 0.18f, b = 0.20f)
            b.addOrientedBox(0.026f, yOff, 0f, 0.013f, 0.004f, 0.012f, rollDeg = 8f, r = 0.18f, g = 0.18f, b = 0.20f)
        }
        b.addChamferedBox(-0.036f, 0.148f, -0.013f, -0.008f, 0.164f, 0.013f, bevel = 0.003f, r = 0.22f, g = 0.22f, b = 0.24f)
        b.addChamferedBox(0.008f, 0.148f, -0.013f, 0.036f, 0.164f, 0.013f, bevel = 0.003f, r = 0.22f, g = 0.22f, b = 0.24f)
        // Central lap-joint forged steel pivot boss + flush brass rivet
        b.addCylinder(0f, 0.165f, 0f, 0.026f, 0.026f, 12, 0.66f, 0.70f, 0.76f)
        b.addCylinder(0f, 0.172f, 0f, 0.010f, 0.014f, 8, 0.90f, 0.72f, 0.28f)
        // Twin forged steel jaws with ground bevel cutting edges
        b.addOrientedBox(-0.011f, 0.222f, 0f, 0.009f, 0.044f, 0.011f, rollDeg = 8f, r = 0.78f, g = 0.82f, b = 0.88f)
        b.addOrientedBox(0.011f, 0.222f, 0f, 0.009f, 0.044f, 0.011f, rollDeg = -8f, r = 0.78f, g = 0.82f, b = 0.88f)
        b.addOrientedBox(-0.006f, 0.256f, 0f, 0.005f, 0.018f, 0.009f, rollDeg = 16f, r = 0.92f, g = 0.94f, b = 0.98f)
        b.addOrientedBox(0.006f, 0.256f, 0f, 0.005f, 0.018f, 0.009f, rollDeg = -16f, r = 0.92f, g = 0.94f, b = 0.98f)
        return b.toFloatArray()
    }

    fun buildFuse(): FloatArray {
        val b = LowPolyMeshBuilder()
        // Lower embossed brass ferrule end-cap + crimp band
        b.addCylinder(0f, 0f, 0f, 0.022f, 0.020f, 14, 0.94f, 0.76f, 0.26f)
        b.addCylinder(0f, 0.018f, 0f, 0.0235f, 0.006f, 14, 0.78f, 0.60f, 0.20f)
        // Translucent ice-blue glass barrel
        b.addCylinder(0f, 0.024f, 0f, 0.018f, 0.068f, 14, 0.72f, 0.90f, 0.98f)
        // Twin internal brass solder contact discs + coiled copper/tungsten filament wire
        b.addCylinder(0f, 0.025f, 0f, 0.013f, 0.006f, 10, 0.90f, 0.72f, 0.28f)
        b.addCylinder(0f, 0.085f, 0f, 0.013f, 0.006f, 10, 0.90f, 0.72f, 0.28f)
        b.addCylinder(0f, 0.030f, 0f, 0.003f, 0.056f, 6, 0.98f, 0.64f, 0.20f)
        for (i in 0 until 4) {
            b.addOrientedBox(0f, 0.038f + i * 0.013f, 0f, 0.007f, 0.002f, 0.007f, yawDeg = i * 45f, r = 1.0f, g = 0.72f, b = 0.24f)
        }
        // Upper crimp band + embossed brass ferrule end-cap
        b.addCylinder(0f, 0.092f, 0f, 0.0235f, 0.006f, 14, 0.78f, 0.60f, 0.20f)
        b.addCylinder(0f, 0.098f, 0f, 0.022f, 0.020f, 14, 0.94f, 0.76f, 0.26f)
        return b.toFloatArray()
    }

    fun buildKeyMesh(r: Float, g: Float, bCol: Float): FloatArray {
        val b = LowPolyMeshBuilder()
        // Victorian pierced cloverleaf bow (open ring with hollow center)
        val bowCy = 0.028f
        b.addOrientedBox(-0.020f, bowCy, 0f, 0.008f, 0.020f, 0.006f, r = r, g = g, b = bCol)
        b.addOrientedBox(0.020f, bowCy, 0f, 0.008f, 0.020f, 0.006f, r = r, g = g, b = bCol)
        b.addOrientedBox(0f, bowCy - 0.018f, 0f, 0.022f, 0.008f, 0.006f, r = r, g = g, b = bCol)
        b.addOrientedBox(0f, bowCy + 0.018f, 0f, 0.022f, 0.008f, 0.006f, r = r, g = g, b = bCol)
        // Side trefoil ornamental loops
        b.addCylinder(-0.028f, bowCy - 0.006f, 0f, 0.009f, 0.012f, 8, r * 1.04f, g * 1.04f, bCol * 1.04f)
        b.addCylinder(0.028f, bowCy - 0.006f, 0f, 0.009f, 0.012f, 8, r * 1.04f, g * 1.04f, bCol * 1.04f)
        // Stepped decorative shoulder stop collar
        b.addCylinder(0f, 0.048f, 0f, 0.015f, 0.008f, 10, r * 0.90f, g * 0.90f, bCol * 0.90f)
        b.addCylinder(0f, 0.056f, 0f, 0.011f, 0.010f, 10, r * 1.05f, g * 1.05f, bCol * 1.05f)
        // Fluted tapered barrel shaft + tip ring
        b.addTaperedCylinder(0f, 0.066f, 0f, 0.0085f, 0.0070f, 0.098f, 10, r, g, bCol)
        b.addCylinder(0f, 0.160f, 0f, 0.0095f, 0.006f, 10, r * 0.88f, g * 0.88f, bCol * 0.88f)
        // Precision 5-step bitting teeth & ward groove cutout
        b.addChamferedBox(0.005f, 0.118f, -0.005f, 0.036f, 0.129f, 0.005f, bevel = 0.002f, r = r * 0.94f, g = g * 0.94f, b = bCol * 0.94f)
        b.addChamferedBox(0.005f, 0.129f, -0.005f, 0.024f, 0.137f, 0.005f, bevel = 0.002f, r = r * 0.92f, g = g * 0.92f, b = bCol * 0.92f)
        b.addChamferedBox(0.005f, 0.137f, -0.005f, 0.038f, 0.146f, 0.005f, bevel = 0.002f, r = r * 0.96f, g = g * 0.96f, b = bCol * 0.96f)
        b.addChamferedBox(0.005f, 0.146f, -0.005f, 0.030f, 0.155f, 0.005f, bevel = 0.002f, r = r * 0.94f, g = g * 0.94f, b = bCol * 0.94f)
        return b.toFloatArray()
    }

    fun buildTableLamp(): FloatArray {
        val b = LowPolyMeshBuilder()
        val profile = listOf(
            0.078f to 0.000f,
            0.072f to 0.018f,
            0.058f to 0.028f,
            0.038f to 0.044f,
            0.022f to 0.088f,
            0.034f to 0.118f,
            0.022f to 0.145f,
            0.018f to 0.186f,
            0.132f to 0.194f,
            0.118f to 0.258f,
            0.098f to 0.318f,
            0.078f to 0.348f
        )
        b.addLatheProfile(0f, 0f, 0f, profile, segments = 18, r = 0.85f, g = 0.72f, b = 0.42f, capBottom = true, capTop = true) { _, yNorm ->
            when {
                yNorm < 0.54f -> Triple(0.86f, 0.68f, 0.28f)
                yNorm < 0.59f -> Triple(0.68f, 0.52f, 0.20f) // Shade lower gold trim
                yNorm > 0.92f -> Triple(0.68f, 0.52f, 0.20f) // Shade upper gold trim
                else -> Triple(0.96f, 0.88f, 0.68f)
            }
        }
        // Decorative brass finial knob at crown + pull chain bead
        b.addCylinder(0f, 0.348f, 0f, 0.012f, 0.020f, 8, 0.92f, 0.76f, 0.30f)
        b.addCylinder(0.032f, 0.155f, 0f, 0.003f, 0.040f, 6, 0.90f, 0.74f, 0.28f)
        return b.toFloatArray()
    }

    fun buildBrassCandlestick(): FloatArray {
        val b = LowPolyMeshBuilder()
        val profile = listOf(
            0.062f to 0.000f,
            0.056f to 0.014f,
            0.042f to 0.026f,
            0.016f to 0.050f,
            0.026f to 0.092f,
            0.014f to 0.128f,
            0.022f to 0.146f,
            0.044f to 0.164f, // Drip-catcher bobeche saucer
            0.020f to 0.172f,
            0.018f to 0.268f, // Beeswax taper
            0.005f to 0.286f  // Charred wick tip
        )
        b.addLatheProfile(0f, 0f, 0f, profile, segments = 16, r = 0.90f, g = 0.74f, b = 0.30f, capBottom = true, capTop = true) { _, yNorm ->
            when {
                yNorm < 0.60f -> Triple(0.90f, 0.74f, 0.28f)
                yNorm < 0.93f -> Triple(0.96f, 0.92f, 0.80f)
                else -> Triple(0.18f, 0.14f, 0.12f)
            }
        }
        // Subtle melted wax drip beads along candle rim
        b.addCylinder(0.017f, 0.215f, 0.005f, 0.0045f, 0.048f, 6, 0.98f, 0.94f, 0.84f)
        b.addCylinder(-0.015f, 0.232f, -0.008f, 0.004f, 0.032f, 6, 0.98f, 0.94f, 0.84f)
        return b.toFloatArray()
    }

    fun buildMetalKettle(): FloatArray {
        val b = LowPolyMeshBuilder()
        val profile = listOf(
            0.098f to 0.000f,
            0.120f to 0.038f,
            0.114f to 0.102f,
            0.076f to 0.148f,
            0.072f to 0.158f,
            0.068f to 0.168f,
            0.018f to 0.188f
        )
        b.addLatheProfile(0f, 0f, 0f, profile, segments = 18, r = 0.70f, g = 0.74f, b = 0.80f, capBottom = true, capTop = true) { _, yNorm ->
            if (yNorm < 0.14f) Triple(0.46f, 0.50f, 0.56f) else Triple(0.76f, 0.80f, 0.86f)
        }
        // Insulated phenolic lid knob
        b.addCylinder(0f, 0.186f, 0f, 0.018f, 0.020f, 10, 0.16f, 0.16f, 0.18f)
        // Curved pouring spout + riveted top arched wooden handle
        b.addOrientedBox(0.118f, 0.098f, 0f, 0.016f, 0.056f, 0.016f, rollDeg = -34f, r = 0.66f, g = 0.70f, b = 0.76f)
        b.addOrientedBox(0.154f, 0.138f, 0f, 0.014f, 0.018f, 0.014f, rollDeg = -62f, r = 0.72f, g = 0.76f, b = 0.82f)
        b.addOrientedBox(-0.112f, 0.110f, 0f, 0.012f, 0.064f, 0.014f, rollDeg = 14f, r = 0.18f, g = 0.16f, b = 0.16f)
        b.addChamferedBox(-0.072f, 0.212f, -0.016f, 0.072f, 0.232f, 0.016f, bevel = 0.004f, r = 0.34f, g = 0.22f, b = 0.14f)
        b.addOrientedBox(-0.066f, 0.185f, 0f, 0.008f, 0.032f, 0.010f, rollDeg = -18f, r = 0.64f, g = 0.68f, b = 0.74f)
        b.addOrientedBox(0.066f, 0.185f, 0f, 0.008f, 0.032f, 0.010f, rollDeg = 18f, r = 0.64f, g = 0.68f, b = 0.74f)
        return b.toFloatArray()
    }

    fun buildVintageRadio(): FloatArray {
        val b = LowPolyMeshBuilder()
        // Mahogany beveled enclosure + brass corner protectors
        b.addChamferedBox(-0.135f, 0f, -0.068f, 0.135f, 0.160f, 0.068f, bevel = 0.014f, r = 0.44f, g = 0.26f, b = 0.16f, bevelBottom = true)
        b.addChamferedBox(-0.105f, 0.026f, 0.063f, 0.020f, 0.132f, 0.071f, bevel = 0.004f, r = 0.68f, g = 0.58f, b = 0.42f)
        // Slatted walnut speaker grille louvers over cloth backing
        for (i in 0 until 5) {
            val gx = -0.092f + i * 0.024f
            b.addBox(gx - 0.003f, 0.030f, 0.070f, gx + 0.003f, 0.128f, 0.075f, 0.34f, 0.20f, 0.12f)
        }
        // Recessed glowing amber tuning dial + red indicator needle
        b.addChamferedBox(0.034f, 0.078f, 0.063f, 0.110f, 0.128f, 0.071f, bevel = 0.003f, r = 0.96f, g = 0.82f, b = 0.44f)
        b.addBox(0.068f, 0.082f, 0.072f, 0.072f, 0.124f, 0.075f, 0.88f, 0.18f, 0.14f)
        // Dual knurled brass tuning knobs
        b.addCylinder(0.052f, 0.044f, 0.070f, 0.015f, 0.016f, 10, 0.90f, 0.74f, 0.28f)
        b.addCylinder(0.094f, 0.044f, 0.070f, 0.015f, 0.016f, 10, 0.90f, 0.74f, 0.28f)
        // Chrome telescoping whip antenna + tip bead
        b.addCylinder(-0.098f, 0.155f, -0.026f, 0.005f, 0.16f, 8, 0.86f, 0.88f, 0.92f)
        b.addRoundedDome(-0.098f, 0.314f, -0.026f, 0.009f, 0.009f, 0.009f, 2, 8, 0.92f, 0.94f, 0.96f)
        return b.toFloatArray()
    }

    fun buildPorcelainMug(): FloatArray {
        val b = LowPolyMeshBuilder()
        val profile = listOf(
            0.038f to 0.000f,
            0.045f to 0.014f,
            0.044f to 0.094f,
            0.048f to 0.106f,
            0.046f to 0.112f,
            0.039f to 0.112f,
            0.036f to 0.020f,
            0.002f to 0.014f
        )
        b.addLatheProfile(0f, 0f, 0f, profile, segments = 16, r = 0.94f, g = 0.91f, b = 0.85f, capBottom = true, capTop = false) { _, yNorm ->
            if (yNorm > 0.88f) Triple(0.90f, 0.74f, 0.30f) else Triple(0.94f, 0.91f, 0.85f) // Gold rim
        }
        // Curved C-shaped porcelain ear handle (3 segments)
        b.addOrientedBox(0.052f, 0.080f, 0f, 0.016f, 0.007f, 0.008f, rollDeg = -14f, r = 0.92f, g = 0.89f, b = 0.83f)
        b.addOrientedBox(0.066f, 0.056f, 0f, 0.007f, 0.024f, 0.008f, r = 0.92f, g = 0.89f, b = 0.83f)
        b.addOrientedBox(0.052f, 0.032f, 0f, 0.016f, 0.007f, 0.008f, rollDeg = 14f, r = 0.92f, g = 0.89f, b = 0.83f)
        return b.toFloatArray()
    }

    fun buildCrossPeinHammerFallback(): FloatArray {
        val b = LowPolyMeshBuilder()
        // Ergonomic hickory handle + rubberized grip sleeve + steel neck collar
        b.addCylinder(0f, 0f, 0f, 0.018f, 0.14f, 10, 0.18f, 0.19f, 0.22f)
        b.addTaperedCylinder(0f, 0.14f, 0f, 0.016f, 0.013f, 0.18f, 10, 0.62f, 0.42f, 0.24f)
        b.addCylinder(0f, 0.30f, 0f, 0.018f, 0.022f, 10, 0.38f, 0.40f, 0.44f)
        // Forged steel head with beveled striking face and tapered cross-pein wedge
        b.addChamferedBox(-0.024f, 0.295f, -0.058f, 0.024f, 0.345f, 0.058f, bevel = 0.008f, r = 0.32f, g = 0.34f, b = 0.38f, bevelBottom = true)
        b.addCylinder(0f, 0.320f, 0.068f, 0.018f, 0.012f, 10, 0.72f, 0.74f, 0.78f)
        b.addOrientedBox(0f, 0.320f, -0.072f, 0.022f, 0.009f, 0.024f, pitchDeg = 18f, r = 0.46f, g = 0.48f, b = 0.52f)
        return b.toFloatArray()
    }

    fun buildCrowbarFallback(): FloatArray {
        val b = LowPolyMeshBuilder()
        // Octagonal crimson steel shaft + swan-neck hook + split claw nail puller + chisel tip
        b.addCylinder(0f, 0.025f, 0f, 0.014f, 0.37f, 8, 0.78f, 0.18f, 0.15f)
        b.addOrientedBox(0f, 0.012f, -0.010f, 0.015f, 0.022f, 0.012f, pitchDeg = -36f, r = 0.74f, g = 0.76f, b = 0.80f)
        b.addOrientedBox(0f, 0.408f, 0.016f, 0.014f, 0.022f, 0.014f, pitchDeg = 32f, r = 0.78f, g = 0.18f, b = 0.15f)
        b.addOrientedBox(0f, 0.432f, 0.044f, 0.014f, 0.018f, 0.028f, pitchDeg = 72f, r = 0.72f, g = 0.75f, b = 0.80f)
        // Twin split claw prongs
        b.addOrientedBox(-0.010f, 0.422f, 0.072f, 0.0055f, 0.007f, 0.020f, pitchDeg = 105f, r = 0.84f, g = 0.86f, b = 0.90f)
        b.addOrientedBox(0.010f, 0.422f, 0.072f, 0.0055f, 0.007f, 0.020f, pitchDeg = 105f, r = 0.84f, g = 0.86f, b = 0.90f)
        return b.toFloatArray()
    }

    fun buildWrenchFallback(): FloatArray {
        val b = LowPolyMeshBuilder()
        // I-beam shaft with hanging eyelet & recessed grip channel
        b.addChamferedBox(-0.015f, 0.022f, -0.007f, 0.015f, 0.285f, 0.007f, bevel = 0.003f, r = 0.72f, g = 0.75f, b = 0.80f, bevelBottom = true)
        b.addBox(-0.007f, 0.055f, -0.0085f, 0.007f, 0.245f, 0.0085f, 0.48f, 0.50f, 0.56f)
        b.addCylinder(0f, 0.006f, 0f, 0.017f, 0.016f, 10, 0.68f, 0.71f, 0.76f)
        // Heavy forged adjustable jaw head + knurled brass worm adjuster + jaw teeth
        b.addChamferedBox(-0.038f, 0.280f, -0.012f, 0.038f, 0.340f, 0.012f, bevel = 0.005f, r = 0.70f, g = 0.73f, b = 0.78f, bevelBottom = true)
        b.addChamferedBox(-0.036f, 0.332f, -0.011f, -0.010f, 0.376f, 0.011f, bevel = 0.004f, r = 0.78f, g = 0.81f, b = 0.86f)
        b.addChamferedBox(0.010f, 0.332f, -0.011f, 0.036f, 0.372f, 0.011f, bevel = 0.004f, r = 0.78f, g = 0.81f, b = 0.86f)
        b.addCylinder(0f, 0.296f, 0.014f, 0.011f, 0.022f, 10, 0.88f, 0.72f, 0.28f)
        return b.toFloatArray()
    }
}
