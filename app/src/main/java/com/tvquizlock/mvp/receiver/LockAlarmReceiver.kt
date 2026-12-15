package com.tvquizlock.mvp.receiver

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.tvquizlock.mvp.service.TimerService
import com.tvquizlock.mvp.ui.QuizLockActivity

class LockAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        context.getSharedPreferences("quiz", Context.MODE_PRIVATE).edit()
            .putBoolean("locked", true)
            .putLong("remainingSeconds", 0)
            .putLong("remainingSavedAt", System.currentTimeMillis())
            .apply()
        val serviceIntent = Intent(context, TimerService::class.java)
            .setAction(TimerService.ACTION_LOCK_NOW)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(serviceIntent)
            } else {
                context.startService(serviceIntent)
            }
        } catch (e: Exception) {
        }
        val quizIntent = Intent(context, QuizLockActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel("lock", "答题锁", NotificationManager.IMPORTANCE_HIGH)
            (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                .createNotificationChannel(ch)
        }
        val fullScreenPi = PendingIntent.getActivity(
            context, 8, quizIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, "lock")
            .setContentTitle("时间到")
            .setContentText("答对题才能继续看电视")
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setFullScreenIntent(fullScreenPi, true)
            .setAutoCancel(true)
            .build()
        (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
            .notify(3, notification)
        try {
            context.startActivity(quizIntent)
        } catch (e: Exception) {
        }
    }
}