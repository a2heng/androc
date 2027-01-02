package com.a2heng.androc.ui.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownHtmlTest {
    @Test
    fun `details summary renders content without raw tags`() {
        val out = normalizeMarkdownHtml(
            "<details><summary>展开看看</summary>\n\n**正文** &amp; 说明\n</details>",
        )
        assertFalse(out.contains("<details"))
        assertFalse(out.contains("<summary"))
        assertTrue(out.contains("**展开看看**"))
        assertTrue(out.contains("**正文** & 说明"))
    }

    @Test
    fun `converts anchors images breaks formatting and entities`() {
        val out = normalizeMarkdownHtml(
            "看 <a href=\"https://example.com/a?b=1&c=2\">这里</a><br>" +
                "<b>粗</b> <i>斜</i> <del>删</del> <u>下划线</u> <code>x &lt; y</code>" +
                "<img src=\"/tmp/a.png\" alt=\"图\">",
        )
        assertTrue(out.contains("[这里](https://example.com/a?b=1&c=2)"))
        assertTrue(out.contains("**粗**"))
        assertTrue(out.contains("*斜*"))
        assertTrue(out.contains("~~删~~"))
        assertTrue(out.contains("<u>下划线</u>"))
        assertTrue(out.contains("`x < y`"))
        assertTrue(out.contains("![图](/tmp/a.png)"))
        assertFalse(out.contains("<br"))
    }

    @Test
    fun `keeps markdown code blocks and inline code untouched`() {
        val src = "```html\n<div class=\"x\">&amp;</div>\n```\n\n行内 `<b>&amp;</b>` 保留"
        val out = normalizeMarkdownHtml(src)
        assertTrue(out.contains("<div class=\"x\">&amp;</div>"))
        assertTrue(out.contains("`<b>&amp;</b>`"))
    }

    @Test
    fun `converts simple html table to pipe table`() {
        val out = normalizeMarkdownHtml(
            "<table><tr><th>名字</th><th>值</th></tr><tr><td>a|b</td><td><b>9</b></td></tr></table>",
        )
        assertTrue(out.contains("| 名字 | 值 |"))
        assertTrue(out.contains("| --- | --- |"))
        assertTrue(out.contains("a\\|b"))
        assertTrue(out.contains("| 9 |"))
    }

    @Test
    fun `converts headings lists hr and pre`() {
        val out = normalizeMarkdownHtml(
            "<h2>标题</h2><ul><li>一</li><li>二</li></ul><hr><pre><code>val a = 1 &lt; 2</code></pre>",
        )
        assertTrue(out.contains("## 标题"))
        assertTrue(out.contains("- 一"))
        assertTrue(out.contains("- 二"))
        assertTrue(out.contains("---"))
        assertTrue(out.contains("```\nval a = 1 < 2\n```"))
    }
}
