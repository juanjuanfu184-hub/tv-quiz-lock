package com.tvquizlock.mvp.ime

import android.content.Context
import android.content.Intent
import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.TextView
import com.tvquizlock.mvp.ui.QuizLockActivity

class QuizImeService : InputMethodService() {

    private val handler = Handler(Looper.getMainLooper())
    private var lastLaunchMs = 0L

    private val checker = object : Runnable {
        override fun run() {
            checkDeadline()
            handler.postDelayed(this, 3_000)
        }
    }

    override fun onCreate() {
        super.onCreate()
        handler.post(checker)
    }

    override fun onDestroy() {
        handler.removeCallbacks(checker)
        super.onDestroy()
    }

    private fun checkDeadline() {
        val prefs = getSharedPreferences("quiz", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("setup_done", false)) return
        val deadline = prefs.getLong("deadlineWallMs", 0L)
        val locked = prefs.getBoolean("locked", false)
        val expired = deadline > 0 && System.currentTimeMillis() >= deadline
        if (!locked && !expired) return
        val now = System.currentTimeMillis()
        if (now - lastLaunchMs < 15_000) return
        lastLaunchMs = now
        prefs.edit().putBoolean("locked", true).apply()
        val i = Intent(this, QuizLockActivity::class.java)
            .addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
        startActivity(i)
    }

    override fun onCreateInputView(): View {
        return TextView(this).apply {
            text = "电视答题锁输入法（答题弹出用，不用打字）"
            textSize = 20f
            setPadding(48, 48, 48, 48)
        }
    }
}
