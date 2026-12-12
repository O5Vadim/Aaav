package com.example.wallpaper

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import com.example.data.WallpaperStorage
import java.util.Calendar

class TimeOfDayWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = ChronoWallpaperEngine()

    inner class ChronoWallpaperEngine : Engine() {

        private val storage = WallpaperStorage(applicationContext)
        private val basePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val blendPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private var receiverRegistered = false
        private var cachedVersion = -1L

        private val timeReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                drawCurrentFrame()
            }
        }

        override fun onVisibilityChanged(visible: Boolean) {
            if (visible) {
                registerTimeReceiver()
                drawCurrentFrame()
            } else {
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
            drawCurrentFrame()
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            unregisterTimeReceiver()
            super.onSurfaceDestroyed(holder)
        }

        override fun onDestroy() {
            unregisterTimeReceiver()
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

        private fun drawCurrentFrame() {
            val holder = surfaceHolder ?: return
            var canvas: Canvas? = null
            try {
                cachedVersion = storage.getScheduleVersion()
                val cal = Calendar.getInstance()
                val hour = cal.get(Calendar.HOUR_OF_DAY)
                val minute = cal.get(Calendar.MINUTE)
                val (fromBmp, toBmp, blendAlpha) = storage.resolveBlendedForTime(hour, minute)

                canvas = holder.lockCanvas() ?: return
                val viewW = canvas.width
                val viewH = canvas.height

                basePaint.alpha = 255
                drawCenterCrop(canvas, fromBmp, viewW, viewH, basePaint)

                if (blendAlpha > 0.01f && fromBmp !== toBmp) {
                    blendPaint.alpha = (blendAlpha * 255f).toInt().coerceIn(0, 255)
                    drawCenterCrop(canvas, toBmp, viewW, viewH, blendPaint)
                }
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
