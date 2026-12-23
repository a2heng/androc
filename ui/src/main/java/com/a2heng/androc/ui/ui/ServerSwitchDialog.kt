package com.a2heng.androc.ui.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.a2heng.androc.ui.data.AppModel
import com.a2heng.androc.ui.data.ConnectionKind
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.ListPopupColumn
import top.yukonga.miuix.kmp.basic.PopupPositionProvider
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.overlay.OverlayListPopup
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.CloudFill
import top.yukonga.miuix.kmp.icon.symbol.ContactsCircle
import top.yukonga.miuix.kmp.icon.symbol.MyDevice
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.icon.symbol.Wlan
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.squircle.squircleSurface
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
                connectionIcon(item.kind),
            )
        }
        put(LOGIN, MiuixIcons.Symbol.ContactsCircle)
    }
    Box(modifier) {
        trigger()
        OverlayListPopup(
            show = expanded,
            alignment = PopupPositionProvider.Align.TopEnd,
            onDismissRequest = onDismiss,
            // 菜单按内容自适应，但不能无限长：超过一屏的一半就在菜单内滚动
            maxHeight = 320.dp,
        ) {
            ListPopupColumn {
                Text(
                    "服务器",
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceSecondary,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
                )
                items.forEach { (value, label) ->
                    // 登录页是另一个动作，和服务器列表分开
                    if (value == LOGIN) {
                        top.yukonga.miuix.kmp.basic.HorizontalDivider(
                            Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                        )
                    }
                    CompactMenuRow(
                        label = label,
                        icon = icons[value],
                        prefix = if (value != LOGIN) {
                            model.serverRemark(value).takeIf { it.isNotBlank() }?.let { remark ->
                                { ServerRemarkCapsule(remark) }
                            }
                        } else null,
                        selected = value == model.serverUrl,
                        onClick = {
                            onDismiss()
                            if (value == LOGIN) {
                                model.disconnect()
                            } else {
                                saved.firstOrNull { it.url == value }?.let { model.switchTo(it) }
                            }
                        },
                    )
                }
            }
        }
    }
}

private const val LOGIN = "__login__"

/** 三种来源一眼分清：本机 = 手机，局域网 = WiFi，远程 = 云。 */
internal fun connectionIcon(kind: ConnectionKind): top.yukonga.miuix.kmp.symbol.VariableSymbol =
    when (kind) {
        ConnectionKind.Remote -> MiuixIcons.Symbol.CloudFill
        ConnectionKind.Lan -> MiuixIcons.Symbol.Wlan
        ConnectionKind.Local -> MiuixIcons.Symbol.MyDevice
    }

internal fun hostLabel(url: String): String {
    val host = url.removePrefix("https://").removePrefix("http://").trimEnd('/')
    return if (host.startsWith("127.0.0.1") || host.startsWith("localhost")) {
        "本机 · $host"
    } else {
        host
    }
}

/** 服务器备注名胶囊：主题色底。inverted = 放在主题色实底（当前服务器胶囊）上时反色。 */
@Composable
internal fun ServerRemarkCapsule(
    remark: String,
    inverted: Boolean = false,
    maxWidth: Dp = 84.dp,
) {
    Box(
        modifier = Modifier
            .widthIn(max = maxWidth)
            .squircleSurface(
                color = if (inverted) MiuixTheme.colorScheme.onPrimary else MiuixTheme.colorScheme.primary,
                cornerRadius = 16.dp,
            )
            .padding(horizontal = 6.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            remark,
            style = MiuixTheme.textStyles.footnote2,
            color = if (inverted) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
