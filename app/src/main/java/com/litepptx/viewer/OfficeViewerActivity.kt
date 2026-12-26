// Copyright (c) 2026 Evilenor. All rights reserved. See LICENSE.
package com.litepptx.viewer

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.AbsoluteSizeSpan
import android.text.style.ForegroundColorSpan
import android.text.style.LeadingMarginSpan
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import android.util.LruCache
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ProgressBar
import android.widget.TableLayout
import android.widget.TableRow
import android.widget.TextView
import android.widget.Toast
import com.litepptx.viewer.books.EpubParser
import com.litepptx.viewer.books.Fb2Parser
import com.litepptx.viewer.books.MobiParser
import com.litepptx.viewer.books.OdtParser
import com.litepptx.viewer.office.DocBlock
import com.litepptx.viewer.office.DocDocument
import com.litepptx.viewer.office.DocxParser
import com.litepptx.viewer.office.LegacyOffice
import com.litepptx.viewer.office.OoxmlPackage
import com.litepptx.viewer.office.Sheet
import com.litepptx.viewer.office.TextFormats
import com.litepptx.viewer.office.TextDecoding
import com.litepptx.viewer.office.TocEntry
import com.litepptx.viewer.office.Workbook
import com.litepptx.viewer.office.XlsxParser
import com.litepptx.viewer.pptx.Para
import com.litepptx.viewer.pptx.Run
import java.io.ByteArrayInputStream
import java.io.File
import java.util.concurrent.Executors
import java.util.zip.ZipFile
import kotlin.math.roundToInt

/**
 * One viewer for Word, Sheets and plain-text files: .docx, .doc, .xlsx, .xls,
 * .ppt (text only), .txt, .csv, .rtf and .md.
 *
 * DOCX/XLSX are parsed from their OOXML zip on a background thread; legacy
 * .doc/.ppt/.xls fall back to printable-text recovery (formatting is lost and
 * the screen says so); .txt/.csv/.rtf/.md are parsed in memory. Images inside
 * a .docx are decoded lazily, sampled to the screen width.
 */
class OfficeViewerActivity : Activity() {

    private lateinit var tvFileName: TextView
    private lateinit var tvCounter: TextView
    private lateinit var tvNote: TextView
    private lateinit var list: ZoomableListView
    private lateinit var progressBar: ProgressBar
    private lateinit var sheetTabs: View
    private lateinit var sheetTabBar: LinearLayout

    private val ui = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private val imgPool = Executors.newFixedThreadPool(2)
    @Volatile private var destroyed = false
    @Volatile private var gen = 0

    private val imgCache = object : LruCache<Int, Bitmap>((Runtime.getRuntime().maxMemory() / 8).toInt()) {
        override fun sizeOf(key: Int, value: Bitmap): Int = value.byteCount
    }

    private var sourceUri: Uri? = null
    private var fileName: String = ""
    private var doc: DocDocument? = null
    private var workbook: Workbook? = null
    private var curSheet = 0
    private var curPos = 0
    private var total = 0
    private var keepAwake = false
    private var night = false
    /** Reading theme: 0 day, 1 night, 2 sepia, 3 console (dark). `night` mirrors 1/3. */
    private var themeMode = 0
    private var textScale = 1f
    private var fontIndex = ReadingSettings.FONT_SYSTEM
    private var lineSpacingPercent = 100
    private var marginIndex = ReadingSettings.MARGIN_BALANCED
    private var tocEntries: List<TocEntry> = emptyList()
    private var quotePositions: Set<Int> = emptySet()
    private var ttsOn = false
    private var adapter: BaseAdapter? = null
    private var sheetScrollX = 0
    private var syncingScroll = false
    private val sheetScrollViews = ArrayList<HorizontalScrollView>()

    private val hideCounter = Runnable {
        tvCounter.animate().alpha(0f).setDuration(250).withEndAction {
            tvCounter.visibility = View.GONE
        }.start()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_office)
        UiHelper.applyInsets(findViewById(R.id.root))

        tvFileName = findViewById(R.id.tvFileName)
        tvCounter = findViewById(R.id.tvCounter)
        tvNote = findViewById(R.id.tvNote)
        list = findViewById(R.id.listOffice)
        progressBar = findViewById(R.id.progressBar)
        sheetTabs = findViewById(R.id.sheetTabs)
        sheetTabBar = findViewById(R.id.sheetTabBar)

        val prefs = getSharedPreferences("lite", MODE_PRIVATE)
        textScale = ReadingSettings.sanitizeTextPercent(
            (prefs.getFloat("office_text_scale", 1f) * 100f).roundToInt()
        ) / 100f
        fontIndex = ReadingSettings.sanitizeFont(prefs.getInt("office_font_index", ReadingSettings.FONT_SYSTEM))
        lineSpacingPercent = ReadingSettings.sanitizeLinePercent(prefs.getInt("office_line_spacing", 100))
        marginIndex = ReadingSettings.sanitizeMargin(
            prefs.getInt("office_margin", ReadingSettings.MARGIN_BALANCED)
        )

        findViewById<View>(R.id.btnBack).setOnClickListener { onBackPressed() }
        findViewById<View>(R.id.btnMore).setOnClickListener { showMenu(it) }
        tvCounter.setOnClickListener {
            if (workbook != null) {
                val sheet = workbook?.sheets?.getOrNull(curSheet) ?: return@setOnClickListener
                val rows = (sheet.rows.maxOfOrNull { it.index } ?: -1) + 1
                if (rows > 1) UiHelper.showGoToDialog(this, R.string.goto_row_title, rows, curPos) { jumpToSheetRow(it) }
            }
        }

        list.setOnScrollListener(object : AbsListView.OnScrollListener {
            override fun onScrollStateChanged(view: AbsListView, scrollState: Int) {}
            override fun onScroll(view: AbsListView, first: Int, visible: Int, totalCount: Int) {
                if (total == 0) return
                val pos = list.centeredPosition()
                curPos = pos
                showCounter(counterText())
            }
        })

        cacheDir.listFiles()?.forEach {
            if (it.name.startsWith("doc-") || it.name.startsWith("fb2-")) it.delete()
        }

        themeMode = getSharedPreferences("lite", MODE_PRIVATE).getInt("read_theme", -1)
        if (themeMode < 0) themeMode = if (UiHelper.isNightMode(this)) 1 else 0
        night = themeMode == 1 || themeMode == 3
        UiHelper.applyReaderBrightness(this)
        applyNight()

        val savedUri = savedInstanceState?.getString("uri")
        curSheet = intent.getIntExtra(EXTRA_SHEET, -1).takeIf { it >= 0 }
            ?: savedInstanceState?.getInt("sheet", 0) ?: 0
        val uri = intent?.data ?: streamUri(intent) ?: savedUri?.let { Uri.parse(it) }
        val savedPos = intent.getIntExtra(EXTRA_POS, -1).takeIf { it >= 0 }
            ?: savedInstanceState?.getInt("pos", 0)
            ?: uri?.let { RecentStore.find(this, it.toString())?.last } ?: 0
        if (uri == null) {
            Toast.makeText(this, R.string.office_error_open, Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        load(uri, savedPos)
    }

    /** ACTION_SEND hands the file over in EXTRA_STREAM instead of the data URI. */
    private fun streamUri(i: Intent?): Uri? {
        if (i?.action != Intent.ACTION_SEND) return null
        return if (Build.VERSION.SDK_INT >= 33) {
            i.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            i.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri
        }
    }

    /**
     * Reading themes: day (white page), night (black), sepia (warm paper) and
     * console (dark green-black). `night` mirrors the two dark themes.
     * Table and sheet fills are darkened on dark themes, with the text colour
     * picked from the fill.
     */
    private fun applyNight() {
        night = themeMode == 1 || themeMode == 3
        val bg = when (themeMode) {
            1 -> Color.BLACK
            2 -> 0xFFF3E9D2.toInt() // sepia paper
            3 -> 0xFF0F1712.toInt() // console
            else -> Color.WHITE
        }
        list.setBackgroundColor(bg)
        tvNote.setBackgroundColor(if (night) 0xFF2A2A2A.toInt() else 0xFFEEEEEE.toInt())
        tvNote.setTextColor(if (night) Color.WHITE else Color.BLACK)
        adapter?.notifyDataSetChanged()
    }

    /** Run colour adapted to the active reading theme. */
    private fun themedTextColor(color: Int): Int = when (themeMode) {
        1, 3 -> UiHelper.nightTextColor(color)
        2 -> if (UiHelper.luminance(color) < 140f) 0xFF4A3520.toInt() else color
        else -> color
    }

    /** Reading options: theme segments, text size, brightness and keep-screen-on. */
    private fun showReadingPanel() {
        ReaderPanel.show(
            activity = this,
            themeLabels = listOf(
                getString(R.string.theme_day),
                getString(R.string.theme_night),
                getString(R.string.theme_sepia),
                getString(R.string.theme_console)
            ),
            selectedTheme = themeMode,
            textScalePercent = (textScale * 100).roundToInt(),
            fontIndex = fontIndex,
            lineSpacingPercent = lineSpacingPercent,
            marginIndex = marginIndex,
            initialKeepAwake = keepAwake,
            onTheme = { idx ->
                themeMode = idx
                getSharedPreferences("lite", MODE_PRIVATE).edit().putInt("read_theme", themeMode).apply()
                UiHelper.setNightMode(this, themeMode == 1)
                applyNight()
            },
            onTextScalePercent = { pct -> setTextScalePercent(pct) },
            onFont = { idx -> setFontIndex(idx) },
            onLineSpacingPercent = { pct -> setLineSpacingPercent(pct) },
            onMargin = { idx -> setMarginIndex(idx) },
            onKeepAwake = { on ->
                keepAwake = on
                UiHelper.setKeepAwake(this, on)
            }
        )
    }

    private fun setTextScalePercent(pct: Int) {
        textScale = ReadingSettings.sanitizeTextPercent(pct) / 100f
        getSharedPreferences("lite", MODE_PRIVATE).edit().putFloat("office_text_scale", textScale).apply()
        refreshTextLayout()
    }

    private fun setFontIndex(index: Int) {
        fontIndex = ReadingSettings.sanitizeFont(index)
        getSharedPreferences("lite", MODE_PRIVATE).edit().putInt("office_font_index", fontIndex).apply()
        refreshTextLayout()
    }

    private fun setLineSpacingPercent(percent: Int) {
        lineSpacingPercent = ReadingSettings.sanitizeLinePercent(percent)
        getSharedPreferences("lite", MODE_PRIVATE).edit().putInt("office_line_spacing", lineSpacingPercent).apply()
        refreshTextLayout()
    }

    private fun setMarginIndex(index: Int) {
        marginIndex = ReadingSettings.sanitizeMargin(index)
        getSharedPreferences("lite", MODE_PRIVATE).edit().putInt("office_margin", marginIndex).apply()
        refreshTextLayout()
    }

    private fun refreshTextLayout() {
        (adapter as? DocAdapter)?.refresh()
        (adapter as? SheetAdapter)?.refresh()
    }

    private fun counterText(): String {
        if (total <= 0) return ""
        val pct = ((curPos + 1) * 100 / total).coerceIn(0, 100)
        return "${curPos + 1} / $total · $pct%"
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        sourceUri?.let {
            outState.putString("uri", it.toString())
            outState.putInt("pos", curPos)
            outState.putInt("sheet", curSheet)
        }
    }

    override fun onPause() {
        sourceUri?.let {
            val kind = if (workbook != null) "sheet" else "doc"
            RecentStore.setLast(this, it.toString(), curPos)
            // Touch keeps the entry fresh without losing the kind (set in load).
            if (total > 0) RecentStore.touch(this, it.toString(), fileName, total, kind)
            if (workbook == null && LibraryStore.contains(this, it.toString())) {
                LibraryStore.setStatus(this, it.toString(), LibraryStore.STATUS_READING)
            }
        }
        super.onPause()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (list.isZoomed()) list.resetZoom() else finish()
    }

    override fun onDestroy() {
        destroyed = true
        try { startService(TtsService.stopIntent(this)) } catch (_: Exception) { }
        ttsOn = false
        gen++
        ui.removeCallbacksAndMessages(null)
        imgPool.shutdownNow()
        io.shutdownNow()
        doc?.close()
        workbook?.close()
        super.onDestroy()
    }

    // ------------------------------------------------------------------ loading

    private fun load(uri: Uri, resumePos: Int) {
        sourceUri = uri
        fileName = UiHelper.displayName(this, uri) ?: getString(R.string.office_viewer_title)
        tvFileName.text = fileName
        progressBar.visibility = View.VISIBLE
        val myGen = ++gen
        val ext = fileName.substringAfterLast('.', "").lowercase()
        try {
            io.execute {
                var parsedDoc: DocDocument? = null
                var parsedWb: Workbook? = null
                var legacy = false
                var loadError: String? = null
                try {
                    val f = File(cacheDir, "doc-$myGen.$ext")
                    contentResolver.openInputStream(uri)?.use { src ->
                        f.outputStream().use { dst -> src.copyTo(dst, 64 * 1024) }
                    } ?: throw IllegalStateException("no stream")
                    when (ext) {
                        "docx", "docm", "dotx" -> {
                            val pkg = OoxmlPackage(ZipFile(f), f)
                            parsedDoc = try { DocxParser.parse(pkg) } catch (t: Throwable) {
                                pkg.close()
                                throw t
                            }
                        }
                        "xlsx", "xlsm", "xltx" -> {
                            val pkg = OoxmlPackage(ZipFile(f), f)
                            parsedWb = try { XlsxParser.parse(pkg) } catch (t: Throwable) {
                                pkg.close()
                                throw t
                            }
                        }
                        "doc", "ppt", "xls" -> {
                            val bytes = f.readBytes()
                            if (LegacyOffice.isOle(bytes)) {
                                f.delete()
                                val text = LegacyOffice.extractText(bytes)
                                parsedDoc = legacyDoc(text)
                                legacy = true
                            } else if (bytes.size >= 2 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()) {
                                // A modern file with a legacy extension: try the OOXML parser.
                                val pkg = OoxmlPackage(ZipFile(f), f)
                                parsedDoc = try { DocxParser.parse(pkg) } catch (t: Throwable) {
                                    pkg.close()
                                    throw t
                                }
                            } else {
                                f.delete()
                                throw IllegalStateException("not an Office file")
                            }
                        }
                        "csv" -> {
                            parsedWb = TextFormats.parseCsv(readText(f))
                            f.delete()
                        }
                        "txt", "rtf", "md", "markdown" -> {
                            val text = readText(f)
                            f.delete()
                            parsedDoc = when (ext) {
                                "rtf" -> TextFormats.parseRtf(text)
                                "md", "markdown" -> TextFormats.parseMd(text)
                                else -> TextFormats.parseTxt(text)
                            }
                        }
                        "html", "htm", "xhtml" -> {
                            val text = readText(f)
                            f.delete()
                            parsedDoc = TextFormats.parseHtml(text)
                        }
                        "epub" -> {
                            val pkg = OoxmlPackage(ZipFile(f), f)
                            parsedDoc = try {
                                EpubParser.parse(pkg, File(cacheDir, "cover-$myGen.img"))
                            } catch (t: Throwable) {
                                pkg.close()
                                throw t
                            }
                        }
                        "odt", "ott" -> {
                            val pkg = OoxmlPackage(ZipFile(f), f)
                            parsedDoc = try { OdtParser.parse(pkg) } catch (t: Throwable) {
                                pkg.close()
                                throw t
                            }
                        }
                        "fodt" -> {
                            val bytes = f.readBytes()
                            f.delete()
                            parsedDoc = OdtParser.parseFlat(ByteArrayInputStream(bytes))
                        }
                        "mobi", "prc", "azw" -> {
                            if (f.length() > MobiParser.MAX_INPUT_BYTES) {
                                throw IllegalArgumentException("MOBI input exceeds the 24 MiB limit")
                            }
                            val bytes = f.readBytes()
                            f.delete()
                            parsedDoc = MobiParser.parse(bytes).document
                        }
                        "fb2" -> {
                            val imgDir = File(cacheDir, "fb2-$myGen").apply { mkdirs() }
                            File(cacheDir, "fb2-$myGen").mkdirs()
                            parsedDoc = f.inputStream().use { input ->
                                Fb2Parser.parse(
                                    input, imgDir,
                                    File(cacheDir, "cover-$myGen.img")
                                )
                            }
                            f.delete()
                        }
                        "zip" -> {
                            // A .fb2.zip: find the book inside instead of unzipping by hand.
                            val imgDir = File(cacheDir, "fb2-$myGen").apply { mkdirs() }
                            var fb2Doc: DocDocument? = null
                            ZipFile(f).use { z ->
                                val e = z.entries().toList().firstOrNull {
                                    it.name.lowercase().endsWith(".fb2")
                                } ?: throw IllegalStateException("no fb2 in zip")
                                z.getInputStream(e).use { input ->
                                    fb2Doc = Fb2Parser.parse(
                                        input, imgDir,
                                        File(cacheDir, "cover-$myGen.img")
                                    )
                                }
                            }
                            f.delete()
                            parsedDoc = fb2Doc
                        }
                        else -> throw IllegalStateException("unsupported extension")
                    }
                } catch (t: Throwable) {
                    android.util.Log.w("LiteDocs", "office load failed", t)
                    parsedDoc = null
                    parsedWb = null
                    if (ext == "mobi" || ext == "prc" || ext == "azw") {
                        loadError = t.message?.takeIf { it.isNotBlank() }
                    }
                }
                val d = parsedDoc
                val w = parsedWb
                val isLegacy = legacy
                val errorText = loadError
                ui.post {
                    if (destroyed || myGen != gen) {
                        d?.close()
                        w?.close()
                        return@post
                    }
                    progressBar.visibility = View.GONE
                    when {
                        d != null -> showDoc(d, isLegacy, resumePos)
                        w != null -> showSheet(w, resumePos)
                        else -> {
                            Toast.makeText(
                                this,
                                errorText ?: getString(R.string.office_error_open),
                                Toast.LENGTH_LONG
                            ).show()
                            finish()
                        }
                    }
                }
            }
        } catch (_: Exception) {
            progressBar.visibility = View.GONE
            Toast.makeText(this, R.string.office_error_open, Toast.LENGTH_LONG).show()
            finish()
        }
    }

    private fun readText(f: File): String {
        val maxBytes = 16 * 1024 * 1024
        val length = f.length()
        val bytes = if (length <= maxBytes) {
            f.readBytes()
        } else {
            val buffer = ByteArray(maxBytes)
            var offset = 0
            f.inputStream().use { input ->
                while (offset < maxBytes) {
                    val read = input.read(buffer, offset, maxBytes - offset)
                    if (read <= 0) break
                    offset += read
                }
            }
            if (offset == maxBytes) buffer else buffer.copyOf(offset)
        }
        return TextDecoding.decode(bytes)
    }

    /** Legacy text as plain paragraphs, headed by the "formatting lost" note. */
    private fun legacyDoc(text: String): DocDocument {
        val blocks = ArrayList<DocBlock>()
        for (chunk in text.split("\n\n")) {
            val t = chunk.trim()
            if (t.isEmpty()) continue
            val rtl = TextFormats.firstStrongIsRtl(t)
            blocks.add(
                DocBlock.ParaBlock(
                    Para("l", rtl, listOf(Run(t.replace('\n', ' '), 11f, Color.BLACK, false, false, false)), null, 0f, 0f, 1f, 0f, 0f, 11f)
                )
            )
        }
        return DocDocument(blocks, null)
    }

    /** TOC from the parser's own list, else derived from heading-tagged paragraphs. */
    private fun buildToc(d: DocDocument, blocks: List<DocBlock>): List<TocEntry> {
        if (d.toc.isNotEmpty()) return d.toc
        val out = ArrayList<TocEntry>()
        for ((i, b) in blocks.withIndex()) {
            if (out.size >= 600) break
            if (b is DocBlock.ParaBlock && b.para.heading in 1..6) {
                val t = b.para.runs.joinToString("") { it.text }.trim()
                if (t.isNotEmpty()) out.add(TocEntry(t.take(80), i, b.para.heading))
            }
        }
        return out
    }

    // ------------------------------------------------------------------ showing

    private fun showDoc(d: DocDocument, legacy: Boolean, resumePos: Int) {
        doc?.close()
        workbook?.close()
        doc = d
        workbook = null
        sheetTabs.visibility = View.GONE
        var blocks = d.blocks
        if (legacy) {
            val note = DocBlock.ParaBlock(
                Para(
                    "l", false,
                    listOf(Run(getString(R.string.office_legacy_note), 11f, Color.GRAY, false, true, false)),
                    null, 0f, 0f, 1f, 0f, 6f, 11f
                )
            )
            blocks = listOf(note) + blocks
        }
        if (d.truncated) {
            tvNote.visibility = View.VISIBLE
            tvNote.text = getString(R.string.office_truncated)
        } else {
            tvNote.visibility = View.GONE
        }
        total = blocks.size
        tocEntries = buildToc(d, blocks)
        quotePositions = sourceUri?.let { u ->
            AnnotationStore.forUri(this, u.toString()).map { it.pos }.toSet()
        } ?: emptySet()
        val kindDoc = DocDocument(blocks, d.pkg, d.truncated)
        // Keep the package owned by the original document; the wrapper must not close it twice.
        doc = kindDoc
        RecentStore.touch(this, sourceUri.toString(), fileName, total, "doc")
        val a = DocAdapter(blocks)
        adapter = a
        list.resetZoom()
        list.adapter = a
        curPos = resumePos.coerceIn(0, (total - 1).coerceAtLeast(0))
        list.setSelection(curPos)
        showCounter(counterText())
    }

    private fun showSheet(w: Workbook, resumePos: Int) {
        doc?.close()
        workbook?.close()
        workbook = w
        doc = null
        if (w.sheets.isEmpty()) {
            Toast.makeText(this, R.string.office_error_open, Toast.LENGTH_LONG).show()
            finish()
            return
        }
        curSheet = curSheet.coerceIn(0, w.sheets.size - 1)
        sheetTabs.visibility = View.VISIBLE
        paintTabs()
        total = w.sheets.sumOf { it.rows.size }
        RecentStore.touch(this, sourceUri.toString(), fileName, total, "sheet")
        if (w.truncated) {
            tvNote.visibility = View.VISIBLE
            tvNote.text = getString(R.string.sheet_truncated)
        } else {
            tvNote.visibility = View.GONE
        }
        showSheetPage(resumePos)
    }

    private fun showSheetPage(resumePos: Int) {
        val sheet = workbook?.sheets?.getOrNull(curSheet) ?: return
        sheetScrollViews.clear()
        sheetScrollX = 0
        val a = SheetAdapter(sheet)
        adapter = a
        list.resetZoom()
        list.adapter = a
        total = sheet.rows.size + 1 // +1 for the A/B/C header row
        curPos = resumePos.coerceIn(0, (total - 1).coerceAtLeast(0))
        list.setSelection(curPos)
        showCounter(counterText())
        paintTabs()
    }

    private fun paintTabs() {
        val w = workbook ?: return
        sheetTabBar.removeAllViews()
        val dp = resources.displayMetrics.density
        for ((i, s) in w.sheets.withIndex()) {
            val b = Button(this).apply {
                text = s.name
                contentDescription = getString(R.string.sheet_tab, s.name)
                textSize = 13f
                setTextColor(if (i == curSheet) Color.WHITE else 0xFFB4B9C4.toInt())
                setBackgroundResource(if (i == curSheet) R.drawable.bg_seg_on else R.drawable.bg_seg_off)
                setPadding((14 * dp).toInt(), 0, (14 * dp).toInt(), 0)
                isAllCaps = false
                minWidth = 0
            }
            b.setOnClickListener {
                if (curSheet != i) {
                    curSheet = i
                    showSheetPage(0)
                }
            }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, (36 * dp).toInt()
            ).apply { marginEnd = (6 * dp).toInt() }
            sheetTabBar.addView(b, lp)
        }
    }

    private fun jumpToSheetRow(rowZero: Int) {
        val sheet = workbook?.sheets?.getOrNull(curSheet) ?: return
        val idx = sheet.rows.indexOfFirst { it.index == rowZero }
        if (idx < 0) return
        curPos = idx + 1 // +1 for the header row
        list.resetZoom()
        list.setSelection(curPos)
        showCounter(counterText())
    }

    private fun showCounter(text: String) {
        ui.removeCallbacks(hideCounter)
        tvCounter.animate().cancel()
        tvCounter.text = text
        tvCounter.alpha = 1f
        tvCounter.visibility = View.VISIBLE
        ui.postDelayed(hideCounter, 1800)
    }

    // ------------------------------------------------------------------ menu / search

    private fun showMenu(anchor: View) {
        val popup = PopupMenu(this, anchor)
        popup.menuInflater.inflate(R.menu.office_menu, popup.menu)
        val isSheet = workbook != null
        popup.menu.findItem(R.id.action_goto_row)?.isVisible = isSheet
        popup.menu.findItem(R.id.action_bookmark)?.apply {
            isVisible = doc != null || workbook != null
            isChecked = sourceUri?.let { BookmarkStore.find(this@OfficeViewerActivity, it.toString(), curPos, curSheet) } != null
        }
        popup.menu.findItem(R.id.action_night_mode)?.isChecked = themeMode == 1
        popup.menu.findItem(R.id.action_keep_awake)?.isChecked = keepAwake
        popup.menu.findItem(R.id.action_contents)?.isVisible = doc != null && tocEntries.isNotEmpty()
        popup.menu.findItem(R.id.action_read_aloud)?.apply {
            isVisible = doc != null
            title = getString(if (ttsOn) R.string.tts_stop else R.string.tts_read_aloud)
        }
        popup.menu.findItem(R.id.action_tts_rate)?.isVisible = doc != null
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.action_search -> { search(); true }
                R.id.action_text_bigger -> { changeTextScale(0.1f); true }
                R.id.action_text_smaller -> { changeTextScale(-0.1f); true }
                R.id.action_goto_row -> {
                    val sheet = workbook?.sheets?.getOrNull(curSheet)
                    val rows = ((sheet?.rows?.maxOfOrNull { it.index } ?: -1) + 1)
                    if (rows > 1) UiHelper.showGoToDialog(this, R.string.goto_row_title, rows, curPos) { jumpToSheetRow(it) }
                    true
                }
                R.id.action_bookmark -> { toggleBookmark(); true }
                R.id.action_share -> { shareOriginal(); true }
                R.id.action_open_ext -> { openExternal(); true }
                R.id.action_reset_zoom -> { list.resetZoom(); true }
                R.id.action_night_mode -> {
                    themeMode = if (themeMode == 1) 0 else 1
                    getSharedPreferences("lite", MODE_PRIVATE).edit()
                        .putInt("read_theme", themeMode).apply()
                    UiHelper.setNightMode(this, themeMode == 1)
                    applyNight()
                    true
                }
                R.id.action_theme -> { showReadingPanel(); true }
                R.id.action_contents -> { showContents(); true }
                R.id.action_read_aloud -> { toggleReadAloud(); true }
                R.id.action_tts_rate -> { cycleTtsRate(); true }
                R.id.action_quotes -> {
                    try {
                        startActivity(Intent(this, QuotesActivity::class.java))
                    } catch (_: Exception) {
                    }
                    true
                }
                R.id.action_keep_awake -> {
                    keepAwake = !keepAwake
                    UiHelper.setKeepAwake(this, keepAwake)
                    true
                }
                else -> false
            }
        }
        popup.show()
    }

    /** Adds a bookmark at the current block/row, or removes it if it is already there. */
    private fun toggleBookmark() {
        val uri = sourceUri ?: return
        val kind = if (workbook != null) "sheet" else "doc"
        if (BookmarkStore.find(this, uri.toString(), curPos, curSheet) != null) {
            BookmarkStore.remove(this, uri.toString(), curPos, curSheet)
            Toast.makeText(this, R.string.bookmark_removed, Toast.LENGTH_SHORT).show()
        } else {
            BookmarkStore.add(
                this,
                BookmarkStore.Entry(
                    uri.toString(), fileName, kind, curPos,
                    BookmarkStore.label(this, kind, curPos),
                    System.currentTimeMillis(), curSheet
                )
            )
            Toast.makeText(this, R.string.bookmark_added, Toast.LENGTH_SHORT).show()
        }
    }

    // ------------------------------------------------------------------ contents / read aloud / quotes

    private fun showContents() {
        if (tocEntries.isEmpty()) return
        val labels = tocEntries.map { e ->
            "  ".repeat((e.level - 1).coerceIn(0, 5)) + e.title
        }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(R.string.action_contents)
            .setItems(labels) { _, which ->
                val e = tocEntries[which]
                curPos = e.blockIndex.coerceIn(0, (total - 1).coerceAtLeast(0))
                list.setSelection(curPos)
                showCounter(counterText())
            }
            .show()
    }

    private fun toggleReadAloud() {
        if (ttsOn) {
            ttsOn = false
            try { startService(TtsService.stopIntent(this)) } catch (_: Exception) { }
            Toast.makeText(this, R.string.tts_stopped, Toast.LENGTH_SHORT).show()
        } else {
            startReadAloud(curPos)
        }
    }

    private fun startReadAloud(fromPos: Int) {
        val d = doc ?: return
        val texts = ArrayList<String>()
        for (i in fromPos.coerceIn(0, d.blocks.size - 1) until d.blocks.size) {
            val t = blockText(d.blocks[i]).trim()
            if (t.isNotEmpty()) texts.add(t)
            if (texts.size >= 4000) break
        }
        if (texts.isEmpty()) {
            Toast.makeText(this, R.string.tts_nothing, Toast.LENGTH_SHORT).show()
            return
        }
        try {
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                startForegroundService(TtsService.speakIntent(this, fileName, texts))
            } else {
                startService(TtsService.speakIntent(this, fileName, texts))
            }
            ttsOn = true
            Toast.makeText(this, R.string.tts_started, Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            Toast.makeText(this, R.string.tts_unavailable, Toast.LENGTH_SHORT).show()
        }
    }

    private fun cycleTtsRate() {
        val prefs = getSharedPreferences("lite", MODE_PRIVATE)
        val rates = floatArrayOf(0.75f, 1f, 1.25f, 1.5f)
        val cur = prefs.getFloat(TtsService.KEY_RATE, 1f)
        var next = rates[0]
        for (r in rates) if (r > cur + 0.01f) { next = r; break }
        prefs.edit().putFloat(TtsService.KEY_RATE, next).apply()
        Toast.makeText(this, getString(R.string.tts_rate_now, next.toString()), Toast.LENGTH_SHORT).show()
        if (ttsOn) startReadAloud(curPos)
    }

    /** Long-press on a paragraph: quote it, copy it, hear it, translate/lookup. */
    private fun showParaActions(pos: Int, paraText: String) {
        val uri = sourceUri ?: return
        val snippet = paraText.trim()
        if (snippet.isEmpty()) return
        val items = arrayOf(
            getString(R.string.quote_add),
            getString(R.string.quote_copy),
            getString(R.string.tts_speak_para),
            getString(R.string.translate_text),
            getString(R.string.dictionary_lookup)
        )
        AlertDialog.Builder(this)
            .setItems(items) { _, which ->
                when (which) {
                    0 -> quoteDialog(uri.toString(), snippet, pos)
                    1 -> copyText(snippet)
                    2 -> speakText(snippet)
                    3 -> externalText(snippet, Intent.ACTION_SEND)
                    else -> externalText(snippet, Intent.ACTION_PROCESS_TEXT)
                }
            }
            .show()
    }

    private fun quoteDialog(uri: String, text: String, pos: Int) {
        val input = EditText(this).apply { hint = getString(R.string.quote_note_hint) }
        AlertDialog.Builder(this)
            .setTitle(R.string.quote_add)
            .setMessage(text.take(300))
            .setView(input)
            .setPositiveButton(R.string.quote_save) { _, _ ->
                AnnotationStore.add(
                    this,
                    AnnotationStore.Entry(
                        uri, fileName, text, input.text.toString().trim(),
                        pos, System.currentTimeMillis(), 0
                    )
                )
                quotePositions = quotePositions + pos
                adapter?.notifyDataSetChanged()
                Toast.makeText(this, R.string.quote_saved, Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun copyText(text: String) {
        val cm = getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        cm.setPrimaryClip(android.content.ClipData.newPlainText("text", text))
        Toast.makeText(this, R.string.quote_copied, Toast.LENGTH_SHORT).show()
    }

    private fun speakText(text: String) {
        try {
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                startForegroundService(TtsService.speakIntent(this, fileName, listOf(text)))
            } else {
                startService(TtsService.speakIntent(this, fileName, listOf(text)))
            }
            ttsOn = true
        } catch (_: Exception) {
            Toast.makeText(this, R.string.tts_unavailable, Toast.LENGTH_SHORT).show()
        }
    }

    /** Hand the selection to a translator/dictionary app installed on the device. */
    private fun externalText(text: String, action: String) {
        val i = Intent(action).apply {
            type = "text/plain"
            if (action == Intent.ACTION_PROCESS_TEXT) {
                putExtra(Intent.EXTRA_PROCESS_TEXT, text)
            } else {
                putExtra(Intent.EXTRA_TEXT, text)
            }
        }
        try {
            startActivity(Intent.createChooser(i, text.take(40)))
        } catch (_: Exception) {
            Toast.makeText(this, R.string.no_handler, Toast.LENGTH_SHORT).show()
        }
    }

    private fun changeTextScale(delta: Float) {
        setTextScalePercent(((textScale + delta) * 100f).roundToInt())
    }

    private fun shareOriginal() {
        val uri = sourceUri ?: return
        val ext = fileName.substringAfterLast('.', "").lowercase()
        val mime = when (ext) {
            "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            "docm" -> "application/vnd.ms-word.document.macroEnabled.12"
            "dotx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.template"
            "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            "xlsm" -> "application/vnd.ms-excel.sheet.macroEnabled.12"
            "xltx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.template"
            "doc" -> "application/msword"
            "xls" -> "application/vnd.ms-excel"
            "ppt" -> "application/vnd.ms-powerpoint"
            "csv" -> "text/csv"
            "rtf" -> "application/rtf"
            "md", "markdown" -> "text/markdown"
            "epub" -> "application/epub+zip"
            "fb2" -> "application/fb2+xml"
            "odt" -> "application/vnd.oasis.opendocument.text"
            "ott" -> "application/vnd.oasis.opendocument.text-template"
            "fodt" -> "application/vnd.oasis.opendocument.text-flat-xml"
            "html", "htm" -> "text/html"
            "xhtml" -> "application/xhtml+xml"
            "mobi", "prc", "azw" -> "application/x-mobipocket-ebook"
            "zip" -> "application/zip"
            "cbz" -> "application/x-cbz"
            else -> "text/plain"
        }
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            startActivity(Intent.createChooser(send, getString(R.string.menu_share)))
        } catch (_: Exception) {
        }
    }

    private fun openExternal() {
        val uri = sourceUri ?: return
        val ext = fileName.substringAfterLast('.', "").lowercase()
        val mime = when (ext) {
            "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            "doc" -> "application/msword"
            "xls" -> "application/vnd.ms-excel"
            "ppt" -> "application/vnd.ms-powerpoint"
            "csv" -> "text/csv"
            "rtf" -> "application/rtf"
            "md", "markdown" -> "text/markdown"
            "epub" -> "application/epub+zip"
            "fb2" -> "application/fb2+xml"
            "odt" -> "application/vnd.oasis.opendocument.text"
            "cbz" -> "application/x-cbz"
            else -> "text/plain"
        }
        val view = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            startActivity(view)
        } catch (_: Exception) {
            Toast.makeText(this, R.string.office_error_open, Toast.LENGTH_SHORT).show()
        }
    }

    private fun search() {
        val dp = resources.displayMetrics.density
        val pad = (20 * dp).toInt()
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, (12 * dp).toInt(), pad, 0)
        }
        val input = EditText(this).apply {
            hint = getString(R.string.office_search_hint)
            inputType = InputType.TYPE_CLASS_TEXT
            setSingleLine(true)
        }
        box.addView(input)
        AlertDialog.Builder(this)
            .setTitle(R.string.menu_search)
            .setView(box)
            .setPositiveButton(R.string.goto_go) { _, _ ->
                val q = input.text.toString().trim()
                if (q.isEmpty()) return@setPositiveButton
                val hits = ArrayList<Triple<Int, Int, String>>() // sheetIdx, position, label
                doc?.let { d ->
                    for ((i, b) in d.blocks.withIndex()) {
                        val txt = blockText(b)
                        val idx = txt.indexOf(q, ignoreCase = true)
                        if (idx >= 0) {
                            hits.add(Triple(0, i, snippet(txt, idx, q)))
                        }
                    }
                }
                workbook?.let { w ->
                    for ((si, s) in w.sheets.withIndex()) {
                        for ((ri, row) in s.rows.withIndex()) {
                            for ((_, cell) in row.cells) {
                                val idx = cell.text.indexOf(q, ignoreCase = true)
                                if (idx >= 0) {
                                    hits.add(Triple(si, ri + 1, getString(R.string.sheet_rows, s.name, row.index + 1, snippet(cell.text, idx, q))))
                                    break
                                }
                            }
                        }
                    }
                }
                when {
                    hits.isEmpty() -> Toast.makeText(this, R.string.office_search_none, Toast.LENGTH_SHORT).show()
                    hits.size == 1 -> jumpToHit(hits[0])
                    else -> AlertDialog.Builder(this)
                        .setTitle(getString(R.string.menu_search) + " (${hits.size})")
                        .setItems(hits.map { it.third }.toTypedArray()) { _, which -> jumpToHit(hits[which]) }
                        .show()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun jumpToHit(hit: Triple<Int, Int, String>) {
        if (workbook != null) {
            if (curSheet != hit.first) {
                curSheet = hit.first
                showSheetPage(0)
            }
            curPos = hit.second.coerceIn(0, (total - 1).coerceAtLeast(0))
            list.resetZoom()
            list.setSelection(curPos)
            showCounter(counterText())
        } else {
            curPos = hit.second.coerceIn(0, (total - 1).coerceAtLeast(0))
            list.resetZoom()
            list.setSelection(curPos)
            showCounter(counterText())
        }
    }

    private fun snippet(txt: String, idx: Int, q: String): String {
        val from = (idx - 18).coerceAtLeast(0)
        val to = (idx + q.length + 38).coerceAtMost(txt.length)
        return (if (from > 0) "…" else "") + txt.substring(from, to) + (if (to < txt.length) "…" else "")
    }

    private fun blockText(b: DocBlock): String {
        val sb = StringBuilder()
        when (b) {
            is DocBlock.ParaBlock -> for (r in b.para.runs) sb.append(r.text)
            is DocBlock.TableBlock -> for (row in b.rows) for (cell in row) for (p in cell.paras) for (r in p.runs) sb.append(r.text).append(' ')
            is DocBlock.ImageBlock -> {}
            is DocBlock.FileImageBlock -> {}
        }
        return sb.toString()
    }

    // ------------------------------------------------------------------ formatting helpers

    private fun emuToPx(emu: Float): Int {
        val dpi = resources.displayMetrics.densityDpi
        return (emu / 914400f * dpi).toInt()
    }

    private fun ptToPx(pt: Float): Int {
        val dpi = resources.displayMetrics.densityDpi
        return (pt / 72f * dpi).toInt()
    }

    private fun paraTextView(p: Para, reuse: TextView? = null): TextView {
        val tv = reuse ?: TextView(this)
        tv.minHeight = 0
        tv.typeface = Typeface.create(ReadingSettings.fontFamily(fontIndex), Typeface.NORMAL)
        tv.textDirection = if (p.rtl) View.TEXT_DIRECTION_RTL else View.TEXT_DIRECTION_LTR
        val sb = SpannableStringBuilder()
        val bulletWidth = if (p.bullet != null) (14 * resources.displayMetrics.density * textScale).toInt() else 0
        val firstMargin = emuToPx(p.marL + p.indent)
        val restMargin = emuToPx(p.marL) + bulletWidth
        if (p.bullet != null) sb.append(p.bullet).append("  ")
        for (run in p.runs) {
            val start = sb.length
            sb.append(run.text)
            val end = sb.length
            if (end <= start) continue
            val size = (run.sizePt * textScale).toInt().coerceAtLeast(6)
            sb.setSpan(AbsoluteSizeSpan(size, true), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            val runColor = themedTextColor(run.color)
            sb.setSpan(ForegroundColorSpan(runColor), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (run.bold) sb.setSpan(StyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (run.italic) sb.setSpan(StyleSpan(Typeface.ITALIC), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (run.underline) sb.setSpan(UnderlineSpan(), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        tv.text = sb
        if (p.runs.isEmpty()) {
            tv.minHeight = ptToPx(p.emptySizePt * textScale)
        }
        if (firstMargin != 0 || restMargin != 0) {
            val span = LeadingMarginSpan.Standard(firstMargin, restMargin)
            sb.setSpan(span, 0, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            tv.text = sb
        }
        tv.setLineSpacing(
            0f,
            p.lnSpcPct.coerceIn(0.5f, 3f) * ReadingSettings.lineSpacingFactor(lineSpacingPercent)
        )
        val pad = (10 * resources.displayMetrics.density).toInt()
        val edgePad = pad + (ReadingSettings.extraMarginDp(marginIndex) * resources.displayMetrics.density).toInt()
        tv.setPadding(edgePad, ptToPx(p.spcBefPt) + 2, edgePad, ptToPx(p.spcAftPt) + 2)
        tv.gravity = when (p.align) {
            "ctr" -> Gravity.CENTER
            "r" -> if (p.rtl) Gravity.START else Gravity.END
            else -> if (p.rtl) Gravity.END else Gravity.START
        }
        return tv
    }

    // ------------------------------------------------------------------ doc adapter

    private inner class DocAdapter(private val blocks: List<DocBlock>) : BaseAdapter() {
        private val screenW = resources.displayMetrics.widthPixels

        fun refresh() = notifyDataSetChanged()

        override fun getCount(): Int = blocks.size
        override fun getItem(position: Int): Any = blocks[position]
        override fun getItemId(position: Int): Long = position.toLong()
        override fun getViewTypeCount(): Int = 4
        override fun getItemViewType(position: Int): Int = when (blocks[position]) {
            is DocBlock.ParaBlock -> 0
            is DocBlock.TableBlock -> 1
            is DocBlock.ImageBlock -> 2
            is DocBlock.FileImageBlock -> 3
        }

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            return when (val b = blocks[position]) {
                is DocBlock.ParaBlock -> {
                    val tv = paraTextView(b.para, convertView as? TextView)
                    tv.setBackgroundColor(
                        if (position in quotePositions) 0x403A3324.toInt() else Color.TRANSPARENT
                    )
                    tv.setOnLongClickListener {
                        showParaActions(position, blockText(b))
                        true
                    }
                    tv
                }
                is DocBlock.TableBlock -> tableView(b)
                is DocBlock.ImageBlock -> imageView(position, b, convertView as? ImageView)
                is DocBlock.FileImageBlock -> fileImageView(position, b, convertView as? ImageView)
            }
        }

        private fun tableView(b: DocBlock.TableBlock): TableLayout {
            val table = TableLayout(this@OfficeViewerActivity)
            table.isStretchAllColumns = true
            val dp = resources.displayMetrics.density
            val pad = (8 * dp).toInt()
            val weights = if (b.colWidths.isNotEmpty()) b.colWidths else FloatArray(1) { 1f }
            for (row in b.rows) {
                val tr = TableRow(this@OfficeViewerActivity)
                var col = 0
                for (cell in row) {
                    if (col >= 20) break
                    val tv = TextView(this@OfficeViewerActivity)
                    val sb = StringBuilder()
                    var sizePt = 11f
                    for ((pi, p) in cell.paras.withIndex()) {
                        if (pi > 0) sb.append('\n')
                        for (r in p.runs) {
                            sb.append(r.text)
                            sizePt = r.sizePt
                        }
                    }
                    tv.text = sb.toString()
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, (sizePt * textScale).coerceIn(6f, 32f))
                    tv.setPadding(pad, pad / 2, pad, pad / 2)
                    val fill = cell.fill?.let { if (night) UiHelper.nightFillColor(it) else it }
                    if (fill != null) {
                        tv.setBackgroundColor(fill)
                        tv.setTextColor(if (UiHelper.luminance(fill) > 140f) Color.BLACK else Color.WHITE)
                    } else {
                        tv.setTextColor(if (night) Color.WHITE else Color.BLACK)
                    }
                    val w = weights.getOrElse(col) { 1f }.coerceAtLeast(1f)
                    val lp = TableRow.LayoutParams(0, TableRow.LayoutParams.WRAP_CONTENT, w)
                    lp.span = cell.span.coerceIn(1, 20 - col)
                    tr.addView(tv, lp)
                    col += lp.span
                }
                table.addView(tr)
            }
            return table
        }

        private fun imageView(position: Int, b: DocBlock.ImageBlock, reuse: ImageView?): ImageView {
            val iv = reuse ?: ImageView(this@OfficeViewerActivity)
            iv.adjustViewBounds = true
            iv.scaleType = ImageView.ScaleType.FIT_CENTER
            iv.tag = position
            val cached = imgCache.get(position)
            if (cached != null) {
                iv.setImageBitmap(cached)
            } else {
                iv.setImageDrawable(null)
                requestImage(position, b)
            }
            return iv
        }

        private fun requestImage(position: Int, b: DocBlock.ImageBlock) {
            try {
                imgPool.execute {
                    var bmp: Bitmap? = null
                    try {
                        val bytes = doc?.pkg?.entry(b.zipPath)?.use { it.readBytes() } ?: return@execute
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                        if (bounds.outWidth <= 0) return@execute
                        var sample = 1
                        while (bounds.outWidth / (sample * 2) >= screenW && sample < 16) sample *= 2
                        val o = BitmapFactory.Options().apply { inSampleSize = sample }
                        bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
                    } catch (t: Throwable) {
                        android.util.Log.w("LiteDocs", "office image failed", t)
                    }
                    val result = bmp
                    ui.post {
                        if (destroyed) return@post
                        if (result != null) {
                            imgCache.put(position, result)
                            for (i in 0 until list.childCount) {
                                val iv = list.getChildAt(i) as? ImageView ?: continue
                                if (iv.tag == position) {
                                    iv.setImageBitmap(result)
                                    break
                                }
                            }
                        }
                    }
                }
            } catch (_: Throwable) {
            }
        }
    }

    private fun fileImageView(position: Int, b: DocBlock.FileImageBlock, reuse: ImageView?): ImageView {
        val iv = reuse ?: ImageView(this@OfficeViewerActivity)
        iv.adjustViewBounds = true
        iv.scaleType = ImageView.ScaleType.FIT_CENTER
        iv.tag = position
        val cached = imgCache.get(position)
        if (cached != null) {
            iv.setImageBitmap(cached)
        } else {
            iv.setImageDrawable(null)
            requestFileImage(position, b.path)
        }
        return iv
    }

    private fun requestFileImage(position: Int, path: String) {
        try {
            imgPool.execute {
                var bmp: Bitmap? = null
                try {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(path, bounds)
                    if (bounds.outWidth <= 0) return@execute
                    val screenW = resources.displayMetrics.widthPixels
                    var sample = 1
                    while (bounds.outWidth / (sample * 2) >= screenW && sample < 16) sample *= 2
                    bmp = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
                } catch (_: Throwable) {
                }
                val result = bmp
                ui.post {
                    if (destroyed || result == null) return@post
                    imgCache.put(position, result)
                    for (i in 0 until list.childCount) {
                        val iv = list.getChildAt(i) as? ImageView ?: continue
                        if (iv.tag == position) iv.setImageBitmap(result)
                    }
                }
            }
        } catch (_: Exception) {
        }
    }

    // ------------------------------------------------------------------ sheet adapter

    private inner class SheetAdapter(private val sheet: Sheet) : BaseAdapter() {

        fun refresh() = notifyDataSetChanged()

        /** Position 0 is the A/B/C header; data rows follow. */
        override fun getCount(): Int = sheet.rows.size + 1
        override fun getItem(position: Int): Any = position
        override fun getItemId(position: Int): Long = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val dp = resources.displayMetrics.density
            val scroll = convertView as? HorizontalScrollView ?: HorizontalScrollView(this@OfficeViewerActivity).apply {
                isFillViewport = false
                isHorizontalScrollBarEnabled = false
                viewTreeObserver.addOnScrollChangedListener(object : ViewTreeObserver.OnScrollChangedListener {
                    override fun onScrollChanged() {
                        if (syncingScroll) return
                        syncingScroll = true
                        sheetScrollX = scrollX
                        for (other in sheetScrollViews) if (other !== this@apply) other.scrollTo(sheetScrollX, 0)
                        syncingScroll = false
                    }
                })
            }
            if (!sheetScrollViews.contains(scroll)) sheetScrollViews.add(scroll)
            // Recycle the row container and its cells: a 30-column sheet rebuilt every visible
            // cell on every scroll frame, which is what made wide sheets stutter.
            val row: LinearLayout
            val cellPool: MutableList<TextView>
            val existing = scroll.getChildAt(0) as? LinearLayout
            if (existing != null) {
                row = existing
                cellPool = ArrayList(existing.childCount)
                for (i in 0 until existing.childCount) (existing.getChildAt(i) as? TextView)?.let { cellPool.add(it) }
                row.removeAllViews()
            } else {
                scroll.removeAllViews()
                row = LinearLayout(this@OfficeViewerActivity).apply { orientation = LinearLayout.HORIZONTAL }
                scroll.addView(row)
                cellPool = ArrayList(0)
            }
            var pooled = 0
            // A freshly created row has no measured width yet, so scrollTo() would clamp to 0
            // and the row would appear at column A while every other row stays panned.
            syncHorizontalScroll(scroll)
            if (position == 0) {
                for (c in 0 until sheet.maxCol) {
                    row.addView(headerCell(colName(c), sheet.colWidths.getOrElse(c) { 8.43f }, dp, cellPool.getOrNull(pooled++)))
                }
            } else {
                val dataRow = sheet.rows[position - 1]
                val mergedForRow = sheet.merged.filter { it[0] <= dataRow.index && dataRow.index <= it[2] }
                var c = 0
                while (c < sheet.maxCol) {
                    val range = mergedForRow.firstOrNull { it[1] <= c && c <= it[3] }
                    if (range != null && (range[0] != dataRow.index || range[1] != c)) {
                        c++ // merged slave cell: hidden
                        continue
                    }
                    val cell = dataRow.cells[c]
                    val widthChars = if (range != null) {
                        var sum = 0f
                        for (cc in range[1]..range[3]) sum += sheet.colWidths.getOrElse(cc) { 8.43f }
                        sum
                    } else {
                        sheet.colWidths.getOrElse(c) { 8.43f }
                    }
                    row.addView(dataCell(cell, widthChars, dp, cellPool.getOrNull(pooled++)))
                    c += if (range != null) (range[3] - range[1] + 1) else 1
                }
            }
            return scroll
        }

        /**
         * Applies the sheet-wide horizontal offset to a row. Rows are created before they are
         * measured, so the first scrollTo() clamps to 0; repeating it after layout keeps every
         * row on the same column.
         */
        private fun syncHorizontalScroll(scroll: HorizontalScrollView) {
            if (sheetScrollX == 0) return
            scroll.scrollTo(sheetScrollX, 0)
            scroll.post {
                if (scroll.scrollX != sheetScrollX) scroll.scrollTo(sheetScrollX, 0)
            }
        }

        private fun colName(c: Int): String {
            var n = c
            val sb = StringBuilder()
            do {
                sb.insert(0, ('A' + n % 26))
                n = n / 26 - 1
            } while (n >= 0)
            return sb.toString()
        }

        /** Default cell text size, captured once so recycled cells can be reset to it. */
        private val baseTextSizeSp: Float by lazy {
            TextView(this@OfficeViewerActivity).textSize / resources.displayMetrics.scaledDensity
        }

        private fun cellWidthPx(chars: Float, dp: Float): Int {
            return (chars * 7f * dp).toInt().coerceIn((48 * dp).toInt(), (320 * dp).toInt())
        }

        private fun headerCell(text: String, widthChars: Float, dp: Float, reuse: TextView? = null): TextView {
            return (reuse ?: TextView(this@OfficeViewerActivity)).apply {
                this.text = text
                setTextSize(TypedValue.COMPLEX_UNIT_SP, baseTextSizeSp)
                gravity = Gravity.CENTER
                typeface = Typeface.create(ReadingSettings.fontFamily(fontIndex), Typeface.BOLD)
                if (night) {
                    setTextColor(Color.WHITE)
                    setBackgroundColor(0xFF2A2A2A.toInt())
                } else {
                    setTextColor(Color.BLACK)
                    setBackgroundColor(0xFFEEEEEE.toInt())
                }
                val w = cellWidthPx(widthChars, dp)
                layoutParams = LinearLayout.LayoutParams(w, (40 * dp).toInt())
                setPadding((6 * dp).toInt(), 0, (6 * dp).toInt(), 0)
            }
        }

        private fun dataCell(
            cell: com.litepptx.viewer.office.SheetCell?,
            widthChars: Float,
            dp: Float,
            reuse: TextView? = null
        ): TextView {
            return (reuse ?: TextView(this@OfficeViewerActivity)).apply {
                text = cell?.text ?: ""
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f * textScale)
                gravity = Gravity.CENTER_VERTICAL or when (cell?.align) {
                    "ctr" -> Gravity.CENTER_HORIZONTAL
                    "r" -> Gravity.END
                    else -> Gravity.START
                }
                setPadding((6 * dp).toInt(), (4 * dp).toInt(), (6 * dp).toInt(), (4 * dp).toInt())
                minHeight = (40 * dp).toInt()
                typeface = Typeface.create(
                    ReadingSettings.fontFamily(fontIndex),
                    if (cell?.bold == true) Typeface.BOLD else Typeface.NORMAL
                )
                val fill = cell?.fill?.let { if (night) UiHelper.nightFillColor(it) else it }
                if (fill != null) {
                    setBackgroundColor(fill)
                    setTextColor(if (UiHelper.luminance(fill) > 140f) Color.BLACK else Color.WHITE)
                } else {
                    setBackgroundColor(Color.TRANSPARENT)
                    setTextColor(if (night) Color.WHITE else Color.BLACK)
                }
                layoutParams = LinearLayout.LayoutParams(cellWidthPx(widthChars, dp), LinearLayout.LayoutParams.WRAP_CONTENT)
            }
        }
    }

    companion object {
        /** 0-based block/row to open at (bookmarks, search hits). */
        const val EXTRA_POS = "pos"
        /** 0-based sheet to open (bookmarks, search hits). */
        const val EXTRA_SHEET = "sheet"
    }
}
