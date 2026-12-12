package com.example.data

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.util.Log
import com.example.R
import com.example.model.TimePeriod
import com.example.model.WallpaperTarget
import java.io.File
import java.io.FileOutputStream

private const val TAG = "WallpaperStorage"
private const val PREFS_NAME = "chronowall_prefs"
private const val KEY_SELECTED_TARGET = "selected_target"
private const val KEY_WALLPAPER_APPLIED = "wallpaper_applied"
private const val KEY_LAST_APPLIED_TIME = "last_applied_time"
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
     * Returns saved custom wallpaper bitmap for [period], or null if not yet saved.
     * Note: Initially only DAY exists (bundled).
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
     * Returns which periods currently have a wallpaper (DAY is always included initially).
     */
    fun getConfiguredPeriods(): Set<TimePeriod> {
        val set = mutableSetOf(TimePeriod.DAY)
        TimePeriod.entries.forEach { period ->
            val file = File(storageDir, "wall_${period.name.lowercase()}.jpg")
            if (file.exists()) {
                set.add(period)
            }
        }
        return set
    }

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
     * Persists a selected AI wallpaper bitmap for a given [period].
     */
    fun saveWallpaper(period: TimePeriod, bitmap: Bitmap): Boolean {
        return try {
            val file = File(storageDir, "wall_${period.name.lowercase()}.jpg")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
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
        }
    }

    /**
     * Resolves the best matching wallpaper for a given hour of day (0..23).
     * Falls back smoothly to the nearest available wallpaper (initially DAY).
     */
    fun resolveWallpaperForHour(hour: Int): Pair<TimePeriod, Bitmap> {
        val requested = TimePeriod.fromHour(hour)
        val saved = loadSavedWallpaper(requested)
        if (saved != null) return requested to saved

        if (requested == TimePeriod.DAY) {
            return TimePeriod.DAY to loadBundledDayWallpaper()
        }

        // Fallback to any other saved wallpaper before falling back to DAY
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
                .putLong(KEY_LAST_APPLIED_TIME, System.currentTimeMillis())
                .apply()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to apply wallpaper for target=$target", e)
            Result.failure(e)
        }
    }

    fun getLastAppliedTarget(): WallpaperTarget? {
        val raw = prefs.getString(KEY_SELECTED_TARGET, null) ?: return null
        return WallpaperTarget.entries.firstOrNull { it.name == raw }
    }

    fun isWallpaperApplied(): Boolean = prefs.getBoolean(KEY_WALLPAPER_APPLIED, false)
}
