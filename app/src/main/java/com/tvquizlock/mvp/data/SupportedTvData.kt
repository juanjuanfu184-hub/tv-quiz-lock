package com.tvquizlock.mvp.data

import android.os.Build

/**
 * Supported-TV list (Week 1 addition) — the single in-app source of truth
 * for "which TVs can install the software version".
 *
 * Same 23 brands as compatibility/brand-selector-data.json and
 * SUPPORTED_TVS.md (package root). If a brand changes category, update
 * all three together — the checklist §7 requires it.
 *
 * Categories:
 *  A (14) — 可直接装：Android TV / Google TV, U 盘装 APK 即可。
 *  B (4)  — 需ADB安装：底层兼容 Android 但有限制，需电脑 ADB 安装，
 *            部分机型禁第三方桌面、权限易被回收。
 *  C (5)  — 须走盒子：系统根本不是 Android（Tizen / webOS /
 *            HarmonyOS NEXT / 厂商自有系统），APK 装不上，只能外接安卓盒子。
 *
 * Generic rule (shown in-app, in SUPPORTED_TVS.md and on the parent page):
 * 设置 → 关于 → 系统版本：看到 Android 版本号就是 A/B 类；
 * 看到 Tizen、webOS、HarmonyOS NEXT 就是 C 类，须走盒子。
 * Brand alone is NOT enough — Hisense / Sharp / Panasonic / Philips /
 * Huawei mix Android and non-Android models under one brand.
 */
data class SupportedTvBrand(
    val name: String,
    val category: Char, // 'A' | 'B' | 'C'
    val system: String,
    val action: String, // 可直接装 / 需ADB安装 / 须走盒子
    val note: String
)

object SupportedTvData {

    val GENERIC_RULE =
        "通用判断：打开电视「设置 → 关于 → 系统版本」，看到 Android 版本号就是 A/B 类；" +
            "看到 Tizen、webOS、HarmonyOS NEXT 就是 C 类，须走盒子。只看品牌不够——" +
            "海信、夏普、松下、飞利浦、华为同一品牌里安卓和非安卓机型混着卖，以系统版本为准。"

    val BRANDS: List<SupportedTvBrand> = listOf(
        // ---- A 类：可直接装（14）----
        SupportedTvBrand("小米电视", 'A', "Android TV / MIUI TV", "可直接装", "U 盘直装；后台回收较激进，需做保活设置。"),
        SupportedTvBrand("TCL电视", 'A', "Android TV / Google TV", "可直接装", "U 盘直装。"),
        SupportedTvBrand("海信电视", 'A', "Android（VIDAA 安卓机型）", "可直接装", "仅限安卓机型，纯 VIDAA 机型装不了；后台回收较激进。"),
        SupportedTvBrand("创维电视", 'A', "Android / 酷开系统", "可直接装", "U 盘直装；系统版本碎片化大。"),
        SupportedTvBrand("索尼电视", 'A', "Google TV / Android TV", "可直接装", "U 盘直装；最接近原生 Android；消费级 Google TV 不支持 Device Owner。"),
        SupportedTvBrand("夏普电视", 'A', "Android TV（安卓机型）", "可直接装", "仅限安卓机型，非安卓机型装不了。"),
        SupportedTvBrand("康佳电视", 'A', "Android", "可直接装", "U 盘直装；低端机型内存小。"),
        SupportedTvBrand("长虹电视", 'A', "Android", "可直接装", "U 盘直装；老机型 Android 版本低。"),
        SupportedTvBrand("酷开电视", 'A', "Android / 酷开系统", "可直接装", "U 盘直装；与创维同源但菜单细节可能不同。"),
        SupportedTvBrand("雷鸟电视", 'A', "Android TV / Google TV", "可直接装", "U 盘直装；TCL 旗下，与 TCL 系统同源。"),
        SupportedTvBrand("华为智慧屏（安卓底层老机型）", 'A', "Android 底层（HarmonyOS 1-3 时期）", "可直接装", "仅限安卓底层老机型；鸿蒙 4 归 B 类、NEXT 归 C 类。"),
        SupportedTvBrand("小米盒子", 'A', "Android TV", "可直接装", "U 盘直装到盒子；只管盒子信号源，需配合电视信号源锁。"),
        SupportedTvBrand("天猫魔盒", 'A', "Android / 阿里云 OS", "可直接装", "U 盘直装到盒子；YunOS 底子行为有差异。"),
        SupportedTvBrand("当贝盒子", 'A', "Android / 当贝 OS", "可直接装", "U 盘直装到盒子；对第三方应用相对友好。"),
        // ---- B 类：需ADB安装（4）----
        SupportedTvBrand("华为智慧屏（鸿蒙4）", 'B', "HarmonyOS 4", "需ADB安装", "需开 ADB 调试后电脑 ADB 安装；部分机型禁第三方桌面，换不了则降级悬浮窗版。"),
        SupportedTvBrand("荣耀智慧屏（鸿蒙4）", 'B', "HarmonyOS 4", "需ADB安装", "需开 ADB 调试后电脑 ADB 安装；部分机型禁第三方桌面。"),
        SupportedTvBrand("OPPO电视", 'B', "Android / ColorOS TV", "需ADB安装", "先试 U 盘直装，不行走 ADB 安装；默认桌面可能换不了。"),
        SupportedTvBrand("华为智慧屏新机型（鸿蒙4）", 'B', "HarmonyOS 4", "需ADB安装", "与鸿蒙 4 泛指同平台，但新机型限制可能更严，优先验证 ADB 是否被屏蔽。"),
        // ---- C 类：须走盒子（5）----
        SupportedTvBrand("三星电视", 'C', "Tizen", "须走盒子", "Tizen 不是安卓，APK 装不上，只能外接安卓盒子。"),
        SupportedTvBrand("LG电视", 'C', "webOS", "须走盒子", "webOS 不是安卓，APK 装不上，只能外接安卓盒子。"),
        SupportedTvBrand("华为纯血鸿蒙NEXT", 'C', "HarmonyOS NEXT", "须走盒子", "NEXT 不再兼容安卓应用，APK 装不上，只能外接安卓盒子。"),
        SupportedTvBrand("松下电视（非安卓机型）", 'C', "松下自有系统", "须走盒子", "非安卓机型装不上，只能外接安卓盒子。"),
        SupportedTvBrand("飞利浦电视（非安卓机型）", 'C', "飞利浦自有系统", "须走盒子", "非安卓机型装不上，只能外接安卓盒子。")
    )

    fun byCategory(category: Char): List<SupportedTvBrand> =
        BRANDS.filter { it.category == category }

    data class Detection(
        val category: Char?, // null = 无法自动确定
        val matchedBrand: String?,
        val reason: String
    )

    /**
     * Auto-detect this TV's category from Build fields.
     * Honest by design: detection is a best-effort hint, never a guarantee.
     * - Samsung / LG are always C (Tizen / webOS have no Android at all).
     * - HarmonyOS NEXT in the build display string is always C; HarmonyOS 4 is B.
     * - Known Android manufacturers map to A.
     * - Anything else returns null with the generic rule — the parent checks
     *   Settings → About by hand instead of being told a wrong answer.
     */
    fun detectCurrentTv(): Detection {
        val manufacturer = Build.MANUFACTURER.lowercase()
        val brand = Build.BRAND.lowercase()
        val model = Build.MODEL.lowercase()
        val display = Build.DISPLAY.lowercase()
        val fingerprint = (manufacturer + " " + brand + " " + model + " " + display)
        return when {
            "samsung" in fingerprint ->
                Detection('C', "三星电视", "检测到三星厂商：Tizen 系统，不是安卓，须走盒子。")
            "lge" in fingerprint || (manufacturer == "lg") ->
                Detection('C', "LG电视", "检测到 LG 厂商：webOS 系统，不是安卓，须走盒子。")
            "next" in display || "harmonyos next" in fingerprint ->
                Detection('C', "华为纯血鸿蒙NEXT", "检测到 HarmonyOS NEXT：不再兼容安卓应用，须走盒子。")
            "harmonyos" in fingerprint || "harmony" in display ->
                Detection('B', "华为/荣耀智慧屏（鸿蒙4）", "检测到鸿蒙系统：需 ADB 安装，且部分机型禁第三方桌面；请按「设置 → 关于」核对是鸿蒙 4 还是 NEXT，NEXT 属于 C 类。")
            "xiaomi" in fingerprint || "mi" == manufacturer ->
                Detection('A', "小米电视/盒子", "检测到小米设备：Android 系统，可直接装。")
            "tcl" in fingerprint || "ffalcon" in fingerprint ->
                Detection('A', "TCL电视/雷鸟电视", "检测到 TCL/雷鸟设备：Android 系统，可直接装。")
            "hisense" in fingerprint ->
                Detection('A', "海信电视", "检测到海信设备：安卓机型可直接装；如果是纯 VIDAA 机型则属于 C 类，请按「设置 → 关于」核对。")
            "skyworth" in fingerprint || "coocaa" in fingerprint ->
                Detection('A', "创维/酷开电视", "检测到创维/酷开设备：Android 系统，可直接装。")
            "sony" in fingerprint ->
                Detection('A', "索尼电视", "检测到索尼设备：Google TV / Android TV，可直接装。")
            "sharp" in fingerprint ->
                Detection('A', "夏普电视", "检测到夏普设备：安卓机型可直接装；非安卓机型属于 C 类，请核对系统版本。")
            "konka" in fingerprint ->
                Detection('A', "康佳电视", "检测到康佳设备：Android 系统，可直接装。")
            "changhong" in fingerprint ->
                Detection('A', "长虹电视", "检测到长虹设备：Android 系统，可直接装。")
            "huawei" in fingerprint || "honor" in fingerprint ->
                Detection(null, null, "检测到华为/荣耀设备，但无法从系统信息确定是安卓老机型（A）、鸿蒙 4（B）还是 NEXT（C），请按通用判断核对「设置 → 关于 → 系统版本」。")
            "oppo" in fingerprint ->
                Detection('B', "OPPO电视", "检测到 OPPO 设备：需 ADB 安装，默认桌面可能换不了。")
            else ->
                Detection(null, null, "无法自动识别这台电视的品牌/系统，请按通用判断核对「设置 → 关于 → 系统版本」。")
        }
    }
}
