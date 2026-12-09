package com.a2heng.androc.ui.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.a2heng.androc.ui.data.AppModel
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

/** 模式下拉：和服务器切换同一个弹层，锚在触发控件下方。 */
@Composable
fun AgentMenu(
    model: AppModel,
    expanded: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    trigger: @Composable () -> Unit,
) {
    val agents = agentOptions(model.agents)
    val selectedId = resolvedAgentId(model)
    Box(modifier) {
        trigger()
        top.yukonga.miuix.kmp.overlay.OverlayListPopup(
            show = expanded,
            alignment = top.yukonga.miuix.kmp.basic.PopupPositionProvider.Align.TopEnd,
            onDismissRequest = onDismiss,
            maxHeight = 320.dp,
        ) {
            top.yukonga.miuix.kmp.basic.ListPopupColumn {
                if (agents.isEmpty()) {
                    CompactMenuRow(label = "没有可用的模式", onClick = onDismiss)
                } else {
                    agents.forEach { item ->
                        CompactMenuRow(
                            label = item.title,
                            summary = item.description.ifBlank { null },
                            selected = item.id == selectedId,
                            // 选中行本身有底色，不再画对勾
                            showCheck = false,
                            onClick = {
                                model.chooseAgent(item.id)
                                onDismiss()
                            },
                        )
                    }
                }
            }
        }
    }
}


