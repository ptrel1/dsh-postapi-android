package cd.ptrel.dshpostapi.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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

/** 时间列的格式。全局复用一个：SimpleDateFormat 不是线程安全的，但只在这里、只在主线程用。 */
private val SessionTimeFormat = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())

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
                val groups = remember(state.sessions) { state.sessions.groupByWorkspace() }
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
                                SessionRow(row = row, onClick = { onOpenSession(row) })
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
            .padding(horizontal = 12.dp, vertical = 6.dp),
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
 * 一行会话。
 *
 * 用 SimpleChat 抽屉里那套「整行一块浅底、44~46dp 行高、标题单行省略」，
 * 但**不做**长按菜单 —— DSH 后端没有改名 / 删除 / 置顶接口。
 */
@Composable
private fun SessionRow(
    row: CompatApi.SessionRow,
    onClick: () -> Unit,
) {
    val colors = LocalChatColors.current
    val (pressPosition, pressListener) = rememberPressPosition()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(pressListener)
            .clip(SoftShape)
            .clickable(onClick = onClick)
            .heightIn(min = 46.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // v0.23.0：**删掉每条会话前的相同图标**。
        //
        // 它不携带任何信息（10 条会话 = 10 个一样的方框+箭头），
        // 却占了横向 18dp + 间距 10dp ≈ 8% 的可用宽度，
        // 还把标题的起始位置往右推 —— 用户扫标题时要多跳一次。
        //
        // 唯一有信息量的状态是「正在运行」，那用一个点表达就够（见下）。
        
        // v0.10.2：正在运行的会话加一个状态点。
        //
        // 服务端 /sessions 一直有 running 字段，客户端却没解析 —— 用户看不出
        // 哪个会话在后台跑，只能挨个点进去确认。列表页最该一眼看出的就是这件事。
        if (row.running) {
            // v0.25.1：实心点改成旋转圆环。
            //
            // 实心点的问题是「它是状态还是装饰」分不清 —— 一个 8dp 的蓝点
            // 既可能是「正在运行」，也可能只是某种标记。
            // 圆环的**运动本身**就是信号：静止的点需要解释，转动的圆环不需要。
            //
            // 与聊天页输入栏同一个组件（SpinRing），语义一致：
            // 「有东西正在跑」。
            cd.ptrel.dshpostapi.ui.common.DshSpinner(
                size = 12.dp,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = row.title.ifBlank { Res.get(R.string.compat_untitled) },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (row.updatedAt > 0) {
                Spacer(Modifier.height(2.dp))
                // v0.23.0：时间戳再退一档（placeholder 的 78% 不透明度）。
                //
                // 原来与标题同色只靠字号区分，在低对比壁纸上小字先糊掉。
                // 拉开明度差之后，标题成为第一眼、时间成为第二眼 ——
                // 这正是它们的优先级。
                Text(
                    text = SessionTimeFormat.format(Date(row.updatedAt)),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.placeholder.copy(alpha = 0.78f),
                    maxLines = 1,
                )
            }
        }
    }
    // pressPosition 目前不用（没有长按菜单），保留监听是为了将来接长按时不改动布局。
    @Suppress("UNUSED_EXPRESSION")
    pressPosition
}
