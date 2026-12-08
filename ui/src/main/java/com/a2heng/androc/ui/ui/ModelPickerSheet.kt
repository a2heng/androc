package com.a2heng.androc.ui.ui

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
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
        title = { CouiText(title, style = CouiTheme.type.title) },
        text = {
            Column {
                if (allowNone) {
                    CouiGroup {
                        CouiListItem(
                            noneLabel,
                            onClick = {
                                onPick(null)
                                onDismiss()
                            },
                            trailing = {
                                CouiGlyph(CouiIcon.ChevronRight, tint = Coui.label(), size = 16)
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
                            .padding(horizontal = 2.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CouiText(
                            modelGroupTitle(group),
                            style = CouiTheme.type.labelSmall,
                            color = Coui.label(),
                        )
                        Spacer(Modifier.weight(1f))
                        CouiText(
                            groupEntries.size.toString(),
                            style = CouiTheme.type.labelSmall,
                            color = Coui.label(),
                        )
                        Spacer(Modifier.width(4.dp))
                        CouiGlyph(
                            CouiIcon.ChevronRight,
                            tint = Coui.label(),
                            size = 14,
                            modifier = Modifier.rotate(if (expanded == group) 90f else 0f),
                        )
                    }
                    if (expanded == group) {
                        CouiGroup {
                            groupEntries.forEachIndexed { index, entry ->
                                if (index > 0) {
                                    HorizontalDivider(
                                        Modifier.padding(horizontal = 14.dp),
                                        color = CouiTheme.colors.outlineVariant.copy(
                                            alpha = if (CouiTheme.colors.dark) 0.35f else 0.6f,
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
                                            .padding(horizontal = 14.dp, vertical = 11.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            CouiText(
                                                entry.name,
                                                color = if (isCurrent) Coui.accent() else CouiTheme.colors.onSurface,
                                                maxLines = 1,
                                            )
                                            CouiText(
                                                buildString {
                                                    append(entry.providerID).append(" · ").append(entry.ref.id)
                                                    if (isCurrent) append(" · ").append(variantLabel(selected?.variant))
                                                },
                                                style = CouiTheme.type.bodySmall,
                                                color = Coui.label(),
                                                maxLines = 1,
                                            )
                                        }
                                        if (isCurrent) {
                                            CouiGlyph(CouiIcon.Check, tint = Coui.accent(), size = 16)
                                        }
                                    }
                                    if (isCurrent && entry.variants.isNotEmpty()) {
                                        Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp)) {
                                            CouiText(
                                                "思考强度 · ${variantLabel(selected?.variant)}",
                                                style = CouiTheme.type.labelSmall,
                                                color = Coui.label(),
                                            )
                                            Spacer(Modifier.height(6.dp))
                                            Row(
                                                Modifier.horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                VariantChip(
                                                    "默认",
                                                    selected = selected?.variant == null,
                                                ) {
                                                    onPick(entry.ref.copy(variant = null))
                                                }
                                                entry.variants.forEach { v ->
                                                    VariantChip(
                                                        variantLabel(v),
                                                        selected = selected?.variant == v,
                                                    ) {
                                                        onPick(entry.ref.copy(variant = v))
                                                    }
                                                }
                                            }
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
            CouiActionButton("关闭", onClick = onDismiss)
        },
        contentHeight = 420.dp,
    )
}

/** 弹窗里的小分组卡片：比页面卡片更浅一层，行之间不用再加外边距。 */
@Composable
private fun CouiGroup(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(CouiTheme.colors.surfaceVariant, RoundedCornerShape(14.dp)),
        content = content,
    )
}

@Composable
private fun VariantChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(percent = 50)
    androidx.compose.foundation.layout.Box(
        Modifier
            .clip(shape)
            .background(if (selected) Coui.accent() else CouiTheme.colors.container)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        CouiText(
            label,
            style = CouiTheme.type.labelSmall,
            color = if (selected) Coui.onAccent() else CouiTheme.colors.onSurface,
        )
    }
}
