package com.tvquizlock.mvp.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.tvquizlock.mvp.service.TimerService
import com.tvquizlock.mvp.ui.LauncherActivity

/**
 * BOOT_COMPLETED: re-arm the timer and return to the child launcher.
 * Remaining seconds were persisted by TimerService, so a power cut does
 * NOT reset the interval — a child cannot escape the lock by rebooting.
 * Note: on some vendor ROMs BOOT_COMPLETED is delayed until the vendor
 * launcher settles; the AlarmManager watchdog in TimerService is the
 * second line of defence.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == "android.intent.action.QUICKBOOT_POWERON") {
            TimerService.start(context)
            context.startActivity(
                Intent(context, LauncherActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}
