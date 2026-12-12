package com.example.model

import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import com.example.ui.theme.DawnPeach
import com.example.ui.theme.SkyCyan
import com.example.ui.theme.SunGold
import com.example.ui.theme.TwilightViolet
import java.util.Calendar

enum class TimePeriod(
    val titleRu: String,
    val shortTitleRu: String,
    val hourRangeRu: String,
    val defaultHour: Int,
    val defaultMinute: Int,
    val accent: Color,
    val promptContextEn: String,
) {
    MORNING(
        titleRu = "Утро",
        shortTitleRu = "Утро",
        hourRangeRu = "06:00 – 11:00",
        defaultHour = 7,
        defaultMinute = 30,
        accent = DawnPeach,
        promptContextEn = "early morning sunrise with soft peach and golden mist rising over the turquoise alpine lake, delicate pink clouds, fresh calm dawn light",
    ),
    DAY(
        titleRu = "День",
        shortTitleRu = "День",
        hourRangeRu = "11:00 – 17:00",
        defaultHour = 13,
        defaultMinute = 0,
        accent = SkyCyan,
        promptContextEn = "bright clear midday sunlight, crisp azure sky, vivid turquoise glacial lake reflecting snow-capped mountain peaks",
    ),
    EVENING(
        titleRu = "Вечер",
        shortTitleRu = "Вечер",
        hourRangeRu = "17:00 – 22:00",
        defaultHour = 19,
        defaultMinute = 45,
        accent = SunGold,
        promptContextEn = "dramatic golden hour sunset, warm amber and coral sky reflecting vividly on the calm lake, long poetic shadows across pine forest",
    ),
    NIGHT(
        titleRu = "Ночь",
        shortTitleRu = "Ночь",
        hourRangeRu = "22:00 – 06:00",
        defaultHour = 0,
        defaultMinute = 30,
        accent = TwilightViolet,
        promptContextEn = "serene starry night under a deep indigo sky filled with twinkling stars and subtle Milky Way glow, soft silver moonlight reflecting on the dark mountain lake",
    );

    companion object {
        fun fromHour(hour: Int): TimePeriod {
            val h = ((hour % 24) + 24) % 24
            return when (h) {
                in 6..10 -> MORNING
                in 11..16 -> DAY
                in 17..21 -> EVENING
                else -> NIGHT
            }
        }

        fun current(): TimePeriod {
            val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            return fromHour(hour)
        }
    }
}

enum class WallpaperStyle(
    val labelRu: String,
    val promptModifierEn: String,
) {
    REALISM(
        labelRu = "Реализм",
        promptModifierEn = "photorealistic National Geographic editorial landscape photography, ultra sharp detail, natural atmosphere",
    ),
    CINEMATIC(
        labelRu = "Кино",
        promptModifierEn = "cinematic moody color grading, atmospheric volumetric light rays, anamorphic depth, film still quality",
    ),
    MINIMAL(
        labelRu = "Минимализм",
        promptModifierEn = "clean minimalist stylized digital art, smooth painterly gradients, calm uncluttered sky composition",
    ),
    ANIME(
        labelRu = "Аниме",
        promptModifierEn = "lush Japanese anime movie background art style, Makoto Shinkai inspired glowing clouds and luminous reflections",
    ),
    FANTASY(
        labelRu = "Магия",
        promptModifierEn = "ethereal fantasy atmosphere with subtle aurora shimmer and luminous firefly specks, poetic dreamy lighting",
    ),
}

enum class WallpaperTarget(
    val titleRu: String,
    val subtitleRu: String,
) {
    LOCK_SCREEN(
        titleRu = "Экран блокировки",
        subtitleRu = "Будет видно при включении экрана",
    ),
    HOME_SCREEN(
        titleRu = "Рабочий стол",
        subtitleRu = "Фон за иконками приложений",
    ),
    BOTH(
        titleRu = "Оба экрана",
        subtitleRu = "Единый стиль на блокировке и рабочем столе",
    ),
}

data class AiWallpaperVariant(
    val id: String,
    val titleRu: String,
    val period: TimePeriod,
    val bitmap: Bitmap? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
)

data class PeriodSchedule(
    val morningStartMin: Int = 6 * 60,
    val dayStartMin: Int = 11 * 60,
    val eveningStartMin: Int = 17 * 60,
    val nightStartMin: Int = 22 * 60,
) {
    fun startMinutesFor(period: TimePeriod): Int = when (period) {
        TimePeriod.MORNING -> morningStartMin
        TimePeriod.DAY -> dayStartMin
        TimePeriod.EVENING -> eveningStartMin
        TimePeriod.NIGHT -> nightStartMin
    }.coerceIn(0, 24 * 60 - 1)

    fun withStartMinutes(period: TimePeriod, totalMinutes: Int): PeriodSchedule {
        val clamped = totalMinutes.coerceIn(0, 24 * 60 - 1)
        return when (period) {
            TimePeriod.MORNING -> copy(morningStartMin = clamped)
            TimePeriod.DAY -> copy(dayStartMin = clamped)
            TimePeriod.EVENING -> copy(eveningStartMin = clamped)
            TimePeriod.NIGHT -> copy(nightStartMin = clamped)
        }
    }

    /**
     * Resolves which [TimePeriod] is active at [hour]:[minute] using arbitrary user-defined
     * start times (even if they wrap past midnight).
     */
    fun periodAt(hour: Int, minute: Int): TimePeriod {
        val now = (hour.coerceIn(0, 23) * 60 + minute.coerceIn(0, 59))
        val entries = TimePeriod.entries
            .map { it to startMinutesFor(it) }
            .sortedBy { it.second }

        var active = entries.last().first
        for ((period, startMin) in entries) {
            if (now >= startMin) {
                active = period
            }
        }
        return active
    }

    /**
     * Returns sorted list of (period, startMinutes).
     */
    fun sortedBoundaries(): List<Pair<TimePeriod, Int>> {
        return TimePeriod.entries
            .map { it to startMinutesFor(it) }
            .sortedBy { it.second }
    }

    companion object {
        fun formatTime(totalMinutes: Int): String {
            val clamped = ((totalMinutes % 1440) + 1440) % 1440
            val h = clamped / 60
            val m = clamped % 60
            return java.util.Locale.getDefault().let { String.format(it, "%02d:%02d", h, m) }
        }
    }
}

enum class AppScreen {
    HOME,
    AI_RESULTS,
    PREVIEW_CONFIRM,
}
