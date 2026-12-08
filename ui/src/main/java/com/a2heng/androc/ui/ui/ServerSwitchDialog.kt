package com.a2heng.androc.ui.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.a2heng.androc.ui.data.AppModel
import com.a2heng.androc.ui.data.ConnectionKind

/**
 * 服务器切换下拉：Miuix 风格的弹出菜单。
 * 每行只显示短的 host，不重复长 URL；当前服务器打勾。
 */
@Composable
fun ServerMenu(
    model: AppModel,
    expanded: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    trigger: @Composable () -> Unit,
) {
    val saved = model.savedConnectionsSorted()
    CouiPopupMenu(
        expanded = expanded,
        onDismiss = onDismiss,
        modifier = modifier,
        header = "服务器",
        selected = model.serverUrl,
        items = saved.map { it.url to hostLabel(it.url) } + (LOGIN to "打开登录页"),
        icons = buildMap {
            saved.forEach { item ->
                put(
                    item.url,
                    when (item.kind) {
                        ConnectionKind.Remote -> Icons.Rounded.Cloud
                        ConnectionKind.Lan -> Icons.Rounded.Wifi
                        ConnectionKind.Local -> Icons.Rounded.PhoneAndroid
                    },
                )
            }
            put(LOGIN, Icons.Rounded.Login)
        },
        onSelect = { value ->
            if (value == LOGIN) {
                model.disconnect()
            } else {
                saved.firstOrNull { it.url == value }?.let { model.switchTo(it) }
            }
        },
        trigger = trigger,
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
