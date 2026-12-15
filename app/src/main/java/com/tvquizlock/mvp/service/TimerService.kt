package com.tvquizlock.mvp.service

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.CountDownTimer
import android.os.IBinder
import android.os.SystemClock
import android.provider.Settings
import androidx.core.app.NotificationCompat
import com.tvquizlock.mvp.R
import com.tvquizlock.mvp.monitor.ForegroundAppMonitor
import com.tvquizlock.mvp.receiver.LockAlarmReceiver
import com.tvquizlock.mvp.ui.QuizLockActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/**
 * Foreground timer service. Counts down the watch interval; at 0 it
 * launches QuizLockActivity and starts OverlayLockService.
 *
 * Week 1 — TODO 已补齐：
 *  - CountDownTimer 循环：每次从 SharedPreferences("quiz") 读
 *    intervalMinutes（家长未改过时按年级默认：1–3 年级 10 分钟、
 *    4–6 年级 15 分钟，见 ParentSettingsActivity.defaultIntervalMinutes）。
 *    注意：parent-app/api-definition.md §2.3 写的默认是 1–2 年级 10 /
 *    3–4 年级 15 / 5–6 年级 20，与本文件不一致——Week 2 以家长端
 *    下发的 rules 为准时统一改这里，不要静默改默认值。
 *  - 剩余秒数每 60 秒持久化一次（remainingSeconds + remainingSavedAt），
 *    服务被杀/断电重启后从剩余时间续跑，而不是重置整个间隔。
 *  - 到时 lockNow()：写 locked=true、启动前台监控协程、弹锁屏。
 *  - PairingServer（局域网 8080）在 onCreate 启动、onDestroy 停止。
 *
 * Survival strategy (Xiaomi / Hisense kill background apps aggressively):
 *  - foreground service + persistent notification (required on Android 9+)
 *  - AlarmManager.setExactAndAllowWhileIdle() as a watchdog: if the
 *    service dies, the alarm re-fires and restarts it
 * This raises survival; it does NOT guarantee it on vendor ROMs. If the
 * service is dead, the parent phone sees it via GET /api/v1/status
 * and the wizard re-appears. See README §3.
 */
class TimerService : Service() {

    companion object {
        const val ACTION_LOCK_NOW = "com.tvquizlock.mvp.LOCK_NOW"
        const val ACTION_RESTART_INTERVAL = "com.tvquizlock.mvp.RESTART_INTERVAL"
        const val CHANNEL_ID = "timer"
        fun start(ctx: Context) {
            val i = Intent(ctx, TimerService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) ctx.startForegroundService(i)
            else ctx.startService(i)
        }

        /** Child answered correctly: clear the lock and start a fresh interval. */
        fun restartInterval(ctx: Context) {
            val i = Intent(ctx, TimerService::class.java).setAction(ACTION_RESTART_INTERVAL)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) ctx.startForegroundService(i)
            else ctx.startService(i)
        }
    }

    private var timer: CountDownTimer? = null
    private var remainingSeconds: Long = 0
    private var lastPersistedMinuteBucket: Long = -1
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private fun prefs() = getSharedPreferences("quiz", MODE_PRIVATE)

    override fun onCreate() {
        super.onCreate()
        PairingServer.start(this)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(1, notification())
        when (intent?.action) {
            ACTION_LOCK_NOW -> lockNow()
            ACTION_RESTART_INTERVAL -> {
                prefs().edit().putBoolean("locked", false)
                    .putLong("remainingSeconds", -1)
                    .putLong("remainingSavedAt", 0)
                    .apply()
                ForegroundAppMonitor.stopLoop()
                startCountdown()
            }
            else -> {
                // Plain start (boot / launcher): resume remaining time if the
                // service was killed mid-interval, otherwise start fresh.
                if (timer == null) startCountdown()
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        timer?.cancel()
        timer = null
        serviceScope.cancel()
        PairingServer.stop()
        super.onDestroy()
    }

    /** One interval. Reads intervalMinutes fresh each cycle so a parent-side
     *  rules change applies at the next interval, not mid-interval. */
    private fun startCountdown() {
        timer?.cancel()
        val grade = prefs().getInt("grade", 3)
        val intervalMinutes = prefs().getInt(
            "intervalMinutes", defaultIntervalForGrade(grade)
        ).coerceIn(1, 120)
        // Resume: only trust a persisted remainder saved within the last
        // 2 hours (stale value after a long power-off must not lock instantly).
        val savedRemaining = prefs().getLong("remainingSeconds", -1)
        val savedAt = prefs().getLong("remainingSavedAt", 0)
        val fresh = savedAt > 0 && System.currentTimeMillis() - savedAt < 2 * 60 * 60 * 1000L
        remainingSeconds = if (fresh && savedRemaining in 1 until intervalMinutes * 60L) {
            savedRemaining
        } else {
            intervalMinutes * 60L
        }
        lastPersistedMinuteBucket = -1
        armLockAlarm(remainingSeconds)
        timer = object : CountDownTimer(remainingSeconds * 1000L, 1000L) {
            override fun onTick(millisUntilFinished: Long) {
                remainingSeconds = millisUntilFinished / 1000L
                // Persist every 60 s (when the minute bucket changes).
                val bucket = remainingSeconds / 60L
                if (bucket != lastPersistedMinuteBucket) {
                    lastPersistedMinuteBucket = bucket
                    prefs().edit()
                        .putLong("remainingSeconds", remainingSeconds)
                        .putLong("remainingSavedAt", System.currentTimeMillis())
                        .apply()
                }
                // Accumulate watched time for GET /api/v1/status.
                val today = todayKey()
                val watchedKey = "watchedSeconds_$today"
                prefs().edit()
                    .putLong(watchedKey, prefs().getLong(watchedKey, 0) + 1)
                    .apply()
            }

            override fun onFinish() {
                remainingSeconds = 0
                prefs().edit()
                    .putLong("remainingSeconds", 0)
                    .putLong("remainingSavedAt", System.currentTimeMillis())
                    .apply()
                lockNow()
            }
        }.start()
    }

    private fun defaultIntervalForGrade(grade: Int): Int = when (grade) {
        in 1..3 -> 10
        in 4..6 -> 15
        else -> 20
    }

    private fun todayKey(): String {
        val cal = java.util.Calendar.getInstance()
        return "%04d-%02d-%02d".format(
            cal.get(java.util.Calendar.YEAR),
            cal.get(java.util.Calendar.MONTH) + 1,
            cal.get(java.util.Calendar.DAY_OF_MONTH)
        )
    }

    private fun armLockAlarm(seconds: Long) {
        prefs().edit()
            .putLong("deadlineWallMs", System.currentTimeMillis() + seconds * 1000L)
            .apply()
        val am = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = PendingIntent.getBroadcast(
            this, 7, Intent(this, LockAlarmReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val at = SystemClock.elapsedRealtime() + seconds * 1000L
        try {
            am.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pi)
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pi)
        }
    }

    private fun lockNow() {
        timer?.cancel()
        timer = null
        prefs().edit().putBoolean("locked", true).apply()
        ForegroundAppMonitor.startLoop(this, serviceScope)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(this)) {
            OverlayLockService.start(this)
        }
        val i = Intent(this, QuizLockActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel("lock", "答题锁", NotificationManager.IMPORTANCE_HIGH)
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                .createNotificationChannel(ch)
        }
        val fullScreenPi = PendingIntent.getActivity(
            this, 8, i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val lockNotification = NotificationCompat.Builder(this, "lock")
            .setContentTitle("时间到")
            .setContentText("答对题才能继续看电视")
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setFullScreenIntent(fullScreenPi, true)
            .setAutoCancel(true)
            .build()
        (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
            .notify(3, lockNotification)
        startActivity(i)
        armWatchdog()
    }

    private fun armWatchdog() {
        val am = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = PendingIntent.getService(
            this, 0, Intent(this, TimerService::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        am.setExactAndAllowWhileIdle(
            AlarmManager.ELAPSED_REALTIME_WAKEUP,
            SystemClock.elapsedRealtime() + 60_000, pi
        )
    }

    private fun notification(): Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(CHANNEL_ID, "计时服务", NotificationManager.IMPORTANCE_LOW)
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(ch)
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.app_name))
            .setContentText("正在计时，时间到会弹出题目")
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setOngoing(true)
            .build()
    }
}
