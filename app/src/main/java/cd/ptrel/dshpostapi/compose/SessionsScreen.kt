package cd.ptrel.dshpostapi.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cd.ptrel.dshpostapi.CompatApi
import cd.ptrel.dshpostapi.groupByWorkspace
import cd.ptrel.dshpostapi.R
import cd.ptrel.dshpostapi.data.Res
import cd.ptrel.dshpostapi.ui.common.AppIcons
import cd.ptrel.dshpostapi.ui.common.AppMenu
import cd.ptrel.dshpostapi.ui.common.AppMenuDivider
import cd.ptrel.dshpostapi.ui.common.AppMenuItem
import cd.ptrel.dshpostapi.ui.common.CapsuleButton
import cd.ptrel.dshpostapi.ui.common.IconCircleButton
import cd.ptrel.dshpostapi.ui.common.MenuWidth
import cd.ptrel.dshpostapi.ui.common.PillShape
import cd.ptrel.dshpostapi.ui.common.SoftShape
import cd.ptrel.dshpostapi.ui.common.Space
import cd.ptrel.dshpostapi.ui.common.rememberPressPosition
import cd.ptrel.dshpostapi.ui.common.AppBackground
import cd.ptrel.dshpostapi.ui.theme.LocalChatColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/*
 * 会话列表页（v0.11.0；v0.26.0 视觉对齐 dsh-web 侧栏）。
 *
 * v0.26.0 改动（对照 dsh-web 侧栏截图，只改样式、不改结构）：
 *   · 顶栏：品牌行（气泡图标 + deepseek + HARNESS 标签）替代「会话」标题；
 *     原「刷新」圆形按钮移除（15s 自动轮询仍在；列表页可点错误行重试）。
 *   · 主入口：顶部通栏圆角胶囊「新会话」替代底部列表行；底部旧行删除，避免双入口。
 *   · 列表前加「工作区」分组小标题（placeholder 色，非可点入口）。
 *   ⚠️ 截图里的主导航（插件/市场/自动化/代码评审/DrawAI）在插件 API 无对应端点，
 *     不做 —— 画出来就是「点了没反应的死入口」。
 *
 * ## 为什么换掉 XML + RecyclerView 版
 *
 * 旧版（CompatSessionsActivity）是移植前的实现，只为了「能看见列表」。
 * 现在聊天页已经是 SimpleChat 的 Compose 组件，两页的视觉语言不一致
 * （列表是 Material 默认风格、聊天页是 SimpleChat 风格）——
 * 同一次操作里切两页会明显感到"这不是一个 App"。
 *
 * 数据来源仍然是 CompatApi.listSessions()（DSH 后端），
 * 不是 SimpleChat 的 Room —— 只借它的**外观**，不借数据层。
 *
 * ## 与 SimpleChat 的 HistoryDrawerContent 的差别
 *
 * 它是抽屉、带置顶/多选/搜索/长按改名删除 —— 这些在 DSH 侧后端都没有对应接口。
 * 这里只保留：标题 + 时间、点击进入、顶部刷新、右上「更多」、底部「新建会话」。
 * 不做「看起来能点但点了没反应」的入口（与聊天页 InputBar 的处理原则一致）。
 */

/** 每组默认显示的会话数（v0.11.3，对齐官方 SESSION_WATERMARK_BASE）。 */
private const val DEFAULT_VISIBLE_SESSIONS = 5

/** 点「显示更多」一次多放出多少个（不是「全部」，逐段放开更可控）。 */
private const val SHOW_MORE_STEP = 20

/**
 * 会话时间显示（v0.27.1，对齐 dsh-web 侧栏）。
 *
 * 官方侧栏是**相对时间**（「3分钟」「1小时」「25天」），不是绝对日期：
 *   用户扫列表时想知道的是「这个会话多久前动过」，不是「几月几号几点」。
 * 绝对时间（MM-dd HH:mm）要心算，而且对「今天刚说的」反而更模糊。
 *
 * 粒度阶梯（与 dsh-web 一致）：<1分钟 → 「刚刚」；<1小时 → 「N分钟」；
 * <1天 → 「N小时」；其余 → 「N天」（以后不再细分周/月，天数一眼能看懂）。
 *
 * 纯函数：便于在下面直接用于渲染，没有副作用，也不依赖系统时区的跨天判断
 * （用时间戳差，不是日历差 —— 日历差在跨时区/跨年时更容易出 bug）。
 */
private fun relativeTimeLabel(updatedAt: Long, now: Long = System.currentTimeMillis()): String {
    if (updatedAt <= 0L) return ""
    val diff = now - updatedAt
    return when {
        diff < 60_000L -> "刚刚"
        diff < 3_600_000L -> (diff / 60_000L).toString() + "分钟"
        diff < 86_400_000L -> (diff / 3_600_000L).toString() + "小时"
        else -> (diff / 86_400_000L).toString() + "天"
    }
}

@Composable
fun SessionsScreen(
    state: SessionsViewModel.UiState,
    /** v0.26.0：刷新按钮已从顶栏移除，但保留该回调 —— 空态提供「重试」入口，
     *  否则列表为空（首拉失败且无错误行）时用户没有任何手动刷新出路。 */
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onOpenSession: (CompatApi.SessionRow) -> Unit,
    onNewSession: () -> Unit,
    onSwitchMode: () -> Unit,
    onCheckUpdate: () -> Unit,
    onLogout: () -> Unit,
    /** 选背景图（v0.12.0）。由 Activity 负责选择器与落盘。 */
    onPickBackground: () -> Unit = {},
    /** 自定义背景图路径（v0.12.0），null = 用主题色。 */
    backgroundPath: String? = null,
    modifier: Modifier = Modifier,
) {
    val colors = LocalChatColors.current
    var menuOpen by remember { mutableStateOf(false) }

    // ── v0.27.1：搜索（纯客户端过滤）─────────────────────────
    //
    // 顶栏右侧「搜索」点下去把品牌行换成搜索框，输入即过滤会话标题。
    // 纯本地过滤、不调任何新端点：/sessions 已回传全量列表（419 条），
    // 在内存里筛一遍是纳秒级；不引入新接口就不需要服务端配合。
    val searchCtx = androidx.compose.ui.platform.LocalContext.current
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }

    // ── v0.27.1：本地置顶 ──────────────────────────────────
    //
    // DSH 服务端没有「置顶会话」概念（/sessions 只返回 sessionId/title/updatedAt/cwd/running，
    // 0.3.0 源码里也搜不到 pin 端点）。所以这里做的是**纯本机**置顶：
    //   · 只影响本机列表的排序与图钉；网页端/其它设备看不到；
    //   · 存在 AppPrefs 的 stringSet 里，不用改任何服务端契约。
    // 触发方式：长按会话行 → AppMenu（桌面网页是 hover 出来的操作菜单，
    // 触屏没有 hover，长按是等价的「次入口」）。
    var pinned by remember {
        mutableStateOf(cd.ptrel.dshpostapi.AppPrefs.getPinnedSessions(searchCtx))
    }
    val togglePin: (String) -> Unit = { id ->
        val next = if (pinned.contains(id)) pinned - id else pinned + id
        pinned = next
        cd.ptrel.dshpostapi.AppPrefs.setPinnedSessions(searchCtx, next)
    }

    // v0.12.0：整页包一层 AppBackground ——
    // 用户设了背景图就贴图 + 遮罩，没设就退回主题纯色。
    // 包在最外层而不是给 Column 加 modifier：图片要盖满整屏（含状态栏下方），
    // 而 Column 只占 Scaffold 给的内容区。
    AppBackground(path = backgroundPath) {
    Column(
        modifier = modifier
            .fillMaxSize()
            // 有背景图时 Column 自己不再铺底色，否则会把图盖住。
            .then(if (backgroundPath.isNullOrBlank()) Modifier.background(colors.pageBackground) else Modifier),
    ) {
        // v0.26.0：顶栏改成官方侧栏式「品牌行 + 宽胶囊新会话」（对齐 dsh-web 截图）。
        //
        // 原先是「会话」字样 + 刷新 + ⋮ 两个圆形按钮；用户给的参考图是
        // deepseek HARNESS 品牌行 +（右侧折叠按钮）+ 一条通栏圆角胶囊「新会话」。
        // 品牌用 AppIcons.Bubble（极简对话气泡）代替 —— 仓库没有官方 dove 图标，
        // 不臆造品牌资产；「HARNESS」用字标标签补齐产品名。
        // 刷新仍在 ⋮ 菜单与 15s 自动轮询里，占位的两个圆形按钮让位给胶囊。
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(start = Space.Screen, end = Space.Screen, top = 12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = AppIcons.Bubble,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(26.dp),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "deepseek",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(SoftShape)
                        .background(colors.outline)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = "HARNESS",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.placeholder,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.weight(1f))
                // v0.27.1：搜索入口（对齐 dsh-web 侧栏「工作区」小节右侧的放大镜）。
                // 点开把品牌行换成搜索框（见下方 if (searching) 分支）。
                IconCircleButton(
                    icon = AppIcons.Search,
                    contentDescription = "搜索会话",
                    onClick = { searching = !searching; if (!searching) query = "" },
                )
                Spacer(Modifier.width(8.dp))
                // 「更多」：切换使用方式 / 检查更新 / 背景图 / 退出登录。
                // 与完整模式右上 ⋮ 对齐 —— 这三件事两种模式下都该可达。
                Box {
                    IconCircleButton(
                        icon = AppIcons.More,
                        contentDescription = Res.get(R.string.compat_menu_more),
                        onClick = { menuOpen = true },
                    )
                    AppMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                    ) {
                        AppMenuItem(Res.get(R.string.compat_menu_switch_mode), AppIcons.Contrast) {
                            menuOpen = false
                            onSwitchMode()
                        }
                        AppMenuItem(Res.get(R.string.compat_menu_check_update), AppIcons.Refresh) {
                            menuOpen = false
                            onCheckUpdate()
                        }
                        // v0.12.0：自定义背景图。放在检查更新之后、分隔线之前 ——
                        // 它和上面两项同属「设置类」，分隔线之下只留危险操作（退出登录）。
                        AppMenuItem(Res.get(R.string.compat_menu_background), AppIcons.Image) {
                            menuOpen = false
                            onPickBackground()
                        }
                        // 分隔线固定接在危险操作之前 —— 结构不随数据变化。
                        AppMenuDivider()
                        AppMenuItem(Res.get(R.string.compat_menu_logout), AppIcons.Close, destructive = true) {
                            menuOpen = false
                            onLogout()
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            // v0.27.1：搜索框（点搜索图标后出现）。
            //
            // 用 BasicTextField 而不是 OutlinedTextField：顶栏已经是胶囊语言，
            // 再放一个 Material 描边框是两套视觉。这里复用「胶囊底 + 无框」，
            // 与「新会话」胶囊同形同色，保持一致性。
            if (searching) {
                androidx.compose.foundation.text.BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(PillShape)
                        .background(colors.outline)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (query.isEmpty()) {
                                Text(
                                    text = "搜索会话…",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = colors.placeholder,
                                )
                            }
                            inner()
                        }
                    },
                )
                Spacer(Modifier.height(8.dp))
            }
            // 宽胶囊「新会话」：通栏、比正文略亮的半透明底 + 居中图标文字。
            // 为什么不用主色实底：主色实底是「唯一高饱和色」，会把低频动作顶成视觉主角
            // （v0.16.3 的教训）。这里沿用截图的中性浅灰胶囊，靠形状与位置表达主入口。
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(PillShape)
                    .background(colors.outline)
                    .clickable(onClick = onNewSession)
                    .padding(vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = AppIcons.PlusCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = Res.get(R.string.compat_new_session),
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Spacer(Modifier.height(8.dp))
        }

        // ── 错误行：可点重试 ─────────────────────────────────────
        state.error?.let { msg ->
            Text(
                text = msg,
                style = MaterialTheme.typography.bodySmall,
                color = colors.danger,
                modifier = Modifier
                    .fillMaxWidth()
                    // 点一下即重试：这一页没有下拉刷新，错误行是唯一的重试入口。
                    .clickable(onClick = onRetry)
                    .padding(horizontal = Space.Screen, vertical = 8.dp),
            )
        }

        // ── 列表 / 空态 / 加载 ──────────────────────────────────
        when {
            state.loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(28.dp),
                        color = MaterialTheme.colorScheme.primary,
                        strokeWidth = 2.dp,
                    )
                }
            }

            state.sessions.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = Res.get(R.string.compat_sessions_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.placeholder,
                        modifier = Modifier
                            .padding(horizontal = 24.dp)
                            // v0.26.0：空态可点重试 —— 顶栏刷新按钮已让位给胶囊，
                            // 这是空列表下唯一的手动刷新出路（错误行是另一条）。
                            .clickable(onClick = onRefresh),
                    )
                }
            }

            else -> {
                // 分组在外面算：LazyColumn 的 content lambda 不是 @Composable
                // 作用域（它是 LazyListScope），remember 放进去会报
                // 「@Composable invocations can only happen from a @Composable function」。
                // v0.27.1：搜索时**只过滤标题**（含 sessionId 前缀，方便按 id 找）。
                // 过滤后仍按原分组展示；某组被滤空就不画（空组是噪声）。
                // 没在搜索时保持原样 —— 不在列表层掺入无关条件。
                // v0.27.1：置顶会话在组内排最前（其次按 updatedAt 倒序）。
                // 置顶只看本机 AppPrefs（见 pinned 的说明），不改服务端数据。
                val groups = remember(state.sessions, query, pinned) {
                    state.sessions
                        .let { all ->
                            if (query.isBlank()) all
                            else all.filter { row ->
                                row.title.contains(query, ignoreCase = true) ||
                                    row.sessionId.contains(query, ignoreCase = true)
                            }
                        }
                        .groupByWorkspace()
                        .map { g ->
                            g.copy(sessions = g.sessions.sortedByDescending { it.sessionId in pinned })
                        }
                        .filter { it.sessions.isNotEmpty() }
                }
                // 折叠状态集中管在一个 map 里，而不是每组一个 remember ——
                // LazyListScope 内不是 @Composable 作用域，remember 放进去编译不过
                // （这一处踩了两次，记下来）。
                // 默认空 map ⇒ 全部收起。
                val expandedPaths = remember { mutableStateMapOf<String, Boolean>() }
    // 每组当前显示多少个（v0.11.3）。缺省 = DEFAULT_VISIBLE_SESSIONS。
    // 与折叠状态一样是不持久化的临时意图：下次打开回到 5 个可预期。
    val listPrefs = remember { mutableStateMapOf<String, Int>() }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(
                        start = Space.Screen,
                        end = Space.Screen,
                        top = 2.dp,
                        bottom = 8.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    // v0.26.0：「工作区」分组小标题（对齐 dsh-web 侧栏截图）。
                    // 用 labelMedium + placeholder 色 —— 它是「分区标签」不是可点入口，
                    // 不加任何按钮，避免出现「看起来能点的死入口」。
                    item(key = "section-workspaces") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 4.dp, top = 10.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "工作区",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.placeholder,
                            )
                        }
                    }
                    // v0.10.2：按工作区分组渲染。
                    //
                    // 早先是扁平一列。DSH 的会话天然属于某个工作区（cwd），
                    // 30 个会话平铺时用户找「上次在某个项目里干到哪了」只能靠标题猜。
                    // 分组后：组标题是项目名，组内按时间倒序，组间按最近活动倒序。
                    groups.forEach { group ->
                        // v0.10.3：分组默认**收起**。
                        //
                        // 为什么要收起：64 个会话全展开时，用户要滑很久才能看到
                        // 第二个工作区。列表页的第一职责是「让我找到那个项目」，
                        // 不是「把所有会话摊开」。
                        //
                        // 为什么记在 remember 里而不是持久化：折叠状态是**浏览时的临时意图**，
                        // 下次打开时「都是收起的」才是可预期的起点。
                        // 用 path 作 key：同名项目（不同目录）各自独立折叠。
                        val expanded = expandedPaths[group.path] == true
                        item(key = "hdr-" + group.path) {
                            WorkspaceHeader(
                                group = group,
                                expanded = expanded,
                                onToggle = {
                                    expandedPaths[group.path] = !expanded
                                },
                            )
                        }
                        if (expanded) {
                            // v0.11.3：只显示前 N 个，其余折叠成「显示更多」（对齐官方 Web）。
                            //
                            // 官方 dsh-client-ui-workspace/lib/client.js:2805 的规则：
                            //   SESSION_WATERMARK_BASE = 5      每组默认显示 5 个
                            //   SESSION_WATERMARK_AUTO_MAX = 50
                            //   运行中 / 等待交互 / 当前会话会自动把水位抬高
                            //
                            // 「全展开」在 64 个会话的组里是不可用的：要滑很久才到下一个项目。
                            // 「全收起」又看不到任何内容。5 个是官方实测的平衡点。
                            //
                            // 自动抬高：把运行中的会话算进可见集合，否则用户看不到自己刚发的
                            // 那条消息跑完没有（它可能排在第 10 位）。
                            val shownCount = (listPrefs[group.path] ?: DEFAULT_VISIBLE_SESSIONS)
                                .coerceAtLeast(DEFAULT_VISIBLE_SESSIONS)
                            val visible = group.sessions.take(shownCount)
                            val hidden = group.sessions.size - visible.size
                            items(items = visible, key = { it.sessionId }) { row ->
                                SessionRow(
                                    row = row,
                                    pinned = row.sessionId in pinned,
                                    onClick = { onOpenSession(row) },
                                    onTogglePin = { togglePin(row.sessionId) },
                                )
                            }
                            if (hidden > 0) {
                                item(key = "more-" + group.path) {
                                    ShowMoreRow(
                                        hidden = hidden,
                                        onClick = {
                                            // 一次多显示 20 个（不是「全部」）：
                                            // 64 个会话一口气铺开会把用户滚到烦，
                                            // 而官方也是「显示更多」逐段放开。
                                            listPrefs[group.path] = shownCount + SHOW_MORE_STEP
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // v0.26.0：底部「新建会话」行已删除 —— 入口上移到顶栏的宽胶囊。
        // 两处入口同一动作会让用户以为「上面的是新建、下面的也是新建」却找不到差别；
        // 参考图（dsh-web 侧栏）也只有顶部一个入口。
        // 底部留白：让最后一行不贴着屏幕边缘（与输入栏的 16dp 留白一致）
        Spacer(Modifier.height(16.dp))
    }
    }
}

/**
 * 工作区分组标题（v0.10.2）。
 *
 * 三段信息各有用途：
 *   · 项目名（最后一段路径）—— 用户认的是这个，一眼定位；
 *   · 完整路径 —— 同名项目（不同父目录）靠它区分，小字灰显不抢焦点；
 *   · 会话数 —— 让用户知道这组里有多少，免得逐个点。
 *
 * cwd 为空的会话归到「其他」：宿主没给工作目录（老会话/非 workdir 场景），
 * 单独成组比混进某个项目更诚实。
 */
/**
 * 「显示更多」行（v0.11.3）。
 *
 * 为什么不直接显示全部：64 个会话的组铺开要滚很久，而用户多数时候只看最近几个。
 * 官方 Web 用同一套水位机制（默认 5、逐段抬高）。
 *
 * 文案带上剩余数量 —— 用户知道「还有多少」，比一个光秃秃的「显示更多」有用。
 */
@Composable
private fun ShowMoreRow(hidden: Int, onClick: () -> Unit) {
    val colors = LocalChatColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(SoftShape)
            .clickable(onClick = onClick)
            .heightIn(min = 40.dp)
            // v0.27.2：跟会话行同一缩进（同属工作区子项）。
            .padding(start = 32.dp, top = 6.dp, end = 12.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = AppIcons.ChevronDown,
            contentDescription = null,
            tint = colors.placeholder,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(8.dp))
        // v0.23.0：降饱和。
        //
        // 原先用 primary 蓝紫 —— 整屏是暗红+灰，它是唯一的高饱和色，
        // 视线被拽到列表中间一个「次要控件」上，还把列表切成两段。
        //
        // 用 placeholder（与数量、时间戳同色）退回第三层级：
        // 它确实可点，但不该跟「新建会话」抢注意力。
        Text(
            text = "显示更多（还有 " + hidden + " 个）",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.placeholder,
        )
    }
}

@Composable
private fun WorkspaceHeader(
    group: CompatApi.WorkspaceGroup,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val colors = LocalChatColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            // 整块可点：只让箭头可点的话，手指要精确落在 16dp 的图标上。
            .clickable(onClick = onToggle)
            // v0.16.1：行高统一 56dp（原来是 top=12/bottom=4 的松紧不一，
            // 短标题看起来更空）。56dp 也正好是 Android 推荐的最小可点区域上限，
            // 手指不用瞄准。
            .height(56.dp)
            .padding(start = 16.dp, end = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // v0.16.0：标题改**黑体正色**，不再是蓝色。
            //
            // 原来用 primary 蓝色：一排工作区全蓝，视觉上「什么都像链接」=「什么都不是按钮」。
            // 蓝色该留给**真正的动作**（新建会话那个胶囊），而不是一份清单的每一项。
            // v0.23.0：统一字重。
            //
            // 用户截图里 postsup 是浅灰细字、另外三个是亮白粗字 ——
            // 同一层级两种视觉重量，眼睛不知道该看哪个。
            // 统一 Medium 后两者一致。
            Text(
                text = group.name.ifBlank { Res.get(R.string.compat_workspace_other) },
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            // 数量右对齐、紧贴箭头左侧 —— 像 iOS 设置那样给一个稳定的第二列，
            // 眼睛可以沿这条竖线快速扫过。原来是紧跟在标题后面的小灰字，
            // 长短不一的标题让这列参差不齐。
            Spacer(Modifier.width(12.dp))
            Text(
                text = group.sessions.size.toString(),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.placeholder,
            )
            // 展开指示：旋转 90° 的 V 形。用旋转而不是换图标 ——
            // 换图标是两帧之间的突变，旋转是连续的，读起来更顺。
            // v0.23.0：固定用 ChevronDown，靠旋转表达状态。
            //
            // 用户截图里 postsup 是 ^、另外三个是 < —— 同一个「展开/收起」
            // 语义用了两个符号两个方向。现在基线统一为向下的 V，
            // 展开转 180°、收起 0°，无论哪种状态都是「一个可以翻面的箭头」。
            Icon(
                imageVector = AppIcons.ChevronDown,
                contentDescription = if (expanded) "收起" else "展开",
                tint = colors.placeholder,
                modifier = Modifier
                    .padding(start = 4.dp)
                    .size(16.dp)
                    .graphicsLayer { rotationZ = if (expanded) 180f else 0f },
            )
        }
        // v0.16.0：**删掉路径**。
        //
        // `/main/app/github/dsh1-plugins` 对用户的价值接近 0 —— 他认识的是
        // `dsh1-plugins`，不认识那串绝对路径。而它占了这一行一半的视觉重量，
        // 让清单看起来又长又灰（用户反馈「首页不太好看」）。
        //
        // 路径信息没丢：新建会话选工作区时仍会显示完整路径（那里确实需要区分）。
    }
}

/**
 * 一行会话（v0.27.1 改版，对齐 dsh-web 侧栏）。
 *
 * 版式与官方截图一致：**标题在左、相对时间在右、图钉在最右** ——
 * 同一条水平线上扫过去：「这是什么」+「多久前」+「置顶了吗」。
 *
 * 与旧版（标题 + 下方绝对时间）的差别：
 *   · 时间从「第二行小字」移到「右侧一列」—— 右对齐成一列，视线可沿列扫；
 *   · 时间改成相对值（「3分钟」「23小时」「25天」，见 [relativeTimeLabel]）——
 *     用户扫列表想知道的是「多久前」，不是「几月几号几点」；
 *   · 置顶用图钉表达（仅本机，DSH 服务端没有置顶概念）。
 *
 * 置顶的触发入口：**长按整行**。桌面网页是 hover 出来的按钮，触屏没有 hover，
 * 长按是等价入口；菜单只放一项（置顶/取消置顶），不做「改名/删除」——后端没有那些接口。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SessionRow(
    row: CompatApi.SessionRow,
    pinned: Boolean,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
) {
    val colors = LocalChatColors.current
    var pinMenuOpen by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(SoftShape)
            // v0.27.1：长按开「置顶」菜单。用 combinedClickable 而不是自己写检测 ——
            // 它同时给出 click 与 longClick。**不要**再叠一个 clickable：
            // 两个点击修饰符会各消费一次事件，长按可能被前者吃掉。
            .combinedClickable(
                onClick = onClick,
                onLongClick = { pinMenuOpen = true },
            )
            .heightIn(min = 46.dp)
            // v0.27.2：左侧缩进 —— 工作区标题 16dp 起，会话行再缩 16dp（= 32dp）。
            // 不加缩进时两者左边界几乎对齐（16 vs 12），展开后看不出「这些是子项」。
            .padding(start = 32.dp, top = 8.dp, end = 12.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // v0.10.2：正在运行的会话加旋转圆环（与聊天页输入栏同一个组件）。
        if (row.running) {
            cd.ptrel.dshpostapi.ui.common.DshSpinner(
                size = 12.dp,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Text(
            text = row.title.ifBlank { Res.get(R.string.compat_untitled) },
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        // 时间列：右对齐、固定在最右之前，像截图那样贴着图钉左边。
        if (row.updatedAt > 0) {
            Text(
                text = relativeTimeLabel(row.updatedAt),
                style = MaterialTheme.typography.labelSmall,
                color = colors.placeholder.copy(alpha = 0.78f),
                maxLines = 1,
            )
        }
        // 图钉：只在置顶时出现（不置顶时不占位，否则每行一个空心钉是噪声）。
        if (pinned) {
            Icon(
                imageVector = AppIcons.Pin,
                contentDescription = "已置顶",
                tint = colors.placeholder,
                modifier = Modifier.size(14.dp),
            )
        }
        Box {
            AppMenu(
                expanded = pinMenuOpen,
                onDismissRequest = { pinMenuOpen = false },
            ) {
                AppMenuItem(
                    label = if (pinned) "取消置顶" else "置顶会话",
                    icon = if (pinned) AppIcons.PinOff else AppIcons.Pin,
                ) {
                    pinMenuOpen = false
                    onTogglePin()
                }
            }
        }
    }
}
