package com.a2heng.androc.ui.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 会话 JSON 的纯解析回归：归档时间、路径规范化。 */
class SessionInfoTest {

    private fun parse(json: String) = SessionInfo.from(Json.parseToJsonElement(json).jsonObject)

    @Test
    fun `archived timestamp is parsed from time`() {
        val s = parse("""{"id":"ses_1","title":"t","time":{"created":1,"updated":2,"archived":3,"idle":4}}""")
        assertEquals(3L, s.archivedAt)
        assertEquals(4L, s.idleAt)
        assertTrue(s.archived)
    }

    @Test
    fun `missing archived means not archived`() {
        val s = parse("""{"id":"ses_2","time":{"created":1,"updated":2}}""")
        assertNull(s.archivedAt)
        assertFalse(s.archived)
    }

    @Test
    fun `location directory is normalized`() {
        val s = parse("""{"id":"ses_3","location":{"directory":"/x\\y"},"time":{}}""")
        assertEquals("/x/y", s.directory)
    }

    @Test
    fun `context usage parses window, buckets and cache`() {
        val u = ContextUsage.from(
            Json.parseToJsonElement(
                """{"estimatedTotal":1234,"window":{"limit":10000,"model":{"modelID":"m"}},
                   "compacted":false,"compactionCount":2,
                   "buckets":[{"id":"chat","tokens":100,"count":1},
                              {"id":"files","tokens":900,"count":3}],
                   "cache":{"session":{"input":5,"cacheRead":7}}}""",
            ).jsonObject,
        )
        assertEquals(1234L, u.estimatedTotal)
        assertEquals(10000L, u.limit)
        assertEquals("m", u.model)
        assertEquals(listOf("files", "chat"), u.buckets.map { it.id })
        assertEquals(7L, u.cacheRead)
    }

    @Test
    fun `session stats parses summary`() {
        val s = SessionStats.from(
            Json.parseToJsonElement(
                """{"sessions":3,"subagents":1,"prompts":10,"steps":20,"cost":1.5,
                   "tokens":{"input":5,"output":6},"activeDays":4,"streak":2}""",
            ).jsonObject,
        )
        assertEquals(3, s.sessions)
        assertEquals(1.5, s.cost, 0.0001)
        assertEquals(5L, s.tokens?.input)
        assertEquals(2, s.streak)
    }

    @Test
    fun `context raw parses parts`() {
        val r = ContextRaw.from(
            Json.parseToJsonElement(
                """{"measuredPrompt":99,"source":"live","parts":[
                   {"index":0,"slot":"system","role":"system","title":"base","tokens":10}]}""",
            ).jsonObject,
        )
        assertEquals(99L, r.measuredPrompt)
        assertEquals(1, r.parts.size)
        assertEquals("system", r.parts[0].slot)
        assertEquals(10L, r.parts[0].tokens)
    }
}
