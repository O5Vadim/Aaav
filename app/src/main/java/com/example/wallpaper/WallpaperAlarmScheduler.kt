package com.example.wallpaper

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.example.data.WallpaperStorage
import java.util.Calendar

private const val TAG = "WallpaperAlarmSched"
const val ACTION_SWITCH_WALLPAPER = "com.aistudio.chronowall.ACTION_SWITCH_WALLPAPER"
private const val REQUEST_CODE_SWITCH = 4102

object WallpaperAlarmScheduler {

    /**
     * Schedules the next automatic wallpaper switch alarm at the upcoming
     * period boundary (Morning / Day / Evening / Night) from [WallpaperStorage.loadSchedule].
     */
    fun scheduleNext(context: Context): Long? {
        val storage = WallpaperStorage(context)
        if (!storage.isAutoSwitchEnabled()) {
            cancel(context)
            return null
        }

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return null
        val triggerAtMillis = computeNextBoundaryMillis(storage)
        val pendingIntent = buildPendingIntent(context)

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (alarmManager.canScheduleExactAlarms()) {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerAtMillis,
                        pendingIntent,
                    )
                } else {
                    alarmManager.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerAtMillis,
                        pendingIntent,
                    )
                }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent,
                )
            } else {
                alarmManager.setExact(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent,
                )
            }
            Log.d(TAG, "Scheduled next wallpaper switch at epoch=$triggerAtMillis")
            return triggerAtMillis
        } catch (e: SecurityException) {
            Log.w(TAG, "Exact alarm denied, falling back to inexact allowWhileIdle", e)
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent,
            )
            return triggerAtMillis
        } catch (e: Exception) {
            Log.e(TAG, "Failed to schedule next wallpaper switch alarm", e)
            return null
        }
    }

    fun cancel(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        alarmManager.cancel(buildPendingIntent(context))
    }

    private fun computeNextBoundaryMillis(storage: WallpaperStorage): Long {
        val schedule = storage.loadSchedule()
        val now = Calendar.getInstance()
        val nowMillis = now.timeInMillis
        val boundaries = schedule.sortedBoundaries()

        // Find earliest boundary strictly in the future today (with 5-second guard)
        for ((_, startMin) in boundaries) {
            val candidate = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, startMin / 60)
                set(Calendar.MINUTE, startMin % 60)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            if (candidate.timeInMillis > nowMillis + 5_000L) {
                return candidate.timeInMillis
            }
        }

        // Otherwise schedule the earliest boundary for tomorrow
        val firstStartMin = boundaries.first().second
        return Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, firstStartMin / 60)
            set(Calendar.MINUTE, firstStartMin % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun buildPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, WallpaperSwitchReceiver::class.java).apply {
            action = ACTION_SWITCH_WALLPAPER
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(context, REQUEST_CODE_SWITCH, intent, flags)
    }
}
