// Copyright (c) 2026 Evilenor. All rights reserved. See LICENSE.
package com.litepptx.viewer.office

import android.graphics.Color
import com.litepptx.viewer.books.BookXml
import com.litepptx.viewer.pptx.Para
import com.litepptx.viewer.pptx.Run

/**
 * Small, safe HTML reader for local documents. It never executes scripts, loads
 * remote resources or renders through a browser: markup is converted into the
 * same paragraphs/runs as DOCX/EPUB, so search, themes, quotes and TTS all work.
 * Supports headings, paragraphs, lists, blockquotes, preformatted text, line
 * breaks, common emphasis tags, tables as text rows and HTML entities.
 */
object HtmlText {
    const val MAX_BLOCKS = 8000
    private const val MAX_TOC = 600
    private const val QUOTE_MARGIN_EMU = 228600f

    private val SKIP_BLOCKS = Regex(
        "(?is)<!--.*?-->|<script\\b[^>]*>.*?</script\\s*>|<style\\b[^>]*>.*?</style\\s*>" +
            "|<noscript\\b[^>]*>.*?</noscript\\s*>|<head\\b[^>]*>.*?</head\\s*>" +
            "|<title\\b[^>]*>.*?</title\\s*>"
    )
    private val WHITESPACE = Regex("\\s+")
    private val BLOCK_TAGS = setOf(
        "p", "div", "section", "article", "header", "footer", "main", "aside",
        "figure", "figcaption", "details", "summary", "address", "center",
        "form", "fieldset", "legend"
    )
    private val HEADING_SIZES = floatArrayOf(22f, 19f, 17f, 15f, 14f, 13f)

    private val ENTITIES = mapOf(
        "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'",
        "nbsp" to " ", "ensp" to " ", "emsp" to " ", "thinsp" to " ",
        "ndash" to "–", "mdash" to "—", "hellip" to "…", "bull" to "•",
        "middot" to "·", "lsquo" to "‘", "rsquo" to "’", "ldquo" to "“", "rdquo" to "”",
        "laquo" to "«", "raquo" to "»", "copy" to "©", "reg" to "®", "trade" to "™",
        "times" to "×", "divide" to "÷", "plusmn" to "±", "deg" to "°",
        "shy" to "", "zwnj" to "\u200C", "zwj" to "\u200D"
    )

    fun parse(html: String): DocDocument {
        val clean = SKIP_BLOCKS.replace(html.replace("\r\n", "\n").replace('\r', '\n'), " ")
        val blocks = ArrayList<DocBlock>()
        val toc = ArrayList<TocEntry>()
        var truncated = false

        var runs = ArrayList<Run>()
        val current = StringBuilder()
        var currentBold = false
        var currentItalic = false
        var currentUnderline = false
        var boldDepth = 0
        var italicDepth = 0
        var underlineDepth = 0
        var quoteDepth = 0
        var rowCells = 0

        var blockSize = 12f
        var blockHeading = 0
        var blockBullet: String? = null
        var blockMargin = 0f
        var preformatted = false
        var blockItalic = false

        fun flushRun() {
            if (current.isEmpty()) return
            runs.add(
                Run(
                    current.toString(), blockSize, Color.BLACK,
                    currentBold, currentItalic, currentUnderline
                )
            )
            current.setLength(0)
        }

        fun resetInline() {
            runs = ArrayList()
            current.setLength(0)
            boldDepth = 0
            italicDepth = 0
            underlineDepth = 0
            currentBold = false
            currentItalic = false
            currentUnderline = false
            blockSize = 12f
            blockHeading = 0
            blockBullet = null
            blockMargin = 0f
            preformatted = false
            blockItalic = false
        }

        fun flushBlock() {
            flushRun()
            val cleaned = ArrayList<Run>(runs.size)
            for (i in runs.indices) {
                var text = runs[i].text
                if (i == runs.indices.first) text = text.trimStart()
                if (i == runs.indices.last) text = text.trimEnd()
                if (text.isNotEmpty()) {
                    val run = runs[i]
                    cleaned.add(Run(text, run.sizePt, run.color, run.bold, run.italic, run.underline))
                }
            }
            val text = cleaned.joinToString("") { it.text }
            val heading = blockHeading
            val bullet = blockBullet
            val margin = blockMargin
            val size = blockSize
            resetInline()
            if (text.isBlank()) return
            if (blocks.size >= MAX_BLOCKS) {
                truncated = true
                return
            }
            val index = blocks.size
            val rtl = TextFormats.firstStrongIsRtl(text)
            blocks.add(DocBlock.ParaBlock(Para("l", rtl, cleaned, bullet, margin, 0f, 1f, 0f, 0f, size, heading)))
            if (heading in 1..6 && toc.size < MAX_TOC) {
                toc.add(TocEntry(BookXml.squash(text).take(80), index, heading))
            }
        }

        fun startBlock(
            size: Float = 12f,
            heading: Int = 0,
            bullet: String? = null,
            margin: Float = 0f,
            pre: Boolean = false
        ) {
            flushBlock()
            blockSize = size
            blockHeading = heading
            blockBullet = bullet
            blockMargin = when {
                margin > 0f -> margin
                quoteDepth > 0 -> QUOTE_MARGIN_EMU
                else -> 0f
            }
            preformatted = pre
            blockItalic = quoteDepth > 0 && heading == 0
        }

        fun appendText(raw: String, literal: Boolean = false) {
            if (raw.isEmpty()) return
            val text = if (preformatted || literal) raw else WHITESPACE.replace(raw, " ")
            if (text.isEmpty()) return
            val bold = boldDepth > 0 || blockHeading in 1..6
            val italic = italicDepth > 0 || blockItalic
            val underline = underlineDepth > 0
            if (current.isNotEmpty() &&
                (bold != currentBold || italic != currentItalic || underline != currentUnderline)
            ) {
                flushRun()
            }
            currentBold = bold
            currentItalic = italic
            currentUnderline = underline
            current.append(text)
        }

        var i = 0
        while (i < clean.length && !truncated) {
            val lt = clean.indexOf('<', i)
            if (lt < 0) {
                appendText(decodeEntities(clean.substring(i)))
                break
            }
            if (lt > i) appendText(decodeEntities(clean.substring(i, lt)))
            val gt = findTagEnd(clean, lt + 1)
            if (gt < 0) {
                appendText(decodeEntities(clean.substring(lt)))
                break
            }
            val body = clean.substring(lt + 1, gt).trim()
            i = gt + 1
            if (body.isEmpty() || body.startsWith("!") || body.startsWith("?")) continue
            val closing = body.startsWith("/")
            var offset = if (closing) 1 else 0
            while (offset < body.length && body[offset].isWhitespace()) offset++
            val nameStart = offset
            while (offset < body.length && (body[offset].isLetterOrDigit() || body[offset] == ':' || body[offset] == '-')) {
                offset++
            }
            val name = body.substring(nameStart, offset).lowercase()
            if (name.isEmpty()) continue

            if (!closing && name == "br") {
                appendText("\n", literal = true)
                continue
            }
            if (name == "hr") {
                if (!closing) flushBlock()
                continue
            }
            if (!closing && name == "img") {
                val alt = attr(body, "alt")
                if (!alt.isNullOrBlank()) appendText("[Image: ${BookXml.squash(alt)}]")
                continue
            }
            if (name.length == 2 && name[0] == 'h' && name[1] in '1'..'6') {
                if (closing) {
                    flushBlock()
                } else {
                    val level = name[1] - '0'
                    startBlock(HEADING_SIZES[level - 1], heading = level)
                }
                continue
            }

            when (name) {
                "blockquote" -> {
                    if (closing) {
                        flushBlock()
                        quoteDepth = (quoteDepth - 1).coerceAtLeast(0)
                    } else {
                        quoteDepth++
                        startBlock(12f)
                    }
                }
                "li" -> {
                    if (closing) flushBlock() else startBlock(12f, bullet = "•", margin = QUOTE_MARGIN_EMU)
                }
                "pre" -> {
                    if (closing) flushBlock() else startBlock(11f, pre = true)
                }
                "dt" -> {
                    if (closing) flushBlock() else startBlock(12f)
                }
                "dd" -> {
                    if (closing) flushBlock() else startBlock(12f, margin = QUOTE_MARGIN_EMU)
                }
                "ul", "ol", "dl" -> {
                    if (closing) flushBlock()
                }
                "table" -> {
                    if (closing) {
                        flushBlock()
                        rowCells = 0
                    } else {
                        flushBlock()
                        rowCells = 0
                    }
                }
                "tr" -> {
                    if (closing) {
                        flushBlock()
                    } else {
                        startBlock(12f)
                        rowCells = 0
                    }
                }
                "td", "th" -> {
                    flushRun()
                    if (closing) {
                        if (name == "th" && boldDepth > 0) boldDepth--
                    } else {
                        if (rowCells > 0) appendText("  |  ", literal = true)
                        rowCells++
                        if (name == "th") boldDepth++
                    }
                }
                "b", "strong" -> {
                    flushRun()
                    if (closing) boldDepth = (boldDepth - 1).coerceAtLeast(0) else boldDepth++
                }
                "i", "em", "cite", "var" -> {
                    flushRun()
                    if (closing) italicDepth = (italicDepth - 1).coerceAtLeast(0) else italicDepth++
                }
                "u", "ins" -> {
                    flushRun()
                    if (closing) underlineDepth = (underlineDepth - 1).coerceAtLeast(0) else underlineDepth++
                }
                else -> if (name in BLOCK_TAGS) {
                    if (closing) flushBlock() else startBlock(12f)
                }
            }
        }
        flushBlock()
        return DocDocument(blocks, null, truncated, toc)
    }

    fun decodeEntities(text: String): String {
        if ('&' !in text) return text
        val out = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (ch != '&') {
                out.append(ch)
                i++
                continue
            }
            val semi = text.indexOf(';', i + 1)
            if (semi < 0 || semi - i > 12) {
                out.append('&')
                i++
                continue
            }
            val token = text.substring(i + 1, semi)
            val decoded = when {
                token.startsWith("#x", ignoreCase = true) ->
                    token.substring(2).toIntOrNull(16)?.let { codePoint(it) }
                token.startsWith("#") ->
                    token.substring(1).toIntOrNull()?.let { codePoint(it) }
                else -> ENTITIES[token.lowercase()]
            }
            if (decoded != null) {
                out.append(decoded)
                i = semi + 1
            } else {
                out.append('&')
                i++
            }
        }
        return out.toString()
    }

    private fun codePoint(value: Int): String? =
        if (value in 1..0x10FFFF && value !in 0xD800..0xDFFF) String(Character.toChars(value)) else null

    private fun findTagEnd(text: String, start: Int): Int {
        var quote = '\u0000'
        var i = start
        while (i < text.length) {
            val ch = text[i]
            if (quote != '\u0000') {
                if (ch == quote) quote = '\u0000'
            } else if (ch == '"' || ch == '\'') {
                quote = ch
            } else if (ch == '>') {
                return i
            }
            i++
        }
        return -1
    }

    private fun attr(tag: String, name: String): String? {
        val pattern = Regex(
            "(?is)(?:^|\\s)" + Regex.escape(name) + "\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+))"
        )
        val match = pattern.find(tag) ?: return null
        return decodeEntities(match.groupValues.drop(1).firstOrNull { it.isNotEmpty() } ?: "")
    }
}
