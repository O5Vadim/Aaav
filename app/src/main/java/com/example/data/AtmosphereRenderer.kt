package com.example.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import com.example.model.TimePeriod
import com.example.model.WallpaperStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Pure parameters describing how to relight and transform the daytime base wallpaper
 * into a cohesive Morning / Day / Evening / Night variant completely free on device.
 */
data class AtmosphereRecipe(
    val id: String,
    val titleRu: String,
    val exposure: Float,          // 0.30..1.25
    val saturation: Float,        // 0.40..1.55
    val contrast: Float,          // 0.85..1.30
    val tintR: Float,             // 0.50..1.35
    val tintG: Float,             // 0.50..1.35
    val tintB: Float,             // 0.50..1.45
    val skyTopColorHex: String,
    val skyBottomColorHex: String,
    val skyOverlayAlpha: Float,   // 0.0..0.75
    val horizonGlowColorHex: String,
    val horizonGlowAlpha: Float,  // 0.0..0.75
    val horizonGlowX: Float,      // 0.1..0.9
    val horizonGlowY: Float,      // 0.25..0.60
    val mistIntensity: Float,     // 0.0..0.65
    val sunRaysIntensity: Float,  // 0.0..0.65
    val starsIntensity: Float,    // 0.0..1.0
    val showMoon: Boolean,
    val auroraIntensity: Float,   // 0.0..0.9
    val seed: Int,
)

object AtmosphereRenderer {

    fun render(
        baseDayBitmap: Bitmap,
        recipe: AtmosphereRecipe,
        period: TimePeriod,
        style: WallpaperStyle,
    ): Bitmap {
        val w = baseDayBitmap.width
        val h = baseDayBitmap.height
        val output = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)

        // 1. Style adjustments layered on top of recipe
        val satMult = when (style) {
            WallpaperStyle.REALISM -> 1.0f
            WallpaperStyle.CINEMATIC -> 0.88f
            WallpaperStyle.MINIMAL -> 0.78f
            WallpaperStyle.ANIME -> 1.24f
            WallpaperStyle.FANTASY -> 1.18f
        }
        val contrastMult = when (style) {
            WallpaperStyle.REALISM -> 1.0f
            WallpaperStyle.CINEMATIC -> 1.14f
            WallpaperStyle.MINIMAL -> 0.92f
            WallpaperStyle.ANIME -> 1.06f
            WallpaperStyle.FANTASY -> 1.08f
        }

        // 2. ColorMatrix relighting pass
        val cm = buildColorMatrix(
            exposure = recipe.exposure.coerceIn(0.28f, 1.3f),
            saturation = (recipe.saturation * satMult).coerceIn(0.3f, 1.65f),
            contrast = (recipe.contrast * contrastMult).coerceIn(0.8f, 1.35f),
            tintR = recipe.tintR.coerceIn(0.45f, 1.4f),
            tintG = recipe.tintG.coerceIn(0.45f, 1.4f),
            tintB = recipe.tintB.coerceIn(0.45f, 1.5f),
        )
        val basePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(cm)
        }
        canvas.drawBitmap(baseDayBitmap, 0f, 0f, basePaint)

        // 3. Upper sky gradient atmosphere wash
        val skyTop = parseSafeColor(recipe.skyTopColorHex, Color.parseColor("#0B1633"))
        val skyBottom = parseSafeColor(recipe.skyBottomColorHex, Color.parseColor("#355C7D"))
        val skyAlpha = (recipe.skyOverlayAlpha.coerceIn(0f, 0.8f) * 255f).toInt()
        if (skyAlpha > 4) {
            val skyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, 0f, h * 0.62f,
                    intArrayOf(
                        withAlpha(skyTop, skyAlpha),
                        withAlpha(skyBottom, (skyAlpha * 0.65f).toInt()),
                        Color.TRANSPARENT,
                    ),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRect(0f, 0f, w.toFloat(), h * 0.65f, skyPaint)
        }

        // 4. Lower reflection ambient tint (subtle lake harmony)
        if (period != TimePeriod.DAY) {
            val lakeTint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, h * 0.52f, 0f, h.toFloat(),
                    intArrayOf(
                        Color.TRANSPARENT,
                        withAlpha(skyBottom, (skyAlpha * 0.35f).toInt()),
                        withAlpha(skyTop, (skyAlpha * 0.55f).toInt()),
                    ),
                    floatArrayOf(0f, 0.45f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRect(0f, h * 0.52f, w.toFloat(), h.toFloat(), lakeTint)
        }

        // 5. Stars & subtle Milky Way glow for night / late dusk
        val stars = recipe.starsIntensity.coerceIn(0f, 1f)
        if (stars > 0.05f) {
            drawStarfield(canvas, w, h, stars, recipe.seed)
        }

        // 6. Aurora borealis ribbon
        val aurora = recipe.auroraIntensity.coerceIn(0f, 1f)
        if (aurora > 0.05f) {
            drawAurora(canvas, w, h, aurora, recipe.seed)
        }

        // 7. Crescent moon in upper clean sky
        if (recipe.showMoon) {
            drawCrescentMoon(canvas, w, h, recipe.seed)
        }

        // 8. Horizon radiant glow (sunrise / sunset / moonlight)
        val glowAlpha = (recipe.horizonGlowAlpha.coerceIn(0f, 0.8f) * 255f).toInt()
        if (glowAlpha > 5) {
            val glowColor = parseSafeColor(recipe.horizonGlowColorHex, Color.parseColor("#FFB570"))
            val gx = w * recipe.horizonGlowX.coerceIn(0.1f, 0.9f)
            val gy = h * recipe.horizonGlowY.coerceIn(0.22f, 0.62f)
            val radius = w * 0.85f
            val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
                shader = RadialGradient(
                    gx, gy, radius,
                    intArrayOf(
                        withAlpha(glowColor, glowAlpha),
                        withAlpha(glowColor, (glowAlpha * 0.38f).toInt()),
                        Color.TRANSPARENT,
                    ),
                    floatArrayOf(0f, 0.45f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), glowPaint)
        }

        // 9. Diagonal volumetric sun rays
        val rays = recipe.sunRaysIntensity.coerceIn(0f, 0.7f)
        if (rays > 0.05f) {
            drawSunRays(canvas, w, h, rays, recipe.horizonGlowX, parseSafeColor(recipe.horizonGlowColorHex, Color.parseColor("#FFE4B5")))
        }

        // 10. Layered morning/evening mist veil near the horizon & valley
        val mist = recipe.mistIntensity.coerceIn(0f, 0.65f)
        if (mist > 0.05f) {
            val mistColor = if (period == TimePeriod.NIGHT) Color.parseColor("#90A4C8") else Color.parseColor("#FFF0E4")
            val mistAlpha = (mist * 165f).toInt()
            val mistPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, h * 0.42f, 0f, h * 0.78f,
                    intArrayOf(
                        Color.TRANSPARENT,
                        withAlpha(mistColor, mistAlpha),
                        withAlpha(mistColor, (mistAlpha * 0.55f).toInt()),
                        Color.TRANSPARENT,
                    ),
                    floatArrayOf(0f, 0.38f, 0.68f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRect(0f, h * 0.42f, w.toFloat(), h * 0.80f, mistPaint)
        }

        // 11. Subtle cinematic vignette for depth
        if (style == WallpaperStyle.CINEMATIC || period == TimePeriod.NIGHT) {
            val vignettePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    w * 0.5f, h * 0.48f, h * 0.72f,
                    intArrayOf(
                        Color.TRANSPARENT,
                        Color.argb(if (period == TimePeriod.NIGHT) 95 else 65, 4, 8, 18),
                    ),
                    floatArrayOf(0.55f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), vignettePaint)
        }

        return output
    }

    private fun drawStarfield(canvas: Canvas, w: Int, h: Int, intensity: Float, seed: Int) {
        val rng = Random(seed)
        val starPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }

        // Subtle Milky Way diagonal glow band
        val mwPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
            shader = LinearGradient(
                w * 0.1f, h * 0.02f, w * 0.88f, h * 0.42f,
                intArrayOf(
                    Color.TRANSPARENT,
                    Color.argb((42 * intensity).toInt(), 155, 190, 255),
                    Color.argb((58 * intensity).toInt(), 200, 175, 255),
                    Color.TRANSPARENT,
                ),
                floatArrayOf(0f, 0.4f, 0.65f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.save()
        canvas.rotate(-14f, w * 0.5f, h * 0.22f)
        canvas.drawRect(-w * 0.2f, h * 0.08f, w * 1.2f, h * 0.34f, mwPaint)
        canvas.restore()

        val count = (110 + 180 * intensity).toInt()
        for (i in 0 until count) {
            val x = rng.nextFloat() * w
            val y = rng.nextFloat() * h * 0.48f
            val fadeBottom = (1f - (y / (h * 0.48f))).coerceIn(0f, 1f)
            val isBright = rng.nextFloat() > 0.91f
            val radius = if (isBright) (1.6f + rng.nextFloat() * 1.9f) else (0.7f + rng.nextFloat() * 1.2f)
            val alpha = ((if (isBright) 245 else 160) * intensity * fadeBottom * (0.55f + rng.nextFloat() * 0.45f)).toInt()
            if (alpha <= 8) continue

            val tintRoll = rng.nextFloat()
            val rgb = when {
                tintRoll < 0.2f -> Color.rgb(185, 215, 255)
                tintRoll < 0.35f -> Color.rgb(255, 236, 205)
                else -> Color.WHITE
            }
            starPaint.color = withAlpha(rgb, alpha.coerceIn(0, 255))
            canvas.drawCircle(x, y, radius * (w / 720f).coerceAtLeast(0.8f), starPaint)

            // Soft halo on bright stars
            if (isBright && alpha > 90) {
                starPaint.color = withAlpha(rgb, (alpha * 0.25f).toInt())
                canvas.drawCircle(x, y, radius * 3.2f * (w / 720f).coerceAtLeast(0.8f), starPaint)
            }
        }
    }

    private fun drawAurora(canvas: Canvas, w: Int, h: Int, intensity: Float, seed: Int) {
        val rng = Random(seed + 77)
        val baseY = h * (0.16f + rng.nextFloat() * 0.08f)
        val bands = listOf(
            Color.rgb(52, 235, 198) to 0.0f,
            Color.rgb(122, 132, 255) to 0.055f,
        )
        bands.forEachIndexed { idx, (color, yOffsetFrac) ->
            val path = Path()
            val startY = baseY + h * yOffsetFrac
            path.moveTo(0f, startY)
            val steps = 16
            for (i in 1..steps) {
                val t = i.toFloat() / steps
                val px = t * w
                val wave = sin((t * PI * 2.1 + idx * 1.1 + seed).toDouble()).toFloat() * h * 0.045f
                path.lineTo(px, startY + wave)
            }
            for (i in steps downTo 0) {
                val t = i.toFloat() / steps
                val px = t * w
                val wave = cos((t * PI * 1.7 + idx).toDouble()).toFloat() * h * 0.03f
                path.lineTo(px, startY + h * 0.14f + wave)
            }
            path.close()

            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
                shader = LinearGradient(
                    0f, startY - h * 0.05f, 0f, startY + h * 0.17f,
                    intArrayOf(
                        Color.TRANSPARENT,
                        withAlpha(color, (115 * intensity).toInt()),
                        withAlpha(color, (65 * intensity).toInt()),
                        Color.TRANSPARENT,
                    ),
                    floatArrayOf(0f, 0.35f, 0.72f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawPath(path, paint)
        }
    }

    private fun drawCrescentMoon(canvas: Canvas, w: Int, h: Int, seed: Int) {
        val rng = Random(seed + 19)
        val cx = w * (if (rng.nextBoolean()) 0.76f else 0.24f)
        val cy = h * (0.14f + rng.nextFloat() * 0.05f)
        val r = w * 0.058f

        // Soft ambient moon glow
        val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
            shader = RadialGradient(
                cx, cy, r * 4.4f,
                intArrayOf(
                    Color.argb(120, 220, 236, 255),
                    Color.argb(42, 170, 205, 255),
                    Color.TRANSPARENT,
                ),
                floatArrayOf(0f, 0.4f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawCircle(cx, cy, r * 4.4f, haloPaint)

        // Crescent drawn cleanly in an offscreen layer
        val layerId = canvas.saveLayer(cx - r * 1.4f, cy - r * 1.4f, cx + r * 1.4f, cy + r * 1.4f, null)
        val moonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(242, 245, 248, 255)
        }
        canvas.drawCircle(cx, cy, r, moonPaint)

        val cutoutPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        }
        canvas.drawCircle(cx + r * 0.42f, cy - r * 0.22f, r * 0.9f, cutoutPaint)
        canvas.restoreToCount(layerId)
    }

    private fun drawSunRays(
        canvas: Canvas,
        w: Int,
        h: Int,
        intensity: Float,
        originXFrac: Float,
        rayColor: Int,
    ) {
        val originX = w * originXFrac.coerceIn(0.15f, 0.85f)
        val originY = h * 0.22f
        val rayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
        }
        val rayAngles = listOf(-0.36f, -0.14f, 0.08f, 0.28f)
        rayAngles.forEachIndexed { idx, angle ->
            val halfWidth = w * (0.045f + (idx % 2) * 0.025f)
            val endY = h * 0.78f
            val dx = (endY - originY) * angle
            val path = Path().apply {
                moveTo(originX - halfWidth * 0.25f, originY)
                lineTo(originX + halfWidth * 0.25f, originY)
                lineTo(originX + dx + halfWidth * 1.9f, endY)
                lineTo(originX + dx - halfWidth * 1.9f, endY)
                close()
            }
            val alpha = ((if (idx % 2 == 0) 82 else 55) * intensity).toInt()
            rayPaint.shader = LinearGradient(
                originX, originY, originX + dx, endY,
                intArrayOf(
                    withAlpha(rayColor, alpha),
                    withAlpha(rayColor, (alpha * 0.35f).toInt()),
                    Color.TRANSPARENT,
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawPath(path, rayPaint)
        }
    }

    private fun buildColorMatrix(
        exposure: Float,
        saturation: Float,
        contrast: Float,
        tintR: Float,
        tintG: Float,
        tintB: Float,
    ): ColorMatrix {
        val satMatrix = ColorMatrix().apply { setSaturation(saturation) }
        val scaleR = exposure * tintR * contrast
        val scaleG = exposure * tintG * contrast
        val scaleB = exposure * tintB * contrast
        val offset = (-0.5f * contrast + 0.5f) * 255f
        val toneMatrix = ColorMatrix(
            floatArrayOf(
                scaleR, 0f, 0f, 0f, offset,
                0f, scaleG, 0f, 0f, offset,
                0f, 0f, scaleB, 0f, offset,
                0f, 0f, 0f, 1f, 0f,
            )
        )
        satMatrix.postConcat(toneMatrix)
        return satMatrix
    }

    private fun parseSafeColor(hex: String, fallback: Int): Int {
        return try {
            val normalized = if (hex.startsWith("#")) hex else "#$hex"
            Color.parseColor(normalized)
        } catch (_: Exception) {
            fallback
        }
    }

    private fun withAlpha(color: Int, alpha: Int): Int {
        return Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
    }
}
