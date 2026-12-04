package cd.ptrel.dshpostapi.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import cd.ptrel.dshpostapi.CompatApi

/**
 * 选择工作区的弹窗（v0.23.2 重做）。
 *
 * ## 为什么不用 AlertDialog.setItems
 *
 * 原来用 `setItems(name + "(" + n + ")\n" + path)`，一条字符串两行，
 * 于是：字号相同（路径和名字一样重）、数量不对齐（跟着名字长短跑）、
 * 没有选中态（不知道点了会发生什么）、长路径撑破行宽。
 *
 * `setItems` 只是个字符串列表，改不了任何一条。
 *
 * ## 现在的层级
 *
 * ```
 * [radio] 名字 ............ (68)   ← 主信息：Medium 字重、正色
 *          /main/app/github/…      ← 辅信息：小字、弱色、中段省略
 * ```
 *
 * 用户要选的是**名字**，路径只是用来区分同名工作区的辅助 ——
 * 它的视觉重量不该超过名字。
 */
@Composable
internal fun WorkspacePickerDialog(
    workspaces: List<CompatApi.Workspace>,
    onPick: (CompatApi.Workspace) -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = scheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(vertical = 20.dp)) {
                Text(
                    text = "选择工作区",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = scheme.onSurface,
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 4.dp),
                )
                // 说明用途：新建会话会落在选中的工作区里。
                // 原来只有标题，用户不知道这个选择影响什么。
                Text(
                    text = "新会话将在所选工作区中创建",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp),
                )

                LazyColumn(
                    // 滚动条与内容之间留白：贴边时那道竖线在深色底上像划痕。
                    modifier = Modifier
                        .heightIn(max = 420.dp)
                        .padding(horizontal = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    items(workspaces, key = { it.path }) { ws ->
                        WorkspaceRow(ws = ws, onClick = { onPick(ws) })
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 24.dp, end = 16.dp, top = 12.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    Text(
                        text = "取消",
                        style = MaterialTheme.typography.labelLarge,
                        color = scheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onDismiss)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun WorkspaceRow(
    ws: CompatApi.Workspace,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 空心的选择圈：告诉用户「点这里是选一个」，而不是「点这里是链接」。
        Box(
            modifier = Modifier
                .size(18.dp)
                .clip(CircleShape)
                .background(scheme.onSurfaceVariant.copy(alpha = 0.25f), CircleShape)
                .padding(4.dp)
                .background(scheme.surface, CircleShape),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = ws.name,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            // 路径：中段省略，保留头部（/main/app/github/）与尾部（工作区名），
            // 那是区分同名项的唯一部分。
            Text(
                text = middleEllipsis(ws.path, 34),
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant.copy(alpha = 0.75f),
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
            )
        }
        Spacer(Modifier.width(12.dp))
        // 数量右对齐成一列 —— 与列表页同一套排版，眼睛可以沿竖线扫。
        Text(
            text = ws.sessions.toString(),
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
        )
    }
}

/**
 * 中段省略：`/main/app/github/postsup/apps/server-defender` → `/main/app/gith…/server-defender`
 *
 * 为什么不用 TextOverflow.Ellipsis：它从**尾部**截断，
 * 而路径的尾部正是工作区名 —— 那是区分同名项最关键的部分。
 */
private fun middleEllipsis(path: String, max: Int): String {
    if (path.length <= max) return path
    val head = max / 2
    val tail = max - head - 1
    return path.take(head) + "…" + path.takeLast(tail)
}
