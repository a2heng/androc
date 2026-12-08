package com.a2heng.androc.ui.ui

import androidx.compose.runtime.Composable
import com.a2heng.androc.ui.data.AppModel
import com.itos.coui.menu.CouiMenuAnchor
import com.itos.coui.menu.CouiMenuItem

/**
 * 服务器切换下拉：直接用官方 COUI Menu，不再套一层弹窗。
 * 每行只显示短的 host，不重复长 URL；当前服务器打勾。
 */
@Composable
fun ServerMenu(
    model: AppModel,
    expanded: Boolean,
    onDismiss: () -> Unit,
    anchor: CouiMenuAnchor? = null,
) {
    val saved = model.savedConnectionsSorted()
    val items = buildList {
        saved.forEach { item ->
            add(
                CouiMenuItem(
                    value = item.url,
                    text = hostLabel(item.url),
                    checked = item.url == model.serverUrl,
                ),
            )
        }
        add(
            CouiMenuItem(
                value = LOGIN,
                text = "打开登录页",
                dividerBefore = saved.isNotEmpty(),
            ),
        )
    }
    com.itos.coui.menu.Menu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        items = items,
        onItemClick = { item ->
            onDismiss()
            if (item.value == LOGIN) {
                model.disconnect()
            } else {
                saved.firstOrNull { it.url == item.value }?.let { model.switchTo(it) }
            }
        },
        anchor = anchor,
        headerText = "服务器",
    )
}

private const val LOGIN = "__login__"

private fun hostLabel(url: String): String {
    val host = url.removePrefix("https://").removePrefix("http://").trimEnd('/')
    return if (host.startsWith("127.0.0.1") || host.startsWith("localhost")) {
        "本机 · $host"
    } else {
        host
    }
}
