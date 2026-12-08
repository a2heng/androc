package com.a2heng.androc.ui.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.a2heng.androc.ui.data.AppModel
import com.a2heng.androc.ui.data.IntegrationInfo
import com.a2heng.androc.ui.data.bool
import com.a2heng.androc.ui.data.str
import kotlinx.serialization.json.JsonObject

/**
 * 官方 /api/integration 的“连接 Provider”流程：
 * key 直接提交；oauth 打开浏览器并轮询 attempt；env 提示设置环境变量。
 * 和 /model、设置页的模型选择共用同一个入口。
 */
@Composable
fun ProviderConnectDialog(model: AppModel, onDismiss: () -> Unit) {
    var keyFor by remember { mutableStateOf<IntegrationInfo?>(null) }
    var oauth by remember { mutableStateOf<OAuthAttempt?>(null) }
    // 已连接优先；其余按常用程度（市占/上游常用）排序，最后按名字。
    val integrations = remember(model.integrations) {
        orderedIntegrations(model.integrations)
    }

    LaunchedEffect(Unit) { model.loadIntegrations() }

    AppDialog(
        onDismissRequest = onDismiss,
        title = { CouiText("连接 Provider", style = CouiTheme.type.title) },
        text = {
            val connected = remember(integrations) { integrations.filter { it.connected } }
            val recommended = remember(integrations) {
                integrations.filter { !it.connected && PROVIDER_RANK.containsKey(it.id) }
            }
            val rest = remember(integrations) {
                integrations.filter { !it.connected && !PROVIDER_RANK.containsKey(it.id) }
            }
            Column(Modifier.fillMaxWidth()) {
                if (integrations.isEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CouiSpinner(size = 16)
                        Spacer(Modifier.width(8.dp))
                        CouiText("正在读取 Provider…", style = CouiTheme.type.bodySmall, color = Coui.label())
                    }
                } else {
                    if (connected.isNotEmpty()) {
                        ProviderSection("已连接")
                        CouiGroup {
                            connected.forEachIndexed { index, info ->
                                if (index > 0) ProviderDivider()
                                ProviderRow(
                                    info,
                                    busy = model.integrationBusy == info.id,
                                    onKey = { keyFor = info },
                                    onOAuth = { startProviderOAuth(model, info) { oauth = it } },
                                    onDisconnect = { model.disconnectIntegration(info) },
                                )
                            }
                        }
                    }
                    if (recommended.isNotEmpty()) {
                        ProviderSection("常用")
                        CouiGroup {
                            recommended.forEachIndexed { index, info ->
                                if (index > 0) ProviderDivider()
                                ProviderRow(
                                    info,
                                    busy = model.integrationBusy == info.id,
                                    onKey = { keyFor = info },
                                    onOAuth = { startProviderOAuth(model, info) { oauth = it } },
                                    onDisconnect = { model.disconnectIntegration(info) },
                                )
                            }
                        }
                    }
                    if (rest.isNotEmpty()) {
                        ProviderSection("全部")
                        CouiGroup {
                            rest.forEachIndexed { index, info ->
                                if (index > 0) ProviderDivider()
                                ProviderRow(
                                    info,
                                    busy = model.integrationBusy == info.id,
                                    onKey = { keyFor = info },
                                    onOAuth = { startProviderOAuth(model, info) { oauth = it } },
                                    onDisconnect = { model.disconnectIntegration(info) },
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            CouiActionButton("刷新", onClick = { model.loadIntegrations() })
        },
        dismissButton = {
            CouiActionButton("关闭", primary = true, onClick = onDismiss)
        },
        contentHeight = 420.dp,
    )

    keyFor?.let { info ->
        var key by remember(info.id) { mutableStateOf("") }
        AppDialog(
            onDismissRequest = { keyFor = null },
            title = { CouiText("${info.name} · API Key", style = CouiTheme.type.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CouiText(
                        "Key 只提交给当前连接的服务器，由服务器保存。",
                        style = CouiTheme.type.bodySmall,
                        color = Coui.label(),
                    )
                    CouiTextField(
                        key,
                        { key = it },
                        label = "API Key",
                        password = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    )
                }
            },
            confirmButton = {
                CouiActionButton(
                    "连接",
                    primary = true,
                    enabled = key.isNotBlank() && model.integrationBusy == null,
                    onClick = {
                        model.connectIntegrationKey(info, key.trim())
                        keyFor = null
                    },
                )
            },
            dismissButton = {
                CouiActionButton("取消", onClick = { keyFor = null })
            },
        )
    }

    oauth?.let { state ->
        val context = LocalContext.current
        val url = state.attempt.str("url").orEmpty()
        val instructions = state.attempt.str("instructions").orEmpty()
        val paste = state.attempt.bool("paste") || state.attempt.str("mode") == "code"
        var code by remember(state.attemptID) { mutableStateOf("") }
        AppDialog(
            onDismissRequest = {
                model.cancelOAuth(state.info, state.attemptID)
                oauth = null
            },
            title = { CouiText("${state.info.name} · OAuth", style = CouiTheme.type.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CouiText(
                        instructions.ifBlank { "在浏览器完成授权，然后回到这里。" },
                        style = CouiTheme.type.bodySmall,
                    )
                    if (url.isNotBlank()) {
                        CouiText(
                            url,
                            style = CouiTheme.type.labelSmall,
                            color = Coui.accent(),
                            maxLines = 3,
                        )
                    }
                    if (paste) {
                        CouiTextField(
                            code,
                            { code = it },
                            label = "授权码 / 回调 URL",
                        )
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (paste) {
                        CouiActionButton(
                            "提交",
                            primary = true,
                            enabled = code.isNotBlank(),
                            onClick = {
                                model.completeOAuth(state.info, state.attemptID, code.trim())
                                oauth = null
                            },
                        )
                    }
                    CouiActionButton(
                        "打开浏览器",
                        onClick = {
                            if (url.isNotBlank()) {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                }
                            }
                        },
                    )
                }
            },
            dismissButton = {
                CouiActionButton(
                    "取消",
                    onClick = {
                        model.cancelOAuth(state.info, state.attemptID)
                        oauth = null
                    },
                )
            },
        )
    }
}

private data class OAuthAttempt(
    val info: IntegrationInfo,
    val attempt: JsonObject,
    val attemptID: String,
)

@Composable
private fun ProviderSection(title: String) {
    CouiText(
        title,
        style = CouiTheme.type.labelSmall,
        color = Coui.label(),
        modifier = Modifier.padding(top = 10.dp, bottom = 4.dp, start = 2.dp),
    )
}

@Composable
private fun ProviderDivider() {
    HorizontalDivider(
        Modifier.padding(horizontal = 14.dp),
        color = CouiTheme.colors.outlineVariant.copy(
            alpha = if (CouiTheme.colors.dark) 0.35f else 0.6f,
        ),
    )
}

@Composable
private fun ProviderRow(
    info: IntegrationInfo,
    busy: Boolean,
    onKey: () -> Unit,
    onOAuth: () -> Unit,
    onDisconnect: () -> Unit,
) {
    CouiListItem(
        providerLabel(info),
        subtitle = methodSummary(info),
        trailing = {
            when {
                busy -> CouiSpinner(size = 16)
                info.connected -> CouiTextButton("断开", onClick = onDisconnect)
                info.keyMethod != null -> CouiTextButton("API Key", onClick = onKey)
                info.oauthMethod != null -> CouiTextButton("OAuth", onClick = onOAuth)
                info.envMethod != null -> CouiText(
                    "环境变量",
                    style = CouiTheme.type.labelSmall,
                    color = Coui.label(),
                )
                else -> CouiText(
                    "服务器端",
                    style = CouiTheme.type.labelSmall,
                    color = Coui.label(),
                )
            }
        },
    )
}

private fun startProviderOAuth(
    model: AppModel,
    info: IntegrationInfo,
    onReady: (OAuthAttempt) -> Unit,
) {
    val method = info.oauthMethod ?: return
    model.startOAuthConnect(info, method) { attempt ->
        val id = attempt?.str("attemptID") ?: return@startOAuthConnect
        onReady(OAuthAttempt(info, attempt, id))
        model.pollOAuth(info, id) { ok, _ ->
            if (ok) model.loadIntegrations()
        }
    }
}

private fun methodSummary(info: IntegrationInfo): String {
    if (info.methods.isEmpty()) return "没有可用的连接方式"
    return info.methods.map { method ->
        when (method.type) {
            "key" -> "API Key"
            "oauth" -> "OAuth"
            "env" -> "环境变量 " + method.envNames.joinToString(", ")
            "command" -> "服务器命令"
            else -> method.type
        }
    }.distinct().joinToString(" · ")
}

/**
 * 常用 Provider 顺序（粗略按市占/开发者使用量，Top 10 之后补 OpenCode 生态与国内常用）。
 * 未列出的按名字排；已连接永远在最前。
 */
private val PROVIDER_PRIORITY = listOf(
    "openai",
    "anthropic",
    "google",
    "github-copilot",
    "openrouter",
    "xai",
    "mistral",
    "groq",
    "deepseek",
    "togetherai",
    "cerebras",
    "fireworks-ai",
    "amazon-bedrock",
    "azure",
    "opencode",
    "opencode-go",
    "zhipuai",
    "zai",
    "moonshotai",
    "moonshotai-cn",
    "alibaba",
    "alibaba-cn",
    "minimax",
    "minimax-cn",
    "volcengine",
    "siliconflow",
    "siliconflow-cn",
    "tencent-tokenhub",
    "modelscope",
    "stepfun",
    "sensenova",
    "ollama-cloud",
    "lmstudio",
    "nvidia",
    "cohere",
    "perplexity",
    "huggingface",
)

private val PROVIDER_RANK: Map<String, Int> =
    PROVIDER_PRIORITY.withIndex().associate { (index, id) -> id to index }

/** 国内/常用 Provider 的中文名；完整 i18n 后续再抽资源。 */
private val PROVIDER_ALIAS = mapOf(
    "alibaba" to "阿里云",
    "alibaba-cn" to "阿里云（国内）",
    "zhipuai" to "智谱 AI",
    "zai" to "智谱 Z.AI",
    "moonshotai" to "月之暗面",
    "moonshotai-cn" to "月之暗面（国内）",
    "minimax" to "MiniMax",
    "minimax-cn" to "MiniMax（国内）",
    "volcengine" to "火山引擎",
    "siliconflow" to "硅基流动",
    "siliconflow-cn" to "硅基流动（国内）",
    "modelscope" to "魔搭 ModelScope",
    "tencent-tokenhub" to "腾讯云 TokenHub",
    "stepfun" to "阶跃星辰",
    "sensenova" to "商汤日日新",
)

private fun providerLabel(info: IntegrationInfo): String {
    val alias = PROVIDER_ALIAS[info.id] ?: return info.name
    return if (info.name.equals(alias, ignoreCase = true)) alias else "$alias · ${info.name}"
}

private fun orderedIntegrations(list: List<IntegrationInfo>): List<IntegrationInfo> =
    list.sortedWith(
        compareBy<IntegrationInfo> { if (it.connected) 0 else 1 }
            .thenBy { PROVIDER_RANK[it.id] ?: Int.MAX_VALUE }
            .thenBy { it.name.lowercase() }
    )
