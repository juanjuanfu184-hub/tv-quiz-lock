package com.tvquizlock.mvp.service

import android.content.Context
import android.os.Build
import com.tvquizlock.mvp.monitor.ForegroundAppMonitor
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/**
 * Minimal LAN pairing server (Week 1 — new file).
 *
 * Scope is deliberately minimal: only the two endpoints the parent phone
 * needs to prove binding works — POST /api/v1/pair and GET /api/v1/status.
 * textbook / rules / lock / unlock come in Week 2 (see api-definition.md).
 *
 * Contract (parent-app/api-definition.md):
 *  - Base URL http://<TV-IP>:8080, JSON envelope {ok, data} / {ok:false, error:{code,message}}
 *  - Pairing code: 6 digits, one-time, 5-minute expiry. Token: 24 h, bound
 *    to deviceId; wrong/expired token -> 401 UNAUTHORIZED.
 *  - Errors: 422 INVALID_CODE, 409 ALREADY_PAIRED, 401 UNAUTHORIZED,
 *    404 NOT_FOUND, 500 INTERNAL_ERROR.
 *
 * Implementation: raw java.net.ServerSocket + per-connection threads,
 * stdlib only (no third-party network library, per app/build.gradle.kts).
 * com.sun.net.httpserver is NOT available on Android — do not use it.
 * Only LAN: the TV has no public IP in a home network and the server
 * does no port forwarding and no cloud relay; a phone off the LAN
 * cannot reach it, by design.
 *
 * Started from TimerService.onCreate (foreground service keeps the
 * process alive); stopped in TimerService.onDestroy.
 */
object PairingServer {

    const val PORT = 8080
    private const val TOKEN_TTL_SECONDS = 86_400L // 24 h
    private const val CODE_TTL_MS = 5 * 60 * 1000L // 5 min

    private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null
    private val running = AtomicBoolean(false)

    fun start(ctx: Context) {
        if (running.get()) return
        val appCtx = ctx.applicationContext
        try {
            serverSocket = ServerSocket(PORT)
        } catch (e: Exception) {
            // Port in use (another instance / vendor service): pairing is
            // unavailable, but the timer lock must still work — never crash.
            return
        }
        running.set(true)
        ensurePairingCode(appCtx)
        acceptThread = thread(name = "pairing-server", isDaemon = true) {
            while (running.get()) {
                try {
                    val socket = serverSocket?.accept() ?: break
                    thread(name = "pairing-conn", isDaemon = true) {
                        try { handle(appCtx, socket) } catch (e: Exception) {
                            try { socket.close() } catch (_: Exception) { }
                        }
                    }
                } catch (e: Exception) {
                    break // socket closed by stop()
                }
            }
        }
    }

    fun stop() {
        running.set(false)
        try { serverSocket?.close() } catch (_: Exception) { }
        serverSocket = null
        acceptThread?.interrupt()
        acceptThread = null
    }

    /** Current (unexpired) pairing code; generates a fresh one if needed. Shown on the TV binding page. */
    fun currentPairingCode(ctx: Context): String {
        ensurePairingCode(ctx.applicationContext)
        return prefs(ctx).getString("pairing_code", "") ?: ""
    }

    fun refreshPairingCode(ctx: Context): String {
        val code = "%06d".format((0..999_999).random())
        prefs(ctx).edit()
            .putString("pairing_code", code)
            .putLong("pairing_code_exp", System.currentTimeMillis() + CODE_TTL_MS)
            .putBoolean("pairing_code_used", false)
            .apply()
        return code
    }

    private fun ensurePairingCode(ctx: Context) {
        val p = prefs(ctx)
        val exp = p.getLong("pairing_code_exp", 0)
        val used = p.getBoolean("pairing_code_used", false)
        if (p.getString("pairing_code", "").isNullOrEmpty() || used ||
            System.currentTimeMillis() > exp) {
            refreshPairingCode(ctx)
        }
    }

    private fun prefs(ctx: Context) =
        ctx.getSharedPreferences("pairing", Context.MODE_PRIVATE)

    private fun tvDeviceId(ctx: Context): String {
        val p = prefs(ctx)
        var id = p.getString("tv_device_id", null)
        if (id.isNullOrEmpty()) {
            id = "TV-" + UUID.randomUUID().toString().take(8)
            p.edit().putString("tv_device_id", id).apply()
        }
        return id
    }

    private fun tvBrand(): String =
        "${Build.MANUFACTURER} ${Build.MODEL}".trim()

    private fun tvIp(): String {
        try {
            val ifs = NetworkInterface.getNetworkInterfaces()
            while (ifs.hasMoreElements()) {
                val addrs = ifs.nextElement().inetAddresses
                while (addrs.hasMoreElements()) {
                    val a = addrs.nextElement()
                    if (a is Inet4Address && !a.isLoopbackAddress && a.isSiteLocalAddress) {
                        return a.hostAddress ?: ""
                    }
                }
            }
        } catch (_: Exception) { }
        return ""
    }

    // ---- HTTP plumbing (minimal, HTTP/1.1, Connection: close) ----

    private fun handle(ctx: Context, socket: Socket) {
        socket.use { s ->
            val reader = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.UTF_8))
            val requestLine = reader.readLine() ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) { writeJson(s, 400, err("INVALID_PARAM", "请求格式错误")); return }
            val method = parts[0]
            val path = parts[1].substringBefore("?")
            var contentLength = 0
            var auth: String? = null
            var line: String?
            while (reader.readLine().also { line = it } != null && line!!.isNotEmpty()) {
                val header = line!!
                when {
                    header.startsWith("Content-Length:", ignoreCase = true) ->
                        contentLength = header.substringAfter(":").trim().toIntOrNull() ?: 0
                    header.startsWith("Authorization:", ignoreCase = true) ->
                        auth = header.substringAfter(":").trim()
                }
            }
            val bodyChars = CharArray(contentLength)
            if (contentLength > 0) {
                var read = 0
                while (read < contentLength) {
                    val n = reader.read(bodyChars, read, contentLength - read)
                    if (n <= 0) break
                    read += n
                }
            }
            val body = String(bodyChars, 0, contentLength.coerceAtLeast(0))
            val (status, json) = route(ctx, method, path, body, auth)
            writeJson(s, status, json)
        }
    }

    private fun route(
        ctx: Context, method: String, path: String, body: String, auth: String?
    ): Pair<Int, String> {
        return try {
            when {
                method == "POST" && path == "/api/v1/pair" -> pair(ctx, body)
                method == "GET" && path == "/api/v1/status" -> status(ctx, auth)
                else -> 404 to err("NOT_FOUND", "路径不存在，请确认电视版本")
            }
        } catch (e: Exception) {
            500 to err("INTERNAL_ERROR", "电视端出错，请重启电视 App 再试")
        }
    }

    private fun pair(ctx: Context, body: String): Pair<Int, String> {
        val p = prefs(ctx)
        val code = jsonString(body, "code") ?: ""
        val deviceId = jsonString(body, "deviceId") ?: ""
        if (code.length != 6 || !code.all { it.isDigit() } || deviceId.isEmpty()) {
            return 422 to err("INVALID_CODE", "绑定码错误或已过期，请在电视上刷新后重新扫码")
        }
        val pairedDevice = p.getString("paired_device_id", null)
        if (!pairedDevice.isNullOrEmpty() && pairedDevice != deviceId) {
            return 409 to err("ALREADY_PAIRED", "该电视已被其他家长手机绑定，请先解绑")
        }
        val storedCode = p.getString("pairing_code", "")
        val exp = p.getLong("pairing_code_exp", 0)
        val used = p.getBoolean("pairing_code_used", false)
        if (used || code != storedCode || System.currentTimeMillis() > exp) {
            return 422 to err("INVALID_CODE", "绑定码错误或已过期，请在电视上刷新后重新扫码")
        }
        p.edit().putBoolean("pairing_code_used", true).apply()
        val token = "tqv_" + UUID.randomUUID().toString().replace("-", "")
        val expiresAt = System.currentTimeMillis() / 1000 + TOKEN_TTL_SECONDS
        p.edit()
            .putString("token", token)
            .putString("token_device_id", deviceId)
            .putLong("token_exp", expiresAt)
            .putString("paired_device_id", deviceId)
            .apply()
        val data = """{"token":${q(token)},"expiresIn":$TOKEN_TTL_SECONDS,"expiresAt":$expiresAt,"tvDeviceId":${q(tvDeviceId(ctx))},"tvIp":${q(tvIp())},"tvBrand":${q(tvBrand())}}"""
        return 200 to """{"ok":true,"data":$data}"""
    }

    private fun status(ctx: Context, auth: String?): Pair<Int, String> {
        val p = prefs(ctx)
        val token = auth?.removePrefix("Bearer ")?.trim()
        val stored = p.getString("token", null)
        val exp = p.getLong("token_exp", 0)
        if (token.isNullOrEmpty() || token != stored ||
            System.currentTimeMillis() / 1000 > exp) {
            return 401 to err("UNAUTHORIZED", "未绑定或 token 已过期，请重新扫码绑定")
        }
        val q = ctx.getSharedPreferences("quiz", Context.MODE_PRIVATE)
        val today = todayKey()
        val watchedMin = (q.getLong("watchedSeconds_$today", 0) / 60).toInt()
        val dailyLimit = q.getInt("dailyLimitMinutes", 90)
        val answered = q.getInt("answered_$today", 0)
        val correct = q.getInt("correct_$today", 0)
        val interval = q.getInt("intervalMinutes", 15)
        val remainingSec = q.getLong("remainingSeconds", interval * 60L)
        val locked = q.getBoolean("locked", false)
        val fgPkg = try { ForegroundAppMonitor.currentForegroundPackage(ctx) } catch (_: Exception) { null }
        val fgName = when (fgPkg) {
            "com.qiyi.video" -> "爱奇艺"
            "com.tencent.qqlive" -> "腾讯视频"
            "com.youku.phone", "com.youku.tv" -> "优酷"
            "tv.danmaku.bili" -> "哔哩哔哩"
            "com.tvquizlock.mvp" -> "答题锁"
            null -> ""
            else -> fgPkg
        }
        val rate = if (answered == 0) "null" else "%.2f".format(correct.toDouble() / answered)
        val data = """{"online":true,"locked":$locked,"foregroundApp":${q(fgName)},"todayWatchedMinutes":$watchedMin,"todayRemainingMinutes":${(dailyLimit - watchedMin).coerceAtLeast(0)},"dailyLimitMinutes":$dailyLimit,"todayCorrectRate":$rate,"todayAnswered":$answered,"todayCorrect":$correct,"intervalMinutes":$interval,"nextQuizInMinutes":${if (locked) 0 else (remainingSec / 60).toInt()},"tvIp":${q(tvIp())},"tvBrand":${q(tvBrand())}}"""
        return 200 to """{"ok":true,"data":$data}"""
    }

    // ---- tiny JSON helpers (no library in v0.1) ----

    private fun q(s: String): String =
        "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

    private fun err(code: String, message: String): String =
        """{"ok":false,"error":{"code":${q(code)},"message":${q(message)}}}"""

    private fun jsonString(body: String, key: String): String? {
        val m = Regex("\"$key\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").find(body) ?: return null
        return m.groupValues[1].replace("\\\"", "\"").replace("\\\\", "\\")
    }

    private fun todayKey(): String {
        val cal = java.util.Calendar.getInstance()
        return "%04d-%02d-%02d".format(
            cal.get(java.util.Calendar.YEAR),
            cal.get(java.util.Calendar.MONTH) + 1,
            cal.get(java.util.Calendar.DAY_OF_MONTH)
        )
    }

    private fun writeJson(socket: Socket, status: Int, json: String) {
        val bytes = json.toByteArray(Charsets.UTF_8)
        val out: OutputStream = socket.getOutputStream()
        val head = "HTTP/1.1 $status OK\r\nContent-Type: application/json; charset=utf-8\r\n" +
            "Content-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
        out.write(head.toByteArray(Charsets.UTF_8))
        out.write(bytes)
        out.flush()
    }
}
