package com.tvquizlock.mvp.ui

import android.app.AppOpsManager
import android.content.ActivityNotFoundException
import android.graphics.Color
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.tvquizlock.mvp.R
import com.tvquizlock.mvp.service.QuizAccessibilityService

/**
 * 5-step permission wizard. Each step is RED until granted; the Next /
 * Finish button stays disabled until 5/5. Re-checked in onResume() after
 * returning from system Settings.
 *
 * 1. SYSTEM_ALERT_WINDOW (overlay)   2. PACKAGE_USAGE_STATS (foreground monitor)
 * 3. Accessibility service           4. Ignore battery optimisations (background)
 * 5. Boot / autostart (explained; enforced by BOOT_COMPLETED + foreground service)
 *
 * Known problem (Xiaomi / Hisense): the vendor power manager can revoke
 * (1) and (4) after an update or a "clean". Mitigation is NOT code here —
 * it is the parent phone: TimerService reports a missing permission to the
 * parent via GET /api/v1/status and the wizard re-appears. See README §3.
 */
class PermissionWizardActivity : AppCompatActivity() {

    companion object {
        fun allGranted(ctx: Context): Boolean =
            hasOverlay(ctx) && hasUsageStats(ctx) && hasAccessibility(ctx) &&
                hasBatteryExemption(ctx) && hasBootExplained(ctx)

        fun hasOverlay(ctx: Context): Boolean =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) Settings.canDrawOverlays(ctx) else true

        fun hasUsageStats(ctx: Context): Boolean {
            val appOps = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
            val mode = appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                android.os.Process.myUid(), ctx.packageName
            )
            return mode == AppOpsManager.MODE_ALLOWED
        }

        fun hasAccessibility(ctx: Context): Boolean {
            val am = ctx.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
            return am.getEnabledAccessibilityServiceList(
                android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_GENERIC
            ).any { it.resolveInfo.serviceInfo.name == QuizAccessibilityService::class.java.name }
        }

        fun hasBatteryExemption(ctx: Context): Boolean {
            val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
            return pm.isIgnoringBatteryOptimizations(ctx.packageName)
        }

        // No system API can prove "autostart" on vendor ROMs; this step is
        // a guided checklist (vendor autostart page + BOOT_COMPLETED) that
        // the parent confirms manually. Honest by design — see README §3.
        fun hasBootExplained(ctx: Context): Boolean =
            ctx.getSharedPreferences("wizard", Context.MODE_PRIVATE)
                .getBoolean("boot_step_confirmed", false)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_permission_wizard)
        // Buttons in the layout call these intents; each returns here and
        // onResume() re-checks and re-renders red/green per item.
        findViewById<android.view.View>(R.id.btn_overlay).setOnClickListener {
            openSettings(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")), "这台电视没有悬浮窗设置页，请在电视设置的应用权限里找电视答题锁")
        }
        findViewById<android.view.View>(R.id.btn_usage).setOnClickListener {
            openSettings(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS), "这台电视没有使用情况访问设置页，请在电视设置里找应用权限")
        }
        findViewById<android.view.View>(R.id.btn_accessibility).setOnClickListener {
            openSettings(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS), "这台电视没有无障碍设置页，请在电视设置里找无障碍")
        }
        findViewById<android.view.View>(R.id.btn_battery).setOnClickListener {
            openSettings(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")), "这台电视没有电池优化设置页，可跳过这一项")
        }
        findViewById<android.view.View>(R.id.btn_boot_confirm).setOnClickListener {
            getSharedPreferences("wizard", Context.MODE_PRIVATE).edit()
                .putBoolean("boot_step_confirmed", true).apply()
            render()
        }
        findViewById<android.view.View>(R.id.btn_finish).setOnClickListener {
            if (allGranted(this)) finish() // returns to LauncherActivity
        }
        findViewById<android.view.View>(R.id.btn_skip_degraded).setOnClickListener {
            getSharedPreferences("wizard", Context.MODE_PRIVATE).edit()
                .putBoolean("degraded_confirmed", true).apply()
            finish()
        }
        findViewById<android.view.View>(R.id.btn_supported_tvs).setOnClickListener {
            startActivity(Intent(this, SupportedTvsActivity::class.java))
        }
    }

    private fun openSettings(intent: Intent, fallbackMsg: String) {
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            try {
                startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
                )
                Toast.makeText(this, fallbackMsg, Toast.LENGTH_LONG).show()
            } catch (e2: ActivityNotFoundException) {
                Toast.makeText(this, fallbackMsg, Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onResume() { super.onResume(); render() }

    private fun render() {
        // Layout rows R.id.row_overlay etc. are tinted red/green here.
        // Finish is enabled only at 5/5 — enforced in code, not just UI.
        fun tint(id: Int, granted: Boolean) {
            findViewById<TextView>(id).setTextColor(if (granted) Color.parseColor("#69F0AE") else Color.parseColor("#FF5252"))
        }
        tint(R.id.row_overlay, hasOverlay(this))
        tint(R.id.row_usage, hasUsageStats(this))
        tint(R.id.row_accessibility, hasAccessibility(this))
        tint(R.id.row_battery, hasBatteryExemption(this))
        tint(R.id.row_boot, hasBootExplained(this))
        findViewById<android.view.View>(R.id.btn_finish).isEnabled = allGranted(this)
    }
}
