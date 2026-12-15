// Copyright (c) 2026 Evilenor. All rights reserved. See LICENSE.
package com.litepptx.viewer

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import com.litepptx.viewer.books.BookXml
import java.io.File
import java.util.concurrent.Executors
import java.util.zip.ZipFile

/**
 * Comic viewer for .cbz (a zip of page images): pages decode lazily, sampled
 * to a quality width, and render through the same [ZoomableListView] the PDF
 * viewer uses, so pinch-zoom, two-finger pan and double-tap all come free.
 * Pages are ordered naturally ("page2" before "page10").
 */
class ComicViewerActivity : Activity() {

    private lateinit var tvFileName: TextView
    private lateinit var tvCounter: TextView
    private lateinit var list: ZoomableListView
    private lateinit var progressBar: ProgressBar

    private val ui = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private val pool = Executors.newFixedThreadPool(2)
    @Volatile private var destroyed = false

    private val bmpCache = object : LruCache<Int, Bitmap>((Runtime.getRuntime().maxMemory() / 6).toInt()) {
        override fun sizeOf(key: Int, value: Bitmap): Int = value.byteCount
    }

    private var sourceUri: Uri? = null
    private var fileName: String = ""
    private var zip: ZipFile? = null
    private var tempFile: File? = null
    private var entries: List<String> = emptyList()
    private var curPos = 0
    private var total = 0

    private val hideCounter = Runnable {
        tvCounter.animate().alpha(0f).setDuration(250).withEndAction {
            tvCounter.visibility = View.GONE
        }.start()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_comic)
        UiHelper.applyInsets(findViewById(R.id.root))

        tvFileName = findViewById(R.id.tvFileName)
        tvCounter = findViewById(R.id.tvCounter)
        list = findViewById(R.id.listPages)
        progressBar = findViewById(R.id.progressBar)
        findViewById<View>(R.id.btnBack).setOnClickListener { onBackPressed() }

        tvCounter.setOnClickListener {
            if (total > 1) {
                UiHelper.showGoToDialog(this, R.string.goto_page_title, total, curPos) { target ->
                    curPos = target
                    list.resetZoom()
                    list.setSelection(curPos)
                    showCounter("${curPos + 1} / $total")
                }
            }
        }

        list.setOnScrollListener(object : AbsListView.OnScrollListener {
            override fun onScrollStateChanged(view: AbsListView, scrollState: Int) {}
            override fun onScroll(view: AbsListView, first: Int, visible: Int, totalCount: Int) {
                if (total == 0) return
                val c0 = view.getChildAt(0) ?: return
                var pos = first
                if (c0.bottom < c0.height / 2) pos++
                curPos = pos.coerceIn(0, total - 1)
                showCounter("${curPos + 1} / $total")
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
        sourceUri?.let {
            RecentStore.setLast(this, it.toString(), curPos)
            if (total > 0) RecentStore.touch(this, it.toString(), fileName, total, "comic")
        }
        super.onPause()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (list.isZoomed()) list.resetZoom() else finish()
    }

    override fun onDestroy() {
        destroyed = true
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
                z = null; tmp = null; pages = emptyList()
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
                list.adapter = PageAdapter()
                curPos = resumePos.coerceIn(0, (total - 1).coerceAtLeast(0))
                list.setSelection(curPos)
                showCounter("${curPos + 1} / $total")
                RecentStore.touch(this, uri.toString(), fileName, total, "comic")
            }
        }
    }

    private fun showCounter(text: String) {
        ui.removeCallbacks(hideCounter)
        tvCounter.animate().cancel()
        tvCounter.text = text
        tvCounter.alpha = 1f
        tvCounter.visibility = View.VISIBLE
        ui.postDelayed(hideCounter, 1800)
    }

    private inner class PageAdapter : BaseAdapter() {
        private val screenW = resources.displayMetrics.widthPixels

        override fun getCount(): Int = entries.size
        override fun getItem(position: Int): Any = position
        override fun getItemId(position: Int): Long = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val iv = convertView as? ImageView ?: ImageView(this@ComicViewerActivity).apply {
                adjustViewBounds = true
                scaleType = ImageView.ScaleType.FIT_CENTER
                setBackgroundColor(android.graphics.Color.BLACK)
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
                requestPage(position)
            }
            return iv
        }

        private fun requestPage(position: Int) {
            try {
                pool.execute {
                    val z = zip ?: return@execute
                    val name = entries.getOrNull(position) ?: return@execute
                    var bmp: Bitmap? = null
                    synchronized(z) {
                        try {
                            val bytes = z.getInputStream(z.getEntry(name))?.use { it.readBytes() }
                                ?: return@synchronized
                            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                            if (bounds.outWidth <= 0) return@synchronized
                            var sample = 1
                            // Quality width for zoom, bounded so a huge page cannot OOM.
                            while (bounds.outWidth / (sample * 2) >= screenW.coerceAtLeast(720) && sample < 8) sample *= 2
                            val o = BitmapFactory.Options().apply { inSampleSize = sample }
                            bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
                        } catch (_: Throwable) {
                        }
                    }
                    val result = bmp
                    ui.post {
                        if (destroyed || result == null) return@post
                        bmpCache.put(position, result)
                        for (i in 0 until list.childCount) {
                            val iv = list.getChildAt(i) as? ImageView ?: continue
                            if (iv.tag == position) iv.setImageBitmap(result)
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    companion object {
        const val EXTRA_POS = "pos"
        private val IMAGE_EXTS = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")
    }
}
