package com.example.game.world

import com.example.game.model.Aabb
import com.example.game.model.Vec3
import com.example.game.render.MultiMaterialMeshBuilder
import com.example.game.render.TextureAtlasBuilder
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Lightweight, high-craft 3D furniture builders for every room in the manor and the backyard.
 * Uses smooth-shaded low-poly lathe profiles, targeted chamfered hero surfaces, and crisp
 * layered trim panels while strictly capping vertex counts so mobile/emulator FPS stays smooth.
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
    private val TINT_TERRACOTTA = Triple(0.74f, 0.40f, 0.26f)
    private val TINT_SOIL = Triple(0.28f, 0.20f, 0.15f)
    private val TINT_GLASS_DARK = Triple(0.08f, 0.10f, 0.13f)
    private val TINT_COPPER = Triple(0.78f, 0.45f, 0.25f)
    private val TINT_SOFA_VELVET_PLUM = Triple(0.44f, 0.24f, 0.30f)

    // -------------------------------------------------------------------------
    // Shared lightweight detail primitives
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
        segments: Int = 6
    ) {
        val segs = segments.coerceIn(5, 6)
        val brassH = if (brassTip) minOf(0.055f, height * 0.11f) else 0f
        if (brassTip) {
            mesh.addTaperedCylinder(
                cx = cx, bottomY = bottomY, cz = cz,
                radiusBottom = radius * 0.56f, radiusTop = radius * 0.68f, height = brassH,
                segments = segs,
                r = TINT_AGED_BRASS.first, g = TINT_AGED_BRASS.second, b = TINT_AGED_BRASS.third,
                materialId = TextureAtlasBuilder.TILE_METAL
            )
        }
        val y0 = brassH
        val h = (height - brassH).coerceAtLeast(0.08f)
        // Smooth-shaded 4-ring Victorian baluster silhouette (vs old 10-ring x 10-seg)
        val profile = listOf(
            (radius * 0.66f) to y0,
            (radius * 0.54f) to (y0 + h * 0.20f),
            (radius * 1.00f) to (y0 + h * 0.58f),
            (radius * 0.72f) to (y0 + h * 0.80f),
            (radius * 1.02f) to (y0 + h)
        )
        mesh.bucket(matId).addLatheProfile(
            cx = cx, bottomY = bottomY, cz = cz,
            profile = profile,
            segments = segs,
            r = tint.first, g = tint.second, b = tint.third,
            capBottom = !brassTip, capTop = false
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
        val bpMinX = minOf(faceX, faceX + outDirX * 0.014f)
        val bpMaxX = maxOf(faceX, faceX + outDirX * 0.014f)
        mesh.addBox(bpMinX, centerY - handleH * 0.62f, centerZ - 0.022f, bpMaxX, centerY + handleH * 0.62f, centerZ + 0.022f, TINT_AGED_BRASS.first, TINT_AGED_BRASS.second, TINT_AGED_BRASS.third, TextureAtlasBuilder.TILE_METAL)
        val gx0 = minOf(faceX + outDirX * 0.022f, faceX + outDirX * 0.044f)
        val gx1 = maxOf(faceX + outDirX * 0.022f, faceX + outDirX * 0.044f)
        mesh.addBox(gx0, centerY - handleH * 0.42f, centerZ - 0.010f, gx1, centerY + handleH * 0.42f, centerZ + 0.010f, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
    }

    fun addBrassHandleHorizontalZ(
        mesh: MultiMaterialMeshBuilder,
        centerX: Float,
        centerY: Float,
        faceZ: Float,
        outDirZ: Float,
        handleW: Float = 0.14f
    ) {
        val bp0 = minOf(faceZ, faceZ + outDirZ * 0.014f)
        val bp1 = maxOf(faceZ, faceZ + outDirZ * 0.014f)
        mesh.addBox(centerX - handleW * 0.60f, centerY - 0.020f, bp0, centerX + handleW * 0.60f, centerY + 0.020f, bp1, TINT_AGED_BRASS.first, TINT_AGED_BRASS.second, TINT_AGED_BRASS.third, TextureAtlasBuilder.TILE_METAL)
        val gz0 = minOf(faceZ + outDirZ * 0.022f, faceZ + outDirZ * 0.044f)
        val gz1 = maxOf(faceZ + outDirZ * 0.022f, faceZ + outDirZ * 0.044f)
        mesh.addBox(centerX - handleW * 0.40f, centerY - 0.010f, gz0, centerX + handleW * 0.40f, centerY + 0.010f, gz1, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
    }

    private fun addKeyhole(mesh: MultiMaterialMeshBuilder, faceX: Float, cy: Float, cz: Float, outDirX: Float) {
        val x0 = minOf(faceX, faceX + outDirX * 0.012f)
        val x1 = maxOf(faceX, faceX + outDirX * 0.012f)
        mesh.addBox(x0, cy - 0.032f, cz - 0.016f, x1, cy + 0.032f, cz + 0.016f, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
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
        // Beveled overhanging countertop + crisp under-lip molding
        mesh.addChamferedBox(
            minX - 0.024f, maxY - 0.044f, minZ - 0.024f,
            maxX + 0.024f, maxY, maxZ + 0.024f,
            bevel = 0.011f,
            r = topTint.first, g = topTint.second, b = topTint.third,
            materialId = topTile
        )
        mesh.addBox(minX - 0.012f, maxY - 0.062f, minZ - 0.012f, maxX + 0.012f, maxY - 0.040f, maxZ + 0.012f, trimTint.first, trimTint.second, trimTint.third, bodyTile)
        // Recessed stepped plinth base + outer molding shoe
        mesh.addBox(minX - 0.009f, minY + 0.002f, minZ - 0.009f, maxX + 0.009f, minY + 0.048f, maxZ + 0.009f, trimTint.first, trimTint.second, trimTint.third, bodyTile)

        val wallBot = minY + 0.044f
        val wallTop = maxY - 0.049f
        val panelTintR = (bodyTint.first * 0.92f).coerceIn(0f, 1f)
        val panelTintG = (bodyTint.second * 0.90f).coerceIn(0f, 1f)
        val panelTintB = (bodyTint.third * 0.88f).coerceIn(0f, 1f)

        when (openFace) {
            "WEST" -> {
                mesh.addBox(maxX - wallT, wallBot, minZ + 0.003f, maxX - 0.003f, wallTop, maxZ - 0.003f, bodyTint.first, bodyTint.second, bodyTint.third, bodyTile)
                mesh.addBox(minX + 0.003f, wallBot, minZ + 0.003f, maxX - wallT - 0.002f, wallTop, minZ + wallT, bodyTint.first, bodyTint.second, bodyTint.third, bodyTile)
                mesh.addBox(minX + 0.003f, wallBot, maxZ - wallT, maxX - wallT - 0.002f, wallTop, maxZ - 0.003f, bodyTint.first, bodyTint.second, bodyTint.third, bodyTile)
                mesh.addBox(minX - 0.006f, wallBot, minZ - 0.006f, minX + 0.038f, wallTop, minZ + 0.036f, trimTint.first, trimTint.second, trimTint.third, bodyTile)
                mesh.addBox(minX - 0.006f, wallBot, maxZ - 0.036f, minX + 0.038f, wallTop, maxZ + 0.006f, trimTint.first, trimTint.second, trimTint.third, bodyTile)
                if (maxX - minX > 0.36f && wallTop - wallBot > 0.30f) {
                    mesh.addBox(minX + 0.08f, wallBot + 0.06f, minZ - 0.008f, maxX - 0.08f, wallTop - 0.06f, minZ + 0.008f, panelTintR, panelTintG, panelTintB, bodyTile)
                    mesh.addBox(minX + 0.08f, wallBot + 0.06f, maxZ - 0.008f, maxX - 0.08f, wallTop - 0.06f, maxZ + 0.008f, panelTintR, panelTintG, panelTintB, bodyTile)
                }
            }
            "EAST" -> {
                mesh.addBox(minX + 0.003f, wallBot, minZ + 0.003f, minX + wallT, wallTop, maxZ - 0.003f, bodyTint.first, bodyTint.second, bodyTint.third, bodyTile)
                mesh.addBox(minX + wallT + 0.002f, wallBot, minZ + 0.003f, maxX - 0.003f, wallTop, minZ + wallT, bodyTint.first, bodyTint.second, bodyTint.third, bodyTile)
                mesh.addBox(minX + wallT + 0.002f, wallBot, maxZ - wallT, maxX - 0.003f, wallTop, maxZ - 0.003f, bodyTint.first, bodyTint.second, bodyTint.third, bodyTile)
                mesh.addBox(maxX - 0.038f, wallBot, minZ - 0.006f, maxX + 0.006f, wallTop, minZ + 0.036f, trimTint.first, trimTint.second, trimTint.third, bodyTile)
                mesh.addBox(maxX - 0.038f, wallBot, maxZ - 0.036f, maxX + 0.006f, wallTop, maxZ + 0.006f, trimTint.first, trimTint.second, trimTint.third, bodyTile)
                if (maxX - minX > 0.36f && wallTop - wallBot > 0.30f) {
                    mesh.addBox(minX + 0.08f, wallBot + 0.06f, minZ - 0.008f, maxX - 0.08f, wallTop - 0.06f, minZ + 0.008f, panelTintR, panelTintG, panelTintB, bodyTile)
                    mesh.addBox(minX + 0.08f, wallBot + 0.06f, maxZ - 0.008f, maxX - 0.08f, wallTop - 0.06f, maxZ + 0.008f, panelTintR, panelTintG, panelTintB, bodyTile)
                }
            }
            "SOUTH" -> {
                mesh.addBox(minX + 0.003f, wallBot, minZ + 0.003f, maxX - 0.003f, wallTop, minZ + wallT, bodyTint.first, bodyTint.second, bodyTint.third, bodyTile)
                mesh.addBox(minX + 0.003f, wallBot, minZ + wallT + 0.002f, minX + wallT, wallTop, maxZ - 0.003f, bodyTint.first, bodyTint.second, bodyTint.third, bodyTile)
                mesh.addBox(maxX - wallT, wallBot, minZ + wallT + 0.002f, maxX - 0.003f, wallTop, maxZ - 0.003f, bodyTint.first, bodyTint.second, bodyTint.third, bodyTile)
                mesh.addBox(minX - 0.006f, wallBot, maxZ - 0.038f, minX + 0.036f, wallTop, maxZ + 0.006f, trimTint.first, trimTint.second, trimTint.third, bodyTile)
                mesh.addBox(maxX - 0.036f, wallBot, maxZ - 0.038f, maxX + 0.006f, wallTop, maxZ + 0.006f, trimTint.first, trimTint.second, trimTint.third, bodyTile)
                if (maxZ - minZ > 0.36f && wallTop - wallBot > 0.30f) {
                    mesh.addBox(minX - 0.008f, wallBot + 0.06f, minZ + 0.08f, minX + 0.008f, wallTop - 0.06f, maxZ - 0.08f, panelTintR, panelTintG, panelTintB, bodyTile)
                    mesh.addBox(maxX - 0.008f, wallBot + 0.06f, minZ + 0.08f, maxX + 0.008f, wallTop - 0.06f, maxZ - 0.08f, panelTintR, panelTintG, panelTintB, bodyTile)
                }
            }
            else -> { // "NORTH"
                mesh.addBox(minX + 0.003f, wallBot, maxZ - wallT, maxX - 0.003f, wallTop, maxZ - 0.003f, bodyTint.first, bodyTint.second, bodyTint.third, bodyTile)
                mesh.addBox(minX + 0.003f, wallBot, minZ + 0.003f, minX + wallT, wallTop, maxZ - wallT - 0.002f, bodyTint.first, bodyTint.second, bodyTint.third, bodyTile)
                mesh.addBox(maxX - wallT, wallBot, minZ + 0.003f, maxX - 0.003f, wallTop, maxZ - wallT - 0.002f, bodyTint.first, bodyTint.second, bodyTint.third, bodyTile)
                mesh.addBox(minX - 0.006f, wallBot, minZ - 0.006f, minX + 0.036f, wallTop, minZ + 0.038f, trimTint.first, trimTint.second, trimTint.third, bodyTile)
                mesh.addBox(maxX - 0.036f, wallBot, minZ - 0.006f, maxX + 0.006f, wallTop, minZ + 0.038f, trimTint.first, trimTint.second, trimTint.third, bodyTile)
                if (maxZ - minZ > 0.36f && wallTop - wallBot > 0.30f) {
                    mesh.addBox(minX - 0.008f, wallBot + 0.06f, minZ + 0.08f, minX + 0.008f, wallTop - 0.06f, maxZ - 0.08f, panelTintR, panelTintG, panelTintB, bodyTile)
                    mesh.addBox(maxX - 0.008f, wallBot + 0.06f, minZ + 0.08f, maxX + 0.008f, wallTop - 0.06f, maxZ - 0.08f, panelTintR, panelTintG, panelTintB, bodyTile)
                }
            }
        }
        if (midShelfY != null) {
            mesh.addBox(
                minX + wallT + 0.003f, midShelfY - 0.02f, minZ + wallT + 0.003f,
                maxX - wallT - 0.003f, midShelfY + 0.02f, maxZ - wallT - 0.003f,
                trimTint.first, trimTint.second, trimTint.third, bodyTile
            )
        }
        colliders.add(Aabb(minX, minY, minZ, maxX, maxY, maxZ))
    }

    // -------------------------------------------------------------------------
    // 2. Victorian Dining, Study & Patio Chairs
    // -------------------------------------------------------------------------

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
        cushionTint: Triple<Float, Float, Float> = Triple(0.68f, 0.22f, 0.22f),
        withCushion: Boolean = true,
        scale: Float = 1f
    ) {
        val hw = 0.22f * scale
        val hd = 0.22f * scale
        val seatY = floorY + 0.44f * scale
        val seatThick = 0.044f * scale
        val legH = 0.42f * scale
        val backTopY = floorY + 1.00f * scale

        // Seat frame + dark under-apron skirt
        mesh.addBox(cx - hw, seatY - seatThick, cz - hd, cx + hw, seatY + 0.012f * scale, cz + hd, frameTint.first, frameTint.second, frameTint.third, woodMatId)
        mesh.addBox(cx - hw * 0.86f, seatY - seatThick - 0.036f * scale, cz - hd * 0.86f, cx + hw * 0.86f, seatY - seatThick + 0.004f, cz + hd * 0.86f, legTint.first, legTint.second, legTint.third, TextureAtlasBuilder.TILE_MAHOGANY)

        // Plush upholstered cushion (single beveled hero piece)
        if (withCushion) {
            mesh.addChamferedBox(
                cx - hw * 0.85f, seatY + 0.004f, cz - hd * 0.85f,
                cx + hw * 0.85f, seatY + 0.056f * scale, cz + hd * 0.85f,
                bevel = 0.020f * scale,
                r = cushionTint.first, g = cushionTint.second, b = cushionTint.third,
                materialId = TextureAtlasBuilder.TILE_FABRIC_SOFA
            )
        }

        // 4 tapered turned legs + H-frame stretchers
        val legOff = 0.165f * scale
        for (fx in listOf(-legOff, legOff)) {
            for (fz in listOf(-legOff, legOff)) {
                mesh.addTaperedCylinder(
                    cx + fx, floorY, cz + fz,
                    0.016f * scale, 0.027f * scale, legH, 6,
                    legTint.first, legTint.second, legTint.third, TextureAtlasBuilder.TILE_MAHOGANY
                )
            }
        }
        val stretcherY = floorY + 0.16f * scale
        mesh.addBox(cx - legOff, stretcherY - 0.012f * scale, cz - legOff - 0.011f * scale, cx + legOff, stretcherY + 0.012f * scale, cz - legOff + 0.011f * scale, legTint.first, legTint.second, legTint.third, TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addBox(cx - legOff, stretcherY - 0.012f * scale, cz + legOff - 0.011f * scale, cx + legOff, stretcherY + 0.012f * scale, cz + legOff + 0.011f * scale, legTint.first, legTint.second, legTint.third, TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addBox(cx - 0.012f * scale, stretcherY - 0.012f * scale, cz - legOff, cx + 0.012f * scale, stretcherY + 0.012f * scale, cz + legOff, legTint.first, legTint.second, legTint.third, TextureAtlasBuilder.TILE_MAHOGANY)

        // Reclined stiles, arched carved crest rail, mid rail & 3 vertical balusters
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
                mesh.addBox(cx + topBack - 0.024f * scale, backTopY - 0.008f, cz + sz - 0.024f * scale, cx + topBack + 0.024f * scale, backTopY + 0.036f * scale, cz + sz + 0.024f * scale, TINT_AGED_BRASS.first, TINT_AGED_BRASS.second, TINT_AGED_BRASS.third, TextureAtlasBuilder.TILE_METAL)
            }
            mesh.addOrientedBox(cx + baseBack * 1.04f, seatY + 0.13f * scale, cz, 0.016f * scale, 0.022f * scale, 0.175f * scale, rollDeg = -leanDeg, r = frameTint.first, g = frameTint.second, b = frameTint.third, materialId = woodMatId)
            mesh.addBox(cx + topBack - 0.022f * scale, backTopY - 0.088f * scale, cz - 0.195f * scale, cx + topBack + 0.022f * scale, backTopY + 0.010f * scale, cz + 0.195f * scale, frameTint.first, frameTint.second, frameTint.third, woodMatId)
            mesh.addBox(cx + topBack - 0.024f * scale, backTopY - 0.008f * scale, cz - 0.115f * scale, cx + topBack + 0.024f * scale, backTopY + 0.036f * scale, cz + 0.115f * scale, legTint.first, legTint.second, legTint.third, TextureAtlasBuilder.TILE_MAHOGANY)
            for (spIdx in -1..1) {
                val sz = spIdx * 0.095f * scale
                val halfW = if (spIdx == 0) 0.036f * scale else 0.014f * scale
                val spMat = if (spIdx == 0 && withCushion) TextureAtlasBuilder.TILE_FABRIC_SOFA else woodMatId
                val spCol = if (spIdx == 0 && withCushion) cushionTint else frameTint
                mesh.addOrientedBox(cx + (baseBack + topBack) * 0.50f, seatY + 0.31f * scale, cz + sz, 0.013f * scale, 0.18f * scale, halfW, rollDeg = -leanDeg, r = spCol.first, g = spCol.second, b = spCol.third, materialId = spMat)
            }
        } else {
            for (sx in listOf(-0.175f * scale, 0.175f * scale)) {
                mesh.addOrientedBox(cx + sx, stileMidY, cz + (baseBack + topBack) * 0.5f, 0.022f * scale, stileH, 0.022f * scale, pitchDeg = leanDeg, r = legTint.first, g = legTint.second, b = legTint.third, materialId = TextureAtlasBuilder.TILE_MAHOGANY)
                mesh.addBox(cx + sx - 0.024f * scale, backTopY - 0.008f, cz + topBack - 0.024f * scale, cx + sx + 0.024f * scale, backTopY + 0.036f * scale, cz + topBack + 0.024f * scale, TINT_AGED_BRASS.first, TINT_AGED_BRASS.second, TINT_AGED_BRASS.third, TextureAtlasBuilder.TILE_METAL)
            }
            mesh.addOrientedBox(cx, seatY + 0.13f * scale, cz + baseBack * 1.04f, 0.175f * scale, 0.022f * scale, 0.016f * scale, pitchDeg = leanDeg, r = frameTint.first, g = frameTint.second, b = frameTint.third, materialId = woodMatId)
            mesh.addBox(cx - 0.195f * scale, backTopY - 0.088f * scale, cz + topBack - 0.022f * scale, cx + 0.195f * scale, backTopY + 0.010f * scale, cz + topBack + 0.022f * scale, frameTint.first, frameTint.second, frameTint.third, woodMatId)
            mesh.addBox(cx - 0.115f * scale, backTopY - 0.008f * scale, cz + topBack - 0.024f * scale, cx + 0.115f * scale, backTopY + 0.036f * scale, cz + topBack + 0.024f * scale, legTint.first, legTint.second, legTint.third, TextureAtlasBuilder.TILE_MAHOGANY)
            for (spIdx in -1..1) {
                val sx = spIdx * 0.095f * scale
                val halfW = if (spIdx == 0) 0.036f * scale else 0.014f * scale
                val spMat = if (spIdx == 0 && withCushion) TextureAtlasBuilder.TILE_FABRIC_SOFA else woodMatId
                val spCol = if (spIdx == 0 && withCushion) cushionTint else frameTint
                mesh.addOrientedBox(cx + sx, seatY + 0.31f * scale, cz + (baseBack + topBack) * 0.50f, halfW, 0.18f * scale, 0.013f * scale, pitchDeg = leanDeg, r = spCol.first, g = spCol.second, b = spCol.third, materialId = spMat)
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
        cushionTint: Triple<Float, Float, Float> = Triple(0.68f, 0.22f, 0.22f)
    ) {
        val topY = floorY + 0.76f
        val hw = w * 0.5f
        val hd = d * 0.5f
        mesh.addChamferedBox(
            cx - hw, topY - 0.056f, cz - hd,
            cx + hw, topY, cz + hd,
            bevel = 0.018f,
            r = TINT_OAK_WOOD.first, g = TINT_OAK_WOOD.second, b = TINT_OAK_WOOD.third,
            materialId = TextureAtlasBuilder.MAT_OAK_FURNITURE
        )
        val apronInset = 0.075f
        mesh.addBox(cx - hw + apronInset, topY - 0.132f, cz - hd + apronInset, cx + hw - apronInset, topY - 0.052f, cz + hd - apronInset, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        colliders.add(Aabb(cx - hw, topY - 0.07f, cz - hd, cx + hw, topY, cz + hd))

        val lx = hw - 0.105f
        val lz = hd - 0.105f
        for (sx in listOf(-1f, 1f)) {
            for (sz in listOf(-1f, 1f)) {
                val px = cx + sx * lx
                val pz = cz + sz * lz
                mesh.addBox(px - 0.052f, topY - 0.145f, pz - 0.052f, px + 0.052f, topY - 0.052f, pz + 0.052f, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
                addTurnedLeg(mesh, px, floorY, pz, height = 0.625f, radius = 0.046f, matId = TextureAtlasBuilder.TILE_MAHOGANY, tint = TINT_DARK_WOOD, brassTip = true, segments = 6)
            }
        }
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
        val topProfile = listOf(
            (radius * 0.84f) to 0.0f,
            (radius * 0.86f) to 0.044f,
            (radius * 1.00f) to 0.068f,
            (radius * 0.96f) to 0.105f
        )
        mesh.bucket(TextureAtlasBuilder.MAT_OAK_FURNITURE).addLatheProfile(
            cx, topY - 0.105f, cz, topProfile, segments = 12,
            r = TINT_OAK_WOOD.first, g = TINT_OAK_WOOD.second, b = TINT_OAK_WOOD.third,
            capBottom = true, capTop = true
        ) { ring, _ ->
            if (ring <= 1) TINT_DARK_WOOD else TINT_OAK_WOOD
        }

        val colProfile = listOf(
            (radius * 0.24f).coerceAtLeast(0.08f) to 0.06f,
            (radius * 0.12f).coerceAtLeast(0.045f) to 0.22f,
            (radius * 0.21f).coerceAtLeast(0.075f) to 0.38f,
            (radius * 0.11f).coerceAtLeast(0.042f) to 0.58f,
            (radius * 0.22f).coerceAtLeast(0.08f) to 0.685f
        )
        mesh.bucket(TextureAtlasBuilder.TILE_MAHOGANY).addLatheProfile(
            cx, floorY, cz, colProfile, segments = 8,
            r = TINT_WARM_WOOD.first, g = TINT_WARM_WOOD.second, b = TINT_WARM_WOOD.third,
            capBottom = true, capTop = false
        )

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
            mesh.addBox(
                cx + dirX * footLen * 0.88f - 0.036f, floorY, cz + dirZ * footLen * 0.88f - 0.036f,
                cx + dirX * footLen * 0.88f + 0.036f, floorY + 0.042f, cz + dirZ * footLen * 0.88f + 0.036f,
                TINT_AGED_BRASS.first, TINT_AGED_BRASS.second, TINT_AGED_BRASS.third, TextureAtlasBuilder.TILE_METAL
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

        for (lx in listOf(minX + 0.11f, maxX - 0.11f)) {
            for (lz in listOf(minZ + 0.11f, maxZ - 0.11f)) {
                mesh.addTaperedCylinder(lx, floorY, lz, 0.032f, 0.048f, 0.12f, 6, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
            }
        }
        mesh.addBox(minX, floorY + 0.105f, minZ, maxX, floorY + 0.265f, maxZ, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addBox(minX + 0.018f, floorY + 0.256f, minZ + 0.018f, maxX - 0.018f, floorY + 0.40f, maxZ - 0.018f, tint.first, tint.second, tint.third, TextureAtlasBuilder.TILE_FABRIC_SOFA)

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

                mesh.addChamferedBox(backMinX, floorY + 0.39f, minZ + 0.01f, backMaxX, floorY + 0.94f, maxZ - 0.01f, bevel = 0.055f, r = tint.first, g = tint.second, b = tint.third, materialId = TextureAtlasBuilder.TILE_FABRIC_SOFA)
                val armStartX = if (facing == "WEST") minX else backMaxX + 0.004f
                val armEndX = if (facing == "WEST") backMinX - 0.004f else maxX
                mesh.addChamferedBox(armStartX, floorY + 0.264f, minZ, armEndX, floorY + 0.65f, minZ + armW, bevel = 0.042f, r = tint.first, g = tint.second, b = tint.third, materialId = TextureAtlasBuilder.TILE_FABRIC_SOFA)
                mesh.addChamferedBox(armStartX, floorY + 0.264f, maxZ - armW, armEndX, floorY + 0.65f, maxZ, bevel = 0.042f, r = tint.first, g = tint.second, b = tint.third, materialId = TextureAtlasBuilder.TILE_FABRIC_SOFA)
                val capX0 = frontFaceX - 0.012f
                val capX1 = frontFaceX + 0.012f
                mesh.addBox(capX0, floorY + 0.29f, minZ + 0.025f, capX1, floorY + 0.60f, minZ + armW - 0.025f, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
                mesh.addBox(capX0, floorY + 0.29f, maxZ - armW + 0.025f, capX1, floorY + 0.60f, maxZ - 0.025f, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)

                val usableZ = (sz - armW * 2f) / cushions
                for (cIdx in 0 until cushions) {
                    val cz0 = minZ + armW + cIdx * usableZ + 0.012f
                    val cz1 = cz0 + usableZ - 0.024f
                    mesh.addChamferedBox(frontMinX, floorY + 0.392f, cz0, frontMaxX, floorY + 0.505f, cz1, bevel = 0.036f, r = tint.first, g = tint.second, b = tint.third, materialId = TextureAtlasBuilder.TILE_FABRIC_SOFA)
                }
                val px = if (facing == "WEST") backMinX - 0.14f else backMaxX + 0.14f
                mesh.addOrientedBox(px, floorY + 0.62f, minZ + armW + 0.19f, 0.06f, 0.16f, 0.16f, yawDeg = 22f, rollDeg = if (facing == "WEST") 18f else -18f, r = TINT_PILLOW.first, g = TINT_PILLOW.second, b = TINT_PILLOW.third, materialId = TextureAtlasBuilder.MAT_BED_LINEN)
                if (cushions >= 2) {
                    mesh.addOrientedBox(px, floorY + 0.62f, maxZ - armW - 0.19f, 0.06f, 0.16f, 0.16f, yawDeg = -18f, rollDeg = if (facing == "WEST") 18f else -18f, r = TINT_PILLOW.first * 0.94f, g = TINT_PILLOW.second * 0.90f, b = TINT_PILLOW.third * 0.86f, materialId = TextureAtlasBuilder.MAT_BED_LINEN)
                }
            }
            else -> {
                val backMinZ = if (facing == "NORTH") maxZ - backT else minZ
                val backMaxZ = if (facing == "NORTH") maxZ else minZ + backT
                val frontMinZ = if (facing == "NORTH") minZ + 0.04f else minZ + backT + 0.005f
                val frontMaxZ = if (facing == "NORTH") maxZ - backT - 0.005f else maxZ - 0.04f
                val frontFaceZ = if (facing == "NORTH") minZ + 0.004f else maxZ - 0.004f

                mesh.addChamferedBox(minX + 0.01f, floorY + 0.39f, backMinZ, maxX - 0.01f, floorY + 0.94f, backMaxZ, bevel = 0.055f, r = tint.first, g = tint.second, b = tint.third, materialId = TextureAtlasBuilder.TILE_FABRIC_SOFA)
                val armStartZ = if (facing == "NORTH") minZ else backMaxZ + 0.004f
                val armEndZ = if (facing == "NORTH") backMinZ - 0.004f else maxZ
                mesh.addChamferedBox(minX, floorY + 0.264f, armStartZ, minX + armW, floorY + 0.65f, armEndZ, bevel = 0.042f, r = tint.first, g = tint.second, b = tint.third, materialId = TextureAtlasBuilder.TILE_FABRIC_SOFA)
                mesh.addChamferedBox(maxX - armW, floorY + 0.264f, armStartZ, maxX, floorY + 0.65f, armEndZ, bevel = 0.042f, r = tint.first, g = tint.second, b = tint.third, materialId = TextureAtlasBuilder.TILE_FABRIC_SOFA)
                val capZ0 = frontFaceZ - 0.012f
                val capZ1 = frontFaceZ + 0.012f
                mesh.addBox(minX + 0.025f, floorY + 0.29f, capZ0, minX + armW - 0.025f, floorY + 0.60f, capZ1, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
                mesh.addBox(maxX - armW + 0.025f, floorY + 0.29f, capZ0, maxX - 0.025f, floorY + 0.60f, capZ1, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)

                val usableX = (sx - armW * 2f) / cushions
                for (cIdx in 0 until cushions) {
                    val cx0 = minX + armW + cIdx * usableX + 0.012f
                    val cx1 = cx0 + usableX - 0.024f
                    mesh.addChamferedBox(cx0, floorY + 0.392f, frontMinZ, cx1, floorY + 0.505f, frontMaxZ, bevel = 0.036f, r = tint.first, g = tint.second, b = tint.third, materialId = TextureAtlasBuilder.TILE_FABRIC_SOFA)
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
    // 5. Victorian Double-Door Wardrobes & Armoires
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

        for (fx in listOf(minX + 0.06f, maxX - 0.06f)) {
            for (fz in listOf(minZ + 0.06f, maxZ - 0.06f)) {
                mesh.addBox(fx - 0.07f, minY, fz - 0.07f, fx + 0.07f, minY + 0.10f, fz + 0.07f, panelTint.first, panelTint.second, panelTint.third, TextureAtlasBuilder.TILE_MAHOGANY)
            }
        }
        mesh.addBox(minX - 0.02f, minY + 0.06f, minZ - 0.02f, maxX + 0.02f, minY + 0.17f, maxZ + 0.02f, panelTint.first, panelTint.second, panelTint.third, TextureAtlasBuilder.TILE_MAHOGANY)

        val bodyBot = minY + 0.16f
        val bodyTop = maxY - 0.16f
        mesh.addBox(minX, bodyBot, minZ, maxX, bodyTop, maxZ, bodyTint.first, bodyTint.second, bodyTint.third, TextureAtlasBuilder.TILE_MAHOGANY)
        // Deep crown cornice + pediment crest
        mesh.addBox(minX - 0.032f, bodyTop - 0.01f, minZ - 0.032f, maxX + 0.032f, bodyTop + 0.06f, maxZ + 0.032f, panelTint.first, panelTint.second, panelTint.third, TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addChamferedBox(minX - 0.056f, bodyTop + 0.05f, minZ - 0.056f, maxX + 0.056f, maxY + 0.04f, maxZ + 0.056f, 0.016f, panelTint.first, panelTint.second, panelTint.third, TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addBox(minX + sx * 0.24f, maxY + 0.02f, minZ + sz * 0.24f, maxX - sx * 0.24f, maxY + 0.11f, maxZ - sz * 0.24f, panelTint.first, panelTint.second, panelTint.third, TextureAtlasBuilder.TILE_MAHOGANY)

        val doorBot = bodyBot + 0.04f
        val doorTop = bodyTop - 0.04f
        val doorH = doorTop - doorBot
        when (frontFace) {
            "EAST", "WEST" -> {
                val outX = if (frontFace == "EAST") 1f else -1f
                val fx = if (frontFace == "EAST") maxX else minX
                val midZ = (minZ + maxZ) * 0.5f

                for (pz in listOf(minZ + 0.03f, maxZ - 0.03f)) {
                    mesh.addBox(minOf(fx, fx + outX * 0.024f), bodyBot, pz - 0.038f, maxOf(fx, fx + outX * 0.024f), bodyTop, pz + 0.038f, panelTint.first, panelTint.second, panelTint.third, TextureAtlasBuilder.TILE_MAHOGANY)
                }
                for (side in listOf(-1f, 1f)) {
                    val dz0 = if (side < 0f) minZ + 0.075f else midZ + 0.012f
                    val dz1 = if (side < 0f) midZ - 0.012f else maxZ - 0.075f
                    val dx0 = minOf(fx, fx + outX * 0.026f)
                    val dx1 = maxOf(fx, fx + outX * 0.026f)
                    mesh.addBox(dx0, doorBot, dz0, dx1, doorTop, dz1, (bodyTint.first * 1.04f).coerceAtMost(1f), (bodyTint.second * 1.02f).coerceAtMost(1f), bodyTint.third, TextureAtlasBuilder.MAT_OAK_FURNITURE)
                    val pz0 = dz0 + 0.06f
                    val pz1 = dz1 - 0.06f
                    val px0 = minOf(fx + outX * 0.020f, fx + outX * 0.040f)
                    val px1 = maxOf(fx + outX * 0.020f, fx + outX * 0.040f)
                    mesh.addBox(px0, doorBot + 0.08f, pz0, px1, doorBot + doorH * 0.38f, pz1, panelTint.first, panelTint.second, panelTint.third, TextureAtlasBuilder.TILE_MAHOGANY)
                    mesh.addBox(px0, doorBot + doorH * 0.44f, pz0, px1, doorTop - 0.09f, pz1, panelTint.first, panelTint.second, panelTint.third, TextureAtlasBuilder.TILE_MAHOGANY)
                    addBrassHandleVertical(mesh, fx + outX * 0.026f, midY, midZ + side * 0.068f, outX, handleH = 0.16f)
                }
                addKeyhole(mesh, fx + outX * 0.026f, midY - 0.14f, midZ + 0.068f, outX)
                mesh.addBox(minX + 0.12f, bodyBot + 0.14f, minZ - 0.010f, maxX - 0.12f, bodyTop - 0.14f, minZ + 0.010f, panelTint.first, panelTint.second, panelTint.third, TextureAtlasBuilder.TILE_MAHOGANY)
                mesh.addBox(minX + 0.12f, bodyBot + 0.14f, maxZ - 0.010f, maxX - 0.12f, bodyTop - 0.14f, maxZ + 0.010f, panelTint.first, panelTint.second, panelTint.third, TextureAtlasBuilder.TILE_MAHOGANY)
            }
            else -> {
                val outZ = if (frontFace == "SOUTH") 1f else -1f
                val fz = if (frontFace == "SOUTH") maxZ else minZ
                val midX = (minX + maxX) * 0.5f

                for (px in listOf(minX + 0.03f, maxX - 0.03f)) {
                    mesh.addBox(px - 0.038f, bodyBot, minOf(fz, fz + outZ * 0.024f), px + 0.038f, bodyTop, maxOf(fz, fz + outZ * 0.024f), panelTint.first, panelTint.second, panelTint.third, TextureAtlasBuilder.TILE_MAHOGANY)
                }
                for (side in listOf(-1f, 1f)) {
                    val dx0 = if (side < 0f) minX + 0.075f else midX + 0.012f
                    val dx1 = if (side < 0f) midX - 0.012f else maxX - 0.075f
                    val dz0 = minOf(fz, fz + outZ * 0.026f)
                    val dz1 = maxOf(fz, fz + outZ * 0.026f)
                    mesh.addBox(dx0, doorBot, dz0, dx1, doorTop, dz1, (bodyTint.first * 1.04f).coerceAtMost(1f), (bodyTint.second * 1.02f).coerceAtMost(1f), bodyTint.third, TextureAtlasBuilder.MAT_OAK_FURNITURE)
                    val px0 = dx0 + 0.06f
                    val px1 = dx1 - 0.06f
                    val pz0 = minOf(fz + outZ * 0.020f, fz + outZ * 0.040f)
                    val pz1 = maxOf(fz + outZ * 0.020f, fz + outZ * 0.040f)
                    mesh.addBox(px0, doorBot + 0.08f, pz0, px1, doorBot + doorH * 0.38f, pz1, panelTint.first, panelTint.second, panelTint.third, TextureAtlasBuilder.TILE_MAHOGANY)
                    mesh.addBox(px0, doorBot + doorH * 0.44f, pz0, px1, doorTop - 0.09f, pz1, panelTint.first, panelTint.second, panelTint.third, TextureAtlasBuilder.TILE_MAHOGANY)
                    addBrassHandleHorizontalZ(mesh, midX + side * 0.068f, midY, fz + outZ * 0.026f, outZ, handleW = 0.04f)
                }
            }
        }
        val box = Aabb(minX, minY, minZ, maxX, maxY, maxZ)
        colliders.add(box)
        losBlockers.add(box)
    }

    // -------------------------------------------------------------------------
    // 6. Industrial Louvered Steel Cellar Locker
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

        for (fx in listOf(minX + 0.05f, maxX - 0.05f)) {
            for (fz in listOf(minZ + 0.05f, maxZ - 0.05f)) {
                mesh.addBox(fx - 0.04f, minY, fz - 0.04f, fx + 0.04f, minY + 0.12f, fz + 0.04f, TINT_IRON.first, TINT_IRON.second, TINT_IRON.third, TextureAtlasBuilder.TILE_METAL)
            }
        }
        mesh.addBox(minX, minY + 0.10f, minZ, maxX, maxY - 0.10f, maxZ, steelR, steelG, steelB, TextureAtlasBuilder.TILE_METAL)
        mesh.addBox(minX - 0.01f, maxY - 0.11f, minZ - 0.01f, maxX + 0.01f, maxY + 0.02f, maxZ + 0.01f, trimR, trimG, trimB, TextureAtlasBuilder.TILE_METAL)

        for (side in listOf(-1f, 1f)) {
            val dz0 = if (side < 0f) minZ + 0.05f else midZ + 0.015f
            val dz1 = if (side < 0f) midZ - 0.015f else maxZ - 0.05f
            val dcZ = (dz0 + dz1) * 0.5f
            mesh.addBox(maxX - 0.008f, minY + 0.14f, dz0, maxX + 0.024f, maxY - 0.14f, dz1, (steelR * 1.06f).coerceAtMost(1f), (steelG * 1.06f).coerceAtMost(1f), (steelB * 1.06f).coerceAtMost(1f), TextureAtlasBuilder.TILE_METAL)
            for (ly in listOf(maxY - 0.34f, maxY - 0.43f, minY + 0.32f, minY + 0.41f)) {
                mesh.addBox(maxX + 0.020f, ly - 0.012f, dz0 + 0.10f, maxX + 0.036f, ly + 0.012f, dz1 - 0.10f, TINT_DARK_IRON.first, TINT_DARK_IRON.second, TINT_DARK_IRON.third, TextureAtlasBuilder.TILE_METAL)
            }
            mesh.addBox(maxX + 0.022f, maxY - 0.27f, dcZ - 0.06f, maxX + 0.032f, maxY - 0.22f, dcZ + 0.06f, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
            val handleZ = midZ + side * 0.085f
            mesh.addBox(maxX + 0.020f, (minY + maxY) * 0.5f - 0.10f, handleZ - 0.032f, maxX + 0.044f, (minY + maxY) * 0.5f + 0.10f, handleZ + 0.032f, TINT_CHROME.first, TINT_CHROME.second, TINT_CHROME.third, TextureAtlasBuilder.TILE_METAL)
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
        segments: Int = 10
    ) {
        val segs = segments.coerceIn(8, 10)
        val profile = listOf(
            endRadius to 0f,
            (endRadius * 0.42f + midRadius * 0.58f) to height * 0.25f,
            midRadius to height * 0.50f,
            (endRadius * 0.42f + midRadius * 0.58f) to height * 0.75f,
            endRadius to height,
            (endRadius * 0.88f) to (height - 0.035f)
        )
        mesh.bucket(TextureAtlasBuilder.MAT_OAK_FURNITURE).addLatheProfile(
            cx = cx, bottomY = bottomY, cz = cz,
            profile = profile, segments = segs,
            r = 0.68f, g = 0.46f, b = 0.29f,
            capBottom = false, capTop = true
        ) { ring, _ ->
            when {
                ring >= 5 -> Triple(0.46f, 0.31f, 0.20f)
                ring == 0 || ring == 4 -> Triple(0.56f, 0.38f, 0.24f)
                else -> Triple(0.72f, 0.49f, 0.31f)
            }
        }
        val hoopSpecs = listOf(
            0.12f to (endRadius * 0.84f + midRadius * 0.16f + 0.008f),
            0.50f to (midRadius + 0.008f),
            0.88f to (endRadius * 0.84f + midRadius * 0.16f + 0.008f)
        )
        for ((yf, rHoop) in hoopSpecs) {
            mesh.addCylinder(cx, bottomY + height * yf - 0.022f, cz, rHoop, 0.044f, segs, TINT_IRON.first, TINT_IRON.second, TINT_IRON.third, TextureAtlasBuilder.TILE_METAL)
        }
        mesh.addCylinder(cx + endRadius * 0.36f, bottomY + height - 0.035f, cz, 0.026f, 0.028f, 6, 0.52f, 0.36f, 0.22f, TextureAtlasBuilder.TILE_MAHOGANY)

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

        mesh.addBox(minX + proud, minY + proud, minZ + proud, maxX - proud, maxY - proud, maxZ - proud, tint.first, tint.second, tint.third, TextureAtlasBuilder.MAT_OAK_FURNITURE)
        for (px in listOf(minX, maxX - batten)) {
            for (pz in listOf(minZ, maxZ - batten)) {
                mesh.addBox(px, minY, pz, px + batten, maxY, pz + batten, battenTint.first, battenTint.second, battenTint.third, TextureAtlasBuilder.TILE_MAHOGANY)
            }
        }
        // Top & bottom rim bands
        for (ry in listOf(minY, maxY - batten)) {
            mesh.addBox(minX, ry, minZ, maxX, ry + batten, minZ + batten, battenTint.first, battenTint.second, battenTint.third, TextureAtlasBuilder.TILE_MAHOGANY)
            mesh.addBox(minX, ry, maxZ - batten, maxX, ry + batten, maxZ, battenTint.first, battenTint.second, battenTint.third, TextureAtlasBuilder.TILE_MAHOGANY)
            mesh.addBox(minX, ry, minZ + batten, minX + batten, ry + batten, maxZ - batten, battenTint.first, battenTint.second, battenTint.third, TextureAtlasBuilder.TILE_MAHOGANY)
            mesh.addBox(maxX - batten, ry, minZ + batten, maxX, ry + batten, maxZ - batten, battenTint.first, battenTint.second, battenTint.third, TextureAtlasBuilder.TILE_MAHOGANY)
        }
        val diagLenX = sqrt((sx - batten * 1.4f) * (sx - batten * 1.4f) + (sy - batten * 1.4f) * (sy - batten * 1.4f)) * 0.46f
        val diagAngleX = Math.toDegrees(kotlin.math.atan2((sy - batten * 1.4f).toDouble(), (sx - batten * 1.4f).toDouble())).toFloat()
        mesh.addOrientedBox(cx, cy, minZ + proud * 0.7f, diagLenX, batten * 0.46f, proud * 0.7f, rollDeg = diagAngleX, r = battenTint.first, g = battenTint.second, b = battenTint.third, materialId = TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addOrientedBox(cx, cy, maxZ - proud * 0.7f, diagLenX, batten * 0.46f, proud * 0.7f, rollDeg = -diagAngleX, r = battenTint.first, g = battenTint.second, b = battenTint.third, materialId = TextureAtlasBuilder.TILE_MAHOGANY)

        val diagLenZ = sqrt((sz - batten * 1.4f) * (sz - batten * 1.4f) + (sy - batten * 1.4f) * (sy - batten * 1.4f)) * 0.46f
        val diagAngleZ = Math.toDegrees(kotlin.math.atan2((sy - batten * 1.4f).toDouble(), (sz - batten * 1.4f).toDouble())).toFloat()
        mesh.addOrientedBox(minX + proud * 0.7f, cy, cz, proud * 0.7f, batten * 0.46f, diagLenZ, pitchDeg = diagAngleZ, r = battenTint.first, g = battenTint.second, b = battenTint.third, materialId = TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addOrientedBox(maxX - proud * 0.7f, cy, cz, proud * 0.7f, batten * 0.46f, diagLenZ, pitchDeg = -diagAngleZ, r = battenTint.first, g = battenTint.second, b = battenTint.third, materialId = TextureAtlasBuilder.TILE_MAHOGANY)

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

        for ((idx, fx) in listOf(minX + 0.12f, (minX + maxX) * 0.5f, maxX - 0.12f).withIndex()) {
            val isEnd = idx != 1
            mesh.addOrientedBox(fx, floorY + 0.22f, maxZ - 0.12f, 0.022f, 0.23f, 0.032f, pitchDeg = -8f, r = TINT_IRON.first, g = TINT_IRON.second, b = TINT_IRON.third, materialId = TextureAtlasBuilder.TILE_METAL)
            mesh.addOrientedBox(fx, floorY + 0.46f, minZ + 0.10f, 0.022f, 0.48f, 0.032f, pitchDeg = 12f, r = TINT_IRON.first, g = TINT_IRON.second, b = TINT_IRON.third, materialId = TextureAtlasBuilder.TILE_METAL)
            mesh.addBox(fx - 0.024f, seatY - 0.046f, minZ + 0.08f, fx + 0.024f, seatY - 0.008f, maxZ - 0.06f, TINT_IRON.first, TINT_IRON.second, TINT_IRON.third, TextureAtlasBuilder.TILE_METAL)
            if (isEnd) {
                mesh.addBox(fx - 0.020f, seatY - 0.02f, maxZ - 0.16f, fx + 0.020f, seatY + 0.22f, maxZ - 0.12f, TINT_IRON.first, TINT_IRON.second, TINT_IRON.third, TextureAtlasBuilder.TILE_METAL)
                mesh.addBox(fx - 0.032f, seatY + 0.21f, minZ + 0.12f, fx + 0.032f, seatY + 0.255f, maxZ - 0.10f, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
            }
        }
        mesh.addBox(minX + 0.12f, floorY + 0.22f, cz - 0.015f, maxX - 0.12f, floorY + 0.25f, cz + 0.015f, TINT_IRON.first, TINT_IRON.second, TINT_IRON.third, TextureAtlasBuilder.TILE_METAL)

        val seatSlats = 4
        val slatStep = (sz - 0.18f) / seatSlats
        for (i in 0 until seatSlats) {
            val z0 = minZ + 0.12f + i * slatStep + 0.008f
            val z1 = z0 + slatStep - 0.022f
            mesh.addBox(minX, seatY - 0.008f, z0, maxX, seatY + 0.026f, z1, TINT_OAK_WOOD.first, TINT_OAK_WOOD.second, TINT_OAK_WOOD.third, TextureAtlasBuilder.MAT_OAK_FURNITURE)
        }
        val backSlats = 3
        for (i in 0 until backSlats) {
            val t = i.toFloat() / (backSlats - 1)
            val sy = seatY + 0.15f + t * 0.33f
            val szPos = minZ + 0.13f - t * 0.08f
            mesh.addOrientedBox((minX + maxX) * 0.5f, sy, szPos, sx * 0.5f, 0.042f, 0.016f, pitchDeg = 12f, r = TINT_OAK_WOOD.first, g = TINT_OAK_WOOD.second, b = TINT_OAK_WOOD.third, materialId = TextureAtlasBuilder.MAT_OAK_FURNITURE)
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
        mesh.addOrientedBox(cx, axleY, cz, 0.68f, 0.032f, 0.032f, r = TINT_IRON.first, g = TINT_IRON.second, b = TINT_IRON.third, materialId = TextureAtlasBuilder.TILE_METAL)
        mesh.addOrientedBox(cx, axleY, cz, 0.42f, 0.086f, 0.086f, r = TINT_DARK_WOOD.first, g = TINT_DARK_WOOD.second, b = TINT_DARK_WOOD.third, materialId = TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addOrientedBox(cx - 0.41f, axleY, cz, 0.025f, 0.125f, 0.125f, r = TINT_IRON.first, g = TINT_IRON.second, b = TINT_IRON.third, materialId = TextureAtlasBuilder.TILE_METAL)
        mesh.addOrientedBox(cx + 0.41f, axleY, cz, 0.025f, 0.125f, 0.125f, r = TINT_IRON.first, g = TINT_IRON.second, b = TINT_IRON.third, materialId = TextureAtlasBuilder.TILE_METAL)
        for (i in -1..1) {
            mesh.addOrientedBox(cx + i * 0.12f, axleY, cz, 0.044f, 0.098f, 0.098f, r = 0.72f, g = 0.62f, b = 0.42f, materialId = TextureAtlasBuilder.TILE_FABRIC_SOFA)
        }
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

        // Preserves exact 0.42m open crawl gap under bed
        mesh.addBox(
            if (headOnWest) headMaxX - 0.002f else footMaxX - 0.002f, floorY + 0.42f, minZ + 0.04f,
            if (headOnWest) footMinX + 0.002f else headMinX + 0.002f, floorY + 0.555f, maxZ - 0.04f,
            TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY
        )
        val headMidX = (headMinX + headMaxX) * 0.5f
        val headFrontX = if (headOnWest) headMaxX else headMinX
        val outSign = if (headOnWest) 1f else -1f
        mesh.addBox(headMinX, floorY + 0.002f, minZ, headMaxX, floorY + 1.28f, maxZ, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        val pX0 = minOf(headFrontX - outSign * 0.01f, headFrontX + outSign * 0.032f)
        val pX1 = maxOf(headFrontX - outSign * 0.01f, headFrontX + outSign * 0.032f)
        mesh.addBox(pX0, floorY + 0.66f, minZ + 0.18f, pX1, floorY + 1.18f, midZ - 0.08f, panelTint.first, panelTint.second, panelTint.third, TextureAtlasBuilder.MAT_OAK_FURNITURE)
        mesh.addBox(pX0, floorY + 0.66f, midZ + 0.08f, pX1, floorY + 1.18f, maxZ - 0.18f, panelTint.first, panelTint.second, panelTint.third, TextureAtlasBuilder.MAT_OAK_FURNITURE)
        mesh.addBox(headMinX - 0.03f, floorY + 1.27f, minZ - 0.04f, headMaxX + 0.03f, floorY + 1.39f, maxZ + 0.04f, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addBox(headMinX - 0.02f, floorY + 1.37f, midZ - 0.42f, headMaxX + 0.02f, floorY + 1.49f, midZ + 0.42f, panelTint.first, panelTint.second, panelTint.third, TextureAtlasBuilder.TILE_MAHOGANY)
        for (bz in listOf(minZ + 0.10f, maxZ - 0.10f)) {
            mesh.bucket(TextureAtlasBuilder.TILE_METAL).addLatheProfile(
                headMidX, floorY + 1.38f, bz,
                listOf(0.056f to 0f, 0.035f to 0.05f, 0.068f to 0.11f, 0.012f to 0.21f),
                segments = 6, r = TINT_BRASS.first, g = TINT_BRASS.second, b = TINT_BRASS.third,
                capBottom = false, capTop = true
            )
        }

        val footMidX = (footMinX + footMaxX) * 0.5f
        mesh.addBox(footMinX, floorY + 0.44f, minZ + 0.10f, footMaxX, floorY + 0.76f, maxZ - 0.10f, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        for (bz in listOf(minZ + 0.10f, maxZ - 0.10f)) {
            addTurnedLeg(mesh, footMidX, floorY, bz, height = 0.88f, radius = 0.062f, matId = TextureAtlasBuilder.TILE_MAHOGANY, tint = TINT_DARK_WOOD, brassTip = true, segments = 6)
            mesh.bucket(TextureAtlasBuilder.TILE_METAL).addLatheProfile(
                footMidX, floorY + 0.875f, bz,
                listOf(0.050f to 0f, 0.032f to 0.04f, 0.062f to 0.09f, 0.010f to 0.17f),
                segments = 6, r = TINT_BRASS.first, g = TINT_BRASS.second, b = TINT_BRASS.third,
                capBottom = false, capTop = true
            )
        }
        colliders.add(Aabb(footMinX - 0.04f, floorY, minZ, footMaxX + 0.04f, floorY + 0.92f, minZ + 0.20f))
        colliders.add(Aabb(footMinX - 0.04f, floorY, maxZ - 0.20f, footMaxX + 0.04f, floorY + 0.92f, maxZ))

        val matMinX = if (headOnWest) headMaxX + 0.01f else footMaxX + 0.01f
        val matMaxX = if (headOnWest) footMinX - 0.01f else headMinX - 0.01f
        mesh.addChamferedBox(matMinX, floorY + 0.546f, minZ + 0.10f, matMaxX, floorY + 0.795f, maxZ - 0.10f, bevel = 0.048f, r = TINT_BED_LINEN.first, g = TINT_BED_LINEN.second, b = TINT_BED_LINEN.third, materialId = TextureAtlasBuilder.MAT_BED_LINEN)

        val dMinX = if (headOnWest) matMinX + 0.56f else matMinX - 0.02f
        val dMaxX = if (headOnWest) matMaxX + 0.02f else matMaxX - 0.56f
        mesh.addChamferedBox(dMinX, floorY + 0.745f, minZ + 0.06f, dMaxX, floorY + 0.89f, maxZ - 0.06f, bevel = 0.044f, r = duvetTint.first, g = duvetTint.second, b = duvetTint.third, materialId = TextureAtlasBuilder.TILE_FABRIC_SOFA)
        val foldX0 = if (headOnWest) dMinX - 0.14f else dMaxX - 0.06f
        val foldX1 = if (headOnWest) dMinX + 0.06f else dMaxX + 0.14f
        mesh.addBox(foldX0, floorY + 0.768f, minZ + 0.08f, foldX1, floorY + 0.905f, maxZ - 0.08f, TINT_BED_LINEN.first, TINT_BED_LINEN.second, TINT_BED_LINEN.third, TextureAtlasBuilder.MAT_BED_LINEN)

        val pilX = if (headOnWest) matMinX + 0.30f else matMaxX - 0.30f
        mesh.addRoundedDome(pilX, floorY + 0.775f, midZ - 0.38f, 0.24f, 0.14f, 0.35f, 2, 8, TINT_PILLOW.first, TINT_PILLOW.second, TINT_PILLOW.third, TextureAtlasBuilder.MAT_BED_LINEN)
        mesh.addRoundedDome(pilX, floorY + 0.775f, midZ + 0.38f, 0.24f, 0.14f, 0.35f, 2, 8, TINT_PILLOW.first, TINT_PILLOW.second, TINT_PILLOW.third, TextureAtlasBuilder.MAT_BED_LINEN)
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
        for (px in listOf(minX + 0.04f, maxX - 0.04f)) {
            for (pz in listOf(minZ + 0.04f, maxZ - 0.04f)) {
                val postH = if (px < minX + 0.15f) 1.08f else 0.94f
                mesh.addTaperedCylinder(px, floorY, pz, 0.032f, 0.042f, postH, 6, TINT_OAK_WOOD.first, TINT_OAK_WOOD.second, TINT_OAK_WOOD.third, TextureAtlasBuilder.MAT_OAK_FURNITURE)
                mesh.addRoundedDome(px, floorY + postH, pz, 0.050f, 0.052f, 0.050f, 2, 6, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
            }
        }
        mesh.addBox(minX + 0.02f, floorY + 0.22f, minZ + 0.02f, minX + 0.14f, floorY + 1.06f, maxZ - 0.02f, TINT_OAK_WOOD.first, TINT_OAK_WOOD.second, TINT_OAK_WOOD.third, TextureAtlasBuilder.MAT_OAK_FURNITURE)
        mesh.addBox(minX + 0.04f, floorY + 1.02f, minZ + 0.26f, minX + 0.12f, floorY + 1.15f, maxZ - 0.26f, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addBox(minX + 0.12f, floorY + 0.22f, minZ + 0.04f, maxX - 0.04f, floorY + 0.39f, maxZ - 0.04f, TINT_OAK_WOOD.first, TINT_OAK_WOOD.second, TINT_OAK_WOOD.third, TextureAtlasBuilder.MAT_OAK_FURNITURE)

        val count = 7
        for (i in 0 until count) {
            val sx = minX + 0.22f + i * ((maxX - minX - 0.34f) / (count - 1))
            mesh.addBox(sx - 0.015f, floorY + 0.36f, maxZ - 0.055f, sx + 0.015f, floorY + 0.93f, maxZ - 0.025f, TINT_OAK_WOOD.first, TINT_OAK_WOOD.second, TINT_OAK_WOOD.third, TextureAtlasBuilder.MAT_OAK_FURNITURE)
            mesh.addBox(sx - 0.015f, floorY + 0.36f, minZ + 0.025f, sx + 0.015f, floorY + 0.93f, minZ + 0.055f, TINT_OAK_WOOD.first, TINT_OAK_WOOD.second, TINT_OAK_WOOD.third, TextureAtlasBuilder.MAT_OAK_FURNITURE)
        }
        for (sz in listOf(minZ + 0.32f, minZ + 0.64f, minZ + 0.96f)) {
            if (sz < maxZ - 0.08f) {
                mesh.addBox(maxX - 0.055f, floorY + 0.36f, sz - 0.015f, maxX - 0.025f, floorY + 0.93f, sz + 0.015f, TINT_OAK_WOOD.first, TINT_OAK_WOOD.second, TINT_OAK_WOOD.third, TextureAtlasBuilder.MAT_OAK_FURNITURE)
            }
        }
        mesh.addBox(minX + 0.06f, floorY + 0.91f, maxZ - 0.07f, maxX - 0.01f, floorY + 0.97f, maxZ - 0.01f, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addBox(minX + 0.06f, floorY + 0.91f, minZ + 0.01f, maxX - 0.01f, floorY + 0.97f, minZ + 0.07f, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addBox(maxX - 0.07f, floorY + 0.91f, minZ + 0.01f, maxX - 0.01f, floorY + 0.97f, maxZ - 0.01f, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addBox(minX + 0.14f, floorY + 0.39f, minZ + 0.10f, maxX - 0.10f, floorY + 0.56f, maxZ - 0.10f, TINT_BED_LINEN.first, TINT_BED_LINEN.second, TINT_BED_LINEN.third, TextureAtlasBuilder.MAT_BED_LINEN)
        mesh.addChamferedBox(minX + 0.72f, floorY + 0.525f, minZ + 0.12f, maxX - 0.12f, floorY + 0.625f, maxZ - 0.12f, 0.025f, TINT_SOFA_VELVET_PLUM.first, TINT_SOFA_VELVET_PLUM.second, TINT_SOFA_VELVET_PLUM.third, TextureAtlasBuilder.TILE_FABRIC_SOFA)
        mesh.addRoundedDome(minX + 0.38f, floorY + 0.54f, (minZ + maxZ) * 0.5f, 0.17f, 0.08f, 0.25f, 2, 6, TINT_PILLOW.first, TINT_PILLOW.second, TINT_PILLOW.third, TextureAtlasBuilder.MAT_BED_LINEN)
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
        mesh.addBox(cx - 0.33f, floorY, cz - 0.29f, cx + 0.33f, floorY + 0.40f, cz + 0.29f, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addBox(cx - 0.30f, floorY + 0.39f, cz - 0.26f, cx + 0.30f, floorY + 0.44f, cz + 0.26f, TINT_DEEP_WALNUT.first, TINT_DEEP_WALNUT.second, TINT_DEEP_WALNUT.third, TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addBox(cx - 0.26f, floorY + 0.43f, cz - 0.24f, cx + 0.26f, floorY + 1.62f, cz + 0.24f, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addBox(cx - 0.32f, floorY + 1.60f, cz - 0.28f, cx + 0.32f, floorY + 2.16f, cz + 0.28f, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addBox(cx - 0.36f, floorY + 2.14f, cz - 0.32f, cx + 0.36f, floorY + 2.24f, cz + 0.32f, TINT_DEEP_WALNUT.first, TINT_DEEP_WALNUT.second, TINT_DEEP_WALNUT.third, TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.bucket(TextureAtlasBuilder.TILE_METAL).addLatheProfile(
            cx, floorY + 2.24f, cz,
            listOf(0.055f to 0f, 0.032f to 0.05f, 0.064f to 0.12f, 0.008f to 0.25f),
            segments = 6, r = TINT_BRASS.first, g = TINT_BRASS.second, b = TINT_BRASS.third,
            capBottom = false, capTop = true
        )

        val outX = when (facing) { "EAST" -> 1f; "WEST" -> -1f; else -> 0f }
        val outZ = when (facing) { "SOUTH" -> 1f; "NORTH" -> -1f; else -> 0f }
        if (outX != 0f) {
            val fWx = cx + outX * 0.26f
            val fHx = cx + outX * 0.32f
            for (czOff in listOf(-0.24f, 0.24f)) {
                mesh.addCylinder(fHx - outX * 0.01f, floorY + 1.63f, cz + czOff, 0.024f, 0.51f, 6, TINT_DEEP_WALNUT.first, TINT_DEEP_WALNUT.second, TINT_DEEP_WALNUT.third, TextureAtlasBuilder.TILE_MAHOGANY)
            }
            mesh.addBox(minOf(fWx, fWx + outX * 0.025f), floorY + 0.68f, cz - 0.14f, maxOf(fWx, fWx + outX * 0.025f), floorY + 1.48f, cz + 0.14f, 0.10f, 0.09f, 0.08f, TextureAtlasBuilder.TILE_METAL)
            mesh.addBox(minOf(fWx + outX * 0.018f, fWx + outX * 0.036f), floorY + 0.90f, cz - 0.012f, maxOf(fWx + outX * 0.018f, fWx + outX * 0.036f), floorY + 1.42f, cz + 0.012f, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
            mesh.addCylinder(fWx + outX * 0.030f, floorY + 0.78f, cz, 0.072f, 0.024f, 8, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
            mesh.addBox(minOf(fHx - outX * 0.01f, fHx + outX * 0.026f), floorY + 1.69f, cz - 0.19f, maxOf(fHx - outX * 0.01f, fHx + outX * 0.026f), floorY + 2.07f, cz + 0.19f, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
            mesh.addBox(minOf(fHx + outX * 0.016f, fHx + outX * 0.034f), floorY + 1.72f, cz - 0.16f, maxOf(fHx + outX * 0.016f, fHx + outX * 0.034f), floorY + 2.04f, cz + 0.16f, TINT_PORCELAIN.first, TINT_PORCELAIN.second, TINT_PORCELAIN.third, TextureAtlasBuilder.TILE_WHITE_SOLID)
            mesh.addBox(minOf(fHx + outX * 0.032f, fHx + outX * 0.044f), floorY + 1.87f, cz - 0.011f, maxOf(fHx + outX * 0.032f, fHx + outX * 0.044f), floorY + 1.99f, cz + 0.011f, 0.10f, 0.10f, 0.12f, TextureAtlasBuilder.TILE_METAL)
            mesh.addBox(minOf(fHx + outX * 0.032f, fHx + outX * 0.044f), floorY + 1.87f, cz, maxOf(fHx + outX * 0.032f, fHx + outX * 0.044f), floorY + 1.894f, cz + 0.10f, 0.10f, 0.10f, 0.12f, TextureAtlasBuilder.TILE_METAL)
        } else {
            val fWz = cz + outZ * 0.24f
            val fHz = cz + outZ * 0.28f
            mesh.addBox(cx - 0.14f, floorY + 0.68f, minOf(fWz, fWz + outZ * 0.025f), cx + 0.14f, floorY + 1.48f, maxOf(fWz, fWz + outZ * 0.025f), 0.10f, 0.09f, 0.08f, TextureAtlasBuilder.TILE_METAL)
            mesh.addBox(cx - 0.19f, floorY + 1.69f, minOf(fHz - outZ * 0.01f, fHz + outZ * 0.026f), cx + 0.19f, floorY + 2.07f, maxOf(fHz - outZ * 0.01f, fHz + outZ * 0.026f), TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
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
        for (i in 0 until 4) {
            val yaw = i * 90f + 45f
            val rad = Math.toRadians(yaw.toDouble()).toFloat()
            mesh.addOrientedBox(cx + sin(rad) * 0.14f, floorY + 0.09f, cz + cos(rad) * 0.14f, 0.028f, 0.032f, 0.14f, yawDeg = yaw, pitchDeg = 22f, r = TINT_DARK_WOOD.first, g = TINT_DARK_WOOD.second, b = TINT_DARK_WOOD.third, materialId = TextureAtlasBuilder.TILE_MAHOGANY)
        }
        mesh.addCylinder(cx, floorY + 0.42f, cz, 0.185f, 0.035f, 8, TINT_AGED_BRASS.first, TINT_AGED_BRASS.second, TINT_AGED_BRASS.third, TextureAtlasBuilder.TILE_METAL)
        mesh.bucket(TextureAtlasBuilder.TILE_MAHOGANY).addLatheProfile(
            cx, floorY, cz,
            listOf(0.082f to 0.02f, 0.048f to 0.34f, 0.040f to 1.25f, 0.060f to 1.56f, 0.012f to 1.84f),
            segments = 8, r = TINT_DARK_WOOD.first, g = TINT_DARK_WOOD.second, b = TINT_DARK_WOOD.third,
            capBottom = false, capTop = true
        )
        for (i in 0 until 4) {
            val yaw = i * 90f
            val rad = Math.toRadians(yaw.toDouble()).toFloat()
            val dx = sin(rad); val dz = cos(rad)
            mesh.addOrientedBox(cx + dx * 0.11f, floorY + 1.64f, cz + dz * 0.11f, 0.014f, 0.016f, 0.11f, yawDeg = yaw, pitchDeg = -32f, r = TINT_BRASS.first, g = TINT_BRASS.second, b = TINT_BRASS.third, materialId = TextureAtlasBuilder.TILE_METAL)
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
        mesh.addBox(minX, baseY + 0.02f, minZ, maxX, topY - 0.03f, maxZ, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addBox(minX - 0.02f, topY - 0.045f, minZ - 0.02f, maxX + 0.02f, topY + 0.01f, maxZ + 0.02f, TINT_WARM_WOOD.first, TINT_WARM_WOOD.second, TINT_WARM_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addBox(minX - 0.024f, baseY + 0.055f, minZ + 0.05f, minX + 0.012f, topY - 0.09f, minZ + 0.67f, TINT_IRON.first, TINT_IRON.second, TINT_IRON.third, TextureAtlasBuilder.TILE_METAL)
        mesh.addBox(minX - 0.030f, baseY + 0.085f, minZ + 0.085f, minX - 0.008f, topY - 0.12f, minZ + 0.635f, TINT_GLASS_DARK.first, TINT_GLASS_DARK.second, TINT_GLASS_DARK.third, TextureAtlasBuilder.TILE_METAL)
        for (i in 0 until 3) {
            val gy = baseY + 0.10f + i * 0.05f
            mesh.addBox(minX - 0.018f, gy, minZ + 0.70f, minX + 0.006f, gy + 0.020f, maxZ - 0.045f, 0.18f, 0.14f, 0.11f, TextureAtlasBuilder.TILE_MAHOGANY)
        }
        mesh.addBox(minX - 0.044f, baseY + 0.30f, maxZ - 0.16f, minX - 0.008f, baseY + 0.38f, maxZ - 0.08f, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
        mesh.addBox(minX - 0.042f, baseY + 0.42f, maxZ - 0.155f, minX - 0.010f, baseY + 0.495f, maxZ - 0.085f, TINT_CHROME.first, TINT_CHROME.second, TINT_CHROME.third, TextureAtlasBuilder.TILE_METAL)
        mesh.addCylinder(midX, topY, midZ, 0.068f, 0.032f, 6, TINT_IRON.first, TINT_IRON.second, TINT_IRON.third, TextureAtlasBuilder.TILE_METAL)
        mesh.addOrientedBox(midX, topY + 0.18f, midZ - 0.11f, 0.009f, 0.19f, 0.009f, pitchDeg = -28f, r = TINT_CHROME.first, g = TINT_CHROME.second, b = TINT_CHROME.third, materialId = TextureAtlasBuilder.TILE_METAL)
        mesh.addOrientedBox(midX, topY + 0.18f, midZ + 0.11f, 0.009f, 0.19f, 0.009f, pitchDeg = 28f, r = TINT_CHROME.first, g = TINT_CHROME.second, b = TINT_CHROME.third, materialId = TextureAtlasBuilder.TILE_METAL)
    }

    data class MasterTvGeometry(
        val interactBox: Aabb,
        val anchor: Vec3,
        val screenCenter: Vec3,
        val screenHalfWidth: Float,
        val screenHalfHeight: Float,
        val vcrSlotCenter: Vec3,
        val ledPos: Vec3,
        val playButtonPos: Vec3
    )

    /**
     * Generates a closed rounded-rectangle loop in the (Y, Z) plane ordered around the center.
     * Each corner uses [cornerSegs] smooth arc points so CRT shells read curved instead of boxy.
     */
    private fun roundedRectLoopYz(
        minY: Float, maxY: Float,
        minZ: Float, maxZ: Float,
        cornerRadius: Float,
        cornerSegs: Int = 3
    ): List<Pair<Float, Float>> {
        val r = cornerRadius.coerceAtMost(minOf((maxY - minY) * 0.45f, (maxZ - minZ) * 0.45f))
        val pts = ArrayList<Pair<Float, Float>>(cornerSegs * 4 + 4)
        // Four corner centers moving CCW when viewed from +X looking toward -X: (+Z,+Y)->(-Z,+Y)->(-Z,-Y)->(+Z,-Y)
        val corners = listOf(
            Triple(maxZ - r, maxY - r, 0f),     // top-right (+Z, +Y): 0 -> 90 deg
            Triple(minZ + r, maxY - r, 90f),    // top-left  (-Z, +Y): 90 -> 180 deg
            Triple(minZ + r, minY + r, 180f),   // bot-left  (-Z, -Y): 180 -> 270 deg
            Triple(maxZ - r, minY + r, 270f)    // bot-right (+Z, -Y): 270 -> 360 deg
        )
        for ((cz, cy, startDeg) in corners) {
            for (s in 0..cornerSegs) {
                val deg = startDeg + (90f * s / cornerSegs)
                val rad = Math.toRadians(deg.toDouble())
                val z = cz + (kotlin.math.cos(rad) * r).toFloat()
                val y = cy + (kotlin.math.sin(rad) * r).toFloat()
                pts.add(y to z)
            }
        }
        return pts
    }

    /**
     * Smooth lofted rounded-corner shell along X connecting multiple (x, minY, maxY, minZ, maxZ, radius) stations.
     * Guarantees outward-facing normals and crisp curved silhouettes with zero overlapping box faces.
     */
    private fun addLoftedRoundedShellX(
        mesh: MultiMaterialMeshBuilder,
        stations: List<FloatArray>, // [x, minY, maxY, minZ, maxZ, cornerR, shadeMul]
        r: Float, g: Float, b: Float,
        materialId: Int,
        capFront: Boolean = false,
        capBack: Boolean = false,
        cornerSegs: Int = 3
    ) {
        if (stations.size < 2) return
        val bld = mesh.bucket(materialId)
        val loops = stations.map { st ->
            roundedRectLoopYz(st[1], st[2], st[3], st[4], st[5], cornerSegs)
        }
        val nPts = loops[0].size

        for (si in 0 until stations.size - 1) {
            val s0 = stations[si]
            val s1 = stations[si + 1]
            val x0 = s0[0]
            val x1 = s1[0]
            val shade0 = s0[6]
            val shade1 = s1[6]
            val l0 = loops[si]
            val l1 = loops[si + 1]
            val cyMid = ((s0[1] + s0[2]) + (s1[1] + s1[2])) * 0.25f
            val czMid = ((s0[3] + s0[4]) + (s1[3] + s1[4])) * 0.25f

            for (i in 0 until nPts) {
                val j = (i + 1) % nPts
                val (y00, z00) = l0[i]
                val (y01, z01) = l0[j]
                val (y11, z11) = l1[j]
                val (y10, z10) = l1[i]

                // Compute face normal pointing outward from shell axis
                val ux = x0 - x0
                val uy = y01 - y00
                val uz = z01 - z00
                val vx = x1 - x0
                val vy = y10 - y00
                val vz = z10 - z00
                var nx = uy * vz - uz * vy
                var ny = uz * vx - ux * vz
                var nz = ux * vy - uy * vx
                val len = kotlin.math.sqrt((nx * nx + ny * ny + nz * nz).toDouble()).toFloat().coerceAtLeast(1e-5f)
                nx /= len; ny /= len; nz /= len

                val outY = ((y00 + y01 + y10 + y11) * 0.25f) - cyMid
                val outZ = ((z00 + z01 + z10 + z11) * 0.25f) - czMid
                val outDot = ny * outY + nz * outZ

                val u0 = (x0 * 1.4f)
                val u1 = (x1 * 1.4f)
                val v0 = i.toFloat() / nPts
                val v1 = (i + 1).toFloat() / nPts
                val cr0 = (r * shade0).coerceIn(0f, 1f)
                val cg0 = (g * shade0).coerceIn(0f, 1f)
                val cb0 = (b * shade0).coerceIn(0f, 1f)
                val cr1 = (r * shade1).coerceIn(0f, 1f)
                val cg1 = (g * shade1).coerceIn(0f, 1f)
                val cb1 = (b * shade1).coerceIn(0f, 1f)

                if (outDot >= 0f) {
                    bld.addQuadWithNormals(
                        x0, y00, z00, nx, ny, nz, u0, v0, cr0, cg0, cb0,
                        x0, y01, z01, nx, ny, nz, u0, v1, cr0, cg0, cb0,
                        x1, y11, z11, nx, ny, nz, u1, v1, cr1, cg1, cb1,
                        x1, y10, z10, nx, ny, nz, u1, v0, cr1, cg1, cb1
                    )
                } else {
                    bld.addQuadWithNormals(
                        x0, y00, z00, -nx, -ny, -nz, u0, v0, cr0, cg0, cb0,
                        x1, y10, z10, -nx, -ny, -nz, u1, v0, cr1, cg1, cb1,
                        x1, y11, z11, -nx, -ny, -nz, u1, v1, cr1, cg1, cb1,
                        x0, y01, z01, -nx, -ny, -nz, u0, v1, cr0, cg0, cb0
                    )
                }
            }
        }

        if (capFront) {
            val sf = stations.first()
            val fx = sf[0]
            val fcy = (sf[1] + sf[2]) * 0.5f
            val fcz = (sf[3] + sf[4]) * 0.5f
            val lf = loops.first()
            val sh = sf[6]
            val cr = (r * sh).coerceIn(0f, 1f); val cg = (g * sh).coerceIn(0f, 1f); val cb = (b * sh).coerceIn(0f, 1f)
            // roundedRectLoopYz advances with (p0-c) x (p1-c) pointing along -X, so (c, p0, p1) faces -X and (c, p1, p0) faces +X.
            val normX = if (stations.last()[0] > fx) -1f else 1f
            for (i in 0 until nPts) {
                val j = (i + 1) % nPts
                val (y0, z0) = lf[i]
                val (y1, z1) = lf[j]
                if (normX < 0f) {
                    bld.addTri(fx, fcy, fcz, 0.5f, 0.5f, fx, y0, z0, 0f, 0f, fx, y1, z1, 0.5f, 0f, -1f, 0f, 0f, cr, cg, cb)
                } else {
                    bld.addTri(fx, fcy, fcz, 0.5f, 0.5f, fx, y1, z1, 0.5f, 0f, fx, y0, z0, 0f, 0f, 1f, 0f, 0f, cr, cg, cb)
                }
            }
        }
        if (capBack) {
            val sb = stations.last()
            val bx = sb[0]
            val bcy = (sb[1] + sb[2]) * 0.5f
            val bcz = (sb[3] + sb[4]) * 0.5f
            val lb = loops.last()
            val sh = sb[6]
            val cr = (r * sh).coerceIn(0f, 1f); val cg = (g * sh).coerceIn(0f, 1f); val cb = (b * sh).coerceIn(0f, 1f)
            // Flip winding relative to loop direction so the +X front face is NEVER backface-culled!
            val normX = if (bx > stations.first()[0]) 1f else -1f
            for (i in 0 until nPts) {
                val j = (i + 1) % nPts
                val (y0, z0) = lb[i]
                val (y1, z1) = lb[j]
                if (normX > 0f) {
                    bld.addTri(bx, bcy, bcz, 0.5f, 0.5f, bx, y1, z1, 0.5f, 0f, bx, y0, z0, 0f, 0f, 1f, 0f, 0f, cr, cg, cb)
                } else {
                    bld.addTri(bx, bcy, bcz, 0.5f, 0.5f, bx, y0, z0, 0f, 0f, bx, y1, z1, 0.5f, 0f, -1f, 0f, 0f, cr, cg, cb)
                }
            }
        }
    }

    /** Cylindrical turned knob/dial protruding strictly along +X (replaces boxy square knobs). */
    private fun addCylinderAlongX(
        mesh: MultiMaterialMeshBuilder,
        baseX: Float, cy: Float, cz: Float,
        radius: Float, length: Float,
        segments: Int,
        r: Float, g: Float, b: Float,
        materialId: Int
    ) {
        val bld = mesh.bucket(materialId)
        val x1 = baseX + length
        for (i in 0 until segments) {
            val a0 = (i * 2.0 * kotlin.math.PI / segments)
            val a1 = ((i + 1) * 2.0 * kotlin.math.PI / segments)
            val c0 = kotlin.math.cos(a0).toFloat()
            val s0 = kotlin.math.sin(a0).toFloat()
            val c1 = kotlin.math.cos(a1).toFloat()
            val s1 = kotlin.math.sin(a1).toFloat()
            val y0 = cy + s0 * radius
            val z0 = cz + c0 * radius
            val y1 = cy + s1 * radius
            val z1 = cz + c1 * radius
            val shade = 0.88f + 0.14f * ((s0 + s1) * 0.5f)
            val cr = (r * shade).coerceIn(0f, 1f)
            val cg = (g * shade).coerceIn(0f, 1f)
            val cb = (b * shade).coerceIn(0f, 1f)
            // Side barrel quad
            bld.addQuadWithNormals(
                baseX, y0, z0, 0f, s0, c0, i.toFloat() / segments, 0f, cr, cg, cb,
                x1,    y0, z0, 0f, s0, c0, i.toFloat() / segments, 1f, cr, cg, cb,
                x1,    y1, z1, 0f, s1, c1, (i + 1).toFloat() / segments, 1f, cr, cg, cb,
                baseX, y1, z1, 0f, s1, c1, (i + 1).toFloat() / segments, 0f, cr, cg, cb
            )
            // Front cap (+X normal) — CCW order (center, p1, p0) so (p1-c) x (p0-c) = +X
            bld.addTri(
                x1, cy, cz, 0.5f, 0.5f,
                x1, y1, z1, 0.5f + c1 * 0.4f, 0.5f + s1 * 0.4f,
                x1, y0, z0, 0.5f + c0 * 0.4f, 0.5f + s0 * 0.4f,
                1f, 0f, 0f,
                (r * 1.04f).coerceIn(0f, 1f), (g * 1.04f).coerceIn(0f, 1f), (b * 1.04f).coerceIn(0f, 1f)
            )
        }
    }

    /**
     * Sculpted curved 1990s CRT TV + integrated VCR combo resting on a carved dark walnut TV stand
     * along the Master Bedroom West wall, facing EAST (+X) toward the room center and writing table.
     * Built with lofted rounded-corner geometry and strict face clearances so there is ZERO z-fighting.
     */
    fun addMasterBedroomCrtTvAndStand(
        mesh: MultiMaterialMeshBuilder,
        colliders: MutableList<Aabb>,
        wallInnerX: Float,
        floorY: Float,
        centerZ: Float
    ): MasterTvGeometry {
        val standBackX = wallInnerX + 0.02f
        val standFrontX = wallInnerX + 0.72f
        val standHalfD = 0.64f
        val standMinZ = centerZ - standHalfD
        val standMaxZ = centerZ + standHalfD
        val standTopY = floorY + 0.66f

        // --- 1. Carved Walnut TV Stand with Turned Legs & Zero-Overlap Panels ---
        val legPositions = listOf(
            (standBackX + 0.085f) to (standMinZ + 0.085f),
            (standFrontX - 0.085f) to (standMinZ + 0.085f),
            (standBackX + 0.085f) to (standMaxZ - 0.085f),
            (standFrontX - 0.085f) to (standMaxZ - 0.085f)
        )
        for ((lx, lz) in legPositions) {
            addTurnedLeg(mesh, lx, floorY, lz, height = 0.14f, radius = 0.038f, matId = TextureAtlasBuilder.TILE_MAHOGANY, tint = TINT_DARK_WOOD, brassTip = true, segments = 10)
        }
        // Lower plinth (y = 0.140..0.180)
        mesh.addChamferedBox(standBackX + 0.02f, floorY + 0.140f, standMinZ + 0.02f, standFrontX - 0.02f, floorY + 0.180f, standMaxZ - 0.02f, 0.010f, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY, bevelBottom = true)
        // Side cheeks, back panel, center divider (strictly between y = 0.181..0.608, zero overlap!)
        val bayBotY = floorY + 0.181f
        val bayTopY = standTopY - 0.052f
        mesh.addBox(standBackX + 0.06f, bayBotY, standMinZ + 0.03f, standFrontX - 0.04f, bayTopY, standMinZ + 0.072f, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addBox(standBackX + 0.06f, bayBotY, standMaxZ - 0.072f, standFrontX - 0.04f, bayTopY, standMaxZ - 0.03f, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addBox(standBackX + 0.018f, bayBotY, standMinZ + 0.03f, standBackX + 0.058f, bayTopY, standMaxZ - 0.03f, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addBox(standBackX + 0.06f, bayBotY, centerZ - 0.018f, standFrontX - 0.06f, bayTopY, centerZ + 0.018f, TINT_WARM_WOOD.first, TINT_WARM_WOOD.second, TINT_WARM_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        // Left & right mid shelves (split strictly around center divider so zero overlap!)
        mesh.addBox(standBackX + 0.06f, floorY + 0.39f, standMinZ + 0.074f, standFrontX - 0.06f, floorY + 0.422f, centerZ - 0.020f, TINT_WARM_WOOD.first, TINT_WARM_WOOD.second, TINT_WARM_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addBox(standBackX + 0.06f, floorY + 0.39f, centerZ + 0.020f, standFrontX - 0.06f, floorY + 0.422f, standMaxZ - 0.074f, TINT_WARM_WOOD.first, TINT_WARM_WOOD.second, TINT_WARM_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        // Subtle brass front corner pulls/trim plates along lower bay edge
        mesh.addBox(standFrontX - 0.042f, bayTopY - 0.024f, standMinZ + 0.076f, standFrontX - 0.026f, bayTopY - 0.004f, standMaxZ - 0.076f, TINT_WARM_WOOD.first * 0.9f, TINT_WARM_WOOD.second * 0.9f, TINT_WARM_WOOD.third * 0.9f, TextureAtlasBuilder.TILE_MAHOGANY)
        // Overhanging beveled walnut top surface (y = 0.610..0.660)
        mesh.addChamferedBox(standBackX, standTopY - 0.050f, standMinZ, standFrontX, standTopY, standMaxZ, 0.014f, TINT_WARM_WOOD.first, TINT_WARM_WOOD.second, TINT_WARM_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY, bevelBottom = true)
        // Slightly askew dusty VHS sleeves stacked on left shelf (clear gaps)
        mesh.addOrientedBox(standFrontX - 0.22f, floorY + 0.201f, standMinZ + 0.25f, 0.115f, 0.018f, 0.120f, yawDeg = 5f, r = 0.16f, g = 0.18f, b = 0.22f, materialId = TextureAtlasBuilder.TILE_METAL)
        mesh.addOrientedBox(standFrontX - 0.22f, floorY + 0.239f, standMinZ + 0.25f, 0.112f, 0.018f, 0.114f, yawDeg = -8f, r = 0.44f, g = 0.15f, b = 0.14f, materialId = TextureAtlasBuilder.TILE_RUG_RED)
        mesh.addOrientedBox(standFrontX - 0.21f, floorY + 0.277f, standMinZ + 0.24f, 0.106f, 0.018f, 0.108f, yawDeg = 12f, r = 0.21f, g = 0.22f, b = 0.20f, materialId = TextureAtlasBuilder.TILE_METAL)

        // --- 2. Sculpted Curved 1990s CRT TV + Integrated VCR Combo ---
        val tvMinZ = centerZ - 0.47f
        val tvMaxZ = centerZ + 0.47f
        val tvFrontX = standFrontX - 0.07f
        val vcrBottomY = standTopY
        val vcrTopY = standTopY + 0.142f
        val crtTopY = standTopY + 0.80f
        val bodyBottomY = vcrBottomY + 0.016f

        // 4 rubber isolation feet resting cleanly on top of stand
        for (fx in floatArrayOf(tvFrontX - 0.31f, tvFrontX - 0.06f)) {
            for (fz in floatArrayOf(tvMinZ + 0.08f, tvMaxZ - 0.08f)) {
                mesh.addCylinder(fx, vcrBottomY, fz, 0.026f, 0.016f, 10, 0.075f, 0.075f, 0.085f, TextureAtlasBuilder.TILE_METAL)
            }
        }

        // Smooth lofted rounded-corner CRT body tapering organically into a curved rear tube neck!
        // Station format: [x, minY, maxY, minZ, maxZ, cornerRadius, shadeMul]
        addLoftedRoundedShellX(
            mesh = mesh,
            stations = listOf(
                floatArrayOf(wallInnerX + 0.045f, bodyBottomY + 0.23f, crtTopY - 0.23f, centerZ - 0.17f, centerZ + 0.17f, 0.06f, 0.62f), // Rear tube cap
                floatArrayOf(wallInnerX + 0.105f, bodyBottomY + 0.18f, crtTopY - 0.17f, centerZ - 0.24f, centerZ + 0.24f, 0.07f, 0.72f), // Tapered neck flare
                floatArrayOf(wallInnerX + 0.215f, bodyBottomY + 0.08f, crtTopY - 0.08f, centerZ - 0.36f, centerZ + 0.36f, 0.065f, 0.86f), // Mid picture tube cone
                floatArrayOf(tvFrontX - 0.26f,    bodyBottomY + 0.01f, crtTopY - 0.008f, tvMinZ + 0.01f,  tvMaxZ - 0.01f,  0.055f, 0.96f), // Main cabinet shoulder
                floatArrayOf(tvFrontX - 0.045f,   bodyBottomY,         crtTopY,          tvMinZ,          tvMaxZ,          0.050f, 1.00f), // Front chassis peak
                floatArrayOf(tvFrontX,            bodyBottomY + 0.008f, crtTopY - 0.008f, tvMinZ + 0.012f, tvMaxZ - 0.012f, 0.044f, 0.94f) // Front sculpted lip
            ),
            r = 0.165f, g = 0.170f, b = 0.188f,
            materialId = TextureAtlasBuilder.TILE_METAL,
            capFront = true,
            capBack = true,
            cornerSegs = 4
        )
        // Solid recessed dark internal chassis core inside cabinet so zero seam can ever be see-through
        mesh.addBox(
            tvFrontX - 0.25f, bodyBottomY + 0.04f, tvMinZ + 0.045f,
            tvFrontX - 0.008f, crtTopY - 0.04f, tvMaxZ - 0.045f,
            r = 0.055f, g = 0.058f, b = 0.068f,
            materialId = TextureAtlasBuilder.TILE_METAL
        )

        // Subtle side cooling louver slats sitting strictly proud of cabinet shoulders
        for (i in 0..4) {
            val vy = vcrTopY + 0.10f + i * 0.086f
            mesh.addBox(tvFrontX - 0.25f, vy, tvMinZ - 0.006f, tvFrontX - 0.09f, vy + 0.013f, tvMinZ + 0.004f, 0.06f, 0.065f, 0.075f, TextureAtlasBuilder.TILE_METAL)
            mesh.addBox(tvFrontX - 0.25f, vy, tvMaxZ - 0.004f, tvFrontX - 0.09f, vy + 0.013f, tvMaxZ + 0.006f, 0.06f, 0.065f, 0.075f, TextureAtlasBuilder.TILE_METAL)
        }

        // --- 3. Clean Non-Overlapping Front CRT Bezel Frame & Deep Tube Cavity ---
        val screenMinZ = tvMinZ + 0.068f
        val screenMaxZ = tvMaxZ - 0.228f
        val screenMinY = vcrTopY + 0.068f
        val screenMaxY = crtTopY - 0.068f
        val screenCenterZ = (screenMinZ + screenMaxZ) * 0.5f
        val screenCenterY = (screenMinY + screenMaxY) * 0.5f
        val faceX = tvFrontX + 0.002f
        val bezelOutX = tvFrontX + 0.024f

        // Matte-black inner recessed CRT backing plate (ends cleanly at tvFrontX + 0.004f, ZERO overlap with screen!)
        mesh.addBox(tvFrontX - 0.002f, screenMinY, screenMinZ, tvFrontX + 0.004f, screenMaxY, screenMaxZ, 0.03f, 0.038f, 0.044f, TextureAtlasBuilder.TILE_METAL)

        // Four sleek non-overlapping bezel rails framing the curved CRT screen (strictly disjoint Z/Y spans)
        // Top rail (spans full frame width)
        mesh.addChamferedBox(faceX, screenMaxY, screenMinZ - 0.030f, bezelOutX, crtTopY - 0.022f, screenMaxZ + 0.030f, 0.006f, 0.125f, 0.130f, 0.148f, TextureAtlasBuilder.TILE_METAL, bevelBottom = true)
        // Bottom rail (spans full frame width)
        mesh.addChamferedBox(faceX, vcrTopY + 0.018f, screenMinZ - 0.030f, bezelOutX, screenMinY, screenMaxZ + 0.030f, 0.006f, 0.125f, 0.130f, 0.148f, TextureAtlasBuilder.TILE_METAL, bevelBottom = true)
        // Left rail (strictly between screenMinY and screenMaxY)
        mesh.addChamferedBox(faceX, screenMinY + 0.001f, screenMinZ - 0.030f, bezelOutX, screenMaxY - 0.001f, screenMinZ, 0.006f, 0.125f, 0.130f, 0.148f, TextureAtlasBuilder.TILE_METAL, bevelBottom = true)
        // Right rail (strictly between screenMinY and screenMaxY)
        mesh.addChamferedBox(faceX, screenMinY + 0.001f, screenMaxZ, bezelOutX, screenMaxY - 0.001f, screenMaxZ + 0.030f, 0.006f, 0.125f, 0.130f, 0.148f, TextureAtlasBuilder.TILE_METAL, bevelBottom = true)

        // Subtle curved inner gunmetal lip on bezel perimeter (placed strictly ABOVE screen edges, never overlapping glass!)
        mesh.addBox(bezelOutX - 0.001f, screenMaxY + 0.002f, screenMinZ + 0.004f, bezelOutX + 0.003f, screenMaxY + 0.010f, screenMaxZ - 0.004f, 0.34f, 0.36f, 0.40f, TextureAtlasBuilder.TILE_METAL)
        mesh.addBox(bezelOutX - 0.001f, screenMinY - 0.010f, screenMinZ + 0.004f, bezelOutX + 0.003f, screenMinY - 0.002f, screenMaxZ - 0.004f, 0.34f, 0.36f, 0.40f, TextureAtlasBuilder.TILE_METAL)

        // --- 4. Right Control Panel (Speaker Grille + Turned Cylindrical Dials + RCA Jacks + Play Button) ---
        val panelMinZ = screenMaxZ + 0.036f
        val panelMaxZ = tvMaxZ - 0.036f
        val panelMidZ = (panelMinZ + panelMaxZ) * 0.5f
        val panelFaceX = tvFrontX + 0.014f
        mesh.addChamferedBox(faceX, vcrTopY + 0.020f, panelMinZ, panelFaceX, crtTopY - 0.024f, panelMaxZ, 0.005f, 0.105f, 0.110f, 0.125f, TextureAtlasBuilder.TILE_METAL, bevelBottom = true)

        // Speaker grille slats strictly proud of panelFaceX
        for (s in 0..6) {
            val gy = vcrTopY + 0.052f + s * 0.028f
            mesh.addBox(panelFaceX + 0.001f, gy, panelMinZ + 0.016f, panelFaceX + 0.008f, gy + 0.010f, panelMaxZ - 0.016f, 0.038f, 0.042f, 0.048f, TextureAtlasBuilder.TILE_METAL)
        }

        // True cylindrical turned Channel & Volume rotary dials (chrome collar + fluted dark cap + white index tick!)
        for (ky in floatArrayOf(crtTopY - 0.145f, crtTopY - 0.258f)) {
            addCylinderAlongX(mesh, panelFaceX + 0.001f, ky, panelMidZ, radius = 0.034f, length = 0.010f, segments = 14, r = TINT_CHROME.first, g = TINT_CHROME.second, b = TINT_CHROME.third, materialId = TextureAtlasBuilder.TILE_METAL)
            addCylinderAlongX(mesh, panelFaceX + 0.0115f, ky, panelMidZ, radius = 0.026f, length = 0.018f, segments = 14, r = 0.09f, g = 0.095f, b = 0.11f, materialId = TextureAtlasBuilder.TILE_METAL)
            mesh.addBox(panelFaceX + 0.030f, ky + 0.008f, panelMidZ - 0.003f, panelFaceX + 0.033f, ky + 0.021f, panelMidZ + 0.003f, 0.92f, 0.92f, 0.95f, TextureAtlasBuilder.TILE_METAL)
        }

        // Highlighted crimson PLAY/INSERT push button (clean collar + protruding button cap)
        val playBtnY = vcrTopY + 0.305f
        mesh.addBox(panelFaceX + 0.001f, playBtnY - 0.028f, panelMinZ + 0.016f, panelFaceX + 0.012f, playBtnY + 0.028f, panelMaxZ - 0.016f, 0.26f, 0.28f, 0.32f, TextureAtlasBuilder.TILE_METAL)
        mesh.addBox(panelFaceX + 0.0125f, playBtnY - 0.019f, panelMinZ + 0.025f, panelFaceX + 0.026f, playBtnY + 0.019f, panelMaxZ - 0.025f, 0.78f, 0.12f, 0.12f, TextureAtlasBuilder.TILE_METAL)

        // Small brushed Ch/Vol micro buttons below play button
        mesh.addBox(panelFaceX + 0.001f, vcrTopY + 0.244f, panelMinZ + 0.018f, panelFaceX + 0.014f, vcrTopY + 0.262f, panelMidZ - 0.007f, 0.62f, 0.64f, 0.68f, TextureAtlasBuilder.TILE_METAL)
        mesh.addBox(panelFaceX + 0.001f, vcrTopY + 0.244f, panelMidZ + 0.007f, panelFaceX + 0.014f, vcrTopY + 0.262f, panelMaxZ - 0.018f, 0.62f, 0.64f, 0.68f, TextureAtlasBuilder.TILE_METAL)

        // Front RCA A/V input jacks (Yellow video, White L, Red R) along bottom edge of control panel
        val jackY = vcrTopY + 0.028f
        val jackColors = listOf(
            Triple(0.92f, 0.78f, 0.14f),
            Triple(0.88f, 0.88f, 0.90f),
            Triple(0.84f, 0.16f, 0.16f)
        )
        for ((idx, jc) in jackColors.withIndex()) {
            val jz = panelMinZ + 0.028f + idx * 0.036f
            addCylinderAlongX(mesh, panelFaceX + 0.001f, jackY, jz, radius = 0.010f, length = 0.008f, segments = 8, r = jc.first, g = jc.second, b = jc.third, materialId = TextureAtlasBuilder.TILE_METAL)
        }

        // --- 5. Integrated Front VCR Deck (Zero-Overlap Beveled Strip & Recessed Cassette Slot) ---
        val vcrFaceX = tvFrontX + 0.018f
        mesh.addChamferedBox(faceX, bodyBottomY + 0.006f, tvMinZ + 0.034f, vcrFaceX, vcrTopY - 0.008f, tvMaxZ - 0.034f, 0.005f, 0.105f, 0.110f, 0.125f, TextureAtlasBuilder.TILE_METAL, bevelBottom = true)
        // Brushed silver dividing accent bar strictly between VCR deck and CRT bezel
        mesh.addBox(faceX, vcrTopY - 0.006f, tvMinZ + 0.036f, vcrFaceX + 0.004f, vcrTopY + 0.012f, tvMaxZ - 0.036f, 0.56f, 0.58f, 0.62f, TextureAtlasBuilder.TILE_METAL)

        // Recessed VHS cassette insertion slot with clean beveled frame
        val slotMinZ = tvMinZ + 0.10f
        val slotMaxZ = tvMinZ + 0.52f
        val slotMinY = vcrBottomY + 0.045f
        val slotMaxY = vcrBottomY + 0.103f
        // Frame surround strictly proud of vcrFaceX (4 non-overlapping lips)
        mesh.addBox(vcrFaceX + 0.001f, slotMaxY, slotMinZ - 0.010f, vcrFaceX + 0.009f, slotMaxY + 0.009f, slotMaxZ + 0.010f, 0.44f, 0.46f, 0.50f, TextureAtlasBuilder.TILE_METAL)
        mesh.addBox(vcrFaceX + 0.001f, slotMinY - 0.009f, slotMinZ - 0.010f, vcrFaceX + 0.009f, slotMinY, slotMaxZ + 0.010f, 0.44f, 0.46f, 0.50f, TextureAtlasBuilder.TILE_METAL)
        mesh.addBox(vcrFaceX + 0.001f, slotMinY, slotMinZ - 0.010f, vcrFaceX + 0.009f, slotMaxY, slotMinZ, 0.44f, 0.46f, 0.50f, TextureAtlasBuilder.TILE_METAL)
        mesh.addBox(vcrFaceX + 0.001f, slotMinY, slotMaxZ, vcrFaceX + 0.009f, slotMaxY, slotMaxZ + 0.010f, 0.44f, 0.46f, 0.50f, TextureAtlasBuilder.TILE_METAL)
        // Dark spring-loaded VHS flap recessed inside the bezel surround
        mesh.addBox(vcrFaceX + 0.001f, slotMinY + 0.002f, slotMinZ + 0.002f, vcrFaceX + 0.004f, slotMaxY - 0.002f, slotMaxZ - 0.002f, 0.03f, 0.035f, 0.04f, TextureAtlasBuilder.TILE_METAL)

        // Teal-green retro LCD clock display window + brushed VCR transport keys
        mesh.addBox(vcrFaceX + 0.001f, vcrBottomY + 0.056f, slotMaxZ + 0.042f, vcrFaceX + 0.007f, vcrBottomY + 0.090f, slotMaxZ + 0.176f, 0.06f, 0.18f, 0.15f, TextureAtlasBuilder.TILE_METAL)
        for (bk in 0..3) {
            val bz = panelMinZ + 0.008f + bk * 0.034f
            mesh.addBox(vcrFaceX + 0.001f, vcrBottomY + 0.056f, bz, vcrFaceX + 0.011f, vcrBottomY + 0.084f, bz + 0.025f, 0.68f, 0.70f, 0.74f, TextureAtlasBuilder.TILE_METAL)
        }

        // --- 6. Sleek Chrome Telescoping Rabbit-Ear V-Antennas ---
        val antX = tvFrontX - 0.22f
        mesh.addCylinder(antX, crtTopY - 0.002f, centerZ, 0.068f, 0.028f, 14, 0.12f, 0.125f, 0.14f, TextureAtlasBuilder.TILE_METAL)
        mesh.addRoundedDome(antX, crtTopY + 0.024f, centerZ, 0.038f, 0.026f, 0.038f, 3, 10, 0.18f, 0.185f, 0.21f, TextureAtlasBuilder.TILE_METAL)
        mesh.addOrientedBox(antX, crtTopY + 0.19f, centerZ - 0.105f, 0.007f, 0.19f, 0.007f, pitchDeg = -28f, r = TINT_CHROME.first, g = TINT_CHROME.second, b = TINT_CHROME.third, materialId = TextureAtlasBuilder.TILE_METAL)
        mesh.addOrientedBox(antX, crtTopY + 0.19f, centerZ + 0.105f, 0.007f, 0.19f, 0.007f, pitchDeg = 28f, r = TINT_CHROME.first, g = TINT_CHROME.second, b = TINT_CHROME.third, materialId = TextureAtlasBuilder.TILE_METAL)
        // Upper thinner telescoping sections
        mesh.addOrientedBox(antX, crtTopY + 0.34f, centerZ - 0.185f, 0.0045f, 0.08f, 0.0045f, pitchDeg = -28f, r = 0.88f, g = 0.90f, b = 0.94f, materialId = TextureAtlasBuilder.TILE_METAL)
        mesh.addOrientedBox(antX, crtTopY + 0.34f, centerZ + 0.185f, 0.0045f, 0.08f, 0.0045f, pitchDeg = 28f, r = 0.88f, g = 0.90f, b = 0.94f, materialId = TextureAtlasBuilder.TILE_METAL)
        mesh.addRoundedDome(antX, crtTopY + 0.405f, centerZ - 0.222f, 0.011f, 0.011f, 0.011f, 2, 8, 0.92f, 0.94f, 0.98f, TextureAtlasBuilder.TILE_METAL)
        mesh.addRoundedDome(antX, crtTopY + 0.405f, centerZ + 0.222f, 0.011f, 0.011f, 0.011f, 2, 8, 0.92f, 0.94f, 0.98f, TextureAtlasBuilder.TILE_METAL)

        // Subtle power cord dropping along wall behind the stand
        mesh.addBox(wallInnerX + 0.005f, floorY + 0.02f, centerZ + 0.16f, standBackX + 0.06f, floorY + 0.038f, centerZ + 0.18f, 0.07f, 0.07f, 0.08f, TextureAtlasBuilder.TILE_METAL)
        mesh.addBox(wallInnerX + 0.005f, floorY + 0.038f, centerZ + 0.16f, wallInnerX + 0.025f, standTopY + 0.12f, centerZ + 0.18f, 0.07f, 0.07f, 0.08f, TextureAtlasBuilder.TILE_METAL)

        // Solid collision box covering stand + CRT TV
        colliders.add(Aabb(standBackX - 0.02f, floorY, standMinZ, standFrontX + 0.02f, crtTopY, standMaxZ))

        // Dynamic curved CRT screen sits strictly proud of backing plate (tvFrontX + 0.011f) with zero overlap!
        val screenX = tvFrontX + 0.012f
        return MasterTvGeometry(
            interactBox = Aabb(tvFrontX - 0.34f, vcrBottomY - 0.04f, tvMinZ - 0.04f, tvFrontX + 0.12f, crtTopY + 0.04f, tvMaxZ + 0.04f),
            anchor = Vec3(tvFrontX + 0.03f, screenCenterY, centerZ),
            screenCenter = Vec3(screenX, screenCenterY, screenCenterZ),
            screenHalfWidth = (screenMaxZ - screenMinZ) * 0.5f - 0.002f,
            screenHalfHeight = (screenMaxY - screenMinY) * 0.5f - 0.002f,
            vcrSlotCenter = Vec3(vcrFaceX + 0.012f, (slotMinY + slotMaxY) * 0.5f, (slotMinZ + slotMaxZ) * 0.5f),
            ledPos = Vec3(panelFaceX + 0.009f, crtTopY - 0.068f, panelMidZ),
            // Glowing cap sits strictly in front of the sculpted red button cap (panelFaceX + 0.026f)
            playButtonPos = Vec3(panelFaceX + 0.030f, playBtnY, panelMidZ)
        )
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
        mesh.addBox(minX + 0.03f, minY + 0.002f, minZ + 0.04f, maxX - 0.01f, minY + 0.09f, maxZ - 0.04f, TINT_IRON.first, TINT_IRON.second, TINT_IRON.third, TextureAtlasBuilder.TILE_METAL)
        mesh.addChamferedBox(minX, minY + 0.086f, minZ, maxX, maxY, maxZ, 0.040f, TINT_PORCELAIN.first, TINT_PORCELAIN.second, TINT_PORCELAIN.third, TextureAtlasBuilder.TILE_WHITE_SOLID)
        mesh.addBox(minX - 0.044f, minY + 1.20f, minZ + 0.025f, minX + 0.004f, maxY - 0.025f, maxZ - 0.025f, TINT_PORCELAIN.first, TINT_PORCELAIN.second, TINT_PORCELAIN.third, TextureAtlasBuilder.TILE_WHITE_SOLID)
        mesh.addBox(minX - 0.044f, minY + 0.11f, minZ + 0.025f, minX + 0.004f, minY + 1.15f, maxZ - 0.025f, TINT_PORCELAIN.first, TINT_PORCELAIN.second, TINT_PORCELAIN.third, TextureAtlasBuilder.TILE_WHITE_SOLID)
        for (hyRange in listOf((minY + 1.28f) to (minY + 1.72f), (minY + 0.68f) to (minY + 1.08f))) {
            mesh.addBox(minX - 0.080f, hyRange.first, minZ + 0.12f, minX - 0.056f, hyRange.second, minZ + 0.165f, TINT_CHROME.first, TINT_CHROME.second, TINT_CHROME.third, TextureAtlasBuilder.TILE_METAL)
        }
        mesh.addBox(minX - 0.050f, minY + 1.82f, (minZ + maxZ) * 0.5f - 0.11f, minX - 0.040f, minY + 1.86f, (minZ + maxZ) * 0.5f + 0.11f, TINT_CHROME.first, TINT_CHROME.second, TINT_CHROME.third, TextureAtlasBuilder.TILE_METAL)
        colliders.add(Aabb(minX, minY + 0.08f, minZ, maxX, maxY, maxZ))
    }

    fun addKitchenStoveAndHood(mesh: MultiMaterialMeshBuilder) {
        mesh.addBox(10.30f, 0.980f, 4.92f, 11.29f, 1.044f, 5.79f, 0.22f, 0.23f, 0.26f, TextureAtlasBuilder.TILE_METAL)
        val burners = listOf(10.56f to 5.14f, 10.98f to 5.14f, 10.56f to 5.56f, 10.98f to 5.56f)
        for ((bx, bz) in burners) {
            mesh.addCylinder(bx, 1.044f, bz, 0.105f, 0.020f, 8, 0.13f, 0.14f, 0.16f, TextureAtlasBuilder.TILE_METAL)
            mesh.addBox(bx - 0.135f, 1.062f, bz - 0.014f, bx + 0.135f, 1.078f, bz + 0.014f, 0.10f, 0.11f, 0.12f, TextureAtlasBuilder.TILE_METAL)
            mesh.addBox(bx - 0.014f, 1.062f, bz - 0.135f, bx + 0.014f, 1.078f, bz + 0.135f, 0.10f, 0.11f, 0.12f, TextureAtlasBuilder.TILE_METAL)
        }
        mesh.bucket(TextureAtlasBuilder.TILE_METAL).addLatheProfile(
            10.56f, 1.078f, 5.14f,
            listOf(0.112f to 0f, 0.126f to 0.15f, 0.08f to 0.185f, 0.024f to 0.215f),
            segments = 8, r = TINT_COPPER.first, g = TINT_COPPER.second, b = TINT_COPPER.third,
            capBottom = false, capTop = true
        )
        mesh.addBox(10.19f, 0.045f, 4.78f, 10.26f, 0.93f, 5.82f, 0.24f, 0.25f, 0.28f, TextureAtlasBuilder.TILE_METAL)
        mesh.addBox(10.176f, 0.78f, 4.79f, 10.202f, 0.92f, 5.81f, 0.38f, 0.40f, 0.44f, TextureAtlasBuilder.TILE_METAL)
        for (kz in listOf(4.96f, 5.20f, 5.44f, 5.68f)) {
            mesh.addBox(10.152f, 0.825f, kz - 0.030f, 10.186f, 0.885f, kz + 0.030f, TINT_CHROME.first, TINT_CHROME.second, TINT_CHROME.third, TextureAtlasBuilder.TILE_METAL)
        }
        mesh.addBox(10.174f, 0.18f, 4.82f, 10.202f, 0.76f, 5.78f, 0.30f, 0.32f, 0.36f, TextureAtlasBuilder.TILE_METAL)
        mesh.addBox(10.168f, 0.27f, 4.96f, 10.182f, 0.60f, 5.64f, TINT_GLASS_DARK.first, TINT_GLASS_DARK.second, TINT_GLASS_DARK.third, TextureAtlasBuilder.TILE_METAL)
        mesh.addBox(10.132f, 0.66f, 4.95f, 10.166f, 0.698f, 5.65f, TINT_CHROME.first, TINT_CHROME.second, TINT_CHROME.third, TextureAtlasBuilder.TILE_METAL)
        mesh.addBox(10.176f, 0.055f, 4.82f, 10.202f, 0.155f, 5.78f, 0.20f, 0.21f, 0.24f, TextureAtlasBuilder.TILE_METAL)
        mesh.addBox(10.148f, 0.095f, 5.14f, 10.174f, 0.120f, 5.46f, TINT_CHROME.first, TINT_CHROME.second, TINT_CHROME.third, TextureAtlasBuilder.TILE_METAL)
        mesh.addBox(10.34f, 2.02f, 4.86f, 11.370f, 2.18f, 5.88f, 0.42f, 0.44f, 0.48f, TextureAtlasBuilder.TILE_METAL)
        mesh.addBox(10.65f, 2.17f, 5.08f, 11.370f, 2.86f, 5.66f, 0.36f, 0.38f, 0.42f, TextureAtlasBuilder.TILE_METAL)
        mesh.addBox(10.68f, 1.995f, 5.05f, 10.96f, 2.025f, 5.69f, 1.0f, 0.94f, 0.78f, TextureAtlasBuilder.TILE_LAMP_GLOW)
    }

    // -------------------------------------------------------------------------
    // 16. Washroom Porcelain Toilet
    // -------------------------------------------------------------------------

    fun addPorcelainToilet(
        mesh: MultiMaterialMeshBuilder,
        colliders: MutableList<Aabb>,
        cx: Float, floorY: Float, cz: Float
    ) {
        mesh.bucket(TextureAtlasBuilder.TILE_WHITE_SOLID).addLatheProfile(
            cx, floorY, cz,
            listOf(0.19f to 0f, 0.13f to 0.16f, 0.22f to 0.33f, 0.255f to 0.42f),
            segments = 10, r = TINT_PORCELAIN.first, g = TINT_PORCELAIN.second, b = TINT_PORCELAIN.third,
            capBottom = false, capTop = true
        )
        mesh.addCylinder(cx, floorY + 0.42f, cz, 0.258f, 0.036f, 10, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addCylinder(cx, floorY + 0.448f, cz, 0.172f, 0.014f, 8, 0.22f, 0.22f, 0.24f, TextureAtlasBuilder.TILE_WHITE_SOLID)
        mesh.addBox(-11.334f, floorY + 0.40f, cz - 0.41f, -10.97f, floorY + 0.96f, cz + 0.41f, TINT_PORCELAIN.first, TINT_PORCELAIN.second, TINT_PORCELAIN.third, TextureAtlasBuilder.TILE_WHITE_SOLID)
        mesh.addBox(-11.34f, floorY + 0.955f, cz - 0.44f, -10.94f, floorY + 1.02f, cz + 0.44f, TINT_PORCELAIN.first, TINT_PORCELAIN.second, TINT_PORCELAIN.third, TextureAtlasBuilder.TILE_WHITE_SOLID)
        mesh.addBox(-11.03f, floorY + 0.86f, cz + 0.42f, -10.93f, floorY + 0.90f, cz + 0.53f, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
        colliders.add(Aabb(-11.36f, floorY, cz - 0.45f, -10.42f, floorY + 1.02f, cz + 0.45f))
    }

    // -------------------------------------------------------------------------
    // 17. Shelving Racks, Filing Cabinet, Steamer Trunk, Stool, Boiler, Plants, Books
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
            mesh.addBox(minX, sy, minZ, maxX, sy + 0.072f, maxZ, TINT_OAK_WOOD.first, TINT_OAK_WOOD.second, TINT_OAK_WOOD.third, TextureAtlasBuilder.MAT_OAK_FURNITURE)
            mesh.addBox(minX, sy - 0.01f, maxZ - 0.03f, maxX, sy + 0.076f, maxZ + 0.006f, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        }
        val postXs = if (sx > 1.8f) listOf(minX + 0.04f, (minX + maxX) * 0.5f, maxX - 0.04f) else listOf(minX + 0.04f, maxX - 0.04f)
        for (px in postXs) {
            for (pz in listOf(minZ + 0.04f, maxZ - 0.04f)) {
                mesh.addBox(px - 0.035f, floorY + 0.002f, pz - 0.035f, px + 0.035f, topY, pz + 0.035f, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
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
        mesh.addBox(minX, floorY + 0.002f, minZ, maxX, maxY, maxZ, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addBox(minX - 0.022f, maxY - 0.04f, minZ - 0.022f, maxX + 0.022f, maxY + 0.02f, maxZ + 0.022f, TINT_DEEP_WALNUT.first, TINT_DEEP_WALNUT.second, TINT_DEEP_WALNUT.third, TextureAtlasBuilder.TILE_MAHOGANY)
        val midZ = (minZ + maxZ) * 0.5f
        for (dy in listOf(0.26f, 0.64f, 1.02f, 1.38f)) {
            mesh.addBox(minX - 0.032f, floorY + dy - 0.145f, minZ + 0.08f, minX + 0.006f, floorY + dy + 0.145f, maxZ - 0.08f, TINT_WARM_WOOD.first, TINT_WARM_WOOD.second, TINT_WARM_WOOD.third, TextureAtlasBuilder.MAT_OAK_FURNITURE)
            mesh.addBox(minX - 0.044f, floorY + dy + 0.038f, midZ - 0.065f, minX - 0.030f, floorY + dy + 0.085f, midZ + 0.065f, TINT_AGED_BRASS.first, TINT_AGED_BRASS.second, TINT_AGED_BRASS.third, TextureAtlasBuilder.TILE_METAL)
            mesh.addBox(minX - 0.056f, floorY + dy - 0.042f, midZ - 0.072f, minX - 0.028f, floorY + dy + 0.004f, midZ + 0.072f, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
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
        mesh.addBox(minX, floorY + 0.002f, minZ, maxX, maxY - 0.12f, maxZ, TINT_WARM_WOOD.first, TINT_WARM_WOOD.second, TINT_WARM_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addChamferedBox(minX - 0.012f, maxY - 0.13f, minZ - 0.012f, maxX + 0.012f, maxY + 0.01f, maxZ + 0.012f, 0.032f, TINT_DEEP_WALNUT.first, TINT_DEEP_WALNUT.second, TINT_DEEP_WALNUT.third, TextureAtlasBuilder.TILE_MAHOGANY)
        mesh.addBox(minX - 0.014f, maxY - 0.20f, minZ - 0.014f, maxX + 0.014f, maxY - 0.155f, maxZ + 0.014f, TINT_AGED_BRASS.first, TINT_AGED_BRASS.second, TINT_AGED_BRASS.third, TextureAtlasBuilder.TILE_METAL)
        for (rz in listOf(minZ + 0.20f, maxZ - 0.20f)) {
            mesh.addBox(minX - 0.022f, floorY + 0.01f, rz - 0.042f, maxX + 0.022f, maxY + 0.018f, rz + 0.042f, TINT_DARK_WOOD.first, TINT_DARK_WOOD.second, TINT_DARK_WOOD.third, TextureAtlasBuilder.TILE_MAHOGANY)
            mesh.addBox(minX - 0.030f, maxY - 0.23f, rz - 0.036f, minX - 0.014f, maxY - 0.13f, rz + 0.036f, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
        }
        mesh.addBox(minX - 0.032f, maxY - 0.30f, midZ - 0.065f, minX - 0.004f, maxY - 0.14f, midZ + 0.065f, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
        colliders.add(Aabb(minX, floorY, minZ, maxX, maxY, maxZ))
    }

    fun addWorkshopStool(
        mesh: MultiMaterialMeshBuilder,
        cx: Float, floorY: Float, cz: Float
    ) {
        mesh.addCylinder(cx, floorY + 0.46f, cz, 0.235f, 0.065f, 10, TINT_OAK_WOOD.first, TINT_OAK_WOOD.second, TINT_OAK_WOOD.third, TextureAtlasBuilder.MAT_OAK_FURNITURE)
        for (i in 0 until 4) {
            val yaw = i * 90f + 45f
            val rad = Math.toRadians(yaw.toDouble()).toFloat()
            mesh.addOrientedBox(cx + sin(rad) * 0.14f, floorY + 0.235f, cz + cos(rad) * 0.14f, 0.022f, 0.245f, 0.022f, yawDeg = yaw, pitchDeg = -9f, r = TINT_DARK_WOOD.first, g = TINT_DARK_WOOD.second, b = TINT_DARK_WOOD.third, materialId = TextureAtlasBuilder.TILE_MAHOGANY)
        }
        mesh.addCylinder(cx, floorY + 0.16f, cz, 0.185f, 0.026f, 8, TINT_IRON.first, TINT_IRON.second, TINT_IRON.third, TextureAtlasBuilder.TILE_METAL)
    }

    fun addBoilerFurnace(
        mesh: MultiMaterialMeshBuilder,
        colliders: MutableList<Aabb>,
        losBlockers: MutableList<Aabb>,
        cx: Float, floorY: Float, cz: Float
    ) {
        mesh.bucket(TextureAtlasBuilder.TILE_METAL).addLatheProfile(
            cx, floorY, cz,
            listOf(0.75f to 0f, 0.72f to 0.14f, 0.72f to 1.88f, 0.62f to 1.98f, 0.20f to 2.12f),
            segments = 10, r = 0.27f, g = 0.29f, b = 0.33f,
            capBottom = false, capTop = true
        )
        for (ry in listOf(0.65f, 1.35f)) {
            mesh.addCylinder(cx, floorY + ry, cz, 0.735f, 0.055f, 10, TINT_IRON.first, TINT_IRON.second, TINT_IRON.third, TextureAtlasBuilder.TILE_METAL)
        }
        mesh.addCylinder(cx, floorY + 2.06f, cz, 0.185f, 0.76f, 8, TINT_COPPER.first, TINT_COPPER.second, TINT_COPPER.third, TextureAtlasBuilder.TILE_METAL)
        mesh.addBox(cx, floorY + 2.42f, cz - 0.10f, 1.0f, floorY + 2.58f, cz + 0.10f, TINT_COPPER.first, TINT_COPPER.second, TINT_COPPER.third, TextureAtlasBuilder.TILE_METAL)
        mesh.addBox(cx - 0.28f, floorY + 0.26f, cz + 0.69f, cx + 0.28f, floorY + 0.68f, cz + 0.77f, TINT_IRON.first, TINT_IRON.second, TINT_IRON.third, TextureAtlasBuilder.TILE_METAL)
        mesh.addBox(cx - 0.16f, floorY + 0.42f, cz + 0.75f, cx + 0.16f, floorY + 0.49f, cz + 0.78f, 1.0f, 0.42f, 0.10f, TextureAtlasBuilder.TILE_LAMP_GLOW)
        mesh.addCylinder(cx, floorY + 1.02f, cz + 0.73f, 0.105f, 0.04f, 8, TINT_BRASS.first, TINT_BRASS.second, TINT_BRASS.third, TextureAtlasBuilder.TILE_METAL)
        mesh.addCylinder(cx, floorY + 1.03f, cz + 0.765f, 0.082f, 0.012f, 8, TINT_PORCELAIN.first, TINT_PORCELAIN.second, TINT_PORCELAIN.third, TextureAtlasBuilder.TILE_WHITE_SOLID)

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
        mesh.bucket(TextureAtlasBuilder.TILE_FIREPLACE_BRICK).addLatheProfile(
            cx, floorY, cz,
            listOf(
                0.145f * scale to 0f,
                0.225f * scale to 0.22f * scale,
                0.245f * scale to 0.31f * scale,
                0.215f * scale to 0.345f * scale
            ),
            segments = 8, r = TINT_TERRACOTTA.first, g = TINT_TERRACOTTA.second, b = TINT_TERRACOTTA.third,
            capBottom = false, capTop = false
        )
        mesh.addCylinder(cx, floorY + 0.31f * scale, cz, 0.21f * scale, 0.02f * scale, 8, TINT_SOIL.first, TINT_SOIL.second, TINT_SOIL.third, TextureAtlasBuilder.MAT_MUD_SOIL)
        mesh.addTaperedCylinder(cx, floorY + 0.31f * scale, cz, 0.036f * scale, 0.020f * scale, 0.30f * scale, 6, 0.42f, 0.30f, 0.20f, TextureAtlasBuilder.MAT_BARK_PINE)
        mesh.addRoundedDome(cx, floorY + 0.36f * scale, cz, 0.29f * scale, 0.24f * scale, 0.29f * scale, 2, 6, 0.88f, 0.94f, 0.84f, TextureAtlasBuilder.TILE_FOLIAGE)
        mesh.addRoundedDome(cx + 0.11f * scale, floorY + 0.47f * scale, cz - 0.07f * scale, 0.17f * scale, 0.18f * scale, 0.17f * scale, 2, 6, 0.95f, 1.0f, 0.88f, TextureAtlasBuilder.TILE_FOLIAGE)
        mesh.addRoundedDome(cx - 0.10f * scale, floorY + 0.45f * scale, cz + 0.09f * scale, 0.16f * scale, 0.17f * scale, 0.16f * scale, 2, 6, 0.92f, 0.98f, 0.86f, TextureAtlasBuilder.TILE_FOLIAGE)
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
        // Group books into lightweight crisp volumes (every 2 books merged visually as thick tome)
        var curX = minX
        val blocks = (count + 1) / 2
        for (i in 0 until blocks) {
            val w = 0.088f + ((i + seedOffset) % 3) * 0.022f
            val h = 0.22f + ((i * 7 + seedOffset) % 4) * 0.032f
            val col = palette[(i + seedOffset) % palette.size]
            val z0 = zBack + ((i * 3) % 2) * 0.025f
            mesh.addBox(curX, shelfTopY, z0, curX + w, shelfTopY + h, zFront, col.first, col.second, col.third, TextureAtlasBuilder.TILE_FABRIC_SOFA)
            curX += w + 0.012f
        }
    }
}
