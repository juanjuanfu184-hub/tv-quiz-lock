package com.tvquizlock.mvp.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.tvquizlock.mvp.R
import com.tvquizlock.mvp.service.TimerService
import java.security.MessageDigest

/**
 * Parent settings, PIN-gated.
 *
 * Week 1 — TODO 已补齐：
 *  - PIN 门禁：首次进入默认 PIN 是 1234，输入正确后强制改成 6 位 PIN
 *    才能进设置；改完后 PIN 只存 SHA-256 摘要（不存明文）。
 *    连续输错 5 次锁定 10 分钟（与 parent-app/api-definition.md §1.2 一致）。
 *  - 设置控件全部绑定到 SharedPreferences("quiz")：city（beijing/
 *    guangzhou）、grade（1–6）、subjects（集合，至少 1 科）、
 *    intervalMinutes（5–60，默认按年级：1–3 年级 10，4–6 年级 15）、
 *    dailyLimitMinutes（30–480，默认 90）。TimerService 和
 *    QuizLockActivity 直接读这份 prefs。
 */
class ParentSettingsActivity : AppCompatActivity() {

    companion object {
        const val DEFAULT_PIN = "1234"
        val PROVINCES = listOf(
            "北京", "天津", "河北", "山西", "内蒙古", "辽宁", "吉林", "黑龙江",
            "上海", "江苏", "浙江", "安徽", "福建", "江西", "山东", "河南",
            "湖北", "湖南", "广东", "广西", "海南", "重庆", "四川", "贵州",
            "云南", "西藏", "陕西", "甘肃", "青海", "宁夏", "新疆",
            "香港", "澳门", "台湾"
        )
        fun defaultIntervalMinutes(grade: Int): Int = when (grade) {
            in 1..3 -> 10
            in 4..6 -> 15
            else -> 20
        }

        fun sha256Hex(input: String): String {
            val bytes = MessageDigest.getInstance("SHA-256")
                .digest(input.toByteArray(Charsets.UTF_8))
            return bytes.joinToString("") { "%02x".format(it) }
        }
    }

    private fun prefs() = getSharedPreferences("quiz", MODE_PRIVATE)

    private lateinit var pinGate: LinearLayout
    private lateinit var pinChange: LinearLayout
    private lateinit var settingsRoot: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_parent_settings)
        pinGate = findViewById(R.id.pin_gate)
        pinChange = findViewById(R.id.pin_change)
        settingsRoot = findViewById(R.id.settings_root)

        findViewById<Button>(R.id.btn_pin_ok).setOnClickListener { onPinSubmit() }
        findViewById<Button>(R.id.btn_pin_change_ok).setOnClickListener { onPinChangeSubmit() }
        findViewById<Button>(R.id.btn_save).setOnClickListener { onSave() }
        findViewById<Button>(R.id.btn_change_pin).setOnClickListener {
            settingsRoot.visibility = View.GONE
            pinChange.visibility = View.VISIBLE
            findViewById<TextView>(R.id.tv_pin_change_msg).text = "请输入新的 6 位 PIN"
        }
        setupGradeSpinner()
        loadSettingsIntoViews()
        if (intent.getBooleanExtra("first_setup", false)) {
            pinGate.visibility = View.GONE
            pinChange.visibility = View.GONE
            settingsRoot.visibility = View.VISIBLE
            findViewById<TextView>(R.id.tv_save_msg).text =
                "首次设置：请选择省份、城市和年级，然后点保存设置"
        }
    }

    // ---- PIN gate ----

    private fun onPinSubmit() {
        val msg = findViewById<TextView>(R.id.tv_pin_msg)
        val p = prefs()
        val lockUntil = p.getLong("pin_lock_until", 0)
        if (System.currentTimeMillis() < lockUntil) {
            val mins = ((lockUntil - System.currentTimeMillis()) / 60_000 + 1).toInt()
            msg.text = "PIN 连续错误 5 次，已锁定 $mins 分钟，请稍后再试"
            return
        }
        val input = findViewById<EditText>(R.id.pin_input).text.toString()
        val storedHash = p.getString("pin_hash", null)
        val ok = if (storedHash == null) {
            input == DEFAULT_PIN // first entry ever: default PIN
        } else {
            sha256Hex(input) == storedHash
        }
        if (!ok) {
            val fails = p.getInt("pin_fail_count", 0) + 1
            val edit = p.edit().putInt("pin_fail_count", fails)
            if (fails >= 5) {
                edit.putLong("pin_lock_until", System.currentTimeMillis() + 10 * 60 * 1000L)
                    .putInt("pin_fail_count", 0)
                msg.text = "PIN 连续错误 5 次，已锁定 10 分钟，请稍后再试"
            } else {
                msg.text = "PIN 错误，还可再试 ${5 - fails} 次"
            }
            edit.apply()
            return
        }
        p.edit().putInt("pin_fail_count", 0).apply()
        pinGate.visibility = View.GONE
        if (storedHash == null) {
            // First entry with the default PIN: force a 6-digit PIN before
            // any setting can be changed.
            pinChange.visibility = View.VISIBLE
            findViewById<TextView>(R.id.tv_pin_change_msg).text =
                "默认 PIN 是 1234，请先改成你自己的 6 位 PIN"
        } else {
            settingsRoot.visibility = View.VISIBLE
        }
    }

    private fun onPinChangeSubmit() {
        val msg = findViewById<TextView>(R.id.tv_pin_change_msg)
        val first = findViewById<EditText>(R.id.pin_new).text.toString()
        val second = findViewById<EditText>(R.id.pin_new_confirm).text.toString()
        when {
            first.length != 6 || !first.all { it.isDigit() } ->
                msg.text = "新 PIN 必须是 6 位数字"
            first != second ->
                msg.text = "两次输入不一致，请重新输入"
            first == DEFAULT_PIN ->
                msg.text = "新 PIN 不能是默认的 1234"
            else -> {
                prefs().edit()
                    .putString("pin_hash", sha256Hex(first))
                    .putBoolean("pin_changed", true)
                    .apply()
                pinChange.visibility = View.GONE
                settingsRoot.visibility = View.VISIBLE
                findViewById<TextView>(R.id.tv_save_msg).text = "PIN 已保存，请继续设置"
            }
        }
    }

    // ---- Settings binding ----

    private fun setupProvinceSpinner() {
        val spinner = findViewById<Spinner>(R.id.sp_province)
        spinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, PROVINCES)
            .apply { setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
    }

    private fun setupGradeSpinner() {
        val spinner = findViewById<Spinner>(R.id.sp_grade)
        val labels = (1..9).map { "$it 年级" }
        spinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, labels)
            .apply { setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>, v: View?, pos: Int, id: Long) {
                // Grade change re-fills the interval with the grade default;
                // the parent can still edit the interval afterwards.
                findViewById<EditText>(R.id.et_interval)
                    .setText(defaultIntervalMinutes(pos + 1).toString())
            }

            override fun onNothingSelected(parent: AdapterView<*>) {}
        }
    }

    private fun loadSettingsIntoViews() {
        val p = prefs()
        setupProvinceSpinner()
        val city = p.getString("city", "广东") ?: "广东"
        val idx = PROVINCES.indexOf(city).let { if (it < 0) PROVINCES.indexOf("广东") else it }
        findViewById<Spinner>(R.id.sp_province).setSelection(idx)
        findViewById<EditText>(R.id.et_city).setText(p.getString("city_name", "") ?: "")
        val grade = p.getInt("grade", 3).coerceIn(1, 9)
        findViewById<Spinner>(R.id.sp_grade).setSelection(grade - 1)
        val subjects = p.getStringSet("subjects", setOf("chinese", "math", "english"))
            ?: setOf("chinese", "math", "english")
        findViewById<CheckBox>(R.id.cb_chinese).isChecked = "chinese" in subjects
        findViewById<CheckBox>(R.id.cb_math).isChecked = "math" in subjects
        findViewById<CheckBox>(R.id.cb_english).isChecked = "english" in subjects
        findViewById<EditText>(R.id.et_interval).setText(
            p.getInt("intervalMinutes", defaultIntervalMinutes(grade)).toString()
        )
        findViewById<EditText>(R.id.et_daily_limit).setText(
            p.getInt("dailyLimitMinutes", 90).toString()
        )
    }

    private fun onSave() {
        val msg = findViewById<TextView>(R.id.tv_save_msg)
        val grade = findViewById<Spinner>(R.id.sp_grade).selectedItemPosition + 1
        val interval = findViewById<EditText>(R.id.et_interval).text.toString().toIntOrNull()
        val daily = findViewById<EditText>(R.id.et_daily_limit).text.toString().toIntOrNull()
        val subjects = mutableSetOf<String>()
        if (findViewById<CheckBox>(R.id.cb_chinese).isChecked) subjects += "chinese"
        if (findViewById<CheckBox>(R.id.cb_math).isChecked) subjects += "math"
        if (findViewById<CheckBox>(R.id.cb_english).isChecked) subjects += "english"
        when {
            interval == null || interval !in 5..60 -> msg.text = "间隔必须是 5–60 分钟"
            daily == null || daily !in 30..480 -> msg.text = "每天总时长必须是 30–480 分钟"
            subjects.isEmpty() -> msg.text = "至少选 1 个科目"
            else -> {
                val city = PROVINCES[findViewById<Spinner>(R.id.sp_province).selectedItemPosition]
                val cityName = findViewById<EditText>(R.id.et_city).text.toString().trim()
                prefs().edit()
                    .putString("city", city)
                    .putString("province", city)
                    .putString("city_name", cityName)
                    .putBoolean("setup_done", true)
                    .putInt("grade", grade)
                    .putStringSet("subjects", subjects)
                    .putString("subject", subjects.sorted().first()) // legacy single-subject key
                    .putInt("intervalMinutes", interval)
                    .putInt("dailyLimitMinutes", daily)
                    .apply()
                // New interval applies from the next cycle, not mid-interval.
                TimerService.restartInterval(this)
                msg.text = "已保存：$city $cityName ${grade}年级，间隔 $interval 分钟，每天 $daily 分钟"
                if (intent.getBooleanExtra("first_setup", false)) {
                    startActivity(
                        Intent(this, LauncherActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    )
                    finish()
                }
            }
        }
    }
}
