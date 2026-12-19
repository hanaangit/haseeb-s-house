package com.example.game.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.opengl.GLES20
import android.opengl.GLUtils
import com.example.R
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Generates high-resolution pixel-synthesized PBR-style material textures (512x512 / 256x256
 * with GL_REPEAT world tiling for architecture & dedicated CLAMP_TO_EDGE textures for doors,
 * rugs, and bundled gallery paintings), plus the compact 4x4 atlas used by MenuHaseebView.
 */
object TextureAtlasBuilder {

    // Core material / tile IDs (0..15 match legacy 4x4 atlas indices; 16..22 are dedicated textures)
    const val TILE_OAK_FLOOR = 0
    const val TILE_WALLPAPER = 1
    const val TILE_KITCHEN = 2
    const val TILE_BATHROOM = 3 // Warm Cream Veined Calacatta Marble (zero blue!)
    const val TILE_BASEMENT_STONE = 4
    const val TILE_MAHOGANY = 5
    const val TILE_RUG_RED = 6
    const val TILE_FABRIC_SOFA = 7
    const val TILE_FIREPLACE_BRICK = 8
    const val TILE_CEILING = 9
    const val TILE_METAL = 10
    const val TILE_PAINTING = 11
    const val TILE_WHITE_SOLID = 12
    const val TILE_LAMP_GLOW = 13
    const val TILE_GRANITE = 14
    const val TILE_FOLIAGE = 15

    const val MAT_WASHROOM_SLATE = 16
    const val MAT_OAK_FURNITURE = 17
    const val MAT_DOOR_WOOD = 18
    const val MAT_DOOR_GATE = 19
    const val MAT_PAINTING_ADAM = 20
    const val MAT_PAINTING_MONA = 21
    const val MAT_PAINTING_PEARL = 22
    const val MAT_PAINTING_SCREAM = 23
    const val MAT_BED_LINEN = 24
    const val MAT_ROOF_SHINGLE = 25
    const val MAT_BARK_PINE = 26
    const val MAT_NIGHT_SKY = 27
    const val MAT_MOON_DISC = 28
    const val MAT_PAINTING_STARRY = 29
    const val MAT_PAINTING_NIGHT_WATCH = 30
    const val MAT_GRAVEL_PATH = 31
    const val MAT_MUD_SOIL = 32
    const val MAT_BACKYARD_TERRAIN = 33
    const val MAT_EXT_WINDOW_GLOW = 34
    const val MAT_WATER = 35

    /**
     * Uploads dedicated high-resolution GL textures (bundled CC0 photo maps + paintings)
     * for HouseRenderer static geometry, doors, props, items, and wall-mounted artwork.
     */
    fun uploadMaterialTextures(
        context: Context,
        profile: QualityProfile = QualityProfile.BALANCED
    ): Map<Int, Int> {
        val map = HashMap<Int, Int>(36)
        val cap = minOf(profile.maxTextureSize, queryMaxTextureSize())
        val targetConfig = if (profile.useRgb565) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888

        fun gen(matId: Int, size: Int, repeat: Boolean, preserveAlpha: Boolean = false, builder: (IntArray, Int) -> Unit) {
            val effSize = minOf(size, cap).coerceAtLeast(32)
            map[matId] = try {
                val px = IntArray(effSize * effSize)
                builder(px, effSize)
                val rawBmp = Bitmap.createBitmap(px, effSize, effSize, Bitmap.Config.ARGB_8888)
                val bmp = if (!preserveAlpha && targetConfig == Bitmap.Config.RGB_565) {
                    runCatching { rawBmp.copy(Bitmap.Config.RGB_565, false) }.getOrNull()?.also { rawBmp.recycle() } ?: rawBmp
                } else {
                    rawBmp
                }
                uploadBitmapToGl(bmp, repeat = repeat).also { bmp.recycle() }
            } catch (_: Throwable) {
                0
            }
        }

        // Real bundled CC0 photographic materials (RGB_565 opaque, auto-downsampled on 2-3 GB RAM phones)
        map[TILE_OAK_FLOOR] = uploadDrawableTexture(context, R.drawable.tex_oak_floor, repeat = true, profile = profile)
        map[TILE_WALLPAPER] = uploadDrawableTexture(context, R.drawable.tex_wallpaper, repeat = true, profile = profile)
        map[TILE_KITCHEN] = uploadDrawableTexture(context, R.drawable.tex_kitchen_tile, repeat = true, profile = profile)
        map[TILE_BATHROOM] = uploadDrawableTexture(context, R.drawable.tex_cream_marble, repeat = true, profile = profile)
        map[TILE_BASEMENT_STONE] = uploadDrawableTexture(context, R.drawable.tex_basement_stone, repeat = true, profile = profile)
        map[TILE_MAHOGANY] = uploadDrawableTexture(context, R.drawable.tex_mahogany_wood, repeat = true, profile = profile)
        map[TILE_RUG_RED] = uploadDrawableTexture(context, R.drawable.tex_persian_rug, repeat = false, profile = profile)
        map[TILE_FABRIC_SOFA] = uploadDrawableTexture(context, R.drawable.tex_velvet_fabric, repeat = true, profile = profile)
        map[TILE_FIREPLACE_BRICK] = uploadDrawableTexture(context, R.drawable.tex_fireplace_brick, repeat = true, profile = profile)
        map[TILE_CEILING] = uploadDrawableTexture(context, R.drawable.tex_plaster_ceiling, repeat = true, profile = profile)
        map[TILE_METAL] = uploadDrawableTexture(context, R.drawable.tex_brushed_metal, repeat = true, profile = profile)
        gen(TILE_PAINTING, 256, repeat = false) { px, s -> renderFallbackPortrait(px, s) }
        map[TILE_WHITE_SOLID] = uploadDrawableTexture(context, R.drawable.tex_porcelain, repeat = true, profile = profile)
        gen(TILE_LAMP_GLOW, 128, repeat = false) { px, s -> renderLampGlow(px, s) }
        map[TILE_GRANITE] = uploadDrawableTexture(context, R.drawable.tex_dark_granite, repeat = true, profile = profile)
        map[TILE_FOLIAGE] = uploadDrawableTexture(context, R.drawable.tex_foliage_turf, repeat = true, profile = profile)

        map[MAT_WASHROOM_SLATE] = uploadDrawableTexture(context, R.drawable.tex_washroom_slate, repeat = true, profile = profile)
        map[MAT_OAK_FURNITURE] = uploadDrawableTexture(context, R.drawable.tex_oak_furniture, repeat = true, profile = profile)
        map[MAT_DOOR_WOOD] = uploadDrawableTexture(context, R.drawable.tex_door_wood, repeat = true, profile = profile)
        map[MAT_DOOR_GATE] = uploadDrawableTexture(context, R.drawable.tex_iron_gate, repeat = true, profile = profile)
        map[MAT_BED_LINEN] = uploadDrawableTexture(context, R.drawable.tex_bed_linen, repeat = true, profile = profile)
        map[MAT_ROOF_SHINGLE] = uploadDrawableTexture(context, R.drawable.tex_roof_shingle, repeat = true, profile = profile)
        map[MAT_BARK_PINE] = uploadDrawableTexture(context, R.drawable.tex_pine_bark, repeat = true, profile = profile)
        gen(MAT_NIGHT_SKY, 256, repeat = true) { px, s -> renderHauntedNightSky(px, s) }
        gen(MAT_MOON_DISC, 128, repeat = false, preserveAlpha = true) { px, s -> renderPaleMoonDisc(px, s) }
        gen(MAT_EXT_WINDOW_GLOW, 128, repeat = false) { px, s -> renderLitManorWindow(px, s) }

        map[MAT_PAINTING_ADAM] = uploadDrawableTexture(context, R.drawable.painting_creation_adam, repeat = false, profile = profile)
        map[MAT_PAINTING_MONA] = uploadDrawableTexture(context, R.drawable.painting_mona_lisa, repeat = false, profile = profile)
        map[MAT_PAINTING_PEARL] = uploadDrawableTexture(context, R.drawable.painting_pearl_earring, repeat = false, profile = profile)
        map[MAT_PAINTING_SCREAM] = uploadDrawableTexture(context, R.drawable.painting_the_scream, repeat = false, profile = profile)
        map[MAT_PAINTING_STARRY] = uploadDrawableTexture(context, R.drawable.painting_starry_night, repeat = false, profile = profile)
        map[MAT_PAINTING_NIGHT_WATCH] = uploadDrawableTexture(context, R.drawable.painting_night_watch, repeat = false, profile = profile)
        map[MAT_GRAVEL_PATH] = uploadDrawableTexture(context, R.drawable.tex_gravel_path, repeat = true, profile = profile)
        map[MAT_MUD_SOIL] = uploadDrawableTexture(context, R.drawable.tex_mud_soil, repeat = true, profile = profile)
        gen(MAT_WATER, 256, repeat = true) { px, s -> renderMoonlitWaterTexture(px, s) }

        return map
    }

    /**
     * Builds a compact 4x4 texture atlas scaled to the active device QualityProfile
     * (512x512 on LOW, 768x768 on BALANCED, 1024x1024 on HIGH) in RGB_565.
     */
    fun uploadHouseAtlasTexture(
        context: Context,
        profile: QualityProfile = QualityProfile.BALANCED
    ): Int {
        val maxGl = queryMaxTextureSize()
        val tile = minOf(profile.atlasTileSize, 128, maxGl / 4).coerceAtLeast(64)
        val atlasSize = tile * 4
        val atlasConfig = if (profile.useRgb565) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888
        val atlasBmp = try {
            Bitmap.createBitmap(atlasSize, atlasSize, atlasConfig)
        } catch (_: Throwable) {
            return 0
        }
        val canvas = Canvas(atlasBmp)
        val dstRect = Rect()
        val buf = IntArray(tile * tile)

        val drawableTiles: Map<Int, Int> = mapOf(
            TILE_OAK_FLOOR to R.drawable.tex_oak_floor,
            TILE_WALLPAPER to R.drawable.tex_wallpaper,
            TILE_KITCHEN to R.drawable.tex_kitchen_tile,
            TILE_BATHROOM to R.drawable.tex_cream_marble,
            TILE_BASEMENT_STONE to R.drawable.tex_basement_stone,
            TILE_MAHOGANY to R.drawable.tex_mahogany_wood,
            TILE_RUG_RED to R.drawable.tex_persian_rug,
            TILE_FABRIC_SOFA to R.drawable.tex_velvet_fabric,
            TILE_FIREPLACE_BRICK to R.drawable.tex_fireplace_brick,
            TILE_CEILING to R.drawable.tex_plaster_ceiling,
            TILE_METAL to R.drawable.tex_brushed_metal,
            TILE_WHITE_SOLID to R.drawable.tex_porcelain,
            TILE_GRANITE to R.drawable.tex_dark_granite,
            TILE_FOLIAGE to R.drawable.tex_foliage_turf
        )

        for (idx in 0 until 16) {
            val ox = (idx % 4) * tile
            val oy = (idx / 4) * tile
            dstRect.set(ox, oy, ox + tile, oy + tile)

            val resId = drawableTiles[idx]
            if (resId != null) {
                val raw = decodeSampledResource(context, resId, tile, atlasConfig)
                if (raw != null) {
                    canvas.drawBitmap(raw, null, dstRect, null)
                    raw.recycle()
                }
            } else {
                try {
                    if (idx == TILE_LAMP_GLOW) {
                        renderLampGlow(buf, tile)
                    } else {
                        renderFallbackPortrait(buf, tile)
                    }
                    val procBmp = Bitmap.createBitmap(buf, tile, tile, Bitmap.Config.ARGB_8888)
                    canvas.drawBitmap(procBmp, null, dstRect, null)
                    procBmp.recycle()
                } catch (_: Throwable) {
                    // Leave tile blank rather than aborting atlas upload
                }
            }
        }

        val texId = uploadBitmapToGl(atlasBmp, repeat = false)
        atlasBmp.recycle()
        return texId
    }

    fun uploadHaseebTexture(
        context: Context,
        profile: QualityProfile = QualityProfile.BALANCED
    ): Int = uploadDrawableTexture(context, R.drawable.tex_haseeb_atlas, repeat = false, profile = profile)

    internal fun queryMaxTextureSize(): Int {
        return try {
            val arr = IntArray(1)
            GLES20.glGetIntegerv(GLES20.GL_MAX_TEXTURE_SIZE, arr, 0)
            if (arr[0] in 256..16384) arr[0] else 1024
        } catch (_: Throwable) {
            1024
        }
    }

    internal fun computeSampleSize(srcW: Int, srcH: Int, maxDim: Int): Int {
        if (srcW <= 0 || srcH <= 0 || maxDim <= 0) return 1
        var sample = 1
        while (srcW / sample > maxDim || srcH / sample > maxDim) {
            sample = sample shl 1
        }
        return sample
    }

    private fun decodeSampledResource(
        context: Context,
        resId: Int,
        maxDim: Int,
        preferredConfig: Bitmap.Config
    ): Bitmap? {
        val bounds = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
            inScaled = false
        }
        runCatching { BitmapFactory.decodeResource(context.resources, resId, bounds) }
        var sampleSize = computeSampleSize(bounds.outWidth, bounds.outHeight, maxDim)
        repeat(3) {
            try {
                val opts = BitmapFactory.Options().apply {
                    inScaled = false
                    inSampleSize = sampleSize
                    inPreferredConfig = preferredConfig
                }
                return BitmapFactory.decodeResource(context.resources, resId, opts)
            } catch (_: OutOfMemoryError) {
                sampleSize = sampleSize shl 1
            } catch (_: Throwable) {
                return null
            }
        }
        return null
    }

    private fun uploadDrawableTexture(
        context: Context,
        resId: Int,
        repeat: Boolean,
        profile: QualityProfile = QualityProfile.BALANCED
    ): Int {
        val maxDim = minOf(profile.maxTextureSize, queryMaxTextureSize()).coerceAtLeast(128)
        val preferred = if (profile.useRgb565) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888
        val bmp = decodeSampledResource(context, resId, maxDim, preferred) ?: return 0
        val texId = uploadBitmapToGl(bmp, repeat = repeat)
        bmp.recycle()
        return texId
    }

    internal fun isPowerOfTwo(n: Int): Boolean = n > 0 && (n and (n - 1)) == 0

    private fun uploadBitmapToGl(bitmap: Bitmap, repeat: Boolean): Int {
        if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return 0
        val isPot = isPowerOfTwo(bitmap.width) && isPowerOfTwo(bitmap.height)
        return try {
            val ids = IntArray(1)
            GLES20.glGenTextures(1, ids, 0)
            if (ids[0] == 0) return 0
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ids[0])
            val minFilter = if (isPot) GLES20.GL_LINEAR_MIPMAP_NEAREST else GLES20.GL_LINEAR
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, minFilter)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            val wrap = if (repeat && isPot) GLES20.GL_REPEAT else GLES20.GL_CLAMP_TO_EDGE
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, wrap)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, wrap)
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
            if (isPot) {
                GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
                if (GLES20.glGetError() != GLES20.GL_NO_ERROR) {
                    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
                }
            }
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
            ids[0]
        } catch (_: Throwable) {
            0
        }
    }

    // =========================================================================
    // FAST TILEABLE NOISE & COLOR MATH (ZERO PER-PIXEL ALLOCATIONS)
    // =========================================================================

    private fun hash2(ix: Int, iy: Int, seed: Int): Float {
        var n = ix * 374761393 + iy * 668265263 + seed * 1442695041
        n = (n xor (n ushr 13)) * 1274126177
        n = n xor (n ushr 16)
        return (n and 0xFFFF) / 65535f
    }

    private fun tileNoise(u: Float, v: Float, period: Int, seed: Int): Float {
        val x = ((u % 1f) + 1f) % 1f * period
        val y = ((v % 1f) + 1f) % 1f * period
        val x0 = floor(x).toInt()
        val y0 = floor(y).toInt()
        val fx = x - x0
        val fy = y - y0
        val sx = fx * fx * (3f - 2f * fx)
        val sy = fy * fy * (3f - 2f * fy)
        val ix0 = ((x0 % period) + period) % period
        val iy0 = ((y0 % period) + period) % period
        val ix1 = (ix0 + 1) % period
        val iy1 = (iy0 + 1) % period

        val a = hash2(ix0, iy0, seed)
        val b = hash2(ix1, iy0, seed)
        val c = hash2(ix0, iy1, seed)
        val d = hash2(ix1, iy1, seed)
        val top = a + (b - a) * sx
        val bot = c + (d - c) * sx
        return top + (bot - top) * sy
    }

    private fun fbmTile(u: Float, v: Float, basePeriod: Int, octaves: Int, seed: Int): Float {
        var sum = 0f
        var amp = 0.5f
        var norm = 0f
        var p = basePeriod
        for (o in 0 until octaves) {
            sum += tileNoise(u, v, p, seed + o * 31) * amp
            norm += amp
            amp *= 0.5f
            p *= 2
        }
        return sum / norm
    }

    private fun rgb(r: Float, g: Float, b: Float): Int {
        val ir = (r * 255f).toInt().coerceIn(0, 255)
        val ig = (g * 255f).toInt().coerceIn(0, 255)
        val ib = (b * 255f).toInt().coerceIn(0, 255)
        return Color.rgb(ir, ig, ib)
    }

    private fun rgba(r: Float, g: Float, b: Float, a: Float): Int {
        val ir = (r * 255f).toInt().coerceIn(0, 255)
        val ig = (g * 255f).toInt().coerceIn(0, 255)
        val ib = (b * 255f).toInt().coerceIn(0, 255)
        val ia = (a * 255f).toInt().coerceIn(0, 255)
        return Color.argb(ia, ir, ig, ib)
    }

    // =========================================================================
    // PROCEDURAL HIGH-RES MATERIAL TEXTURE SYNTHESIS
    // =========================================================================

    private fun renderOakFloor(px: IntArray, s: Int) {
        val plankRows = 8
        val invS = 1f / s
        for (y in 0 until s) {
            val v = y * invS
            val rowF = v * plankRows
            val row = floor(rowF).toInt()
            val fy = rowF - row
            val edgeY = minOf(fy, 1f - fy)
            val rowOffset = ((row * 37) % 10) * 0.1f

            for (x in 0 until s) {
                val u = x * invS
                val uShift = (u + rowOffset) % 1f
                val colF = uShift * 2f
                val col = floor(colF).toInt()
                val fx = colF - col
                val edgeX = minOf(fx, 1f - fx)

                val plankSeed = row * 17 + col * 53
                val plankVar = (hash2(row, col, 11) - 0.5f) * 0.14f

                val grainWarp = fbmTile(uShift, v + row * 0.13f, 8, 3, 101 + plankSeed) * 2.2f
                val ring = 0.5f + 0.5f * sin((v * 54f + grainWarp * 6.5f) * PI.toFloat())
                val fineFiber = tileNoise(uShift * 1.5f, v * 8f, 32, 203) * 0.12f

                var tone = 0.44f + plankVar + ring * 0.11f + fineFiber - 0.06f
                // Plank bevel & dark seam
                if (edgeY < 0.045f || edgeX < 0.015f) {
                    val seam = minOf(edgeY / 0.045f, edgeX / 0.015f).coerceIn(0f, 1f)
                    tone *= 0.34f + 0.66f * seam
                }
                // Subtle wood knot near center of alternating planks
                val kx = abs(fx - 0.62f)
                val ky = abs(fy - 0.50f) * 0.45f
                val kd = sqrt(kx * kx + ky * ky)
                if ((row + col) % 2 == 0 && kd < 0.08f) {
                    tone *= 0.68f + 0.32f * (kd / 0.08f)
                }

                px[y * s + x] = rgb(tone * 1.06f, tone * 0.72f, tone * 0.44f)
            }
        }
    }

    private fun renderWoodGrain(px: IntArray, s: Int, darkWalnut: Boolean) {
        val invS = 1f / s
        val seed = if (darkWalnut) 401 else 509
        for (y in 0 until s) {
            val v = y * invS
            val vEdge = minOf((v * 4f) % 1f, 1f - ((v * 4f) % 1f))
            for (x in 0 until s) {
                val u = x * invS
                val uPlank = (u * 4f) % 1f
                val uEdge = minOf(uPlank, 1f - uPlank)
                val warp = fbmTile(u, v, 4, 3, seed) * 2.5f
                val rings = 0.5f + 0.5f * sin((u * 14f + warp * 3.8f) * PI.toFloat())
                val pore = tileNoise(u * 8f, v * 2.5f, 48, seed + 17) * 0.12f
                var base = if (darkWalnut) {
                    0.26f + rings * 0.13f + pore
                } else {
                    0.46f + rings * 0.16f + pore
                }
                // Crisp routed carpentry grooves & miter bevel highlights
                if (uEdge < 0.022f || vEdge < 0.016f) {
                    base *= 0.62f
                } else if (uEdge < 0.044f) {
                    base *= 1.09f
                }
                px[y * s + x] = if (darkWalnut) {
                    rgb(base * 1.10f, base * 0.66f, base * 0.44f)
                } else {
                    rgb(base * 1.08f, base * 0.80f, base * 0.52f)
                }
            }
        }
    }

    private fun renderDamaskWallpaper(px: IntArray, s: Int) {
        val invS = 1f / s
        for (y in 0 until s) {
            val v = y * invS
            for (x in 0 until s) {
                val u = x * invS
                // Linen plaster weave + aged patina
                val weave = ((x + y) and 1) * 0.014f + fbmTile(u, v, 8, 3, 701) * 0.08f
                // Vertical damask stripe + ornate repeating diamond/medallion scroll
                val stripe = 0.5f + 0.5f * cos(u * 8f * PI.toFloat())
                val mu = ((u * 4f) % 1f) - 0.5f
                val mv = ((v * 4f) % 1f) - 0.5f
                val d = sqrt(mu * mu + mv * mv)
                val petal = 0.5f + 0.5f * cos(kotlin.math.atan2(mv, mu) * 6f)
                val motif = if (d < 0.28f) (1f - d / 0.28f) * (0.55f + 0.45f * petal) else 0f
                val diamond = if (abs(mu) + abs(mv) in 0.34f..0.42f) 0.35f else 0f

                val valTone = 0.30f + weave + stripe * 0.055f + motif * 0.085f + diamond * 0.05f
                // Rich warm haunted manor crimson-taupe plaster tint
                px[y * s + x] = rgb(valTone * 1.12f, valTone * 0.96f, valTone * 0.82f)
            }
        }
    }

    private fun renderCreamMarbleWall(px: IntArray, s: Int) {
        val invS = 1f / s
        val tiles = 4
        for (y in 0 until s) {
            val v = y * invS
            val ty = (v * tiles) % 1f
            val edgeY = minOf(ty, 1f - ty)
            for (x in 0 until s) {
                val u = x * invS
                val row = floor(v * tiles).toInt()
                val uShift = (u + (row and 1) * 0.125f) % 1f
                val tx = (uShift * tiles) % 1f
                val edgeX = minOf(tx, 1f - tx)

                val n1 = fbmTile(u, v, 4, 4, 811)
                val veinWave = abs(sin((u * 2.5f + v * 1.8f + n1 * 3.8f) * PI.toFloat()))
                val vein = (1f - veinWave).let { it * it * it * it }
                val softCloud = fbmTile(u, v, 2, 2, 823) * 0.07f

                var r = 0.90f - softCloud - vein * 0.18f
                var g = 0.85f - softCloud - vein * 0.20f
                var b = 0.76f - softCloud - vein * 0.22f

                // Warm taupe stone grout lines
                if (edgeX < 0.022f || edgeY < 0.022f) {
                    r *= 0.68f; g *= 0.66f; b *= 0.63f
                }
                px[y * s + x] = rgb(r, g, b)
            }
        }
    }

    private fun renderWashroomSlateFloor(px: IntArray, s: Int) {
        val invS = 1f / s
        val tiles = 4
        for (y in 0 until s) {
            val v = y * invS
            val row = floor(v * tiles).toInt()
            val ty = (v * tiles) % 1f
            val edgeY = minOf(ty, 1f - ty)
            for (x in 0 until s) {
                val u = x * invS
                val uShift = (u + (row and 1) * 0.125f) % 1f
                val col = floor(uShift * tiles).toInt()
                val tx = (uShift * tiles) % 1f
                val edgeX = minOf(tx, 1f - tx)

                val tileVar = (hash2(col, row, 907) - 0.5f) * 0.06f
                val stone = fbmTile(u, v, 8, 3, 919) * 0.10f
                var tone = 0.24f + tileVar + stone
                if (edgeX < 0.025f || edgeY < 0.025f) {
                    tone = 0.42f // clean warm grout contrast
                }
                px[y * s + x] = rgb(tone * 1.04f, tone * 1.00f, tone * 0.95f)
            }
        }
    }

    private fun renderKitchenMarbleCheck(px: IntArray, s: Int) {
        val invS = 1f / s
        val tiles = 4
        for (y in 0 until s) {
            val v = y * invS
            val row = floor(v * tiles).toInt()
            val ty = (v * tiles) % 1f
            val edgeY = minOf(ty, 1f - ty)
            for (x in 0 until s) {
                val u = x * invS
                val col = floor(u * tiles).toInt()
                val tx = (u * tiles) % 1f
                val edgeX = minOf(tx, 1f - tx)

                val isLight = ((row + col) and 1) == 0
                val n = fbmTile(u, v, 6, 3, 1021)
                val vein = (1f - abs(sin((u * 3f + v * 2.5f + n * 4f) * PI.toFloat()))).let { it * it * it }
                var base = if (isLight) {
                    0.82f - vein * 0.18f - n * 0.05f
                } else {
                    0.24f + vein * 0.14f + n * 0.05f
                }
                if (edgeX < 0.026f || edgeY < 0.026f) {
                    base *= 0.55f
                }
                px[y * s + x] = rgb(base * 1.02f, base * 0.99f, base * 0.94f)
            }
        }
    }

    private fun renderBasementStone(px: IntArray, s: Int) {
        val invS = 1f / s
        val rows = 6
        for (y in 0 until s) {
            val v = y * invS
            val rowF = v * rows
            val row = floor(rowF).toInt()
            val fy = rowF - row
            val edgeY = minOf(fy, 1f - fy)
            for (x in 0 until s) {
                val u = x * invS
                val uShift = (u + (row and 1) * 0.16f) % 1f
                val colF = uShift * 4f
                val col = floor(colF).toInt()
                val fx = colF - col
                val edgeX = minOf(fx, 1f - fx)

                val jitter = (fbmTile(u, v, 16, 2, 1117) - 0.5f) * 0.04f
                val distEdge = minOf(edgeX, edgeY) + jitter
                val stoneNoise = fbmTile(u, v, 12, 3, 1151) * 0.18f
                val blockVar = (hash2(col, row, 1181) - 0.5f) * 0.10f
                val moss = (fbmTile(u, v, 4, 2, 1193) - 0.55f).coerceAtLeast(0f) * 0.22f

                var tone = 0.28f + stoneNoise + blockVar
                if (distEdge < 0.06f) {
                    tone *= 0.48f
                }
                px[y * s + x] = rgb(tone * 0.96f, tone * 0.98f + moss * 0.35f, tone * 0.95f)
            }
        }
    }

    private fun renderPersianRug(px: IntArray, s: Int) {
        val invS = 1f / s
        for (y in 0 until s) {
            val v = y * invS
            for (x in 0 until s) {
                val u = x * invS
                val weave = tileNoise(u * 12f, v * 12f, 64, 1301) * 0.08f
                val du = abs(u - 0.5f)
                val dv = abs(v - 0.5f)
                val edge = minOf(minOf(u, 1f - u), minOf(v, 1f - v))
                val rad = sqrt(du * du + dv * dv)
                val angle = kotlin.math.atan2((v - 0.5f), (u - 0.5f))

                var r = 0.48f
                var g = 0.10f
                var b = 0.11f

                // Braided fringe + outer antique gold & obsidian borders
                if (v < 0.025f || v > 0.975f) {
                    val fringe = ((x / 3) and 1) * 0.22f
                    r = 0.58f + fringe; g = 0.52f + fringe; b = 0.40f + fringe
                } else if (edge in 0.025f..0.045f || edge in 0.095f..0.112f || edge in 0.145f..0.158f) {
                    r = 0.78f; g = 0.60f; b = 0.26f // gold trim
                } else if (edge in 0.045f..0.095f) {
                    val floral = 0.5f + 0.5f * sin(u * 40f) * cos(v * 40f)
                    r = 0.18f + floral * 0.35f; g = 0.08f + floral * 0.20f; b = 0.09f + floral * 0.08f
                } else {
                    // Crimson field with arabesque diamonds
                    val field = 0.5f + 0.5f * sin(u * 30f) * sin(v * 30f)
                    r += field * 0.06f; g += field * 0.03f
                    // Corner spandrels
                    if (du + dv > 0.68f) {
                        r = 0.16f; g = 0.12f; b = 0.16f
                    }
                    // Ornate central medallion
                    val petalR = 0.19f + 0.035f * cos(angle * 8f)
                    if (rad < petalR) {
                        if (rad > petalR - 0.022f || rad in 0.085f..0.105f) {
                            r = 0.80f; g = 0.62f; b = 0.28f
                        } else if (rad < 0.055f) {
                            r = 0.72f; g = 0.54f; b = 0.24f
                        } else {
                            r = 0.20f; g = 0.10f; b = 0.14f
                        }
                    }
                }
                px[y * s + x] = rgb(r - weave, g - weave * 0.5f, b - weave * 0.5f)
            }
        }
    }

    private fun renderTuftedVelvet(px: IntArray, s: Int) {
        val invS = 1f / s
        for (y in 0 until s) {
            val v = y * invS
            for (x in 0 until s) {
                val u = x * invS
                val twill = if (((x + y) and 3) == 0) -0.04f else 0.02f
                val weaveNoise = tileNoise(u * 8f, v * 8f, 32, 1423) * 0.06f
                // Subtle Chesterfield diamond cushion puff
                val cu = ((u * 4f) % 1f) - 0.5f
                val cv = ((v * 4f) % 1f) - 0.5f
                val d = sqrt(cu * cu + cv * cv)
                val puff = (1f - (d * 1.4f).coerceIn(0f, 1f)) * 0.10f
                val crease = if (abs(abs(cu) - abs(cv)) < 0.06f) -0.05f else 0f
                val shade = 0.76f + twill + weaveNoise + puff + crease
                px[y * s + x] = rgb(shade, shade * 0.97f, shade * 0.94f)
            }
        }
    }

    private fun renderMasonryBrick(px: IntArray, s: Int) {
        val invS = 1f / s
        val rows = 8
        for (y in 0 until s) {
            val v = y * invS
            val rowF = v * rows
            val row = floor(rowF).toInt()
            val fy = rowF - row
            val edgeY = minOf(fy, 1f - fy)
            for (x in 0 until s) {
                val u = x * invS
                val uShift = (u + (row and 1) * 0.125f) % 1f
                val colF = uShift * 4f
                val col = floor(colF).toInt()
                val fx = colF - col
                val edgeX = minOf(fx, 1f - fx)

                val grit = fbmTile(u, v, 16, 3, 1543) * 0.12f
                if (edgeY < 0.08f || edgeX < 0.03f) {
                    val m = 0.30f + grit * 0.5f
                    px[y * s + x] = rgb(m * 0.96f, m * 0.92f, m * 0.85f)
                } else {
                    val bVar = (hash2(col, row, 1559) - 0.5f) * 0.16f
                    val soot = tileNoise(u, v, 6, 1571) * 0.12f
                    val r = (0.48f + bVar + grit - soot).coerceIn(0.16f, 0.78f)
                    val g = (0.22f + bVar * 0.4f + grit * 0.5f - soot * 0.6f).coerceIn(0.08f, 0.44f)
                    val b = (0.17f + bVar * 0.3f + grit * 0.4f - soot * 0.5f).coerceIn(0.06f, 0.36f)
                    px[y * s + x] = rgb(r, g, b)
                }
            }
        }
    }

    private fun renderPlasterCeiling(px: IntArray, s: Int) {
        val invS = 1f / s
        for (y in 0 until s) {
            val v = y * invS
            val edgeY = minOf(v, 1f - v)
            for (x in 0 until s) {
                val u = x * invS
                val edgeX = minOf(u, 1f - u)
                val plaster = fbmTile(u, v, 8, 3, 1619) * 0.09f
                val e = minOf(edgeX, edgeY)
                var tone = 0.52f + plaster
                if (e in 0.04f..0.07f || e < 0.015f) {
                    tone *= 0.68f
                }
                px[y * s + x] = rgb(tone * 1.04f, tone * 0.98f, tone * 0.88f)
            }
        }
    }

    private fun renderBrushedIron(px: IntArray, s: Int) {
        val invS = 1f / s
        for (y in 0 until s) {
            val v = y * invS
            val streak = tileNoise(0.25f, v * 4f, 64, 1721) * 0.09f
            for (x in 0 until s) {
                val u = x * invS
                val pit = fbmTile(u, v, 16, 2, 1747) * 0.08f
                val tone = 0.46f + streak + pit
                px[y * s + x] = rgb(tone * 0.96f, tone * 0.98f, tone * 1.02f)
            }
        }
    }

    private fun renderWarmPorcelain(px: IntArray, s: Int) {
        val invS = 1f / s
        for (y in 0 until s) {
            val v = y * invS
            for (x in 0 until s) {
                val u = x * invS
                val glaze = fbmTile(u, v, 4, 2, 1801) * 0.04f
                val t = 0.93f - glaze
                px[y * s + x] = rgb(t, t * 0.98f, t * 0.94f)
            }
        }
    }

    private fun renderLampGlow(px: IntArray, s: Int) {
        val invS = 1f / s
        for (y in 0 until s) {
            val v = y * invS - 0.5f
            for (x in 0 until s) {
                val u = x * invS - 0.5f
                val d = sqrt(u * u + v * v).coerceIn(0f, 0.7f) / 0.7f
                val r = 1.0f - d * 0.16f
                val g = 0.95f - d * 0.36f
                val b = 0.78f - d * 0.52f
                px[y * s + x] = rgb(r, g, b)
            }
        }
    }

    private fun renderDarkGranite(px: IntArray, s: Int) {
        val invS = 1f / s
        for (y in 0 until s) {
            val v = y * invS
            for (x in 0 until s) {
                val u = x * invS
                val n1 = tileNoise(u * 3f, v * 3f, 64, 1907)
                val n2 = fbmTile(u, v, 12, 3, 1933)
                val fleck = if (n1 > 0.78f) 0.24f else if (n1 < 0.20f) -0.10f else 0f
                val tone = 0.26f + n2 * 0.10f + fleck
                px[y * s + x] = rgb(tone, tone * 0.98f, tone * 0.96f)
            }
        }
    }

    private fun renderFoliageTurf(px: IntArray, s: Int) {
        val invS = 1f / s
        for (y in 0 until s) {
            val v = y * invS
            for (x in 0 until s) {
                val u = x * invS
                val n = fbmTile(u, v, 10, 3, 2011)
                val blade = tileNoise(u * 4f, v * 4f, 48, 2029)
                val g = 0.28f + n * 0.16f + blade * 0.09f
                px[y * s + x] = rgb(g * 0.54f, g, g * 0.44f)
            }
        }
    }

    private fun renderFallbackPortrait(px: IntArray, s: Int) {
        val invS = 1f / s
        for (y in 0 until s) {
            val v = y * invS
            for (x in 0 until s) {
                val u = x * invS
                val edge = minOf(minOf(u, 1f - u), minOf(v, 1f - v))
                px[y * s + x] = when {
                    edge < 0.08f -> rgb(0.28f, 0.18f, 0.10f)
                    edge < 0.11f -> rgb(0.74f, 0.58f, 0.24f)
                    else -> {
                        val vignette = 1f - ((u - 0.5f) * (u - 0.5f) + (v - 0.5f) * (v - 0.5f)) * 1.4f
                        rgb(0.18f * vignette, 0.16f * vignette, 0.15f * vignette)
                    }
                }
            }
        }
    }

    /**
     * Authentic 6-panel carved haunted manor wood door (stiles, rails, beveled recessed panels,
     * brass lockplate, keyhole & wrought iron hinges) mapped cleanly onto door front/back faces.
     */
    private fun renderCarvedManorDoor(px: IntArray, s: Int) {
        val invS = 1f / s
        for (y in 0 until s) {
            val v = y * invS
            for (x in 0 until s) {
                val u = x * invS
                val warp = fbmTile(u, v, 6, 3, 2207) * 1.8f
                val grain = 0.5f + 0.5f * sin((u * 22f + warp * 3.0f) * PI.toFloat())
                var base = 0.34f + grain * 0.10f

                // Outer frame stiles & top/mid/bottom rails
                val inPanelCol = (u in 0.14f..0.44f) || (u in 0.56f..0.86f)
                val inTopPanel = v in 0.09f..0.34f
                val inMidPanel = v in 0.40f..0.64f
                val inBotPanel = v in 0.70f..0.89f
                if (inPanelCol && (inTopPanel || inMidPanel || inBotPanel)) {
                    val pxLocal = if (u < 0.5f) (u - 0.14f) / 0.30f else (u - 0.56f) / 0.30f
                    val pyLocal = when {
                        inTopPanel -> (v - 0.09f) / 0.25f
                        inMidPanel -> (v - 0.40f) / 0.24f
                        else -> (v - 0.70f) / 0.19f
                    }
                    val pEdge = minOf(minOf(pxLocal, 1f - pxLocal), minOf(pyLocal, 1f - pyLocal))
                    if (pEdge < 0.08f) {
                        base *= 0.52f // recessed dark molding shadow
                    } else if (pEdge < 0.15f) {
                        base *= 1.16f // beveled highlight ridge
                    } else {
                        base *= 0.88f // raised inner panel
                    }
                }

                // Vertical center rail crease
                if (abs(u - 0.5f) < 0.006f) base *= 0.65f
                // Subtle aged scuffing near bottom kickplate
                if (v > 0.91f) base *= 0.72f

                var r = base * 1.12f
                var g = base * 0.72f
                var b = base * 0.48f

                // Brass lock escutcheon plate on right edge (u ~ 0.86..0.92, v ~ 0.46..0.58)
                if (u in 0.86f..0.92f && v in 0.47f..0.57f) {
                    r = 0.78f; g = 0.60f; b = 0.22f
                    if (u in 0.885f..0.895f && v in 0.535f..0.555f) {
                        r = 0.10f; g = 0.08f; b = 0.06f // keyhole
                    }
                }

                // Wrought-iron hinge straps on left edge (u ~ 0.0..0.11)
                if (u < 0.11f && (v in 0.14f..0.19f || v in 0.78f..0.83f)) {
                    r = 0.20f; g = 0.21f; b = 0.23f
                }

                px[y * s + x] = rgb(r, g, b)
            }
        }
    }

    /**
     * Heavy forged wrought-iron gate / safe door texture with vertical bars, riveted rails & lockbox.
     */
    private fun renderIronGateDoor(px: IntArray, s: Int) {
        val invS = 1f / s
        for (y in 0 until s) {
            val v = y * invS
            for (x in 0 until s) {
                val u = x * invS
                val metalNoise = fbmTile(u, v, 10, 2, 2411) * 0.08f
                val isBorder = u < 0.09f || u > 0.91f || v < 0.07f || v > 0.93f
                val isRail = v in 0.46f..0.54f || v in 0.20f..0.24f || v in 0.76f..0.80f
                val barCycle = (u * 8f) % 1f
                val isBar = barCycle in 0.35f..0.65f
                val isLockBox = u in 0.76f..0.92f && v in 0.43f..0.57f

                var tone = when {
                    isLockBox -> 0.42f + metalNoise
                    isBorder || isRail -> 0.34f + metalNoise
                    isBar -> {
                        val cyl = 1f - abs(barCycle - 0.5f) / 0.15f
                        0.26f + cyl * 0.22f + metalNoise
                    }
                    else -> 0.16f + metalNoise * 0.5f // dark iron backing plate
                }
                if (isBorder && (abs(v - 0.5f) < 0.015f || abs(v - 0.22f) < 0.015f || abs(v - 0.78f) < 0.015f)) {
                    tone += 0.12f // rivet highlight
                }
                px[y * s + x] = rgb(tone * 0.94f, tone * 0.96f, tone * 1.02f)
            }
        }
    }

    private fun renderQuiltedBedLinen(px: IntArray, s: Int) {
        val invS = 1f / s
        for (y in 0 until s) {
            val v = y * invS
            for (x in 0 until s) {
                val u = x * invS
                val thread = (((x + y) and 1) * 0.016f) + tileNoise(u * 10f, v * 10f, 32, 2609) * 0.05f
                val d1 = abs(((u + v) * 6f) % 1f - 0.5f)
                val d2 = abs(((u - v + 4f) * 6f) % 1f - 0.5f)
                val stitch = if (d1 > 0.44f || d2 > 0.44f) -0.09f else 0.03f
                val puff = (0.5f - d1) * (0.5f - d2) * 0.20f
                val fold = fbmTile(u, v, 4, 2, 2633) * 0.07f
                val tone = (0.82f + thread + stitch + puff - fold).coerceIn(0.45f, 0.98f)
                px[y * s + x] = rgb(tone, tone * 0.97f, tone * 0.92f)
            }
        }
    }

    private fun renderRoofShingles(px: IntArray, s: Int) {
        val invS = 1f / s
        val rows = 8
        for (y in 0 until s) {
            val v = y * invS
            val rowF = v * rows
            val row = floor(rowF).toInt()
            val fy = rowF - row
            for (x in 0 until s) {
                val u = x * invS
                val uShift = (u + (row and 1) * 0.125f) % 1f
                val colF = uShift * 6f
                val col = floor(colF).toInt()
                val fx = colF - col
                val edgeX = minOf(fx, 1f - fx)

                val shVar = (hash2(col, row, 2711) - 0.5f) * 0.10f
                val grain = tileNoise(u * 4f, v * 12f, 32, 2729) * 0.07f
                val moss = (fbmTile(u, v, 6, 2, 2749) - 0.56f).coerceAtLeast(0f) * 0.18f
                var tone = 0.22f + shVar + grain + (1f - fy) * 0.06f
                if (fy > 0.87f) tone *= 0.45f // shadow overlap drip edge
                if (edgeX < 0.04f) tone *= 0.58f
                px[y * s + x] = rgb(tone * 0.92f, tone * 0.86f + moss * 0.45f, tone * 0.82f)
            }
        }
    }

    private fun renderPineBark(px: IntArray, s: Int) {
        val invS = 1f / s
        for (y in 0 until s) {
            val v = y * invS
            for (x in 0 until s) {
                val u = x * invS
                val warp = fbmTile(u, v, 6, 2, 2801) * 0.18f
                val furrow = 0.5f + 0.5f * sin((u * 14f + warp * 6f) * PI.toFloat())
                val plate = tileNoise(u * 4f, v * 2f, 24, 2819) * 0.10f
                val tone = 0.14f + furrow * 0.12f + plate
                px[y * s + x] = rgb(tone * 1.15f, tone * 0.84f, tone * 0.66f)
            }
        }
    }

    private fun renderHauntedNightSky(px: IntArray, s: Int) {
        val invS = 1f / s
        for (y in 0 until s) {
            val v = y * invS // 0 = zenith, 1 = stormy mist horizon
            for (x in 0 until s) {
                val u = x * invS
                val horizon = v.coerceIn(0f, 1f)
                val cloudBase = fbmTile(u * 3f, v * 2f, 4, 4, 2903)
                val cloudWisps = fbmTile(u * 5f + 0.17f, v * 3f, 6, 3, 2969)
                val stormCloud = ((cloudBase * 0.65f + cloudWisps * 0.35f) - 0.36f).coerceIn(0f, 1f)
                val cloudSilver = (stormCloud * (1.25f - horizon * 0.45f)).coerceIn(0f, 0.55f)
                val horizonMist = (horizon * horizon * horizon) * 0.24f

                val starCellX = (u * 220f).toInt()
                val starCellY = (v * 140f).toInt()
                val starSeed = hash2(starCellX, starCellY, 2917)
                val clearSkyFactor = (1f - stormCloud * 2.2f).coerceIn(0f, 1f)
                val star = if (horizon < 0.58f && starSeed > 0.994f) {
                    (0.55f + (starSeed - 0.994f) * 60f) * (1f - horizon) * clearSkyFactor
                } else 0f

                val r = (0.018f + cloudSilver * 0.22f + horizonMist * 0.45f + star * 0.90f).coerceIn(0f, 1f)
                val g = (0.028f + cloudSilver * 0.30f + horizonMist * 0.62f + star * 0.95f).coerceIn(0f, 1f)
                val b = (0.062f + cloudSilver * 0.48f + horizonMist * 0.98f + star * 1.10f).coerceIn(0f, 1f)
                px[y * s + x] = rgb(r, g, b)
            }
        }
    }

    private fun renderPaleMoonDisc(px: IntArray, s: Int) {
        val invS = 1f / s
        for (y in 0 until s) {
            val v = y * invS - 0.5f
            for (x in 0 until s) {
                val u = x * invS - 0.5f
                val d = sqrt(u * u + v * v) * 2f // 0 center, 1 edge
                val crater = fbmTile(u + 0.5f, v + 0.5f, 5, 3, 3001) * 0.20f
                if (d < 0.48f) {
                    val normD = d / 0.48f
                    val limb = 1f - normD * normD * 0.22f
                    val tone = (0.98f - crater * 0.85f) * limb
                    px[y * s + x] = rgba(tone * 0.93f, tone * 0.97f, (tone * 1.05f).coerceAtMost(1f), 1.0f)
                } else {
                    val haloT = (1f - ((d - 0.48f) / 0.52f).coerceIn(0f, 1f))
                    val alpha = haloT * haloT * 0.62f
                    px[y * s + x] = rgba(0.68f, 0.78f, 0.96f, alpha)
                }
            }
        }
    }

    /**
     * Warm amber-lit Victorian multi-pane exterior manor window with dark wood mullions and soft curtain shading.
     */
    private fun renderLitManorWindow(px: IntArray, s: Int) {
        val invS = 1f / s
        for (y in 0 until s) {
            val v = y * invS
            for (x in 0 until s) {
                val u = x * invS
                val inBorder = u < 0.08f || u > 0.92f || v < 0.06f || v > 0.94f
                val inMullionX = abs(u - 0.50f) < 0.032f
                val inMullionY = abs(v - 0.36f) < 0.028f || abs(v - 0.68f) < 0.028f
                if (inBorder || inMullionX || inMullionY) {
                    val woodNoise = tileNoise(u * 4f, v * 8f, 16, 3109) * 0.04f
                    px[y * s + x] = rgb(0.14f + woodNoise, 0.10f + woodNoise * 0.7f, 0.08f)
                } else {
                    val centerGlow = (1f - ((abs(u - 0.5f) * 1.3f) * (abs(u - 0.5f) * 1.3f) + (v - 0.55f) * (v - 0.55f) * 1.1f)).coerceIn(0.25f, 1f)
                    val drapeWave = 0.82f + 0.18f * sin(u * 26f)
                    val curtainEdge = if (u < 0.22f || u > 0.78f) 0.55f * drapeWave else 1.0f
                    val glow = centerGlow * curtainEdge
                    px[y * s + x] = rgb(
                        (0.92f * glow).coerceIn(0.12f, 1f),
                        (0.64f * glow).coerceIn(0.08f, 0.85f),
                        (0.28f * glow).coerceIn(0.04f, 0.45f)
                    )
                }
            }
        }
    }

    /**
     * Seamless moonlit dark water texture with layered caustic ripple highlights and deep teal-navy troughs.
     */
    private fun renderMoonlitWaterTexture(px: IntArray, s: Int) {
        val invS = 1f / s
        val twoPi = (Math.PI * 2.0).toFloat()
        for (y in 0 until s) {
            val v = y * invS
            for (x in 0 until s) {
                val u = x * invS
                val n1 = fbmTile(u, v, 4, 3, 4111)
                val n2 = fbmTile(u + 0.37f, v + 0.61f, 6, 2, 4273)
                val wave1 = sin((u * 3f + n1 * 0.55f) * twoPi) * 0.5f + 0.5f
                val wave2 = sin((v * 4f - u * 2f + n2 * 0.45f) * twoPi) * 0.5f + 0.5f
                val caustic = kotlin.math.abs(wave1 - wave2)
                val ridge = (1f - (caustic * 2.4f).coerceIn(0f, 1f))
                val glint = ridge * ridge * ridge
                val deep = 0.25f + 0.75f * (n1 * 0.6f + n2 * 0.4f)

                val r = (0.04f + 0.09f * deep + 0.36f * glint).coerceIn(0f, 1f)
                val g = (0.12f + 0.19f * deep + 0.46f * glint).coerceIn(0f, 1f)
                val b = (0.20f + 0.28f * deep + 0.54f * glint).coerceIn(0f, 1f)
                px[y * s + x] = rgb(r, g, b)
            }
        }
    }
}
