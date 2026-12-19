package com.a2heng.androc.ui.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContextAnalysisTest {

    private fun usage(json: String) =
        ContextUsage.from(Json.parseToJsonElement(json).jsonObject)

    @Test
    fun `full context usage parses v2-6 fields`() {
        val u = usage(
            """{
              "sessionID":"ses_1","throughSeq":42,"compacted":true,"compactionCount":1,"estimatedTotal":900,
              "window":{"measured":1000,"limit":10000,"compactionTrigger":8500,"reserve":1500,
                        "lastOutput":20,"lastReasoning":10,
                        "model":{"id":"m1","providerID":"p1"}},
              "cache":{"last":{"input":100,"cacheRead":850,"cacheWrite":50},
                       "session":{"input":200,"cacheRead":1700,"cacheWrite":100},"misses":1},
              "media":{"count":2,"bytes":2048,"dims":[{"width":10,"height":20,"mime":"image/png"}]},
              "prompt":{"source":"live","system":[{"label":"sys","source":"core/system","chars":12,"tokens":30}],
                        "tools":[{"label":"bash","source":"bash","chars":20,"tokens":40}]},
              "buckets":[{"id":"chat","tokens":800,"count":2,"inTok":300,"outTok":500,
                          "items":[{"id":"i1","label":"hello","tokens":800,"chars":5,
                                    "ref":{"kind":"part","messageID":"msg_1","partID":"p_1"}}]},
                         {"id":"baseline","tokens":100,"count":1,"items":[]}],
              "steps":[{"seq":1,"messageID":"msg_a","prompt":1000,"input":100,"output":20,"reasoning":10,
                        "cacheRead":850,"cacheWrite":50,"delta":0,"primary":"chat","label":"step"}]
            }""",
        )
        assertEquals(1000L, u.measured)
        assertEquals("m1", u.model)
        assertEquals("p1", u.providerID)
        assertEquals(42L, u.throughSeq)
        assertEquals(8500L, u.compactionTrigger)
        assertEquals(850L, u.cacheLast.cacheRead)
        assertEquals(1700L, u.cacheRead)
        assertEquals(200L, u.cacheInput)
        assertEquals(1, u.cacheMisses)
        assertEquals(2, u.media.count)
        assertEquals(2048L, u.media.bytes)
        assertEquals("image/png", u.media.dims.single().mime)
        assertEquals(2, u.prompt.system.size.plus(u.prompt.tools.size))
        assertEquals(1, u.buckets.first { it.id == "chat" }.items.size)
        assertEquals("part", u.buckets.first { it.id == "chat" }.items.single().ref?.kind)
        assertEquals(1, u.steps.size)
        assertEquals(850L, u.steps.single().cacheRead)
    }

    @Test
    fun `derive context reconciles under-count and splits session setup`() {
        val u = usage(
            """{
              "estimatedTotal":900,
              "window":{"measured":1000,"limit":10000,"compactionTrigger":8500},
              "cache":{"last":{"input":100,"cacheRead":850,"cacheWrite":50},
                       "session":{"input":200,"cacheRead":1700,"cacheWrite":100},"misses":1},
              "buckets":[{"id":"chat","tokens":800,"count":2,"items":[]},
                         {"id":"baseline","tokens":100,"count":1,"items":[]}],
              "steps":[{"seq":1,"messageID":"m","prompt":1000,"input":100,"output":0,"reasoning":0,
                        "cacheRead":850,"cacheWrite":50,"delta":0,"primary":"chat","label":""}]
            }""",
        )
        val d = deriveContext(u)
        assertFalse(d.isEstimated)
        assertEquals(ReconcileKind.Under, d.reconcileKind)
        assertEquals(100L, d.unattributedTokens)
        assertEquals(listOf("chat"), d.sessionBuckets.map { it.bucket.id })
        assertEquals(listOf("baseline"), d.setupBuckets.map { it.bucket.id })
        assertEquals(85, d.cacheLastPct)
        assertEquals(85, d.sessCachePct)
        assertEquals("85.00%", d.sessCachePctText)
        assertEquals(10, d.usagePct)
        assertEquals(1, d.steps.size)
        assertEquals(85, d.steps.single().cachePct)
    }

    @Test
    fun `derive context scales drift and detects mismatch`() {
        val drift = usage(
            """{"estimatedTotal":1100,"window":{"measured":1000,"limit":10000},
                 "buckets":[{"id":"chat","tokens":600,"count":1},{"id":"baseline","tokens":500,"count":1}]}""",
        )
        val d1 = deriveContext(drift)
        assertEquals(ReconcileKind.Drift, d1.reconcileKind)
        assertEquals(1100L, d1.estTotal)
        assertEquals(545L, d1.buckets.first { it.bucket.id == "chat" }.displayTokens)
        assertEquals(0L, d1.unattributedTokens)

        val mismatch = usage(
            """{"estimatedTotal":3000,"window":{"measured":1000,"limit":10000},
                 "buckets":[{"id":"chat","tokens":3000,"count":1}]}""",
        )
        val d2 = deriveContext(mismatch)
        assertEquals(ReconcileKind.Mismatch, d2.reconcileKind)
        assertEquals(0L, d2.buckets.single().displayTokens)
    }

    @Test
    fun `treemap fills known area and appends unattributed tile`() {
        val u = usage(
            """{"estimatedTotal":1000,"window":{"measured":1100,"limit":10000},
                 "buckets":[{"id":"chat","tokens":500,"count":1},{"id":"files","tokens":500,"count":1},
                            {"id":"mcp","tokens":5,"count":1}]}""",
        )
        val d = deriveContext(u)
        val rects = buildContextTreemap(d, u, 200f, 80f)
        assertTrue(rects.isNotEmpty())
        val chat = rects.first { it.cat == "chat" }
        assertTrue(chat.w > 0f && chat.h > 0f)
        assertEquals(95L, d.unattributedTokens)
        assertTrue(rects.any { it.isOther })
        // 每个矩形都在画布范围内
        rects.forEach { r ->
            assertTrue(r.x >= -0.01f && r.y >= -0.01f)
            assertTrue(r.x + r.w <= 200.01f && r.y + r.h <= 80.01f)
        }
    }

    @Test
    fun `empty context is recognized as no request`() {
        val u = usage("""{"estimatedTotal":0,"window":{"limit":10000},"buckets":[]}""")
        val d = deriveContext(u)
        assertEquals(ReconcileKind.NoRequest, d.reconcileKind)
        assertEquals(0L, d.activeTotal)
        assertTrue(d.buckets.isEmpty())
    }
}
