package com.tvquizlock.mvp.update

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

object UpdateChecker {

    private const val LATEST_API =
        "https://api.github.com/repos/juanjuanfu184-hub/tv-quiz-lock/releases/latest"
    private const val APK_URL =
        "https://github.com/juanjuanfu184-hub/tv-quiz-lock/releases/download/%s/app-debug.apk"

    fun check(ctx: Context, manual: Boolean) {
        val prefs = ctx.getSharedPreferences("quiz", Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (!manual && now - prefs.getLong("lastUpdateCheckMs", 0) < 6 * 60 * 60 * 1000L) return
        prefs.edit().putLong("lastUpdateCheckMs", now).apply()
        val current = try {
            ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "0"
        } catch (e: Exception) { "0" }
        thread {
            try {
                val conn = URL(LATEST_API).openConnection() as HttpURLConnection
                conn.connectTimeout = 8000
                conn.readTimeout = 8000
                conn.setRequestProperty("Accept", "application/vnd.github+json")
                val body = conn.inputStream.bufferedReader().readText()
                val tag = JSONObject(body).optString("tag_name", "")
                val latest = tag.removePrefix("v")
                val activity = ctx as? android.app.Activity
                activity?.runOnUiThread {
                    if (latest.isNotEmpty() && isNewer(latest, current)) {
                        AlertDialog.Builder(ctx)
                            .setTitle("有新版本 $latest")
                            .setMessage("当前版本 $current。点更新后自动下载安装，不用 U 盘。")
                            .setPositiveButton("更新") { _, _ -> downloadAndInstall(ctx, tag) }
                            .setNegativeButton("以后再说", null)
                            .show()
                    } else if (manual) {
                        Toast.makeText(ctx, "已经是最新版本 $current", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                if (manual) {
                    (ctx as? android.app.Activity)?.runOnUiThread {
                        Toast.makeText(ctx, "检查更新失败，请确认电视已联网", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    private fun isNewer(latest: String, current: String): Boolean {
        val l = latest.split(".").map { it.toIntOrNull() ?: 0 }
        val c = current.split(".").map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(l.size, c.size)) {
            val lv = l.getOrElse(i) { 0 }
            val cv = c.getOrElse(i) { 0 }
            if (lv != cv) return lv > cv
        }
        return false
    }

    private fun downloadAndInstall(ctx: Context, tag: String) {
        Toast.makeText(ctx, "正在下载新版本…", Toast.LENGTH_SHORT).show()
        thread {
            try {
                val dir = File(ctx.cacheDir, "updates").apply { mkdirs() }
                val apk = File(dir, "update.apk")
                val conn = URL(APK_URL.format(tag)).openConnection() as HttpURLConnection
                conn.connectTimeout = 10000
                conn.readTimeout = 30000
                conn.instanceFollowRedirects = true
                conn.inputStream.use { input ->
                    apk.outputStream().use { output -> input.copyTo(output) }
                }
                val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", apk)
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                ctx.startActivity(intent)
            } catch (e: Exception) {
                (ctx as? android.app.Activity)?.runOnUiThread {
                    Toast.makeText(ctx, "下载失败，请确认电视已联网后重试", Toast.LENGTH_LONG).show()
                }
            }
        }
    }
}
