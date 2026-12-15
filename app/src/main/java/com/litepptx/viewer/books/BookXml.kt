// Copyright (c) 2026 Evilenor. All rights reserved. See LICENSE.
package com.litepptx.viewer.books

import android.graphics.Color
import android.util.Xml
import com.litepptx.viewer.office.TextFormats
import com.litepptx.viewer.pptx.Para
import com.litepptx.viewer.pptx.Run
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream

/**
 * Shared streaming-XML helpers for the book parsers (EPUB/FB2/ODT).
 *
 * The OOXML [com.litepptx.viewer.pptx.Dom] tree only keeps text of `t` nodes,
 * which is useless for XHTML/FB2/ODT, so the book parsers walk a pull parser
 * directly and emit the same Para/Run model the office viewer already renders.
 * Namespace processing is off: element and attribute names arrive qualified
 * ("text:p", "dc:title", "xlink:href"), and [local] strips the prefix.
 */
object BookXml {

    fun parser(input: InputStream): XmlPullParser {
        val p = Xml.newPullParser()
        try {
            p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        } catch (_: Exception) {
        }
        p.setInput(input, null)
        return p
    }

    /** Local name of the current start tag ("text:p" -> "p"). */
    fun local(p: XmlPullParser): String = (p.name ?: "").substringAfterLast(':').lowercase()

    /** Attribute value by local name, qualified or not. */
    fun attr(p: XmlPullParser, localName: String): String? {
        val want = localName.lowercase()
        for (i in 0 until p.attributeCount) {
            val n = p.getAttributeName(i) ?: continue
            if (n.substringAfterLast(':').lowercase() == want) return p.getAttributeValue(i)
        }
        return null
    }

    /**
     * Accumulates inline-styled text into [Run]s: strong/em depth counters fold
     * nested markup into one run per style change, so a paragraph of plain text
     * stays a single run (and the viewer's span work stays cheap).
     */
    class RunBuilder(private val baseSize: Float, private val baseBold: Boolean = false) {
        private var boldDepth = 0
        private var italicDepth = 0
        private var underlineDepth = 0
        private val cur = StringBuilder()
        private var curBold = baseBold
        private var curItalic = false
        private var curUnderline = false
        private val runs = ArrayList<Run>()

        fun pushBold() { flush(); boldDepth++ }
        fun popBold() { if (boldDepth > 0) boldDepth--; flush() }
        fun pushItalic() { flush(); italicDepth++ }
        fun popItalic() { if (italicDepth > 0) italicDepth--; flush() }
        fun pushUnderline() { flush(); underlineDepth++ }
        fun popUnderline() { if (underlineDepth > 0) underlineDepth--; flush() }

        fun append(text: String) {
            if (text.isEmpty()) return
            val b = baseBold || boldDepth > 0
            val it = italicDepth > 0
            val u = underlineDepth > 0
            if (cur.isNotEmpty() && (b != curBold || it != curItalic || u != curUnderline)) flush()
            curBold = b; curItalic = it; curUnderline = u
            cur.append(text)
        }

        fun flush() {
            if (cur.isNotEmpty()) {
                runs.add(Run(cur.toString(), baseSize, Color.BLACK, curBold, curItalic, curUnderline))
                cur.setLength(0)
            }
        }

        fun isEmpty(): Boolean = runs.isEmpty() && cur.isEmpty()

        fun build(): List<Run> {
            flush()
            return ArrayList(runs)
        }

        fun plainText(): String {
            val sb = StringBuilder()
            for (r in runs) sb.append(r.text)
            sb.append(cur)
            return sb.toString()
        }
    }

    /** Paragraph with RTL detection and an optional heading level for the TOC. */
    fun para(
        runs: List<Run>, size: Float, heading: Int = 0, bullet: String? = null,
        marL: Float = 0f, align: String = "l"
    ): Para {
        val text = runs.joinToString("") { it.text }
        return Para(
            align, TextFormats.firstStrongIsRtl(text), runs, bullet,
            marL, 0f, 1f, 0f, 0f, size, heading
        )
    }

    /** Collapse whitespace the way a rendered page would (markup pretty-printing). */
    fun squash(s: String): String = s.replace(Regex("\\s+"), " ").trim()

    /** "Chapter 10.jpg" natural order: digit runs compare numerically. */
    fun naturalCompare(a: String, b: String): Int {
        var i = 0; var j = 0
        while (i < a.length && j < b.length) {
            val ca = a[i]; val cb = b[j]
            if (ca.isDigit() && cb.isDigit()) {
                var ea = i; while (ea < a.length && a[ea].isDigit()) ea++
                var eb = j; while (eb < b.length && b[eb].isDigit()) eb++
                val na = a.substring(i, ea).trimStart('0').ifEmpty { "0" }
                val nb = b.substring(j, eb).trimStart('0').ifEmpty { "0" }
                if (na.length != nb.length) return na.length - nb.length
                val cmp = na.compareTo(nb)
                if (cmp != 0) return cmp
                i = ea; j = eb
            } else {
                if (ca != cb) return ca - cb
                i++; j++
            }
        }
        return (a.length - i) - (b.length - j)
    }
}
