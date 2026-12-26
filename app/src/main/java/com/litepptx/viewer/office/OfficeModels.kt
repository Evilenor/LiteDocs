// Copyright (c) 2026 Evilenor. All rights reserved. See LICENSE.
package com.litepptx.viewer.office

import com.litepptx.viewer.pptx.Para

/** What kind of file the office viewer was asked to open. */
enum class OfficeKind {
    PPTX, PDF, OFFICE, COMIC, UNSUPPORTED;

    companion object {
        fun fromName(name: String?): OfficeKind {
            val n = name?.substringAfterLast('/')?.substringAfterLast('\\')?.lowercase() ?: return UNSUPPORTED
            return when {
                n.endsWith(".pptx") || n.endsWith(".pptm") || n.endsWith(".ppsx") ||
                    n.endsWith(".potx") -> PPTX
                n.endsWith(".pdf") -> PDF
                n.endsWith(".docx") || n.endsWith(".docm") || n.endsWith(".dotx") ||
                    n.endsWith(".xlsx") || n.endsWith(".xlsm") || n.endsWith(".xltx") ||
                    n.endsWith(".doc") ||
                    n.endsWith(".xls") || n.endsWith(".ppt") || n.endsWith(".txt") ||
                    n.endsWith(".csv") || n.endsWith(".rtf") || n.endsWith(".md") ||
                    n.endsWith(".markdown") || n.endsWith(".epub") || n.endsWith(".fb2") ||
                    n.endsWith(".fb2.zip") || n.endsWith(".odt") || n.endsWith(".ott") ||
                    n.endsWith(".fodt") || n.endsWith(".html") || n.endsWith(".htm") ||
                    n.endsWith(".xhtml") || n.endsWith(".mobi") || n.endsWith(".prc") ||
                    n.endsWith(".azw") -> OFFICE
                n.endsWith(".cbz") -> COMIC
                else -> UNSUPPORTED
            }
        }
    }
}

// ------------------------------------------------------------------ documents

sealed class DocBlock {
    class ParaBlock(val para: Para) : DocBlock()
    class TableBlock(val rows: List<List<DocCell>>, val colWidths: FloatArray = FloatArray(0)) : DocBlock()
    class ImageBlock(val zipPath: String, val wEmu: Long, val hEmu: Long) : DocBlock()
    /** Image decoded out of a single-file book (FB2 binary) into a temp file. */
    class FileImageBlock(val path: String) : DocBlock()
}

/** One table-of-contents row: a heading and the block it jumps to. */
class TocEntry(val title: String, val blockIndex: Int, val level: Int)

/** Book metadata extracted by the book parsers (EPUB/FB2/ODT), for the library. */
class BookMeta(
    val title: String = "",
    val author: String = "",
    val series: String = "",
    /** Absolute path of the extracted cover image, or "" when the book has none. */
    val coverPath: String = ""
)

class DocCell(val fill: Int?, val paras: List<Para>, val span: Int)

class DocDocument(
    val blocks: List<DocBlock>,
    val pkg: OoxmlPackage?,
    val truncated: Boolean = false,
    val toc: List<TocEntry> = emptyList(),
    val meta: BookMeta? = null
) {
    fun textContent(): String {
        val sb = StringBuilder()
        for (b in blocks) {
            when (b) {
                is DocBlock.ParaBlock -> {
                    for (r in b.para.runs) sb.append(r.text)
                    sb.append('\n')
                }
                is DocBlock.TableBlock -> for (row in b.rows) for (cell in row) for (p in cell.paras) {
                    for (r in p.runs) sb.append(r.text)
                    sb.append(' ')
                }
                is DocBlock.ImageBlock -> {}
                is DocBlock.FileImageBlock -> {}
            }
        }
        return sb.toString()
    }

    fun close() = pkg?.close()
}

// ------------------------------------------------------------------ spreadsheets

class SheetCell(val text: String, val bold: Boolean, val fill: Int?, val align: String)

class SheetRow(val index: Int, val cells: Map<Int, SheetCell>, val heightPt: Float)

class Sheet(
    val name: String,
    val colWidths: FloatArray, // in characters
    val rows: List<SheetRow>,
    val merged: List<IntArray>, // r1, c1, r2, c2 (0-based)
    val maxCol: Int,
    val truncated: Boolean = false
) {
    fun textContent(): String {
        val sb = StringBuilder()
        for (row in rows) {
            val top = row.cells.keys.maxOrNull() ?: -1
            for (c in 0..top) {
                row.cells[c]?.let { sb.append(it.text) }
                sb.append('\t')
            }
            sb.append('\n')
        }
        return sb.toString()
    }
}

class Workbook(val sheets: List<Sheet>, val pkg: OoxmlPackage?, val truncated: Boolean = false) {
    fun textContent(): String {
        val sb = StringBuilder()
        for (s in sheets) {
            sb.append(s.name).append('\n')
            sb.append(s.textContent())
        }
        return sb.toString()
    }

    fun close() = pkg?.close()
}
