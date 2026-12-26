package com.litepptx.viewer.office

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HtmlTextTest {
    @Test
    fun headingsParagraphsAndListsBecomeBlocksAndToc() {
        val doc = TextFormats.parseHtml(
            "<html><head><title>Hidden title</title><style>p{color:red}</style></head><body>" +
                "<h1>Chapter <b>One</b></h1><p>Hello <i>world</i>.</p>" +
                "<ul><li>First point</li><li>Second point</li></ul></body></html>"
        )
        assertEquals(4, doc.blocks.size)
        val heading = doc.blocks[0] as DocBlock.ParaBlock
        assertEquals(1, heading.para.heading)
        assertEquals("Chapter One", heading.para.runs.joinToString("") { it.text })
        assertTrue(heading.para.runs.last().bold)
        val body = doc.blocks[1] as DocBlock.ParaBlock
        assertEquals("Hello world.", body.para.runs.joinToString("") { it.text })
        assertTrue(body.para.runs[1].italic)
        val firstItem = doc.blocks[2] as DocBlock.ParaBlock
        assertEquals("•", firstItem.para.bullet)
        assertEquals(1, doc.toc.size)
        assertEquals("Chapter One", doc.toc[0].title)
        assertEquals(0, doc.toc[0].blockIndex)
    }

    @Test
    fun scriptsStylesAndHiddenHeadContentNeverReachTheReader() {
        val doc = TextFormats.parseHtml(
            "<html><head><title>secret</title><style>.x{display:none}</style></head><body>" +
                "<p>Visible</p><script>alert('bad')</script><style>body{color:red}</style>" +
                "<noscript>hidden fallback</noscript></body></html>"
        )
        val text = doc.textContent()
        assertEquals("Visible\n", text)
        assertFalse(text.contains("alert"))
        assertFalse(text.contains("secret"))
        assertFalse(text.contains("hidden fallback"))
    }

    @Test
    fun entitiesNumericReferencesAndRtlAreDecoded() {
        val doc = TextFormats.parseHtml("<p>سلام&nbsp;دنیا &amp; &#x645;&#1587; &#8212; &quot;ok&quot;</p>")
        val text = doc.textContent()
        assertTrue(text.contains("سلام دنیا & مس — \"ok\""))
        val block = doc.blocks[0] as DocBlock.ParaBlock
        assertTrue(block.para.rtl)
        assertEquals("& < > \" '", HtmlText.decodeEntities("&amp; &lt; &gt; &quot; &apos;"))
    }

    @Test
    fun malformedUnknownEntitiesStayReadable() {
        assertEquals("A &bogus; B & C", HtmlText.decodeEntities("A &bogus; B & C"))
        val doc = TextFormats.parseHtml("<p>one<br>two &mdash; <strong>three</strong></p>")
        val para = (doc.blocks[0] as DocBlock.ParaBlock).para
        assertEquals("one\ntwo — three", para.runs.joinToString("") { it.text })
    }

    @Test
    fun tablesBecomeRowsWithCellSeparators() {
        val doc = TextFormats.parseHtml("<table><tr><th>Name</th><th>Price</th></tr><tr><td>Book</td><td>10</td></tr></table>")
        assertEquals(2, doc.blocks.size)
        assertEquals("Name  |  Price", doc.blocks[0].let { (it as DocBlock.ParaBlock).para.runs.joinToString("") { r -> r.text } })
        assertEquals("Book  |  10", doc.blocks[1].let { (it as DocBlock.ParaBlock).para.runs.joinToString("") { r -> r.text } })
    }
}
