package cd.ptrel.dshpostapi.compose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.IconButton
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.draw.clip
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Row
import cd.ptrel.dshpostapi.ui.common.AppIcons
import cd.ptrel.dshpostapi.AppPrefs
import cd.ptrel.dshpostapi.ui.theme.LocalChatColors
import cd.ptrel.dshpostapi.ui.common.AppSwitch
import cd.ptrel.dshpostapi.data.Res

import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import cd.ptrel.dshpostapi.CompatApi
import cd.ptrel.dshpostapi.R
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cd.ptrel.dshpostapi.ui.chat.followBottom
import cd.ptrel.dshpostapi.ui.chat.rememberIsAtBottom
import cd.ptrel.dshpostapi.ui.chat.scrollToBottom
import cd.ptrel.dshpostapi.net.ModelInfo
import cd.ptrel.dshpostapi.ui.chat.ContextStats
import cd.ptrel.dshpostapi.ui.chat.InputBar
import cd.ptrel.dshpostapi.ui.common.AppBackground
import cd.ptrel.dshpostapi.ui.chat.ChatTopBar
import cd.ptrel.dshpostapi.ui.chat.MessageList
import cd.ptrel.dshpostapi.ui.chat.MessageRole
import cd.ptrel.dshpostapi.ui.chat.MessageStatus
import cd.ptrel.dshpostapi.ui.chat.UiMessage

/**
 * 聊天页（v0.10.0）—— 用移植自 SimpleChat 的 [MessageList] 与 [InputBar] 渲染。
 *
 * ## 与 v0.9.0 简版的差别
 *
 * v0.9.0 是自己写的极简版（Row + Text + OutlinedTextField），只验证链路通不通。
 * 这一版换成 SimpleChat 的真实组件，带来：
 *   · 消息气泡与用户/助手左右分栏
 *   · 思考区折叠、长消息自动收起
 *   · 代码块横滚、Markdown 渲染
 *   · 输入栏的发送/停止切换、多行输入
 *
 * ## 为什么不用 SimpleChat 的 ChatScreen
 *
 * 它需要 42 个 ViewModel 成员，其中大半是 DSH 没有的概念
 * （上下文压缩、多模型切换、对话分叉、导出、草稿持久化）。
 * 硬造空壳比改接口更糟，所以这里只组装我们真正需要的部分。
 *
 * ## 滚动锚点
 *
 * 保持顶部为原点：流式消息永远是最后一条，它在底边长高 = 长在视口下方，
 * 屏上已显示的内容纹丝不动。反过来钉底边会把内容整体上顶
 * （SimpleChat 实测 0.5 秒滑走 861px，手指拦不住）。
 */
/**
 * 设置卡片（v0.19.2）。
 *
 * ## 为什么是弹层而不是独立页面
 *
 * 早先做成 SettingsActivity，用户指出：「有必要一个页面吗，一个卡片不就够了」。
 * 确实 —— 当时只有一个开关，却付了「跳页 + 返回 + 切换上下文」的代价。
 *
 * 弹层还多一个好处：**背景就是聊天页本身**，改任何外观设置都能立刻看到效果。
 *
 * ## 什么时候该改成独立页
 *
 * 设置项超过一屏（约 8 项）时。那时弹层要滚动、要分组，
 * 与「一个卡片」的原意就背离了。现在的项数是一屏之内的。
 *
 * @param onDismiss 关闭弹层
 */
@Composable
fun SettingsSheet(
    onDismiss: () -> Unit,
    /** 上传诊断日志（v0.19.5）。由调用方负责拿 api 与会话 id。 */
    onUploadLog: (suspend () -> String)? = null,
    /** 选背景图（v0.20.0）。会话列表的 ⋮ 菜单里搬过来。 */
    onPickBackground: (() -> Unit)? = null,
    /** 检查更新。 */
    onCheckUpdate: (() -> Unit)? = null,
    /** 切换使用方式（兼容 / 全量）。 */
    onSwitchMode: (() -> Unit)? = null,
    /** 退出登录（危险操作，单独分组）。 */
    onLogout: (() -> Unit)? = null,
    /** 背景遮罩强度变化（v0.27.0）。ChatScreen 借此立刻重绘 AppBackground。 */
    onScrimChange: ((Float) -> Unit)? = null,
    /** 壁纸模糊等级变化（v0.27.5）。同上 —— 让 AppBackground 立刻重烘焙。 */
    onBlurChange: ((Int) -> Unit)? = null,
) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val colors = LocalChatColors.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var diagnostics by remember { mutableStateOf(AppPrefs.isDiagnosticsEnabled(ctx)) }
    // v0.20.0：遮罩强度。默认取主题值（浅 0.55 / 深 0.72），
    // 用户调过就用存的。
    // v0.22.1：配色跟随壁纸。
    var followWallpaper by remember { mutableStateOf(AppPrefs.isThemeFollowWallpaper(ctx)) }
    var scrim by remember {
        val saved = AppPrefs.getScrimAlpha(ctx)
        mutableStateOf(if (saved < 0f) 0.55f else saved)
    }
    // v0.27.5：壁纸模糊等级（0 关 / 1 轻 / 2 中 / 3 强）
    var blurLevel by remember { mutableStateOf(AppPrefs.getWallpaperBlur(ctx)) }

    // 用 AlertDialog 而不是 ModalBottomSheet：
    // 后者在 Compose 里需要额外依赖，且与当前页的 edge-to-edge 配合要额外调。
    // AlertDialog 的居中卡片在这个场景（2~3 个开关）已经合适。
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) {
                Text("完成")
            }
        },
        title = {
            Text(
                text = "设置",
                style = MaterialTheme.typography.titleMedium,
            )
        },
        text = {
            Column(
                // v0.27.5：加「壁纸模糊」一节后行长了一屏 —— 小屏上会超出对话框，
                // 给内容列加竖向滚动，避免最后几项（退出登录）被裁掉。
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
            ) {
                // v0.20.0：从会话列表的 ⋮ 菜单搬过来。
                //
                // 之前这些只在那一个菜单里，聊天时想改背景得先返回首页再点两下。
                // 搬到这里之后，「设置」在哪个页面都触手可及。
                if (onPickBackground != null) {
                    SettingsActionRow(
                        title = "背景图",
                        subtitle = "选择一张图片作为聊天页与会话列表的背景",
                        onClick = { onPickBackground() },
                    )
                }

                // v0.20.0：遮罩强度。
                //
                // 壁纸直接垫在文字下时，对比度取决于底下恰好是什么图案。
                // 用户既反馈过「标题压在书架上读不出来」，也反馈过「太厚变成实心块」。
                // 做成滑杆比定死一个值更合理 —— 每个人的壁纸不一样。
                SettingsSliderRow(
                    title = "背景遮罩",
                    subtitle = if (scrim < 0.45f) "较淡 · 壁纸清晰但文字对比弱"
                    else if (scrim > 0.75f) "较浓 · 文字清晰但壁纸偏暗"
                    else "适中",
                    value = scrim,
                    onValueChange = {
                        scrim = it
                        AppPrefs.setScrimAlpha(ctx, it)
                        // v0.27.0：通知外层 —— 只写 prefs 不会触发重组（见 ChatScreen 的
                        // scrimAlpha 说明）。
                        onScrimChange?.invoke(it)
                    },
                )

                // v0.27.5：壁纸模糊等级（学习 dsh-liquid-glass 的 Wallpaper blur）。
                //
                // 与「背景遮罩」是两件事：遮罩是把壁纸压暗保对比度，模糊是把壁纸
                // 糊成磨砂底 —— 两者可叠加（网页端也是两个独立滑块）。
                // 模糊是**预烘焙**（AppBackground 解码时糊一次），不是运行时 filter。
                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    Text(
                        text = "壁纸模糊",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = when (blurLevel) {
                            0 -> "关闭 · 壁纸保持原图"
                            1 -> "轻 · 4px，细节还在"
                            2 -> "中 · 9px，磨砂感"
                            else -> "强 · 16px，只留色块"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.placeholder,
                    )
                    Spacer(Modifier.height(8.dp))
                    cd.ptrel.dshpostapi.ui.common.SegmentedSwitch(
                        options = listOf(0, 1, 2, 3),
                        selected = blurLevel,
                        onSelect = {
                            blurLevel = it
                            AppPrefs.setWallpaperBlur(ctx, it)
                            onBlurChange?.invoke(it)
                        },
                        label = { level -> when (level) {
                            0 -> "关"
                            1 -> "轻"
                            2 -> "中"
                            else -> "强"
                        } },
                    )
                }

                // v0.22.1：配色跟随壁纸。
                //
                // 主题（浅/深）和壁纸（亮/暗）是两个独立维度。方向相反时
                // 正文会看不见（浅色主题 + 深色壁纸 = 深灰字压在深底上）。
                //
                // 开着：明暗由壁纸决定，永远看得清。
                // 关掉：跟随系统主题 —— 留给「我就是想用浅色」的人。
                SettingsToggleRow(
                    title = "配色跟随壁纸",
                    subtitle = if (followWallpaper) {
                        "文字明暗按壁纸亮度自动调整，保证可读"
                    } else {
                        "跟随系统深色模式（可能看不清文字）"
                    },
                    checked = followWallpaper,
                    onCheckedChange = {
                        followWallpaper = it
                        AppPrefs.setThemeFollowWallpaper(ctx, it)
                    },
                )
                if (onSwitchMode != null) {
                    SettingsActionRow(
                        title = "切换使用方式",
                        subtitle = "兼容模式 / 全量模式",
                        onClick = { onSwitchMode() },
                    )
                }
                if (onCheckUpdate != null) {
                    SettingsActionRow(
                        title = "检查更新",
                        subtitle = "当前版本 " + cd.ptrel.dshpostapi.BuildConfig.VERSION_NAME,
                        onClick = { onCheckUpdate() },
                    )
                }

                SettingsToggleRow(
                    title = "诊断模式",
                    subtitle = "聊天页显示流式帧统计，用于排查同步问题",
                    checked = diagnostics,
                    onCheckedChange = {
                        diagnostics = it
                        AppPrefs.setDiagnosticsEnabled(ctx, it)
                    },
                )

                // v0.19.5：上传诊断日志。
                //
                // 真机上没法 adb logcat，这个按钮把最近约 1000 条**元数据**
                //（帧类型 / clientId / 判定结果 / 时间戳，不含对话正文）
                // 传到服务端落盘，排查时直接读文件。
                if (diagnostics && onUploadLog != null) {
                    var uploading by remember { mutableStateOf(false) }
                    var uploadResult by remember { mutableStateOf<String?>(null) }
                    SettingsActionRow(
                        title = if (uploading) "上传中…" else "上传诊断日志",
                        subtitle = uploadResult
                            ?: ("已记录 " + DiagLog.size() + " 条（仅元数据，不含对话内容）"),
                        onClick = {
                            if (uploading) return@SettingsActionRow
                            uploading = true
                            scope.launch {
                                uploadResult = onUploadLog()
                                uploading = false
                            }
                        },
                    )
                }

                // 退出登录：单独放在最后并标红 —— 不可逆操作不该混在普通设置里。
                if (onLogout != null) {
                    Spacer(Modifier.height(8.dp))
                    SettingsActionRow(
                        title = "退出登录",
                        subtitle = "退出后需要重新输入账号密码",
                        danger = true,
                        onClick = { onLogout() },
                    )
                }
            }
        },
    )
}

/**
 * 一行带滑杆的设置项（v0.20.0）。
 *
 * 用于「连续可调」的量（遮罩强度）。离散选项该用 SegmentedSwitch，
 * 开关该用 SettingsToggleRow —— 三种控件对应三种语义，不要混用。
 */
@Composable
private fun SettingsSliderRow(
    title: String,
    subtitle: String? = null,
    value: Float,
    onValueChange: (Float) -> Unit,
) {
    val colors = LocalChatColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (subtitle != null) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.placeholder,
            )
        }
        androidx.compose.material3.Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = 0.2f..0.95f,
            // 分段：太少调不准，太多拖动感变碎。0.05 一档共 16 档，够用且顺滑。
            steps = 14,
        )
    }
}

/** 一行可点击的设置项（v0.19.5）。
 *
 * 与 [SettingsToggleRow] 的区别：这个整行可点、右侧没有开关，
 * 用于「点了就执行一次动作」的项（上传日志、检查更新之类）。
 */
@Composable
private fun SettingsActionRow(
    title: String,
    subtitle: String? = null,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = LocalChatColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.placeholder,
                )
            }
        }
    }
}

/** 一行带开关的设置项。 */
@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = LocalChatColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.placeholder,
                )
            }
        }
        AppSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun ChatScreen(
    viewModel: ChatScreenViewModel,
    /**
     * 顶部标题 = 当前会话名称（v0.10.3）。
     *
     * 从会话列表传进来，而不是在这里再请求一次 —— 列表已经有标题了，
     * 多一次请求既慢又可能拿到不同的值（列表缓存 vs 服务端最新）。
     */
    title: String = "",
    /** 左上返回：回会话列表。 */
    onBack: () -> Unit = {},
    /** 选背景图（v0.20.0）。设置弹层里用；null = 不显示该项。 */
    onPickBackground: (() -> Unit)? = null,
    /** 检查更新。 */
    onCheckUpdate: (() -> Unit)? = null,
    /** 切换使用方式。 */
    onSwitchMode: (() -> Unit)? = null,
    /** 退出登录。 */
    onLogout: (() -> Unit)? = null,
    /** 右上新建会话。 */

    /** 自定义背景图路径（v0.12.0），null = 用主题色。与会话列表共享同一个设置。 */
    backgroundPath: String? = null,
    /** 提交对外部提问的回答（v0.13.0）。 */
    onAnswerQuestion: (callId: String, answers: List<cd.ptrel.dshpostapi.CompatApi.AnswerItem>) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    var input by remember { mutableStateOf("") }

    // v0.27.0：背景遮罩强度提升为 ChatScreen 的状态。
    //
    // 原来它只存在于 SettingsSheet 内部的 remember 里 —— 拖动滑块写进了 AppPrefs，
    // 但 AppBackground 用的 remember 只读一次，于是「拖了没反应，重进才生效」。
    // 现在在这里持有，SettingsSheet 改了它 → AppBackground 立刻重组。
    val scrimCtx = androidx.compose.ui.platform.LocalContext.current
    var scrimAlpha by remember {
        val saved = cd.ptrel.dshpostapi.AppPrefs.getScrimAlpha(scrimCtx)
        mutableStateOf(if (saved < 0f) 0.55f else saved)
    }

    // v0.27.5：壁纸模糊等级（0 关 / 1 轻 / 2 中 / 3 强）。同 scrimAlpha：
    // 外层持有、SettingsSheet 改它 → AppBackground 立刻重烘焙（不再需要退出重进）。
    var blurLevel by remember {
        mutableStateOf(cd.ptrel.dshpostapi.AppPrefs.getWallpaperBlur(scrimCtx))
    }

    /** 输入栏实测高度（px→dp）。用于给消息列表留底部空间 —— 见 contentPadding。 */
    var inputBarHeight by remember { mutableStateOf(0.dp) }

    /** 输入栏在屏幕中的绝对矩形 [left, top, width, height]（v0.21.0）。亚克力背景按它裁壁纸。 */
    var inputBarRect by remember { mutableStateOf(intArrayOf()) }

    /**
     * 亚克力背景（v0.21.0）。
     *
     * 由 AcrylicBackdrop 生成：把壁纸在输入栏位置的那块裁出来、降采样、模糊。
     *
     * ## 为什么用 remember 的 key 而不是每次重组都算
     *
     * AcrylicBackdrop 内部有缓存（按壁纸指纹 + 区域做键），这里的 remember
     * 只是避免「区域没变也要走一遍函数调用」。真正决定重算的是那三个 key。
     *
     * ## 为什么在 produceState 里算
     *
     * 解码 + 模糊是几十毫秒级的 CPU 工作，放主线程会掉帧。
     */
    val acrylicDensity = androidx.compose.ui.platform.LocalDensity.current
    val acrylicContext = LocalContext.current
    val acrylicSlice by androidx.compose.runtime.produceState<cd.ptrel.dshpostapi.ui.common.AcrylicBackdrop.Slice?>(
        initialValue = null,
        backgroundPath, inputBarRect.contentHashCode(), acrylicDensity.density,
    ) {
        val rect = inputBarRect
        if (rect.size < 4 || backgroundPath.isNullOrBlank()) {
            value = null
        } else {
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                val screen = acrylicContext.resources.displayMetrics
                cd.ptrel.dshpostapi.ui.common.AcrylicBackdrop.buildSlice(
                    path = backgroundPath,
                    left = rect[0],
                    top = rect[1],
                    width = rect[2],
                    height = rect[3],
                    screenW = screen.widthPixels,
                    screenH = screen.heightPixels,
                    blurRadius = (18 * acrylicDensity.density).toInt(),
                )
            }
        }
    }

    /**
     * 顶栏亚克力（v0.23.1）。
     *
     * 与输入栏同一个生成器，只是裁的区域不同 —— 顶栏固定在屏幕顶部，
     * 背后是壁纸的固定区域，算一次就长期有效。
     */
    var topBarRect by remember { mutableStateOf(intArrayOf()) }
    val topBarSlice by androidx.compose.runtime.produceState<cd.ptrel.dshpostapi.ui.common.AcrylicBackdrop.Slice?>(
        initialValue = null,
        backgroundPath, topBarRect.contentHashCode(), acrylicDensity.density,
    ) {
        val rect = topBarRect
        if (rect.size < 4 || backgroundPath.isNullOrBlank()) {
            value = null
        } else {
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                val screen = acrylicContext.resources.displayMetrics
                cd.ptrel.dshpostapi.ui.common.AcrylicBackdrop.buildSlice(
                    path = backgroundPath,
                    left = rect[0],
                    top = rect[1],
                    width = rect[2],
                    height = rect[3],
                    screenW = screen.widthPixels,
                    screenH = screen.heightPixels,
                    blurRadius = (18 * acrylicDensity.density).toInt(),
                )
            }
        }
    }
    val density = androidx.compose.ui.platform.LocalDensity.current

    // ---- 待发送图片（v0.11.0）----
    // 读成 PendingImage 而不是留着 Uri：
    //   ① Uri 的临时授权可能过期（尤其从相册选完、切后台再回来）；
    //   ② 发送瞬间才读取会让「点发送」卡一下（几 MB 的 base64 编码）；
    //   ③ 提前读出来还能立刻按大小/格式拒掉，用户当场就知道，不用等发送失败。
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingImages by remember { mutableStateOf<List<CompatApi.PendingImage>>(emptyList()) }
    var imageError by remember { mutableStateOf<String?>(null) }

    // ⚠️ 用 GetContent（不是 PickVisualMedia）：后者需要 activity-result 库，
    //    本项目没引。GetContent 是标准 API，且允许用户从「最近/相册/文件」任选来源。
    val pickImage = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            // 读盘 + base64 编码必须在 IO 线程 —— 一张 4MB 的图在主线程编码会明显卡顿
            val img = withContext(Dispatchers.IO) { CompatApi.readImage(context, uri) }
            if (img == null) {
                // 失败原因只有两种：格式不支持 / 文件太大。合并成一句，
                // 用户不需要区分（两者都是「换一张」）。
                imageError = "图片无法添加（仅支持 PNG/JPEG/WebP/GIF，且不超过 4MB）"
            } else if (pendingImages.size >= MAX_PENDING_IMAGES) {
                imageError = "最多一次发送 " + MAX_PENDING_IMAGES + " 张图片"
            } else {
                pendingImages = pendingImages + img
                imageError = null
            }
        }
    }

    // ---- 贴底跟随（v0.10.1 修正）----
    //
    // ⚠️ 早先只监听 messages.size —— 流式增量**不改变条数**（只改最后一条的
    //    text），所以永远不触发，用户看到内容在长但屏不动，得自己往下滑。
    //
    // 现在监听「最后一条的内容长度」：新消息、以及流式追加都会变。
    // 用长度而不是整个 text：字符串比较是 O(n)，长度是 O(1)，而截断/改写
    // 在流式场景不存在（只会追加），长度变化已足够触发。
    val isAtBottom by rememberIsAtBottom(listState)

    // ⚠️ v0.10.2：区分「首次定位」与「流式跟随」。
    //
    // 原来只有一个 LaunchedEffect 且都以 isAtBottom 为门槛 —— 首次进入时
    // 列表刚拿到数据、还没滚动过，canScrollForward 为 true ⇒ isAtBottom=false
    // ⇒ 直接 return，用户进来永远停在最上面。
    //
    // 首次定位必须**无条件**贴底：用户点进会话就是要看最新那句话，
    // 不存在「他已经在上面读历史」这种情况。
    var positioned by remember(state.sessionId) { mutableStateOf(false) }
    LaunchedEffect(state.messages.size) {
        if (state.messages.isEmpty()) return@LaunchedEffect
        if (!positioned) {
            // 等一帧让 LazyColumn 完成首次布局 —— 列表还没量出高度时
            // scrollToItem 会被忽略（表现为「没滚动」）。
            withFrameNanos { }
            listState.scrollToBottom()
            positioned = true
            return@LaunchedEffect
        }
    }

    // ---- 流式跟随（v0.11.1 修正）----
    //
    // ⚠️ 不能用 isAtBottom 作门槛。它的定义是 `!canScrollForward`，而那是
    //    Compose 的**布局状态**，在**下一帧**才更新 ——
    //    流式每追加一点内容，canScrollForward 就变 true，
    //    于是下一帧 isAtBottom=false ⇒ 跟随停掉。
    //    实测表现：只滚一两下就停，用户得不断手动往下拉。
    //
    // 正确的判据是「**用户有没有主动滚开**」，那是输入意图，不是布局状态。
    // 用 listState.isScrollInProgress：手指按着拖动时它为 true，此时不要抢。
    /*
     * ═══ 滚动跟随：锁定底部（v0.16.4 重构）═══
     *
     * ## 前面的方案为什么一直在打补丁
     *
     * v0.10 ~ v0.16.3 的写法是「**枚举触发原因**」：
     *   lastMessageLen 变了 → 滚
     *   busy 变了          → 滚
     *   messages.size 变了 → 滚
     *   layoutInfo 变了    → 滚
     *
     * 每漏一种信号就多一个 bug。实测漏过两次：
     *   · 流式结束（文本不再增长，但多出操作栏）
     *   · 命令执行完（工具条目展开，文本没变）
     *
     * ## 现在：只维护一个状态
     *
     *   locked == true  → **任何**布局变化都滚到底（不判断原因）
     *   locked == false → 完全不动
     *
     * 「什么变了」不再重要 —— 只要内容比视口高、且用户锁在底部，就跟。
     * 这样新增任何会改变高度的 UI（新的工具卡片、折叠块）都自动被覆盖，
     * 不需要再记得回来加一条触发条件。
     *
     * 锁的解开**只由手指决定**（位置回退），不由布局状态决定 ——
     * 那正是 v0.15.10 踩过的坑（canScrollForward 会把「内容变长」误判成「用户上拉」）。
     */
    var locked by remember(state.sessionId) { mutableStateOf(true) }

    /** 设置卡片是否展开（v0.19.2）。
     *
     * 从独立页面改成弹层：当时只有一个开关，却付了「跳页 + 返回 + 切换上下文」的代价。
     * 弹层还多一个好处 —— 背景就是聊天页本身，改外观设置能立刻看到效果。
     */
    var showSettings by remember { mutableStateOf(false) }

    /** 模型选择弹层是否打开（v0.27.9）。 */
    var modelPickerOpen by remember { mutableStateOf(false) }

    /** 模型按钮（输入栏上方那行）的实测高度 —— 消息列表 bottom padding 要算上它（v0.27.9）。 */
    var modelChipHeight by remember { mutableStateOf(0.dp) }

    /** 诊断浮层开关（v0.19.1）。从设置读，改动后需重进页面生效。 */
    val diagnosticsEnabled = remember { cd.ptrel.dshpostapi.AppPrefs.isDiagnosticsEnabled(context) }

    // ① 用户意图：手指往上拖 → 解锁；拖回底部 → 重新锁定。
    //
    // ⚠️ v0.18.1：这一版是**第三版**，前两版都错在同一个地方 ——
    // 试图用 isScrollInProgress 判断「是不是用户在滚」。
    //
    // 但它的语义是「列表正在滚动」，包括：
    //   · 手指拖动        ← 只有这个该改意图
    //   · 惯性滑动
    //   · **程序自己调 scrollBy（followBottom）**  ← 致命
    //
    // followBottom 滚到底时 offset 会快速变化，某些帧因重新布局短暂回退，
    // 于是 `pos < lastPos - 8f` 成立 → locked 被置 false → 跟随永久停掉。
    // 用户看到的正是「聊着聊着就不跟了」。
    //
    // 现在改用 **nestedScroll**：只有手指拖动才会走 onPreScroll / onPostScroll，
    // 程序滚动（scrollBy）不经过 nestedScroll 链路。这是 Compose 里唯一
    // 能可靠区分「谁引起的滚动」的地方。
    var fingerDelta = 0f
    val scrollWatcher = androidx.compose.runtime.remember {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            override fun onPreScroll(available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
                // 手指往上推（available.y < 0）说明用户在看更早的内容 → 解锁
                if (source == androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput && available.y < 0f) {
                    fingerDelta += available.y
                    if (fingerDelta < -8f) locked = false
                }
                return androidx.compose.ui.geometry.Offset.Zero
            }
        }
    }
    androidx.compose.runtime.LaunchedEffect(listState) {
        // 滑回底部就重新锁定。「到底」是布局事实，不需要手指参与 ——
        // 但只在**用户刚动过**之后才检查，否则程序滚到底也会把它锁上，
        // 而程序滚到底不代表用户改主意了。
        androidx.compose.runtime.snapshotFlow {
            listState.isScrollInProgress to !listState.canScrollForward
        }.collect { (scrolling, atBottom) ->
            if (!scrolling && atBottom) {
                fingerDelta = 0f
                locked = true
            }
        }
    }

    // ② 跟随：只看「锁着没」+「布局变了没」，不看变化的原因。
    LaunchedEffect(listState, locked) {
        if (!locked) return@LaunchedEffect
        snapshotFlow {
            // 布局指纹：总项数 + 最后一个可见项的下标 + 偏移 + **高度**。
            //
            // v0.27.0：必须含高度。早先是 Triple(totalItemsCount, last.index, last.offset) ——
            // 移走列表末尾的 `__diving__` 之后，流式时长高的就是最后一条 assistant 消息
            // 本身：它的下标与顶边 offset 都不变，只有底边在往下长 ⇒ 指纹不变
            // ⇒ followBottom 不触发 ⇒ 用户看到「加载时不再自动贴底」。
            // 加 `last.size` 后：最后一项每长高一截，指纹就变一次，与原来一样跟底。
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()
            // v0.27.0：再加**数据侧长度**。
            //
            // 思考阶段内容被 ProcessPanel 的 heightIn(max = TailHeight) 封顶（96dp）
            // ⇒ 最后一项的 size 不再变 ⇒ 布局指纹卡住 ⇒ followBottom 不触发。
            // 用户反馈「思考没保持底部」。数据侧长度（reasoning + content）
            // 在思考继续写时会变，补上这个信号即可。
            val tailMsg = state.messages.lastOrNull()
            listOf(
                info.totalItemsCount,
                last?.index ?: -1,
                last?.offset ?: 0,
                last?.size ?: 0,
                tailMsg?.reasoning?.length ?: 0,
                tailMsg?.text?.length ?: 0,
            )
        }.collect {
            if (listState.isScrollInProgress) return@collect
            if (!locked) return@collect
            // 内容没超出视口时列表根本不滚动，补了也没用。
            // 这同时是**防止死循环**的闸：followBottom 一次滚到底后
            // canScrollForward 变 false，下一次 collect 就跳过。
            if (listState.canScrollForward) listState.followBottom(density)
        }
    }

    // 网络层 UiMessage → 渲染层 UiMessage。转换是 O(n)，跟着消息列表走。
    val uiMessages = remember(state.messages) { state.messages.map { it.toChatUi() } }

    // v0.12.0：与会话列表同一套背景（用户设一次，两页都生效）。
    // 包在 Scaffold 外面：Scaffold 会自己铺底色，包里面等于被盖住。
    AppBackground(path = backgroundPath, scrimOverride = scrimAlpha, blurOverride = blurLevel) {
    Scaffold(
        // 透明底：Scaffold 默认用 colorScheme.background 铺满整块，
        // 会把外层的 AppBackground 完全盖住（会话列表那边没 Scaffold，
        // 所以只在聊天页出现「背景没生效」）。
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        topBar = {
            // 用移植来的 ChatTopBar：☰ 标题 ｜ 右侧新建。
            // 早先这一页**没有任何顶栏** —— 用户进了会话就出不去（只能按系统返回键），
            // 也看不到自己在哪个会话里。
            ChatTopBar(
                modifier = Modifier.onGloballyPositioned { coords ->
                    // v0.23.1：记下顶栏的屏幕绝对坐标，亚克力要按它裁壁纸。
                    val pos = coords.positionInRoot()
                    val r = intArrayOf(
                        pos.x.toInt(), pos.y.toInt(),
                        coords.size.width, coords.size.height,
                    )
                    if (!r.contentEquals(topBarRect)) {
                        android.util.Log.i(
                            "TopBarRect",
                            "x=" + r[0] + " y=" + r[1] + " w=" + r[2] + " h=" + r[3] +
                                " screen=" + acrylicContext.resources.displayMetrics.widthPixels +
                                "x" + acrylicContext.resources.displayMetrics.heightPixels,
                        )
                        topBarRect = r
                    }
                },
                // 空标题给占位文案，而不是留一条空白顶栏 ——
                // 新会话在发出第一条消息前就是没有标题的，
                // 顶栏空着会让用户以为页面没加载出来。
                title = title.ifBlank { "新会话" },
                // onMenu 在这里等价于「返回会话列表」：DSH 没有抽屉，
                // 会话列表就是上一级。图标沿用它原来的 Menu（☰），语义也对得上。
                onMenu = onBack,
                onSettings = { showSettings = true },
                // v0.23.1：顶栏也用亚克力 —— 它和输入栏是同一个角色
                //（悬浮在内容之上的固定条），材质不一致会显得拼凑。
                acrylic = topBarSlice?.image,
                acrylicSlice = topBarSlice,
            )
        },
    ) { padding ->
        // v0.13.0：外部提问的回答面板。
        // 叠在 Scaffold 内容之上而不是塞进列表里：它是**阻塞式交互**，
        // 用户必须先答完才能看到后续内容，塞进列表会被滚走。
        val pending = state.pendingQuestion
        if (pending != null) {
            PendingQuestionDialog(
                pending = pending,
                onAnswer = { callId, answers -> onAnswerQuestion(callId, answers) },
                onDismiss = { onAnswerQuestion(pending.callId, emptyList()) },
            )
        }
        // v0.17.3：Column → Box。
        //
        // 原来 Column 里 MessageList 用 weight(1f)，消息区到输入栏上沿就截止 ——
        // 文字永远不会出现在输入栏「下方」，用户看到的是一堵墙把内容切断。
        //
        // 改成 Box 叠放：列表铺满整页（含输入栏区域），输入栏浮在底部。
        // 于是上滑时文字会从输入栏底下经过 —— 那才是「玻璃浮在内容之上」的样子。
        androidx.compose.foundation.layout.Box(
            modifier = modifier
                .fillMaxSize()
                .padding(padding)
                // imePadding：键盘弹出时把输入区顶上去。
                // 配合 manifest 的 adjustResize —— 缺一个键盘都会盖住输入框。
                .imePadding()
                // navigationBarsPadding：避开系统手势条 / 三键导航栏。
                //
                // ⚠️ 缺它时输入栏贴死在屏幕最底部，发送键压在手势条上
                // （实测发送键 bounds=[929,2175][979,2225]，屏幕 2400 高、
                //  手势条约 130~190px，两者重叠）。表现为「输入框紧贴底边、
                //  点发送偶尔被系统手势抢走」。
                //
                // 加在 Column 而不是 InputBar：配合 weight(1f) 的 MessageList，
                // 输入栏自然被抬到安全区之上，列表高度也同步缩短 —— 一处生效两处都对。
                // 只加在 InputBar 上则列表仍会延伸到手势条下面（滚到底被遮）。
                // ⚠️ v0.18.2：这里原本**连着两行** .navigationBarsPadding()，
                // 底部又被下面那个 padding(bottom = ...) 再加一次 ——
                // 三层 inset 叠加，输入栏被抬到离屏幕底边很远的位置，
                // 下方留出一条谁也说不清是什么的空白（用户截图反馈）。
                //
                // 只保留**下面那个 padding**：它已经取了「手势条高度与 16dp 的较大值」，
                // 语义更精确（贴齐手势区上沿，且三键机上也与左右留白一致）。
                //
                // 早先是 navigationBarsPadding() 后面再加 padding(bottom = 16.dp)，两者相加 ——
                // 在 gesture inset ≈ 24dp 的机型上变成 40dp，而左右是 16dp，
                // 视觉上底部明显偏空（用户反馈「底部距离在这个手机上不一样」）。
                //
                // 改成「取大」：手势条比 16dp 高就用手势条高度（恰好贴齐手势区上沿），
                // 手势条为 0（三键关闭 / 平板）就用 16dp（与左右一致）。
                // 两种设备上「输入框到屏幕底边的距离」都等于左右留白，观感统一。
                .padding(
                    bottom = WindowInsets.navigationBars.asPaddingValues()
                        .calculateBottomPadding()
                        .coerceAtLeast(ChatSidePadding),
                ),
        ) {
            MessageList(
                messages = uiMessages,
                modifier = Modifier
                    .fillMaxSize()
                    // v0.18.1：nestedScroll 是唯一能区分「手指拖动」与「程序滚动」的入口。
                    // 程序调 scrollBy（followBottom）不走这条链路，所以不会再误判成用户上拉。
                    .nestedScroll(scrollWatcher),
                listState = listState,
                // v0.15.3：运行状态作为消息流最后一条（接近法则：紧邻它所描述的那一轮）。
                busy = state.busy,
                busyStartedAt = state.busyStartedAt,
                // v0.12.1：只保留「复制」。重新生成/编辑/删除依赖服务端能力，
                // 而 DSH 的会话日志是追加式的，改删在语义上不成立。
                showMutatingActions = false,
                // v0.12.2：接入复制 —— 之前只隐藏了另外三个，复制本身也没接，
                // 表现为「点了没反应」（用户反馈）。
                onCopy = { msg ->
                    val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                        as android.content.ClipboardManager
                    clipboard.setPrimaryClip(
                        android.content.ClipData.newPlainText("消息", msg.content),
                    )
                    // Android 13+ 会在系统层显示「已复制」气泡，无需自己弹 Toast；
                    // 低版本系统没有那个提示，统一给一个短 Toast 保证有反馈。
                    if (android.os.Build.VERSION.SDK_INT < 33) {
                        android.widget.Toast.makeText(
                            context, R.string.action_copied, android.widget.Toast.LENGTH_SHORT,
                        ).show()
                    }
                },
                // 底部留给浮层输入栏，否则最后一条永远被压在下面滚不出来。
                // v0.17.3：底部 padding 要留出**输入栏高度**。
                //
                // 列表现在铺满整页（含输入栏区域），如果只留 12dp，
                // 滚到底时最后一行会被输入栏压在下面 —— 用户看不到最新内容。
                // 220dp 是输入栏在最坏情况（多行文字 + 图片缩略图 + 一排按钮）下的高度上限。
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 12.dp,
                    // v0.18.4：不再写死 220dp。
                    //
                    // 220dp 是按「多行文字 + 图片缩略图 + 按钮排」的最坏情况估计的，
                    // 单行时输入栏只有 ~120dp，多出来的 100dp 就是用户看到的
                    // 「拉到底下面还空一块」（截图反馈）。
                    //
                    // 改成读取输入栏的实测高度；还没量出来时给个保守下限，
                    // 避免首帧内容被压在输入栏底下。
                    // v0.27.9：底部还要算上「模型按钮行」与「深度求索中」行。
                    // （v0.27.4 曾把 busy 40dp 加进这里 —— 实际只加到了「跳到本题」那行，这次补齐。）
                    bottom = (if (inputBarHeight > 0.dp) inputBarHeight else 140.dp) + 12.dp +
                        (if (state.busy) 40.dp else 0.dp) + modelChipHeight,
                ),
                // 其余回调全部用默认值：本项目暂不支持重新生成/编辑/分叉/朗读。
                // 依赖默认值而不是传空 lambda —— 语义上「这个功能不存在」，
                // 而不是「存在但点了没反应」。
            )

            (imageError ?: state.error)?.let { err ->
                Text(
                    text = err,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }

            // v0.27.0：「深度求索中，用时 X」改为**固定层**（对齐网页端 turn-process 的位置）。
            //
            // 早先它是 MessageList 的最后一项 —— 流式时内容在它前面不断长高、
            // followBottom 每帧追底，这一行被反复推下去又拉回来 ⇒ 用户反馈
            //「左下角的用时一直在上下跳」。移出列表后不参与滚动，位置稳定。
            //
            // ⚠️ v0.27.0 二次：**与输入栏放进同一个 Column**（不再用 `inputBarHeight` 手算底部偏移）。
            // 上次的 `padding(bottom = inputBarHeight + 8.dp)` 在真机上与输入栏重叠 ——
            // 手算测量值不可靠（测的是外框、且首帧/状态切换时还会滞后）。
            // 放进 Column 后「用时行在输入栏正上方」由布局顺序保证，不依赖任何测量。
            androidx.compose.foundation.layout.Column(
                modifier = Modifier
                    .align(androidx.compose.ui.Alignment.BottomCenter)
                    .fillMaxWidth(),
            ) {
                // v0.27.9：模型选择入口（对齐网页端 composer 的模型位）。
                // 显示当前模型（+ 推理等级），点击打开选择弹层。
                ModelChip(
                    catalog = state.modelCatalog,
                    error = state.modelError,
                    onClick = {
                        viewModel.loadModels()   // 每次打开都刷新目录（网页端同样每次重拉）
                        modelPickerOpen = true
                    },
                    onHeight = { h ->
                        if (kotlin.math.abs((h - modelChipHeight).value) > 1f) modelChipHeight = h
                    },
                )
                if (state.busy) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 32.dp, bottom = 8.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    ) {
                        cd.ptrel.dshpostapi.ui.common.WhaleTail(size = 16.dp, swishing = true)
                        androidx.compose.foundation.layout.Spacer(Modifier.size(6.dp))
                        cd.ptrel.dshpostapi.ui.common.DeepDivingLabel(
                            startedAt = state.busyStartedAt,
                            color = cd.ptrel.dshpostapi.ui.common.deepDivingColor(),
                        )
                    }
                }

            InputBar(
                modifier = androidx.compose.ui.Modifier
                    .fillMaxWidth()
                    // v0.18.4：量出输入栏真实高度，给消息列表留出**恰好**的底部空间。
                    //
                    // 写死 220dp 时单行输入栏只占 ~120dp，多出的 100dp 表现为
                    // 「拉到底下面还空一块」。
                    .onGloballyPositioned { coords ->
                        val h = with(density) { coords.size.height.toDp() }
                        // 只在变化超过 1dp 时写状态，避免每帧触发重组。
                        if (kotlin.math.abs((h - inputBarHeight).value) > 1f) {
                            inputBarHeight = h
                        }
                        // v0.21.0：同时记下**屏幕绝对坐标**，亚克力背景要按它裁壁纸。
                        val pos = coords.positionInRoot()
                        val newRect = intArrayOf(
                            pos.x.toInt(), pos.y.toInt(),
                            coords.size.width, coords.size.height,
                        )
                        if (!newRect.contentEquals(inputBarRect)) inputBarRect = newRect
                    },
                acrylic = acrylicSlice?.image,
                acrylicSlice = acrylicSlice,
                text = input,
                onTextChange = { input = it },
                // DSH 侧没有「思考档位」开关（模型由服务端决定）。
                thinkingEnabled = false,
                thinkingPanelOpen = false,
                onOpenThinkingPanel = {},
                settingsPanelOpen = false,
                onOpenSettingsPanel = {},
                streaming = state.busy,
                onSend = {
                    viewModel.send(input, pendingImages)
                    input = ""
                    pendingImages = emptyList()
                    imageError = null
                },
                onStop = { viewModel.stop() },
                canAttach = true,
                // v0.11.0：⊕ 打开系统图片选择器。
                // （不做「图片/文件」二级面板 —— 目前只支持图片，多一层选择是多余的点击。
                //   将来支持任意文件时再加面板。）
                onAttachClick = { pickImage.launch("image/*") },
                pendingCount = pendingImages.size,
                // v0.13.2：把图片内容交给输入栏显示缩略图。
                // 之前只传数量，界面上看不到任何东西 —— 用户以为没选上。
                pendingImages = pendingImages.map { it.base64 to it.name },
                onRemovePendingImage = { idx ->
                    pendingImages = pendingImages.filterIndexed { i, _ -> i != idx }
                },
                // 对话设置 / 思考档位 / 模型选择都是 SimpleChat 的概念，
                // DSH 侧由服务端决定，客户端没有对应面板。
                // 早先传空 lambda 导致按钮渲染出来但点了没反应（用户反馈)。
                showSettingsEntries = false,
                // DSH 不暴露上下文占用统计，给零值占位（圆环画成空的，不误导）。
                contextStats = EMPTY_CONTEXT_STATS,
                statsPanelOpen = false,
                onOpenStatsPanel = {},
            )
            } // ← Column(BottomCenter) 闭合
            // ── v0.18.5：两个跳转按钮 ────────────────────────────────
            //
            // 只在**不在底部**时出现。理由：在底部时这两个按钮都是「我已经在的位置」，
            // 常驻会让右下角一直有两块浮层，遮挡阅读。
            //
            // 位置在输入栏正上方：那是视线自然停留的地方（用户刚打完字），
            // 也避免与输入栏的发送键重叠。

            // ── v0.19.2：设置卡片 ────────────────────────────────
            if (showSettings) {
                SettingsSheet(
                    onDismiss = { showSettings = false },
                    onUploadLog = {
                        val sid = state.sessionId ?: return@SettingsSheet "没有会话"
                        val r = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            viewModel.api.uploadClientLog(
                                sessionId = sid,
                                clientId = viewModel.clientId,
                                appVersion = cd.ptrel.dshpostapi.BuildConfig.VERSION_NAME,
                                lines = DiagLog.snapshot(),
                            )
                        }
                        if (r is cd.ptrel.dshpostapi.CompatApi.Result.Ok) {
                            "已上传：" + r.value
                        } else {
                            (r as cd.ptrel.dshpostapi.CompatApi.Result.Err).reason
                        }
                    },
                    onPickBackground = onPickBackground,
                    onCheckUpdate = onCheckUpdate,
                    onSwitchMode = onSwitchMode,
                    onLogout = onLogout,
                    onScrimChange = { scrimAlpha = it },
                    onBlurChange = { blurLevel = it },
                )
            }

            // ── v0.27.9：模型选择弹层 ────────────────────────────────
            if (modelPickerOpen) {
                ModelPickerDialog(
                    catalog = state.modelCatalog,
                    current = state.modelCatalog?.effectiveSelection,
                    onDismiss = { modelPickerOpen = false },
                    onPick = { provider, modelEntry, effort ->
                        viewModel.selectModel(provider, modelEntry.id, effort) { err ->
                            if (err == null) {
                                modelPickerOpen = false
                            } else {
                                android.widget.Toast.makeText(context, err, android.widget.Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                )
            }

            // ── v0.19.1：诊断浮层 ────────────────────────────────
            //
            // 只在设置里开启时显示。内容刻意只有四行 ——
            // 排查同步问题时需要的是「帧数 / 丢弃数 / 连接状态 / 当前 id」，
            // 更多数字反而看不过来。
            if (diagnosticsEnabled) {
                Column(
                    modifier = Modifier
                        // v0.19.3：移到右上角。
                        //
                        // 原来在左上角，与顶栏标题、正文首行抢同一块区域 ——
                        // 那是视线最先落下的地方，浮层放这里等于挡住最该读的内容。
                        // 右侧本来只偶尔有「跳到本题/回到底部」按钮（且在底部），
                        // 上方是空的。
                        .align(androidx.compose.ui.Alignment.TopEnd)
                        .padding(end = 12.dp, top = 64.dp)
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                        .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.65f))
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                ) {
                    val diagText = listOf(
                        // v0.22.2：措辞改清楚。
                        //
                        // 原来显示「文本帧 1835 / 丢弃 1835」，用户问「丢失这么多是什么」。
                        // 实际是**本端发送期间 watch 通道的镜像重复**被正确去重 ——
                        // 内容由 /chat/stream 那条通道写入，watch 只是同一个东西的第二份。
                        // 丢弃计数 ≈ 文本帧数不是异常，是正常现象。
                        "收到 " + state.diagTextFrames,
                        "去重 " + state.diagDroppedFrames +
                            (if (state.diagTextFrames > 0 && state.diagDroppedFrames == state.diagTextFrames)
                                "（全部为本端回声，正常）" else ""),
                        "watch " + (if (state.diagWatchConnected) "已连" else "断开"),
                        "busy " + state.busy,
                    )
                    diagText.forEach {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.labelSmall,
                            color = androidx.compose.ui.graphics.Color.White,
                        )
                    }
                }
            }

            if (!isAtBottom) {
                Row(
                    modifier = Modifier
                        .align(androidx.compose.ui.Alignment.BottomEnd)
                        // 输入栏高度 + 一点余量：贴着输入栏上沿，不压住它
                        // v0.27.4：busy 时再加「深度求索中」行的高度（与列表 bottom padding 同口径）
                        .padding(
                            end = 16.dp,
                            bottom = (if (inputBarHeight > 0.dp) inputBarHeight else 140.dp) + 12.dp +
                                (if (state.busy) 40.dp else 0.dp) + modelChipHeight,
                        ),
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
                ) {
                    // 跳到本题开头：最后一条**用户**消息的位置。
                    //
                    // 日常聊天里读长回答时最常用的动作 —— 想重看这道题是怎么问的。
                    // 写代码时反而少用（那边更关心最新输出），所以放在次要位置（左侧）。
                    JumpChip(
                        text = "跳到本题",
                        icon = AppIcons.ArrowUp,
                        onClick = {
                            val idx = jumpToQuestionIndex(uiMessages)
                            if (idx >= 0) {
                                // v0.18.8：**先解锁、再滚动**，都放进同一个协程。
                                //
                                // 这里用 animateScrollToItem 是对的 —— 我们要的正是
                                // 「让那条用户消息对齐视口顶部」，与本轮回答从第一行开始读的意图一致。
                                // （回到底部用的是另一个语义，见那个按钮的注释。）
                                locked = false
                                scope.launch { listState.animateScrollToItem(idx) }
                            }
                        },
                    )
                    JumpChip(
                        text = Res.get(R.string.chat_scroll_bottom),
                        icon = AppIcons.ArrowDown,
                        onClick = {
                            // v0.18.8：**不能用 animateScrollToItem(lastIndex)**。
                            //
                            // 那个 API 是把「该 item 的**顶边**」对齐到视口顶部 ——
                            // 最后一条如果比屏幕矮，滚完它仍在顶部，下面空一大块，
                            // 表现为「点了没回到底部」。
                            //
                            // 正确做法是滚到「不能再往后滚」为止：scrollToBottom() 用一个
                            // 超大 delta，ScrollableState 会自动夹到内容末尾。
                            //
                            // 顺序也有讲究：**先滚动、后上锁**。反过来的话，
                            // 动画期间 follow 的 effect 看到 locked 已经为 true 但
                            // 布局还没变，不会做事；等它真滚动时又可能被用户手势打断。
                            scope.launch {
                                listState.scrollToBottom()
                                locked = true
                            }
                        },
                    )
                }
            }
        }
    }
    }
}

/**
 * 聊天页的水平 / 底部留白（v0.11.1）。
 *
 * 一处定义、两处使用：InputBar 的水平内边距 + 本页的底部内边距。
 * 这样「卡片到屏幕左/右/底三边等距」由结构保证，而不是靠两个常量碰巧相等。
 *
 * ⚠️ 改这里之前先想清楚：它同时决定消息区的左右边距（MessageList 的 contentPadding
 *    另有一份，若要严格对齐需一并改）。
 */
private val ChatSidePadding = 16.dp

/** 一次最多带几张图。插件侧也是 4（超出会被丢弃并记日志）。 */
private const val MAX_PENDING_IMAGES = 4

/** 没有上下文统计时的零值。 */
private val EMPTY_CONTEXT_STATS = ContextStats(
    usedTokens = 0,
    windowTokens = ModelInfo.DEFAULT_CONTEXT_WINDOW,
    messageCount = 0,
    totalTokens = 0,
    compactedTokenSaving = 0,
    avgTtftMs = null,
    avgTps = null,
    totalThinkingSeconds = null,
    hasCompaction = false,
)

/**
 * 网络层的 UiMessage → 渲染层的 UiMessage。
 *
 * 两者同名但不同包：`compose.ChatScreenViewModel.NetMessage` 是协议视图
 * （role/text/status/tool），`ui.chat.UiMessage` 是渲染视图
 * （含 parentId/variantIndex/timeline 等）。转换刻意集中在一处 ——
 * 散在 UI 里改一个字段要翻好几处。
 */
private fun ChatViewModelMsg.toChatUi(): UiMessage {
    // 显式用 this@toChatUi 访问接收者成员：
    // 参数名与成员名（id/role/content/status）大量重名，不加限定会被参数遮蔽。
    val src = this@toChatUi
    return UiMessage(
        id = src.id,
        role = when (src.role) {
            NetMessage.Role.User -> MessageRole.USER
            NetMessage.Role.Assistant -> MessageRole.ASSISTANT
        },
        content = src.text,
        // v0.24.0：图片附件。渲染层（MessageAttachments）早就支持，
        // 只是这条转换链一直没把数据带过来 —— 于是发完图回头看历史，
        // 图片整条消失，只剩文字。
        attachments = src.images,
        // 空思考内容要转 null —— 否则 UI 会展开一个空的思考区。
        reasoning = src.reasoning.takeIf { it.isNotEmpty() },
        status = when (src.status) {
            NetMessage.Status.Streaming -> MessageStatus.STREAMING
            NetMessage.Status.Done -> MessageStatus.DONE
            NetMessage.Status.Stopped -> MessageStatus.STOPPED
            NetMessage.Status.Error -> MessageStatus.ERROR
        },
        // DSH 没有消息树：parentId 留空（UI 里「根消息」的约定），
        // variantIndex/Count 固定 0/1 —— 没有多版本可切。
        parentId = "",
        variantIndex = 0,
        variantCount = 1,
        // v0.14.0：执行过程透传给渲染层。
        execSteps = src.steps,
    )
}

private typealias ChatViewModelMsg = NetMessage

/**
 * 外部提问的回答面板（v0.13.0）。
 *
 * ## 为什么用 Dialog 而不是内联卡片
 *
 * ask_user_question 是**阻塞式**的：agent 停在工具调用里等回答，不答就不会有后续输出。
 * 内联卡片会被消息列表滚走，用户看不到「有人在等」。Dialog 保证它始终在视线内。
 *
 * ## 多选与开放输入
 *
 * · options 为空 → 开放式输入（自由文本），走 custom 字段
 * · multiSelect = true → 可多选
 * · 其余 → 单选
 *
 * ## 为什么 onDismiss 也提交空答案
 *
 * 用户点「关闭」= 拒绝回答。这时必须给服务端一个结果，否则 agent 永远挂着。
 * 提交空 answers 让服务端按「未作答」处理。
 */
/**
 * 待答问题面板（v0.25.0 重做，对齐 dsh-web）。
 *
 * ## 为什么改成底部卡片而不是居中弹窗
 *
 * ask_user_question 是**阻塞式**的：agent 停在工具调用里等回答。
 * 用户需要一边看上面的对话（问题从哪来、上下文是什么），一边做选择。
 * 居中模态框把整屏盖住，那点上下文就没了。
 *
 * ## 层级（对齐参考样式）
 *
 * ```
 * 确认公司主体                        ⌄   ✕   ← 标题栏，可折叠
 * 你入职的是哪家？                              ← 问题，加粗
 * （搜索结果里有两个同名的「华睿」）            ← 说明，灰
 *
 * ╭─────────────────────────────────╮
 * │ ①  华睿科技（iRayple）…          │           ← 选中态有边框
 * │    [推荐]                        │           ← 第一个选项自动标记
 * │    大华子公司，做机器视觉…       │           ← 详情，灰
 * ╰─────────────────────────────────╯
 * ╭─────────────────────────────────╮
 * │ ②  杭州华睿信息技术…            │
 * ╰─────────────────────────────────╯
 *
 * ‹ 1/2 ›              [跳过]  [提交]
 * ```
 */
@Composable
fun PendingQuestionDialog(
    pending: CompatApi.PendingQuestion,
    onAnswer: (String, List<CompatApi.AnswerItem>) -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val questions = pending.questions
    // 逐题的选中态：questionId → 选中的标签集合
    val selections = remember(pending.callId) { mutableStateMapOf<String, Set<String>>() }
    // 开放式输入：questionId → 文本
    val customs = remember(pending.callId) { mutableStateMapOf<String, String>() }
    var page by remember(pending.callId) { mutableIntStateOf(0) }
    var collapsed by remember(pending.callId) { mutableStateOf(false) }

    val current = questions.getOrNull(page.coerceIn(0, (questions.size - 1).coerceAtLeast(0)))

    Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                // 底部对齐：卡片贴在下缘，上方留出对话
                .padding(horizontal = 12.dp)
                .padding(bottom = 92.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = scheme.surfaceContainerHigh,
                tonalElevation = 6.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    // ── 标题栏 ────────────────────────────────
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { collapsed = !collapsed }
                            .padding(start = 20.dp, end = 8.dp, top = 14.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = current?.header?.takeIf { it.isNotBlank() } ?: "需要你的确认",
                            style = MaterialTheme.typography.titleSmall,
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            imageVector = AppIcons.ChevronDown,
                            contentDescription = if (collapsed) "展开" else "收起",
                            tint = scheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(20.dp)
                                .graphicsLayer { rotationZ = if (collapsed) 180f else 0f },
                        )
                        Spacer(Modifier.width(4.dp))
                        IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                            Text("✕", color = scheme.onSurfaceVariant)
                        }
                    }

                    if (!collapsed && current != null) {
                        // ── 问题正文 ──────────────────────────
                        Column(Modifier.padding(horizontal = 20.dp)) {
                            Text(
                                text = current.question,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = scheme.onSurface,
                            )
                            current.detail?.takeIf { it.isNotBlank() }?.let {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = it,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                        }

                        Spacer(Modifier.height(14.dp))

                        // ── 选项 / 开放输入 ──────────────────
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 340.dp)
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (current.options.isEmpty()) {
                                OutlinedTextField(
                                    value = customs[current.id] ?: "",
                                    onValueChange = { customs[current.id] = it },
                                    placeholder = { Text("输入你的回答") },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            } else {
                                current.options.forEachIndexed { idx, opt ->
                                    val sel = selections[current.id].orEmpty()
                                    val checked = opt.label in sel
                                    QuestionOptionCard(
                                        index = idx + 1,
                                        label = opt.label,
                                        description = opt.description,
                                        // 第一个选项标「推荐」：与 dsh-web 一致，
                                        // 服务端不下发该字段，纯前端约定。
                                        recommended = idx == 0,
                                        checked = checked,
                                        onClick = {
                                            selections[current.id] = if (current.multiSelect) {
                                                if (checked) sel - opt.label else sel + opt.label
                                            } else {
                                                setOf(opt.label)
                                            }
                                        },
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(12.dp))

                        // ── 动作行 ────────────────────────────
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            // 分页：多题时才出现
                            if (questions.size > 1) {
                                IconButton(
                                    onClick = { if (page > 0) page-- },
                                    enabled = page > 0,
                                    modifier = Modifier.size(32.dp),
                                ) { Text("‹") }
                                Text(
                                    text = (page + 1).toString() + "/" + questions.size,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                )
                                IconButton(
                                    onClick = { if (page < questions.size - 1) page++ },
                                    enabled = page < questions.size - 1,
                                    modifier = Modifier.size(32.dp),
                                ) { Text("›") }
                            }
                            Spacer(Modifier.weight(1f))
                            // 跳过：把当前题留空提交（服务端按「没选」处理）
                            TextButton(onClick = {
                                val answers = questions.map { q ->
                                    CompatApi.AnswerItem(
                                        q.id,
                                        selections[q.id]?.toList() ?: emptyList(),
                                        customs[q.id]?.takeIf { it.isNotBlank() },
                                    )
                                }
                                onAnswer(pending.callId, answers)
                            }) { Text("跳过") }
                            Spacer(Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    val answers = questions.map { q ->
                                        CompatApi.AnswerItem(
                                            q.id,
                                            selections[q.id]?.toList() ?: emptyList(),
                                            customs[q.id]?.takeIf { it.isNotBlank() },
                                        )
                                    }
                                    onAnswer(pending.callId, answers)
                                },
                            ) { Text("提交") }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 单个选项卡片。
 *
 * 选中态用**边框 + 底色**双重标识：只改边框在一堆深色卡片里不够显眼，
 * 只改底色又会被壁纸干扰。
 */
@Composable
private fun QuestionOptionCard(
    index: Int,
    label: String,
    description: String?,
    recommended: Boolean,
    checked: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val borderColor = if (checked) scheme.primary else scheme.outlineVariant
    val bg = if (checked) scheme.primary.copy(alpha = 0.08f) else androidx.compose.ui.graphics.Color.Transparent

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(if (checked) 1.5.dp else 1.dp, borderColor, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        // 圆形序号
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(scheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = index.toString(),
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal,
                ),
                color = scheme.onSurface,
            )
            if (recommended) {
                Spacer(Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(scheme.primary.copy(alpha = 0.16f))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = "推荐",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.primary,
                    )
                }
            }
            description?.takeIf { it.isNotBlank() }?.let {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * 找到「本次提问」在列表中的下标（v0.18.5）。
 *
 * 判据：**最后一条 role == USER 的消息**。
 *
 * 为什么这样就够 —— 一轮对话的结构是「用户提问 → 助手回答」，
 * 所以最后一条用户消息必然是本轮提问的开头。不需要额外的 turn 编号，
 * 也不依赖服务端给任何东西。
 *
 * 边界：
 *   · 没有用户消息（空会话）→ 返回 -1，调用方不动作
 *   · 最后一条用户消息已经是第一条 → 跳过去等于回到顶部，语义上正确
 */
private fun jumpToQuestionIndex(messages: List<cd.ptrel.dshpostapi.ui.chat.UiMessage>): Int {
    for (i in messages.indices.reversed()) {
        if (messages[i].role == cd.ptrel.dshpostapi.ui.chat.MessageRole.USER) return i
    }
    return -1
}

/**
 * 浮动跳转胶囊（v0.18.5）。
 *
 * 半透明底 + 描边，与玻璃表面同一套语言 —— 但**不做模糊**：
 * 它浮在内容之上且会移动，每帧重算模糊不值得（同 GlassSurface 的判断）。
 */
@Composable
private fun JumpChip(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    val colors = cd.ptrel.dshpostapi.ui.theme.LocalChatColors.current
    Row(
        modifier = Modifier
            .clip(androidx.compose.foundation.shape.CircleShape)
            .background(colors.card.copy(alpha = 0.86f))
            .border(
                1.dp,
                colors.outline.copy(alpha = 0.5f),
                androidx.compose.foundation.shape.CircleShape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp),
        )
        androidx.compose.foundation.layout.Spacer(Modifier.size(4.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}


// ─── v0.27.9：模型选择（对齐网页端 composer 的模型位 / /model 弹窗）──────────

/** 当前模型对应推理等级的显示名（模型没有 reasoning 元数据时返回 null → 不显示后缀）。 */
private fun currentEffortLabel(entry: CompatApi.ModelEntry?, sel: CompatApi.ModelSelection?): String? {
    val reasoning = entry?.reasoning ?: return null
    val eff = sel?.reasoningEffort ?: reasoning.defaultEffort
    if (eff == null) return "Default"
    return reasoning.efforts.firstOrNull { it.id == eff }?.name ?: eff
}

/**
 * 输入栏上方的模型按钮（v0.27.9）。
 *
 * 显示：`模型名 · 推理等级`（没有推理元数据时只有模型名）；
 * 目录没加载到时显示「正在加载模型…」/「选择模型」。
 * 高度通过 [onHeight] 回传 —— 消息列表 bottom padding 要把它算进去（否则最后一条被它压住）。
 */
@Composable
private fun ModelChip(
    catalog: CompatApi.ModelCatalog?,
    error: String?,
    onClick: () -> Unit,
    onHeight: (androidx.compose.ui.unit.Dp) -> Unit,
) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val cur = catalog?.effectiveSelection
    val entry = catalog?.entryOf(cur)
    val effortLabel = currentEffortLabel(entry, cur)
    val name = when {
        cur == null -> if (catalog == null) "正在加载模型…" else "选择模型"
        entry == null -> cur.model
        else -> entry.name
    }
    val label = if (effortLabel.isNullOrEmpty()) name else name + " · " + effortLabel
    androidx.compose.foundation.layout.Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp)
            .onGloballyPositioned { coords ->
                onHeight(with(density) { coords.size.height.toDp() })
            },
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        Text(
            text = label + " ▾",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(50))
                .clickable(onClick = onClick)
                .padding(horizontal = 8.dp, vertical = 4.dp),
        )
        if (!error.isNullOrEmpty()) {
            Spacer(Modifier.size(8.dp))
            Text(
                text = error,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

/**
 * 模型选择弹层（v0.27.9）。
 *
 * 两页：① 模型列表（按 provider 分组；点模型 → 提交，带该模型的 defaultEffort）
 *       ② 推理等级（当前模型的 efforts；含「Default」项当模型没有 defaultEffort 时）。
 *
 * 与网页端一致的取舍：
 *   · deepseek-account / deepseek-api 两个 provider 不列 `off`（除非它是该模型的 defaultEffort）
 *   · 点「当前已选中的模型」= 关闭（不重复提交）
 */
@Composable
private fun ModelPickerDialog(
    catalog: CompatApi.ModelCatalog?,
    current: CompatApi.ModelSelection?,
    onDismiss: () -> Unit,
    onPick: (provider: String, model: CompatApi.ModelEntry, effort: String?) -> Unit,
) {
    var effortPage by remember { mutableStateOf(false) }
    val colors = LocalChatColors.current

    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        },
        title = {
            Text(
                text = if (effortPage) "推理等级" else "选择模型",
                style = MaterialTheme.typography.titleMedium,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(androidx.compose.foundation.rememberScrollState()),
            ) {
                if (effortPage) {
                    val curEntry = catalog?.entryOf(current)
                    val reasoning = curEntry?.reasoning
                    val efforts = reasoning?.efforts.orEmpty()
                    val defaultEffort = reasoning?.defaultEffort
                    if (curEntry == null || reasoning == null || efforts.isEmpty()) {
                        Text(
                            text = "当前模型没有可选的推理等级",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.placeholder,
                        )
                    } else {
                        Text(
                            text = curEntry.name,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.placeholder,
                        )
                        val hidesOff = current?.provider == "deepseek-account" || current?.provider == "deepseek-api"
                        val offered = if (hidesOff) efforts.filter { it.id != "off" || it.id == defaultEffort } else efforts
                        val effective = current?.reasoningEffort ?: defaultEffort
                        if (defaultEffort == null) {
                            ModelOptionRow(
                                title = "Default",
                                subtitle = null,
                                selected = effective == null,
                                onClick = { if (current != null) onPick(current.provider, curEntry, null) },
                            )
                        }
                        offered.forEach { e ->
                            ModelOptionRow(
                                title = e.name,
                                subtitle = e.description,
                                selected = effective == e.id,
                                onClick = { if (current != null) onPick(current.provider, curEntry, e.id) },
                            )
                        }
                    }
                } else {
                    val curEntry = catalog?.entryOf(current)
                    if (current != null && curEntry?.reasoning != null) {
                        ModelOptionRow(
                            title = "推理等级：" + (currentEffortLabel(curEntry, current) ?: "Default"),
                            subtitle = null,
                            selected = false,
                            onClick = { effortPage = true },
                        )
                        Spacer(Modifier.size(6.dp))
                    }
                    when {
                        catalog == null -> Text(
                            text = "正在加载模型…",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.placeholder,
                        )
                        catalog.groups.isEmpty() -> Text(
                            text = "暂无可用模型",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.placeholder,
                        )
                        else -> catalog.groups.forEach { g ->
                            Text(
                                text = g.name,
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.placeholder,
                                modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                            )
                            g.models.forEach { m ->
                                val isCur = current?.provider == g.id && current.model == m.id
                                ModelOptionRow(
                                    title = m.name + (m.badge?.let { " · " + it } ?: ""),
                                    subtitle = m.description,
                                    selected = isCur,
                                    onClick = {
                                        if (isCur) onDismiss()
                                        else onPick(g.id, m, m.reasoning?.defaultEffort)
                                    },
                                )
                            }
                        }
                    }
                    catalog?.failures?.forEach { f ->
                        Text(
                            text = f,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
        },
    )
}

/** 弹层里的一行（模型 / 推理等级）：标题 + 可选副标题 + 选中勾。 */
@Composable
private fun ModelOptionRow(
    title: String,
    subtitle: String?,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalChatColors.current
    androidx.compose.foundation.layout.Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (!subtitle.isNullOrEmpty()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.placeholder,
                )
            }
        }
        if (selected) {
            Text(
                text = "✓",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
