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
        val s = parse("""{"id":"ses_1","title":"t","time":{"created":1,"updated":2,"archived":3}}""")
        assertEquals(3L, s.archivedAt)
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
}
