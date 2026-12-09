package com.a2heng.androc.ui.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.a2heng.androc.ui.data.agentDescription
import com.a2heng.androc.ui.data.agentLabel
import com.a2heng.androc.ui.data.str
import kotlinx.serialization.json.JsonObject
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.symbol.Symbol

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
        title = {
            Text(
                text = "选择模式",
                style = MiuixTheme.textStyles.title3,
            )
        },
        text = {
            if (agents.isEmpty()) {
                Text(
                    text = "没有可用的模式",
                    style = MiuixTheme.textStyles.body1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(vertical = 16.dp),
                )
            } else {
                // 列表要有自己的一层底色，否则每行直接贴在对话框背景上，看起来融成一片
                top.yukonga.miuix.kmp.basic.Surface(
                    color = MiuixTheme.colorScheme.surfaceContainerHigh,
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                ) {
                    Column {
                        agents.forEach { item ->
                            CompactMenuRow(
                                label = item.title,
                                summary = item.description.ifBlank { null },
                                selected = item.id == selectedId,
                                // 模式选择不需要对勾，选中行本身有底色
                                showCheck = false,
                                onClick = { onPick(item.id) },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(),
            ) {
                Text(
                    text = "关闭",
                    style = MiuixTheme.textStyles.button,
                )
            }
        },
        contentHeight = 220.dp,
    )
}
