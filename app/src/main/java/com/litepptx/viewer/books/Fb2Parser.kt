// Copyright (c) 2026 Evilenor. All rights reserved. See LICENSE.
package com.litepptx.viewer.books

import android.util.Base64
import com.litepptx.viewer.books.BookXml.RunBuilder
import com.litepptx.viewer.books.BookXml.attr
import com.litepptx.viewer.books.BookXml.local
import com.litepptx.viewer.books.BookXml.parser
import com.litepptx.viewer.books.BookXml.para
import com.litepptx.viewer.books.BookXml.squash
import com.litepptx.viewer.office.BookMeta
import com.litepptx.viewer.office.DocBlock
import com.litepptx.viewer.office.DocDocument
import com.litepptx.viewer.office.TocEntry
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.InputStream

/**
 * FB2 reader: one streaming pass over the XML. `<binary>` images are decoded
 * into [imgDir] files named by their id, so an `<image l:href="#id">` seen
 * earlier in the body resolves to the same file once the binary arrives later
 * in the file (FB2 puts binaries at the end). In meta-only mode the body is
 * skipped but binaries are still read, so the cover is extracted either way.
 */
object Fb2Parser {

    const val MAX_BLOCKS = 6000
    private const val MAX_TOC = 600
    private const val MAX_BINARY = 6 * 1024 * 1024

    fun meta(input: InputStream, imgDir: File, coverFile: File?): BookMeta {
        val r = run(input, imgDir, coverFile, metaOnly = true)
        return r.second
    }

    fun parse(input: InputStream, imgDir: File, coverFile: File?): DocDocument {
        val (doc, _) = run(input, imgDir, coverFile, metaOnly = false)
        return doc
    }

    fun binaryFile(imgDir: File, id: String): File {
        val safe = id.replace(Regex("[^A-Za-z0-9._-]"), "_").ifEmpty { "img" }
        return File(imgDir, "fb2-$safe.img")
    }

    private fun run(
        input: InputStream, imgDir: File, coverFile: File?, metaOnly: Boolean
    ): Pair<DocDocument, BookMeta> {
        val blocks = ArrayList<DocBlock>()
        val toc = ArrayList<TocEntry>()
        var title = ""
        var author = ""
        var series = ""
        var coverId = ""
        var coverRef = ""
        var truncated = false

        var inBody = false
        var inTitleInfo = false
        var sectionDepth = 0
        var inEpigraph = false

        var builder: RunBuilder? = null
        var blockSize = 12f
        var blockHeading = 0
        var blockMarL = 0f

        fun flushBlock() {
            val rb = builder ?: return
            builder = null
            if (metaOnly || rb.isEmpty()) return
            val runs = rb.build()
            val text = runs.joinToString("") { it.text }
            if (squash(text).isEmpty()) return
            val idx = blocks.size
            blocks.add(DocBlock.ParaBlock(para(runs, blockSize, blockHeading, marL = blockMarL)))
            if (blockHeading in 1..6 && toc.size < MAX_TOC) {
                toc.add(TocEntry(squash(text).take(80), idx, blockHeading))
            }
        }

        fun startBlock(size: Float, heading: Int, marL: Float = 0f) {
            flushBlock()
            builder = RunBuilder(size, heading in 1..6)
            blockSize = size; blockHeading = heading; blockMarL = marL
        }

        fun ensure(): RunBuilder {
            if (builder == null) startBlock(12f, 0)
            return builder!!
        }

        try { imgDir.mkdirs() } catch (_: Throwable) { }

        val firstNames = StringBuilder()
        val lastNames = StringBuilder()
        var curBinaryId: String? = null
        val binaryText = StringBuilder()

        val p = parser(input)
        var ev = p.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            when (ev) {
                XmlPullParser.START_TAG -> {
                    val name = local(p)
                    when (name) {
                        "body" -> inBody = true
                        "title-info" -> inTitleInfo = true
                        "section" -> if (inBody) { sectionDepth++; flushBlock() }
                        "epigraph" -> if (inBody) { inEpigraph = true; flushBlock() }
                        "binary" -> {
                            curBinaryId = attr(p, "id")
                            binaryText.setLength(0)
                        }
                        "p" -> if (inBody && !metaOnly) {
                            if (inEpigraph) startBlock(12f, 0)
                            else startBlock(12f, 0)
                        }
                        "subtitle" -> if (inBody && !metaOnly) startBlock(14f, 2)
                        "title" -> if (inBody && !metaOnly) {
                            val lvl = sectionDepth.coerceIn(1, 4)
                            val size = when (lvl) { 1 -> 19f; 2 -> 16f; else -> 14f }
                            startBlock(size, lvl)
                        }
                        "v" -> if (inBody && !metaOnly) startBlock(12f, 0, marL = 457200f)
                        "emphasis" -> if (inBody && !metaOnly) ensure().pushItalic()
                        "strong" -> if (inBody && !metaOnly) ensure().pushBold()
                        "strikethrough" -> if (inBody && !metaOnly) ensure().pushUnderline()
                        "br" -> if (inBody && !metaOnly) ensure().append("\n")
                        "image" -> if (inTitleInfo) {
                            val href = attr(p, "href") ?: ""
                            if (href.startsWith("#")) coverRef = href.substring(1)
                        } else if (inBody && !metaOnly) {
                            val href = attr(p, "href") ?: ""
                            if (href.startsWith("#")) {
                                val id = href.substring(1)
                                flushBlock()
                                if (blocks.size < MAX_BLOCKS) {
                                    blocks.add(DocBlock.FileImageBlock(binaryFile(imgDir, id).absolutePath))
                                }
                            }
                        }
                        "book-title" -> if (inTitleInfo) title = squash(readRest(p))
                        "first-name" -> if (inTitleInfo) firstNames.append(squash(readRest(p)))
                        "middle-name" -> if (inTitleInfo) {
                            val t = squash(readRest(p))
                            if (t.isNotEmpty()) firstNames.append(' ').append(t)
                        }
                        "last-name" -> if (inTitleInfo) lastNames.append(squash(readRest(p)))
                        "sequence" -> if (inTitleInfo && series.isEmpty()) {
                            series = attr(p, "name") ?: ""
                        }
                    }
                }
                XmlPullParser.TEXT -> {
                    val t = p.text ?: ""
                    when {
                        curBinaryId != null -> if (binaryText.length < MAX_BINARY) binaryText.append(t.filterNot { it.isWhitespace() })
                        inBody && !inTitleInfo && !metaOnly -> ensure().append(t)
                        inTitleInfo -> Unit
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (local(p)) {
                        "body" -> { flushBlock(); inBody = false }
                        "title-info" -> inTitleInfo = false
                        "section" -> if (inBody) { flushBlock(); sectionDepth-- }
                        "epigraph" -> { flushBlock(); inEpigraph = false }
                        "p", "subtitle", "title", "v" -> if (inBody) flushBlock()
                        "emphasis" -> builder?.popItalic()
                        "strong" -> builder?.popBold()
                        "strikethrough" -> builder?.popUnderline()
                        "binary" -> {
                            val id = curBinaryId
                            if (id != null) {
                                try {
                                    val bytes = Base64.decode(binaryText.toString(), Base64.DEFAULT)
                                    val f = binaryFile(imgDir, id)
                                    f.outputStream().use { it.write(bytes) }
                                    if (id == coverRef || id.equals("cover", true) || id.equals("cov", true)) coverId = id
                                } catch (_: Throwable) {
                                }
                            }
                            curBinaryId = null
                            binaryText.setLength(0)
                        }
                    }
                }
            }
            if (!metaOnly && blocks.size >= MAX_BLOCKS) { truncated = true; break }
            ev = p.next()
        }
        flushBlock()
        if (author.isEmpty()) {
            author = listOf(firstNames.toString().trim(), lastNames.toString().trim())
                .filter { it.isNotEmpty() }.joinToString(" ")
        }
        var coverPath = ""
        if (coverId.isNotEmpty()) {
            val bf = binaryFile(imgDir, coverId)
            if (bf.exists() && bf.length() > 0) {
                if (coverFile != null) {
                    try {
                        bf.copyTo(coverFile, overwrite = true)
                        coverPath = coverFile.absolutePath
                    } catch (_: Throwable) {
                        coverPath = bf.absolutePath
                    }
                } else {
                    coverPath = bf.absolutePath
                }
            }
        }
        val m = BookMeta(title, author, series, coverPath)
        return DocDocument(blocks, null, truncated, toc, m) to m
    }

    /** Reads text until the matching end tag (parser is on the start tag). */
    private fun readRest(p: XmlPullParser): String {
        val sb = StringBuilder()
        var depth = 1
        var ev = p.next()
        while (ev != XmlPullParser.END_DOCUMENT && depth > 0) {
            when (ev) {
                XmlPullParser.START_TAG -> depth++
                XmlPullParser.TEXT -> sb.append(p.text)
                XmlPullParser.END_TAG -> depth--
            }
            if (depth > 0) ev = p.next()
        }
        return sb.toString()
    }
}
