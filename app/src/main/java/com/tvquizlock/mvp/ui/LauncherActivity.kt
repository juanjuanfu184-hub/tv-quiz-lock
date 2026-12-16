package com.tvquizlock.mvp.ui

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Rational
import android.view.View
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.tvquizlock.mvp.R
import com.tvquizlock.mvp.service.TimerService
import com.tvquizlock.mvp.update.UpdateChecker

/**
 * Child desktop. This Activity owns the HOME intent-filter (see Manifest):
 * pressing HOME returns here, never to the vendor launcher.
 * Only whitelisted video entries are shown. Settings is hidden: tapping the
 * corner 5 times (or entering the parent PIN) opens ParentSettingsActivity.
 *
 * Week 1 — TODO 已补齐：占位入口换成真实包名探测。每个视频 App 给
 * 一组候选包名（不同品牌/版本包名可能不同），用
 * PackageManager.getLaunchIntentForPackage 逐个探测，第一个能
 * 启动的才显示入口；一个都探测不到就隐藏该按钮，不显示点不开
 * 的假入口。包名是“候选探测”，不是写死保证——Week 3 真机适配
 * 时按小米/TCL/海信/创维逐家核对实际包名（见 compatibility 矩阵）。
 */
class LauncherActivity : AppCompatActivity() {

    private data class VideoApp(
        val buttonId: Int,
        val label: String,
        val candidatePackages: List<String>
    )

    private val videoApps = listOf(
        VideoApp(R.id.btn_video_iqiyi, "爱奇艺", listOf("com.qiyi.video")),
        VideoApp(R.id.btn_video_tencent, "腾讯视频", listOf("com.tencent.qqlive")),
        VideoApp(R.id.btn_video_youku, "优酷", listOf("com.youku.phone", "com.youku.tv")),
        VideoApp(R.id.btn_video_bilibili, "哔哩哔哩", listOf("tv.danmaku.bili", "com.bilibili.app.tv", "tv.danmaku.bilibilihd"))
    )

    private var cornerTaps = 0
    private var lastTapMs = 0L

    private val pipHandler = Handler(Looper.getMainLooper())
    private var pipTicking = false

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val prefs = getSharedPreferences("quiz", MODE_PRIVATE)
        val deadline = prefs.getLong("deadlineWallMs", 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            prefs.getBoolean("setup_done", false) &&
            deadline > System.currentTimeMillis() &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
        ) {
            try {
                enterPictureInPictureMode(
                    PictureInPictureParams.Builder()
                        .setAspectRatio(Rational(16, 9))
                        .build()
                )
            } catch (e: Exception) {
            }
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        if (isInPictureInPictureMode) startPipTicker() else pipTicking = false
    }

    private fun startPipTicker() {
        if (pipTicking) return
        pipTicking = true
        pipHandler.post(object : Runnable {
            override fun run() {
                if (!pipTicking) return
                val deadline = getSharedPreferences("quiz", MODE_PRIVATE)
                    .getLong("deadlineWallMs", 0)
                val remainMs = deadline - System.currentTimeMillis()
                val text = findViewById<TextView>(R.id.tv_remaining)
                if (remainMs <= 0) {
                    pipTicking = false
                    text.text = "时间到，答题！"
                    startActivity(
                        Intent(this@LauncherActivity, QuizLockActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    )
                    return
                }
                val s = remainMs / 1000
                text.text = "还能看 ${s / 60} 分 ${s % 60} 秒"
                pipHandler.postDelayed(this, 1000)
            }
        })
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_launcher)
        bindVideoEntries()
        findViewById<Button>(R.id.btn_supported_tvs).setOnClickListener {
            startActivity(Intent(this, SupportedTvsActivity::class.java))
        }
        findViewById<Button>(R.id.btn_video_builtin).setOnClickListener {
            Toast.makeText(this, "内置视频 Week 2 接入，当前仅支持已安装的视频 App", Toast.LENGTH_SHORT).show()
        }
        findViewById<View>(R.id.corner_hotspot).setOnClickListener { onCornerTap() }
        findViewById<Button>(R.id.btn_start_timer).setOnClickListener {
            TimerService.restartInterval(this)
            val minutes = getSharedPreferences("quiz", MODE_PRIVATE)
                .getInt("intervalMinutes", 10)
            val pip = if (packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) "支持小窗" else "不支持小窗"
            Toast.makeText(this, "已开始计时，${minutes}分钟后弹题（${pip}）", Toast.LENGTH_LONG).show()
        }

        findViewById<Button>(R.id.btn_parent_settings).setOnClickListener {
            startActivity(Intent(this, ParentSettingsActivity::class.java))
        }
        findViewById<Button>(R.id.btn_check_update).setOnClickListener {
            UpdateChecker.check(this, manual = true)
        }
        UpdateChecker.check(this, manual = false)
    }

    private var routedFirstRun = false

    private fun routeFirstRun() {
        if (routedFirstRun) return
        val prefs = getSharedPreferences("quiz", MODE_PRIVATE)
        if (!prefs.getBoolean("setup_done", false)) {
            routedFirstRun = true
            startActivity(
                Intent(this, ParentSettingsActivity::class.java)
                    .putExtra("first_setup", true)
            )
            return
        }
        val degraded = getSharedPreferences("wizard", MODE_PRIVATE)
            .getBoolean("degraded_confirmed", false)
        if (!PermissionWizardActivity.allGranted(this) && !degraded) {
            routedFirstRun = true
            startActivity(Intent(this, PermissionWizardActivity::class.java))
            return
        }
        TimerService.start(this)
    }

    override fun onResume() {
        super.onResume()
        routedFirstRun = false
        routeFirstRun()
        if (gateExpired()) {
            startActivity(
                Intent(this, QuizLockActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            )
            return
        }
        updateRemaining()
        startGateTicker()
    }

    override fun onPause() {
        super.onPause()
        gateTicking = false
    }

    private var gateTicking = false

    private fun gateExpired(): Boolean {
        val prefs = getSharedPreferences("quiz", MODE_PRIVATE)
        if (!prefs.getBoolean("setup_done", false)) return false
        if (prefs.getBoolean("locked", false)) return true
        val deadline = prefs.getLong("deadlineWallMs", 0)
        return deadline in 1..System.currentTimeMillis()
    }

    private fun startGateTicker() {
        if (gateTicking) return
        gateTicking = true
        pipHandler.post(object : Runnable {
            override fun run() {
                if (!gateTicking) return
                if (gateExpired()) {
                    gateTicking = false
                    startActivity(
                        Intent(this@LauncherActivity, QuizLockActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    )
                    return
                }
                updateRemaining()
                pipHandler.postDelayed(this, 1000)
            }
        })
    }

    private fun openVideo(intent: Intent) {
        if (gateExpired()) {
            startActivity(
                Intent(this, QuizLockActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            )
            return
        }
        val prefs = getSharedPreferences("quiz", MODE_PRIVATE)
        if (prefs.getLong("deadlineWallMs", 0) <= System.currentTimeMillis()) {
            TimerService.restartInterval(this)
        }
        startActivity(intent)
    }

    private fun updateRemaining() {
        val deadline = getSharedPreferences("quiz", MODE_PRIVATE)
            .getLong("deadlineWallMs", 0)
        val text = findViewById<TextView>(R.id.tv_remaining)
        val remainMs = deadline - System.currentTimeMillis()
        text.text = if (remainMs > 0) {
            val sec = remainMs / 1000
            "还能看 ${sec / 60} 分 ${sec % 60} 秒，时间到先答题"
        } else {
            "正在计时"
        }
    }

    private fun bindVideoEntries() {
        val pm: PackageManager = packageManager
        val usedPackages = mutableSetOf<String>()
        val emptyButtons = mutableListOf<Button>()
        for (app in videoApps) {
            val button = findViewById<Button>(app.buttonId)
            val found = app.candidatePackages.firstNotNullOfOrNull { pkg ->
                try { pm.getLaunchIntentForPackage(pkg)?.let { pkg to it } } catch (e: Exception) { null }
            }
            if (found == null) {
                button.visibility = View.GONE
                emptyButtons.add(button)
            } else {
                usedPackages.add(found.first)
                button.visibility = View.VISIBLE
                button.setOnClickListener { openVideo(found.second) }
            }
        }
        if (emptyButtons.isEmpty()) return
        val keywords = listOf("视频", "影院", "电视", "奇异果", "芒果", "极光", "哔哩", "优酷", "爱奇艺", "腾讯", "影视", "CIBN")
        val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val candidates = try {
            pm.queryIntentActivities(query, 0)
        } catch (e: Exception) {
            emptyList()
        }.filter { ri ->
            val pkg = ri.activityInfo.packageName
            val label = ri.loadLabel(pm).toString()
            pkg != packageName && pkg !in usedPackages &&
                (keywords.any { label.contains(it) } || pkg.contains("video") || pkg.contains(".tv"))
        }.distinctBy { it.activityInfo.packageName }
        for ((button, ri) in emptyButtons.zip(candidates)) {
            val pkg = ri.activityInfo.packageName
            val launchIntent = pm.getLaunchIntentForPackage(pkg) ?: continue
            button.text = ri.loadLabel(pm).toString()
            button.visibility = View.VISIBLE
            button.setOnClickListener { openVideo(launchIntent) }
        }
    }

    private fun onCornerTap() {
        val now = System.currentTimeMillis()
        cornerTaps = if (now - lastTapMs < 2000) cornerTaps + 1 else 1
        lastTapMs = now
        if (cornerTaps >= 5) {
            cornerTaps = 0
            startActivity(Intent(this, ParentSettingsActivity::class.java))
        }
    }

    // BACK on the launcher does nothing: a child must not be able to
    // back out of the launcher into the vendor home.
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() { /* intentionally empty */ }
}
