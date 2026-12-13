package com.example.data

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.util.Log
import com.example.R
import com.example.model.PeriodSchedule
import com.example.model.TimePeriod
import com.example.model.WallpaperTarget
import java.io.File
import java.io.FileOutputStream

private const val TAG = "WallpaperStorage"
private const val PREFS_NAME = "chronowall_prefs"
private const val KEY_SELECTED_TARGET = "selected_target"
private const val KEY_WALLPAPER_APPLIED = "wallpaper_applied"
private const val KEY_LAST_APPLIED_TIME = "last_applied_time"
private const val KEY_SCHEDULE_VERSION = "schedule_version"
private const val KEY_MORNING_MIN = "morning_start_min"
private const val KEY_DAY_MIN = "day_start_min"
private const val KEY_EVENING_MIN = "evening_start_min"
private const val KEY_NIGHT_MIN = "night_start_min"
private const val KEY_USE_GPS_SOLAR = "use_gps_solar"
private const val KEY_LAST_SOLAR_SUMMARY = "last_solar_summary"
private const val KEY_AUTO_SWITCH_ENABLED = "auto_switch_enabled"
private const val WALLPAPER_DIR = "chronowalls"

class WallpaperStorage(private val context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val storageDir: File
        get() = File(context.filesDir, WALLPAPER_DIR).apply { if (!exists()) mkdirs() }

    /**
     * Loads the bundled initial daytime wallpaper.
     */
    fun loadBundledDayWallpaper(): Bitmap {
        return BitmapFactory.decodeResource(context.resources, R.drawable.img_day_wallpaper)
            ?: error("Could not decode bundled daytime wallpaper resource.")
    }

    /**
     * Safely decodes a user-selected gallery image via zero-permission Photo Picker Uri,
     * downscales to [maxDimension] to prevent OOM, and applies EXIF orientation correction.
     */
    fun decodeUserPhoto(uri: Uri, maxDimension: Int = 1600): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            while (
                bounds.outWidth / sampleSize > maxDimension * 1.5f ||
                bounds.outHeight / sampleSize > maxDimension * 1.5f
            ) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return null

            val rotation = readExifRotation(uri)
            val rotated = if (rotation != 0f) {
                val matrix = Matrix().apply { postRotate(rotation) }
                Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            } else {
                decoded
            }

            val largest = maxOf(rotated.width, rotated.height)
            if (largest > maxDimension) {
                val scale = maxDimension.toFloat() / largest.toFloat()
                Bitmap.createScaledBitmap(
                    rotated,
                    (rotated.width * scale).toInt().coerceAtLeast(1),
                    (rotated.height * scale).toInt().coerceAtLeast(1),
                    true,
                )
            } else {
                rotated
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to decode user photo from $uri", e)
            null
        }
    }

    private fun readExifRotation(uri: Uri): Float {
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                when (
                    exif.getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL,
                    )
                ) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
        } catch (_: Exception) {
            0f
        }
    }

    /**
     * Returns saved custom wallpaper bitmap for [period], or null if not yet saved.
     */
    fun loadSavedWallpaper(period: TimePeriod): Bitmap? {
        val file = File(storageDir, "wall_${period.name.lowercase()}.jpg")
        if (file.exists()) {
            return try {
                BitmapFactory.decodeFile(file.absolutePath)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to decode saved wallpaper for $period", e)
                null
            }
        }
        return null
    }

    /**
     * Returns true if the user has saved a custom photo for [period] (including custom DAY).
     */
    fun hasCustomWallpaper(period: TimePeriod): Boolean {
        return File(storageDir, "wall_${period.name.lowercase()}.jpg").exists()
    }

    /**
     * Returns version timestamp so live wallpaper reloads immediately after edits.
     */
    fun getScheduleVersion(): Long = prefs.getLong(KEY_SCHEDULE_VERSION, 0L)

    /**
     * Loads all saved wallpapers into a map (including bundled DAY if not overridden).
     */
    fun loadAllWallpapers(): Map<TimePeriod, Bitmap> {
        val result = mutableMapOf<TimePeriod, Bitmap>()
        result[TimePeriod.DAY] = loadSavedWallpaper(TimePeriod.DAY) ?: loadBundledDayWallpaper()
        TimePeriod.entries.forEach { period ->
            if (period != TimePeriod.DAY) {
                loadSavedWallpaper(period)?.let { bmp -> result[period] = bmp }
            }
        }
        return result
    }

    /**
     * Persists a selected AI or user-picked wallpaper bitmap for a given [period].
     */
    fun saveWallpaper(period: TimePeriod, bitmap: Bitmap): Boolean {
        return try {
            val file = File(storageDir, "wall_${period.name.lowercase()}.jpg")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
            prefs.edit().putLong(KEY_SCHEDULE_VERSION, System.currentTimeMillis()).apply()
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save wallpaper for $period", e)
            false
        }
    }

    /**
     * Removes a saved custom wallpaper for [period] (DAY reverts to bundled).
     */
    fun clearWallpaper(period: TimePeriod) {
        val file = File(storageDir, "wall_${period.name.lowercase()}.jpg")
        if (file.exists()) {
            file.delete()
            prefs.edit().putLong(KEY_SCHEDULE_VERSION, System.currentTimeMillis()).apply()
        }
    }

    /**
     * Loads the saved custom or GPS-solar [PeriodSchedule].
     */
    fun loadSchedule(): PeriodSchedule {
        return PeriodSchedule(
            morningStartMin = prefs.getInt(KEY_MORNING_MIN, 6 * 60),
            dayStartMin = prefs.getInt(KEY_DAY_MIN, 11 * 60),
            eveningStartMin = prefs.getInt(KEY_EVENING_MIN, 17 * 60),
            nightStartMin = prefs.getInt(KEY_NIGHT_MIN, 22 * 60),
        )
    }

    fun saveSchedule(schedule: PeriodSchedule) {
        prefs.edit()
            .putInt(KEY_MORNING_MIN, schedule.morningStartMin)
            .putInt(KEY_DAY_MIN, schedule.dayStartMin)
            .putInt(KEY_EVENING_MIN, schedule.eveningStartMin)
            .putInt(KEY_NIGHT_MIN, schedule.nightStartMin)
            .putLong(KEY_SCHEDULE_VERSION, System.currentTimeMillis())
            .apply()
    }

    fun isUseGpsSolar(): Boolean = prefs.getBoolean(KEY_USE_GPS_SOLAR, false)

    fun setUseGpsSolar(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_USE_GPS_SOLAR, enabled).apply()
    }

    fun getLastSolarSummary(): String? = prefs.getString(KEY_LAST_SOLAR_SUMMARY, null)

    fun setLastSolarSummary(summary: String?) {
        prefs.edit().putString(KEY_LAST_SOLAR_SUMMARY, summary).apply()
    }

    /**
     * Resolves primary and blend wallpaper + blend factor (0f..1f) for smooth live transitions
     * around the user's custom OR GPS-solar boundary times.
     */
    fun resolveBlendedForTime(hour: Int, minute: Int): Triple<Bitmap, Bitmap, Float> {
        val schedule = loadSchedule()
        val nowMin = hour.coerceIn(0, 23) * 60 + minute.coerceIn(0, 59)
        val boundaries = schedule.sortedBoundaries()
        val transitionHalfMin = 20 // 40-minute smooth crossfade centered on each switch time

        for (i in boundaries.indices) {
            val (nextPeriod, startMin) = boundaries[i]
            val prevPeriod = boundaries[(i - 1 + boundaries.size) % boundaries.size].first
            var diff = nowMin - startMin
            if (diff < -720) diff += 1440
            if (diff > 720) diff -= 1440
            if (diff in -transitionHalfMin..transitionHalfMin) {
                val alpha = ((diff + transitionHalfMin).toFloat() / (transitionHalfMin * 2f)).coerceIn(0f, 1f)
                return Triple(
                    resolveWallpaperForPeriod(prevPeriod).second,
                    resolveWallpaperForPeriod(nextPeriod).second,
                    alpha,
                )
            }
        }

        val activePeriod = schedule.periodAt(hour, minute)
        val bmp = resolveWallpaperForPeriod(activePeriod).second
        return Triple(bmp, bmp, 0f)
    }

    private fun resolveWallpaperForPeriod(requested: TimePeriod): Pair<TimePeriod, Bitmap> {
        val saved = loadSavedWallpaper(requested)
        if (saved != null) return requested to saved
        if (requested == TimePeriod.DAY) {
            return TimePeriod.DAY to loadBundledDayWallpaper()
        }
        val fallbackOrder = when (requested) {
            TimePeriod.MORNING -> listOf(TimePeriod.DAY, TimePeriod.EVENING, TimePeriod.NIGHT)
            TimePeriod.EVENING -> listOf(TimePeriod.DAY, TimePeriod.MORNING, TimePeriod.NIGHT)
            TimePeriod.NIGHT -> listOf(TimePeriod.EVENING, TimePeriod.MORNING, TimePeriod.DAY)
            TimePeriod.DAY -> listOf(TimePeriod.MORNING, TimePeriod.EVENING, TimePeriod.NIGHT)
        }
        for (candidate in fallbackOrder) {
            val candidateBmp = loadSavedWallpaper(candidate)
            if (candidateBmp != null) return candidate to candidateBmp
        }
        return TimePeriod.DAY to loadBundledDayWallpaper()
    }

    /**
     * Resolves the best matching wallpaper for a given hour and minute using saved schedule.
     */
    fun resolveWallpaperForHour(hour: Int, minute: Int = 0): Pair<TimePeriod, Bitmap> {
        return resolveWallpaperForPeriod(loadSchedule().periodAt(hour, minute))
    }

    /**
     * Applies [bitmap] directly via Android WallpaperManager to Lock, Home, or Both screens.
     */
    fun applySystemWallpaper(bitmap: Bitmap, target: WallpaperTarget): Result<Unit> {
        return try {
            val wm = WallpaperManager.getInstance(context)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                val flags = when (target) {
                    WallpaperTarget.LOCK_SCREEN -> WallpaperManager.FLAG_LOCK
                    WallpaperTarget.HOME_SCREEN -> WallpaperManager.FLAG_SYSTEM
                    WallpaperTarget.BOTH -> WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
                }
                wm.setBitmap(bitmap, null, true, flags)
            } else {
                wm.setBitmap(bitmap)
            }
            prefs.edit()
                .putString(KEY_SELECTED_TARGET, target.name)
                .putBoolean(KEY_WALLPAPER_APPLIED, true)
                .putBoolean(KEY_AUTO_SWITCH_ENABLED, true)
                .putLong(KEY_LAST_APPLIED_TIME, System.currentTimeMillis())
                .apply()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to apply wallpaper for target=$target", e)
            Result.failure(e)
        }
    }

    fun isAutoSwitchEnabled(): Boolean = prefs.getBoolean(KEY_AUTO_SWITCH_ENABLED, false)

    fun setAutoSwitchEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_SWITCH_ENABLED, enabled).apply()
    }

    fun getLastAppliedTarget(): WallpaperTarget? {
        val raw = prefs.getString(KEY_SELECTED_TARGET, null) ?: return null
        return WallpaperTarget.entries.firstOrNull { it.name == raw }
    }
}
