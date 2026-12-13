package com.example.wallpaper

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.data.WallpaperStorage
import java.util.Calendar
import java.util.concurrent.Executors

private const val TAG = "WallpaperSwitchRecv"

class WallpaperSwitchReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        Log.d(TAG, "Received action=$action")

        val pendingResult = goAsync()
        val appContext = context.applicationContext

        Executors.newSingleThreadExecutor().execute {
            try {
                val storage = WallpaperStorage(appContext)
                if (storage.isAutoSwitchEnabled()) {
                    val target = storage.getLastAppliedTarget()
                    if (target != null) {
                        val cal = Calendar.getInstance()
                        val hour = cal.get(Calendar.HOUR_OF_DAY)
                        val minute = cal.get(Calendar.MINUTE)
                        val (period, bmp) = storage.resolveWallpaperForHour(hour, minute)
                        val applied = storage.applySystemWallpaper(bmp, target)
                        Log.d(TAG, "Auto-switched wallpaper period=$period target=$target ok=${applied.isSuccess}")
                    }
                    WallpaperAlarmScheduler.scheduleNext(appContext)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error handling wallpaper switch broadcast", e)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
