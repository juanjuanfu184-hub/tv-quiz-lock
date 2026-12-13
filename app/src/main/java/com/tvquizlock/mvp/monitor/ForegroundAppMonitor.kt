package com.tvquizlock.mvp.monitor

import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import com.tvquizlock.mvp.ui.QuizLockActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Polls UsageStatsManager every 500 ms while the lock is active.
 * If the foreground package is not the lock screen, the lock is pulled
 * back to the front. Without PACKAGE_USAGE_STATS this returns null —
 * callers must treat that as "unknown", not as "safe".
 *
 * Week 1 — TODO 已补齐：协程循环 startLoop/stopLoop。循环只在
 * SharedPreferences("quiz").locked == true 时才拉回锁屏；锁解开
 * （答对 / 家长 PIN 解锁）后由调用方调 stopLoop() 停掉，避免
 * 正常看电视时被反复打断。TimerService 持有 scope，服务销毁
 * 时 scope 取消，循环随之结束。
 */
object ForegroundAppMonitor {

    private var monitorJob: Job? = null

    fun isLocked(ctx: Context): Boolean =
        ctx.getSharedPreferences("quiz", Context.MODE_PRIVATE).getBoolean("locked", false)

    /** Start the 500 ms poll loop. Safe to call twice: the old job is cancelled first. */
    fun startLoop(ctx: Context, scope: CoroutineScope) {
        stopLoop()
        val appCtx = ctx.applicationContext
        monitorJob = scope.launch {
            while (isActive) {
                try {
                    if (isLocked(appCtx)) enforceLock(appCtx)
                } catch (e: Exception) {
                    // UsageStats query can throw on some vendor ROMs; never
                    // let the monitor kill the timer service.
                }
                delay(500)
            }
        }
    }

    fun stopLoop() {
        monitorJob?.cancel()
        monitorJob = null
    }

    fun currentForegroundPackage(ctx: Context): String? {
        val usm = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val now = System.currentTimeMillis()
        val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, now - 5_000, now)
        return stats?.maxByOrNull { it.lastTimeUsed }?.packageName
    }

    fun enforceLock(ctx: Context, lockPackage: String = "com.tvquizlock.mvp") {
        val fg = currentForegroundPackage(ctx) ?: return
        if (fg != lockPackage) {
            ctx.startActivity(
                Intent(ctx, QuizLockActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            )
        }
    }
}
