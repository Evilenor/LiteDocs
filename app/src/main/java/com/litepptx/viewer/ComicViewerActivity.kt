// Copyright (c) 2026 Evilenor. All rights reserved. See LICENSE.
package com.litepptx.viewer

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.view.View
import android.view.ViewGroup
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.ImageView
import android.widget.PopupMenu
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import com.litepptx.viewer.books.BookXml
import java.io.File
import java.util.concurrent.Executors
import java.util.zip.ZipFile

/**
 * Comic/manga reader for CBZ archives. Paged mode supports LTR/RTL reading,
 * cover-aware double-page spreads, three fit modes, pinch/double-tap zoom and
 * panning; Webtoon mode keeps the continuous vertical list. Both modes share
 * one bounded bitmap cache, the same decode queue and reading position.
 */
class ComicViewerActivity : Activity(), ComicPagerView.PageSource {

    private lateinit var topBar: View
    private lateinit var tvFileName: TextView
    private lateinit var tvCounter: TextView
    private lateinit var list: ZoomableListView
    private lateinit var pager: ComicPagerView
    private lateinit var progressBar: ProgressBar
    private lateinit var dimOverlay: View

    private val ui = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private val pool = Executors.newFixedThreadPool(2)
    @Volatile private var destroyed = false

    private val bmpCache = object : LruCache<Int, Bitmap>(
        minOf(32L * 1024 * 1024, Runtime.getRuntime().maxMemory() / 8)
            .coerceAtLeast(8L * 1024 * 1024)
            .toInt()
    ) {
        override fun sizeOf(key: Int, value: Bitmap): Int = value.byteCount
    }

    private var sourceUri: Uri? = null
    private var fileName: String = ""
    private var zip: ZipFile? = null
    private var tempFile: File? = null
    private var entries: List<String> = emptyList()
    private var curPos = 0
    private var total = 0

    private var mode = ComicLayout.MODE_PAGED
    private var direction = ComicLayout.DIRECTION_LTR
    private var doublePage = false
    private var fitMode = ComicLayout.FIT_PAGE
    private var keepAwake = false
    private var overlayTheme = 0

    private val hideCounter = Runnable {
        tvCounter.animate().alpha(0f).setDuration(250).withEndAction {
            tvCounter.visibility = View.GONE
        }.start()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_comic)
        UiHelper.applyInsets(findViewById(R.id.root))

        topBar = findViewById(R.id.topBar)
        tvFileName = findViewById(R.id.tvFileName)
        tvCounter = findViewById(R.id.tvCounter)
        list = findViewById(R.id.listPages)
        pager = findViewById(R.id.pager)
        progressBar = findViewById(R.id.progressBar)
        dimOverlay = findViewById(R.id.dimOverlay)

        val prefs = getSharedPreferences("lite", MODE_PRIVATE)
        mode = ComicLayout.sanitizeMode(prefs.getInt("comic_mode", ComicLayout.MODE_PAGED))
        direction = ComicLayout.sanitizeDirection(
            prefs.getInt("comic_direction", ComicLayout.DIRECTION_LTR)
        )
        doublePage = prefs.getBoolean("comic_spread", false)
        fitMode = ComicLayout.sanitizeFit(prefs.getInt("comic_fit", ComicLayout.FIT_PAGE))
        overlayTheme = UiHelper.overlayTheme(this)
        UiHelper.applyReaderBrightness(this)
        UiHelper.applyOverlayTheme(dimOverlay, overlayTheme)

        pager.pageSource = this
        pager.listener = object : ComicPagerView.Listener {
            override fun onPageChanged(startPage: Int) {
                curPos = startPage
                updateCounter()
                updatePagerDescription()
                persistPosition()
                prefetchNext(startPage)
            }

            override fun onCenterTap() {
                toggleChrome()
            }
        }
        list.setOnItemClickListener { _, _, _, _ ->
            if (mode == ComicLayout.MODE_WEBTOON) toggleChrome()
        }

        findViewById<View>(R.id.btnBack).setOnClickListener { onBackPressed() }
        findViewById<View>(R.id.btnMore).setOnClickListener { showMenu(it) }
        tvCounter.setOnClickListener {
            if (total > 1) {
                UiHelper.showGoToDialog(this, R.string.goto_page_title, total, curPos) { target ->
                    selectPage(target)
                }
            }
        }

        list.setOnScrollListener(object : AbsListView.OnScrollListener {
            override fun onScrollStateChanged(view: AbsListView, scrollState: Int) {
                if (scrollState == AbsListView.OnScrollListener.SCROLL_STATE_IDLE && total > 0) {
                    persistPosition()
                }
            }

            override fun onScroll(view: AbsListView, first: Int, visible: Int, totalCount: Int) {
                if (total == 0) return
                val c0 = view.getChildAt(0) ?: return
                var pos = first
                if (c0.bottom < c0.height / 2) pos++
                curPos = pos.coerceIn(0, total - 1)
                updateCounter()
            }
        })

        val uri = intent?.data ?: savedInstanceState?.getString("uri")?.let { Uri.parse(it) }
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

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        sourceUri?.let {
            outState.putString("uri", it.toString())
            outState.putInt("pos", curPos)
        }
    }

    override fun onPause() {
        if (total > 0) {
            persistPosition()
            sourceUri?.let { RecentStore.touch(this, it.toString(), fileName, total, "comic") }
        }
        super.onPause()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        val zoomed = if (mode == ComicLayout.MODE_PAGED) pager.isZoomed() else list.isZoomed()
        if (zoomed) {
            if (mode == ComicLayout.MODE_PAGED) pager.resetZoom() else list.resetZoom()
        } else {
            finish()
        }
    }

    override fun onDestroy() {
        destroyed = true
        pager.clearContent()
        pager.pageSource = null
        pager.listener = null
        ui.removeCallbacksAndMessages(null)
        pool.shutdownNow()
        io.shutdownNow()
        try { zip?.close() } catch (_: Throwable) { }
        try { tempFile?.delete() } catch (_: Throwable) { }
        super.onDestroy()
    }

    private fun load(uri: Uri, resumePos: Int) {
        sourceUri = uri
        fileName = UiHelper.displayName(this, uri) ?: getString(R.string.comic_title)
        tvFileName.text = fileName
        progressBar.visibility = View.VISIBLE
        io.execute {
            var z: ZipFile? = null
            var tmp: File? = null
            var pages: List<String> = emptyList()
            try {
                tmp = File(cacheDir, "comic-${System.nanoTime()}.cbz")
                contentResolver.openInputStream(uri)?.use { src ->
                    tmp.outputStream().use { dst -> src.copyTo(dst, 64 * 1024) }
                } ?: throw IllegalStateException("no stream")
                z = ZipFile(tmp)
                pages = z.entries().toList()
                    .map { it.name }
                    .filter { n ->
                        !n.endsWith("/") && !n.startsWith("__MACOSX") &&
                            n.substringAfterLast('.', "").lowercase() in IMAGE_EXTS
                    }
                    .sortedWith { a, b -> BookXml.naturalCompare(a, b) }
                if (pages.isEmpty()) throw IllegalStateException("no pages")
            } catch (t: Throwable) {
                try { z?.close() } catch (_: Throwable) { }
                try { tmp?.delete() } catch (_: Throwable) { }
                z = null
                tmp = null
                pages = emptyList()
            }
            val zz = z
            val tt = tmp
            val pg = pages
            ui.post {
                if (destroyed) {
                    try { zz?.close() } catch (_: Throwable) { }
                    try { tt?.delete() } catch (_: Throwable) { }
                    return@post
                }
                progressBar.visibility = View.GONE
                if (zz == null || pg.isEmpty()) {
                    Toast.makeText(this, R.string.office_error_open, Toast.LENGTH_LONG).show()
                    finish()
                    return@post
                }
                zip = zz
                tempFile = tt
                entries = pg
                total = pg.size
                curPos = resumePos.coerceIn(0, total - 1)
                RecentStore.touch(this, uri.toString(), fileName, total, "comic")
                list.adapter = PageAdapter()
                applyReaderMode()
                showCounter(counterText())
            }
        }
    }

    // ------------------------------------------------------------------ reader mode

    private fun applyReaderMode() {
        if (total <= 0) return
        if (pager.visibility == View.VISIBLE) curPos = pager.currentStart.coerceIn(0, total - 1)
        curPos = curPos.coerceIn(0, total - 1)
        if (mode == ComicLayout.MODE_PAGED) {
            list.visibility = View.GONE
            pager.visibility = View.VISIBLE
            pager.setContent(total, curPos, direction == ComicLayout.DIRECTION_RTL, doublePage, fitMode)
            curPos = pager.currentStart
        } else {
            pager.clearContent()
            pager.visibility = View.GONE
            list.visibility = View.VISIBLE
            val adapterMissing = list.adapter == null
            if (adapterMissing) list.adapter = PageAdapter()
            list.resetZoom()
            list.setSelection(curPos)
            if (adapterMissing) {
                list.post { if (!destroyed && mode == ComicLayout.MODE_WEBTOON && total > 0) list.setSelection(curPos) }
            }
        }
        updateCounter()
        updatePagerDescription()
        persistPosition()
        prefetchNext(curPos)
    }

    private fun selectPage(target: Int) {
        if (total <= 0) return
        curPos = target.coerceIn(0, total - 1)
        if (mode == ComicLayout.MODE_PAGED) {
            curPos = ComicLayout.groupFor(curPos, total, doublePage).firstOrNull() ?: curPos
            pager.goToPage(curPos)
            curPos = pager.currentStart
        } else {
            list.resetZoom()
            list.setSelection(curPos)
        }
        updateCounter()
        updatePagerDescription()
        persistPosition()
    }

    private fun counterText(): String {
        if (total <= 0) return ""
        if (mode == ComicLayout.MODE_PAGED) {
            val group = ComicLayout.groupFor(curPos, total, doublePage)
            if (group.size > 1) return "${group.first() + 1}–${group.last() + 1} / $total"
        }
        return "${curPos + 1} / $total"
    }

    private fun updateCounter() {
        if (topBar.visibility == View.VISIBLE) showCounter(counterText())
    }

    private fun updatePagerDescription() {
        if (mode != ComicLayout.MODE_PAGED || total <= 0) {
            pager.contentDescription = null
            return
        }
        val group = ComicLayout.groupFor(curPos, total, doublePage)
        pager.contentDescription = if (group.size > 1) {
            getString(R.string.comic_spread_description, group.first() + 1, group.last() + 1, total)
        } else {
            getString(R.string.comic_page_description, curPos + 1, total)
        }
    }

    private fun persistPosition() {
        sourceUri?.let {
            if (total > 0) RecentStore.setLast(this, it.toString(), curPos)
        }
    }

    private fun toggleChrome() {
        val show = topBar.visibility != View.VISIBLE
        topBar.visibility = if (show) View.VISIBLE else View.GONE
        if (show) {
            updateCounter()
        } else {
            ui.removeCallbacks(hideCounter)
            tvCounter.animate().cancel()
            tvCounter.visibility = View.GONE
        }
    }

    private fun prefetchNext(startPage: Int) {
        if (total <= 0) return
        val next = ComicLayout.nextPageStart(startPage, total, mode == ComicLayout.MODE_PAGED && doublePage)
        if (next < 0) return
        for (page in ComicLayout.groupFor(next, total, doublePage)) {
            if (bmpCache.get(page) == null) requestPage(page) {}
        }
    }

    // ------------------------------------------------------------------ menu / settings

    private fun showMenu(anchor: View) {
        val popup = PopupMenu(this, anchor)
        popup.menuInflater.inflate(R.menu.comic_menu, popup.menu)
        popup.menu.findItem(R.id.action_goto)?.isVisible = total > 1
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.action_goto -> {
                    if (total > 1) {
                        UiHelper.showGoToDialog(this, R.string.goto_page_title, total, curPos) { target ->
                            selectPage(target)
                        }
                    }
                    true
                }
                R.id.action_comic_layout -> {
                    showComicPanel()
                    true
                }
                R.id.action_reading -> {
                    showReadingPanel()
                    true
                }
                R.id.action_reset_zoom -> {
                    if (mode == ComicLayout.MODE_PAGED) pager.resetZoom() else list.resetZoom()
                    true
                }
                else -> false
            }
        }
        popup.show()
    }

    private fun showComicPanel() {
        ComicPanel.show(
            activity = this,
            selectedMode = mode,
            selectedDirection = direction,
            selectedDoublePage = doublePage,
            selectedFit = fitMode,
            onMode = { value ->
                mode = ComicLayout.sanitizeMode(value)
                prefs().edit().putInt("comic_mode", mode).apply()
                applyReaderMode()
            },
            onDirection = { value ->
                direction = ComicLayout.sanitizeDirection(value)
                prefs().edit().putInt("comic_direction", direction).apply()
                applyReaderMode()
            },
            onDoublePage = { value ->
                doublePage = value
                prefs().edit().putBoolean("comic_spread", doublePage).apply()
                applyReaderMode()
            },
            onFit = { value ->
                fitMode = ComicLayout.sanitizeFit(value)
                prefs().edit().putInt("comic_fit", fitMode).apply()
                applyReaderMode()
            }
        )
    }

    private fun showReadingPanel() {
        ReaderPanel.show(
            activity = this,
            themeLabels = listOf(
                getString(R.string.theme_day),
                getString(R.string.theme_sepia),
                getString(R.string.theme_night)
            ),
            selectedTheme = overlayTheme,
            initialKeepAwake = keepAwake,
            onTheme = { applyOverlayTheme(it) },
            onKeepAwake = { on ->
                keepAwake = on
                UiHelper.setKeepAwake(this, on)
            }
        )
    }

    private fun applyOverlayTheme(index: Int) {
        overlayTheme = index.coerceIn(0, 2)
        UiHelper.setOverlayTheme(this, overlayTheme)
        UiHelper.applyOverlayTheme(dimOverlay, overlayTheme)
    }

    private fun prefs() = getSharedPreferences("lite", MODE_PRIVATE)

    private fun showCounter(text: String) {
        ui.removeCallbacks(hideCounter)
        tvCounter.animate().cancel()
        tvCounter.text = text
        tvCounter.alpha = 1f
        tvCounter.visibility = View.VISIBLE
        ui.postDelayed(hideCounter, 1800)
    }

    // ------------------------------------------------------------------ decoding

    override fun cachedPage(index: Int): Bitmap? = bmpCache.get(index)

    override fun requestPage(index: Int, onReady: (Bitmap?) -> Unit) {
        val z = zip
        val name = entries.getOrNull(index)
        if (z == null || name == null) {
            onReady(null)
            return
        }
        try {
            pool.execute {
                var bmp: Bitmap? = null
                try {
                    val bytes = synchronized(z) {
                        z.getInputStream(z.getEntry(name))?.use { it.readBytes() }
                    }
                    if (bytes != null && bytes.isNotEmpty()) {
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                        if (bounds.outWidth > 0) {
                            val targetW = resources.displayMetrics.widthPixels.coerceAtLeast(720)
                            var sample = 1
                            // Sample to at least the current screen width, bounded for low-RAM phones.
                            while (bounds.outWidth / (sample * 2) >= targetW && sample < 8) sample *= 2
                            bmp = BitmapFactory.decodeByteArray(
                                bytes, 0, bytes.size,
                                BitmapFactory.Options().apply { inSampleSize = sample }
                            )
                        }
                    }
                } catch (_: Throwable) {
                }
                val result = bmp
                ui.post {
                    if (destroyed) return@post
                    if (result != null) bmpCache.put(index, result)
                    onReady(result)
                }
            }
        } catch (_: Exception) {
            onReady(null)
        }
    }

    private inner class PageAdapter : BaseAdapter() {
        override fun getCount(): Int = entries.size
        override fun getItem(position: Int): Any = position
        override fun getItemId(position: Int): Long = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val iv = convertView as? ImageView ?: ImageView(this@ComicViewerActivity).apply {
                adjustViewBounds = true
                scaleType = ImageView.ScaleType.FIT_CENTER
                setBackgroundColor(Color.BLACK)
            }
            iv.tag = position
            iv.layoutParams = AbsListView.LayoutParams(
                AbsListView.LayoutParams.MATCH_PARENT, AbsListView.LayoutParams.WRAP_CONTENT
            )
            val cached = bmpCache.get(position)
            if (cached != null) {
                iv.setImageBitmap(cached)
            } else {
                iv.setImageDrawable(null)
                requestPage(position) { bitmap ->
                    if (!destroyed && bitmap != null) applyDecoded(position, bitmap)
                }
            }
            return iv
        }

        private fun applyDecoded(position: Int, bitmap: Bitmap) {
            for (i in 0 until list.childCount) {
                val iv = list.getChildAt(i) as? ImageView ?: continue
                if (iv.tag == position) iv.setImageBitmap(bitmap)
            }
        }
    }

    companion object {
        const val EXTRA_POS = "pos"
        private val IMAGE_EXTS = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")
    }
}
