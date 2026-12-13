package com.tvquizlock.mvp.ui

import android.os.Build
import android.os.Bundle
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.tvquizlock.mvp.R
import com.tvquizlock.mvp.data.SupportedTvData

/**
 * "Supported TVs" screen (Week 1 addition).
 * Top: this TV's auto-detection (manufacturer / model / Android version /
 * inferred A/B/C category). Below: the full A/B/C lists with one action
 * line per brand, so a parent never has to look the list up in a document.
 * Detection is a hint, not a guarantee — when it cannot tell, the screen
 * says so and points at the generic rule (Settings → About).
 */
class SupportedTvsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_supported_tvs)

        findViewById<TextView>(R.id.tv_current_info).text =
            "厂商：${Build.MANUFACTURER}　型号：${Build.MODEL}\n" +
                "Android 版本：${Build.VERSION.RELEASE}（SDK ${Build.VERSION.SDK_INT}）"

        val detection = SupportedTvData.detectCurrentTv()
        findViewById<TextView>(R.id.tv_detected).text = when (detection.category) {
            'A' -> "判断：A 类 — 可直接装\n${detection.reason}"
            'B' -> "判断：B 类 — 需ADB安装\n${detection.reason}"
            'C' -> "判断：C 类 — 须走盒子\n${detection.reason}"
            else -> "判断：无法自动确定\n${detection.reason}"
        }
        findViewById<TextView>(R.id.tv_generic_rule).text = SupportedTvData.GENERIC_RULE

        fillSection(R.id.section_a_list, 'A')
        fillSection(R.id.section_b_list, 'B')
        fillSection(R.id.section_c_list, 'C')

        findViewById<Button>(R.id.btn_back).setOnClickListener { finish() }
    }

    private fun fillSection(containerId: Int, category: Char) {
        val container = findViewById<LinearLayout>(containerId)
        for (brand in SupportedTvData.byCategory(category)) {
            val row = TextView(this).apply {
                text = "${brand.name} — ${brand.action}\n${brand.system}：${brand.note}"
                textSize = 22f
                setTextColor(0xFFFFFFFF.toInt())
                setPadding(0, 12, 0, 12)
            }
            container.addView(row, ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ))
        }
    }
}
