package com.a2heng.androc.ui.ui

import androidx.compose.ui.unit.dp
import com.a2heng.androc.ui.data.Msg
import com.a2heng.androc.ui.data.Part
import com.a2heng.androc.ui.data.localizeError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 聊天布局的纯逻辑回归：行流合并、分组、列数/行数、缩进。
 * 这些规则都是反复踩坑后才定下来的，改动时要看这里的断言。
 */
class ChatLayoutTest {

    private fun msg(id: String, role: String = "assistant", error: String? = null, text: String = "") =
        Msg(id = id, role = role, created = 0, error = error, text = text)

    private fun tool(name: String) = Part.Tool(
        toolID = "$name-1", name = name, status = "completed", input = "", output = "", error = "",
    )

    // ---- buildRuns：连续的 assistant 消息共用一个行流 ----------------------

    @Test
    fun `consecutive assistants merge into one run`() {
        val runs = buildRuns(listOf(msg("a"), msg("b"), msg("c")))
        assertEquals(1, runs.size)
        assertEquals(listOf("a", "b", "c"), runs[0].messages.map { it.id })
    }

    @Test
    fun `user and error messages break the run`() {
        val runs = buildRuns(
            listOf(msg("a"), msg("u", role = "user"), msg("b"), msg("c", error = "boom"), msg("d")),
        )
        assertEquals(listOf(1, 1, 1, 1, 1), runs.map { it.messages.size })
        assertEquals(listOf("a", "u", "b", "c", "d"), runs.map { it.messages[0].id })
    }

    // ---- entryGroups：正文单独成段、子代理整宽 ------------------------------

    @Test
    fun `text splits the card grid`() {
        val groups = entryGroups(
            listOf(
                PartEntry(tool("shell"), null),
                PartEntry(Part.Text("说明"), null),
                PartEntry(tool("edit"), null),
            ),
        )
        assertEquals(3, groups.size)
        assertEquals(1, groups[0].entries.size)
        assertEquals("说明", groups[1].text)
        assertEquals(1, groups[2].entries.size)
    }

    @Test
    fun `subagent card is full width and breaks the grid`() {
        val groups = entryGroups(
            listOf(
                PartEntry(tool("shell"), null),
                PartEntry(tool("subagent"), null),
                PartEntry(tool("edit"), null),
            ),
        )
        assertEquals(3, groups.size)
        assertTrue(groups[1].fullWidth)
        assertEquals("subagent", (groups[1].entries[0].part as Part.Tool).name)
    }

    // ---- 档位：行数与列数 --------------------------------------------------

    @Test
    fun `detail levels map to 2 4 6 lines`() {
        assertEquals(2, capsuleLines("compact"))
        assertEquals(4, capsuleLines("full"))
        assertEquals(6, capsuleLines("expanded"))
    }

    @Test
    fun `columns follow width and level`() {
        // 手机宽度：小档两列，中/大档一列
        assertEquals(1, capsuleColumns("compact", 160.dp))
        assertEquals(2, capsuleColumns("compact", 328.dp))
        assertEquals(1, capsuleColumns("full", 328.dp))
        assertEquals(2, capsuleColumns("full", 700.dp))
    }

    // ---- dedentLines：整体左移，diff 标记不参与缩进 ------------------------

    @Test
    fun `common indent is removed`() {
        assertEquals(
            listOf("a", "  b"),
            dedentLines(listOf("    a", "      b")),
        )
    }

    @Test
    fun `diff markers are kept and ignored for indent`() {
        assertEquals(
            listOf("+a", "-b"),
            dedentLines(listOf("+    a", "-    b"), diff = true),
        )
    }

    // ---- 错误汉化：常见服务端错误都有中文 ---------------------------------

    @Test
    fun `common errors are localized`() {
        assertEquals("当前地区不可用", localizeError("not available in your region"))
        assertEquals("请求过于频繁，请稍后重试", localizeError("rate limit exceeded"))
        assertEquals("已达到使用上限，请稍后再试", localizeError("quota exceeded"))
        assertEquals("模型不可用（未开放或没有权限）", localizeError("Model unavailable: opencode-go/x"))
        assertEquals("网络连接中断，请重试", localizeError("ECONNRESET: socket closed"))
    }

    @Test
    fun `mini mode merges error messages and cards into one grid row`() {
        val e1 = Msg(id = "e1", role = "error", created = 0, error = "网络连接中断，请重试")
        val e2 = Msg(id = "e2", role = "error", created = 0, error = "网络连接中断，请重试")
        val a = Msg(id = "a", role = "assistant", created = 0, parts = listOf(tool("shell")))
        val runs = buildRuns(listOf(e1, e2, a), mergeErrors = true)
        assertEquals(1, runs.size)
        assertEquals(3, runs[0].messages.size)
        val entries = runEntries(runs[0].messages)
        assertEquals(2, entries.count { it.errorText != null })
        val rows = flattenEntries(entries, "mini", 6).filterIsInstance<RunRow.Cards>()
        assertEquals(3, rows.first().entries.size)
    }

    @Test
    fun `normal mode keeps error messages separate`() {
        val e = Msg(id = "e", role = "error", created = 0, error = "boom")
        val a = Msg(id = "a", role = "assistant", created = 0, parts = listOf(tool("shell")))
        val runs = buildRuns(listOf(e, a))
        assertEquals(2, runs.size)
    }
}
