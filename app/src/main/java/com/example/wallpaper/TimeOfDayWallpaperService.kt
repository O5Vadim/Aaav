package com.example.wallpaper

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import com.example.data.WallpaperStorage
import com.example.model.TimePeriod
import java.util.Calendar
import kotlin.math.abs

class TimeOfDayWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = ChronoWallpaperEngine()

    inner class ChronoWallpaperEngine : Engine() {

        private val storage = WallpaperStorage(applicationContext)
        private val basePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val blendPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private var receiverRegistered = false

        // In-memory cache to avoid decoding JPEG files from disk every minute on ACTION_TIME_TICK
        private var cachedVersion = -1L
        private var cachedBitmaps: Map<TimePeriod, Bitmap> = emptyMap()
        private var lastDrawnKey: String? = null

        private val handler = Handler(Looper.getMainLooper())
        private val tickerRunnable = object : Runnable {
            override fun run() {
                drawCurrentFrame(force = false)
                handler.postDelayed(this, 30_000L)
            }
        }

        private val timeReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                drawCurrentFrame(force = false)
            }
        }

        override fun onVisibilityChanged(visible: Boolean) {
            if (visible) {
                registerTimeReceiver()
                handler.removeCallbacks(tickerRunnable)
                drawCurrentFrame(force = true)
                handler.postDelayed(tickerRunnable, 30_000L)
            } else {
                handler.removeCallbacks(tickerRunnable)
                unregisterTimeReceiver()
            }
        }

        override fun onSurfaceChanged(
            holder: SurfaceHolder,
            format: Int,
            width: Int,
            height: Int,
        ) {
            super.onSurfaceChanged(holder, format, width, height)
            drawCurrentFrame(force = true)
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            handler.removeCallbacks(tickerRunnable)
            unregisterTimeReceiver()
            super.onSurfaceDestroyed(holder)
        }

        override fun onDestroy() {
            handler.removeCallbacks(tickerRunnable)
            unregisterTimeReceiver()
            cachedBitmaps = emptyMap()
            super.onDestroy()
        }

        private fun registerTimeReceiver() {
            if (receiverRegistered) return
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_TIME_TICK)
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
            }
            applicationContext.registerReceiver(timeReceiver, filter)
            receiverRegistered = true
        }

        private fun unregisterTimeReceiver() {
            if (!receiverRegistered) return
            try {
                applicationContext.unregisterReceiver(timeReceiver)
            } catch (_: IllegalArgumentException) {
            }
            receiverRegistered = false
        }

        private fun ensureCacheLoaded() {
            val latestVersion = storage.getScheduleVersion()
            if (latestVersion != cachedVersion || cachedBitmaps.isEmpty()) {
                cachedBitmaps = storage.loadAllWallpapers()
                cachedVersion = latestVersion
                lastDrawnKey = null
            }
        }

        private fun bitmapFor(period: TimePeriod): Bitmap? {
            cachedBitmaps[period]?.let { return it }
            return cachedBitmaps[TimePeriod.DAY]
        }

        private fun drawCurrentFrame(force: Boolean) {
            val holder = surfaceHolder ?: return
            ensureCacheLoaded()
            val schedule = storage.loadSchedule()

            val cal = Calendar.getInstance()
            val nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
            val boundaries = schedule.sortedBoundaries()
            val transitionHalfMin = 20

            var fromPeriod: TimePeriod = schedule.periodAt(nowMin / 60, nowMin % 60)
            var toPeriod: TimePeriod = fromPeriod
            var blendAlpha = 0f

            for (i in boundaries.indices) {
                val (nextP, startMin) = boundaries[i]
                val prevP = boundaries[(i - 1 + boundaries.size) % boundaries.size].first
                var diff = nowMin - startMin
                if (diff < -720) diff += 1440
                if (diff > 720) diff -= 1440
                if (diff in -transitionHalfMin..transitionHalfMin) {
                    fromPeriod = prevP
                    toPeriod = nextP
                    blendAlpha = ((diff + transitionHalfMin).toFloat() / (transitionHalfMin * 2f)).coerceIn(0f, 1f)
                    break
                }
            }

            // Skip redrawing when the exact same frame is already on screen (saves battery)
            val alphaBucket = (blendAlpha * 20f).toInt()
            val frameKey = "$cachedVersion:${fromPeriod.name}:${toPeriod.name}:$alphaBucket"
            if (!force && frameKey == lastDrawnKey) return

            val fromBmp = bitmapFor(fromPeriod) ?: return
            val toBmp = bitmapFor(toPeriod) ?: fromBmp

            var canvas: Canvas? = null
            try {
                canvas = holder.lockCanvas() ?: return
                val viewW = canvas.width
                val viewH = canvas.height

                basePaint.alpha = 255
                drawCenterCrop(canvas, fromBmp, viewW, viewH, basePaint)

                if (abs(blendAlpha) > 0.01f && fromBmp !== toBmp) {
                    blendPaint.alpha = (blendAlpha * 255f).toInt().coerceIn(0, 255)
                    drawCenterCrop(canvas, toBmp, viewW, viewH, blendPaint)
                }
                lastDrawnKey = frameKey
            } finally {
                if (canvas != null) {
                    try {
                        holder.unlockCanvasAndPost(canvas)
                    } catch (_: IllegalStateException) {
                    }
                }
            }
        }

        private fun drawCenterCrop(
            canvas: Canvas,
            bitmap: Bitmap,
            dstW: Int,
            dstH: Int,
            paint: Paint,
        ) {
            val srcW = bitmap.width.toFloat()
            val srcH = bitmap.height.toFloat()
            val viewRatio = dstW.toFloat() / dstH.toFloat()
            val bmpRatio = srcW / srcH

            val srcRect = if (bmpRatio > viewRatio) {
                val croppedW = (srcH * viewRatio).toInt()
                val offsetX = ((srcW - croppedW) / 2f).toInt()
                Rect(offsetX, 0, offsetX + croppedW, bitmap.height)
            } else {
                val croppedH = (srcW / viewRatio).toInt()
                val offsetY = ((srcH - croppedH) / 2f).toInt()
                Rect(0, offsetY, bitmap.width, offsetY + croppedH)
            }
            val dstRect = Rect(0, 0, dstW, dstH)
            canvas.drawBitmap(bitmap, srcRect, dstRect, paint)
        }
    }
}
