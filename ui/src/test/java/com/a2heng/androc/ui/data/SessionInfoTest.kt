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
                   {"index":0,"slot":"system","role":"system","title":"base","tokens":10,"chars":42,
                    "category":"baseline","meta":"m","text":"hello"}]}""",
            ).jsonObject,
        )
        assertEquals(99L, r.measuredPrompt)
        assertEquals(1, r.parts.size)
        assertEquals("system", r.parts[0].slot)
        assertEquals(10L, r.parts[0].tokens)
        assertEquals(42L, r.parts[0].chars)
        assertEquals("baseline", r.parts[0].category)
        assertEquals("hello", r.parts[0].text)
    }

    @Test
    fun `session asset parses v2-6 index entry`() {
        val a = SessionAsset.from(
            Json.parseToJsonElement(
                """{"id":"msg_1:file:0","sessionID":"ses_1","messageID":"msg_1","source":"user",
                   "type":"image","mime":"image/png","name":"a.png","key":"sha256:abc","blobID":"blob_1",
                   "path":"/tmp/a.png","bytes":123,"time":{"created":11,"updated":12}}""",
            ).jsonObject,
        )!!
        assertEquals("msg_1", a.messageID)
        assertEquals("image", a.type)
        assertEquals("blob_1", a.blobID)
        assertEquals(123L, a.bytes)
        assertEquals(12L, a.updated)
    }

    @Test
    fun `form parses when hidden external and multiselect defaults`() {
        val form = parseForm(
            Json.parseToJsonElement(
                """{"id":"frm_1","sessionID":"ses_1","title":"登录","fields":[
                   {"key":"mode","type":"string","title":"方式","options":[{"value":"token","label":"Token"}],"default":"token"},
                   {"key":"token","type":"string","title":"Token","when":[{"key":"mode","op":"eq","value":"token"}],"hidden":true,"default":"secret"},
                   {"key":"tags","type":"multiselect","title":"标签","options":[{"value":"a","label":"A"},{"value":"b","label":"B"}],"default":["a","b"]},
                   {"key":"auth","type":"external","url":"https://example.com/auth","title":"浏览器授权"}
                ]}""",
            ).jsonObject,
        )
        assertEquals(4, form.fields.size)
        val token = form.fields[1]
        assertEquals("mode", token.whenConditions.single().key)
        assertEquals("token", token.whenConditions.single().value)
        assertTrue(token.hidden)
        assertEquals(listOf("a", "b"), form.fields[2].defaultList)
        assertEquals("external", form.fields[3].type)
        assertEquals("https://example.com/auth", form.fields[3].externalUrl)
    }

    @Test
    fun `render context message narrows to referenced part`() {
        val raw = Json.parseToJsonElement(
            """{"id":"msg_a","type":"assistant","content":[
               {"type":"reasoning","text":"think"},
               {"type":"text","text":"hello"},
               {"type":"tool","id":"call_1","name":"read","state":{"status":"completed","input":{"path":"a.txt"},"content":[{"type":"text","text":"body"}]}}
            ]}""",
        ).jsonObject
        val all = renderContextMessage(raw, null)
        assertTrue(all.contains("think") && all.contains("hello") && all.contains("read"))
        val textPart = renderContextMessage(raw, ContextRef(kind = "part", messageID = "msg_a", index = 1))
        assertEquals("hello", textPart)
        val toolPart = renderContextMessage(raw, ContextRef(kind = "part", messageID = "msg_a", partID = "call_1"))
        assertTrue(toolPart.contains("read") && toolPart.contains("body"))
    }

    @Test
    fun `persistent pty parses session size and output offsets`() {
        val pty = parsePersistentPty(
            Json.parseToJsonElement(
                """{"id":"pty_1","title":"bash","command":"/bin/bash","cwd":"/tmp","status":"running",
                   "pid":42,"sessionID":"ses_1","userTitle":null,"foregroundProcess":"vim",
                   "size":{"cols":80,"rows":24},"output":{"head":10,"tail":20}}""",
            ).jsonObject,
        )
        assertEquals("ses_1", pty.sessionID)
        assertTrue(pty.persistent)
        assertEquals("vim", pty.foregroundProcess)
        assertEquals(80, pty.cols)
        assertEquals(24, pty.rows)
        assertEquals(10L, pty.outputHead)
        assertEquals(20L, pty.outputTail)
    }
}
