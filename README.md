# 电视答题锁 — Android TV App（软件版 MVP v0.1）

> **状态：未编译、未在真机验证、无 APK。**
> 本目录是可交付的工程骨架，不是已上线的应用。任何“已编译成功 / 已在小米电视上跑通”的说法都是假的，直到 Week 3 真机构建通过。

## 1. 工程结构

| 模块 | 文件 | 作用 |
|---|---|---|
| Launcher（抢 HOME） | `ui/LauncherActivity.kt` | 儿童桌面，HOME 回到本页，设置入口隐藏（角落连点 5 次 + PIN） |
| 权限向导 | `ui/PermissionWizardActivity.kt` | 5 项逐项引导，缺一项标红、不让进下一步 |
| 支持的电视 | `data/SupportedTvData.kt`、`ui/SupportedTvsActivity.kt` | 23 品牌 A/B/C 清单 + 当前电视自动检测；入口在 Launcher 桌面和权限向导各一个 |
| 锁屏答题 | `ui/QuizLockActivity.kt` | 全屏锁屏，遥控器方向键 + 确认键答题，答错换同知识点题、连错 2 次降难度 |
| 家长设置 | `ui/ParentSettingsActivity.kt` | PIN 门禁，设间隔 / 城市年级 / 总时长（Week 1 已绑定控件） |
| 计时 | `service/TimerService.kt` | 前台服务倒计时，到 0 锁屏；每 60 秒持久化剩余时间；AlarmManager 看门狗 |
| 悬浮窗锁 | `service/OverlayLockService.kt` | `TYPE_APPLICATION_OVERLAY` 全屏盖住第三方视频 App + 静音 + 音频焦点 |
| 无障碍 | `service/QuizAccessibilityService.kt` | 锁屏时拦截 BACK，向视频 App 发 `KEYCODE_MEDIA_PAUSE` |
| 前台监控 | `monitor/ForegroundAppMonitor.kt` | UsageStats 每 500ms 查前台包名，锁屏被切走就拉回 |
| 开机自启 | `receiver/BootReceiver.kt` | BOOT_COMPLETED 后恢复计时，断电重启不重置间隔 |
| 题库 | `data/QuizRepository.kt`、`data/Question.kt` | 读 `assets/question-bank/<city>/grade<grade>/<subject>.json`，缺文件返回空列表不崩溃 |

构建配置：AGP 8.5.2、Kotlin 2.0.0、compileSdk 34、minSdk 28、targetSdk 34；无第三方网络库（局域网配对用标准库，PairingServer 已写 pair/status，textbook/rules/lock/unlock 待 Week 2）。

## 2. 编译步骤

```bash
# 1. Android Studio Hedgehog 或更新版，JDK 17
# 2. 打开 android-tv-app/ 目录（不要只打开 app/）
# 3. 把题库拷进 assets：cp -r ../question-bank app/src/main/assets/question-bank
# 4. 构建
./gradlew assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk
# 5. U 盘安装：把 APK 拷进 U 盘，插电视 → 文件管理器 → 安装
#    或 adb：adb connect <电视IP>:5555 && adb install -r app-debug.apk
```

## 3. 已知问题 — 小米 / 海信权限会被回收（必须如实告诉家长）

| 现象 | 原因 | 应对（已在代码/流程里） |
|---|---|---|
| 悬浮窗权限过几天没了 | 厂商省电策略回收 `SYSTEM_ALERT_WINDOW` | 每次启动复检；缺失时重进权限向导；家长端 `GET /api/v1/status` 报警 |
| 后台计时服务被杀 | 厂商杀后台 + 电池优化 | 前台服务 + 常驻通知 + 白名单引导 + AlarmManager 看门狗 + 剩余时间持久化恢复 |
| 开机不自启 | 部分机型 BOOT_COMPLETED 延迟 / 需在厂商管家开自启 | 向导第 5 步是人工确认清单；重启后家长端自检 |
| 默认桌面被换回原桌面 | 厂商固件重启后恢复自家 Launcher | Week 3 真机适配时按品牌登记；降级方案是悬浮窗版（锁屏仍弹，但 HOME 可逃回原桌面，需如实标注） |
| HDMI 外接机顶盒 / 有线电视 | 软件管不到 HDMI 信号源 | **软件版无解**，C 类电视 / 有 HDMI 需求的家庭必须走盒子版；不要向家长承诺能锁 HDMI |

## 4. 待做（Week 2，代码里已无 TODO）

- Week 1 已补完：TimerService CountDownTimer 循环（每 60 秒持久化剩余时间）、QuizLockActivity 选项绑定与判题（2x2 网格 D-pad、答错换同知识点题、连错 2 次降难度）、ParentSettingsActivity PIN 门禁（默认 1234、首次强制改 6 位 PIN、SHA-256 存摘要、连错 5 次锁 10 分钟）与控件绑定、ForegroundAppMonitor 500ms 协程循环、PairingServer（pair / status）。
- Week 2 待做：PairingServer 补 textbook / rules / lock / unlock 四个接口（契约见 `parent-app/api-definition.md`）；Leanback 美化；默认间隔口径统一（代码用 1–3 年级 10 分钟 / 4–6 年级 15 分钟，api-definition §2.3 写的是 1–2 年级 10 / 3–4 年级 15 / 5–6 年级 20，以家长端 rules 下发为准时统一改）。

## 5. 编译受阻记录（Week 1 实测，非代码问题）

**结论：本机编不出 APK，不是因为代码错，而是沙箱禁了 Java 的直接 TCP 连接。**

- 环境已就绪：OpenJDK 17.0.21.1、Android SDK（platform android-34 ext12、build-tools 34.0.0、platform-tools）、Gradle 8.7 可执行文件（`~/tools/gradle-8.7/bin/gradle`，`gradle --version` 正常）。`gradlew` 未生成——`gradle wrapper` 任务本身也要起守护进程，同样被拦截。
- 报错：`./gradlew assembleDebug` → `Could not receive a message from the daemon`，
  `Caused by: java.lang.IllegalArgumentException: Unexpected type tag 109 found`。
- 根因实测：Gradle 守护进程用环回 TCP（127.0.0.1）与客户端通信；本机沙箱拦截 Java 的直接 TCP，
  连接返回策略提示（首字节 'm'，即 type tag 109）。Python 环回 TCP 正常，Java 环回被拦截——
  是沙箱策略，不是代码、不是 SDK、不是内存（`./gradlew` 以外 `gradle --version` 正常）。
- 中间还排掉两个环境坑（已解决）：① 虚拟机中途重启，`/usr/lib/jvm` 与 apt 列表被清空，
  JDK 重装过一次，`~/Android`、`~/tools`、`~/workspace` 未丢；② `/tmp` 曾满 100% 导致守护进程
  起不来，已清理；③ sdkmanager 的 Java 网络过不了代理隧道，SDK 包改走 curl 直下并校验 sha1。
- 下一步三选一：(a) 在 Muse 设置 → Permissions → Direct network protocols 把 other_tcp 从
  Deny 改为 Ask，先 `gradle wrapper --gradle-version 8.7` 生成 gradlew，再跑 `./gradlew assembleDebug`（最快）；(b) 在开发机/CI 上编译；
  (c) 不用 Gradle，改走 aapt2 + d8 手工链路（更脆弱，待定）。
- 安全备注：排障中一次把代理凭证经 `JAVA_TOOL_OPTIONS` 传给 JVM 时，JVM 把它回显到了工具输出里
  （值未写入任何文件，后续命令已改走不回显的方式，不再复述该值）。
- 2026-12-09 21:14 用户选了方案 (a) 后重跑一次（只跑一次，未循环重试）：
  `gradle wrapper --gradle-version 8.7` 与 `gradle assembleDebug --info --no-daemon` 均失败，
  同一报错 `Could not receive a message from the daemon`。--no-daemon 仍会 fork 一次性守护进程
  （实测 pid 12532，监听 127.0.0.1:44235），客户端依然收不到守护进程的消息，说明 other_tcp
  仍未放开：本次运行未弹出审批卡，待处理审批列表为空，设置里的 other_tcp 仍为 Deny。
  结论不变：没有 APK。下一步仍是 (a) 用户在 Muse 设置里把 other_tcp 从 Deny 改为 Ask 后再跑一次，
  或 (b) 换开发机/CI 编译。
- 2026-12-09 22:10 用户截图确认设置里“其他 TCP 连接”开关已打开（蓝色，Ask）后重跑一次（只跑一次，未循环重试）：
  环境复核正常（OpenJDK 17.0.21.1、Gradle 8.7、SDK android-34），`gradle wrapper --gradle-version 8.7`
  仍失败，报错变为 `A new daemon was started but could not be connected to: pid=DaemonInfo{pid=21233,
  address=[... port:38733, addresses:[/127.0.0.1]], state=Busy, ...}`，`gradlew` 未生成，
  `./gradlew assembleDebug` 因无 gradlew 未能执行（exit 127）。本次 exec 返回
  `userConfirmationRequired:true, userConfirmationStatus:approved`，但重跑后查待处理审批列表为空，
  生效权限中只有一条 session 级 transient_network_grant（label "**"），未能确认它就是本次守护进程
  连接的放行。结论：开关已开为 Ask 仍未打通 Gradle 守护进程环回连接，仍无 APK。下一步：(a) 再跑一次
  并留意每次连接是否都弹出审批、是否被用户逐个放行，或把 other_tcp 改为常开后再试；(b) 换开发机/CI 编译；
  (c) 改走 aapt2 + d8 手工链路（更脆弱，待定）。
- 2026-12-09 22:34 用户确认执行 a 方案（开关保持开着，审批卡点“总是允许”）后重跑一次（只跑一次，未循环重试）：
  环境复核先发现 Java 又没了——/usr/lib/jvm 不存在（虚拟机再次重启清空），改走 apt 直接安装（跳过 update，
  包已在 /var/cache/apt/archives 缓存里），OpenJDK 17.0.21.1 恢复；curl 直下 Microsoft JDK 包 120 秒 0 字节超时，
  未采用。随后 `gradle wrapper --gradle-version 8.7` 仍失败，报错 `A new daemon was started but could not be
  connected to: pid=DaemonInfo{pid=8731, address=[... port:41441, addresses:[/127.0.0.1]], state=Busy, ...}`，
  `gradlew` 未生成，`./gradlew assembleDebug` 未能执行。本次 exec 返回 `userConfirmationRequired:true,
  userConfirmationStatus:approved`，事后查生效权限：新增一条 session 级 transient_network_grant（label "**"，
  created 1796828114239，24 小时过期），仍是 session 级、非长期（durable），没有出现“总是允许”对应的长期放行。
  结论：即使用户在审批卡上点了允许，落成的授权仍只是 session 级一次放行，Gradle 守护进程（独立 Java 子进程，
  127.0.0.1:41441）依然连不上。a 方案在本机沙箱里已试过 Deny→Ask→单次允许三档，均未打通，判定 a 方案不可行。
  仍无 APK。下一步：(b) 换开发机/CI 编译（最稳）；(c) 改走 aapt2 + d8 手工链路（更脆弱，待定）。

## 6. 验收（Week 3 真机，见 `compatibility/test-checklist.md`）

T1 安装 → T5 计时锁屏 → T7 杀后台恢复 → T8 断电重启 → T9 卸载防护，任何一项不过都不算交付。
