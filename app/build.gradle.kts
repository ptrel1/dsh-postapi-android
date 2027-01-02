// app 模块构建脚本
//
// 几条刻意的取舍（改动前先读这里，别把"看起来更现代"当成升级理由）：
//   1. 视图层用 View + ViewBinding，不用 Compose。理由：MVP 只有两个页面，
//      Compose 会额外引入 compose-bom + 编译器插件 + 2 个 runtime 依赖，
//      而 WebView 容器本来就是 View 体系；View 版本能让 APK 更小、启动更快，
//      出错面也更窄。
//   2. 网络只用 OkHttp + Android 自带的 org.json。不引 Retrofit/Moshi/kotlinx-serialization：
//      登录请求只有一个、响应字段只有 5 个，序列化框架带来的收益为负。
//   3. minifyEnabled 在 release 打开，但 proguard-rules.pro 只做占位 + 保 OkHttp 反射面。
//      本项目没有反射扫描业务类，所以不需要大段 keep 规则。
plugins {
    id("com.android.application")
    // AGP 9 内置 Kotlin 支持，**不要**加 org.jetbrains.kotlin.android（会直接报错）。
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "cd.ptrel.dshpostapi"
    compileSdk = 37

    // v0.9.0：开启 Compose。
    //
    // 为什么现在才开（原注释写的是「MVP 只有两个页面，不用 Compose」）：
    //   那个前提已经不成立 —— 兼容模式已经是完整聊天界面，且要做 Markdown 渲染、
    //   消息树、流式滚动对齐，这些用 View + RecyclerView 手写状态同步的成本
    //   已经高于 Compose 的声明式收益。
    //
    // 与 View 体系**共存**，不是替换：登录页、WebView 完整模式、更新器全部保持原样
    // （它们是踩过坑的产物，没有重写理由）。
    buildFeatures {
        compose = true
    }

    defaultConfig {
        applicationId = "cd.ptrel.dshpostapi"
        // minSdk 24：WebView 的 CookieManager.flush() 在 API 21+ 可用，
        // 但 setAcceptThirdPartyCookies 与 WebView 现代 API 的稳定线在 24。
        // 24 覆盖 Android 7.0 及以上（2026 年仍在线的主流机型全在内）。
        minSdk = 24
        targetSdk = 37
        // v0.4.0：修 4 个交互问题（用户实测反馈）。
        //   ① 冷启动也检查更新（之前只在登录 / WebView 首次加载时查）；
        //   ② 「更新后又提示需要更新」—— 记录 lastKnownLatestCode，本机已最新时清 skipped_code，
        //      并区分"自动检查（已最新静默）"与"主动检查（Toast 已是最新）"；
        //   ③ 退出登录只清会话、保留地址/用户名/密码（之前 clearAll 把账号一起清了）；
        //   ④ 「已是最新」用 Toast，自动消失。
        // 为什么是 Minor 而不是 Patch：退出登录的语义变了（不再清账号），
        // 且新增了用户可见的菜单入口；升级后行为与 v0.3.x 有明显差别，不是纯修复。
        // v0.4.3（Patch）：改 windowSoftInputMode 为 adjustPan + 关掉 WebViewActivity 的 ime padding。
        // 为什么是 Patch：只修 bug（打字重排），没有新增用户可见功能、没有语义变化。
        // 顺带附了一条 BuildConfig.DEBUG 下的临时布局诊断日志（真机排查用，见 WebViewActivity）。
        // v0.4.4（Patch）：修「冷启动 401 后整个进程内不再检查更新」。
        //   ① Updates.runAutoCheck 改为「拿到有效结果才占用本进程名额」；失败按错误类型区分——
        //     401/网络/超时/5xx 等一律回滚，只有 503 未配置（稳定状态）占用名额；
        //   ② 登录成功后改调 Updates.checkAfterLogin（清空名额后静默查一次）；
        //   ③ 冷启动「会话还没读出来」的重试从 1 次(800ms) 改为 2 次(800ms/1500ms)。
        // 为什么是 Patch：纯 bug 修复，无新增用户可见功能、无契约/存储格式变化。
        // v0.4.6（Patch）：WebView 流式返回卡顿优化（真机确认：同机 Edge 不卡、App WebView 卡）。
        //   ① onPageFinished 注入 containment CSS（滚动容器/内容区/输入区/排队区隔离布局范围）；
        //   ② setLayerType(LAYER_TYPE_HARDWARE) 强制硬件合成；
        //   ③ databaseEnabled=true → false（WebSQL 已废弃，DSH 只用 localStorage）。
        //   逃生阀：URL 加 ?noperf=1 全关、?nohw=1 只跳过硬件层（白屏/花屏时急救）。
        // 为什么是 Patch：纯渲染层优化与一处废弃开关，无新增用户可见功能、
        //   无契约/存储格式变化；逃生阀是 URL 参数，不影响既有行为。
        // v0.4.7（Patch）：按 Enter 发送后自动收起键盘（用户反馈「发送之后键盘没有自动收起」）。
        //   ① onPageFinished 注入 window.__dshSendWatch：capture 阶段监听 keydown，
        //      只认输入区（[data-composer-seat]）里的 Enter，排除 Shift+Enter 与输入法组词中的 Enter，
        //      命中时记 Date.now()；
        //   ② App 侧用 500ms 轮询读 __dshLastSend，发现新时间戳就 hideKeyboard()。
        //   为什么不用 DOM observer / 每帧轮询：流式返回时消息列表每秒新增几十个节点，
        //      高频回调会加重正在修的卡顿；500ms 对「收键盘」这个动作而言延迟无感。
        //   代价（用户已接受）：只覆盖键盘 Enter，覆盖不到「点发送按钮」。
        //   逃生阀：URL 加 ?nosendwatch=1 完全不装（对照测试用）。
        // v0.4.8（Patch）：右侧抽屉加「诊断模式」开关（排查「切换会话后侧栏自动收起失效」）。
        //   ① 抽屉里加 MaterialSwitch（默认关、SharedPreferences 明文持久化、跨启动保持）；
        //   ② 开启后调 window.__postapiSidebarDiag.enable()，关闭调 disable()
        //      （接口由插件 dsh-postapi-bridge v1.7.1 提供）；
        //   ③ onPageFinished 后**轮询**确认接口就绪（10 次 × 300ms），就绪即 enable 一次 ——
        //      整页重载会让插件重新 apply，旧状态不落地，必须每次重来；
        //   ④ 开启时抽屉里显示一行提示（页面右上角有诊断浮层、排查完请关闭）。
        //   没做 URL 参数方案（?sidebardiag=1）：launchUrl 带一次性 token，
        //   官方门禁要求"恰好一个参数"，追加参数有把主流程登录打回去的风险 ——
        //   详见 WebViewActivity 的「v0.4.8 诊断模式」小节。
        // 为什么是 Patch：新增的是一个排查开关（默认关闭、普通用户无感），
        //   不改存储契约/不改变既有交互路径；开关状态是新增的独立 key。
        // v0.4.11（Patch）：修 Android 10 键盘完全不上移 + 抽屉去掉「更多」标题 + 补「切换桌面版」。
        //   ① 键盘（真因）：v0.4.3/0.4.5/0.4.10 三种让位方式在 Huawei VRD-AL10 / Android 10 上
        //      全部无效 ⇒ 三条路的唯一共同依赖是 ime.bottom，该值在 API 29- 上恒为 0。
        //      根因是 WindowInsetsHelper 无条件 setDecorFitsSystemWindows(false)：
        //      API 29- 上它只关掉了系统避让，并不保证 ime inset 被上报，系统与我们两头落空。
        //      ⇒ 按 API 分级：30+ 保持接管（translationY，v0.4.5 成果不动）；
        //                     29- 不接管，交还系统（fitsSystemWindows + adjustResize）。
        //      同时把布局诊断重写为「一次打印 ime/缩放后高度/屏幕高度/容器尺寸 + verdict」，
        //      因为只看 ime.bottom 分不清「insets 拿不到」与「系统已缩窗口」这两种相反情况。
        //   ② 抽屉去掉「更多」标题（只有 4 项，标题无信息量）；字符串保留给悬浮按钮的
        //      contentDescription（删了读屏用户会失去入口）。
        //   ③ 补「切换桌面版/移动版」（v0.4.5 派过未交付）：DSH 是纯 CSS 响应式、不看 UA，
        //      切换 = 改 <meta viewport> 的 width（980 ↔ device-width）+ loadWithOverviewMode，
        //      状态存 AppPrefs.desktop_mode（显示偏好，退出登录**不清**）。
        // 为什么是 Patch：两项是 bug 修复/UI 精简；桌面版切换虽是新功能，但只是一个显示开关，
        //   不改存储契约（新增独立 key）、不改变既有交互路径、无 API 变化。
        // v0.27.0（Minor，code 113，2026-12-26）：
        //   ① 登录 OkHttp 移除 retryOnConnectionFailure(false) —— Wi-Fi↔移动数据切换后连接池里的
        //      旧连接失效时，OkHttp 默认会换新连接重试一次，避免第一次登录以 Connection reset 失败；
        //   ② 收录 0.26.0-diag8 发布时尚未提交的界面改动：用时行与输入栏同 Column（不再重叠）、
        //      「深度求索中」移到固定层（对齐网页端 turn-process）、背景遮罩 scrim 拖动即时生效、
        //      followBottom 指纹加入高度与数据侧长度（思考阶段也保持贴底）；
        //   ③ 清理排查亚克力时加的临时诊断日志（AcrylicDiag / DiagLog acrylic 行）。
        // 为什么是 Minor：含用户可见的界面行为变化（深度求索行位置、遮罩实时生效）；
        //   存储契约 / API 不变。
        // v0.27.1（Patch）：会话列表对齐 dsh-web 侧栏截图 ——
        //   ① 时间改相对值（「3分钟」「23小时」「25天」）并移到行尾右侧；
        //   ② 会话行改为「标题 + 右侧时间 + 图钉」单行版式；
        //   ③ 本地置顶：长按会话行 → 置顶/取消置顶（仅本机 AppPrefs，服务端无置顶接口）；
        //   ④ 顶栏加搜索：纯客户端按标题/sessionId 过滤。
        // 只是列表页的显示与交互，不动任何 API 契约与存储格式 → Patch。
        // v0.27.2（Patch）：展开工作区后会话行没有缩进，看不出层级关系
        //   —— 会话行 / 「显示更多」左侧缩进到 32dp（工作区标题 16dp + 16dp 层级缩进）。
        // v0.27.3（Patch）：UpdateClient 的两处 retryOnConnectionFailure(false) 恢复 true
        //   —— 与 ApiClient 同一条教训：Wi-Fi ↔ 移动数据切换后旧连接失效，不重试就直接失败。
        // v0.27.4（Patch）：
        //   · 「深度求索中」与上一段文字重叠 —— MessageList 的 bottom padding 补上该行高度（busy 时 +40dp）；
        //     「跳到本题」按钮同口径下移。
        //   · 每个请求附带 X-App-Version / X-App-Code 头（服务端 access-log 记录 App 版本，
        //     修掉 UA slice(0,120) 把 DSHApp/<版本> 截掉 → 日志分不出装上哪个版本的问题）。
        // v0.27.5（Patch）：壁纸模糊预处理（学习 dsh-liquid-glass 的 preblur 做法）——
        //   解码时按等级预烘焙（0 关 / 1 轻 4px / 2 中 9px / 3 强 16px，与网页端同值），
        //   长边上限 1920 并同比缩放模糊半径；渲染期只是 Image(bitmap)，无运行时模糊。
        //   设置面板新增「壁纸模糊」分段选择（SegmentedSwitch）。
        // v0.27.6（Patch）：把 watch 断线原因写进 DiagLog（上传的 client log 原只有
        //   「disconnected, attempt=N」，看不到失败原因）—— HTTP 状态码 / IOException /
        //   EXCEPTION / 服务端主动 EOF 四种，下次上传日志就能定位断线是网络层还是服务端。
        // v0.27.7（Patch）：诊断模式加「网络诊断」——
        //   · 每个请求带 X-Net-Type: wifi/cellular（判据不再靠手机 IP 猜）
        //   · OkHttp EventListener：DNS 结果 / connect 成功失败（写入 DiagLog）
        //   · watch 失败后直连探针（另开新 TCP 连接 3s）→ 区分连不上 vs 被 RST
        //   · 网络切换（NETWORK_UP/LOST）记入 DiagLog；watch 日志带 net=
        // v0.27.8（Patch）：备用端点自动回退（EndpointFallback）——
        //   主端点 TLS 被路径设备 RST 时（2026-12-31 中转机抓包证实 TTL 56 伪造 RST），
        //   自动改走同后端备用端点 https://dsh.ptrel.cc.cd:8443 重试并记住（进程内）；
        //   覆盖 CompatApi / 流式客户端 / UpdateClient / ApiClient 登录。
        // v0.27.9（Minor）：新增「选择模型」（对齐网页端 /model 与 composer 模型位）——
        //   · 输入栏上方新增模型按钮：显示当前模型 · 推理等级，点开选择弹层
        //   · 弹层两页：模型列表（按 provider 分组）/ 推理等级（含 Default；deepseek 两 provider 隐藏 off）
        //   · 走后端新端点 GET /models（modelController.catalog）+ POST /chat/model（sessionController.selectModel）
        //   · 顺带补齐 v0.27.4 遗漏：MessageList contentPadding 的 busy 40dp（当时只加到了「跳到本题」那行）
        versionCode = 122
        versionName = "0.27.9"
    }

    buildFeatures {
        viewBinding = true
        // BuildConfig 在 AGP 8 起**默认关闭**。本版「检查更新」需要
        // BuildConfig.VERSION_CODE / VERSION_NAME 与服务端清单的 code / versionName 比对，
        // 因此显式打开。生成的字段来自上面的 defaultConfig，不需要额外配置。
        buildConfig = true
    }

    buildTypes {
        debug {
            // debug 允许明文 HTTP：真机联调时常用 http://<内网IP>:53080 直连 frp 端口。
            // 这一行**只影响 debug**，release 的对应开关在 manifest 里固定为 false。
            isMinifyEnabled = false
            manifestPlaceholders["usesCleartextTraffic"] = "true"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            // release 门禁：明文 HTTP 一律禁止（公网入口必须 https）。
            manifestPlaceholders["usesCleartextTraffic"] = "false"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // AGP 9 / Kotlin 2.4 起 kotlinOptions 已移除，统一走 compilerOptions。
    kotlin {
        compilerOptions {
            // 与 compileOptions 对齐，避免 Kotlin/Java 混编时出现不同目标字节码版本。
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }
}

dependencies {
    // 只保留 MVP 真正用到的四个：appcompat / material / constraintlayout 负责 UI，
    // okhttp 负责登录请求。JSON 用 Android 平台自带的 org.json（零依赖）。
    // 注意：不引 androidx.webkit —— MVP 只用到平台 WebView 的公开 API；
    // 若第二版需要可靠地等待 cookie 落地，再引 androidx.webkit 并改用 WebViewCompat。
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    // v0.6.0：兼容模式的消息与会话列表。
    // 用 RecyclerView 而非 ListView：ViewHolder 复用是显式契约，配合 DiffUtil 能做局部刷新；
    // ListView 在快速滚动 + 数据变化时容易出现视图错位。
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    // ==================== v0.9.0：Compose（聊天界面） ====================
    //
    // BOM 统一管理 Compose 各 artifact 版本 —— 单独写版本号迟早版本漂移。
    // 2024.09.03 是 Kotlin 2.0.21 的稳定搭配；升 BOM 前先核对它要求的编译器版本。
    // v0.10.0：BOM 从 2024.09.03 升到 2026.09.00。
    //
    // 为什么必须升：markdown-renderer 0.45.0 是用更新的 Compose 编译的，
    // 在旧 runtime 上会抛 NoSuchMethodError:
    //   No interface method shouldExecute(ZI)Z in class Landroidx/compose/runtime/Composer
    // —— 这是 compose runtime 的内部接口变了签名。运行时才炸，编译期完全看不出来。
    //
    // 版本与 SimpleChat 保持一致，将来同步它的 UI 代码才不会再次踩到这类不匹配。
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    // activity-compose 提供 setContent{}；没有它只能在 ComposeView 里手写 setContent。
    implementation("androidx.activity:activity-compose:1.9.2")
    // ViewModel + StateFlow 的 Compose 适配（collectAsStateWithLifecycle）。
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    debugImplementation("androidx.compose.ui:ui-tooling")
    // 协程。Compose 侧用 callbackFlow 消费 SSE，取消语义靠它保证。
    // 版本跟随 BOM 之外的稳定线，与 lifecycle 2.8.6 兼容。
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    // ==================== v0.10.0：移植 SimpleChat UI 所需 ====================
    //
    // 这套依赖与 SimpleChat 保持一致（版本见其 gradle/libs.versions.toml）。
    // 为什么不自己写 Markdown 渲染：它已验证过流式场景下的块级增量、
    // 代码高亮、表格、公式，自己写要重走一遍那些坑（见 cross/reference-projects.md）。
    //
    // ⚠️ 不引 Room：本项目的数据真相在服务端，本地库只会制造第二个事实来源。
    //    SimpleChat 的 UI 依赖 UiMessage 的「形状」，不依赖它从哪来。
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")

    implementation("com.mikepenz:multiplatform-markdown-renderer:0.45.0")
    implementation("com.mikepenz:multiplatform-markdown-renderer-m3:0.45.0")
    implementation("com.mikepenz:multiplatform-markdown-renderer-code:0.45.0")
    implementation("dev.snipme:highlights:1.1.0")
    // androidx.core 提供 WindowInsetsCompat / ViewCompat / WindowCompat，
    // 是系统栏留白（WindowInsetsHelper）的直接依赖。
    // 为什么显式声明：appcompat 会**传递**带入 core-ktx，那属于"运气"；
    //   · 传递版本会随 appcompat 升级而漂移（1.13.0 之前没有某些 API）；
    //   · 我们直接 import 该库的类型，就应当直接声明依赖 ——
    //     否则上游某天调整依赖树，编译会在我们毫无改动时突然失败。
    implementation("androidx.core:core-ktx:1.13.0")
    // androidx.security:security-crypto —— 账号本地记忆的加密存储。
    //
    // 为什么是 1.1.0 而不是 1.0.0 / 1.1.0-alpha06：
    //   1.1.0 是 **2025-07 发布的稳定版**（不是 alpha），也是当前最后稳定版。
    //   ⚠️ 该类在该版本被标记 @Deprecated（官方计划迁移到新库，但承诺继续安全维护），
    //   编译会有 deprecation 警告 —— AccountStore.kt 顶部有 @file:Suppress 与完整理由，
    //   看到警告不要随手换成 alpha 版新库或手写 Keystore 加密。
    //
    // 传递依赖：com.google.crypto.tink:tink-android:1.8.0（+ gson）。
    //   这些都是必要的，不要 exclude —— tink 负责密钥与 AEAD，去掉它库就不工作。
    implementation("androidx.security:security-crypto:1.1.0")
}
