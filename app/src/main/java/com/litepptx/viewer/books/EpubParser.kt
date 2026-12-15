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
import java.io.File
import java.io.InputStream

/**
 * Lightweight EPUB reader: container.xml -> OPF (metadata, manifest, spine),
 * then each XHTML chapter streamed into the same block model as DOCX, so the
 * office viewer renders books with its existing search/bookmark/zoom paths.
 * One bad chapter is skipped, never the whole book.
 */
object EpubParser {

    const val MAX_BLOCKS = 6000
    private const val MAX_TOC = 600

    private class Opf(
        var title: String = "",
        var author: String = "",
        var series: String = "",
        var coverId: String = "",
        val manifest: MutableMap<String, String> = HashMap(), // id -> href
        val manifestByHref: MutableMap<String, String> = HashMap(), // href -> id
        val coverHref: String = "",
        val spine: MutableList<String> = ArrayList() // manifest ids in reading order
    ) {
        var coverHrefResolved: String = ""
    }

    private class CoverInfo(val href: String)

    // ------------------------------------------------------------------ meta

    /** Metadata + cover only (no chapter parsing) — used by the library scan. */
    fun meta(pkg: OoxmlPackage, coverFile: File?): BookMeta {
        val opfPath = opfPath(pkg) ?: return BookMeta()
        val dir = opfPath.substringBeforeLast('/', "")
        val opf = parseOpf(pkg, opfPath)
        var coverPath = ""
        val coverEntry = coverEntryPath(pkg, dir, opf)
        if (coverEntry != null && coverFile != null) {
            try {
                pkg.entry(coverEntry)?.use { input ->
                    coverFile.outputStream().use { out -> input.copyTo(out, 16 * 1024) }
                }
                if (coverFile.length() > 0) coverPath = coverFile.absolutePath
            } catch (_: Throwable) {
            }
        }
        return BookMeta(opf.title, opf.author, opf.series, coverPath)
    }

    fun extractCover(pkg: OoxmlPackage, dest: File): Boolean {
        val opfPath = opfPath(pkg) ?: return false
        val dir = opfPath.substringBeforeLast('/', "")
        val opf = parseOpf(pkg, opfPath)
        val entry = coverEntryPath(pkg, dir, opf) ?: return false
        return try {
            pkg.entry(entry)?.use { input ->
                dest.outputStream().use { out -> input.copyTo(out, 16 * 1024) }
            }
            dest.length() > 0
        } catch (_: Throwable) {
            false
        }
    }

    private fun coverEntryPath(pkg: OoxmlPackage, opfDir: String, opf: Opf): String? {
        val byId = opf.coverId.takeIf { it.isNotEmpty() }?.let { opf.manifest[it] }
        val href = byId ?: opf.coverHrefResolved.takeIf { it.isNotEmpty() }
            ?: opf.manifest.entries.firstOrNull { (_, h) ->
                h.substringAfterLast('/').lowercase().contains("cover")
            }?.value
        if (href.isNullOrEmpty()) return null
        val resolved = pkg.resolve(opfDir, Uri.decode(href))
        return if (pkg.hasEntry(resolved)) resolved else null
    }

    private fun opfPath(pkg: OoxmlPackage): String? {
        val input = pkg.entry("META-INF/container.xml") ?: return null
        var found: String? = null
        try {
            val p = parser(input)
            var ev = p.eventType
            while (ev != XmlPullParser.END_DOCUMENT && found == null) {
                if (ev == XmlPullParser.START_TAG && local(p) == "rootfile") {
                    found = attr(p, "full-path")
                }
                ev = p.next()
            }
        } catch (_: Throwable) {
        } finally {
            try { input.close() } catch (_: Throwable) { }
        }
        if (found != null && pkg.hasEntry(found)) return found
        // Fallback: a single .opf at the package root.
        return "content.opf".takeIf { pkg.hasEntry(it) }
    }

    private fun parseOpf(pkg: OoxmlPackage, opfPath: String): Opf {
        val opf = Opf()
        val input = pkg.entry(opfPath) ?: return opf
        val dir = opfPath.substringBeforeLast('/', "")
        var inMeta = false
        var inManifest = false
        var inSpine = false
        var coverByProp = ""
        val creators = StringBuilder()
        try {
            val p = parser(input)
            var ev = p.eventType
            while (ev != XmlPullParser.END_DOCUMENT) {
                when (ev) {
                    XmlPullParser.START_TAG -> {
                        when (local(p)) {
                            "metadata" -> inMeta = true
                            "manifest" -> inManifest = true
                            "spine" -> inSpine = true
                            "item" -> if (inManifest) {
                                val id = attr(p, "id") ?: ""
                                val href = attr(p, "href") ?: ""
                                if (id.isNotEmpty() && href.isNotEmpty()) {
                                    opf.manifest[id] = href
                                    opf.manifestByHref[href] = id
                                }
                                val props = attr(p, "properties") ?: ""
                                if (props.split(' ', '\t').any { it == "cover-image" }) coverByProp = href
                                if (id == "cover" && opf.coverId.isEmpty()) opf.coverId = id
                            }
                            "itemref" -> if (inSpine) {
                                attr(p, "idref")?.let { opf.spine.add(it) }
                            }
                            "meta" -> if (inMeta) {
                                val name = (attr(p, "name") ?: "").lowercase()
                                val content = attr(p, "content") ?: ""
                                when (name) {
                                    "cover" -> if (opf.coverId.isEmpty()) opf.coverId = content
                                    "calibre:series", "series" -> if (opf.series.isEmpty()) opf.series = content
                                }
                            }
                            "title" -> if (inMeta && opf.title.isEmpty()) {
                                opf.title = squash(readText(p))
                            }
                            "creator" -> if (inMeta) {
                                val t = squash(readText(p))
                                if (t.isNotEmpty()) {
                                    if (creators.isNotEmpty()) creators.append(", ")
                                    creators.append(t)
                                }
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> when (local(p)) {
                        "metadata" -> inMeta = false
                        "manifest" -> inManifest = false
                        "spine" -> inSpine = false
                    }
                }
                ev = p.next()
            }
        } catch (_: Throwable) {
        } finally {
            try { input.close() } catch (_: Throwable) { }
        }
        opf.author = creators.toString()
        opf.coverHrefResolved = coverByProp
        return opf
    }

    /** Reads the text of the current element (called on its START_TAG). */
    private fun readText(p: XmlPullParser): String {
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

    // ------------------------------------------------------------------ book

    fun parse(pkg: OoxmlPackage, coverFile: File?): DocDocument {
        val opfPath = opfPath(pkg)
            ?: return DocDocument(emptyList(), pkg, false, emptyList(), BookMeta())
        val dir = opfPath.substringBeforeLast('/', "")
        val opf = parseOpf(pkg, opfPath)
        val blocks = ArrayList<DocBlock>()
        val toc = ArrayList<TocEntry>()
        var truncated = false

        val chapterIds = if (opf.spine.isNotEmpty()) opf.spine
        else opf.manifest.entries.filter { it.value.endsWith(".xhtml") || it.value.endsWith(".html") }.map { it.key }
        for (id in chapterIds) {
            if (blocks.size >= MAX_BLOCKS) { truncated = true; break }
            val href = opf.manifest[id] ?: continue
            val entry = pkg.resolve(dir, Uri.decode(href))
            val input = pkg.entry(entry) ?: continue
            try {
                parseChapter(input, entry.substringBeforeLast('/', ""), pkg, blocks, toc)
            } catch (_: Throwable) {
                // Skip one bad chapter and keep the rest of the book.
            } finally {
                try { input.close() } catch (_: Throwable) { }
            }
        }

        var coverPath = ""
        val coverEntry = coverEntryPath(pkg, dir, opf)
        if (coverEntry != null && coverFile != null) {
            try {
                pkg.entry(coverEntry)?.use { input ->
                    coverFile.outputStream().use { out -> input.copyTo(out, 16 * 1024) }
                }
                if (coverFile.length() > 0) coverPath = coverFile.absolutePath
            } catch (_: Throwable) {
            }
        }
        val m = BookMeta(opf.title, opf.author, opf.series, coverPath)
        return DocDocument(blocks, pkg, truncated, toc, m)
    }

    // ------------------------------------------------------------------ chapter

    private val headingSizes = mapOf(1 to 20f, 2 to 17f, 3 to 15f, 4 to 13f, 5 to 12f, 6 to 11f)

    private fun parseChapter(
        input: InputStream, chapterDir: String, pkg: OoxmlPackage,
        blocks: MutableList<DocBlock>, toc: MutableList<TocEntry>
    ) {
        var skipDepth = 0 // inside head/script/style/svg
        var builder: RunBuilder? = null
        var blockSize = 12f
        var blockHeading = 0
        var blockBullet: String? = null
        var blockMarL = 0f
        var blockAlign = "l"

        fun flushBlock() {
            val rb = builder ?: return
            builder = null
            if (rb.isEmpty()) return
            val runs = rb.build()
            val text = runs.joinToString("") { it.text }
            if (squash(text).isEmpty()) return
            val idx = blocks.size
            blocks.add(DocBlock.ParaBlock(para(runs, blockSize, blockHeading, blockBullet, blockMarL, blockAlign)))
            if (blockHeading in 1..6 && toc.size < MAX_TOC) {
                toc.add(TocEntry(squash(text).take(80), idx, blockHeading))
            }
        }

        fun startBlock(size: Float, heading: Int, bullet: String? = null, marL: Float = 0f, align: String = "l") {
            flushBlock()
            builder = RunBuilder(size, heading in 1..6)
            blockSize = size; blockHeading = heading; blockBullet = bullet; blockMarL = marL; blockAlign = align
        }

        fun ensure(): RunBuilder {
            if (builder == null) startBlock(12f, 0)
            return builder!!
        }

        val p = parser(input)
        var ev = p.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            when (ev) {
                XmlPullParser.START_TAG -> {
                    val name = local(p)
                    when (name) {
                        "head", "script", "style", "svg", "title" -> skipDepth++
                        "h1", "h2", "h3", "h4", "h5", "h6" -> if (skipDepth == 0) {
                            val lvl = (name[1] - '0')
                            startBlock(headingSizes[lvl] ?: 12f, lvl, align = alignOf(p))
                        }
                        "p" -> if (skipDepth == 0) startBlock(12f, 0, align = alignOf(p))
                        "li" -> if (skipDepth == 0) startBlock(12f, 0, bullet = "•", align = alignOf(p))
                        "blockquote" -> if (skipDepth == 0) startBlock(12f, 0, marL = 457200f, align = alignOf(p))
                        "pre" -> if (skipDepth == 0) startBlock(11f, 0)
                        "dt" -> if (skipDepth == 0) startBlock(12f, 0)
                        "dd" -> if (skipDepth == 0) startBlock(12f, 0, marL = 457200f)
                        "tr" -> if (skipDepth == 0) startBlock(12f, 0)
                        "td", "th" -> if (skipDepth == 0 && builder != null && !ensure().isEmpty()) ensure().append("  ")
                        "strong", "b" -> if (skipDepth == 0) ensure().pushBold()
                        "em", "i" -> if (skipDepth == 0) ensure().pushItalic()
                        "u" -> if (skipDepth == 0) ensure().pushUnderline()
                        "br" -> if (skipDepth == 0) ensure().append("\n")
                        "img" -> if (skipDepth == 0) {
                            val src = attr(p, "src") ?: ""
                            if (src.isNotEmpty() && !src.startsWith("http", true) && !src.startsWith("data:")) {
                                flushBlock()
                                val resolved = pkg.resolve(chapterDir, Uri.decode(src.substringBefore('#')))
                                if (pkg.hasEntry(resolved) && blocks.size < MAX_BLOCKS) {
                                    blocks.add(DocBlock.ImageBlock(resolved, 0L, 0L))
                                }
                            }
                        }
                    }
                }
                XmlPullParser.TEXT -> if (skipDepth == 0) {
                    ensure().append(p.text ?: "")
                }
                XmlPullParser.END_TAG -> {
                    when (local(p)) {
                        "head", "script", "style", "svg", "title" -> if (skipDepth > 0) skipDepth--
                        "h1", "h2", "h3", "h4", "h5", "h6", "p", "li", "blockquote", "pre",
                        "dt", "dd", "tr" -> if (skipDepth == 0) flushBlock()
                        "strong", "b" -> if (skipDepth == 0) builder?.popBold()
                        "em", "i" -> if (skipDepth == 0) builder?.popItalic()
                        "u" -> if (skipDepth == 0) builder?.popUnderline()
                    }
                }
            }
            if (blocks.size >= MAX_BLOCKS) break
            ev = p.next()
        }
        flushBlock()
    }

    private fun alignOf(p: XmlPullParser): String {
        val style = (attr(p, "style") ?: "").lowercase()
        return when {
            style.contains("text-align:center") || style.contains("text-align: center") -> "ctr"
            style.contains("text-align:right") || style.contains("text-align: right") -> "r"
            else -> "l"
        }
    }
}
