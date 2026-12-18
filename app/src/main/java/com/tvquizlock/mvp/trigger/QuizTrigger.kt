package com.tvquizlock.mvp.trigger
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import com.tvquizlock.mvp.ui.QuizLockActivity
class QuizTrigger(private val ctx: Context, private val source: String) {
    private val handler = Handler(Looper.getMainLooper())
    private var lastLaunchMs = 0L
    private val checker = object : Runnable {
        override fun run() { check(); handler.postDelayed(this, 3_000) }
    }
    fun start() {
        ctx.getSharedPreferences("quiz", Context.MODE_PRIVATE).edit()
            .putString("trigger_alive_$source", System.currentTimeMillis().toString()).apply()
        handler.post(checker)
    }
    fun stop() { handler.removeCallbacks(checker) }
    private fun check() {
        val prefs = ctx.getSharedPreferences("quiz", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("setup_done", false)) return
        val deadline = prefs.getLong("deadlineWallMs", 0L)
        val expired = deadline > 0 && System.currentTimeMillis() >= deadline
        if (!prefs.getBoolean("locked", false) && !expired) return
        val now = System.currentTimeMillis()
        if (now - lastLaunchMs < 15_000) return
        lastLaunchMs = now
        prefs.edit().putBoolean("locked", true).putString("trigger_fired", source).apply()
        ctx.startActivity(Intent(ctx, QuizLockActivity::class.java).addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
    }
}
