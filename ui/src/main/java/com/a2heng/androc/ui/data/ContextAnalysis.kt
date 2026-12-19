package com.a2heng.androc.ui.data

import kotlin.math.max
import kotlin.math.roundToInt

enum class ReconcileKind { NoRequest, Under, Tolerance, Drift, Mismatch }

data class ContextDerivedBucket(
    val bucket: ContextBucket,
    val estTokens: Long,
    val displayTokens: Long,
    /** 占已用上下文的比例（0..1）。 */
    val share: Double,
)

data class ContextStepView(
    val index: Int,
    val prompt: Long,
    val delta: Long,
    val cacheRead: Long,
    val cachePct: Int,
    val primary: String,
    val label: String,
)

/** 与官方 `plugins/context/analyze.js` 同口径的派生数据，纯函数方便单测。 */
data class ContextDerived(
    val measured: Long,
    val estTotal: Long,
    val activeTotal: Long,
    val isEstimated: Boolean,
    val limit: Long,
    val usagePct: Int?,
    val estPct: Int?,
    val compactionTrigger: Long?,
    val reconcileKind: ReconcileKind,
    val reconcileOverPct: Int,
    val unattributedTokens: Long,
    val scale: Double,
    val denom: Long,
    val buckets: List<ContextDerivedBucket>,
    val sessionBuckets: List<ContextDerivedBucket>,
    val setupBuckets: List<ContextDerivedBucket>,
    val sessionSum: Long,
    val setupSum: Long,
    val smallIds: Set<String>,
    val cacheLastPct: Int,
    val sessCachePct: Int,
    val sessCachePctText: String,
    val cacheMissCount: Int,
    val cacheStepCount: Int,
    val hasMediaRow: Boolean,
    val overflow: Boolean,
    val compacted: Boolean,
    val steps: List<ContextStepView>,
)

val SESSION_BUCKET_IDS = setOf(
    "compaction", "shell", "agents", "codemode", "files", "media", "chat", "reasoning", "notices",
)

val SETUP_BUCKET_IDS = setOf(
    "skills", "cm_catalog", "mcp", "agents_local", "agents_global", "baseline",
)

private val VALID_BUCKET_IDS = SESSION_BUCKET_IDS + SETUP_BUCKET_IDS

const val SMALL_BUCKET_KEY = "__small"

fun contextBucketLabel(id: String): String = when (id) {
    "shell" -> "终端"
    "agents" -> "子代理"
    "codemode" -> "Code Mode"
    "files" -> "文件"
    "skills" -> "技能"
    "agents_global" -> "全局 AGENTS"
    "agents_local" -> "项目 AGENTS"
    "mcp" -> "MCP 指令"
    "cm_catalog" -> "工具目录"
    "baseline" -> "系统"
    "chat" -> "消息"
    "reasoning" -> "思考"
    "media" -> "图片"
    "compaction" -> "检查点"
    "notices" -> "通知"
    "unattributed" -> "未归类"
    else -> id
}

fun contextBucketShortLabel(id: String): String = when (id) {
    "agents_global" -> "全局 AGENTS"
    "agents_local" -> "项目 AGENTS"
    "mcp" -> "MCP"
    "cm_catalog" -> "目录"
    else -> contextBucketLabel(id)
}

private data class MutableBucket(
    val id: String,
    var tokens: Long = 0,
    var count: Int = 0,
    val items: MutableList<ContextBucketItem> = mutableListOf(),
    var inTok: Long? = null,
    var outTok: Long? = null,
)

fun deriveContext(
    usage: ContextUsage,
    fallbackSteps: List<CacheStep> = emptyList(),
): ContextDerived {
    val byId = linkedMapOf<String, MutableBucket>()
    fun bucketOf(id: String): MutableBucket = byId.getOrPut(id) { MutableBucket(id) }

    usage.buckets.forEach { b ->
        if (b.id !in VALID_BUCKET_IDS) return@forEach
        val target = bucketOf(b.id)
        target.tokens = max(0, b.tokens)
        target.count = max(0, b.count)
        target.items.clear()
        target.items.addAll(b.items)
        target.inTok = b.inTok
        target.outTok = b.outTok
    }

    // 与官方 analyze.js 一致：老服务端可能没把请求时的 system[0] / tools[] 合进 buckets。
    val s0 = usage.prompt.system.firstOrNull()
    if (s0 != null && s0.tokens > 0) {
        val baseline = byId["baseline"]
        val hasBase = baseline?.items?.any {
            it.id == "srv-sys-base" || it.ref?.kind == "system" || it.ref?.source == "core/system"
        } == true
        if (!hasBase) {
            val b = bucketOf("baseline")
            b.tokens += s0.tokens
            b.count += 1
            b.items.add(
                0,
                ContextBucketItem(
                    id = "srv-sys-base",
                    label = s0.label.ifBlank { "基础与模型系统提示词" },
                    tokens = s0.tokens,
                    chars = s0.chars,
                    ref = ContextRef(kind = "system", source = s0.source.ifBlank { "core/system" }, index = 0, name = s0.label),
                ),
            )
        }
    }
    if (usage.prompt.tools.isNotEmpty()) {
        val toolTokens = usage.prompt.tools.sumOf { max(0, it.tokens) }
        val toolChars = usage.prompt.tools.sumOf { max(0, it.chars) }
        val catalog = byId["cm_catalog"]
        val hasTools = catalog?.items?.any { it.id == "srv-tool-schemas" || it.ref?.kind == "tools" } == true
        if (toolTokens > 0 && !hasTools) {
            val b = bucketOf("cm_catalog")
            b.tokens += toolTokens
            b.count += 1
            b.items.add(
                ContextBucketItem(
                    id = "srv-tool-schemas",
                    label = "原生工具架构（${usage.prompt.tools.size}）",
                    tokens = toolTokens,
                    chars = toolChars,
                    ref = ContextRef(kind = "tools"),
                ),
            )
        }
    }

    val bucketSum = byId.values.sumOf { max(0, it.tokens) }
    val estTotal = max(bucketSum, max(0, usage.estimatedTotal))
    val last = usage.cacheLast
    val cacheLastTotal = last.total
    val measured = if (usage.measured > 0) usage.measured else cacheLastTotal

    val over = if (measured > 0) (estTotal - measured).toDouble() / measured else 0.0
    val overPct = if (over > 0) max(1, (over * 100).roundToInt()) else 0
    val (kind, scale, unattributed) = when {
        measured <= 0 -> Triple(ReconcileKind.NoRequest, 1.0, 0L)
        estTotal <= measured -> Triple(ReconcileKind.Under, 1.0, measured - estTotal)
        over <= 0.05 -> Triple(ReconcileKind.Tolerance, measured.toDouble() / estTotal, 0L)
        over <= 0.15 -> Triple(ReconcileKind.Drift, measured.toDouble() / estTotal, 0L)
        else -> Triple(ReconcileKind.Mismatch, 0.0, 0L)
    }

    val denom = if (measured > 0) measured else max(1L, estTotal)
    val buckets = byId.values.map { b ->
        val est = max(0, b.tokens)
        val display = when {
            kind == ReconcileKind.Mismatch -> 0L
            measured > 0 -> (est * scale).roundToInt().toLong()
            else -> est
        }
        val used = if (measured > 0 && kind != ReconcileKind.Mismatch) display else est
        ContextDerivedBucket(
            bucket = ContextBucket(b.id, est, b.count, b.items.toList(), b.inTok, b.outTok),
            estTokens = est,
            displayTokens = display,
            share = used.toDouble() / denom,
        )
    }.filter { it.estTokens > 0 }.sortedByDescending { it.estTokens }

    val sessionBuckets = buckets.filter { it.bucket.id in SESSION_BUCKET_IDS }
    val setupBuckets = buckets.filter { it.bucket.id in SETUP_BUCKET_IDS }
    val sessionSum = sessionBuckets.sumOf { if (measured > 0) it.displayTokens else it.estTokens }
    val setupSum = setupBuckets.sumOf { if (measured > 0) it.displayTokens else it.estTokens }
    val smallIds = buckets.filter { it.displayTokens > 0 && it.displayTokens.toDouble() / denom < 0.018 }
        .map { it.bucket.id }.toSet()

    val limit = usage.limit
    val usagePct = if (limit > 0 && measured > 0) ((measured.toDouble() / limit) * 100.0).roundToInt().coerceIn(0, 999) else null
    val estPct = if (limit > 0 && measured <= 0 && estTotal > 0) ((estTotal.toDouble() / limit) * 100.0).roundToInt().coerceIn(0, 999) else null
    val compactionTrigger = when {
        usage.compactionTrigger > 0 -> usage.compactionTrigger
        limit > 0 -> max(1L, limit - (if (usage.reserve > 0) usage.reserve else max(16000.0, limit * 0.15).toLong()))
        else -> null
    }

    val lastDenom = last.total
    val cacheLastPct = when {
        lastDenom > 0 -> ((last.cacheRead.toDouble() / lastDenom) * 100.0).roundToInt()
        measured > 0 -> ((last.cacheRead.toDouble() / measured) * 100.0).roundToInt()
        else -> 0
    }
    val sess = usage.cacheSession
    val sessDenom = sess.total
    val sessRatio = if (sessDenom > 0) sess.cacheRead.toDouble() / sessDenom * 100.0 else cacheLastPct.toDouble()
    val sessPct = sessRatio.roundToInt()

    val steps: List<ContextStepView> = if (usage.steps.isNotEmpty()) {
        usage.steps.mapIndexed { i, s ->
            val prompt = if (s.prompt > 0) s.prompt else s.input + s.cacheRead + s.cacheWrite
            val denomStep = (s.input + s.cacheRead + s.cacheWrite).let { if (it > 0) it else prompt }
            ContextStepView(
                index = if (s.seq > 0) s.seq else i + 1,
                prompt = prompt,
                delta = s.delta,
                cacheRead = s.cacheRead,
                cachePct = if (denomStep > 0) ((s.cacheRead.toDouble() / denomStep) * 100.0).roundToInt() else 0,
                primary = s.primary.ifBlank { "codemode" },
                label = s.label,
            )
        }
    } else {
        fallbackSteps.mapIndexed { i, s ->
            val prompt = s.tokens.input + s.tokens.cacheRead + s.tokens.cacheWrite
            val delta = if (i == 0) prompt else prompt - (fallbackSteps[i - 1].tokens.input + fallbackSteps[i - 1].tokens.cacheRead + fallbackSteps[i - 1].tokens.cacheWrite)
            ContextStepView(
                index = i + 1,
                prompt = prompt,
                delta = delta,
                cacheRead = s.tokens.cacheRead,
                cachePct = if (prompt > 0) ((s.tokens.cacheRead.toDouble() / prompt) * 100.0).roundToInt() else 0,
                primary = "codemode",
                label = s.model,
            )
        }
    }

    return ContextDerived(
        measured = measured,
        estTotal = estTotal,
        activeTotal = if (measured > 0) measured else estTotal,
        isEstimated = measured <= 0 && estTotal > 0,
        limit = limit,
        usagePct = usagePct,
        estPct = estPct,
        compactionTrigger = compactionTrigger,
        reconcileKind = kind,
        reconcileOverPct = overPct,
        unattributedTokens = unattributed,
        scale = scale,
        denom = denom,
        buckets = buckets,
        sessionBuckets = sessionBuckets,
        setupBuckets = setupBuckets,
        sessionSum = sessionSum,
        setupSum = setupSum,
        smallIds = smallIds,
        cacheLastPct = cacheLastPct,
        sessCachePct = sessPct,
        sessCachePctText = String.format(java.util.Locale.ROOT, "%.2f%%", sessRatio),
        cacheMissCount = usage.cacheMisses,
        cacheStepCount = steps.size,
        hasMediaRow = usage.media.count > 0 && buckets.none { it.bucket.id == "media" },
        overflow = limit > 0 && measured > limit,
        compacted = usage.compacted,
        steps = steps,
    )
}

// ---------------------------------------------------------------------------
// 比例图（官方 squarified treemap）
// ---------------------------------------------------------------------------

data class TreemapRect(
    val id: String,
    val cat: String,
    val value: Long,
    val share: Double,
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val isSmall: Boolean = false,
    val isOther: Boolean = false,
)

private data class TreemapItem(val id: String, val cat: String, val value: Long, val share: Double)

private fun worstAspect(
    row: List<TreemapItem>,
    rowSum: Double,
    side: Double,
    remSum: Double,
    remArea: Double,
): Double {
    if (rowSum <= 0 || side <= 0 || remSum <= 0 || remArea <= 0) return Double.POSITIVE_INFINITY
    val thickness = (rowSum / remSum * remArea) / side
    if (thickness <= 0) return Double.POSITIVE_INFINITY
    var worst = 0.0
    for (it in row) {
        val len = (it.value / remSum * remArea) / thickness
        val r = if (len > thickness) len / thickness else thickness / max(0.0001, len)
        if (r > worst) worst = r
    }
    return worst
}

private fun layoutTreemap(
    items: List<TreemapItem>,
    x0: Float,
    y0: Float,
    w0: Float,
    h0: Float,
): List<Triple<TreemapItem, FloatArray, BooleanArray>> {
    val out = mutableListOf<Triple<TreemapItem, FloatArray, BooleanArray>>()
    val list = items.filter { it.value > 0 }.sortedByDescending { it.value }
    val total = list.sumOf { it.value }.toDouble()
    if (list.isEmpty() || total <= 0 || w0 <= 0 || h0 <= 0) return out

    var x = x0.toDouble()
    var y = y0.toDouble()
    var w = w0.toDouble()
    var h = h0.toDouble()
    var remSum = total
    var idx = 0
    while (idx < list.size) {
        val horiz = w >= h
        val side = if (horiz) h else w
        val remArea = w * h
        val row = mutableListOf(list[idx])
        var rowSum = list[idx].value.toDouble()
        idx++
        while (idx < list.size) {
            val cand = list[idx]
            val curW = worstAspect(row.toList(), rowSum, side, remSum, remArea)
            val nextW = worstAspect(row + cand, rowSum + cand.value, side, remSum, remArea)
            if (nextW <= curW) {
                row.add(cand)
                rowSum += cand.value
                idx++
            } else break
        }
        val frac = (rowSum / max(1e-9, remSum)).coerceIn(0.0, 1.0)
        if (horiz) {
            val stripW = w * frac
            var cy = y
            for (it in row) {
                val ih = h * (it.value.toDouble() / max(1e-9, rowSum))
                out.add(
                    Triple(
                        it,
                        floatArrayOf(x.toFloat(), cy.toFloat(), stripW.toFloat(), ih.toFloat()),
                        booleanArrayOf(false, false),
                    ),
                )
                cy += ih
            }
            x += stripW
            w = max(0.0, w - stripW)
        } else {
            val stripH = h * frac
            var cx = x
            for (it in row) {
                val iw = w * (it.value.toDouble() / max(1e-9, rowSum))
                out.add(
                    Triple(
                        it,
                        floatArrayOf(cx.toFloat(), y.toFloat(), iw.toFloat(), stripH.toFloat()),
                        booleanArrayOf(false, false),
                    ),
                )
                cx += iw
            }
            y += stripH
            h = max(0.0, h - stripH)
        }
        remSum -= rowSum
    }
    return out
}

fun buildContextTreemap(
    derived: ContextDerived,
    usage: ContextUsage,
    mapWidth: Float,
    mapHeight: Float,
): List<TreemapRect> {
    val mapDenom = max(1L, if (derived.measured > 0) derived.measured else derived.estTotal)
    val known = mutableListOf<TreemapItem>()
    var smallSum = 0L
    var smallAllSetup = true
    var knownSum = 0L

    derived.buckets.forEach { b ->
        if (b.displayTokens <= 0) return@forEach
        if (b.displayTokens.toDouble() / mapDenom < 0.018) {
            smallSum += b.displayTokens
            if (b.bucket.id !in SETUP_BUCKET_IDS) smallAllSetup = false
        } else {
            knownSum += b.displayTokens
            known.add(
                TreemapItem(
                    id = "c-${b.bucket.id}",
                    cat = b.bucket.id,
                    value = b.displayTokens,
                    share = b.share,
                ),
            )
        }
    }
    if (smallSum > 0 && smallSum.toDouble() / mapDenom >= 0.008) {
        knownSum += smallSum
        known.add(
            TreemapItem(
                id = "c-small",
                cat = SMALL_BUCKET_KEY,
                value = smallSum,
                share = smallSum.toDouble() / mapDenom,
            ),
        )
    }
    var unattr = 0L
    if (derived.unattributedTokens > 0 && derived.unattributedTokens.toDouble() / mapDenom >= 0.015) {
        unattr = derived.unattributedTokens
    }
    val grand = max(1L, knownSum + unattr)
    val unattrW = if (unattr > 0) (mapWidth * unattr.toDouble() / grand).toFloat() else 0f
    val knownW = max(0f, mapWidth - unattrW)
    val rects = layoutTreemap(known, 0f, 0f, knownW, mapHeight).map { (item, r, _) ->
        TreemapRect(
            id = item.id,
            cat = item.cat,
            value = item.value,
            share = item.share,
            x = r[0],
            y = r[1],
            w = r[2],
            h = r[3],
            isSmall = item.cat == SMALL_BUCKET_KEY,
        )
    }.toMutableList()
    if (unattrW > 2f) {
        rects.add(
            TreemapRect(
                id = "c-other",
                cat = "unattributed",
                value = unattr,
                share = unattr.toDouble() / mapDenom,
                x = knownW,
                y = 0f,
                w = unattrW,
                h = mapHeight,
                isOther = true,
            ),
        )
    }
    return rects
}
