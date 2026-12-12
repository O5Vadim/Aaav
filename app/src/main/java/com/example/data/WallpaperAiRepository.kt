package com.example.data

import android.graphics.Bitmap
import android.util.Log
import com.example.model.TimePeriod
import com.example.model.WallpaperStyle
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "WallpaperAiRepo"
private const val TEXT_TIMEOUT_MS = 18_000L

/**
 * 100% FREE wallpaper generation repository:
 * - Uses FREE-TIER `gemini-3.5-flash-lite` (no Blaze billing required) to design 3 custom
 *   atmospheric lighting recipes based on the user's time period, style, and optional wish.
 * - Renders the 3 high-resolution 9:16 wallpapers on-device using [AtmosphereRenderer]
 *   on top of the real bundled daytime alpine lake photo.
 * - Never calls paid image-generation models (`gemini-nano-banana-*`).
 */
class WallpaperAiRepository {

    private val recipeSchema = Schema.obj(
        properties = mapOf(
            "variants" to Schema.array(
                description = "Exactly 3 distinct atmospheric lighting presets",
                items = Schema.obj(
                    properties = mapOf(
                        "titleRu" to Schema.string(description = "Short poetic Russian title, 2-3 words"),
                        "exposure" to Schema.double(description = "Brightness 0.35 to 1.15"),
                        "saturation" to Schema.double(description = "Saturation 0.55 to 1.45"),
                        "contrast" to Schema.double(description = "Contrast 0.90 to 1.25"),
                        "tintR" to Schema.double(description = "Red channel multiplier 0.55 to 1.30"),
                        "tintG" to Schema.double(description = "Green channel multiplier 0.55 to 1.25"),
                        "tintB" to Schema.double(description = "Blue channel multiplier 0.60 to 1.40"),
                        "skyTopColorHex" to Schema.string(description = "Hex color #RRGGBB for upper sky"),
                        "skyBottomColorHex" to Schema.string(description = "Hex color #RRGGBB for lower sky"),
                        "skyOverlayAlpha" to Schema.double(description = "Sky wash alpha 0.05 to 0.72"),
                        "horizonGlowColorHex" to Schema.string(description = "Hex color #RRGGBB for horizon light glow"),
                        "horizonGlowAlpha" to Schema.double(description = "Glow alpha 0.05 to 0.70"),
                        "mistIntensity" to Schema.double(description = "Fog/mist amount 0.0 to 0.55"),
                        "sunRaysIntensity" to Schema.double(description = "Sunbeam rays 0.0 to 0.55"),
                        "starsIntensity" to Schema.double(description = "Stars visibility 0.0 to 1.0"),
                        "showMoon" to Schema.boolean(description = "True only for night scenes with moon"),
                        "auroraIntensity" to Schema.double(description = "Northern lights ribbon 0.0 to 0.85"),
                    )
                )
            )
        )
    )

    // Free-tier model (no billing plan required)
    private val freeRecipeModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = recipeSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            },
        )
    }

    /**
     * Curated built-in recipes for instant 100% free offline generation (also used when
     * the user chooses instant mode or if Firebase AI text is unreachable).
     */
    fun defaultRecipes(period: TimePeriod): List<AtmosphereRecipe> {
        return when (period) {
            TimePeriod.MORNING -> listOf(
                AtmosphereRecipe(
                    id = "morning_rose",
                    titleRu = "Розовый рассвет",
                    exposure = 0.96f, saturation = 1.08f, contrast = 0.98f,
                    tintR = 1.16f, tintG = 0.98f, tintB = 0.96f,
                    skyTopColorHex = "#6B78B4", skyBottomColorHex = "#F7B29B",
                    skyOverlayAlpha = 0.42f, horizonGlowColorHex = "#FFD0AE",
                    horizonGlowAlpha = 0.52f, horizonGlowX = 0.65f, horizonGlowY = 0.44f,
                    mistIntensity = 0.42f, sunRaysIntensity = 0.35f,
                    starsIntensity = 0f, showMoon = false, auroraIntensity = 0f, seed = 101,
                ),
                AtmosphereRecipe(
                    id = "morning_gold",
                    titleRu = "Золотой туман",
                    exposure = 1.02f, saturation = 1.12f, contrast = 1.02f,
                    tintR = 1.18f, tintG = 1.06f, tintB = 0.84f,
                    skyTopColorHex = "#789ED4", skyBottomColorHex = "#FFE0A3",
                    skyOverlayAlpha = 0.34f, horizonGlowColorHex = "#FFE6A0",
                    horizonGlowAlpha = 0.58f, horizonGlowX = 0.35f, horizonGlowY = 0.42f,
                    mistIntensity = 0.48f, sunRaysIntensity = 0.48f,
                    starsIntensity = 0f, showMoon = false, auroraIntensity = 0f, seed = 202,
                ),
                AtmosphereRecipe(
                    id = "morning_fresh",
                    titleRu = "Чистое утро",
                    exposure = 1.04f, saturation = 1.04f, contrast = 1.0f,
                    tintR = 0.96f, tintG = 1.04f, tintB = 1.12f,
                    skyTopColorHex = "#4E82C4", skyBottomColorHex = "#D8ECFF",
                    skyOverlayAlpha = 0.24f, horizonGlowColorHex = "#FFF2DC",
                    horizonGlowAlpha = 0.36f, horizonGlowX = 0.52f, horizonGlowY = 0.40f,
                    mistIntensity = 0.28f, sunRaysIntensity = 0.25f,
                    starsIntensity = 0f, showMoon = false, auroraIntensity = 0f, seed = 303,
                ),
            )

            TimePeriod.DAY -> listOf(
                AtmosphereRecipe(
                    id = "day_azure",
                    titleRu = "Лазурный полдень",
                    exposure = 1.03f, saturation = 1.14f, contrast = 1.04f,
                    tintR = 0.97f, tintG = 1.02f, tintB = 1.08f,
                    skyTopColorHex = "#1E88E5", skyBottomColorHex = "#B3E5FC",
                    skyOverlayAlpha = 0.16f, horizonGlowColorHex = "#FFFFFF",
                    horizonGlowAlpha = 0.18f, horizonGlowX = 0.5f, horizonGlowY = 0.35f,
                    mistIntensity = 0.08f, sunRaysIntensity = 0.22f,
                    starsIntensity = 0f, showMoon = false, auroraIntensity = 0f, seed = 401,
                ),
                AtmosphereRecipe(
                    id = "day_emerald",
                    titleRu = "Изумрудные горы",
                    exposure = 0.98f, saturation = 1.22f, contrast = 1.08f,
                    tintR = 0.92f, tintG = 1.12f, tintB = 1.0f,
                    skyTopColorHex = "#29699E", skyBottomColorHex = "#9BE7D8",
                    skyOverlayAlpha = 0.18f, horizonGlowColorHex = "#E8FFF5",
                    horizonGlowAlpha = 0.22f, horizonGlowX = 0.38f, horizonGlowY = 0.36f,
                    mistIntensity = 0.16f, sunRaysIntensity = 0.30f,
                    starsIntensity = 0f, showMoon = false, auroraIntensity = 0f, seed = 402,
                ),
                AtmosphereRecipe(
                    id = "day_crystal",
                    titleRu = "Кристальный воздух",
                    exposure = 1.08f, saturation = 1.02f, contrast = 1.06f,
                    tintR = 1.0f, tintG = 1.0f, tintB = 1.04f,
                    skyTopColorHex = "#48A0F0", skyBottomColorHex = "#FFFFFF",
                    skyOverlayAlpha = 0.10f, horizonGlowColorHex = "#FFF9EC",
                    horizonGlowAlpha = 0.28f, horizonGlowX = 0.65f, horizonGlowY = 0.30f,
                    mistIntensity = 0.05f, sunRaysIntensity = 0.38f,
                    starsIntensity = 0f, showMoon = false, auroraIntensity = 0f, seed = 403,
                ),
            )

            TimePeriod.EVENING -> listOf(
                AtmosphereRecipe(
                    id = "evening_amber",
                    titleRu = "Янтарный закат",
                    exposure = 0.84f, saturation = 1.24f, contrast = 1.10f,
                    tintR = 1.28f, tintG = 0.88f, tintB = 0.66f,
                    skyTopColorHex = "#4B2E66", skyBottomColorHex = "#F58245",
                    skyOverlayAlpha = 0.50f, horizonGlowColorHex = "#FFAA5C",
                    horizonGlowAlpha = 0.65f, horizonGlowX = 0.62f, horizonGlowY = 0.45f,
                    mistIntensity = 0.26f, sunRaysIntensity = 0.42f,
                    starsIntensity = 0.15f, showMoon = false, auroraIntensity = 0f, seed = 501,
                ),
                AtmosphereRecipe(
                    id = "evening_violet",
                    titleRu = "Пурпурные сумерки",
                    exposure = 0.72f, saturation = 1.16f, contrast = 1.08f,
                    tintR = 1.08f, tintG = 0.78f, tintB = 1.16f,
                    skyTopColorHex = "#251C4D", skyBottomColorHex = "#C2608C",
                    skyOverlayAlpha = 0.58f, horizonGlowColorHex = "#F48FB1",
                    horizonGlowAlpha = 0.50f, horizonGlowX = 0.42f, horizonGlowY = 0.46f,
                    mistIntensity = 0.30f, sunRaysIntensity = 0.16f,
                    starsIntensity = 0.42f, showMoon = false, auroraIntensity = 0f, seed = 502,
                ),
                AtmosphereRecipe(
                    id = "evening_coral",
                    titleRu = "Коралловый горизонт",
                    exposure = 0.88f, saturation = 1.18f, contrast = 1.04f,
                    tintR = 1.22f, tintG = 0.90f, tintB = 0.86f,
                    skyTopColorHex = "#514A9D", skyBottomColorHex = "#FF8B7B",
                    skyOverlayAlpha = 0.45f, horizonGlowColorHex = "#FFC0A9",
                    horizonGlowAlpha = 0.56f, horizonGlowX = 0.50f, horizonGlowY = 0.44f,
                    mistIntensity = 0.34f, sunRaysIntensity = 0.28f,
                    starsIntensity = 0.20f, showMoon = false, auroraIntensity = 0f, seed = 503,
                ),
            )

            TimePeriod.NIGHT -> listOf(
                AtmosphereRecipe(
                    id = "night_stars",
                    titleRu = "Млечный путь",
                    exposure = 0.44f, saturation = 0.88f, contrast = 1.16f,
                    tintR = 0.62f, tintG = 0.78f, tintB = 1.26f,
                    skyTopColorHex = "#04081A", skyBottomColorHex = "#102348",
                    skyOverlayAlpha = 0.68f, horizonGlowColorHex = "#3E6FB0",
                    horizonGlowAlpha = 0.30f, horizonGlowX = 0.50f, horizonGlowY = 0.45f,
                    mistIntensity = 0.14f, sunRaysIntensity = 0f,
                    starsIntensity = 1.0f, showMoon = false, auroraIntensity = 0f, seed = 601,
                ),
                AtmosphereRecipe(
                    id = "night_moon",
                    titleRu = "Лунное озеро",
                    exposure = 0.50f, saturation = 0.76f, contrast = 1.14f,
                    tintR = 0.70f, tintG = 0.86f, tintB = 1.24f,
                    skyTopColorHex = "#071126", skyBottomColorHex = "#1E3A5F",
                    skyOverlayAlpha = 0.62f, horizonGlowColorHex = "#9EC8F8",
                    horizonGlowAlpha = 0.38f, horizonGlowX = 0.74f, horizonGlowY = 0.32f,
                    mistIntensity = 0.24f, sunRaysIntensity = 0f,
                    starsIntensity = 0.78f, showMoon = true, auroraIntensity = 0f, seed = 602,
                ),
                AtmosphereRecipe(
                    id = "night_aurora",
                    titleRu = "Северное сияние",
                    exposure = 0.46f, saturation = 1.08f, contrast = 1.15f,
                    tintR = 0.56f, tintG = 0.96f, tintB = 1.20f,
                    skyTopColorHex = "#05101F", skyBottomColorHex = "#0D3B46",
                    skyOverlayAlpha = 0.64f, horizonGlowColorHex = "#3CE6B8",
                    horizonGlowAlpha = 0.34f, horizonGlowX = 0.48f, horizonGlowY = 0.38f,
                    mistIntensity = 0.18f, sunRaysIntensity = 0f,
                    starsIntensity = 0.86f, showMoon = false, auroraIntensity = 0.88f, seed = 603,
                ),
            )
        }
    }

    /**
     * Asks free-tier `gemini-3.5-flash-lite` to tailor 3 atmospheric lighting recipes to the
     * user's wish, style, and period. Returns `(recipes, usedAi)`. Falls back gracefully to
     * curated built-in free presets when offline or unreachable so generation ALWAYS works free.
     */
    suspend fun fetchFreeRecipes(
        period: TimePeriod,
        style: WallpaperStyle,
        customHint: String,
    ): Pair<List<AtmosphereRecipe>, Boolean> {
        val fallback = defaultRecipes(period)
        val prompt = buildString {
            append("Design 3 distinct, visually stunning atmospheric color-grading & sky presets ")
            append("to transform a daytime alpine mountain lake phone wallpaper into a ")
            append(period.name.lowercase())
            append(" wallpaper. Style: ")
            append(style.labelRu)
            append(". Give poetic 2-word Russian titles (titleRu). ")
            append("Ensure hex colors are valid #RRGGBB. ")
            if (period == TimePeriod.NIGHT) {
                append("At least one preset should have starsIntensity > 0.8, one with showMoon=true, and one with auroraIntensity > 0.7 if fitting. ")
            } else {
                append("Set showMoon=false and auroraIntensity=0.0 unless the user explicitly asks for them. ")
            }
            if (customHint.isNotBlank()) {
                append("User wish: ")
                append(customHint.trim())
            }
        }

        return try {
            val jsonText = withTimeout(TEXT_TIMEOUT_MS) {
                val buffer = StringBuilder()
                freeRecipeModel.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }
            val parsed = parseRecipesJson(jsonText, period, fallback)
            if (parsed.size >= 3) {
                parsed.take(3) to true
            } else {
                fallback to false
            }
        } catch (e: TimeoutCancellationException) {
            Log.w(TAG, "Free-tier recipe AI timed out; using built-in free presets", e)
            fallback to false
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Free-tier recipe AI unavailable; using built-in free presets", e)
            fallback to false
        }
    }

    /**
     * Renders a single recipe on-device onto the real daytime wallpaper bitmap (100% free).
     */
    fun renderVariantBitmap(
        referenceDayBitmap: Bitmap,
        recipe: AtmosphereRecipe,
        period: TimePeriod,
        style: WallpaperStyle,
    ): Bitmap {
        return AtmosphereRenderer.render(
            baseDayBitmap = referenceDayBitmap,
            recipe = recipe,
            period = period,
            style = style,
        )
    }

    private fun parseRecipesJson(
        jsonString: String,
        period: TimePeriod,
        fallback: List<AtmosphereRecipe>,
    ): List<AtmosphereRecipe> {
        if (jsonString.isBlank()) return emptyList()
        val root = JSONObject(jsonString)
        val arr = root.optJSONArray("variants") ?: return emptyList()
        val results = mutableListOf<AtmosphereRecipe>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val fb = fallback.getOrElse(i) { fallback.first() }
            results.add(
                AtmosphereRecipe(
                    id = "${period.name.lowercase()}_ai_$i",
                    titleRu = obj.optString("titleRu", fb.titleRu).ifBlank { fb.titleRu },
                    exposure = obj.optDouble("exposure", fb.exposure.toDouble()).toFloat(),
                    saturation = obj.optDouble("saturation", fb.saturation.toDouble()).toFloat(),
                    contrast = obj.optDouble("contrast", fb.contrast.toDouble()).toFloat(),
                    tintR = obj.optDouble("tintR", fb.tintR.toDouble()).toFloat(),
                    tintG = obj.optDouble("tintG", fb.tintG.toDouble()).toFloat(),
                    tintB = obj.optDouble("tintB", fb.tintB.toDouble()).toFloat(),
                    skyTopColorHex = obj.optString("skyTopColorHex", fb.skyTopColorHex),
                    skyBottomColorHex = obj.optString("skyBottomColorHex", fb.skyBottomColorHex),
                    skyOverlayAlpha = obj.optDouble("skyOverlayAlpha", fb.skyOverlayAlpha.toDouble()).toFloat(),
                    horizonGlowColorHex = obj.optString("horizonGlowColorHex", fb.horizonGlowColorHex),
                    horizonGlowAlpha = obj.optDouble("horizonGlowAlpha", fb.horizonGlowAlpha.toDouble()).toFloat(),
                    horizonGlowX = fb.horizonGlowX,
                    horizonGlowY = fb.horizonGlowY,
                    mistIntensity = obj.optDouble("mistIntensity", fb.mistIntensity.toDouble()).toFloat(),
                    sunRaysIntensity = obj.optDouble("sunRaysIntensity", fb.sunRaysIntensity.toDouble()).toFloat(),
                    starsIntensity = obj.optDouble("starsIntensity", fb.starsIntensity.toDouble()).toFloat(),
                    showMoon = obj.optBoolean("showMoon", fb.showMoon),
                    auroraIntensity = obj.optDouble("auroraIntensity", fb.auroraIntensity.toDouble()).toFloat(),
                    seed = (System.currentTimeMillis() % 10000).toInt() + i * 137,
                )
            )
        }
        return results
    }
}
