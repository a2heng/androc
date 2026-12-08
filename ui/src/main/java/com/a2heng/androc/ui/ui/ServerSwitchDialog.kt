package com.a2heng.androc.ui.ui

import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.a2heng.androc.ui.data.AppModel

/** 多服务器切换；和新建会话/新建文件夹共用同一种卡片弹窗。 */
@Composable
fun ServerSwitchDialog(model: AppModel, onDismiss: () -> Unit) {
    AppDialog(
        onDismissRequest = onDismiss,
        title = { CouiText("切换服务器", style = CouiTheme.type.title) },
        text = {
            if (model.savedConnections.isEmpty()) {
                CouiText(
                    "还没有保存的服务器。",
                    style = CouiTheme.type.body,
                    color = Coui.label(),
                )
            } else {
                CouiGroup {
                    model.savedConnectionsSorted().forEachIndexed { index, saved ->
                        if (index > 0) {
                            HorizontalDivider(
                                Modifier.padding(horizontal = 14.dp),
                                color = CouiTheme.colors.outlineVariant.copy(
                                    alpha = if (CouiTheme.colors.dark) 0.35f else 0.6f,
                                ),
                            )
                        }
                        val active = saved.url == model.serverUrl
                        CouiListItem(
                            hostLabel(saved.url),
                            subtitle = "${saved.kind.label} · ${saved.url}",
                            onClick = {
                                onDismiss()
                                model.switchTo(saved)
                            },
                            leading = {
                                CouiGlyph(
                                    when (saved.kind) {
                                        com.a2heng.androc.ui.data.ConnectionKind.Remote -> CouiIcon.Cloud
                                        com.a2heng.androc.ui.data.ConnectionKind.Lan -> CouiIcon.Wifi
                                        com.a2heng.androc.ui.data.ConnectionKind.Local -> CouiIcon.Phone
                                    },
                                    tint = if (active) Coui.accent() else Coui.label(),
                                    size = 20,
                                )
                            },
                            trailing = {
                                // 固定宽度：有没有「当前」都不改变标题可用宽度。
                                androidx.compose.foundation.layout.Box(
                                    Modifier.width(48.dp),
                                    contentAlignment = androidx.compose.ui.Alignment.CenterEnd,
                                ) {
                                    if (active) CouiTag("当前", color = Coui.accent())
                                }
                            },
                        )
                    }
                }
            }
        },
        confirmButton = {
            CouiActionButton("关闭", primary = true, onClick = onDismiss)
        },
        dismissButton = {
            CouiActionButton(
                "打开登录页",
                onClick = {
                    onDismiss()
                    model.disconnect()
                },
            )
        },
        contentHeight = 300.dp,
    )
}

private fun hostLabel(url: String): String {
    val host = url.removePrefix("https://").removePrefix("http://").trimEnd('/')
    return if (host.startsWith("127.0.0.1") || host.startsWith("localhost")) {
        "本机 · $host"
    } else {
        host
    }
}
