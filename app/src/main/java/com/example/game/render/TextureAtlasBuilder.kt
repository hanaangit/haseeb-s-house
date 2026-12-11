package com.example.game.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.opengl.GLES20
import android.opengl.GLUtils
import com.example.R
import kotlin.math.sin
import kotlin.random.Random

/**
 * Generates a high-detail 1024x1024 procedural 4x4 material atlas (256x256 per tile)
 * for the house and loads the Haseeb character texture atlas.
 */
object TextureAtlasBuilder {

    // 4x4 Tile Indices (256x256 each inside 1024x1024)
    const val TILE_OAK_FLOOR = 0
    const val TILE_WALLPAPER = 1
    const val TILE_KITCHEN = 2
    const val TILE_BATHROOM = 3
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

    fun uploadHouseAtlasTexture(): Int {
        val tileSize = 256f
        val bmp = Bitmap.createBitmap(1024, 1024, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val rng = Random(77)

        fun tileOrigin(idx: Int): Pair<Float, Float> {
            val col = idx % 4
            val row = idx / 4
            return col * tileSize to row * tileSize
        }

        // 0: Detailed Aged Oak Floor Planks with Wood Grain & Knots
        run {
            val (ox, oy) = tileOrigin(TILE_OAK_FLOOR)
            p.color = Color.rgb(124, 84, 50)
            c.drawRect(ox, oy, ox + tileSize, oy + tileSize, p)
            for (i in 0 until 8) {
                val y = oy + i * 32f
                val shade = (i % 3) * 8 - 8
                p.color = Color.rgb(120 + shade, 80 + shade / 2, 48 + shade / 3)
                c.drawRect(ox, y, ox + tileSize, y + 30f, p)
                // Fine horizontal wood grain streaks
                for (g in 0 until 6) {
                    p.color = Color.argb(38, 68, 42, 20)
                    val gy = y + 3f + g * 4.5f
                    c.drawLine(ox, gy, ox + tileSize, gy + (g % 2) * 1.5f, p)
                }
                // Wood knot
                if (i % 2 == 0) {
                    val kx = ox + 45f + (i * 53f % 170f)
                    p.color = Color.argb(65, 58, 34, 16)
                    c.drawOval(kx, y + 9f, kx + 16f, y + 19f, p)
                }
                // Dark plank bevel & vertical join
                p.color = Color.rgb(54, 34, 18)
                c.drawRect(ox, y + 30f, ox + tileSize, y + 32f, p)
                val seamX = ox + ((i * 89 + 40) % 220)
                c.drawRect(seamX, y, seamX + 2.5f, y + 32f, p)
            }
        }

        // 1: Ornate Vintage Damask Manor Wallpaper with Wainscoting
        run {
            val (ox, oy) = tileOrigin(TILE_WALLPAPER)
            p.shader = LinearGradient(
                ox, oy, ox, oy + tileSize,
                Color.rgb(148, 134, 114), Color.rgb(112, 98, 82), Shader.TileMode.CLAMP
            )
            c.drawRect(ox, oy, ox + tileSize, oy + tileSize, p)
            p.shader = null
            // Damask vertical stripes
            for (x in 0 until 256 step 32) {
                p.color = Color.argb(38, 86, 72, 56)
                c.drawRect(ox + x, oy, ox + x + 12f, oy + tileSize, p)
            }
            // Subtle diamond motifs
            p.color = Color.argb(42, 92, 76, 58)
            for (row in 0 until 4) {
                for (col in 0 until 4) {
                    val cx = ox + 32f + col * 64f
                    val cy = oy + 32f + row * 64f
                    c.drawCircle(cx, cy, 10f, p)
                }
            }
            // Lower wood wainscoting strip
            p.color = Color.rgb(72, 46, 28)
            c.drawRect(ox, oy + 206f, ox + tileSize, oy + tileSize, p)
            p.color = Color.rgb(96, 64, 40)
            c.drawRect(ox, oy + 200f, ox + tileSize, oy + 207f, p)
        }

        // 2: Marble Checkered Kitchen Tile
        run {
            val (ox, oy) = tileOrigin(TILE_KITCHEN)
            for (r in 0 until 4) {
                for (col in 0 until 4) {
                    val dark = (r + col) % 2 == 0
                    val x0 = ox + col * 64f
                    val y0 = oy + r * 64f
                    p.color = if (dark) Color.rgb(58, 62, 68) else Color.rgb(198, 192, 178)
                    c.drawRect(x0, y0, x0 + 64f, y0 + 64f, p)
                    // Subtle marble veining
                    p.color = if (dark) Color.argb(32, 140, 145, 155) else Color.argb(36, 120, 114, 102)
                    c.drawLine(x0 + 8f, y0 + 14f, x0 + 52f, y0 + 48f, p)
                }
            }
            p.color = Color.rgb(38, 38, 42)
            p.strokeWidth = 3f
            for (i in 0..4) {
                c.drawLine(ox + i * 64f, oy, ox + i * 64f, oy + tileSize, p)
                c.drawLine(ox, oy + i * 64f, ox + tileSize, oy + i * 64f, p)
            }
            p.strokeWidth = 1f
        }

        // 3: Glossy Ceramic Bathroom Subway Tile
        run {
            val (ox, oy) = tileOrigin(TILE_BATHROOM)
            p.color = Color.rgb(142, 168, 164)
            c.drawRect(ox, oy, ox + tileSize, oy + tileSize, p)
            for (row in 0 until 8) {
                val y = oy + row * 32f
                val shift = if (row % 2 == 0) 0f else 32f
                for (col in 0 until 4) {
                    val x = ox + ((col * 64f + shift) % tileSize)
                    val tone = rng.nextInt(-6, 8)
                    p.color = Color.rgb(138 + tone, 166 + tone, 162 + tone)
                    c.drawRect(x + 2f, y + 2f, minOf(ox + tileSize - 2f, x + 62f), y + 30f, p)
                    // Tile top specular highlight
                    p.color = Color.argb(48, 225, 240, 240)
                    c.drawRect(x + 4f, y + 3f, minOf(ox + tileSize - 4f, x + 60f), y + 8f, p)
                }
            }
        }

        // 4: Weathered Basement Cobblestone & Concrete
        run {
            val (ox, oy) = tileOrigin(TILE_BASEMENT_STONE)
            p.color = Color.rgb(72, 76, 82)
            c.drawRect(ox, oy, ox + tileSize, oy + tileSize, p)
            for (row in 0 until 6) {
                val y = oy + row * 42.6f
                val offset = if (row % 2 == 0) 0f else 32f
                for (col in 0 until 4) {
                    val x = ox + (col * 64f + offset) % tileSize
                    p.color = Color.rgb(88 + rng.nextInt(22), 92 + rng.nextInt(20), 96 + rng.nextInt(20))
                    c.drawRoundRect(x + 3f, y + 3f, minOf(ox + tileSize - 3f, x + 60f), y + 39f, 8f, 8f, p)
                }
            }
            p.color = Color.argb(40, 48, 62, 42) // faint cellar moss
            for (i in 0 until 12) {
                c.drawCircle(ox + rng.nextFloat() * 230f + 12f, oy + rng.nextFloat() * 230f + 12f, 14f, p)
            }
        }

        // 5: Rich Paneled Walnut / Mahogany Wood
        run {
            val (ox, oy) = tileOrigin(TILE_MAHOGANY)
            p.color = Color.rgb(98, 58, 36)
            c.drawRect(ox, oy, ox + tileSize, oy + tileSize, p)
            for (i in 0 until 32) {
                p.color = Color.argb(48, 42, 20, 10)
                c.drawRect(ox, oy + i * 8f, ox + tileSize, oy + i * 8f + 2.5f, p)
            }
            p.style = Paint.Style.STROKE
            p.color = Color.rgb(54, 30, 16)
            p.strokeWidth = 6f
            c.drawRect(ox + 18f, oy + 18f, ox + 238f, oy + 238f, p)
            p.color = Color.rgb(122, 74, 46)
            p.strokeWidth = 3f
            c.drawRect(ox + 34f, oy + 34f, ox + 222f, oy + 222f, p)
            p.style = Paint.Style.FILL
        }

        // 6: Ornate Persian Crimson Rug
        run {
            val (ox, oy) = tileOrigin(TILE_RUG_RED)
            p.color = Color.rgb(126, 32, 34)
            c.drawRect(ox, oy, ox + tileSize, oy + tileSize, p)
            p.style = Paint.Style.STROKE
            p.color = Color.rgb(196, 152, 74)
            p.strokeWidth = 10f
            c.drawRect(ox + 14f, oy + 14f, ox + 242f, oy + 242f, p)
            p.color = Color.rgb(58, 22, 24)
            p.strokeWidth = 6f
            c.drawRect(ox + 30f, oy + 30f, ox + 226f, oy + 226f, p)
            p.color = Color.rgb(196, 152, 74)
            p.strokeWidth = 4f
            c.drawRect(ox + 44f, oy + 44f, ox + 212f, oy + 212f, p)
            p.style = Paint.Style.FILL
            p.color = Color.rgb(66, 20, 26)
            c.drawCircle(ox + 128f, oy + 128f, 48f, p)
            p.color = Color.rgb(196, 152, 74)
            c.drawCircle(ox + 128f, oy + 128f, 24f, p)
            p.color = Color.rgb(142, 42, 42)
            c.drawCircle(ox + 128f, oy + 128f, 10f, p)
        }

        // 7: Tufted Velvet / Woven Sofa Fabric
        run {
            val (ox, oy) = tileOrigin(TILE_FABRIC_SOFA)
            p.color = Color.rgb(146, 136, 126)
            c.drawRect(ox, oy, ox + tileSize, oy + tileSize, p)
            p.color = Color.argb(32, 40, 34, 28)
            for (i in 0 until 256 step 8) {
                c.drawLine(ox + i, oy, ox + i, oy + tileSize, p)
                c.drawLine(ox, oy + i, ox + tileSize, oy + i, p)
            }
            // Tufted diamond buttons
            for (r in 0 until 4) {
                for (col in 0 until 4) {
                    val cx = ox + 32f + col * 64f
                    val cy = oy + 32f + r * 64f
                    p.color = Color.argb(55, 30, 24, 20)
                    c.drawCircle(cx, cy, 4.5f, p)
                }
            }
        }

        // 8: Weathered Masonry Brick
        run {
            val (ox, oy) = tileOrigin(TILE_FIREPLACE_BRICK)
            p.color = Color.rgb(74, 64, 58)
            c.drawRect(ox, oy, ox + tileSize, oy + tileSize, p)
            for (r in 0 until 8) {
                val y = oy + r * 32f
                val off = if (r % 2 == 0) 0f else 32f
                for (col in 0 until 4) {
                    val x = ox + (col * 64f + off) % tileSize
                    p.color = Color.rgb(116 + rng.nextInt(26), 54 + rng.nextInt(16), 44 + rng.nextInt(14))
                    c.drawRoundRect(x + 3f, y + 3f, minOf(ox + tileSize - 3f, x + 60f), y + 29f, 4f, 4f, p)
                }
            }
        }

        // 9: Molded Plaster Ceiling
        run {
            val (ox, oy) = tileOrigin(TILE_CEILING)
            p.color = Color.rgb(138, 130, 120)
            c.drawRect(ox, oy, ox + tileSize, oy + tileSize, p)
            p.style = Paint.Style.STROKE
            p.color = Color.argb(55, 76, 68, 58)
            p.strokeWidth = 4f
            c.drawRect(ox + 14f, oy + 14f, ox + 242f, oy + 242f, p)
            p.style = Paint.Style.FILL
        }

        // 10: Brushed Iron & Riveted Steel
        run {
            val (ox, oy) = tileOrigin(TILE_METAL)
            p.color = Color.rgb(104, 110, 118)
            c.drawRect(ox, oy, ox + tileSize, oy + tileSize, p)
            p.color = Color.argb(32, 225, 232, 242)
            for (i in 0 until 256 step 4) {
                c.drawLine(ox, oy + i, ox + tileSize, oy + i, p)
            }
            p.color = Color.rgb(66, 70, 76)
            for (rx in listOf(22f, 234f)) {
                for (ry in listOf(22f, 234f)) {
                    c.drawCircle(ox + rx, oy + ry, 5f, p)
                }
            }
        }

        // 11: Haunted Framed Oil Portrait
        run {
            val (ox, oy) = tileOrigin(TILE_PAINTING)
            p.color = Color.rgb(86, 56, 26)
            c.drawRect(ox, oy, ox + tileSize, oy + tileSize, p)
            p.color = Color.rgb(174, 134, 52)
            c.drawRect(ox + 16f, oy + 16f, ox + 240f, oy + 240f, p)
            p.color = Color.rgb(26, 34, 46)
            c.drawRect(ox + 26f, oy + 26f, ox + 230f, oy + 230f, p)
            p.color = Color.rgb(212, 198, 152)
            c.drawCircle(ox + 178f, oy + 76f, 24f, p) // Pale moon
            p.color = Color.rgb(16, 18, 24)
            c.drawRect(ox + 54f, oy + 118f, ox + 150f, oy + 230f, p) // Manor silhouette
            // Glowing lit window in portrait
            p.color = Color.rgb(225, 160, 62)
            c.drawRect(ox + 88f, oy + 146f, ox + 114f, oy + 176f, p)
        }

        // 12: Clean Smooth Porcelain / Tintable Base
        run {
            val (ox, oy) = tileOrigin(TILE_WHITE_SOLID)
            p.color = Color.rgb(236, 232, 226)
            c.drawRect(ox, oy, ox + tileSize, oy + tileSize, p)
        }

        // 13: Warm Glowing Lamp Shade / Candle Glow
        run {
            val (ox, oy) = tileOrigin(TILE_LAMP_GLOW)
            p.shader = RadialGradient(
                ox + 128f, oy + 128f, 140f,
                intArrayOf(Color.rgb(255, 244, 200), Color.rgb(245, 190, 102), Color.rgb(198, 128, 58)),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
            c.drawRect(ox, oy, ox + tileSize, oy + tileSize, p)
            p.shader = null
        }

        // 14: Speckled Dark Granite Countertop
        run {
            val (ox, oy) = tileOrigin(TILE_GRANITE)
            p.color = Color.rgb(66, 68, 72)
            c.drawRect(ox, oy, ox + tileSize, oy + tileSize, p)
            for (i in 0 until 180) {
                val gx = ox + rng.nextFloat() * 248f + 4f
                val gy = oy + rng.nextFloat() * 248f + 4f
                p.color = if (i % 3 == 0) Color.argb(95, 175, 175, 182) else Color.argb(95, 34, 34, 38)
                c.drawCircle(gx, gy, 1.5f + rng.nextFloat() * 2.5f, p)
            }
        }

        // 15: Potted Leafy Foliage
        run {
            val (ox, oy) = tileOrigin(TILE_FOLIAGE)
            p.color = Color.rgb(42, 86, 46)
            c.drawRect(ox, oy, ox + tileSize, oy + tileSize, p)
            for (i in 0 until 45) {
                val lx = ox + rng.nextFloat() * 236f + 10f
                val ly = oy + rng.nextFloat() * 236f + 10f
                p.color = Color.rgb(48 + rng.nextInt(32), 96 + rng.nextInt(40), 46 + rng.nextInt(22))
                c.drawOval(lx - 18f, ly - 10f, lx + 18f, ly + 10f, p)
            }
        }

        val texId = uploadBitmapToGl(bmp)
        bmp.recycle()
        return texId
    }

    fun uploadHaseebTexture(context: Context): Int {
        val opts = BitmapFactory.Options().apply { inScaled = false }
        val bmp = BitmapFactory.decodeResource(context.resources, R.drawable.tex_haseeb_atlas, opts)
        val texId = uploadBitmapToGl(bmp)
        bmp.recycle()
        return texId
    }

    private fun uploadBitmapToGl(bitmap: Bitmap): Int {
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ids[0])
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR_MIPMAP_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
        GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
        return ids[0]
    }
}
