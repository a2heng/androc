package com.a2heng.androc.ui.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.a2heng.androc.ui.data.AppModel
import com.a2heng.androc.ui.data.ConnectionKind
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.CloudFill
import top.yukonga.miuix.kmp.icon.symbol.ContactsCircle
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.icon.symbol.Phone
import top.yukonga.miuix.kmp.icon.symbol.Wifi73Bars
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.theme.MiuixTheme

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
    val items = saved.map { it.url to hostLabel(it.url) } + (LOGIN to "打开登录页")
    val icons = buildMap {
        saved.forEach { item ->
            put(
                item.url,
                when (item.kind) {
                    ConnectionKind.Remote -> MiuixIcons.Symbol.CloudFill
                    ConnectionKind.Lan -> MiuixIcons.Symbol.Wifi73Bars
                    ConnectionKind.Local -> MiuixIcons.Symbol.Phone
                },
            )
        }
        put(LOGIN, MiuixIcons.Symbol.ContactsCircle)
    }
    var anchorSize by remember { mutableStateOf(IntSize.Zero) }
    Box(modifier.onGloballyPositioned { anchorSize = it.size }) {
        trigger()
        if (expanded) {
            Popup(
                onDismissRequest = onDismiss,
                properties = PopupProperties(focusable = true),
                offset = IntOffset(0, anchorSize.height),
            ) {
                Card(Modifier.width(240.dp)) {
                    Text(
                        "服务器",
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceSecondary,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
                    )
                    items.forEach { (value, label) ->
                        BasicComponent(
                            title = label,
                            startAction = icons[value]?.let { symbol ->
                                {
                                    Symbol(
                                        symbol = symbol,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = MiuixTheme.colorScheme.onSurfaceSecondary,
                                    )
                                }
                            },
                            onClick = {
                                onDismiss()
                                if (value == LOGIN) {
                                    model.disconnect()
                                } else {
                                    saved.firstOrNull { it.url == value }?.let { model.switchTo(it) }
                                }
                            },
                            endActions = if (value == model.serverUrl) {
                                {
                                    Symbol(
                                        MiuixIcons.Symbol.Ok,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = MiuixTheme.colorScheme.primary,
                                    )
                                }
                            } else {
                                null
                            },
                        )
                    }
                }
            }
        }
    }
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
