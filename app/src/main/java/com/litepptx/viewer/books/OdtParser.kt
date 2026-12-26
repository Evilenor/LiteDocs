// Copyright (c) 2026 Evilenor. All rights reserved. See LICENSE.
package com.litepptx.viewer.books

import android.net.Uri
import com.litepptx.viewer.books.BookXml.RunBuilder
import com.litepptx.viewer.books.BookXml.attr
import com.litepptx.viewer.books.BookXml.local
import com.litepptx.viewer.books.BookXml.parser
import com.litepptx.viewer.books.BookXml.para
import com.litepptx.viewer.books.BookXml.squash
import com.litepptx.viewer.office.BookMeta
import com.litepptx.viewer.office.DocBlock
import com.litepptx.viewer.office.DocDocument
import com.litepptx.viewer.office.OoxmlPackage
import com.litepptx.viewer.office.TocEntry
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream

/**
 * Lightweight ODT reader: streams content.xml out of the zip into the shared
 * block model. Automatic styles (bold/italic runs) are read from the
 * automatic-styles part so spans keep their formatting.
 */
object OdtParser {

    const val MAX_BLOCKS = 4000
    private const val MAX_TOC = 600

    fun parse(pkg: OoxmlPackage): DocDocument {
        val input = pkg.entry("content.xml")
            ?: return DocDocument(emptyList(), pkg, false, emptyList(), BookMeta())
        val styles = parseStyles(pkg)
        return parseContent(input, pkg, styles)
    }

    /** Flat ODF text (.fodt) has the same content.xml body in one plain XML file. */
    fun parseFlat(input: InputStream): DocDocument {
        val bytes = input.use { it.readBytes() }
        val styles = parseStyles(ByteArrayInputStream(bytes))
        return parseContent(ByteArrayInputStream(bytes), null, styles)
    }

    private fun parseContent(
        input: InputStream,
        pkg: OoxmlPackage?,
        styles: Map<String, Pair<Boolean, Boolean>>
    ): DocDocument {
        val blocks = ArrayList<DocBlock>()
        val toc = ArrayList<TocEntry>()
        var truncated = false
        var inText = false
        var inTable = false
        var pendingBullet = false

        var builder: RunBuilder? = null
        var blockSize = 12f
        var blockHeading = 0
        var blockBullet: String? = null
        var blockMarL = 0f

        fun flushBlock() {
            val rb = builder ?: return
            builder = null
            if (rb.isEmpty()) return
            val runs = rb.build()
            val text = runs.joinToString("") { it.text }
            if (squash(text).isEmpty()) return
            val idx = blocks.size
            blocks.add(DocBlock.ParaBlock(para(runs, blockSize, blockHeading, blockBullet, blockMarL)))
            if (blockHeading in 1..6 && toc.size < MAX_TOC) {
                toc.add(TocEntry(squash(text).take(80), idx, blockHeading))
            }
        }

        fun startBlock(size: Float, heading: Int = 0, bullet: String? = null, marL: Float = 0f) {
            flushBlock()
            builder = RunBuilder(size, heading in 1..6)
            blockSize = size; blockHeading = heading; blockBullet = bullet; blockMarL = marL
        }

        fun ensure(): RunBuilder {
            if (builder == null) startBlock(12f)
            return builder!!
        }

        // Style (bold/italic) spans currently open, by style name.
        val openStyles = ArrayList<String>()
        fun applyStyle(name: String) {
            val st = styles[name] ?: return
            if (st.first) ensure().pushBold()
            if (st.second) ensure().pushItalic()
        }
        fun unapplyStyle(name: String) {
            val st = styles[name] ?: return
            if (st.first) builder?.popBold()
            if (st.second) builder?.popItalic()
        }

        try {
            val p = parser(input)
            var ev = p.eventType
            while (ev != XmlPullParser.END_DOCUMENT) {
                when (ev) {
                    XmlPullParser.START_TAG -> {
                        val name = local(p)
                        when {
                            name == "text" && !inText -> inText = true
                            !inText -> Unit
                            name == "h" -> {
                                val lvl = (attr(p, "outline-level")?.toIntOrNull() ?: 1).coerceIn(1, 6)
                                val size = when (lvl) { 1 -> 19f; 2 -> 16f; 3 -> 14f; 4 -> 13f; else -> 12f }
                                startBlock(size, lvl)
                            }
                            name == "p" -> {
                                if (inTable) {
                                    if (builder != null) ensure().append(" ")
                                } else {
                                    val bullet = if (pendingBullet) "•" else null
                                    pendingBullet = false
                                    if (bullet != null) startBlock(12f, bullet = bullet, marL = 228600f)
                                    else startBlock(12f)
                                }
                            }
                            name == "list" -> flushBlock()
                            name == "list-item" -> {
                                flushBlock()
                                // The nested text:p carries the text; flag it as a bullet.
                                pendingBullet = true
                            }
                            name == "span" -> {
                                val styleName = attr(p, "style-name") ?: ""
                                openStyles.add(styleName)
                                applyStyle(styleName)
                            }
                            name == "a" -> Unit // link text is kept, target ignored
                            name == "tab" -> ensure().append("\t")
                            name == "line-break" -> ensure().append("\n")
                            name == "s" -> ensure().append(" ")
                            name == "image" -> {
                                val href = attr(p, "href") ?: ""
                                if (href.isNotEmpty() && pkg?.hasEntry(href) == true && blocks.size < MAX_BLOCKS) {
                                    flushBlock()
                                    blocks.add(DocBlock.ImageBlock(Uri.decode(href), 0L, 0L))
                                }
                            }
                            name == "table" -> { flushBlock(); inTable = true }
                            name == "table-row" -> if (inTable) startBlock(12f)
                            name == "table-cell" -> if (inTable && builder != null && !ensure().isEmpty()) ensure().append("  ")
                            name == "section" -> flushBlock()
                        }
                    }
                    XmlPullParser.TEXT -> if (inText) {
                        ensure().append(p.text ?: "")
                    }
                    XmlPullParser.END_TAG -> {
                        val name = local(p)
                        when {
                            name == "text" -> { flushBlock(); inText = false }
                            !inText -> Unit
                            name == "h" || name == "p" -> flushBlock()
                            name == "list-item" -> flushBlock()
                            name == "list" -> flushBlock()
                            name == "span" -> {
                                if (openStyles.isNotEmpty()) unapplyStyle(openStyles.removeAt(openStyles.size - 1))
                            }
                            name == "table" -> { flushBlock(); inTable = false }
                            name == "table-row" -> if (inTable) flushBlock()
                        }
                    }
                }
                if (blocks.size >= MAX_BLOCKS) { truncated = true; break }
                ev = p.next()
            }
        } catch (_: Throwable) {
        } finally {
            try { input.close() } catch (_: Throwable) { }
        }
        flushBlock()
        return DocDocument(blocks, pkg, truncated, toc, BookMeta())
    }

    // (list-item bullet state lives per-parse, see parse())
    /** style name -> (bold, italic) from automatic-styles in content.xml. */
    private fun parseStyles(pkg: OoxmlPackage): Map<String, Pair<Boolean, Boolean>> {
        val input = pkg.entry("content.xml") ?: return emptyMap()
        return parseStyles(input)
    }

    private fun parseStyles(input: InputStream): Map<String, Pair<Boolean, Boolean>> {
        val map = HashMap<String, Pair<Boolean, Boolean>>()
        try {
            val p = parser(input)
            var ev = p.eventType
            var current: String? = null
            var bold = false
            var italic = false
            while (ev != XmlPullParser.END_DOCUMENT) {
                when (ev) {
                    XmlPullParser.START_TAG -> {
                        if (local(p) == "style") {
                            current = attr(p, "name")
                            bold = false; italic = false
                        } else if (local(p) == "text-properties") {
                            val w = attr(p, "font-weight") ?: ""
                            if (w == "bold") bold = true
                            val st = attr(p, "font-style") ?: ""
                            if (st == "italic") italic = true
                        }
                    }
                    XmlPullParser.END_TAG -> if (local(p) == "style") {
                        current?.let { map[it] = bold to italic }
                        current = null
                    }
                }
                ev = p.next()
            }
        } catch (_: Throwable) {
        } finally {
            try { input.close() } catch (_: Throwable) { }
        }
        return map
    }
}
