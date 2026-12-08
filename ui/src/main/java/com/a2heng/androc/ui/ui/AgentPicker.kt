package com.a2heng.androc.ui.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.a2heng.androc.ui.data.agentDescription
import com.a2heng.androc.ui.data.agentLabel
import com.a2heng.androc.ui.data.str
import kotlinx.serialization.json.JsonObject

// ---------------------------------------------------------------------------
// Agent / 模式选择：弹出的底部卡片（不是全屏页），聊天顶栏和设置页共用。
// 服务端返回 build / plan / compaction / title / summary 这类英文 id，
// 展示时统一走 agentLabel 汉化。
// ---------------------------------------------------------------------------

/** 一条可选的 Agent（模式）。 */
data class AgentOption(
    val id: String,
    val title: String,
    val description: String,
)

/** 服务端 /api/agent 的原始 JSON → 可选项；id 缺失的条目忽略。 */
fun agentOptions(agents: List<JsonObject>): List<AgentOption> = agents.mapNotNull { a ->
    val id = a.str("id") ?: return@mapNotNull null
    val raw = a.str("name") ?: a.str("id") ?: id
    val desc = a.str("description").orEmpty()
    AgentOption(
        id = id,
        title = agentLabel(raw),
        description = agentDescription(id, desc).takeIf { it.isNotBlank() } ?: "",
    )
}

/** 一个 Agent id 的展示名（已汉化）。 */
fun agentTitle(id: String): String = agentLabel(id)

@Composable
fun AgentPickerSheet(
    agents: List<AgentOption>,
    selectedId: String,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AppDialog(
        onDismissRequest = onDismiss,
        title = { CouiText("选择模式", style = CouiTheme.type.title) },
        text = {
            if (agents.isEmpty()) {
                CouiText(
                    "没有可用的模式",
                    style = CouiTheme.type.body,
                    color = Coui.label(),
                    modifier = Modifier.padding(vertical = 16.dp),
                )
            } else {
                CouiGroup {
                    agents.forEachIndexed { index, item ->
                        if (index > 0) {
                            HorizontalDivider(
                                Modifier.padding(horizontal = 14.dp),
                                color = CouiTheme.colors.outlineVariant.copy(
                                    alpha = if (CouiTheme.colors.dark) 0.35f else 0.6f,
                                ),
                            )
                        }
                        val selected = item.id == selectedId
                        CouiListItem(
                            item.title,
                            subtitle = item.description.ifBlank { null },
                            onClick = { onPick(item.id) },
                            trailing = if (selected) {
                                { CouiGlyph(CouiIcon.Check, tint = Coui.accent(), size = 16) }
                            } else {
                                null
                            },
                        )
                    }
                }
            }
        },
        confirmButton = {
            CouiActionButton("关闭", onClick = onDismiss)
        },
        contentHeight = 220.dp,
    )
}
