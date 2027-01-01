package com.a2heng.androc.ui.ui

import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.Ok

import top.yukonga.miuix.kmp.basic.Text

import top.yukonga.miuix.kmp.theme.MiuixTheme

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.a2heng.androc.ui.data.AppModel
import com.a2heng.androc.ui.data.ModelRef

/**
 * 模型选择：居中卡片弹窗，和新建会话/新建文件夹同一种外壳。
 * 分组折叠：free → go → console；选中带档位的模型后保持打开，就地展开「思考强度」。
 */
@Composable
fun ModelPickerSheet(
    model: AppModel,
    title: String,
    selected: ModelRef?,
    allowNone: Boolean = false,
    noneLabel: String = "不指定（跟随服务端）",
    onPick: (ModelRef?) -> Unit,
    onDismiss: () -> Unit,
) {
    val entries = remember(model.models) { modelEntries(model.models) }
    val selectedGroup = remember(entries, selected) {
        entries.firstOrNull {
            it.ref.id == selected?.id && it.ref.providerID == selected?.providerID
        }?.group
    }
    var expanded by remember(selectedGroup) { mutableStateOf(selectedGroup ?: 0) }

    AppDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MiuixTheme.textStyles.title3) },
        text = {
            Column {
                if (allowNone) {
                    top.yukonga.miuix.kmp.basic.Card(insideMargin = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                        top.yukonga.miuix.kmp.basic.BasicComponent(
                            title = noneLabel,
                            onClick = {
                                onPick(null)
                                onDismiss()
                            },
                            endActions = {
                                top.yukonga.miuix.kmp.symbol.Symbol(
                                    MiuixIcons.Symbol.ChevronForward,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MiuixTheme.colorScheme.onSurfaceSecondary,
                                )
                            },
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                }

                entries.groupBy { it.group }.forEach { (group, groupEntries) ->
                    // 分组头：小号灰字 + 数量 + 展开箭头，不加底色。
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { expanded = if (expanded == group) -1 else group }
                            .padding(horizontal = 2.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            modelGroupTitle(group),
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceSecondary,
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            groupEntries.size.toString(),
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceSecondary,
                        )
                        Spacer(Modifier.width(4.dp))
                        top.yukonga.miuix.kmp.symbol.Symbol(
                            MiuixIcons.Symbol.ChevronForward,
                            contentDescription = null,
                            modifier = Modifier.rotate(if (expanded == group) 90f else 0f).size(14.dp),
                            tint = MiuixTheme.colorScheme.onSurfaceSecondary,
                        )
                    }
                    if (expanded == group) {
                        top.yukonga.miuix.kmp.basic.Card(insideMargin = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                            groupEntries.forEachIndexed { index, entry ->
                                if (index > 0) {
                                    HorizontalDivider(
                                        Modifier.padding(horizontal = 12.dp),
                                        color = MiuixTheme.colorScheme.dividerLine.copy(
                                            alpha = if (MiuixTheme.colorScheme.background.luminanceIsDark()) 0.35f else 0.6f,
                                        ),
                                    )
                                }
                                val isCurrent = selected != null &&
                                    entry.ref.id == selected.id &&
                                    entry.ref.providerID == selected.providerID
                                Column(Modifier.fillMaxWidth()) {
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                if (!isCurrent) {
                                                    onPick(entry.ref.copy(variant = null))
                                                    if (entry.variants.isEmpty()) onDismiss()
                                                }
                                            }
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                entry.name,
                                                style = MiuixTheme.textStyles.body1.copy(
                                                    fontSize = 15.sp,
                                                    lineHeight = 19.sp,
                                                ),
                                                color = if (isCurrent) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface,
                                                maxLines = 2,
                                                softWrap = true,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                buildString {
                                                    append(entry.providerID).append(" · ").append(entry.ref.id)
                                                    if (isCurrent) append(" · ").append(variantLabel(selected?.variant))
                                                },
                                                style = MiuixTheme.textStyles.footnote2.copy(
                                                    fontSize = 12.sp,
                                                    lineHeight = 16.sp,
                                                ),
                                                color = MiuixTheme.colorScheme.onSurfaceSecondary,
                                                maxLines = 2,
                                                softWrap = true,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        if (isCurrent) Spacer(Modifier.width(6.dp))
                                        if (isCurrent) {
                                            top.yukonga.miuix.kmp.symbol.Symbol(
                                                MiuixIcons.Symbol.Ok,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                                tint = MiuixTheme.colorScheme.primary,
                                            )
                                        }
                                    }
                                    if (isCurrent && entry.variants.isNotEmpty()) {
                                        Column(Modifier.padding(start = 2.dp, end = 2.dp, bottom = 8.dp)) {
                                            Text(
                                                "思考强度 · ${variantLabel(selected?.variant)}",
                                                style = MiuixTheme.textStyles.footnote2,
                                                color = MiuixTheme.colorScheme.onSurfaceSecondary,
                                            )
                                            Spacer(Modifier.height(6.dp))
                                            val variantLabels = listOf("默认") + entry.variants.map { variantLabel(it) }
                                            top.yukonga.miuix.kmp.basic.TabRowWithContour(
                                                // 思考强度最多几档，不让它铺满整行
                                                modifier = Modifier.tabRowWidth(variantLabels.size),
                                                minWidth = 0.dp,
                                                // 不设上限：按可用宽度均分，避免最后一项被裁掉还要横向滚动
                                                maxWidth = 0.dp,
                                                tabs = variantLabels,
                                                selectedTabIndex = selected?.variant
                                                    ?.let { v -> entry.variants.indexOf(v) + 1 } ?: 0,
                                                onTabSelected = { index ->
                                                    onPick(
                                                        entry.ref.copy(
                                                            variant = if (index == 0) null
                                                            else entry.variants[index - 1],
                                                        ),
                                                    )
                                                },
                                                colors = appTabRowColors(),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            top.yukonga.miuix.kmp.basic.Button(
                onClick = onDismiss,
                modifier = Modifier,
                enabled = true,
                colors = top.yukonga.miuix.kmp.basic.ButtonDefaults.buttonColors(),
            ) {
                top.yukonga.miuix.kmp.basic.Text(
                    text = "关闭",
                    style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.button,
                )
            }
        },
        outerHorizontalPadding = 10.dp,
        contentPadding = 12.dp,
        contentHeight = 460.dp,
    )
}

