package com.example.game.world

import com.example.game.model.Aabb
import com.example.game.render.MultiMaterialMeshBuilder
import com.example.game.render.TextureAtlasBuilder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Procedural high-detail, realistic 3D furniture builders for every room in the manor
 * and the outdoor backyard. All meshes emit directly into [MultiMaterialMeshBuilder]
 * so they share the exact same pre-batched GPU VBOs and world-scaled UV/AO shaders
 * with zero extra draw calls and zero per-frame allocations.
 */
object DetailedFurnitureBuilder {

    private val TINT_WARM_WOOD = Triple(0.96f, 0.88f, 0.80f)
    private val TINT_OAK_WOOD = Triple(0.98f, 0.92f, 0.84f)
    private val TINT_DARK_WOOD = Triple(0.76f, 0.66f, 0.58f)
    private val TINT_DEEP_WALNUT = Triple(0.56f, 0.44f, 0.36f)
    private val TINT_BRASS = Triple(0.92f, 0.74f, 0.28f)
    private val TINT_AGED_BRASS = Triple(0.76f, 0.58f, 0.24f)
    private val TINT_CHROME = Triple(0.86f, 0.88f, 0.90f)
    private val TINT_IRON = Triple(0.19f, 0.20f, 0.23f)
    private val TINT_DARK_IRON = Triple(0.13f, 0.14f, 0.16f)
    private val TINT_PORCELAIN = Triple(0.96f, 0.93f, 0.88f)
    private val TINT_BED_LINEN = Triple(0.92f, 0.88f, 0.80f)
    private val TINT_PILLOW = Triple(0.94f, 0.89f, 0.82f)
    private val TINT_SOFA_CRIMSON = Triple(0.68f, 0.22f, 0.22f)
    private val TINT_SOFA_EMERALD = Triple(0.24f, 0.36f, 0.28f)
    private val TINT_SOFA_VELVET_PLUM = Triple(0.44f, 0.24f, 0.30f)
    private val TINT_TERRACOTTA = Triple(0.74f, 0.40f, 0.26f)
    private val TINT_SOIL = Triple(0.28f, 0.20f, 0.15f)
    private val TINT_GLASS_DARK = Triple(0.08f, 0.10f, 0.13f)
    private val TINT_COPPER = Triple(0.78f, 0.45f, 0.25f)

    // -------------------------------------------------------------------------
    // Shared micro-detail primitives
    // -------------------------------------------------------------------------

    fun addTurnedLeg(
        mesh: MultiMaterialMeshBuilder,
        cx: Float,
        bottomY: Float,
        cz: Float,
        height: Float,
        radius: Float = 0.044f,
        matId: Int = TextureAtlasBuilder.TILE_MAHOGANY,
        tint: Triple<Float, Float, Float> = TINT_DARK_WOOD,
        brassTip: Boolean = true,
        segments: Int = 10
    ) {
        val brassH = if (brassTip) minOf(0.055f, height * 0.10f) else 0f
        if (brassTip) {
            mesh.bucket(TextureAtlasBuilder.TILE_METAL).addLatheProfile(
                cx = cx, bottomY = bottomY, cz = cz,
                profile = listOf(
                    (radius * 0.56f) to 0f,
                    (radius * 0.62f) to brassH * 0.45f,
                    (radius * 0.68f) to brassH
                ),
                segments = segments,
                r = TINT_AGED_BRASS.first, g = TINT_AGED_BRASS.second, b = TINT_AGED_BRASS.third,
                capBottom = true, capTop = false
            )
        }
        val y0 = brassH
        val h = (height - brassH).coerceAtLeast(0.08f)
        val profile = listOf(
            (radius * 0.68f) to y0,
            (radius * 0.78f) to (y0 + h * 0.08f),
            (radius * 0.54f) to (y0 + h * 0.14f),
            (radius * 0.62f) to (y0 + h * 0.24f),
            (radius * 0.88f) to (y0 + h * 0.48f),
            (radius * 1.02f) to (y0 + h * 0.64f),
            (radius * 0.68f) to (y0 + h * 0.74f),
            (radius * 0.96f) to (y0 + h * 0.82f),
            (radius * 0.88f) to (y0 + h * 0.88f),
            (radius * 1.05f) to (y0 + h)
        )
        mesh.bucket(matId).addLatheProfile(
            cx = cx, bottomY = bottomY, cz = cz,
            profile = profile,
            segments = segments,
            r = tint.first, g = tint.second, b = tint.third,
            capBottom = !brassTip, capTop = true
        )
    }

    fun addBrassHandleVertical(
        mesh: MultiMaterialMeshBuilder,
        faceX: Float,
        centerY: Float,
        centerZ: Float,
        outDirX: Float,
        handleH: Float = 0.16f
    ) {
        val bpMinX = minOf(faceX, faceX + outDirX * 0.012f)
        val bpMaxX = maxOf(faceX, faceX + outDirX * 0.012f)
        mesh.addChamferedBox(
            bpMinX, centerY - handleH * 0.68f, centerZ - 0.024f,
            bpMaxX, centerY + handleH * 0.68f, centerZ + 0.024f,
            bevel = 0.004f,
            r = TINT_AGED_BRASS.first, g = TINT_AGED_BRASS.second, b = TINT_AGED_BRASS.third,
            materialId = TextureAtlasBuilder.TILE_METAL
        )
        for (sy in listOf(-handleH * 0.38f, handleH * 0.38f)) {
            val sx0 = minOf(faceX + outDirX * 0.008f, faceX + outDirX * 0.036f)
            val sx1 = maxOf(faceX + outDirX * 0.008f, faceX + outDirX * 0.036f)
            mesh.addBox(sx0, centerY + sy - 0.010f, centerZ - 0.010f, sx1, centerY + sy + 0.010f, centerZ + 0.010f, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
        }
        val gx0 = minOf(faceX + outDirX * 0.030f, faceX + outDirX * 0.048f)
        val gx1 = maxOf(faceX + outDirX * 0.030f, faceX + outDirX * 0.048f)
        mesh.addChamferedBox(
            gx0, centerY - handleH * 0.44f, centerZ - 0.010f,
            gx1, centerY + handleH * 0.44f, centerZ + 0.010f,
            bevel = 0.004f,
            r = TINT_BRASS.first, g = TINT_BRASS.second, b = TINT_BRASS.third,
            materialId = TextureAtlasBuilder.TILE_METAL, bevelBottom = true
        )
    }

    fun addBrassHandleHorizontalZ(
        mesh: MultiMaterialMeshBuilder,
        centerX: Float,
        centerY: Float,
        faceZ: Float,
        outDirZ: Float,
        handleW: Float = 0.14f
    ) {
        val bp0 = minOf(faceZ, faceZ + outDirZ * 0.012f)
        val bp1 = maxOf(faceZ, faceZ + outDirZ * 0.012f)
        mesh.addChamferedBox(
            centerX - handleW * 0.65f, centerY - 0.022f, bp0,
            centerX + handleW * 0.65f, centerY + 0.022f, bp1,
            bevel = 0.004f,
            r = TINT_AGED_BRASS.first, g = TINT_AGED_BRASS.second, b = TINT_AGED_BRASS.third,
            materialId = TextureAtlasBuilder.TILE_METAL
        )
        for (sx in listOf(-handleW * 0.36f, handleW * 0.36f)) {
            val sz0 = minOf(faceZ + outDirZ * 0.008f, faceZ + outDirZ * 0.035f)
            val sz1 = maxOf(faceZ + outDirZ * 0.008f, faceZ + outDirZ * 0.035f)
            mesh.addBox(centerX + sx - 0.009f, centerY - 0.009f, sz0, centerX + sx + 0.009f, centerY + 0.009f, sz1, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
        }
        val gz0 = minOf(faceZ + outDirZ * 0.029f, faceZ + outDirZ * 0.047f)
        val gz1 = maxOf(faceZ + outDirZ * 0.029f, faceZ + outDirZ * 0.047f)
        mesh.addChamferedBox(
            centerX - handleW * 0.42f, centerY - 0.010f, gz0,
            centerX + handleW * 0.42f, centerY + 0.010f, gz1,
            bevel = 0.004f,
            r = TINT_BRASS.first, g = TINT_BRASS.second, b = TINT_BRASS.third,
            materialId = TextureAtlasBuilder.TILE_METAL, bevelBottom = true
        )
    }

    private fun addKeyhole(mesh: MultiMaterialMeshBuilder, faceX: Float, cy: Float, cz: Float, outDirX: Float) {
        val x0 = minOf(faceX, faceX + outDirX * 0.010f)
        val x1 = maxOf(faceX, faceX + outDirX * 0.010f)
        mesh.addChamferedBox(x0, cy - 0.032f, cz - 0.016f, x1, cy + 0.032f, cz + 0.016f, 0.003f, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
        val s0 = minOf(faceX + outDirX * 0.007f, faceX + outDirX * 0.013f)
        val s1 = maxOf(faceX + outDirX * 0.007f, faceX + outDirX * 0.013f)
        mesh.addBox(s0, cy - 0.014f, cz - 0.004f, s1, cy + 0.012f, cz + 0.004f, 0.08f, 0.07f, 0.06f, TextureAtlasBuilder.TILE_METAL)
    }

    // -------------------------------------------------------------------------
    // 1. Hollow Cabinet Carcass (kitchen, vanity, credenza, desk, dresser, bench)
    // -------------------------------------------------------------------------

    fun addDetailedHollowCabinet(
        mesh: MultiMaterialMeshBuilder,
        colliders: MutableList<Aabb>,
        minX: Float, minY: Float, minZ: Float,
        maxX: Float, maxY: Float, maxZ: Float,
        openFace: String,
        bodyTile: Int = TextureAtlasBuilder.TILE_MAHOGANY,
        bodyTint: Triple<Float, Float, Float> = TINT_WARM_WOOD,
        topTile: Int = bodyTile,
        topTint: Triple<Float, Float, Float> = bodyTint,
        wallT: Float = 0.055f,
        midShelfY: Float? = null
    ) {
        val trimTint = Triple(
            (bodyTint.first * 0.78f).coerceIn(0f, 1f),
            (bodyTint.second * 0.74f).coerceIn(0f, 1f),
            (bodyTint.third * 0.70f).coerceIn(0f, 1f)
        )
        // Beveled overhanging countertop + stepped under-lip molding
        mesh.addChamferedBox(
            minX - 0.024f, maxY - 0.044f, minZ - 0.024f,
            maxX + 0.024f, maxY, maxZ + 0.024f,
            bevel = 0.011f,
            r = topTint.first, g = topTint.second, b = topTint.third,
            materialId = topTile
        )
        mesh.addChamferedBox(
            minX - 0.012f, maxY - 0.062f, minZ - 0.012f,
            maxX + 0.012f, maxY - 0.040f, maxZ + 0.012f,
            bevel = 0.006f,
            r = trimTint.first, g = trimTint.second, b = trimTint.third,
            materialId = bodyTile
        )
        // Recessed stepped plinth base + outer molding shoe
        mesh.addBox(minX, minY + 0.002f, minZ, maxX, minY + 0.05f, maxZ, bodyTint.first, bodyTint.second, bodyTint.third, bodyTile)
        mesh.addChamferedBox(
            minX - 0.009f, minY + 0.002f, minZ - 0.009f,
            maxX + 0.009f, minY + 0.038f, maxZ + 0.009f,
            bevel = 0.005f,
            r = trimTint.first, g = trimTint.second, b = trimTint.third,
            materialId = bodyTile
        )

        val wallBot = minY + 0.044f
        val wallTop = maxY - 0.049f
        val panelMidY = (wallBot + wallTop) * 0.5f

        when (openFace) {
            "WEST" -> {
                mesh.addBox(maxX - wallT, wallBot, minZ + 0.003f, maxX - 0.003f, wallTop, maxZ - 0.003f, bodyTint.first, bodyTint.second, bodyTint.third, bodyTile)
                mesh.addBox(minX + 0.003f, wallBot, minZ + 0.003f, maxX - wallT - 0.002f, wallTop, minZ + wallT, bodyTint.first, bodyTint.second, bodyTint.third, bodyTile)
                mesh.addBox(minX + 0.003f, wallBot, maxZ - wallT, maxX - wallT - 0.002f, wallTop, maxZ - 0.003f, bodyTint.first, bodyTint.second, bodyTint.third, bodyTile)
                // Exterior front corner pilasters
                mesh.addChamferedBox(minX - 0.006f, wallBot, minZ - 0.006f, minX + 0.038f, wallTop, minZ + 0.036f, 0.006f, trimTint.first, trimTint.second, trimTint.third, bodyTile)
                mesh.addChamferedBox(minX - 0.006f, wallBot, maxZ - 0.036f, minX + 0.038f, wallTop, maxZ + 0.006f, 0.006f, trimTint.first, trimTint.second, trimTint.third, bodyTile)
                // Raised molding frames on exterior N/S ends
                if (maxX - minX > 0.36f && wallTop - wallBot > 0.30f) {
                    mesh.addChamferedBox(minX + 0.08f, wallBot + 0.06f, minZ - 0.008f, maxX - 0.08f, wallTop - 0.06f, minZ + 0.008f, 0.012f, bodyTint.first * 0.94f, bodyTint.second * 0.92f, bodyTint.third * 0.90f, bodyTile)
                    mesh.addChamferedBox(minX + 0.08f, wallBot + 0.06f, maxZ - 0.008f, maxX - 0.08f, wallTop - 0.06f, maxZ + 0.008f, 0.012f, bodyTint.first * 0.94f, bodyTint.second * 0.92f, bodyTint.third * 0.90f, bodyTile)
                }
            }
            "EAST" -> {
                mesh.addBox(minX + 0.003f, wallBot, minZ + 0.003f, minX + wallT, wallTop, maxZ - 0.003f, bodyTint.first, bodyTint.second, bodyTint.third, bodyTile)
                mesh.addBox(minX + wallT + 0.002f, wallBot, minZ + 0.003f, maxX - 0.003f, wallTop, minZ + wallT, bodyTint.first, bodyTint.second, bodyTint.third, bodyTile)
                mesh.addBox(minX + wallT + 0.002f, wallBot, maxZ - wallT, maxX - 0.003f, wallTop, maxZ - 0.003f, bodyTint.first, bodyTint.second, bodyTint.third, bodyTile)
                mesh.addChamferedBox(maxX - 0.038f, wallBot, minZ - 0.006f, maxX + 0.006f, wallTop, minZ + 0.036f, 0.006f, trimTint.first, trimTint.second, trimTint.third, bodyTile)
                mesh.addChamferedBox(maxX - 0.038f, wallBot, maxZ - 0.036f, maxX + 0.006f, wallTop, maxZ + 0.006f, 0.006f, trimTint.first, trimTint.second, trimTint.third, bodyTile)
                if (maxX - minX > 0.36f && wallTop - wallBot > 0.30f) {
                    mesh.addChamferedBox(minX + 0.08f, wallBot + 0.06f, minZ - 0.008f, maxX - 0.08f, wallTop - 0.06f, minZ + 0.008f, 0.012f, bodyTint.first * 0.94f, bodyTint.second * 0.92f, bodyTint.third * 0.90f, bodyTile)
                    mesh.addChamferedBox(minX + 0.08f, wallBot + 0.06f, maxZ - 0.008f, maxX - 0.08f, wallTop - 0.06f, maxZ + 0.008f, 0.012f, bodyTint.first * 0.94f, bodyTint.second * 0.92f, bodyTint.third * 0.90f, bodyTile)
                }
            }
            "SOUTH" -> {
                mesh.addBox(minX + 0.003f, wallBot, minZ + 0.003f, maxX - 0.003f, wallTop, minZ + wallT, bodyTint.first, bodyTint.second, bodyTint.third, bodyTile)
                mesh.addBox(minX + 0.003f, wallBot, minZ + wallT + 0.002f, minX + wallT, wallTop, maxZ - 0.003f, bodyTint.first, bodyTint.second, bodyTint.third, bodyTile)
                mesh.addBox(maxX - wallT, wallBot, minZ + wallT + 0.002f, maxX - 0.003f, wallTop, maxZ - 0.003f, bodyTint.first, bodyTint.second, bodyTint.third, bodyTile)
                mesh.addChamferedBox(minX - 0.006f, wallBot, maxZ - 0.038f, minX + 0.036f, wallTop, maxZ + 0.006f, 0.006f, trimTint.first, trimTint.second, trimTint.third, bodyTile)
                mesh.addChamferedBox(maxX - 0.036f, wallBot, maxZ - 0.038f, maxX + 0.006f, wallTop, maxZ + 0.006f, 0.006f, trimTint.first, trimTint.second, trimTint.third, bodyTile)
                if (maxZ - minZ > 0.36f && wallTop - wallBot > 0.30f) {
                    mesh.addChamferedBox(minX - 0.008f, wallBot + 0.06f, minZ + 0.08f, minX + 0.008f, wallTop - 0.06f, maxZ - 0.08f, 0.012f, bodyTint.first * 0.94f, bodyTint.second * 0.92f, bodyTint.third * 0.90f, bodyTile)
                    mesh.addChamferedBox(maxX - 0.008f, wallBot + 0.06f, minZ + 0.08f, maxX + 0.008f, wallTop - 0.06f, maxZ - 0.08f, 0.012f, bodyTint.first * 0.94f, bodyTint.second * 0.92f, bodyTint.third * 0.90f, bodyTile)
                }
            }
            else -> { // "NORTH"
                mesh.addBox(minX + 0.003f, wallBot, maxZ - wallT, maxX - 0.003f, wallTop, maxZ - 0.003f, bodyTint.first, bodyTint.second, bodyTint.third, bodyTile)
                mesh.addBox(minX + 0.003f, wallBot, minZ + 0.003f, minX + wallT, wallTop, maxZ - wallT - 0.002f, bodyTint.first, bodyTint.second, bodyTint.third, bodyTile)
                mesh.addBox(maxX - wallT, wallBot, minZ + 0.003f, maxX - 0.003f, wallTop, maxZ - wallT - 0.002f, bodyTint.first, bodyTint.second, bodyTint.third, bodyTile)
                mesh.addChamferedBox(minX - 0.006f, wallBot, minZ - 0.006f, minX + 0.036f, wallTop, minZ + 0.038f, 0.006f, trimTint.first, trimTint.second, trimTint.third, bodyTile)
                mesh.addChamferedBox(maxX - 0.036f, wallBot, minZ - 0.006f, maxX + 0.006f, wallTop, minZ + 0.038f, 0.006f, trimTint.first, trimTint.second, trimTint.third, bodyTile)
                if (maxZ - minZ > 0.36f && wallTop - wallBot > 0.30f) {
                    mesh.addChamferedBox(minX - 0.008f, wallBot + 0.06f, minZ + 0.08f, minX + 0.008f, wallTop - 0.06f, maxZ - 0.08f, 0.012f, bodyTint.first * 0.94f, bodyTint.second * 0.92f, bodyTint.third * 0.90f, bodyTile)
                    mesh.addChamferedBox(maxX - 0.008f, wallBot + 0.06f, minZ + 0.08f, maxX + 0.008f, wallTop - 0.06f, maxZ - 0.08f, 0.012f, bodyTint.first * 0.94f, bodyTint.second * 0.92f, bodyTint.third * 0.90f, bodyTile)
                }
            }
        }
        // Subtle chamfered interior shelf with dark front bullnose lip
        if (midShelfY != null) {
            mesh.addChamferedBox(
                minX + wallT + 0.003f, midShelfY - 0.02f, minZ + wallT + 0.003f,
                maxX - wallT - 0.003f, midShelfY + 0.02f, maxZ - wallT - 0.003f,
                bevel = 0.005f,
                r = trimTint.first, g = trimTint.second, b = trimTint.third,
                materialId = bodyTile
            )
        }
        // Tiny corner brass brackets on low chests/workbenches to elevate realism
        if (panelMidY > minY + 0.1f && maxY - minY in 0.65f..1.05f) {
            for (cx in listOf(minX, maxX - 0.02f)) {
                for (cz in listOf(minZ, maxZ - 0.02f)) {
                    mesh.addBox(cx - 0.004f, maxY - 0.072f, cz - 0.004f, cx + 0.024f, maxY - 0.044f, cz + 0.024f, TINT_AGED_BRASS.first, TINT_AGED_BRASS.second, TINT_AGED_BRASS.third, TextureAtlasBuilder.TILE_METAL)
                }
            }
        }
        colliders.add(Aabb(minX, minY, minZ, maxX, maxY, maxZ))
    }

    // -------------------------------------------------------------------------
    // 2. Victorian Dining, Study & Patio Chairs
    // -------------------------------------------------------------------------

    /**
     * Detailed Victorian chair centered at (cx, floorY, cz).
     * [backDir] is the side where the backrest stands ("+X", "-X", "+Z", "-Z").
     */
    fun addVictorianChair(
        mesh: MultiMaterialMeshBuilder,
        colliders: MutableList<Aabb>,
        cx: Float,
        floorY: Float,
        cz: Float,
        backDir: String,
        woodMatId: Int = TextureAtlasBuilder.MAT_OAK_FURNITURE,
        frameTint: Triple<Float, Float, Float> = TINT_OAK_WOOD,
        legTint: Triple<Float, Float, Float> = TINT_DARK_WOOD,
        cushionTint: Triple<Float, Float, Float> = TINT_SOFA_CRIMSON,
        withCushion: Boolean = true,
        scale: Float = 1f
    ) {
        val hw = 0.22f * scale
        val hd = 0.22f * scale
        val seatY = floorY + 0.44f * scale
        val seatThick = 0.044f * scale
        val legH = 0.42f * scale
        val backTopY = floorY + 1.00f * scale

        // Seat frame with chamfered rounded bullnose edge + dark under-apron skirt
        mesh.addChamferedBox(
            cx - hw, seatY - seatThick, cz - hd,
            cx + hw, seatY + 0.012f * scale, cz + hd,
            bevel = 0.014f * scale,
            r = frameTint.first, g = frameTint.second, b = frameTint.third,
            materialId = woodMatId, bevelBottom = true
        )
        mesh.addBox(
            cx - hw * 0.86f, seatY - seatThick - 0.036f * scale, cz - hd * 0.86f,
            cx + hw * 0.86f, seatY - seatThick + 0.004f, cz + hd * 0.86f,
            legTint.first, legTint.second, legTint.third, TextureAtlasBuilder.TILE_MAHOGANY
        )

        // Plush upholstered cushion with domed bevel
        if (withCushion) {
            mesh.addChamferedBox(
                cx - hw * 0.84f, seatY + 0.004f, cz - hd * 0.84f,
                cx + hw * 0.84f, seatY + 0.056f * scale, cz + hd * 0.84f,
                bevel = 0.022f * scale,
                r = cushionTint.first, g = cushionTint.second, b = cushionTint.third,
                materialId = TextureAtlasBuilder.TILE_FABRIC_SOFA
            )
            // Subtle brass upholstery nail line along front apron edge
            val frontX = when (backDir) { "+X" -> cx - hw * 0.88f; "-X" -> cx + hw * 0.88f; else -> cx }
            val frontZ = when (backDir) { "+Z" -> cz - hd * 0.88f; "-Z" -> cz + hd * 0.88f; else -> cz }
            if (backDir == "+X" || backDir == "-X") {
                for (i in -2..2) {
                    mesh.addBox(frontX - 0.008f, seatY + 0.010f, cz + i * 0.068f * scale - 0.006f, frontX + 0.008f, seatY + 0.024f, cz + i * 0.068f * scale + 0.006f, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
                }
            } else {
                for (i in -2..2) {
                    mesh.addBox(cx + i * 0.068f * scale - 0.006f, seatY + 0.010f, frontZ - 0.008f, cx + i * 0.068f * scale + 0.006f, seatY + 0.024f, frontZ + 0.008f, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
                }
            }
        }

        // 4 turned Victorian legs + H-frame cross stretchers
        val legOff = 0.165f * scale
        for (fx in listOf(-legOff, legOff)) {
            for (fz in listOf(-legOff, legOff)) {
                addTurnedLeg(mesh, cx + fx, floorY, cz + fz, legH, radius = 0.024f * scale, matId = TextureAtlasBuilder.TILE_MAHOGANY, tint = legTint, brassTip = true, segments = 8)
            }
        }
        val stretcherY = floorY + 0.16f * scale
        mesh.addBox(cx - legOff, stretcherY - 0.012f * scale, cz - legOff - 0.011f * scale, cx + legOff, stretcherY + 0.012f * scale, cz - legOff + 0.011f * scale, legTint.first, legTint.second, legTint.third, TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addBox(cx - legOff, stretcherY - 0.012f * scale, cz + legOff - 0.011f * scale, cx + legOff, stretcherY + 0.012f * scale, cz + legOff + 0.011f * scale, legTint.first, legTint.second, legTint.third, TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addBox(cx - 0.012f * scale, stretcherY - 0.012f * scale, cz - legOff, cx + 0.012f * scale, stretcherY + 0.012f * scale, cz + legOff, legTint.first, legTint.second, legTint.third, TextureAtlasBuilder.TILE_MAHOGANY)

        // Reclined curved stiles, arched carved crest rail, mid rail & 3 vertical spindles
        val isBackAlongX = backDir == "+X" || backDir == "-X"
        val sign = if (backDir == "+X" || backDir == "+Z") 1f else -1f
        val leanDeg = sign * 7.5f
        val stileH = (backTopY - seatY) * 0.52f
        val stileMidY = seatY + (backTopY - seatY) * 0.48f
        val baseBack = sign * 0.172f * scale
        val topBack = sign * 0.214f * scale

        if (isBackAlongX) {
            for (sz in listOf(-0.175f * scale, 0.175f * scale)) {
                mesh.addOrientedBox(cx + (baseBack + topBack) * 0.5f, stileMidY, cz + sz, 0.022f * scale, stileH, 0.022f * scale, rollDeg = -leanDeg, r = legTint.first, g = legTint.second, b = legTint.third, materialId = TextureAtlasBuilder.TILE_MAHOGANY)
                mesh.addRoundedDome(cx + topBack, backTopY, cz + sz, 0.026f * scale, 0.028f * scale, 0.026f * scale, 2, 6, TINT_AGED_BRASS.first, TINT_AGED_BRASS.second, TINT_AGED_BRASS.third, TextureAtlasBuilder.TILE_METAL)
            }
            // Lower stretcher rail & carved arched crest rail
            mesh.addOrientedBox(cx + baseBack * 1.04f, seatY + 0.13f * scale, cz, 0.016f * scale, 0.022f * scale, 0.175f * scale, rollDeg = -leanDeg, r = frameTint.first, g = frameTint.second, b = frameTint.third, materialId = woodMatId)
            mesh.addChamferedBox(
                cx + topBack - 0.022f * scale, backTopY - 0.088f * scale, cz - 0.195f * scale,
                cx + topBack + 0.022f * scale, backTopY + 0.010f * scale, cz + 0.195f * scale,
                bevel = 0.014f * scale,
                r = frameTint.first, g = frameTint.second, b = frameTint.third,
                materialId = woodMatId, bevelBottom = true
            )
            // Raised crest arch crown
            mesh.addChamferedBox(
                cx + topBack - 0.024f * scale, backTopY - 0.008f * scale, cz - 0.115f * scale,
                cx + topBack + 0.024f * scale, backTopY + 0.036f * scale, cz + 0.115f * scale,
                bevel = 0.014f * scale,
                r = legTint.first, g = legTint.second, b = legTint.third,
                materialId = TextureAtlasBuilder.TILE_MAHOGANY
            )
            // 3 vertical contoured balusters/splats
            for (spIdx in -1..1) {
                val sz = spIdx * 0.095f * scale
                val halfW = if (spIdx == 0) 0.036f * scale else 0.014f * scale
                val spMat = if (spIdx == 0 && withCushion) TextureAtlasBuilder.TILE_FABRIC_SOFA else woodMatId
                val spCol = if (spIdx == 0 && withCushion) cushionTint else frameTint
                mesh.addOrientedBox(
                    cx + (baseBack + topBack) * 0.50f, seatY + 0.31f * scale, cz + sz,
                    0.013f * scale, 0.18f * scale, halfW,
                    rollDeg = -leanDeg,
                    r = spCol.first, g = spCol.second, b = spCol.third,
                    materialId = spMat
                )
            }
        } else {
            for (sx in listOf(-0.175f * scale, 0.175f * scale)) {
                mesh.addOrientedBox(cx + sx, stileMidY, cz + (baseBack + topBack) * 0.5f, 0.022f * scale, stileH, 0.022f * scale, pitchDeg = leanDeg, r = legTint.first, g = legTint.second, b = legTint.third, materialId = TextureAtlasBuilder.TILE_MAHOGANY)
                mesh.addRoundedDome(cx + sx, backTopY, cz + topBack, 0.026f * scale, 0.028f * scale, 0.026f * scale, 2, 6, TINT_AGED_BRASS.first, TINT_AGED_BRASS.second, TINT_AGED_BRASS.third, TextureAtlasBuilder.TILE_METAL)
            }
            mesh.addOrientedBox(cx, seatY + 0.13f * scale, cz + baseBack * 1.04f, 0.175f * scale, 0.022f * scale, 0.016f * scale, pitchDeg = leanDeg, r = frameTint.first, g = frameTint.second, b = frameTint.third, materialId = woodMatId)
            mesh.addChamferedBox(
                cx - 0.195f * scale, backTopY - 0.088f * scale, cz + topBack - 0.022f * scale,
                cx + 0.195f * scale, backTopY + 0.010f * scale, cz + topBack + 0.022f * scale,
                bevel = 0.014f * scale,
                r = frameTint.first, g = frameTint.second, b = frameTint.third,
                materialId = woodMatId, bevelBottom = true
            )
            mesh.addChamferedBox(
                cx - 0.115f * scale, backTopY - 0.008f * scale, cz + topBack - 0.024f * scale,
                cx + 0.115f * scale, backTopY + 0.036f * scale, cz + topBack + 0.024f * scale,
                bevel = 0.014f * scale,
                r = legTint.first, g = legTint.second, b = legTint.third,
                materialId = TextureAtlasBuilder.TILE_MAHOGANY
            )
            for (spIdx in -1..1) {
                val sx = spIdx * 0.095f * scale
                val halfW = if (spIdx == 0) 0.036f * scale else 0.014f * scale
                val spMat = if (spIdx == 0 && withCushion) TextureAtlasBuilder.TILE_FABRIC_SOFA else woodMatId
                val spCol = if (spIdx == 0 && withCushion) cushionTint else frameTint
                mesh.addOrientedBox(
                    cx + sx, seatY + 0.31f * scale, cz + (baseBack + topBack) * 0.50f,
                    halfW, 0.18f * scale, 0.013f * scale,
                    pitchDeg = leanDeg,
                    r = spCol.first, g = spCol.second, b = spCol.third,
                    materialId = spMat
                )
            }
        }
        colliders.add(Aabb(cx - 0.23f * scale, floorY, cz - 0.23f * scale, cx + 0.23f * scale, floorY + 0.55f * scale, cz + 0.23f * scale))
    }

    // -------------------------------------------------------------------------
    // 3. Detailed Rectangular Table & Round Pedestal Table
    // -------------------------------------------------------------------------

    fun addDetailedTableWithChairs(
        mesh: MultiMaterialMeshBuilder,
        colliders: MutableList<Aabb>,
        cx: Float, floorY: Float, cz: Float,
        w: Float, d: Float,
        chairsCount: Int,
        withCushion: Boolean = true,
        cushionTint: Triple<Float, Float, Float> = TINT_SOFA_CRIMSON
    ) {
        val topY = floorY + 0.76f
        val hw = w * 0.5f
        val hd = d * 0.5f
        // Beveled overhanging oak tabletop + stepped mahogany under-apron skirt
        mesh.addChamferedBox(
            cx - hw, topY - 0.056f, cz - hd,
            cx + hw, topY, cz + hd,
            bevel = 0.018f,
            r = TINT_OAK_WOOD.first, g = TINT_OAK_WOOD.second, b = TINT_OAK_WOOD.third,
            materialId = TextureAtlasBuilder.MAT_OAK_FURNITURE, bevelBottom = true
        )
        val apronInset = 0.075f
        mesh.addChamferedBox(
            cx - hw + apronInset, topY - 0.132f, cz - hd + apronInset,
            cx + hw - apronInset, topY - 0.052f, cz + hd - apronInset,
            bevel = 0.008f,
            r = TINT_DARK_WOOD.first, g = TINT_DARK_WOOD.second, b = TINT_DARK_WOOD.third,
            materialId = TextureAtlasBuilder.TILE_MAHOGANY
        )
        colliders.add(Aabb(cx - hw, topY - 0.07f, cz - hd, cx + hw, topY, cz + hd))

        // 4 corner carved blocks + smooth lathe-turned Victorian baluster legs with brass tips
        val lx = hw - 0.105f
        val lz = hd - 0.105f
        for (sx in listOf(-1f, 1f)) {
            for (sz in listOf(-1f, 1f)) {
                val px = cx + sx * lx
                val pz = cz + sz * lz
                mesh.addChamferedBox(px - 0.052f, topY - 0.145f, pz - 0.052f, px + 0.052f, topY - 0.052f, pz + 0.052f, 0.008f, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
                addTurnedLeg(mesh, px, floorY, pz, height = 0.625f, radius = 0.046f, matId = TextureAtlasBuilder.TILE_MAHOGANY, tint = TINT_DARK_WOOD, brassTip = true, segments = 10)
            }
        }
        // Subtle lower H-stretcher frame for heavy dining/kitchen tables
        if (w >= 1.25f || d >= 1.8f) {
            val stY = floorY + 0.19f
            mesh.addBox(cx - lx, stY - 0.020f, cz - 0.022f, cx + lx, stY + 0.020f, cz + 0.022f, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
            mesh.addBox(cx - 0.022f, stY - 0.020f, cz - lz, cx + 0.022f, stY + 0.020f, cz + lz, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        }

        if (chairsCount >= 2) {
            for (side in listOf(-1f, 1f)) {
                addVictorianChair(mesh, colliders, cx + side * (hw + 0.36f), floorY, cz, if (side > 0f) "+X" else "-X", cushionTint = cushionTint, withCushion = withCushion)
            }
        }
        if (chairsCount >= 4) {
            for (side in listOf(-1f, 1f)) {
                addVictorianChair(mesh, colliders, cx, floorY, cz + side * (hd + 0.36f), if (side > 0f) "+Z" else "-Z", cushionTint = cushionTint, withCushion = withCushion)
            }
        }
    }

    fun addDetailedRoundTable(
        mesh: MultiMaterialMeshBuilder,
        colliders: MutableList<Aabb>,
        cx: Float, floorY: Float, cz: Float,
        radius: Float
    ) {
        val topY = floorY + 0.78f
        // Multi-stepped chamfered circular tabletop with recessed mahogany apron drum (lathe)
        val topProfile = listOf(
            (radius * 0.74f) to 0f,
            (radius * 0.86f) to 0.01f,
            (radius * 0.86f) to 0.042f,
            (radius * 0.96f) to 0.048f,
            (radius * 1.00f) to 0.068f,
            (radius * 0.99f) to 0.095f,
            (radius * 0.95f) to 0.105f
        )
        mesh.bucket(TextureAtlasBuilder.MAT_OAK_FURNITURE).addLatheProfile(
            cx, topY - 0.105f, cz, topProfile, segments = 20,
            r = TINT_OAK_WOOD.first, g = TINT_OAK_WOOD.second, b = TINT_OAK_WOOD.third,
            capBottom = true, capTop = true
        ) { ring, _ ->
            if (ring <= 2) TINT_DARK_WOOD else TINT_OAK_WOOD
        }

        // Smooth lathe-turned Victorian fluted urn pedestal column
        val colProfile = listOf(
            (radius * 0.24f).coerceAtLeast(0.08f) to 0.06f,
            (radius * 0.20f).coerceAtLeast(0.07f) to 0.14f,
            (radius * 0.12f).coerceAtLeast(0.045f) to 0.22f,
            (radius * 0.21f).coerceAtLeast(0.075f) to 0.36f,
            (radius * 0.17f).coerceAtLeast(0.062f) to 0.44f,
            (radius * 0.11f).coerceAtLeast(0.042f) to 0.56f,
            (radius * 0.18f).coerceAtLeast(0.066f) to 0.64f,
            (radius * 0.22f).coerceAtLeast(0.08f) to 0.685f
        )
        mesh.bucket(TextureAtlasBuilder.TILE_MAHOGANY).addLatheProfile(
            cx, floorY, cz, colProfile, segments = 14,
            r = TINT_WARM_WOOD.first, g = TINT_WARM_WOOD.second, b = TINT_WARM_WOOD.third,
            capBottom = true, capTop = true
        )

        // 4 arched sculpted cabriole feet with brass paw caps radiating from base collar
        val footLen = (radius * 0.48f).coerceAtLeast(0.20f)
        for (i in 0 until 4) {
            val yaw = i * 90f + 45f
            val rad = Math.toRadians(yaw.toDouble()).toFloat()
            val dirX = sin(rad)
            val dirZ = cos(rad)
            mesh.addOrientedBox(
                cx + dirX * footLen * 0.48f, floorY + 0.085f, cz + dirZ * footLen * 0.48f,
                0.036f, 0.034f, footLen * 0.48f,
                yawDeg = yaw, pitchDeg = 18f,
                r = TINT_DARK_WOOD.first, g = TINT_DARK_WOOD.second, b = TINT_DARK_WOOD.third,
                materialId = TextureAtlasBuilder.TILE_MAHOGANY
            )
            mesh.addRoundedDome(
                cx + dirX * footLen * 0.88f, floorY, cz + dirZ * footLen * 0.88f,
                0.042f, 0.042f, 0.042f, 2, 8,
                TINT_AGED_BRASS.first, TINT_AGED_BRASS.second, TINT_AGED_BRASS.third,
                TextureAtlasBuilder.TILE_METAL
            )
        }
        colliders.add(Aabb(cx - radius * 0.88f, floorY, cz - radius * 0.88f, cx + radius * 0.88f, topY + 0.05f, cz + radius * 0.88f))
    }

    // -------------------------------------------------------------------------
    // 4. Chesterfield Tufted Sofas & Armchairs
    // -------------------------------------------------------------------------

    fun addDetailedSofa(
        mesh: MultiMaterialMeshBuilder,
        colliders: MutableList<Aabb>,
        cx: Float, floorY: Float, cz: Float,
        length: Float, depth: Float,
        facing: String,
        tint: Triple<Float, Float, Float>
    ) {
        val isEW = facing == "EAST" || facing == "WEST"
        val sx = if (isEW) depth else length
        val sz = if (isEW) length else depth
        val minX = cx - sx * 0.5f
        val maxX = cx + sx * 0.5f
        val minZ = cz - sz * 0.5f
        val maxZ = cz + sz * 0.5f

        // 4 turned mahogany bun feet with brass caster collars
        for (lx in listOf(minX + 0.11f, maxX - 0.11f)) {
            for (lz in listOf(minZ + 0.11f, maxZ - 0.11f)) {
                addTurnedLeg(mesh, lx, floorY, lz, height = 0.12f, radius = 0.046f, matId = TextureAtlasBuilder.TILE_MAHOGANY, tint = TINT_DARK_WOOD, brassTip = true, segments = 10)
            }
        }
        // Molded carved base plinth frame
        mesh.addChamferedBox(minX, floorY + 0.105f, minZ, maxX, floorY + 0.265f, maxZ, bevel = 0.015f, r = TINT_DARK_WOOD.first, g = TINT_DARK_WOOD.second, b = TINT_DARK_WOOD.third, materialId = TextureAtlasBuilder.TILE_MAHOGANY, bevelBottom = true)
        mesh.addChamferedBox(minX + 0.018f, floorY + 0.256f, minZ + 0.018f, maxX - 0.018f, floorY + 0.40f, maxZ - 0.018f, bevel = 0.018f, r = tint.first, g = tint.second, b = tint.third, materialId = TextureAtlasBuilder.TILE_FABRIC_SOFA)

        val darkTint = Triple(tint.first * 0.78f, tint.second * 0.78f, tint.third * 0.78f)
        val cushions = if (length >= 2.0f) 3 else if (length >= 1.35f) 2 else 1
        val armW = 0.19f
        val backT = 0.24f

        when (facing) {
            "WEST", "EAST" -> {
                val backMinX = if (facing == "WEST") maxX - backT else minX
                val backMaxX = if (facing == "WEST") maxX else minX + backT
                val frontMinX = if (facing == "WEST") minX + 0.04f else minX + backT + 0.005f
                val frontMaxX = if (facing == "WEST") maxX - backT - 0.005f else maxX - 0.04f
                val frontFaceX = if (facing == "WEST") minX + 0.004f else maxX - 0.004f
                val innerBackX = if (facing == "WEST") backMinX else backMaxX

                // Brass tack row along front mahogany rail
                val studCount = ((sz - 0.20f) / 0.18f).toInt().coerceIn(3, 12)
                for (i in 0 until studCount) {
                    val tz = minZ + 0.12f + i * ((sz - 0.24f) / (studCount - 1).coerceAtLeast(1))
                    mesh.addBox(frontFaceX - 0.008f, floorY + 0.20f, tz - 0.008f, frontFaceX + 0.008f, floorY + 0.216f, tz + 0.008f, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
                }

                // Tufted backrest + sculpted rolled crown + button tufts
                mesh.addChamferedBox(backMinX, floorY + 0.39f, minZ + 0.01f, backMaxX, floorY + 0.90f, maxZ - 0.01f, bevel = 0.042f, r = tint.first, g = tint.second, b = tint.third, materialId = TextureAtlasBuilder.TILE_FABRIC_SOFA)
                mesh.addRoundedDome((backMinX + backMaxX) * 0.5f, floorY + 0.87f, cz, backT * 0.50f, 0.095f, sz * 0.49f, 3, 12, tint.first, tint.second, tint.third, TextureAtlasBuilder.TILE_FABRIC_SOFA)
                val tuftRows = listOf(floorY + 0.62f, floorY + 0.77f)
                val tuftCols = (sz / 0.28f).toInt().coerceIn(2, 7)
                for (ry in tuftRows) {
                    for (tc in 0 until tuftCols) {
                        val tz = minZ + 0.22f + tc * ((sz - 0.44f) / (tuftCols - 1).coerceAtLeast(1))
                        val tx = innerBackX + (if (facing == "WEST") -0.014f else 0.014f)
                        mesh.addBox(tx - 0.012f, ry - 0.015f, tz - 0.015f, tx + 0.012f, ry + 0.015f, tz + 0.015f, darkTint.first, darkTint.second, darkTint.third, TextureAtlasBuilder.TILE_FABRIC_SOFA)
                    }
                }

                // Rolled armrests with wood end-boss caps
                val armStartX = if (facing == "WEST") minX else backMaxX + 0.004f
                val armEndX = if (facing == "WEST") backMinX - 0.004f else maxX
                val armMidX = (armStartX + armEndX) * 0.5f
                mesh.addChamferedBox(armStartX, floorY + 0.264f, minZ, armEndX, floorY + 0.62f, minZ + armW, bevel = 0.032f, r = tint.first, g = tint.second, b = tint.third, materialId = TextureAtlasBuilder.TILE_FABRIC_SOFA)
                mesh.addChamferedBox(armStartX, floorY + 0.264f, maxZ - armW, armEndX, floorY + 0.62f, maxZ, bevel = 0.032f, r = tint.first, g = tint.second, b = tint.third, materialId = TextureAtlasBuilder.TILE_FABRIC_SOFA)
                mesh.addRoundedDome(armMidX, floorY + 0.60f, minZ + armW * 0.5f, (armEndX - armStartX) * 0.50f, 0.08f, armW * 0.54f, 3, 10, tint.first, tint.second, tint.third, TextureAtlasBuilder.TILE_FABRIC_SOFA)
                mesh.addRoundedDome(armMidX, floorY + 0.60f, maxZ - armW * 0.5f, (armEndX - armStartX) * 0.50f, 0.08f, armW * 0.54f, 3, 10, tint.first, tint.second, tint.third, TextureAtlasBuilder.TILE_FABRIC_SOFA)
                // Dark mahogany scroll-arm front caps
                val capX0 = minOf(frontFaceX - 0.012f, frontFaceX + 0.012f)
                val capX1 = maxOf(frontFaceX - 0.012f, frontFaceX + 0.012f)
                mesh.addChamferedBox(capX0, floorY + 0.29f, minZ + 0.025f, capX1, floorY + 0.60f, minZ + armW - 0.025f, 0.012f, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
                mesh.addChamferedBox(capX0, floorY + 0.29f, maxZ - armW + 0.025f, capX1, floorY + 0.60f, maxZ - 0.025f, 0.012f, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)

                // Individual plush cushions + angled accent throw pillow
                val usableZ = (sz - armW * 2f) / cushions
                for (cIdx in 0 until cushions) {
                    val cz0 = minZ + armW + cIdx * usableZ + 0.012f
                    val cz1 = cz0 + usableZ - 0.024f
                    mesh.addChamferedBox(frontMinX, floorY + 0.392f, cz0, frontMaxX, floorY + 0.505f, cz1, bevel = 0.042f, r = tint.first, g = tint.second, b = tint.third, materialId = TextureAtlasBuilder.TILE_FABRIC_SOFA, bevelBottom = true)
                }
                val px = if (facing == "WEST") backMinX - 0.14f else backMaxX + 0.14f
                mesh.addOrientedBox(px, floorY + 0.62f, minZ + armW + 0.19f, 0.06f, 0.16f, 0.16f, yawDeg = 22f, rollDeg = if (facing == "WEST") 18f else -18f, r = TINT_PILLOW.first, g = TINT_PILLOW.second, b = TINT_PILLOW.third, materialId = TextureAtlasBuilder.MAT_BED_LINEN)
                if (cushions >= 2) {
                    mesh.addOrientedBox(px, floorY + 0.62f, maxZ - armW - 0.19f, 0.06f, 0.16f, 0.16f, yawDeg = -18f, rollDeg = if (facing == "WEST") 18f else -18f, r = TINT_PILLOW.first * 0.94f, g = TINT_PILLOW.second * 0.90f, b = TINT_PILLOW.third * 0.86f, materialId = TextureAtlasBuilder.MAT_BED_LINEN)
                }
            }
            else -> { // "NORTH" or "SOUTH"
                val backMinZ = if (facing == "NORTH") maxZ - backT else minZ
                val backMaxZ = if (facing == "NORTH") maxZ else minZ + backT
                val frontMinZ = if (facing == "NORTH") minZ + 0.04f else minZ + backT + 0.005f
                val frontMaxZ = if (facing == "NORTH") maxZ - backT - 0.005f else maxZ - 0.04f
                val frontFaceZ = if (facing == "NORTH") minZ + 0.004f else maxZ - 0.004f
                val innerBackZ = if (facing == "NORTH") backMinZ else backMaxZ

                val studCount = ((sx - 0.20f) / 0.18f).toInt().coerceIn(3, 12)
                for (i in 0 until studCount) {
                    val tx = minX + 0.12f + i * ((sx - 0.24f) / (studCount - 1).coerceAtLeast(1))
                    mesh.addBox(tx - 0.008f, floorY + 0.20f, frontFaceZ - 0.008f, tx + 0.008f, floorY + 0.216f, frontFaceZ + 0.008f, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
                }

                mesh.addChamferedBox(minX + 0.01f, floorY + 0.39f, backMinZ, maxX - 0.01f, floorY + 0.90f, backMaxZ, bevel = 0.042f, r = tint.first, g = tint.second, b = tint.third, materialId = TextureAtlasBuilder.TILE_FABRIC_SOFA)
                mesh.addRoundedDome(cx, floorY + 0.87f, (backMinZ + backMaxZ) * 0.5f, sx * 0.49f, 0.095f, backT * 0.50f, 3, 12, tint.first, tint.second, tint.third, TextureAtlasBuilder.TILE_FABRIC_SOFA)
                val tuftRows = listOf(floorY + 0.62f, floorY + 0.77f)
                val tuftCols = (sx / 0.28f).toInt().coerceIn(2, 7)
                for (ry in tuftRows) {
                    for (tc in 0 until tuftCols) {
                        val tx = minX + 0.22f + tc * ((sx - 0.44f) / (tuftCols - 1).coerceAtLeast(1))
                        val tz = innerBackZ + (if (facing == "NORTH") -0.014f else 0.014f)
                        mesh.addBox(tx - 0.015f, ry - 0.015f, tz - 0.012f, tx + 0.015f, ry + 0.015f, tz + 0.012f, darkTint.first, darkTint.second, darkTint.third, TextureAtlasBuilder.TILE_FABRIC_SOFA)
                    }
                }

                val armStartZ = if (facing == "NORTH") minZ else backMaxZ + 0.004f
                val armEndZ = if (facing == "NORTH") backMinZ - 0.004f else maxZ
                val armMidZ = (armStartZ + armEndZ) * 0.5f
                mesh.addChamferedBox(minX, floorY + 0.264f, armStartZ, minX + armW, floorY + 0.62f, armEndZ, bevel = 0.032f, r = tint.first, g = tint.second, b = tint.third, materialId = TextureAtlasBuilder.TILE_FABRIC_SOFA)
                mesh.addChamferedBox(maxX - armW, floorY + 0.264f, armStartZ, maxX, floorY + 0.62f, armEndZ, bevel = 0.032f, r = tint.first, g = tint.second, b = tint.third, materialId = TextureAtlasBuilder.TILE_FABRIC_SOFA)
                mesh.addRoundedDome(minX + armW * 0.5f, floorY + 0.60f, armMidZ, armW * 0.54f, 0.08f, (armEndZ - armStartZ) * 0.50f, 3, 10, tint.first, tint.second, tint.third, TextureAtlasBuilder.TILE_FABRIC_SOFA)
                mesh.addRoundedDome(maxX - armW * 0.5f, floorY + 0.60f, armMidZ, armW * 0.54f, 0.08f, (armEndZ - armStartZ) * 0.50f, 3, 10, tint.first, tint.second, tint.third, TextureAtlasBuilder.TILE_FABRIC_SOFA)
                val capZ0 = minOf(frontFaceZ - 0.012f, frontFaceZ + 0.012f)
                val capZ1 = maxOf(frontFaceZ - 0.012f, frontFaceZ + 0.012f)
                mesh.addChamferedBox(minX + 0.025f, floorY + 0.29f, capZ0, minX + armW - 0.025f, floorY + 0.60f, capZ1, 0.012f, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
                mesh.addChamferedBox(maxX - armW + 0.025f, floorY + 0.29f, capZ0, maxX - 0.025f, floorY + 0.60f, capZ1, 0.012f, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)

                val usableX = (sx - armW * 2f) / cushions
                for (cIdx in 0 until cushions) {
                    val cx0 = minX + armW + cIdx * usableX + 0.012f
                    val cx1 = cx0 + usableX - 0.024f
                    mesh.addChamferedBox(cx0, floorY + 0.392f, frontMinZ, cx1, floorY + 0.505f, frontMaxZ, bevel = 0.042f, r = tint.first, g = tint.second, b = tint.third, materialId = TextureAtlasBuilder.TILE_FABRIC_SOFA, bevelBottom = true)
                }
                val pz = if (facing == "NORTH") backMinZ - 0.14f else backMaxZ + 0.14f
                mesh.addOrientedBox(minX + armW + 0.19f, floorY + 0.62f, pz, 0.16f, 0.16f, 0.06f, yawDeg = -18f, pitchDeg = if (facing == "NORTH") -18f else 18f, r = TINT_PILLOW.first, g = TINT_PILLOW.second, b = TINT_PILLOW.third, materialId = TextureAtlasBuilder.MAT_BED_LINEN)
                if (cushions >= 2) {
                    mesh.addOrientedBox(maxX - armW - 0.19f, floorY + 0.62f, pz, 0.16f, 0.16f, 0.06f, yawDeg = 20f, pitchDeg = if (facing == "NORTH") -18f else 18f, r = TINT_PILLOW.first * 0.94f, g = TINT_PILLOW.second * 0.90f, b = TINT_PILLOW.third * 0.86f, materialId = TextureAtlasBuilder.MAT_BED_LINEN)
                }
            }
        }
        colliders.add(Aabb(minX, floorY, minZ, maxX, floorY + 0.92f, maxZ))
    }

    // -------------------------------------------------------------------------
    // 5. Victorian Double-Door Wardrobes & Armoires (Living Room, Master, Nursery)
    // -------------------------------------------------------------------------

    fun addVictorianWardrobe(
        mesh: MultiMaterialMeshBuilder,
        colliders: MutableList<Aabb>,
        losBlockers: MutableList<Aabb>,
        minX: Float, minY: Float, minZ: Float,
        maxX: Float, maxY: Float, maxZ: Float,
        frontFace: String,
        bodyTint: Triple<Float, Float, Float> = TINT_WARM_WOOD,
        panelTint: Triple<Float, Float, Float> = TINT_DARK_WOOD
    ) {
        val sx = maxX - minX
        val sz = maxZ - minZ
        val midY = (minY + maxY) * 0.5f

        // 4 short carved bracket feet + stepped plinth base
        for (fx in listOf(minX + 0.06f, maxX - 0.06f)) {
            for (fz in listOf(minZ + 0.06f, maxZ - 0.06f)) {
                mesh.addChamferedBox(fx - 0.07f, minY, fz - 0.07f, fx + 0.07f, minY + 0.10f, fz + 0.07f, 0.012f, panelTint.first, panelTint.second, panelTint.third, TextureAtlasBuilder.TILE_MAHOGANY)
            }
        }
        mesh.addChamferedBox(minX - 0.02f, minY + 0.06f, minZ - 0.02f, maxX + 0.02f, minY + 0.17f, maxZ + 0.02f, 0.012f, panelTint.first, panelTint.second, panelTint.third, TextureAtlasBuilder.TILE_MAHOGANY)

        // Main paneled carcass
        val bodyBot = minY + 0.16f
        val bodyTop = maxY - 0.16f
        mesh.addChamferedBox(minX, bodyBot, minZ, maxX, bodyTop, maxZ, 0.014f, bodyTint.first, bodyTint.second, bodyTint.third, TextureAtlasBuilder.TILE_MAHOGANY)

        // Deep multi-tiered crown cornice + carved arched center pediment crest
        mesh.addChamferedBox(minX - 0.032f, bodyTop - 0.01f, minZ - 0.032f, maxX + 0.032f, bodyTop + 0.06f, maxZ + 0.032f, 0.012f, panelTint.first, panelTint.second, panelTint.third, TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addChamferedBox(minX - 0.056f, bodyTop + 0.05f, minZ - 0.056f, maxX + 0.056f, maxY + 0.04f, maxZ + 0.056f, 0.016f, panelTint.first, panelTint.second, panelTint.third, TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addChamferedBox(minX + sx * 0.24f, maxY + 0.02f, minZ + sz * 0.24f, maxX - sx * 0.24f, maxY + 0.11f, maxZ - sz * 0.24f, 0.022f, panelTint.first, panelTint.second, panelTint.third, TextureAtlasBuilder.TILE_MAHOGANY)

        // Front double raised-panel doors, fluted corner pilasters, brass pulls, hinges & keyhole
        val doorBot = bodyBot + 0.04f
        val doorTop = bodyTop - 0.04f
        val doorH = doorTop - doorBot
        when (frontFace) {
            "EAST", "WEST" -> {
                val outX = if (frontFace == "EAST") 1f else -1f
                val fx = if (frontFace == "EAST") maxX else minX
                val midZ = (minZ + maxZ) * 0.5f
                val halfSpan = sz * 0.5f - 0.055f

                // Fluted corner pilasters
                for (pz in listOf(minZ + 0.03f, maxZ - 0.03f)) {
                    mesh.addChamferedBox(minOf(fx, fx + outX * 0.024f), bodyBot, pz - 0.038f, maxOf(fx, fx + outX * 0.024f), bodyTop, pz + 0.038f, 0.006f, panelTint.first, panelTint.second, panelTint.third, TextureAtlasBuilder.TILE_MAHOGANY)
                }
                // Raised double door leaves with 2 stacked recessed bevel panels each
                for (side in listOf(-1f, 1f)) {
                    val dz0 = if (side < 0f) minZ + 0.075f else midZ + 0.012f
                    val dz1 = if (side < 0f) midZ - 0.012f else maxZ - 0.075f
                    val dx0 = minOf(fx, fx + outX * 0.026f)
                    val dx1 = maxOf(fx, fx + outX * 0.026f)
                    mesh.addChamferedBox(dx0, doorBot, dz0, dx1, doorTop, dz1, 0.008f, bodyTint.first * 1.04f, bodyTint.second * 1.02f, bodyTint.third, TextureAtlasBuilder.MAT_OAK_FURNITURE)
                    val pz0 = dz0 + 0.06f
                    val pz1 = dz1 - 0.06f
                    val px0 = minOf(fx + outX * 0.020f, fx + outX * 0.040f)
                    val px1 = maxOf(fx + outX * 0.020f, fx + outX * 0.040f)
                    // Lower panel
                    mesh.addChamferedBox(px0, doorBot + 0.08f, pz0, px1, doorBot + doorH * 0.38f, pz1, 0.012f, panelTint.first, panelTint.second, panelTint.third, TextureAtlasBuilder.TILE_MAHOGANY)
                    // Upper tall arched panel
                    mesh.addChamferedBox(px0, doorBot + doorH * 0.44f, pz0, px1, doorTop - 0.09f, pz1, 0.014f, panelTint.first, panelTint.second, panelTint.third, TextureAtlasBuilder.TILE_MAHOGANY)
                    // Brass vertical pull near center seam
                    val handleZ = midZ + side * 0.068f
                    addBrassHandleVertical(mesh, fx + outX * 0.026f, midY, handleZ, outX, handleH = 0.16f)
                    // Barrel hinges on outer edge
                    val hingeZ = if (side < 0f) dz0 + 0.01f else dz1 - 0.01f
                    for (hy in listOf(doorBot + 0.28f, doorTop - 0.28f)) {
                        mesh.addCylinder(fx + outX * 0.028f, hy - 0.04f, hingeZ, 0.012f, 0.08f, 6, TINT_AGED_BRASS.first, TINT_AGED_BRASS.second, TINT_AGED_BRASS.third, TextureAtlasBuilder.TILE_METAL)
                    }
                }
                addKeyhole(mesh, fx + outX * 0.026f, midY - 0.14f, midZ + 0.068f, outX)
                // Raised molding panels on N/S exterior sides
                if (halfSpan > 0.20f) {
                    mesh.addChamferedBox(minX + 0.12f, bodyBot + 0.14f, minZ - 0.010f, maxX - 0.12f, bodyTop - 0.14f, minZ + 0.010f, 0.012f, panelTint.first, panelTint.second, panelTint.third, TextureAtlasBuilder.TILE_MAHOGANY)
                    mesh.addChamferedBox(minX + 0.12f, bodyBot + 0.14f, maxZ - 0.010f, maxX - 0.12f, bodyTop - 0.14f, maxZ + 0.010f, 0.012f, panelTint.first, panelTint.second, panelTint.third, TextureAtlasBuilder.TILE_MAHOGANY)
                }
            }
            else -> { // "SOUTH" or "NORTH"
                val outZ = if (frontFace == "SOUTH") 1f else -1f
                val fz = if (frontFace == "SOUTH") maxZ else minZ
                val midX = (minX + maxX) * 0.5f

                for (px in listOf(minX + 0.03f, maxX - 0.03f)) {
                    mesh.addChamferedBox(px - 0.038f, bodyBot, minOf(fz, fz + outZ * 0.024f), px + 0.038f, bodyTop, maxOf(fz, fz + outZ * 0.024f), 0.006f, panelTint.first, panelTint.second, panelTint.third, TextureAtlasBuilder.TILE_MAHOGANY)
                }
                for (side in listOf(-1f, 1f)) {
                    val dx0 = if (side < 0f) minX + 0.075f else midX + 0.012f
                    val dx1 = if (side < 0f) midX - 0.012f else maxX - 0.075f
                    val dz0 = minOf(fz, fz + outZ * 0.026f)
                    val dz1 = maxOf(fz, fz + outZ * 0.026f)
                    mesh.addChamferedBox(dx0, doorBot, dz0, dx1, doorTop, dz1, 0.008f, bodyTint.first * 1.04f, bodyTint.second * 1.02f, bodyTint.third, TextureAtlasBuilder.MAT_OAK_FURNITURE)
                    val px0 = dx0 + 0.06f
                    val px1 = dx1 - 0.06f
                    val pz0 = minOf(fz + outZ * 0.020f, fz + outZ * 0.040f)
                    val pz1 = maxOf(fz + outZ * 0.020f, fz + outZ * 0.040f)
                    mesh.addChamferedBox(px0, doorBot + 0.08f, pz0, px1, doorBot + doorH * 0.38f, pz1, 0.012f, panelTint.first, panelTint.second, panelTint.third, TextureAtlasBuilder.TILE_MAHOGANY)
                    mesh.addChamferedBox(px0, doorBot + doorH * 0.44f, pz0, px1, doorTop - 0.09f, pz1, 0.014f, panelTint.first, panelTint.second, panelTint.third, TextureAtlasBuilder.TILE_MAHOGANY)
                    addBrassHandleHorizontalZ(mesh, midX + side * 0.068f, midY, fz + outZ * 0.026f, outZ, handleW = 0.04f)
                }
            }
        }
        val box = Aabb(minX, minY, minZ, maxX, maxY, maxZ)
        colliders.add(box)
        losBlockers.add(box)
    }

    // -------------------------------------------------------------------------
    // 6. Industrial Louvered Steel Cellar Locker (Basement Hide Spot)
    // -------------------------------------------------------------------------

    fun addCellarLocker(
        mesh: MultiMaterialMeshBuilder,
        colliders: MutableList<Aabb>,
        losBlockers: MutableList<Aabb>,
        minX: Float, minY: Float, minZ: Float,
        maxX: Float, maxY: Float, maxZ: Float
    ) {
        val steelR = 0.46f; val steelG = 0.50f; val steelB = 0.54f
        val trimR = 0.30f; val trimG = 0.34f; val trimB = 0.38f
        val midZ = (minZ + maxZ) * 0.5f

        // Heavy steel base corner feet
        for (fx in listOf(minX + 0.05f, maxX - 0.05f)) {
            for (fz in listOf(minZ + 0.05f, maxZ - 0.05f)) {
                mesh.addBox(fx - 0.04f, minY, fz - 0.04f, fx + 0.04f, minY + 0.12f, fz + 0.04f, TINT_IRON.first, TINT_IRON.second, TINT_IRON.third, TextureAtlasBuilder.TILE_METAL)
            }
        }
        // Main beveled sheet-steel cabinet shell
        mesh.addChamferedBox(minX, minY + 0.10f, minZ, maxX, maxY - 0.10f, maxZ, 0.018f, steelR, steelG, steelB, TextureAtlasBuilder.TILE_METAL)
        // Sloped dust-cap top hood
        mesh.addChamferedBox(minX - 0.01f, maxY - 0.11f, minZ - 0.01f, maxX + 0.01f, maxY + 0.02f, maxZ + 0.01f, 0.016f, trimR, trimG, trimB, TextureAtlasBuilder.TILE_METAL)

        // Two steel locker doors facing East with stamped louvers, handle cups, number tags & hinges
        for (side in listOf(-1f, 1f)) {
            val dz0 = if (side < 0f) minZ + 0.05f else midZ + 0.015f
            val dz1 = if (side < 0f) midZ - 0.015f else maxZ - 0.05f
            val dcZ = (dz0 + dz1) * 0.5f
            mesh.addChamferedBox(maxX - 0.008f, minY + 0.14f, dz0, maxX + 0.024f, maxY - 0.14f, dz1, 0.008f, steelR * 1.06f, steelG * 1.06f, steelB * 1.06f, TextureAtlasBuilder.TILE_METAL)
            // Upper & lower horizontal ventilation louver slats
            for (ly in listOf(maxY - 0.34f, maxY - 0.41f, maxY - 0.48f, minY + 0.30f, minY + 0.37f, minY + 0.44f)) {
                mesh.addBox(maxX + 0.020f, ly - 0.012f, dz0 + 0.10f, maxX + 0.036f, ly + 0.012f, dz1 - 0.10f, TINT_DARK_IRON.first, TINT_DARK_IRON.second, TINT_DARK_IRON.third, TextureAtlasBuilder.TILE_METAL)
            }
            // Brass number badge near top
            mesh.addBox(maxX + 0.022f, maxY - 0.27f, dcZ - 0.06f, maxX + 0.032f, maxY - 0.22f, dcZ + 0.06f, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
            // Recessed chrome lift-latch handle near center seam
            val handleZ = midZ + side * 0.085f
            mesh.addChamferedBox(maxX + 0.020f, (minY + maxY) * 0.5f - 0.10f, handleZ - 0.032f, maxX + 0.044f, (minY + maxY) * 0.5f + 0.10f, handleZ + 0.032f, 0.006f, TINT_CHROME.first, TINT_CHROME.second, TINT_CHROME.third, TextureAtlasBuilder.TILE_METAL)
            // Hinge barrels
            val hingeZ = if (side < 0f) dz0 + 0.01f else dz1 - 0.01f
            for (hy in listOf(minY + 0.38f, (minY + maxY) * 0.5f, maxY - 0.38f)) {
                mesh.addCylinder(maxX + 0.026f, hy - 0.045f, hingeZ, 0.013f, 0.09f, 6, TINT_IRON.first, TINT_IRON.second, TINT_IRON.third, TextureAtlasBuilder.TILE_METAL)
            }
        }
        val box = Aabb(minX, minY, minZ, maxX, maxY, maxZ)
        colliders.add(box)
        losBlockers.add(box)
    }

    // -------------------------------------------------------------------------
    // 7. Curved-Stave Oak Barrel & Diagonal-Braced Timber Shipping Crate
    // -------------------------------------------------------------------------

    fun addOakBarrel(
        mesh: MultiMaterialMeshBuilder,
        colliders: MutableList<Aabb>?,
        cx: Float, bottomY: Float, cz: Float,
        endRadius: Float = 0.32f,
        midRadius: Float = 0.40f,
        height: Float = 0.98f,
        segments: Int = 14
    ) {
        val profile = listOf(
            endRadius to 0f,
            (endRadius * 0.95f + midRadius * 0.05f) to height * 0.12f,
            (endRadius * 0.45f + midRadius * 0.55f) to height * 0.28f,
            midRadius to height * 0.50f,
            (endRadius * 0.45f + midRadius * 0.55f) to height * 0.72f,
            (endRadius * 0.95f + midRadius * 0.05f) to height * 0.88f,
            endRadius to height,
            (endRadius * 0.90f) to height,
            (endRadius * 0.90f) to (height - 0.042f)
        )
        mesh.bucket(TextureAtlasBuilder.MAT_OAK_FURNITURE).addLatheProfile(
            cx = cx, bottomY = bottomY, cz = cz,
            profile = profile, segments = segments,
            r = 0.68f, g = 0.46f, b = 0.29f,
            capBottom = true, capTop = true
        ) { ring, _ ->
            when {
                ring >= 7 -> Triple(0.46f, 0.31f, 0.20f)
                ring == 0 || ring == 6 -> Triple(0.56f, 0.38f, 0.24f)
                else -> Triple(0.72f, 0.49f, 0.31f)
            }
        }
        // 4 riveted forged-iron barrel hoops hugging the curved belly
        val hoopSpecs = listOf(
            0.09f to (endRadius * 0.96f + midRadius * 0.04f + 0.008f),
            0.29f to (endRadius * 0.42f + midRadius * 0.58f + 0.008f),
            0.71f to (endRadius * 0.42f + midRadius * 0.58f + 0.008f),
            0.91f to (endRadius * 0.96f + midRadius * 0.04f + 0.008f)
        )
        for ((yf, rHoop) in hoopSpecs) {
            mesh.bucket(TextureAtlasBuilder.TILE_METAL).addLatheProfile(
                cx, bottomY + height * yf - 0.024f, cz,
                listOf(rHoop to 0f, (rHoop + 0.005f) to 0.024f, rHoop to 0.048f),
                segments = segments,
                r = TINT_IRON.first, g = TINT_IRON.second, b = TINT_IRON.third,
                capBottom = false, capTop = false
            )
        }
        // Raised cork bung plug on top barrel head
        mesh.addCylinder(cx + endRadius * 0.36f, bottomY + height - 0.042f, cz, 0.026f, 0.032f, 8, 0.52f, 0.36f, 0.22f, TextureAtlasBuilder.TILE_MAHOGANY)

        if (colliders != null) {
            colliders.add(Aabb(cx - midRadius, bottomY, cz - midRadius, cx + midRadius, bottomY + height, cz + midRadius))
        }
    }

    fun addBracedCrate(
        mesh: MultiMaterialMeshBuilder,
        colliders: MutableList<Aabb>?,
        minX: Float, minY: Float, minZ: Float,
        maxX: Float, maxY: Float, maxZ: Float,
        tint: Triple<Float, Float, Float> = TINT_OAK_WOOD,
        battenTint: Triple<Float, Float, Float> = TINT_DARK_WOOD
    ) {
        val sx = maxX - minX
        val sy = maxY - minY
        val sz = maxZ - minZ
        val cx = (minX + maxX) * 0.5f
        val cy = (minY + maxY) * 0.5f
        val cz = (minZ + maxZ) * 0.5f
        val batten = minOf(0.065f, minOf(sx, sy, sz) * 0.14f)
        val proud = 0.018f

        // Recessed inner timber plank core
        mesh.addChamferedBox(minX + proud, minY + proud, minZ + proud, maxX - proud, maxY - proud, maxZ - proud, 0.008f, tint.first, tint.second, tint.third, TextureAtlasBuilder.MAT_OAK_FURNITURE)
        // 4 vertical corner posts
        for (px in listOf(minX, maxX - batten)) {
            for (pz in listOf(minZ, maxZ - batten)) {
                mesh.addChamferedBox(px, minY, pz, px + batten, maxY, pz + batten, 0.006f, battenTint.first, battenTint.second, battenTint.third, TextureAtlasBuilder.TILE_MAHOGANY)
            }
        }
        // Top & bottom horizontal perimeter rim battens
        for (ry in listOf(minY, maxY - batten)) {
            mesh.addChamferedBox(minX, ry, minZ, maxX, ry + batten, minZ + batten, 0.005f, battenTint.first, battenTint.second, battenTint.third, TextureAtlasBuilder.TILE_MAHOGANY)
            mesh.addChamferedBox(minX, ry, maxZ - batten, maxX, ry + batten, maxZ, 0.005f, battenTint.first, battenTint.second, battenTint.third, TextureAtlasBuilder.TILE_MAHOGANY)
            mesh.addChamferedBox(minX, ry, minZ + batten, minX + batten, ry + batten, maxZ - batten, 0.005f, battenTint.first, battenTint.second, battenTint.third, TextureAtlasBuilder.TILE_MAHOGANY)
            mesh.addChamferedBox(maxX - batten, ry, minZ + batten, maxX, ry + batten, maxZ - batten, 0.005f, battenTint.first, battenTint.second, battenTint.third, TextureAtlasBuilder.TILE_MAHOGANY)
        }
        // Diagonal timber cross-braces on all 4 sides
        val diagLenX = sqrt((sx - batten * 1.4f) * (sx - batten * 1.4f) + (sy - batten * 1.4f) * (sy - batten * 1.4f)) * 0.46f
        val diagAngleX = Math.toDegrees(kotlin.math.atan2((sy - batten * 1.4f).toDouble(), (sx - batten * 1.4f).toDouble())).toFloat()
        mesh.addOrientedBox(cx, cy, minZ + proud * 0.7f, diagLenX, batten * 0.46f, proud * 0.7f, rollDeg = diagAngleX, r = battenTint.first, g = battenTint.second, b = battenTint.third, materialId = TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addOrientedBox(cx, cy, maxZ - proud * 0.7f, diagLenX, batten * 0.46f, proud * 0.7f, rollDeg = -diagAngleX, r = battenTint.first, g = battenTint.second, b = battenTint.third, materialId = TextureAtlasBuilder.TILE_MAHOGANY)

        val diagLenZ = sqrt((sz - batten * 1.4f) * (sz - batten * 1.4f) + (sy - batten * 1.4f) * (sy - batten * 1.4f)) * 0.46f
        val diagAngleZ = Math.toDegrees(kotlin.math.atan2((sy - batten * 1.4f).toDouble(), (sz - batten * 1.4f).toDouble())).toFloat()
        mesh.addOrientedBox(minX + proud * 0.7f, cy, cz, proud * 0.7f, batten * 0.46f, diagLenZ, pitchDeg = diagAngleZ, r = battenTint.first, g = battenTint.second, b = battenTint.third, materialId = TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addOrientedBox(maxX - proud * 0.7f, cy, cz, proud * 0.7f, batten * 0.46f, diagLenZ, pitchDeg = -diagAngleZ, r = battenTint.first, g = battenTint.second, b = battenTint.third, materialId = TextureAtlasBuilder.TILE_MAHOGANY)

        // Iron corner strap plates
        for (px in listOf(minX - 0.004f, maxX - 0.046f)) {
            for (pz in listOf(minZ - 0.004f, maxZ - 0.046f)) {
                mesh.addBox(px, maxY - 0.04f, pz, px + 0.05f, maxY + 0.005f, pz + 0.05f, TINT_IRON.first, TINT_IRON.second, TINT_IRON.third, TextureAtlasBuilder.TILE_METAL)
            }
        }
        if (colliders != null) {
            colliders.add(Aabb(minX, minY, minZ, maxX, maxY, maxZ))
        }
    }

    // -------------------------------------------------------------------------
    // 8. Backyard Slatted Cast-Iron & Oak Garden Bench
    // -------------------------------------------------------------------------

    fun addGardenBench(
        mesh: MultiMaterialMeshBuilder,
        colliders: MutableList<Aabb>,
        minX: Float, floorY: Float, minZ: Float,
        maxX: Float, maxZ: Float
    ) {
        val sx = maxX - minX
        val sz = maxZ - minZ
        val seatY = floorY + 0.44f
        val backTopY = floorY + 0.96f
        val cz = (minZ + maxZ) * 0.5f

        // 3 ornate cast-iron legs/arm frames (left, center support, right)
        for ((idx, fx) in listOf(minX + 0.12f, (minX + maxX) * 0.5f, maxX - 0.12f).withIndex()) {
            val isEnd = idx != 1
            // Front & back curved iron legs
            mesh.addOrientedBox(fx, floorY + 0.22f, maxZ - 0.12f, 0.022f, 0.23f, 0.032f, pitchDeg = -8f, r = TINT_IRON.first, g = TINT_IRON.second, b = TINT_IRON.third, materialId = TextureAtlasBuilder.TILE_METAL)
            mesh.addOrientedBox(fx, floorY + 0.46f, minZ + 0.10f, 0.022f, 0.48f, 0.032f, pitchDeg = 12f, r = TINT_IRON.first, g = TINT_IRON.second, b = TINT_IRON.third, materialId = TextureAtlasBuilder.TILE_METAL)
            // Curved seat support bar & foot pads
            mesh.addChamferedBox(fx - 0.024f, seatY - 0.046f, minZ + 0.08f, fx + 0.024f, seatY - 0.008f, maxZ - 0.06f, 0.008f, TINT_IRON.first, TINT_IRON.second, TINT_IRON.third, TextureAtlasBuilder.TILE_METAL)
            mesh.addRoundedDome(fx, floorY, maxZ - 0.14f, 0.036f, 0.024f, 0.042f, 2, 6, TINT_IRON.first, TINT_IRON.second, TINT_IRON.third, TextureAtlasBuilder.TILE_METAL)
            mesh.addRoundedDome(fx, floorY, minZ + 0.04f, 0.036f, 0.024f, 0.042f, 2, 6, TINT_IRON.first, TINT_IRON.second, TINT_IRON.third, TextureAtlasBuilder.TILE_METAL)

            if (isEnd) {
                // Cast-iron vertical front armrest post + curved scrolled iron armrest rail
                mesh.addCylinder(fx, seatY - 0.02f, maxZ - 0.14f, 0.022f, 0.24f, 8, TINT_IRON.first, TINT_IRON.second, TINT_IRON.third, TextureAtlasBuilder.TILE_METAL)
                mesh.addChamferedBox(fx - 0.032f, seatY + 0.21f, minZ + 0.12f, fx + 0.032f, seatY + 0.255f, maxZ - 0.10f, 0.012f, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY, bevelBottom = true)
            }
        }
        // Horizontal lower iron tie bar
        mesh.addBox(minX + 0.12f, floorY + 0.22f, cz - 0.015f, maxX - 0.12f, floorY + 0.25f, cz + 0.015f, TINT_IRON.first, TINT_IRON.second, TINT_IRON.third, TextureAtlasBuilder.TILE_METAL)

        // 5 individually beveled rounded oak seat slats with crisp shadow gaps
        val seatSlats = 5
        val slatZoneZ = sz - 0.18f
        val slatStep = slatZoneZ / seatSlats
        for (i in 0 until seatSlats) {
            val z0 = minZ + 0.12f + i * slatStep + 0.008f
            val z1 = z0 + slatStep - 0.022f
            mesh.addChamferedBox(minX, seatY - 0.008f, z0, maxX, seatY + 0.026f, z1, 0.008f, TINT_OAK_WOOD.first, TINT_OAK_WOOD.second, TINT_OAK_WOOD.third, TextureAtlasBuilder.MAT_OAK_FURNITURE, bevelBottom = true)
        }

        // 4 gently reclined oak backrest slats
        val backSlats = 4
        for (i in 0 until backSlats) {
            val t = i.toFloat() / (backSlats - 1)
            val sy = seatY + 0.14f + t * 0.34f
            val szPos = minZ + 0.13f - t * 0.08f
            mesh.addOrientedBox((minX + maxX) * 0.5f, sy, szPos, sx * 0.5f, 0.036f, 0.016f, pitchDeg = 12f, r = TINT_OAK_WOOD.first, g = TINT_OAK_WOOD.second, b = TINT_OAK_WOOD.third, materialId = TextureAtlasBuilder.MAT_OAK_FURNITURE)
        }
        colliders.add(Aabb(minX, floorY, minZ, maxX, backTopY, maxZ))
    }

    // -------------------------------------------------------------------------
    // 9. Wishing Well Windlass Drum, Rope Coil & Forged Crank Handle
    // -------------------------------------------------------------------------

    fun addWishingWellWindlass(
        mesh: MultiMaterialMeshBuilder,
        cx: Float,
        axleY: Float,
        cz: Float
    ) {
        // Horizontal wooden windlass axle spanning between the two posts (x = 4.82..6.18)
        mesh.addOrientedBox(cx, axleY, cz, 0.68f, 0.032f, 0.032f, r = TINT_IRON.first, g = TINT_IRON.second, b = TINT_IRON.third, materialId = TextureAtlasBuilder.TILE_METAL)
        // Heavy chamfered wooden windlass drum + flange rings
        mesh.addOrientedBox(cx, axleY, cz, 0.42f, 0.086f, 0.086f, r = TINT_DARK_WOOD.first, g = TINT_DARK_WOOD.second, b = TINT_DARK_WOOD.third, materialId = TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addOrientedBox(cx - 0.41f, axleY, cz, 0.025f, 0.125f, 0.125f, r = TINT_IRON.first, g = TINT_IRON.second, b = TINT_IRON.third, materialId = TextureAtlasBuilder.TILE_METAL)
        mesh.addOrientedBox(cx + 0.41f, axleY, cz, 0.025f, 0.125f, 0.125f, r = TINT_IRON.first, g = TINT_IRON.second, b = TINT_IRON.third, materialId = TextureAtlasBuilder.TILE_METAL)
        // Wrapped hemp rope coils around center of drum
        for (i in -3..3) {
            mesh.addOrientedBox(cx + i * 0.056f, axleY, cz, 0.024f, 0.098f, 0.098f, r = 0.72f, g = 0.62f, b = 0.42f, materialId = TextureAtlasBuilder.TILE_FABRIC_SOFA)
        }
        // Forged iron crank arm + wooden spinning grip on East post exterior (x = 6.32+)
        mesh.addBox(6.32f, axleY - 0.025f, cz - 0.025f, 6.42f, axleY + 0.025f, cz + 0.025f, TINT_IRON.first, TINT_IRON.second, TINT_IRON.third, TextureAtlasBuilder.TILE_METAL)
        mesh.addOrientedBox(6.41f, axleY + 0.14f, cz, 0.018f, 0.16f, 0.022f, r = TINT_IRON.first, g = TINT_IRON.second, b = TINT_IRON.third, materialId = TextureAtlasBuilder.TILE_METAL)
        mesh.addOrientedBox(6.50f, axleY + 0.28f, cz, 0.09f, 0.026f, 0.026f, r = TINT_OAK_WOOD.first, g = TINT_OAK_WOOD.second, b = TINT_OAK_WOOD.third, materialId = TextureAtlasBuilder.MAT_OAK_FURNITURE)
    }

    // -------------------------------------------------------------------------
    // 10. Layered Realistic Victorian Four-Poster Bed (Master & Guest)
    // -------------------------------------------------------------------------

    fun addCarvedBed(
        mesh: MultiMaterialMeshBuilder,
        colliders: MutableList<Aabb>,
        headMinX: Float, headMaxX: Float,
        footMinX: Float, footMaxX: Float,
        minZ: Float, maxZ: Float,
        floorY: Float,
        headOnWest: Boolean,
        duvetTint: Triple<Float, Float, Float>,
        panelTint: Triple<Float, Float, Float> = TINT_WARM_WOOD
    ) {
        val bedMinX = minOf(headMinX, footMinX)
        val bedMaxX = maxOf(headMinX, footMaxX)
        val midZ = (minZ + maxZ) * 0.5f

        // Molded side rail apron preserving exact 0.42m open crawl gap under bed!
        mesh.addChamferedBox(
            if (headOnWest) headMaxX - 0.002f else footMaxX - 0.002f, floorY + 0.42f, minZ + 0.04f,
            if (headOnWest) footMinX + 0.002f else headMinX + 0.002f, floorY + 0.555f, maxZ - 0.04f,
            bevel = 0.014f, r = TINT_DARK_WOOD.first, g = TINT_DARK_WOOD.second, b = TINT_DARK_WOOD.third,
            materialId = TextureAtlasBuilder.TILE_MAHOGANY
        )
        // Carved paneled headboard + arched crest pediment + turned headboard posts with brass finials
        val headMidX = (headMinX + headMaxX) * 0.5f
        val headFrontX = if (headOnWest) headMaxX else headMinX
        val outSign = if (headOnWest) 1f else -1f
        mesh.addChamferedBox(headMinX, floorY + 0.002f, minZ, headMaxX, floorY + 1.28f, maxZ, 0.018f, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        // Twin raised recessed panels on headboard front face
        val pX0 = minOf(headFrontX - outSign * 0.01f, headFrontX + outSign * 0.032f)
        val pX1 = maxOf(headFrontX - outSign * 0.01f, headFrontX + outSign * 0.032f)
        mesh.addChamferedBox(pX0, floorY + 0.66f, minZ + 0.18f, pX1, floorY + 1.18f, midZ - 0.08f, 0.016f, panelTint.first, panelTint.second, panelTint.third, TextureAtlasBuilder.MAT_OAK_FURNITURE)
        mesh.addChamferedBox(pX0, floorY + 0.66f, midZ + 0.08f, pX1, floorY + 1.18f, maxZ - 0.18f, 0.016f, panelTint.first, panelTint.second, panelTint.third, TextureAtlasBuilder.MAT_OAK_FURNITURE)
        // Stepped headboard crown + central arched pediment crest
        mesh.addChamferedBox(headMinX - 0.03f, floorY + 1.27f, minZ - 0.04f, headMaxX + 0.03f, floorY + 1.39f, maxZ + 0.04f, 0.024f, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addChamferedBox(headMinX - 0.02f, floorY + 1.37f, midZ - 0.42f, headMaxX + 0.02f, floorY + 1.49f, midZ + 0.42f, 0.032f, panelTint.first, panelTint.second, panelTint.third, TextureAtlasBuilder.TILE_MAHOGANY)
        // Turned brass finials on headboard corners
        for (bz in listOf(minZ + 0.10f, maxZ - 0.10f)) {
            mesh.bucket(TextureAtlasBuilder.TILE_METAL).addLatheProfile(
                headMidX, floorY + 1.38f, bz,
                listOf(0.056f to 0f, 0.035f to 0.04f, 0.068f to 0.10f, 0.042f to 0.15f, 0.012f to 0.21f),
                segments = 10, r = TINT_BRASS.first, g = TINT_BRASS.second, b = TINT_BRASS.third,
                capBottom = true, capTop = true
            )
        }

        // Low paneled footboard + smooth lathe-turned front corner posts with brass urn finials
        val footMidX = (footMinX + footMaxX) * 0.5f
        mesh.addChamferedBox(footMinX, floorY + 0.44f, minZ + 0.10f, footMaxX, floorY + 0.76f, maxZ - 0.10f, 0.016f, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        for (bz in listOf(minZ + 0.10f, maxZ - 0.10f)) {
            addTurnedLeg(mesh, footMidX, floorY, bz, height = 0.88f, radius = 0.062f, matId = TextureAtlasBuilder.TILE_MAHOGANY, tint = TINT_DARK_WOOD, brassTip = true, segments = 12)
            mesh.bucket(TextureAtlasBuilder.TILE_METAL).addLatheProfile(
                footMidX, floorY + 0.875f, bz,
                listOf(0.050f to 0f, 0.032f to 0.03f, 0.062f to 0.085f, 0.034f to 0.13f, 0.010f to 0.17f),
                segments = 10, r = TINT_BRASS.first, g = TINT_BRASS.second, b = TINT_BRASS.third,
                capBottom = true, capTop = true
            )
        }
        colliders.add(Aabb(footMinX - 0.04f, floorY, minZ, footMaxX + 0.04f, floorY + 0.92f, minZ + 0.20f))
        colliders.add(Aabb(footMinX - 0.04f, floorY, maxZ - 0.20f, footMaxX + 0.04f, floorY + 0.92f, maxZ))

        // Plump layered mattress, folded duvet with rolled turn-down collar & fluffy twin pillows
        val matMinX = if (headOnWest) headMaxX + 0.01f else footMaxX + 0.01f
        val matMaxX = if (headOnWest) footMinX - 0.01f else headMinX - 0.01f
        mesh.addChamferedBox(matMinX, floorY + 0.546f, minZ + 0.10f, matMaxX, floorY + 0.795f, maxZ - 0.10f, bevel = 0.052f, r = TINT_BED_LINEN.first, g = TINT_BED_LINEN.second, b = TINT_BED_LINEN.third, materialId = TextureAtlasBuilder.MAT_BED_LINEN, bevelBottom = true)

        val dMinX = if (headOnWest) matMinX + 0.56f else matMinX - 0.02f
        val dMaxX = if (headOnWest) matMaxX + 0.02f else matMaxX - 0.56f
        mesh.addChamferedBox(dMinX, floorY + 0.745f, minZ + 0.06f, dMaxX, floorY + 0.89f, maxZ - 0.06f, bevel = 0.048f, r = duvetTint.first, g = duvetTint.second, b = duvetTint.third, materialId = TextureAtlasBuilder.TILE_FABRIC_SOFA, bevelBottom = true)
        // Turned-down top linen sheet collar
        val foldX0 = if (headOnWest) dMinX - 0.14f else dMaxX - 0.06f
        val foldX1 = if (headOnWest) dMinX + 0.06f else dMaxX + 0.14f
        mesh.addChamferedBox(foldX0, floorY + 0.768f, minZ + 0.08f, foldX1, floorY + 0.905f, maxZ - 0.08f, bevel = 0.032f, r = TINT_BED_LINEN.first, g = TINT_BED_LINEN.second, b = TINT_BED_LINEN.third, materialId = TextureAtlasBuilder.MAT_BED_LINEN, bevelBottom = true)
        // Twin fluffy angled pillows
        val pilX = if (headOnWest) matMinX + 0.30f else matMaxX - 0.30f
        mesh.addRoundedDome(pilX, floorY + 0.775f, midZ - 0.38f, 0.24f, 0.14f, 0.35f, 4, 12, TINT_PILLOW.first, TINT_PILLOW.second, TINT_PILLOW.third, TextureAtlasBuilder.MAT_BED_LINEN)
        mesh.addRoundedDome(pilX, floorY + 0.775f, midZ + 0.38f, 0.24f, 0.14f, 0.35f, 4, 12, TINT_PILLOW.first, TINT_PILLOW.second, TINT_PILLOW.third, TextureAtlasBuilder.MAT_BED_LINEN)
        colliders.add(Aabb(bedMinX + 0.02f, floorY + 0.50f, minZ + 0.02f, bedMaxX - 0.02f, floorY + 0.92f, maxZ - 0.02f))
    }

    // -------------------------------------------------------------------------
    // 11. Slatted Antique Wooden Baby Crib (Dark Nursery)
    // -------------------------------------------------------------------------

    fun addBabyCrib(
        mesh: MultiMaterialMeshBuilder,
        colliders: MutableList<Aabb>,
        minX: Float, floorY: Float, minZ: Float,
        maxX: Float, maxZ: Float
    ) {
        // 4 turned corner posts with rounded oak ball finials
        for (px in listOf(minX + 0.04f, maxX - 0.04f)) {
            for (pz in listOf(minZ + 0.04f, maxZ - 0.04f)) {
                val postH = if (px < minX + 0.15f) 1.08f else 0.94f
                addTurnedLeg(mesh, px, floorY, pz, height = postH, radius = 0.042f, matId = TextureAtlasBuilder.MAT_OAK_FURNITURE, tint = TINT_OAK_WOOD, brassTip = false, segments = 10)
                mesh.addRoundedDome(px, floorY + postH, pz, 0.050f, 0.052f, 0.050f, 3, 10, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
            }
        }
        // Solid arched headboard panel & low slatted footboard
        mesh.addChamferedBox(minX + 0.02f, floorY + 0.22f, minZ + 0.02f, minX + 0.14f, floorY + 1.06f, maxZ - 0.02f, 0.016f, TINT_OAK_WOOD.first, TINT_OAK_WOOD.second, TINT_OAK_WOOD.third, TextureAtlasBuilder.MAT_OAK_FURNITURE)
        mesh.addChamferedBox(minX + 0.04f, floorY + 1.02f, minZ + 0.26f, minX + 0.12f, floorY + 1.15f, maxZ - 0.26f, 0.022f, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        // Mattress deck frame
        mesh.addChamferedBox(minX + 0.12f, floorY + 0.22f, minZ + 0.04f, maxX - 0.04f, floorY + 0.39f, maxZ - 0.04f, 0.012f, TINT_OAK_WOOD.first, TINT_OAK_WOOD.second, TINT_OAK_WOOD.third, TextureAtlasBuilder.MAT_OAK_FURNITURE)
        // Closely spaced turned spindle slats along front & back rails
        val count = 9
        for (i in 0 until count) {
            val sx = minX + 0.22f + i * ((maxX - minX - 0.34f) / (count - 1))
            mesh.addCylinder(sx, floorY + 0.36f, maxZ - 0.04f, 0.016f, 0.57f, 6, TINT_OAK_WOOD.first, TINT_OAK_WOOD.second, TINT_OAK_WOOD.third, TextureAtlasBuilder.MAT_OAK_FURNITURE)
            mesh.addCylinder(sx, floorY + 0.36f, minZ + 0.04f, 0.016f, 0.57f, 6, TINT_OAK_WOOD.first, TINT_OAK_WOOD.second, TINT_OAK_WOOD.third, TextureAtlasBuilder.MAT_OAK_FURNITURE)
        }
        for (sz in listOf(minZ + 0.26f, minZ + 0.48f, minZ + 0.70f, minZ + 0.92f, minZ + 1.10f)) {
            if (sz < maxZ - 0.08f) {
                mesh.addCylinder(maxX - 0.04f, floorY + 0.36f, sz, 0.016f, 0.57f, 6, TINT_OAK_WOOD.first, TINT_OAK_WOOD.second, TINT_OAK_WOOD.third, TextureAtlasBuilder.MAT_OAK_FURNITURE)
            }
        }
        // Molded top safety rail wrap
        mesh.addChamferedBox(minX + 0.06f, floorY + 0.91f, maxZ - 0.07f, maxX - 0.01f, floorY + 0.97f, maxZ - 0.01f, 0.012f, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addChamferedBox(minX + 0.06f, floorY + 0.91f, minZ + 0.01f, maxX - 0.01f, floorY + 0.97f, minZ + 0.07f, 0.012f, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addChamferedBox(maxX - 0.07f, floorY + 0.91f, minZ + 0.01f, maxX - 0.01f, floorY + 0.97f, maxZ - 0.01f, 0.012f, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        // Mattress, folded plum quilt & baby pillow
        mesh.addChamferedBox(minX + 0.14f, floorY + 0.39f, minZ + 0.10f, maxX - 0.10f, floorY + 0.56f, maxZ - 0.10f, 0.032f, TINT_BED_LINEN.first, TINT_BED_LINEN.second, TINT_BED_LINEN.third, TextureAtlasBuilder.MAT_BED_LINEN, bevelBottom = true)
        mesh.addChamferedBox(minX + 0.72f, floorY + 0.525f, minZ + 0.12f, maxX - 0.12f, floorY + 0.625f, maxZ - 0.12f, 0.025f, TINT_SOFA_VELVET_PLUM.first, TINT_SOFA_VELVET_PLUM.second, TINT_SOFA_VELVET_PLUM.third, TextureAtlasBuilder.TILE_FABRIC_SOFA, bevelBottom = true)
        mesh.addRoundedDome(minX + 0.38f, floorY + 0.54f, (minZ + maxZ) * 0.5f, 0.17f, 0.08f, 0.25f, 3, 10, TINT_PILLOW.first, TINT_PILLOW.second, TINT_PILLOW.third, TextureAtlasBuilder.MAT_BED_LINEN)
        colliders.add(Aabb(minX - 0.02f, floorY, minZ - 0.02f, maxX + 0.02f, floorY + 1.14f, maxZ + 0.02f))
    }

    // -------------------------------------------------------------------------
    // 12. Heirloom Grandfather Clock (Living Room)
    // -------------------------------------------------------------------------

    fun addGrandfatherClock(
        mesh: MultiMaterialMeshBuilder,
        colliders: MutableList<Aabb>,
        cx: Float, floorY: Float, cz: Float,
        facing: String
    ) {
        // Bracket feet + stepped plinth base
        for (fx in listOf(-0.24f, 0.24f)) {
            for (fz in listOf(-0.21f, 0.21f)) {
                mesh.addChamferedBox(cx + fx - 0.07f, floorY, cz + fz - 0.07f, cx + fx + 0.07f, floorY + 0.07f, cz + fz + 0.07f, 0.012f, TINT_DEEP_WALNUT.first, TINT_DEEP_WALNUT.second, TINT_DEEP_WALNUT.third, TextureAtlasBuilder.TILE_MAHOGANY)
            }
        }
        mesh.addChamferedBox(cx - 0.33f, floorY + 0.06f, cz - 0.29f, cx + 0.33f, floorY + 0.40f, cz + 0.29f, 0.014f, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addChamferedBox(cx - 0.30f, floorY + 0.39f, cz - 0.26f, cx + 0.30f, floorY + 0.44f, cz + 0.26f, 0.010f, TINT_DEEP_WALNUT.first, TINT_DEEP_WALNUT.second, TINT_DEEP_WALNUT.third, TextureAtlasBuilder.TILE_MAHOGANY)
        // Waist body
        mesh.addChamferedBox(cx - 0.26f, floorY + 0.43f, cz - 0.24f, cx + 0.26f, floorY + 1.62f, cz + 0.24f, 0.012f, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        // Hood housing + swan-neck crown molding + brass center finial spire
        mesh.addChamferedBox(cx - 0.32f, floorY + 1.60f, cz - 0.28f, cx + 0.32f, floorY + 2.16f, cz + 0.28f, 0.014f, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addChamferedBox(cx - 0.36f, floorY + 2.14f, cz - 0.32f, cx + 0.36f, floorY + 2.24f, cz + 0.32f, 0.018f, TINT_DEEP_WALNUT.first, TINT_DEEP_WALNUT.second, TINT_DEEP_WALNUT.third, TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.bucket(TextureAtlasBuilder.TILE_METAL).addLatheProfile(
            cx, floorY + 2.24f, cz,
            listOf(0.055f to 0f, 0.032f to 0.04f, 0.064f to 0.11f, 0.025f to 0.18f, 0.008f to 0.25f),
            segments = 10, r = TINT_BRASS.first, g = TINT_BRASS.second, b = TINT_BRASS.third,
            capBottom = true, capTop = true
        )

        // Clock face, bezel, pendulum bay, twin brass weights & swan-neck scrolls
        val outX = when (facing) { "EAST" -> 1f; "WEST" -> -1f; else -> 0f }
        val outZ = when (facing) { "SOUTH" -> 1f; "NORTH" -> -1f; else -> 0f }
        if (outX != 0f) {
            val fWx = cx + outX * 0.26f
            val fHx = cx + outX * 0.32f
            // Fluted hood columns
            for (czOff in listOf(-0.24f, 0.24f)) {
                addTurnedLeg(mesh, fHx - outX * 0.01f, floorY + 1.63f, cz + czOff, 0.51f, 0.026f, TextureAtlasBuilder.TILE_MAHOGANY, TINT_DEEP_WALNUT, brassTip = true, segments = 8)
            }
            // Recessed dark pendulum window + twin brass weights + pendulum disc
            mesh.addBox(minOf(fWx, fWx + outX * 0.025f), floorY + 0.68f, cz - 0.14f, maxOf(fWx, fWx + outX * 0.025f), floorY + 1.48f, cz + 0.14f, 0.10f, 0.09f, 0.08f, TextureAtlasBuilder.TILE_METAL)
            mesh.addBox(minOf(fWx + outX * 0.018f, fWx + outX * 0.036f), floorY + 0.90f, cz - 0.012f, maxOf(fWx + outX * 0.018f, fWx + outX * 0.036f), floorY + 1.42f, cz + 0.012f, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
            mesh.addCylinder(fWx + outX * 0.030f, floorY + 0.78f, cz, 0.072f, 0.024f, 12, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
            mesh.addCylinder(fWx + outX * 0.028f, floorY + 1.06f, cz - 0.075f, 0.024f, 0.14f, 8, TINT_AGED_BRASS.first, TINT_AGED_BRASS.second, TINT_AGED_BRASS.third, TextureAtlasBuilder.TILE_METAL)
            mesh.addCylinder(fWx + outX * 0.028f, floorY + 1.16f, cz + 0.075f, 0.024f, 0.14f, 8, TINT_AGED_BRASS.first, TINT_AGED_BRASS.second, TINT_AGED_BRASS.third, TextureAtlasBuilder.TILE_METAL)
            // Clock dial + ornate bezel + hands
            mesh.addChamferedBox(minOf(fHx - outX * 0.01f, fHx + outX * 0.026f), floorY + 1.69f, cz - 0.19f, maxOf(fHx - outX * 0.01f, fHx + outX * 0.026f), floorY + 2.07f, cz + 0.19f, 0.012f, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
            mesh.addBox(minOf(fHx + outX * 0.016f, fHx + outX * 0.034f), floorY + 1.72f, cz - 0.16f, maxOf(fHx + outX * 0.016f, fHx + outX * 0.034f), floorY + 2.04f, cz + 0.16f, TINT_PORCELAIN.first, TINT_PORCELAIN.second, TINT_PORCELAIN.third, TextureAtlasBuilder.TILE_WHITE_SOLID)
            mesh.addBox(minOf(fHx + outX * 0.032f, fHx + outX * 0.044f), floorY + 1.87f, cz - 0.011f, maxOf(fHx + outX * 0.032f, fHx + outX * 0.044f), floorY + 1.99f, cz + 0.011f, 0.10f, 0.10f, 0.12f, TextureAtlasBuilder.TILE_METAL)
            mesh.addBox(minOf(fHx + outX * 0.032f, fHx + outX * 0.044f), floorY + 1.87f, cz, maxOf(fHx + outX * 0.032f, fHx + outX * 0.044f), floorY + 1.894f, cz + 0.10f, 0.10f, 0.10f, 0.12f, TextureAtlasBuilder.TILE_METAL)
        } else {
            val fWz = cz + outZ * 0.24f
            val fHz = cz + outZ * 0.28f
            mesh.addBox(cx - 0.14f, floorY + 0.68f, minOf(fWz, fWz + outZ * 0.025f), cx + 0.14f, floorY + 1.48f, maxOf(fWz, fWz + outZ * 0.025f), 0.10f, 0.09f, 0.08f, TextureAtlasBuilder.TILE_METAL)
            mesh.addChamferedBox(cx - 0.19f, floorY + 1.69f, minOf(fHz - outZ * 0.01f, fHz + outZ * 0.026f), cx + 0.19f, floorY + 2.07f, maxOf(fHz - outZ * 0.01f, fHz + outZ * 0.026f), 0.012f, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
            mesh.addBox(cx - 0.16f, floorY + 1.72f, minOf(fHz + outZ * 0.016f, fHz + outZ * 0.034f), cx + 0.16f, floorY + 2.04f, maxOf(fHz + outZ * 0.016f, fHz + outZ * 0.034f), TINT_PORCELAIN.first, TINT_PORCELAIN.second, TINT_PORCELAIN.third, TextureAtlasBuilder.TILE_WHITE_SOLID)
            mesh.addBox(cx - 0.011f, floorY + 1.87f, minOf(fHz + outZ * 0.032f, fHz + outZ * 0.044f), cx + 0.011f, floorY + 1.99f, maxOf(fHz + outZ * 0.032f, fHz + outZ * 0.044f), 0.10f, 0.10f, 0.12f, TextureAtlasBuilder.TILE_METAL)
        }
        colliders.add(Aabb(cx - 0.34f, floorY, cz - 0.30f, cx + 0.34f, floorY + 2.24f, cz + 0.30f))
    }

    // -------------------------------------------------------------------------
    // 13. Victorian Hall Tree Coat & Umbrella Stand (Main Foyer)
    // -------------------------------------------------------------------------

    fun addHallTreeStand(
        mesh: MultiMaterialMeshBuilder,
        colliders: MutableList<Aabb>,
        cx: Float, floorY: Float, cz: Float
    ) {
        // 4 curved scroll legs radiating from central turned plinth
        for (i in 0 until 4) {
            val yaw = i * 90f + 45f
            val rad = Math.toRadians(yaw.toDouble()).toFloat()
            mesh.addOrientedBox(cx + sin(rad) * 0.14f, floorY + 0.09f, cz + cos(rad) * 0.14f, 0.028f, 0.032f, 0.14f, yawDeg = yaw, pitchDeg = 22f, r = TINT_DARK_WOOD.first, g = TINT_DARK_WOOD.second, b = TINT_DARK_WOOD.third, materialId = TextureAtlasBuilder.TILE_MAHOGANY)
        }
        // Brass umbrella drip ring
        mesh.bucket(TextureAtlasBuilder.TILE_METAL).addLatheProfile(
            cx, floorY + 0.42f, cz,
            listOf(0.18f to 0f, 0.19f to 0.02f, 0.18f to 0.04f),
            segments = 14, r = TINT_AGED_BRASS.first, g = TINT_AGED_BRASS.second, b = TINT_AGED_BRASS.third,
            capBottom = false, capTop = false
        )
        // Tall turned fluted shaft + spire finial
        mesh.bucket(TextureAtlasBuilder.TILE_MAHOGANY).addLatheProfile(
            cx, floorY, cz,
            listOf(
                0.082f to 0.02f, 0.068f to 0.16f, 0.048f to 0.34f,
                0.056f to 0.65f, 0.040f to 1.25f, 0.060f to 1.54f,
                0.046f to 1.68f, 0.032f to 1.76f, 0.010f to 1.84f
            ),
            segments = 12, r = TINT_DARK_WOOD.first, g = TINT_DARK_WOOD.second, b = TINT_DARK_WOOD.third,
            capBottom = true, capTop = true
        )
        // 4 angled curved brass coat hooks with ball tips
        for (i in 0 until 4) {
            val yaw = i * 90f
            val rad = Math.toRadians(yaw.toDouble()).toFloat()
            val dx = sin(rad); val dz = cos(rad)
            mesh.addOrientedBox(cx + dx * 0.11f, floorY + 1.64f, cz + dz * 0.11f, 0.014f, 0.016f, 0.11f, yawDeg = yaw, pitchDeg = -32f, r = TINT_BRASS.first, g = TINT_BRASS.second, b = TINT_BRASS.third, materialId = TextureAtlasBuilder.TILE_METAL)
            mesh.addRoundedDome(cx + dx * 0.20f, floorY + 1.68f, cz + dz * 0.20f, 0.022f, 0.022f, 0.022f, 2, 6, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
        }
        colliders.add(Aabb(cx - 0.25f, floorY, cz - 0.25f, cx + 0.25f, floorY + 1.78f, cz + 0.25f))
    }

    // -------------------------------------------------------------------------
    // 14. Retro Walnut CRT Television (Living Room)
    // -------------------------------------------------------------------------

    fun addVintageTv(
        mesh: MultiMaterialMeshBuilder,
        minX: Float, baseY: Float, minZ: Float,
        maxX: Float, topY: Float, maxZ: Float
    ) {
        val midX = (minX + maxX) * 0.5f
        val midZ = (minZ + maxZ) * 0.5f
        // Beveled walnut cabinet + overhanging top lip
        mesh.addChamferedBox(minX, baseY + 0.02f, minZ, maxX, topY - 0.03f, maxZ, 0.020f, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY, bevelBottom = true)
        mesh.addChamferedBox(minX - 0.02f, topY - 0.045f, minZ - 0.02f, maxX + 0.02f, topY + 0.01f, maxZ + 0.02f, 0.012f, TINT_WARM_WOOD.first, TINT_WARM_WOOD.second, TINT_WARM_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        // Recessed curved dark cathode tube bezel facing West (-X)
        mesh.addChamferedBox(minX - 0.024f, baseY + 0.055f, minZ + 0.05f, minX + 0.012f, topY - 0.09f, minZ + 0.67f, 0.018f, TINT_IRON.first, TINT_IRON.second, TINT_IRON.third, TextureAtlasBuilder.TILE_METAL)
        mesh.addChamferedBox(minX - 0.030f, baseY + 0.085f, minZ + 0.085f, minX - 0.008f, topY - 0.12f, minZ + 0.635f, 0.014f, TINT_GLASS_DARK.first, TINT_GLASS_DARK.second, TINT_GLASS_DARK.third, TextureAtlasBuilder.TILE_METAL)
        // Slotted wooden speaker grille + brass VHF/UHF rotary dials
        for (i in 0 until 5) {
            val gy = baseY + 0.09f + i * 0.036f
            mesh.addBox(minX - 0.018f, gy, minZ + 0.70f, minX + 0.006f, gy + 0.018f, maxZ - 0.045f, 0.18f, 0.14f, 0.11f, TextureAtlasBuilder.TILE_MAHOGANY)
        }
        mesh.addOrientedBox(minX - 0.026f, baseY + 0.34f, maxZ - 0.12f, 0.018f, 0.042f, 0.042f, r = TINT_BRASS.first, g = TINT_BRASS.second, b = TINT_BRASS.third, materialId = TextureAtlasBuilder.TILE_METAL)
        mesh.addOrientedBox(minX - 0.026f, baseY + 0.46f, maxZ - 0.12f, 0.016f, 0.036f, 0.036f, r = TINT_CHROME.first, g = TINT_CHROME.second, b = TINT_CHROME.third, materialId = TextureAtlasBuilder.TILE_METAL)
        // Chrome telescoping V rabbit-ear antenna with ball tips
        mesh.addCylinder(midX, topY, midZ, 0.068f, 0.032f, 10, TINT_IRON.first, TINT_IRON.second, TINT_IRON.third, TextureAtlasBuilder.TILE_METAL)
        mesh.addOrientedBox(midX, topY + 0.18f, midZ - 0.11f, 0.009f, 0.19f, 0.009f, pitchDeg = -28f, r = TINT_CHROME.first, g = TINT_CHROME.second, b = TINT_CHROME.third, materialId = TextureAtlasBuilder.TILE_METAL)
        mesh.addOrientedBox(midX, topY + 0.18f, midZ + 0.11f, 0.009f, 0.19f, 0.009f, pitchDeg = 28f, r = TINT_CHROME.first, g = TINT_CHROME.second, b = TINT_CHROME.third, materialId = TextureAtlasBuilder.TILE_METAL)
        mesh.addRoundedDome(midX, topY + 0.34f, midZ - 0.20f, 0.018f, 0.018f, 0.018f, 2, 6, TINT_CHROME.first, TINT_CHROME.second, TINT_CHROME.third, TextureAtlasBuilder.TILE_METAL)
        mesh.addRoundedDome(midX, topY + 0.34f, midZ + 0.20f, 0.018f, 0.018f, 0.018f, 2, 6, TINT_CHROME.first, TINT_CHROME.second, TINT_CHROME.third, TextureAtlasBuilder.TILE_METAL)
    }

    // -------------------------------------------------------------------------
    // 15. Vintage Double-Door Porcelain Refrigerator & Stove Range (Kitchen)
    // -------------------------------------------------------------------------

    fun addVintageFridge(
        mesh: MultiMaterialMeshBuilder,
        colliders: MutableList<Aabb>,
        minX: Float, minY: Float, minZ: Float,
        maxX: Float, maxY: Float, maxZ: Float
    ) {
        // Slatted steel toe-kick grille
        mesh.addBox(minX + 0.03f, minY + 0.002f, minZ + 0.04f, maxX - 0.01f, minY + 0.09f, maxZ - 0.04f, TINT_IRON.first, TINT_IRON.second, TINT_IRON.third, TextureAtlasBuilder.TILE_METAL)
        // Rounded retro cream porcelain insulated cabinet
        mesh.addChamferedBox(minX, minY + 0.086f, minZ, maxX, maxY, maxZ, 0.042f, TINT_PORCELAIN.first, TINT_PORCELAIN.second, TINT_PORCELAIN.third, TextureAtlasBuilder.TILE_WHITE_SOLID, bevelBottom = true)
        // Contoured West-facing freezer + main doors with dark gasket seam
        mesh.addChamferedBox(minX - 0.044f, minY + 1.20f, minZ + 0.025f, minX + 0.004f, maxY - 0.025f, maxZ - 0.025f, 0.022f, TINT_PORCELAIN.first, TINT_PORCELAIN.second, TINT_PORCELAIN.third, TextureAtlasBuilder.TILE_WHITE_SOLID, bevelBottom = true)
        mesh.addChamferedBox(minX - 0.044f, minY + 0.11f, minZ + 0.025f, minX + 0.004f, minY + 1.15f, maxZ - 0.025f, 0.022f, TINT_PORCELAIN.first, TINT_PORCELAIN.second, TINT_PORCELAIN.third, TextureAtlasBuilder.TILE_WHITE_SOLID, bevelBottom = true)
        // Curved chrome pull handles + vintage badge
        for (hyRange in listOf((minY + 1.28f) to (minY + 1.72f), (minY + 0.68f) to (minY + 1.08f))) {
            mesh.addChamferedBox(minX - 0.082f, hyRange.first, minZ + 0.12f, minX - 0.056f, hyRange.second, minZ + 0.165f, 0.008f, TINT_CHROME.first, TINT_CHROME.second, TINT_CHROME.third, TextureAtlasBuilder.TILE_METAL, bevelBottom = true)
            mesh.addBox(minX - 0.062f, hyRange.first + 0.02f, minZ + 0.125f, minX - 0.040f, hyRange.first + 0.055f, minZ + 0.160f, TINT_CHROME.first, TINT_CHROME.second, TINT_CHROME.third, TextureAtlasBuilder.TILE_METAL)
            mesh.addBox(minX - 0.062f, hyRange.second - 0.055f, minZ + 0.125f, minX - 0.040f, hyRange.second - 0.02f, minZ + 0.160f, TINT_CHROME.first, TINT_CHROME.second, TINT_CHROME.third, TextureAtlasBuilder.TILE_METAL)
        }
        mesh.addBox(minX - 0.050f, minY + 1.82f, (minZ + maxZ) * 0.5f - 0.11f, minX - 0.040f, minY + 1.86f, (minZ + maxZ) * 0.5f + 0.11f, TINT_CHROME.first, TINT_CHROME.second, TINT_CHROME.third, TextureAtlasBuilder.TILE_METAL)
        colliders.add(Aabb(minX, minY + 0.08f, minZ, maxX, maxY, maxZ))
    }

    fun addKitchenStoveAndHood(mesh: MultiMaterialMeshBuilder) {
        // Cooktop slab + 4 cast-iron burners & spider grates + copper pot with lid
        mesh.addChamferedBox(10.30f, 0.980f, 4.92f, 11.29f, 1.044f, 5.79f, 0.012f, 0.22f, 0.23f, 0.26f, TextureAtlasBuilder.TILE_METAL)
        val burners = listOf(10.56f to 5.14f, 10.98f to 5.14f, 10.56f to 5.56f, 10.98f to 5.56f)
        for ((bx, bz) in burners) {
            mesh.addCylinder(bx, 1.044f, bz, 0.105f, 0.020f, 12, 0.13f, 0.14f, 0.16f, TextureAtlasBuilder.TILE_METAL)
            mesh.addBox(bx - 0.135f, 1.062f, bz - 0.014f, bx + 0.135f, 1.078f, bz + 0.014f, 0.10f, 0.11f, 0.12f, TextureAtlasBuilder.TILE_METAL)
            mesh.addBox(bx - 0.014f, 1.062f, bz - 0.135f, bx + 0.014f, 1.078f, bz + 0.135f, 0.10f, 0.11f, 0.12f, TextureAtlasBuilder.TILE_METAL)
        }
        // Copper stock pot with domed lid & side loop handles
        mesh.bucket(TextureAtlasBuilder.TILE_METAL).addLatheProfile(
            10.56f, 1.078f, 5.14f,
            listOf(0.112f to 0f, 0.122f to 0.08f, 0.126f to 0.15f, 0.118f to 0.16f, 0.08f to 0.185f, 0.022f to 0.196f, 0.026f to 0.215f),
            segments = 14, r = TINT_COPPER.first, g = TINT_COPPER.second, b = TINT_COPPER.third,
            capBottom = true, capTop = true
        )
        // Oven front chassis panel sealing cabinet bay
        mesh.addChamferedBox(10.19f, 0.045f, 4.78f, 10.26f, 0.93f, 5.82f, 0.008f, 0.24f, 0.25f, 0.28f, TextureAtlasBuilder.TILE_METAL)
        mesh.addChamferedBox(10.176f, 0.78f, 4.79f, 10.202f, 0.92f, 5.81f, 0.006f, 0.38f, 0.40f, 0.44f, TextureAtlasBuilder.TILE_METAL)
        for (kz in listOf(4.96f, 5.20f, 5.44f, 5.68f)) {
            mesh.addOrientedBox(10.168f, 0.855f, kz, 0.018f, 0.032f, 0.032f, r = TINT_IRON.first, g = TINT_IRON.second, b = TINT_IRON.third, materialId = TextureAtlasBuilder.TILE_METAL)
            mesh.addOrientedBox(10.152f, 0.855f, kz, 0.012f, 0.020f, 0.020f, r = TINT_CHROME.first, g = TINT_CHROME.second, b = TINT_CHROME.third, materialId = TextureAtlasBuilder.TILE_METAL)
        }
        // Framed oven door + recessed tempered glass + chrome tubular bar handle + lower warming drawer
        mesh.addChamferedBox(10.174f, 0.18f, 4.82f, 10.202f, 0.76f, 5.78f, 0.012f, 0.30f, 0.32f, 0.36f, TextureAtlasBuilder.TILE_METAL)
        mesh.addBox(10.168f, 0.27f, 4.96f, 10.182f, 0.60f, 5.64f, TINT_GLASS_DARK.first, TINT_GLASS_DARK.second, TINT_GLASS_DARK.third, TextureAtlasBuilder.TILE_METAL)
        mesh.addChamferedBox(10.132f, 0.66f, 4.95f, 10.166f, 0.698f, 5.65f, 0.009f, TINT_CHROME.first, TINT_CHROME.second, TINT_CHROME.third, TextureAtlasBuilder.TILE_METAL, bevelBottom = true)
        mesh.addChamferedBox(10.176f, 0.055f, 4.82f, 10.202f, 0.155f, 5.78f, 0.008f, 0.20f, 0.21f, 0.24f, TextureAtlasBuilder.TILE_METAL)
        mesh.addChamferedBox(10.148f, 0.095f, 5.14f, 10.174f, 0.120f, 5.46f, 0.006f, TINT_CHROME.first, TINT_CHROME.second, TINT_CHROME.third, TextureAtlasBuilder.TILE_METAL)
        // Tapered stainless/copper extractor hood + task light
        mesh.addChamferedBox(10.34f, 2.02f, 4.86f, 11.370f, 2.18f, 5.88f, 0.022f, 0.42f, 0.44f, 0.48f, TextureAtlasBuilder.TILE_METAL)
        mesh.addChamferedBox(10.65f, 2.17f, 5.08f, 11.370f, 2.86f, 5.66f, 0.018f, 0.36f, 0.38f, 0.42f, TextureAtlasBuilder.TILE_METAL)
        mesh.addRoundedDome(10.82f, 2.01f, 5.37f, 0.14f, 0.025f, 0.34f, 3, 8, 1.0f, 0.94f, 0.78f, TextureAtlasBuilder.TILE_LAMP_GLOW)
    }

    // -------------------------------------------------------------------------
    // 16. Washroom Porcelain Toilet & Framed Mirror
    // -------------------------------------------------------------------------

    fun addPorcelainToilet(
        mesh: MultiMaterialMeshBuilder,
        colliders: MutableList<Aabb>,
        cx: Float, floorY: Float, cz: Float
    ) {
        // Smooth lathe-sculpted porcelain pedestal base & curved bowl
        mesh.bucket(TextureAtlasBuilder.TILE_WHITE_SOLID).addLatheProfile(
            cx, floorY, cz,
            listOf(
                0.20f to 0f, 0.16f to 0.08f, 0.13f to 0.17f,
                0.17f to 0.24f, 0.23f to 0.34f, 0.255f to 0.42f, 0.24f to 0.43f
            ),
            segments = 16, r = TINT_PORCELAIN.first, g = TINT_PORCELAIN.second, b = TINT_PORCELAIN.third,
            capBottom = true, capTop = true
        )
        // Beveled walnut seat rim + recessed dark interior water bowl
        mesh.addCylinder(cx, floorY + 0.42f, cz, 0.258f, 0.036f, 16, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addCylinder(cx, floorY + 0.448f, cz, 0.172f, 0.014f, 12, 0.22f, 0.22f, 0.24f, TextureAtlasBuilder.TILE_WHITE_SOLID)
        // Chamfered porcelain cistern tank + molded lid + brass flush handle
        mesh.addChamferedBox(-11.334f, floorY + 0.40f, cz - 0.41f, -10.97f, floorY + 0.96f, cz + 0.41f, 0.022f, TINT_PORCELAIN.first, TINT_PORCELAIN.second, TINT_PORCELAIN.third, TextureAtlasBuilder.TILE_WHITE_SOLID, bevelBottom = true)
        mesh.addChamferedBox(-11.34f, floorY + 0.955f, cz - 0.44f, -10.94f, floorY + 1.02f, cz + 0.44f, 0.018f, TINT_PORCELAIN.first, TINT_PORCELAIN.second, TINT_PORCELAIN.third, TextureAtlasBuilder.TILE_WHITE_SOLID)
        mesh.addChamferedBox(-11.03f, floorY + 0.86f, cz + 0.42f, -10.93f, floorY + 0.90f, cz + 0.53f, 0.008f, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
        colliders.add(Aabb(-11.36f, floorY, cz - 0.45f, -10.42f, floorY + 1.02f, cz + 0.45f))
    }

    // -------------------------------------------------------------------------
    // 17. Shelving Racks, Filing Cabinet, Steamer Trunk, Toy Chest, Stool, Boiler
    // -------------------------------------------------------------------------

    fun addShelvingRack(
        mesh: MultiMaterialMeshBuilder,
        colliders: MutableList<Aabb>,
        minX: Float, floorY: Float, minZ: Float,
        maxX: Float, maxZ: Float,
        shelfYs: List<Float>,
        topY: Float
    ) {
        val sx = maxX - minX
        for (sy in shelfYs) {
            mesh.addChamferedBox(minX, sy, minZ, maxX, sy + 0.072f, maxZ, 0.008f, TINT_OAK_WOOD.first, TINT_OAK_WOOD.second, TINT_OAK_WOOD.third, TextureAtlasBuilder.MAT_OAK_FURNITURE)
            // Front lip molding rail
            mesh.addBox(minX, sy - 0.01f, maxZ - 0.03f, maxX, sy + 0.076f, maxZ + 0.006f, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        }
        val postXs = if (sx > 1.8f) listOf(minX + 0.04f, (minX + maxX) * 0.5f, maxX - 0.04f) else listOf(minX + 0.04f, maxX - 0.04f)
        for (px in postXs) {
            for (pz in listOf(minZ + 0.04f, maxZ - 0.04f)) {
                mesh.addChamferedBox(px - 0.035f, floorY + 0.002f, pz - 0.035f, px + 0.035f, topY, pz + 0.035f, 0.006f, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
            }
        }
        colliders.add(Aabb(minX - 0.02f, floorY, minZ - 0.02f, maxX + 0.02f, topY, maxZ + 0.02f))
    }

    fun addFilingCabinet(
        mesh: MultiMaterialMeshBuilder,
        colliders: MutableList<Aabb>,
        minX: Float, floorY: Float, minZ: Float,
        maxX: Float, maxY: Float, maxZ: Float
    ) {
        mesh.addChamferedBox(minX, floorY + 0.002f, minZ, maxX, maxY, maxZ, 0.014f, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addChamferedBox(minX - 0.022f, maxY - 0.04f, minZ - 0.022f, maxX + 0.022f, maxY + 0.02f, maxZ + 0.022f, 0.010f, TINT_DEEP_WALNUT.first, TINT_DEEP_WALNUT.second, TINT_DEEP_WALNUT.third, TextureAtlasBuilder.TILE_MAHOGANY)
        val midZ = (minZ + maxZ) * 0.5f
        for (dy in listOf(0.26f, 0.64f, 1.02f, 1.38f)) {
            mesh.addChamferedBox(minX - 0.032f, floorY + dy - 0.145f, minZ + 0.08f, minX + 0.006f, floorY + dy + 0.145f, maxZ - 0.08f, 0.012f, TINT_WARM_WOOD.first, TINT_WARM_WOOD.second, TINT_WARM_WOOD.third, TextureAtlasBuilder.MAT_OAK_FURNITURE)
            // Brass label frame + cup pull
            mesh.addBox(minX - 0.044f, floorY + dy + 0.038f, midZ - 0.065f, minX - 0.030f, floorY + dy + 0.085f, midZ + 0.065f, TINT_AGED_BRASS.first, TINT_AGED_BRASS.second, TINT_AGED_BRASS.third, TextureAtlasBuilder.TILE_METAL)
            mesh.addChamferedBox(minX - 0.056f, floorY + dy - 0.042f, midZ - 0.072f, minX - 0.028f, floorY + dy + 0.004f, midZ + 0.072f, 0.007f, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
        }
        colliders.add(Aabb(minX, floorY, minZ, maxX, maxY, maxZ))
    }

    fun addSteamerTrunk(
        mesh: MultiMaterialMeshBuilder,
        colliders: MutableList<Aabb>,
        minX: Float, floorY: Float, minZ: Float,
        maxX: Float, maxY: Float, maxZ: Float
    ) {
        val midZ = (minZ + maxZ) * 0.5f
        mesh.addChamferedBox(minX, floorY + 0.002f, minZ, maxX, maxY - 0.12f, maxZ, 0.014f, TINT_WARM_WOOD.first, TINT_WARM_WOOD.second, TINT_WARM_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        // Domed beveled hinged trunk lid
        mesh.addChamferedBox(minX - 0.012f, maxY - 0.13f, minZ - 0.012f, maxX + 0.012f, maxY + 0.01f, maxZ + 0.012f, 0.032f, TINT_DEEP_WALNUT.first, TINT_DEEP_WALNUT.second, TINT_DEEP_WALNUT.third, TextureAtlasBuilder.TILE_MAHOGANY)
        // Brass trim band + 2 buckled hardwood ribs + lock clasp
        mesh.addBox(minX - 0.014f, maxY - 0.20f, minZ - 0.014f, maxX + 0.014f, maxY - 0.155f, maxZ + 0.014f, TINT_AGED_BRASS.first, TINT_AGED_BRASS.second, TINT_AGED_BRASS.third, TextureAtlasBuilder.TILE_METAL)
        for (rz in listOf(minZ + 0.20f, maxZ - 0.20f)) {
            mesh.addChamferedBox(minX - 0.022f, floorY + 0.01f, rz - 0.042f, maxX + 0.022f, maxY + 0.018f, rz + 0.042f, 0.008f, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
            mesh.addBox(minX - 0.030f, maxY - 0.23f, rz - 0.036f, minX - 0.014f, maxY - 0.13f, rz + 0.036f, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
        }
        mesh.addChamferedBox(minX - 0.032f, maxY - 0.30f, midZ - 0.065f, minX - 0.004f, maxY - 0.14f, midZ + 0.065f, 0.006f, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
        colliders.add(Aabb(minX, floorY, minZ, maxX, maxY, maxZ))
    }

    fun addWorkshopStool(
        mesh: MultiMaterialMeshBuilder,
        cx: Float, floorY: Float, cz: Float
    ) {
        // Thick beveled circular oak seat
        mesh.bucket(TextureAtlasBuilder.MAT_OAK_FURNITURE).addLatheProfile(
            cx, floorY + 0.46f, cz,
            listOf(0.21f to 0f, 0.24f to 0.018f, 0.24f to 0.056f, 0.21f to 0.072f),
            segments = 16, r = TINT_OAK_WOOD.first, g = TINT_OAK_WOOD.second, b = TINT_OAK_WOOD.third,
            capBottom = true, capTop = true
        )
        // 4 splayed turned legs + circular iron footrest ring
        for (i in 0 until 4) {
            val yaw = i * 90f + 45f
            val rad = Math.toRadians(yaw.toDouble()).toFloat()
            mesh.addOrientedBox(cx + sin(rad) * 0.14f, floorY + 0.235f, cz + cos(rad) * 0.14f, 0.022f, 0.245f, 0.022f, yawDeg = yaw, pitchDeg = -9f, r = TINT_DARK_WOOD.first, g = TINT_DARK_WOOD.second, b = TINT_DARK_WOOD.third, materialId = TextureAtlasBuilder.TILE_MAHOGANY)
        }
        mesh.bucket(TextureAtlasBuilder.TILE_METAL).addLatheProfile(
            cx, floorY + 0.16f, cz,
            listOf(0.185f to 0f, 0.195f to 0.014f, 0.185f to 0.028f),
            segments = 14, r = TINT_IRON.first, g = TINT_IRON.second, b = TINT_IRON.third,
            capBottom = false, capTop = false
        )
    }

    fun addBoilerFurnace(
        mesh: MultiMaterialMeshBuilder,
        colliders: MutableList<Aabb>,
        losBlockers: MutableList<Aabb>,
        cx: Float, floorY: Float, cz: Float
    ) {
        // Riveted iron boiler tank with domed shoulder, iron collar rings, firebox door & brass pressure gauge
        mesh.bucket(TextureAtlasBuilder.TILE_METAL).addLatheProfile(
            cx, floorY, cz,
            listOf(0.75f to 0f, 0.75f to 0.10f, 0.72f to 0.14f, 0.72f to 1.88f, 0.66f to 1.98f, 0.36f to 2.08f, 0.20f to 2.12f),
            segments = 16, r = 0.27f, g = 0.29f, b = 0.33f,
            capBottom = true, capTop = true
        )
        for (ry in listOf(0.65f, 1.35f)) {
            mesh.addCylinder(cx, floorY + ry, cz, 0.735f, 0.055f, 16, TINT_IRON.first, TINT_IRON.second, TINT_IRON.third, TextureAtlasBuilder.TILE_METAL)
        }
        // Copper flue pipe & overhead horizontal main
        mesh.addCylinder(cx, floorY + 2.06f, cz, 0.185f, 0.76f, 12, TINT_COPPER.first, TINT_COPPER.second, TINT_COPPER.third, TextureAtlasBuilder.TILE_METAL)
        mesh.addBox(cx, floorY + 2.42f, cz - 0.10f, 1.0f, floorY + 2.58f, cz + 0.10f, TINT_COPPER.first, TINT_COPPER.second, TINT_COPPER.third, TextureAtlasBuilder.TILE_METAL)
        // Firebox door facing South (+Z) with glowing ember slit & brass pressure dial
        mesh.addChamferedBox(cx - 0.28f, floorY + 0.26f, cz + 0.69f, cx + 0.28f, floorY + 0.68f, cz + 0.77f, 0.016f, TINT_IRON.first, TINT_IRON.second, TINT_IRON.third, TextureAtlasBuilder.TILE_METAL)
        mesh.addBox(cx - 0.16f, floorY + 0.42f, cz + 0.75f, cx + 0.16f, floorY + 0.49f, cz + 0.78f, 1.0f, 0.42f, 0.10f, TextureAtlasBuilder.TILE_LAMP_GLOW)
        mesh.addCylinder(cx, floorY + 1.02f, cz + 0.73f, 0.105f, 0.04f, 12, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
        mesh.addCylinder(cx, floorY + 1.03f, cz + 0.765f, 0.082f, 0.012f, 10, TINT_PORCELAIN.first, TINT_PORCELAIN.second, TINT_PORCELAIN.third, TextureAtlasBuilder.TILE_WHITE_SOLID)

        val boilerBox = Aabb(cx - 0.75f, floorY, cz - 0.75f, cx + 0.75f, floorY + 2.10f, cz + 0.75f)
        colliders.add(boilerBox)
        losBlockers.add(boilerBox)
    }

    fun addDetailedPottedPlant(
        mesh: MultiMaterialMeshBuilder,
        colliders: MutableList<Aabb>,
        cx: Float, floorY: Float, cz: Float,
        scale: Float = 1f
    ) {
        // Curved terracotta urn planter with rolled rim + dark potting soil
        mesh.bucket(TextureAtlasBuilder.TILE_FIREPLACE_BRICK).addLatheProfile(
            cx, floorY, cz,
            listOf(
                0.145f * scale to 0f,
                0.175f * scale to 0.06f * scale,
                0.225f * scale to 0.22f * scale,
                0.215f * scale to 0.28f * scale,
                0.245f * scale to 0.305f * scale,
                0.245f * scale to 0.345f * scale,
                0.215f * scale to 0.345f * scale
            ),
            segments = 14, r = TINT_TERRACOTTA.first, g = TINT_TERRACOTTA.second, b = TINT_TERRACOTTA.third,
            capBottom = true, capTop = false
        )
        mesh.addCylinder(cx, floorY + 0.31f * scale, cz, 0.21f * scale, 0.02f * scale, 12, TINT_SOIL.first, TINT_SOIL.second, TINT_SOIL.third, TextureAtlasBuilder.MAT_MUD_SOIL)
        // Woody central trunk & 3 branching leafy clusters
        mesh.addTaperedCylinder(cx, floorY + 0.31f * scale, cz, 0.036f * scale, 0.020f * scale, 0.30f * scale, 8, 0.42f, 0.30f, 0.20f, TextureAtlasBuilder.MAT_BARK_PINE)
        mesh.addRoundedDome(cx, floorY + 0.36f * scale, cz, 0.29f * scale, 0.24f * scale, 0.29f * scale, 4, 12, 0.88f, 0.94f, 0.84f, TextureAtlasBuilder.TILE_FOLIAGE)
        mesh.addRoundedDome(cx + 0.11f * scale, floorY + 0.47f * scale, cz - 0.07f * scale, 0.17f * scale, 0.18f * scale, 0.17f * scale, 3, 10, 0.95f, 1.0f, 0.88f, TextureAtlasBuilder.TILE_FOLIAGE)
        mesh.addRoundedDome(cx - 0.10f * scale, floorY + 0.45f * scale, cz + 0.09f * scale, 0.16f * scale, 0.17f * scale, 0.16f * scale, 3, 10, 0.92f, 0.98f, 0.86f, TextureAtlasBuilder.TILE_FOLIAGE)
        colliders.add(Aabb(cx - 0.24f * scale, floorY, cz - 0.24f * scale, cx + 0.24f * scale, floorY + 0.72f * scale, cz + 0.24f * scale))
    }

    fun addBookRow(
        mesh: MultiMaterialMeshBuilder,
        minX: Float, shelfTopY: Float, zBack: Float, zFront: Float,
        count: Int, seedOffset: Int = 0
    ) {
        val palette = listOf(
            Triple(0.58f, 0.16f, 0.16f),
            Triple(0.18f, 0.34f, 0.24f),
            Triple(0.32f, 0.20f, 0.36f),
            Triple(0.56f, 0.38f, 0.18f),
            Triple(0.18f, 0.26f, 0.42f)
        )
        var curX = minX
        for (i in 0 until count) {
            val w = 0.042f + ((i + seedOffset) % 3) * 0.016f
            val h = 0.22f + ((i * 7 + seedOffset) % 4) * 0.032f
            val col = palette[(i + seedOffset) % palette.size]
            val z0 = zBack + ((i * 3) % 2) * 0.025f
            mesh.addChamferedBox(curX, shelfTopY, z0, curX + w, shelfTopY + h, zFront, 0.004f, col.first, col.second, col.third, TextureAtlasBuilder.TILE_FABRIC_SOFA)
            // Tiny gold spine band
            mesh.addBox(curX + 0.003f, shelfTopY + h * 0.74f, zFront - 0.005f, curX + w - 0.003f, shelfTopY + h * 0.80f, zFront + 0.004f, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
            curX += w + 0.008f
        }
    }
}
