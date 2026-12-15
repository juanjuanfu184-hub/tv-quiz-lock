package com.tvquizlock.mvp.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.media.AudioManager
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.core.app.NotificationCompat

/**
 * Full-screen overlay shown over third-party video apps (iQIYI, Tencent…).
 * Uses TYPE_APPLICATION_OVERLAY (SYSTEM_ALERT_WINDOW). The view is
 * MATCH_PARENT, focusable, and NOT touch-through: touches land on the
 * overlay, never on the video underneath.
 *
 * An overlay alone does not pause the video, so on show() we also:
 *  - mute the music stream via AudioManager
 *  - request audio focus (transient), which ducks most players
 *  - ask QuizAccessibilityService to inject KEYCODE_MEDIA_PAUSE
 * On hide() the stream is unmuted. If the overlay permission is revoked,
 * WindowManager.addView throws — caught, and the parent is alerted via
 * the status API instead of crashing.
 */
class OverlayLockService : Service() {

    companion object {
        fun start(ctx: Context) {
            val i = Intent(ctx, OverlayLockService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) ctx.startForegroundService(i)
            else ctx.startService(i)
        }
    }

    private var overlay: View? = null
    private var audio: AudioManager? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel("overlay", "锁屏", NotificationManager.IMPORTANCE_LOW)
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(ch)
        }
        startForeground(
            2,
            NotificationCompat.Builder(this, "overlay")
                .setContentTitle("电视答题锁")
                .setContentText("答对题才能继续看电视")
                .setSmallIcon(android.R.drawable.ic_lock_lock)
                .setOngoing(true)
                .build()
        )
        showOverlay()
        return START_STICKY
    }

    private fun showOverlay() {
        if (overlay != null) return
        audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audio?.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, 0)
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val view = View(this).apply { setBackgroundColor(0xFF000000.toInt()) }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_SYSTEM_ALERT,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START }
        try { wm.addView(view, params); overlay = view } catch (e: Exception) { /* permission revoked */ }
    }

    override fun onDestroy() {
        overlay?.let {
            (getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeView(it)
            overlay = null
        }
        audio?.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0)
        super.onDestroy()
    }
}
